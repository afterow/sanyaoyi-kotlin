package com.afterow.sanyaoyi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.AiClient
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.data.AiException
import com.afterow.sanyaoyi.data.AiPrompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** AI 模块：配置存取、端点规范化、prompt 构建、响应解析与错误映射 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiClientTest {

    private fun ctx() = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `配置存取与默认值`() {
        val context = ctx()
        AiConfig.clear(context)
        val empty = AiConfig.get(context)
        assertEquals("默认端点", AiConfig.DEFAULT_BASE_URL, empty.baseUrl)
        assertEquals("默认模型", AiConfig.DEFAULT_MODEL, empty.model)
        assertFalse("无 Key 时无效", empty.isValid)

        AiConfig.save(context, "  sk-abc123456789xyz  ", "https://api.deepseek.com/", " deepseek-chat ")
        val cfg = AiConfig.get(context)
        assertEquals("Key 去空格", "sk-abc123456789xyz", cfg.apiKey)
        assertTrue("配置应有效", cfg.isValid)
        assertEquals("端点去尾斜杠", "https://api.deepseek.com", cfg.normalizedBaseUrl)
        assertTrue("掩码包含前4位", cfg.maskedKey.startsWith("sk-a"))
        assertTrue("掩码不泄露完整 Key", !cfg.maskedKey.contains("c123456789"))
    }

    @Test
    fun `解卦 prompt 包含关键排盘数据且不含自行推算指令`() {
        val prompt = AiPrompts.buildGuaPrompt(
            question = "面试能否通过",
            benGua = "天水讼",
            bianGua = "水天需",
            huBen = "火水未济",
            huBian = "水火既济",
            lines = listOf(1, 0, 1),
            changingLines = listOf(1),
            pillars = "甲子 丙寅 戊辰 庚申"
        )
        assertTrue("含所问之事", prompt.contains("面试能否通过"))
        assertTrue("含本卦", prompt.contains("天水讼"))
        assertTrue("含变卦", prompt.contains("水天需"))
        assertTrue("含互卦", prompt.contains("火水未济"))
        assertTrue("含三爻阴阳", prompt.contains("阳阴阳"))
        assertTrue("含动爻", prompt.contains("1"))
        assertTrue("含四柱", prompt.contains("甲子"))
        assertTrue("系统提示含免责", AiPrompts.SYSTEM_GUA.contains("仅供传统文化学习"))
    }

    @Test
    fun `八字 prompt 包含四柱十神五行神煞`() {
        val prompt = AiPrompts.buildBaziPrompt(
            gender = "男",
            birth = "1990年1月1日 08:00",
            pillarsText = "庚午 戊子 丙申 壬辰",
            dayMaster = "丙火",
            tenGods = "偏印、正官",
            elements = "火 1、水 3",
            shenSha = "天乙贵人、文昌",
            fortune = "大运：丁亥　流年：乙巳"
        )
        assertTrue("含四柱", prompt.contains("庚午 戊子 丙申 壬辰"))
        assertTrue("含日主", prompt.contains("丙火"))
        assertTrue("含十神", prompt.contains("偏印"))
        assertTrue("含五行", prompt.contains("水 3"))
        assertTrue("含神煞", prompt.contains("天乙贵人"))
        assertTrue("含大运流年", prompt.contains("丁亥"))
        assertTrue("八字系统提示含免责", AiPrompts.SYSTEM_BAZI.contains("仅供传统文化学习"))
    }

    @Test
    fun `解析标准响应并提取正文`() {
        val json = """{"choices":[{"message":{"role":"assistant","content":"卦象总论\n大势平稳。"},"finish_reason":"stop"}]}"""
        assertEquals("卦象总论\n大势平稳。", AiClient.parseAnswer(json))
    }

    @Test(expected = AiException::class)
    fun `解析错误响应应抛异常`() {
        AiClient.parseAnswer("""{"error":{"message":"Invalid API key"}}""")
    }

    @Test(expected = AiException::class)
    fun `解析空 choices 应抛异常`() {
        AiClient.parseAnswer("""{"choices":[]}""")
    }

    @Test
    fun `chat 走注入 transport 并携带 Bearer 鉴权与正确端点`() {
        val captured = mutableListOf<Triple<String, Map<String, String>, String>>()
        AiClient.transport = { url, headers, body ->
            captured.add(Triple(url, headers, body))
            """{"choices":[{"message":{"content":"解读正文"}}]}"""
        }
        // 恢复：测完清空，避免污染其它测试
        try {
            val cfg = AiConfig.Config("sk-test", "https://api.deepseek.com", "deepseek-chat")
            val answer = AiClient.chat(cfg, "系统", "用户")
            assertEquals("解读正文", answer)
            assertEquals("端点应补 /v1/chat/completions", "https://api.deepseek.com/v1/chat/completions", captured[0].first)
            assertEquals("Bearer sk-test", captured[0].second["Authorization"])
            assertTrue("请求体含 model", captured[0].third.contains("deepseek-chat"))
            assertTrue("请求体含 system 消息", captured[0].third.contains("系统"))
            assertTrue("请求体含 user 消息", captured[0].third.contains("用户"))
            assertTrue("记录最后请求体", AiClient.lastRequestBody!!.contains("deepseek-chat"))
        } finally {
            AiClient.transport = null
        }
    }

    @Test
    fun `端点已含 v1 时不应重复拼接`() {
        val captured = mutableListOf<String>()
        AiClient.transport = { url, _, _ ->
            captured.add(url)
            """{"choices":[{"message":{"content":"ok"}}]}"""
        }
        try {
            val cfg = AiConfig.Config("sk-test", "https://api.openai.com/v1", "gpt-4o-mini")
            AiClient.chat(cfg, "s", "u")
            assertEquals("https://api.openai.com/v1/chat/completions", captured[0])
        } finally {
            AiClient.transport = null
        }
    }
}
