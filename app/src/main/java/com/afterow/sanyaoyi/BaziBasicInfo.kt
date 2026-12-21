package com.afterow.sanyaoyi

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.bazi.FlowLayout
import com.afterow.sanyaoyi.bazi.NatalChartView
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.SolarCorrection
import com.tyme.enums.Gender
import java.util.Locale
import androidx.core.content.edit

/**
 * 基本信息面板：天体图与图例、对照表（含出生地切换）、五行个数与旺衰、命中神煞总览。
 *
 * 从 BaziActivity 拆出：宿主只在页面重建时调 [build]，面板内部的构建不回头碰 Activity 的其它私有状态。
 */
internal class BaziBasicInfo(private val host: BaziActivity) {

    fun build() {
        val panel = host.binding.basicInfoPanel
        panel.removeAllViews()

        // 数据已在 computeAll 中算好，此处只做绘制
        // 天体图：节气按「冬至 0°」基准（tyme4j term.index 即冬至起），并带出农历月与闰月标记
        val lunarDayObj = host.solarTime.lunarHour.lunarDay
        val lunarMonthObj = lunarDayObj.lunarMonth
        val chartView = NatalChartView(host).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(330)
            )
            setData(
                host.eightChar.day.earthBranch.name,
                host.eightChar.year.earthBranch.name,
                host.solarTime.term.index,
                lunarDayObj.day,
                lunarMonthObj.name,
                lunarMonthObj.month < 0
            )
        }
        panel.addView(chartView)

        // 文字锚点：公历 · 农历 · 年柱 · 日支，固定不随环旋转
        panel.addView(TextView(host).apply {
            text = String.format(
                Locale.CHINA,
                "%d.%02d.%02d · %s%s · %s年 · 日支%s",
                host.chartTime.year, host.chartTime.monthValue, host.chartTime.dayOfMonth,
                lunarMonthObj.name, lunarDayObj.name,
                host.eightChar.year.name, host.eightChar.day.earthBranch.name
            )
            textSize = 11.5f
            setTextColor(host.baziInk2())
            letterSpacing = 0.02f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(2))
        })

        // 可折叠图例条：方向、统一记号与时间尺度
        val legendHead = TextView(host).apply {
            text = "图例 ▾　逆时针为正 · 年支 12 年/圈 · 节气 1 年/圈 · 日盘 1 日/格"
            textSize = 10f
            setTextColor(host.baziInk3())
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(8))
            isClickable = true
        }
        val legendBody = TextView(host).apply {
            text = "外环年支　约 12 年/圈　每 30° ≈ 1 年　立春换年\n" +
                "中环节气　1 年/圈　每 15° ≈ 15 天　节气交接时刻更新\n" +
                "偏移日盘　1 日/格　子时换日\n" +
                "月相小弧　约 29.5 天/圈　每日更新\n" +
                "起点帽＝每环起点（立春 45°）；外扩双圈＝当前项；节气与岁星为文化示意模型"
            textSize = 10f
            setTextColor(host.baziInk3())
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(2), 0, dp(10))
            visibility = View.GONE
        }
        legendHead.setOnClickListener {
            val show = legendBody.visibility != View.VISIBLE
            legendBody.visibility = if (show) View.VISIBLE else View.GONE
            legendHead.text = if (show) {
                "图例 ▴　逆时针为正 · 年支 12 年/圈 · 节气 1 年/圈 · 日盘 1 日/格"
            } else {
                "图例 ▾　逆时针为正 · 年支 12 年/圈 · 节气 1 年/圈 · 日盘 1 日/格"
            }
        }
        panel.addView(legendHead)
        panel.addView(legendBody)

        val lunarHour = host.solarTime.lunarHour
        val isMale = host.gender == Gender.MAN
        // 星宿：按农历日查二十八宿，index 每 7 宿为一象（东苍龙/北玄武/西白虎/南朱雀），与问真一致
        val star = lunarDayObj.getTwentyEightStar()
        val starSymbol = when (star.index / 7) {
            0 -> "东方苍龙"
            1 -> "北方玄武"
            2 -> "西方白虎"
            else -> "南方朱雀"
        }
        val starText = "${star.name}宿 $starSymbol"
        // 空亡：年柱旬空 + 日柱旬空（问真基本信息展示两者）
        val voidText = host.eightChar.year.extraEarthBranches.joinToString("") { it.name } +
            " " + host.eightChar.day.extraEarthBranches.joinToString("") { it.name }
        val rows: List<Pair<String, CharSequence>> = listOf(
            "性别" to (if (isMale) "男（乾造）" else "女（坤造）"),
            "公历" to String.format(
                Locale.CHINA,
                "%d年%d月%d日 %02d:%02d",
                host.birthTime.year, host.birthTime.monthValue, host.birthTime.dayOfMonth,
                host.birthTime.hour, host.birthTime.minute
            ),
            "农历" to lunarHour.toString(),
            "出生地" to host.locationName,
            "真太阳时" to (host.longitude?.let { lon ->
                String.format(
                    Locale.CHINA,
                    "%02d:%02d:%02d（%+.0f 分钟）",
                    host.chartTime.hour, host.chartTime.minute, host.chartTime.second,
                    SolarCorrection.offsetMinutes(host.birthTime, lon)
                )
            } ?: "未校正（按北京时间）"),
            "生肖" to host.zodiacOf(host.eightChar.year.earthBranch.name),
            "星座" to host.constellationOf(host.birthTime.monthValue, host.birthTime.dayOfMonth),
            "星宿" to starText,
            "年龄" to host.ageText(),
            "节气" to host.buildTermText(),
            "四柱" to listOf(host.eightChar.year, host.eightChar.month, host.eightChar.day, host.eightChar.hour)
                .joinToString(" ") { it.name },
            "胎息" to host.coloredSign(host.eightChar.fetalBreath),
            "胎元" to host.coloredSign(host.eightChar.fetalOrigin),
            "空亡" to voidText,
            "命宫" to host.coloredSign(host.eightChar.ownSign),
            "身宫" to host.coloredSign(host.eightChar.bodySign)
        )
        rows.forEach { (label, value) ->
            val row = LinearLayout(host).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(34)
            }
            row.addView(TextView(host).apply {
                text = label
                textSize = 12f
                setTextColor(host.baziInk3())
                layoutParams = LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            row.addView(TextView(host).apply {
                text = value
                textSize = 13f
                setTextColor(host.baziInk())
            })
            if (label == "出生地") {
                row.addView(TextView(host).apply {
                    text = "选择 ›"
                    textSize = 12f
                    setTextColor(host.baziGreen())
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    )
                })
                row.setOnClickListener { chooseCity() }
            }
            panel.addView(row)
        }

        panel.addView(View(host).apply {
            setBackgroundColor(host.baziSep())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            ).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
        })
        panel.addView(TextView(host).apply {
            text = "五行个数"
            textSize = 12f
            setTextColor(host.baziInk3())
        })

        val dayStem = host.eightChar.day.heavenStem
        val elements = mutableListOf<String>()
        listOf(host.eightChar.year, host.eightChar.month, host.eightChar.day, host.eightChar.hour).forEach {
            elements += it.heavenStem.element.name
            elements += it.earthBranch.element.name
        }
        val order = listOf("木", "火", "土", "金", "水")
        val max = order.maxOf { element -> elements.count { it == element } }.coerceAtLeast(1)
        order.forEach { element ->
            val count = elements.count { it == element }
            val row = LinearLayout(host).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(28)
                )
            }
            row.addView(TextView(host).apply {
                text = element
                textSize = 12f
                setTextColor(host.elementColor(element))
                layoutParams = LinearLayout.LayoutParams(dp(22), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            val barBox = LinearLayout(host).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            barBox.addView(View(host).apply {
                setBackgroundColor(host.elementColor(element))
                layoutParams = LinearLayout.LayoutParams(0, dp(9), count.toFloat().coerceAtLeast(0.15f))
            })
            barBox.addView(View(host).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(9), (max - count).toFloat())
            })
            row.addView(barBox)
            row.addView(TextView(host).apply {
                text = if (count == 0) "缺" else "$count 个"
                textSize = 11f
                setTextColor(host.baziInk3())
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            panel.addView(row)
        }
        // 五行旺衰：当令者旺、我生者相、生我者休、克我者囚、我克者死
        val monthElement = host.eightChar.month.earthBranch.element.name
        val generates = mapOf("木" to "火", "火" to "土", "土" to "金", "金" to "水", "水" to "木")
        val controls = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")
        val wangShuai = SpannableStringBuilder()
        order.forEachIndexed { index, element ->
            if (index > 0) wangShuai.append("　")
            val state = when {
                element == monthElement -> "旺"
                generates[monthElement] == element -> "相"
                generates[element] == monthElement -> "休"
                controls[element] == monthElement -> "囚"
                else -> "死"
            }
            val start = wangShuai.length
            wangShuai.append("$element$state")
            wangShuai.setSpan(
                ForegroundColorSpan(host.elementColor(element)), start, wangShuai.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // 排盘配置「旺相休囚死」开关控制此行是否显示
        if (PaipanPrefs.major(host, "prosperity_decline")) {
            panel.addView(TextView(host).apply {
                text = wangShuai
                textSize = 12f
                setTextColor(host.baziInk2())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            })
        }

        panel.addView(TextView(host).apply {
            text = "日主 ${dayStem.name}${dayStem.element.name}"
            textSize = 12f
            setTextColor(host.baziInk2())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        })

        // 命中神煞总览：吉神与凶煞分组，点开看释义
        val allShenSha = ShenSha.calculate(host.eightChar, host.gender == Gender.MAN).flatten().distinct()
        if (allShenSha.isNotEmpty()) {
            panel.addView(View(host).apply {
                setBackgroundColor(host.baziSep())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
                ).apply {
                    topMargin = dp(12)
                    bottomMargin = dp(10)
                }
            })
            val ji = allShenSha.filter { ShenSha.kindOf(it) == "吉神" }
            val xiong = allShenSha.filter { ShenSha.kindOf(it) == "凶煞" }
            val neutral = allShenSha.filter { ShenSha.kindOf(it) == "中性" }

            fun addGroup(title: String, names: List<String>, color: Int) {
                if (names.isEmpty()) return
                panel.addView(TextView(host).apply {
                    text = "$title ${names.size}"
                    textSize = 12f
                    setTextColor(host.baziInk3())
                })
                val flow = FlowLayout(host).apply {
                    horizontalGap = dp(12)
                    verticalGap = dp(5)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }
                names.forEach { name ->
                    flow.addView(TextView(host).apply {
                        text = name
                        textSize = 12f
                        setTextColor(color)
                        setPadding(0, dp(2), 0, dp(2))
                        setOnClickListener { host.showShenShaDialog(name) }
                    })
                }
                panel.addView(flow)
            }

            addGroup("吉神", ji, host.baziRed())
            addGroup("凶煞", xiong, host.baziInk2())
            addGroup("中性", neutral, AppColors.c(R.color.c_8d6e2f))
            panel.addView(TextView(host).apply {
                text = "点此查看全部释义 ›"
                textSize = 12f
                setTextColor(host.baziGreen())
                setPadding(0, dp(8), 0, 0)
                setOnClickListener { host.showShenShaListDialog(allShenSha) }
            })
        }
        host.infoPanelBuilt = true
    }

    /** 出生地选择：直接落到 ViewModel 与本地偏好，改完整页重绘 */
    private fun chooseCity() {
        val names = mutableListOf("不校正（北京时间）")
        names += SolarCorrection.cities.map { it.first }
        val checked = names.indexOf(host.locationName).coerceAtLeast(0)
        AlertDialog.Builder(host)
            .setTitle("出生地")
            .setSingleChoiceItems(names.toTypedArray(), checked) { dialog, which ->
                if (which == 0) {
                    host.locationName = names[0]
                    host.longitude = null
                } else {
                    val city = SolarCorrection.cities[which - 1]
                    host.locationName = city.first
                    host.longitude = city.second
                }
                host.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE).edit {
                    putString(KEY_CITY, host.locationName)
                    putString(KEY_LONGITUDE, host.longitude?.toString())
                }
                dialog.dismiss()
                host.render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun dp(v: Int): Int = (v * host.resources.displayMetrics.density).toInt()

    private companion object {
        const val PREF_NAME = "bazi"
        const val KEY_CITY = "city"
        const val KEY_LONGITUDE = "longitude"
    }
}
