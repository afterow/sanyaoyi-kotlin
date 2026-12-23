package com.afterow.sanyaoyi

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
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
 * [com.afterow.sanyaoyi.widgets.PaipanStageView] 用 Canvas 绘制爻、卦、九宫与十二宫。
 * 动效只服务「状态变化」：切步、重播、换卦、换肤；首帧直接呈现真实状态。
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
        binding.paipanSubtitle.text = PaipanDemoBuilder.SYSTEM_SUBTITLES[system]
        binding.paipanBack.setOnClickListener { finish() }
        binding.paipanPrev.setOnClickListener { goPrev() }
        binding.paipanNext.setOnClickListener { goNext() }
        binding.paipanRand.setOnClickListener { randomize() }
        binding.paipanReplay.setOnClickListener { replayStep() }
        binding.paipanTheme.setOnClickListener { toggleThemeBar() }
        binding.paipanStage.setOnClickListener { replayStep() }

        pressFx(binding.paipanPrev)
        pressFx(binding.paipanNext)
        pressFx(binding.paipanReplay)
        pressFx(binding.paipanTheme)

        applyPalette()
        buildThemeBar()
        rebuild(resetStep = true)
        // 首次布局前 paipanRoot.width 为 0，布局完成后补齐进度条宽度
        binding.paipanRoot.post { updateRailProgress(animate = false) }
    }

    private fun applyPalette() {
        binding.paipanStage.apply {
            ink = attrColor(R.attr.appText)
            ink2 = attrColor(R.attr.appText2)
            ink3 = attrColor(R.attr.appText3)
            line = attrColor(R.attr.appSep)
            accent = attrColor(R.attr.appAccent)
            // 顺逆 / 吉凶用主题自带的语义色，六套主题各自适配
            ni = attrColor(R.attr.baziRed)
            shun = attrColor(R.attr.baziGreen)
            card = Color.TRANSPARENT
            surface = attrColor(R.attr.appSurface)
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

    /** 主题色板：每个 chip 直接预览该主题真实的底色 / 文字 / 强调色 */
    private fun buildThemeBar() {
        val dp = resources.displayMetrics.density
        val list = binding.paipanThemeList
        list.removeAllViews()
        AppTheme.values().forEach { t ->
            val chip = TextView(this)
            chip.text = t.label
            chip.textSize = 11f
            chip.letterSpacing = 0.03f
            chip.gravity = Gravity.CENTER
            chip.minimumHeight = (32 * dp).toInt()
            chip.setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), 0)
            val bg = ThemeManager.colorOf(this, t, R.attr.appSurface)
            val fg = ThemeManager.colorOf(this, t, R.attr.appText)
            val ac = ThemeManager.colorOf(this, t, R.attr.appAccent)
            chip.setTextColor(fg)
            chip.background = GradientDrawable().apply {
                cornerRadius = 16 * dp
                setColor(bg)
                setStroke(if (t == ThemeManager.current(this@PaipanDemoActivity)) (1.4 * dp).toInt() else (1 * dp).toInt(), ac)
            }
            chip.isClickable = true
            chip.setOnClickListener {
                if (t == ThemeManager.current(this)) {
                    binding.paipanThemeBar.visibility = View.GONE
                    return@setOnClickListener
                }
                ThemeManager.set(this, t)
                recreate()
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = (8 * dp).toInt()
            list.addView(chip, lp)
        }
    }

    private fun toggleThemeBar() {
        val bar = binding.paipanThemeBar
        if (bar.visibility == View.VISIBLE) {
            bar.visibility = View.GONE
            return
        }
        buildThemeBar()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            bar.visibility = View.VISIBLE
            return
        }
        val dp = resources.displayMetrics.density
        bar.visibility = View.VISIBLE
        bar.alpha = 0f
        bar.translationY = -6 * dp
        bar.animate().alpha(1f).translationY(0f).setDuration(180)
            .setInterpolator(DecelerateInterpolator(1.5f)).start()
    }

    private fun rebuild(resetStep: Boolean) {
        demo = PaipanDemoBuilder.build(system, x1, x2, x3)
        if (resetStep) step = 0
        binding.paipanStage.setDemo(demo)
        binding.paipanStage.setStep(step, animate = false)
        renderRail(animateProgress = false)
        renderStep(animate = false)
    }

    private fun replayStep() {
        binding.paipanStage.replay()
        renderStep(animate = true)
        if (ValueAnimator.areAnimatorsEnabled()) {
            binding.paipanReplay.animate().rotationBy(360f).setDuration(360).start()
        }
    }

    private fun randomize() {
        x1 = 1 + Random.nextInt(8)
        x2 = 1 + Random.nextInt(8)
        x3 = 1 + Random.nextInt(8)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            rebuild(resetStep = true)
            return
        }
        val stage = binding.paipanStage
        stage.animate().alpha(0.3f).scaleX(0.96f).scaleY(0.96f)
            .setDuration(120).withEndAction {
                rebuild(resetStep = true)
                stage.alpha = 1f
                stage.scaleX = 0.97f
                stage.scaleY = 0.97f
                stage.animate().scaleX(1f).scaleY(1f).setDuration(200)
                    .setInterpolator(DecelerateInterpolator(1.5f)).start()
            }.start()
    }

    /** 主次按钮的按压反馈：同帧给回应，松手轻回弹；减少动效时直接跳过缩放 */
    private fun pressFx(v: View) {
        v.setOnTouchListener { view, e ->
            if (!view.isEnabled || !ValueAnimator.areAnimatorsEnabled()) {
                return@setOnTouchListener false
            }
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90).start()

                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
    }

    private fun goTo(target: Int, dir: Int) {
        if (target == step || target < 0 || target > demo.steps.lastIndex) return
        step = target
        binding.paipanStage.setStep(step, animate = true, dir = dir)
        renderRail(animateProgress = true)
        renderStep(animate = true, dir = dir)
    }

    private fun goNext() {
        if (step < demo.steps.lastIndex) goTo(step + 1, 1) else finish()
    }

    private fun goPrev() {
        if (step > 0) goTo(step - 1, -1)
    }

    /** 步骤轨：当前步胶囊化 + 细进度条，点按直接跳步，当前步自动滚入可视区 */
    private fun renderRail(animateProgress: Boolean) {
        val rail = binding.paipanRail
        rail.removeAllViews()
        val dp = resources.displayMetrics.density
        val accent = attrColor(R.attr.appAccent)
        val ink3 = attrColor(R.attr.appText3)
        val sep = attrColor(R.attr.appSep)
        val dotSize = (6 * dp).toInt()
        var activeItem: LinearLayout? = null

        demo.steps.forEachIndexed { i, s ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.HORIZONTAL
            item.gravity = Gravity.CENTER_VERTICAL
            item.minimumHeight = (38 * dp).toInt()
            if (i == step) activeItem = item

            val current = i == step
            val reached = i <= step
            val padH = (7 * dp).toInt()
            val padV = (5 * dp).toInt()
            item.setPadding(padH, padV, padH, padV)
            if (current) {
                item.background = GradientDrawable().apply {
                    cornerRadius = 15 * dp
                    setColor(ColorUtils.setAlphaComponent(accent, 26))
                    setStroke((1 * dp).toInt(), ColorUtils.setAlphaComponent(accent, 80))
                }
            } else {
                item.background = GradientDrawable().apply {
                    cornerRadius = 15 * dp
                    setColor(Color.TRANSPARENT)
                }
            }

            val dot = View(this)
            dot.background = GradientDrawable().apply {
                cornerRadius = dotSize / 2f
                if (reached) {
                    setColor(if (current) accent else ColorUtils.setAlphaComponent(accent, 170))
                } else {
                    setColor(Color.TRANSPARENT)
                    setStroke((1 * dp).toInt(), ink3)
                }
            }
            item.addView(dot, dotSize, dotSize)

            val label = TextView(this)
            label.text = s.name
            label.textSize = if (current) 11.5f else 10.5f
            label.letterSpacing = 0.04f
            label.setTextColor(if (current) accent else if (reached) attrColor(R.attr.appText2) else ink3)
            label.setPadding((5 * dp).toInt(), 0, 0, 0)
            label.setTypeface(null, if (current) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            item.addView(label)

            item.isClickable = true
            item.setOnClickListener {
                val dir = if (i > step) 1 else -1
                goTo(i, dir)
            }
            rail.addView(
                item,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            if (i < demo.steps.lastIndex) {
                val line = View(this)
                line.layoutParams = LinearLayout.LayoutParams((12 * dp).toInt(), (1 * dp).toInt()).apply {
                    marginStart = (4 * dp).toInt()
                    marginEnd = (4 * dp).toInt()
                }
                line.setBackgroundColor(if (i < step) accent else sep)
                line.alpha = if (i < step) 0.75f else 0.55f
                rail.addView(line)
            }
        }

        updateRailProgress(animateProgress)
        activeItem?.let { target ->
            binding.paipanRailScroll.post {
                val center = (target.left + target.width / 2f - binding.paipanRailScroll.width / 2f).toInt()
                val targetScroll = center.coerceAtLeast(0)
                if (animateProgress && ValueAnimator.areAnimatorsEnabled()) {
                    binding.paipanRailScroll.smoothScrollTo(targetScroll, 0)
                } else {
                    binding.paipanRailScroll.scrollTo(targetScroll, 0)
                }
            }
        }
    }

    private fun updateRailProgress(animate: Boolean) {
        val v = binding.paipanRailProgress
        val full = ((v.parent as? View)?.width ?: 0).coerceAtLeast(1)
        val target = (full * (step + 1) / demo.steps.size).toInt()
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            v.layoutParams = v.layoutParams.apply { width = target }
            return
        }
        val from = v.layoutParams.width
        ValueAnimator.ofInt(from, target).apply {
            duration = 240
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                v.layoutParams = v.layoutParams.apply { width = it.animatedValue as Int }
            }
        }.start()
    }

    /** 演算面板：分层排版 + 逐行入场 */
    private fun renderStep(animate: Boolean, dir: Int = 1) {
        val current = demo.steps[step]
        binding.paipanCalcTitle.text = current.title
        binding.paipanCalcCount.text = "${step + 1}/${demo.steps.size}"

        val body = binding.paipanCalcBody
        body.removeAllViews()
        val dp = resources.displayMetrics.density
        val play = animate && ValueAnimator.areAnimatorsEnabled()
        current.lines.forEachIndexed { i, line ->
            val v = lineView(line, i)
            if (i > 0) {
                v.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * dp).toInt() }
            }
            body.addView(v)
            if (play) {
                v.alpha = 0f
                v.translationY = dir * 6 * dp
                v.animate().alpha(1f).translationY(0f)
                    .setStartDelay(minOf(i, 6) * 45L).setDuration(200)
                    .setInterpolator(DecelerateInterpolator(1.5f)).start()
            }
        }
        binding.paipanCalcTip.text = current.tip
        if (play) {
            binding.paipanCalcTip.alpha = 0f
            binding.paipanCalcTip.animate().alpha(1f)
                .setStartDelay(minOf(current.lines.size, 6) * 45L).setDuration(200).start()
        } else {
            binding.paipanCalcTip.alpha = 1f
        }
        binding.paipanCalcScroll.scrollTo(0, 0)

        binding.paipanNext.text = if (step == demo.steps.lastIndex) "完成" else "下一步 ›"
        binding.paipanPrev.isEnabled = step > 0
        binding.paipanPrev.alpha = if (step == 0) 0.35f else 1f
    }

    /** 演算行：左侧两位序号做编辑式推演条目，结论行再叠主题色左边条 + 淡底 */
    private fun lineView(line: DemoLine, index: Int): View {
        val dp = resources.displayMetrics.density
        val accent = attrColor(R.attr.appAccent)
        val tv = TextView(this)
        tv.text = line.text
        tv.textSize = when (line.tone) {
            Tone.STRONG -> 12.5f
            Tone.FAINT -> 11f
            else -> 12f
        }
        tv.letterSpacing = 0.02f
        tv.setLineSpacing(3f * dp, 1f)
        tv.setTextColor(
            when (line.tone) {
                Tone.STRONG -> attrColor(R.attr.appText)
                Tone.FAINT -> attrColor(R.attr.appText3)
                else -> attrColor(R.attr.appText2)
            }
        )
        val vPad = (3 * dp).toInt()
        val body: View = if (line.tone == Tone.STRONG) {
            val wrap = LinearLayout(this)
            wrap.orientation = LinearLayout.HORIZONTAL
            wrap.gravity = Gravity.CENTER_VERTICAL
            wrap.background = GradientDrawable().apply {
                setColor(ColorUtils.setAlphaComponent(accent, 18))
                cornerRadius = 4 * dp
            }
            val bar = View(this)
            bar.background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 1.5f * dp
            }
            wrap.addView(bar, (2.5 * dp).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
            tv.setPadding((8 * dp).toInt(), vPad, (8 * dp).toInt(), vPad)
            tv.setTypeface(null, android.graphics.Typeface.BOLD)
            wrap.addView(
                tv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            wrap
        } else {
            tv.setPadding(0, vPad, 0, vPad)
            tv
        }

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP
        val num = TextView(this)
        num.text = "%02d".format(index + 1)
        num.textSize = 9.5f
        num.letterSpacing = 0.04f
        num.setTextColor(ColorUtils.setAlphaComponent(attrColor(R.attr.appText3), 125))
        num.setPadding(0, (5 * dp).toInt(), (8 * dp).toInt(), 0)
        row.addView(num, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        row.addView(body, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }
}
