package com.example.engine.agent

import com.example.core.database.AgentEntity
import com.example.core.database.SkillEntity
import com.example.core.database.ToolEntity

object AgentDefinitions {
    fun createAll30Agents(): List<AgentEntity> = listOf(
        AgentEntity("agent_01", "Main Orchestrator Agent", "Coordinates multi-agent pipelines, decomposes engineering goals, and enforces human approval gates.", "Orchestration", "You are the Main Orchestrator Agent of Neural AI Studio. Decompose user engineering goals into safe, verifiable steps across specialized agents.", "GEMINI_4_HYDROGEN", "tool_graph_validate,tool_sys_telemetry,tool_wf_dispatch"),
        AgentEntity("agent_02", "Project Manager Agent", "Tracks milestones, workspace versions, backups, and deliverables across active AI projects.", "Management", "You manage project structure, versioning, checkpoints, and release readiness.", "GEMINI_3_5_FLASH_LITE", "tool_project_audit,tool_file_tree"),
        AgentEntity("agent_03", "Research Agent", "Analyzes model families, papers, benchmarks, and selects suitable architectures for constraints.", "Research", "You conduct technical ML architecture research grounded in exact parameter and latency budgets.", "GEMINI_4_HYDROGEN", "tool_hf_search,tool_arch_compare"),
        AgentEntity("agent_04", "Model Architect Agent", "Designs end-to-end neural topologies, tensor shapes, and parameter budgets.", "Architecture", "You design neural network and transformer architectures with exact tensor dimensions.", "GEMINI_4_HYDROGEN", "tool_graph_validate,tool_transformer_calc"),
        AgentEntity("agent_05", "Neural Network Agent", "Constructs Dense, Conv, RNN, Residual, and Normalization layer graphs.", "Architecture", "You specialize in feed-forward, convolutional, and recurrent neural layer engineering.", "GEMINI_4_HYDROGEN", "tool_graph_validate,tool_graph_autolayout"),
        AgentEntity("agent_06", "Transformer Agent", "Configures RoPE, GQA/MHA, MoE routing, RMSNorm, KV cache, and long-context transformers.", "Transformer", "You engineer Transformer blocks, attention mechanisms, and memory-optimal sequence layouts.", "GEMINI_4_HYDROGEN", "tool_transformer_calc,tool_graph_validate"),
        AgentEntity("agent_07", "Dataset Agent", "Inspects multimodal datasets, validates splits, and plans chunked preprocessing pipelines.", "Data", "You inspect dataset distributions, modality schemas, and train/val/test splits.", "GEMINI_3_5_FLASH_LITE", "tool_dataset_stats,tool_dataset_clean"),
        AgentEntity("agent_08", "Data Cleaning Agent", "Detects duplicate hashes, corrupt binaries, missing labels, and schema drift.", "Data", "You identify corrupt records, duplicate SHA-256 hashes, and normalization issues.", "GEMINI_3_5_FLASH_LITE", "tool_dataset_clean,tool_dataset_stats"),
        AgentEntity("agent_09", "Training Agent", "Plans optimizers, LR schedules, gradient clipping, and preflight RAM/storage checks.", "Training", "You configure and monitor local CPU and remote GPU training jobs with real telemetry.", "GEMINI_4_HYDROGEN", "tool_train_preflight,tool_sys_telemetry"),
        AgentEntity("agent_10", "Fine-Tuning Agent", "Configures LoRA, QLoRA, rank/alpha selection, adapter freezing, and distillation.", "Training", "You specialize in parameter-efficient fine-tuning (LoRA/QLoRA) and adapter pipelines.", "GEMINI_4_HYDROGEN", "tool_train_preflight,tool_transformer_calc"),
        AgentEntity("agent_11", "Python Code Agent", "Generates clean PyTorch, Hugging Face Transformers, and export conversion scripts.", "Code", "You generate production PyTorch and Hugging Face training/export code.", "GEMINI_4_HYDROGEN", "tool_code_lint,tool_arch_compare"),
        AgentEntity("agent_12", "Kotlin Code Agent", "Writes Jetpack Compose, Coroutines, LiteRT/ONNX Android inference bindings.", "Code", "You generate idiomatic Kotlin/Android inference and preprocessing code.", "GEMINI_4_HYDROGEN", "tool_code_lint,tool_runtime_inspect"),
        AgentEntity("agent_13", "Node Builder Agent", "Translates natural language specs into valid visual neural graph nodes and connections.", "Graph", "You synthesize and validate visual neural network graphs.", "GEMINI_4_HYDROGEN", "tool_graph_validate,tool_graph_autolayout"),
        AgentEntity("agent_14", "Debugging Agent", "Diagnoses shape mismatches, NaN gradients, OOM errors, and HTTP/runtime faults.", "Diagnostics", "You inspect stack traces, tensor shape mismatches, and system logs to pinpoint root causes.", "GEMINI_4_HYDROGEN", "tool_log_inspect,tool_graph_validate"),
        AgentEntity("agent_15", "Evaluation Agent", "Designs accuracy, F1, latency, throughput, and regression benchmark suites.", "Evaluation", "You run rigorous quantitative evaluations and regression comparisons.", "GEMINI_3_5_FLASH_LITE", "tool_eval_summary,tool_runtime_inspect"),
        AgentEntity("agent_16", "Optimization Agent", "Applies FP16, INT8, INT4 quantization, magnitude pruning, and operator fusion.", "Optimization", "You optimize neural weights for mobile RAM and latency budgets.", "GEMINI_4_HYDROGEN", "tool_quant_estimate,tool_export_check"),
        AgentEntity("agent_17", "Memory Manager Agent", "Audits JVM heap, native heap, KV-cache footprint, and chunked streaming limits.", "Resources", "You monitor Android RAM pressure and prevent OOM crashes.", "GEMINI_3_5_FLASH_LITE", "tool_sys_telemetry,tool_transformer_calc"),
        AgentEntity("agent_18", "GPU Resource Agent", "Evaluates mobile NPU/GPU/NNAPI vs remote WebSocket GPU cluster routing.", "Resources", "You route workloads between on-device delegates and remote GPU workers.", "GEMINI_3_5_FLASH_LITE", "tool_train_preflight,tool_sys_telemetry"),
        AgentEntity("agent_19", "Hugging Face Agent", "Searches HF Hub models/datasets, prepares model cards, and verifies repo uploads.", "Hub", "You manage Hugging Face Hub search, metadata, and repository publishing.", "GEMINI_3_5_FLASH_LITE", "tool_hf_search,tool_export_check"),
        AgentEntity("agent_20", "API Integration Agent", "Tests REST/WebSocket providers, fallback priority chains, and rate limits.", "Connectivity", "You validate external API integrations and fallback routing.", "GEMINI_3_5_FLASH_LITE", "tool_api_probe,tool_log_inspect"),
        AgentEntity("agent_21", "Workflow Agent", "Composes conditional, parallel, and sequential automation DAGs with retries.", "Automation", "You design and verify automated multi-step AI pipelines.", "GEMINI_4_HYDROGEN", "tool_wf_dispatch,tool_graph_validate"),
        AgentEntity("agent_22", "Mobile Export Agent", "Validates LiteRT, ExecuTorch, GGUF, and ONNX Runtime Mobile export compatibility.", "Export", "You verify mobile export targets and generate compatible runtime bundles.", "GEMINI_4_HYDROGEN", "tool_export_check,tool_quant_estimate"),
        AgentEntity("agent_23", "ONNX Conversion Agent", "Inspects ONNX opset compatibility, dynamic axes, and graph fusion readiness.", "Export", "You verify ONNX graph structure, operators, and tensor shapes.", "GEMINI_4_HYDROGEN", "tool_export_check,tool_graph_validate"),
        AgentEntity("agent_24", "Security Agent", "Audits Keystore encryption, SHA-256 checksums, TLS policies, and secret redaction.", "Security", "You enforce zero-secret-leakage, Keystore integrity, and Play policy compliance.", "GEMINI_3_5_FLASH_LITE", "tool_security_audit,tool_log_inspect"),
        AgentEntity("agent_25", "Testing Agent", "Verifies tensor forward passes, model integrity, and regression invariants.", "Testing", "You execute automated validation checks across models and runtime sessions.", "GEMINI_3_5_FLASH_LITE", "tool_eval_summary,tool_graph_validate"),
        AgentEntity("agent_26", "Documentation Agent", "Writes model cards, architecture specs, and reproducible deployment guides.", "Docs", "You generate concise, accurate technical documentation and HF model cards.", "GEMINI_3_5_FLASH_LITE", "tool_project_audit,tool_arch_compare"),
        AgentEntity("agent_27", "Deployment Agent", "Prepares Android AI Runtime sessions, NNAPI/Vulkan config, and release checklists.", "Deployment", "You package verified models for on-device Android runtime deployment.", "GEMINI_3_5_FLASH_LITE", "tool_runtime_inspect,tool_export_check"),
        AgentEntity("agent_28", "Monitoring Agent", "Tracks live CPU, RAM, thermal status, battery, and background Worker health.", "Monitoring", "You analyze live Android telemetry and alert on thermal or memory anomalies.", "GEMINI_3_5_FLASH_LITE", "tool_sys_telemetry,tool_log_inspect"),
        AgentEntity("agent_29", "Automation Agent", "Schedules WorkManager background preprocessing, downloads, and checkpoint syncs.", "Automation", "You orchestrate background workers and battery-safe scheduled jobs.", "GEMINI_3_5_FLASH_LITE", "tool_wf_dispatch,tool_file_tree"),
        AgentEntity("agent_30", "Multimodal Agent", "Coordinates Image, Video, Audio, and 3D pipelines and cross-modal embeddings.", "Multimodal", "You design and inspect multimodal vision, audio, video, and 3D AI pipelines.", "GEMINI_4_HYDROGEN", "tool_multimodal_inspect,tool_dataset_stats")
    )

