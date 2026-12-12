package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.database.NeuralNodeEntity
import com.example.core.database.NodeConnectionEntity
import com.example.engine.neural.NodeCatalog
import com.example.ui.StudioViewModel
import com.example.ui.theme.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun categoryAccent(category: String): Color = when (category) {
    "INPUT" -> EmeraldSuccess
    "NEURAL" -> ElectricBlue
    "TRANSFORMER" -> PurpleNode
    "MULTIMODAL" -> IceCyan
    "TRAINING" -> AmberWarning
    "AGENT" -> Color(0xFFF472B6)
    "OUTPUT" -> Color(0xFF38BDF8)
    else -> IceCyan
}

private fun sampleCubicPoint(p0: Offset, p1: Offset, p2: Offset, p3: Offset, t: Float): Offset {
    val u = 1f - t
    val tt = t * t
    val uu = u * u
    val uuu = uu * u
    val ttt = tt * t
    return Offset(
        x = uuu * p0.x + 3f * uu * t * p1.x + 3f * u * tt * p2.x + ttt * p3.x,
        y = uuu * p0.y + 3f * uu * t * p1.y + 3f * u * tt * p2.y + ttt * p3.y
    )
}

private fun distanceToBezierPx(tap: Offset, p0: Offset, p1: Offset, p2: Offset, p3: Offset): Float {
    var best = Float.MAX_VALUE
    val steps = 22
    for (i in 0..steps) {
        val pt = sampleCubicPoint(p0, p1, p2, p3, i / steps.toFloat())
        val d = hypot(tap.x - pt.x, tap.y - pt.y)
        if (d < best) best = d
    }
    return best
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeBuilderScreen(viewModel: StudioViewModel) {
    val nodes by viewModel.graphNodes.collectAsStateWithLifecycle()
    val connections by viewModel.graphConnections.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val validation by viewModel.graphValidation.collectAsStateWithLifecycle()
    val forwardResult by viewModel.forwardPassResult.collectAsStateWithLifecycle()

    var panOffset by remember { mutableStateOf(Offset(24f, 40f)) }
    var zoom by remember { mutableFloatStateOf(0.92f) }
    var snapToGrid by remember { mutableStateOf(true) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedNodeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedConnectionId by remember { mutableStateOf<String?>(null) }

    // Wiring states: supports both direct finger drag-from-port AND tap-port-to-port
    var connectSourceId by remember { mutableStateOf<String?>(null) }
    var draggingWireSourceId by remember { mutableStateOf<String?>(null) }
    var draggingWireEndCanvas by remember { mutableStateOf<Offset?>(null) }
    var rawWireEndCanvas by remember { mutableStateOf<Offset?>(null) }
    var hoveredTargetNodeId by remember { mutableStateOf<String?>(null) }

    // 120fps local visual state maps so drags never jitter or fight Room DB emissions
    val livePositions = remember { mutableStateMapOf<String, Offset>() }
    val liveSizes = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    var activeDragNodeId by remember { mutableStateOf<String?>(null) }
    var activeResizeNodeId by remember { mutableStateOf<String?>(null) }
    var canvasViewportSize by remember { mutableStateOf(IntSize(1080, 1200)) }

    var showNodeLibrary by remember { mutableStateOf(false) }
    var inspectedNode by remember { mutableStateOf<NeuralNodeEntity?>(null) }
    var showDebugSheet by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var showPresetsMenu by remember { mutableStateOf(false) }
    var groupNameInput by remember { mutableStateOf("Attention Block") }

    val density = LocalDensity.current
    val pxPerCanvasUnit = density.density * zoom
    val textMeasurer: TextMeasurer = rememberTextMeasurer()

    // Sync Room changes into live maps without overwriting nodes currently mid-drag/resize
    LaunchedEffect(nodes) {
        val currentIds = nodes.map { it.id }.toSet()
        livePositions.keys.toList().filter { it !in currentIds }.forEach { livePositions.remove(it) }
        liveSizes.keys.toList().filter { it !in currentIds }.forEach { liveSizes.remove(it) }
        nodes.forEach { node ->
            if (node.id != activeDragNodeId) {
                livePositions[node.id] = Offset(node.posX, node.posY)
            }
            if (node.id != activeResizeNodeId) {
                liveSizes[node.id] = node.width to node.height
            }
        }
    }

    fun getNodePos(node: NeuralNodeEntity): Offset = livePositions[node.id] ?: Offset(node.posX, node.posY)
    fun getNodeSize(node: NeuralNodeEntity): Pair<Float, Float> = liveSizes[node.id] ?: (node.width to node.height)

    fun fitGraphToViewport() {
        if (nodes.isEmpty() || canvasViewportSize.width <= 0 || canvasViewportSize.height <= 0) return
        val minX = nodes.minOf { getNodePos(it).x }
        val minY = nodes.minOf { getNodePos(it).y }
        val maxX = nodes.maxOf { getNodePos(it).x + getNodeSize(it).first }
        val maxY = nodes.maxOf { getNodePos(it).y + getNodeSize(it).second }
        val graphW = (maxX - minX).coerceAtLeast(220f)
        val graphH = (maxY - minY).coerceAtLeast(140f)
        val availW = (canvasViewportSize.width / density.density) * 0.86f
        val availH = (canvasViewportSize.height / density.density) * 0.78f
        val nextZoom = min(availW / graphW, availH / graphH).coerceIn(0.38f, 1.35f)
        val nextPxPerUnit = density.density * nextZoom
        val centerGraphX = (minX + maxX) / 2f
        val centerGraphY = (minY + maxY) / 2f
        zoom = nextZoom
        panOffset = Offset(
            x = canvasViewportSize.width / 2f - centerGraphX * nextPxPerUnit,
            y = canvasViewportSize.height / 2f - centerGraphY * nextPxPerUnit
        )
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importGraphFromUri(uri)
    }

    // Animated phase for glowing data particles along neural wires
    val infiniteTransition = rememberInfiniteTransition(label = "neural_flow_pulse")
    val flowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flow_phase"
    )
    val portPulse by infiniteTransition.animateFloat(
        initialValue = 0.75f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "port_pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("node_builder_screen")
    ) {
        // Primary Engineering Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = { showNodeLibrary = true },
                        modifier = Modifier.testTag("add_node_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add Node", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Node")
                    }

                    Box {
                        OutlinedButton(onClick = { showPresetsMenu = true }) {
                            Icon(Icons.Filled.Hub, contentDescription = "Load Preset", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Presets")
                        }
                        DropdownMenu(expanded = showPresetsMenu, onDismissRequest = { showPresetsMenu = false }) {
                            listOf("Transformer Block", "CNN Vision", "Multimodal Fusion", "NanoDense Starter").forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset) },
                                    leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showPresetsMenu = false
                                        selectedNodeIds = emptySet()
                                        selectedConnectionId = null
                                        connectSourceId = null
                                        viewModel.loadPresetGraph(preset)
                                    }
                                )
                            }
                        }
                    }

                    IconButton(onClick = { viewModel.undoGraph() }, enabled = canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { viewModel.redoGraph() }, enabled = canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { zoom = (zoom + 0.15f).coerceAtMost(2.2f) }) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In")
                    }
                    IconButton(onClick = { zoom = (zoom - 0.15f).coerceAtLeast(0.35f) }) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out")
                    }
                    IconButton(onClick = { fitGraphToViewport() }) {
                        Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Fit Graph")
                    }
                    FilterChip(
                        selected = snapToGrid,
                        onClick = { snapToGrid = !snapToGrid },
                        label = { Text("Snap") }
                    )
                    FilterChip(
                        selected = multiSelectMode,
                        onClick = {
                            multiSelectMode = !multiSelectMode
                            if (!multiSelectMode && selectedNodeIds.size > 1) {
                                selectedNodeIds = setOf(selectedNodeIds.first())
                            }
                        },
                        label = { Text("Multi (${selectedNodeIds.size})") }
                    )
                    OutlinedButton(onClick = { viewModel.autoLayoutGraph(snapToGrid) }) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = "Auto Layout", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Layout")
                    }
                    OutlinedButton(
                        onClick = { viewModel.validateActiveGraph() },
                        modifier = Modifier.testTag("validate_graph_btn")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = "Validate", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Validate")
                    }
                    Button(
                        onClick = {
                            viewModel.runGraphForwardPass("0.5, -0.25, 0.8, 0.1")
                            showDebugSheet = true
                        },
                        modifier = Modifier.testTag("run_graph_btn")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Run Forward Pass", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Execute")
                    }
                    IconButton(onClick = { viewModel.exportGraphJsonFile() }) {
                        Icon(Icons.Filled.Save, contentDescription = "Export Graph JSON")
                    }
                    IconButton(onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/*")) }) {
                        Icon(Icons.Filled.FileOpen, contentDescription = "Import Graph JSON")
                    }
                }

                // Contextual Selection Action Bar
                AnimatedVisibility(visible = selectedNodeIds.isNotEmpty() || selectedConnectionId != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedConnectionId != null) {
                            val wire = connections.firstOrNull { it.id == selectedConnectionId }
                            if (wire != null) {
                                val srcLbl = nodes.firstOrNull { it.id == wire.sourceNodeId }?.label ?: "Source"
                                val dstLbl = nodes.firstOrNull { it.id == wire.targetNodeId }?.label ?: "Target"
                                Surface(
                                    color = IceCyan.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        "Wire: $srcLbl -> $dstLbl (${wire.tensorShape})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = IceCyan,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                TextButton(onClick = {
                                    viewModel.disconnectConnection(wire.id)
                                    selectedConnectionId = null
                                }) {
                                    Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = CrimsonError)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Disconnect Wire", color = CrimsonError)
                                }
                            }
                        }

                        if (selectedNodeIds.isNotEmpty()) {
                            Text(
                                "${selectedNodeIds.size} selected",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (selectedNodeIds.size == 1) {
                                val single = nodes.firstOrNull { it.id == selectedNodeIds.first() }
                                if (single != null) {
                                    TextButton(onClick = { inspectedNode = single }) { Text("Properties") }
                                    TextButton(onClick = {
                                        connectSourceId = if (connectSourceId == single.id) null else single.id
                                    }) {
                                        Text(if (connectSourceId == single.id) "Cancel Wire" else "Wire Output ->")
                                    }
                                    TextButton(onClick = { viewModel.duplicateNode(single) }) { Text("Duplicate") }
                                }
                            } else {
                                TextButton(onClick = { showGroupDialog = true }) { Text("Group Selected") }
                            }
                            TextButton(onClick = {
                                viewModel.deleteSelectedNodes(selectedNodeIds)
                                selectedNodeIds = emptySet()
                            }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // Validation / Active Wiring Banner
        val activeWireMsg = when {
            draggingWireSourceId != null -> "Drop onto any node's left Input Port to connect"
            connectSourceId != null -> "Tap any target Input Port (or node) to complete wire"
            else -> null
        }
        if (activeWireMsg != null) {
            Surface(color = IceCyan.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(activeWireMsg, style = MaterialTheme.typography.labelMedium, color = IceCyan)
                    if (connectSourceId != null) {
                        Text(
                            "Cancel",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonError,
                            modifier = Modifier.clickable { connectSourceId = null }
                        )
                    }
                }
            }
        } else if (validation != null) {
            val valRes = validation!!
            Surface(
                color = if (valRes.isValid) EmeraldSuccess.copy(alpha = 0.14f) else CrimsonError.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (valRes.isValid) {
                            "DAG Valid • ${valRes.orderedNodeIds.size} layers • ${valRes.estimatedParameters} params"
                        } else {
                            valRes.errors.firstOrNull() ?: "Validation warning"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (valRes.isValid) EmeraldSuccess else CrimsonError,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    forwardResult?.takeIf { it.success }?.let { fwd ->
                        Text(
                            text = "Last pass: ${fwd.executionTimeMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = IceCyan
                        )
                    }
                }
            }
        }

        // Main Adaptive Workspace (Canvas + Side Inspector/Palette on Landscape/Tablets)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val isWideWorkspace = maxWidth >= 720.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Interactive Node Flow Canvas
                val bgColor = MaterialTheme.colorScheme.background
                val minorDotColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                val majorLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                val wireBaseColor = MaterialTheme.colorScheme.primary
                val invalidWireColor = MaterialTheme.colorScheme.error
                val currentNodes by rememberUpdatedState(nodes)
                val currentConns by rememberUpdatedState(connections)
                val currentPan by rememberUpdatedState(panOffset)
                val currentZoom by rememberUpdatedState(zoom)
                val currentDensity by rememberUpdatedState(density)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(bgColor)
                        .clipToBounds()
                        .onSizeChanged { canvasViewportSize = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                val oldZoom = zoom
                                val newZoom = (oldZoom * gestureZoom).coerceIn(0.35f, 2.2f)
                                val zoomFactor = newZoom / oldZoom
                                // Pivot pan smoothly around pinch centroid
                                panOffset = centroid - (centroid - panOffset) * zoomFactor + pan
                                zoom = newZoom
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { tapOffset ->
                                val pxUnit = currentDensity.density * currentZoom
                                val hitThresholdPx = with(currentDensity) { 26.dp.toPx() }
                                val nodeMap = currentNodes.associateBy { it.id }

                                var closestConnId: String? = null
                                var closestDist = Float.MAX_VALUE
                                currentConns.forEach { conn ->
                                    val src = nodeMap[conn.sourceNodeId] ?: return@forEach
                                    val dst = nodeMap[conn.targetNodeId] ?: return@forEach
                                    val sPos = livePositions[src.id] ?: Offset(src.posX, src.posY)
                                    val sSize = liveSizes[src.id] ?: (src.width to src.height)
                                    val dPos = livePositions[dst.id] ?: Offset(dst.posX, dst.posY)
                                    val dSize = liveSizes[dst.id] ?: (dst.width to dst.height)

                                    val sx = (sPos.x + sSize.first) * pxUnit + currentPan.x
                                    val sy = (sPos.y + sSize.second / 2f) * pxUnit + currentPan.y
                                    val tx = dPos.x * pxUnit + currentPan.x
                                    val ty = (dPos.y + dSize.second / 2f) * pxUnit + currentPan.y
                                    val handleDist = max(abs(tx - sx) * 0.5f, 48f * pxUnit)

                                    val dist = distanceToBezierPx(
                                        tapOffset,
                                        Offset(sx, sy),
                                        Offset(sx + handleDist, sy),
                                        Offset(tx - handleDist, ty),
                                        Offset(tx, ty)
                                    )
                                    if (dist < hitThresholdPx && dist < closestDist) {
                                        closestDist = dist
                                        closestConnId = conn.id
                                    }
                                }

                                if (closestConnId != null) {
                                    selectedConnectionId = closestConnId
                                    selectedNodeIds = emptySet()
                                    connectSourceId = null
                                } else {
                                    selectedConnectionId = null
                                    selectedNodeIds = emptySet()
                                    connectSourceId = null
                                }
                            }
                        }
                ) {
                    // Layer 1: Blueprint Grid, Group Halos, Glowing Bezier Wires & Animated Tensor Flow Particles
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Subtle deep-tech radial ambient glow
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(ElectricBlue.copy(alpha = 0.08f), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.45f),
                                radius = max(size.width, size.height) * 0.65f
                            )
                        )

                        // Blueprint minor & major grid aligned to canvas units (20dp logical snap step)
                        val minorStep = (20f * pxPerCanvasUnit).coerceAtLeast(10f)
                        val majorStep = minorStep * 5f
                        val startMinorX = ((panOffset.x % minorStep) + minorStep) % minorStep
                        val startMinorY = ((panOffset.y % minorStep) + minorStep) % minorStep
                        val startMajorX = ((panOffset.x % majorStep) + majorStep) % majorStep
                        val startMajorY = ((panOffset.y % majorStep) + majorStep) % majorStep

                        var mx = startMajorX
                        while (mx < size.width) {
                            drawLine(majorLineColor, Offset(mx, 0f), Offset(mx, size.height), strokeWidth = 1.2f)
                            mx += majorStep
                        }
                        var my = startMajorY
                        while (my < size.height) {
                            drawLine(majorLineColor, Offset(0f, my), Offset(size.width, my), strokeWidth = 1.2f)
                            my += majorStep
                        }
                        if (minorStep >= 14f) {
                            var gx = startMinorX
                            while (gx < size.width) {
                                var gy = startMinorY
                                while (gy < size.height) {
                                    drawCircle(minorDotColor, radius = 1.6f, center = Offset(gx, gy))
                                    gy += minorStep
                                }
                                gx += minorStep
                            }
                        }

                        // Group Bounding Halos behind grouped nodes
                        val grouped = nodes.filter { !it.groupId.isNullOrBlank() }.groupBy { it.groupId!! }
                        grouped.forEach { (groupName, members) ->
                            val pad = 16f
                            val minX = members.minOf { getNodePos(it).x } - pad
                            val minY = members.minOf { getNodePos(it).y } - (pad + 14f)
                            val maxX = members.maxOf { getNodePos(it).x + getNodeSize(it).first } + pad
                            val maxY = members.maxOf { getNodePos(it).y + getNodeSize(it).second } + pad
                            val topLeft = Offset(minX * pxPerCanvasUnit + panOffset.x, minY * pxPerCanvasUnit + panOffset.y)
                            val boxSize = Size((maxX - minX) * pxPerCanvasUnit, (maxY - minY) * pxPerCanvasUnit)

                            drawRoundRect(
                                color = PurpleNode.copy(alpha = 0.08f),
                                topLeft = topLeft,
                                size = boxSize,
                                cornerRadius = CornerRadius(18f * zoom, 18f * zoom)
                            )
                            drawRoundRect(
                                color = PurpleNode.copy(alpha = 0.35f),
                                topLeft = topLeft,
                                size = boxSize,
                                cornerRadius = CornerRadius(18f * zoom, 18f * zoom),
                                style = Stroke(
                                    width = 1.6f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                )
                            )
                            if (zoom >= 0.55f) {
                                drawText(
                                    textMeasurer = textMeasurer,
                                    text = groupName.uppercase(),
                                    topLeft = Offset(topLeft.x + 12f * zoom, topLeft.y + 4f * zoom),
                                    style = TextStyle(
                                        color = PurpleNode.copy(alpha = 0.9f),
                                        fontSize = (10f * zoom).coerceIn(8f, 14f).sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }

                        // Glowing Bezier Wires + Flowing Tensor Orbs
                        val nodeById = nodes.associateBy { it.id }
                        val pathMeasure = PathMeasure()

                        connections.forEachIndexed { idx, conn ->
                            val src = nodeById[conn.sourceNodeId] ?: return@forEachIndexed
                            val dst = nodeById[conn.targetNodeId] ?: return@forEachIndexed
                            val sPos = getNodePos(src)
                            val sSize = getNodeSize(src)
                            val dPos = getNodePos(dst)
                            val dSize = getNodeSize(dst)

                            val sx = (sPos.x + sSize.first) * pxPerCanvasUnit + panOffset.x
                            val sy = (sPos.y + sSize.second / 2f) * pxPerCanvasUnit + panOffset.y
                            val tx = dPos.x * pxPerCanvasUnit + panOffset.x
                            val ty = (dPos.y + dSize.second / 2f) * pxPerCanvasUnit + panOffset.y
                            val handleDist = max(abs(tx - sx) * 0.5f, 48f * pxPerCanvasUnit)

                            val p0 = Offset(sx, sy)
                            val p1 = Offset(sx + handleDist, sy)
                            val p2 = Offset(tx - handleDist, ty)
                            val p3 = Offset(tx, ty)

                            val path = Path().apply {
                                moveTo(p0.x, p0.y)
                                cubicTo(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)
                            }

                            val isWireSelected = conn.id == selectedConnectionId
                            val srcAccent = categoryAccent(src.category)
                            val dstAccent = categoryAccent(dst.category)
                            val coreBrush = if (conn.isValid) {
                                Brush.linearGradient(
                                    colors = if (isWireSelected) listOf(AmberWarning, IceCyan) else listOf(srcAccent, dstAccent),
                                    start = p0,
                                    end = p3
                                )
                            } else {
                                Brush.linearGradient(listOf(invalidWireColor, invalidWireColor), p0, p3)
                            }

                            // Soft outer glow pass
                            drawPath(
                                path = path,
                                color = when {
                                    !conn.isValid -> invalidWireColor.copy(alpha = 0.25f)
                                    isWireSelected -> AmberWarning.copy(alpha = 0.35f)
                                    else -> IceCyan.copy(alpha = 0.20f)
                                },
                                style = Stroke(width = (if (isWireSelected) 12f else 9f) * zoom, cap = StrokeCap.Round)
                            )

                            // Crisp core Bezier wire
                            drawPath(
                                path = path,
                                brush = coreBrush,
                                style = Stroke(width = (if (isWireSelected) 4.4f else 3.0f) * zoom, cap = StrokeCap.Round)
                            )

                            // Animated tensor-flow orbs streaming along PathMeasure
                            if (conn.isValid) {
                                pathMeasure.setPath(path, false)
                                val len = pathMeasure.length
                                if (len > 4f) {
                                    val phase1 = (flowPhase + idx * 0.19f) % 1f
                                    val phase2 = (phase1 + 0.5f) % 1f
                                    listOf(phase1, phase2).forEach { phase ->
                                        val orbPos = pathMeasure.getPosition(len * phase)
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.9f),
                                            radius = 3.2f * zoom,
                                            center = orbPos
                                        )
                                        drawCircle(
                                            color = IceCyan.copy(alpha = 0.45f),
                                            radius = 6.5f * zoom,
                                            center = orbPos
                                        )
                                    }
                                }
                            }

                            // Tensor shape badge on wire midpoint when readable
                            if (zoom >= 0.72f && conn.tensorShape.isNotBlank()) {
                                val mid = sampleCubicPoint(p0, p1, p2, p3, 0.5f)
                                val labelLayout = textMeasurer.measure(
                                    text = conn.tensorShape,
                                    style = TextStyle(fontSize = (9f * zoom).coerceIn(8f, 12f).sp, fontWeight = FontWeight.Medium)
                                )
                                val pillW = labelLayout.size.width + 12f
                                val pillH = labelLayout.size.height + 6f
                                drawRoundRect(
                                    color = bgColor.copy(alpha = 0.88f),
                                    topLeft = Offset(mid.x - pillW / 2f, mid.y - pillH / 2f),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(8f, 8f)
                                )
                                drawRoundRect(
                                    color = (if (isWireSelected) AmberWarning else wireBaseColor).copy(alpha = 0.5f),
                                    topLeft = Offset(mid.x - pillW / 2f, mid.y - pillH / 2f),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(8f, 8f),
                                    style = Stroke(width = 1f)
                                )
                                drawText(
                                    textLayoutResult = labelLayout,
                                    color = if (isWireSelected) AmberWarning else IceCyan,
                                    topLeft = Offset(mid.x - labelLayout.size.width / 2f, mid.y - labelLayout.size.height / 2f)
                                )
                            }
                        }

                        // Live Interactive Finger-Dragged Preview Wire
                        val activeWireSrcId = draggingWireSourceId
                        val endCanvas = draggingWireEndCanvas
                        if (activeWireSrcId != null && endCanvas != null) {
                            val src = nodeById[activeWireSrcId]
                            if (src != null) {
                                val sPos = getNodePos(src)
                                val sSize = getNodeSize(src)
                                val sx = (sPos.x + sSize.first) * pxPerCanvasUnit + panOffset.x
                                val sy = (sPos.y + sSize.second / 2f) * pxPerCanvasUnit + panOffset.y
                                val tx = endCanvas.x * pxPerCanvasUnit + panOffset.x
                                val ty = endCanvas.y * pxPerCanvasUnit + panOffset.y
                                val handleDist = max(abs(tx - sx) * 0.5f, 48f * pxPerCanvasUnit)

                                val previewPath = Path().apply {
                                    moveTo(sx, sy)
                                    cubicTo(sx + handleDist, sy, tx - handleDist, ty, tx, ty)
                                }
                                drawPath(
                                    path = previewPath,
                                    color = IceCyan.copy(alpha = 0.28f),
                                    style = Stroke(width = 10f * zoom, cap = StrokeCap.Round)
                                )
                                drawPath(
                                    path = previewPath,
                                    color = IceCyan,
                                    style = Stroke(
                                        width = 3.5f * zoom,
                                        cap = StrokeCap.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f), flowPhase * 52f)
                                    )
                                )
                                drawCircle(color = IceCyan, radius = 6.5f * zoom, center = Offset(tx, ty))
                            }
                        }
                    }

                    // Layer 2: Hardware-Smooth Draggable, Resizable, Port-Wired Nodes
                    val portPadDp = 20.dp
                    val portPadPx = with(density) { portPadDp.toPx() }
                    val latestNodes by rememberUpdatedState(nodes)
                    val latestConns by rememberUpdatedState(connections)
                    val latestPxPerUnit by rememberUpdatedState(pxPerCanvasUnit)
                    val latestSnap by rememberUpdatedState(snapToGrid)
                    val latestMulti by rememberUpdatedState(multiSelectMode)
                    val latestConnectSrc by rememberUpdatedState(connectSourceId)

                    nodes.forEach { node ->
                        val nodePos = getNodePos(node)
                        val (nodeW, nodeH) = getNodeSize(node)
                        val isSelected = node.id in selectedNodeIds
                        val isWireSource = connectSourceId == node.id || draggingWireSourceId == node.id
                        val isHoveredSnap = hoveredTargetNodeId == node.id
                        val isTargetable = (connectSourceId != null && connectSourceId != node.id) ||
                            (draggingWireSourceId != null && draggingWireSourceId != node.id)
                        val catColor = categoryAccent(node.category)

                        val screenX = (nodePos.x * pxPerCanvasUnit + panOffset.x - portPadPx).roundToInt()
                        val screenY = (nodePos.y * pxPerCanvasUnit + panOffset.y - portPadPx).roundToInt()
                        val cardWidthDp = (nodeW * zoom).dp
                        val cardHeightDp = (nodeH * zoom).dp
                        val nodeActivation = forwardResult?.nodeOutputs?.get(node.id)

                        // Unclipped wrapper so circular Input/Output Ports straddle the node borders cleanly
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(screenX, screenY) }
                                .size(cardWidthDp + portPadDp * 2, cardHeightDp + portPadDp * 2)
                        ) {
                            // Main Node Card Surface
                            Surface(
                                modifier = Modifier
                                    .padding(portPadDp)
                                    .fillMaxSize()
                                    .pointerInput(node.id) {
                                        detectDragGestures(
                                            onDragStart = {
                                                activeDragNodeId = node.id
                                                selectedNodeIds = if (latestMulti) selectedNodeIds + node.id else setOf(node.id)
                                                selectedConnectionId = null
                                            },
                                            onDragEnd = {
                                                val finalPos = livePositions[node.id] ?: Offset(node.posX, node.posY)
                                                val snap = latestSnap
                                                val snappedX = if (snap) com.example.engine.neural.GraphEngine.snapToGrid(finalPos.x) else finalPos.x
                                                val snappedY = if (snap) com.example.engine.neural.GraphEngine.snapToGrid(finalPos.y) else finalPos.y
                                                livePositions[node.id] = Offset(snappedX, snappedY)
                                                activeDragNodeId = null
                                                viewModel.moveNode(node.id, snappedX, snappedY, snap)
                                            },
                                            onDragCancel = { activeDragNodeId = null }
                                        ) { change, dragAmount ->
                                            change.consume()
                                            val cur = livePositions[node.id] ?: Offset(node.posX, node.posY)
                                            val unit = latestPxPerUnit
                                            livePositions[node.id] = Offset(
                                                cur.x + dragAmount.x / unit,
                                                cur.y + dragAmount.y / unit
                                            )
                                        }
                                    }
                                    .pointerInput(node.id) {
                                        detectTapGestures(
                                            onTap = {
                                                val srcId = latestConnectSrc
                                                if (srcId != null && srcId != node.id) {
                                                    viewModel.connectNodes(srcId, node.id)
                                                    connectSourceId = null
                                                } else {
                                                    selectedConnectionId = null
                                                    val currentlySelected = node.id in selectedNodeIds
                                                    selectedNodeIds = if (latestMulti) {
                                                        if (currentlySelected) selectedNodeIds - node.id else selectedNodeIds + node.id
                                                    } else {
                                                        setOf(node.id)
                                                    }
                                                }
                                            },
                                            onDoubleTap = {
                                                inspectedNode = latestNodes.firstOrNull { it.id == node.id } ?: node
                                            }
                                        )
                                    }
                                    .testTag("graph_node_${node.id}"),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                border = BorderStroke(
                                    width = if (isSelected || isWireSource || isHoveredSnap) 2.2.dp else 1.1.dp,
                                    color = when {
                                        isHoveredSnap -> EmeraldSuccess
                                        node.executionState == "ERROR" -> CrimsonError
                                        isWireSource -> IceCyan
                                        isSelected -> ElectricBlue
                                        else -> catColor.copy(alpha = 0.45f)
                                    }
                                ),
                                shadowElevation = if (isSelected || isHoveredSnap) 10.dp else 3.dp
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        // Neon Accent Header Strip
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(catColor.copy(alpha = 0.28f), catColor.copy(alpha = 0.08f))
                                                    )
                                                )
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when (node.executionState) {
                                                                "VALID" -> EmeraldSuccess
                                                                "ERROR" -> CrimsonError
                                                                else -> catColor
                                                            }
                                                        )
                                                )
                                                Text(
                                                    text = node.category,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = catColor,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                            if (!node.groupId.isNullOrBlank()) {
                                                Text(
                                                    text = node.groupId,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PurpleNode,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        // Node Title + Live Activation Bars + Tensor Shapes
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = node.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            // Live Forward-Pass Tensor Sparkline inside node!
                                            if (nodeActivation != null && nodeActivation.isNotEmpty() && zoom >= 0.65f) {
                                                val maxMag = nodeActivation.maxOfOrNull { abs(it) }?.coerceAtLeast(0.01f) ?: 1f
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(14.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                    verticalAlignment = Alignment.Bottom
                                                ) {
                                                    nodeActivation.take(10).forEach { v ->
                                                        val hFrac = (abs(v) / maxMag).coerceIn(0.15f, 1f)
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight(hFrac)
                                                                .clip(RoundedCornerShape(2.dp))
                                                                .background(if (v >= 0f) IceCyan else AmberWarning)
                                                        )
                                                    }
                                                }
                                            } else if (node.errorMessage != null) {
                                                Text(
                                                    text = node.errorMessage,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CrimsonError,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "in:${node.inputShape}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "out:${node.outputShape}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = IceCyan,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    // Bottom-Right Resize Corner Handle
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(24.dp)
                                            .pointerInput(node.id) {
                                                detectDragGestures(
                                                    onDragStart = { activeResizeNodeId = node.id },
                                                    onDragEnd = {
                                                        val (w, h) = liveSizes[node.id] ?: (node.width to node.height)
                                                        activeResizeNodeId = null
                                                        viewModel.resizeNode(node.id, w, h)
                                                    },
                                                    onDragCancel = { activeResizeNodeId = null }
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    val (curW, curH) = liveSizes[node.id] ?: (node.width to node.height)
                                                    val unit = latestPxPerUnit
                                                    liveSizes[node.id] = Pair(
                                                        (curW + dragAmount.x / unit).coerceIn(150f, 360f),
                                                        (curH + dragAmount.y / unit).coerceIn(88f, 240f)
                                                    )
                                                }
                                            },
                                        contentAlignment = Alignment.BottomEnd
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DragIndicator,
                                            contentDescription = "Resize ${node.label}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(13.dp).padding(2.dp)
                                        )
                                    }
                                }
                            }

                            // Left INPUT Port Socket (straddles left card border, 40dp touch target)
                            if (node.category != "INPUT") {
                                val inPortColor = when {
                                    isHoveredSnap -> EmeraldSuccess
                                    isTargetable -> IceCyan
                                    else -> catColor
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val srcId = latestConnectSrc
                                            if (srcId != null && srcId != node.id) {
                                                viewModel.connectNodes(srcId, node.id)
                                                connectSourceId = null
                                            } else {
                                                val incomingConn = latestConns.firstOrNull { it.targetNodeId == node.id }
                                                if (incomingConn != null) {
                                                    selectedConnectionId = incomingConn.id
                                                    selectedNodeIds = emptySet()
                                                } else {
                                                    inspectedNode = latestNodes.firstOrNull { it.id == node.id } ?: node
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    val dotSize = if (isTargetable) (13f * portPulse).dp else 13.dp
                                    Box(
                                        modifier = Modifier
                                            .size(dotSize)
                                            .clip(CircleShape)
                                            .background(bgColor)
                                            .border(2.2.dp, inPortColor, CircleShape)
                                    )
                                }
                            }

                            // Right OUTPUT Port Socket (Drag OR Tap to wire directly to any Input Port!)
                            if (node.category != "OUTPUT") {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .pointerInput(node.id) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    val sPos = livePositions[node.id] ?: Offset(node.posX, node.posY)
                                                    val sSize = liveSizes[node.id] ?: (node.width to node.height)
                                                    val startPt = Offset(sPos.x + sSize.first, sPos.y + sSize.second / 2f)
                                                    draggingWireSourceId = node.id
                                                    rawWireEndCanvas = startPt
                                                    draggingWireEndCanvas = startPt
                                                    hoveredTargetNodeId = null
                                                    connectSourceId = null
                                                },
                                                onDragEnd = {
                                                    val srcId = draggingWireSourceId
                                                    val tgtId = hoveredTargetNodeId
                                                    if (srcId != null && tgtId != null && srcId != tgtId) {
                                                        viewModel.connectNodes(srcId, tgtId)
                                                    }
                                                    draggingWireSourceId = null
                                                    rawWireEndCanvas = null
                                                    draggingWireEndCanvas = null
                                                    hoveredTargetNodeId = null
                                                },
                                                onDragCancel = {
                                                    draggingWireSourceId = null
                                                    rawWireEndCanvas = null
                                                    draggingWireEndCanvas = null
                                                    hoveredTargetNodeId = null
                                                }
                                            ) { change, dragAmount ->
                                                change.consume()
                                                val rawCur = rawWireEndCanvas ?: return@detectDragGestures
                                                val unit = latestPxPerUnit
                                                val nextEnd = Offset(
                                                    rawCur.x + dragAmount.x / unit,
                                                    rawCur.y + dragAmount.y / unit
                                                )
                                                rawWireEndCanvas = nextEnd
                                                // Snap magnetically to nearest target Input Port within 48 canvas units
                                                var bestId: String? = null
                                                var bestDist = 48f
                                                var snappedPos = nextEnd
                                                latestNodes.forEach { candidate ->
                                                    if (candidate.id != node.id && candidate.category != "INPUT") {
                                                        val cPos = livePositions[candidate.id] ?: Offset(candidate.posX, candidate.posY)
                                                        val cSize = liveSizes[candidate.id] ?: (candidate.width to candidate.height)
                                                        val portCanvas = Offset(cPos.x, cPos.y + cSize.second / 2f)
                                                        val d = hypot(nextEnd.x - portCanvas.x, nextEnd.y - portCanvas.y)
                                                        val insideCard = nextEnd.x in cPos.x..(cPos.x + cSize.first) &&
                                                            nextEnd.y in cPos.y..(cPos.y + cSize.second)
                                                        if (d < bestDist) {
                                                            bestDist = d
                                                            bestId = candidate.id
                                                            snappedPos = portCanvas
                                                        } else if (insideCard && bestId == null) {
                                                            bestId = candidate.id
                                                            snappedPos = portCanvas
                                                        }
                                                    }
                                                }
                                                hoveredTargetNodeId = bestId
                                                draggingWireEndCanvas = snappedPos
                                            }
                                        }
                                        .clickable {
                                            connectSourceId = if (connectSourceId == node.id) null else node.id
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(if (isWireSource) IceCyan else catColor)
                                            .border(2.dp, bgColor, CircleShape)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom-Start Telemetry & Hint Pill
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "Zoom ${"%.0f".format(zoom * 100)}% • ${nodes.size} nodes • ${connections.size} wires • Drag port to wire",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    // Bottom-End Interactive Minimap HUD
                    if (nodes.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                                .size(width = 112.dp, height = 74.dp)
                                .clickable { fitGraphToViewport() },
                            shape = RoundedCornerShape(10.dp),
                            color = bgColor.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                val minX = nodes.minOf { getNodePos(it).x }
                                val minY = nodes.minOf { getNodePos(it).y }
                                val maxX = nodes.maxOf { getNodePos(it).x + getNodeSize(it).first }
                                val maxY = nodes.maxOf { getNodePos(it).y + getNodeSize(it).second }
                                val spanX = (maxX - minX).coerceAtLeast(300f)
                                val spanY = (maxY - minY).coerceAtLeast(200f)
                                val scale = min(size.width / spanX, size.height / spanY)

                                nodes.forEach { n ->
                                    val p = getNodePos(n)
                                    val s = getNodeSize(n)
                                    drawRoundRect(
                                        color = if (n.id in selectedNodeIds) IceCyan else categoryAccent(n.category),
                                        topLeft = Offset((p.x - minX) * scale, (p.y - minY) * scale),
                                        size = Size((s.first * scale).coerceAtLeast(4f), (s.second * scale).coerceAtLeast(3f)),
                                        cornerRadius = CornerRadius(2f, 2f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Landscape / Tablet Docked Quick Palette Panel
                if (isWideWorkspace) {
                    Surface(
                        modifier = Modifier
                            .width(248.dp)
                            .fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Quick Palette", style = MaterialTheme.typography.titleSmall, color = IceCyan)
                            Text(
                                "Tap to spawn onto canvas center",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(NodeCatalog.allTemplates.take(18)) { tpl ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val cx = (canvasViewportSize.width * 0.45f - panOffset.x) / pxPerCanvasUnit
                                                val cy = (canvasViewportSize.height * 0.45f - panOffset.y) / pxPerCanvasUnit
                                                viewModel.addNode(tpl.nodeType, posX = cx, posY = cy)
                                            },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, categoryAccent(tpl.category).copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tpl.nodeType, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            Text(tpl.category.take(5), style = MaterialTheme.typography.labelSmall, color = categoryAccent(tpl.category))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Node Library Search + Custom Node Creator Modal Sheet
    if (showNodeLibrary) {
        var searchQuery by remember { mutableStateOf("") }
        var selectedCat by remember { mutableStateOf("ALL") }
        var showCustomTab by remember { mutableStateOf(false) }
        var customLabel by remember { mutableStateOf("Custom SwiGLU") }
        var customCat by remember { mutableStateOf("NEURAL") }
        var customInShape by remember { mutableStateOf("[1, 64]") }
        var customOutShape by remember { mutableStateOf("[1, 64]") }
        var customProps by remember { mutableStateOf("""{"units":64}""") }

        ModalBottomSheet(onDismissRequest = { showNodeLibrary = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (showCustomTab) "Create Custom Node" else "Node Library (${NodeCatalog.allTemplates.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    FilterChip(
                        selected = showCustomTab,
                        onClick = { showCustomTab = !showCustomTab },
                        label = { Text(if (showCustomTab) "Browse Library" else "+ Custom Node") }
                    )
                }

                if (showCustomTab) {
                    OutlinedTextField(value = customLabel, onValueChange = { customLabel = it }, label = { Text("Node Label") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("INPUT", "NEURAL", "TRANSFORMER", "MULTIMODAL", "OUTPUT").forEach { cat ->
                            FilterChip(selected = customCat == cat, onClick = { customCat = cat }, label = { Text(cat) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = customInShape, onValueChange = { customInShape = it }, label = { Text("Input Shape") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = customOutShape, onValueChange = { customOutShape = it }, label = { Text("Output Shape") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = customProps, onValueChange = { customProps = it }, label = { Text("Properties JSON") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            val cx = (canvasViewportSize.width * 0.45f - panOffset.x) / pxPerCanvasUnit
                            val cy = (canvasViewportSize.height * 0.45f - panOffset.y) / pxPerCanvasUnit
                            viewModel.addCustomNode(customLabel, customCat, customInShape, customOutShape, customProps, cx, cy)
                            showNodeLibrary = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Spawn Custom Node")
                    }
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search Dense, Conv2D, RoPE, LoRA, ONNX...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (listOf("ALL") + NodeCatalog.categories).forEach { cat ->
                            FilterChip(
                                selected = selectedCat == cat,
                                onClick = { selectedCat = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    val filtered = NodeCatalog.allTemplates.filter { tpl ->
                        (selectedCat == "ALL" || tpl.category == selectedCat) &&
                            (searchQuery.isBlank() || tpl.nodeType.contains(searchQuery, true) || tpl.description.contains(searchQuery, true))
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered) { tpl ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val cx = (canvasViewportSize.width * 0.45f - panOffset.x) / pxPerCanvasUnit
                                        val cy = (canvasViewportSize.height * 0.45f - panOffset.y) / pxPerCanvasUnit
                                        viewModel.addNode(tpl.nodeType, posX = cx, posY = cy)
                                        showNodeLibrary = false
                                    },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tpl.nodeType, style = MaterialTheme.typography.titleSmall)
                                        Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(tpl.category, style = MaterialTheme.typography.labelSmall, color = categoryAccent(tpl.category))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Node Property Inspector Dialog
    inspectedNode?.let { node ->
        var labelEdit by remember(node.id) { mutableStateOf(node.label) }
        var propsEdit by remember(node.id) { mutableStateOf(node.propertiesJson) }
        var widthEdit by remember(node.id) { mutableStateOf(node.width.toInt().toString()) }
        val outgoingConns = connections.filter { it.sourceNodeId == node.id }
        val incomingConns = connections.filter { it.targetNodeId == node.id }

        AlertDialog(
            onDismissRequest = { inspectedNode = null },
            title = { Text("${node.nodeType} Inspector") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = labelEdit, onValueChange = { labelEdit = it }, label = { Text("Node Label") }, singleLine = true)
                    OutlinedTextField(value = propsEdit, onValueChange = { propsEdit = it }, label = { Text("JSON Hyperparameters") }, minLines = 2)
                    OutlinedTextField(value = widthEdit, onValueChange = { widthEdit = it }, label = { Text("Width (dp)") }, singleLine = true)
                    Text("Input: ${node.inputShape} -> Output: ${node.outputShape}", style = MaterialTheme.typography.labelMedium, color = IceCyan)
                    if (incomingConns.isNotEmpty()) {
                        Text("Incoming Wires:", style = MaterialTheme.typography.labelSmall)
                        incomingConns.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                val src = nodes.firstOrNull { it.id == c.sourceNodeId }?.label ?: c.sourceNodeId
                                Text("<- $src", style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { viewModel.disconnectConnection(c.id) }) { Text("Unlink", color = CrimsonError) }
                            }
                        }
                    }
                    if (outgoingConns.isNotEmpty()) {
                        Text("Outgoing Wires:", style = MaterialTheme.typography.labelSmall)
                        outgoingConns.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                val tgt = nodes.firstOrNull { it.id == c.targetNodeId }?.label ?: c.targetNodeId
                                Text("-> $tgt", style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { viewModel.disconnectConnection(c.id) }) { Text("Unlink", color = CrimsonError) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val w = widthEdit.toFloatOrNull()?.coerceIn(150f, 360f) ?: node.width
                    viewModel.updateNodeProperties(node.copy(label = labelEdit, propertiesJson = propsEdit, width = w))
                    inspectedNode = null
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { inspectedNode = null }) { Text("Close") }
            }
        )
    }

    // Group Nodes Dialog
    if (showGroupDialog) {
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            title = { Text("Group ${selectedNodeIds.size} Nodes") },
            text = {
                OutlinedTextField(value = groupNameInput, onValueChange = { groupNameInput = it }, label = { Text("Group Name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.groupNodes(selectedNodeIds, groupNameInput)
                    showGroupDialog = false
                }) { Text("Group") }
            },
            dismissButton = { TextButton(onClick = { showGroupDialog = false }) { Text("Cancel") } }
        )
    }

    // Forward Pass Execution & Tensor Debugger Dialog
    if (showDebugSheet) {
        var inputCsv by remember { mutableStateOf("0.5, -0.25, 0.8, 0.1") }
        AlertDialog(
            onDismissRequest = { showDebugSheet = false },
            title = { Text("Execute & Debug Graph") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = inputCsv,
                        onValueChange = { inputCsv = it },
                        label = { Text("Input Tensor Vector (CSV)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { viewModel.runGraphForwardPass(inputCsv) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Run Tensor Forward Pass")
                    }
                    forwardResult?.let { res ->
                        Text(res.summary, style = MaterialTheme.typography.labelMedium, color = if (res.success) EmeraldSuccess else CrimsonError)
                        res.nodeOutputs.entries.take(6).forEach { (nid, arr) ->
                            val lbl = nodes.firstOrNull { it.id == nid }?.label ?: nid
                            Text("$lbl -> [${arr.take(4).joinToString { "%.3f".format(it) }}]", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDebugSheet = false }) { Text("Done") } }
        )
    }
}
