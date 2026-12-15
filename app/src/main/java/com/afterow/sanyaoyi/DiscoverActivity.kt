package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.afterow.sanyaoyi.tabs.HexagramTabFragment

/** 六十四卦总览与节气历（原「发现」页，入口迁至「我的」） */
class DiscoverActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_container)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.containerFrame, HexagramTabFragment())
                .commit()
        }
    }

    companion object {
        fun createIntent(context: Context): Intent = Intent(context, DiscoverActivity::class.java)
    }
}
