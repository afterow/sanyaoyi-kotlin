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
        assertTrue("用户提示强调只用梅花易数", prompt.contains("梅花易数"))
        assertTrue("用户提示强调不引爻辞", prompt.contains("不引用《易经》卦辞爻辞"))
    }

    @Test
    fun `解卦三套内置提示词只用三爻梅花易数且禁用易经爻辞`() {
        for (v in AiPrompts.builtInVersions(AiPrompts.KIND_GUA)) {
            assertTrue("${v.name} 含梅花易数", v.system.contains("梅花易数"))
            assertTrue("${v.name} 含体用生克", v.system.contains("体用"))
            assertTrue("${v.name} 含八卦类象", v.system.contains("类象"))
            assertTrue("${v.name} 明确三爻八卦", v.system.contains("三爻"))
            assertTrue("${v.name} 含禁用爻辞约束", v.system.contains("爻辞"))
            assertFalse("${v.name} 不得鼓励引用易经爻辞", v.system.contains("可恰当地引用"))
        }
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
    fun `八字新增流年流月断事版本且分层结构完整`() {
        val versions = AiPrompts.builtInVersions(AiPrompts.KIND_BAZI)
        assertEquals("八字应有 4 套版本", 4, versions.size)
        val fortune = versions.firstOrNull { it.id == "fortune" }
        assertTrue("应存在流年流月断事版本", fortune != null)
        assertTrue("版本名正确", fortune!!.name.contains("流年流月"))
        assertTrue("含流年总断段", fortune.system.contains("流年总断"))
        assertTrue("含流年大事段", fortune.system.contains("流年大事"))
        assertTrue("含流月逐断段", fortune.system.contains("流月逐断"))
        assertTrue("含趋避建议段", fortune.system.contains("趋避建议"))
    }

    @Test
    fun `八字 prompt 分别输出大运流年流月字段`() {
        val prompt = AiPrompts.buildBaziPrompt(
            gender = "男", birth = "1990年1月1日 08:00",
            pillarsText = "庚午 戊子 丙申 壬辰", dayMaster = "丙火",
            tenGods = "偏印", elements = "火 1",
            fortune = "丁亥", flowYear = "2025年 乙巳", flowMonth = "芒种 壬午（七杀/正官）"
        )
        assertTrue("大运独立成段", prompt.contains("【当前大运流年】丁亥"))
        assertTrue("流年独立成段", prompt.contains("【当前流年】2025年 乙巳"))
        assertTrue("流月独立成段", prompt.contains("【当前流月】芒种 壬午（七杀/正官）"))
    }

    @Test
    fun `复制提示词包含系统提示与排盘数据卦象`() {
        val context = ctx()
        val guaData = "【所占之事】今年能否跳槽\n【本卦】天水讼\n【变卦】水天需\n【动爻位置】2"
        val text = AiVersionPicker.buildFullPrompt(
            context, AiPrompts.KIND_GUA, "classic", guaData
        )
        assertTrue("含系统提示标题", text.contains("# 系统提示词"))
        assertTrue("含系统提示正文", text.contains("梅花易数"))
        assertTrue("含排盘数据分节", text.contains("# 排盘数据"))
        assertTrue("含所占之事", text.contains("今年能否跳槽"))
        assertTrue("含本卦", text.contains("天水讼"))
        assertTrue("含动爻", text.contains("动爻位置"))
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

    @Test
    fun `解析 models 响应提取模型 id 列表`() {
        val json = """{"object":"list","data":[{"id":"deepseek-chat"},{"id":"deepseek-reasoner"}]}"""
        assertEquals(listOf("deepseek-chat", "deepseek-reasoner"), AiClient.parseModels(json))
    }

    @Test(expected = AiException::class)
    fun `解析 models 错误响应应抛异常`() {
        AiClient.parseModels("""{"error":{"message":"Invalid API key"}}""")
    }

    @Test
    fun `解析 SSE 分块提取 delta content 并跳过空帧与 DONE`() {
        assertEquals("你好", AiClient.parseStreamChunk("""{"choices":[{"delta":{"content":"你好"}}]}"""))
        assertEquals(null, AiClient.parseStreamChunk("""{"choices":[{"delta":{"role":"assistant"}}]}"""))
        assertEquals(null, AiClient.parseStreamChunk("[DONE]"))
        assertEquals(null, AiClient.parseStreamChunk(""))
    }

    @Test
    fun `SSE 帧中 content 为 JSON null 时不得输出字符串 null`() {
        // 回归：org.json 的 optString 会把 JSON null 变成字符串 "null"，导致满屏 null
        assertEquals(null, AiClient.parseStreamChunk("""{"choices":[{"delta":{"content":null}}]}"""))
        assertEquals(null, AiClient.parseStreamChunk("""{"choices":[{"delta":{"role":"assistant","content":null}}]}"""))
        // 末帧 finish_reason 常无 content，也不能误判
        assertEquals(null, AiClient.parseStreamChunk("""{"choices":[{"delta":{},"finish_reason":"stop"}]}"""))
    }

    @Test(expected = AiException::class)
    fun `非流式响应 content 为 JSON null 应视为空内容`() {
        AiClient.parseAnswer("""{"choices":[{"message":{"content":null}}]}""")
    }

    @Test(expected = AiException::class)
    fun `解析 SSE 错误对象应抛异常`() {
        AiClient.parseStreamChunk("""{"error":{"message":"rate limited"}}""")
    }

    @Test
    fun `chatStream 走注入流式 transport 逐块回调并拼接完整文本`() {
        val chunks = mutableListOf<String>()
        AiClient.streamTransport = { _, _, body, onChunk ->
            assertTrue("流式请求体 stream=true", body.contains("\"stream\":true"))
            onChunk("卦象")
            onChunk("总论")
            onChunk("\n大势平稳")
        }
        try {
            val cfg = AiConfig.Config("sk-test", "https://api.deepseek.com", "deepseek-chat")
            val full = AiClient.chatStream(cfg, "系统", "用户") { chunks.add(it) }
            assertEquals(listOf("卦象", "总论", "\n大势平稳"), chunks)
            assertEquals("卦象总论\n大势平稳", full)
        } finally {
            AiClient.streamTransport = null
        }
    }

    @Test
    fun `提示词版本持久化与自定义覆盖`() {
        val context = ctx()
        // 内置版本与默认值
        assertEquals(3, AiPrompts.builtInVersions(AiPrompts.KIND_GUA).size)
        assertEquals(4, AiPrompts.builtInVersions(AiPrompts.KIND_BAZI).size)
        assertEquals("经典释义", AiPrompts.defaultVersion(AiPrompts.KIND_GUA).name)

        // 未设置默认版本时回退到内置第一个
        val defaultSystem = AiPrompts.resolve(context, AiPrompts.KIND_GUA, "classic")
        assertTrue("未覆盖时用内置含免责", defaultSystem.system.contains("仅供传统文化学习"))

        // 保存自定义 + 设为默认
        AiConfig.saveCustomPrompt(context, AiPrompts.KIND_GUA, "classic", "自定义解卦提示词")
        AiConfig.saveVersionId(context, AiPrompts.KIND_GUA, "classic")
        assertEquals("classic", AiConfig.getVersionId(context, AiPrompts.KIND_GUA))
        assertEquals("自定义解卦提示词", AiPrompts.resolve(context, AiPrompts.KIND_GUA, "classic").system)

        // 恢复内置
        AiConfig.clearCustomPrompt(context, AiPrompts.KIND_GUA, "classic")
        assertTrue(
            "恢复后回到内置",
            AiPrompts.resolve(context, AiPrompts.KIND_GUA, "classic").system.contains("仅供传统文化学习")
        )
        // 清理默认版本设置，避免污染截图测试
        context.applicationContext.getSharedPreferences("ai", android.content.Context.MODE_PRIVATE).edit()
            .remove("version_gua").apply()
    }

    @Test
    fun `fetchModels 走注入 transport 访问 v1-models 端点并携带 Bearer`() {
        val capturedUrl = mutableListOf<String>()
        val capturedHeaders = mutableListOf<Map<String, String>>()
        AiClient.transport = { url, headers, body ->
            capturedUrl.add(url)
            capturedHeaders.add(headers)
            assertEquals("", body) // GET 无 body
            """{"data":[{"id":"gpt-4o-mini"}]}"""
        }
        try {
            val cfg = AiConfig.Config("sk-test", "https://api.openai.com", "")
            assertEquals(listOf("gpt-4o-mini"), AiClient.fetchModels(cfg))
            assertEquals("https://api.openai.com/v1/models", capturedUrl[0])
            assertEquals("Bearer sk-test", capturedHeaders[0]["Authorization"])
        } finally {
            AiClient.transport = null
        }
    }
}
