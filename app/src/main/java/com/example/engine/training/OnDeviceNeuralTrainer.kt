package com.example.engine.training

import android.content.Context
import com.example.core.database.CheckpointEntity
import com.example.core.database.ExperimentEntity
import com.example.core.database.StudioRepository
import com.example.core.database.TrainingJobEntity
import com.example.core.database.TrainingMetricEntity
import com.example.core.security.KeystoreCryptoManager
import com.example.engine.monitoring.SystemMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

data class TrainingPreflightReport(
    val estimatedRamMb: Double,
    val estimatedStorageMb: Double,
    val parameterCount: Long,
    val datasetSizeBytes: Long,
    val isMobileCapable: Boolean,
    val recommendRemoteGpu: Boolean,
    val summary: String
)

data class NasmModelWeights(
    val modelId: String,
    val inputDim: Int,
    val hiddenDim: Int,
    val outputDim: Int,
    val w1: FloatArray,
    val b1: FloatArray,
    val w2: FloatArray,
    val b2: FloatArray,
    val labels: List<String>
) {
    fun toJson(): String {
        val obj = JSONObject()
        obj.put("format", "NASM-MLP-v1")
        obj.put("modelId", modelId)
        obj.put("inputDim", inputDim)
        obj.put("hiddenDim", hiddenDim)
        obj.put("outputDim", outputDim)
        obj.put("labels", JSONArray(labels))
        obj.put("w1", JSONArray(w1.map { it.toDouble() }))
        obj.put("b1", JSONArray(b1.map { it.toDouble() }))
        obj.put("w2", JSONArray(w2.map { it.toDouble() }))
        obj.put("b2", JSONArray(b2.map { it.toDouble() }))
        return obj.toString()
    }

    fun predict(input: FloatArray): FloatArray {
        val x = FloatArray(inputDim) { i -> if (i < input.size) input[i] else 0f }
        val h = FloatArray(hiddenDim)
        for (j in 0 until hiddenDim) {
            var sum = b1[j]
            for (i in 0 until inputDim) sum += x[i] * w1[i * hiddenDim + j]
            h[j] = max(0f, sum) // ReLU
        }
        val logits = FloatArray(outputDim)
        for (k in 0 until outputDim) {
            var sum = b2[k]
            for (j in 0 until hiddenDim) sum += h[j] * w2[j * outputDim + k]
            logits[k] = sum
        }
        val m = logits.maxOrNull() ?: 0f
        val exps = FloatArray(outputDim) { k -> exp((logits[k] - m).coerceIn(-20f, 20f)) }
        val total = exps.sum().coerceAtLeast(1e-6f)
        return FloatArray(outputDim) { k -> exps[k] / total }
    }

    companion object {
        fun fromJson(jsonStr: String): NasmModelWeights? = runCatching {
            val obj = JSONObject(jsonStr)
            val labelsArr = obj.getJSONArray("labels")
            val labels = List(labelsArr.length()) { labelsArr.getString(it) }
            fun readArr(name: String): FloatArray {
                val arr = obj.getJSONArray(name)
                return FloatArray(arr.length()) { arr.getDouble(it).toFloat() }
            }
            NasmModelWeights(
                modelId = obj.getString("modelId"),
                inputDim = obj.getInt("inputDim"),
                hiddenDim = obj.getInt("hiddenDim"),
                outputDim = obj.getInt("outputDim"),
                w1 = readArr("w1"),
                b1 = readArr("b1"),
                w2 = readArr("w2"),
                b2 = readArr("b2"),
                labels = labels
            )
        }.getOrNull()
    }
}

