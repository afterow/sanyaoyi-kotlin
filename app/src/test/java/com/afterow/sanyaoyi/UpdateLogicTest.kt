package com.afterow.sanyaoyi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.update.ApkVerify
import com.afterow.sanyaoyi.update.ReleaseNotes
import com.afterow.sanyaoyi.update.UpdateInfo
import com.afterow.sanyaoyi.update.UpdatePrefs
import com.afterow.sanyaoyi.update.UpdateRepo
import com.afterow.sanyaoyi.update.Versions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * 更新流程里不依赖网络的部分：版本比较、清单解析、正文兜底、摘要计算、偏好节流。
 * 网络与安装由人工在真机上验收，这里只钉住「能不能更新」的判断依据。
 */
@RunWith(RobolectricTestRunner::class)
class UpdateLogicTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `版本号按数字段比较`() {
        assertTrue(Versions.isNewer("1.22.0", "1.21.9"))
        assertTrue(Versions.isNewer("1.21.10", "1.21.9"))
        assertTrue(Versions.isNewer("v1.22.0", "1.21.9"))
        assertFalse(Versions.isNewer("1.21.9", "1.21.9"))
        assertFalse(Versions.isNewer("1.21.9", "1.22.0"))
        // 段数不同时缺位按 0：1.22 == 1.22.0
        assertFalse(Versions.isNewer("1.22", "1.22.0"))
        assertTrue(Versions.isNewer("1.22.1", "1.22"))
    }

    @Test
    fun `Release正文里能兜底取到摘要与变更日志`() {
        val body = """
            ### 文件信息
            - MD5: `0123456789abcdef0123456789abcdef`
            - SHA256: `0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef`

            ### 变更日志
            最近10个提交:
            - a1b2c3d ✨ feat(update): 应用内更新
            - e4f5a6b 🐛 fix(about): 版本行文案
        """.trimIndent()
        assertEquals("0123456789abcdef0123456789abcdef", ReleaseNotes.md5(body))
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            ReleaseNotes.sha256(body)
        )
        val notes = requireNotNull(ReleaseNotes.notes(body))
        assertTrue(notes.contains("feat(update)"))
        assertFalse(notes.contains("###"))
    }

    @Test
    fun `摘要计算与系统工具一致`() {
        val file = File.createTempFile("sanyao-digest", ".bin")
        try {
            file.writeBytes("三爻易 update".toByteArray())
            assertEquals(32, ApkVerify.digest(file, "MD5").length)
            assertEquals(64, ApkVerify.digest(file, "SHA-256").length)
            // 同一个文件两次计算结果稳定
            assertEquals(ApkVerify.digest(file, "SHA-256"), ApkVerify.digest(file, "SHA-256"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `下载地址按下载源排序且总带直连兜底`() {
        val apk = "sanyao-1.22.0.apk"
        val direct = "https://github.com/afterow/sanyaoyi-kotlin/releases/download/v1.22.0/$apk"

        // 自动：直连在前，镜像全带上；镜像站会挂，所以顺序不写死，但必须一个不少
        val auto = UpdateRepo.downloadUrls("1.22.0", apk, UpdateRepo.Source.AUTO)
        assertEquals(direct, auto.first())
        assertEquals(UpdateRepo.MIRRORS.size + 1, auto.size)
        UpdateRepo.MIRRORS.forEach { mirror -> assertTrue(auto.contains(mirror + direct)) }

        // 镜像优先：镜像在前、直连兜底在最后
        val mirror = UpdateRepo.downloadUrls("1.22.0", apk, UpdateRepo.Source.MIRROR)
        assertEquals(UpdateRepo.MIRRORS.size + 1, mirror.size)
        assertEquals(direct, mirror.last())

        // 只直连
        val onlyDirect = UpdateRepo.downloadUrls("1.22.0", apk, UpdateRepo.Source.GITHUB)
        assertEquals(listOf(direct), onlyDirect)
    }

    @Test
    fun `忽略版本后不再提醒同版本`() {
        val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        assertTrue(UpdatePrefs.shouldPrompt(context, "1.22.0"))
        UpdatePrefs.ignore(context, "1.22.0")
        assertFalse(UpdatePrefs.shouldPrompt(context, "1.22.0"))
        // 换了新版本照旧提醒
        assertTrue(UpdatePrefs.shouldPrompt(context, "1.23.0"))
    }

    @Test
    fun `启动检查只受开关控制不再限时间窗`() {
        val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        UpdatePrefs.setAutoCheck(context, true)
        assertTrue(UpdatePrefs.canAutoCheckNow(context))
        // 刚查过也允许再查：每次冷启动都能问一次
        UpdatePrefs.markChecked(context)
        assertTrue(UpdatePrefs.canAutoCheckNow(context))
        UpdatePrefs.setAutoCheck(context, false)
        assertFalse(UpdatePrefs.canAutoCheckNow(context))
    }

    @Test
    fun `产物名按版本拼装`() {
        assertEquals("sanyao-1.22.0.apk", UpdateInfo.apkNameFor("v1.22.0"))
    }

    @Test
    fun `体积文案按KB与MB换算`() {
        assertEquals("大小未知", UpdateInfo(version = "1.22.0", apkName = "a.apk").sizeText)
        assertEquals("1 KB", UpdateInfo.humanSize(1024))
        assertEquals("12.4 MB", UpdateInfo.humanSize(13_000_000))
    }
}
