package com.afterow.sanyaoyi.utils

class GuaCalculator {

    companion object {
        /** 排盘结果长度：十二宫 + 本卦、变卦、互本、互变 */
        const val RESULT_SIZE = 16

        /** 结果中本卦名称的下标 */
        const val INDEX_MAN_GUA = 12

        /** 结果中变卦名称的下标 */
        const val INDEX_BIAN_GUA = 13

        /** 结果中互本卦名称的下标 */
        const val INDEX_HU_BEN = 14

        /** 结果中互变卦名称的下标 */
        const val INDEX_HU_BIAN = 15
    }

    // region 八卦基础数据（八卦信息见 GuaInfo.kt 的 BAGUA_TABLE）

    // 64卦排列（8x8矩阵），行代表上卦，列代表下卦
    // 格式：biggua[上卦序号-1][下卦序号-1] = 卦名
    private val biggua: List<List<String>> = arrayListOf(
        listOf("乾为天", "天泽履", "天火同人", "天雷无妄", "天风姤", "天水讼", "天山遁", "天地否"),
        listOf("泽天夬", "兑为泽", "泽火革", "泽雷随", "泽风大过", "泽水困", "泽山咸", "泽地萃"),
        listOf("火天大有", "火泽睽", "离为火", "火雷噬嗑", "火风鼎", "火水未济", "火山旅", "火地晋"),
        listOf("雷天大壮", "雷泽归妹", "雷火丰", "震为雷", "雷风恒", "雷水解", "雷山小过", "雷地豫"),
        listOf("风天小畜", "风泽中孚", "风火家人", "风雷益", "巽为风", "风水涣", "风山渐", "风地观"),
        listOf("水天需", "水泽节", "水火既济", "水雷屯", "水风井", "坎为水", "水山蹇", "水地比"),
        listOf("山天大畜", "山泽损", "山火贲", "山雷颐", "山风蛊", "山水蒙", "艮为山", "山地剥"),
        listOf("地天泰", "地泽临", "地火明夷", "地雷复", "地风升", "地水师", "地山谦", "坤为地")
    )
    // endregion

    /**
     * 根据上下卦序号获取完整卦名
     * @param shanggua 上卦序号（1-8）
     * @param xiagua 下卦序号（1-8）
     * @return 组合后的卦名，如"乾为天"
     */
    private fun indexBigGua(shanggua: Int, xiagua: Int): String {
        return biggua[shanggua - 1][xiagua - 1] // 矩阵索引从0开始
    }

    /** 根据三爻阴阳查找对应的八卦信息 */
    private fun findKeyByValue(targetValue: List<Int>): GuaInfo? = findGua(targetValue)

    // region 核心计算逻辑
    /**
     * 计算卦象变化并生成十二宫和四卦结果
     * @param targetValue 初始爻值列表（3位，数值奇偶决定阴阳）
     * @param yaobianList 动爻位置列表（从0开始的索引，0表示最下爻）
     * @return 包含12宫名称和4个卦名的列表（顺序：子-亥宫 + 本卦+变卦+互本+互变）
     */
    fun toggleElement(targetValue: List<Int>, yaobianList: List<Int>): List<String> {
        // 将初始爻值转换为二进制（本卦）
        // 奇数为阳（1），偶数为阴（0），顺序从下到上
        val originalBinary: MutableList<Int> = targetValue.map { if (it % 2 == 0) 0 else 1 }.toMutableList()

        // region 计算变卦（应用动爻变化）
        val tmpList: MutableList<Int> = originalBinary.toMutableList()
        yaobianList.forEach { yaobian ->
            // 动爻位置从下往上（0=最下爻），翻转阴阳；越界索引忽略
            if (yaobian in tmpList.indices) {
                tmpList[yaobian] = if (tmpList[yaobian] == 1) 0 else 1
            }
        }
        val bianGua: GuaInfo = findKeyByValue(tmpList) ?: return listOf("变卦未找到")
        // endregion

        // region 获取本卦信息
        val manGua: GuaInfo = findKeyByValue(originalBinary) ?: return listOf("本卦未找到")
        // endregion

        // region 计算互卦（本卦和变卦的中间爻组合）
        // 互本卦：取本卦的2-4爻（索引1,2）和变卦的中间爻（索引1）
        val huBenElements: List<Int> = listOf(originalBinary[1], originalBinary[2], tmpList[0])
        val huBen: GuaInfo = findKeyByValue(huBenElements) ?: return listOf("互本未找到")

        // 互变卦：在互本卦基础上应用相同动爻变化
        val huBianElements: MutableList<Int> = huBenElements.toMutableList()
        // region 计算变卦（应用动爻变化）
        yaobianList.forEach { yaobian ->
            // 确保动爻位置在0-2范围内（互卦只有3爻）
            if (yaobian in 0..2) {
                huBianElements[yaobian] = if (huBianElements[yaobian] == 1) 0 else 1
            }
        }
        val huBian: GuaInfo = findKeyByValue(huBianElements) ?: return listOf("互变未找到")
        // endregion

        // 获取各卦的序号（用于后续组合计算）
        val ixman: Int = manGua.index      // 本卦序号
        val ixbianGua: Int = bianGua.index // 变卦序号
        val ixhuBen: Int = huBen.index     // 互本卦序号
        val ixhuBian: Int = huBian.index   // 互变卦序号

        // region 生成十二宫名称（通过不同卦序组合）
        // 处理卦名后缀（取卦名最后1-2个字）
        fun takeLastBasedOnLength(input: String): String {
            return if (input.length >= 4) input.takeLast(2) else input.takeLast(1)
        }

        // 十二宫计算规则（通过不同卦序组合生成）
        val ziGong: String = takeLastBasedOnLength(indexBigGua(ixbianGua, ixhuBian))
        val chouGong: String = takeLastBasedOnLength(indexBigGua(ixman, ixhuBen))
        val yinGong: String = takeLastBasedOnLength(indexBigGua(ixbianGua, ixhuBen))
        val maoGong: String = takeLastBasedOnLength(indexBigGua(ixhuBian, ixhuBen))

        val chenGong: String = takeLastBasedOnLength(indexBigGua(ixbianGua, ixman))
        val siGong: String = takeLastBasedOnLength(indexBigGua(ixhuBian, ixman))
        val wuGong: String = takeLastBasedOnLength(indexBigGua(ixhuBen, ixman))
        val weiGong: String = takeLastBasedOnLength(indexBigGua(ixhuBian, ixbianGua))

        val shenGong: String = takeLastBasedOnLength(indexBigGua(ixhuBen, ixbianGua))
        val youGong: String = takeLastBasedOnLength(indexBigGua(ixman, ixbianGua))
        val xuGong: String = takeLastBasedOnLength(indexBigGua(ixhuBen, ixhuBian))
        val haiGong: String = takeLastBasedOnLength(indexBigGua(ixman, ixhuBian))
        // endregion

        return listOf(
            ziGong, chouGong, yinGong, maoGong,
            chenGong, siGong, wuGong, weiGong,
            shenGong, youGong, xuGong, haiGong,
            manGua.name,   // 本卦名称
            bianGua.name,  // 变卦名称
            huBen.name,    // 互本卦名称
            huBian.name    // 互变卦名称
        )
    }
    // endregion
}