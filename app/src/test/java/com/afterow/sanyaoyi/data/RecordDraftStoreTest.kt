package com.afterow.sanyaoyi.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 卦例编辑浮窗的草稿持久化。
 *
 * 草稿是「输入到一半切走」的唯一保护：key 用错会让新建卦例串到别的记录上，
 * 清理不干净会让下次打开浮窗冒出上次的旧文案。这里钉住 key 隔离、
 * 缺省值回退和清除语义。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordDraftStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun reset() {
        RecordDraftStore.clearAll(context)
    }

    private val draft = RecordDraftStore.Draft(
        question = "面试能否通过",
        judgment = "体克用，可成",
        feedback = "已接到 offer",
        verification = Verification.YES,
        verifyDate = "2026-12-20"
    )

    @Test
    fun `五项输入往返不丢字段`() {
        RecordDraftStore.save(context, "rec-42", draft)
        assertEquals(draft, RecordDraftStore.load(context, "rec-42"))
    }

    @Test
    fun `没有草稿时返回 null`() {
        assertNull("未写过的 key 不应凭空产生草稿", RecordDraftStore.load(context, "never-written"))
    }

    @Test
    fun `只写了问事后其余字段回退默认值`() {
        // 旧版本草稿可能只存了问题字段，读取时不能让其它四项变成 null
        context.getSharedPreferences(RecordDraftStore.DRAFT_PREFS, Context.MODE_PRIVATE)
            .edit().putString("partial_q", "只写了问题").apply()

        val loaded = RecordDraftStore.load(context, "partial")
        assertNotNull("有问题字段就应判定草稿存在", loaded)
        assertEquals("只写了问题", loaded?.question)
        assertEquals("", loaded?.judgment)
        assertEquals("", loaded?.feedback)
        assertEquals("待验证状态应回退为 PENDING", Verification.PENDING, loaded?.verification)
        assertEquals("", loaded?.verifyDate)
    }

    @Test
    fun `不同 key 的草稿互不串写`() {
        RecordDraftStore.save(context, "rec-1", draft)
        val other = draft.copy(question = "另一条卦例", verification = Verification.NO)
        RecordDraftStore.save(context, "rec-2", other)

        assertEquals("面试能否通过", RecordDraftStore.load(context, "rec-1")?.question)
        assertEquals("另一条卦例", RecordDraftStore.load(context, "rec-2")?.question)
    }

    @Test
    fun `清除单个 key 只影响该草稿`() {
        RecordDraftStore.save(context, "rec-1", draft)
        RecordDraftStore.save(context, "rec-2", draft)

        RecordDraftStore.clear(context, "rec-1")
        assertNull("被清除的草稿不应再读到", RecordDraftStore.load(context, "rec-1"))
        assertNotNull("其它草稿必须保留", RecordDraftStore.load(context, "rec-2"))
    }

    @Test
    fun `clearAll 清空全部草稿`() {
        RecordDraftStore.save(context, "rec-1", draft)
        RecordDraftStore.save(context, "rec-2", draft)

        RecordDraftStore.clearAll(context)
        assertNull(RecordDraftStore.load(context, "rec-1"))
        assertNull(RecordDraftStore.load(context, "rec-2"))
    }
}
