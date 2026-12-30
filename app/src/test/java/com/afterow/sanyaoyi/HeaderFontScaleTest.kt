package com.afterow.sanyaoyi

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import com.afterow.sanyaoyi.utils.HeroCardText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * 排盘页节气卡：系统字号调大时日期不能压到右侧四柱上。
 *
 * 卡高固定 150dp，左边时间/日期、右边两行四柱。系统字号 2.0 倍时，
 * 老布局里日期会一路顶进四柱（用户反馈的「时间文字挡一起」）；
 * 现在左边块吃剩余宽度、日期单行省略，卡面字号再钳到 [HeroCardText.MAX_SCALE] 倍，
 * 两条都在这用例里钉住。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = SanyaoApp::class, qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class HeaderFontScaleTest {

    private val app = ApplicationProvider.getApplicationContext<Context>()

    /** 造一个把系统字号设成 [fontScale] 倍的主题上下文，等价于用户在系统设置里把字体调大 */
    private fun themedContext(fontScale: Float): ContextThemeWrapper {
        val config = Configuration(app.resources.configuration).apply { this.fontScale = fontScale }
        return ContextThemeWrapper(app.createConfigurationContext(config), R.style.Theme_Sanyaoyi_Paper)
    }

    /** 按真实页头填一遍文案，并套用与生产代码同一套字号钳制 */
    private fun inflateHeader(ctx: Context): View {
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_divination, null)
        val time = root.findViewById<TextView>(R.id.timeText)
        val date = root.findViewById<TextView>(R.id.gregorianDateTextView)
        val lunar = root.findViewById<TextView>(R.id.lunarDateTextView)
        val stem = root.findViewById<TextView>(R.id.stemRowText)
        val branch = root.findViewById<TextView>(R.id.branchRowText)
        // 与 DivinationActivity.applyHeaderType() 的钳制一一对应
        HeroCardText.cap(time, 22f)
        HeroCardText.cap(date, 13f)
        HeroCardText.cap(lunar, 12f)
        HeroCardText.cap(root.findViewById(R.id.termNameText), 15f)
        HeroCardText.cap(root.findViewById(R.id.termDayText), 11f)
        HeroCardText.cap(stem, 17f)
        HeroCardText.cap(branch, 17f)
        // 用户截图里的最长组合：两位数日期 + 三位数星期 + 五个字的农历
        time.text = "00:00"
        date.text = "2026年12月30日  星期三"
        lunar.text = "农历十一月廿二"
        stem.text = "丙  庚  戊  壬"
        branch.text = "午  子  寅  子"
        return root
    }

    private fun measure(root: View, ctx: Context) {
        val width = dp(ctx, 411)      // w411dp 屏宽
        val height = dp(ctx, 914)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, width, height)
    }

    private fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()

    @Test
    fun `卡片字号最多放大到一点一五倍`() {
        assertEquals(HeroCardText.MAX_SCALE, HeroCardText.scale(2.0f), 0.001f)
        assertEquals(1.0f, HeroCardText.scale(1.0f), 0.001f)
        assertEquals(HeroCardText.MIN_SCALE, HeroCardText.scale(0.5f), 0.001f)
    }

    @Test
    fun `字号两倍时日期不越界压到四柱`() {
        listOf(1.0f, 1.6f, 2.0f).forEach { scale ->
            val ctx = themedContext(scale)
            val root = inflateHeader(ctx)
            measure(root, ctx)

            val date = root.findViewById<TextView>(R.id.gregorianDateTextView)
            val left = root.findViewById<View>(R.id.termInfoBlock)
            val pillar = root.findViewById<View>(R.id.pillarBlock)
            assertTrue(
                "fontScale=$scale：日期块右边界 ${left.right} 越过了四柱左边界 ${pillar.left}",
                left.right <= pillar.left
            )
            // 日期没有被省略成「2026年12月…」：完整文字仍然排得下
            assertEquals(0, date.layout?.getEllipsisCount(0) ?: 0)
            assertEquals("2026年12月30日  星期三", date.text.toString())
            // 日期与农历都收在卡片内
            val card = root.findViewById<View>(R.id.scrollView1)
            assertTrue("fontScale=$scale：日期超出卡片", date.right <= card.width)
        }
    }

    @Test
    fun `放大字号的节气卡样张`() {
        listOf(1.0f, 2.0f).forEach { scale ->
            val ctx = themedContext(scale)
            val root = inflateHeader(ctx)
            measure(root, ctx)
            val card = root.findViewById<View>(R.id.scrollView1)
            val bitmap = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
            card.draw(Canvas(bitmap))
            Shots.write(bitmap, if (scale > 1.5f) "70_header_font_2x" else "70_header_font_1x")
            bitmap.recycle()
        }
    }

    /**
     * 首页四柱卡是同一类构图（左时间日期、右四柱），字号放大时同样不能互相压住。
     */
    @Test
    fun `首页四柱卡字号两倍时日期也不压四柱`() {
        listOf(1.0f, 2.0f).forEach { scale ->
            val ctx = themedContext(scale)
            val root = LayoutInflater.from(ctx).inflate(R.layout.fragment_home_tab, null)
            val time = root.findViewById<TextView>(R.id.timeTextView)
            val date = root.findViewById<TextView>(R.id.dateTextView)
            time.text = "00:00"
            date.text = "2026-12-30  星期三"
            HeroCardText.cap(time, 34f)
            HeroCardText.cap(date, 13f)
            listOf(
                R.id.niangan, R.id.yuegan, R.id.rigan, R.id.shigan,
                R.id.nianzhi, R.id.yuezhi, R.id.rizhi, R.id.shizhi
            ).forEach { HeroCardText.cap(root.findViewById(it), 18f) }
            // 四根柱子按「丙午 庚子 戊寅 壬子」填一遍，空字格量不出真实宽度
            listOf(
                R.id.niangan to "丙", R.id.yuegan to "庚", R.id.rigan to "戊", R.id.shigan to "壬",
                R.id.nianzhi to "午", R.id.yuezhi to "子", R.id.rizhi to "寅", R.id.shizhi to "子"
            ).forEach { (id, char) -> root.findViewById<TextView>(id).text = char }

            val height = dp(ctx, 914)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(dp(ctx, 411), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, dp(ctx, 411), height)

            // 底部信息行：第 0 个是时间日期列，第 1 个是四柱列
            val row = date.parent.parent as ViewGroup
            val left = row.getChildAt(0)
            val pillar = row.getChildAt(1)
            assertTrue(
                "fontScale=$scale：日期右边界 ${left.right} 越过了四柱左边界 ${pillar.left}",
                left.right <= pillar.left
            )
            assertEquals(0, date.layout?.getEllipsisCount(0) ?: 0)

            val card = root.findViewById<View>(R.id.baziHeader)
            val bitmap = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
            card.draw(Canvas(bitmap))
            Shots.write(bitmap, if (scale > 1.5f) "71_home_card_2x" else "71_home_card_1x")
            bitmap.recycle()
        }
    }

    /**
     * 「显示星期」开关真的落到页头上：关掉只有年月日，打开带回星期。
     */
    @Test
    fun `关掉显示星期后页头日期只留年月日`() {
        fun headerDate(): String {
            val intent = DivinationActivity.createIntent(
                app,
                lines = listOf(1, 0, 1),
                changingLines = listOf(1),
                dateTime = LocalDateTime.of(2026, 12, 30, 0, 0),
                jiuyaoCodes = listOf(5, 6, 4)
            )
            val activity = Robolectric.buildActivity(DivinationActivity::class.java, intent).setup().get()
            val text = activity.findViewById<TextView>(R.id.gregorianDateTextView).text.toString()
            activity.finish()
            return text
        }

        PaipanPrefs.setHeaderWeekday(app, true)
        assertEquals("2026年12月30日  星期三", headerDate())

        PaipanPrefs.setHeaderWeekday(app, false)
        assertEquals("2026年12月30日", headerDate())

        // 还原默认值，别把偏好留给同类的其它用例
        PaipanPrefs.setHeaderWeekday(app, true)
    }
}
