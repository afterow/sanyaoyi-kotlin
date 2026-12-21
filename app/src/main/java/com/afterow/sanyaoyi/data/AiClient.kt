package com.afterow.sanyaoyi.data

import android.content.Context
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import androidx.core.content.edit

/**
 * AI 解读配置持久化。
 *
 * 设计原则（合规/隐私优先）：
 * - 用户自带 Key（DeepSeek 或任意 OpenAI 兼容端点），应用不内置任何收费 API；
 * - 排盘数据直连用户填写的端点，**不经过我方任何服务器**；
 * - Key 以明文存入应用私有 SharedPreferences（MODE_PRIVATE，其他应用不可读）。
 *   这是个人工具的常见做法，若需更高安全等级可再接 Keystore。
 */
object AiConfig {
    private const val PREFS = "ai"
    private const val KEY_API_KEY = "apiKey"
    private const val KEY_BASE_URL = "baseUrl"
    private const val KEY_MODEL = "model"

    const val DEFAULT_BASE_URL = "https://api.deepseek.com"
    const val DEFAULT_MODEL = "deepseek-chat"

    data class Config(
        val apiKey: String,
        val baseUrl: String,
        val model: String
    ) {
        val isValid: Boolean get() = apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
        val maskedKey: String get() = if (apiKey.length <= 8) "••••" else
            apiKey.take(4) + "••••" + apiKey.takeLast(4)
        /** 规范化端点：去尾斜杠，兼容用户填了 /v1 的情况 */
        val normalizedBaseUrl: String get() = baseUrl.trim().trimEnd('/')
    }

    fun get(context: Context): Config {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Config(
            apiKey = p.getString(KEY_API_KEY, "") ?: "",
            baseUrl = p.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL,
            model = p.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        )
    }

    fun save(context: Context, apiKey: String, baseUrl: String, model: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_API_KEY, apiKey.trim())
            putString(KEY_BASE_URL, baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL })
            putString(KEY_MODEL, model.trim().ifBlank { DEFAULT_MODEL })
        }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            remove(KEY_API_KEY)
        }
    }

    // ---- 提示词版本管理 ----
    // 每类（gua/bazi）记住一个默认版本 id；每个版本的 system 文本可被用户覆盖。
    // 覆盖值 key 形如 prompt_gua_classic；未覆盖时返回 null，由 AiPrompts 回退到内置。

    private fun versionKey(kind: String) = "version_$kind"
    private fun promptKey(kind: String, versionId: String) = "prompt_${kind}_${versionId}"

    /** 读取某类的默认版本 id；未设置时由调用方回退到内置第一个版本 */
    fun getVersionId(context: Context, kind: String): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(versionKey(kind), null)

    fun saveVersionId(context: Context, kind: String, versionId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(versionKey(kind), versionId)
        }
    }

    /** 用户对某版本 system 的自定义内容；null/空表示未覆盖，用内置 */
    fun getCustomPrompt(context: Context, kind: String, versionId: String): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(promptKey(kind, versionId), null)

    fun saveCustomPrompt(context: Context, kind: String, versionId: String, text: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(promptKey(kind, versionId), text)
        }
    }

    fun clearCustomPrompt(context: Context, kind: String, versionId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            remove(promptKey(kind, versionId))
        }
    }
}

/** AI 解读异常：带用户可见的中文提示 */
class AiException(message: String) : Exception(message)

/**
 * 极简 Chat Completions 客户端，兼容 DeepSeek / OpenAI / 通义 / Moonshot 等 OpenAI 格式端点。
 * 仅依赖 org.json 与 HttpURLConnection，不引入第三方网络库。所有方法在后台线程调用。
 */
object AiClient {

    /** 可注入的传输层，便于单元测试；生产为 null 走真实 HttpURLConnection。
     *  签名：(url, headers, requestBody) -> 响应体字符串；出错应抛 [AiException]。 */
    var transport: ((String, Map<String, String>, String) -> String)? = null

    /** 测试用：记录最后一次请求体，断言 prompt 是否包含排盘数据 */
    var lastRequestBody: String? = null
        private set

    /** 可注入的流式传输层，便于单元测试 SSE 分块解析。
     *  签名：(url, headers, body, onChunk) -> Unit；onChunk 每收到一段文本回调一次。 */
    var streamTransport: ((String, Map<String, String>, String, (String) -> Unit) -> Unit)? = null

    private fun endpoint(config: AiConfig.Config): String {
        val base = config.normalizedBaseUrl
        // 用户若已填到 /v1，直接拼 /chat/completions；否则补 /v1
        val root = if (base.endsWith("/v1")) base else "$base/v1"
        return "$root/chat/completions"
    }

