package com.afterow.sanyaoyi.security

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 敏感字段（AI Key、WebDAV 密码）的本地加密存取。
 *
 * 方案：AndroidKeyStore 里生成一把不可导出的 AES-256 密钥，字段用 AES/GCM 加密后写回
 * 原来的 SharedPreferences，值形如 `enc:v1:<base64 iv>:<base64 密文>`。
 *
 * 兼容与降级：
 * - 读到没有前缀的旧值按明文处理（老用户升级无需迁移动作），下次保存自动覆盖成密文；
 * - Keystore 不可用（极老系统、部分测试环境）时 [encrypt] 抛异常，[put] 退化为明文写入，
 *   并可通过 [isEncryptionAvailable] 观察当前是否真的加密。真机上该降级不会发生。
 * - 密文解不开（如系统密钥被清空）时 [get] 返回默认值，用户重填即可，不会崩溃。
 */
object SecretStore {

    private const val PREFIX = "enc:v1:"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "sanyaoyi_secret_v1"
    private const val GCM_TAG_BITS = 128

    /** 加密写入；Keystore 不可用时退化为明文，用法与 SharedPreferences 一致 */
    fun put(prefs: SharedPreferences, key: String, plain: String) {
        val encrypted = runCatching { encrypt(plain) }.getOrNull()
        prefs.edit { putString(key, encrypted ?: plain) }
    }

    /** 读取并解密；无前缀视为旧明文，解不开返回 [def] */
    fun get(prefs: SharedPreferences, key: String, def: String = ""): String {
        val raw = prefs.getString(key, null) ?: return def
        if (!raw.startsWith(PREFIX)) return raw
        return runCatching { decrypt(raw) }.getOrDefault(def)
    }

    /** 当前环境是否真的能加密（Keystore 可用性）；写测试与设置页提示用 */
    fun isEncryptionAvailable(): Boolean = runCatching { secretKey() != null }.getOrDefault(false)

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + b64(cipher.iv) + ":" + b64(cipherText)
    }

    private fun decrypt(raw: String): String {
        val body = raw.removePrefix(PREFIX)
        val sep = body.indexOf(':')
        require(sep > 0) { "密文格式不完整" }
        val iv = unb64(body.substring(0, sep))
        val cipherText = unb64(body.substring(sep + 1))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun unb64(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)
}
