package com.afterow.sanyaoyi

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.utils.LunarChart
import com.afterow.sanyaoyi.utils.LunarUtils
import com.afterow.sanyaoyi.utils.ScreenshotUtils
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar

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
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(this, { _, selectedYear, selectedMonth, selectedDay ->
            this.selectedYear = selectedYear
            this.selectedMonth = selectedMonth + 1 // 月份从0开始
            this.selectedDay = selectedDay
            showTimePicker(selectedYear, selectedMonth + 1, selectedDay)
        }, year, month, day).show()
    }

    private fun showTimePicker(year: Int, month: Int, day: Int) {
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)

        TimePickerDialog(this, { _, selectedHour, selectedMinute ->
            this.selectedHour = selectedHour
            this.selectedMinute = selectedMinute

            // 按所选时间计算三才数与排盘
            val chart = LunarUtils.getLunarData(
                year, month, day,
                selectedHour, selectedMinute, 0, selectedGender
            )
            val selectedDateTime = LocalDateTime.of(year, month, day, selectedHour, selectedMinute)

            // 页头同步为所选时间
            gregorianDateTextView.text = selectedDateTime.format(dateTimeFormatter)
            lunarDateTextView.text = chart.lunarHour.toString()
            fourValuesTextView.text = chart.eightChar.toString()

            openDivination(chart, selectedDateTime)
        }, hour, minute, true).show()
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
                RecordSource.TIME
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