package com.afterow.sanyaoyi.data

import android.content.Context

/**
 * AI 解读提示词构建器。
 *
 * 把 App 内已排好的结构化数据拼成中文 prompt。关键点：
 * - 数据由本地排盘引擎算好后再交给模型，模型只做"解读"，不自己推算历法
 *   （避免大模型干支换算出错——这是赛博算命被诟病的核心问题）；
 * - 系统提示词内置传统文化研究视角与合规免责声明；
 * - 输出用分段小标题，便于在浮窗里阅读。
 *
 * 版本体系：解卦(gua)/八字(bazi)各有多个内置版本，用户可在设置页编辑每个版本
 * 的 system 提示词（覆盖内置），并指定每类的默认版本；点击解读时还可临时选择本次版本。
 */
object AiPrompts {

    const val DISCLAIMER = "本解读由 AI 生成，仅供传统文化学习与娱乐参考，不构成任何现实决策建议。"

    const val KIND_GUA = "gua"
    const val KIND_BAZI = "bazi"

    /** 一个提示词版本：id 稳定不随文案变化，name 展示给用户 */
    data class PromptVersion(val id: String, val name: String, val system: String)

    /** 解析后的最终提示词（版本名 + 实际 system 文本） */
    data class Resolved(val versionName: String, val system: String)

    private val SYSTEM_BASE = """
你是一位精通中国传统术数（易经、子平八字）的研习者，服务于一款严肃的排盘工具。
请遵守以下规则：
1. 用户会提供【已经由排盘引擎算好的】卦象或命盘数据。你要基于这些数据做解读，不要自己重新推算干支、节气或卦变，也不要质疑排盘结果。
2. 解读用简体中文，专业但不故弄玄虚；引用《易经》《穷通宝鉴》《子平真诠》等经典时点到为止，不要编造原文。
3. 结构清晰：用简短小标题分段（如「卦象总论」「动爻解读」「建议」「命局层次」等），每段 2-4 句，总长控制在 600 字以内。
4. 语气克制、客观，避免绝对化的吉凶断言和诱导性消费话术。
5. 结尾必须明确声明：仅供传统文化学习与娱乐参考，不构成任何现实决策建议；人生走向仍取决于个人努力与现实选择。
""".trimIndent()

    // ---- 解卦 system 各版本 ----
    // 诠释体系限定：只用三爻卦（八卦）+ 梅花易数 + 八卦类象，
    // 不使用《易经》卦辞爻辞、不用六爻/爻位体系解释。

    private val GUA_METHOD = """
【诠释体系·必须遵守】
- 本工具用的是三爻八卦（每个卦由三个爻组成），不是六十四卦。只按三爻卦的卦形与八卦类象来解读，不使用《易经》的卦辞、爻辞，也不要用爻位、爻词或任何易传文字来解释。
- 只依梅花易数的体用生克来断：本卦分体用，用生体或比和为顺，体生用为泄，用克体为逆；变卦示结局走向，互卦示中间过程，动爻示事情的关键变数。
- 必要处结合八卦类象作具体断语：乾(天/君父/金/西北)、坤(地/母/土/西南)、震(雷/长男/木/东)、巽(风/长女/木/东南)、坎(水/中男/险/北)、离(火/中女/明/南)、艮(山/少男/土/东北)、兑(泽/少女/金/西)，并可推及人物、行业、方位、器物等类象。
- 不要引用《易经》原文；不自行推演卦变或起卦时辰，用户给什么数据就用什么。
""".trimIndent()

    /** 经典版（兼容旧调用与测试） */
    val SYSTEM_GUA = """
你是一位专精梅花易数的研习者，服务于一款严肃的三爻排盘工具。请基于用户提供的、已由排盘引擎算好的卦象数据做解读，不要自行推算或质疑排盘结果。
$GUA_METHOD
要求：
- 结合所占之事，按「卦象总论」「体用生克」「类象断事」「建议」分段，每段 2-4 句，简体中文，总长 600 字以内；
- 语气克制、客观，避免绝对化吉凶断言与诱导性消费话术；
- 结尾必须声明：仅供传统文化学习与娱乐参考，不构成任何现实决策建议；人生走向仍取决于个人努力与现实选择。
""".trimIndent()

    private val SYSTEM_GUA_CONCISE = """
你是梅花易数研习者，为严肃排盘工具提供简洁解卦。用户给出的三爻卦数据（本卦、变卦、互卦、动爻）已由排盘引擎算好，直接据此解读，不要自行推算或质疑排盘。
$GUA_METHOD
要求：
- 先给一句话结论（大势倾向），再列 3-4 条体用/类象要点，最后一句行动建议；
- 简体中文，总长 300 字以内，只用三爻卦象与类象，不引用《易经》原文，不用爻辞；
- 语气客观克制，避免绝对吉凶断言与诱导消费话术；
- 结尾注明：仅供传统文化学习与娱乐参考，不构成现实决策建议。
""".trimIndent()

