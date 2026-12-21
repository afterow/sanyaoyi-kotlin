package com.afterow.sanyaoyi.data

import org.json.JSONObject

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
        val url = AiHttp.endpoint(config)
        val response = transport?.invoke(url, headers, body) ?: AiHttp.realTransport(url, headers, body)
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
        val url = AiHttp.endpoint(config)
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
            else -> AiHttp.realStreamTransport(url, headers, body, emit)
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
        val url = AiHttp.modelsEndpoint(config)
        val response = transport?.invoke(url, headers, "") ?: AiHttp.realGet(url, headers)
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

    /** 测试连接：发一条极短请求，验证 Key/端点/模型是否可用 */
    fun testConnection(config: AiConfig.Config) {
        chat(config, "你是测试助手。", "请只回复\"OK\"两个字。")
    }
}
