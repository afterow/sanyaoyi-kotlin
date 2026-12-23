package com.afterow.sanyaoyi

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.databinding.SheetUpdateBinding
import com.afterow.sanyaoyi.update.ApkVerify
import com.afterow.sanyaoyi.update.UpdateInfo
import com.afterow.sanyaoyi.update.UpdateManager
import com.afterow.sanyaoyi.update.UpdatePrefs
import com.afterow.sanyaoyi.update.UpdateRepo
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch
import java.io.File

/**
 * 更新弹层：展示新版本信息 → 下载（进度）→ 本地校验（摘要 + 签名）→ 拉起系统安装器。
 *
 * 校验通过前不会把文件交给安装器；未放开「安装未知应用」时先把 APK 记在
 * [UpdatePrefs] 里，用户从系统设置回来后自动接着装。
 */
class UpdateSheet : BottomSheetDialogFragment() {

    /** 弹层当前处于哪一步，界面文案与主按钮都跟着它变 */
    sealed interface State {
        data object Ready : State

        data class Downloading(val percent: Int) : State

        data object Verified : State

        data class Failed(val reason: String) : State

        data object NeedPermission : State
    }

    private var _binding: SheetUpdateBinding? = null
    private val binding get() = requireNotNull(_binding) { "UpdateSheet 的 binding 仅在视图生命周期内可用" }

    private lateinit var info: UpdateInfo

    private var state: State = State.Ready

    /** 已下载并通过校验的文件，安装时用 */
    private var apk: File? = null

    companion object {
        const val TAG = "UpdateSheet"

        fun open(activity: FragmentActivity, info: UpdateInfo): UpdateSheet =
            forPreview(info).also { it.show(activity.supportFragmentManager, TAG) }

        /** 只注入数据不弹窗：截图与单测自己决定什么时候 show */
        internal fun forPreview(info: UpdateInfo): UpdateSheet =
            UpdateSheet().apply { this.info = info }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = SheetUpdateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.updateTitle.text = "发现新版本"
        binding.updateVersion.text = "新版 ${info.version}"
        binding.updateMeta.text = buildString {
            append("当前 ").append(UpdateManager.versionName(requireContext()))
            append(" · 安装包 ").append(info.sizeText)
            append(" · 来自 ").append(sourceLabel(requireContext()))
        }
        binding.updateNotes.text = info.notes?.takeIf { it.isNotBlank() }
            ?: "这个版本没有附更新说明，装好后可在「更新日志」里看完整记录。"
        binding.updateStatus.visibility = View.GONE
        binding.updateProgressBox.visibility = View.GONE

        binding.updatePrimary.setOnClickListener { onPrimary() }
        binding.updateLater.setOnClickListener { dismiss() }
        binding.updateIgnore.setOnClickListener {
            UpdatePrefs.ignore(requireContext(), info.version)
            dismiss()
        }
        render(State.Ready)
    }

