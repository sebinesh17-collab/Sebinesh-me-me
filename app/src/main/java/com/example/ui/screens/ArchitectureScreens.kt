package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.example.engine.transformer.TransformerEngine
import com.example.ui.StudioViewModel
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.navigation.StudioScreen
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IceCyan
import com.example.ui.theme.PurpleNode

// Screen 3: Transformer Studio
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransformerStudioScreen(viewModel: StudioViewModel) {
    var archName by remember { mutableStateOf("Mobile-RoPE-Transformer") }
    var selectedKind by remember { mutableStateOf(TransformerEngine.architectureKinds.first()) }
    var hiddenDim by remember { mutableIntStateOf(512) }
    var numLayers by remember { mutableIntStateOf(8) }
    var numHeads by remember { mutableIntStateOf(8) }
    var vocabSize by remember { mutableIntStateOf(32000) }
    var contextLength by remember { mutableIntStateOf(2048) }
    var ffnDim by remember { mutableIntStateOf(1536) }
    var activation by remember { mutableStateOf("SwiGLU") }
    var normType by remember { mutableStateOf("RMSNorm") }
    var attentionType by remember { mutableStateOf(TransformerEngine.attentionMechanisms[1]) }
    var positionalEncoding by remember { mutableStateOf("RoPE") }
    var precision by remember { mutableStateOf("INT8") }
    var isMoe by remember { mutableStateOf(false) }
    var expertCount by remember { mutableIntStateOf(4) }

    val budget = remember(hiddenDim, numLayers, numHeads, vocabSize, contextLength, ffnDim, precision, isMoe, expertCount) {
        TransformerEngine.estimateBudget(
            hiddenDim, numLayers, numHeads, vocabSize, contextLength, ffnDim, precision, isMoe, expertCount
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("transformer_studio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Transformer Engineering Studio",
                subtitle = "Configure attention blocks, MoE routing, RoPE, KV-cache & mobile RAM limits"
            )
        }

        // Live Parameter & Memory Budget Card
        item {
            StudioCard(accentBorder = if (budget.mobileCompatible) EmeraldSuccess else AmberWarning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Estimated Parameters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(budget.totalParamsFormatted, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    StatusPill(
                        text = if (budget.mobileCompatible) "MOBILE READY" else "REMOTE GPU REC.",
                        color = if (budget.mobileCompatible) EmeraldSuccess else AmberWarning
                    )
                }
                Text(
                    "Weights: ${budget.weightsMb} MB • KV Cache: ${budget.kvCacheMb} MB • Total RAM: ${budget.totalRuntimeMb} MB",
                    style = MaterialTheme.typography.labelMedium,
                    color = IceCyan
                )
                Text(budget.recommendation, style = MaterialTheme.typography.bodySmall)
                budget.validationWarnings.forEach { warn ->
                    Text("Warning: $warn", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Layer Stack Visualizer
        item {
            StudioCard {
                Text("Architecture Topology Preview", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val stack = listOf("Tokenizer ($vocabSize)", "Embed ($hiddenDim)", "$positionalEncoding", "${numLayers}x [$normType -> $attentionType -> ${if (isMoe) "MoE($expertCount)" else activation}]", "LM Head")
                    stack.forEachIndexed { idx, block ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = PurpleNode.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, PurpleNode.copy(alpha = 0.5f))
                        ) {
                            Text(block, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                        if (idx < stack.lastIndex) Text("->", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Configuration Controls
        item {
            StudioCard {
                OutlinedTextField(value = archName, onValueChange = { archName = it }, label = { Text("Architecture Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("Architecture Family", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransformerEngine.architectureKinds.forEach { k ->
                        FilterChip(
                            selected = selectedKind == k,
                            onClick = {
                                selectedKind = k
                                isMoe = "Mixture of Experts" in k
                            },
                            label = { Text(k.substringBefore(" (")) }
                        )
                    }
                }

                Text("Hidden Dim: $hiddenDim  |  Layers: $numLayers  |  Heads: $numHeads", style = MaterialTheme.typography.labelMedium)
                Slider(value = hiddenDim.toFloat(), onValueChange = { hiddenDim = (it.toInt() / 64) * 64 }, valueRange = 128f..2048f)
                Slider(value = numLayers.toFloat(), onValueChange = { numLayers = it.toInt().coerceAtLeast(1) }, valueRange = 1f..32f)
                Slider(value = numHeads.toFloat(), onValueChange = { numHeads = it.toInt().coerceAtLeast(1) }, valueRange = 1f..32f)

                Text("Context Length: $contextLength  |  FFN Dim: $ffnDim", style = MaterialTheme.typography.labelMedium)
                Slider(value = contextLength.toFloat(), onValueChange = { contextLength = (it.toInt() / 256) * 256 }, valueRange = 256f..16384f)
                Slider(value = ffnDim.toFloat(), onValueChange = { ffnDim = (it.toInt() / 128) * 128 }, valueRange = 256f..8192f)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Mixture of Experts (MoE)", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = isMoe, onCheckedChange = { isMoe = it })
                }
                if (isMoe) {
                    Text("Routed Experts: $expertCount", style = MaterialTheme.typography.labelMedium)
                    Slider(value = expertCount.toFloat(), onValueChange = { expertCount = it.toInt().coerceAtLeast(2) }, valueRange = 2f..16f)
                }

                Text("Precision & Quantization", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransformerEngine.precisions.forEach { p ->
                        FilterChip(selected = precision == p, onClick = { precision = p }, label = { Text(p) })
                    }
                }

                Text("Attention Mechanism", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransformerEngine.attentionMechanisms.forEach { a ->
                        FilterChip(selected = attentionType == a, onClick = { attentionType = a }, label = { Text(a) })
                    }
                }

                Button(
                    onClick = {
                        viewModel.saveTransformerArchitecture(
                            archName, selectedKind, hiddenDim, numLayers, numHeads, vocabSize,
                            contextLength, ffnDim, activation, normType, attentionType,
                            positionalEncoding, precision, precision, isMoe, expertCount
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("save_transformer_btn")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Transformer to Model Library")
                }
            }
        }
    }
}

// Screen 4: AI Model Creator
@Composable
fun ModelCreatorScreen(
    viewModel: StudioViewModel,
    onNavigate: (StudioScreen) -> Unit
) {
    val modelTypes = listOf(
        "Language Model", "Small Language Model", "Chat Model", "Code Model",
        "Translation Model", "Classification Model", "Vision Model", "Image Model",
        "Video Model", "Audio Model", "Multimodal Model", "Embedding Model",
        "Recommendation Model", "3D Model"
    )
    val buildModes = listOf("FROM_SCRATCH", "PRETRAINED", "FINE_TUNE", "LORA", "QLORA", "ADAPTER", "DISTILLATION")

    var modelName by remember { mutableStateOf("EdgeClassifier-Pro") }
    var selectedType by remember { mutableStateOf("Classification Model") }
    var selectedMode by remember { mutableStateOf("FROM_SCRATCH") }
    var precision by remember { mutableStateOf("FP32") }
    var paramEstimate by remember { mutableStateOf("18432") }
    var loraRank by remember { mutableStateOf("16") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("model_creator_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "AI Model Creator",
                subtitle = "Create architectures from scratch, configure LoRA/QLoRA fine-tuning, or distillation"
            )
        }
        item {
            StudioCard {
                OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Model Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                Text("Model Modality / Category", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    modelTypes.forEach { t ->
                        FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(t) })
                    }
                }

                Text("Creation / Adaptation Pipeline", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    buildModes.forEach { m ->
                        FilterChip(selected = selectedMode == m, onClick = { selectedMode = m }, label = { Text(m) })
                    }
                }

                if (selectedMode == "LORA" || selectedMode == "QLORA") {
                    OutlinedTextField(value = loraRank, onValueChange = { loraRank = it }, label = { Text("LoRA Rank (r)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }

                OutlinedTextField(value = paramEstimate, onValueChange = { paramEstimate = it }, label = { Text("Target Parameter Count") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FP32", "FP16", "INT8", "INT4").forEach { p ->
                        FilterChip(selected = precision == p, onClick = { precision = p }, label = { Text(p) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val params = paramEstimate.toLongOrNull()?.coerceAtLeast(64L) ?: 18_432L
                            val cfg = """{"mode":"$selectedMode","loraRank":${loraRank.toIntOrNull() ?: 16},"precision":"$precision"}"""
                            viewModel.createModel(modelName, selectedType, selectedType, selectedMode, params, precision, cfg)
                        },
                        modifier = Modifier.weight(1f).testTag("create_model_btn")
                    ) {
                        Text("Create Model")
                    }
                    OutlinedButton(onClick = { onNavigate(StudioScreen.MODEL_LIBRARY) }) {
                        Text("View Library")
                    }
                }
            }
        }
    }
}

// Screen 9: Model Library
@Composable
fun ModelLibraryScreen(
    viewModel: StudioViewModel,
    onNavigate: (StudioScreen) -> Unit
) {
    val models by viewModel.models.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("model_library_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Model Library (${models.size})",
                subtitle = "Manage custom, fine-tuned, and transformer models",
                trailing = {
                    FilledTonalButton(onClick = { onNavigate(StudioScreen.AI_MODEL_CREATOR) }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        }
        if (models.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Hub,
                    title = "No models yet",
                    subtitle = "Create a model in AI Model Creator or Transformer Studio."
                )
            }
        } else {
            items(models, key = { it.id }) { m ->
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${m.modelType} • ${m.buildMode} • ${m.precision}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(
                            text = if (m.isTrained) "TRAINED" else "CONFIG",
                            color = if (m.isTrained) EmeraldSuccess else IceCyan
                        )
                    }
                    Text(
                        "Parameters: ${m.parameterCount}" + (m.weightsPath?.let { " • Weights attached" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onNavigate(StudioScreen.TRAINING_CENTER) }) { Text("Train") }
                        OutlinedButton(onClick = { onNavigate(StudioScreen.MODEL_OPTIMIZATION) }) { Text("Optimize") }
                        OutlinedButton(onClick = { onNavigate(StudioScreen.MODEL_EXPORT_CENTER) }) { Text("Export") }
                    }
                }
            }
        }
    }
}