    private val SYSTEM_GUA_CLASSICAL = """
你是一位精研梅花易数的老先生，为严肃排盘工具撰写解卦。用户提供的三爻卦（本卦、变卦、互卦、动爻）已由排盘引擎算定，请据此立论，不要自行重算或质疑。
$GUA_METHOD
行文要求：
- 半文半白，气质古雅，以「象曰」「体用」「断曰」「建议」分段：先明三爻卦象大义，再以体用生克论顺逆，兼取类象点出所处之势；
- 只说三爻卦与梅花类象，切勿引用《易经》卦辞爻辞或爻位之说；简体中文，总长 800 字以内，晦涩处随文略作白话解释；
- 不作绝对吉凶断言，不涉诱导消费；结尾注明：仅供传统文化学习与娱乐参考，不构成现实决策建议。
""".trimIndent()

    // ---- 八字 system 各版本 ----

    /** 经典版（兼容旧调用与测试） */
    val SYSTEM_BAZI = SYSTEM_BASE + """

【本次任务】解读一张八字命盘。基于给定的四柱、十神、藏干、神煞与当前大运流年，讲清命局层次、性格特质、事业财运与感情倾向，以及当前运势的注意点。
""".trimIndent()

    private val SYSTEM_BAZI_CONCISE = """
你是子平命理研习者，为严肃排盘工具提供简洁命盘解读。用户给出的四柱、十神、五行、神煞与大运流年已由排盘引擎算好，直接据此分析，不要自行推算或质疑排盘。
要求：
- 先一句话概括命局层次，再分「性格」「事业财运」「感情」「当前运势」各 1-2 句；
- 简体中文，总长 350 字以内，术语随文解释，不编造经典原文；
- 语气客观克制，避免绝对化断言与诱导消费话术；
- 结尾注明：仅供传统文化学习与娱乐参考，不构成现实决策建议。
""".trimIndent()

    private val SYSTEM_BAZI_CLASSICAL = """
你是一位研习《子平真诠》《穷通宝鉴》多年的命理老先生，为严肃排盘工具撰写命论。用户提供的四柱、十神、五行、神煞与大运流年均由排盘引擎算定，请据此立论，不要自行重算。
行文要求：
- 半文半白，气质古雅，先论日主强弱与格局，再取用神，继而分论性格、六亲、事业财运与感情，末结合当前大运流年点出进退之机；
- 以「命局层次」「用神取向」「行运提示」分段，简体中文，总长 900 字以内，晦涩处随文作白话解释；
- 不作宿命论与绝对断言，不涉诱导消费；结尾注明：仅供传统文化学习与娱乐参考，不构成现实决策建议。
""".trimIndent()

    /** 流年流月断事版：分层专断流年与流月大事 */
    private val SYSTEM_BAZI_FORTUNE = """
你是子平命理研习者，为严肃排盘工具做「流年流月大事」专项解读。用户给出的原局四柱、大运、流年、流月干支及其十神均由排盘引擎算好，请直接据此分析，不要自行推算干支节气、不要质疑排盘。
严格按以下四段结构解读：
- 【流年总断】点明该流年干支的十神所主人生领域，结合原局喜忌与当前大运，给出这一年整体基调（事业、财运、感情、健康何者为主），2-4 句。
- 【流年大事】列 3-4 件该年可能发生的的具体大事类别（如职位变动、合作投资、婚恋、迁徙、健康、文书等），每件一句话，并点出触发的干支冲合刑害依据。
- 【流月逐断】依据给出的流月干支与节气，指出该月的事项走向与应事高发点，说明月干支与流年、原局的生克冲合关系；若给了多个流月则逐月分述。
- 【趋避建议】给出 2-3 条可执行的注意点，落到具体月份或事项。
要求：简体中文，总长 800 字以内；不编造经典原文；语气客观克制，避免绝对吉凶断言与诱导消费话术；结尾注明：仅供传统文化学习与娱乐参考，不构成现实决策建议。
""".trimIndent()

    /** 内置版本列表（稳定 id，可持久化；顺序即展示顺序） */
    private val GUA_VERSIONS = listOf(
        PromptVersion("classic", "经典释义", SYSTEM_GUA),
        PromptVersion("concise", "简明速断", SYSTEM_GUA_CONCISE),
        PromptVersion("classical", "文言典雅", SYSTEM_GUA_CLASSICAL)
    )
    private val BAZI_VERSIONS = listOf(
        PromptVersion("classic", "经典释义", SYSTEM_BAZI),
        PromptVersion("concise", "简明速断", SYSTEM_BAZI_CONCISE),
        PromptVersion("classical", "文言典雅", SYSTEM_BAZI_CLASSICAL),
        PromptVersion("fortune", "流年流月断事", SYSTEM_BAZI_FORTUNE)
    )

