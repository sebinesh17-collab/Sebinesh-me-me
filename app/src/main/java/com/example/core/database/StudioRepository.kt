package com.example.core.database

import android.content.Context
import kotlinx.coroutines.flow.Flow

class StudioRepository(context: Context) {
    private val db = NeuralStudioDatabase.getInstance(context)
    private val projectDao = db.projectDao()
    private val graphDao = db.neuralGraphDao()
    private val modelDao = db.modelArchitectureDao()
    private val datasetDao = db.datasetDao()
    private val trainingDao = db.trainingDao()
    private val agentDao = db.agentToolWorkflowDao()
    private val connectivityDao = db.connectivityRuntimeDao()
    private val logsDao = db.logsAndSettingsDao()

    suspend fun initializeWorkspace() {
        StudioSeeder.ensureSeeded(db)
    }

    // Projects
    fun observeProjects(): Flow<List<ProjectEntity>> = projectDao.observeProjects()
    suspend fun getProject(id: String) = projectDao.getById(id)
    suspend fun saveProject(project: ProjectEntity) = projectDao.upsert(project)
    suspend fun deleteProject(id: String) = projectDao.deleteById(id)

    // Neural Graph
    fun observeNodes(projectId: String) = graphDao.observeNodes(projectId)
    suspend fun getNodesOnce(projectId: String) = graphDao.getNodesOnce(projectId)
    suspend fun saveNode(node: NeuralNodeEntity) = graphDao.upsertNode(node)
    suspend fun saveNodes(nodes: List<NeuralNodeEntity>) = graphDao.upsertNodes(nodes)
    suspend fun deleteNode(nodeId: String) {
        graphDao.deleteConnectionsForNode(nodeId)
        graphDao.deleteNode(nodeId)
    }
    suspend fun replaceGraph(projectId: String, nodes: List<NeuralNodeEntity>, connections: List<NodeConnectionEntity>) {
        graphDao.clearProjectConnections(projectId)
        graphDao.clearProjectNodes(projectId)
        graphDao.upsertNodes(nodes)
        graphDao.upsertConnections(connections)
    }

    fun observeConnections(projectId: String) = graphDao.observeConnections(projectId)
    suspend fun getConnectionsOnce(projectId: String) = graphDao.getConnectionsOnce(projectId)
    suspend fun saveConnection(conn: NodeConnectionEntity) = graphDao.upsertConnection(conn)
    suspend fun saveConnections(conns: List<NodeConnectionEntity>) = graphDao.upsertConnections(conns)
    suspend fun deleteConnection(id: String) = graphDao.deleteConnection(id)

    // Models & Architectures
    fun observeArchitectures() = modelDao.observeArchitectures()
    suspend fun saveArchitecture(arch: ArchitectureEntity) = modelDao.upsertArchitecture(arch)
    fun observeModels() = modelDao.observeModels()
    suspend fun getModelById(id: String) = modelDao.getModelById(id)
    suspend fun saveModel(model: ModelEntity) = modelDao.upsertModel(model)
    suspend fun deleteModel(id: String) = modelDao.deleteModel(id)

    // Datasets
    fun observeDatasets() = datasetDao.observeDatasets()
    suspend fun getDatasetById(id: String) = datasetDao.getDatasetById(id)
    suspend fun saveDataset(dataset: DatasetEntity) = datasetDao.upsertDataset(dataset)
    suspend fun deleteDataset(id: String) = datasetDao.deleteDataset(id)
    fun observeDatasetFiles(datasetId: String) = datasetDao.observeDatasetFiles(datasetId)
    suspend fun getDatasetFilesOnce(datasetId: String) = datasetDao.getDatasetFilesOnce(datasetId)
    suspend fun saveDatasetFiles(files: List<DatasetFileEntity>) = datasetDao.upsertFiles(files)

