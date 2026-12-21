package com.afterow.sanyaoyi

import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.data.AiClient
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.data.AiPrompts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tyme.enums.Gender

/**
 * 断事笔记里的 AI 解读：组装当前命盘的结构化提示词、按版本选择器发请求、
 * 流式回填到可编辑框，并可把结果存成笔记。
 *
 * 从 BaziActivity 拆出，宿主只接两个按钮：解读、存入笔记。
 */
internal class BaziAiReading(private val host: BaziActivity) {

    /** 组装提示词并请求 AI 解读，结果流式写进笔记内嵌的编辑框 */
    fun open() {
        val cfg = com.afterow.sanyaoyi.data.AiConfig.get(host.applicationContext)
        if (!cfg.isValid) {
            host.binding.noteAiPanel.visibility = View.VISIBLE
            host.binding.noteAiStatus.text = "尚未配置 API Key，请到「我的 → AI 解读设置」填写"
            return
        }
        val dayStem = host.baseStem
        // 四柱 + 每柱天干十神 / 地支本气十神（复用分享图的组装逻辑）
        val pillarParts = host.eightChar.let { ec ->
            listOf(ec.year, ec.month, ec.day, ec.hour).map { p ->
                val stemStar = dayStem.getTenStar(p.heavenStem).name
                val branchStar = p.earthBranch.hideHeavenStems.firstOrNull()?.heavenStem
                    ?.let { dayStem.getTenStar(it).name } ?: ""
                "${p.heavenStem.name}${p.earthBranch.name}（$stemStar${if (branchStar.isNotBlank()) "/$branchStar" else ""}）"
            }
        }
        val pillarsText = pillarParts.joinToString("  ")
        val elementText = host.binding.elementText.text?.toString()?.trim().orEmpty()
        val dayMasterText = "${dayStem.name}${dayStem.element.name}"
        val shenShaText = host.shenShaColumns.flatten().distinct().take(12).joinToString("、")
        val decadeText = if (host.decades.indices.contains(host.decadeIndex)) {
            host.decades[host.decadeIndex].sixtyCycle.name
        } else ""
        val flowYearObj = host.years.getOrNull(host.yearIndex)
        val flowYearText = flowYearObj?.let { "${it.year}年 ${it.sixtyCycle.name}" } ?: ""
        // 当前选中的流月：节气 + 干支 + 天干十神/地支藏干十神
        val flowMonthText = flowYearObj?.months?.getOrNull(host.monthIndex)?.let { m ->
            val stemStar = dayStem.getTenStar(m.sixtyCycle.heavenStem).name
            val branchStar = m.sixtyCycle.earthBranch.hideHeavenStems.firstOrNull()?.heavenStem
                ?.let { dayStem.getTenStar(it).name } ?: ""
            "${BaziActivity.TERMS.getOrElse(host.monthIndex) { "" }} ${m.sixtyCycle.name}（$stemStar${if (branchStar.isNotBlank()) "/$branchStar" else ""}）"
        } ?: ""
        val genderText = if (host.gender == com.tyme.enums.Gender.MAN) "男" else "女"
        val birthText = host.birthTime.format(BIRTH_FMT)
        val noteText = host.binding.noteInput.text?.toString()?.trim().orEmpty()

        val prompt = com.afterow.sanyaoyi.data.AiPrompts.buildBaziPrompt(
            gender = genderText,
            birth = birthText,
            pillarsText = pillarsText,
            dayMaster = dayMasterText,
            tenGods = "", // 十神已随每柱标注
            elements = elementText,
            shenSha = shenShaText,
            fortune = decadeText,
            flowYear = flowYearText,
            flowMonth = flowMonthText,
            note = noteText
        )
        // 选择本次使用的提示词版本（默认高亮设置页指定的版本）
        com.afterow.sanyaoyi.AiVersionPicker.show(host, com.afterow.sanyaoyi.data.AiPrompts.KIND_BAZI, prompt) { versionId, versionName ->
            val resolved = com.afterow.sanyaoyi.data.AiPrompts.resolve(
                host.applicationContext, com.afterow.sanyaoyi.data.AiPrompts.KIND_BAZI, versionId
            )
            // 显示 AI 区并置加载态，解读结果流式回填到可编辑框（不弹浮窗）
            host.binding.noteAiPanel.visibility = View.VISIBLE
            host.binding.noteAiInput.isEnabled = false
            host.binding.noteAiInput.setText("")
            host.binding.noteAiStatus.text = "AI 解读中…（$versionName）"
            val throttle = StreamThrottle { full ->
                host.binding.noteAiInput.setText(
                    com.afterow.sanyaoyi.data.AiPrompts.formatAnswer(full)
                )
            }
            host.lifecycleScope.launch {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        com.afterow.sanyaoyi.data.AiClient.chatStream(
                            cfg, resolved.system, prompt
                        ) { chunk -> throttle.append(chunk) }
                    }
                }
                // 主线程落地最终全文（取消待执行的节流刷新，避免末尾文本丢失）
                throttle.finish()
                result.fold(
                    onSuccess = {
                        host.binding.noteAiInput.isEnabled = true
                        host.binding.noteAiStatus.text = "已生成 · $versionName，可修改后点「存入笔记」"
                    },
                    onFailure = { e ->
                        host.binding.noteAiInput.isEnabled = true
                        host.binding.noteAiStatus.text = "解读失败：${e.message ?: "请稍后重试"}"
                    }
                )
            }
        }
    }

    /** 把解读框（可编辑）的内容作为一条笔记存入本案，进「我的案例」 */
    fun saveToNote() {
        val text = host.binding.noteAiInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            Toast.makeText(host, "还没有解读内容", Toast.LENGTH_SHORT).show()
            return
        }
        host.noteController.saveEntry("AI 解读", text)
        host.binding.noteAiStatus.text = "已存入笔记"
        Toast.makeText(host, "已存入断事笔记", Toast.LENGTH_SHORT).show()
    }

    private val BIRTH_FMT = java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm")

}
