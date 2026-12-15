package com.afterow.sanyaoyi

import android.app.Dialog
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordCodec
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.databinding.ActivityRecordDetailBinding
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.HexagramCatalog
import com.tyme.solar.SolarTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 记录编辑浮窗：占卜记录 / 应期日历 / 占卜页共用的卦例编辑入口。
 * 样式沿用「占卜记录」编辑页（activity_record_detail.xml），底部弹出、占屏约 88%，
 * 输入法弹起时只滚动浮窗自身，不再挤压背景的节气卡与卦盘。
 *
 * 两种模式：
 * - 新建：传 lines/changing/time/source，可带 existingId 继续编辑同一卦
 * - 编辑：传 recordId，载入已有卦例
 *
 * 草稿：用户输入但尚未保存的内容按卦例 key 落到 SharedPreferences，
 * 关闭浮窗不清草稿、再次打开自动回填；仅保存成功或删除成功后清除。
 */
class RecordEditorSheet private constructor(
    private val context: Context,
    private val onChanged: ((Long) -> Unit)? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var dialog: Dialog? = null
    private lateinit var binding: ActivityRecordDetailBinding

    private var recordId: Long = 0L
    private var lines: List<Int> = emptyList()
    private var changing: List<Int> = emptyList()
    private var chartTime: LocalDateTime = LocalDateTime.now()
    private var source: String = RecordSource.MANUAL
    private var existing: DivinationRecord? = null
    private var verification: String = Verification.PENDING
    private var verifyDate: String = ""

    /** load/render/apply 阶段抑制 TextWatcher 写草稿，避免把初始值当成用户输入 */
    private var suppressDraft = false

    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private data class Draft(
        val question: String, val judgment: String, val feedback: String,
        val verification: String, val verifyDate: String
    )

    companion object {
        /** 测试注入：让入库 IO 切到指定 dispatcher，便于断言；生产为 null 走 IO 线程池 */
        var testSaveDispatcher: kotlinx.coroutines.CoroutineDispatcher? = null

        /** 草稿持久化文件（测试可直接读取以断言草稿是否被清理） */
        const val DRAFT_PREFS = "record_drafts"

        /** 编辑已有卦例 */
        fun edit(context: Context, recordId: Long, onChanged: ((Long) -> Unit)? = null): RecordEditorSheet =
            RecordEditorSheet(context, onChanged).apply { this.recordId = recordId }

        /** 新建卦例（占卜页卦盘记录） */
        fun create(
            context: Context,
            lines: List<Int>,
            changing: List<Int>,
            dateTime: LocalDateTime,
            source: String,
            existingId: Long = 0L,
            onChanged: ((Long) -> Unit)? = null
        ): RecordEditorSheet = RecordEditorSheet(context, onChanged).apply {
            this.lines = lines
            this.changing = changing
            this.chartTime = dateTime
            this.source = source
            this.recordId = existingId
        }

        /** 测试用：清空全部草稿，保证用例隔离 */
        fun clearAllDrafts(context: Context) {
            context.applicationContext
                .getSharedPreferences(DRAFT_PREFS, Context.MODE_PRIVATE)
                .edit().clear().apply()
        }
    }

    /** 草稿 key：编辑按 recordId 隔离；新建按卦盘参数隔离（未入库前无 id） */
    private fun draftKey(): String =
        if (recordId > 0) "e_$recordId"
        else "n_${lines.joinToString(",")}_${changing.joinToString(",")}_${chartTime}_$source"

    private fun draftPrefs() =
        context.applicationContext.getSharedPreferences(DRAFT_PREFS, Context.MODE_PRIVATE)

    private fun saveDraft() {
        if (suppressDraft || !::binding.isInitialized) return
        val key = draftKey()
        draftPrefs().edit()
            .putString("${key}_q", binding.questionInput.text.toString())
            .putString("${key}_j", binding.judgmentInput.text.toString())
            .putString("${key}_f", binding.feedbackInput.text.toString())
            .putString("${key}_v", verification)
            .putString("${key}_d", verifyDate)
            .apply()
    }

    private fun loadDraft(): Draft? {
        val key = draftKey()
        val sp = draftPrefs()
        val question = sp.getString("${key}_q", null) ?: return null
        return Draft(
            question,
            sp.getString("${key}_j", "") ?: "",
            sp.getString("${key}_f", "") ?: "",
            sp.getString("${key}_v", Verification.PENDING) ?: Verification.PENDING,
            sp.getString("${key}_d", "") ?: ""
        )
    }

    private fun applyDraftIfAny() {
        val draft = loadDraft() ?: return
        binding.questionInput.setText(draft.question)
        binding.judgmentInput.setText(draft.judgment)
        binding.feedbackInput.setText(draft.feedback)
        verification = draft.verification
        verifyDate = draft.verifyDate
    }

    private fun clearDraft(key: String = draftKey()) {
        draftPrefs().edit()
            .remove("${key}_q").remove("${key}_j").remove("${key}_f")
            .remove("${key}_v").remove("${key}_d")
            .apply()
    }

    @Suppress("DEPRECATION")
    fun show() {
        val view = LayoutInflater.from(context).inflate(R.layout.activity_record_detail, null, false)
        // 浮窗形态：顶部圆角白底，从底部托起
        view.setBackgroundResource(R.drawable.bg_sheet_top)
        binding = ActivityRecordDetailBinding.bind(view)

        // 顶部栏改造为浮窗：返回箭头作关闭，标题改「记录卦例」
        binding.backButton.setOnClickListener { dismiss() }
        (view.findViewById<View>(R.id.recordTitle) as? TextView)?.text = "记录卦例"
        binding.deleteButton.setOnClickListener { confirmDelete() }
        binding.saveButton.setOnClickListener { save() }
        binding.aiSolveButton.setOnClickListener { aiSolve() }

        binding.verifyYes.setOnClickListener { toggleVerification(Verification.YES) }
        binding.verifyPart.setOnClickListener { toggleVerification(Verification.PART) }
        binding.verifyNo.setOnClickListener { toggleVerification(Verification.NO) }
        binding.verifyDateRow.setOnClickListener { pickVerifyDate() }

        // 实时记录未保存的输入（load/apply 阶段由 suppressDraft 抑制）
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { saveDraft() }
        }
        binding.questionInput.addTextChangedListener(watcher)
        binding.judgmentInput.addTextChangedListener(watcher)
        binding.feedbackInput.addTextChangedListener(watcher)

        val dialog = AlertDialog.Builder(context, R.style.RecordSheetDialog)
            .setView(view)
            .create()
        this.dialog = dialog
        dialog.setOnDismissListener { scope.cancel() }
        dialog.show()

        // 底部对齐、宽度铺满、高度约 88%，输入法弹起时浮窗自适应且可滚动
        dialog.window?.apply {
            setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.88f).toInt())
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            setBackgroundDrawableResource(android.R.color.transparent)
        }

        renderVerification()
        if (recordId > 0) load(recordId) else renderNew()
    }

    fun dismiss() { dialog?.dismiss() }

    private fun load(id: Long) {
        scope.launch {
            val data = withContext(Dispatchers.IO) {
                AppDatabase.get(context.applicationContext).recordDao().getById(id)
            }
            if (data == null) {
                Toast.makeText(context, "卦例不存在", Toast.LENGTH_SHORT).show()
                dismiss()
                return@launch
            }
            existing = data
            recordId = data.id
            lines = RecordCodec.decodeInts(data.lines)
            changing = RecordCodec.decodeInts(data.changingLines)
            chartTime = runCatching { LocalDateTime.parse(data.dateTime) }
                .getOrDefault(LocalDateTime.now())
            source = data.source
            binding.deleteButton.visibility = View.VISIBLE
            // 先落数据库值，再用草稿覆盖；全程抑制 TextWatcher，避免读入被误记为草稿
            suppressDraft = true
            binding.questionInput.setText(data.question)
            binding.judgmentInput.setText(data.judgment)
            binding.feedbackInput.setText(data.feedback)
            verification = data.verification
            verifyDate = data.verifyDate
            applyDraftIfAny()
            suppressDraft = false
            renderVerification()
            renderHeader()
            renderGua(computeChart())
        }
    }

    private fun renderNew() {
        suppressDraft = true
        applyDraftIfAny()
        suppressDraft = false
        renderVerification()
        renderHeader()
        renderGua(computeChart())
    }

    private fun computeChart(): List<String> = GuaCalculator().toggleElement(lines, changing)

    private fun renderHeader() {
        binding.recordDate.text = chartTime.format(formatter)
        val solarTime = SolarTime.fromYmdHms(
            chartTime.year, chartTime.monthValue, chartTime.dayOfMonth,
            chartTime.hour, chartTime.minute, chartTime.second
        )
        binding.metaText.text = "${RecordSource.label(source)} · ${solarTime.lunarHour}"

        val row = binding.baziRow
        row.removeAllViews()
        val eightChar = solarTime.lunarHour.eightChar
        val pillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
        val labels = listOf("年柱", "月柱", "日柱", "时柱")
        pillars.forEachIndexed { index, pillar ->
            val column = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            column.addView(TextView(context).apply {
                text = labels[index]; textSize = 10f
                setTextColor(ContextCompat.getColor(context, R.color.c_aaaaaa)); gravity = Gravity.CENTER
            })
            column.addView(TextView(context).apply {
                text = pillar.heavenStem.name; textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.heavenStem.element.name)); gravity = Gravity.CENTER
            })
            column.addView(TextView(context).apply {
                text = pillar.earthBranch.name; textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.earthBranch.element.name)); gravity = Gravity.CENTER
            })
            row.addView(column)
        }
    }

    private data class GuaColumn(
        val label: String, val name: String, val nature: String,
        val bits: List<Int>, val color: Int
    )

    private fun renderGua(chart: List<String>) {
        if (chart.size < GuaCalculator.RESULT_SIZE) return
        val manName = chart[GuaCalculator.INDEX_MAN_GUA]
        val bianName = chart[GuaCalculator.INDEX_BIAN_GUA]
        val huName = chart[GuaCalculator.INDEX_HU_BEN]
        val man = HexagramCatalog.trigramByName(manName) ?: return
        val manBits = man.bits
        val hu = HexagramCatalog.trigramByName(huName)
        val bian = HexagramCatalog.trigramByName(bianName)
        val cuo = HexagramCatalog.trigramOf(manBits.map { 1 - it })
        val zong = HexagramCatalog.trigramOf(manBits.reversed())

        val columns = listOf(
            GuaColumn("[主]", man.name, man.nature, manBits, ContextCompat.getColor(context, R.color.c_8d6e2f)),
            GuaColumn("[互]", hu?.name ?: "", hu?.nature ?: "", hu?.bits ?: emptyList(), ContextCompat.getColor(context, R.color.c_c62828)),
            GuaColumn("[变]", bian?.name ?: "", bian?.nature ?: "", bian?.bits ?: emptyList(), ContextCompat.getColor(context, R.color.c_c08a00)),
            GuaColumn("[错]", cuo?.name ?: "", cuo?.nature ?: "", cuo?.bits ?: emptyList(), ContextCompat.getColor(context, R.color.c_2e7d32)),
            GuaColumn("[综]", zong?.name ?: "", zong?.nature ?: "", zong?.bits ?: emptyList(), ContextCompat.getColor(context, R.color.c_d4b106))
        )

        val row = binding.guaRow
        row.removeAllViews()
        columns.forEachIndexed { index, col ->
            val column = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            column.addView(TextView(context).apply {
                text = col.label; textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.c_8a8a8a)); gravity = Gravity.CENTER
            })
            val linesBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(46.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = 14.dp() }
            }
            for (lineIndex in 2 downTo 0) {
                val isYang = col.bits.getOrNull(lineIndex) == 1
                val lineRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 9.dp()
                    ).apply { bottomMargin = 9.dp() }
                }
                lineRow.addView(bar(col.color))
                if (!isYang) {
                    lineRow.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(9.dp(), 1.dp()) })
                    lineRow.addView(bar(col.color))
                }
                if (index == 0 && lineIndex in changing) {
                    lineRow.addView(TextView(context).apply {
                        text = "○"; textSize = 9f; setTextColor(col.color); gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(11.dp(), 11.dp())
                    })
                }
                linesBox.addView(lineRow)
            }
            column.addView(linesBox)
            column.addView(TextView(context).apply {
                text = col.name; textSize = 16f; gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.c_1a1a1a))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 8.dp() }
            })
            column.addView(TextView(context).apply {
                text = col.nature; textSize = 11f
                setTextColor(ContextCompat.getColor(context, R.color.c_9a9a9a)); gravity = Gravity.CENTER
            })
            row.addView(column)
        }
    }

    private fun bar(color: Int): View = View(context).apply {
        setBackgroundColor(color)
        layoutParams = LinearLayout.LayoutParams(0, 7.dp(), 1f)
    }

    private fun toggleVerification(value: String) {
        verification = if (verification == value) Verification.PENDING else value
        renderVerification()
        saveDraft()
    }

    private fun renderVerification() {
        // 与应期日历一致：三个按钮平时即显示绿/橙/红三色文字，选中时叠加浅色底
        fun style(view: TextView, active: Boolean, onBg: Int, color: Int) {
            view.setBackgroundResource(if (active) onBg else R.drawable.bg_verify_off)
            view.setTextColor(color)
        }
        style(binding.verifyYes, verification == Verification.YES,
            R.drawable.bg_verify_yes, ContextCompat.getColor(context, R.color.c_2e7d32))
        style(binding.verifyPart, verification == Verification.PART,
            R.drawable.bg_verify_part, ContextCompat.getColor(context, R.color.verify_orange_text))
        style(binding.verifyNo, verification == Verification.NO,
            R.drawable.bg_verify_no, ContextCompat.getColor(context, R.color.bazi_red))
        binding.verifyDateText.text = verifyDate.ifBlank { "未选择" }
        binding.verifyDateText.setTextColor(
            if (verifyDate.isBlank()) ContextCompat.getColor(context, R.color.app_text_3)
            else ContextCompat.getColor(context, R.color.app_text)
        )
    }

    private fun pickVerifyDate() {
        val today = runCatching { LocalDate.parse(verifyDate) }.getOrDefault(LocalDate.now())
        android.app.DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                verifyDate = LocalDate.of(year, month + 1, dayOfMonth).toString()
                renderVerification()
                saveDraft()
            },
            today.year, today.monthValue - 1, today.dayOfMonth
        ).show()
    }

    /** AI 解卦：用当前卦象 + 所问之事组装 prompt，结果填入可编辑的「断语、分析」框 */
    private fun aiSolve() {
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

    private fun save() {
        val question = binding.questionInput.text.toString().trim()
        val judgment = binding.judgmentInput.text.toString().trim()
        val feedback = binding.feedbackInput.text.toString().trim()
        val appContext = context.applicationContext
        // 保存后 recordId 会变为新插入 id，草稿 key 也会随之改变，先记下当前 key 用于清理
        val keyToClear = draftKey()

        scope.launch {
            val result = withContext(testSaveDispatcher ?: Dispatchers.IO) {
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

    private fun confirmDelete() {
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

    private fun Int.dp(): Int = (this * context.resources.displayMetrics.density).toInt()
}
