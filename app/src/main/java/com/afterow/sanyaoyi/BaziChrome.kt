package com.afterow.sanyaoyi

import android.text.SpannableStringBuilder
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.tyme.eightchar.ChildLimit
import com.tyme.sixtycycle.HeavenStem
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 八字页「外壳」：页签切换与运程行显隐、太极点状态条、胎元开关、运程摘要文字、生肖图。
 *
 * 从 BaziActivity 抽出的纯视图装配逻辑，以扩展函数形式承载；
 * Activity 只保留生命周期、数据流与事件入口。
 */

internal fun BaziActivity.applyTab() {
        val isInfo = tabIndex == 0
        val isNote = tabIndex == 3
        val isTable = tabIndex == 1 || tabIndex == 2
        // 日主/胎元两行只在专业细盘出现，且默认收起（细盘配置「日主胎元」可打开）
        val summaryVisible = tabIndex == 2 && PaipanPrefs.major(this, "element_summary")
        binding.basicInfoPanel.visibility = if (isInfo) View.VISIBLE else View.GONE
        binding.notePanel.visibility = if (isNote) View.VISIBLE else View.GONE
        binding.tableCard.visibility = if (isTable) View.VISIBLE else View.GONE
        binding.detailHintText.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        // 运程卡（大运/小运/流年/流月/流日）只在专业细盘展示；基本命盘只保留四柱命盘，
        // 与问真一致——基本盘不显示大运、流年，小运归入细盘的大运组
        binding.fortuneSection.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        // 排盘配置「细盘」里的大运/流年/流月/流日开关，真正控制专业细盘对应行显隐
        applyFortuneRowVisibility()
        // 起运/交运/司令属运程信息，问真仅在专业细盘展示，基本命盘隐藏
        binding.fortuneMetaBar.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        // 日主＋五行统计、胎元/胎息/命宫/身宫：细盘配置「日主胎元」开关控制，默认关闭
        binding.elementText.visibility = if (summaryVisible) View.VISIBLE else View.GONE
        binding.extraText.visibility = if (summaryVisible) View.VISIBLE else View.GONE
        binding.taijiBar.visibility = if (isTable && taijiPicking) View.VISIBLE else View.GONE
        if (isTable) {
            updateTaijiBar()
        }
        when {
            // 基本信息面板内容只依赖排盘数据与配置，构建一次后复用；数据或配置变了才由外部置位重建
            isInfo -> if (!infoPanelBuilt) basicInfo.build()
            isNote -> bindNote()
            tabIndex == 2 -> buildDetailTable()
            else -> buildBasicTable()
        }
        // 记下本次渲染用的配置快照，供 onResume 比对
        prefsSignature = PaipanPrefs.signature(this)
    }

internal fun BaziActivity.applyFortuneRowVisibility() {
        // 大运时间轴与大运行同开同关，关掉大运时不留一条孤立的轴
        val dayunVisible = if (PaipanPrefs.major(this, "scroll_dayun")) View.VISIBLE else View.GONE
        binding.decadeTimelineRow.visibility = dayunVisible
        binding.decadeRow.visibility = dayunVisible
        binding.yearRow.visibility =
            if (PaipanPrefs.major(this, "scroll_year")) View.VISIBLE else View.GONE
        binding.monthRow.visibility =
            if (PaipanPrefs.major(this, "scroll_month")) View.VISIBLE else View.GONE
        // 流日：开关关闭时强制隐藏；开启时仍遵循「已选流月」的业务条件
        if (!PaipanPrefs.major(this, "scroll_day")) {
            binding.dayRow.visibility = View.GONE
        } else if (monthIndex >= 0) {
            binding.dayRow.visibility = View.VISIBLE
        }
        // 流时：开关开启 + 已选流日，二者都满足才显示（默认关闭）
        if (!PaipanPrefs.major(this, "scroll_time") || dayIndex < 0) {
            binding.timeRow.visibility = View.GONE
        } else {
            binding.timeRow.visibility = View.VISIBLE
        }
    }

