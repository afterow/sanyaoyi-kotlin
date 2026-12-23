package com.afterow.sanyaoyi

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.databinding.ActivityAboutBinding
import com.afterow.sanyaoyi.update.UpdateManager
import com.afterow.sanyaoyi.update.UpdatePrefs
import com.afterow.sanyaoyi.update.UpdateRepo
import kotlinx.coroutines.launch

/**
 * 关于页：版本与更新、源码与反馈入口、隐私 / 许可 / 免责说明、诊断信息。
 *
 * 更新走 GitHub Releases：查到新版本后由 [UpdateSheet] 下载、校验、拉起系统安装器；
 * 网络不通时不做重试，把行尾文案换成「点此去下载页」，点按改走浏览器，无网络也还能用。
 */
class AboutActivity : AppCompatActivity() {

    companion object {
        private const val REPO_URL = UpdateRepo.REPO_URL
        private const val RELEASES_URL = UpdateRepo.RELEASES_URL
        private const val ISSUES_URL = "$REPO_URL/issues"
        private const val AUTHOR_URL = "https://github.com/afterow"

        /** 许可页正文：随 APK 分发的第三方组件，测试期依赖单列 */
        private val LICENSES = """
            三爻易以 MIT 许可发布，源码在 GitHub 上公开，欢迎阅读、提 Issue 与自行编译。

            随应用分发的第三方组件：
            · AndroidX（Core、AppCompat、Activity、Lifecycle、Room、Fragment、ConstraintLayout）
              Apache License 2.0
            · Material Components for Android
              Apache License 2.0
            · Kotlin 标准库、kotlinx-coroutines
              Apache License 2.0
            · tyme4j（cn.6tail）—— 农历与干支换算
              MIT License
            · Brotli dec（org.brotli）—— 学堂正文解压
              Apache License 2.0

            仅构建与测试期使用、不随 APK 分发：
            · JUnit 4（Eclipse Public License 1.0）
            · Robolectric（MIT License）

            各许可完整文本见 apache.org/licenses/LICENSE-2.0 与 opensource.org/licenses/MIT。
        """.trimIndent()

        private val PRIVACY = """
            一、不收集数据
            三爻易没有服务器，也没有账号体系。卦例、八字笔记、读书进度、配置项都只写在应用私有目录里，不上传。应用内没有广告 SDK、统计 SDK，也不采集设备标识。

            二、你主动发出的数据
            · AI 解读：只有你点按解读时，应用才把当前这一卦 / 这一盘的排盘文本发往你自己填写的接口地址。API Key 只保存在本机，清空设置即删除。
            · 云备份：只有你在「数据备份」里配置并点按后，才会把备份文件传到你自己填写的 WebDAV 目录。
            · 检查更新：只有你在本页点按「检查更新」、或开启「启动时检查更新」时，才向 GitHub 请求最新版本信息，不携带任何个人数据。更新时会从 GitHub 或其公开镜像下载安装包，并在安装前用 SHA-256 与签名证书指纹校验，校验不过绝不安装。

            三、权限
            · 振动：起卦、摇卦的触感反馈。
            · 网络：AI 解读、WebDAV 备份、检查更新。除此之外不联网。
            · 安装应用包：只用于把你确认过的更新交给系统安装器，应用自己不会静默安装。

            四、你的控制权
            卸载应用或在系统设置里清除数据，本机保存的全部内容即被删除；导出的备份文件由你自己保管。反馈问题时请自行判断是否包含个人信息——本页「诊断信息」只含版本号、系统版本、机型与当前主题。
        """.trimIndent()

        private val DISCLAIMER = """
            本应用内容属中国传统术数文化范畴。六爻、八字、神煞、星命与古籍原文及其释义，仅供文化研究、学习与自省参考，不构成医疗、法律、投资、婚姻、职业等任何专业意见，也不预测确定结果。

            请勿以本应用内容替代专业人士的判断，或以之决定重大事项。因依赖本应用内容所作的决定及其后果，由使用者自行承担。

            古籍原文与释义整理自公开资料，虽尽力校对，仍可能有疏漏或版本差异；发现错误欢迎在 GitHub 提 Issue。AI 解读由你自行接入的模型生成，其内容与准确性不由本应用保证。
        """.trimIndent()

        fun createIntent(context: Context): Intent = Intent(context, AboutActivity::class.java)
    }

    private lateinit var binding: ActivityAboutBinding

    /** 检查更新是否进行中，避免连点重复请求 */
    private var checking = false

    /** 已确认存在的新版本；非空时点按「检查更新」重新打开更新弹层 */
    private var newerVersion: com.afterow.sanyaoyi.update.UpdateInfo? = null

    /** 上次检查因网络失败，点按改为打开下载页，不再空转重试 */
    private var checkFailed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.aboutRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.aboutBack.setOnClickListener { finish() }
        binding.aboutVersion.text = "${versionName()} · build ${versionCode()}"

