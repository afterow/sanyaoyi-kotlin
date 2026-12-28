package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.VerificationBoard
import com.afterow.sanyaoyi.data.VerificationBoard.Bucket
import com.afterow.sanyaoyi.databinding.ActivityVerificationBoardBinding
import com.afterow.sanyaoyi.widgets.RateBarView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应验看板：把卦例按「起卦方式 / 时辰 / 本卦」分组，看自己在什么条件下判得准。
 *
 * 统计口径全部来自 [VerificationBoard]（纯逻辑、有单测），这里只做排版：
 * - 总览：只算已给出结论的卦例，部分应验单独计数不折半；
 * - 分组：每行一条比例条，右侧「应验/已结论 · 百分比」，没有结论的显示破折号；
 * - 本卦榜：样本少于 3 条不上榜，避免「1 卦 100%」这种噪声排名。
 */
class VerificationBoardActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, VerificationBoardActivity::class.java)
    }

    private lateinit var binding: ActivityVerificationBoardBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVerificationBoardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        binding.backButton.setOnClickListener { finish() }

        val appContext = applicationContext
        lifecycleScope.launch {
            val records = withContext(Dispatchers.IO) {
                runCatching { AppDatabase.get(appContext).recordDao().getAll() }.getOrDefault(emptyList())
            }
            render(records)
        }
    }

    internal fun render(records: List<DivinationRecord>) {
        val content = binding.boardContent
        content.removeAllViews()

        if (records.isEmpty()) {
            content.addView(card("还没有卦例") {
                addView(bodyText("起一卦后在卦例里记下应验结果，这里就会按起卦方式、时辰和本卦分组统计。"))
            })
            return
        }

        val overall = VerificationBoard.overall(records)
        content.addView(summaryCard(overall, records.size))
        content.addView(sectionCard("按起卦方式", "哪种起卦在你手里更准", VerificationBoard.bySource(records)))
        content.addView(sectionCard("按时辰", "子时到亥时，哪些时辰的应验更集中", VerificationBoard.byHourBranch(records)))

        val hexagrams = VerificationBoard.byHexagram(records)
        if (hexagrams.isEmpty()) {
            content.addView(card("本卦应验榜") {
                addView(bodyText("已给出结论的卦象还不够 3 条，多验证几卦后再来看榜。"))
            })
        } else {
            content.addView(sectionCard("本卦应验榜", "至少 3 条已结论才上榜", hexagrams))
        }
    }

    // ---------------- 排版 ----------------

    /** 总览卡：大号应验率 + 三色计数 + 待验证提示 */
    private fun summaryCard(overall: Bucket, total: Int): View = card(null) {
        val title = TextView(this@VerificationBoardActivity).apply {
            text = "应验率"
            textSize = 15f
            setTextColor(AppColors.c(R.color.app_text_2))
        }
        addView(title)

        val rate = TextView(this@VerificationBoardActivity).apply {
            text = overall.rateText
            textSize = 46f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(AppColors.c(R.color.app_accent))
            setPadding(0, dp(2), 0, 0)
        }
        addView(rate)

        addView(bodyText("只统计已给出结论的 ${overall.concluded} 卦；部分应验单独计数，不折半计入应验").apply {
            setPadding(0, dp(2), 0, dp(10))
        })

        val counts = LinearLayout(this@VerificationBoardActivity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        counts.addView(countChip("应验 ${overall.yes}", R.color.verify_yes_stroke), weight())
        counts.addView(countChip("部分 ${overall.part}", R.color.verify_orange_text), weight())
        counts.addView(countChip("未应验 ${overall.no}", R.color.verify_no_stroke), weight())
        addView(counts)

        addView(bodyText("共 $total 条卦例，其中 ${overall.pending} 条待验证").apply {
            setPadding(0, dp(10), 0, 0)
        })
    }

    private fun sectionCard(title: String, hint: String, buckets: List<Bucket>): View = card(title) {
        addView(bodyText(hint).apply { setPadding(0, dp(2), 0, dp(8)) })
        buckets.forEach { addView(bucketRow(it)) }
    }

    private fun bucketRow(bucket: Bucket): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        row.addView(TextView(this).apply {
            text = bucket.label
            textSize = 14f
            setTextColor(AppColors.c(R.color.app_text))
            width = dp(88)
        })
        row.addView(RateBarView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(8), 1f).apply {
                marginEnd = dp(10)
                gravity = Gravity.CENTER_VERTICAL
            }
            setFraction(bucket.rate)
        })
        row.addView(TextView(this).apply {
            text = "${bucket.yes}/${bucket.concluded} · ${bucket.rateText}"
            textSize = 12f
            setTextColor(AppColors.c(R.color.app_text_3))
            gravity = Gravity.END
            minWidth = dp(84)
        })
        return row
    }

    private fun countChip(text: String, colorRes: Int): View = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(AppColors.c(colorRes))
    }

    private fun weight(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    /** 白卡片容器；title 为 null 时不加标题 */
    private fun card(title: String?, build: LinearLayout.() -> Unit): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = androidx.core.content.ContextCompat.getDrawable(this@VerificationBoardActivity, R.drawable.card_white)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        if (title != null) {
            box.addView(TextView(this).apply {
                text = title
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(AppColors.c(R.color.app_text))
                setPadding(0, 0, 0, dp(4))
            })
        }
        box.build()
        return box
    }

    private fun bodyText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(AppColors.c(R.color.app_text_3))
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    internal fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
