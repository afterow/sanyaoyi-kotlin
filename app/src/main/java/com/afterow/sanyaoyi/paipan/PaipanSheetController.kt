package com.afterow.sanyaoyi.paipan

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.BaziUiRenderer
import com.afterow.sanyaoyi.prosperityStateOf
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.utils.RenYuanCommander
import com.afterow.sanyaoyi.utils.ShenSha
import com.google.android.material.switchmaterial.SwitchMaterial
import com.tyme.eightchar.ChildLimit
import com.tyme.enums.Gender
import com.tyme.solar.SolarTime
import com.tyme.sixtycycle.EarthBranch
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle

/**
 * 排盘配置弹层（偏好设置）—— 按官方 H5「偏好设置」面板 1:1 还原。
 *
 * 用法同 [com.afterow.sanyaoyi.BaziUiRenderer.showInfoDialog]：
 * AlertDialog + 代码动态构建卡片，四个页签（排盘 / 显示 / 基本 / 细盘），
 * 选项写入 [PaipanPrefs]。
 *
 * 视觉：与八字排盘页同款设计语言 —— 暖白纸底 + 白卡 16dp 圆角暖描边 +
 * 墨色文字 + 绿色强调（选中态/下划线/开关）+ 纯文字页签。
 * 干支五行色仍走本地 ElementColors（不在本面板改写）。
 *
 * @param onSaved 每次改动后回调（便于外部刷新排盘），参数为变化说明
 */
