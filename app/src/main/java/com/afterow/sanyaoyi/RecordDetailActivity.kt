package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordCodec
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.databinding.ActivityRecordDetailBinding
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.HexagramCatalog
import com.afterow.sanyaoyi.utils.YaoFlip
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 占卜记录：上方卦象，下方所问之事与断语分析，可保存或继续补记。
 * 既可承接刚排好的卦，也可从「我的」打开旧卦例编辑。
 */
class RecordDetailActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_ID = "recordId"
        private const val EXTRA_LINES = "recordLines"
        private const val EXTRA_CHANGING = "recordChanging"
        private const val EXTRA_TIME = "recordTime"
        private const val EXTRA_SOURCE = "recordSource"

        fun createIntent(context: Context, id: Long): Intent =
            Intent(context, RecordDetailActivity::class.java).putExtra(EXTRA_ID, id)

        fun createNewIntent(
            context: Context,
            lines: List<Int>,
            changingLines: List<Int>,
            dateTime: LocalDateTime,
            source: String
        ): Intent = Intent(context, RecordDetailActivity::class.java).apply {
            putExtra(EXTRA_LINES, lines.joinToString(","))
            putExtra(EXTRA_CHANGING, changingLines.joinToString(","))
            putExtra(EXTRA_TIME, dateTime.toString())
            putExtra(EXTRA_SOURCE, source)
        }
    }

    private lateinit var binding: ActivityRecordDetailBinding

    private var recordId: Long = 0
    private var lines: List<Int> = emptyList()
    private var changing: List<Int> = emptyList()
    private var chartTime: LocalDateTime = LocalDateTime.now()
    private var source: String = RecordSource.MANUAL
    private var existing: DivinationRecord? = null
    private var verification: String = Verification.PENDING
    private var verifyDate: String = ""

    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRecordDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        binding.backButton.setOnClickListener { finish() }
        binding.deleteButton.setOnClickListener { confirmDelete() }
        binding.saveButton.setOnClickListener { save() }

        // 应验反馈：三选一胶囊（再点一次取消）
        binding.verifyYes.setOnClickListener { toggleVerification(Verification.YES) }
        binding.verifyPart.setOnClickListener { toggleVerification(Verification.PART) }
        binding.verifyNo.setOnClickListener { toggleVerification(Verification.NO) }
        binding.verifyDateRow.setOnClickListener { pickVerifyDate() }
        renderVerification()

        recordId = intent.getLongExtra(EXTRA_ID, 0L)
        if (recordId > 0) {
            load(recordId)
        } else {
            lines = intent.getStringExtra(EXTRA_LINES)
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
            changing = intent.getStringExtra(EXTRA_CHANGING)
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
            chartTime = intent.getStringExtra(EXTRA_TIME)
                ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
                ?: LocalDateTime.now()
            source = intent.getStringExtra(EXTRA_SOURCE) ?: RecordSource.MANUAL
            if (lines.size != 3) {
                Toast.makeText(this, "起卦数据不完整", Toast.LENGTH_SHORT).show()
                finish()
                return
            }
            renderNew()
        }
    }

    private fun load(id: Long) {
        val appContext = applicationContext
        lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                AppDatabase.get(appContext).recordDao().getById(id)
            }
            // lifecycleScope 会在 Activity 销毁时自动取消，回调不会泄漏到已销毁的界面
            if (data == null) {
                Toast.makeText(this@RecordDetailActivity, "卦例不存在", Toast.LENGTH_SHORT).show()
                finish()
                return@launch
            }
            existing = data
            lines = RecordCodec.decodeInts(data.lines)
            changing = RecordCodec.decodeInts(data.changingLines)
            chartTime = runCatching { LocalDateTime.parse(data.dateTime) }
                .getOrDefault(LocalDateTime.now())
            source = data.source
            binding.deleteButton.visibility = View.VISIBLE
            binding.questionInput.setText(data.question)
            binding.judgmentInput.setText(data.judgment)
            binding.feedbackInput.setText(data.feedback)
            verification = data.verification
            verifyDate = data.verifyDate
            renderVerification()
            renderHeader()
            renderGua(computeChart())
        }
    }

    private fun renderNew() {
        renderHeader()
        renderGua(computeChart())
    }

    private fun computeChart(): List<String> =
        GuaCalculator().toggleElement(lines, changing)

    private fun renderHeader() {
        binding.recordDate.text = chartTime.format(formatter)

        val solarTime = SolarTime.fromYmdHms(
            chartTime.year, chartTime.monthValue, chartTime.dayOfMonth,
            chartTime.hour, chartTime.minute, chartTime.second
        )
        binding.metaText.text = "${RecordSource.label(source)} · ${solarTime.lunarHour}"

        val baziRow = binding.baziRow
        baziRow.removeAllViews()
        val eightChar = solarTime.lunarHour.eightChar
        val pillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
        val labels = listOf("年柱", "月柱", "日柱", "时柱")
        pillars.forEachIndexed { index, pillar ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            column.addView(TextView(this).apply {
                text = labels[index]
                textSize = 10f
                setTextColor(AppColors.c(R.color.c_aaaaaa))
                gravity = Gravity.CENTER
            })
            column.addView(TextView(this).apply {
                text = pillar.heavenStem.name
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.heavenStem.element.name))
                gravity = Gravity.CENTER
            })
            column.addView(TextView(this).apply {
                text = pillar.earthBranch.name
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.earthBranch.element.name))
                gravity = Gravity.CENTER
            })
            baziRow.addView(column)
        }
    }

    private data class GuaColumn(
        val label: String,
        val name: String,
        val nature: String,
        val bits: List<Int>,
        val color: Int
    )

    /** 三爻卦：主、互、变、错、综五列 */
    private fun renderGua(chart: List<String>) {
        if (chart.size < GuaCalculator.RESULT_SIZE) return
        val manName = chart[GuaCalculator.INDEX_MAN_GUA]
        val bianName = chart[GuaCalculator.INDEX_BIAN_GUA]
        val huName = chart[GuaCalculator.INDEX_HU_BEN]
        val man = HexagramCatalog.trigramByName(manName) ?: return
        val manBits = man.bits

        val hu = HexagramCatalog.trigramByName(huName)
        val bian = HexagramCatalog.trigramByName(bianName)
        val cuo = HexagramCatalog.trigramOf(YaoFlip.cuo(manBits))
        val zong = HexagramCatalog.trigramOf(manBits.reversed())

        val columns = listOf(
            GuaColumn("[主]", man.name, man.nature, manBits, AppColors.c(R.color.c_8d6e2f)),
            GuaColumn("[互]", hu?.name ?: "", hu?.nature ?: "", hu?.bits ?: emptyList(), AppColors.c(R.color.c_c62828)),
            GuaColumn("[变]", bian?.name ?: "", bian?.nature ?: "", bian?.bits ?: emptyList(), AppColors.c(R.color.c_c08a00)),
            GuaColumn("[错]", cuo?.name ?: "", cuo?.nature ?: "", cuo?.bits ?: emptyList(), AppColors.c(R.color.c_2e7d32)),
            GuaColumn("[综]", zong?.name ?: "", zong?.nature ?: "", zong?.bits ?: emptyList(), AppColors.c(R.color.c_d4b106))
        )

        val row = binding.guaRow
        row.removeAllViews()
        columns.forEachIndexed { index, columnData ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            column.addView(TextView(this).apply {
                text = columnData.label
                textSize = 12f
                setTextColor(AppColors.c(R.color.c_8a8a8a))
                gravity = Gravity.CENTER
            })

            val linesBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(46.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = 14.dp() }
            }
            for (lineIndex in 2 downTo 0) {
                val isYang = columnData.bits.getOrNull(lineIndex) == 1
                val lineRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 9.dp()
                    ).apply { bottomMargin = 9.dp() }
                }
                if (isYang) {
                    lineRow.addView(bar(columnData.color))
                } else {
                    lineRow.addView(bar(columnData.color))
                    lineRow.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(9.dp(), 1.dp())
                    })
                    lineRow.addView(bar(columnData.color))
                }
                if (index == 0 && lineIndex in changing) {
                    lineRow.addView(TextView(this).apply {
                        text = "○"
                        textSize = 9f
                        setTextColor(columnData.color)
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(11.dp(), 11.dp())
                    })
                }
                linesBox.addView(lineRow)
            }
            column.addView(linesBox)
            column.addView(TextView(this).apply {
                text = columnData.name
                textSize = 16f
                setTextColor(AppColors.c(R.color.c_1a1a1a))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 8.dp() }
            })
            column.addView(TextView(this).apply {
                text = columnData.nature
                textSize = 11f
                setTextColor(AppColors.c(R.color.c_9a9a9a))
                gravity = Gravity.CENTER
            })
            row.addView(column)
        }
    }

    private fun bar(color: Int): View = View(this).apply {
        setBackgroundColor(color)
        layoutParams = LinearLayout.LayoutParams(0, 7.dp(), 1f)
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()

    /** 点击状态胶囊：选中该项，再点一次取消为待验证 */
    private fun toggleVerification(value: String) {
        verification = if (verification == value) Verification.PENDING else value
        renderVerification()
    }

    /** 同步三个胶囊的选中样式与应验时间文本 */
    private fun renderVerification() {
        // 与应期日历一致：三个按钮平时即显示绿/橙/红三色文字，选中时叠加浅色底
        fun style(view: TextView, active: Boolean, onBg: Int, color: Int) {
            view.setBackgroundResource(if (active) onBg else R.drawable.bg_verify_off)
            view.setTextColor(color)
        }
        style(binding.verifyYes, verification == Verification.YES,
            R.drawable.bg_verify_yes, AppColors.c(R.color.c_2e7d32))
        style(binding.verifyPart, verification == Verification.PART,
            R.drawable.bg_verify_part, AppColors.c(R.color.verify_orange_text))
        style(binding.verifyNo, verification == Verification.NO,
            R.drawable.bg_verify_no, AppColors.c(R.color.bazi_red))
        binding.verifyDateText.text = verifyDate.ifBlank { "未选择" }
        binding.verifyDateText.setTextColor(
            if (verifyDate.isBlank()) AppColors.c(R.color.app_text_3)
            else AppColors.c(R.color.app_text)
        )
    }

    /** 弹出日期选择器，选中后写入应验时间（yyyy-MM-dd） */
    private fun pickVerifyDate() {
        val today = runCatching { java.time.LocalDate.parse(verifyDate) }
            .getOrDefault(java.time.LocalDate.now())
        android.app.DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                verifyDate = java.time.LocalDate.of(year, month + 1, dayOfMonth).toString()
                renderVerification()
            },
            today.year, today.monthValue - 1, today.dayOfMonth
        ).show()
    }

    private fun save() {
        val question = binding.questionInput.text.toString().trim()
        val judgment = binding.judgmentInput.text.toString().trim()
        val feedback = binding.feedbackInput.text.toString().trim()

        val current = existing
        val appContext = applicationContext
        if (current != null) {
            val updated = current.copy(
                question = question,
                judgment = judgment,
                feedback = feedback,
                verification = verification,
                verifyDate = verifyDate
            )
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { AppDatabase.get(appContext).recordDao().update(updated) }
                }
                result.onSuccess {
                    Toast.makeText(this@RecordDetailActivity, "已保存", Toast.LENGTH_SHORT).show()
                    finish()
                }.onFailure {
                    Toast.makeText(
                        this@RecordDetailActivity, "保存失败：${it.message}", Toast.LENGTH_SHORT
                    ).show()
                }
            }
            return
        }

        val chart = computeChart()
        if (chart.size < GuaCalculator.RESULT_SIZE) {
            Toast.makeText(this, "排盘结果异常，无法保存", Toast.LENGTH_SHORT).show()
            return
        }
        val record = DivinationRecord(
            createdAt = System.currentTimeMillis(),
            source = source,
            dateTime = chartTime.toString(),
            lines = RecordCodec.encodeInts(lines),
            changingLines = RecordCodec.encodeInts(changing),
            chart = RecordCodec.encodeStrings(chart),
            manGua = chart[GuaCalculator.INDEX_MAN_GUA],
            bianGua = chart[GuaCalculator.INDEX_BIAN_GUA],
            question = question,
            judgment = judgment,
            feedback = feedback,
            verification = verification,
            verifyDate = verifyDate
        )
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AppDatabase.get(appContext).recordDao().insert(record) }
            }
            result.onSuccess {
                Toast.makeText(this@RecordDetailActivity, "已保存到「我的」", Toast.LENGTH_SHORT).show()
                finish()
            }.onFailure {
                Toast.makeText(
                    this@RecordDetailActivity, "保存失败：${it.message}", Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun confirmDelete() {
        val current = existing ?: return
        AlertDialog.Builder(this)
            .setTitle("删除卦例")
            .setMessage("确定删除「${current.manGua} 之 ${current.bianGua}」吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                val appContext = applicationContext
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        AppDatabase.get(appContext).recordDao().deleteById(current.id)
                    }
                    Toast.makeText(this@RecordDetailActivity, "已删除", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            .show()
    }
}