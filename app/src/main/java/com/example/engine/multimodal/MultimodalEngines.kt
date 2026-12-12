package com.example.engine.multimodal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

data class Mesh3DData(
    val name: String,
    val vertices: List<FloatArray>, // x, y, z normalized to [-1, 1]
    val edges: List<Pair<Int, Int>>,
    val vertexCount: Int,
    val faceCount: Int
)

data class AudioAnalysisReport(
    val sampleCount: Int,
    val rmsEnergy: Float,
    val peakAmplitude: Float,
    val zeroCrossingRate: Float,
    val waveformPreview: List<Float>
)

object MultimodalEngines {

    fun loadScaledBitmap(context: Context, uri: Uri, maxDim: Int = 512): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        }.getOrNull()
    }

    fun enhanceBitmap(source: Bitmap, mode: String): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val cm = ColorMatrix()
        when (mode) {
            "GRAYSCALE" -> cm.setSaturation(0f)
            "HIGH_CONTRAST" -> {
                val c = 1.45f
                val t = (-0.5f * c + 0.5f) * 255f
                cm.set(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            "NORMALIZE_BLUE" -> {
                cm.setScale(0.95f, 1.05f, 1.25f, 1f)
            }
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    fun computeImageColorEmbedding(bitmap: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        val hist = FloatArray(24) // 8 bins R, 8 bins G, 8 bins B
        val total = (scaled.width * scaled.height).toFloat().coerceAtLeast(1f)
        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val p = scaled.getPixel(x, y)
                val r = ((p shr 16) and 0xFF) / 32
                val g = ((p shr 8) and 0xFF) / 32
                val b = (p and 0xFF) / 32
                hist[r.coerceIn(0, 7)] += 1f / total
                hist[8 + g.coerceIn(0, 7)] += 1f / total
                hist[16 + b.coerceIn(0, 7)] += 1f / total
            }
        }
        val norm = sqrt(hist.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-6f)
        return FloatArray(hist.size) { hist[it] / norm }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        val n = minOf(a.size, b.size)
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in 0 until n) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom > 1e-6f) dot / denom else 0f
    }

    suspend fun extractVideoFrames(
        context: Context,
        uri: Uri,
        frameCount: Int = 4
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val frames = mutableListOf<Bitmap>()
        runCatching {
            val mmr = MediaMetadataRetriever()
            mmr.setDataSource(context, uri)
            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 4000L
            val stepUs = (durationMs * 1000L) / (frameCount + 1).coerceAtLeast(1)
            for (i in 1..frameCount) {
                mmr.getFrameAtTime(i * stepUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                    frames.add(Bitmap.createScaledBitmap(bmp, 320, 180, true))
                }
            }
            mmr.release()
        }
        frames
    }

    fun analyzePcmSamples(pcm: ShortArray): AudioAnalysisReport {
        if (pcm.isEmpty()) return AudioAnalysisReport(0, 0f, 0f, 0f, emptyList())
        var sumSq = 0.0
        var peak = 0f
        var zcr = 0
        for (i in pcm.indices) {
            val norm = pcm[i] / 32768f
            sumSq += norm * norm
            val a = abs(norm)
            if (a > peak) peak = a
            if (i > 0 && ((pcm[i] >= 0) != (pcm[i - 1] >= 0))) zcr++
        }
        val rms = sqrt(sumSq / pcm.size).toFloat()
        val zcrRate = zcr.toFloat() / pcm.size
        val bins = 48
        val step = (pcm.size / bins).coerceAtLeast(1)
        val preview = (0 until bins).map { b ->
            val start = b * step
            val end = minOf(start + step, pcm.size)
            var maxBin = 0f
            for (j in start until end) {
                val v = abs(pcm[j] / 32768f)
                if (v > maxBin) maxBin = v
            }
            maxBin
        }
        return AudioAnalysisReport(pcm.size, rms, peak, zcrRate, preview)
    }

    fun applyNoiseGate(pcm: ShortArray, threshold: Float = 0.03f): ShortArray {
        val threshShort = (threshold * 32768f).toInt()
        return ShortArray(pcm.size) { i ->
            if (abs(pcm[i].toInt()) < threshShort) 0 else pcm[i]
        }
    }

    fun parseObjOrBuiltInMesh(context: Context, uri: Uri? = null, preset: String = "Cube"): Mesh3DData {
        if (uri != null) {
            val parsed = runCatching {
                val verts = mutableListOf<FloatArray>()
                val edges = mutableSetOf<Pair<Int, Int>>()
                var faceCount = 0
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BufferedReader(InputStreamReader(input)).useLines { lines ->
                        lines.take(8000).forEach { raw ->
                            val line = raw.trim()
                            if (line.startsWith("v ")) {
                                val p = line.split(Regex("\\s+"))
                                if (p.size >= 4) {
                                    verts.add(floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat()))
                                }
                            } else if (line.startsWith("f ")) {
                                faceCount++
                                val idxs = line.split(Regex("\\s+")).drop(1)
                                    .mapNotNull { it.substringBefore('/').toIntOrNull()?.minus(1) }
                                    .filter { it in verts.indices }
                                for (k in idxs.indices) {
                                    val a = idxs[k]
                                    val b = idxs[(k + 1) % idxs.size]
                                    edges.add(minOf(a, b) to maxOf(a, b))
                                }
                            }
                        }
                    }
                }
                if (verts.isNotEmpty()) {
                    val maxAbs = verts.maxOf { v -> maxOf(abs(v[0]), maxOf(abs(v[1]), abs(v[2]))) }.coerceAtLeast(1e-4f)
                    val normVerts = verts.map { v -> floatArrayOf(v[0] / maxAbs, v[1] / maxAbs, v[2] / maxAbs) }
                    Mesh3DData(uri.lastPathSegment ?: "Imported OBJ", normVerts, edges.toList(), normVerts.size, faceCount)
                } else null
            }.getOrNull()
            if (parsed != null) return parsed
        }

        // Built-in parametric geometric meshes (Octahedron / Tensor Lattice / Cube)
        return when (preset) {
            "Octahedron" -> {
                val v = listOf(
                    floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 1f),
                    floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 0f, -1f), floatArrayOf(0f, -1f, 0f)
                )
                val e = listOf(
                    0 to 1, 0 to 2, 0 to 3, 0 to 4,
                    5 to 1, 5 to 2, 5 to 3, 5 to 4,
                    1 to 2, 2 to 3, 3 to 4, 4 to 1
                )
                Mesh3DData("Parametric Octahedron", v, e, v.size, 8)
            }
            "Tensor Grid" -> {
                val v = mutableListOf<FloatArray>()
                val e = mutableListOf<Pair<Int, Int>>()
                val n = 3
                for (x in 0 until n) for (y in 0 until n) for (z in 0 until n) {
                    v.add(floatArrayOf((x - 1) * 0.65f, (y - 1) * 0.65f, (z - 1) * 0.65f))
                }
                fun idx(x: Int, y: Int, z: Int) = x * n * n + y * n + z
                for (x in 0 until n) for (y in 0 until n) for (z in 0 until n) {
                    val cur = idx(x, y, z)
                    if (x + 1 < n) e.add(cur to idx(x + 1, y, z))
                    if (y + 1 < n) e.add(cur to idx(x, y + 1, z))
                    if (z + 1 < n) e.add(cur to idx(x, y, z + 1))
                }
                Mesh3DData("3x3x3 Tensor Lattice", v, e, v.size, 24)
            }
            else -> {
                val v = listOf(
                    floatArrayOf(-0.7f, -0.7f, -0.7f), floatArrayOf(0.7f, -0.7f, -0.7f),
                    floatArrayOf(0.7f, 0.7f, -0.7f), floatArrayOf(-0.7f, 0.7f, -0.7f),
                    floatArrayOf(-0.7f, -0.7f, 0.7f), floatArrayOf(0.7f, -0.7f, 0.7f),
                    floatArrayOf(0.7f, 0.7f, 0.7f), floatArrayOf(-0.7f, 0.7f, 0.7f)
                )
                val e = listOf(
                    0 to 1, 1 to 2, 2 to 3, 3 to 0,
                    4 to 5, 5 to 6, 6 to 7, 7 to 4,
                    0 to 4, 1 to 5, 2 to 6, 3 to 7
                )
                Mesh3DData("Unit Calibration Cube", v, e, 8, 6)
            }
        }
    }

    fun speakOfflineTts(context: Context, text: String, onStatus: (String) -> Unit) {
        var tts: TextToSpeech? = null
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nasm_tts_${System.currentTimeMillis()}")
                onStatus("Speaking offline via Android TextToSpeech")
            } else {
                onStatus("Offline TTS engine unavailable on this device.")
            }
        }
    }
}
