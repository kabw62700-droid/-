package com.example.data.network

import android.util.Base64
import com.example.core.UrlValidator
import com.example.core.VaultKey
import com.example.core.VaultManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocketFactory

sealed interface ConnectorDispatchResult {
    data class Sent(val summaryAr: String) : ConnectorDispatchResult
    data class NotConfigured(val reasonAr: String) : ConnectorDispatchResult
    data class Failed(val reasonAr: String) : ConnectorDispatchResult
}

/**
 * Real external channel adapters — zero fake/simulated sends.
 * If credentials are missing from the encrypted Vault, returns NotConfigured immediately.
 */
class ConnectorService(private val vaultManager: VaultManager) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun testTelegramGetUpdates(): ConnectorDispatchResult = withContext(Dispatchers.IO) {
        val token = vaultManager.getValue(VaultKey.TELEGRAM_BOT_TOKEN)
            ?: return@withContext ConnectorDispatchResult.NotConfigured(
                "رمز بوت Telegram غير مُعدّ. أضفه في الخزنة المشفرة أولاً."
            )
        try {
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/getUpdates?limit=5")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ConnectorDispatchResult.Failed("Telegram HTTP ${resp.code}: ${raw.take(180)}")
                }
                val json = JSONObject(raw)
                val ok = json.optBoolean("ok", false)
                val count = json.optJSONArray("result")?.length() ?: 0
                if (ok) {
                    ConnectorDispatchResult.Sent("اتصال Telegram ناجح! تم استلام $count تحديث.")
                } else {
                    ConnectorDispatchResult.Failed("رفض Telegram الطلب: ${json.optString("description")}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConnectorDispatchResult.Failed(e.localizedMessage ?: "تعذّر الاتصال بـ Telegram API.")
        }
    }

    suspend fun dispatchAction(
        targetType: String,
        targetConfig: String,
        message: String
    ): ConnectorDispatchResult {
        return when (targetType) {
            "telegram" -> sendTelegramMessage(targetConfig, message)
            "webhook" -> sendWebhook(targetConfig, message)
            "whatsapp_bridge" -> sendWhatsAppBridge(targetConfig, message)
            "gmail_smtp" -> sendGmailSmtp(targetConfig, message)
            else -> ConnectorDispatchResult.Failed("نوع الهدف غير مدعوم: $targetType")
        }
    }

