package com.yunke.ainote.remote

import com.yunke.ainote.settings.RemoteConfig
import com.yunke.ainote.settings.UsageRecord
import com.yunke.ainote.log.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RemoteException(message: String) : Exception(message)

/**
 * OpenAI 兼容云端对话客户端（非流式，整段返回）。
 * 兼容 DeepSeek / 其他 OpenAI 协议端点：POST {base}/chat/completions。
 */
class RemoteChatClient {

    fun chat(
        cfg: RemoteConfig,
        systemPrompt: String,
        userPrompt: String,
        history: List<Pair<String, String>> = emptyList(),
        temperature: Float = 0.7f,
        maxTokens: Int = 2048,
    ): String {
        val messages = buildMessages(systemPrompt, history, userPrompt)
        val body = JSONObject()
            .put("model", cfg.modelName)
            .put("messages", messages)
            .put("temperature", temperature)
            .put("max_tokens", maxTokens)
            .put("stream", false)

        val url = buildUrl(cfg.baseUrl, "/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 60000
            setRequestProperty("Content-Type", "application/json")
            if (cfg.apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${cfg.apiKey.trim()}")
            }
            setRequestProperty("Accept", "application/json")
            doOutput = true
        }

        return try {
            conn.outputStream.use { os ->
                os.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""

            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(text).getJSONObject("error").getString("message")
                }.getOrNull() ?: "HTTP $code"
                throw RemoteException(msg)
            }

            val root = JSONObject(text)
            val choices = root.optJSONArray("choices")
                ?: throw RemoteException("响应缺少 choices 字段")
            val first = choices.getJSONObject(0)
            val message = first.optJSONObject("message")
            var content = message?.optString("content", "") ?: first.optString("text", "")
            if (content.isBlank()) {
                content = message?.optString("reasoning_content", "") ?: ""
            }
            content.ifBlank { "（云端返回空内容）" }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 拉取 OpenAI 兼容端点可用模型 id 列表：GET {base}/models。
     * 解析标准响应 data[].id；失败抛 [RemoteException]。
     */
    fun listModels(cfg: RemoteConfig): List<String> {
        val url = buildUrl(cfg.baseUrl, "/models")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000
            if (cfg.apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${cfg.apiKey.trim()}")
            }
            setRequestProperty("Accept", "application/json")
            doOutput = false
        }

        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""

            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(text).getJSONObject("error").getString("message")
                }.getOrNull() ?: "HTTP $code"
                throw RemoteException(msg)
            }

            val root = JSONObject(text)
            val data = root.optJSONArray("data") ?: root.optJSONArray("models")
                ?: throw RemoteException("响应缺少 data 字段")
            val ids = mutableListOf<String>()
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { obj.optString("name", "") }
                if (id.isNotBlank()) ids.add(id)
            }
            if (ids.isEmpty()) throw RemoteException("端点未返回可用模型")
            ids.distinct()
        } finally {
            conn.disconnect()
        }
    }

    /**
     * SSE 流式补全：逐段回调累积的正文与思维链，结束返回用量。
     * 兼容 DeepSeek / 其他 OpenAI 兼容端点；reasoning_content 为思维链字段。
     */
    fun chatStream(
        cfg: RemoteConfig,
        systemPrompt: String,
        userPrompt: String,
        temperature: Float,
        maxTokens: Int,
        history: List<Pair<String, String>> = emptyList(),
        onDelta: (content: String, reasoning: String) -> Unit,
    ): UsageRecord? {
        val messages = buildMessages(systemPrompt, history, userPrompt)
        val body = JSONObject()
            .put("model", cfg.modelName)
            .put("messages", messages)
            .put("temperature", temperature)
            .put("max_tokens", maxTokens)
            .put("stream", true)

        val url = buildUrl(cfg.baseUrl, "/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 60000
            setRequestProperty("Content-Type", "application/json")
            if (cfg.apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${cfg.apiKey.trim()}")
            }
            setRequestProperty("Accept", "text/event-stream")
            doOutput = true
        }

        var content = ""
        var reasoning = ""
        var usagePrompt = 0
        var usageCompletion = 0
        var hasUsage = false

        try {
            conn.outputStream.use { os -> os.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (code !in 200..299) {
                val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
                val msg = runCatching {
                    JSONObject(text).getJSONObject("error").getString("message")
                }.getOrNull() ?: "HTTP $code"
                throw RemoteException(msg)
            }

            stream?.bufferedReader()?.useLines { lines ->
                lines.forEach { line ->
                    if (!line.startsWith("data:")) return@forEach
                    val data = line.removePrefix("data:").trim()
                    if (data.isBlank() || data == "[DONE]") return@forEach
                    runCatching {
                        val root = JSONObject(data)
                        root.optJSONObject("usage")?.let { u ->
                            usagePrompt = u.optInt("prompt_tokens", usagePrompt)
                            usageCompletion = u.optInt("completion_tokens", usageCompletion)
                            hasUsage = true
                        }
                        val choices = root.optJSONArray("choices") ?: return@runCatching
                        if (choices.length() > 0) {
                            val first = choices.getJSONObject(0)
                            val delta = first.optJSONObject("delta")
                                ?: first.optJSONObject("message")
                            delta?.let { d ->
                                content += d.optString("content", "")
                                reasoning += d.optString("reasoning_content", "")
                            }
                            onDelta(content, reasoning)
                        }
                    }.onFailure { AppLog.w("Remote", "SSE 片段解析失败：$data", it) }
                }
            }
        } finally {
            conn.disconnect()
        }

        return if (hasUsage) {
            UsageRecord(cfg.modelName, System.currentTimeMillis(), usagePrompt, usageCompletion)
        } else null
    }

    /** 归一化 baseUrl：去尾斜杠；缺协议时按 HTTPS 兜底；显式明文 HTTP 一律拒绝。 */
    private fun normalizeBase(raw: String): String {
        var b = raw.trim().removeSuffix("/")
        if (b.isBlank()) return b
        if (b.startsWith("http://")) {
            throw RemoteException("仅支持 HTTPS 端点，明文 HTTP 地址不安全")
        }
        if (!b.startsWith("https://")) b = "https://$b"
        return b
    }

    private fun buildUrl(base: String, path: String): URL {
        val b = normalizeBase(base)
        val full = if (b.endsWith(path)) b else b + path
        return runCatching { URL(full) }
            .getOrElse { throw RemoteException("接口地址格式不正确：$base") }
    }

    /** 组装 OpenAI 原生 messages 数组：system + 历史多轮 + 本轮用户。 */
    private fun buildMessages(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
    ): JSONArray {
        val arr = JSONArray()
        arr.put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.forEach { (role, content) ->
            if (content.isNotBlank()) {
                arr.put(JSONObject().put("role", role).put("content", content))
            }
        }
        arr.put(JSONObject().put("role", "user").put("content", userPrompt))
        return arr
    }
}