    /**
     * 发起一次对话补全，返回助手文本。
     * @param system 系统提示词（角色设定 + 免责声明）
     * @param user 用户提示词（结构化排盘数据）
     */
    fun chat(config: AiConfig.Config, system: String, user: String): String {
        require(config.isValid) { "请先在设置中填写 API Key" }
        val body = JSONObject().apply {
            put("model", config.model)
            put("stream", false)
            put("temperature", 0.7)
            put("messages", org.json.JSONArray().apply {
                put(JSONObject().apply { put("role", "system"); put("content", system) })
                put(JSONObject().apply { put("role", "user"); put("content", user) })
            })
        }.toString()
        lastRequestBody = body

        val headers = mapOf(
            "Authorization" to "Bearer ${config.apiKey}",
            "Content-Type" to "application/json; charset=utf-8",
            "Accept" to "application/json"
        )
        val url = endpoint(config)
        val response = transport?.invoke(url, headers, body) ?: realTransport(url, headers, body)
        return parseAnswer(response)
    }

    /**
     * 流式对话补全：以 SSE 逐块返回助手文本，每块经 onChunk 回调（在主线程刷新需调用方自行切换）。
     * @return 拼接后的完整文本
     */
    fun chatStream(
        config: AiConfig.Config,
        system: String,
        user: String,
        onChunk: (String) -> Unit
    ): String {
        require(config.isValid) { "请先在设置中填写 API Key" }
        val body = JSONObject().apply {
            put("model", config.model)
            put("stream", true)
            put("temperature", 0.7)
            put("messages", org.json.JSONArray().apply {
                put(JSONObject().apply { put("role", "system"); put("content", system) })
                put(JSONObject().apply { put("role", "user"); put("content", user) })
            })
        }.toString()
        lastRequestBody = body

        val headers = mapOf(
            "Authorization" to "Bearer ${config.apiKey}",
            "Content-Type" to "application/json; charset=utf-8",
            "Accept" to "text/event-stream"
        )
        val url = endpoint(config)
        val full = StringBuilder()
        val emit: (String) -> Unit = { chunk ->
            if (chunk.isNotEmpty()) {
                full.append(chunk)
                onChunk(chunk)
            }
        }
        when {
            streamTransport != null -> streamTransport?.invoke(url, headers, body, emit)
            transport != null -> {
                // 兼容旧的非流式注入（测试/连接测试）：解析完整响应后一次性回调
                val response = transport?.invoke(url, headers, body).orEmpty()
                emit(parseAnswer(response))
            }
            else -> realStreamTransport(url, headers, body, emit)
        }
        if (full.isBlank()) throw AiException("AI 返回内容为空，请重试")
        return full.toString()
    }

    /**
     * 解析一条 SSE data 负载，提取 choices[0].delta.content。
     * 兼容 [DONE]、错误对象和 delta 为空（如首帧 role）的情况。
     * @return 文本片段；无内容时返回 null
     */
    fun parseStreamChunk(payload: String): String? {
        val line = payload.trim()
        if (line.isEmpty() || line == "[DONE]") return null
        val root = runCatching { JSONObject(line) }.getOrNull() ?: return null
        root.optJSONObject("error")?.let { err ->
            throw AiException("AI 服务返回错误：${err.optString("message", "").ifBlank { "未知错误" }}")
        }
        val choices = root.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return null
        // org.json 的 optString 对 JSON null 会返回字符串 "null"（bug-compatible 行为），
        // 首帧 role 和末帧 finish 常带 content:null，必须先用 opt() 判断，否则会输出一堆 "null"。
        val value = delta.opt("content") ?: return null
        if (value === JSONObject.NULL) return null
        return value.toString().ifEmpty { null }
    }

