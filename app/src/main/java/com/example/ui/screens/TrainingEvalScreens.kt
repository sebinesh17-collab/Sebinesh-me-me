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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.StudioViewModel
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioLineChart
import com.example.ui.navigation.StudioScreen
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IceCyan
import com.example.ui.theme.PurpleNode

// Screen 7: Training Center
@Composable
fun TrainingCenterScreen(
    viewModel: StudioViewModel,
    onNavigate: (StudioScreen) -> Unit
) {
    val models by viewModel.models.collectAsStateWithLifecycle()
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val preflight by viewModel.preflightReport.collectAsStateWithLifecycle()

    var selectedModelIdx by remember { mutableIntStateOf(0) }
    var selectedDatasetIdx by remember { mutableIntStateOf(0) }
    var epochsText by remember { mutableStateOf("12") }
    var batchSizeText by remember { mutableStateOf("16") }
    var lrText by remember { mutableStateOf("0.015") }
    var useWorkManager by remember { mutableStateOf(false) }
    var remoteWsUrl by remember { mutableStateOf("wss://") }

    val selectedModel = models.getOrNull(selectedModelIdx)
    val selectedDataset = datasets.getOrNull(selectedDatasetIdx)

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("training_center_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Training Center",
                subtitle = "On-device backpropagation engine, preflight RAM checks & remote GPU WebSocket workers",
                trailing = {
                    OutlinedButton(onClick = { onNavigate(StudioScreen.LIVE_MONITOR) }) {
                        Text("Live Monitor")
                    }
                }
            )
        }
        item {
            StudioCard {
                Text("1. Target Model", style = MaterialTheme.typography.titleSmall)
                if (models.isEmpty()) {
                    Text("No models available. Create one first.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        models.forEachIndexed { idx, m ->
                            FilterChip(selected = selectedModelIdx == idx, onClick = { selectedModelIdx = idx }, label = { Text(m.name) })
                        }
                    }
                }

                Text("2. Training Dataset", style = MaterialTheme.typography.titleSmall)
                if (datasets.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("No datasets yet.", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { viewModel.createBenchmarkCsvDataset() }) { Text("Create CSV Dataset") }
                    }
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        datasets.forEachIndexed { idx, d ->
                            FilterChip(selected = selectedDatasetIdx == idx, onClick = { selectedDatasetIdx = idx }, label = { Text(d.name) })
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = epochsText, onValueChange = { epochsText = it }, label = { Text("Epochs") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = batchSizeText, onValueChange = { batchSizeText = it }, label = { Text("Batch") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = lrText, onValueChange = { lrText = it }, label = { Text("LR") }, modifier = Modifier.weight(1f), singleLine = true)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Run via Background WorkManager", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = useWorkManager, onCheckedChange = { useWorkManager = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            viewModel.runTrainingPreflight(selectedModel, selectedDataset, batchSizeText.toIntOrNull() ?: 16)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Preflight Check") }
                    Button(
                        onClick = {
                            if (selectedModel != null && selectedDataset != null) {
                                viewModel.startOnDeviceTraining(
                                    model = selectedModel,
                                    dataset = selectedDataset,
                                    epochs = (epochsText.toIntOrNull() ?: 12).coerceIn(1, 200),
                                    batchSize = (batchSizeText.toIntOrNull() ?: 16).coerceIn(1, 256),
                                    learningRate = lrText.toDoubleOrNull() ?: 0.015,
                                    useWorkManager = useWorkManager
                                )
                                onNavigate(StudioScreen.LIVE_MONITOR)
                            } else {
                                viewModel.notify("Select both a Model and a Dataset first.")
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("start_training_btn")
                    ) { Text("Start Training") }
                }

                preflight?.let { rep ->
                    Surface(
                        color = if (rep.isMobileCapable) EmeraldSuccess.copy(alpha = 0.14f) else AmberWarning.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(rep.summary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }

        // Remote GPU WebSocket Section
        item {
            StudioCard {
                Text("Remote GPU Worker Stream (WebSocket)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = remoteWsUrl,
                    onValueChange = { remoteWsUrl = it },
                    label = { Text("WebSocket Telemetry URL (wss://...)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedButton(
                    onClick = {
                        if (selectedModel != null && selectedDataset != null && remoteWsUrl.startsWith("ws")) {
                            viewModel.connectRemoteTrainingWebSocket(remoteWsUrl, selectedModel.id, selectedDataset.id)
                            onNavigate(StudioScreen.LIVE_MONITOR)
                        } else {
                            viewModel.notify("Enter a valid wss:// endpoint and select a model/dataset.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Connect Remote GPU Stream") }
            }
        }
    }
}

// Screen 8: Live Training Monitor
@Composable
fun LiveTrainingMonitorScreen(viewModel: StudioViewModel) {
    val jobs by viewModel.trainingJobs.collectAsStateWithLifecycle()
    val selectedJobId by viewModel.selectedTrainingJobId.collectAsStateWithLifecycle()
    val metrics by viewModel.selectedJobMetrics.collectAsStateWithLifecycle()
    val checkpoints by viewModel.checkpoints.collectAsStateWithLifecycle()

    val activeJob = jobs.firstOrNull { it.id == selectedJobId } ?: jobs.firstOrNull()
    LaunchedEffect(activeJob?.id) {
        if (activeJob != null && selectedJobId != activeJob.id) viewModel.selectTrainingJob(activeJob.id)
    }

    val latest = metrics.lastOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("live_monitor_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Live Training Monitor",
                subtitle = activeJob?.let { "${it.name} • Epoch ${it.currentEpoch}/${it.totalEpochs}" } ?: "No training job selected",
                trailing = {
                    activeJob?.let { j ->
                        StatusPill(
                            text = j.status,
                            color = when (j.status) {
                                "RUNNING" -> EmeraldSuccess
                                "PAUSED" -> AmberWarning
                                "FAILED" -> CrimsonError
                                else -> IceCyan
                            }
                        )
                    }
                }
            )
            if (jobs.isNotEmpty()) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    jobs.take(6).forEach { j ->
                        FilterChip(selected = j.id == activeJob?.id, onClick = { viewModel.selectTrainingJob(j.id) }, label = { Text(j.name) })
                    }
                }
            }
        }

        // Controls
        item {
            StudioCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    OutlinedButton(onClick = { viewModel.pauseTraining() }) { Text("Pause") }
                    OutlinedButton(onClick = { viewModel.resumeTraining() }) { Text("Resume") }
                    OutlinedButton(onClick = { viewModel.stopTraining() }) { Text("Stop", color = CrimsonError) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Train Loss", latest?.let { "%.4f".format(it.trainLoss) } ?: "--", Icons.Filled.TrendingDown, ElectricBlue, Modifier.weight(1f))
                    MetricTile("Val Loss", latest?.let { "%.4f".format(it.valLoss) } ?: "--", Icons.Filled.ShowChart, AmberWarning, Modifier.weight(1f))
                    MetricTile("Accuracy", latest?.let { "${"%.1f".format(it.accuracy * 100)}%" } ?: "--", Icons.Filled.CheckCircle, EmeraldSuccess, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("F1 Score", latest?.let { "%.3f".format(it.f1Score) } ?: "--", Icons.Filled.Analytics, PurpleNode, Modifier.weight(1f))
                    MetricTile("Samples/s", latest?.let { "%.0f".format(it.samplesPerSec) } ?: "--", Icons.Filled.Speed, IceCyan, Modifier.weight(1f))
                    MetricTile("RAM Used", latest?.let { "${"%.0f".format(it.ramUsedMb)} MB" } ?: "--", Icons.Filled.Memory, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
            }
        }

        // Loss & Accuracy Charts
        item {
            StudioCard {
                Text("Loss Curves (Real Backpropagation Telemetry)", style = MaterialTheme.typography.titleMedium)
                StudioLineChart(
                    series = listOf(
                        "Train Loss" to metrics.map { it.trainLoss },
                        "Val Loss" to metrics.map { it.valLoss }
                    ),
                    colors = listOf(ElectricBlue, AmberWarning)
                )
            }
        }

        item {
            StudioCard {
                Text("Validation Accuracy & F1 Score", style = MaterialTheme.typography.titleMedium)
                StudioLineChart(
                    series = listOf(
                        "Accuracy" to metrics.map { it.accuracy },
                        "F1" to metrics.map { it.f1Score }
                    ),
                    colors = listOf(EmeraldSuccess, PurpleNode)
                )
            }
        }

        if (checkpoints.isNotEmpty()) {
            item { SectionHeader(title = "Saved Checkpoints (${checkpoints.size})") }
            items(checkpoints.take(10), key = { it.id }) { ckpt ->
                StudioCard {
                    Text("Epoch ${ckpt.epoch} • ValLoss ${"%.4f".format(ckpt.valLoss)} • Acc ${"%.1f".format(ckpt.accuracy * 100)}%", style = MaterialTheme.typography.titleSmall)
                    Text("${ckpt.sizeBytes / 1024.0} KB • SHA ${ckpt.sha256.take(16)}...", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                }
            }
        }
    }
}

// Screen 10: Model Testing
@Composable
fun ModelTestingScreen(viewModel: StudioViewModel) {
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val runtimeResult by viewModel.runtimeResult.collectAsStateWithLifecycle()
    val aiText by viewModel.aiResponseText.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()

    var featureVectorInput by remember { mutableStateOf("0.85, 0.25, -0.45, 1.15") }
    var llmPrompt by remember { mutableStateOf("Explain Rotary Positional Embeddings (RoPE) vs ALiBi in 3 concise bullet points.") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("model_testing_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Model Testing Sandbox", subtitle = "Test trained on-device .nasm models & Gemini AI Logic inference")
        }
        item {
            StudioCard {
                Text("On-Device Tensor Inference (.nasm)", style = MaterialTheme.typography.titleMedium)
                if (localModels.isEmpty()) {
                    Text("Train a model in Training Center or import a .nasm model in Local AI Studio.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        localModels.forEach { lm ->
                            FilterChip(
                                selected = viewModel.loadedRuntimeModel.collectAsStateWithLifecycle().value?.id == lm.id,
                                onClick = { viewModel.loadIntoAndroidRuntime(lm, "CPU") },
                                label = { Text(lm.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(value = featureVectorInput, onValueChange = { featureVectorInput = it }, label = { Text("Feature Input Vector (CSV)") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.runAndroidRuntimeInference(featureVectorInput) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Run Tensor Prediction")
                }
                runtimeResult?.let { res ->
                    Text(res.outputSummary, style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                    res.probabilities.forEach { (lbl, prob) ->
                        LinearProgressIndicator(progress = { prob.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Text("$lbl: ${"%.2f".format(prob * 100f)}%", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item {
            StudioCard {
                Text("LLM / Reasoning Prompt Test (Gemini AI Logic)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = llmPrompt, onValueChange = { llmPrompt = it }, label = { Text("Prompt") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Button(onClick = { viewModel.runLocalTextInferenceWithGemini(llmPrompt) }, enabled = !isAiBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isAiBusy) "Streaming..." else "Run Streaming Inference")
                }
                if (aiText.isNotBlank()) {
                    Text(aiText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// Screen 11: Evaluation Center
@Composable
fun EvaluationCenterScreen(viewModel: StudioViewModel) {
    val models by viewModel.models.collectAsStateWithLifecycle()
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val reports by viewModel.evaluationReports.collectAsStateWithLifecycle()

    var mIdx by remember { mutableIntStateOf(0) }
    var dIdx by remember { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("evaluation_center_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Evaluation & Benchmark Center", subtitle = "Real Accuracy, Precision, Recall, F1, Latency & Memory Reports")
            StudioCard {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.forEachIndexed { idx, m -> FilterChip(selected = mIdx == idx, onClick = { mIdx = idx }, label = { Text(m.name) }) }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    datasets.forEachIndexed { idx, d -> FilterChip(selected = dIdx == idx, onClick = { dIdx = idx }, label = { Text(d.name) }) }
                }
                Button(
                    onClick = {
                        val m = models.getOrNull(mIdx)
                        val d = datasets.getOrNull(dIdx)
                        if (m != null && d != null) viewModel.runEvaluationBenchmark(m, d)
                        else viewModel.notify("Select a trained model and dataset.")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Execute Benchmark Suite") }
            }
        }

        if (reports.isEmpty()) {
            item { EmptyStatePanel(Icons.Filled.Analytics, "No evaluation reports yet", "Train a model and run the benchmark suite to inspect precision, recall, F1, and ms latency.") }
        } else {
            items(reports, key = { it.id }) { r ->
                StudioCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.modelName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        StatusPill("${"%.1f".format(r.accuracy * 100)}% ACC", EmeraldSuccess)
                    }
                    Text(
                        "Precision=${"%.3f".format(r.precisionScore)} • Recall=${"%.3f".format(r.recallScore)} • F1=${"%.3f".format(r.f1Score)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = IceCyan
                    )
                    Text(
                        "Latency: ${"%.3f".format(r.avgLatencyMs)} ms/sample • Throughput: ${"%.0f".format(r.throughputSamplesPerSec)} samples/s • Heap: ${"%.0f".format(r.peakMemoryMb)} MB",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

// Screen 26: Experiment Manager
@Composable
fun ExperimentManagerScreen(viewModel: StudioViewModel) {
    val experiments by viewModel.experiments.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("experiment_manager_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader(title = "Experiment Manager (${experiments.size})", subtitle = "Compare hyperparameters, validation loss, accuracy, and F1 runs") }
        if (experiments.isEmpty()) {
            item { EmptyStatePanel(Icons.Filled.Science, "No experiments recorded", "Complete a training run in Training Center to log reproducible experiments.") }
        } else {
            items(experiments, key = { it.id }) { exp ->
                StudioCard {
                    Text(exp.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Best Acc: ${"%.2f".format(exp.bestAccuracy * 100)}% • Best ValLoss: ${"%.4f".format(exp.bestValLoss)} • F1: ${"%.3f".format(exp.bestF1)}", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                    Text("Hyperparams: ${exp.hyperparametersJson}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                }
            }
        }
    }
}
