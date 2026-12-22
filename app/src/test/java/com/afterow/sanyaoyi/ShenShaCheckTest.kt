package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.ShenSha
import com.tyme.solar.SolarTime
import org.junit.Test

/** 神煞与问真实测值比对，仅打印，供人工核对 */
class ShenShaCheckTest {

    private val cases = listOf(
        Triple("丙午 庚子 庚申 壬午", intArrayOf(2026, 12, 12, 12, 27), listOf(
            "福星贵人,德秀贵人,血刃",
            "福星贵人,空亡,灾煞,将星",
            "文昌贵人,八专日,天德合,禄神,驿马,孤辰,丧门,学堂",
            "福星贵人,月德贵人,德秀贵人,将星,血刃"
        )),
        Triple("庚午 辛巳 乙酉 庚辰", intArrayOf(1990, 5, 20, 8, 30), listOf(
            "福星贵人,太极贵人,文昌贵人,天厨贵人,月德贵人,德秀贵人,红艳煞,空亡,桃花",
            "天德贵人,德秀贵人,金舆,亡神",
            "德秀贵人,勾绞煞,月德合,红鸾",
            "国印贵人,月德贵人,德秀贵人,童子煞,寡宿,吊客,天医"
        )),
        Triple("乙丑 乙酉 辛亥 戊戌", intArrayOf(1985, 9, 9, 20, 0), listOf(
            "福星贵人,德秀贵人,月德合",
            "德秀贵人,红艳煞,月德合,禄神,将星",
            "国印贵人,太极贵人,德秀贵人,十灵日,孤鸾煞,天德合,空亡,金舆,驿马,吊客",
            "天罗地网,空亡,寡宿,披麻,血刃"
        )),
        Triple("乙卯 戊寅 辛卯 辛卯", intArrayOf(1975, 2, 14, 6, 0), listOf(
            "福星贵人,流霞,将星",
            "天乙贵人,太极贵人,德秀贵人,飞刃,亡神",
            "阴差阳错,福星贵人,九丑日,月德合,地转日,流霞,将星",
            "福星贵人,月德合,流霞,将星"
        ))
    )

    @Test
    fun compareWithWenZhen() {
        for ((label, ymd, expected) in cases) {
            val ec = SolarTime.fromYmdHms(ymd[0], ymd[1], ymd[2], ymd[3], ymd[4], 0).lunarHour.eightChar
            // 期望值取自问真页面，补判项（EXTRA_NAMES）问真不出，先滤掉再比
            val actual = ShenSha.calculate(ec)
                .map { names -> names.filter { it !in ShenSha.EXTRA_NAMES }.joinToString(",") }
            println("=== $label  实际四柱: ${ec.year} ${ec.month} ${ec.day} ${ec.hour}")
            actual.forEachIndexed { i, s ->
                val ok = if (s == expected[i]) "OK " else "差异"
                println("$ok 柱$i 实际: $s")
                if (s != expected[i]) println("     期望: ${expected[i]}")
            }
        }
    }
}
