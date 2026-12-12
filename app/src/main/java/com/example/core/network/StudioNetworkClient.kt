package com.example.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class HfModelSummary(
    val id: String,
    val author: String,
    val pipelineTag: String,
    val downloads: Long,
    val likes: Int,
    val isPrivate: Boolean,
    val tags: List<String>
)

data class HfDatasetSummary(
    val id: String,
    val author: String,
    val downloads: Long,
    val likes: Int,
    val isPrivate: Boolean,
    val tags: List<String>
)

data class ApiProbeResult(
    val success: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val summary: String
)

class StudioNetworkClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
        .build()

    suspend fun searchHuggingFaceModels(
        query: String,
        token: String? = null,
        limit: Int = 20
    ): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
            val url = if (query.isBlank()) {
                "https://huggingface.co/api/models?sort=downloads&direction=-1&limit=$limit"
            } else {
                "https://huggingface.co/api/models?search=$encoded&sort=downloads&direction=-1&limit=$limit"
            }
            val req = Request.Builder().url(url).apply {
                if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
            }.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Hugging Face API HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val arr = JSONArray(body)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val id = obj.optString("id", obj.optString("modelId", "unknown"))
                        val tagsArr = obj.optJSONArray("tags")
                        val tags = buildList {
                            if (tagsArr != null) {
                                for (t in 0 until minOf(tagsArr.length(), 6)) add(tagsArr.optString(t))
                            }
                        }
                        add(
                            HfModelSummary(
                                id = id,
                                author = obj.optString("author", id.substringBefore("/", "hf")),
                                pipelineTag = obj.optString("pipeline_tag", "transformer"),
                                downloads = obj.optLong("downloads", 0L),
                                likes = obj.optInt("likes", 0),
                                isPrivate = obj.optBoolean("private", false),
                                tags = tags
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun searchHuggingFaceDatasets(
        query: String,
        token: String? = null,
        limit: Int = 20
    ): Result<List<HfDatasetSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
            val url = if (query.isBlank()) {
                "https://huggingface.co/api/datasets?sort=downloads&direction=-1&limit=$limit"
            } else {
                "https://huggingface.co/api/datasets?search=$encoded&sort=downloads&direction=-1&limit=$limit"
            }
            val req = Request.Builder().url(url).apply {
                if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
            }.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Hugging Face Datasets HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val arr = JSONArray(body)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val id = obj.optString("id", "unknown")
                        val tagsArr = obj.optJSONArray("tags")
                        val tags = buildList {
                            if (tagsArr != null) {
                                for (t in 0 until minOf(tagsArr.length(), 6)) add(tagsArr.optString(t))
                            }
                        }
                        add(
                            HfDatasetSummary(
                                id = id,
                                author = obj.optString("author", id.substringBefore("/", "hf")),
                                downloads = obj.optLong("downloads", 0L),
                                likes = obj.optInt("likes", 0),
                                isPrivate = obj.optBoolean("private", false),
                                tags = tags
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun verifyHuggingFaceToken(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://huggingface.co/api/whoami-v2")
                .header("Authorization", "Bearer $token")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Auth failed (HTTP ${resp.code})")
                val json = JSONObject(resp.body?.string().orEmpty())
                val user = json.optString("name", "authenticated-user")
                val type = json.optString("type", "user")
                "Authenticated as $user ($type)"
            }
        }
    }

    suspend fun createHuggingFaceRepo(
        token: String,
        repoName: String,
        repoType: String = "model",
        isPrivate: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("name", repoName)
                put("type", repoType)
                put("private", isPrivate)
            }
            val req = Request.Builder()
                .url("https://huggingface.co/api/repos/create")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HF repo creation failed HTTP ${resp.code}: $raw")
                val json = JSONObject(raw)
                json.optString("url", "https://huggingface.co/$repoName")
            }
        }
    }

    suspend fun downloadFileStreaming(
        url: String,
        destinationFile: File,
        token: String? = null,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).apply {
                if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
            }.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed HTTP ${resp.code}")
                val body = resp.body ?: error("Empty download body")
                val total = body.contentLength()
                var downloaded = 0L
                destinationFile.parentFile?.mkdirs()
                body.byteStream().use { input ->
                    destinationFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
                downloaded
            }
        }
    }

    suspend fun testHttpEndpoint(
        url: String,
        authType: String,
        secret: String,
        customHeadersJson: String = "{}"
    ): ApiProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val builder = Request.Builder().url(url)
            when (authType) {
                "BEARER" -> if (secret.isNotBlank()) builder.header("Authorization", "Bearer $secret")
                "API_KEY_HEADER" -> if (secret.isNotBlank()) builder.header("x-api-key", secret)
            }
            runCatching {
                val headers = JSONObject(customHeadersJson)
                headers.keys().forEach { key ->
                    builder.header(key, headers.optString(key))
                }
            }
            client.newCall(builder.build()).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                val snippet = resp.body?.string()?.take(200).orEmpty()
                ApiProbeResult(
                    success = resp.isSuccessful,
                    statusCode = resp.code,
                    latencyMs = latency,
                    summary = if (resp.isSuccessful) "HTTP ${resp.code} OK (${latency}ms)" else "HTTP ${resp.code}: $snippet"
                )
            }
        } catch (e: Exception) {
            ApiProbeResult(
                success = false,
                statusCode = -1,
                latencyMs = System.currentTimeMillis() - start,
                summary = e.localizedMessage ?: "Connection error"
            )
        }
    }

    suspend fun callOpenAiCompatibleChat(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trimEnd('/')
            val endpoint = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"
            val payload = JSONObject().apply {
                put("model", modelId.ifBlank { "gpt-4o-mini" })
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                })
            }
            val req = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $apiKey")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: $raw")
                val json = JSONObject(raw)
                json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        }
    }

    fun openTrainingWebSocket(
        wsUrl: String,
        token: String? = null,
        onMessage: (String) -> Unit,
        onError: (String) -> Unit,
        onClosed: () -> Unit
    ): WebSocket {
        val req = Request.Builder().url(wsUrl).apply {
            if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
        }.build()
        return client.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                onMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onError(t.localizedMessage ?: "WebSocket connection failed")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onClosed()
            }
        })
    }
}
