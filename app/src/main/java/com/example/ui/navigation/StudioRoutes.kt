package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.ModelTraining
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.ui.graphics.vector.ImageVector

enum class ScreenCategory(val label: String) {
    CORE("Core Engineering"),
    DATA("Data & Multimodal"),
    TRAINING("Training & Evaluation"),
    AGENTS("Agents & Automation"),
    HUBS("Hubs & Connections"),
    RUNTIME("Optimization & Runtime"),
    WORKSPACE("Workspace & System")
}

enum class StudioScreen(
    val route: String,
    val title: String,
    val shortTitle: String,
    val category: ScreenCategory,
    val icon: ImageVector
) {
    HOME_DASHBOARD("dashboard", "Home Dashboard", "Dashboard", ScreenCategory.CORE, Icons.Filled.Dashboard),
    NEURAL_BUILDER("neural_builder", "Neural Network Builder", "Node Graph", ScreenCategory.CORE, Icons.Filled.AccountTree),
    TRANSFORMER_STUDIO("transformer_studio", "Transformer Studio", "Transformer", ScreenCategory.CORE, Icons.Filled.Layers),
    AI_MODEL_CREATOR("model_creator", "AI Model Creator", "Model Creator", ScreenCategory.CORE, Icons.Filled.AutoAwesome),
    MODEL_LIBRARY("model_library", "Model Library", "Models", ScreenCategory.CORE, Icons.Filled.Hub),

    DATASET_MANAGER("dataset_manager", "Dataset Manager", "Datasets", ScreenCategory.DATA, Icons.Filled.Dataset),
    MULTIMODAL_STUDIO("multimodal_studio", "Multimodal Studio", "Multimodal", ScreenCategory.DATA, Icons.Filled.PermMedia),

    TRAINING_CENTER("training_center", "Training Center", "Training", ScreenCategory.TRAINING, Icons.Filled.ModelTraining),
    LIVE_MONITOR("live_monitor", "Live Training Monitor", "Live Monitor", ScreenCategory.TRAINING, Icons.Filled.Timeline),
    MODEL_TESTING("model_testing", "Model Testing", "Testing", ScreenCategory.TRAINING, Icons.Filled.PlayArrow),
    EVALUATION_CENTER("evaluation_center", "Evaluation Center", "Evaluation", ScreenCategory.TRAINING, Icons.Filled.Analytics),
    EXPERIMENT_MANAGER("experiment_manager", "Experiment Manager", "Experiments", ScreenCategory.TRAINING, Icons.Filled.Science),

    MULTI_AGENT_CENTER("multi_agent_center", "Multi-Agent Center", "Agents", ScreenCategory.AGENTS, Icons.Filled.SmartToy),
    AI_TOOLS("ai_tools", "AI Tools", "Tools", ScreenCategory.AGENTS, Icons.Filled.Build),
    AI_SKILLS("ai_skills", "AI Skills", "Skills", ScreenCategory.AGENTS, Icons.Filled.Psychology),
    WORKFLOW_BUILDER("workflow_builder", "Workflow Builder", "Workflows", ScreenCategory.AGENTS, Icons.Filled.Workspaces),

    HUGGING_FACE_HUB("huggingface_hub", "Hugging Face Hub", "HF Hub", ScreenCategory.HUBS, Icons.Filled.CloudDownload),
    API_MANAGER("api_manager", "API Manager", "API Manager", ScreenCategory.HUBS, Icons.Filled.Api),
    DATABASE_CONNECTIONS("database_connections", "Database Connections", "Databases", ScreenCategory.HUBS, Icons.Filled.Storage),

    LOCAL_AI_STUDIO("local_ai_studio", "Local AI Studio", "Local AI", ScreenCategory.RUNTIME, Icons.Filled.DeveloperBoard),
    MODEL_OPTIMIZATION("model_optimization", "Model Optimization", "Optimize", ScreenCategory.RUNTIME, Icons.Filled.Compress),
    MODEL_EXPORT_CENTER("model_export_center", "Model Export Center", "Export", ScreenCategory.RUNTIME, Icons.Filled.UploadFile),
    ANDROID_AI_RUNTIME("android_ai_runtime", "Android AI Runtime", "Runtime", ScreenCategory.RUNTIME, Icons.Filled.Memory),

    FILE_MANAGER("file_manager", "File Manager", "Files", ScreenCategory.WORKSPACE, Icons.Filled.Folder),
    PROJECT_MANAGER("project_manager", "Project Manager", "Projects", ScreenCategory.WORKSPACE, Icons.AutoMirrored.Filled.ListAlt),
    SYSTEM_MONITORING("system_monitoring", "System Monitoring", "System", ScreenCategory.WORKSPACE, Icons.Filled.MonitorHeart),
    LOGS_DIAGNOSTICS("logs_diagnostics", "Logs and Diagnostics", "Logs", ScreenCategory.WORKSPACE, Icons.Filled.Terminal),
    SETTINGS("settings", "Settings", "Settings", ScreenCategory.WORKSPACE, Icons.Filled.Settings);

    companion object {
        val primaryTabs = listOf(
            HOME_DASHBOARD,
            NEURAL_BUILDER,
            TRAINING_CENTER,
            MULTI_AGENT_CENTER,
            LOCAL_AI_STUDIO
        )
    }
}
