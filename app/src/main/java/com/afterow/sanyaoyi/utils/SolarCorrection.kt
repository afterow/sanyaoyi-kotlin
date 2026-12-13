package com.afterow.sanyaoyi.utils

import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * 真太阳时换算：经度时差 + 均时差（近似公式，误差在半分钟内）。
 */
object SolarCorrection {

    /** 中国标准时间以东经 120 度为基准 */
    private const val STANDARD_MERIDIAN = 120.0

    /** 常用城市，经度为东经 */
    val cities: List<Pair<String, Double>> = listOf(
        "北京" to 116.41,
        "上海" to 121.47,
        "广州" to 113.26,
        "深圳" to 114.06,
        "杭州" to 120.16,
        "南京" to 118.80,
        "武汉" to 114.30,
        "成都" to 104.07,
        "重庆" to 106.55,
        "西安" to 108.95,
        "天津" to 117.20,
        "沈阳" to 123.43,
        "哈尔滨" to 126.53,
        "长春" to 125.32,
        "济南" to 117.00,
        "郑州" to 113.62,
        "长沙" to 112.94,
        "福州" to 119.30,
        "厦门" to 118.09,
        "南昌" to 115.89,
        "合肥" to 117.28,
        "石家庄" to 114.51,
        "太原" to 112.55,
        "呼和浩特" to 111.75,
        "兰州" to 103.83,
        "西宁" to 101.78,
        "银川" to 106.23,
        "乌鲁木齐" to 87.62,
        "拉萨" to 91.14,
        "昆明" to 102.71,
        "贵阳" to 106.63,
        "南宁" to 108.37,
        "海口" to 110.20,
        "清远" to 113.06
    )

    /** 相对北京时间要加减的分钟数 */
    fun offsetMinutes(time: LocalDateTime, longitude: Double): Double {
        val longitudePart = 4.0 * (longitude - STANDARD_MERIDIAN)
        return longitudePart + equationOfTime(time)
    }

    /** 把北京时间换算成当地真太阳时 */
    fun apparentTime(time: LocalDateTime, longitude: Double): LocalDateTime {
        val seconds = (offsetMinutes(time, longitude) * 60).roundToLong()
        return time.plusSeconds(seconds)
    }

    /** 均时差（分钟） */
    private fun equationOfTime(time: LocalDateTime): Double {
        val b = 2 * PI * (time.dayOfYear - 81) / 364.0
        return 9.87 * sin(2 * b) - 7.53 * cos(b) - 1.5 * sin(b)
    }
}
