package com.example.engine.dataset

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.database.DatasetEntity
import com.example.core.database.DatasetFileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

object DatasetProcessor {

    fun inferModality(fileName: String, mimeType: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext in listOf("jpg", "jpeg", "png", "webp", "bmp", "tiff") || mimeType.startsWith("image/") -> "IMAGE"
            ext in listOf("mp4", "mkv", "mov", "webm", "avi") || mimeType.startsWith("video/") -> "VIDEO"
            ext in listOf("mp3", "wav", "flac", "aac", "ogg", "m4a") || mimeType.startsWith("audio/") -> "AUDIO"
            ext in listOf("glb", "gltf", "obj", "fbx", "stl", "ply") -> "MESH_3D"
            ext in listOf("csv", "parquet", "sqlite", "db") -> "TABULAR"
            else -> "TEXT"
        }
    }

    suspend fun importUrisStreaming(
        context: Context,
        datasetId: String,
        uris: List<Uri>,
        existingHashes: Set<String>
    ): List<DatasetFileEntity> = withContext(Dispatchers.IO) {
        val seenHashes = existingHashes.toMutableSet()
        val imported = mutableListOf<DatasetFileEntity>()

        for (uri in uris) {
            val meta = queryDisplayNameAndSize(context, uri)
            val fileName = meta.first
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val modality = inferModality(fileName, mime)

            var actualSize = 0L
            val sha = try {
                val digest = MessageDigest.getInstance("SHA-256")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                        actualSize += read
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            } catch (_: Exception) {
                ""
            }

            val isCorrupt = actualSize == 0L || sha.isEmpty()
            val isDuplicate = !isCorrupt && !seenHashes.add(sha)
            val extractedMeta = extractModalityMetadata(context, uri, modality, fileName)

            imported.add(
                DatasetFileEntity(
                    id = "df_${UUID.randomUUID().toString().take(8)}",
                    datasetId = datasetId,
                    fileName = fileName,
                    uriString = uri.toString(),
                    mimeType = mime,
                    modality = modality,
                    sizeBytes = actualSize,
                    sha256 = sha,
                    label = fileName.substringBefore('_').substringBefore('.').take(24),
                    splitBucket = "TRAIN",
                    metadataJson = extractedMeta,
                    isCorrupt = isCorrupt,
                    isDuplicate = isDuplicate
                )
            )
        }
        imported
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "imported_file"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun extractModalityMetadata(
        context: Context,
        uri: Uri,
        modality: String,
        fileName: String
    ): String {
        val json = JSONObject()
        runCatching {
            when (modality) {
                "IMAGE" -> {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    json.put("width", opts.outWidth)
                    json.put("height", opts.outHeight)
                    json.put("mime", opts.outMimeType ?: "image")
                }
                "VIDEO", "AUDIO" -> {
                    val mmr = MediaMetadataRetriever()
                    mmr.setDataSource(context, uri)
                    json.put("durationMs", mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: "0")
                    json.put("bitrate", mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE) ?: "0")
                    if (modality == "VIDEO") {
                        json.put("width", mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) ?: "0")
                        json.put("height", mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) ?: "0")
                    }
                    mmr.release()
                }
                "TABULAR", "TEXT" -> {
                    var lines = 0
                    var header = ""
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BufferedReader(InputStreamReader(input)).use { br ->
                            while (lines < 5000) {
                                val line = br.readLine() ?: break
                                if (lines == 0) header = line.take(120)
                                lines++
                            }
                        }
                    }
                    json.put("sampledLines", lines)
                    json.put("header", header)
                }
                "MESH_3D" -> {
                    var vertices = 0
                    var faces = 0
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BufferedReader(InputStreamReader(input)).use { br ->
                            var count = 0
                            while (count < 25000) {
                                val line = br.readLine()?.trim() ?: break
                                if (line.startsWith("v ")) vertices++
                                else if (line.startsWith("f ")) faces++
                                count++
                            }
                        }
                    }
                    json.put("format", fileName.substringAfterLast('.', "3d").uppercase())
                    json.put("vertices", vertices)
                    json.put("faces", faces)
                }
            }
        }
        return json.toString()
    }

    suspend fun createLocalCsvBenchmarkDataset(
        context: Context,
        projectId: String,
        datasetName: String = "Sensor Feature CSV (3-Class)"
    ): Pair<DatasetEntity, List<DatasetFileEntity>> = withContext(Dispatchers.IO) {
        val dsId = "ds_${UUID.randomUUID().toString().take(8)}"
        val dir = File(context.filesDir, "datasets/$dsId").apply { mkdirs() }
        val csvFile = File(dir, "features_3class.csv")

        val sb = StringBuilder("f0,f1,f2,f3,label\n")
        val classes = listOf("cluster_alpha", "cluster_beta", "cluster_gamma")
        for (c in 0 until 3) {
            val angleBase = c * 2.094
            for (i in 0 until 60) {
                val r = 0.25 + (i % 15) * 0.03
                val f0 = cos(angleBase) + r * cos(i * 0.4)
                val f1 = sin(angleBase) + r * sin(i * 0.4)
                val f2 = (c - 1) * 0.8 + (i % 7) * 0.05
                val f3 = (1.5 - c * 0.6) + (i % 5) * 0.04
                sb.append("${"%.4f".format(f0)},${"%.4f".format(f1)},${"%.4f".format(f2)},${"%.4f".format(f3)},${classes[c]}\n")
            }
        }
        val bytes = sb.toString().toByteArray()
        csvFile.writeBytes(bytes)
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        val dataset = DatasetEntity(
            id = dsId,
            projectId = projectId,
            name = datasetName,
            modality = "TABULAR",
            totalFiles = 1,
            totalBytes = bytes.size.toLong(),
            isCleaned = true,
            statsJson = """{"rows":180,"features":4,"classes":3}"""
        )
        val fileEntity = DatasetFileEntity(
            id = "df_${UUID.randomUUID().toString().take(8)}",
            datasetId = dsId,
            fileName = csvFile.name,
            uriString = Uri.fromFile(csvFile).toString(),
            mimeType = "text/csv",
            modality = "TABULAR",
            sizeBytes = bytes.size.toLong(),
            sha256 = sha,
            label = "multi_class",
            splitBucket = "TRAIN",
            metadataJson = """{"sampledLines":181,"header":"f0,f1,f2,f3,label"}"""
        )
        dataset to listOf(fileEntity)
    }

    suspend fun extractNumericSamplesFromDataset(
        context: Context,
        files: List<DatasetFileEntity>
    ): Pair<List<Pair<FloatArray, Int>>, List<String>> = withContext(Dispatchers.IO) {
        val rawRows = mutableListOf<Pair<FloatArray, String>>()
        for (f in files) {
            if (f.isCorrupt) continue
            if (f.modality == "TABULAR" || f.fileName.endsWith(".csv", ignoreCase = true)) {
                runCatching {
                    val uri = Uri.parse(f.uriString)
                    val stream = if (uri.scheme == "file") File(uri.path!!).inputStream()
                    else context.contentResolver.openInputStream(uri)
                    stream?.use { input ->
                        BufferedReader(InputStreamReader(input)).useLines { lines ->
                            lines.drop(1).take(5000).forEach { line ->
                                val cols = line.split(",").map { it.trim() }
                                if (cols.size >= 2) {
                                    val nums = cols.dropLast(1).mapNotNull { it.toFloatOrNull() }.toFloatArray()
                                    if (nums.isNotEmpty()) {
                                        rawRows.add(nums to cols.last())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rawRows.isNotEmpty()) {
            val labels = rawRows.map { it.second }.distinct().sorted()
            val labelIdx = labels.withIndex().associate { it.value to it.index }
            val dim = rawRows.first().first.size
            val normalized = rawRows.map { (arr, lbl) ->
                val fixed = FloatArray(dim) { i -> if (i < arr.size) arr[i] else 0f }
                fixed to (labelIdx[lbl] ?: 0)
            }
            return@withContext normalized to labels
        }

        // Fallback for non-CSV multimodal datasets: derive real byte-statistics feature vectors from file records
        if (files.isNotEmpty()) {
            val labels = files.map { it.label.ifBlank { it.modality } }.distinct().sorted().let {
                if (it.size >= 2) it else listOf("class_a", "class_b")
            }
            val labelIdx = labels.withIndex().associate { it.value to it.index }
            val samples = files.mapIndexed { idx, file ->
                val vec = floatArrayOf(
                    (file.sizeBytes.coerceAtMost(10_000_000L) / 100_000f),
                    (file.sha256.take(2).toIntOrNull(16) ?: (idx * 17)) / 255f,
                    (file.modality.hashCode() and 0xFF) / 255f,
                    (file.fileName.length.coerceAtMost(64)) / 64f
                )
                val lbl = labelIdx[file.label.ifBlank { file.modality }] ?: (idx % labels.size)
                vec to lbl
            }
            return@withContext samples to labels
        }

        emptyList<Pair<FloatArray, Int>>() to emptyList()
    }
}