    override fun onResume() {
        super.onResume()
        // 用户可能刚从「安装未知应用」的系统设置回来：这时直接把已校验的文件交给安装器
        val pending = UpdatePrefs.pendingApk(requireContext())
        if (pending != null && UpdateManager.canInstall(requireContext())) {
            apk = pending
            render(State.Verified)
            if (UpdateManager.install(requireContext(), pending)) {
                UpdatePrefs.setPendingApk(requireContext(), null)
                dismissAllowingStateLoss()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // ---- 流程 ----

    private fun onPrimary() {
        when (state) {
            is State.Verified -> installNow()
            is State.NeedPermission -> UpdateManager.openInstallSettings(requireContext())
            is State.Downloading -> Unit
            is State.Ready, is State.Failed -> startDownload()
        }
    }

    private fun startDownload() {
        val ctx = requireContext()
        render(State.Downloading(0))
        viewLifecycleOwner.lifecycleScope.launch {
            val result = UpdateManager.download(ctx, info) { percent ->
                activity?.runOnUiThread { if (_binding != null) render(State.Downloading(percent)) }
            }
            if (_binding == null) return@launch
            when (result) {
                is UpdateManager.Download.Success -> {
                    apk = result.apk
                    render(State.Verified)
                    installNow()
                }

                is UpdateManager.Download.Failed -> render(State.Failed(result.reason))
            }
        }
    }

    private fun installNow() {
        val ctx = requireContext()
        val file = apk ?: return
        if (!UpdateManager.canInstall(ctx)) {
            UpdatePrefs.setPendingApk(ctx, file)
            render(State.NeedPermission)
            UpdateManager.openInstallSettings(ctx)
            return
        }
        if (UpdateManager.install(ctx, file)) {
            UpdatePrefs.setPendingApk(ctx, null)
            dismissAllowingStateLoss()
        } else {
            render(State.Failed("没有找到可用的安装器"))
        }
    }

    // ---- 渲染 ----

    internal fun render(newState: State) {
        state = newState
        val b = _binding ?: return
        when (newState) {
            State.Ready -> {
                b.updateProgressBox.visibility = View.GONE
                b.updateStatus.visibility = View.GONE
                b.updatePrimary.isEnabled = true
                b.updatePrimary.text = "下载并安装"
                b.updateDigest.text = digestText(null)
            }

            is State.Downloading -> {
                b.updateProgressBox.visibility = View.VISIBLE
                b.updateProgress.progress = newState.percent
                b.updatePercent.text = "${newState.percent}%"
                b.updateStatus.visibility = View.VISIBLE
                b.updateStatus.text = "正在从 GitHub 下载，断网可重试；下载完成后自动校验"
                b.updatePrimary.isEnabled = false
                b.updatePrimary.text = "下载中…"
                b.updateDigest.text = digestText(null)
            }

            State.Verified -> {
                b.updateProgressBox.visibility = View.GONE
                b.updateStatus.visibility = View.VISIBLE
                b.updateStatus.text = "已校验：摘要与签名都与当前版本一致"
                b.updatePrimary.isEnabled = true
                b.updatePrimary.text = "安装更新"
                b.updateDigest.text = digestText(apk)
            }

            is State.Failed -> {
                b.updateProgressBox.visibility = View.GONE
                b.updateStatus.visibility = View.VISIBLE
                b.updateStatus.text = "更新失败：${newState.reason}"
                b.updatePrimary.isEnabled = true
                b.updatePrimary.text = "重试"
                b.updateDigest.text = digestText(null)
            }

            State.NeedPermission -> {
                b.updateProgressBox.visibility = View.GONE
                b.updateStatus.visibility = View.VISIBLE
                b.updateStatus.text = "已下载并校验完成，请在系统里允许三爻易「安装未知应用」，返回后自动继续"
                b.updatePrimary.isEnabled = true
                b.updatePrimary.text = "去系统设置"
                b.updateDigest.text = digestText(apk)
            }
        }
    }

    private fun digestText(verified: File?): String {
        val sha = info.sha256
        val md5 = info.md5
        val source = info.digestSource.ifBlank { "Release 正文" }
        return buildString {
            append("文件 · ").append(info.apkName).append('\n')
            append("校验值（").append(source).append("）\n")
            append("SHA-256 · ").append(sha?.take(16)?.plus("…") ?: "未提供")
            if (md5 != null) append("\nMD5 · ").append(md5)
            append("\n签名 · ")
            append(if (verified != null) "与已安装版本一致" else "安装前比对证书指纹")
        }
    }

    private fun sourceLabel(context: Context): String = when (UpdatePrefs.source(context)) {
        UpdateRepo.Source.AUTO -> "GitHub（失败自动切镜像）"
        UpdateRepo.Source.GITHUB -> "GitHub 直连"
        UpdateRepo.Source.MIRROR -> "GitHub 镜像"
    }

    /** 只在测试里用：直接摆出某一种状态出图，不真的联网 */
    internal fun preview(state: State, apkFile: File? = null) {
        apk = apkFile
        render(state)
    }

    /** 校验结果的展示用文案，[ApkVerify.Result] 与界面共用一个入口 */
    internal fun describe(result: ApkVerify.Result): String = when (result) {
        is ApkVerify.Result.Ok -> "校验通过"
        is ApkVerify.Result.Failed -> result.reason
    }
}