    // Training
    fun observeTrainingJobs() = trainingDao.observeTrainingJobs()
    suspend fun getTrainingJob(jobId: String) = trainingDao.getJobById(jobId)
    suspend fun saveTrainingJob(job: TrainingJobEntity) = trainingDao.upsertJob(job)
    fun observeMetricsForJob(jobId: String) = trainingDao.observeMetricsForJob(jobId)
    suspend fun insertMetric(metric: TrainingMetricEntity) = trainingDao.insertMetric(metric)
    fun observeCheckpoints() = trainingDao.observeCheckpoints()
    suspend fun saveCheckpoint(checkpoint: CheckpointEntity) = trainingDao.insertCheckpoint(checkpoint)
    fun observeExperiments() = trainingDao.observeExperiments()
    suspend fun saveExperiment(exp: ExperimentEntity) = trainingDao.upsertExperiment(exp)

    // Agents, Tools, Skills, Workflows
    fun observeAgents() = agentDao.observeAgents()
    suspend fun saveAgent(agent: AgentEntity) = agentDao.upsertAgent(agent)
    fun observeAgentTasks() = agentDao.observeAgentTasks()
    suspend fun saveAgentTask(task: AgentTaskEntity) = agentDao.upsertAgentTask(task)
    fun observeTools() = agentDao.observeTools()
    suspend fun getToolsOnce() = agentDao.getToolsOnce()
    suspend fun saveTool(tool: ToolEntity) = agentDao.upsertTool(tool)
    suspend fun deleteTool(id: String) = agentDao.deleteTool(id)
    fun observeSkills() = agentDao.observeSkills()
    suspend fun saveSkill(skill: SkillEntity) = agentDao.upsertSkill(skill)
    suspend fun deleteSkill(id: String) = agentDao.deleteSkill(id)
    fun observeWorkflows() = agentDao.observeWorkflows()
    suspend fun saveWorkflow(wf: WorkflowEntity) = agentDao.upsertWorkflow(wf)
    fun observeWorkflowExecutions() = agentDao.observeWorkflowExecutions()
    suspend fun saveWorkflowExecution(exec: WorkflowExecutionEntity) = agentDao.upsertWorkflowExecution(exec)

    // Connectivity, Runtime, Exports, Evaluations
    fun observeApiConfigs() = connectivityDao.observeApiConfigs()
    suspend fun getApiConfigsOnce() = connectivityDao.getApiConfigsOnce()
    suspend fun saveApiConfig(config: ApiConfigEntity) = connectivityDao.upsertApiConfig(config)
    suspend fun deleteApiConfig(id: String) = connectivityDao.deleteApiConfig(id)
    fun observeDatabaseConnections() = connectivityDao.observeDatabaseConnections()
    suspend fun saveDatabaseConnection(conn: DatabaseConnectionEntity) = connectivityDao.upsertDatabaseConnection(conn)
    suspend fun deleteDatabaseConnection(id: String) = connectivityDao.deleteDatabaseConnection(id)
    fun observeLocalModels() = connectivityDao.observeLocalModels()
    suspend fun saveLocalModel(file: LocalModelFileEntity) = connectivityDao.upsertLocalModel(file)
    suspend fun deleteLocalModel(id: String) = connectivityDao.deleteLocalModel(id)
    fun observeModelExports() = connectivityDao.observeModelExports()
    suspend fun saveModelExport(export: ModelExportEntity) = connectivityDao.insertModelExport(export)
    fun observeEvaluationReports() = connectivityDao.observeEvaluationReports()
    suspend fun saveEvaluationReport(report: EvaluationReportEntity) = connectivityDao.insertEvaluationReport(report)

    // Logs & Settings
    fun observeLogs() = logsDao.observeLogs()
    suspend fun log(level: String, source: String, message: String) {
        logsDao.insertLog(LogEntryEntity(level = level, source = source, message = message))
    }
    suspend fun clearLogs() = logsDao.clearLogs()

    fun getRawDatabase(): NeuralStudioDatabase = db
}
