package com.example.engine.optimization

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class OptimizationResult(
    val technique: String,
    val originalBytes: Long,
    val optimizedBytes: Long,
    val compressionRatio: Float,
    val quantizationMse: Float,
    val prunedZeroCount: Int,
    val summary: String
)

object ModelOptimizationEngine {

    fun optimizeWeights(
        weights: FloatArray,
        technique: String
    ): Pair<FloatArray, OptimizationResult> {
        val originalBytes = weights.size.toLong() * 4L
        if (weights.isEmpty()) {
            return weights to OptimizationResult(
                technique = technique,
                originalBytes = 0L,
                optimizedBytes = 0L,
                compressionRatio = 1f,
                quantizationMse = 0f,
                prunedZeroCount = 0,
                summary = "No weights provided."
            )
        }

        val maxAbs = weights.maxOf { abs(it) }.coerceAtLeast(1e-7f)
        var prunedZeros = 0
        val reconstructed: FloatArray
        val targetBytes: Long

        when (technique) {
            "INT8" -> {
                val scale = maxAbs / 127f
                reconstructed = FloatArray(weights.size) { i ->
                    val q = (weights[i] / scale).roundToInt().coerceIn(-127, 127)
                    q * scale
                }
                targetBytes = weights.size.toLong()
            }
            "INT4" -> {
                val scale = maxAbs / 7f
                reconstructed = FloatArray(weights.size) { i ->
                    val q = (weights[i] / scale).roundToInt().coerceIn(-7, 7)
                    q * scale
                }
                targetBytes = (weights.size + 1L) / 2L
            }
            "FP16" -> {
                reconstructed = FloatArray(weights.size) { i ->
                    // Simulate IEEE 754 FP16 mantissa rounding (~10 bits)
                    val rounded = (weights[i] * 1024f).roundToInt() / 1024f
                    rounded
                }
                targetBytes = weights.size.toLong() * 2L
            }
            "PRUNING_30" -> {
                val sortedAbs = weights.map { abs(it) }.sorted()
                val threshold = sortedAbs[(sortedAbs.size * 0.30).toInt().coerceIn(0, sortedAbs.lastIndex)]
                reconstructed = FloatArray(weights.size) { i ->
                    if (abs(weights[i]) <= threshold) {
                        prunedZeros++
                        0f
                    } else weights[i]
                }
                targetBytes = ((weights.size - prunedZeros) * 4L).coerceAtLeast(1L)
            }
            else -> {
                // Dynamic Quantization + Operator Fusion footprint estimate
                val scale = maxAbs / 127f
                reconstructed = FloatArray(weights.size) { i ->
                    ((weights[i] / scale).roundToInt().coerceIn(-127, 127)) * scale
                }
                targetBytes = weights.size.toLong()
            }
        }

        var mseSum = 0.0
        for (i in weights.indices) {
            val d = weights[i] - reconstructed[i]
            mseSum += d * d
        }
        val mse = (mseSum / weights.size).toFloat()
        val ratio = if (targetBytes > 0) originalBytes.toFloat() / targetBytes.toFloat() else 1f

        val summary = "$technique: ${originalBytes / 1024.0} KB -> ${targetBytes / 1024.0} KB (${"%.2f".format(ratio)}x smaller), RMSE=${"%.5f".format(sqrt(mse))}"
        return reconstructed to OptimizationResult(
            technique = technique,
            originalBytes = originalBytes,
            optimizedBytes = targetBytes,
            compressionRatio = ratio,
            quantizationMse = mse,
            prunedZeroCount = prunedZeros,
            summary = summary
        )
    }
}
