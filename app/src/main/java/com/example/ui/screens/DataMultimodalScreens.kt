package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.multimodal.MultimodalEngines
import com.example.ui.StudioViewModel
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IceCyan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

// Screen 5: Dataset Manager
@Composable
fun DatasetManagerScreen(viewModel: StudioViewModel) {
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedDatasetId.collectAsStateWithLifecycle()
    val files by viewModel.selectedDatasetFiles.collectAsStateWithLifecycle()

    var newDatasetName by remember { mutableStateOf("Multimodal Corpus") }

    val multiFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importDatasetFiles(newDatasetName, uris)
    }

    val visualMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importDatasetFiles(newDatasetName, uris)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("dataset_manager_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Multimodal Dataset Engine",
                subtitle = "Streaming SAF/Photo Picker import, SHA-256 deduplication, metadata & 80/10/10 splitting"
            )
            StudioCard {
                OutlinedTextField(
                    value = newDatasetName,
                    onValueChange = { newDatasetName = it },
                    label = { Text("Dataset Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.createBenchmarkCsvDataset() },
                        modifier = Modifier.testTag("create_csv_dataset_btn")
                    ) {
                        Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create CSV Dataset")
                    }
                    FilledTonalButton(onClick = {
                        visualMediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    }) {
                        Icon(Icons.Filled.PermMedia, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Photo/Video Picker")
                    }
                    OutlinedButton(onClick = {
                        multiFilePicker.launch(arrayOf("*/*"))
                    }) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SAF Multi-File")
                    }
                }
            }
        }

        if (datasets.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Dataset,
                    title = "No datasets imported",
                    subtitle = "Create a local CSV benchmark dataset or import images, video, audio, 3D meshes, or CSV/JSONL via SAF."
                )
            }
        } else {
            items(datasets, key = { it.id }) { ds ->
                val isSelected = ds.id == selectedId
                StudioCard(accentBorder = if (isSelected) MaterialTheme.colorScheme.primary else null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.selectDataset(ds.id) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ds.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${ds.modality} • ${ds.totalFiles} files • ${ds.totalBytes / 1024} KB • v${ds.version}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = if (ds.isCleaned) "CLEANED" else "${ds.duplicateCount} DUP / ${ds.corruptCount} ERR",
                            color = if (ds.isCleaned) EmeraldSuccess else AmberWarning
                        )
                    }
                    if (isSelected) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.cleanSelectedDataset() }) {
                                Text("Clean & Split 80/10/10")
                            }
                        }
                    }
                }
            }
        }

        if (files.isNotEmpty()) {
            item {
                SectionHeader(title = "Dataset Files (${files.size})", subtitle = "SHA-256 verified records")
            }
            items(files.take(25), key = { it.id }) { f ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(f.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${f.modality} • ${f.splitBucket} • ${f.sizeBytes}B • ${f.metadataJson}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (f.isCorrupt) StatusPill("CORRUPT", CrimsonError)
                        else if (f.isDuplicate) StatusPill("DUP", AmberWarning)
                    }
                }
            }
        }
    }
}

