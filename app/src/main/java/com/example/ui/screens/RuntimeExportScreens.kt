package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.example.engine.export.ModelExportEngine
import com.example.ui.StudioViewModel
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.navigation.StudioScreen
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IceCyan

// Screen 19: Local AI Studio
@Composable
fun LocalAiStudioScreen(
    viewModel: StudioViewModel,
    onNavigate: (StudioScreen) -> Unit
) {
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val aiText by viewModel.aiResponseText.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()

    var chatPrompt by remember { mutableStateOf("") }
    val importModelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLocalModel(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("local_ai_studio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Local AI Studio",
                subtitle = "Manage GGUF, ONNX, LiteRT, ExecuTorch & .nasm models on device",
                trailing = {
                    Button(onClick = { importModelLauncher.launch(arrayOf("*/*")) }) {
                        Text("+ Import Model")
                    }
                }
            )
        }

        if (localModels.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.DeveloperBoard,
                    title = "No local model files yet",
                    subtitle = "Train a model in Training Center, download from Hugging Face Hub, or import a .gguf / .onnx / .tflite / .pte file."
                )
            }
        } else {
            items(localModels, key = { it.id }) { lm ->
                StudioCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lm.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${lm.format} • ${lm.quantization} • ${lm.sizeBytes / 1024} KB • Est RAM ${lm.estimatedRamMb} MB", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                        }
                        StatusPill(lm.supportedAcceleration, EmeraldSuccess)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            viewModel.loadIntoAndroidRuntime(lm, "CPU")
                            onNavigate(StudioScreen.ANDROID_AI_RUNTIME)
                        }) { Text("Load in Runtime") }
                    }
                }
            }
        }

        item {
            StudioCard {
                Text("AI Engineering Chat Assistant", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = chatPrompt,
                    onValueChange = { chatPrompt = it },
                    label = { Text("Ask about quantization, ONNX ops, or architecture sizing...") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Button(
                    onClick = { if (chatPrompt.isNotBlank()) viewModel.runLocalTextInferenceWithGemini(chatPrompt) },
                    enabled = !isAiBusy && chatPrompt.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isAiBusy) "Streaming..." else "Send Prompt") }
                if (aiText.isNotBlank()) {
                    Text(aiText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// Screen 20: Model Optimization
@Composable
fun ModelOptimizationScreen(viewModel: StudioViewModel) {
    val models by viewModel.models.collectAsStateWithLifecycle()
    val optResult by viewModel.lastOptimization.collectAsStateWithLifecycle()

    var selectedModelIdx by remember { mutableIntStateOf(0) }
    var selectedTech by remember { mutableStateOf("INT8") }
    val techniques = listOf("FP16", "INT8", "INT4", "PRUNING_30", "DYNAMIC_FUSION")

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("model_optimization_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Model Optimization Center", subtitle = "INT8/INT4 quantization, FP16 conversion, magnitude pruning & error analysis")
            StudioCard {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.forEachIndexed { idx, m -> FilterChip(selected = selectedModelIdx == idx, onClick = { selectedModelIdx = idx }, label = { Text(m.name) }) }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    techniques.forEach { t -> FilterChip(selected = selectedTech == t, onClick = { selectedTech = t }, label = { Text(t) }) }
                }
                Button(
                    onClick = {
                        models.getOrNull(selectedModelIdx)?.let { viewModel.optimizeModelWeights(it, selectedTech) }
                    },
                    enabled = models.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("run_optimization_btn")
                ) { Text("Run Optimization Pass") }
            }
        }

        optResult?.let { res ->
            item {
                StudioCard(accentBorder = EmeraldSuccess) {
                    Text("Optimization Comparison (${res.technique})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Original Size: ${res.originalBytes} bytes -> Optimized: ${res.optimizedBytes} bytes", style = MaterialTheme.typography.labelMedium, color = IceCyan)
                    Text("Compression Ratio: ${"%.2f".format(res.compressionRatio)}x • Quantization MSE: ${"%.6f".format(res.quantizationMse)} • Pruned Weights: ${res.prunedZeroCount}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// Screen 21: Model Export Center
@Composable
fun ModelExportCenterScreen(viewModel: StudioViewModel) {
    val models by viewModel.models.collectAsStateWithLifecycle()
    val exports by viewModel.modelExports.collectAsStateWithLifecycle()

    var selectedModelIdx by remember { mutableIntStateOf(0) }
    val selectedModel = models.getOrNull(selectedModelIdx)
    val compatibleFormats = remember(selectedModel) {
        selectedModel?.let { ModelExportEngine.compatibleFormatsForModel(it) } ?: listOf("ONNX", "LITERT", "SAFETENSORS")
    }
    var selectedFormat by remember(compatibleFormats) { mutableStateOf(compatibleFormats.first()) }
    var selectedQuant by remember { mutableStateOf("INT8") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("model_export_center_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Android Model Export Center", subtitle = "Architecture-validated ONNX, LiteRT, ExecuTorch, GGUF & Safetensors export")
            StudioCard {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.forEachIndexed { idx, m -> FilterChip(selected = selectedModelIdx == idx, onClick = { selectedModelIdx = idx }, label = { Text(m.name) }) }
                }
                Text("Compatible Formats for Selected Architecture", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    compatibleFormats.forEach { fmt -> FilterChip(selected = selectedFormat == fmt, onClick = { selectedFormat = fmt }, label = { Text(fmt) }) }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FP32", "FP16", "INT8", "INT4").forEach { q -> FilterChip(selected = selectedQuant == q, onClick = { selectedQuant = q }, label = { Text(q) }) }
                }
                Button(
                    onClick = {
                        if (selectedModel != null) viewModel.exportModelToFormat(selectedModel, selectedFormat, selectedQuant)
                    },
                    enabled = selectedModel != null,
                    modifier = Modifier.fillMaxWidth().testTag("export_model_btn")
                ) { Text("Export & Verify SHA-256") }
            }
        }

        if (exports.isEmpty()) {
            item { EmptyStatePanel(Icons.Filled.UploadFile, "No exported artifacts yet", "Select a model and compatible target format above to generate verified model files.") }
        } else {
            items(exports, key = { it.id }) { exp ->
                StudioCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${exp.modelName} (${exp.format})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        StatusPill(if (exp.isVerified) "VERIFIED" else "FAILED", if (exp.isVerified) EmeraldSuccess else MaterialTheme.colorScheme.error)
                    }
                    Text("${exp.quantization} • ${exp.sizeBytes} bytes • SHA ${exp.sha256.take(16)}...", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                    Text(exp.conversionLog, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// Screen 22: Android AI Runtime
@Composable
fun AndroidAiRuntimeScreen(viewModel: StudioViewModel) {
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val loadedModel by viewModel.loadedRuntimeModel.collectAsStateWithLifecycle()
    val runtimeResult by viewModel.runtimeResult.collectAsStateWithLifecycle()
    val telemetry by viewModel.systemTelemetry.collectAsStateWithLifecycle()

    var delegate by remember { mutableStateOf("CPU") }
    var inputCsv by remember { mutableStateOf("0.7, 0.4, -0.3, 1.0") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("android_ai_runtime_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Android AI Runtime", subtitle = "On-device model session execution • NNAPI Supported: ${telemetry.nnapiSupported}")
            StudioCard {
                Text("Hardware Delegate", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CPU", "NNAPI", "GPU_VULKAN").forEach { d ->
                        FilterChip(selected = delegate == d, onClick = { delegate = d }, label = { Text(d) })
                    }
                }
                Text("Available Local Sessions (${localModels.size})", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    localModels.forEach { lm ->
                        FilterChip(
                            selected = loadedModel?.id == lm.id,
                            onClick = { viewModel.loadIntoAndroidRuntime(lm, delegate) },
                            label = { Text("${lm.name} (${lm.format})") }
                        )
                    }
                }
                if (loadedModel != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusPill("SESSION ACTIVE: ${loadedModel!!.name}", EmeraldSuccess)
                        TextButton(onClick = { viewModel.unloadAndroidRuntime() }) { Text("Unload") }
                    }
                }
                OutlinedTextField(value = inputCsv, onValueChange = { inputCsv = it }, label = { Text("Input Tensor Vector (CSV)") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.runAndroidRuntimeInference(inputCsv) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Run Offline Inference")
                }
                runtimeResult?.let { res ->
                    Text(res.outputSummary, style = MaterialTheme.typography.labelMedium, color = IceCyan)
                    Text("Delegate: ${res.delegateUsed} • Latency: ${res.latencyMs} ms • Heap: ${telemetry.appHeapUsedMb} MB", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
