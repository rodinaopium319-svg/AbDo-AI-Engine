package com.example.telegram

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class TelegramBotInfo(
    val id: Long,
    val username: String,
    val firstName: String
)

data class TelegramIncomingMessage(
    val updateId: Long,
    val chatId: Long,
    val senderName: String,
    val text: String
)

class TelegramBotClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun getMe(token: String): Result<TelegramBotInfo> = withContext(Dispatchers.IO) {
        try {
            val cleanToken = token.trim()
            if (cleanToken.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("يرجى إدخال رمز البوت (Bot Token)."))
            }
            val request = Request.Builder()
                .url("https://api.telegram.org/bot$cleanToken/getMe")
                .get()
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("فشل الاتصال بـ Telegram (${resp.code})"))
                }
                val json = JSONObject(raw)
                if (!json.optBoolean("ok", false)) {
                    return@withContext Result.failure(IllegalStateException(json.optString("description", "Token غير صالح")))
                }
                val result = json.getJSONObject("result")
                Result.success(
                    TelegramBotInfo(
                        id = result.getLong("id"),
                        username = result.optString("username", ""),
                        firstName = result.optString("first_name", "AbDo Bot")
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUpdates(token: String, offset: Long): List<TelegramIncomingMessage> =
        withContext(Dispatchers.IO) {
            val cleanToken = token.trim()
            if (cleanToken.isBlank()) return@withContext emptyList()
            val request = Request.Builder()
                .url("https://api.telegram.org/bot$cleanToken/getUpdates?timeout=15&offset=$offset")
                .get()
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext emptyList()
                val json = JSONObject(raw)
                if (!json.optBoolean("ok", false)) return@withContext emptyList()
                val arr = json.optJSONArray("result") ?: return@withContext emptyList()
                val out = mutableListOf<TelegramIncomingMessage>()
                for (i in 0 until arr.length()) {
                    val upd = arr.getJSONObject(i)
                    val updateId = upd.getLong("update_id")
                    val msg = upd.optJSONObject("message") ?: continue
                    val text = msg.optString("text").trim()
                    if (text.isEmpty()) continue
                    val chatId = msg.getJSONObject("chat").getLong("id")
                    val fromName = msg.optJSONObject("from")?.optString("first_name") ?: "مستخدم"
                    out.add(TelegramIncomingMessage(updateId, chatId, fromName, text))
                }
                out
            }
        }

    suspend fun sendMessage(token: String, chatId: Long, text: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject()
                    .put("chat_id", chatId)
                    .put("text", text.take(4000))
                    .toString()
                    .toRequestBody("application/json; charset=utf-8".toMediaType())

                val request = Request.Builder()
                    .url("https://api.telegram.org/bot${token.trim()}/sendMessage")
                    .post(payload)
                    .build()
                httpClient.newCall(request).execute().use { it.isSuccessful }
            } catch (_: Exception) {
                false
            }
        }

    suspend fun sendDocument(token: String, chatId: Long, file: File, caption: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                if (!file.exists()) return@withContext false
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("chat_id", chatId.toString())
                    .addFormDataPart("caption", caption.take(1000))
                    .addFormDataPart(
                        "document",
                        file.name,
                        file.asRequestBody("application/octet-stream".toMediaType())
                    )
                    .build()
                val request = Request.Builder()
                    .url("https://api.telegram.org/bot${token.trim()}/sendDocument")
                    .post(body)
                    .build()
                httpClient.newCall(request).execute().use { it.isSuccessful }
            } catch (_: Exception) {
                false
            }
        }
}
