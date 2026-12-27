package com.afterow.sanyaoyi.paipan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排盘配置弹层的规格一致性。
 *
 * [SettingsSpec] 是纯数据，界面按它渲染、控制器按 option.value 写偏好。
 * 结构一旦写错（重复 value、空 label、开关组没键、默认关闭项指向不存在的字段），
 * 界面不会报错，只是点了没反应或选项互相串位，属于很难在截图测试里发现的静默缺陷。
 */
class SettingsSpecTest {

    private val allGroups: List<SettingsSpec.Group> =
        SettingsSpec.chartTab + SettingsSpec.basicTab + SettingsSpec.majorTab

    @Test
    fun `三个页签名称唯一且与 tabGroups 一一对应`() {
        assertEquals(listOf("排盘", "基本", "细盘"), SettingsSpec.TABS)
        assertEquals("页签不应重名", SettingsSpec.TABS.size, SettingsSpec.TABS.toSet().size)
        for (i in SettingsSpec.TABS.indices) {
            assertTrue("第 $i 个页签应有内容", SettingsSpec.tabGroups(i).isNotEmpty())
        }
        // 超出范围时回落细盘页，避免索引越界崩溃
        assertEquals(SettingsSpec.majorTab, SettingsSpec.tabGroups(3))
        assertEquals(SettingsSpec.majorTab, SettingsSpec.tabGroups(-1))
    }

    @Test
    fun `每个分组都有标题与说明且类型与内容匹配`() {
        for (group in allGroups) {
            assertTrue("分组标题不能为空", group.title.isNotBlank())
            assertTrue("分组 ${group.title} 的说明不能为空", group.desc.isNotBlank())
            when (group.kind) {
                SettingsSpec.Kind.RADIO -> {
                    assertTrue("单选组 ${group.title} 至少要两个选项", group.options.size >= 2)
                    assertTrue("单选组 ${group.title} 不应带开关项", group.toggles.isEmpty())
                }
                SettingsSpec.Kind.TOGGLE -> {
                    assertTrue("开关组 ${group.title} 至少一个开关", group.toggles.isNotEmpty())
                    assertTrue("开关组 ${group.title} 不应带选项", group.options.isEmpty())
                }
            }
        }
    }

    @Test
    fun `单选选项的取值与文案都非空`() {
        for (group in allGroups.filter { it.kind == SettingsSpec.Kind.RADIO }) {
            for (option in group.options) {
                assertTrue("${group.title} 的选项取值不能为空", option.value.isNotBlank())
                assertFalse("${group.title} 的选项文案为空（value=${option.value}）", option.label.isBlank())
            }
            // 「四柱流运格式」把三行合并成一组，value 会跨行重复，只能在行内保证唯一
            if (group.title != "四柱流运格式") {
                val values = group.options.map { it.value }
                assertEquals("${group.title} 的选项取值重复", values.size, values.toSet().size)
            }
        }
    }

    @Test
    fun `四柱流运格式三行合并后仍按行成对`() {
        val merged = SettingsSpec.chartTab.first { it.title == "四柱流运格式" }
        assertEquals("三行各两个选项", SettingsSpec.formatRows.size * 2, merged.options.size)
        for (row in SettingsSpec.formatRows) {
            val values = row.options.map { it.value }
            assertEquals("${row.title} 只允许两个互斥取值", listOf("0", "1"), values)
        }
    }

    @Test
    fun `开关组的键唯一且名称非空`() {
        for (group in allGroups.filter { it.kind == SettingsSpec.Kind.TOGGLE }) {
            val keys = group.toggles.map { it.first }
            assertEquals("开关组 ${group.title} 的键重复", keys.size, keys.toSet().size)
            for ((key, label) in group.toggles) {
                assertTrue("开关键不能为空", key.isNotBlank())
                assertTrue("开关 ${group.title}/${key} 的名称不能为空", label.isNotBlank())
            }
        }
    }

    @Test
    fun `人元司令选项与偏好表逐项对齐`() {
        assertEquals(
            "弹层选项必须覆盖 PaipanPrefs 全部流派且顺序一致",
            PaipanPrefs.REN_YUAN.map { it.value },
            SettingsSpec.renYuanOptions.map { it.value }
        )
        PaipanPrefs.REN_YUAN.zip(SettingsSpec.renYuanOptions).forEach { (src, opt) ->
            assertEquals("${src.value} 的短名不一致", src.short, opt.label)
            assertEquals("${src.value} 的说明不一致", src.hint, opt.sub)
        }
    }

    @Test
    fun `晚子时界定选项对应偏好常量`() {
        assertEquals(
            listOf(PaipanPrefs.SECT_NEXT_DAY.toString(), PaipanPrefs.SECT_SAME_DAY.toString()),
            SettingsSpec.sectOptions.map { it.value }
        )
        assertFalse("两个界定方式不能是同一个值", PaipanPrefs.SECT_NEXT_DAY == PaipanPrefs.SECT_SAME_DAY)
    }

    @Test
    fun `盘样式选项只有方框与圆形两种`() {
        for (title in listOf("九爻盘样式", "小成图盘样式")) {
            val group = SettingsSpec.chartTab.first { it.title == title }
            assertEquals("$title 应提供两种形态", listOf("box", "wheel"), group.options.map { it.value })
        }
    }

    @Test
    fun `默认关闭的细盘字段必须真实存在`() {
        val known = PaipanPrefs.MAJOR_FIELDS.map { it.first }.toSet()
        for (key in PaipanPrefs.MAJOR_DEFAULT_OFF) {
            assertTrue("默认关闭的字段 $key 不在细盘字段表里", key in known)
        }
    }

    @Test
    fun `基本与细盘字段表的键各自唯一`() {
        for ((name, fields) in listOf("基本" to PaipanPrefs.BASIC_FIELDS, "细盘" to PaipanPrefs.MAJOR_FIELDS)) {
            val keys = fields.map { it.first }
            assertEquals("$name 字段键重复", keys.size, keys.toSet().size)
            assertTrue("$name 字段必须有中文名称", fields.all { it.second.isNotBlank() })
        }
    }
}