internal fun BaziActivity.zodiacRes(branch: String): Int = when (branch) {
        "子" -> R.drawable.zodiac_shu
        "丑" -> R.drawable.zodiac_niu
        "寅" -> R.drawable.zodiac_hu
        "卯" -> R.drawable.zodiac_tu
        "辰" -> R.drawable.zodiac_long
        "巳" -> R.drawable.zodiac_she
        "午" -> R.drawable.zodiac_ma
        "未" -> R.drawable.zodiac_yang
        "申" -> R.drawable.zodiac_hou
        "酉" -> R.drawable.zodiac_ji
        "戌" -> R.drawable.zodiac_gou
        else -> R.drawable.zodiac_zhu
    }

internal fun BaziActivity.buildChildLimitText(
        childLimit: ChildLimit, direction: String, startTime: LocalDateTime
    ): CharSequence = ui.buildChildLimitText(childLimit, direction, startTime)

internal fun BaziActivity.buildCommanderText(commander: HeavenStem?): CharSequence =
        ui.buildCommanderText(commander)

internal fun BaziActivity.buildFortunes() {
        val meta = vm.fortuneMeta()
        binding.childLimitText.text =
            buildChildLimitText(meta.childLimit, meta.direction, meta.startTime)
        binding.commanderText.text = buildCommanderText(meta.commander)
        binding.ageNowText.text = "${LocalDate.now().year - birthTime.year + 1}岁"

        // 大运/流年数据已在 computeAll 中算好，此处只做 UI 渲染
        // 日主＋五行统计（细盘「日主胎元」开关打开时才有机会显示，见 applyTab）
        val dayStem = eightChar.day.heavenStem
        val counts = vm.elementCounts().entries.joinToString("　") { (element, count) ->
            if (count == 0) "$element 缺" else "$element $count"
        }
        binding.elementText.text = "日主 ${dayStem.name}${dayStem.element.name}　$counts"

        binding.extraText.text = SpannableStringBuilder().apply {
            append("胎元 ")
            append(coloredSign(eightChar.fetalOrigin))
            append("　胎息 ")
            append(coloredSign(eightChar.fetalBreath))
            append("　命宫 ")
            append(coloredSign(eightChar.ownSign))
            append("　身宫 ")
            append(coloredSign(eightChar.bodySign))
        }

        rows.bindAll()
    }

internal fun BaziActivity.updateTaijiBar() {
        val stem = taijiStem
        binding.taijiState.text = when {
            taijiPicking -> "· 点击天干或藏干，切换太极点 ·"
            stem == null -> "十神以 日主 ${eightChar.day.heavenStem.name} 为准"
            else -> "太极点 ${stem.name} · 点命盘上的字可再换"
        }
        binding.taijiBar.visibility = if (taijiPicking) View.VISIBLE else View.GONE
        binding.taijiState.setTextColor(if (taijiPicking) baziInk3() else baziInk3())
        binding.taijiAction.text = when {
            taijiPicking -> "取消"
            stem == null -> "换太极点"
            else -> "回到日主"
        }
    }

internal fun BaziActivity.resetTaiji() {
        if (taijiStem == null) return
        taijiStem = null
        taijiPicking = false
        refreshTables()
    }

internal fun BaziActivity.refreshTables() {
        updateTaijiBar()
        rows.refreshAll()
        when {
            tabIndex == 2 -> buildDetailTable()
            tabIndex == 1 -> buildBasicTable()
        }
    }

internal fun BaziActivity.updateFetalSwitch() {
        val density = resources.displayMetrics.density
        binding.fetalToggleText.setTextColor(
            if (fetalBodyMode) AppColors.c(R.color.c_ede7d8) else baziInk3()
        )
        binding.fetalSwitch.setBackgroundResource(
            if (fetalBodyMode) R.drawable.bg_switch_track_on else R.drawable.bg_switch_track
        )
        val lp = binding.fetalThumb.layoutParams as FrameLayout.LayoutParams
        lp.gravity = Gravity.CENTER_VERTICAL or if (fetalBodyMode) Gravity.END else Gravity.START
        lp.marginStart = if (fetalBodyMode) 0 else (2 * density).toInt()
        lp.marginEnd = if (fetalBodyMode) (2 * density).toInt() else 0
        binding.fetalThumb.layoutParams = lp
        binding.fetalThumb.background = getDrawable(
            if (fetalBodyMode) R.drawable.bg_switch_thumb else R.drawable.bg_switch_thumb
        )
    }
