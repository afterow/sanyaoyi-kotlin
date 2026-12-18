package com.afterow.sanyaoyi

import android.app.Application
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.ShiShen
import com.afterow.sanyaoyi.utils.NineYaoPoems

class SanyaoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppColors.init(this)
        Appearance.applySaved(this)
        // 释义 JSON 改为首次访问时懒加载，避免冷启动时同步解析 assets 拖慢启动
        ShenSha.init(this)
        ShiShen.init(this)
        NineYaoPoems.init(this)
    }
}
