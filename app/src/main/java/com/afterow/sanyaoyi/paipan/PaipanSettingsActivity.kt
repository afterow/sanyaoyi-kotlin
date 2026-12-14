package com.afterow.sanyaoyi.paipan

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.R

/**
 * 排盘配置独立页面（原为「我的」页弹出的浮层，现改为整页）。
 *
 * 复用 [PaipanSheetController] 的视图与偏好读写逻辑，仅把承载容器从
 * AlertDialog 换成 Activity：整页纸色背景、顶部返回箭头、内容区占满剩余高度。
 * 主题沿用 [R.style.Theme_Sanyaoyi_Paper]（固定纸色，不随夜间反色），
 * 与真实八字排盘页视觉语言一致。
 */
class PaipanSettingsActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, PaipanSettingsActivity::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 配置页与八字页同理：固定浅色纸面，不随系统夜间模式反色
        delegate.localNightMode = androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO

        val controller = PaipanSheetController(this) {
            // 偏好变更已写入 PaipanPrefs，八字页 onResume 会自行刷新
        }
        val view = controller.buildPageView { finish() }

        // 让内容避开系统状态栏。注意必须用「初始 padding」作基准而不是 v.paddingTop 累加：
        // 浮窗/分屏切换回来时 insets 会再次分发，累加会让顶部空白越叠越大。
        val baseTopPadding = view.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.setPadding(
                v.paddingLeft, baseTopPadding + top, v.paddingRight, v.paddingBottom
            )
            insets
        }
        setContentView(view)
    }
}
