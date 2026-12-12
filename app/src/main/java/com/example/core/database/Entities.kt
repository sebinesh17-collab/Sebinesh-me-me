package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val modality: String,
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isArchived: Boolean = false
)

@Entity(tableName = "models")
data class ModelEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val modelType: String,
    val family: String,
    val buildMode: String, // FROM_SCRATCH, FINE_TUNE, LORA, QLORA, ADAPTER, DISTILLATION, PRETRAINED
    val parameterCount: Long,
    val precision: String, // FP32, FP16, INT8, INT4
    val architectureId: String,
    val configJson: String,
    val weightsPath: String? = null,
    val isTrained: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "architectures")
data class ArchitectureEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val kind: String, // ENCODER_ONLY, DECODER_ONLY, ENCODER_DECODER, VIT, AUDIO_TRANSFORMER, VIDEO_TRANSFORMER, MULTIMODAL, MOE, RAG, CUSTOM_GRAPH
    val hiddenDim: Int,
    val numLayers: Int,
    val numHeads: Int,
    val vocabSize: Int,
    val contextLength: Int,
    val ffnDim: Int,
    val activation: String,
    val normType: String,
    val attentionType: String,
    val positionalEncoding: String,
    val precision: String,
    val quantization: String,
    val estimatedParams: Long,
    val estimatedRamMb: Double,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "neural_nodes")
data class NeuralNodeEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val graphName: String,
    val nodeType: String,
    val category: String,
    val label: String,
    val posX: Float,
    val posY: Float,
    val width: Float = 210f,
    val height: Float = 112f,
    val groupId: String? = null,
    val propertiesJson: String = "{}",
    val inputShape: String = "[B, 128]",
    val outputShape: String = "[B, 128]",
    val executionState: String = "IDLE", // IDLE, RUNNING, VALID, ERROR
    val errorMessage: String? = null
)

@Entity(tableName = "node_connections")
data class NodeConnectionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sourceNodeId: String,
    val targetNodeId: String,
    val sourcePort: String = "out",
    val targetPort: String = "in",
    val tensorShape: String = "[B, 128]",
    val isValid: Boolean = true
)

@Entity(tableName = "datasets")
data class DatasetEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val modality: String, // IMAGE, VIDEO, AUDIO, MESH_3D, TEXT, TABULAR, MULTIMODAL
    val totalFiles: Int,
    val totalBytes: Long,
    val trainSplit: Float = 0.8f,
    val valSplit: Float = 0.1f,
    val testSplit: Float = 0.1f,
    val version: Int = 1,
    val isCleaned: Boolean = false,
    val duplicateCount: Int = 0,
    val corruptCount: Int = 0,
    val statsJson: String = "{}",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "dataset_files")
data class DatasetFileEntity(
    @PrimaryKey val id: String,
    val datasetId: String,
    val fileName: String,
    val uriString: String,
    val mimeType: String,
    val modality: String,
    val sizeBytes: Long,
    val sha256: String,
    val label: String = "unlabeled",
    val splitBucket: String = "TRAIN", // TRAIN, VAL, TEST
    val metadataJson: String = "{}",
    val isCorrupt: Boolean = false,
    val isDuplicate: Boolean = false,
    val importedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "training_jobs")
data class TrainingJobEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val modelId: String,
    val datasetId: String,
    val name: String,
    val mode: String, // ON_DEVICE_CPU, REMOTE_WEBSOCKET_GPU
    val status: String, // QUEUED, RUNNING, PAUSED, COMPLETED, STOPPED, FAILED
    val currentEpoch: Int = 0,
    val totalEpochs: Int = 10,
    val currentBatch: Int = 0,
    val totalBatches: Int = 10,
    val learningRate: Double = 0.001,
    val batchSize: Int = 16,
    val optimizer: String = "AdamW",
    val lossFunction: String = "CrossEntropy",
    val remoteEndpoint: String? = null,
    val estimatedRamMb: Double = 0.0,
    val estimatedStorageMb: Double = 0.0,
    val startedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
)

@Entity(tableName = "training_metrics")
data class TrainingMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: String,
    val epoch: Int,
    val step: Int,
    val trainLoss: Float,
    val valLoss: Float,
    val accuracy: Float,
    val precisionScore: Float,
    val recallScore: Float,
    val f1Score: Float,
    val learningRate: Float,
    val samplesPerSec: Float,
    val tokensPerSec: Float,
    val cpuUsagePercent: Float,
    val ramUsedMb: Float,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "checkpoints")
