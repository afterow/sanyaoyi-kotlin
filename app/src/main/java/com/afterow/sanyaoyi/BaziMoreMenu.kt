package com.afterow.sanyaoyi

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.TextView
import android.widget.LinearLayout
import com.afterow.sanyaoyi.data.NoteStore
import com.afterow.sanyaoyi.widgets.DateTimePickerDialog
import com.tyme.enums.Gender

/**
 * 八字页右上角「更多」菜单与「编辑出生时间」入口。
 *
 * 从 [BaziActivity] 拆出。菜单只是几个动作的壳，与排盘渲染无关。
 */

    /** 直接在命盘页修改出生时间，改完按新时间重排 */
    /** 顶栏「⋯」：换太极点 / 编辑出生时间 / 分享，与问真「更多」一致 */
    internal fun BaziActivity.showMoreMenu() {
        val items = mutableListOf("换太极点")
        if (taijiStem != null) items.add("回到日主立极")
        items.add("编辑出生时间")
        items.add("分享命盘")

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(AppColors.c(R.color.bazi_card))
                cornerRadius = 16.dp().toFloat()
            }
            setPadding(0, 4.dp(), 0, 4.dp())
        }
        items.forEachIndexed { index, label ->
            if (index > 0) {
                card.addView(View(this).apply {
                    setBackgroundColor(baziSep())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 1
                    ).apply { leftMargin = 18.dp(); rightMargin = 18.dp() }
                })
            }
            card.addView(TextView(this).apply {
                text = label
                textSize = 14.5f
                gravity = Gravity.CENTER
                setTextColor(baziInk())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 46.dp()
                )
                isClickable = true
                setOnClickListener {
                    dialog.dismiss()
                    when (label) {
                        "换太极点" -> {
                            taijiPicking = true
                            refreshTables()
                        }
                        "回到日主立极" -> resetTaiji()
                        "编辑出生时间" -> editBirthTime()
                        "分享命盘" -> shareRenderer.share()
                    }
                }
            })
        }
        dialog.setContentView(card)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(0x00000000))
            setLayout(198.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }
        dialog.show()
    }



    internal fun BaziActivity.editBirthTime() {
        val context = this
        // 问真风格三模式时间选择器：公历/农历/四柱，顶部实时四柱预览
        com.afterow.sanyaoyi.widgets.DateTimePickerDialog(context, birthTime) { newTime ->
            // 笔记跟着案例走：改了出生时间不算新案例，不新增一条笔记
            NoteStore.move(NoteStore.prefs(context), birthTime, newTime)
            startActivity(BaziActivity.createIntent(context, newTime, if (gender == Gender.MAN) "男" else "女"))
            finish()
        }.show()
    }
