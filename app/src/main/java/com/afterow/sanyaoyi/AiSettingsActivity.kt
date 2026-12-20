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
import com.afterow.sanyaoyi.data.AiPrompts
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
        binding.aiFetchModelsButton.setOnClickListener { fetchModels() }

        setupPromptSection(
            AiPrompts.KIND_GUA,
            binding.guaVersionSpinner,
            binding.guaPromptEdit,
            binding.guaPromptSave,
            binding.guaPromptReset,
            binding.guaPromptStatus
        )
        setupPromptSection(
            AiPrompts.KIND_BAZI,
            binding.baziVersionSpinner,
            binding.baziPromptEdit,
            binding.baziPromptSave,
            binding.baziPromptReset,
            binding.baziPromptStatus
        )
    }

    /**
     * 初始化某一类提示词分区：Spinner 填充内置版本，切换版本时加载其自定义内容（无则展示内置文本），
     * "保存此版本"写入覆盖值并设为默认，"恢复内置"清除覆盖。
     */
    private fun setupPromptSection(
        kind: String,
        spinner: android.widget.Spinner,
        edit: android.widget.EditText,
        saveButton: View,
        resetButton: View,
        status: android.widget.TextView
    ) {
        val versions = AiPrompts.builtInVersions(kind)
        val labels = versions.map { "${it.name} · ${it.id}" }
        val adapter = android.widget.ArrayAdapter(
            this, android.R.layout.simple_spinner_item, labels
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        spinner.adapter = adapter

        val defaultId = AiConfig.getVersionId(this, kind) ?: AiPrompts.defaultVersion(kind).id
        val startIndex = versions.indexOfFirst { it.id == defaultId }.coerceAtLeast(0)
        spinner.setSelection(startIndex)
        fun loadInto(v: AiPrompts.PromptVersion) {
            val custom = AiConfig.getCustomPrompt(this, kind, v.id)
            edit.setText(if (custom.isNullOrBlank()) v.system else custom)
            status.text = if (custom.isNullOrBlank()) "当前显示内置提示词，可修改后保存" else "已使用你保存的自定义提示词"
        }
        loadInto(versions[startIndex])

        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, pos: Int, id: Long) {
                loadInto(versions[pos])
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }

        saveButton.setOnClickListener {
            val v = versions[spinner.selectedItemPosition]
            val text = edit.text?.toString().orEmpty()
            if (text.isBlank()) {
                status.text = "提示词不能为空"
                return@setOnClickListener
            }
            AiConfig.saveCustomPrompt(this, kind, v.id, text)
            AiConfig.saveVersionId(this, kind, v.id)
            status.text = "✓ 已保存「${v.name}」设为默认，并更新其内容"
        }
        resetButton.setOnClickListener {
            val v = versions[spinner.selectedItemPosition]
            AiConfig.clearCustomPrompt(this, kind, v.id)
            edit.setText(v.system)
            status.text = "✓ 已恢复「${v.name}」的内置提示词"
        }
    }

    /** 从服务端 /v1/models 拉取模型列表，成功则显示下拉供选择，选中回填到手填框 */
    private fun fetchModels() {
        val cfg = collectConfig()
        if (cfg.apiKey.isBlank() || cfg.baseUrl.isBlank()) {
            binding.aiStatus.text = "请先填写接口地址与 API Key，再获取模型列表"
            return
        }
        binding.aiStatus.text = "正在获取模型列表…"
        binding.aiFetchModelsButton.isEnabled = false
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { AiClient.fetchModels(cfg) } }
            binding.aiFetchModelsButton.isEnabled = true
            r.fold(
                onSuccess = { models ->
                    if (models.isEmpty()) {
                        binding.aiModelSpinner.visibility = View.GONE
                        binding.aiStatus.text = "服务端未返回模型，请检查端点，或直接在上方手填模型名。"
                    } else {
                        val adapter = android.widget.ArrayAdapter(
                            this@AiSettingsActivity,
                            android.R.layout.simple_spinner_item,
                            models
                        ).apply {
                            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                        }
                        binding.aiModelSpinner.adapter = adapter
                        binding.aiModelSpinner.visibility = View.VISIBLE
                        // 若当前手填的模型在列表里，选中它
                        val current = binding.aiModel.text?.toString().orEmpty()
                        val idx = models.indexOf(current)
                        if (idx >= 0) binding.aiModelSpinner.setSelection(idx)
                        binding.aiModelSpinner.onItemSelectedListener =
                            object : android.widget.AdapterView.OnItemSelectedListener {
                                override fun onItemSelected(
                                    parent: android.widget.AdapterView<*>?, view: View?,
                                    position: Int, id: Long
                                ) {
                                    binding.aiModel.setText(models[position], android.widget.TextView.BufferType.EDITABLE)
                                }
                                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                            }
                        binding.aiStatus.text = "✓ 获取到 ${models.size} 个模型，可在下拉中选择，也可继续手填。"
                    }
                },
                onFailure = { e ->
                    binding.aiModelSpinner.visibility = View.GONE
                    binding.aiStatus.text = "✗ ${e.message ?: "获取失败"}（可在上方手填模型名）"
                }
            )
        }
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
        val saved = AiConfig.get(this)
        val plain = saved.normalizedBaseUrl.startsWith("http://", ignoreCase = true)
        val hint = if (plain) {
            "\n⚠ 该端点走 http 明文：API Key 与提问内容会以明文经过网络，除本机/可信内网外建议改用 https。"
        } else {
            ""
        }
        binding.aiStatus.text =
            "已保存。密钥：${saved.maskedKey}\n端点：${saved.normalizedBaseUrl}/v1/chat/completions$hint"
        Toast.makeText(this, if (plain) "已保存（明文端点，注意密钥泄露风险）" else "配置已保存", Toast.LENGTH_SHORT).show()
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
