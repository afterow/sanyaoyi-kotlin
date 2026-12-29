package com.afterow.sanyaoyi.data

import android.content.Context
import androidx.core.content.edit
import com.afterow.sanyaoyi.security.SecretStore

/**
 * AI 解读配置持久化。
 *
 * 设计原则（合规/隐私优先）：
 * - 用户自带 Key（DeepSeek 或任意 OpenAI 兼容端点），应用不内置任何收费 API；
 * - 排盘数据直连用户填写的端点，**不经过我方任何服务器**；
 * - Key 经 [SecretStore] 用 AndroidKeyStore 里的 AES/GCM 密钥加密后存入应用私有
 *   SharedPreferences（MODE_PRIVATE）；旧版本留下的明文值仍可读，下次保存自动加密覆盖。
 */
object AiConfig {
    private const val PREFS = "ai"
    private const val KEY_API_KEY = "apiKey"
    private const val KEY_BASE_URL = "baseUrl"
    private const val KEY_MODEL = "model"

    const val DEFAULT_BASE_URL = "https://api.deepseek.com"
    const val DEFAULT_MODEL = "deepseek-chat"

    data class Config(
        val apiKey: String,
        val baseUrl: String,
        val model: String
    ) {
        val isValid: Boolean get() = apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
        val maskedKey: String get() = if (apiKey.length <= 8) "••••" else
            apiKey.take(4) + "••••" + apiKey.takeLast(4)
        /** 规范化端点：去尾斜杠，兼容用户填了 /v1 的情况 */
        val normalizedBaseUrl: String get() = baseUrl.trim().trimEnd('/')
    }

    fun get(context: Context): Config {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Config(
            apiKey = SecretStore.get(p, KEY_API_KEY),
            baseUrl = p.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL,
            model = p.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        )
    }

    fun save(context: Context, apiKey: String, baseUrl: String, model: String) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        SecretStore.put(p, KEY_API_KEY, apiKey.trim())
        p.edit {
            putString(KEY_BASE_URL, baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL })
            putString(KEY_MODEL, model.trim().ifBlank { DEFAULT_MODEL })
        }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            remove(KEY_API_KEY)
        }
    }

    // ---- 提示词版本管理 ----
    // 每类（gua/bazi）记住一个默认版本 id；每个版本的 system 文本可被用户覆盖。
    // 覆盖值 key 形如 prompt_gua_classic；未覆盖时返回 null，由 AiPrompts 回退到内置。

    private fun versionKey(kind: String) = "version_$kind"
    private fun promptKey(kind: String, versionId: String) = "prompt_${kind}_${versionId}"

    /** 读取某类的默认版本 id；未设置时由调用方回退到内置第一个版本 */
    fun getVersionId(context: Context, kind: String): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(versionKey(kind), null)

    fun saveVersionId(context: Context, kind: String, versionId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(versionKey(kind), versionId)
        }
    }

    /** 用户对某版本 system 的自定义内容；null/空表示未覆盖，用内置 */
    fun getCustomPrompt(context: Context, kind: String, versionId: String): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(promptKey(kind, versionId), null)

    fun saveCustomPrompt(context: Context, kind: String, versionId: String, text: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(promptKey(kind, versionId), text)
        }
    }

    fun clearCustomPrompt(context: Context, kind: String, versionId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            remove(promptKey(kind, versionId))
        }
    }
}
