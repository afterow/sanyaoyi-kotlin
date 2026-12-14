package com.afterow.sanyaoyi.paipan

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.R

/**
 * 印章配置独立页面：自定义水墨分享图右下两枚朱砂闲章的文字。
 * 偏好存于 [PaipanPrefs]，水墨渲染器读取后绘制。
 */
class SealSettingsActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, SealSettingsActivity::class.java)
    }

    private lateinit var seal1Edit: EditText
    private lateinit var seal2Edit: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        delegate.localNightMode = androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        setContentView(R.layout.activity_seal_settings)

        val root = findViewById<View>(R.id.sealRoot)
        val baseTop = root.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.setPadding(v.paddingLeft, baseTop + top, v.paddingRight, v.paddingBottom)
            insets
        }

        seal1Edit = findViewById(R.id.seal1Edit)
        seal2Edit = findViewById(R.id.seal2Edit)
        seal1Edit.setText(PaipanPrefs.seal1(this))
        seal2Edit.setText(PaipanPrefs.seal2(this))

        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        findViewById<TextView>(R.id.resetSeals).setOnClickListener {
            seal1Edit.setText(PaipanPrefs.DEFAULT_SEAL_1)
            seal2Edit.setText(PaipanPrefs.DEFAULT_SEAL_2)
        }
        findViewById<TextView>(R.id.saveSeals).setOnClickListener {
            val s1 = seal1Edit.text?.toString()?.trim().orEmpty().ifBlank { PaipanPrefs.DEFAULT_SEAL_1 }
            val s2 = seal2Edit.text?.toString()?.trim().orEmpty().ifBlank { PaipanPrefs.DEFAULT_SEAL_2 }
            PaipanPrefs.setSeals(this, s1, s2)
            Toast.makeText(this, "印章已保存", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