// Screen 6: Multimodal Studio (Image / Video / Audio / 3D)
@Composable
fun MultimodalStudioScreen(viewModel: StudioViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Image AI", "Video AI", "Audio AI", "3D AI")

    val selectedBmp by viewModel.selectedImageBitmap.collectAsStateWithLifecycle()
    val embPreview by viewModel.imageEmbeddingPreview.collectAsStateWithLifecycle()
    val genBmp by viewModel.generatedBitmap.collectAsStateWithLifecycle()
    val videoFrames by viewModel.videoFrames.collectAsStateWithLifecycle()
    val audioReport by viewModel.audioReport.collectAsStateWithLifecycle()
    val mesh3D by viewModel.activeMesh3D.collectAsStateWithLifecycle()
    val aiResponse by viewModel.aiResponseText.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.loadImageFromUri(uri)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.extractVideoFramesFromUri(uri)
    }
    val objPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadMesh3D(uri)
    }

    var micPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micPermissionGranted = granted
    }

    Column(modifier = Modifier.fillMaxSize().testTag("multimodal_studio_screen")) {
        TabRow(selectedTabIndex = activeTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(selected = activeTab == idx, onClick = { activeTab = idx }, text = { Text(title, maxLines = 1) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> {
                    // IMAGE AI ENGINE
                    item {
                        var imagePrompt by remember { mutableStateOf("Identify objects, composition, and visual features in this image.") }
                        var genPrompt by remember { mutableStateOf("Futuristic neural network tensor chip glowing cyan on matte black obsidian") }
                        StudioCard {
                            Text("Image Understanding, Enhancement & Embeddings", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                Button(onClick = {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) { Text("Pick Image") }
                                OutlinedButton(onClick = { viewModel.enhanceSelectedImage("HIGH_CONTRAST") }, enabled = selectedBmp != null) { Text("Contrast+") }
                                OutlinedButton(onClick = { viewModel.enhanceSelectedImage("GRAYSCALE") }, enabled = selectedBmp != null) { Text("Grayscale") }
                                OutlinedButton(onClick = { viewModel.enhanceSelectedImage("NORMALIZE_BLUE") }, enabled = selectedBmp != null) { Text("Blue Norm") }
                            }
                            selectedBmp?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Selected Studio Image",
                                    modifier = Modifier.fillMaxWidth().height(190.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Text("RGB Histogram Embedding: [$embPreview]", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                            }
                            OutlinedTextField(value = imagePrompt, onValueChange = { imagePrompt = it }, label = { Text("Vision Prompt") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = { viewModel.analyzeImageWithGemini(imagePrompt) }, enabled = !isAiBusy && selectedBmp != null, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isAiBusy) "Analyzing..." else "Analyze Image with Gemini Vision")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        StudioCard {
                            Text("Image Generation (Gemini Nano Banana)", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(value = genPrompt, onValueChange = { genPrompt = it }, label = { Text("Generation Prompt") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = { viewModel.generateImageWithGemini(genPrompt) }, enabled = !isAiBusy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isAiBusy) "Generating..." else "Generate Image")
                            }
                            genBmp?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Generated AI Image",
                                    modifier = Modifier.fillMaxWidth().height(200.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }
                1 -> {
                    // VIDEO AI ENGINE
                    item {
                        StudioCard {
                            Text("Video Frame Extraction & Temporal Understanding", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                }) { Text("Pick Video") }
                                OutlinedButton(onClick = { viewModel.summarizeVideoFramesWithGemini() }, enabled = videoFrames.isNotEmpty() && !isAiBusy) {
                                    Text("Summarize Actions")
                                }
                            }
                            if (videoFrames.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(videoFrames) { frame ->
                                        Image(
                                            bitmap = frame.asImageBitmap(),
                                            contentDescription = "Extracted Video Keyframe",
                                            modifier = Modifier.size(140.dp, 90.dp),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            } else {
                                Text("Select a video to extract temporal keyframes via MediaMetadataRetriever.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                2 -> {
                    // AUDIO AI ENGINE
                    item {
                        var ttsText by remember { mutableStateOf("Neural AI Studio audio inference pipeline ready.") }
                        var ttsStatus by remember { mutableStateOf("") }
                        var isRecording by remember { mutableStateOf(false) }

                        StudioCard {
                            Text("Audio Capture, Spectral DSP & Offline TTS", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                Button(
                                    onClick = {
                                        if (!micPermissionGranted) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else if (!isRecording) {
                                            isRecording = true
                                            scope.launch(Dispatchers.IO) {
                                                @SuppressLint("MissingPermission")
                                                val minBuf = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
                                                @SuppressLint("MissingPermission")
                                                val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
                                                val samples = ShortArray(16000)
                                                runCatching {
                                                    recorder.startRecording()
                                                    recorder.read(samples, 0, samples.size)
                                                    recorder.stop()
                                                    recorder.release()
                                                    val gated = MultimodalEngines.applyNoiseGate(samples)
                                                    viewModel.analyzePcmBuffer(gated)
                                                }
                                                isRecording = false
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (!micPermissionGranted) "Grant Mic Permission" else if (isRecording) "Sampling 1s..." else "Sample Live Mic (1s)")
                                }
                            }
                            audioReport?.let { rep ->
                                Text("Samples: ${rep.sampleCount} • RMS Energy: ${"%.4f".format(rep.rmsEnergy)} • Peak: ${"%.4f".format(rep.peakAmplitude)} • ZCR: ${"%.3f".format(rep.zeroCrossingRate)}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                                Canvas(modifier = Modifier.fillMaxWidth().height(72.dp).background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small).padding(6.dp)) {
                                    val barW = (size.width / rep.waveformPreview.size.coerceAtLeast(1)).coerceAtLeast(2f)
                                    rep.waveformPreview.forEachIndexed { idx, amp ->
                                        val bh = (amp * size.height).coerceAtLeast(4f)
                                        val x = idx * barW
                                        drawLine(IceCyan, Offset(x, size.height / 2f - bh / 2f), Offset(x, size.height / 2f + bh / 2f), strokeWidth = barW * 0.65f)
                                    }
                                }
                            }
                            OutlinedTextField(value = ttsText, onValueChange = { ttsText = it }, label = { Text("Offline TTS Prompt") }, modifier = Modifier.fillMaxWidth())
                            OutlinedButton(onClick = { MultimodalEngines.speakOfflineTts(context, ttsText) { ttsStatus = it } }) {
                                Text("Speak Offline (Android TTS)")
                            }
                            if (ttsStatus.isNotBlank()) Text(ttsStatus, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                3 -> {
                    // 3D AI ENGINE + INTERACTIVE WIREFRAME VIEWER
                    item {
                        var rotY by remember { mutableFloatStateOf(0.5f) }
                        var rotX by remember { mutableFloatStateOf(0.35f) }
                        var zoom3d by remember { mutableFloatStateOf(1.0f) }
                        var wireframe by remember { mutableStateOf(true) }

                        StudioCard {
                            Text("Native 3D Mesh Viewer & Point Cloud Inspector", style = MaterialTheme.typography.titleMedium)
                            Text("${mesh3D.name} • Vertices: ${mesh3D.vertexCount} • Faces: ${mesh3D.faceCount}", style = MaterialTheme.typography.labelMedium, color = IceCyan)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                FilterChip(selected = mesh3D.name.contains("Octahedron"), onClick = { viewModel.loadMesh3D(null, "Octahedron") }, label = { Text("Octahedron") })
                                FilterChip(selected = mesh3D.name.contains("Lattice"), onClick = { viewModel.loadMesh3D(null, "Tensor Grid") }, label = { Text("Tensor Lattice") })
                                FilterChip(selected = mesh3D.name.contains("Cube"), onClick = { viewModel.loadMesh3D(null, "Cube") }, label = { Text("Cube") })
                                FilterChip(selected = wireframe, onClick = { wireframe = !wireframe }, label = { Text(if (wireframe) "Wireframe" else "Point Cloud") })
                                OutlinedButton(onClick = { objPicker.launch(arrayOf("*/*")) }) { Text("Import .OBJ") }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(250.dp)
                                    .background(Color(0xFF05070B), MaterialTheme.shapes.medium)
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            rotY += drag.x * 0.01f
                                            rotX += drag.y * 0.01f
                                        }
                                    }
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val scale = minOf(size.width, size.height) * 0.34f * zoom3d
                                    val cyCos = cos(rotY); val cySin = sin(rotY)
                                    val cxCos = cos(rotX); val cxSin = sin(rotX)

                                    val projected = mesh3D.vertices.map { v ->
                                        val x1 = v[0] * cyCos - v[2] * cySin
                                        val z1 = v[0] * cySin + v[2] * cyCos
                                        val y2 = v[1] * cxCos - z1 * cxSin
                                        val z2 = v[1] * cxSin + z1 * cxCos
                                        val persp = 2.4f / (2.4f - z2 * 0.6f).coerceAtLeast(0.5f)
                                        Offset(cx + x1 * scale * persp, cy + y2 * scale * persp)
                                    }

                                    if (wireframe) {
                                        mesh3D.edges.forEach { (a, b) ->
                                            if (a in projected.indices && b in projected.indices) {
                                                drawLine(Color(0xFF38BDF8), projected[a], projected[b], strokeWidth = 2.4f)
                                            }
                                        }
                                    }
                                    projected.forEach { p ->
                                        drawCircle(Color(0xFF2F81F7), radius = if (wireframe) 4.5f else 6.5f, center = p)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Zoom", style = MaterialTheme.typography.labelSmall)
                                Slider(value = zoom3d, onValueChange = { zoom3d = it }, valueRange = 0.5f..2.2f, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (aiResponse.isNotBlank()) {
                item {
                    StudioCard(accentBorder = IceCyan) {
                        Text("Multimodal AI Output", style = MaterialTheme.typography.titleSmall, color = IceCyan)
                        Text(aiResponse, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
