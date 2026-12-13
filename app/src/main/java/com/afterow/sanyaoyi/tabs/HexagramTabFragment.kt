package com.afterow.sanyaoyi.tabs

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.content.Intent
import android.widget.TextView
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.TimeScheduleActivity
import com.afterow.sanyaoyi.utils.HexagramCatalog
import com.afterow.sanyaoyi.utils.HexagramCatalog.Hexagram
import com.afterow.sanyaoyi.utils.SolarTermBackground
import com.afterow.sanyaoyi.widgets.RoundedImageView
import com.tyme.solar.SolarTerm
import com.tyme.solar.SolarTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * 发现：六十四卦总览
 */
class HexagramTabFragment : Fragment(R.layout.fragment_hexagram_tab) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val list = view.findViewById<RecyclerView>(R.id.hexagramList)
        list.layoutManager = GridLayoutManager(requireContext(), 4)
        list.adapter = HexagramAdapter(HexagramCatalog.all) { hexagram ->
            showDetail(hexagram)
        }

        view.findViewById<View>(R.id.termEntry).setOnClickListener {
            startActivity(Intent(requireContext(), TimeScheduleActivity::class.java))
        }
        refreshTermCard(view)
    }

    /** 节气卡：当前节气第几天、距下一个节气几天、农历日 */
    private fun refreshTermCard(view: View) {
        val now = LocalDateTime.now()
        val solarTime = SolarTime.fromYmdHms(
            now.year, now.monthValue, now.dayOfMonth,
            now.hour, now.minute, now.second
        )
        val today = LocalDate.of(now.year, now.monthValue, now.dayOfMonth)
        val term = solarTime.term
        val termDate = LocalDate.of(term.solarDay.year, term.solarDay.month, term.solarDay.day)
        val termDay = (ChronoUnit.DAYS.between(termDate, today) + 1).toInt()
        val nextTerm = (-1..1)
            .flatMap { offset -> (0 until 24).map { SolarTerm.fromIndex(now.year + offset, it) } }
            .map { it to LocalDate.of(it.solarDay.year, it.solarDay.month, it.solarDay.day) }
            .filter { it.second.isAfter(today) }
            .minByOrNull { it.second }
        val lunarDay = solarTime.lunarHour.toString()
            .substringAfter("年").removeSuffix("时").dropLast(2)

        view.findViewById<RoundedImageView>(R.id.termThumb)
            .setImageResource(SolarTermBackground.res(term.name))
        view.findViewById<TextView>(R.id.termTitle).text = "${term.name} · 第 $termDay 天"
        view.findViewById<TextView>(R.id.termSubtitle).text = nextTerm?.let {
            "距 ${it.first.name} 还有 ${ChronoUnit.DAYS.between(today, it.second)} 天 · 农历$lunarDay"
        } ?: "农历$lunarDay"
    }

    private fun showDetail(hexagram: Hexagram) {
        val lines = hexagram.lines.reversed().joinToString("\n") {
            if (it == 1) "▬▬▬▬▬▬" else "▬▬▬　▬▬▬"
        }
        val message = buildString {
            append("上卦：").append(hexagram.upper.name)
                .append("（").append(hexagram.upper.nature).append("）\n")
            append("下卦：").append(hexagram.lower.name)
                .append("（").append(hexagram.lower.nature).append("）\n\n")
            append(lines)
        }
        AlertDialog.Builder(requireContext())
            .setTitle(hexagram.name)
            .setMessage(message)
            .setPositiveButton("知道了", null)
            .show()
    }
}