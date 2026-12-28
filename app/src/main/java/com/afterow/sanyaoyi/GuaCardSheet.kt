package com.afterow.sanyaoyi

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.afterow.sanyaoyi.data.GuaCardCodec
import com.afterow.sanyaoyi.databinding.SheetGuaCardBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.io.File

/**
 * 卦例卡片预览：生成一次图，供「保存到相册 / 分享图片」。
 *
 * 二维码里只放这一卦（起卦时间、三爻、动爻、起卦方式、应验状态）；
 * 断语、灵感、后续记录都不进码——分享出去的是「这一卦」，不是我的分析与私事。
 * 「包含所问之事」是显式开关：关掉后连问题都不进码，只留卦象与时间。
 */
internal class GuaCardSheet(
    private val host: AppCompatActivity,
    private val card: GuaCardCodec.GuaCard,
    private val sourceLabel: String,
    private val manGua: String,
    private val bianGua: String,
    private val huGua: String
) {

    private val binding: SheetGuaCardBinding = SheetGuaCardBinding.inflate(host.layoutInflater)
    private val dialog = BottomSheetDialog(host).apply { setContentView(binding.root) }
    private var qrText: String = ""

    fun show() {
        qrText = encodeQr(binding.includeQuestion.isChecked)
        binding.cardImage.setImageBitmap(render(binding.includeQuestion.isChecked))
        binding.includeQuestion.setOnCheckedChangeListener { _, checked ->
            qrText = encodeQr(checked)
            binding.cardImage.setImageBitmap(render(checked))
        }
        binding.saveButton.setOnClickListener { save() }
        binding.shareButton.setOnClickListener { share() }
        dialog.show()
    }

    private fun encodeQr(includeQuestion: Boolean): String =
        GuaCardCodec.encode(card, includeQuestion = includeQuestion)

    private fun render(includeQuestion: Boolean): Bitmap = GuaCardRenderer.render(
        GuaCardRenderer.Source(
            dateTime = card.dateTime,
            lines = card.lines,
            changing = card.changing,
            manGua = manGua,
            bianGua = bianGua,
            huGua = huGua,
            question = if (includeQuestion) card.question else "",
            verification = card.verification,
            sourceLabel = sourceLabel,
            qrText = qrText
        )
    )

    /** 写入系统相册：API 29+ 走 MediaStore，不需要存储权限 */
    private fun save() {
        val bitmap = render(binding.includeQuestion.isChecked)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "sanyao_gua_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/三爻")
            }
        }
        val resolver = host.contentResolver
        val uri: Uri? = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            toast("保存失败：无法写入相册")
            return
        }
        val ok = runCatching {
            val out = resolver.openOutputStream(uri) ?: error("输出流不可用")
            out.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        toast(if (ok) "已保存到相册 Pictures/三爻" else "保存失败")
    }

    /** 系统分享：把缓存里的 PNG 通过 FileProvider 交出去 */
    private fun share() {
        val bitmap = render(binding.includeQuestion.isChecked)
        val file = File(host.cacheDir, "gua_card_${System.currentTimeMillis()}.png")
        val written = runCatching {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        if (!written) {
            toast("分享失败：图片写入失败")
            return
        }
        val uri = FileProvider.getUriForFile(host, "${host.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        host.startActivity(Intent.createChooser(intent, "分享卦例卡片"))
    }

    private fun toast(message: String) {
        Toast.makeText(host, message, Toast.LENGTH_SHORT).show()
    }
}