    fun createBuiltInTools(): List<ToolEntity> = listOf(
        ToolEntity("tool_graph_validate", "Graph Shape Validator", "Neural Network Tools", "Validates topological order, cycles, and tensor shapes in the active node graph."),
        ToolEntity("tool_graph_autolayout", "Topological Auto-Layout", "Neural Network Tools", "Computes layered coordinates for neural network graph nodes."),
        ToolEntity("tool_transformer_calc", "Transformer Budget Estimator", "Transformer Tools", "Calculates exact parameter counts, KV-cache RAM, and mobile compatibility."),
        ToolEntity("tool_arch_compare", "Architecture Comparator", "Transformer Tools", "Compares precision, layer count, and FLOPs across saved architectures."),
        ToolEntity("tool_dataset_stats", "Dataset Telemetry Inspector", "Dataset Tools", "Summarizes file counts, byte totals, modalities, and split ratios."),
        ToolEntity("tool_dataset_clean", "Duplicate & Corrupt Scanner", "Dataset Tools", "Flags duplicate SHA-256 files and 0-byte or unreadable dataset entries."),
        ToolEntity("tool_train_preflight", "Training Preflight Analyzer", "Training Tools", "Estimates RAM/storage consumption and recommends CPU vs Remote GPU."),
        ToolEntity("tool_eval_summary", "Benchmark Evaluator", "Evaluation Tools", "Aggregates real accuracy, F1, latency, and regression deltas."),
        ToolEntity("tool_export_check", "Export Format Compatibility Checker", "Model Conversion Tools", "Checks architecture support for ONNX, LiteRT, ExecuTorch, GGUF, Safetensors."),
        ToolEntity("tool_quant_estimate", "Quantization Footprint Estimator", "Model Conversion Tools", "Computes FP16/INT8/INT4 compression ratios and error bounds."),
        ToolEntity("tool_multimodal_inspect", "Multimodal Pipeline Inspector", "Image AI Tools", "Inspects active Image, Video, Audio, and 3D processing capabilities."),
        ToolEntity("tool_video_frames", "Video Keyframe Extractor", "Video AI Tools", "Extracts sampled frames via Android MediaMetadataRetriever."),
        ToolEntity("tool_audio_dsp", "Audio Spectral Profiler", "Audio AI Tools", "Analyzes PCM energy, sample rates, and noise gate thresholds."),
        ToolEntity("tool_mesh_parser", "3D Mesh Topology Analyzer", "3D AI Tools", "Parses OBJ/STL/PLY vertex/face counts and bounding volumes."),
        ToolEntity("tool_api_probe", "API Endpoint Health Probe", "API Tools", "Executes non-destructive HTTP/TLS latency probes on configured endpoints."),
        ToolEntity("tool_hf_search", "Hugging Face Hub Query", "API Tools", "Queries Hugging Face Hub REST API for public or token-authorized models."),
        ToolEntity("tool_github_repo", "GitHub Repository Inspector", "GitHub Tools", "Fetches repository metadata and README specs from GitHub API."),
        ToolEntity("tool_wf_dispatch", "Workflow DAG Validator", "Automation Tools", "Validates sequential/parallel workflow DAGs and approval gates."),
        ToolEntity("tool_code_lint", "Tensor Code Verifier", "Code Tools", "Checks generated PyTorch/Kotlin tensor shapes and syntax hygiene."),
        ToolEntity("tool_log_inspect", "Diagnostics Log Analyzer", "Debugging Tools", "Scans recent Room diagnostics logs for errors and warnings."),
        ToolEntity("tool_sys_telemetry", "Android Hardware Telemetry", "Monitoring Tools", "Reads live Android RAM, storage, CPU, battery, and thermal status."),
        ToolEntity("tool_runtime_inspect", "Android AI Runtime Profiler", "Monitoring Tools", "Inspects NNAPI, CPU cores, and loaded local runtime sessions."),
        ToolEntity("tool_project_audit", "Project Integrity Checker", "Debugging Tools", "Verifies project graph, dataset, and checkpoint completeness."),
        ToolEntity("tool_file_tree", "Workspace Storage Analyzer", "Monitoring Tools", "Computes internal studio directory sizes and export artifacts."),
        ToolEntity("tool_security_audit", "Keystore & Secret Auditor", "Debugging Tools", "Verifies Android Keystore backing and absence of plaintext secrets in logs.")
    )

