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
import com.afterow.sanyaoyi.data.GuaCardCodec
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

    internal lateinit var binding: ActivityRecordDetailBinding

    private var recordId: Long = 0
    private var lines: List<Int> = emptyList()
    internal var changing: List<Int> = emptyList()
    internal var chartTime: LocalDateTime = LocalDateTime.now()
    internal var source: String = RecordSource.MANUAL
    private var existing: DivinationRecord? = null
    private var verification: String = Verification.PENDING
    private var verifyDate: String = ""

    internal val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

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
        binding.shareButton.setOnClickListener { shareCard() }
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

    /**
     * 分享卦例卡片：把当前这一卦（含未保存的新卦）压成竖版卡片。
     * 断语不进卡片，问题可在分享面板里关掉；未保存的卦也能分享，方便「卦出来先给朋友看」。
     */
    private fun shareCard() {
        if (lines.size != 3) {
            Toast.makeText(this, "卦象不完整，无法生成卡片", Toast.LENGTH_SHORT).show()
            return
        }
        val chart = computeChart()
        if (chart.size < GuaCalculator.RESULT_SIZE) {
            Toast.makeText(this, "排盘结果异常，无法生成卡片", Toast.LENGTH_SHORT).show()
            return
        }
        val card = GuaCardCodec.GuaCard(
            dateTime = chartTime,
            lines = lines,
            changing = changing,
            source = source,
            verification = verification,
            verifyDate = verifyDate,
            question = binding.questionInput.text.toString().trim()
        )
        GuaCardSheet(
            host = this,
            card = card,
            sourceLabel = RecordSource.label(source),
            manGua = chart[GuaCalculator.INDEX_MAN_GUA],
            bianGua = chart[GuaCalculator.INDEX_BIAN_GUA],
            huGua = chart[GuaCalculator.INDEX_HU_BEN]
        ).show()
    }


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