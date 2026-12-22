package com.afterow.sanyaoyi

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.utils.NineYaoCalculator
import com.afterow.sanyaoyi.utils.PythonSanyaoInput
import com.afterow.sanyaoyi.utils.XiaoChengTuCalculator

/**
 * 报数起卦页：手填或随机生成三个 1~99 的数，作为起卦输入。
 *
 * 页面只负责取数，把三个数字原样传给 [SelectActivity]；
 * 归一化、成卦交给 [com.afterow.sanyaoyi.utils.GuaCalculator]。
 */
class CountingActivity : AppCompatActivity() {

    companion object {
        /** 随机报数的取值范围，三个数字互相独立 */
        val RANDOM_RANGE = 1..99
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_counting)

        val myButton: Button = findViewById(R.id.addButton)
        val randomButton: Button = findViewById(R.id.randomButton)
        val editText1: EditText = findViewById(R.id.editText1)
        val editText2: EditText = findViewById(R.id.editText2)
        val editText3: EditText = findViewById(R.id.editText3)

        // 随机生成三个互相独立的数字（1~99），分别填入三个输入框
        randomButton.setOnClickListener {
            listOf(editText1, editText2, editText3).forEach { field ->
                field.setText(RANDOM_RANGE.random().toString())
                field.setSelection(field.text.length)
            }
        }

        myButton.setOnClickListener {
            val inputs: List<Int?> = listOf(
                editText1.text.toString().toIntOrNull(),
                editText2.text.toString().toIntOrNull(),
                editText3.text.toString().toIntOrNull()
            )

            val rawInputs = inputs.mapNotNull { it }

            if (rawInputs.size == 3) {  // 三个输入都必须有效
                // 三爻排盘：报数奇偶按「上→下」解释成 lines（Python 口径），
                // 动爻按用户确认的传统梅花口径取「三数之和%3，余0当3」。
                // PythonSanyaoInput 负责把这套口径转成项目内部的「下→上」lines 与动爻索引。
                val validInputs = PythonSanyaoInput.toKotlinLines(rawInputs)
                val yaobianList = listOf(PythonSanyaoInput.toKotlinMoving(rawInputs))

                // 九爻排盘：复用三个报数，按文档规则归一到先天卦序（9→1、0→2 以 0 当 10）
                val jiuyaoCodes = rawInputs.map(NineYaoCalculator::fromReport)
                // 小成图：动爻须用原始报数取余（如 20%6=2），不能在归一后取余（20→4 会错）。
                // 原始报数在归一后丢失，故在此用原始 inputs 直接算好四天地数传给页面四。
                val xiaochengCodes = XiaoChengTuCalculator.fromReportNumbers(rawInputs)
                startActivity(
                    DivinationActivity.createIntent(
                        this,
                        validInputs,
                        yaobianList,
                        source = RecordSource.COUNTING,
                        jiuyaoCodes = jiuyaoCodes,
                        xiaochengCodes = xiaochengCodes
                    )
                )
            } else {
                // 可以添加一些错误提示，比如Toast
                Toast.makeText(this, "请输入有效的数字", Toast.LENGTH_SHORT).show()
            }
        }
    }
}