data class CheckpointEntity(
    @PrimaryKey val id: String,
    val jobId: String,
    val modelId: String,
    val epoch: Int,
    val valLoss: Float,
    val accuracy: Float,
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "experiments")
data class ExperimentEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val jobId: String,
    val modelId: String,
    val hyperparametersJson: String,
    val bestValLoss: Float,
    val bestAccuracy: Float,
    val bestF1: Float,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "agents")
data class AgentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val category: String,
    val systemPrompt: String,
    val modelProvider: String, // GEMINI_4_HYDROGEN, GEMINI_3_5_FLASH_LITE, ON_DEVICE_RUNTIME, CUSTOM_API
    val permittedToolIds: String, // comma-separated
    val status: String = "READY", // READY, RUNNING, WAITING_APPROVAL, ERROR
    val isEnabled: Boolean = true,
    val lastTaskSummary: String = ""
)

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val agentId: String,
    val projectId: String,
    val prompt: String,
    val planStepsJson: String = "[]",
    val toolExecutionTrace: String = "",
    val outputText: String = "",
    val requiresApproval: Boolean = false,
    val isApproved: Boolean = true,
    val status: String = "PENDING", // PENDING, RUNNING, WAITING_APPROVAL, COMPLETED, FAILED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tools")
data class ToolEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val description: String,
    val version: String = "1.0.0",
    val isBuiltIn: Boolean = true,
    val isEnabled: Boolean = true,
    val permissionScope: String = "STUDIO_READ_WRITE",
    val implementationType: String = "NATIVE_ENGINE",
    val lastExecutionLog: String = ""
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val description: String,
    val promptTemplate: String,
    val boundToolIds: String,
    val version: String = "1.0.0",
    val isEnabled: Boolean = true
)

@Entity(tableName = "workflows")
data class WorkflowEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val description: String,
    val stepsJson: String, // serialized list of WorkflowStep
    val isTemplate: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "workflow_executions")
data class WorkflowExecutionEntity(
    @PrimaryKey val id: String,
    val workflowId: String,
    val status: String, // RUNNING, PAUSED_APPROVAL, COMPLETED, FAILED
    val currentStepIndex: Int,
    val logsText: String,
    val startedAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null
)

@Entity(tableName = "api_configs")
data class ApiConfigEntity(
    @PrimaryKey val id: String,
    val providerName: String, // Hugging Face, GitHub, NVIDIA, OpenAI, Anthropic, Google AI, Custom REST, WebSocket
    val baseUrl: String,
    val encryptedApiKey: String,
    val maskedPreview: String,
    val authType: String = "BEARER", // BEARER, HEADER, NONE
    val customHeadersJson: String = "{}",
    val modelIdentifier: String = "",
    val fallbackPriority: Int = 1,
    val requestsPerMinuteLimit: Int = 60,
    val requestCount: Int = 0,
    val errorCount: Int = 0,
    val lastStatus: String = "UNVERIFIED",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "database_connections")
data class DatabaseConnectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val dbType: String, // SQLite, PostgreSQL, MySQL, MongoDB, Supabase, Firebase, Redis, Custom REST
    val hostOrUri: String,
    val encryptedCredential: String,
    val permissions: String = "READ_WRITE",
    val status: String = "DISCONNECTED",
    val lastSyncAt: Long? = null
)

@Entity(tableName = "model_exports")
data class ModelExportEntity(
    @PrimaryKey val id: String,
    val modelId: String,
    val modelName: String,
    val format: String, // ONNX, ONNX_MOBILE, LITERT, EXECUTORCH, GGUF, SAFETENSORS, PYTORCH, HUGGINGFACE
    val quantization: String,
    val outputPath: String,
    val sizeBytes: Long,
    val sha256: String,
    val isVerified: Boolean,
    val conversionLog: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_model_files")
data class LocalModelFileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val format: String, // NASM, GGUF, ONNX, LITERT, EXECUTORCH
    val filePath: String,
    val sizeBytes: Long,
    val estimatedRamMb: Double,
    val supportedAcceleration: String, // CPU, NNAPI, VULKAN_GPU
    val quantization: String,
    val version: String = "1.0",
    val metadataJson: String = "{}",
    val importedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "evaluation_reports")
data class EvaluationReportEntity(
    @PrimaryKey val id: String,
    val modelId: String,
    val modelName: String,
    val datasetId: String,
    val benchmarkSuite: String,
    val accuracy: Float,
    val precisionScore: Float,
    val recallScore: Float,
    val f1Score: Float,
    val avgLatencyMs: Float,
    val throughputSamplesPerSec: Float,
    val peakMemoryMb: Float,
    val detailsJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "logs")
data class LogEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: String, // INFO, WARN, ERROR, AUDIT, TRAINING, AGENT
    val source: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_settings")
data class UserSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)
