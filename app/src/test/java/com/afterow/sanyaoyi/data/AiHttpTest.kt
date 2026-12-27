package com.afterow.sanyaoyi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * AI 端点 URL 推导与错误码文案。
 *
 * 这两块是用户唯一能直接看到、却最容易配错的部分：
 * Base URL 是否带 /v1 会决定 404，错误码翻译决定用户能否自己改配置。
 * 此前只通过 [AiClient] 间接覆盖，端点推导与 codeMessage 的分支没有独立断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiHttpTest {

    private fun cfg(baseUrl: String) = AiConfig.Config(apiKey = "sk-test", baseUrl = baseUrl, model = "m")

    @Test
    fun `Base URL 不带 v1 时自动补 v1 与 chat completions`() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            AiHttp.endpoint(cfg("https://api.deepseek.com"))
        )
    }

    @Test
    fun `Base URL 已带 v1 时不重复拼接`() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            AiHttp.endpoint(cfg("https://api.deepseek.com/v1"))
        )
    }

    @Test
    fun `Base URL 尾部斜杠与空格先被规范化`() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            AiHttp.endpoint(cfg("  https://api.deepseek.com/  "))
        )
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            AiHttp.endpoint(cfg("https://api.deepseek.com/v1/"))
        )
    }

    @Test
    fun `models 端点与 chat 端点共用同一前缀推导`() {
        assertEquals("https://api.deepseek.com/v1/models", AiHttp.modelsEndpoint(cfg("https://api.deepseek.com")))
        assertEquals("https://api.deepseek.com/v1/models", AiHttp.modelsEndpoint(cfg("https://api.deepseek.com/v1")))
    }

    @Test
    fun `各错误码翻译为可操作的中文提示`() {
        assertTrue("401 应提示 Key 无效", AiHttp.codeMessage(401, "").contains("API Key"))
        assertTrue("402 应提示余额不足", AiHttp.codeMessage(402, "").contains("余额"))
        assertTrue("403 应提示权限", AiHttp.codeMessage(403, "").contains("权限"))
        assertTrue("404 应提示端点地址", AiHttp.codeMessage(404, "").contains("端点地址"))
        assertTrue("429 应提示请求过于频繁", AiHttp.codeMessage(429, "").contains("请求过于频繁"))
        for (code in listOf(500, 502, 503)) {
            val msg = AiHttp.codeMessage(code, "")
            assertTrue("$code 应提示服务不可用", msg.contains("暂时不可用"))
            assertTrue("$code 应回显状态码便于报障", msg.contains(code.toString()))
        }
    }

    @Test
    fun `未知错误码回显状态码并截断响应正文`() {
        val longBody = "x".repeat(200)
        val msg = AiHttp.codeMessage(418, longBody)
        assertEquals("正文应恰好截断到 120 字", "请求失败（418）：" + "x".repeat(120), msg)

        val shortMsg = AiHttp.codeMessage(418, "short")
        assertEquals("短正文应原样带出", "请求失败（418）：short", shortMsg)
    }
}
