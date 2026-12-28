package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.GuaCardCodec
import com.afterow.sanyaoyi.data.QrCode
import com.afterow.sanyaoyi.data.RecordCodec
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.databinding.ActivityCardImportBinding
import com.afterow.sanyaoyi.utils.GuaCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter

/**
 * 卡片导入：从相册选一张带卦例二维码的图，还原成一条自己名下的卦例。
 *
 * 只认本 App 的载荷（[GuaCardCodec.PREFIX]）：别的二维码一律提示「不是三爻卡片」，
 * 不做模糊匹配。识别成功后先给人看一眼（卦名、时间、方式、应验），确认再入库——
 * 避免别人分享的卦被无意中混进自己的应验统计。
 */
class CardImportActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, CardImportActivity::class.java)

        private const val MAX_SIDE = 2000
        private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }

    private lateinit var binding: ActivityCardImportBinding
    private var pending: GuaCardCodec.GuaCard? = null
    private var pendingBitmap: Bitmap? = null

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) load(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCardImportBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        binding.backButton.setOnClickListener { finish() }
        binding.pickButton.setOnClickListener { picker.launch("image/*") }
        binding.importButton.setOnClickListener { save() }
    }

    private fun load(uri: Uri) {
        pending = null
        binding.importButton.visibility = View.GONE
        binding.status.text = "识别中…"
        val resolver = contentResolver
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { readBitmap(uri) }
            if (bitmap == null) {
                binding.status.text = "这张图片读不出来，换一张试试"
                return@launch
            }
            pendingBitmap = bitmap
            binding.preview.setImageBitmap(bitmap)
            binding.preview.visibility = View.VISIBLE

            val text = withContext(Dispatchers.Default) { QrCode.decode(bitmap) }
            if (text == null) {
                binding.status.text = "没在图片里识别到二维码。尽量用原图，别裁掉卡片右下角的码"
                return@launch
            }
            val card = GuaCardCodec.decode(text)
            if (card == null) {
                binding.status.text = "识别到二维码，但不是三爻的卦例卡片"
                return@launch
            }
            pending = card
            showCard(card)
        }
    }

    /** 识别成功后的确认区：把会被写进数据库的字段先摆出来 */
    private fun showCard(card: GuaCardCodec.GuaCard) {
        val chart = GuaCalculator().toggleElement(card.lines, card.changing)
        val man = chart.getOrNull(GuaCalculator.INDEX_MAN_GUA).orEmpty()
        val bian = chart.getOrNull(GuaCalculator.INDEX_BIAN_GUA).orEmpty()
        val lines = card.changing.joinToString("、") { "第${it + 1}爻" }
        binding.status.text = buildString {
            append("识别到：$man")
            if (bian.isNotBlank() && bian != man) append(" 之 $bian")
            append("\n起卦时间：${card.dateTime.format(timeFormat)}")
            append("\n起卦方式：${RecordSource.label(card.source)}")
            append("\n动爻：${lines.ifBlank { "无（静卦）" }}")
            append("\n应验状态：${Verification.label(card.verification)}")
            if (card.question.isNotBlank()) append("\n所问：${card.question}")
            append("\n\n确认无误后再存为我的卦例。")
        }
        binding.importButton.visibility = View.VISIBLE
    }

    private fun save() {
        val card = pending ?: return
        binding.importButton.isEnabled = false
        val appContext = applicationContext
        val record = runCatching {
            val chart = GuaCalculator().toggleElement(card.lines, card.changing)
            if (chart.size < GuaCalculator.RESULT_SIZE) error("排盘结果异常")
            DivinationRecord(
                createdAt = System.currentTimeMillis(),
                source = card.source,
                dateTime = card.dateTime.toString(),
                lines = RecordCodec.encodeInts(card.lines),
                changingLines = RecordCodec.encodeInts(card.changing),
                chart = RecordCodec.encodeStrings(chart),
                manGua = chart[GuaCalculator.INDEX_MAN_GUA],
                bianGua = chart[GuaCalculator.INDEX_BIAN_GUA],
                question = card.question,
                verification = card.verification,
                verifyDate = card.verifyDate
            )
        }.getOrElse {
            binding.importButton.isEnabled = true
            Toast.makeText(this, "导入失败：${it.message}", Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) {
                runCatching { AppDatabase.get(appContext).recordDao().insert(record) }.getOrNull()
            }
            binding.importButton.isEnabled = true
            if (id == null || id <= 0) {
                Toast.makeText(this@CardImportActivity, "导入失败：写入失败", Toast.LENGTH_SHORT).show()
                return@launch
            }
            Toast.makeText(this@CardImportActivity, "已存为我的卦例", Toast.LENGTH_SHORT).show()
            startActivity(RecordDetailActivity.createIntent(this@CardImportActivity, id))
            finish()
        }
    }

    /**
     * 读图：先读尺寸再按 [MAX_SIDE] 降采样。
     * 手机拍照动辄 4000px，直接读会占几十 MB 内存；二维码本身不需要那么大。
     */
    private fun readBitmap(uri: Uri): Bitmap? = runCatching {
        val resolver = contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        while (bounds.outWidth / sample > MAX_SIDE || bounds.outHeight / sample > MAX_SIDE) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull()
}
