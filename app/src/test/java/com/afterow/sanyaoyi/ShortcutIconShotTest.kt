package com.afterow.sanyaoyi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.appcompat.content.res.AppCompatResources
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 长按菜单里的两个图标没有页面可截，直接把 drawable 画出来看：
 * 尺寸、底形、留白对不对，比在真机长按更省事。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class ShortcutIconShotTest {

    @Test
    fun shortcutIcons() {
        if (!Shots.accept("shortcut_icons")) return
        val context = ApplicationProvider.getApplicationContext<Context>()
        val density = context.resources.displayMetrics.density
        val iconSize = (108 * density).toInt()
        val pad = (24 * density).toInt()
        val label = (18 * density).toInt()

        val bmp = Bitmap.createBitmap(
            iconSize * 2 + pad * 3,
            iconSize + pad * 2 + label,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#F4F1EA"))

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 13 * density
        }

        listOf(
            R.drawable.ic_shortcut_time to "时间起卦",
            R.drawable.ic_shortcut_bazi to "八字排盘"
        ).forEachIndexed { index, (res, name) ->
            val left = pad + index * (iconSize + pad)
            val top = pad
            val drawable = requireNotNull(AppCompatResources.getDrawable(context, res))
            drawable.setBounds(left, top, left + iconSize, top + iconSize)
            drawable.draw(canvas)
            canvas.drawText(name, left.toFloat(), (top + iconSize + 16 * density), textPaint)
        }

        Shots.write(bmp, "shortcut_icons")
        bmp.recycle()
    }
}
