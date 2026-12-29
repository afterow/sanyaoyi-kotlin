package com.afterow.sanyaoyi.tabs

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AboutActivity
import com.afterow.sanyaoyi.AiSettingsActivity
import com.afterow.sanyaoyi.AppearanceActivity
import com.afterow.sanyaoyi.BackupActivity
import com.afterow.sanyaoyi.CardImportActivity
import com.afterow.sanyaoyi.CaseActivity
import com.afterow.sanyaoyi.HistoryTodayActivity
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.ThemeManager
import com.afterow.sanyaoyi.VerificationBoardActivity
import com.afterow.sanyaoyi.VerifyCalendarActivity
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.HistoryToday
import com.afterow.sanyaoyi.data.NoteStore
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.data.WebDavConfig
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 我的：外观设置与「我的案例」入口（八字笔记 + 卦例）
 */
class RecordsTabFragment : Fragment(R.layout.fragment_records_tab) {

    private lateinit var summary: TextView
    private lateinit var appearanceSummary: TextView
    private lateinit var calendarSummary: TextView
    private lateinit var boardSummary: TextView
    private lateinit var historySummary: TextView
    private lateinit var backupSummary: TextView
    private lateinit var aiSummary: TextView
    private lateinit var aboutSummary: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        summary = view.findViewById(R.id.caseSummary)
        appearanceSummary = view.findViewById(R.id.appearanceSummary)
        calendarSummary = view.findViewById(R.id.calendarSummary)
        boardSummary = view.findViewById(R.id.boardSummary)
        historySummary = view.findViewById(R.id.historySummary)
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

        // 历史上的今天：按日期翻看这一天发生过的事
        view.findViewById<View>(R.id.historyEntry).setOnClickListener {
            startActivity(HistoryTodayActivity.createIntent(requireContext()))
        }
        updateHistorySummary()

        // 应验看板：按起卦方式、时辰与本卦分组看应验率
        view.findViewById<View>(R.id.boardEntry).setOnClickListener {
            startActivity(VerificationBoardActivity.createIntent(requireContext()))
        }
        updateBoardSummary()

        // 卡片导入：从分享图里还原这一卦
        view.findViewById<View>(R.id.guaImportEntry).setOnClickListener {
            startActivity(CardImportActivity.createIntent(requireContext()))
        }

        // 外观与排盘：深浅色、主题风格、印章、排盘口径收到一页里
        view.findViewById<View>(R.id.appearanceEntry).setOnClickListener {
            startActivity(AppearanceActivity.createIntent(requireContext()))
        }
        updateAppearanceSummary()
        loadSummary()
    }

    override fun onResume() {
        super.onResume()
        if (::summary.isInitialized) loadSummary()
        if (::appearanceSummary.isInitialized) updateAppearanceSummary()
        if (::calendarSummary.isInitialized) updateCalendarSummary()
        if (::boardSummary.isInitialized) updateBoardSummary()
        if (::historySummary.isInitialized) updateHistorySummary()
        if (::backupSummary.isInitialized) updateBackupSummary()
        if (::aiSummary.isInitialized) updateAiSummary()
        if (::aboutSummary.isInitialized) updateAboutSummary()
    }

    /** 外观与排盘入口副标题：当前主题 + 晚子时口径 */
    private fun updateAppearanceSummary() {
        val ctx = requireContext()
        val sect = if (PaipanPrefs.sect(ctx) == PaipanPrefs.SECT_NEXT_DAY) "次日" else "今日"
        // 主题名本身是「原版 · 清和」这种两段式，入口上只留后段，避免一行四个间隔点
        val theme = ThemeManager.current(ctx).label.substringAfterLast(" · ")
        appearanceSummary.text = "$theme · 晚子时$sect · ${PaipanPrefs.renYuan(ctx).label}"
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

    /** 历史入口副标题：今天的日期与收录条数（首次要解析 424KB JSON，必须离开主线程） */
    private fun updateHistorySummary() {
        val today = java.time.LocalDate.now()
        val month = today.monthValue
        val day = today.dayOfMonth
        // 先把日期摆上来，数据算好再补条数，避免这行在解析期间空白
        historySummary.text = "$month 月 $day 日 · 可左右翻日"
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching { HistoryToday.of(appContext, month, day) }.getOrNull()
            }
            historySummary.text = if (data == null || data.isEmpty) {
                "这一天发生过的事，可左右翻日"
            } else {
                "$month 月 $day 日 · 收录 ${data.events.size} 条 · 可左右翻日"
            }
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