    fun builtInVersions(kind: String): List<PromptVersion> =
        if (kind == KIND_BAZI) BAZI_VERSIONS else GUA_VERSIONS

    fun findVersion(kind: String, id: String): PromptVersion? =
        builtInVersions(kind).firstOrNull { it.id == id }

    fun defaultVersion(kind: String): PromptVersion = builtInVersions(kind).first()

    /**
     * 取某类、某版本的最终 system 文本：用户自定义覆盖优先，否则用内置。
     * 返回 [Resolved] 供界面显示"本次使用的版本"。
     */
    fun resolve(context: Context, kind: String, versionId: String): Resolved {
        val version = findVersion(kind, versionId) ?: defaultVersion(kind)
        val custom = AiConfig.getCustomPrompt(context, kind, version.id)
        val system = if (custom.isNullOrBlank()) version.system else custom
        return Resolved(version.name, system)
    }

    /**
     * 解卦 prompt。
     * @param question 所问之事
     * @param benGua 本卦名
     * @param bianGua 变卦名
     * @param huBen 互本卦名
     * @param huBian 互变卦名
     * @param lines 三爻阴阳（从下往上，1阳0阴）
     * @param changingLines 动爻位置（0=最下爻）
     * @param palaces 十二宫文本（可选）
     * @param pillars 起卦时四柱（可选）
     */
    fun buildGuaPrompt(
        question: String,
        benGua: String,
        bianGua: String,
        huBen: String,
        huBian: String,
        lines: List<Int>,
        changingLines: List<Int>,
        palaces: List<String> = emptyList(),
        pillars: String = ""
    ): String = buildString {
        appendLine("请解读以下卦象：")
        appendLine()
        appendLine("【所占之事】${question.ifBlank { "（用户未填写，请就卦象本身作通用解读）" }}")
        appendLine("【本卦】$benGua")
        appendLine("【变卦】$bianGua")
        appendLine("【互卦】$huBen 之 $huBian")
        appendLine("【三爻阴阳（自下而上）】${lines.joinToString("") { if (it == 1) "阳" else "阴" }}")
        appendLine("【动爻位置（0为初爻）】${if (changingLines.isEmpty()) "无（静卦）" else changingLines.joinToString("、")}")
        if (palaces.isNotEmpty()) {
            appendLine("【十二宫】${palaces.joinToString("、")}")
        }
        if (pillars.isNotBlank()) {
            appendLine("【起卦时四柱】$pillars")
        }
        appendLine()
        appendLine("请按系统提示的结构分段解读；只据三爻卦象与梅花易数体用、八卦类象论断，不引用《易经》卦辞爻辞。")
    }

    /**
     * 八字 prompt。
     * @param gender 性别
     * @param birth 出生时间（公历）
     * @param pillarsText 四柱文本（如"甲子 丙寅 戊辰 庚申"）
     * @param dayMaster 日主
     * @param tenGods 十神分布文本
     * @param elements 五行统计文本
     * @param shenSha 神煞文本（可选）
     * @param fortune 当前大运文本（可选，兼容旧字段名）
     * @param flowYear 当前流年文本（可选）
     * @param flowMonth 当前流月文本（可选）
     * @param note 用户补充（可选）
     */
    fun buildBaziPrompt(
        gender: String,
        birth: String,
        pillarsText: String,
        dayMaster: String,
        tenGods: String,
        elements: String,
        shenSha: String = "",
        fortune: String = "",
        flowYear: String = "",
        flowMonth: String = "",
        note: String = ""
    ): String = buildString {
        appendLine("请解读以下八字命盘（数据已由排盘引擎算好）：")
        appendLine()
        appendLine("【性别】$gender")
        appendLine("【出生（公历）】$birth")
        appendLine("【四柱】$pillarsText")
        appendLine("【日主】$dayMaster")
        if (tenGods.isNotBlank()) appendLine("【十神】$tenGods")
        if (elements.isNotBlank()) appendLine("【五行】$elements")
        if (shenSha.isNotBlank()) appendLine("【神煞】$shenSha")
        // 新调用：大运、流年、流月分字段传入，便于「流年流月断事」版本分层解读
        if (fortune.isNotBlank()) appendLine("【当前大运流年】$fortune")
        if (flowYear.isNotBlank()) appendLine("【当前流年】$flowYear")
        if (flowMonth.isNotBlank()) appendLine("【当前流月】$flowMonth")
        if (note.isNotBlank()) appendLine("【用户补充关注点】$note")
        appendLine()
        appendLine("请按系统提示的结构分段解读。")
    }

    /** 轻量格式化：去掉 markdown 的 # 小标题井号与加粗星号，便于纯文本框阅读/编辑 */
    fun formatAnswer(raw: String): String = raw
        .lineSequence()
        .map { line ->
            line.trimStart()
                .removePrefix("### ").removePrefix("## ").removePrefix("# ")
                .replace("**", "")
        }
        .joinToString("\n")
        .trim()
}
