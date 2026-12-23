package com.afterow.sanyaoyi

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.databinding.ActivityMainBinding
import com.afterow.sanyaoyi.tabs.BooksTabFragment
import com.afterow.sanyaoyi.tabs.HomeTabFragment
import com.afterow.sanyaoyi.tabs.RecordsTabFragment
import com.afterow.sanyaoyi.update.UpdateManager
import com.afterow.sanyaoyi.update.UpdatePrefs
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 主界面容器：底部导航切换「排盘 / 学堂 / 我的」。
 *
 * 每次进程内首次进到主界面时静默检查一次更新：查到新版本就弹 [UpdateSheet]，
 * 「忽略此版本」与同一版本 24 小时内不再打扰的规则在 [UpdatePrefs] 里统一判断。
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    /** 进程内只做一次启动检查，回到前台不再重复请求 */
    private var launchCheckStarted = false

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

                R.id.nav_school -> {
                    show(BooksTabFragment())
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

    override fun onResume() {
        super.onResume()
        if (launchCheckStarted) return
        launchCheckStarted = true
        if (!UpdateManager.autoCheckAllowed()) return
        if (!UpdatePrefs.canAutoCheckNow(this)) return
        lifecycleScope.launch {
            // 让首帧与切换动画先走完，检查更新不跟界面抢时间
            delay(900)
            when (val result = UpdateManager.check(this@HomeActivity)) {
                is UpdateManager.Check.Newer -> {
                    UpdatePrefs.markChecked(this@HomeActivity)
                    if (UpdatePrefs.shouldPrompt(this@HomeActivity, result.info.version)) {
                        UpdatePrefs.markPrompted(this@HomeActivity, result.info.version)
                        UpdateSheet.open(this@HomeActivity, result.info)
                    }
                }

                else -> UpdatePrefs.markChecked(this@HomeActivity)
            }
        }
    }

    private fun show(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}