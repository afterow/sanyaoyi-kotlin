package com.afterow.sanyaoyi

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import java.time.LocalDateTime
import kotlin.random.Random


/**
 * 启动页：短暂停留后跳 [HomeActivity] 并结束自己。
 *
 * 这里不做预热或数据加载，冷启动的初始化都在 [SanyaoApp] 里完成；
 * 用户看到的是启动图标那一小段时间，避免首帧闪白。
 *
 * 启动图是十二张同版式、只有对句不同的成品图，每句取自《系辞》或产品自有文案，
 * 每次冷启动随机取一张，并记住上一次用过的序号，避免连续两次撞句。
 *
 * 长按图标的快捷方式也统一从这里进：看清求页上的 [EXTRA_SHORTCUT]，直接落到目标页，
 * 中间仍显示那一小段启动图，用户不会看到多闪一下的白屏。
 */
@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        findViewById<View>(R.id.splash_root).setBackgroundResource(pickSplash())

        // 短暂展示启动页后跳到目标页：默认主页，带快捷方式标记时直达对应功能
        Handler(Looper.getMainLooper()).postDelayed({
            startActivities(nextIntents())
            finish() // 关闭SplashActivity
        }, SHOW_DURATION_MS)
    }

    /**
     * 快捷方式只传一个字符串标记，认不出来就退回主页，不会白屏或停在启动图。
     * 从快捷方式进功能页时把首页一并垫在下面（同一任务栈），
     * 这样在功能页按返回或点左上角箭头都回到首页，而不是直接退出到桌面。
     */
    private fun nextIntents(): Array<Intent> {
        val key = intent?.getStringExtra(EXTRA_SHORTCUT)?.trim().orEmpty()
        val home = Intent(this, HomeActivity::class.java)
        return when (key) {
            SHORTCUT_TIME -> arrayOf(home, Intent(this, TimeScheduleActivity::class.java))
            SHORTCUT_BAZI -> arrayOf(home, BaziActivity.createIntent(this, LocalDateTime.now()))
            else -> arrayOf(home)
        }
    }

    /** 随机取一张启动图，排除上一次用过的那张；首次启动没有历史时纯随机。 */
    private fun pickSplash(): Int {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val last = prefs.getInt(KEY_LAST, -1)
        var index = Random.nextInt(SPLASHES.size)
        if (last in SPLASHES.indices && index == last) {
            // 在除 last 之外的 size-1 张里等概率重挑一张
            index = (last + 1 + Random.nextInt(SPLASHES.size - 1)) % SPLASHES.size
        }
        prefs.edit().putInt(KEY_LAST, index).apply()
        return SPLASHES[index]
    }

    private companion object {
        const val SHOW_DURATION_MS = 500L

        /** 与 res/xml/shortcuts.xml 里的 extra 键值一一对应 */
        const val EXTRA_SHORTCUT = "sanyao_shortcut"
        const val SHORTCUT_TIME = "time"
        const val SHORTCUT_BAZI = "bazi"
        const val PREFS_NAME = "splash_prefs"
        const val KEY_LAST = "last_index"

        /** 启动图依次对应：在天成象/在地成形、刚柔相推/变在其中、八卦成列/象在其中…… */
        val SPLASHES = intArrayOf(
            R.drawable.splash_01, // 在天成象 在地成形
            R.drawable.splash_02, // 刚柔相推 变在其中
            R.drawable.splash_03, // 八卦成列 象在其中
            R.drawable.splash_04, // 参伍以变 错综其数
            R.drawable.splash_05, // 变动不居 周流六虚
            R.drawable.splash_06, // 原始要终 以为质也
            R.drawable.splash_07, // 精义入神 以致用也
            R.drawable.splash_08, // 三爻成阵 九爻成章
            R.drawable.splash_09, // 三才列阵 九爻成章
            R.drawable.splash_10, // 爻分阴阳 卦定吉凶
            R.drawable.splash_11, // 一念起卦 万象归爻
            R.drawable.splash_12, // 观象于天 取法于地
        )
    }
}