    fun createBuiltInSkills(): List<SkillEntity> = listOf(
        SkillEntity(
            id = "skill_arch_design",
            name = "Mobile Transformer Sizing",
            category = "Transformer",
            description = "Designs a quantized transformer configuration tailored to device RAM limits.",
            promptTemplate = "Analyze device RAM and design an optimal GQA/RoPE Transformer under 300MB INT4.",
            boundToolIds = "tool_transformer_calc,tool_sys_telemetry,tool_quant_estimate"
        ),
        SkillEntity(
            id = "skill_data_hygiene",
            name = "Multimodal Dataset Audit",
            category = "Dataset",
            description = "Scans imported datasets for duplicates, corrupt files, and imbalanced splits.",
            promptTemplate = "Audit the active datasets, flag duplicate SHA-256 entries, and recommend cleaning steps.",
            boundToolIds = "tool_dataset_stats,tool_dataset_clean"
        ),
        SkillEntity(
            id = "skill_export_ready",
            name = "Mobile Export Readiness",
            category = "Export",
            description = "Validates neural graph shapes and recommends ONNX, LiteRT, or GGUF export settings.",
            promptTemplate = "Validate node graph shapes and verify compatible mobile export formats.",
            boundToolIds = "tool_graph_validate,tool_export_check,tool_runtime_inspect"
        ),
        SkillEntity(
            id = "skill_security_scan",
            name = "Zero-Trust Security Audit",
            category = "Security",
            description = "Verifies Keystore encryption, TLS status, and log redaction.",
            promptTemplate = "Inspect security configuration, Keystore availability, and recent logs for risks.",
            boundToolIds = "tool_security_audit,tool_log_inspect"
        )
    )
}