    private fun realStreamTransport(
        url: String,
        headers: Map<String, String>,
        body: String,
        onChunk: (String) -> Unit
    ) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 90_000
            conn.doOutput = true
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errText = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                throw AiException(codeMessage(code, errText))
            }
            conn.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val l = line ?: continue
                        if (!l.startsWith("data:")) continue
                        val chunk = parseStreamChunk(l.removePrefix("data:").trim())
                        if (chunk != null) onChunk(chunk)
                    }
                }
            }
        } catch (e: AiException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw AiException("连接超时，请检查网络后重试")
        } catch (e: java.net.UnknownHostException) {
            throw AiException("无法连接网络，请检查网络或端点地址")
        } catch (e: Exception) {
            throw AiException("网络异常：${e.message ?: "请稍后重试"}")
        } finally {
            conn.disconnect()
        }
    }

    /** 从响应 JSON 提取 choices[0].message.content */
    fun parseAnswer(response: String): String {
        val root = runCatching { JSONObject(response) }
            .getOrElse { throw AiException("AI 返回格式异常，请稍后重试") }
        // 优先标准 OpenAI 结构；部分兼容端点错误时返回 {error:{message}}
        root.optJSONObject("error")?.let { err ->
            val msg = err.optString("message", "")
            throw AiException("AI 服务返回错误：${msg.ifBlank { "未知错误" }}")
        }
        val choices = root.optJSONArray("choices")
        if (choices == null || choices.length() == 0) {
            throw AiException("AI 未返回解读内容，请重试")
        }
        val message = choices.optJSONObject(0)?.optJSONObject("message")
        // 同样的 org.json null 陷阱：用 opt() 而非 optString()，避免把 JSON null 当成 "null" 正文返回。
        val value = message?.opt("content")
        if (value == null || value === JSONObject.NULL) throw AiException("AI 返回内容为空，请重试")
        val content = value.toString()
        if (content.isBlank()) throw AiException("AI 返回内容为空，请重试")
        return content
    }

    private fun realTransport(url: String, headers: Map<String, String>, body: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 90_000 // AI 生成较慢，给足时间
            conn.doOutput = true
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { s ->
                BufferedReader(InputStreamReader(s, StandardCharsets.UTF_8)).use { r ->
                    val sb = StringBuilder(); var line: String?
                    while (r.readLine().also { line = it } != null) sb.append(line).append('\n')
                    sb.toString()
                }
            } ?: ""
            if (code !in 200..299) throw AiException(codeMessage(code, text))
            return text
        } catch (e: AiException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw AiException("连接超时，请检查网络后重试")
        } catch (e: java.net.UnknownHostException) {
            throw AiException("无法连接网络，请检查网络或端点地址")
        } catch (e: Exception) {
            throw AiException("网络异常：${e.message ?: "请稍后重试"}")
        } finally {
            conn.disconnect()
        }
    }

    private fun codeMessage(code: Int, body: String): String = when (code) {
        401 -> "API Key 无效或已过期，请检查密钥"
        402 -> "账户余额不足，请到服务商处充值"
        403 -> "没有访问权限，请检查 Key 的权限设置"
        404 -> "接口地址不存在，请检查端点地址（Base URL）"
        429 -> "请求过于频繁，请稍后再试"
        500, 502, 503 -> "AI 服务暂时不可用（$code），请稍后重试"
        else -> "请求失败（$code）：${body.take(120)}"
    }

    /** models 端点（与 chat 共用 /v1 前缀推导逻辑） */
    private fun modelsEndpoint(config: AiConfig.Config): String {
        val base = config.normalizedBaseUrl
        val root = if (base.endsWith("/v1")) base else "$base/v1"
        return "$root/models"
    }

    /**
     * 从服务端拉取可用模型列表（GET /v1/models，OpenAI 兼容）。
     * 返回模型 id 列表，按服务端顺序；解析失败抛 [AiException]。
     */
    fun fetchModels(config: AiConfig.Config): List<String> {
        require(config.apiKey.isNotBlank() && config.baseUrl.isNotBlank()) {
            "请先填写 API Key 与接口地址"
        }
        val headers = mapOf(
            "Authorization" to "Bearer ${config.apiKey}",
            "Accept" to "application/json"
        )
        val url = modelsEndpoint(config)
        val response = transport?.invoke(url, headers, "") ?: realGet(url, headers)
        return parseModels(response)
    }

    /** 从 /v1/models 响应提取 data[].id */
    fun parseModels(response: String): List<String> {
        val root = runCatching { JSONObject(response) }
            .getOrElse { throw AiException("模型列表返回格式异常") }
        root.optJSONObject("error")?.let { err ->
            val msg = err.optString("message", "")
            throw AiException("拉取模型失败：${msg.ifBlank { "未知错误" }}")
        }
        val data = root.optJSONArray("data") ?: return emptyList()
        val ids = mutableListOf<String>()
        for (i in 0 until data.length()) {
            data.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let { ids.add(it) }
        }
        return ids
    }

    private fun realGet(url: String, headers: Map<String, String>): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { s ->
                BufferedReader(InputStreamReader(s, StandardCharsets.UTF_8)).use { r ->
                    val sb = StringBuilder(); var line: String?
                    while (r.readLine().also { line = it } != null) sb.append(line).append('\n')
                    sb.toString()
                }
            } ?: ""
            if (code !in 200..299) throw AiException(codeMessage(code, text))
            return text
        } catch (e: AiException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw AiException("连接超时，请检查网络后重试")
        } catch (e: java.net.UnknownHostException) {
            throw AiException("无法连接网络，请检查网络或端点地址")
        } catch (e: Exception) {
            throw AiException("网络异常：${e.message ?: "请稍后重试"}")
        } finally {
            conn.disconnect()
        }
    }

    /** 测试连接：发一条极短请求，验证 Key/端点/模型是否可用 */
    fun testConnection(config: AiConfig.Config) {
        chat(config, "你是测试助手。", "请只回复\"OK\"两个字。")
    }
}
