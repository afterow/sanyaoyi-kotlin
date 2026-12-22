package com.afterow.sanyaoyi.utils

import com.afterow.sanyaoyi.AppColors

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import android.content.Intent
import android.provider.MediaStore
import android.view.View
import com.afterow.sanyaoyi.R

/**
 * 长图工具：把若干 View 拼成一张分享图，再进内置预览页或弹对话框。
 *
 * 拼图时按 View 的实际高度顺次堆叠，统一铺底色；生成后交给
 * [com.afterow.sanyaoyi.BaziSharePreviewActivity] 预览并保存/分享。
 */
object ScreenshotUtils {

    // 使用可变参数来支持一个或多个 View
    fun captureAndShowScreenshot(activity: AppCompatActivity, vararg views: View, fileName: String) {
        val bg = AppColors.c(R.color.app_bg)
        val bitmap = createBitmapFromViews(bg, *views) // 使用展开运算符传递 View 数组
        showImageDialog(activity, bitmap, fileName)
    }

    /**
     * 生成长图后进入 APP 内置预览页（与八字页「分享命盘」同一页），
     * 不再直接弹「生成的图片」对话框 + 系统分享面板。
     * @param title 预览页标题，如「卦象预览」
     * @param savePrefix 保存到相册的文件名前缀，如「三爻卦」
     * @param chooserLabel 系统分享面板标题
     */
    fun captureAndPreview(
        activity: AppCompatActivity,
        vararg views: View,
        title: String,
        savePrefix: String,
        chooserLabel: String
    ) {
        val bg = AppColors.c(R.color.app_bg)
        val bitmap = createBitmapFromViews(bg, *views)
        val file = java.io.File(activity.cacheDir, "share_${System.currentTimeMillis()}.png")
        runCatching {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            activity.startActivity(
                com.afterow.sanyaoyi.BaziSharePreviewActivity.createIntent(
                    activity, file.absolutePath, title, savePrefix, chooserLabel
                )
            )
        }.onFailure {
            Toast.makeText(activity, "生成图片失败：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // 拼接多个 View 为一张长图；bgColor 先铺满画布，确保圆角/留白处有页面底色而非透明
    private fun createBitmapFromViews(bgColor: Int, vararg views: View): Bitmap {
        // 计算 Bitmap 的总宽度和高度
        var totalWidth = 0
        var totalHeight = 0
        views.forEach { view ->
            totalWidth = Math.max(totalWidth, view.width)
            totalHeight += view.height
        }
        // 防御：View 尚未 measure 时宽高为 0，避免创建 0 尺寸 Bitmap 崩溃
        totalWidth = totalWidth.coerceAtLeast(1)
        totalHeight = totalHeight.coerceAtLeast(1)

        // 创建一个足够大的 Bitmap 来容纳所有 View
        val bitmap = Bitmap.createBitmap(totalWidth, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // 关键：先铺页面底色（app_bg），否则卡片圆角外/留白处透明，保存后发黑
        canvas.drawColor(bgColor)

        // 依次绘制每个 View；每次 save/restore 防止 translate 累加导致后续 View 错位
        var currentY = 0
        views.forEach { view ->
            canvas.save()
            canvas.translate(0f, currentY.toFloat())
            view.draw(canvas)
            canvas.restore()
            currentY += view.height
        }

        return bitmap
    }

    private fun showImageDialog(activity: AppCompatActivity, bitmap: Bitmap, fileName: String) {
        val imageView = ImageView(activity).apply {
            setImageBitmap(bitmap)
            // 调整 ImageView 的布局参数以适应 Bitmap 大小（如果需要）
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        AlertDialog.Builder(activity)
            .setTitle("生成的图片")
            .setView(imageView)
            .setPositiveButton("分享") { _, _ -> shareImage(activity, bitmap, fileName) }
            .setNegativeButton("保存") { _, _ -> saveImageToGallery(activity, bitmap, fileName) }
            .setNeutralButton("关闭") { dialog, _ ->
                dialog.dismiss()
                bitmap.recycle() // 释放 Bitmap 资源
            }
            .show()
    }

    private fun shareImage(activity: AppCompatActivity, bitmap: Bitmap, fileName: String) {
        // 使用 ContentResolver 插入图片并获取 URI
        val uri: Uri? = saveImageToGallery(activity, bitmap, fileName)

        if (uri != null) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "分享我的图片")
            }

            if (shareIntent.resolveActivity(activity.packageManager) != null) {
                activity.startActivity(Intent.createChooser(shareIntent, "分享图片"))
            } else {
                Toast.makeText(activity, "没有可用的应用来分享图片", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(activity, "无法保存图片", Toast.LENGTH_SHORT).show()
        }

        bitmap.recycle() // 释放 Bitmap 资源
    }

    private fun saveImageToGallery(activity: AppCompatActivity, bitmap: Bitmap, fileName: String): Uri? {
        // 创建一个新的图像文件
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName ${System.currentTimeMillis()}")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MyAppImages") // Android 10+ 的 Scoped Storage
        }

        // 将图片插入 MediaStore
        val uri = activity.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

        uri?.let {
            activity.contentResolver.openOutputStream(it)?.use { outputStream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream) // 压缩并写入输出流
                Toast.makeText(activity, "图片已保存至相册", Toast.LENGTH_SHORT).show() // 提示用户已保存
            }
        }

        return uri
    }
}