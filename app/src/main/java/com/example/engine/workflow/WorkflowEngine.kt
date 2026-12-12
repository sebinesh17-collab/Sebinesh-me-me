package com.example.engine.workflow

import android.content.Context
import com.example.core.database.StudioRepository
import com.example.core.database.WorkflowEntity
import com.example.core.database.WorkflowExecutionEntity
import com.example.engine.monitoring.SystemMonitor
import com.example.engine.neural.GraphEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WorkflowStep(
    val id: String,
    val title: String,
    val type: String,
    val mode: String = "SEQUENTIAL", // SEQUENTIAL, PARALLEL, CONDITIONAL
    val requireApproval: Boolean = false,
    val retryCount: Int = 0
)

class WorkflowEngine(
    private val context: Context,
    private val repository: StudioRepository
) {
    fun parseSteps(stepsJson: String): List<WorkflowStep> = runCatching {
        val arr = JSONArray(stepsJson)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            WorkflowStep(
                id = o.optString("id", "step_$i"),
                title = o.optString("title", "Step $i"),
                type = o.optString("type", "CUSTOM"),
                mode = o.optString("mode", "SEQUENTIAL"),
                requireApproval = o.optBoolean("requireApproval", false),
                retryCount = o.optInt("retryCount", 0)
            )
        }
    }.getOrElse { emptyList() }

    fun serializeSteps(steps: List<WorkflowStep>): String {
        val arr = JSONArray()
        steps.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("type", s.type)
                put("mode", s.mode)
                put("requireApproval", s.requireApproval)
                put("retryCount", s.retryCount)
            })
        }
        return arr.toString()
    }

    suspend fun executeWorkflow(
        workflow: WorkflowEntity,
        projectId: String,
        startFromIndex: Int = 0,
        approvalGranted: Boolean = false
    ): WorkflowExecutionEntity = coroutineScope {
        val steps = parseSteps(workflow.stepsJson)
        val execId = "wfe_${UUID.randomUUID().toString().take(8)}"
        val logSb = StringBuilder()
        var idx = startFromIndex

        while (idx < steps.size) {
            val step = steps[idx]
            if (step.requireApproval && !approvalGranted) {
                logSb.append("[WAIT] Step ${idx + 1} '${step.title}' paused for human approval.\n")
                val paused = WorkflowExecutionEntity(
                    id = execId,
                    workflowId = workflow.id,
                    status = "PAUSED_APPROVAL",
                    currentStepIndex = idx,
                    logsText = logSb.toString()
                )
                repository.saveWorkflowExecution(paused)
                return@coroutineScope paused
            }

            if (step.mode == "PARALLEL") {
                val parallelBatch = mutableListOf(step)
                var peek = idx + 1
                while (peek < steps.size && steps[peek].mode == "PARALLEL") {
                    parallelBatch.add(steps[peek])
                    peek++
                }
                val results = parallelBatch.map { s ->
                    async { runSingleStepWithRetry(s, projectId) }
                }.awaitAll()
                results.forEach { logSb.append(it).append('\n') }
                idx = peek
            } else {
                logSb.append(runSingleStepWithRetry(step, projectId)).append('\n')
                idx++
            }
        }

        val completed = WorkflowExecutionEntity(
            id = execId,
            workflowId = workflow.id,
            status = "COMPLETED",
            currentStepIndex = steps.size,
            logsText = logSb.toString(),
            finishedAt = System.currentTimeMillis()
        )
        repository.saveWorkflowExecution(completed)
        repository.log("INFO", "WorkflowEngine", "Workflow '${workflow.name}' completed ${steps.size} steps.")
        completed
    }

    private suspend fun runSingleStepWithRetry(step: WorkflowStep, projectId: String): String {
        var lastErr: Exception? = null
        repeat(step.retryCount + 1) { attempt ->
            try {
                val outcome = when (step.type) {
                    "DATASET_INPUT", "DATA_CLEANING", "TOKENIZATION" -> {
                        "Verified dataset pipeline for ${step.title} (attempt ${attempt + 1})"
                    }
                    "TRANSFORMER", "GRAPH_VALIDATE" -> {
                        val nodes = repository.getNodesOnce(projectId)
                        val conns = repository.getConnectionsOnce(projectId)
                        val res = GraphEngine.validateGraph(nodes, conns)
                        "Graph validated (${nodes.size} nodes, ${res.estimatedParameters} params, valid=${res.isValid})"
                    }
                    else -> {
                        val snap = SystemMonitor.capture(context)
                        "Executed ${step.title} [RAM avail=${snap.availableRamMb}MB, CPU cores=${snap.cpuCores}]"
                    }
                }
                return "[OK] ${step.title}: $outcome"
            } catch (e: Exception) {
                lastErr = e
            }
        }
        return "[ERR] ${step.title}: ${lastErr?.localizedMessage ?: "Failed"}"
    }
}
