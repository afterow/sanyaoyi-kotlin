package com.afterow.sanyaoyi

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.data.AiClient
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.data.AiException
import com.afterow.sanyaoyi.databinding.SheetAiResultBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AI 解读结果浮窗：统一的加载 / 结果 / 错误三态。
 *
 * 用法：[open] 传入 system/user 提示词，浮窗在后台发起请求并回填结果。
 * 无 Key 时不发起请求，引导去设置页。
 */
class AiResultSheet : BottomSheetDialogFragment() {

    private var _binding: SheetAiResultBinding? = null
    private val binding get() = _binding!!

    private lateinit var systemPrompt: String
    private lateinit var userPrompt: String
    private var title: String = "AI 解读"

    /** 测试注入：让 AI 请求在指定 dispatcher 上同步执行，便于断言 */
    var requestDispatcher: CoroutineDispatcher? = null

    companion object {
        const val TAG = "AiResultSheet"

        fun open(
            activity: androidx.fragment.app.FragmentActivity,
            title: String,
            systemPrompt: String,
            userPrompt: String
        ): AiResultSheet = AiResultSheet().apply {
            this.title = title
            this.systemPrompt = systemPrompt
            this.userPrompt = userPrompt
        }.also { it.show(activity.supportFragmentManager, TAG) }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: android.view.ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = SheetAiResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        // 占满宽度，贴合底部（沿用记录浮窗的一致性）
        dialog?.window?.setLayout(
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            android.view.WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.aiTitle.text = title
        binding.aiCopy.setOnClickListener { copyResult() }
        binding.aiRetry.setOnClickListener { runRequest() }

        val cfg = AiConfig.get(requireContext().applicationContext)
        if (!cfg.isValid) {
            showError("尚未配置 API Key，请先在「我的 → AI 解读设置」中填写。", showRetry = false)
            return
        }
        runRequest()
    }

    private fun runRequest() {
        showLoading()
        val cfg = AiConfig.get(requireContext().applicationContext)
        val dispatcher = requestDispatcher ?: Dispatchers.IO
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(dispatcher) {
                runCatching { AiClient.chat(cfg, systemPrompt, userPrompt) }
            }
            if (!isAdded) return@launch
            result.fold(
                onSuccess = { showResult(it) },
                onFailure = { e ->
                    val msg = if (e is AiException || e is IllegalArgumentException) e.message
                    else "解读失败：${e.message ?: "请稍后重试"}"
                    showError(msg ?: "解读失败，请重试", showRetry = true)
                }
            )
        }
    }

    private fun showLoading() {
        binding.aiLoading.visibility = View.VISIBLE
        binding.aiResultScroll.visibility = View.GONE
        binding.aiErrorBox.visibility = View.GONE
        binding.aiCopy.visibility = View.GONE
    }

    private fun showResult(text: String) {
        binding.aiLoading.visibility = View.GONE
        binding.aiErrorBox.visibility = View.GONE
        binding.aiResultScroll.visibility = View.VISIBLE
        binding.aiCopy.visibility = View.VISIBLE
        binding.aiResultText.text = formatAnswer(text)
    }

    private fun showError(message: String, showRetry: Boolean) {
        binding.aiLoading.visibility = View.GONE
        binding.aiResultScroll.visibility = View.GONE
        binding.aiCopy.visibility = View.GONE
        binding.aiErrorBox.visibility = View.VISIBLE
        binding.aiErrorText.text = message
        binding.aiRetry.visibility = if (showRetry) View.VISIBLE else View.GONE
    }

    /** 轻量格式化：把 markdown 的 # 小标题去掉井号，加粗符号去掉，便于纯 TextView 阅读 */
    private fun formatAnswer(raw: String): String = raw
        .lineSequence()
        .map { line ->
            line.trimStart()
                .removePrefix("### ").removePrefix("## ").removePrefix("# ")
                .replace("**", "")
        }
        .joinToString("\n")
        .trim()

    private fun copyResult() {
        val text = binding.aiResultText.text?.toString().orEmpty()
        if (text.isBlank()) return
        val cb = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("AI 解读", text))
        Toast.makeText(requireContext(), "已复制到剪贴板", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
