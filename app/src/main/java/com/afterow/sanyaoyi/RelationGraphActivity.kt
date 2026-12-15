package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.utils.BaziTextUtils
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.GanZhiRelation

/**
 * 独立「干支关系图」页面。
 *
 * 从专业细盘神煞下方的入口按钮进入，把当前盘的全部列（胎命身+四柱+流运）
 * 横向铺开，天干关系画在上方、地支关系画在下方，可点类型按钮显隐关系。
 *
 * 连线直接复用表格主表同一个 [RelationDrawable]（门形折线 + 空心徽章 +
 * 半合虚线 + 生箭头），保证与细盘里的线完全一致——不再是另一套拱形画法。
 */
class RelationGraphActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_CYCLES = "cycles"     // 每列干支，如 甲子
        private const val EXTRA_HEADERS = "headers"   // 每列列头，如 年柱

        fun createIntent(context: Context, cycles: List<String>, headers: List<String>): Intent =
            Intent(context, RelationGraphActivity::class.java).apply {
                putExtra(EXTRA_CYCLES, ArrayList(cycles))
                putExtra(EXTRA_HEADERS, ArrayList(headers))
            }
    }

    private lateinit var cycles: List<String>
    private lateinit var headers: List<String>
    private var dark = false
    private lateinit var ui: BaziUiRenderer
    private var visibleKinds: Set<String> = RelationDrawable.ALL_KINDS

    private lateinit var graphHost: LinearLayout     // 承载列头+干支行的容器
    private lateinit var btnRow: LinearLayout

    private val kinds = listOf("合", "冲", "刑", "害", "克", "生")

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = BaziUiRenderer(this)
        dark = Appearance.isDark(this)
        cycles = intent.getStringArrayListExtra(EXTRA_CYCLES) ?: arrayListOf()
        headers = intent.getStringArrayListExtra(EXTRA_HEADERS) ?: arrayListOf()

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppColors.c(R.color.bazi_bg))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        setContentView(root)

        root.addView(buildTopBar())
        btnRow = buildButtonRow()
        root.addView(btnRow)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isFillViewport = true
        }
        graphHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12.dp(), 12.dp(), 12.dp(), 20.dp())
        }
        scroll.addView(graphHost)
        root.addView(scroll)

        refreshButtons()
        buildGraph()
    }

    /** 顶部标题栏：返回 + 标题 + 副标题 */
    private fun buildTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp(), 6.dp(), 12.dp(), 6.dp())
            minimumHeight = 48.dp()
        }
        val back = TextView(this).apply {
            text = "‹"
            textSize = 30f
            setTextColor(ui.baziInk())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(40.dp(), 40.dp())
            isClickable = true
            setOnClickListener { finish() }
            contentDescription = "返回"
        }
        bar.addView(back)
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titles.addView(TextView(this).apply {
            text = "干支关系图"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ui.baziInk())
        })
        titles.addView(TextView(this).apply {
            text = "天干关系朝上 · 地支关系朝下 · 点类型可显隐"
            textSize = 10f
            setTextColor(ui.baziInk3())
            setPadding(0, 2.dp(), 0, 0)
        })
        bar.addView(titles)
        bar.addView(View(this).apply {
            setBackgroundColor(ui.baziSep())
            layoutParams = LinearLayout.LayoutParams(1.dp(), 28.dp())
        })
        return bar
    }

    /** 一排类型按钮：合冲刑害克生，点击切换显隐 */
    private fun buildButtonRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12.dp(), 4.dp(), 12.dp(), 8.dp())
        }
        kinds.forEachIndexed { i, kind ->
            val tv = TextView(this).apply {
                text = kind
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(kindColor(kind))
                layoutParams = LinearLayout.LayoutParams(0, 34.dp(), 1f).apply {
                    if (i > 0) leftMargin = 5.dp()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 7.dp().toFloat()
                    setColor(if (dark) 0xFF2A2B2F.toInt() else 0xFFF5F2EB.toInt())
                    setStroke(1.dp(), kindColor(kind))
                }
                isClickable = true
                setOnClickListener {
                    visibleKinds = if (kind in visibleKinds) visibleKinds - kind else visibleKinds + kind
                    refreshButtons()
                    buildGraph()
                }
                tag = kind
            }
            row.addView(tv)
        }
        return row
    }

    private fun refreshButtons() {
        for (i in 0 until btnRow.childCount) {
            val tv = btnRow.getChildAt(i) as TextView
            val on = (tv.tag as String) in visibleKinds
            tv.alpha = if (on) 1f else 0.38f
            tv.setTypeface(tv.typeface, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun kindColor(kind: String): Int = when (kind) {
        "合" -> if (dark) 0xFF95B19C.toInt() else 0xFF5F8768.toInt()
        "冲" -> if (dark) 0xFF9AA6AE.toInt() else 0xFF6E7C85.toInt()
        "刑" -> if (dark) 0xFFC2A0A8.toInt() else 0xFF9C6E7E.toInt()
        "害" -> if (dark) 0xFFA99BB2.toInt() else 0xFF7E6E8C.toInt()
        "克" -> if (dark) 0xFFC99A92.toInt() else 0xFF9C5B4F.toInt()
        else -> if (dark) 0xFF93A8BC.toInt() else 0xFF5E7994.toInt()  // 生
    }

    /** 构建/重建关系图：列头 + 天干行（线上）+ 地支行（线下） */
    private fun buildGraph() {
        graphHost.removeAllViews()
        if (cycles.isEmpty()) {
            graphHost.addView(TextView(this).apply {
                text = "暂无排盘数据"
                textSize = 13f
                setTextColor(ui.baziInk2())
                gravity = Gravity.CENTER
                setPadding(0, 40.dp(), 0, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
            return
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10.dp(), 12.dp(), 10.dp(), 16.dp())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10.dp().toFloat()
                setColor(AppColors.c(R.color.bazi_card))
                setStroke(1.dp(), ui.baziSep())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val stems = cycles.map { it.getOrNull(0)?.toString() ?: "" }
        val branches = cycles.map { it.getOrNull(1)?.toString() ?: "" }
        val links = GanZhiRelation.linksFor(cycles, allPairs = true, includeSheng = true)

        // 列头行
        card.addView(buildTextRow(
            headers.ifEmpty { List(cycles.size) { "" } },
            baziInk3Color(), 9.5f, bold = false, relationDrawable = null, above = true
        ))
        card.addView(divider())

        // 天干行：关系线在上方
        val stemDrawable = RelationDrawable(
            cycles.size, 40.dp(), links.stemLinks,
            resources.displayMetrics.density, above = true, dark = dark,
            visibleKinds = visibleKinds
        )
        card.addView(buildTextRow(
            stems, baziGoldColor(), 21f, bold = true,
            relationDrawable = stemDrawable, above = true
        ) { i -> stemColor(stems[i]) })

        // 地支行：关系线在下方
        val branchDrawable = RelationDrawable(
            cycles.size, 40.dp(), links.branchLinks,
            resources.displayMetrics.density, above = false, dark = dark,
            visibleKinds = visibleKinds
        )
        card.addView(buildTextRow(
            branches, baziGoldColor(), 21f, bold = true,
            relationDrawable = branchDrawable, above = false
        ) { i -> branchColor(branches[i]) })

        graphHost.addView(card)
        graphHost.addView(TextView(this).apply {
            text = "连线颜色：克·赭红　冲·青灰　刑·绛灰　害·灰紫　合·苔绿　生·黛蓝"
            textSize = 10f
            setTextColor(ui.baziInk3())
            gravity = Gravity.CENTER
            setPadding(0, 14.dp(), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })
    }

    /** 一行等宽文字（首列为 40dp 标签位），可挂 RelationDrawable 作为背景 */
    private fun buildTextRow(
        values: List<String>,
        color: Int,
        textSize: Float,
        bold: Boolean,
        relationDrawable: RelationDrawable?,
        above: Boolean,
        colorAt: ((Int) -> Int)? = null
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = 30.dp()
            if (relationDrawable != null) {
                val pad = relationDrawable.requiredPaddingPx()
                if (above) setPadding(0, pad, 0, 0) else setPadding(0, 0, 0, pad)
                background = relationDrawable
            }
        }
        row.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(40.dp(), 1)
        })
        values.forEachIndexed { i, value ->
            row.addView(TextView(this).apply {
                text = value
                this.textSize = textSize
                gravity = Gravity.CENTER
                setTextColor(colorAt?.invoke(i) ?: color)
                if (bold) setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            })
        }
        return row
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(ui.baziSep())
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()
        ).apply { topMargin = 4.dp(); bottomMargin = 4.dp() }
    }

    private fun baziInk3Color(): Int = AppColors.c(R.color.bazi_ink3)
    private fun baziGoldColor(): Int = AppColors.c(R.color.bazi_gold)

    private fun stemColor(s: String): Int = ElementColors.of(when (s) {
        "甲", "乙" -> "木"; "丙", "丁" -> "火"; "戊", "己" -> "土"
        "庚", "辛" -> "金"; "壬", "癸" -> "水"; else -> ""
    }, dark)

    private fun branchColor(b: String): Int = ElementColors.of(BaziTextUtils.branchElement(b), dark)
}
