package com.afterow.sanyaoyi.data

/**
 * AI 解读提示词构建器。
 *
 * 把 App 内已排好的结构化数据拼成中文 prompt。关键点：
 * - 数据由本地排盘引擎算好后再交给模型，模型只做"解读"，不自己推算历法
 *   （避免大模型干支换算出错——这是赛博算命被诟病的核心问题）；
 * - 系统提示词内置传统文化研究视角与合规免责声明；
 * - 输出用分段小标题，便于在浮窗里阅读。
 */
object AiPrompts {

    const val DISCLAIMER = "本解读由 AI 生成，仅供传统文化学习与娱乐参考，不构成任何现实决策建议。"

    private val SYSTEM_BASE = """
你是一位精通中国传统术数（易经、子平八字）的研习者，服务于一款严肃的排盘工具。
请遵守以下规则：
1. 用户会提供【已经由排盘引擎算好的】卦象或命盘数据。你要基于这些数据做解读，不要自己重新推算干支、节气或卦变，也不要质疑排盘结果。
2. 解读用简体中文，专业但不故弄玄虚；引用《易经》《穷通宝鉴》《子平真诠》等经典时点到为止，不要编造原文。
3. 结构清晰：用简短小标题分段（如「卦象总论」「动爻解读」「建议」「命局层次」等），每段 2-4 句，总长控制在 600 字以内。
4. 语气克制、客观，避免绝对化的吉凶断言和诱导性消费话术。
5. 结尾必须明确声明：仅供传统文化学习与娱乐参考，不构成任何现实决策建议；人生走向仍取决于个人努力与现实选择。
""".trimIndent()

    val SYSTEM_GUA = SYSTEM_BASE + """

【本次任务】解读一个三爻卦（本卦→变卦，含互卦）。结合用户所问之事，讲清卦象大势、动爻含义、对所占之事的启示与行动建议。
""".trimIndent()

    val SYSTEM_BAZI = SYSTEM_BASE + """

【本次任务】解读一张八字命盘。基于给定的四柱、十神、藏干、神煞与当前大运流年，讲清命局层次、性格特质、事业财运与感情 tendencies，以及当前运势的注意点。
""".trimIndent()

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
        appendLine("请按系统提示的结构分段解读。")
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
     * @param fortune 当前大运/流年文本（可选）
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
        if (fortune.isNotBlank()) appendLine("【当前大运流年】$fortune")
        if (note.isNotBlank()) appendLine("【用户补充关注点】$note")
        appendLine()
        appendLine("请按系统提示的结构分段解读。")
    }
}
