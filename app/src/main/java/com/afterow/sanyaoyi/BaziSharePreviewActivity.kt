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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        /** 水墨风格所需的真实排盘数据：每柱「干|支|天干十神|地支十神」，多柱用 ; 连接 */
        private const val EXTRA_PILLARS = "inkPillars"
        /** 节气名（选水墨背景图） */
        private const val EXTRA_TERM = "inkTerm"

        private const val DEFAULT_TITLE = "命盘预览"
        private const val DEFAULT_SAVE_PREFIX = "三曜命盘"
        private const val DEFAULT_CHOOSER = "分享命盘"

        /** 八字页入口：保持原有默认文案 */
        fun createIntent(context: Context, imagePath: String): Intent =
            createIntent(context, imagePath, DEFAULT_TITLE, DEFAULT_SAVE_PREFIX, DEFAULT_CHOOSER)

        /**
         * 八字页入口（含水墨风格真实数据）：预览页会出现「原图 / 宋代水墨」切换。
         * @param pillars 每柱「干|支|天干十神|地支十神」，多柱用 ; 连接
         * @param termName 出生节气名，用于选水墨背景
         */
        fun createIntent(
            context: Context,
            imagePath: String,
            pillars: String,
            termName: String
        ): Intent = createIntent(context, imagePath, DEFAULT_TITLE, DEFAULT_SAVE_PREFIX, DEFAULT_CHOOSER)
            .putExtra(EXTRA_PILLARS, pillars)
            .putExtra(EXTRA_TERM, termName)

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
    private var pillarsText: String = ""
    private var termName: String = ""

    /** 当前预览/保存/分享所用 Bitmap（原图或水墨图） */
    private var currentBitmap: android.graphics.Bitmap? = null
    private var inkBitmap: android.graphics.Bitmap? = null
    private var originBitmap: android.graphics.Bitmap? = null
    private lateinit var imageView: ImageView
    private var originTabView: TextView? = null
    private var inkTabView: TextView? = null

    private val density get() = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        delegate.localNightMode = androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        imagePath = intent.getStringExtra(EXTRA_IMAGE_PATH).orEmpty()
        titleText = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: DEFAULT_TITLE
        savePrefix = intent.getStringExtra(EXTRA_SAVE_PREFIX)?.takeIf { it.isNotBlank() } ?: DEFAULT_SAVE_PREFIX
        chooserLabel = intent.getStringExtra(EXTRA_CHOOSER)?.takeIf { it.isNotBlank() } ?: DEFAULT_CHOOSER
        pillarsText = intent.getStringExtra(EXTRA_PILLARS).orEmpty()
        termName = intent.getStringExtra(EXTRA_TERM).orEmpty()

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

        // ---- 风格切换：有水墨真实数据时显示「原图 / 宋代水墨」----
        val hasInk = pillarsText.isNotBlank()
        if (hasInk) {
            val tabs = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            }
            fun tab(label: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
                setTextColor(if (selected) Color.WHITE else color("green"))
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                background = GradientDrawable().apply {
                    cornerRadius = 18f * resources.displayMetrics.density
                    setColor(if (selected) color("green") else Color.WHITE)
                    if (!selected) setStroke(dp(1f), color("green"))
                }
                setOnClickListener { onClick() }
            }
            val originTab = tab("原图", true) { showOrigin() }
            val inkTab = tab("宋代水墨", false) { showInk() }
            tabs.addView(originTab)
            tabs.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(10f), 1) })
            tabs.addView(inkTab)
            root.addView(tabs, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            originTabView = originTab
            inkTabView = inkTab
        }

        // ---- 中部：长图（可上下滑动查看）----
        imageView = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = "${titleText}长图"
        }
        // 长图有一两千像素高，解码放到 IO 线程，避免首帧被 8~20MB 的位图拖住
        val path = imagePath
        if (path.isNotEmpty()) {
            lifecycleScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                }
                if (decoded != null && !isFinishing && !isDestroyed) {
                    originBitmap = decoded
                    currentBitmap = decoded
                    imageView.setImageBitmap(decoded)
                }
            }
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

        // 避开状态栏与导航栏：用初始 padding 作基准，防止浮窗/分屏切换回来累加空白。
        // 底部尤其重要：低分辨率机型用三大金刚键时，导航栏会盖住「保存到相册 / 系统分享」，
        // 这里让整页 root 让出导航栏高度（手势条同样返回 bars.bottom，一并处理）。
        val baseTopPadding = root.paddingTop
        val baseBottomPadding = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                v.paddingLeft,
                baseTopPadding + bars.top,
                v.paddingRight,
                baseBottomPadding + bars.bottom
            )
            insets
        }
        setContentView(root)
    }

    /** 切到原图 */
    private fun showOrigin() {
        originBitmap?.let {
            currentBitmap = it
            imageView.setImageBitmap(it)
            updateTabs(ink = false)
        }
    }

    /** 切到宋代水墨：首次按真实数据即时渲染并缓存 */
    private fun showInk() {
        if (inkBitmap == null) {
            val pillars = parsePillars(pillarsText)
            if (pillars.isNotEmpty()) {
                val bg = com.afterow.sanyaoyi.utils.SolarTermBackground.res(termName)
                val seal1 = com.afterow.sanyaoyi.paipan.PaipanPrefs.seal1(this)
                val seal2 = com.afterow.sanyaoyi.paipan.PaipanPrefs.seal2(this)
                inkBitmap = runCatching {
                    com.afterow.sanyaoyi.utils.InkShareRenderer.render(this, pillars, bg, seal1, seal2)
                }.getOrNull()
            }
        }
        inkBitmap?.let {
            currentBitmap = it
            imageView.setImageBitmap(it)
            updateTabs(ink = true)
        } ?: Toast.makeText(this, "水墨图生成失败，已保留原图", Toast.LENGTH_SHORT).show()
    }

    private fun updateTabs(ink: Boolean) {
        val green = colorGreen()
        fun style(tv: TextView?, selected: Boolean) {
            tv ?: return
            tv.setTextColor(if (selected) Color.WHITE else green)
            tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.background = GradientDrawable().apply {
                cornerRadius = 18f * resources.displayMetrics.density
                setColor(if (selected) green else Color.WHITE)
                if (!selected) setStroke(dp(1f), green)
            }
        }
        style(originTabView, !ink)
        style(inkTabView, ink)
    }

    private fun colorGreen(): Int = androidx.core.content.ContextCompat.getColor(this, R.color.bazi_green)

    /** 解析「干|支|天干十神|地支十神;...」为水墨渲染数据 */
    private fun parsePillars(text: String): List<com.afterow.sanyaoyi.utils.InkShareRenderer.Pillar> =
        text.split(";").mapNotNull { seg ->
            val p = seg.split("|")
            if (p.size >= 4) com.afterow.sanyaoyi.utils.InkShareRenderer.Pillar(p[0], p[1], p[2], p[3]) else null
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
        val bmp = currentBitmap ?: return null
        // 原图直接复用已有文件；水墨图需先写临时文件
        val file = if (bmp === originBitmap && imagePath.isNotEmpty()) {
            java.io.File(imagePath).takeIf { it.exists() }
        } else {
            val f = java.io.File(cacheDir, "ink_share_${System.currentTimeMillis()}.png")
            runCatching { f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
            f.takeIf { it.exists() }
        } ?: return null
        return runCatching {
            FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        }.getOrNull()
    }

    private fun saveToGallery() {
        val bitmap = currentBitmap
        if (bitmap == null) {
            Toast.makeText(this, "图片不存在", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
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
