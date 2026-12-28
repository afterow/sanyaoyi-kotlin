package com.afterow.sanyaoyi.tabs

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AboutActivity
import com.afterow.sanyaoyi.AiSettingsActivity
import com.afterow.sanyaoyi.BackupActivity
import com.afterow.sanyaoyi.CardImportActivity
import com.afterow.sanyaoyi.CaseActivity
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.ThemeManager
import com.afterow.sanyaoyi.ThemeSettingsActivity
import com.afterow.sanyaoyi.VerificationBoardActivity
import com.afterow.sanyaoyi.VerifyCalendarActivity
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.NoteStore
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.data.WebDavConfig
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.paipan.PaipanSettingsActivity
import com.afterow.sanyaoyi.paipan.SealSettingsActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 我的：外观设置与「我的案例」入口（八字笔记 + 卦例）
 */
class RecordsTabFragment : Fragment(R.layout.fragment_records_tab) {

    private lateinit var summary: TextView
    private lateinit var themeSummary: TextView
    private lateinit var paipanSummary: TextView
    private lateinit var sealSummary: TextView
    private lateinit var calendarSummary: TextView
    private lateinit var boardSummary: TextView
    private lateinit var backupSummary: TextView
    private lateinit var aiSummary: TextView
    private lateinit var aboutSummary: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        summary = view.findViewById(R.id.caseSummary)
        themeSummary = view.findViewById(R.id.themeSummary)
        paipanSummary = view.findViewById(R.id.paipanSummary)
        sealSummary = view.findViewById(R.id.sealSummary)
        calendarSummary = view.findViewById(R.id.calendarSummary)
        boardSummary = view.findViewById(R.id.boardSummary)
        backupSummary = view.findViewById(R.id.backupSummary)
        aiSummary = view.findViewById(R.id.aiSummary)
        aboutSummary = view.findViewById(R.id.aboutSummary)

        // AI 解读设置：自带 Key 的解卦与八字解读
        view.findViewById<View>(R.id.aiEntry).setOnClickListener {
            startActivity(AiSettingsActivity.createIntent(requireContext()))
        }
        updateAiSummary()

        // 关于：版本、更新日志、源码与反馈入口
        view.findViewById<View>(R.id.aboutEntry).setOnClickListener {
            startActivity(AboutActivity.createIntent(requireContext()))
        }
        updateAboutSummary()

        // 数据备份：本地导出导入 + WebDAV 云备份
        view.findViewById<View>(R.id.backupEntry).setOnClickListener {
            startActivity(BackupActivity.createIntent(requireContext()))
        }
        updateBackupSummary()

        view.findViewById<View>(R.id.caseEntry).setOnClickListener {
            startActivity(CaseActivity.createIntent(requireContext()))
        }

        // 应期日历：按月回顾卦例应验情况
        view.findViewById<View>(R.id.calendarEntry).setOnClickListener {
            startActivity(VerifyCalendarActivity.createIntent(requireContext()))
        }
        updateCalendarSummary()

        // 应验看板：按起卦方式、时辰与本卦分组看应验率
        view.findViewById<View>(R.id.boardEntry).setOnClickListener {
            startActivity(VerificationBoardActivity.createIntent(requireContext()))
        }
        updateBoardSummary()

        // 卡片导入：从分享图里还原这一卦
        view.findViewById<View>(R.id.guaImportEntry).setOnClickListener {
            startActivity(CardImportActivity.createIntent(requireContext()))
        }

        // 印章配置：自定义水墨分享图的朱砂闲章文字
        view.findViewById<View>(R.id.sealEntry).setOnClickListener {
            startActivity(SealSettingsActivity.createIntent(requireContext()))
        }
        updateSealSummary()

        // 排盘配置：晚子时、人元司令、四柱流运格式与显示字段（独立页面）
        view.findViewById<View>(R.id.paipanEntry).setOnClickListener {
            startActivity(PaipanSettingsActivity.createIntent(requireContext()))
        }
        updatePaipanSummary()

        // 外观：太阳/月亮图标，点一下切换深浅色（☀ 日间 / ☾ 夜间）
        val themeToggle = view.findViewById<TextView>(R.id.themeToggle)
        fun paintTheme() {
            themeToggle.text = if (com.afterow.sanyaoyi.Appearance.isDark(requireContext())) "☾" else "☀"
        }
        paintTheme()
        themeToggle.setOnClickListener {
            val toDark = !com.afterow.sanyaoyi.Appearance.isDark(requireContext())
            com.afterow.sanyaoyi.Appearance.setMode(
                requireContext().applicationContext,
                if (toDark) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            )
            paintTheme()
        }

