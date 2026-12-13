package com.afterow.sanyaoyi

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.databinding.ActivityMainBinding
import com.afterow.sanyaoyi.tabs.HexagramTabFragment
import com.afterow.sanyaoyi.tabs.HomeTabFragment
import com.afterow.sanyaoyi.tabs.RecordsTabFragment

/**
 * 主界面容器：底部导航切换「首页 / 发现 / 我的」
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 顶栏与底栏避开状态栏、导航栏
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    show(HomeTabFragment())
                    true
                }

                R.id.nav_hexagram -> {
                    show(HexagramTabFragment())
                    true
                }

                R.id.nav_profile -> {
                    show(RecordsTabFragment())
                    true
                }

                else -> false
            }
        }

        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.nav_home
        }
    }

    private fun show(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}