package com.afterow.sanyaoyi

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.utils.BAGUA_TABLE

class SelectActivity : AppCompatActivity() {

    private lateinit var yao1: TextView
    private lateinit var yao2: TextView
    private lateinit var yao3: TextView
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

        // 初始化爻的 TextView
        yao1 = findViewById(R.id.yao1)
        yao2 = findViewById(R.id.yao2)
        yao3 = findViewById(R.id.yao3)
        myButton = findViewById(R.id.anl1)

        // 设置爻的点击事件监听器
        val listener = View.OnClickListener { view ->
            val yaoTextView = view as TextView
            // 切换爻的显示
            yaoTextView.text = if (yaoTextView.text == "⚋") "⚊" else "⚋"
        }

        // 为每个爻设置点击事件
        yao1.setOnClickListener(listener)
        yao2.setOnClickListener(listener)
        yao3.setOnClickListener(listener)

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

        // 初始化动爻按钮
        val dongyao1: Button = findViewById(R.id.dongyao1)
        val dongyao2: Button = findViewById(R.id.dongyao2)
        val dongyao3: Button = findViewById(R.id.dongyao3)

        // 设置动爻按钮的点击事件监听器
        val dongyaoListener = View.OnClickListener { view ->
            val button = view as Button
            // 布局从上到下为 yao1(上爻)、yao2(中爻)、yao3(初爻)，
            // 而 GuaCalculator / 存储约定动爻索引 0=初爻、2=上爻，故上下对调。
            val index = when (button.id) {
                R.id.dongyao1 -> 2
                R.id.dongyao2 -> 1
                R.id.dongyao3 -> 0
                else -> -1
            }
            if (index != -1) {
                if (yaobianList.contains(index)) {
                    yaobianList.remove(index)
                    button.text = "◯"
                } else {
                    yaobianList.add(index)
                    button.text = "⊗"
                }
            }
        }

        // 为每个动爻按钮设置点击事件
        dongyao1.setOnClickListener(dongyaoListener)
        dongyao2.setOnClickListener(dongyaoListener)
        dongyao3.setOnClickListener(dongyaoListener)

        // 设置 myButton 的点击事件
        myButton.setOnClickListener {
            val mutableList = mutableListOf<Int>()
            // 布局从上到下为 yao1(上爻)、yao2(中爻)、yao3(初爻)，
            // 而 createIntent/GuaCalculator 约定 lines 从下往上（索引 0=初爻），
            // 故按 yao3→yao2→yao1 收集，避免本卦被上下颠倒（如艮被当成震）。
            val views = listOf(yao3, yao2, yao1)
            views.forEach {
                if (it.text == "⚊") {
                    mutableList.add(1)
                } else {
                    mutableList.add(0)
                }
            }

            startActivity(
                DivinationActivity.createIntent(
                    this,
                    mutableList,
                    yaobianList,
                    source = RecordSource.MANUAL,
                    // 九爻三才卦序：由用户在界面指定的上/中/下三卦
                    jiuyaoCodes = guaCodes.toList()
                )
            )
        }
    }
}
