package com.afterow.sanyaoyi.utils


class GuaCalculator2 {

    // 64卦排列（8x8矩阵）
    private val bigGua = listOf(
        listOf("乾为天", "天泽履", "天火同人", "天雷无妄", "天风姤", "天水讼", "天山遁", "天地否"),
        listOf("泽天夬", "兑为泽", "泽火革", "泽雷随", "泽风大过", "泽水困", "泽山咸", "泽地萃"),
        listOf("火天大有", "火泽睽", "离为火", "火雷噬嗑", "火风鼎", "火水未济", "火山旅", "火地晋"),
        listOf("雷天大壮", "雷泽归妹", "雷火丰", "震为雷", "雷风恒", "雷水解", "雷山小过", "雷地豫"),
        listOf("风天小畜", "风泽中孚", "风火家人", "风雷益", "巽为风", "风水涣", "风山渐", "风地观"),
        listOf("水天需", "水泽节", "水火既济", "水雷屯", "水风井", "坎为水", "水山蹇", "水地比"),
        listOf("山天大畜", "山泽损", "山火贲", "山雷颐", "山风蛊", "山水蒙", "艮为山", "山地剥"),
        listOf("地天泰", "地泽临", "地火明夷", "地雷复", "地风升", "地水师", "地山谦", "坤为地")
    )

    // 根据上下卦序号获取完整卦名
    private fun indexBigGua(shanggua: Int, xiagua: Int): String {
        return bigGua[shanggua - 1][xiagua - 1]
    }

    // 获取卦名的最后一个字
    private fun takeLastBasedOnLength(input: String): String {
        return if (input.length >= 4) input.takeLast(2) else input.takeLast(1)
    }

    // 根据三爻阴阳查找对应的八卦信息
    private fun findKeyByValue(targetValue: List<Int>): GuaInfo? = findGua(targetValue)

    // 核心计算函数 - 添加动爻列表参数
    fun calculateGua(numsList: List<Int>, yaobianList: List<Int> = emptyList()): List<String> {
        // 1. 计算奇偶性（0为偶，1为奇）
        val parityList = numsList.map { if (it % 2 == 0) 0 else 1 }

        // 2. 找到本卦信息
        val benGua = findKeyByValue(parityList) ?: return listOf("未找到对应的卦")

        // 3. 提取本卦的三爻阴阳
        val targetValue = benGua.lines

        // 4. 计算变卦 - 支持动爻列表
        val tmpList = targetValue.toMutableList()

        // 如果有传入动爻列表，使用动爻列表
        if (yaobianList.isNotEmpty()) {
            yaobianList.forEach { yaobian ->
                if (yaobian in 0..2) {
                    tmpList[yaobian] = if (tmpList[yaobian] == 1) 0 else 1
                }
            }
        }
        // 如果没有传入动爻列表，使用原来的模3方法
        else {
            val totalSum = tmpList.sum()
            val yaobian = totalSum % 3
            tmpList[yaobian] = if (tmpList[yaobian] == 1) 0 else 1
        }

        val bianGua = findKeyByValue(tmpList) ?: return listOf("未找到变卦")

        // 5. 计算互卦
        val flattenedList = targetValue + tmpList
        val huBen = findKeyByValue(flattenedList.subList(1, 4)) ?: return listOf("未找到互本卦")
        val huBian = findKeyByValue(flattenedList.subList(2, 5)) ?: return listOf("未找到互变卦")

        // 6. 获取各卦的序号
        val ixman = benGua.index
        val ixbianGua = bianGua.index
        val ixhuBen = huBen.index
        val ixhuBian = huBian.index

        // 7. 计算十二宫
        val ziGong = takeLastBasedOnLength(indexBigGua(ixbianGua, ixhuBian))
        val chouGong = takeLastBasedOnLength(indexBigGua(ixman, ixhuBen))
        val yinGong = takeLastBasedOnLength(indexBigGua(ixbianGua, ixhuBen))
        val maoGong = takeLastBasedOnLength(indexBigGua(ixhuBian, ixhuBen))
        val chenGong = takeLastBasedOnLength(indexBigGua(ixbianGua, ixman))
        val siGong = takeLastBasedOnLength(indexBigGua(ixhuBian, ixman))
        val wuGong = takeLastBasedOnLength(indexBigGua(ixhuBen, ixman))
        val weiGong = takeLastBasedOnLength(indexBigGua(ixhuBian, ixbianGua))
        val shenGong = takeLastBasedOnLength(indexBigGua(ixhuBen, ixbianGua))
        val youGong = takeLastBasedOnLength(indexBigGua(ixman, ixbianGua))
        val xuGong = takeLastBasedOnLength(indexBigGua(ixhuBen, ixhuBian))
        val haiGong = takeLastBasedOnLength(indexBigGua(ixman, ixhuBian))

        // 8. 返回结果列表
        return listOf(
            ziGong, chouGong, yinGong, maoGong,
            chenGong, siGong, wuGong, weiGong,
            shenGong, youGong, xuGong, haiGong,
            benGua.name,   // 本卦名称
            bianGua.name,  // 变卦名称
            huBen.name,    // 互本卦名称
            huBian.name    // 互变卦名称
        )
    }
}