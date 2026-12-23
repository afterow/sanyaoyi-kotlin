package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.databinding.ActivityPaipanDemoBinding
import com.afterow.sanyaoyi.paipan.DemoLine
import com.afterow.sanyaoyi.paipan.PaipanDemo
import com.afterow.sanyaoyi.paipan.PaipanDemoBuilder
import com.afterow.sanyaoyi.paipan.Tone
import kotlin.random.Random

/**
 * 排盘过程示意：三爻、九爻、小成图各一个入口，一步一步演出怎么算出来的。
 *
 * 算法与页内排盘同一口径（[PaipanDemoBuilder]），舞台
 * [com.afterow.sanyaoyi.widgets.PaipanStageView] 用 Canvas 绘制爻、卦、九宫与十二宫，
 * 切换步骤时靠一条进度做过渡。
 */
class PaipanDemoActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_SYSTEM = "system"

        fun createIntent(context: Context, system: Int): Intent =
            Intent(context, PaipanDemoActivity::class.java)
                .putExtra(EXTRA_SYSTEM, system.coerceIn(0, 2))
    }

    private lateinit var binding: ActivityPaipanDemoBinding
    private var system = 0
    private var step = 0
    private var x1 = 7
    private var x2 = 3
    private var x3 = 5
    private lateinit var demo: PaipanDemo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPaipanDemoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.paipanRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        system = intent.getIntExtra(EXTRA_SYSTEM, 0).coerceIn(0, 2)
        binding.paipanTitle.text = PaipanDemoBuilder.SYSTEM_TITLES[system]
        binding.paipanBack.setOnClickListener { finish() }
        binding.paipanPrev.setOnClickListener { goPrev() }
        binding.paipanNext.setOnClickListener { goNext() }
        binding.paipanRand.setOnClickListener { randomize() }

        pressFx(binding.paipanPrev)
        pressFx(binding.paipanNext)

        applyPalette()
        rebuild(resetStep = true)

        // 进场：舞台与演算卡错开淡入，别让整页硬闪出来
        val dp = resources.displayMetrics.density
        binding.paipanStage.apply {
            alpha = 0f
            translationY = 10 * dp
            animate().alpha(1f).translationY(0f).setDuration(260).start()
        }
        binding.paipanCalcBody.apply {
            alpha = 0f
            translationY = 8 * dp
            animate().alpha(1f).translationY(0f).setStartDelay(90).setDuration(240).start()
        }
    }

    private fun applyPalette() {
        binding.paipanStage.apply {
            ink = attrColor(R.attr.appText)
            ink2 = attrColor(R.attr.appText2)
            ink3 = attrColor(R.attr.appText3)
            line = attrColor(R.attr.appSep)
            accent = attrColor(R.attr.appAccent)
            ni = attrColor(R.attr.appAccent)
            shun = attrColor(R.attr.appText2)
            card = Color.TRANSPARENT
        }
    }

    private fun attrColor(attr: Int): Int {
        val value = TypedValue()
        if (!theme.resolveAttribute(attr, value, true)) return Color.GRAY
        return if (value.resourceId != 0) {
            ContextCompat.getColor(this, value.resourceId)
        } else {
            value.data
        }
    }

    private fun rebuild(resetStep: Boolean) {
        demo = PaipanDemoBuilder.build(system, x1, x2, x3)
        if (resetStep) step = 0
        binding.paipanStage.setDemo(demo)
        binding.paipanStage.setStep(step, animate = false)
        renderRail()
        renderStep(animate = false)
    }

    private fun randomize() {
        x1 = 1 + Random.nextInt(8)
        x2 = 1 + Random.nextInt(8)
        x3 = 1 + Random.nextInt(8)
        val dp = resources.displayMetrics.density
        val stage = binding.paipanStage
        stage.animate().alpha(0.35f).translationY(-4 * dp).setDuration(110).withEndAction {
            rebuild(resetStep = true)
            stage.alpha = 1f
            stage.translationY = 4 * dp
            stage.animate().translationY(0f).setDuration(180).start()
        }.start()
    }

    /** 主次按钮的按压反馈：轻微回弹，比系统水波纹更贴合这版的克制风格 */
    private fun pressFx(v: android.view.View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.985f).scaleY(0.985f).setDuration(90).start()

                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
            }
            false
        }
    }

    private fun goNext() {
        if (step < demo.steps.lastIndex) {
            step++
            binding.paipanStage.setStep(step, animate = true)
            renderRail()
            renderStep(animate = true)
        } else {
            finish()
        }
    }

    private fun goPrev() {
        if (step > 0) {
            step--
            binding.paipanStage.setStep(step, animate = true)
            renderRail()
            renderStep(animate = true)
        }
    }

    /** 步骤轨：圆点 + 步骤名，点按直接跳步 */
    private fun renderRail() {
        val rail = binding.paipanRail
        rail.removeAllViews()
        val dp = resources.displayMetrics.density
        demo.steps.forEachIndexed { i, s ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.HORIZONTAL
            item.gravity = Gravity.CENTER_VERTICAL

            val dotSize = (i == step).let { if (it) (9 * dp).toInt() else (6 * dp).toInt() }
            val dot = View(this)
            val dotBg = GradientDrawable()
            dotBg.cornerRadius = dotSize / 2f
            val reached = i <= step
            if (i == step) {
                // 当前步：实心点 + 淡主题光圈，跟舞台里的强调同一套色
                dotBg.setColor(attrColor(R.attr.appAccent))
                dot.background = dotBg
                dot.elevation = 0f
            } else {
                dotBg.setColor(if (reached) attrColor(R.attr.appAccent) else Color.TRANSPARENT)
                if (!reached) dotBg.setStroke((1 * dp).toInt(), attrColor(R.attr.appText3))
                dot.background = dotBg
            }
            dot.alpha = if (reached) 1f else 0.7f

            val label = TextView(this)
            label.text = s.name
            label.textSize = if (i == step) 11.5f else 11f
            label.letterSpacing = 0.05f
            label.setTextColor(
                if (i == step) attrColor(R.attr.appText) else attrColor(R.attr.appText3)
            )
            label.setPadding((6 * dp).toInt(), 0, 0, 0)

            item.addView(dot, LinearLayout.LayoutParams(dotSize, dotSize))
            item.addView(label)

            item.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            item.isClickable = true
            item.setOnClickListener {
                if (i == step) return@setOnClickListener
                step = i
                binding.paipanStage.setStep(step, animate = true)
                renderRail()
                renderStep(animate = true)
            }
            rail.addView(item)

            if (i < demo.steps.lastIndex) {
                val line = View(this)
                val lineLp = LinearLayout.LayoutParams((18 * dp).toInt(), (1 * dp).toInt())
                lineLp.marginStart = (8 * dp).toInt()
                lineLp.marginEnd = (8 * dp).toInt()
                line.setBackgroundColor(attrColor(R.attr.appSep))
                line.alpha = if (i < step) 0.9f else 0.45f
                rail.addView(line, lineLp)
            }
        }
    }

    /** 演算面板：每行一个 TextView，按语气取色 */
    private fun renderStep(animate: Boolean) {
        val current = demo.steps[step]
        binding.paipanCalcTitle.text = "${current.title}　·　演算 ${step + 1}/${demo.steps.size}"

        val body = binding.paipanCalcBody
        body.removeAllViews()
        current.lines.forEach { body.addView(lineView(it)) }
        binding.paipanCalcTip.text = current.tip
        binding.paipanCalcScroll.scrollTo(0, 0)

        binding.paipanNext.text = if (step == demo.steps.lastIndex) "完成" else "下一步 ›"
        binding.paipanPrev.alpha = if (step == 0) 0.35f else 1f

        if (animate) {
            val dp = resources.displayMetrics.density
            body.alpha = 0f
            body.translationY = 8 * dp
            body.animate().alpha(1f).translationY(0f).setDuration(220).start()
        }
    }

    private fun lineView(line: DemoLine): TextView {
        val dp = resources.displayMetrics.density
        val tv = TextView(this)
        tv.text = line.text
        tv.textSize = 11.5f
        tv.letterSpacing = 0.02f
        tv.setLineSpacing(2 * dp, 1f)
        tv.setTextColor(
            when (line.tone) {
                Tone.STRONG -> attrColor(R.attr.appText)
                Tone.FAINT -> attrColor(R.attr.appText3)
                else -> attrColor(R.attr.appText2)
            }
        )
        if (line.tone == Tone.STRONG) {
            // 结论行淡底强调：主题色 8% 铺底，避免整行压住文字
            val bar = GradientDrawable()
            bar.setColor(ColorUtils.setAlphaComponent(attrColor(R.attr.appAccent), 18))
            tv.background = bar
            tv.setPadding((7 * dp).toInt(), (2 * dp).toInt(), (7 * dp).toInt(), (2 * dp).toInt())
        } else {
            tv.setPadding(0, (2 * dp).toInt(), 0, (2 * dp).toInt())
        }
        return tv
    }
}