    private suspend fun sendTelegramMessage(
        targetChatIdOverride: String,
        message: String
    ): ConnectorDispatchResult = withContext(Dispatchers.IO) {
        val token = vaultManager.getValue(VaultKey.TELEGRAM_BOT_TOKEN)
            ?: return@withContext ConnectorDispatchResult.NotConfigured(
                "رمز بوت Telegram غير مُعدّ في الخزنة المشفرة."
            )
        val chatId = targetChatIdOverride.trim().ifBlank {
            vaultManager.getValue(VaultKey.TELEGRAM_CHAT_ID).orEmpty()
        }
        if (chatId.isBlank()) {
            return@withContext ConnectorDispatchResult.NotConfigured(
                "معرف محادثة Telegram (Chat ID) غير محدد في القاعدة أو الخزنة."
            )
        }
        try {
            val payload = JSONObject()
                .put("chat_id", chatId)
                .put("text", message.take(4000))
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendMessage")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    ConnectorDispatchResult.Sent("تم إرسال الرسالة عبر Telegram Bot API إلى $chatId.")
                } else {
                    ConnectorDispatchResult.Failed("Telegram HTTP ${resp.code}: ${raw.take(200)}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConnectorDispatchResult.Failed(e.localizedMessage ?: "فشل الإرسال إلى Telegram.")
        }
    }

    private suspend fun sendWebhook(
        urlOverride: String,
        message: String
    ): ConnectorDispatchResult = withContext(Dispatchers.IO) {
        val url = urlOverride.trim().ifBlank { vaultManager.getValue(VaultKey.WEBHOOK_URL).orEmpty() }
        if (url.isBlank() || !UrlValidator.isSafeHttpUrl(url)) {
            return@withContext ConnectorDispatchResult.NotConfigured(
                "رابط Webhook غير مُعدّ أو غير صالح. أضف رابط HTTPS في الخزنة المشفرة."
            )
        }
        try {
            val payload = JSONObject()
                .put("source", "SARA AI MAX")
                .put("message", message)
                .put("timestamp", System.currentTimeMillis())
            val builder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            val secret = vaultManager.getValue(VaultKey.WEBHOOK_SECRET)
            if (!secret.isNullOrBlank()) {
                builder.header("X-Sara-Secret", secret)
            }
            client.newCall(builder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    ConnectorDispatchResult.Sent("تم إرسال Webhook بنجاح (HTTP ${resp.code}).")
                } else {
                    ConnectorDispatchResult.Failed("رفض Webhook الطلب (HTTP ${resp.code}).")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConnectorDispatchResult.Failed(e.localizedMessage ?: "فشل الاتصال بـ Webhook.")
        }
    }

    private suspend fun sendWhatsAppBridge(
        recipient: String,
        message: String
    ): ConnectorDispatchResult = withContext(Dispatchers.IO) {
        val bridgeUrl = vaultManager.getValue(VaultKey.WHATSAPP_BRIDGE_URL)
        if (bridgeUrl.isNullOrBlank() || !UrlValidator.isSafeHttpUrl(bridgeUrl)) {
            return@withContext ConnectorDispatchResult.NotConfigured(
                "جسر WhatsApp API غير مُعدّ. أضف رابط الجسر في الخزنة المشفرة."
            )
        }
        try {
            val payload = JSONObject()
                .put("to", recipient.trim())
                .put("message", message)
            val builder = Request.Builder()
                .url(bridgeUrl)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            val token = vaultManager.getValue(VaultKey.WHATSAPP_BRIDGE_TOKEN)
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            client.newCall(builder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    ConnectorDispatchResult.Sent("تم إرسال الطلب عبر WhatsApp Bridge (HTTP ${resp.code}).")
                } else {
                    ConnectorDispatchResult.Failed("WhatsApp Bridge HTTP ${resp.code}.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConnectorDispatchResult.Failed(e.localizedMessage ?: "فشل الاتصال بجسر WhatsApp.")
        }
    }

    /**
     * Real SMTP-over-TLS (port 465) submission to smtp.gmail.com using user-provided Gmail + App Password.
     */
    private suspend fun sendGmailSmtp(
        recipientOverride: String,
        message: String
    ): ConnectorDispatchResult = withContext(Dispatchers.IO) {
        val email = vaultManager.getValue(VaultKey.GMAIL_ADDRESS)
        val appPassword = vaultManager.getValue(VaultKey.GMAIL_APP_PASSWORD)
        if (email.isNullOrBlank() || appPassword.isNullOrBlank()) {
            return@withContext ConnectorDispatchResult.NotConfigured(
                "بيانات Gmail SMTP غير مُعدّة. أضف بريد Gmail وكلمة مرور التطبيق في الخزنة المشفرة."
            )
        }
        val toEmail = recipientOverride.trim().ifBlank {
            vaultManager.getValue(VaultKey.GMAIL_DEFAULT_TO).orEmpty()
        }
        if (toEmail.isBlank() || !toEmail.contains("@")) {
            return@withContext ConnectorDispatchResult.NotConfigured(
                "عنوان البريد المستلم غير محدد أو غير صالح."
            )
        }
        try {
            val socket = SSLSocketFactory.getDefault().createSocket("smtp.gmail.com", 465)
            socket.soTimeout = 15_000
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))

                fun readReply(): String {
                    val lines = StringBuilder()
                    while (true) {
                        val line = reader.readLine() ?: break
                        lines.append(line).append('\n')
                        if (line.length >= 4 && line[3] == ' ') break
                    }
                    return lines.toString().trim()
                }
                fun cmd(line: String): String {
                    writer.write(line)
                    writer.write("\r\n")
                    writer.flush()
                    return readReply()
                }

                val greeting = readReply()
                if (!greeting.startsWith("220")) return@withContext ConnectorDispatchResult.Failed("SMTP greeting: $greeting")
                cmd("EHLO sara-ai-max.local")
                val authStart = cmd("AUTH LOGIN")
                if (!authStart.startsWith("334")) return@withContext ConnectorDispatchResult.Failed("SMTP AUTH rejected: $authStart")
                cmd(Base64.encodeToString(email.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                val authRes = cmd(Base64.encodeToString(appPassword.replace(" ", "").toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                if (!authRes.startsWith("235")) return@withContext ConnectorDispatchResult.Failed("فشل مصادقة Gmail SMTP: تحقق من App Password.")

                val mailFrom = cmd("MAIL FROM:<$email>")
                if (!mailFrom.startsWith("250")) return@withContext ConnectorDispatchResult.Failed("MAIL FROM: $mailFrom")
                val rcptTo = cmd("RCPT TO:<$toEmail>")
                if (!rcptTo.startsWith("250")) return@withContext ConnectorDispatchResult.Failed("RCPT TO: $rcptTo")
                val dataStart = cmd("DATA")
                if (!dataStart.startsWith("354")) return@withContext ConnectorDispatchResult.Failed("DATA: $dataStart")

                val safeBody = message.replace("\r\n", "\n").replace("\n.", "\n..")
                val mime = buildString {
                    append("From: SARA AI MAX <$email>\r\n")
                    append("To: <$toEmail>\r\n")
                    append("Subject: =?UTF-8?B?")
                    append(Base64.encodeToString("SARA AI MAX Automation".toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                    append("?=\r\n")
                    append("MIME-Version: 1.0\r\n")
                    append("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
                    append(safeBody.replace("\n", "\r\n"))
                    append("\r\n.")
                }
                val sent = cmd(mime)
                cmd("QUIT")
                if (sent.startsWith("250")) {
                    ConnectorDispatchResult.Sent("تم إرسال البريد فعلياً عبر Gmail SMTP إلى $toEmail.")
                } else {
                    ConnectorDispatchResult.Failed("SMTP DATA error: $sent")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConnectorDispatchResult.Failed(e.localizedMessage ?: "تعذّر الإرسال عبر Gmail SMTP.")
        }
    }
}
