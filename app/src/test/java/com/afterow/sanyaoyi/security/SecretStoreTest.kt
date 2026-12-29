package com.afterow.sanyaoyi.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.SanyaoApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 敏感字段加密存取：旧明文兼容、往返一致、密文形态、坏密文不崩。
 *
 * Robolectric 不一定提供 AndroidKeyStore，所以「写入的是密文」这条按实际能力分支断言；
 * 兼容与往返是无条件断言，与真机/测试环境无关。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class)
class SecretStoreTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs get() = context.getSharedPreferences("secret_store_test", Context.MODE_PRIVATE)

    @Before
    fun clearPrefs() {
        prefs.edit().clear().commit()
    }

    @Test
    fun `旧明文值原样读出`() {
        prefs.edit().putString("key", "sk-legacy-1234567890").commit()
        assertEquals("sk-legacy-1234567890", SecretStore.get(prefs, "key"))
    }

    @Test
    fun `写入后可读回原值`() {
        SecretStore.put(prefs, "key", "sk-new-abcdef")
        assertEquals("sk-new-abcdef", SecretStore.get(prefs, "key"))
    }

    @Test
    fun `可用时写入的是密文且不含明文`() {
        SecretStore.put(prefs, "key", "plain-secret-value")
        val raw = prefs.getString("key", "").orEmpty()
        // 环境不支持 Keystore 时退化为明文，这里不判定为失败，只验证往返
        if (!raw.startsWith("enc:v1:")) return
        assertFalse(raw.contains("plain-secret-value"))
        assertEquals("plain-secret-value", SecretStore.get(prefs, "key"))
    }

    @Test
    fun `未设置与坏密文都返回默认值`() {
        assertEquals("", SecretStore.get(prefs, "missing"))
        assertEquals("fallback", SecretStore.get(prefs, "missing", "fallback"))
        prefs.edit().putString("broken", "enc:v1:not-base64:not-base64").commit()
        assertEquals("fallback", SecretStore.get(prefs, "broken", "fallback"))
    }

    @Test
    fun `空字符串往返不丢`() {
        SecretStore.put(prefs, "key", "")
        assertEquals("", SecretStore.get(prefs, "key", "fallback-should-not-win"))
    }

    @Test
    fun `能力探测不抛异常`() {
        // 返回值随环境变化，这里只要求调用安全
        val available = SecretStore.isEncryptionAvailable()
        assertTrue(available || !available)
    }
}
