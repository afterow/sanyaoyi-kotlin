package com.afterow.sanyaoyi

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.afterow.sanyaoyi.data.AiConfig
import com.afterow.sanyaoyi.data.AiPrompts

/**
 * 「本次 AI 解读」弹窗页面：点 AI 解读按钮时弹出，不再是系统单选列表。
 * - 顶部列出内置版本，默认选中设置页指定的版本；
 * - 点「开始解读」用选中版本回调 [onPicked]，本次生效、不改默认值；
 * - 点「复制提示词」另弹独立页面，展示并复制「系统提示词 + 排盘数据（含卦象）」。
 */
object AiVersionPicker {

    /**
     * @param context     宿主
     * @param kind        [AiPrompts.KIND_GUA] / [AiPrompts.KIND_BAZI]
     * @param userPrompt  已构造好的排盘数据（含卦象/四柱），用于复制提示词时拼入
     * @param onPicked    (versionId, 版本名) -> Unit
     */
    fun show(
        context: Context,
        kind: String,
        userPrompt: String = "",
        onPicked: (String, String) -> Unit
    ) {
        val versions = AiPrompts.builtInVersions(kind)
        val defaultId = AiConfig.getVersionId(context, kind)
            ?: AiPrompts.defaultVersion(kind).id
        var selected = versions.indexOfFirst { it.id == defaultId }.coerceAtLeast(0)

        val dialog = Dialog(context, R.style.RecordSheetDialog).apply {
            setContentView(R.layout.dialog_ai_version)
            window?.apply {
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.BOTTOM)
            }
            setCanceledOnTouchOutside(true)
        }

        val titleView = dialog.findViewById<TextView>(R.id.aiVersionTitle)
        val subtitleView = dialog.findViewById<TextView>(R.id.aiVersionSubtitle)
        titleView.text = if (kind == AiPrompts.KIND_BAZI) "本次八字解读" else "本次解卦解读"
        subtitleView.text = "选择本次使用的提示词版本（共 ${versions.size} 套）"

        val optionsBox = dialog.findViewById<LinearLayout>(R.id.aiVersionOptions)
        val optionViews = mutableListOf<TextView>()
        versions.forEachIndexed { index, v ->
            val item = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = if (index < versions.lastIndex) 8 else 0 }
                text = buildString {
                    append(v.name)
                    if (v.id == defaultId) append("  ·  默认")
                }
                textSize = 15f
                setPadding(28, 24, 28, 24)
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selected = index
                    renderSelection(optionViews, selected)
                }
            }
            optionViews.add(item)
            optionsBox.addView(item)
        }
        renderSelection(optionViews, selected)

        dialog.findViewById<TextView>(R.id.aiStartButton).setOnClickListener {
            dialog.dismiss()
            val v = versions[selected]
            onPicked(v.id, v.name)
        }
        dialog.findViewById<TextView>(R.id.aiCopyPromptButton).setOnClickListener {
            showCopyDialog(context, kind, versions[selected].id, userPrompt)
        }
        dialog.findViewById<TextView>(R.id.aiCancelButton).setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    private fun renderSelection(views: List<TextView>, selected: Int) {
        views.forEachIndexed { i, view ->
            val on = i == selected
            view.setBackgroundResource(if (on) R.drawable.bg_option_on else R.drawable.bg_option)
            view.setTextColor(
                android.graphics.Color.parseColor(if (on) "#2E5A34" else "#222222")
            )
        }
    }

    /**
     * 组装完整提示词：系统提示词（按版本）+ 排盘数据（含卦象/四柱）。
     * 公开以便单元测试，复制弹窗与此处共用同一份文本。
     */
    fun buildFullPrompt(
        context: Context,
        kind: String,
        versionId: String,
        userPrompt: String
    ): String {
        val resolved = AiPrompts.resolve(context.applicationContext, kind, versionId)
        return buildString {
            append("# 系统提示词（").append(resolved.versionName).append("）\n")
            append(resolved.system).append("\n\n")
            if (userPrompt.isNotBlank()) {
                append("# 排盘数据\n").append(userPrompt)
            }
        }
    }

    /** 独立弹窗：展示并复制完整提示词（system + 排盘数据/卦象） */
    private fun showCopyDialog(context: Context, kind: String, versionId: String, userPrompt: String) {
        val resolved = AiPrompts.resolve(context.applicationContext, kind, versionId)
        val fullPrompt = buildFullPrompt(context, kind, versionId, userPrompt)

        val scroll = ScrollView(context).apply {
            val tv = TextView(context).apply {
                text = fullPrompt
                textSize = 13f
                setTextColor(android.graphics.Color.parseColor("#222222"))
                setPadding(48, 24, 48, 24)
            }
            addView(tv, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        androidx.appcompat.app.AlertDialog.Builder(context)
            .setTitle("完整提示词 · ${resolved.versionName}")
            .setView(scroll)
            .setPositiveButton("复制完整提示词") { _, _ ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("AI 提示词", fullPrompt))
                Toast.makeText(context, "提示词已复制（含排盘数据）", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("关闭", null)
            .show()
    }
}
