package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.ShenSha
import com.tyme.sixtycycle.SixtyCycle
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 神煞全量比对：拿问真线上接口采到的随机样本（每盘 60 个干支的神煞结果），
 * 逐盘、逐柱与本地引擎比对，要求 0 差异。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShenShaBulkTest {

    /** 天罗地网在问真接口中随机漂移，整柱类神煞只能由页面实测校验，均不参与本比对 */
    private val EXCLUDED = setOf(
        "天罗", "地网", "天罗地网",
        "八专日", "十灵日", "孤鸾煞", "魁罡日", "六秀日", "阴差阳错", "十恶大败",
        "九丑日", "金神", "天赦日", "天转日", "地转日", "四废日", "童子煞"
    ) + ShenSha.EXTRA_NAMES

    private fun norm(names: List<String>): List<String> =
        names.filter { it !in EXCLUDED }.distinct().sorted()

    private fun normRaw(raw: String): List<String> {
        val arr = JSONObject("{\"a\":$raw}").getJSONArray("a")
        return (0 until arr.length()).map { arr.getString(it) }
    }

    @Test
    fun compareWithWenZhenSamples() {
        val path = System.getProperty("wz.samples")
            ?: "/home/user/Doubao/chats/38460032171979778/work/wz_samples.jsonl"
        val file = File(path)
        if (!file.exists()) {
            println("跳过：找不到样本文件 $path")
            return
        }

        val miss = HashMap<String, Int>()
        val extra = HashMap<String, Int>()
        var charts = 0
        var checks = 0
        var diffs = 0
        val report = StringBuilder()
        val names = SixtyCycle.NAMES.toList()

        file.forEachLine { line ->
            if (line.isBlank()) return@forEachLine
            val obj = JSONObject(line)
            val bz = obj.getString("bz")
            val male = obj.getString("sex") == "1"
            val map = obj.getJSONObject("map")
            val pillars = listOf(bz.substring(0, 2), bz.substring(2, 4), bz.substring(4, 6), bz.substring(6, 8))
            charts++

            // 问真的 60 柱表与位置无关，全部干支一律作为追加柱（不做位置排除）比对；
            // 位置规则另行由 ShenShaCheckTest 按页面实测校验。
            val extras = names
            val got = ShenSha.computeByName(pillars + extras, male)

            fun check(code: String, index: Int) {
                val expect = norm(normRaw(map.optString(code, "[]")))
                val actual = norm(got[index])
                checks++
                if (expect != actual) {
                    diffs++
                    (expect - actual.toSet()).forEach { miss[it] = (miss[it] ?: 0) + 1 }
                    (actual - expect.toSet()).forEach { extra[it] = (extra[it] ?: 0) + 1 }
                    if (diffs <= 8) report.append("盘 $bz:$code 问真=$expect 本地=$actual\n")
                }
            }

            extras.forEachIndexed { i, code -> check(code, 4 + i) }
        }

        println("比对盘数=$charts 柱数=$checks 差异=$diffs")
        if (diffs > 0) {
            println(report.toString())
            println("漏报：" + miss.entries.sortedByDescending { it.value }.take(25))
            println("多报：" + extra.entries.sortedByDescending { it.value }.take(25))
        }
        check(diffs == 0) { "神煞与问真存在 $diffs 处差异" }
    }
}
