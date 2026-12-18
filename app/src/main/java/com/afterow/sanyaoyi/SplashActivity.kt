package com.afterow.sanyaoyi

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // 不再人为等待固定 300ms：启动图由 windowBackground 在进程启动期间展示，
        // 这里等内容首帧绘制完成后立即跳转，避免拖慢冷启动。
        // 用 decorView.post 保证启动图至少绘制一帧，不会一闪而过。
        window.decorView.post {
            if (!isFinishing && !isDestroyed) {
                startActivity(Intent(this, HomeActivity::class.java))
                finish()
            }
        }
    }
}
