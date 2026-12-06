package com.lvdong.fit.ai

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lvdong.fit.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException

/**
 * OpenAI Chat Completions 兼容客户端。只用 HttpURLConnection + Gson，不引入第三方网络库。
 */
class AiClient {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 120_000
        private const val MAX_RESPONSE_BYTES = 1_048_576
    }

    /** baseUrl 拼到 /chat/completions；已经带上路径的不重复拼。 */
    fun endpoint(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.endsWith("/chat/completions")) trimmed else "$trimmed/chat/completions"
    }

    fun chat(
        config: AiConfig,
        messages: List<ChatMessage>,
        temperature: Double,
        maxTokens: Int
    ): String {
        val url = endpoint(config.baseUrl)
        requireAllowedUrl(url)

        val body = JsonObject().apply {
            addProperty("model", config.model)
            addProperty("temperature", temperature)
            addProperty("max_tokens", maxTokens)
            addProperty("stream", false)
            add("messages", com.google.gson.JsonArray().apply {
                messages.forEach { message ->
                    add(JsonObject().apply {
                        addProperty("role", message.role)
                        addProperty("content", message.content)
                    })
                }
            })
        }

        val conn = openConnection(url, config.apiKey)
        try {
            conn.outputStream.use { out ->
                out.write(body.toString().toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            val text = readLimited(if (code in 200..299) conn.inputStream else conn.errorStream)
            if (code !in 200..299) {
                throw AiException(mapHttpError(code, text))
            }
            return extractContent(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnection(url: String, apiKey: String): HttpURLConnection {
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.instanceFollowRedirects = false
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.useCaches = false
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer $apiKey")
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "Lvdong/${BuildConfig.VERSION_NAME} (Android)")
        return conn
    }

    private fun requireAllowedUrl(url: String) {
        val uri = runCatching { URI(url) }.getOrNull() ?: throw AiException("接口地址格式不正确")
        if (uri.scheme == "https" && !uri.host.isNullOrBlank()) return
        if (BuildConfig.DEBUG && uri.scheme == "http" && uri.host in setOf("10.0.2.2", "localhost", "127.0.0.1")) {
            return
        }
        throw AiException("接口地址必须是 HTTPS")
    }

    private fun readLimited(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        stream.use { input ->
            val buffer = ByteArray(16 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_RESPONSE_BYTES) throw AiException("AI 返回内容过大")
                out.write(buffer, 0, n)
            }
            return out.toString("UTF-8")
        }
    }

    private fun extractContent(raw: String): String {
        val root = runCatching { JsonParser.parseString(raw) }.getOrNull()
            ?: throw AiException("AI 返回的不是有效 JSON")
        val choices = root.asJsonObject.getAsJsonArray("choices")
            ?: throw AiException("AI 没有返回结果，请重试")
        val first = choices.firstOrNull()?.asJsonObject
            ?: throw AiException("AI 没有返回结果，请重试")
        val message = first.getAsJsonObject("message")
        val content = message?.get("content")?.takeIf { !it.isJsonNull }?.asString
        if (content.isNullOrBlank()) throw AiException("AI 返回了空内容，请重试")
        return content.trim()
    }

    private fun mapHttpError(code: Int, body: String): String {
        val detail = runCatching {
            JsonParser.parseString(body).asJsonObject
                .getAsJsonObject("error")?.get("message")?.asString
        }.getOrNull()
        return when (code) {
            401, 403 -> "API Key 无效或无权限（HTTP $code）"
            404 -> "接口地址或模型不存在（HTTP 404）"
            429 -> "请求太频繁或额度不足（HTTP 429）"
            in 500..599 -> "AI 服务端错误（HTTP $code）"
            else -> detail?.take(80) ?: "请求失败（HTTP $code）"
        }
    }

    fun friendlyError(t: Throwable): String = when (t) {
        is AiException -> t.message ?: "AI 请求失败"
        is UnknownHostException -> "无法连接 AI 服务（网络或 DNS）"
        is SocketTimeoutException -> "连接 AI 服务超时，请重试"
        is IOException -> t.message ?: "网络错误"
        else -> t.message ?: "AI 请求失败"
    }
}