        binding.aboutCheckRow.setOnClickListener { onCheckClicked() }
        binding.aboutAutoRow.setOnClickListener {
            UpdatePrefs.setAutoCheck(this, !UpdatePrefs.autoCheck(this))
            refreshUpdateRows()
        }
        binding.aboutSourceRow.setOnClickListener {
            // 三档循环：自动 → 直连 → 镜像 → 自动，点一次换一档
            val next = when (UpdatePrefs.source(this)) {
                UpdateRepo.Source.AUTO -> UpdateRepo.Source.GITHUB
                UpdateRepo.Source.GITHUB -> UpdateRepo.Source.MIRROR
                UpdateRepo.Source.MIRROR -> UpdateRepo.Source.AUTO
            }
            UpdatePrefs.setSource(this, next)
            refreshUpdateRows()
        }
        refreshUpdateRows()
        binding.aboutChangelogRow.setOnClickListener {
            startActivity(ChangelogActivity.createIntent(this))
        }
        binding.aboutPaipanSanRow.setOnClickListener {
            startActivity(PaipanDemoActivity.createIntent(this, 0))
        }
        binding.aboutPaipanJiuRow.setOnClickListener {
            startActivity(PaipanDemoActivity.createIntent(this, 1))
        }
        binding.aboutPaipanXiaoRow.setOnClickListener {
            startActivity(PaipanDemoActivity.createIntent(this, 2))
        }
        binding.aboutAuthorRow.setOnClickListener { openUrl(AUTHOR_URL) }
        binding.aboutRepoRow.setOnClickListener { openUrl(REPO_URL) }
        binding.aboutIssueRow.setOnClickListener { openUrl(ISSUES_URL) }
        binding.aboutShareRow.setOnClickListener { share() }
        binding.aboutPrivacyRow.setOnClickListener { showText("用户隐私与协议", PRIVACY) }
        binding.aboutLicenseRow.setOnClickListener { showText("开源许可", LICENSES) }
        binding.aboutDisclaimerRow.setOnClickListener { showText("免责声明", DISCLAIMER) }
        binding.aboutDiagnosticRow.setOnClickListener { copyDiagnostics() }
    }

    // ---- 版本 ----

    private fun versionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull() ?: ""

    private fun versionCode(): Long = runCatching {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrDefault(0L)

    /** 刷新两行更新设置：开关文案与当前下载源 */
    private fun refreshUpdateRows() {
        binding.aboutAutoValue.text = if (UpdatePrefs.autoCheck(this)) "开" else "关"
        binding.aboutSourceValue.text = UpdatePrefs.source(this).label
    }

    /** 点按「检查更新」：已查到新版本时重开更新弹层，联网失败时提供下载页兜底 */
    private fun onCheckClicked() {
        newerVersion?.let { info ->
            UpdateSheet.open(this, info)
            return
        }
        if (checkFailed) {
            openUrl(RELEASES_URL)
            return
        }
        if (checking) return
        checking = true
        binding.aboutCheckValue.text = "检查中…"
        lifecycleScope.launch {
            val result = UpdateManager.check(this@AboutActivity)
            checking = false
            when (result) {
                is UpdateManager.Check.Newer -> {
                    newerVersion = result.info
                    UpdatePrefs.markChecked(this@AboutActivity)
                    binding.aboutCheckValue.text = "有新版本 ${result.info.version}"
                    UpdateSheet.open(this@AboutActivity, result.info)
                }

                UpdateManager.Check.UpToDate -> {
                    UpdatePrefs.markChecked(this@AboutActivity)
                    binding.aboutCheckValue.text = "已是最新"
                }

                UpdateManager.Check.Failed -> {
                    checkFailed = true
                    binding.aboutCheckValue.text = "暂时连不上，点此去下载页"
                }
            }
        }
    }

    // ---- 入口动作 ----

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "没有可打开链接的应用", Toast.LENGTH_SHORT).show()
        }
    }

    private fun share() {
        val text = "三爻易 · 六爻起卦、八字排盘与古籍原文，全本地运行：\n$REPO_URL"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            startActivity(Intent.createChooser(intent, "分享三爻易"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "没有可分享的应用", Toast.LENGTH_SHORT).show()
        }
    }

    /** 诊断信息只含排障必需字段，复制到剪贴板由用户自行决定贴到哪里 */
    private fun copyDiagnostics() {
        val text = buildString {
            append("三爻易 ").append(versionName()).append(" (").append(versionCode()).append(")\n")
            append("Android ").append(Build.VERSION.RELEASE)
            append(" · SDK ").append(Build.VERSION.SDK_INT).append('\n')
            append("机型 ").append(Build.BRAND).append(' ').append(Build.MODEL).append('\n')
            append("主题 ").append(ThemeManager.current(this@AboutActivity).label)
            append(" · ").append(if (Appearance.isDark(this@AboutActivity)) "夜间" else "日间")
        }
        val cm = getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("三爻易 诊断信息", text))
        Toast.makeText(this, "已复制诊断信息", Toast.LENGTH_SHORT).show()
    }

    // ---- 长文弹层 ----

    /** 隐私 / 许可 / 免责共用一个可滚动说明弹层，配色跟随当前主题 */
    private fun showText(title: String, body: String) {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        card.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(themeColor(R.attr.appText))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(TextView(this@AboutActivity).apply {
                text = body
                textSize = 13f
                setLineSpacing(dp(5).toFloat(), 1f)
                setTextColor(themeColor(R.attr.appText2))
                setPadding(0, dp(12), 0, 0)
            })
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(380)
        ))

        val dialog = AlertDialog.Builder(this)
            .setView(card)
            .setPositiveButton("知道了", null)
            .create()
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.88f).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(themeColor(R.attr.appAccent))
    }

    /** 解析主题属性取色，六套主题与深浅色都跟随 */
    private fun themeColor(attr: Int): Int {
        val typed = obtainStyledAttributes(intArrayOf(attr))
        return try {
            typed.getColor(0, 0)
        } finally {
            typed.recycle()
        }
    }
}
