package com.afterow.sanyaoyi

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity


/**
 * 启动页：短暂停留后跳 [HomeActivity] 并结束自己。
 *
 * 这里不做预热或数据加载，冷启动的初始化都在 [SanyaoApp] 里完成；
 * 用户看到的是启动图标那一小段时间，避免首帧闪白。
 */
@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)


        // 短暂展示启动页后跳转到主页
        Handler(Looper.getMainLooper()).postDelayed({
            val intent = Intent(this, HomeActivity::class.java)
            startActivity(intent)
            finish() // 关闭SplashActivity
        }, 300)
    }
}