package com.afterow.sanyaoyi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.BackupManager
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.data.WebDavClient
import com.afterow.sanyaoyi.data.WebDavConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** 备份核心：导出→导入往返保真、偏好还原、合并去重、格式校验 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupManagerTest {

    private fun ctx() = ApplicationProvider.getApplicationContext<Context>()

    private fun sample(idTag: String) = DivinationRecord(
        createdAt = 1700000000000L,
        source = RecordSource.TIME,
        dateTime = "2026-12-12T12:27:00",
        lines = "2,7,$idTag",
        changingLines = "1",
        chart = "主|互|变|错|综",
        manGua = "乾", bianGua = "坤",
        question = "所问 $idTag", judgment = "断语 $idTag", feedback = "反馈 $idTag",
        verification = Verification.YES, verifyDate = "2026-12-20"
    )

    @Test
    fun `导出导入往返保真且偏好类型不丢失`() {
        val context = ctx()
        // 写入偏好（覆盖多种类型）
        context.getSharedPreferences("paipan", Context.MODE_PRIVATE).edit()
            .putString("sect", "next").putInt("count", 3).putBoolean("flag", true)
            .putLong("big", 999L).putFloat("ratio", 1.5f)
            .putStringSet("tags", setOf("a", "b")).apply()

        val json = runBlocking(Dispatchers.IO) { BackupManager.export(context, "1.16.5") }
        val summary = BackupManager.inspect(json)
        assertTrue("应能解析概览", summary.appVersion == "1.16.5")

        // 改动偏好，导入后应被备份值覆盖还原
        context.getSharedPreferences("paipan", Context.MODE_PRIVATE).edit().putString("sect", "changed").apply()
        runBlocking(Dispatchers.IO) { BackupManager.import(context, json) }
        val restored = context.getSharedPreferences("paipan", Context.MODE_PRIVATE)
        assertEquals("字符串还原", "next", restored.getString("sect", ""))
        assertEquals("整型还原", 3, restored.getInt("count", -1))
        assertEquals("布尔还原", true, restored.getBoolean("flag", false))
        assertEquals("长整型还原", 999L, restored.getLong("big", -1))
        assertEquals("浮点还原", 1.5f, restored.getFloat("ratio", 0f))
        assertEquals("集合还原", setOf("a", "b"), restored.getStringSet("tags", emptySet()))
    }

    @Test
    fun `切页震动开关随备份还原`() {
        val context = ctx()
        // 关掉切页震动后导出：paipan 偏好整表进备份，新键应自动带上
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setSwitchVibrate(context, false)
        val json = runBlocking(Dispatchers.IO) { BackupManager.export(context, "1.21.0") }
        assertTrue("备份里应含切页震动的键", json.contains("switch_vibrate"))

        // 本机重新打开，导入旧备份后应回到备份里的「关」
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setSwitchVibrate(context, true)
        runBlocking(Dispatchers.IO) { BackupManager.import(context, json) }
        assertEquals("导入后应为关", false, com.afterow.sanyaoyi.paipan.PaipanPrefs.switchVibrate(context))
    }

    @Test
    fun `阅读进度随备份导出并恢复`() {
        val context = ctx()
        val reader = context.getSharedPreferences("book_reader", Context.MODE_PRIVATE)
        // 模拟读到某书的 63% + 字号/主题设置
        reader.edit()
            .putFloat("prog_渊海子平", 0.63f)
            .putFloat("prog_子平真诠", 0.18f)
            .putFloat("size", 18f)
            .putInt("theme", 2)
            .apply()

        val json = runBlocking(Dispatchers.IO) { BackupManager.export(context, "1.17.2") }
        val summary = BackupManager.inspect(json)
        assertTrue("概览应统计到 book_reader 的条目", summary.prefCount >= 4)

        // 抹掉进度后导入，应恢复
        reader.edit().clear().apply()
        runBlocking(Dispatchers.IO) { BackupManager.import(context, json) }
        assertEquals("渊海子平进度恢复", 0.63f, reader.getFloat("prog_渊海子平", 0f), 0.001f)
        assertEquals("子平真诠进度恢复", 0.18f, reader.getFloat("prog_子平真诠", 0f), 0.001f)
        assertEquals("字号恢复", 18f, reader.getFloat("size", 0f), 0.001f)
        assertEquals("主题恢复", 2, reader.getInt("theme", -1))
    }

    @Test
    fun `导入卦例按指纹合并去重`() {
        val context = ctx()
        val dao = AppDatabase.get(context).recordDao()
        val before = runBlocking(Dispatchers.IO) { dao.getAll().size }

        // 构造一份含「库里必定不存在」卦例的备份（用时间戳做唯一指纹）
        val uniqueTag = (System.nanoTime() % 100000).toString()
        val record = sample(uniqueTag)
        val json = org.json.JSONObject().apply {
            put("format", BackupManager.FORMAT)
            put("version", BackupManager.VERSION)
            put("exportedAt", "2026-12-15T10:00:00")
            put("appVersion", "1.16.5")
            put("records", org.json.JSONArray().put(org.json.JSONObject().apply {
                put("createdAt", record.createdAt)
                put("source", record.source)
                put("dateTime", record.dateTime)
                put("lines", record.lines)
                put("changingLines", record.changingLines)
                put("chart", record.chart)
                put("manGua", record.manGua)
                put("bianGua", record.bianGua)
                put("question", record.question)
                put("judgment", record.judgment)
                put("feedback", record.feedback)
                put("verification", record.verification)
                put("verifyDate", record.verifyDate)
            }))
            put("prefs", org.json.JSONObject())
        }.toString()

        // 导入两次：第一次新增 1 条，第二次全部按指纹跳过
        val (added1, skipped1) = runBlocking(Dispatchers.IO) { BackupManager.import(context, json) }
        val (added2, skipped2) = runBlocking(Dispatchers.IO) { BackupManager.import(context, json) }
        assertEquals("首次导入应新增 1 条", 1, added1)
        assertEquals("首次导入跳过 0 条", 0, skipped1)
        assertEquals("重复导入不应新增", 0, added2)
        assertEquals("重复导入应按指纹跳过 1 条", 1, skipped2)
        assertTrue("总数应正确增长", runBlocking(Dispatchers.IO) { dao.getAll().size } >= before + 1)
    }

    @Test
    fun `拒绝非本应用与损坏的备份`() {
        val context = ctx()
        val badJson = """{"format":"other-app","version":1,"records":[]}"""
        val result = runCatching { BackupManager.import(context, badJson) }
        assertTrue("非本应用备份应被拒绝", result.isFailure)

        val broken = runCatching { BackupManager.inspect("not json at all") }
        assertTrue("损坏 JSON 应被拒绝", broken.isFailure)
    }

    @Test
    fun `WebDAV 配置存取往返`() {
        val context = ctx()
        WebDavConfig.save(context, "https://dav.example.com/backup/", "user1", "pwd", "/myfolder/")
        val c = WebDavConfig.get(context)
        assertEquals("URL 去尾斜杠", "https://dav.example.com/backup", c.url)
        assertEquals("用户名", "user1", c.user)
        assertEquals("密码", "pwd", c.password)
        assertEquals("文件夹名去斜杠", "myfolder", c.normalizedFolder)
        assertTrue("配置应有效", c.isValid)
    }

    @Test
    fun `备份文件名按时间戳命名`() {
        val name = WebDavClient.backupFileName(java.time.LocalDateTime.of(2026, 12, 15, 10, 28, 30))
        assertEquals("backup_20261215_102830.json", name)
    }

    @Test
    fun `列出远端备份按时间倒序且过滤非备份文件`() {
        val xml = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:">
  <d:response>
    <d:href>/sanyaoyi/backup_20261214_090000.json</d:href>
    <d:propstat><d:prop>
      <d:getlastmodified>Mon, 14 Dec 2026 09:00:00 GMT</d:getlastmodified>
      <d:getcontentlength>2048</d:getcontentlength>
    </d:prop></d:propstat>
  </d:response>
  <d:response>
    <d:href>/sanyaoyi/backup_20261215_102830.json</d:href>
    <d:propstat><d:prop>
      <d:getlastmodified>Tue, 15 Dec 2026 10:28:30 GMT</d:getlastmodified>
      <d:getcontentlength>4096</d:getcontentlength>
    </d:prop></d:propstat>
  </d:response>
  <d:response>
    <d:href>/sanyaoyi/notes.txt</d:href>
    <d:propstat><d:prop><d:getcontentlength>100</d:getcontentlength></d:prop></d:propstat>
  </d:response>
</d:multistatus>"""

        val conn = object : java.net.HttpURLConnection(java.net.URL("https://example.com")) {
            override fun getResponseCode() = 207
            override fun getInputStream() = xml.byteInputStream()
            override fun getRequestMethod() = "PROPFIND"
            override fun setRequestMethod(method: String?) {}
            override fun setRequestProperty(key: String?, value: String?) {}
            override fun disconnect() {}
            override fun connect() {}
            override fun usingProxy() = false
        }
        WebDavClient.connectionFactory = { conn }
        try {
            val cfg = WebDavConfig.Config("https://dav.example.com", "u", "p", "sanyaoyi")
            val list = WebDavClient.listBackups(cfg)
            assertEquals("只保留 2 个备份文件", 2, list.size)
            assertEquals("最新在前", "backup_20261215_102830.json", list[0].name)
            assertEquals("大小解析", 4096L, list[0].size)
        } finally {
            WebDavClient.connectionFactory = null
        }
    }
}
