package com.afterow.sanyaoyi.utils

import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

/** 五行配色，沿用传统排盘的红黄蓝绿配色；色值来自 colors.xml */
object ElementColors {
    fun of(element: String, dark: Boolean = false): Int = when (element) {
        "木" -> AppColors.c(if (dark) R.color.c_74c48c else R.color.c_1b8a3a)
        "火" -> AppColors.c(if (dark) R.color.c_e38a7b else R.color.c_c62828)
        "土" -> AppColors.c(if (dark) R.color.c_cba478 else R.color.c_8d6e2f)
        "金" -> AppColors.c(if (dark) R.color.c_d9be84 else R.color.c_c08a00)
        else -> AppColors.c(if (dark) R.color.c_7fafd6 else R.color.c_1565c0)
    }
}
