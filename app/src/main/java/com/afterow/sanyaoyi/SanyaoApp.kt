package com.afterow.sanyaoyi

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.ShiShen
import com.afterow.sanyaoyi.utils.NineYaoPoems
import com.afterow.sanyaoyi.utils.StartupTrace
import java.util.WeakHashMap

/**
 * Application 入口：启动顺序装配 + 全局主题皮肤的生命周期钩子。
 *
 * 冷启动按「深浅模式 → 颜色缓存 → 主题」依次初始化（见 [StartupTrace] 分段）；
 * 之后每个 Activity 创建时记下主题版本，回到前台发现版本变了就重建整页换肤。
 */
class SanyaoApp : Application() {
    /** 每个 Activity 实例创建时所处的主题版本；resume 时比对，变化则重建应用新主题 */
    private val activityRevisions = WeakHashMap<Activity, Int>()

    /** 冷启动首帧是否已上报，避免每次回到前台都重复 reportFullyDrawn */
    private var fullyDrawn = false

    override fun onCreate() {
        super.onCreate()
        // 先恢复深浅模式，再初始化带主题的颜色缓存
        StartupTrace.section("appearance") { Appearance.applySaved(this) }
        StartupTrace.section("colors") { AppColors.init(this) }
        StartupTrace.section("theme") { ThemeManager.applySaved(this) }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                applyTheme(activity)
                activityRevisions[activity] = ThemeManager.revision(activity)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

            override fun onActivityStarted(activity: Activity) {}

            override fun onActivityResumed(activity: Activity) {
                // 主题切换后返回已有页面：版本不一致则重建，确保整页（含 Fragment）换肤
                if (activity.isFinishing || activity.isDestroyed) return
                // 冷启动首个非闪屏页面画出第一帧后上报「完全可交互」，
                // adb logcat 里 AM_FullyDrawn 就是可比的启动耗时口径
                if (!fullyDrawn && activity !is SplashActivity) {
                    fullyDrawn = true
                    activity.window?.decorView?.post { activity.reportFullyDrawn() }
                }
                val created = activityRevisions[activity]
                val now = ThemeManager.revision(activity)
                if (created != null && created != now) {
                    activityRevisions[activity] = now
                    activity.recreate()
                }
            }

            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {
                activityRevisions.remove(activity)
            }

            private fun applyTheme(activity: Activity) {
                // Splash 保持自身启动主题；其余页面统一应用当前主题（含原 Paper 页面）
                if (activity is SplashActivity) return
                activity.setTheme(ThemeManager.styleRes(activity))
                AppColors.onThemeChanged(activity)
            }
        })
        // 释义 JSON 首次访问时才解析；这里只登记上下文，
        // 真正的解析放到后台线程预热，避免九爻页/八字详情首帧同步解析 assets 造成掉帧
        StartupTrace.section("desc-init") {
            ShenSha.init(this)
            ShiShen.init(this)
            NineYaoPoems.init(this)
            com.afterow.sanyaoyi.glossary.Glossary.init(this)
        }
        preloadDescriptions()
    }

    /**
     * 后台预热四份本地 JSON（九爻诗句 185K、神煞 28K、十神 11K、古籍术语索引 24K）。
     * 三者内部都是「已加载即返回」，预热与页面按需加载并发也只是重复解析一次，不会错乱。
     */
    private fun preloadDescriptions() {
        Thread({
            runCatching {
                ShiShen.load(this)
                ShenSha.loadDescriptions(this)
                NineYaoPoems.load(this)
                com.afterow.sanyaoyi.glossary.Glossary.load(this)
            }
        }, "desc-preload").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }
}