class PaipanSheetController(
    private val context: Context,
    private val onSaved: (String) -> Unit = {},
) {
    private val density: Float = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    /** 开关配色：选中绿色、未选中淡墨，与八字页绿色强调一致 */
    private fun styleSwitch(sw: SwitchMaterial) {
        val celadon = AppColors.c(R.color.cfg_green)
        val pale = AppColors.c(R.color.cfg_green_pale)
        val trackOff = AppColors.c(R.color.cfg_line)
        sw.thumbTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(celadon, AppColors.c(R.color.cfg_ink_3))
        )
        sw.trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(pale, trackOff)
        )
    }

    private var activeTab = 0
    private lateinit var tabBar: LinearLayout
    private lateinit var contentList: LinearLayout
    private var dialogRef: AlertDialog? = null

    /**
     * 构建整块配置视图。[pageMode]=true 时铺满独立页面：纸底背景、顶部返回箭头、
     * 选项区占满剩余高度；false 时为旧弹层样式（白卡 + 固定高度 + 关闭文字）。
     * [onClose] 由调用方决定关闭行为（页面 finish / 弹层 dismiss）。
     */
    private fun buildRoot(pageMode: Boolean, onClose: () -> Unit): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (pageMode) setBackgroundColor(AppColors.c(R.color.cfg_paper))
            else setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }

        // ---- 标题行 ----
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (pageMode) {
            // 独立页面用系统返回箭头（矢量资源，避免中文/特殊符号乱码）
            header.addView(android.widget.ImageView(context).apply {
                setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
                setColorFilter(AppColors.c(R.color.cfg_ink))
                setPadding(dp(0), dp(6), dp(10), dp(6))
                contentDescription = "返回"
                setOnClickListener { onClose() }
            })
        }
        header.addView(TextView(context).apply {
            text = "偏好设置"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.12f
            setTextColor(AppColors.c(R.color.cfg_ink))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        // 「重置」按钮已按需求移除
        if (!pageMode) {
            header.addView(TextView(context).apply {
                text = "关闭"
                textSize = 13f
                setTextColor(AppColors.c(R.color.cfg_ink_3))
                setPadding(dp(10), dp(6), dp(0), dp(6))
                setOnClickListener { onClose() }
            })
        }
        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })

        // ---- 页签（对齐八字页 TabLayout：纯文字 + 绿色下划线，四个等宽）----
        tabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_chip_group)
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        root.addView(tabBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) })

        // ---- 选项区 ----
        contentList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(contentList)
            layoutParams = if (pageMode) {
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                ).apply { topMargin = dp(12) }
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(440)).apply { topMargin = dp(12) }
            }
        })

        renderTabs()
        renderContent()
        return root
    }

    /** 供独立页面 Activity 直接铺满使用 */
    fun buildPageView(onBack: () -> Unit): View = buildRoot(pageMode = true, onClose = onBack)

    /** 兼容旧调用：以弹层形式展示 */
    fun show() {
        val root = buildRoot(pageMode = false, onClose = { dialogRef?.dismiss() })
        val dialog = AlertDialog.Builder(context).setView(root).create()
        dialogRef = dialog
        dialog.show()
        val screenWidth = context.resources.displayMetrics.widthPixels
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((screenWidth * 0.92f).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    // ---------------- 页签（纯文字 + 绿下划线，对齐八字页 TabLayout）----------------
    private fun renderTabs() {
        tabBar.removeAllViews()
        SettingsSpec.TABS.forEachIndexed { index, name ->
            val selected = index == activeTab
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(1), dp(11), dp(1), dp(0))
                setOnClickListener {
                    if (activeTab != index) {
                        activeTab = index
                        renderTabs()
                        renderContent()
                    }
                }
            }
            cell.addView(TextView(context).apply {
                text = name
                textSize = 13.5f
                gravity = Gravity.CENTER
                isSingleLine = true
                setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(AppColors.c(if (selected) R.color.cfg_ink else R.color.cfg_ink_3))
            })
            // 选中态底部绿下划线（2dp、非全宽，与 TabLayout tabIndicatorFullWidth=false 一致）
            cell.addView(View(context).apply {
                setBackgroundColor(AppColors.c(R.color.cfg_green))
                visibility = if (selected) View.VISIBLE else View.INVISIBLE
            }, LinearLayout.LayoutParams(dp(24), dp(2)).apply { topMargin = dp(7) })
            tabBar.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    // ---------------- 选项区 ----------------
    private fun renderContent() {
        contentList.removeAllViews()
        when (activeTab) {
            1 -> {
                // 「基本」页签：仅命盘预览表格（每行开关控制基本盘字段）。
                // 「附加图示」组已按需求移除。
                buildChartPreview(contentList, major = false)
            }
            2 -> {
                // 「细盘」页签：命盘预览表格 + 运程卡格子预览（大运/流年/流月/流日/流时）
                // + 旺相休囚死。每行开关既控制预览置灰，也写入 PaipanPrefs，
                // 由真实八字页「专业细盘」读取控制对应行显隐。
                // 「其他显示」组已按需求移除。
                buildChartPreview(contentList, major = true)
                buildFortunePreview(contentList)
                buildProsperityPreview(contentList)
            }
            else -> SettingsSpec.tabGroups(activeTab).forEach { group ->
                contentList.addView(buildGroup(group))
            }
        }
    }

    /** 预览表格里已经用行内开关控制的字段（这些不再出现在下方运程卡开关组） */
    private val PREVIEW_FIELD_KEYS = setOf(
        "main", "trend", "self_seat", "pillar_voids", "melodic_element", "gods"
    )

    /** 运程卡预览里用行内开关控制的字段 */
    private val FORTUNE_ROW_KEYS = setOf(
        "scroll_dayun", "scroll_year", "scroll_month", "scroll_day", "scroll_time"
    )

    // ============================================================
    // 细盘 · 运程卡格子预览（大运/流年/流月/流日/流时）
    // 数据用示例盘 1945-09-09 09:30 男，tyme4j 现成 API 推导，
    // 干支走本地 ElementColors 着色；每行开关与真页细盘同一份偏好。
    // ============================================================

    private data class FortuneCell(
        val top: String,
        val stem: String,
        val branch: String,
        val stemStar: String,
        val branchStar: String,
        val stemElement: String,
        val branchElement: String,
    )

    private data class FortuneRow(
        val key: String,
        val label: String,
        val cells: List<FortuneCell>,
    )

    /** 十神缩写 */
    private fun shortStar(name: String): String = when (name) {
        "比肩" -> "比"; "劫财" -> "劫"
        "食神" -> "食"; "伤官" -> "伤"
        "正财" -> "财"; "偏财" -> "才"
        "正官" -> "官"; "七杀" -> "杀"
        "正印" -> "印"; "枭神" -> "枭"; "偏印" -> "枭"
        else -> name
    }

    private fun branchStar(branch: EarthBranch, dayStem: HeavenStem): String =
        branch.hideHeavenStems.firstOrNull()?.let {
            shortStar(dayStem.getTenStar(it.heavenStem).name)
        } ?: ""

    private fun cellOf(
        top: String, sixty: SixtyCycle, dayStem: HeavenStem,
    ): FortuneCell = FortuneCell(
        top = top,
        stem = sixty.heavenStem.name,
        branch = sixty.earthBranch.name,
        stemStar = shortStar(dayStem.getTenStar(sixty.heavenStem).name),
        branchStar = branchStar(sixty.earthBranch, dayStem),
        stemElement = sixty.heavenStem.element.name,
        branchElement = sixty.earthBranch.element.name,
    )

    /** 示例盘生成五行运程行；每行取 6 格横向预览。 */
    private fun buildFortuneRows(): List<FortuneRow> {
        val solarTime = SolarTime.fromYmdHms(1945, 9, 9, 9, 30, 0)
        val eightChar = solarTime.lunarHour.eightChar
        val dayStem = eightChar.day.heavenStem
        val birthYear = solarTime.solarDay.year

        val childLimit = ChildLimit.fromSolarTime(solarTime, Gender.MAN)
        val startDecade = childLimit.startDecadeFortune
        val decades = generateSequence(startDecade) { it.next(1) }.take(10).toList()

        // 大运：小运（起运前合并 1 格）+ 前 5 步
        val decadeCells = mutableListOf<FortuneCell>()
        val startAge = childLimit.startAge
        if (startAge > 1) {
            decadeCells += cellOf("小运\n1~${startAge - 1}岁", eightChar.hour, dayStem)
        }
        decades.take(5).forEach { d ->
            decadeCells += cellOf("${d.startAge}岁\n${d.startSixtyCycleYear.year}", d.sixtyCycle, dayStem)
        }

        // 流年：起运年起 6 年
        val firstYear = startDecade.startSixtyCycleYear.year
        val yearCells = (firstYear until firstYear + 6).map { y ->
            cellOf("$y\n${y - birthYear + 1}岁",
                com.tyme.sixtycycle.SixtyCycleYear.fromYear(y).sixtyCycle, dayStem)
        }

        // 流月：起运后第 3 个流年的前 6 个节气月
        val flowYear = com.tyme.sixtycycle.SixtyCycleYear.fromYear(firstYear + 2)
        val termNames = listOf("立春", "惊蛰", "清明", "立夏", "芒种", "小暑",
            "立秋", "白露", "寒露", "立冬", "大雪", "小寒")
        val monthCells = flowYear.months.take(6).mapIndexed { idx, month ->
            val d = month.days.firstOrNull()?.solarDay
            val top = termNames.getOrElse(idx) { "" } + "\n" + (d?.let { "${it.month}/${it.day}" } ?: "")
            cellOf(top, month.sixtyCycle, dayStem)
        }

        // 流日：第一个流月的前 6 天
        val flowMonth = flowYear.months.firstOrNull()
        val dayCells = (flowMonth?.days ?: emptyList()).take(6).map { day ->
            val d = day.solarDay
            cellOf("${d.month}/${d.day}\n日", day.sixtyCycle, dayStem)
        }

        // 流时：第一个流日的前 6 个时辰
        val flowDay = flowMonth?.days?.firstOrNull()
        val hourCells = (flowDay?.hours ?: emptyList()).take(6).map { hour ->
            val h = hour.sixtyCycle
            cellOf("${h.earthBranch.name}时", h, dayStem)
        }

        return listOf(
            FortuneRow("scroll_dayun", "大运", decadeCells),
            FortuneRow("scroll_year", "流年", yearCells),
            FortuneRow("scroll_month", "流月", monthCells),
            FortuneRow("scroll_day", "流日", dayCells),
            FortuneRow("scroll_time", "流时", hourCells),
        )
    }

    /** 运程卡预览卡片：标题 + 五行横排格子 + 每行开关（关闭置灰保留） */
    private fun buildFortunePreview(parent: LinearLayout) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        card.addView(TextView(context).apply {
            text = "运程卡"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        card.addView(TextView(context).apply {
            text = "关闭仅置灰预览，真页对应行同步隐藏"
            textSize = 11.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        })

        val ui = BaziUiRenderer(context)
        buildFortuneRows().forEach { row ->
            val enabled = PaipanPrefs.major(context, row.key)
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
                alpha = if (enabled) 1f else 0.4f
            }
            line.addView(TextView(context).apply {
                text = row.label
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(AppColors.c(R.color.cfg_ink_2))
                layoutParams = LinearLayout.LayoutParams(dp(40), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            val hsv = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    row.cells.forEach { c ->
                        addView(buildFortuneCell(ui, c), LinearLayout.LayoutParams(
                            dp(46), LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(4) })
                    }
                })
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            line.addView(hsv)
            line.addView(SwitchMaterial(context).apply {
                isChecked = enabled
                styleSwitch(this)
                setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                    PaipanPrefs.setMajor(context, row.key, checked)
                    onSaved(row.key)
                    renderContent()
                }
            }, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(6)
            })
            card.addView(line)
        }
        parent.addView(card)
    }

    /** 单个运程格子：顶部小字 / 干(五行色)+十神 / 支(五行色)+十神 */
    private fun buildFortuneCell(ui: BaziUiRenderer, c: FortuneCell): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_option)
            setPadding(dp(2), dp(5), dp(2), dp(5))
            addView(TextView(context).apply {
                text = c.top
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(AppColors.c(R.color.cfg_ink_3))
                maxLines = 2
            })
            addView(TextView(context).apply {
                text = spanStar(c.stem, c.stemStar, ui.elementColor(c.stemElement))
                textSize = 15f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = spanStar(c.branch, c.branchStar, ui.elementColor(c.branchElement))
                textSize = 15f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
            })
        }

    /** 干支大字（五行色）+ 右侧小号十神 */
    private fun spanStar(ganZhi: String, star: String, color: Int): CharSequence =
        SpannableStringBuilder().apply {
            append(ganZhi)
            setSpan(ForegroundColorSpan(color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (star.isNotEmpty()) {
                val s = length
                append(" $star")
                setSpan(ForegroundColorSpan(AppColors.c(R.color.cfg_ink_3)), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(android.text.style.RelativeSizeSpan(0.62f), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

    /** 旺相休囚死预览：五行旺衰文字 + 开关 */
    private fun buildProsperityPreview(parent: LinearLayout) {
        val enabled = PaipanPrefs.major(context, "prosperity_decline")
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(15), dp(12), dp(15), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(context).apply {
            text = "旺相休囚死"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        textCol.addView(TextView(context).apply {
            text = "当令者旺，我生者相，生我者休，克我者囚，我克者死"
            textSize = 11f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
        })
        val ui = BaziUiRenderer(context)
        val eightChar = SolarTime.fromYmdHms(1945, 9, 9, 9, 30, 0).lunarHour.eightChar
        val monthElement = eightChar.month.earthBranch.element.name
        val generates = mapOf("木" to "火", "火" to "土", "土" to "金", "金" to "水", "水" to "木")
        val controls = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")
        val wang = SpannableStringBuilder()
        listOf("木", "火", "土", "金", "水").forEachIndexed { idx, el ->
            if (idx > 0) wang.append("  ")
            val state = when {
                el == monthElement -> "旺"
                generates[monthElement] == el -> "相"
                generates[el] == monthElement -> "休"
                controls[el] == monthElement -> "囚"
                else -> "死"
            }
            val s = wang.length
            wang.append("$el$state")
            wang.setSpan(ForegroundColorSpan(ui.elementColor(el)), s, wang.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        textCol.addView(TextView(context).apply {
            text = wang
            textSize = 13f
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        })
        row.addView(textCol)
        row.addView(SwitchMaterial(context).apply {
            isChecked = enabled
            styleSwitch(this)
            setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                PaipanPrefs.setMajor(context, "prosperity_decline", checked)
                onSaved("prosperity_decline")
                renderContent()
            }
        }, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT))
        row.alpha = if (enabled) 1f else 0.4f
        card.addView(row)
        parent.addView(card)
    }

    private fun buildGroup(group: SettingsSpec.Group): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(15), dp(14), dp(15), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        // 标题 + 可选右上角胶囊
        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(context).apply {
            text = group.title
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (group.title == "人元司令") {
            titleRow.addView(TextView(context).apply {
                val current = PaipanPrefs.renYuan(context)
                text = current.label
                contentDescription = "查看${current.label}排法"
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(AppColors.c(R.color.cfg_green))
                setBackgroundResource(R.drawable.bg_pill_accent)
                setPadding(dp(10), dp(3), dp(10), dp(3))
                // 只有点击右上角书名胶囊才弹出排法；点击下方流派块仅切换选中
                setOnClickListener { showRenYuanSheet(PaipanPrefs.renYuanType(context)) }
            })
        }
        card.addView(titleRow)
        card.addView(TextView(context).apply {
            text = group.desc
            textSize = 11.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        })

        when (group.kind) {
            SettingsSpec.Kind.RADIO -> buildRadio(card, group)
            SettingsSpec.Kind.TOGGLE -> buildToggles(card, group)
        }
        return card
    }

    /** 单选组：人元司令 3 列，其它 2 列；流运格式三行单独渲染 */
    private fun buildRadio(card: LinearLayout, group: SettingsSpec.Group) {
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(11) }
        }
        if (group.title == "四柱流运格式") {
            // 官方：每行 = 标签 + 两个大选项（内含白色小方块字）
            // 每行的两个选项在 group.options 中按 [整体左,整体右, 四柱左,四柱右, 流运左,流运右] 排列
            val labels = listOf("整体切换", "四柱切换", "流年大运切换")
            labels.forEachIndexed { idx, label ->
                val left = group.options.getOrNull(idx * 2)?.label ?: ""
                val right = group.options.getOrNull(idx * 2 + 1)?.label ?: ""
                grid.addView(buildFormatRow(label, "$left|$right"))
            }
        } else {
            val cols = if (group.title == "人元司令") 3 else 2
            group.options.chunked(cols).forEach { row ->
                val line = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                }
                row.forEach { opt ->
                    line.addView(buildOption(group, opt), LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                if (row.size < cols) repeat(cols - row.size) {
                    line.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                }
                grid.addView(line)
            }
        }
        card.addView(grid)
    }

    /**
     * 流运格式一行：左标签 + 左右两个选项块。
     * [optionsStr] 为「四柱,流运」形式，逗号分隔的白色小方块。
     */
    private fun buildFormatRow(label: String, optionsStr: String): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        row.addView(TextView(context).apply {
            text = label
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        val chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val parts = optionsStr.split("|")
        val selectedIdx = formatSelectedIndex(label)
        parts.forEachIndexed { idx, part ->
            val selected = idx == selectedIdx
            val block = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setBackgroundResource(if (selected) R.drawable.bg_opt_selected else R.drawable.bg_option)
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener { selectFormat(label, idx) }
            }
            part.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { word ->
                block.addView(TextView(context).apply {
                    text = word
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(AppColors.c(if (selected) R.color.cfg_green else R.color.cfg_ink))
                    setBackgroundResource(if (selected) R.drawable.bg_mini_chip_on else R.drawable.bg_mini_chip)
                    setPadding(dp(6), dp(3), dp(6), dp(3))
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(3); marginEnd = dp(3) })
            }
            chipsRow.addView(block, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        row.addView(chipsRow)
        return row
    }

    private fun formatSelectedIndex(label: String): Int = when (label) {
        "整体切换" -> if (PaipanPrefs.blockOrder(context) == PaipanPrefs.BLOCK_TEND_FIRST) 1 else 0
        "四柱切换" -> if (PaipanPrefs.natalOrder(context) == PaipanPrefs.NATAL_YEAR_FIRST) 1 else 0
        "流年大运切换" -> if (PaipanPrefs.tendOrder(context) == PaipanPrefs.TEND_REVERSE) 1 else 0
        else -> 0
    }

    private fun selectFormat(label: String, idx: Int) {
        when (label) {
            "整体切换" -> PaipanPrefs.setBlockOrder(context,
                if (idx == 1) PaipanPrefs.BLOCK_TEND_FIRST else PaipanPrefs.BLOCK_NATAL_FIRST)
            "四柱切换" -> PaipanPrefs.setNatalOrder(context,
                if (idx == 1) PaipanPrefs.NATAL_YEAR_FIRST else PaipanPrefs.NATAL_TIME_FIRST)
            "流年大运切换" -> PaipanPrefs.setTendOrder(context,
                if (idx == 1) PaipanPrefs.TEND_REVERSE else PaipanPrefs.TEND_FORWARD)
        }
        onSaved(label)
        renderContent()
    }

    /** 普通选项：选中淡绿底 + 绿描边 + 绿字（对齐八字页绿色强调） */
    private fun buildOption(group: SettingsSpec.Group, opt: SettingsSpec.Option): View {
        val selected = when (group.title) {
            "晚子时界定" -> PaipanPrefs.sect(context).toString() == opt.value
            "人元司令" -> PaipanPrefs.renYuanType(context) == opt.value
            "界面主题" -> isThemeSelected(opt.value)
            "九爻盘样式" -> PaipanPrefs.jiuyaoWheel(context) == (opt.value == "wheel")
            "小成图盘样式" -> PaipanPrefs.xiaochengWheel(context) == (opt.value == "wheel")
            else -> false
        }
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            // 晚子时=白底绿边；人元司令/主题=淡绿底
            val onBg = if (group.title == "晚子时界定") R.drawable.bg_opt_white_on else R.drawable.bg_opt_selected
            setBackgroundResource(if (selected) onBg else R.drawable.bg_option)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            setOnClickListener { select(group, opt) }
        }
        cell.addView(TextView(context).apply {
            text = opt.label
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(if (selected) R.color.cfg_green else R.color.cfg_ink))
            gravity = Gravity.CENTER
        })
        cell.addView(TextView(context).apply {
            text = opt.sub
            textSize = 10.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2) })
        return cell
    }

    private fun select(group: SettingsSpec.Group, opt: SettingsSpec.Option) {
        when (group.title) {
            "晚子时界定" -> PaipanPrefs.setSect(context, opt.value.toInt())
            "人元司令" -> PaipanPrefs.setRenYuanType(context, opt.value)
            "界面主题" -> setTheme(opt.value)
            "九爻盘样式" -> PaipanPrefs.setJiuyaoWheel(context, opt.value == "wheel")
            "小成图盘样式" -> PaipanPrefs.setXiaochengWheel(context, opt.value == "wheel")
        }
        onSaved(group.title)
        renderContent()
    }

    /** 人元司令流派排法弹窗：点击任一流派后展示其分日用事表与考据说明 */
    private fun showRenYuanSheet(school: String) {
        val doc = RenYuanCommander.doc(school)
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppColors.c(R.color.cfg_paper))
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }

        body.addView(TextView(context).apply {
            text = "${doc.title} · 人元司令分日"
            textSize = 18f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        body.addView(TextView(context).apply {
            text = doc.source
            textSize = 12f
            setTextColor(AppColors.c(R.color.cfg_green))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        })
        // 典籍原文：逐字核对的古文 + 出处
        body.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            addView(TextView(context).apply {
                text = "典籍原文"
                textSize = 11.5f
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(AppColors.c(R.color.cfg_green))
            })
            addView(TextView(context).apply {
                text = doc.classic
                textSize = 13f
                setTextColor(AppColors.c(R.color.cfg_ink))
                setPadding(dp(0), dp(5), dp(0), dp(2))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            addView(TextView(context).apply {
                text = "—— ${doc.classicSource}"
                textSize = 11f
                setTextColor(AppColors.c(R.color.cfg_ink_3))
            })
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(9) })

        // 起例说明：淡绿底卡片，与配置页选中态同款
        body.addView(TextView(context).apply {
            text = doc.rule
            textSize = 12.5f
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            setBackgroundResource(R.drawable.bg_opt_selected)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(9) }
        })
        body.addView(TextView(context).apply {
            text = "十二个月分日用事（节后起算）"
            textSize = 13f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(13) }
        })
        RenYuanCommander.monthLines(school).forEachIndexed { idx, line ->
            body.addView(TextView(context).apply {
                text = line
                textSize = 12.5f
                setTextColor(AppColors.c(R.color.cfg_ink))
                if (idx % 2 == 0) setBackgroundResource(R.drawable.bg_option)
                setPadding(dp(8), dp(5), dp(8), dp(5))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        body.addView(TextView(context).apply {
            text = "考据：${doc.note}"
            textSize = 11.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            setPadding(dp(2), dp(9), dp(2), dp(2))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        val scroll = ScrollView(context).apply {
            addView(body, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        AlertDialog.Builder(context)
            .setView(scroll)
            .setPositiveButton("知道了", null)
            .create()
            .show()
    }

    // ---------------- 基本页签：真实命盘预览表格（复用 BaziUiRenderer 本地渲染） ----------------
    private data class PreviewLine(
        val label: String,
        val key: String?,          // null = 该行无开关（天干/地支为固定核心列）
        val cells: List<CharSequence>,
    )

    /**
     * 命盘预览：直接用项目现成的八字数据与渲染器绘制，不手写色值、不放 emoji。
     * 示例盘取 1945-09-09 09:30 = 乙酉 乙酉 辛巳 癸巳（与官方配置示例一致）。
     * 各行的五行色来自 [BaziUiRenderer.elementColor] → 本地 ElementColors，
     * 藏干/空亡/纳音/神煞同样复用渲染器现成方法。
     */
    private fun buildChartPreview(parent: LinearLayout, major: Boolean) {
        parent.addView(TextView(context).apply {
            text = if (major) "预览效果 · 开关控制专业细盘显示项"
                   else "预览效果 · 开关控制基本命盘显示项"
            textSize = 11.5f
            setTypeface(typeface, Typeface.NORMAL)
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            setBackgroundResource(R.drawable.bg_chip_group)
            setPadding(dp(14), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        val ui = BaziUiRenderer(context)
        val eightChar = SolarTime.fromYmdHms(1945, 9, 9, 9, 30, 0).lunarHour.eightChar
        val pillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
        val dayStem = eightChar.day.heavenStem
        val headers = listOf("年柱", "月柱", "日柱", "时柱")

        // 干/支单字按五行着色（字号大），颜色来自本地 ElementColors
        fun stemCell(p: SixtyCycle): CharSequence = SpannableString(p.heavenStem.name).apply {
            setSpan(
                ForegroundColorSpan(ui.elementColor(p.heavenStem.element.name)),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        fun branchCell(p: SixtyCycle): CharSequence = SpannableString(p.earthBranch.name).apply {
            setSpan(
                ForegroundColorSpan(ui.elementColor(p.earthBranch.element.name)),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // 藏干：干 + 五行字（如 辛金 / 丙火庚金戊土），逐字按五行着色
        fun hiddenCell(p: SixtyCycle): CharSequence = SpannableStringBuilder().apply {
            p.earthBranch.hideHeavenStems.forEachIndexed { idx, hidden ->
                if (idx > 0) append("\n")
                val start = length
                val h = hidden.heavenStem
                append(h.name).append(h.element.name)
                setSpan(
                    ForegroundColorSpan(ui.elementColor(h.element.name)),
                    start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        // 副星：藏干对应的十神（如 比肩 / 正官劫财正印）
        fun assistCell(p: SixtyCycle): CharSequence =
            p.earthBranch.hideHeavenStems.joinToString("\n") { hidden ->
                dayStem.getTenStar(hidden.heavenStem).name
            }

        val shenSha = ShenSha.calculate(eightChar, true)
        val lines = listOf(
            PreviewLine("主星", "main", pillars.mapIndexed { i, p ->
                if (i == 2) "元男" else dayStem.getTenStar(p.heavenStem).name
            }),
            PreviewLine("天干", null, pillars.map { stemCell(it) }),
            PreviewLine("地支", null, pillars.map { branchCell(it) }),
            PreviewLine("藏干", "bottom_hide", pillars.map { hiddenCell(it) }),
            PreviewLine("副星", "assist", pillars.map { assistCell(it) }),
            PreviewLine("星运", "trend", pillars.map { dayStem.getTerrain(it.earthBranch).name }),
            PreviewLine("自坐", "self_seat", pillars.map { it.heavenStem.getTerrain(it.earthBranch).name }),
            PreviewLine("空亡", "pillar_voids", pillars.map {
                ui.branchColoredText(it.extraEarthBranches.map { b -> b.name })
            }),
            PreviewLine("纳音", "melodic_element", pillars.map { ui.soundColoredText(it.sound.name) }),
            // 「旺相休囚死」：每柱地支五行在月令下的旺衰，与真盘同一算法与偏好
            PreviewLine("旺衰", "prosperity_decline", pillars.map {
                val el = it.earthBranch.element.name
                val state = prosperityStateOf(el, eightChar.month.earthBranch.element.name)
                SpannableString("$el$state").apply {
                    setSpan(
                        ForegroundColorSpan(ui.elementColor(el)),
                        0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }),
            PreviewLine("神煞", "gods", pillars.indices.map { i ->
                ui.shenShaText(shenSha.getOrElse(i) { emptyList() })
            }),
        )

        val table = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(4), dp(6), dp(4), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        table.addView(buildPreviewRow("日期", headers, null, -1, major, enabled = true))
        lines.forEachIndexed { i, line ->
            // 细盘里藏干(bottom_hide)/副星(assist)是核心列，无独立开关，始终显示
            val alwaysOn = major && (line.key == "bottom_hide" || line.key == "assist")
            val enabled = line.key == null || alwaysOn || rowEnabled(context, line.key, major)
            // 关闭不再把整行移除，而是保留整行、内容置灰，对齐官方配置面板截图
            table.addView(buildPreviewRow(line.label, line.cells, line.key, i, major, enabled))
        }
        parent.addView(table)
    }

    /** 行开关读取：细盘走 major()，基本走 basic()；旺衰归细盘字段，两页都读 major() */
    private fun rowEnabled(ctx: Context, key: String, major: Boolean): Boolean =
        if (key == "prosperity_decline") PaipanPrefs.major(ctx, key)
        else if (major) PaipanPrefs.major(ctx, key) else PaipanPrefs.basic(ctx, key)

    private fun buildPreviewRow(
        label: String, values: List<CharSequence>, key: String?, rowIndex: Int, major: Boolean,
        enabled: Boolean = true,
    ): View {
        val multiline = values.any { it.contains('\n') }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(7), dp(6), dp(7))
            if (rowIndex >= 0 && rowIndex % 2 == 0) setBackgroundResource(R.drawable.bg_row_alt)
        }
        // 关闭开关：整行内容置灰（alpha 降为 0.4），但保留占位，不做直接消失。
        // 注意五行色是 Spannable 前景色，用 alpha 才能整体变淡而不破坏着色。
        val contentAlpha = if (enabled) 1f else 0.4f
        row.addView(TextView(context).apply {
            text = label
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            alpha = contentAlpha
            layoutParams = LinearLayout.LayoutParams(dp(46), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        // 字号分级对齐真八字页 BaziTableBuilder：干支大字 21f，十神/星运等小字 10.5~11f。
        // 之前主星等行误用 19f，导致字偏大。
        val cellSize = when {
            label == "日期" -> 10f
            label == "天干" || label == "地支" -> 21f
            multiline -> 11.5f
            else -> 10.5f // 主星 / 星运 / 自坐 / 空亡 / 纳音
        }
        values.forEach { v ->
            row.addView(TextView(context).apply {
                text = v
                textSize = cellSize
                setTypeface(typeface, if (label == "天干" || label == "地支") Typeface.BOLD else Typeface.NORMAL)
                gravity = Gravity.CENTER
                setTextColor(AppColors.c(R.color.cfg_ink))
                setLineSpacing(0f, 1.15f)
                alpha = contentAlpha
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        if (key != null && !(major && (key == "bottom_hide" || key == "assist"))) {
            row.addView(SwitchMaterial(context).apply {
                isChecked = enabled
                styleSwitch(this)
                setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                    if (major) PaipanPrefs.setMajor(context, key, checked)
                    else PaipanPrefs.setBasic(context, key, checked)
                    onSaved(key)
                    renderContent()
                }
            }, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            row.addView(View(context), LinearLayout.LayoutParams(dp(44), 1))
        }
        return row
    }

    /** 开关组（显示/细盘页签） */
    private fun buildToggles(card: LinearLayout, group: SettingsSpec.Group) {
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        group.toggles.forEach { (key, name) ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            row.addView(TextView(context).apply {
                text = name
                textSize = 14f
                setTextColor(AppColors.c(R.color.cfg_ink))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val sw = SwitchMaterial(context).apply {
                isChecked = isToggleOn(key)
                styleSwitch(this)
                setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                    setToggle(key, checked)
                }
            }
            row.addView(sw)
            list.addView(row)
        }
        card.addView(list)
    }

    private fun isToggleOn(key: String): Boolean = when (activeTab) {
        1 -> PaipanPrefs.basic(context, key)
        2 -> PaipanPrefs.major(context, key)
        else -> when (key) {
            "full_year_view" -> PaipanPrefs.fullYearView(context)
            "save_chart" -> PaipanPrefs.saveChart(context)
            else -> true
        }
    }

    private fun setToggle(key: String, value: Boolean) {
        when (activeTab) {
            1 -> PaipanPrefs.setBasic(context, key, value)
            2 -> PaipanPrefs.setMajor(context, key, value)
            else -> when (key) {
                "full_year_view" -> PaipanPrefs.setFullYearView(context, value)
                "save_chart" -> PaipanPrefs.setSaveChart(context, value)
            }
        }
        onSaved(key)
    }

    // ---------------- 主题（委托 Appearance） ----------------
    private fun isThemeSelected(value: String): Boolean =
        com.afterow.sanyaoyi.Appearance.isDark(context) == (value == "dark")

    private fun setTheme(value: String) {
        com.afterow.sanyaoyi.Appearance.setMode(
            context.applicationContext,
            if (value == "dark") androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    // ---------------- 重置 ----------------
    private fun confirmReset() {
        val tv = TextView(context).apply {
            text = "将偏好设置恢复为默认值？真太阳时地区不会被清除。"
            textSize = 14f
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            setPadding(dp(24), dp(12), dp(24), dp(4))
        }
        AlertDialog.Builder(context)
            .setView(tv)
            .setNegativeButton("取消", null)
            .setPositiveButton("恢复") { _: android.content.DialogInterface, _: Int ->
                PaipanPrefs.reset(context)
                onSaved("reset")
                renderTabs()
                renderContent()
                android.widget.Toast.makeText(context, "已恢复默认偏好", android.widget.Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
