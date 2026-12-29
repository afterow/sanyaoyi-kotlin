package com.afterow.sanyaoyi.utils

/**
 * 三爻成卦的核心计算：由三爻与动爻推出本卦、变卦、互本、互变四卦。
 *
 * 结果是一个定长数组（见 [GuaCalculator.RESULT_SIZE]），四个卦名固定落在
 * INDEX_* 下标上，排盘页与卦例列表都按这些下标取值，改动顺序会连带影响显示。
 */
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

    // region 卦象基础数据

    // 六十四卦名统一取自 HexagramCatalog（唯一的 8×8 卦名表），
    // 此处不再内置矩阵，避免同一份数据两处维护后各自漂移。

    /**
     * 根据上下卦序号获取完整卦名
     * @param shanggua 上卦序号（1-8）
     * @param xiagua 下卦序号（1-8）
     * @return 组合后的卦名，如"乾为天"
     */
    private fun indexBigGua(shanggua: Int, xiagua: Int): String {
        return HexagramCatalog.nameOf(shanggua, xiagua)
    }
    // endregion

    /** 根据三爻阴阳查找对应的八卦信息 */
    private fun findKeyByValue(targetValue: List<Int>): GuaInfo? = findGua(targetValue)

    /**
     * 与 [toggleElement] 同口径的四卦（本、之、互本、互变），供界面取爻线画卦符。
     *
     * 入参与 [toggleElement] 一致；任一步查不到卦时返回 null，调用方退回纯文字。
     */
    fun fourGua(targetValue: List<Int>, yaobianList: List<Int>): List<GuaInfo>? {
        val originalBinary: List<Int> = targetValue.map { if (it % 2 == 0) 0 else 1 }
        val bianLines = YaoFlip.bian(originalBinary, *yaobianList.toIntArray()).toList()
        val man = findGua(originalBinary) ?: return null
        val bian = findGua(bianLines) ?: return null
        val (huBen, huBian) = huGua(originalBinary, bianLines)
        return listOf(man, bian, huBen, huBian)
    }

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
        // 动爻位置从下往上（0=最下爻），翻转阴阳；越界忽略——统一走 YaoFlip
        val tmpList: MutableList<Int> =
            YaoFlip.bian(originalBinary, *yaobianList.toIntArray()).toMutableList()
        val bianGua: GuaInfo = findKeyByValue(tmpList) ?: return listOf("变卦未找到")
        // endregion

        // region 获取本卦信息
        val manGua: GuaInfo = findKeyByValue(originalBinary) ?: return listOf("本卦未找到")
        // endregion

        // region 计算互卦（统一口径：变卦在下、本卦在上拼六爻，上互=互本、下互=互变）
        val (huBen, huBian) = huGua(originalBinary, tmpList)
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