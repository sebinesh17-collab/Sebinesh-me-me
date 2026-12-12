package com.example.engine.neural

import com.example.core.database.NeuralNodeEntity
import com.example.core.database.NodeConnectionEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tanh

data class GraphValidationResult(
    val isValid: Boolean,
    val orderedNodeIds: List<String>,
    val updatedNodes: List<NeuralNodeEntity>,
    val updatedConnections: List<NodeConnectionEntity>,
    val estimatedParameters: Long,
    val errors: List<String>
)

data class GraphForwardPassResult(
    val success: Boolean,
    val nodeOutputs: Map<String, FloatArray>,
    val finalOutput: FloatArray,
    val executionTimeMs: Long,
    val summary: String
)

private data class ExportedNodeDto(
    val id: String,
    val nodeType: String,
    val category: String = "NEURAL",
    val label: String = "",
    val posX: Float = 80f,
    val posY: Float = 120f,
    val width: Float = 210f,
    val height: Float = 112f,
    val groupId: String = "",
    val propertiesJson: String = "{}",
    val inputShape: String = "[1, 64]",
    val outputShape: String = "[1, 64]"
)

private data class ExportedConnDto(
    val id: String,
    val sourceNodeId: String,
    val targetNodeId: String,
    val sourcePort: String = "out",
    val targetPort: String = "in",
    val tensorShape: String = "[1, 64]"
)

private data class ExportedGraphDto(
    val format: String = "neural-ai-studio-graph-v1",
    val projectName: String = "Graph",
    val nodes: List<ExportedNodeDto> = emptyList(),
    val connections: List<ExportedConnDto> = emptyList()
)

object GraphEngine {

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val graphAdapter = moshi.adapter(ExportedGraphDto::class.java).indent("  ")

    private fun parseProps(json: String): Map<String, Any?> =
        runCatching { mapAdapter.fromJson(json) ?: emptyMap() }.getOrElse { emptyMap() }

