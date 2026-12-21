package com.afterow.sanyaoyi.data

import android.content.Context
import androidx.core.content.edit

/**
 * 卦例编辑浮窗的草稿持久化。
 *
 * 从 RecordEditorSheet 抽出的存储层：只负责「按 key 读写五项输入」，
 * 不碰视图、不碰校验规则；浮窗自身只决定 key 与何时保存/清除。
 *
 * key 的语义：编辑已有卦例按 recordId 隔离；新建按卦盘参数隔离（未入库前无 id）。
 */
object RecordDraftStore {

    /** 草稿持久化文件（测试可直接读取以断言草稿是否被清理） */
    const val DRAFT_PREFS = "record_drafts"

    data class Draft(
        val question: String,
        val judgment: String,
        val feedback: String,
        val verification: String,
        val verifyDate: String
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(DRAFT_PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, key: String, draft: Draft) {
        prefs(context).edit {
            putString("${key}_q", draft.question)
            putString("${key}_j", draft.judgment)
            putString("${key}_f", draft.feedback)
            putString("${key}_v", draft.verification)
            putString("${key}_d", draft.verifyDate)
        }
    }

    fun load(context: Context, key: String): Draft? {
        val sp = prefs(context)
        val question = sp.getString("${key}_q", null) ?: return null
        return Draft(
            question = question,
            judgment = sp.getString("${key}_j", "") ?: "",
            feedback = sp.getString("${key}_f", "") ?: "",
            verification = sp.getString("${key}_v", Verification.PENDING) ?: Verification.PENDING,
            verifyDate = sp.getString("${key}_d", "") ?: ""
        )
    }

    fun clear(context: Context, key: String) {
        prefs(context).edit {
            remove("${key}_q")
            remove("${key}_j")
            remove("${key}_f")
            remove("${key}_v")
            remove("${key}_d")
        }
    }

    /** 测试用：清空全部草稿，保证用例隔离 */
    fun clearAll(context: Context) {
        prefs(context).edit { clear() }
    }
}
