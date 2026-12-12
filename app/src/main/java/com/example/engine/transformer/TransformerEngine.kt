package com.example.engine.transformer

import java.util.Locale

data class TransformerBudget(
    val totalParams: Long,
    val totalParamsFormatted: String,
    val weightsMb: Double,
    val kvCacheMb: Double,
    val totalRuntimeMb: Double,
    val flopsPerToken: Long,
    val mobileCompatible: Boolean,
    val recommendation: String,
    val validationWarnings: List<String>
)

object TransformerEngine {

    val architectureKinds = listOf(
        "Decoder-Only (Causal LM)",
        "Encoder-Only (BERT/Embedding)",
        "Encoder-Decoder (Seq2Seq)",
        "Vision Transformer (ViT)",
        "Audio Transformer",
        "Video Transformer",
        "Multimodal Transformer",
        "Multilingual Transformer",
        "Mixture of Experts (MoE)",
        "Retrieval-Augmented (RAG)",
        "Sparse Attention",
        "Sliding Window Attention",
        "Long Context Transformer"
    )

    val activations = listOf("SwiGLU", "GELU", "GeGLU", "SiLU", "ReLU")
    val normTypes = listOf("RMSNorm", "LayerNorm", "DeepNorm")
    val attentionMechanisms = listOf("Multi-Head Attention", "Grouped-Query Attention (GQA)", "Multi-Query Attention (MQA)", "Sliding Window", "Sparse Flash")
    val positionalEncodings = listOf("RoPE", "ALiBi", "Sinusoidal", "Learned Absolute", "NoPE")
    val precisions = listOf("FP32", "FP16", "BF16", "INT8", "INT4")

    fun estimateBudget(
        hiddenDim: Int,
        numLayers: Int,
        numHeads: Int,
        vocabSize: Int,
        contextLength: Int,
        ffnDim: Int,
        precision: String,
        isMoe: Boolean,
        expertCount: Int
    ): TransformerBudget {
        val warnings = mutableListOf<String>()
        if (hiddenDim % numHeads.coerceAtLeast(1) != 0) {
            warnings.add("hidden_dim ($hiddenDim) must be divisible by num_heads ($numHeads).")
        }
        val headDim = (hiddenDim / numHeads.coerceAtLeast(1)).coerceAtLeast(1)
        if (headDim < 16) warnings.add("Head dimension ($headDim) is unusually small (<16).")
        if (contextLength > 32768) warnings.add("Long context ($contextLength) requires substantial KV-cache RAM.")

        val embedParams = vocabSize.toLong() * hiddenDim
        val attnPerLayer = 4L * hiddenDim * hiddenDim // Q, K, V, O
        val activeExperts = if (isMoe) expertCount.coerceAtLeast(2) else 1
        val ffnPerLayer = activeExperts.toLong() * (3L * hiddenDim * ffnDim) // SwiGLU style
        val normPerLayer = 2L * hiddenDim
        val totalParams = embedParams + numLayers.toLong() * (attnPerLayer + ffnPerLayer + normPerLayer) + embedParams

        val bytesPerParam = when (precision) {
            "FP32" -> 4.0
            "FP16", "BF16" -> 2.0
            "INT8" -> 1.0
            "INT4" -> 0.55
            else -> 2.0
        }

        val weightsMb = (totalParams * bytesPerParam) / (1024.0 * 1024.0)
        // KV cache = 2 * numLayers * contextLength * hiddenDim * bytesPerElement (FP16)
        val kvBytes = 2.0 * numLayers * contextLength * hiddenDim * 2.0
        val kvCacheMb = kvBytes / (1024.0 * 1024.0)
        val totalRuntimeMb = weightsMb + kvCacheMb + 48.0

        val flopsPerToken = 2L * totalParams
        val mobileCompatible = totalRuntimeMb <= 1400.0
        val recommendation = when {
            totalRuntimeMb <= 350.0 -> "Optimal for on-device mobile CPU/NNAPI inference & local fine-tuning."
            totalRuntimeMb <= 1400.0 -> "Fits high-memory Android devices in quantized $precision inference; recommend Remote GPU for full training."
            else -> "Exceeds typical Android RAM budget (${String.format(Locale.US, "%.0f", totalRuntimeMb)} MB). Recommend Remote GPU cluster or INT4 quantization."
        }

        return TransformerBudget(
            totalParams = totalParams,
            totalParamsFormatted = formatParams(totalParams),
            weightsMb = (weightsMb * 10.0).toLong() / 10.0,
            kvCacheMb = (kvCacheMb * 10.0).toLong() / 10.0,
            totalRuntimeMb = (totalRuntimeMb * 10.0).toLong() / 10.0,
            flopsPerToken = flopsPerToken,
            mobileCompatible = mobileCompatible,
            recommendation = recommendation,
            validationWarnings = warnings
        )
    }

    fun formatParams(params: Long): String = when {
        params >= 1_000_000_000L -> String.format(Locale.US, "%.2fB", params / 1e9)
        params >= 1_000_000L -> String.format(Locale.US, "%.2fM", params / 1e6)
        params >= 1_000L -> String.format(Locale.US, "%.1fK", params / 1e3)
        else -> params.toString()
    }
}
