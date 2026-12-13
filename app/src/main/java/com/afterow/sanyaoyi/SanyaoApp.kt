package com.afterow.sanyaoyi

import android.app.Application
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.ShiShen

class SanyaoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppColors.init(this)
        Appearance.applySaved(this)
        ShenSha.loadDescriptions(this)
        ShiShen.load(this)
    }
}
