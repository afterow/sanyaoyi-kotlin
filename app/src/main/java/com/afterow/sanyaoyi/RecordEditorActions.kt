package com.afterow.sanyaoyi

import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.data.RecordCodec
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.utils.GuaCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/**
 * 记录编辑浮窗的三个副作用动作：AI 求解、保存入库、删除。
 *
 * 从 [RecordEditorSheet] 拆出。这三个动作都涉及存储与协程，和表单装配分成两半，
 * 浮窗本体因此只剩「打开时怎么填」。
 */

    internal fun RecordEditorSheet.aiSolve() {
        val cfg = com.afterow.sanyaoyi.data.AiConfig.get(context.applicationContext)
        if (!cfg.isValid) {
            binding.aiSolveStatus.text = "未配置 Key"
            Toast.makeText(context, "请到「我的 → AI 解读设置」填写 API Key", Toast.LENGTH_SHORT).show()
            return
        }
        if (lines.size < 3) {
            binding.aiSolveStatus.text = "卦象异常"
            return
        }
        val result = com.afterow.sanyaoyi.utils.GuaCalculator().toggleElement(lines, changing)
        val gc = com.afterow.sanyaoyi.utils.GuaCalculator.Companion
        if (result.size < gc.RESULT_SIZE) {
            binding.aiSolveStatus.text = "卦象异常"
            return
        }
        val question = binding.questionInput.text?.toString()?.trim().orEmpty()
        val prompt = com.afterow.sanyaoyi.data.AiPrompts.buildGuaPrompt(
            question = question,
            benGua = result[gc.INDEX_MAN_GUA],
            bianGua = result[gc.INDEX_BIAN_GUA],
            huBen = result[gc.INDEX_HU_BEN],
            huBian = result[gc.INDEX_HU_BIAN],
            lines = lines.map { if (it % 2 == 0) 0 else 1 },
            changingLines = changing,
            pillars = "" // 记录浮窗不含起卦四柱，交给模型按卦象解读
        )
        // 选择本次使用的提示词版本（默认高亮设置页指定的版本）
        com.afterow.sanyaoyi.AiVersionPicker.show(context, com.afterow.sanyaoyi.data.AiPrompts.KIND_GUA, prompt) { versionId, versionName ->
            val resolved = com.afterow.sanyaoyi.data.AiPrompts.resolve(
                context.applicationContext, com.afterow.sanyaoyi.data.AiPrompts.KIND_GUA, versionId
            )
            binding.aiSolveButton.isEnabled = false
            binding.aiSolveStatus.text = "解读中…（$versionName）"
            binding.judgmentInput.setText("")
            val throttle = StreamThrottle { full ->
                binding.judgmentInput.setText(
                    com.afterow.sanyaoyi.data.AiPrompts.formatAnswer(full)
                )
            }
            scope.launch {
                val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        com.afterow.sanyaoyi.data.AiClient.chatStream(
                            cfg, resolved.system, prompt
                        ) { chunk -> throttle.append(chunk) }
                    }
                }
                throttle.finish()
                binding.aiSolveButton.isEnabled = true
                r.fold(
                    onSuccess = {
                        binding.aiSolveStatus.text = "已填入 · $versionName，可修改"
                        Toast.makeText(context, "解读已填入断语分析", Toast.LENGTH_SHORT).show()
                    },
                    onFailure = { e ->
                        binding.aiSolveStatus.text = "失败：${e.message?.take(12) ?: "重试"}"
                    }
                )
            }
        }
    }

    internal fun RecordEditorSheet.save() {
        val question = binding.questionInput.text.toString().trim()
        val judgment = binding.judgmentInput.text.toString().trim()
        val feedback = binding.feedbackInput.text.toString().trim()
        val appContext = context.applicationContext
        // 保存后 recordId 会变为新插入 id，草稿 key 也会随之改变，先记下当前 key 用于清理
        val keyToClear = draftKey()

        scope.launch {
            val result = withContext(RecordEditorSheet.testSaveDispatcher ?: Dispatchers.IO) {
                runCatching {
                    val dao = AppDatabase.get(appContext).recordDao()
                    val current = existing
                    if (current != null || recordId > 0) {
                        val base = current ?: dao.getById(recordId)
                        if (base != null) {
                            dao.update(base.copy(
                                question = question, judgment = judgment, feedback = feedback,
                                verification = verification, verifyDate = verifyDate
                            ))
                        }
                    } else {
                        val chart = computeChart()
                        if (chart.size < GuaCalculator.RESULT_SIZE) error("排盘结果异常，无法保存")
                        recordId = dao.insert(DivinationRecord(
                            createdAt = System.currentTimeMillis(),
                            source = source,
                            dateTime = chartTime.toString(),
                            lines = RecordCodec.encodeInts(lines),
                            changingLines = RecordCodec.encodeInts(changing),
                            chart = RecordCodec.encodeStrings(chart),
                            manGua = chart[GuaCalculator.INDEX_MAN_GUA],
                            bianGua = chart[GuaCalculator.INDEX_BIAN_GUA],
                            question = question, judgment = judgment, feedback = feedback,
                            verification = verification, verifyDate = verifyDate
                        ))
                    }
                }
            }
            result.onSuccess {
                clearDraft(keyToClear)
                Toast.makeText(context, "已保存", Toast.LENGTH_SHORT).show()
                onChanged?.invoke(recordId)
                dismiss()
            }.onFailure {
                Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun RecordEditorSheet.confirmDelete() {
        val id = recordId
        if (id <= 0) return
        AlertDialog.Builder(context)
            .setTitle("删除卦例")
            .setMessage("确定删除这条卦例吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        AppDatabase.get(context.applicationContext).recordDao().deleteById(id)
                    }
                    clearDraft("e_$id")
                    Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                    onChanged?.invoke(0L)
                    dismiss()
                }
            }
            .show()
    }
