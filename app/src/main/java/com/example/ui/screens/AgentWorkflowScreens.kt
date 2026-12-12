package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.database.AgentEntity
import com.example.ui.StudioViewModel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IceCyan

// Screen 12: Multi-Agent Center (30 Specialized Agents)
@Composable
fun MultiAgentCenterScreen(viewModel: StudioViewModel) {
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val tasks by viewModel.agentTasks.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()

    var selectedAgent by remember { mutableStateOf<AgentEntity?>(null) }
    var taskPrompt by remember { mutableStateOf("Audit the active neural graph, inspect device RAM telemetry, and propose an optimization plan.") }
    var requireApproval by remember { mutableStateOf(false) }
    var categoryFilter by remember { mutableStateOf("ALL") }

    LaunchedEffect(agents) {
        if (selectedAgent == null && agents.isNotEmpty()) selectedAgent = agents.first()
    }

    val categories = remember(agents) { listOf("ALL") + agents.map { it.category }.distinct() }
    val filteredAgents = agents.filter { categoryFilter == "ALL" || it.category == categoryFilter }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("multi_agent_center_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Multi-Agent AI Center (${agents.size})",
                subtitle = "Specialized tool-augmented agents with configurable providers & human approval gates"
            )
        }

        // Orchestration Command Console
        item {
            val active = selectedAgent ?: agents.firstOrNull()
            StudioCard(accentBorder = MaterialTheme.colorScheme.primary) {
                Text("Active Agent: ${active?.name ?: "Loading..."}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (active != null) {
                    Text(active.role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Provider: ${active.modelProvider} • Tools: ${active.permittedToolIds}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("GEMINI_4_HYDROGEN", "GEMINI_3_5_FLASH_LITE", "ON_DEVICE_RUNTIME", "CUSTOM_API").forEach { prov ->
                            FilterChip(
                                selected = active.modelProvider == prov,
                                onClick = {
                                    val updated = active.copy(modelProvider = prov)
                                    selectedAgent = updated
                                    viewModel.updateAgentConfig(updated)
                                },
                                label = { Text(prov) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = taskPrompt,
                    onValueChange = { taskPrompt = it },
                    label = { Text("Task Instruction") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Require Human Approval Gate", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = requireApproval, onCheckedChange = { requireApproval = it })
                }
                Button(
                    onClick = { if (active != null) viewModel.runAgentPrompt(active, taskPrompt, requireApproval) },
                    enabled = active != null && !isAiBusy,
                    modifier = Modifier.fillMaxWidth().testTag("dispatch_agent_btn")
                ) {
                    Text(if (isAiBusy) "Executing Tools & Reasoning..." else "Dispatch Agent Task")
                }
            }
        }

        // Recent Execution History & Approval Queue
        if (tasks.isNotEmpty()) {
            item { SectionHeader(title = "Execution Trace & Approvals (${tasks.size})") }
            items(tasks.take(6), key = { it.id }) { t ->
                StudioCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t.prompt, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        StatusPill(
                            text = t.status,
                            color = when (t.status) {
                                "COMPLETED" -> EmeraldSuccess
                                "WAITING_APPROVAL" -> AmberWarning
                                else -> IceCyan
                            }
                        )
                    }
                    if (t.toolExecutionTrace.isNotBlank()) {
                        Text(t.toolExecutionTrace.trim(), style = MaterialTheme.typography.labelSmall, color = IceCyan)
                    }
                    if (t.outputText.isNotBlank()) {
                        Text(t.outputText, style = MaterialTheme.typography.bodySmall)
                    }
                    if (t.status == "WAITING_APPROVAL") {
                        Button(onClick = { viewModel.approveAgentTask(t) }) {
                            Text("Approve & Execute Tools")
                        }
                    }
                }
            }
        }

        // Agent Roster Filter & Grid
        item {
            SectionHeader(title = "30 Specialized Agents")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { c ->
                    FilterChip(selected = categoryFilter == c, onClick = { categoryFilter = c }, label = { Text(c) })
                }
            }
        }

        items(filteredAgents, key = { it.id }) { agent ->
            val isSel = selectedAgent?.id == agent.id
            StudioCard(accentBorder = if (isSel) MaterialTheme.colorScheme.primary else null) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { selectedAgent = agent },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(agent.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${agent.category} • ${agent.role}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusPill(agent.status, if (agent.status == "READY") EmeraldSuccess else IceCyan)
                }
            }
        }
    }
}