    private fun propInt(props: Map<String, Any?>, key: String, default: Int): Int {
        val v = props[key] ?: return default
        return when (v) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: default
            else -> default
        }
    }

    private fun parseLastDim(shape: String, fallback: Int = 64): Int {
        val nums = Regex("\\d+").findAll(shape).mapNotNull { it.value.toIntOrNull() }.toList()
        return nums.lastOrNull() ?: fallback
    }

    private fun parseBatchDim(shape: String): String {
        val trimmed = shape.trim().removePrefix("[").removeSuffix("]")
        val first = trimmed.split(",").firstOrNull()?.trim().orEmpty()
        return first.ifBlank { "1" }
    }

    fun validateGraph(
        nodes: List<NeuralNodeEntity>,
        connections: List<NodeConnectionEntity>
    ): GraphValidationResult {
        if (nodes.isEmpty()) {
            return GraphValidationResult(
                isValid = false,
                orderedNodeIds = emptyList(),
                updatedNodes = emptyList(),
                updatedConnections = emptyList(),
                estimatedParameters = 0L,
                errors = listOf("Graph is empty. Add an Input node to begin.")
            )
        }

        val nodeMap = nodes.associateBy { it.id }.toMutableMap()
        val inDegree = nodes.associate { it.id to 0 }.toMutableMap()
        val outgoing = nodes.associate { it.id to mutableListOf<NodeConnectionEntity>() }.toMutableMap()
        val incoming = nodes.associate { it.id to mutableListOf<NodeConnectionEntity>() }.toMutableMap()
        val errors = mutableListOf<String>()

        for (c in connections) {
            if (!nodeMap.containsKey(c.sourceNodeId) || !nodeMap.containsKey(c.targetNodeId)) continue
            if (c.sourceNodeId == c.targetNodeId) {
                errors.add("Self-loop detected on ${nodeMap[c.sourceNodeId]?.label}")
                continue
            }
            outgoing[c.sourceNodeId]?.add(c)
            incoming[c.targetNodeId]?.add(c)
            inDegree[c.targetNodeId] = (inDegree[c.targetNodeId] ?: 0) + 1
        }

        val queue = ArrayDeque<String>()
        inDegree.filterValues { it == 0 }.keys.forEach { queue.addLast(it) }
        val ordered = mutableListOf<String>()
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            ordered.add(id)
            outgoing[id].orEmpty().forEach { edge ->
                val next = edge.targetNodeId
                val deg = (inDegree[next] ?: 1) - 1
                inDegree[next] = deg
                if (deg == 0) queue.addLast(next)
            }
        }

        val hasCycle = ordered.size < nodes.size
        if (hasCycle) {
            errors.add("Cycle detected in graph connections; neural DAG must be acyclic.")
        }

        var totalParams = 0L
        val propagatedShapes = mutableMapOf<String, String>()
        val updatedConnList = mutableListOf<NodeConnectionEntity>()
        val processOrder = if (hasCycle) nodes.map { it.id } else ordered

        for (nodeId in processOrder) {
            val node = nodeMap[nodeId] ?: continue
            val props = parseProps(node.propertiesJson)
            val inEdges = incoming[nodeId].orEmpty()
            val resolvedInShape = if (inEdges.isNotEmpty()) {
                val firstParentId = inEdges.first().sourceNodeId
                propagatedShapes[firstParentId] ?: node.inputShape
            } else {
                when (node.nodeType) {
                    "Tensor Input", "CSV Input", "Custom Input" -> "[${propInt(props, "batch", 1)}, ${propInt(props, "features", propInt(props, "dim", 4))}]"
                    "Image Input", "Live Camera Input" -> "[1, ${propInt(props, "channels", 3)}, ${propInt(props, "height", 224)}, ${propInt(props, "width", 224)}]"
                    else -> node.inputShape
                }
            }

            val inDim = parseLastDim(resolvedInShape, 64)
            val batchToken = parseBatchDim(resolvedInShape)
            var nodeError: String? = null

            val resolvedOutShape = when (node.nodeType) {
                "Dense", "Linear", "Custom Layer" -> {
                    val units = propInt(props, "units", 64).coerceAtLeast(1)
                    totalParams += inDim.toLong() * units + units
                    "[$batchToken, $units]"
                }
                "Conv1D" -> {
                    val filters = propInt(props, "filters", 32).coerceAtLeast(1)
                    val k = propInt(props, "kernel", 3).coerceAtLeast(1)
                    totalParams += filters.toLong() * k * inDim + filters
                    "[$batchToken, $filters, $inDim]"
                }
                "Conv2D" -> {
                    val filters = propInt(props, "filters", 32).coerceAtLeast(1)
                    val k = propInt(props, "kernel", 3).coerceAtLeast(1)
                    totalParams += filters.toLong() * k * k * 3 + filters
                    "[$batchToken, $filters, 112, 112]"
                }
                "Embedding", "Token Embedding" -> {
                    val vocab = propInt(props, "vocab", 4096)
                    val dim = propInt(props, "dim", 128)
                    totalParams += vocab.toLong() * dim
                    "[$batchToken, 64, $dim]"
                }
                "Multi-Head Attention", "Self Attention", "Cross Attention", "Transformer Encoder", "Transformer Decoder" -> {
                    val dim = propInt(props, "dim", inDim)
                    val layers = propInt(props, "layers", 1)
                    totalParams += layers.toLong() * (4L * dim * dim + 4L * dim * dim)
                    "[$batchToken, 64, $dim]"
                }
                "Classification" -> {
                    val classes = propInt(props, "classes", 3).coerceAtLeast(2)
                    totalParams += inDim.toLong() * classes + classes
                    "[$batchToken, $classes]"
                }
                "Prediction" -> {
                    val targets = propInt(props, "targets", 1).coerceAtLeast(1)
                    totalParams += inDim.toLong() * targets + targets
                    "[$batchToken, $targets]"
                }
                "Output Projection", "Language Head" -> {
                    val vocab = propInt(props, "vocab", 32000)
                    totalParams += inDim.toLong() * vocab
                    "[$batchToken, 64, $vocab]"
                }
                "LSTM", "GRU", "RNN" -> {
                    val units = propInt(props, "units", 128)
                    val gates = when (node.nodeType) { "LSTM" -> 4; "GRU" -> 3; else -> 1 }
                    totalParams += gates.toLong() * ((inDim + units) * units + units)
                    "[$batchToken, $units]"
                }
                "Flatten" -> "[$batchToken, ${inDim * 4}]"
                else -> {
                    if (node.category == "INPUT" && inEdges.isNotEmpty()) {
                        nodeError = "Input node '${node.label}' should not have incoming edges."
                        errors.add(nodeError)
                    }
                    resolvedInShape
                }
            }

            if (node.category != "INPUT" && inEdges.isEmpty()) {
                nodeError = "Disconnected node '${node.label}' has no upstream input."
                errors.add(nodeError)
            }

            propagatedShapes[nodeId] = resolvedOutShape
            nodeMap[nodeId] = node.copy(
                inputShape = resolvedInShape,
                outputShape = resolvedOutShape,
                executionState = if (nodeError != null) "ERROR" else "VALID",
                errorMessage = nodeError
            )
        }

        for (c in connections) {
            val srcShape = propagatedShapes[c.sourceNodeId] ?: c.tensorShape
            val valid = !hasCycle && nodeMap.containsKey(c.sourceNodeId) && nodeMap.containsKey(c.targetNodeId)
            updatedConnList.add(c.copy(tensorShape = srcShape, isValid = valid))
        }

        return GraphValidationResult(
            isValid = errors.isEmpty(),
            orderedNodeIds = ordered,
            updatedNodes = nodes.map { nodeMap[it.id] ?: it },
            updatedConnections = updatedConnList,
            estimatedParameters = totalParams,
            errors = errors.distinct()
        )
    }

    fun executeForwardPass(
        nodes: List<NeuralNodeEntity>,
        connections: List<NodeConnectionEntity>,
        inputVector: FloatArray
    ): GraphForwardPassResult {
        val start = System.currentTimeMillis()
        val validation = validateGraph(nodes, connections)
        if (!validation.isValid && validation.orderedNodeIds.isEmpty()) {
            return GraphForwardPassResult(
                success = false,
                nodeOutputs = emptyMap(),
                finalOutput = floatArrayOf(),
                executionTimeMs = System.currentTimeMillis() - start,
                summary = validation.errors.joinToString("; ")
            )
        }

        val nodeMap = validation.updatedNodes.associateBy { it.id }
        val incoming = connections.groupBy { it.targetNodeId }
        val outputs = mutableMapOf<String, FloatArray>()

        for (nodeId in validation.orderedNodeIds) {
            val node = nodeMap[nodeId] ?: continue
            val props = parseProps(node.propertiesJson)
            val parentIds = incoming[nodeId].orEmpty().map { it.sourceNodeId }
            val input = if (parentIds.isEmpty()) {
                inputVector
            } else {
                val first = outputs[parentIds.first()] ?: inputVector
                if (parentIds.size == 1) first
                else FloatArray(first.size) { idx ->
                    parentIds.sumOf { pid ->
                        val arr = outputs[pid]
                        if (arr != null && idx < arr.size) arr[idx].toDouble() else 0.0
                    }.toFloat()
                }
            }

            val out = when (node.nodeType) {
                "Dense", "Linear", "Custom Layer" -> {
                    val units = propInt(props, "units", 64).coerceIn(1, 512)
                    deterministicLinear(input, units, seed = nodeId.hashCode())
                }
                "ReLU" -> FloatArray(input.size) { i -> max(0f, input[i]) }
                "GELU" -> FloatArray(input.size) { i ->
                    val x = input[i]
                    0.5f * x * (1f + tanh(0.79788456f * (x + 0.044715f * x * x * x)))
                }
                "SiLU" -> FloatArray(input.size) { i ->
                    val x = input[i]
                    x / (1f + exp(-x))
                }
                "Sigmoid" -> FloatArray(input.size) { i -> 1f / (1f + exp(-input[i])) }
                "Tanh" -> FloatArray(input.size) { i -> tanh(input[i]) }
                "Layer Normalization", "LayerNorm", "RMSNorm", "Batch Normalization" -> {
                    val mean = input.average().toFloat()
                    val variance = input.map { (it - mean) * (it - mean) }.average().toFloat()
                    val denom = sqrt(variance + 1e-5f)
                    FloatArray(input.size) { i -> (input[i] - mean) / denom }
                }
                "Classification", "Softmax" -> {
                    val classes = if (node.nodeType == "Classification") propInt(props, "classes", 3).coerceIn(2, 64) else input.size
                    val logits = if (node.nodeType == "Classification") deterministicLinear(input, classes, nodeId.hashCode()) else input
                    val maxLogit = logits.maxOrNull() ?: 0f
                    val exps = FloatArray(logits.size) { i -> exp((logits[i] - maxLogit).coerceIn(-20f, 20f)) }
                    val sum = exps.sum().coerceAtLeast(1e-6f)
                    FloatArray(logits.size) { i -> exps[i] / sum }
                }
                "Prediction" -> {
                    val targets = propInt(props, "targets", 1).coerceIn(1, 32)
                    deterministicLinear(input, targets, nodeId.hashCode())
                }
                else -> input
            }
            outputs[nodeId] = out
        }

        val lastId = validation.orderedNodeIds.lastOrNull()
        val finalOut = if (lastId != null) outputs[lastId] ?: floatArrayOf() else floatArrayOf()
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        return GraphForwardPassResult(
            success = true,
            nodeOutputs = outputs,
            finalOutput = finalOut,
            executionTimeMs = elapsed,
            summary = "Executed ${validation.orderedNodeIds.size} nodes in ${elapsed}ms. Output=[${finalOut.take(6).joinToString { "%.4f".format(it) }}]"
        )
    }

    private fun deterministicLinear(input: FloatArray, outDim: Int, seed: Int): FloatArray {
        val scale = 1f / sqrt(max(1, input.size).toFloat())
        return FloatArray(outDim) { o ->
            var sum = 0f
            for (i in input.indices) {
                val h = ((seed * 31 + o * 131 + i * 17) and 0xFFFF) / 32768f - 1f
                sum += input[i] * h * scale
            }
            sum
        }
    }

    fun autoLayout(
        nodes: List<NeuralNodeEntity>,
        connections: List<NodeConnectionEntity>,
        snapGrid: Boolean = true
    ): List<NeuralNodeEntity> {
        val validation = validateGraph(nodes, connections)
        val incoming = connections.groupBy { it.targetNodeId }
        val depthMap = mutableMapOf<String, Int>()
        val order = if (validation.orderedNodeIds.isNotEmpty()) validation.orderedNodeIds else nodes.map { it.id }

        for (id in order) {
            val parents = incoming[id].orEmpty().map { it.sourceNodeId }
            val depth = if (parents.isEmpty()) 0 else (parents.maxOfOrNull { depthMap[it] ?: 0 } ?: 0) + 1
            depthMap[id] = depth
        }

        val layers = nodes.groupBy { depthMap[it.id] ?: 0 }
        return nodes.map { node ->
            val col = depthMap[node.id] ?: 0
            val siblings = layers[col].orEmpty()
            val row = siblings.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
            var x = 60f + col * 270f
            var y = 100f + row * 155f
            if (snapGrid) {
                x = snapToGrid(x)
                y = snapToGrid(y)
            }
            node.copy(posX = x, posY = y)
        }
    }

    fun snapToGrid(value: Float, gridSize: Float = 20f): Float =
        (kotlin.math.round(value / gridSize) * gridSize)

    fun exportGraphToJson(
        projectName: String,
        nodes: List<NeuralNodeEntity>,
        connections: List<NodeConnectionEntity>
    ): String {
        val dto = ExportedGraphDto(
            projectName = projectName,
            nodes = nodes.map {
                ExportedNodeDto(
                    id = it.id,
                    nodeType = it.nodeType,
                    category = it.category,
                    label = it.label,
                    posX = it.posX,
                    posY = it.posY,
                    width = it.width,
                    height = it.height,
                    groupId = it.groupId.orEmpty(),
                    propertiesJson = it.propertiesJson,
                    inputShape = it.inputShape,
                    outputShape = it.outputShape
                )
            },
            connections = connections.map {
                ExportedConnDto(
                    id = it.id,
                    sourceNodeId = it.sourceNodeId,
                    targetNodeId = it.targetNodeId,
                    sourcePort = it.sourcePort,
                    targetPort = it.targetPort,
                    tensorShape = it.tensorShape
                )
            }
        )
        return graphAdapter.toJson(dto)
    }

    fun importGraphFromJson(
        projectId: String,
        jsonText: String
    ): Pair<List<NeuralNodeEntity>, List<NodeConnectionEntity>> {
        val dto = graphAdapter.fromJson(jsonText) ?: error("Invalid graph JSON")
        val nodes = dto.nodes.map { o ->
            NeuralNodeEntity(
                id = o.id,
                projectId = projectId,
                graphName = dto.projectName,
                nodeType = o.nodeType,
                category = o.category,
                label = o.label.ifBlank { o.nodeType },
                posX = o.posX,
                posY = o.posY,
                width = o.width,
                height = o.height,
                groupId = o.groupId.ifBlank { null },
                propertiesJson = o.propertiesJson,
                inputShape = o.inputShape,
                outputShape = o.outputShape
            )
        }
        val conns = dto.connections.map { o ->
            NodeConnectionEntity(
                id = o.id,
                projectId = projectId,
                sourceNodeId = o.sourceNodeId,
                targetNodeId = o.targetNodeId,
                sourcePort = o.sourcePort,
                targetPort = o.targetPort,
                tensorShape = o.tensorShape
            )
        }
        return nodes to conns
    }
}
