package com.afterow.sanyaoyi

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.utils.NineYaoCalculator

class CountingActivity : AppCompatActivity() {

    companion object {
        /** 随机报数的取值范围，三个数字互相独立 */
        val RANDOM_RANGE = 1..99

        /** 动爻取模与序号：三数之和按 3 取模，1↔2 对调，0 表示无动爻 */
        private const val MODULO = 3
        private const val NO_MOVING = 0
        private const val MOVING_FIRST = 1
        private const val MOVING_SECOND = 2
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_counting)  // 确保这一行存在，并指向正确的布局文件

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

            val mutableList = mutableListOf<Int>()
            for (input in inputs) {
                // 检查 input 是否非空
                if (input != null) {
                    // 判断是奇数还是偶数
                    if (input % 2 == 0) {
                        mutableList.add(0) // 偶数
                    } else {
                        mutableList.add(1) // 奇数
                    }
                }
            }

            val validInputs = mutableList.toList()

            if (validInputs.size == 3) {  // 三个输入都必须有效
                val dynamicIndex = inputs.sumOf { it ?: 0 } % MODULO
                // 动爻序号 1↔2 对调，0（无动爻）保持不变
                val modifiedIndex = when (dynamicIndex) {
                    MOVING_FIRST -> MOVING_SECOND
                    MOVING_SECOND -> MOVING_FIRST
                    else -> NO_MOVING
                }

                val yaobianList = mutableListOf<Int>(modifiedIndex)

                // 九爻排盘：复用三个报数，按文档规则归一到先天卦序（9→1、0→2 以 0 当 10）
                val jiuyaoCodes = inputs.map { NineYaoCalculator.fromReport(it ?: 0) }
                startActivity(
                    DivinationActivity.createIntent(
                        this,
                        validInputs,
                        yaobianList,
                        source = RecordSource.COUNTING,
                        jiuyaoCodes = jiuyaoCodes
                    )
                )
            } else {
                // 可以添加一些错误提示，比如Toast
                Toast.makeText(this, "请输入有效的数字", Toast.LENGTH_SHORT).show()
            }
        }
    }
}