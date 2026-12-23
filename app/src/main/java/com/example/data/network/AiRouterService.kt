package com.example.data.network

import android.graphics.Bitmap
import android.util.Log
import com.example.core.UrlValidator
import com.example.core.VaultKey
import com.example.core.VaultManager
import com.example.data.model.AiProviderOption
import com.example.data.model.ChatMessage
import com.example.data.model.MemoryItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface AiRouteResult {
    data class Success(val text: String, val modelUsed: String) : AiRouteResult
    data class NotConfigured(val reasonAr: String) : AiRouteResult
    data class Error(val messageAr: String) : AiRouteResult
}

sealed interface MediaGenResult {
    data class ImageBitmapSuccess(val bitmap: Bitmap, val modelUsed: String) : MediaGenResult
    data class MediaUrlSuccess(val url: String, val modelUsed: String) : MediaGenResult
    data class NotConfigured(val reasonAr: String) : MediaGenResult
    data class Error(val messageAr: String) : MediaGenResult
}

class AiRouterService(
    private val vaultManager: VaultManager
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun buildSystemPrompt(workspaceName: String, memoryItems: List<MemoryItem>): String {
        val activeMemory = memoryItems.filter { it.enabled }
        val base = StringBuilder()
        base.append("أنت مساعد ذكي متقدم باسم SARA AI MAX داخل مساحة العمل: \"$workspaceName\". ")
        base.append("أجب بلغة المستخدم (العربية افتراضياً) بوضوح ودقة وأمانة، ولا تدّع أبداً تنفيذ إجراءات خارجية مثل إرسال بريد أو رسالة تلغرام إلا إذا أكد النظام تنفيذها فعلياً.")
        if (activeMemory.isNotEmpty()) {
            base.append("\n\nذاكرة مساحة العمل النشطة (التزم بها في إجاباتك):\n")
            activeMemory.take(25).forEach { item ->
                base.append("- [${item.category}] ${item.title}: ${item.content}\n")
            }
        }
        return base.toString()
    }

    private fun createGeminiModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || Regex("\\b(?:400|401|403)\\b").containsMatchIn(msg)) return false
            return Regex("\\b(?:429|503|504)\\b").containsMatchIn(msg) ||
                listOf("unavailable", "overloaded", "high demand", "quota", "rate limit", "resource_exhausted", "deadline exceeded").any { it in msg }
        }
        return false
    }

    suspend fun streamChat(
        provider: AiProviderOption,
        workspaceName: String,
        memoryItems: List<MemoryItem>,
        history: List<ChatMessage>,
        userPrompt: String,
        onChunk: (String) -> Unit
    ): AiRouteResult {
        val systemPrompt = buildSystemPrompt(workspaceName, memoryItems)
        return when (provider) {
            AiProviderOption.GEMINI_FIREBASE -> runGeminiStream(systemPrompt, history, userPrompt, onChunk)
            AiProviderOption.OPENAI -> runOpenAiCompatible(
                endpoint = "https://api.openai.com/v1/chat/completions",
                apiKey = vaultManager.getValue(VaultKey.OPENAI_API_KEY),
                model = vaultManager.getValue(VaultKey.OPENAI_MODEL) ?: provider.defaultModel,
                missingReason = "مفتاح OpenAI غير مُعدّ. أضف OPENAI_API_KEY في الخزنة المشفرة أولاً.",
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                onChunk = onChunk
            )
            AiProviderOption.DEEPSEEK -> runOpenAiCompatible(
                endpoint = "https://api.deepseek.com/v1/chat/completions",
                apiKey = vaultManager.getValue(VaultKey.DEEPSEEK_API_KEY),
                model = vaultManager.getValue(VaultKey.DEEPSEEK_MODEL) ?: provider.defaultModel,
                missingReason = "مفتاح DeepSeek غير مُعدّ. أضف DEEPSEEK_API_KEY في الخزنة المشفرة أولاً.",
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                onChunk = onChunk
            )
            AiProviderOption.GROQ -> runOpenAiCompatible(
                endpoint = "https://api.groq.com/openai/v1/chat/completions",
                apiKey = vaultManager.getValue(VaultKey.GROQ_API_KEY),
                model = vaultManager.getValue(VaultKey.GROQ_MODEL) ?: provider.defaultModel,
                missingReason = "مفتاح Groq غير مُعدّ. أضف GROQ_API_KEY في الخزنة المشفرة أولاً.",
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                onChunk = onChunk
            )
            AiProviderOption.CUSTOM -> {
                val baseUrl = vaultManager.getValue(VaultKey.CUSTOM_AI_URL)?.trimEnd('/')
                if (baseUrl.isNullOrBlank() || !UrlValidator.isSafeHttpUrl(baseUrl)) {
                    return AiRouteResult.NotConfigured("رابط الخادم المخصص غير مُعدّ أو غير صالح (http/https). أضفه في الخزنة المشفرة.")
                }
                val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
                runOpenAiCompatible(
                    endpoint = endpoint,
                    apiKey = vaultManager.getValue(VaultKey.CUSTOM_AI_KEY),
                    model = vaultManager.getValue(VaultKey.CUSTOM_AI_MODEL) ?: "default",
                    missingReason = "",
                    allowMissingKey = true,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    onChunk = onChunk
                )
            }
        }
    }

    suspend fun generateAutomationDraft(
        workspaceName: String,
        memoryItems: List<MemoryItem>,
        promptTemplate: String,
        contextInput: String
    ): AiRouteResult {
        val fullPrompt = if (contextInput.isBlank()) promptTemplate else "$promptTemplate\n\nالسياق:\n$contextInput"
        return streamChat(
            provider = AiProviderOption.GEMINI_FIREBASE,
            workspaceName = workspaceName,
            memoryItems = memoryItems,
            history = emptyList(),
            userPrompt = fullPrompt,
            onChunk = {}
        )
    }

    private suspend fun runGeminiStream(
        systemPrompt: String,
        history: List<ChatMessage>,
        userPrompt: String,
        onChunk: (String) -> Unit
    ): AiRouteResult {
        val chatHistory = history
            .filter { it.status == "sent" && it.content.isNotBlank() && (it.role == "user" || it.role == "assistant") }
            .takeLast(14)
            .map { msg ->
                val geminiRole = if (msg.role == "assistant") "model" else "user"
                content(geminiRole) { text(msg.content) }
            }

        suspend fun attempt(modelName: String, level: ThinkingLevel, timeoutMs: Long): String {
            return withTimeout(timeoutMs) {
                val model = createGeminiModel(modelName, level, systemPrompt)
                val chat = model.startChat(history = chatHistory)
                val buffer = StringBuilder()
                chat.sendMessageStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onChunk(buffer.toString())
                    }
                }
                buffer.toString()
            }
        }

        return try {
            val text = try {
                attempt("gemini-4-hydrogen", ThinkingLevel.LOW, PRIMARY_TIMEOUT_MS)
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary Gemini timed out; failing over to flash-lite", e)
                val fbText = attempt("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, FALLBACK_TIMEOUT_MS)
                return if (fbText.isNotBlank()) AiRouteResult.Success(fbText, "gemini-3.5-flash-lite")
                else AiRouteResult.Error("أعاد النموذج استجابة فارغة.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientFailure(e)) throw e
                Log.w(TAG, "Primary Gemini transient error; failing over to flash-lite", e)
                val fbText = attempt("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, FALLBACK_TIMEOUT_MS)
                return if (fbText.isNotBlank()) AiRouteResult.Success(fbText, "gemini-3.5-flash-lite")
                else AiRouteResult.Error("أعاد النموذج استجابة فارغة.")
            }
            if (text.isNotBlank()) AiRouteResult.Success(text, "gemini-4-hydrogen")
            else AiRouteResult.Error("أعاد النموذج استجابة فارغة.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini generation timed out", e)
            AiRouteResult.Error("انتهت مهلة الاتصال بـ Gemini. حاول مرة أخرى.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini generation failed", e)
            AiRouteResult.Error(e.localizedMessage ?: "تعذّر توليد الإجابة من Gemini.")
        }
    }

    private suspend fun runOpenAiCompatible(
        endpoint: String,
        apiKey: String?,
        model: String,
        missingReason: String,
        allowMissingKey: Boolean = false,
        systemPrompt: String,
        history: List<ChatMessage>,
        userPrompt: String,
        onChunk: (String) -> Unit
    ): AiRouteResult = withContext(Dispatchers.IO) {
        if (!allowMissingKey && apiKey.isNullOrBlank()) {
            return@withContext AiRouteResult.NotConfigured(missingReason)
        }
        try {
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                history.filter { it.status == "sent" && (it.role == "user" || it.role == "assistant") }
                    .takeLast(12)
                    .forEach { put(JSONObject().put("role", it.role).put("content", it.content)) }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            val payload = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.7)

            val builder = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Content-Type", "application/json")
            if (!apiKey.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $apiKey")
            }

            httpClient.newCall(builder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val snippet = bodyStr.take(240)
                    return@withContext AiRouteResult.Error("HTTP ${resp.code}: $snippet")
                }
                val json = JSONObject(bodyStr)
                val text = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (text.isBlank()) {
                    AiRouteResult.Error("أعاد المزود استجابة فارغة.")
                } else {
                    onChunk(text)
                    AiRouteResult.Success(text, model)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "OpenAI-compatible request failed", e)
            AiRouteResult.Error(e.localizedMessage ?: "تعذّر الاتصال بمزود الذكاء الاصطناعي.")
        }
    }

    suspend fun generateImage(prompt: String, useCustomEndpoint: Boolean): MediaGenResult {
        if (useCustomEndpoint) {
            val endpoint = vaultManager.getValue(VaultKey.CUSTOM_IMAGE_URL)
            if (endpoint.isNullOrBlank() || !UrlValidator.isSafeHttpUrl(endpoint)) {
                return MediaGenResult.NotConfigured("نقطة نهاية الصور المخصصة غير مُعدّة في الخزنة المشفرة.")
            }
            return callCustomMediaEndpoint(endpoint, prompt, "custom-image")
        }
        return try {
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-nano-banana-2.1",
                generationConfig = config
            )
            val bitmap = withTimeout(60_000L) {
                val response = model.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) {
                MediaGenResult.ImageBitmapSuccess(bitmap, "gemini-nano-banana-2.1")
            } else {
                MediaGenResult.Error("لم يُرجع النموذج أي صورة.")
            }
        } catch (e: TimeoutCancellationException) {
            MediaGenResult.Error("انتهت مهلة توليد الصورة (60 ثانية).")
        } catch (e: QuotaExceededException) {
            MediaGenResult.Error("تم تجاوز حصة توليد الصور (قد يتطلب خطة Blaze في Firebase).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            MediaGenResult.Error(e.localizedMessage ?: "تعذّر توليد الصورة عبر Gemini.")
        }
    }

    suspend fun generateVideo(prompt: String): MediaGenResult {
        val endpoint = vaultManager.getValue(VaultKey.CUSTOM_VIDEO_URL)
        if (endpoint.isNullOrBlank() || !UrlValidator.isSafeHttpUrl(endpoint)) {
            return MediaGenResult.NotConfigured("توليد الفيديو يتطلب إضافة نقطة نهاية (Video API Endpoint) في الخزنة المشفرة.")
        }
        return callCustomMediaEndpoint(endpoint, prompt, "custom-video")
    }

    private suspend fun callCustomMediaEndpoint(
        endpoint: String,
        prompt: String,
        modelLabel: String
    ): MediaGenResult = withContext(Dispatchers.IO) {
        try {
            val key = vaultManager.getValue(VaultKey.CUSTOM_MEDIA_KEY)
            val payload = JSONObject().put("prompt", prompt)
            val builder = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            if (!key.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $key")
            }
            httpClient.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext MediaGenResult.Error("HTTP ${resp.code}: ${raw.take(200)}")
                }
                val json = JSONObject(raw)
                val url = json.optString("url").ifBlank {
                    json.optJSONArray("data")?.optJSONObject(0)?.optString("url").orEmpty()
                }
                if (url.isNotBlank() && UrlValidator.isSafeHttpUrl(url)) {
                    MediaGenResult.MediaUrlSuccess(url, modelLabel)
                } else {
                    MediaGenResult.Error("الاستجابة لا تحتوي على رابط وسائط صالح.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MediaGenResult.Error(e.localizedMessage ?: "فشل الاتصال بخادم الوسائط.")
        }
    }

    companion object {
        private const val TAG = "AiRouterService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
    }
}
