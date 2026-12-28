package com.afterow.sanyaoyi.data

import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * 卦例卡片载荷：一卦压进二维码的编解码。
 *
 * 设计约束：
 * - **不放断语、不放大段问题**：二维码容量有限，且分享出去的内容应当是「这一卦」，不是「我的私事」；
 *   问题只带前 [MAX_QUESTION] 字，调用方可选择整体不带（隐藏所问之事）。
 * - 卦名不随载荷传输：导入端用 [com.afterow.sanyaoyi.utils.GuaCalculator] 由三爻与动爻重算，
 *   既省容量，也保证导入端算出来的卦一定与爻一致（不会出现「名字对不上爻」的卡片）。
 * - 载荷中带格式版本，未来加字段时可兼容旧卡片。
 *
 * 文本格式（Deflate 前的明文，字段用 U+001F 分隔，避免与用户输入冲突）：
 * `版本 ␟ 起卦时间 ␟ 三爻 ␟ 动爻 ␟ 起卦方式 ␟ 应验状态 ␟ 应验日期 ␟ 问题`
 */
object GuaCardCodec {

    /** 当前卡片格式版本 */
    const val VERSION = "1"

    /** 二维码文本前缀，用来快速拒绝「不是本 App 的码」 */
    const val PREFIX = "SY1."

    /** 问题在二维码里保留的最大字数（超出截断，不写入省略号，导入后原样可见） */
    const val MAX_QUESTION = 40

    private const val SEP = '\u001F'

    data class GuaCard(
        val dateTime: LocalDateTime,
        val lines: List<Int>,
        val changing: List<Int>,
        val source: String,
        val verification: String,
        val verifyDate: String,
        val question: String
    )

    fun encode(card: GuaCard, includeQuestion: Boolean = true): String {
        // 分隔符不能出现在用户文本里，否则会把问题切成多个字段：此处直接换成空格，不做转义
        val question = if (includeQuestion) {
            card.question.trim().take(MAX_QUESTION).replace(SEP, ' ')
        } else {
            ""
        }
        val plain = listOf(
            VERSION,
            card.dateTime.toString(),
            card.lines.joinToString(","),
            card.changing.joinToString(","),
            card.source,
            card.verification,
            card.verifyDate,
            question
        ).joinToString(SEP.toString())
        return PREFIX + base64(deflate(plain.toByteArray(Charsets.UTF_8)))
    }

    /** 解析二维码文本；不是本格式、版本不认识或内容损坏时返回 null（不抛异常给 UI） */
    fun decode(text: String?): GuaCard? {
        val raw = text?.trim().orEmpty()
        if (!raw.startsWith(PREFIX)) return null
        val plain = runCatching {
            String(inflate(base64Decode(raw.removePrefix(PREFIX))), Charsets.UTF_8)
        }.getOrNull() ?: return null

        val parts = plain.split(SEP)
        if (parts.size < 8) return null
        if (parts[0] != VERSION) return null

        val dateTime = runCatching { LocalDateTime.parse(parts[1]) }.getOrNull() ?: return null
        val lines = parts[2].split(",").mapNotNull { it.trim().toIntOrNull() }
        val changing = parts[3].split(",").mapNotNull { it.trim().toIntOrNull() }
        if (lines.size != 3) return null
        if (changing.any { it !in 0..2 }) return null

        return GuaCard(
            dateTime = dateTime,
            lines = lines,
            changing = changing,
            source = parts[4].ifBlank { RecordSource.RECORD },
            verification = parts[5],
            verifyDate = parts[6],
            question = parts[7]
        )
    }

    // ---- 压缩与编码 ----

    private fun deflate(bytes: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(bytes)
            deflater.finish()
            val out = ByteArrayOutputStream(bytes.size)
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflate(bytes: ByteArray): ByteArray {
        val inflater = Inflater()
        try {
            inflater.setInput(bytes)
            val out = ByteArrayOutputStream(bytes.size * 4)
            val buf = ByteArray(1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n <= 0) {
                    // 数据被截断或不是我们压的流：让上层判定失败，不要死循环
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buf, 0, n)
                }
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /** URL-safe、无填充：二维码里 '-' '_' 比 '+' '/' 更省字符且不易被聊天软件改写 */
    private fun base64(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun base64Decode(text: String): ByteArray =
        Base64.getUrlDecoder().decode(text)
}