// Screen 13: AI Tools
@Composable
fun AiToolsScreen(viewModel: StudioViewModel) {
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("ai_tools_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "AI Tools Plugin Center (${tools.size})",
                subtitle = "Enable, disable, execute, and create custom studio tools",
                trailing = {
                    FilledTonalButton(onClick = { showAddDialog = true }) { Text("+ Custom") }
                }
            )
        }
        items(tools, key = { it.id }) { tool ->
            StudioCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tool.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${tool.category} • v${tool.version}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                    }
                    Switch(checked = tool.isEnabled, onCheckedChange = { viewModel.toggleToolEnabled(tool) })
                }
                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (tool.lastExecutionLog.isNotBlank()) {
                    Text("Last run: ${tool.lastExecutionLog}", style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
                }
                OutlinedButton(onClick = { viewModel.executeToolNow(tool) }, enabled = tool.isEnabled) {
                    Text("Execute Tool")
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("Automation Tools") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Create Custom Tool") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tool Name") })
                    OutlinedTextField(value = cat, onValueChange = { cat = it }, label = { Text("Category") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) viewModel.createCustomTool(name, cat, desc)
                    showAddDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

// Screen 14: AI Skills
@Composable
fun AiSkillsScreen(viewModel: StudioViewModel) {
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var promptTpl by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("ai_skills_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "AI Skills Manager (${skills.size})", subtitle = "Reusable prompt + tool capability packages")
            StudioCard {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("New Skill Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = promptTpl, onValueChange = { promptTpl = it }, label = { Text("Instruction Template") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Button(onClick = {
                    if (name.isNotBlank()) {
                        viewModel.createSkill(name, "Custom", "User-authored reusable engineering skill", promptTpl)
                        name = ""; promptTpl = ""
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Save Custom Skill") }
            }
        }
        items(skills, key = { it.id }) { skill ->
            StudioCard {
                Text(skill.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${skill.category} • Tools: ${skill.boundToolIds}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                Text(skill.description, style = MaterialTheme.typography.bodySmall)
                Text("Template: ${skill.promptTemplate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// Screen 15: Workflow Builder
@Composable
fun WorkflowBuilderScreen(viewModel: StudioViewModel) {
    val workflows by viewModel.workflows.collectAsStateWithLifecycle()
    val executions by viewModel.workflowExecutions.collectAsStateWithLifecycle()
    val activeWf = workflows.firstOrNull()
    val steps = remember(activeWf?.stepsJson) {
        activeWf?.let { viewModel.workflowEngine.parseSteps(it.stepsJson) } ?: emptyList()
    }

    var newStepTitle by remember { mutableStateOf("") }
    var newStepMode by remember { mutableStateOf("SEQUENTIAL") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("workflow_builder_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Workflow Builder",
                subtitle = activeWf?.name ?: "Visual sequential, parallel & approval-gated DAG pipelines"
            )
            if (activeWf != null) {
                StudioCard {
                    Text(activeWf.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    steps.forEachIndexed { idx, step ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${idx + 1}. ${step.title}", style = MaterialTheme.typography.titleSmall)
                                    Text("${step.mode} • Retries: ${step.retryCount}${if (step.requireApproval) " • Approval Gate" else ""}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                                }
                                IconButton(onClick = {
                                    val updated = steps.toMutableList().apply { removeAt(idx) }
                                    viewModel.saveWorkflowSteps(activeWf, viewModel.workflowEngine.serializeSteps(updated))
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove Step", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = newStepTitle, onValueChange = { newStepTitle = it }, label = { Text("Add Step Title") }, modifier = Modifier.weight(1f), singleLine = true)
                        FilterChip(
                            selected = newStepMode == "PARALLEL",
                            onClick = { newStepMode = if (newStepMode == "PARALLEL") "SEQUENTIAL" else "PARALLEL" },
                            label = { Text(newStepMode) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                if (newStepTitle.isNotBlank()) {
                                    val updated = steps + com.example.engine.workflow.WorkflowStep(
                                        id = "s_${steps.size + 1}",
                                        title = newStepTitle.trim(),
                                        type = "CUSTOM",
                                        mode = newStepMode
                                    )
                                    viewModel.saveWorkflowSteps(activeWf, viewModel.workflowEngine.serializeSteps(updated))
                                    newStepTitle = ""
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("+ Add Step") }
                        Button(
                            onClick = { viewModel.runWorkflow(activeWf, approved = false) },
                            modifier = Modifier.weight(1f).testTag("run_workflow_btn")
                        ) { Text("Execute Pipeline") }
                    }
                }
            }
        }

        if (executions.isNotEmpty()) {
            item { SectionHeader(title = "Execution Logs (${executions.size})") }
            items(executions.take(5), key = { it.id }) { ex ->
                StudioCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Run ${ex.id}", style = MaterialTheme.typography.titleSmall)
                        StatusPill(ex.status, if (ex.status == "COMPLETED") EmeraldSuccess else AmberWarning)
                    }
                    Text(ex.logsText.trim(), style = MaterialTheme.typography.labelSmall)
                    if (ex.status == "PAUSED_APPROVAL" && activeWf != null) {
                        Button(onClick = { viewModel.runWorkflow(activeWf, approved = true) }) {
                            Text("Grant Human Approval & Resume")
                        }
                    }
                }
            }
        }
    }
}
