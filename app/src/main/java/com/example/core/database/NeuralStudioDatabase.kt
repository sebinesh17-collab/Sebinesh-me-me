package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        ModelEntity::class,
        ArchitectureEntity::class,
        NeuralNodeEntity::class,
        NodeConnectionEntity::class,
        DatasetEntity::class,
        DatasetFileEntity::class,
        TrainingJobEntity::class,
        TrainingMetricEntity::class,
        CheckpointEntity::class,
        ExperimentEntity::class,
        AgentEntity::class,
        AgentTaskEntity::class,
        ToolEntity::class,
        SkillEntity::class,
        WorkflowEntity::class,
        WorkflowExecutionEntity::class,
        ApiConfigEntity::class,
        DatabaseConnectionEntity::class,
        ModelExportEntity::class,
        LocalModelFileEntity::class,
        EvaluationReportEntity::class,
        LogEntryEntity::class,
        UserSettingEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NeuralStudioDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun neuralGraphDao(): NeuralGraphDao
    abstract fun modelArchitectureDao(): ModelArchitectureDao
    abstract fun datasetDao(): DatasetDao
    abstract fun trainingDao(): TrainingDao
    abstract fun agentToolWorkflowDao(): AgentToolWorkflowDao
    abstract fun connectivityRuntimeDao(): ConnectivityRuntimeDao
    abstract fun logsAndSettingsDao(): LogsAndSettingsDao

    companion object {
        @Volatile
        private var INSTANCE: NeuralStudioDatabase? = null

        fun getInstance(context: Context): NeuralStudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NeuralStudioDatabase::class.java,
                    "neural_ai_studio.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
