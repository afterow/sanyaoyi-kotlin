package com.afterow.sanyaoyi.data

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * AI 端点的 HTTP 细节：URL 推导、真实连接、错误码翻译。
 *
 * 从 [AiClient] 里剥出来的原因：传输层只关心「怎么把 JSON 发出去、怎么收回来」，
 * 与提示词、响应解析、可注入测试钩子无关；分开后两边都能独立读与测。
 */
internal object AiHttp {

    internal fun endpoint(config: AiConfig.Config): String {
        val base = config.normalizedBaseUrl
        // 用户若已填到 /v1，直接拼 /chat/completions；否则补 /v1
        val root = if (base.endsWith("/v1")) base else "$base/v1"
        return "$root/chat/completions"
    }

    /** models 端点（与 chat 共用 /v1 前缀推导逻辑） */
    internal fun modelsEndpoint(config: AiConfig.Config): String {
        val base = config.normalizedBaseUrl
        val root = if (base.endsWith("/v1")) base else "$base/v1"
        return "$root/models"
    }

    internal fun realStreamTransport(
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
                        val chunk = AiClient.parseStreamChunk(l.removePrefix("data:").trim())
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

    internal fun realTransport(url: String, headers: Map<String, String>, body: String): String {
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

    internal fun realGet(url: String, headers: Map<String, String>): String {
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

    internal fun codeMessage(code: Int, body: String): String = when (code) {
        401 -> "API Key 无效或已过期，请检查密钥"
        402 -> "账户余额不足，请到服务商处充值"
        403 -> "没有访问权限，请检查 Key 的权限设置"
        404 -> "接口地址不存在，请检查端点地址（Base URL）"
        429 -> "请求过于频繁，请稍后再试"
        500, 502, 503 -> "AI 服务暂时不可用（$code），请稍后重试"
        else -> "请求失败（$code）：${body.take(120)}"
    }

}
