package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.data.AiClient
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.databinding.ActivityAiSettingsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** AI 解读设置：自带 API Key / 端点 / 模型，支持测试连通性。 */
class AiSettingsActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent = Intent(context, AiSettingsActivity::class.java)
    }

    private lateinit var binding: ActivityAiSettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAiSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.aiSettingsRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val cfg = AiConfig.get(this)
        binding.aiBaseUrl.setText(cfg.baseUrl)
        binding.aiModel.setText(cfg.model)
        binding.aiApiKey.setText(cfg.apiKey)

        binding.aiBackButton.setOnClickListener { finish() }
        binding.aiSaveButton.setOnClickListener { save() }
        binding.aiTestButton.setOnClickListener { test() }
    }

    private fun collectConfig(): AiConfig.Config = AiConfig.Config(
        apiKey = binding.aiApiKey.text?.toString().orEmpty(),
        baseUrl = binding.aiBaseUrl.text?.toString().orEmpty(),
        model = binding.aiModel.text?.toString().orEmpty()
    )

    private fun save() {
        val cfg = collectConfig()
        if (!cfg.isValid) {
            binding.aiStatus.text = "请填写 API Key（端点与模型留空将使用默认值）"
            return
        }
        AiConfig.save(this, cfg.apiKey, cfg.baseUrl, cfg.model)
        binding.aiStatus.text = "已保存。密钥：${AiConfig.get(this).maskedKey}\n端点：${AiConfig.get(this).normalizedBaseUrl}/v1/chat/completions"
        Toast.makeText(this, "配置已保存", Toast.LENGTH_SHORT).show()
    }

    private fun test() {
        val cfg = collectConfig()
        if (!cfg.isValid) {
            binding.aiStatus.text = "请先填写 API Key"
            return
        }
        // 测试用当前输入（未保存也能测）；先落盘以便 AiClient 使用同一份配置
        AiConfig.save(this, cfg.apiKey, cfg.baseUrl, cfg.model)
        binding.aiStatus.text = "正在测试连接…"
        binding.aiTestButton.isEnabled = false
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { AiClient.testConnection(cfg) } }
            binding.aiTestButton.isEnabled = true
            r.fold(
                onSuccess = {
                    binding.aiStatus.text = "✓ 连接成功，Key 与端点可用。"
                },
                onFailure = { e ->
                    binding.aiStatus.text = "✗ ${e.message ?: "连接失败"}"
                }
            )
        }
    }
}
