package com.afterow.sanyaoyi

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.utils.LunarChart
import com.afterow.sanyaoyi.utils.LunarUtils
import com.afterow.sanyaoyi.utils.NineYaoCalculator
import com.afterow.sanyaoyi.utils.ScreenshotUtils
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 时间排盘：选择性别与日期时间后，按所选时间起卦，并进入与「指定排盘」相同的排盘页。
 */
class TimeScheduleActivity : AppCompatActivity() {

    private lateinit var selectTimeButton: Button
    private lateinit var fourValuesTextView: TextView
    private lateinit var lunarDateTextView: TextView
    private lateinit var gregorianDateTextView: TextView
    private lateinit var saveButton: Button
    private lateinit var scrollView: LinearLayout

    private var selectedHour: Int = 0
    private var selectedMinute: Int = 0
    private var selectedYear: Int = 0
    private var selectedMonth: Int = 0
    private var selectedDay: Int = 0
    private var selectedGender: String = "男" // 默认性别为男

    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_time_schedule)

        // 初始化视图
        selectTimeButton = findViewById(R.id.selectTimeButton)
        fourValuesTextView = findViewById(R.id.fourValuesTextView)
        lunarDateTextView = findViewById(R.id.lunarDateTextView)
        gregorianDateTextView = findViewById(R.id.gregorianDateTextView)
        saveButton = findViewById(R.id.save_button)
        scrollView = findViewById(R.id.scrollView)

        // 未选择时间前，先显示当前时间的信息
        setCurrentDateTimeInfo()

        // 选择时间后按所选时间排盘
        selectTimeButton.setOnClickListener {
            showGenderSelectionDialog()
        }

        saveButton.setOnClickListener {
            ScreenshotUtils.captureAndShowScreenshot(this, scrollView, fileName = "时间排盘")
        }
    }

    private fun setCurrentDateTimeInfo() {
        val now = LocalDateTime.now()
        val lunarHour = SolarTime.fromYmdHms(
            now.year, now.monthValue, now.dayOfMonth,
            now.hour, now.minute, now.second
        ).lunarHour

        fourValuesTextView.text = lunarHour.eightChar.toString()
        lunarDateTextView.text = lunarHour.toString()
        gregorianDateTextView.text = now.format(dateTimeFormatter)
    }

    private fun showDatePicker() {
        // 问真风格三模式时间选择器（公历/农历/四柱），替代原生日期+时间弹窗
        val initial = LocalDateTime.of(
            if (selectedYear != 0) selectedYear else LocalDateTime.now().year,
            if (selectedMonth != 0) selectedMonth else LocalDateTime.now().monthValue,
            if (selectedDay != 0) selectedDay else LocalDateTime.now().dayOfMonth,
            selectedHour, selectedMinute
        )
        com.afterow.sanyaoyi.widgets.DateTimePickerDialog(this, initial) { picked ->
            onTimePicked(picked)
        }.show()
    }

    /** 选定时间后计算三才数、同步页头、起卦跳转 */
    private fun onTimePicked(picked: LocalDateTime) {
        selectedYear = picked.year
        selectedMonth = picked.monthValue
        selectedDay = picked.dayOfMonth
        selectedHour = picked.hour
        selectedMinute = picked.minute

        val chart = LunarUtils.getLunarData(
            picked.year, picked.monthValue, picked.dayOfMonth,
            picked.hour, picked.minute, 0, selectedGender
        )
        gregorianDateTextView.text = picked.format(dateTimeFormatter)
        lunarDateTextView.text = chart.lunarHour.toString()
        fourValuesTextView.text = chart.eightChar.toString()
        openDivination(chart, picked)
    }

    /**
     * 打开与「指定排盘」相同的排盘页，并让页头使用所选时间。
     */
    private fun openDivination(chart: LunarChart, dateTime: LocalDateTime) {
        startActivity(
            DivinationActivity.createIntent(
                this,
                chart.numbers,
                listOf(chart.changingLine),
                dateTime,
                RecordSource.TIME,
                // 时间起卦用三才数（对 8 取余，余 0 为坤/8）归一到先天卦序
                jiuyaoCodes = chart.numbers.map(NineYaoCalculator::fromThreeTalent)
            )
        )
    }

    private fun showGenderSelectionDialog() {
        val genderOptions = arrayOf("男", "女")
        AlertDialog.Builder(this)
            .setTitle("选择性别")
            .setSingleChoiceItems(genderOptions, 0) { _, which ->
                selectedGender = genderOptions[which]
            }
            .setPositiveButton("确定") { dialog, _ ->
                dialog.dismiss()
                showDatePicker()
            }
            .setNegativeButton("取消") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }
}