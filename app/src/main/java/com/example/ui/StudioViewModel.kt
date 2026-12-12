package com.example.ui

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.*
import com.example.core.network.*
import com.example.core.security.KeystoreCryptoManager
import com.example.core.security.SecurityManager
import com.example.engine.agent.AgentOrchestrator
import com.example.engine.dataset.DatasetProcessor
import com.example.engine.export.ModelExportEngine
import com.example.engine.monitoring.SystemMonitor
import com.example.engine.monitoring.SystemTelemetrySnapshot
import com.example.engine.multimodal.AudioAnalysisReport
import com.example.engine.multimodal.Mesh3DData
import com.example.engine.multimodal.MultimodalEngines
import com.example.engine.neural.GraphEngine
import com.example.engine.neural.GraphForwardPassResult
import com.example.engine.neural.GraphValidationResult
import com.example.engine.neural.NodeCatalog
import com.example.engine.optimization.ModelOptimizationEngine
import com.example.engine.optimization.OptimizationResult
import com.example.engine.runtime.LocalRuntimeEngine
import com.example.engine.runtime.RuntimeInferenceResult
import com.example.engine.training.BackgroundStudioWorker
import com.example.engine.training.NasmModelWeights
import com.example.engine.training.OnDeviceNeuralTrainer
import com.example.engine.training.TrainingPreflightReport
import com.example.engine.transformer.TransformerBudget
import com.example.engine.transformer.TransformerEngine
import com.example.engine.workflow.WorkflowEngine
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.WebSocket
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class GraphSnapshot(
    val nodes: List<NeuralNodeEntity>,
    val connections: List<NodeConnectionEntity>
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Context = application.applicationContext
    val repository = StudioRepository(appContext)
    val securityManager = SecurityManager(appContext)
    val geminiEngine = GeminiAiEngine()
    val networkClient = StudioNetworkClient()
    val trainer = OnDeviceNeuralTrainer(appContext, repository)
    val runtimeEngine = LocalRuntimeEngine(appContext)
    val agentOrchestrator = AgentOrchestrator(appContext, repository, geminiEngine, networkClient)
    val workflowEngine = WorkflowEngine(appContext, repository)

    private val _activeProjectId = MutableStateFlow("proj_default_transformer")
    val activeProjectId: StateFlow<String> = _activeProjectId.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = securityManager.themeModeFlow
        .map { runCatching { ThemeMode.valueOf(it) }.getOrElse { ThemeMode.DARK } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

    val isLockEnabled: StateFlow<Boolean> = securityManager.isLockEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val isBiometricEnabled: StateFlow<Boolean> = securityManager.isBiometricEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _isAppUnlocked = MutableStateFlow(true)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

    // Database Flows
    val projects = repository.observeProjects().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val graphNodes = _activeProjectId.flatMapLatest { repository.observeNodes(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val graphConnections = _activeProjectId.flatMapLatest { repository.observeConnections(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val architectures = repository.observeArchitectures().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val models = repository.observeModels().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val datasets = repository.observeDatasets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trainingJobs = repository.observeTrainingJobs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val checkpoints = repository.observeCheckpoints().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val experiments = repository.observeExperiments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val agents = repository.observeAgents().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val agentTasks = repository.observeAgentTasks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val tools = repository.observeTools().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val skills = repository.observeSkills().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val workflows = repository.observeWorkflows().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val workflowExecutions = repository.observeWorkflowExecutions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val apiConfigs = repository.observeApiConfigs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val dbConnections = repository.observeDatabaseConnections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val localModels = repository.observeLocalModels().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val modelExports = repository.observeModelExports().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val evaluationReports = repository.observeEvaluationReports().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val logs = repository.observeLogs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Dataset & Training Job Selection
    private val _selectedDatasetId = MutableStateFlow<String?>(null)
    val selectedDatasetId: StateFlow<String?> = _selectedDatasetId.asStateFlow()
    val selectedDatasetFiles = _selectedDatasetId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeDatasetFiles(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedTrainingJobId = MutableStateFlow<String?>(null)
    val selectedTrainingJobId: StateFlow<String?> = _selectedTrainingJobId.asStateFlow()
    val selectedJobMetrics = _selectedTrainingJobId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeMetricsForJob(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // System Telemetry
    private val _systemTelemetry = MutableStateFlow(SystemMonitor.capture(appContext))
    val systemTelemetry: StateFlow<SystemTelemetrySnapshot> = _systemTelemetry.asStateFlow()

    // Node Editor Undo/Redo & Validation State
    private val undoStack = ArrayDeque<GraphSnapshot>()
    private val redoStack = ArrayDeque<GraphSnapshot>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _graphValidation = MutableStateFlow<GraphValidationResult?>(null)
    val graphValidation: StateFlow<GraphValidationResult?> = _graphValidation.asStateFlow()
    private val _forwardPassResult = MutableStateFlow<GraphForwardPassResult?>(null)
    val forwardPassResult: StateFlow<GraphForwardPassResult?> = _forwardPassResult.asStateFlow()

    // AI & Studio Interactive States
    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _aiResponseText = MutableStateFlow("")
    val aiResponseText: StateFlow<String> = _aiResponseText.asStateFlow()
    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()
    private val _generatedBitmap = MutableStateFlow<Bitmap?>(null)
    val generatedBitmap: StateFlow<Bitmap?> = _generatedBitmap.asStateFlow()

    // Multimodal States
    private val _selectedImageBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedImageBitmap: StateFlow<Bitmap?> = _selectedImageBitmap.asStateFlow()
    private val _imageEmbeddingPreview = MutableStateFlow<String>("")
    val imageEmbeddingPreview: StateFlow<String> = _imageEmbeddingPreview.asStateFlow()
    private val _videoFrames = MutableStateFlow<List<Bitmap>>(emptyList())
    val videoFrames: StateFlow<List<Bitmap>> = _videoFrames.asStateFlow()
    private val _audioReport = MutableStateFlow<AudioAnalysisReport?>(null)
    val audioReport: StateFlow<AudioAnalysisReport?> = _audioReport.asStateFlow()
    private val _activeMesh3D = MutableStateFlow(MultimodalEngines.parseObjOrBuiltInMesh(appContext, null, "Octahedron"))
    val activeMesh3D: StateFlow<Mesh3DData> = _activeMesh3D.asStateFlow()

    // Hugging Face Hub States
    private val _hfModels = MutableStateFlow<List<HfModelSummary>>(emptyList())
    val hfModels: StateFlow<List<HfModelSummary>> = _hfModels.asStateFlow()
    private val _hfDatasets = MutableStateFlow<List<HfDatasetSummary>>(emptyList())
    val hfDatasets: StateFlow<List<HfDatasetSummary>> = _hfDatasets.asStateFlow()
    private val _hfAuthStatus = MutableStateFlow("Not verified")
    val hfAuthStatus: StateFlow<String> = _hfAuthStatus.asStateFlow()
    private val _hfBusy = MutableStateFlow(false)
    val hfBusy: StateFlow<Boolean> = _hfBusy.asStateFlow()

    // Training / Optimization / Runtime / SQLite States
    private val _preflightReport = MutableStateFlow<TrainingPreflightReport?>(null)
    val preflightReport: StateFlow<TrainingPreflightReport?> = _preflightReport.asStateFlow()
    private val _lastOptimization = MutableStateFlow<OptimizationResult?>(null)
    val lastOptimization: StateFlow<OptimizationResult?> = _lastOptimization.asStateFlow()
    private val _loadedRuntimeModel = MutableStateFlow<LocalModelFileEntity?>(null)
    val loadedRuntimeModel: StateFlow<LocalModelFileEntity?> = _loadedRuntimeModel.asStateFlow()
    private val _runtimeResult = MutableStateFlow<RuntimeInferenceResult?>(null)
    val runtimeResult: StateFlow<RuntimeInferenceResult?> = _runtimeResult.asStateFlow()
    private val _sqlQueryOutput = MutableStateFlow("")
    val sqlQueryOutput: StateFlow<String> = _sqlQueryOutput.asStateFlow()
    private val _workspaceFiles = MutableStateFlow<List<File>>(emptyList())
    val workspaceFiles: StateFlow<List<File>> = _workspaceFiles.asStateFlow()

    private var activeTrainingJob: Job? = null
    private var activeWebSocket: WebSocket? = null

    init {
        viewModelScope.launch {
            repository.initializeWorkspace()
            securityManager.activeProjectIdFlow.first()?.let { savedProj ->
                if (repository.getProject(savedProj) != null) _activeProjectId.value = savedProj
            }
            val lockOn = securityManager.isLockEnabled.first()
            if (lockOn) _isAppUnlocked.value = false
            refreshWorkspaceFiles()
        }
        viewModelScope.launch {
            while (true) {
                _systemTelemetry.value = SystemMonitor.capture(appContext)
                delay(3000)
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun notify(message: String) {
        _statusBanner.value = message
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { securityManager.setThemeMode(mode.name) }
    }

    fun unlockWithPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = securityManager.verifyPin(pin)
            if (ok) _isAppUnlocked.value = true
            onResult(ok)
        }
    }

    fun unlockViaBiometric() {
        _isAppUnlocked.value = true
    }

    fun configurePinLock(pin: String) {
        viewModelScope.launch {
            securityManager.setPin(pin)
            repository.log("AUDIT", "Security", "App PIN lock configured.")
            notify("PIN lock enabled.")
        }
    }

    fun toggleBiometric(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setBiometricEnabled(enabled)
            repository.log("AUDIT", "Security", "Biometric lock set to $enabled.")
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            securityManager.disableLock()
            _isAppUnlocked.value = true
            repository.log("AUDIT", "Security", "App lock disabled.")
        }
    }

    // --- PROJECTS ---
    fun selectProject(projectId: String) {
        _activeProjectId.value = projectId
        viewModelScope.launch {
            securityManager.setActiveProjectId(projectId)
            undoStack.clear(); redoStack.clear(); updateUndoRedoFlags()
        }
    }

    fun createProject(name: String, description: String, modality: String) {
        viewModelScope.launch {
            val id = "proj_${UUID.randomUUID().toString().take(8)}"
            repository.saveProject(ProjectEntity(id, name.trim(), description.trim(), modality))
            selectProject(id)
            repository.log("INFO", "Projects", "Created project '$name'.")
            notify("Project '$name' created.")
        }
    }

    fun duplicateProject(project: ProjectEntity) {
        viewModelScope.launch {
            val newId = "proj_${UUID.randomUUID().toString().take(8)}"
            repository.saveProject(project.copy(id = newId, name = "${project.name} (Copy)", version = project.version + 1, createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
            val oldNodes = repository.getNodesOnce(project.id)
            val idMap = oldNodes.associate { it.id to "node_${UUID.randomUUID().toString().take(8)}" }
            val copiedNodes = oldNodes.map { it.copy(id = idMap[it.id]!!, projectId = newId) }
            val copiedConns = repository.getConnectionsOnce(project.id).mapNotNull { c ->
                val s = idMap[c.sourceNodeId] ?: return@mapNotNull null
                val t = idMap[c.targetNodeId] ?: return@mapNotNull null
                c.copy(id = "conn_${UUID.randomUUID().toString().take(8)}", projectId = newId, sourceNodeId = s, targetNodeId = t)
            }
            repository.replaceGraph(newId, copiedNodes, copiedConns)
            notify("Duplicated '${project.name}'.")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            if (projects.value.size <= 1) {
                notify("Keep at least one active project in workspace.")
                return@launch
            }
            repository.deleteProject(projectId)
            projects.value.firstOrNull { it.id != projectId }?.let { selectProject(it.id) }
        }
    }

    // --- NODE EDITOR ---
    private fun pushUndoSnapshot() {
        undoStack.addLast(GraphSnapshot(graphNodes.value, graphConnections.value))
        if (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        updateUndoRedoFlags()
    }

    private fun updateUndoRedoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun undoGraph() {
        val snap = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(GraphSnapshot(graphNodes.value, graphConnections.value))
        updateUndoRedoFlags()
        viewModelScope.launch {
            repository.replaceGraph(_activeProjectId.value, snap.nodes, snap.connections)
        }
    }

    fun redoGraph() {
        val snap = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(GraphSnapshot(graphNodes.value, graphConnections.value))
        updateUndoRedoFlags()
        viewModelScope.launch {
            repository.replaceGraph(_activeProjectId.value, snap.nodes, snap.connections)
        }
    }

    fun addNode(nodeType: String, posX: Float = 180f, posY: Float = 180f) {
        val tpl = NodeCatalog.findTemplate(nodeType) ?: return
        pushUndoSnapshot()
        viewModelScope.launch {
            val node = NeuralNodeEntity(
                id = "node_${UUID.randomUUID().toString().take(8)}",
                projectId = _activeProjectId.value,
                graphName = "Active Graph",
                nodeType = tpl.nodeType,
                category = tpl.category,
                label = tpl.nodeType,
                posX = GraphEngine.snapToGrid(posX),
                posY = GraphEngine.snapToGrid(posY),
                width = 190f,
                height = 104f,
                propertiesJson = tpl.defaultPropertiesJson,
                inputShape = tpl.defaultInputShape,
                outputShape = tpl.defaultOutputShape
            )
            repository.saveNode(node)
            validateActiveGraphInternal()
        }
    }

    fun addCustomNode(
        label: String,
        category: String,
        inputShape: String,
        outputShape: String,
        propsJson: String,
        posX: Float = 200f,
        posY: Float = 200f
    ) {
        pushUndoSnapshot()
        viewModelScope.launch {
            repository.saveNode(
                NeuralNodeEntity(
                    id = "node_${UUID.randomUUID().toString().take(8)}",
                    projectId = _activeProjectId.value,
                    graphName = "Active Graph",
                    nodeType = "Custom Layer",
                    category = category,
                    label = label.ifBlank { "Custom Layer" },
                    posX = GraphEngine.snapToGrid(posX),
                    posY = GraphEngine.snapToGrid(posY),
                    width = 190f,
                    height = 104f,
                    propertiesJson = propsJson.ifBlank { "{}" },
                    inputShape = inputShape.ifBlank { "[1, 64]" },
                    outputShape = outputShape.ifBlank { "[1, 64]" }
                )
            )
            validateActiveGraphInternal()
        }
    }

    fun moveNode(nodeId: String, newX: Float, newY: Float, snapToGrid: Boolean) {
        val node = graphNodes.value.firstOrNull { it.id == nodeId } ?: return
        val x = if (snapToGrid) GraphEngine.snapToGrid(newX) else newX
        val y = if (snapToGrid) GraphEngine.snapToGrid(newY) else newY
        pushUndoSnapshot()
        viewModelScope.launch { repository.saveNode(node.copy(posX = x, posY = y)) }
    }

    fun resizeNode(nodeId: String, newWidth: Float, newHeight: Float) {
        val node = graphNodes.value.firstOrNull { it.id == nodeId } ?: return
        val w = newWidth.coerceIn(150f, 360f)
        val h = newHeight.coerceIn(88f, 240f)
        viewModelScope.launch { repository.saveNode(node.copy(width = w, height = h)) }
    }

    fun updateNodeProperties(node: NeuralNodeEntity) {
        pushUndoSnapshot()
        viewModelScope.launch {
            repository.saveNode(node)
            validateActiveGraphInternal()
        }
    }

    fun duplicateNode(node: NeuralNodeEntity) {
        pushUndoSnapshot()
        viewModelScope.launch {
            repository.saveNode(
                node.copy(
                    id = "node_${UUID.randomUUID().toString().take(8)}",
                    label = "${node.label} Copy",
                    posX = node.posX + 40f,
                    posY = node.posY + 40f
                )
            )
            validateActiveGraphInternal()
        }
    }

    fun deleteSelectedNodes(nodeIds: Set<String>) {
        if (nodeIds.isEmpty()) return
        pushUndoSnapshot()
        viewModelScope.launch {
            nodeIds.forEach { repository.deleteNode(it) }
            validateActiveGraphInternal()
        }
    }

    fun groupNodes(nodeIds: Set<String>, groupName: String) {
        if (nodeIds.isEmpty()) return
        pushUndoSnapshot()
        viewModelScope.launch {
            val updated = graphNodes.value.map { if (it.id in nodeIds) it.copy(groupId = groupName) else it }
            repository.saveNodes(updated)
            notify("Grouped ${nodeIds.size} nodes under '$groupName'.")
        }
    }

    fun connectNodes(sourceId: String, targetId: String) {
        if (sourceId == targetId) return
        val exists = graphConnections.value.any { it.sourceNodeId == sourceId && it.targetNodeId == targetId }
        if (exists) return
        pushUndoSnapshot()
        viewModelScope.launch {
            val src = repository.getNodesOnce(_activeProjectId.value).firstOrNull { it.id == sourceId }
            repository.saveConnection(
                NodeConnectionEntity(
                    id = "conn_${UUID.randomUUID().toString().take(8)}",
                    projectId = _activeProjectId.value,
                    sourceNodeId = sourceId,
                    targetNodeId = targetId,
                    tensorShape = src?.outputShape ?: "[1, 64]"
                )
            )
            validateActiveGraphInternal()
        }
    }

    fun disconnectConnection(connectionId: String) {
        pushUndoSnapshot()
        viewModelScope.launch {
            repository.deleteConnection(connectionId)
            validateActiveGraphInternal()
        }
    }

    fun autoLayoutGraph(snapToGrid: Boolean) {
        pushUndoSnapshot()
        viewModelScope.launch {
            val curNodes = repository.getNodesOnce(_activeProjectId.value)
            val curConns = repository.getConnectionsOnce(_activeProjectId.value)
            val arranged = GraphEngine.autoLayout(curNodes, curConns, snapToGrid)
            repository.saveNodes(arranged)
            validateActiveGraphInternal()
        }
    }

    fun validateActiveGraph() {
        viewModelScope.launch { validateActiveGraphInternal() }
    }

    private suspend fun validateActiveGraphInternal() {
        val curNodes = repository.getNodesOnce(_activeProjectId.value)
        val curConns = repository.getConnectionsOnce(_activeProjectId.value)
        val res = GraphEngine.validateGraph(curNodes, curConns)
        _graphValidation.value = res
        repository.saveNodes(res.updatedNodes)
        repository.saveConnections(res.updatedConnections)
    }

    fun runGraphForwardPass(inputCsv: String) {
        viewModelScope.launch {
            val curNodes = repository.getNodesOnce(_activeProjectId.value)
            val curConns = repository.getConnectionsOnce(_activeProjectId.value)
            val vec = inputCsv.split(",").mapNotNull { it.trim().toFloatOrNull() }.toFloatArray()
                .let { if (it.isEmpty()) floatArrayOf(0.5f, -0.25f, 0.8f, 0.1f) else it }
            val result = GraphEngine.executeForwardPass(curNodes, curConns, vec)
            _forwardPassResult.value = result
            validateActiveGraphInternal()
            repository.log("INFO", "NodeGraph", result.summary)
        }
    }

    fun loadPresetGraph(presetName: String) {
        pushUndoSnapshot()
        val pid = _activeProjectId.value
        fun mkNode(id: String, type: String, label: String, x: Float, y: Float, group: String? = null): NeuralNodeEntity {
            val tpl = NodeCatalog.findTemplate(type)
            return NeuralNodeEntity(
                id = "${id}_${UUID.randomUUID().toString().take(4)}",
                projectId = pid,
                graphName = presetName,
                nodeType = tpl?.nodeType ?: type,
                category = tpl?.category ?: "NEURAL",
                label = label,
                posX = x,
                posY = y,
                width = 190f,
                height = 104f,
                groupId = group,
                propertiesJson = tpl?.defaultPropertiesJson ?: "{}",
                inputShape = tpl?.defaultInputShape ?: "[1, 64]",
                outputShape = tpl?.defaultOutputShape ?: "[1, 64]"
            )
        }

        val (newNodes, newConns) = when (presetName) {
            "Transformer Block" -> {
                val n1 = mkNode("tok", "Text Input", "Text Input", 40f, 160f)
                val n2 = mkNode("tz", "Tokenizer", "BPE Tokenizer", 290f, 160f, "Embed")
                val n3 = mkNode("emb", "Token Embedding", "Token Embed", 540f, 160f, "Embed")
                val n4 = mkNode("rope", "Rotary Positional Embedding", "RoPE", 790f, 160f, "Attention")
                val n5 = mkNode("sa", "Self Attention", "Self Attention", 1040f, 100f, "Attention")
                val n6 = mkNode("rms", "RMSNorm", "RMSNorm", 1290f, 100f, "MLP")
                val n7 = mkNode("ffn", "Feed Forward", "SwiGLU FFN", 1540f, 100f, "MLP")
                val n8 = mkNode("head", "Language Head", "LM Head", 1790f, 160f)
                val n9 = mkNode("out", "Text Output", "Text Output", 2040f, 160f)
                val list = listOf(n1, n2, n3, n4, n5, n6, n7, n8, n9)
                val edges = list.zipWithNext().mapIndexed { i, (a, b) ->
                    NodeConnectionEntity("ce_${i}_${UUID.randomUUID().toString().take(4)}", pid, a.id, b.id)
                }
                list to edges
            }
            "CNN Vision" -> {
                val n1 = mkNode("img", "Image Input", "RGB 224x224", 40f, 160f)
                val n2 = mkNode("c1", "Conv2D", "Conv2D (32)", 290f, 160f, "Backbone")
                val n3 = mkNode("bn", "Batch Normalization", "BatchNorm", 540f, 160f, "Backbone")
                val n4 = mkNode("act", "ReLU", "ReLU", 790f, 160f, "Backbone")
                val n5 = mkNode("pool", "Max Pooling", "MaxPool 2x2", 1040f, 160f, "Backbone")
                val n6 = mkNode("flat", "Flatten", "Flatten", 1290f, 160f)
                val n7 = mkNode("cls", "Classification", "Softmax Head", 1540f, 160f)
                val list = listOf(n1, n2, n3, n4, n5, n6, n7)
                val edges = list.zipWithNext().mapIndexed { i, (a, b) ->
                    NodeConnectionEntity("ce_${i}_${UUID.randomUUID().toString().take(4)}", pid, a.id, b.id)
                }
                list to edges
            }
            "Multimodal Fusion" -> {
                val nImg = mkNode("img", "Image Input", "Vision Input", 40f, 60f, "Encoders")
                val nTxt = mkNode("txt", "Text Input", "Prompt Input", 40f, 260f, "Encoders")
                val nConv = mkNode("conv", "Conv2D", "Patch Conv2D", 290f, 60f, "Encoders")
                val nTok = mkNode("tok", "Tokenizer", "Tokenizer", 290f, 260f, "Encoders")
                val nCross = mkNode("xa", "Cross Attention", "Cross-Modal Attn", 580f, 160f, "Fusion")
                val nNorm = mkNode("ln", "Layer Normalization", "LayerNorm", 840f, 160f, "Fusion")
                val nDense = mkNode("d", "Dense", "Projection (64)", 1090f, 160f)
                val nOut = mkNode("emb", "Embeddings", "Joint Embeddings", 1340f, 160f)
                val edges = listOf(
                    NodeConnectionEntity("cx1_${UUID.randomUUID().toString().take(4)}", pid, nImg.id, nConv.id),
                    NodeConnectionEntity("cx2_${UUID.randomUUID().toString().take(4)}", pid, nTxt.id, nTok.id),
                    NodeConnectionEntity("cx3_${UUID.randomUUID().toString().take(4)}", pid, nConv.id, nCross.id),
                    NodeConnectionEntity("cx4_${UUID.randomUUID().toString().take(4)}", pid, nTok.id, nCross.id),
                    NodeConnectionEntity("cx5_${UUID.randomUUID().toString().take(4)}", pid, nCross.id, nNorm.id),
                    NodeConnectionEntity("cx6_${UUID.randomUUID().toString().take(4)}", pid, nNorm.id, nDense.id),
                    NodeConnectionEntity("cx7_${UUID.randomUUID().toString().take(4)}", pid, nDense.id, nOut.id)
                )
                listOf(nImg, nTxt, nConv, nTok, nCross, nNorm, nDense, nOut) to edges
            }
            else -> {
                val n1 = mkNode("in", "Tensor Input", "Tensor Input", 40f, 160f)
                val n2 = mkNode("d1", "Dense", "Dense (64)", 290f, 100f)
                val n3 = mkNode("act", "GELU", "GELU", 540f, 100f)
                val n4 = mkNode("ln", "Layer Normalization", "LayerNorm", 790f, 100f)
                val n5 = mkNode("out", "Classification", "Classification", 1040f, 160f)
                val list = listOf(n1, n2, n3, n4, n5)
                val edges = list.zipWithNext().mapIndexed { i, (a, b) ->
                    NodeConnectionEntity("ce_${i}_${UUID.randomUUID().toString().take(4)}", pid, a.id, b.id)
                }
                list to edges
            }
        }

        viewModelScope.launch {
            repository.replaceGraph(pid, newNodes, newConns)
            validateActiveGraphInternal()
            notify("Loaded '$presetName' graph (${newNodes.size} nodes).")
        }
    }

    fun exportGraphJsonFile(): File {
        val json = GraphEngine.exportGraphToJson("ActiveGraph", graphNodes.value, graphConnections.value)
        val dir = File(appContext.filesDir, "graphs").apply { mkdirs() }
        val f = File(dir, "graph_${_activeProjectId.value}.json")
        f.writeText(json)
        refreshWorkspaceFiles()
        notify("Saved graph JSON to ${f.name}")
        return f
    }

    fun importGraphFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val text = appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                    ?: error("Empty JSON file")
                val (nodes, conns) = GraphEngine.importGraphFromJson(_activeProjectId.value, text)
                pushUndoSnapshot()
                repository.replaceGraph(_activeProjectId.value, nodes, conns)
                validateActiveGraph()
                notify("Imported ${nodes.size} nodes and ${conns.size} connections.")
            }.onFailure {
                notify("Graph import error: ${it.localizedMessage}")
            }
        }
    }

    // --- TRANSFORMER & MODELS ---
    fun saveTransformerArchitecture(
        name: String,
        kind: String,
        hiddenDim: Int,
        numLayers: Int,
        numHeads: Int,
        vocabSize: Int,
        contextLength: Int,
        ffnDim: Int,
        activation: String,
        normType: String,
        attentionType: String,
        positionalEncoding: String,
        precision: String,
        quantization: String,
        isMoe: Boolean,
        expertCount: Int
    ): TransformerBudget {
        val budget = TransformerEngine.estimateBudget(
            hiddenDim, numLayers, numHeads, vocabSize, contextLength, ffnDim, precision, isMoe, expertCount
        )
        viewModelScope.launch {
            val archId = "arch_${UUID.randomUUID().toString().take(8)}"
            repository.saveArchitecture(
                ArchitectureEntity(
                    id = archId,
                    projectId = _activeProjectId.value,
                    name = name,
                    kind = kind,
                    hiddenDim = hiddenDim,
                    numLayers = numLayers,
                    numHeads = numHeads,
                    vocabSize = vocabSize,
                    contextLength = contextLength,
                    ffnDim = ffnDim,
                    activation = activation,
                    normType = normType,
                    attentionType = attentionType,
                    positionalEncoding = positionalEncoding,
                    precision = precision,
                    quantization = quantization,
                    estimatedParams = budget.totalParams,
                    estimatedRamMb = budget.totalRuntimeMb
                )
            )
            repository.saveModel(
                ModelEntity(
                    id = "model_${UUID.randomUUID().toString().take(8)}",
                    projectId = _activeProjectId.value,
                    name = name,
                    modelType = "Transformer ($kind)",
                    family = kind,
                    buildMode = "FROM_SCRATCH",
                    parameterCount = budget.totalParams,
                    precision = precision,
                    architectureId = archId,
                    configJson = """{"hiddenDim":$hiddenDim,"layers":$numLayers,"heads":$numHeads,"vocab":$vocabSize,"ctx":$contextLength,"attn":"$attentionType","rope":"$positionalEncoding"}"""
                )
            )
            repository.log("INFO", "TransformerStudio", "Saved architecture '$name' (${budget.totalParamsFormatted} params)")
            notify("Saved Transformer '$name' to Model Library.")
        }
        return budget
    }

    fun createModel(
        name: String,
        modelType: String,
        family: String,
        buildMode: String,
        parameterCount: Long,
        precision: String,
        configJson: String
    ) {
        viewModelScope.launch {
            repository.saveModel(
                ModelEntity(
                    id = "model_${UUID.randomUUID().toString().take(8)}",
                    projectId = _activeProjectId.value,
                    name = name.trim(),
                    modelType = modelType,
                    family = family,
                    buildMode = buildMode,
                    parameterCount = parameterCount,
                    precision = precision,
                    architectureId = "custom",
                    configJson = configJson
                )
            )
            repository.log("INFO", "ModelCreator", "Created $modelType '$name' [$buildMode]")
            notify("Model '$name' added to Model Library.")
        }
    }

    // --- DATASETS ---
    fun selectDataset(id: String) {
        _selectedDatasetId.value = id
    }

    fun createBenchmarkCsvDataset() {
        viewModelScope.launch {
            val (ds, files) = DatasetProcessor.createLocalCsvBenchmarkDataset(appContext, _activeProjectId.value)
            repository.saveDataset(ds)
            repository.saveDatasetFiles(files)
            _selectedDatasetId.value = ds.id
            repository.log("INFO", "DatasetEngine", "Generated 180-row 3-class CSV dataset '${ds.name}'.")
            notify("Created local CSV dataset '${ds.name}'.")
        }
    }

    fun importDatasetFiles(datasetName: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val targetId = _selectedDatasetId.value ?: "ds_${UUID.randomUUID().toString().take(8)}"
            val existingDs = repository.getDatasetById(targetId)
            val existingFiles = repository.getDatasetFilesOnce(targetId)
            val existingHashes = existingFiles.map { it.sha256 }.filter { it.isNotBlank() }.toSet()

            val newFiles = DatasetProcessor.importUrisStreaming(appContext, targetId, uris, existingHashes)
            val allFiles = existingFiles + newFiles
            val primaryModality = allFiles.groupBy { it.modality }.maxByOrNull { it.value.size }?.key ?: "MULTIMODAL"

            repository.saveDatasetFiles(newFiles)
            repository.saveDataset(
                DatasetEntity(
                    id = targetId,
                    projectId = _activeProjectId.value,
                    name = existingDs?.name ?: datasetName.ifBlank { "Imported Dataset" },
                    modality = primaryModality,
                    totalFiles = allFiles.size,
                    totalBytes = allFiles.sumOf { it.sizeBytes },
                    duplicateCount = allFiles.count { it.isDuplicate },
                    corruptCount = allFiles.count { it.isCorrupt },
                    version = (existingDs?.version ?: 0) + 1
                )
            )
            _selectedDatasetId.value = targetId
            repository.log("INFO", "DatasetEngine", "Imported ${newFiles.size} files (${newFiles.sumOf { it.sizeBytes }} bytes).")
            notify("Imported ${newFiles.size} file(s).")
        }
    }

    fun cleanSelectedDataset() {
        val dsId = _selectedDatasetId.value ?: return
        viewModelScope.launch {
            val files = repository.getDatasetFilesOnce(dsId)
            val valid = files.filter { !it.isCorrupt && !it.isDuplicate }
            val removed = files.size - valid.size
            // Re-assign deterministic 80/10/10 train/val/test split
            val splitFiles = valid.mapIndexed { idx, f ->
                val mod = idx % 10
                val bucket = when {
                    mod < 8 -> "TRAIN"
                    mod == 8 -> "VAL"
                    else -> "TEST"
                }
                f.copy(splitBucket = bucket)
            }
            val db = repository.getRawDatabase()
            files.filter { it.isCorrupt || it.isDuplicate }.forEach { db.datasetDao().deleteFile(it.id) }
            repository.saveDatasetFiles(splitFiles)
            repository.getDatasetById(dsId)?.let { ds ->
                repository.saveDataset(
                    ds.copy(
                        totalFiles = splitFiles.size,
                        totalBytes = splitFiles.sumOf { it.sizeBytes },
                        duplicateCount = 0,
                        corruptCount = 0,
                        isCleaned = true,
                        version = ds.version + 1
                    )
                )
            }
            notify("Cleaned dataset: removed $removed duplicate/corrupt entries & applied 80/10/10 split.")
        }
    }

    // --- MULTIMODAL STUDIO ---
    fun loadImageFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = MultimodalEngines.loadScaledBitmap(appContext, uri, 512)
            _selectedImageBitmap.value = bmp
            if (bmp != null) {
                val emb = MultimodalEngines.computeImageColorEmbedding(bmp)
                _imageEmbeddingPreview.value = emb.take(8).joinToString(", ") { "%.3f".format(it) }
            }
        }
    }

    fun enhanceSelectedImage(mode: String) {
        val cur = _selectedImageBitmap.value ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val enhanced = MultimodalEngines.enhanceBitmap(cur, mode)
            _selectedImageBitmap.value = enhanced
        }
    }

    fun analyzeImageWithGemini(prompt: String) {
        val bmp = _selectedImageBitmap.value
        if (bmp == null) {
            notify("Select an image first using Photo Picker.")
            return
        }
        viewModelScope.launch {
            _isAiBusy.value = true
            try {
                _aiResponseText.value = geminiEngine.analyzeMultimodal(prompt, listOf(bmp))
            } catch (e: Exception) {
                _aiResponseText.value = "Multimodal AI error: ${e.localizedMessage}"
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun generateImageWithGemini(prompt: String) {
        viewModelScope.launch {
            _isAiBusy.value = true
            try {
                val (bmp, text) = geminiEngine.generateImage(prompt)
                _generatedBitmap.value = bmp
                _aiResponseText.value = text.ifBlank { if (bmp != null) "Generated image via Gemini Nano Banana." else "No image returned." }
            } catch (e: Exception) {
                _aiResponseText.value = "Image generation error: ${e.localizedMessage}"
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun extractVideoFramesFromUri(uri: Uri) {
        viewModelScope.launch {
            val frames = MultimodalEngines.extractVideoFrames(appContext, uri, 4)
            _videoFrames.value = frames
            notify("Extracted ${frames.size} video keyframes.")
        }
    }

    fun summarizeVideoFramesWithGemini() {
        val frames = _videoFrames.value
        if (frames.isEmpty()) {
            notify("Pick a video first to extract keyframes.")
            return
        }
        viewModelScope.launch {
            _isAiBusy.value = true
            try {
                _aiResponseText.value = geminiEngine.analyzeMultimodal(
                    "Analyze these sequential video keyframes: describe the scene, actions, objects, and temporal progression.",
                    frames
                )
            } catch (e: Exception) {
                _aiResponseText.value = "Video AI error: ${e.localizedMessage}"
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun analyzePcmBuffer(pcm: ShortArray) {
        _audioReport.value = MultimodalEngines.analyzePcmSamples(pcm)
    }

    fun loadMesh3D(uri: Uri?, preset: String = "Octahedron") {
        viewModelScope.launch(Dispatchers.IO) {
            _activeMesh3D.value = MultimodalEngines.parseObjOrBuiltInMesh(appContext, uri, preset)
        }
    }

    // --- TRAINING ENGINE ---
    fun runTrainingPreflight(model: ModelEntity?, dataset: DatasetEntity?, batchSize: Int) {
        val params = model?.parameterCount ?: 18_432L
        val bytes = dataset?.totalBytes ?: 1024L
        _preflightReport.value = trainer.calculatePreflight(params, bytes, batchSize)
    }

    fun startOnDeviceTraining(
        model: ModelEntity,
        dataset: DatasetEntity,
        epochs: Int,
        batchSize: Int,
        learningRate: Double,
        useWorkManager: Boolean = false
    ) {
        val jobId = "job_${UUID.randomUUID().toString().take(8)}"
        val preflight = trainer.calculatePreflight(model.parameterCount, dataset.totalBytes, batchSize)
        val job = TrainingJobEntity(
            id = jobId,
            projectId = _activeProjectId.value,
            modelId = model.id,
            datasetId = dataset.id,
            name = "${model.name} Training",
            mode = "ON_DEVICE_CPU",
            status = "QUEUED",
            totalEpochs = epochs,
            learningRate = learningRate,
            batchSize = batchSize,
            estimatedRamMb = preflight.estimatedRamMb,
            estimatedStorageMb = preflight.estimatedStorageMb
        )
        _selectedTrainingJobId.value = jobId

        viewModelScope.launch {
            repository.saveTrainingJob(job)
            if (useWorkManager) {
                BackgroundStudioWorker.enqueueTraining(appContext, jobId)
                notify("Enqueued background WorkManager training job.")
            } else {
                activeTrainingJob?.cancel()
                activeTrainingJob = launch {
                    val files = repository.getDatasetFilesOnce(dataset.id)
                    val (samples, labels) = DatasetProcessor.extractNumericSamplesFromDataset(appContext, files)
                    if (samples.isEmpty()) {
                        repository.saveTrainingJob(job.copy(status = "FAILED", errorMessage = "Dataset has no extractable samples."))
                        notify("Training failed: dataset has no samples.")
                        return@launch
                    }
                    val res = trainer.trainOnDeviceMlp(job, samples, labels, hiddenDim = 32)
                    res.onSuccess { weights ->
                        // Register checkpoint as loadable local model
                        val ckptFile = File(appContext.filesDir, "checkpoints/${job.projectId}/${model.id}_$jobId.nasm")
                        if (ckptFile.exists()) {
                            repository.saveLocalModel(runtimeEngine.inspectAndRegisterFile(ckptFile).copy(name = "${model.name} (Trained)"))
                        }
                        refreshWorkspaceFiles()
                        notify("Training finished (${weights.labels.size} classes).")
                    }.onFailure { err ->
                        repository.saveTrainingJob(job.copy(status = "FAILED", errorMessage = err.localizedMessage))
                        notify("Training error: ${err.localizedMessage}")
                    }
                }
            }
        }
    }

    fun connectRemoteTrainingWebSocket(wsUrl: String, modelId: String, datasetId: String) {
        val jobId = "job_ws_${UUID.randomUUID().toString().take(8)}"
        val job = TrainingJobEntity(
            id = jobId,
            projectId = _activeProjectId.value,
            modelId = modelId,
            datasetId = datasetId,
            name = "Remote GPU Job",
            mode = "REMOTE_WEBSOCKET_GPU",
            status = "RUNNING",
            remoteEndpoint = wsUrl
        )
        _selectedTrainingJobId.value = jobId
        viewModelScope.launch { repository.saveTrainingJob(job) }

        activeWebSocket?.close(1000, "Replacing stream")
        activeWebSocket = networkClient.openTrainingWebSocket(
            wsUrl = wsUrl,
            onMessage = { msg ->
                viewModelScope.launch {
                    runCatching {
                        val obj = JSONObject(msg)
                        repository.insertMetric(
                            TrainingMetricEntity(
                                jobId = jobId,
                                epoch = obj.optInt("epoch", 1),
                                step = obj.optInt("step", 1),
                                trainLoss = obj.optDouble("train_loss", 0.0).toFloat(),
                                valLoss = obj.optDouble("val_loss", 0.0).toFloat(),
                                accuracy = obj.optDouble("accuracy", 0.0).toFloat(),
                                precisionScore = obj.optDouble("precision", 0.0).toFloat(),
                                recallScore = obj.optDouble("recall", 0.0).toFloat(),
                                f1Score = obj.optDouble("f1", 0.0).toFloat(),
                                learningRate = obj.optDouble("lr", 0.001).toFloat(),
                                samplesPerSec = obj.optDouble("samples_per_sec", 0.0).toFloat(),
                                tokensPerSec = obj.optDouble("tokens_per_sec", 0.0).toFloat(),
                                cpuUsagePercent = obj.optDouble("gpu_util", 0.0).toFloat(),
                                ramUsedMb = obj.optDouble("vram_mb", 0.0).toFloat()
                            )
                        )
                    }
                }
            },
            onError = { err ->
                viewModelScope.launch {
                    repository.saveTrainingJob(job.copy(status = "FAILED", errorMessage = err))
                    repository.log("ERROR", "RemoteGPU", err)
                    notify("WebSocket error: $err")
                }
            },
            onClosed = {
                viewModelScope.launch {
                    repository.saveTrainingJob(job.copy(status = "COMPLETED"))
                }
            }
        )
    }

    fun pauseTraining() { trainer.isPaused = true }
    fun resumeTraining() { trainer.isPaused = false }
    fun stopTraining() { trainer.isStopped = true; activeWebSocket?.close(1000, "Stopped by user") }
    fun selectTrainingJob(jobId: String) { _selectedTrainingJobId.value = jobId }

    // --- MODEL TESTING & EVALUATION ---
    fun runEvaluationBenchmark(model: ModelEntity, dataset: DatasetEntity) {
        viewModelScope.launch(Dispatchers.Default) {
            val weightsFile = model.weightsPath?.let { File(it) }?.takeIf { it.exists() }
            if (weightsFile == null) {
                notify("Train or attach a .nasm weights file to '${model.name}' before benchmarking.")
                return@launch
            }
            val weights = NasmModelWeights.fromJson(weightsFile.readText()) ?: return@launch
            val files = repository.getDatasetFilesOnce(dataset.id)
            val (samples, _) = DatasetProcessor.extractNumericSamplesFromDataset(appContext, files)
            if (samples.isEmpty()) {
                notify("Dataset has no samples to evaluate.")
                return@launch
            }

            val startNs = System.nanoTime()
            var correct = 0
            val classes = weights.outputDim
            val tp = IntArray(classes)
            val fp = IntArray(classes)
            val fn = IntArray(classes)

            for ((x, y) in samples) {
                val probs = weights.predict(x)
                val pred = probs.indices.maxByOrNull { probs[it] } ?: 0
                val target = y.coerceIn(0, classes - 1)
                if (pred == target) {
                    correct++
                    tp[target]++
                } else {
                    fp[pred]++
                    fn[target]++
                }
            }
            val totalMs = ((System.nanoTime() - startNs) / 1_000_000f).coerceAtLeast(0.5f)
            val avgLatency = totalMs / samples.size
            val throughput = samples.size / (totalMs / 1000f)
            val acc = correct.toFloat() / samples.size
            val prec = (0 until classes).map { c -> if (tp[c] + fp[c] > 0) tp[c].toFloat() / (tp[c] + fp[c]) else 0f }.average().toFloat()
            val rec = (0 until classes).map { c -> if (tp[c] + fn[c] > 0) tp[c].toFloat() / (tp[c] + fn[c]) else 0f }.average().toFloat()
            val f1 = if (prec + rec > 0f) 2f * prec * rec / (prec + rec) else 0f
            val snap = SystemMonitor.capture(appContext)

            repository.saveEvaluationReport(
                EvaluationReportEntity(
                    id = "eval_${UUID.randomUUID().toString().take(8)}",
                    modelId = model.id,
                    modelName = model.name,
                    datasetId = dataset.id,
                    benchmarkSuite = "Classification + Latency + Memory",
                    accuracy = acc,
                    precisionScore = prec,
                    recallScore = rec,
                    f1Score = f1,
                    avgLatencyMs = avgLatency,
                    throughputSamplesPerSec = throughput,
                    peakMemoryMb = snap.appHeapUsedMb.toFloat(),
                    detailsJson = """{"samples":${samples.size},"correct":$correct}"""
                )
            )
            notify("Evaluation complete: Acc=${"%.1f".format(acc * 100)}%, F1=${"%.3f".format(f1)}")
        }
    }

    // --- MULTI-AGENT, TOOLS, SKILLS, WORKFLOWS ---
    fun runAgentPrompt(agent: AgentEntity, prompt: String, requireApproval: Boolean) {
        viewModelScope.launch {
            _isAiBusy.value = true
            try {
                val task = agentOrchestrator.runAgentTask(agent, prompt, _activeProjectId.value, requireApproval)
                _aiResponseText.value = task.outputText.ifBlank { task.toolExecutionTrace }
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun approveAgentTask(task: AgentTaskEntity) {
        viewModelScope.launch {
            val agent = agents.value.firstOrNull { it.id == task.agentId } ?: return@launch
            _isAiBusy.value = true
            try {
                val res = agentOrchestrator.executeApprovedTask(agent, task)
                _aiResponseText.value = res.outputText
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun updateAgentConfig(agent: AgentEntity) {
        viewModelScope.launch { repository.saveAgent(agent) }
    }

    fun executeToolNow(tool: ToolEntity) {
        viewModelScope.launch {
            val out = agentOrchestrator.executeTool(tool.id, _activeProjectId.value)
            repository.saveTool(tool.copy(lastExecutionLog = out))
            notify(out)
        }
    }

    fun toggleToolEnabled(tool: ToolEntity) {
        viewModelScope.launch { repository.saveTool(tool.copy(isEnabled = !tool.isEnabled)) }
    }

    fun createCustomTool(name: String, category: String, description: String) {
        viewModelScope.launch {
            repository.saveTool(
                ToolEntity(
                    id = "tool_custom_${UUID.randomUUID().toString().take(6)}",
                    name = name.trim(),
                    category = category,
                    description = description.trim(),
                    isBuiltIn = false
                )
            )
            notify("Created custom tool '$name'.")
        }
    }

    fun createSkill(name: String, category: String, description: String, promptTemplate: String) {
        viewModelScope.launch {
            repository.saveSkill(
                SkillEntity(
                    id = "skill_${UUID.randomUUID().toString().take(6)}",
                    name = name.trim(),
                    category = category,
                    description = description.trim(),
                    promptTemplate = promptTemplate.trim(),
                    boundToolIds = "tool_graph_validate,tool_sys_telemetry"
                )
            )
            notify("Saved skill '$name'.")
        }
    }

    fun runWorkflow(workflow: WorkflowEntity, approved: Boolean = false) {
        viewModelScope.launch {
            val exec = workflowEngine.executeWorkflow(workflow, _activeProjectId.value, approvalGranted = approved)
            notify("Workflow '${workflow.name}': ${exec.status}")
        }
    }

    fun saveWorkflowSteps(workflow: WorkflowEntity, stepsJson: String) {
        viewModelScope.launch {
            repository.saveWorkflow(workflow.copy(stepsJson = stepsJson, updatedAt = System.currentTimeMillis()))
        }
    }

    // --- HUGGING FACE, APIs, DATABASES ---
    fun searchHuggingFace(query: String, isDataset: Boolean) {
        viewModelScope.launch {
            _hfBusy.value = true
            val hfToken = getDecryptedApiKeyForProvider("Hugging Face")
            if (isDataset) {
                networkClient.searchHuggingFaceDatasets(query, hfToken).onSuccess {
                    _hfDatasets.value = it
                }.onFailure { notify("HF Dataset search failed: ${it.localizedMessage}") }
            } else {
                networkClient.searchHuggingFaceModels(query, hfToken).onSuccess {
                    _hfModels.value = it
                }.onFailure { notify("HF Model search failed: ${it.localizedMessage}") }
            }
            _hfBusy.value = false
        }
    }

    fun verifyAndSaveHfToken(token: String) {
        viewModelScope.launch {
            _hfBusy.value = true
            networkClient.verifyHuggingFaceToken(token).onSuccess { status ->
                _hfAuthStatus.value = status
                saveApiConfig("Hugging Face", "https://huggingface.co/api", token, "BEARER", "{}", "meta-llama/Llama-3.2-1B")
                notify(status)
            }.onFailure {
                _hfAuthStatus.value = it.localizedMessage ?: "Auth failed"
                notify("HF Auth error: ${it.localizedMessage}")
            }
            _hfBusy.value = false
        }
    }

    fun createHfModelRepo(repoName: String, isPrivate: Boolean) {
        viewModelScope.launch {
            val token = getDecryptedApiKeyForProvider("Hugging Face")
            if (token.isBlank()) {
                notify("Authenticate a Hugging Face token first.")
                return@launch
            }
            _hfBusy.value = true
            networkClient.createHuggingFaceRepo(token, repoName, "model", isPrivate).onSuccess { url ->
                notify("Created HF repository: $url")
            }.onFailure {
                notify("Repo creation failed: ${it.localizedMessage}")
            }
            _hfBusy.value = false
        }
    }

    fun downloadHfConfigFile(modelId: String) {
        viewModelScope.launch {
            _hfBusy.value = true
            val token = getDecryptedApiKeyForProvider("Hugging Face")
            val dir = File(appContext.filesDir, "local_models").apply { mkdirs() }
            val safe = modelId.replace("/", "_")
            val dest = File(dir, "${safe}_config.json")
            val url = "https://huggingface.co/$modelId/resolve/main/config.json"
            networkClient.downloadFileStreaming(url, dest, token).onSuccess { bytes ->
                repository.saveLocalModel(runtimeEngine.inspectAndRegisterFile(dest).copy(name = "$modelId config"))
                refreshWorkspaceFiles()
                notify("Downloaded $modelId config.json ($bytes bytes).")
            }.onFailure {
                notify("Download failed: ${it.localizedMessage}")
            }
            _hfBusy.value = false
        }
    }

    private suspend fun getDecryptedApiKeyForProvider(provider: String): String {
        val cfg = repository.getApiConfigsOnce().firstOrNull { it.providerName.equals(provider, ignoreCase = true) }
            ?: return ""
        return KeystoreCryptoManager.decrypt(cfg.encryptedApiKey)
    }

    fun saveApiConfig(
        provider: String,
        baseUrl: String,
        rawSecret: String,
        authType: String,
        customHeadersJson: String,
        modelId: String
    ) {
        viewModelScope.launch {
            val encrypted = KeystoreCryptoManager.encrypt(rawSecret)
            val masked = KeystoreCryptoManager.maskSecret(rawSecret)
            repository.saveApiConfig(
                ApiConfigEntity(
                    id = "api_${provider.lowercase().replace(" ", "_")}",
                    providerName = provider,
                    baseUrl = baseUrl.trim(),
                    encryptedApiKey = encrypted,
                    maskedPreview = masked,
                    authType = authType,
                    customHeadersJson = customHeadersJson,
                    modelIdentifier = modelId.trim()
                )
            )
            repository.log("AUDIT", "ApiManager", "Saved Keystore-encrypted credential for $provider ($masked)")
            notify("Saved encrypted API config for $provider.")
        }
    }

    fun testApiConfig(config: ApiConfigEntity) {
        viewModelScope.launch {
            val secret = KeystoreCryptoManager.decrypt(config.encryptedApiKey)
            val res = networkClient.testHttpEndpoint(config.baseUrl, config.authType, secret, config.customHeadersJson)
            repository.saveApiConfig(
                config.copy(
                    requestCount = config.requestCount + 1,
                    errorCount = config.errorCount + if (res.success) 0 else 1,
                    lastStatus = res.summary,
                    updatedAt = System.currentTimeMillis()
                )
            )
            notify("${config.providerName}: ${res.summary}")
        }
    }

    fun deleteApiConfig(id: String) {
        viewModelScope.launch { repository.deleteApiConfig(id) }
    }

    fun addDatabaseConnection(name: String, dbType: String, hostOrUri: String, credential: String) {
        viewModelScope.launch {
            repository.saveDatabaseConnection(
                DatabaseConnectionEntity(
                    id = "db_${UUID.randomUUID().toString().take(8)}",
                    name = name.trim(),
                    dbType = dbType,
                    hostOrUri = hostOrUri.trim(),
                    encryptedCredential = KeystoreCryptoManager.encrypt(credential),
                    status = if (dbType == "SQLite") "CONNECTED" else "CONFIGURED"
                )
            )
            notify("Saved $dbType connection '$name'.")
        }
    }

    fun runLocalSqliteInspection(sqlQuery: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val trimmed = sqlQuery.trim()
            if (!trimmed.lowercase().startsWith("select") && !trimmed.lowercase().startsWith("pragma")) {
                _sqlQueryOutput.value = "Only read-only SELECT / PRAGMA queries are permitted in Studio Inspector."
                return@launch
            }
            runCatching {
                val dbFile = appContext.getDatabasePath("neural_ai_studio.db")
                val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                val sb = StringBuilder()
                db.rawQuery(trimmed, null).use { cursor ->
                    val cols = cursor.columnNames
                    sb.append(cols.joinToString(" | ")).append('\n')
                    sb.append("-".repeat(40)).append('\n')
                    var rows = 0
                    while (cursor.moveToNext() && rows < 25) {
                        val vals = (0 until cols.size).map { idx -> cursor.getString(idx) ?: "NULL" }
                        sb.append(vals.joinToString(" | ")).append('\n')
                        rows++
                    }
                    sb.append("\nReturned $rows row(s).")
                }
                db.close()
                _sqlQueryOutput.value = sb.toString()
            }.onFailure {
                _sqlQueryOutput.value = "SQLite query error: ${it.localizedMessage}"
            }
        }
    }

    // --- LOCAL AI, OPTIMIZATION, EXPORT, RUNTIME ---
    fun importLocalModel(uri: Uri) {
        viewModelScope.launch {
            runtimeEngine.importLocalModelUri(uri).onSuccess {
                repository.saveLocalModel(it)
                refreshWorkspaceFiles()
                notify("Imported local ${it.format} model '${it.name}'.")
            }.onFailure {
                notify("Local import failed: ${it.localizedMessage}")
            }
        }
    }

    fun optimizeModelWeights(model: ModelEntity, technique: String) {
        viewModelScope.launch(Dispatchers.Default) {
            val existingWeights = model.weightsPath?.let { File(it) }?.takeIf { it.exists() }
                ?.let { NasmModelWeights.fromJson(it.readText()) }
            val tensor = existingWeights?.let { it.w1 + it.w2 }
                ?: FloatArray(model.parameterCount.coerceIn(64, 4096).toInt()) { i -> ((i % 29) - 14) * 0.035f }
            val (_, result) = ModelOptimizationEngine.optimizeWeights(tensor, technique)
            _lastOptimization.value = result
            repository.saveModel(model.copy(precision = technique.substringBefore("_")))
            repository.log("INFO", "Optimizer", result.summary)
            notify(result.summary)
        }
    }

    fun exportModelToFormat(model: ModelEntity, format: String, quantization: String) {
        viewModelScope.launch {
            ModelExportEngine.exportModel(appContext, model, format, quantization).onSuccess { exportEntity ->
                repository.saveModelExport(exportEntity)
                refreshWorkspaceFiles()
                repository.log("INFO", "ExportCenter", exportEntity.conversionLog)
                notify("Exported ${model.name} to $format (${exportEntity.sizeBytes} bytes).")
            }.onFailure {
                notify("Export failed: ${it.localizedMessage}")
            }
        }
    }

    fun loadIntoAndroidRuntime(modelFile: LocalModelFileEntity, delegate: String) {
        runtimeEngine.loadModel(modelFile, delegate).onSuccess { msg ->
            _loadedRuntimeModel.value = modelFile
            notify(msg)
        }.onFailure {
            notify("Runtime load failed: ${it.localizedMessage}")
        }
    }

    fun unloadAndroidRuntime() {
        runtimeEngine.unloadModel()
        _loadedRuntimeModel.value = null
        _runtimeResult.value = null
    }

    fun runAndroidRuntimeInference(vectorCsv: String) {
        val vec = vectorCsv.split(",").mapNotNull { it.trim().toFloatOrNull() }.toFloatArray()
            .let { if (it.isEmpty()) floatArrayOf(0.8f, 0.2f, -0.4f, 1.1f) else it }
        _runtimeResult.value = runtimeEngine.runInference(vec)
    }

    fun runLocalTextInferenceWithGemini(prompt: String) {
        viewModelScope.launch {
            _isAiBusy.value = true
            _aiResponseText.value = ""
            try {
                geminiEngine.streamText(prompt, preferFastLite = true) { partial ->
                    _aiResponseText.value = partial
                }
            } catch (e: Exception) {
                _aiResponseText.value = "Inference error: ${e.localizedMessage}"
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    // --- FILE MANAGER & ZIP ---
    fun refreshWorkspaceFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            val files = appContext.filesDir.walkTopDown()
                .filter { it.isFile }
                .sortedByDescending { it.lastModified() }
                .toList()
            _workspaceFiles.value = files
        }
    }

    fun createWorkspaceFolder(name: String) {
        val clean = name.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        if (clean.isNotBlank()) {
            File(appContext.filesDir, clean).mkdirs()
            refreshWorkspaceFiles()
            notify("Created folder '$clean'.")
        }
    }

    fun deleteWorkspaceFile(file: File) {
        if (file.exists()) {
            file.delete()
            refreshWorkspaceFiles()
            notify("Deleted ${file.name}")
        }
    }

    fun exportWorkspaceZip(targetUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                appContext.contentResolver.openOutputStream(targetUri)?.use { out ->
                    ZipOutputStream(out).use { zos ->
                        appContext.filesDir.walkTopDown().filter { it.isFile }.forEach { f ->
                            val rel = f.relativeTo(appContext.filesDir).path
                            zos.putNextEntry(ZipEntry(rel))
                            f.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
                notify("Exported full workspace ZIP archive.")
            }.onFailure {
                notify("ZIP export failed: ${it.localizedMessage}")
            }
        }
    }

    fun importWorkspaceZip(sourceUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val canonicalRoot = appContext.filesDir.canonicalPath
                appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                    ZipInputStream(input).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val outFile = File(appContext.filesDir, entry.name)
                                // Prevent Zip Slip path traversal
                                if (outFile.canonicalPath.startsWith(canonicalRoot + File.separator)) {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).use { zis.copyTo(it) }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
                refreshWorkspaceFiles()
                notify("Imported workspace ZIP archive.")
            }.onFailure {
                notify("ZIP import failed: ${it.localizedMessage}")
            }
        }
    }

    fun clearDiagnosticLogs() {
        viewModelScope.launch { repository.clearLogs() }
    }
}
