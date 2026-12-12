package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE isArchived = 0 ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface NeuralGraphDao {
    @Query("SELECT * FROM neural_nodes WHERE projectId = :projectId")
    fun observeNodes(projectId: String): Flow<List<NeuralNodeEntity>>

    @Query("SELECT * FROM neural_nodes WHERE projectId = :projectId")
    suspend fun getNodesOnce(projectId: String): List<NeuralNodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNodes(nodes: List<NeuralNodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNode(node: NeuralNodeEntity)

    @Query("DELETE FROM neural_nodes WHERE id = :nodeId")
    suspend fun deleteNode(nodeId: String)

    @Query("DELETE FROM neural_nodes WHERE projectId = :projectId")
    suspend fun clearProjectNodes(projectId: String)

    @Query("SELECT * FROM node_connections WHERE projectId = :projectId")
    fun observeConnections(projectId: String): Flow<List<NodeConnectionEntity>>

    @Query("SELECT * FROM node_connections WHERE projectId = :projectId")
    suspend fun getConnectionsOnce(projectId: String): List<NodeConnectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConnections(connections: List<NodeConnectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConnection(connection: NodeConnectionEntity)

    @Query("DELETE FROM node_connections WHERE id = :id")
    suspend fun deleteConnection(id: String)

    @Query("DELETE FROM node_connections WHERE sourceNodeId = :nodeId OR targetNodeId = :nodeId")
    suspend fun deleteConnectionsForNode(nodeId: String)

    @Query("DELETE FROM node_connections WHERE projectId = :projectId")
    suspend fun clearProjectConnections(projectId: String)
}

@Dao
interface ModelArchitectureDao {
    @Query("SELECT * FROM architectures ORDER BY createdAt DESC")
    fun observeArchitectures(): Flow<List<ArchitectureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArchitecture(arch: ArchitectureEntity)

    @Query("SELECT * FROM models ORDER BY createdAt DESC")
    fun observeModels(): Flow<List<ModelEntity>>

    @Query("SELECT * FROM models WHERE id = :id")
    suspend fun getModelById(id: String): ModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModel(model: ModelEntity)

    @Query("DELETE FROM models WHERE id = :id")
    suspend fun deleteModel(id: String)
}

@Dao
interface DatasetDao {
    @Query("SELECT * FROM datasets ORDER BY createdAt DESC")
    fun observeDatasets(): Flow<List<DatasetEntity>>

    @Query("SELECT * FROM datasets WHERE id = :id")
    suspend fun getDatasetById(id: String): DatasetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDataset(dataset: DatasetEntity)

    @Query("DELETE FROM datasets WHERE id = :id")
    suspend fun deleteDataset(id: String)

    @Query("SELECT * FROM dataset_files WHERE datasetId = :datasetId ORDER BY importedAt DESC")
    fun observeDatasetFiles(datasetId: String): Flow<List<DatasetFileEntity>>

    @Query("SELECT * FROM dataset_files WHERE datasetId = :datasetId")
    suspend fun getDatasetFilesOnce(datasetId: String): List<DatasetFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFiles(files: List<DatasetFileEntity>)

    @Query("DELETE FROM dataset_files WHERE id = :id")
    suspend fun deleteFile(id: String)
}

@Dao
interface TrainingDao {
    @Query("SELECT * FROM training_jobs ORDER BY startedAt DESC")
    fun observeTrainingJobs(): Flow<List<TrainingJobEntity>>

    @Query("SELECT * FROM training_jobs WHERE id = :jobId")
    suspend fun getJobById(jobId: String): TrainingJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: TrainingJobEntity)

    @Query("SELECT * FROM training_metrics WHERE jobId = :jobId ORDER BY step ASC")
    fun observeMetricsForJob(jobId: String): Flow<List<TrainingMetricEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMetric(metric: TrainingMetricEntity)

    @Query("SELECT * FROM checkpoints ORDER BY createdAt DESC")
    fun observeCheckpoints(): Flow<List<CheckpointEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCheckpoint(checkpoint: CheckpointEntity)

    @Query("SELECT * FROM experiments ORDER BY createdAt DESC")
    fun observeExperiments(): Flow<List<ExperimentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExperiment(experiment: ExperimentEntity)
}

@Dao
interface AgentToolWorkflowDao {
    @Query("SELECT * FROM agents ORDER BY name ASC")
    fun observeAgents(): Flow<List<AgentEntity>>

    @Query("SELECT COUNT(*) FROM agents")
    suspend fun countAgents(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgents(agents: List<AgentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgent(agent: AgentEntity)

    @Query("SELECT * FROM agent_tasks ORDER BY createdAt DESC LIMIT 100")
    fun observeAgentTasks(): Flow<List<AgentTaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgentTask(task: AgentTaskEntity)

    @Query("SELECT * FROM tools ORDER BY category ASC, name ASC")
    fun observeTools(): Flow<List<ToolEntity>>

    @Query("SELECT * FROM tools")
    suspend fun getToolsOnce(): List<ToolEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTools(tools: List<ToolEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTool(tool: ToolEntity)

    @Query("DELETE FROM tools WHERE id = :id")
    suspend fun deleteTool(id: String)

    @Query("SELECT * FROM skills ORDER BY category ASC, name ASC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkills(skills: List<SkillEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkill(skill: SkillEntity)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkill(id: String)

    @Query("SELECT * FROM workflows ORDER BY updatedAt DESC")
    fun observeWorkflows(): Flow<List<WorkflowEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflows(workflows: List<WorkflowEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflow(workflow: WorkflowEntity)

    @Query("SELECT * FROM workflow_executions ORDER BY startedAt DESC LIMIT 50")
    fun observeWorkflowExecutions(): Flow<List<WorkflowExecutionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflowExecution(exec: WorkflowExecutionEntity)
}

@Dao
interface ConnectivityRuntimeDao {
    @Query("SELECT * FROM api_configs ORDER BY fallbackPriority ASC, providerName ASC")
    fun observeApiConfigs(): Flow<List<ApiConfigEntity>>

    @Query("SELECT * FROM api_configs")
    suspend fun getApiConfigsOnce(): List<ApiConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApiConfig(config: ApiConfigEntity)

    @Query("DELETE FROM api_configs WHERE id = :id")
    suspend fun deleteApiConfig(id: String)

    @Query("SELECT * FROM database_connections ORDER BY name ASC")
    fun observeDatabaseConnections(): Flow<List<DatabaseConnectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDatabaseConnection(conn: DatabaseConnectionEntity)

    @Query("DELETE FROM database_connections WHERE id = :id")
    suspend fun deleteDatabaseConnection(id: String)

    @Query("SELECT * FROM local_model_files ORDER BY importedAt DESC")
    fun observeLocalModels(): Flow<List<LocalModelFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalModel(file: LocalModelFileEntity)

    @Query("DELETE FROM local_model_files WHERE id = :id")
    suspend fun deleteLocalModel(id: String)

    @Query("SELECT * FROM model_exports ORDER BY createdAt DESC")
    fun observeModelExports(): Flow<List<ModelExportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModelExport(export: ModelExportEntity)

    @Query("SELECT * FROM evaluation_reports ORDER BY createdAt DESC")
    fun observeEvaluationReports(): Flow<List<EvaluationReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvaluationReport(report: EvaluationReportEntity)
}

@Dao
interface LogsAndSettingsDao {
    @Query("SELECT * FROM logs ORDER BY timestamp DESC LIMIT 500")
    fun observeLogs(): Flow<List<LogEntryEntity>>

    @Insert
    suspend fun insertLog(entry: LogEntryEntity)

    @Query("DELETE FROM logs")
    suspend fun clearLogs()

    @Query("SELECT * FROM user_settings")
    fun observeSettings(): Flow<List<UserSettingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: UserSettingEntity)
}