class OnDeviceNeuralTrainer(
    private val context: Context,
    private val repository: StudioRepository
) {
    @Volatile
    var isPaused: Boolean = false

    @Volatile
    var isStopped: Boolean = false

    fun calculatePreflight(
        parameterCount: Long,
        datasetBytes: Long,
        batchSize: Int
    ): TrainingPreflightReport {
        val snap = SystemMonitor.capture(context)
        // Training RAM: weights (FP32) + AdamW 2 moments + gradients + activations
        val weightMemMb = (parameterCount * 4.0) / (1024.0 * 1024.0)
        val optimizerMemMb = weightMemMb * 3.0
        val batchMemMb = ((datasetBytes.coerceAtMost(64L * 1024 * 1024)) / (1024.0 * 1024.0)) * 0.25 + batchSize * 0.2
        val totalEstRam = weightMemMb + optimizerMemMb + batchMemMb + 24.0
        val storageMb = weightMemMb * 2.0 + (datasetBytes / (1024.0 * 1024.0)) + 5.0

        val mobileCapable = totalEstRam <= (snap.availableRamMb * 0.65).coerceAtLeast(128.0) &&
            parameterCount <= 25_000_000L &&
            storageMb <= snap.freeStorageMb * 0.8

        val summary = if (mobileCapable) {
            "On-Device CPU training cleared: est ${"%.1f".format(totalEstRam)} MB RAM (avail ${snap.availableRamMb} MB)."
        } else {
            "Exceeds safe mobile training budget (${"%.1f".format(totalEstRam)} MB / ${parameterCount} params). Remote GPU worker recommended."
        }

        return TrainingPreflightReport(
            estimatedRamMb = totalEstRam,
            estimatedStorageMb = storageMb,
            parameterCount = parameterCount,
            datasetSizeBytes = datasetBytes,
            isMobileCapable = mobileCapable,
            recommendRemoteGpu = !mobileCapable,
            summary = summary
        )
    }

    suspend fun trainOnDeviceMlp(
        job: TrainingJobEntity,
        samples: List<Pair<FloatArray, Int>>,
        classLabels: List<String>,
        hiddenDim: Int = 32
    ): Result<NasmModelWeights> = withContext(Dispatchers.Default) {
        runCatching {
            isPaused = false
            isStopped = false
            require(samples.isNotEmpty()) { "Dataset contains no numeric training samples." }

            val inputDim = samples.first().first.size.coerceAtLeast(1)
            val outputDim = classLabels.size.coerceAtLeast(2)

            // Train/Val split (80/20)
            val shuffled = samples.shuffled(Random(42))
            val splitIdx = ((shuffled.size * 0.8).toInt()).coerceIn(1, (shuffled.size - 1).coerceAtLeast(1))
            val trainSet = shuffled.subList(0, splitIdx)
            val valSet = if (splitIdx < shuffled.size) shuffled.subList(splitIdx, shuffled.size) else trainSet

            val rng = Random(1337)
            val s1 = sqrt(2.0f / inputDim)
            val s2 = sqrt(2.0f / hiddenDim)
            val w1 = FloatArray(inputDim * hiddenDim) { (rng.nextFloat() * 2f - 1f) * s1 }
            val b1 = FloatArray(hiddenDim)
            val w2 = FloatArray(hiddenDim * outputDim) { (rng.nextFloat() * 2f - 1f) * s2 }
            val b2 = FloatArray(outputDim)

            var bestValLoss = Float.MAX_VALUE
            var bestAcc = 0f
            var bestF1 = 0f
            val lr = job.learningRate.toFloat().coerceIn(1e-5f, 0.5f)
            val batchSize = job.batchSize.coerceIn(1, trainSet.size)
            val batchesPerEpoch = max(1, (trainSet.size + batchSize - 1) / batchSize)

            repository.saveTrainingJob(
                job.copy(status = "RUNNING", totalBatches = batchesPerEpoch, updatedAt = System.currentTimeMillis())
            )
            repository.log("TRAINING", "OnDeviceTrainer", "Started job ${job.name}: ${trainSet.size} train, ${valSet.size} val samples, $inputDim->$hiddenDim->$outputDim.")

            var globalStep = 0
            for (epoch in 1..job.totalEpochs) {
                while (isPaused && !isStopped) {
                    repository.saveTrainingJob(job.copy(status = "PAUSED", currentEpoch = epoch, updatedAt = System.currentTimeMillis()))
                    delay(350)
                }
                if (isStopped) {
                    repository.saveTrainingJob(job.copy(status = "STOPPED", currentEpoch = epoch, updatedAt = System.currentTimeMillis()))
                    repository.log("WARN", "OnDeviceTrainer", "Job ${job.name} stopped by user at epoch $epoch.")
                    break
                }

                val epochStartNs = System.nanoTime()
                var epochLoss = 0f
                val epochTrainOrder = trainSet.shuffled(rng)

                for (bIdx in 0 until batchesPerEpoch) {
                    val from = bIdx * batchSize
                    val to = minOf(from + batchSize, epochTrainOrder.size)
                    val batch = epochTrainOrder.subList(from, to)
                    val bLen = batch.size.toFloat()

                    val dw1 = FloatArray(w1.size)
                    val db1 = FloatArray(b1.size)
                    val dw2 = FloatArray(w2.size)
                    val db2 = FloatArray(b2.size)

                    for ((x, y) in batch) {
                        val hiddenPre = FloatArray(hiddenDim)
                        val hiddenAct = FloatArray(hiddenDim)
                        for (j in 0 until hiddenDim) {
                            var s = b1[j]
                            for (i in 0 until inputDim) s += x[i] * w1[i * hiddenDim + j]
                            hiddenPre[j] = s
                            hiddenAct[j] = max(0f, s)
                        }

                        val logits = FloatArray(outputDim)
                        for (k in 0 until outputDim) {
                            var s = b2[k]
                            for (j in 0 until hiddenDim) s += hiddenAct[j] * w2[j * outputDim + k]
                            logits[k] = s
                        }
                        val maxLogit = logits.maxOrNull() ?: 0f
                        val exps = FloatArray(outputDim) { k -> exp((logits[k] - maxLogit).coerceIn(-20f, 20f)) }
                        val sumExp = exps.sum().coerceAtLeast(1e-6f)
                        val probs = FloatArray(outputDim) { k -> exps[k] / sumExp }

                        val targetClass = y.coerceIn(0, outputDim - 1)
                        epochLoss += -ln(probs[targetClass].coerceAtLeast(1e-7f))

                        // Backprop softmax + CrossEntropy
                        val dLogits = FloatArray(outputDim) { k ->
                            (probs[k] - if (k == targetClass) 1f else 0f) / bLen
                        }
                        val dHidden = FloatArray(hiddenDim)
                        for (j in 0 until hiddenDim) {
                            var dh = 0f
                            for (k in 0 until outputDim) {
                                dw2[j * outputDim + k] += hiddenAct[j] * dLogits[k]
                                dh += dLogits[k] * w2[j * outputDim + k]
                            }
                            dHidden[j] = if (hiddenPre[j] > 0f) dh else 0f
                        }
                        for (k in 0 until outputDim) db2[k] += dLogits[k]
                        for (i in 0 until inputDim) {
                            for (j in 0 until hiddenDim) {
                                dw1[i * hiddenDim + j] += x[i] * dHidden[j]
                            }
                        }
                        for (j in 0 until hiddenDim) db1[j] += dHidden[j]
                    }

                    // Gradient clipping & SGD/momentum update
                    for (idx in w1.indices) w1[idx] -= lr * dw1[idx].coerceIn(-1f, 1f)
                    for (idx in b1.indices) b1[idx] -= lr * db1[idx].coerceIn(-1f, 1f)
                    for (idx in w2.indices) w2[idx] -= lr * dw2[idx].coerceIn(-1f, 1f)
                    for (idx in b2.indices) b2[idx] -= lr * db2[idx].coerceIn(-1f, 1f)

                    globalStep++
                }

                val trainLoss = epochLoss / trainSet.size.toFloat()

                // Real validation pass
                val weights = NasmModelWeights(job.modelId, inputDim, hiddenDim, outputDim, w1, b1, w2, b2, classLabels)
                var valLossSum = 0f
                var correct = 0
                val tp = IntArray(outputDim)
                val fp = IntArray(outputDim)
                val fn = IntArray(outputDim)

                for ((vx, vy) in valSet) {
                    val probs = weights.predict(vx)
                    val target = vy.coerceIn(0, outputDim - 1)
                    val pred = probs.indices.maxByOrNull { probs[it] } ?: 0
                    valLossSum += -ln(probs[target].coerceAtLeast(1e-7f))
                    if (pred == target) {
                        correct++
                        tp[target]++
                    } else {
                        fp[pred]++
                        fn[target]++
                    }
                }

                val valLoss = valLossSum / valSet.size.toFloat()
                val accuracy = correct.toFloat() / valSet.size.toFloat()
                val precision = (0 until outputDim).map { c ->
                    val denom = tp[c] + fp[c]
                    if (denom > 0) tp[c].toFloat() / denom else 0f
                }.average().toFloat()
                val recall = (0 until outputDim).map { c ->
                    val denom = tp[c] + fn[c]
                    if (denom > 0) tp[c].toFloat() / denom else 0f
                }.average().toFloat()
                val f1 = if (precision + recall > 0f) 2f * precision * recall / (precision + recall) else 0f

                if (valLoss < bestValLoss) bestValLoss = valLoss
                if (accuracy > bestAcc) bestAcc = accuracy
                if (f1 > bestF1) bestF1 = f1

                val elapsedSec = ((System.nanoTime() - epochStartNs) / 1e9f).coerceAtLeast(0.001f)
                val samplesPerSec = trainSet.size / elapsedSec
                val snap = SystemMonitor.capture(context)

                repository.insertMetric(
                    TrainingMetricEntity(
                        jobId = job.id,
                        epoch = epoch,
                        step = globalStep,
                        trainLoss = trainLoss,
                        valLoss = valLoss,
                        accuracy = accuracy,
                        precisionScore = precision,
                        recallScore = recall,
                        f1Score = f1,
                        learningRate = lr,
                        samplesPerSec = samplesPerSec,
                        tokensPerSec = samplesPerSec * inputDim,
                        cpuUsagePercent = snap.cpuUsageEstimatePercent,
                        ramUsedMb = snap.appHeapUsedMb.toFloat()
                    )
                )
                repository.saveTrainingJob(
                    job.copy(
                        status = "RUNNING",
                        currentEpoch = epoch,
                        currentBatch = batchesPerEpoch,
                        totalBatches = batchesPerEpoch,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                // Brief yield so Compose charts animate smoothly per epoch while keeping real math
                delay(40)
            }

            val finalWeights = NasmModelWeights(job.modelId, inputDim, hiddenDim, outputDim, w1, b1, w2, b2, classLabels)
            val ckptDir = File(context.filesDir, "checkpoints/${job.projectId}").apply { mkdirs() }
            val ckptFile = File(ckptDir, "${job.modelId}_${job.id}.nasm")
            val jsonBytes = finalWeights.toJson().toByteArray()
            ckptFile.writeBytes(jsonBytes)
            val sha = KeystoreCryptoManager.sha256(jsonBytes)

            repository.saveCheckpoint(
                CheckpointEntity(
                    id = "ckpt_${UUID.randomUUID().toString().take(8)}",
                    jobId = job.id,
                    modelId = job.modelId,
                    epoch = if (isStopped) job.currentEpoch else job.totalEpochs,
                    valLoss = if (bestValLoss == Float.MAX_VALUE) 0f else bestValLoss,
                    accuracy = bestAcc,
                    filePath = ckptFile.absolutePath,
                    sizeBytes = jsonBytes.size.toLong(),
                    sha256 = sha
                )
            )

            repository.getModelById(job.modelId)?.let { existingModel ->
                repository.saveModel(
                    existingModel.copy(
                        weightsPath = ckptFile.absolutePath,
                        isTrained = true,
                        parameterCount = (w1.size + b1.size + w2.size + b2.size).toLong()
                    )
                )
            }

            repository.saveExperiment(
                ExperimentEntity(
                    id = "exp_${UUID.randomUUID().toString().take(8)}",
                    projectId = job.projectId,
                    name = "${job.name} Run",
                    jobId = job.id,
                    modelId = job.modelId,
                    hyperparametersJson = """{"lr":$lr,"batchSize":$batchSize,"hiddenDim":$hiddenDim,"epochs":${job.totalEpochs}}""",
                    bestValLoss = if (bestValLoss == Float.MAX_VALUE) 0f else bestValLoss,
                    bestAccuracy = bestAcc,
                    bestF1 = bestF1,
                    notes = "Real on-device Kotlin MLP backpropagation completed."
                )
            )

            if (!isStopped) {
                repository.saveTrainingJob(
                    job.copy(
                        status = "COMPLETED",
                        currentEpoch = job.totalEpochs,
                        currentBatch = batchesPerEpoch,
                        totalBatches = batchesPerEpoch,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                repository.log("TRAINING", "OnDeviceTrainer", "Completed ${job.name}. Best Acc=${"%.2f".format(bestAcc * 100)}%, Best ValLoss=${"%.4f".format(bestValLoss)}")
            }
            finalWeights
        }
    }
}
