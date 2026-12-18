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
    private val binding get() = requireNotNull(_binding) { "AiResultSheet 的 binding 仅在视图生命周期内可用" }

    private lateinit var systemPrompt: String
    private lateinit var userPrompt: String
    private var title: String = "AI 解读"
    /** 非空时启用版本选择（[AiPrompts.KIND_GUA] / [AiPrompts.KIND_BAZI]），空则用传入的原始 system */
    private var kind: String = ""

    /** 测试注入：让 AI 请求在指定 dispatcher 上同步执行，便于断言 */
    var requestDispatcher: CoroutineDispatcher? = null

    companion object {
        const val TAG = "AiResultSheet"

        fun open(
            activity: androidx.fragment.app.FragmentActivity,
            title: String,
            systemPrompt: String,
            userPrompt: String,
            kind: String = ""
        ): AiResultSheet = AiResultSheet().apply {
            this.title = title
            this.systemPrompt = systemPrompt
            this.userPrompt = userPrompt
            this.kind = kind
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
        val ctx = requireContext()
        if (kind.isNotBlank()) {
            // 若设置了功能类型，先选本次版本，再发起流式请求
            AiVersionPicker.show(ctx, kind, userPrompt) { versionId, versionName ->
                val resolved = com.afterow.sanyaoyi.data.AiPrompts.resolve(
                    ctx.applicationContext, kind, versionId
                )
                startStream(resolved.system, versionName)
            }
        } else {
            startStream(systemPrompt, "")
        }
    }

    /** 真正发起流式请求；versionName 仅用于标题展示（可空） */
    private fun startStream(system: String, versionName: String) {
        showLoading()
        if (versionName.isNotBlank()) binding.aiTitle.text = "$title · $versionName"
        val cfg = AiConfig.get(requireContext().applicationContext)
        val dispatcher = requestDispatcher ?: Dispatchers.IO
        binding.aiResultText.text = ""
        val throttle = StreamThrottle { full ->
            if (isAdded) {
                binding.aiResultText.text =
                    com.afterow.sanyaoyi.data.AiPrompts.formatAnswer(full)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(dispatcher) {
                runCatching {
                    AiClient.chatStream(cfg, system, userPrompt) { chunk -> throttle.append(chunk) }
                }
            }
            if (!isAdded) return@launch
            // 主线程落地最终全文，供 showResult 与复制按钮使用
            val finalText = throttle.finish()
            result.fold(
                onSuccess = { showResult(finalText) },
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
        binding.aiResultText.text = com.afterow.sanyaoyi.data.AiPrompts.formatAnswer(text)
    }

    private fun showError(message: String, showRetry: Boolean) {
        binding.aiLoading.visibility = View.GONE
        binding.aiResultScroll.visibility = View.GONE
        binding.aiCopy.visibility = View.GONE
        binding.aiErrorBox.visibility = View.VISIBLE
        binding.aiErrorText.text = message
        binding.aiRetry.visibility = if (showRetry) View.VISIBLE else View.GONE
    }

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
