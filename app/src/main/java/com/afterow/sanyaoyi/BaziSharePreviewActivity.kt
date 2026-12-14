package com.afterow.sanyaoyi

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * 命盘分享预览页。
 *
 * 「分享命盘」不再直接弹系统分享面板，而是先进入本页展示生成好的长图：
 * 让用户看清要发出去的内容，返回也回八字页。底部保留「系统分享」按钮，
 * 供需要直接发给微信等应用的用户使用——但那条链会经过系统分享面板，
 * 其中的「编辑图片」属系统行为，本页不干预。
 */
class BaziSharePreviewActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_IMAGE_PATH = "shareImagePath"
        private const val EXTRA_TITLE = "shareTitle"
        private const val EXTRA_SAVE_PREFIX = "shareSavePrefix"
        private const val EXTRA_CHOOSER = "shareChooserLabel"

        private const val DEFAULT_TITLE = "命盘预览"
        private const val DEFAULT_SAVE_PREFIX = "三曜命盘"
        private const val DEFAULT_CHOOSER = "分享命盘"

        /** 八字页入口：保持原有默认文案 */
        fun createIntent(context: Context, imagePath: String): Intent =
            createIntent(context, imagePath, DEFAULT_TITLE, DEFAULT_SAVE_PREFIX, DEFAULT_CHOOSER)

        /**
         * 通用入口：三爻卦等其它长图复用同一预览页，自定义标题/相册文件名/分享面板标题。
         */
        fun createIntent(
            context: Context,
            imagePath: String,
            title: String,
            savePrefix: String,
            chooserLabel: String
        ): Intent = Intent(context, BaziSharePreviewActivity::class.java).apply {
            putExtra(EXTRA_IMAGE_PATH, imagePath)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SAVE_PREFIX, savePrefix)
            putExtra(EXTRA_CHOOSER, chooserLabel)
        }
    }

    private var imagePath: String = ""
    private var titleText: String = DEFAULT_TITLE
    private var savePrefix: String = DEFAULT_SAVE_PREFIX
    private var chooserLabel: String = DEFAULT_CHOOSER

    private val density get() = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        delegate.localNightMode = androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        imagePath = intent.getStringExtra(EXTRA_IMAGE_PATH).orEmpty()
        titleText = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: DEFAULT_TITLE
        savePrefix = intent.getStringExtra(EXTRA_SAVE_PREFIX)?.takeIf { it.isNotBlank() } ?: DEFAULT_SAVE_PREFIX
        chooserLabel = intent.getStringExtra(EXTRA_CHOOSER)?.takeIf { it.isNotBlank() } ?: DEFAULT_CHOOSER

        fun color(name: String): Int = when (name) {
            "paper" -> 0xFFFDFBF7.toInt()
            "ink" -> 0xFF1A1A1A.toInt()
            "ink2" -> 0xFF5A5A5A.toInt()
            "green" -> 0xFF2E7D32.toInt()
            "line" -> 0xFFF0EAE0.toInt()
            else -> Color.WHITE
        }

        // 整页纸色背景
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color("paper"))
        }

        // ---- 顶部：返回箭头 + 标题 ----
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8f), dp(14f), dp(16f), dp(10f))
        }
        header.addView(ImageView(this).apply {
            setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setColorFilter(color("ink"))
            setPadding(0, dp(6f), dp(8f), dp(6f))
            contentDescription = "返回"
            setOnClickListener { finish() }
        })
        header.addView(TextView(this).apply {
            text = titleText
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(color("ink"))
        })
        root.addView(
            header,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(View(this).apply { setBackgroundColor(color("line")) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))

        // ---- 中部：长图（可上下滑动查看）----
        val imageView = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = "${titleText}长图"
        }
        val path = imagePath
        if (path.isNotEmpty()) {
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()?.let { imageView.setImageBitmap(it) }
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            addView(imageView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // ---- 底部：保存到相册 / 系统分享 ----
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        }
        actions.addView(bottomButton("保存到相册", filled = false) { saveToGallery() })
        actions.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(12f), 1)
        })
        actions.addView(bottomButton("系统分享", filled = true) { systemShare() })
        root.addView(actions, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // 避开状态栏：用初始 padding 作基准，防止浮窗/分屏切换回来累加空白
        val baseTopPadding = root.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.setPadding(v.paddingLeft, baseTopPadding + top, v.paddingRight, v.paddingBottom)
            insets
        }
        setContentView(root)
    }

    private fun bottomButton(
        label: String,
        filled: Boolean,
        onClick: () -> Unit
    ): TextView = TextView(this).apply {
        val green = 0xFF2E7D32.toInt()
        text = label
        textSize = 14f
        gravity = Gravity.CENTER
        setPadding(0, dp(12f), 0, dp(12f))
        setTypeface(typeface, if (filled) Typeface.BOLD else Typeface.NORMAL)
        setTextColor(if (filled) Color.WHITE else green)
        background = GradientDrawable().apply {
            cornerRadius = 12f * resources.displayMetrics.density
            setColor(if (filled) green else Color.WHITE)
            if (!filled) setStroke(dp(1f), green)
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        setOnClickListener { onClick() }
    }

    private fun shareUri(): Uri? {
        val path = imagePath
        if (path.isEmpty()) return null
        val file = java.io.File(path)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        }.getOrNull()
    }

    private fun saveToGallery() {
        val path = imagePath
        if (path.isEmpty()) {
            Toast.makeText(this, "图片不存在", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val bitmap = BitmapFactory.decodeFile(path)
            if (bitmap == null) {
                Toast.makeText(this, "图片读取失败", Toast.LENGTH_SHORT).show()
                return@runCatching
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "${savePrefix}_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SanyaoYi")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                Toast.makeText(this, "保存失败", Toast.LENGTH_SHORT).show()
                return@runCatching
            }
            contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            Toast.makeText(this, "已保存到相册", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "保存失败：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun systemShare() {
        val uri = shareUri()
        if (uri == null) {
            Toast.makeText(this, "图片不存在", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, chooserLabel))
        }.onFailure {
            Toast.makeText(this, "分享失败：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