        // 主题风格：六套主题自由切换
        view.findViewById<View>(R.id.themeEntry).setOnClickListener {
            startActivity(ThemeSettingsActivity.createIntent(requireContext()))
        }
        updateThemeSummary()
        loadSummary()
    }

    override fun onResume() {
        super.onResume()
        if (::summary.isInitialized) loadSummary()
        if (::themeSummary.isInitialized) updateThemeSummary()
        if (::paipanSummary.isInitialized) updatePaipanSummary()
        if (::sealSummary.isInitialized) updateSealSummary()
        if (::calendarSummary.isInitialized) updateCalendarSummary()
        if (::boardSummary.isInitialized) updateBoardSummary()
        if (::backupSummary.isInitialized) updateBackupSummary()
        if (::aiSummary.isInitialized) updateAiSummary()
        if (::aboutSummary.isInitialized) updateAboutSummary()
    }

    /** 主题入口副标题：当前主题名 */
    private fun updateThemeSummary() {
        themeSummary.text = ThemeManager.current(requireContext()).label
    }

    /** AI 入口副标题：是否已配置 Key */
    private fun updateAiSummary() {
        val cfg = AiConfig.get(requireContext())
        aiSummary.text = if (cfg.isValid) "已配置 · ${cfg.maskedKey} · ${cfg.model}" else "自带 API Key · 解卦与八字解读"
    }

    /** 关于入口副标题：当前版本号 */
    private fun updateAboutSummary() {
        val ctx = requireContext()
        val name = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull()
        aboutSummary.text = if (name.isNullOrBlank()) "版本 · 更新日志 · 开源许可"
        else "版本 $name · 更新日志 · 开源许可"
    }

    /** 备份入口副标题：是否已配置 WebDAV */
    private fun updateBackupSummary() {
        val cfg = WebDavConfig.get(requireContext())
        backupSummary.text = if (cfg.isValid) "已配置 WebDAV · ${cfg.url}" else "本地导出导入 · WebDAV 云备份"
    }

    /** 应期日历入口副标题：本月已应验条数 */
    private fun updateCalendarSummary() {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val verified = withContext(Dispatchers.IO) {
                runCatching {
                    Verification.statsOf(
                        AppDatabase.get(context).recordDao().verificationCounts()
                            .associate { it.verification to it.count }
                    ).yes
                }.getOrDefault(0)
            }
            calendarSummary.text = if (verified == 0) "按月回顾卦例的应验情况"
            else "已应验 $verified 条 · 点按查看应期日历"
        }
    }

    /** 应验看板入口副标题：已结论条数与应验率 */
    private fun updateBoardSummary() {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val stats = withContext(Dispatchers.IO) {
                runCatching {
                    Verification.statsOf(
                        AppDatabase.get(context).recordDao().verificationCounts()
                            .associate { it.verification to it.count }
                    )
                }.getOrNull()
            }
            boardSummary.text = if (stats == null || stats.concluded == 0) {
                "按起卦方式、时辰与本卦看应验率"
            } else {
                "已结论 ${stats.concluded} 卦 · 应验率 ${Math.round(stats.rate * 100)}%"
            }
        }
    }

    /** 排盘配置入口副标题：当前生效的晚子时与人元司令流派 */
    private fun updatePaipanSummary() {
        val ctx = requireContext()
        val sect = if (PaipanPrefs.sect(ctx) == PaipanPrefs.SECT_NEXT_DAY) "次日" else "今日"
        val ren = PaipanPrefs.renYuan(ctx).label
        paipanSummary.text = "晚子时$sect · 人元司令$ren"
    }

    /** 印章配置入口副标题：当前两枚闲章文字 */
    private fun updateSealSummary() {
        val ctx = requireContext()
        sealSummary.text = "${PaipanPrefs.seal1(ctx)} · ${PaipanPrefs.seal2(ctx)}"
    }

    /** 入口副标题：笔记盘数与卦例条数 */
    private fun loadSummary() {
        val context = requireContext().applicationContext
        val prefs = NoteStore.prefs(context)
        val charts = NoteStore.charts(prefs).filter { NoteStore.entries(prefs, it).isNotEmpty() }.size
        viewLifecycleOwner.lifecycleScope.launch {
            // 在 IO 线程查询，结果回到主线程更新；viewLifecycleOwner 在视图销毁时自动取消协程
            val records = withContext(Dispatchers.IO) {
                runCatching { AppDatabase.get(context).recordDao().count() }
                    .getOrDefault(0)
            }
            summary.text = if (charts == 0 && records == 0) {
                "八字笔记与已保存的卦例"
            } else {
                "八字笔记 $charts 盘 · 卦例 $records 条"
            }
        }
    }
}