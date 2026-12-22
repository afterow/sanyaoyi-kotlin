package com.afterow.sanyaoyi

import android.app.Dialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.Verification
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * 卦例列表的「长按直填应验」面板。
 *
 * 以前改一条卦例的应验状态要走「点开 → 编辑浮窗 → 选状态 → 保存」，四次交互；
 * 长按直接把这四态摊在底部，选完即写库，长按到落定的路径只剩两步。
 *
 * 删除入口一并放在这里——长按原本就是删除，换成语义更常用的应验之后，
 * 删除不能丢，也不能藏到别处去。
 */
class VerifyQuickSheet private constructor(
    private val context: Context,
    private val record: DivinationRecord,
    private val onPick: (String) -> Unit,
    private val onDelete: () -> Unit
) {

    companion object {
        private val TIME_FMT = DateTimeFormatter.ofPattern("M月d日 HH:mm")

        /** 四态：三态结论 + 「待验证」（撤销误选） */
        internal val STATES = listOf(
            Verification.YES to "应验",
            Verification.PART to "部分应验",
            Verification.NO to "未应验",
            Verification.PENDING to "待验证"
        )

        fun create(
            context: Context,
            record: DivinationRecord,
            onPick: (String) -> Unit,
            onDelete: () -> Unit
        ): VerifyQuickSheet = VerifyQuickSheet(context, record, onPick, onDelete)

        /** 长按识别时的短震动，确认已命中（与中宫下滑手势同一档强度） */
        fun haptic(context: Context) {
            try {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib?.hasVibrator() == true) {
                    vib.vibrate(VibrationEffect.createOneShot(12, 80))
                }
            } catch (_: Exception) {
                // 无振动器/权限异常时静默：这只是反馈，不影响功能
            }
        }
    }

    internal var dialog: Dialog? = null

    /** 状态 → 行视图，供点击与测试断言 */
    internal val rows = linkedMapOf<String, View>()

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).roundToInt()

    @Suppress("DEPRECATION")
    fun show() {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet_top)
            setPadding(dp(20f), dp(18f), dp(20f), dp(16f))
        }

        root.addView(TextView(context).apply {
            text = "应验状态"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AppColors.c(R.color.app_text))
        })

        root.addView(TextView(context).apply {
            text = buildString {
                append(record.manGua.ifBlank { "本卦" })
                append(" 之 ")
                append(record.bianGua.ifBlank { "变卦" })
                append("　·　")
                append(runCatching { LocalDateTime.parse(record.dateTime).format(TIME_FMT) }
                    .getOrElse { "" })
                if (record.question.isNotBlank()) {
                    append("　·　")
                    append(record.question)
                }
            }
            textSize = 12f
            setTextColor(AppColors.c(R.color.app_text_2))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6f), 0, dp(10f))
        })

        STATES.forEach { (value, label) ->
            val row = buildRow(value, label)
            rows[value] = row
            root.addView(row)
        }

        root.addView(View(context).apply {
            setBackgroundColor(AppColors.c(R.color.app_sep))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                .apply { topMargin = dp(8f) }
        })

        root.addView(TextView(context).apply {
            text = "删除卦例"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(AppColors.c(R.color.bazi_red))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)
            )
            isClickable = true
            setOnClickListener {
                dismiss()
                onDelete()
            }
        })

        val d = AlertDialog.Builder(context, R.style.RecordSheetDialog)
            .setView(root)
            .create()
        dialog = d
        d.show()
        d.window?.apply {
            setGravity(Gravity.BOTTOM)
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            setBackgroundDrawableResource(android.R.color.transparent)
        }
    }

    fun dismiss() = dialog?.dismiss()

    /** 选中某态：立刻写库并关面板，不留在原地等确认 */
    internal fun pick(value: String) {
        dismiss()
        onPick(value)
    }

    /** 一行：色点 + 状态名，当前状态右侧打勾并加粗 */
    private fun buildRow(value: String, label: String): View {
        val stateColor = stateColor(value)
        val selected = record.verification == value
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { pick(value) }

            addView(View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(stateColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(8f), dp(8f))
            })
            addView(TextView(context).apply {
                text = label
                textSize = 15f
                setTextColor(AppColors.c(R.color.app_text))
                setPadding(dp(10f), 0, 0, 0)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (selected) {
                addView(TextView(context).apply {
                    text = "✓"
                    textSize = 14f
                    setTextColor(stateColor)
                })
            }
        }
    }

    /** 应验状态色：应验绿 / 部分橙 / 未验红 / 待验证灰，与列表、应验日历同一套 */
    private fun stateColor(value: String): Int = when (value) {
        Verification.YES -> AppColors.c(R.color.c_2e7d32)
        Verification.PART -> AppColors.c(R.color.verify_orange)
        Verification.NO -> AppColors.c(R.color.bazi_red)
        else -> AppColors.c(R.color.app_text_3)
    }
}
