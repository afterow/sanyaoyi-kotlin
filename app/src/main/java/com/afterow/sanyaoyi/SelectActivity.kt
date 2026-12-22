package com.afterow.sanyaoyi

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.utils.BAGUA_TABLE
import com.afterow.sanyaoyi.utils.YaoOrder
import com.afterow.sanyaoyi.widgets.HexagramGlyphView

/**
 * 手动选爻页：点三爻定上下卦，并选九爻三才卦序（先天序 1-8）。
 *
 * 三爻的翻转与方向转换由 [com.afterow.sanyaoyi.widgets.HexagramGlyphView] 负责，
 * 本页只收集爻象与卦序，点「起卦」后交给排盘页成卦。
 */
class SelectActivity : AppCompatActivity() {

    private lateinit var yaoGlyph: HexagramGlyphView
    private lateinit var myButton: Button
    private lateinit var guaUpper: TextView
    private lateinit var guaMiddle: TextView
    private lateinit var guaLower: TextView
    private val yaobianList = mutableListOf<Int>()

    /** 九爻三才卦序（先天序 1-8，上/中/下），默认乾兑离（123） */
    private val guaCodes = mutableListOf(1, 2, 3)

    /** 卦序 → 显示文本，如「乾(1)」；卦名取自先天八卦表 */
    private fun guaLabel(code: Int): String = "${BAGUA_TABLE[code - 1].name}($code)"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_select)

        // 统一可点击卦象控件：初始三爻为阴（从下往上 [0,0,0]），内部负责翻转与方向转换
        yaoGlyph = findViewById(R.id.yaoGlyph)
        yaoGlyph.lines = listOf(0, 0, 0)
        yaoGlyph.editable = true
        myButton = findViewById(R.id.anl1)

        // 九爻三才卦选择器：点击循环切换先天序 1-8
        guaUpper = findViewById(R.id.guaUpper)
        guaMiddle = findViewById(R.id.guaMiddle)
        guaLower = findViewById(R.id.guaLower)
        val guaViews = listOf(guaUpper, guaMiddle, guaLower)
        fun refreshGuaLabel(index: Int) {
            guaViews[index].text = guaLabel(guaCodes[index])
        }
        guaViews.forEachIndexed { index, view ->
            refreshGuaLabel(index)
            view.setOnClickListener {
                guaCodes[index] = guaCodes[index] % 8 + 1
                refreshGuaLabel(index)
            }
        }

        // 动爻按钮：从上到下对应上/中/初爻，用边界函数换成数据索引（不再硬编码 2/1/0）
        val dongyaoButtons = listOf(
            findViewById<Button>(R.id.dongyao1),
            findViewById<Button>(R.id.dongyao2),
            findViewById<Button>(R.id.dongyao3),
        )
        dongyaoButtons.forEachIndexed { screenRow, button ->
            val dataIndex = YaoOrder.screenRowToDataIndex(screenRow, 3)
            button.setOnClickListener {
                if (yaobianList.contains(dataIndex)) {
                    yaobianList.remove(dataIndex)
                    button.text = "◯"
                } else {
                    yaobianList.add(dataIndex)
                    button.text = "⊗"
                }
            }
        }

        // 排盘：控件的 lines 已是「从下往上」的数据方向，直接传给引擎，无需任何反转
        myButton.setOnClickListener {
            startActivity(
                DivinationActivity.createIntent(
                    this,
                    yaoGlyph.lines,
                    yaobianList,
                    source = RecordSource.MANUAL,
                    // 九爻三才卦序：由用户在界面指定的上/中/下三卦
                    jiuyaoCodes = guaCodes.toList()
                )
            )
        }
    }
}
