package com.afterow.sanyaoyi.utils

import com.afterow.sanyaoyi.R

/**
 * 二十四节气背景图：按节气名取对应水墨图。
 */
object SolarTermBackground {

    fun res(name: String): Int = when (name) {
        "立春" -> R.drawable.jieqi_lichun
        "雨水" -> R.drawable.jieqi_yushui
        "惊蛰" -> R.drawable.jieqi_jingzhe
        "春分" -> R.drawable.jieqi_chunfen
        "清明" -> R.drawable.jieqi_qingming
        "谷雨" -> R.drawable.jieqi_guyu
        "立夏" -> R.drawable.jieqi_lixia
        "小满" -> R.drawable.jieqi_xiaoman
        "芒种" -> R.drawable.jieqi_mangzhong
        "夏至" -> R.drawable.jieqi_xiazhi
        "小暑" -> R.drawable.jieqi_xiaoshu
        "大暑" -> R.drawable.jieqi_dashu
        "立秋" -> R.drawable.jieqi_liqiu
        "处暑" -> R.drawable.jieqi_chushu
        "白露" -> R.drawable.jieqi_bailu
        "秋分" -> R.drawable.jieqi_qiufen
        "寒露" -> R.drawable.jieqi_hanlu
        "霜降" -> R.drawable.jieqi_shuangjiang
        "立冬" -> R.drawable.jieqi_lidong
        "小雪" -> R.drawable.jieqi_xiaoxue
        "大雪" -> R.drawable.jieqi_daxue
        "冬至" -> R.drawable.jieqi_dongzhi
        "小寒" -> R.drawable.jieqi_xiaohan
        "大寒" -> R.drawable.jieqi_dahan
        else -> R.drawable.jieqi_lichun
    }
}
