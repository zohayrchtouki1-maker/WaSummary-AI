package com.wasummary.ai.ai

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.wasummary.ai.data.db.CapturedMessageEntity
import com.wasummary.ai.util.MessageFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed class GeminiApiResult {
    data class Success(val text: String) : GeminiApiResult()
    data class Failure(val errorMessage: String, val isRetryable: Boolean) : GeminiApiResult()
}

class GeminiApiClient {

    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun summarizeMessages(
        apiKey: String,
        modelName: String,
        systemPrompt: String,
        messages: List<CapturedMessageEntity>
    ): GeminiApiResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelName.trim().ifBlank { "gemini-2.5-flash" }
        if (cleanKey.isBlank()) {
            return@withContext GeminiApiResult.Failure(
                errorMessage = "مفتاح Gemini API غير موجود. يرجى إضافته في الإعدادات.",
                isRetryable = false
            )
        }

        val formattedMessages = MessageFormatter.formatForSummary(messages)
        if (formattedMessages.isBlank()) {
            return@withContext GeminiApiResult.Failure(
                errorMessage = "لا توجد رسائل صالحة للتلخيص.",
                isRetryable = false
            )
        }

        val userPayload = buildString {
            append("فيما يلي رسائل واتساب المستلمة (مرتبة زمنياً حسب المحادثة). ")
            append("عدد الرسائل: ").append(messages.size).append("\n\n")
            append(formattedMessages)
        }

        executeGenerateContent(
            apiKey = cleanKey,
            modelName = cleanModel,
            systemPrompt = systemPrompt,
            userPrompt = userPayload,
            temperature = 0.3
        )
    }

    suspend fun testConnection(apiKey: String, modelName: String): GeminiApiResult =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            val cleanModel = modelName.trim().ifBlank { "gemini-2.5-flash" }
            if (cleanKey.isBlank()) {
                return@withContext GeminiApiResult.Failure(
                    errorMessage = "يرجى إدخال مفتاح Gemini API أولاً.",
                    isRetryable = false
                )
            }

            executeGenerateContent(
                apiKey = cleanKey,
                modelName = cleanModel,
                systemPrompt = "أجب بكلمة واحدة فقط بالعربية: متصل.",
                userPrompt = "اختبار الاتصال",
                temperature = 0.0
            )
        }

    private fun executeGenerateContent(
        apiKey: String,
        modelName: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double
    ): GeminiApiResult {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
            "$modelName:generateContent?key=$apiKey"

        val requestJson = JsonObject().apply {
            if (systemPrompt.isNotBlank()) {
                add(
                    "systemInstruction",
                    JsonObject().apply {
                        add(
                            "parts",
                            JsonArray().apply {
                                add(JsonObject().apply { addProperty("text", systemPrompt) })
                            }
                        )
                    }
                )
            }
            add(
                "contents",
                JsonArray().apply {
                    add(
                        JsonObject().apply {
                            addProperty("role", "user")
                            add(
                                "parts",
                                JsonArray().apply {
                                    add(JsonObject().apply { addProperty("text", userPrompt) })
                                }
                            )
                        }
                    )
                }
            )
            add(
                "generationConfig",
                JsonObject().apply {
                    addProperty("temperature", temperature)
                }
            )
        }

        val requestBody = gson.toJson(requestJson).toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return mapHttpError(response.code, rawBody, modelName)
                }
                val parsedText = extractCandidateText(rawBody)
                if (parsedText.isNullOrBlank()) {
                    GeminiApiResult.Failure(
                        errorMessage = "استجاب Gemini برد فارغ أو تم حجب المحتوى.",
                        isRetryable = false
                    )
                } else {
                    GeminiApiResult.Success(parsedText.trim())
                }
            }
        } catch (_: UnknownHostException) {
            GeminiApiResult.Failure(
                errorMessage = "لا يوجد اتصال بالإنترنت حالياً. سيتم التلخيص تلقائياً عند عودة الشبكة.",
                isRetryable = true
            )
        } catch (_: SocketTimeoutException) {
            GeminiApiResult.Failure(
                errorMessage = "انتهت مهلة الاتصال بخادم Gemini. يرجى المحاولة مرة أخرى.",
                isRetryable = true
            )
        } catch (e: IOException) {
            GeminiApiResult.Failure(
                errorMessage = "خطأ في الشبكة: ${e.localizedMessage ?: "تعذر الاتصال"}",
                isRetryable = true
            )
        } catch (e: Exception) {
            GeminiApiResult.Failure(
                errorMessage = "حدث خطأ غير متوقع: ${e.localizedMessage ?: "فشل المعالجة"}",
                isRetryable = false
            )
        }
    }

    private fun extractCandidateText(rawBody: String): String? {
        return runCatching {
            val root = JsonParser.parseString(rawBody).asJsonObject
            val candidates = root.getAsJsonArray("candidates") ?: return@runCatching null
            if (candidates.size() == 0) return@runCatching null
            val content = candidates[0].asJsonObject.getAsJsonObject("content")
                ?: return@runCatching null
            val parts = content.getAsJsonArray("parts") ?: return@runCatching null
            buildString {
                for (part in parts) {
                    val text = part.asJsonObject.get("text")?.asString
                    if (!text.isNullOrBlank()) {
                        if (isNotEmpty()) append('\n')
                        append(text)
                    }
                }
            }.ifBlank { null }
        }.getOrNull()
    }

    private fun mapHttpError(code: Int, rawBody: String, modelName: String): GeminiApiResult.Failure {
        val apiMsg = runCatching {
            JsonParser.parseString(rawBody).asJsonObject
                .getAsJsonObject("error")
                ?.get("message")?.asString
        }.getOrNull()

        return when (code) {
            400 -> GeminiApiResult.Failure(
                errorMessage = "طلب غير صالح (${apiMsg ?: "تحقق من صيغة المفتاح أو النموذج"})",
                isRetryable = false
            )
            401, 403 -> GeminiApiResult.Failure(
                errorMessage = "مفتاح Gemini API غير صحيح أو غير مصرح له بالوصول.",
                isRetryable = false
            )
            404 -> GeminiApiResult.Failure(
                errorMessage = "النموذج '$modelName' غير موجود. جرّب gemini-2.5-flash.",
                isRetryable = false
            )
            429 -> GeminiApiResult.Failure(
                errorMessage = "تم تجاوز حد الطلبات (Rate Limit). أعد المحاولة بعد قليل.",
                isRetryable = true
            )
            in 500..599 -> GeminiApiResult.Failure(
                errorMessage = "خادم Gemini غير متاح مؤقتاً (رمز $code). سيعاد المحاولة لاحقاً.",
                isRetryable = true
            )
            else -> GeminiApiResult.Failure(
                errorMessage = "فشل الاتصال بـ Gemini (HTTP $code): ${apiMsg ?: "خطأ غير معروف"}",
                isRetryable = false
            )
        }
    }
}
