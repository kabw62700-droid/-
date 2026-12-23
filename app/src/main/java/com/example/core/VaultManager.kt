package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class VaultKey(
    val storageKey: String,
    val labelAr: String,
    val categoryAr: String,
    val hint: String,
    val secret: Boolean = true
) {
    OPENAI_API_KEY("openai_api_key", "مفتاح OpenAI API", "نماذج الذكاء", "sk-...", true),
    OPENAI_MODEL("openai_model", "نموذج OpenAI", "نماذج الذكاء", "gpt-4o-mini", false),
    DEEPSEEK_API_KEY("deepseek_api_key", "مفتاح DeepSeek API", "نماذج الذكاء", "sk-...", true),
    DEEPSEEK_MODEL("deepseek_model", "نموذج DeepSeek", "نماذج الذكاء", "deepseek-chat", false),
    GROQ_API_KEY("groq_api_key", "مفتاح Groq API", "نماذج الذكاء", "gsk_...", true),
    GROQ_MODEL("groq_model", "نموذج Groq", "نماذج الذكاء", "llama-3.3-70b-versatile", false),
    CUSTOM_AI_URL("custom_ai_url", "رابط خادم AI مخصص (OpenAI-compatible)", "نماذج الذكاء", "https://your-server/v1", false),
    CUSTOM_AI_KEY("custom_ai_key", "مفتاح الخادم المخصص", "نماذج الذكاء", "Bearer token", true),
    CUSTOM_AI_MODEL("custom_ai_model", "اسم النموذج المخصص", "نماذج الذكاء", "qwen2.5:latest", false),
    CUSTOM_IMAGE_URL("custom_image_url", "نقطة نهاية توليد الصور المخصصة", "الوسائط", "https://your-server/v1/images/generations", false),
    CUSTOM_VIDEO_URL("custom_video_url", "نقطة نهاية توليد الفيديو المخصصة", "الوسائط", "https://your-server/v1/videos/generations", false),
    CUSTOM_MEDIA_KEY("custom_media_key", "مفتاح نقطة نهاية الوسائط", "الوسائط", "API key", true),
    TELEGRAM_BOT_TOKEN("telegram_bot_token", "رمز بوت Telegram (Bot Token)", "القنوات والأتمتة", "123456:ABC...", true),
    TELEGRAM_CHAT_ID("telegram_chat_id", "معرف محادثة Telegram (Chat ID)", "القنوات والأتمتة", "-100... أو رقم المستخدم", false),
    WEBHOOK_URL("webhook_url", "رابط Webhook (n8n / Make / مخصص)", "القنوات والأتمتة", "https://hooks.example.com/...", false),
    WEBHOOK_SECRET("webhook_secret", "مفتاح توقيع Webhook (اختياري)", "القنوات والأتمتة", "X-Sara-Secret", true),
    GMAIL_ADDRESS("gmail_address", "بريد Gmail للمرسل (SMTP)", "القنوات والأتمتة", "name@gmail.com", false),
    GMAIL_APP_PASSWORD("gmail_app_password", "كلمة مرور تطبيق Gmail (App Password)", "القنوات والأتمتة", "16 حرفاً من أمان Google", true),
    GMAIL_DEFAULT_TO("gmail_default_to", "المستلم الافتراضي للبريد", "القنوات والأتمتة", "target@example.com", false),
    WHATSAPP_BRIDGE_URL("whatsapp_bridge_url", "رابط جسر WhatsApp API", "القنوات والأتمتة", "https://your-wa-bridge/send", false),
    WHATSAPP_BRIDGE_TOKEN("whatsapp_bridge_token", "مفتاح جسر WhatsApp", "القنوات والأتمتة", "Bearer token", true),
    GITHUB_PAT("github_pat", "رمز GitHub الشخصي (اختياري)", "التطوير", "ghp_...", true)
}

/**
 * Device-local AES-256-GCM encrypted credential vault backed by the Android Keystore.
 * Secrets are never uploaded to Firestore or included in JSON backups.
 */
class VaultManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configuredKeys = MutableStateFlow(computeConfiguredSet())
    val configuredKeys: StateFlow<Set<VaultKey>> = _configuredKeys.asStateFlow()

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null)
        if (existingKey is SecretKey) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val parts = encoded.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun setValue(key: VaultKey, rawValue: String): Result<Unit> {
        return try {
            val trimmed = rawValue.trim()
            if (trimmed.isEmpty()) {
                prefs.edit().remove(key.storageKey).apply()
            } else {
                prefs.edit().putString(key.storageKey, encrypt(trimmed)).apply()
            }
            _configuredKeys.value = computeConfiguredSet()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getValue(key: VaultKey): String? {
        val encoded = prefs.getString(key.storageKey, null) ?: return null
        return decrypt(encoded)?.takeIf { it.isNotBlank() }
    }

    fun clearKey(key: VaultKey) {
        prefs.edit().remove(key.storageKey).apply()
        _configuredKeys.value = computeConfiguredSet()
    }

    fun isConfigured(key: VaultKey): Boolean = !getValue(key).isNullOrBlank()

    fun getMaskedPreview(key: VaultKey): String {
        val value = getValue(key) ?: return "غير مُعدّ"
        if (!key.secret) return value
        return if (value.length <= 6) "••••••" else "${value.take(3)}••••${value.takeLast(3)}"
    }

    private fun computeConfiguredSet(): Set<VaultKey> =
        VaultKey.entries.filter { isConfigured(it) }.toSet()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "sara_ai_max_vault_aes256_gcm"
        private const val PREFS_NAME = "sara_ai_max_encrypted_vault_prefs"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
