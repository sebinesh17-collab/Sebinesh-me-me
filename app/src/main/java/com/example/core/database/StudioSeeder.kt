package com.example.core.database

import com.example.engine.agent.AgentDefinitions

object StudioSeeder {
    suspend fun ensureSeeded(db: NeuralStudioDatabase) {
        val agentDao = db.agentToolWorkflowDao()
        if (agentDao.countAgents() > 0) return

        // 1. Default Starter Project
        val projectId = "proj_default_transformer"
        db.projectDao().upsert(
            ProjectEntity(
                id = projectId,
                name = "Mobile Transformer Lab",
                description = "Compact 4-layer neural network & transformer engineering workspace for on-device experiments.",
                modality = "MULTIMODAL",
                version = 1
            )
        )

        // 2. Default Starter Architecture & Model (Configuration only, not trained yet)
        val archId = "arch_nano_mlp"
        db.modelArchitectureDao().upsertArchitecture(
            ArchitectureEntity(
                id = archId,
                projectId = projectId,
                name = "NanoDense Classifier",
                kind = "CUSTOM_GRAPH",
                hiddenDim = 64,
                numLayers = 3,
                numHeads = 4,
                vocabSize = 4096,
                contextLength = 256,
                ffnDim = 128,
                activation = "GELU",
                normType = "LayerNorm",
                attentionType = "Multi-Head Attention",
                positionalEncoding = "RoPE",
                precision = "FP32",
                quantization = "None",
                estimatedParams = 18_432L,
                estimatedRamMb = 1.4
            )
        )

        db.modelArchitectureDao().upsertModel(
            ModelEntity(
                id = "model_nano_classifier",
                projectId = projectId,
                name = "NanoDense-4x64 Classifier",
                modelType = "Classification Model",
                family = "Dense MLP",
                buildMode = "FROM_SCRATCH",
                parameterCount = 18_432L,
                precision = "FP32",
                architectureId = archId,
                configJson = """{"inputDim":4,"hiddenDim":64,"outputDim":3,"activation":"ReLU"}""",
                isTrained = false
            )
        )

        // 3. Starter Neural Network Node Graph
        val n1 = NeuralNodeEntity(
            id = "node_in_1",
            projectId = projectId,
            graphName = "NanoDense Pipeline",
            nodeType = "Tensor Input",
            category = "INPUT",
            label = "Tensor Input",
            posX = 60f,
            posY = 180f,
            propertiesJson = """{"features":4,"batch":1}""",
            inputShape = "[1, 4]",
            outputShape = "[1, 4]"
        )
        val n2 = NeuralNodeEntity(
            id = "node_dense_1",
            projectId = projectId,
            graphName = "NanoDense Pipeline",
            nodeType = "Dense",
            category = "NEURAL",
            label = "Dense (64)",
            posX = 330f,
            posY = 140f,
            propertiesJson = """{"units":64,"bias":true}""",
            inputShape = "[1, 4]",
            outputShape = "[1, 64]"
        )
        val n3 = NeuralNodeEntity(
            id = "node_act_1",
            projectId = projectId,
            graphName = "NanoDense Pipeline",
            nodeType = "GELU",
            category = "NEURAL",
            label = "GELU",
            posX = 600f,
            posY = 140f,
            propertiesJson = """{"approx":true}""",
            inputShape = "[1, 64]",
            outputShape = "[1, 64]"
        )
        val n4 = NeuralNodeEntity(
            id = "node_norm_1",
            projectId = projectId,
            graphName = "NanoDense Pipeline",
            nodeType = "Layer Normalization",
            category = "NEURAL",
            label = "LayerNorm",
            posX = 870f,
            posY = 140f,
            propertiesJson = """{"eps":1e-5}""",
            inputShape = "[1, 64]",
            outputShape = "[1, 64]"
        )
        val n5 = NeuralNodeEntity(
            id = "node_out_1",
            projectId = projectId,
            graphName = "NanoDense Pipeline",
            nodeType = "Classification",
            category = "OUTPUT",
            label = "Classification Head",
            posX = 1140f,
            posY = 180f,
            propertiesJson = """{"classes":3}""",
            inputShape = "[1, 64]",
            outputShape = "[1, 3]"
        )
        db.neuralGraphDao().upsertNodes(listOf(n1, n2, n3, n4, n5))
        db.neuralGraphDao().upsertConnections(
            listOf(
                NodeConnectionEntity("conn_1", projectId, "node_in_1", "node_dense_1", tensorShape = "[1, 4]"),
                NodeConnectionEntity("conn_2", projectId, "node_dense_1", "node_act_1", tensorShape = "[1, 64]"),
                NodeConnectionEntity("conn_3", projectId, "node_act_1", "node_norm_1", tensorShape = "[1, 64]"),
                NodeConnectionEntity("conn_4", projectId, "node_norm_1", "node_out_1", tensorShape = "[1, 64]")
            )
        )

        // 4. All 30 Specialized Agents
        agentDao.upsertAgents(AgentDefinitions.createAll30Agents())

        // 5. Built-in Tools across all 16 categories
        agentDao.upsertTools(AgentDefinitions.createBuiltInTools())

        // 6. Built-in Skills
        agentDao.upsertSkills(AgentDefinitions.createBuiltInSkills())

        // 7. Built-in Workflow Template
        agentDao.upsertWorkflow(
            WorkflowEntity(
                id = "wf_standard_pipeline",
                projectId = projectId,
                name = "End-to-End Mobile Training Pipeline",
                description = "Dataset Input -> Data Cleaning -> Tokenization -> Transformer -> Training -> Evaluation -> Optimization -> Export",
                stepsJson = """[
                  {"id":"s1","title":"Dataset Input","type":"DATASET_INPUT","mode":"SEQUENTIAL","requireApproval":false,"retryCount":1},
                  {"id":"s2","title":"Data Cleaning","type":"DATA_CLEANING","mode":"SEQUENTIAL","requireApproval":false,"retryCount":1},
                  {"id":"s3","title":"Tokenization & Split","type":"TOKENIZATION","mode":"SEQUENTIAL","requireApproval":false,"retryCount":1},
                  {"id":"s4","title":"Transformer Config Check","type":"TRANSFORMER","mode":"PARALLEL","requireApproval":false,"retryCount":0},
                  {"id":"s5","title":"On-Device Training","type":"TRAINING","mode":"SEQUENTIAL","requireApproval":true,"retryCount":1},
                  {"id":"s6","title":"Evaluation & Benchmark","type":"EVALUATION","mode":"SEQUENTIAL","requireApproval":false,"retryCount":0},
                  {"id":"s7","title":"INT8 Quantization","type":"OPTIMIZATION","mode":"SEQUENTIAL","requireApproval":false,"retryCount":0},
                  {"id":"s8","title":"ONNX / LiteRT Export","type":"EXPORT","mode":"SEQUENTIAL","requireApproval":false,"retryCount":0}
                ]""",
                isTemplate = true
            )
        )

        // 8. Local SQLite Database Connection entry (real on-device SQLite DB!)
        db.connectivityRuntimeDao().upsertDatabaseConnection(
            DatabaseConnectionEntity(
                id = "db_local_sqlite",
                name = "Studio Local SQLite",
                dbType = "SQLite",
                hostOrUri = "internal://neural_ai_studio.db",
                encryptedCredential = "",
                permissions = "READ_WRITE",
                status = "CONNECTED",
                lastSyncAt = System.currentTimeMillis()
            )
        )

        db.logsAndSettingsDao().insertLog(
            LogEntryEntity(
                level = "INFO",
                source = "StudioCore",
                message = "Neural AI Studio workspace initialized with 30 specialized agents and Room database."
            )
        )
    }
}
