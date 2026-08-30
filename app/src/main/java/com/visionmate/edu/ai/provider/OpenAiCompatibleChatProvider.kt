package com.visionmate.edu.ai.provider

import com.visionmate.edu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * OpenAI-compatible chat completions client.
 * Works with OpenRouter and other compatible gateways. The app is not tied to one vendor.
 */
class OpenAiCompatibleChatProvider(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
    private val client: OkHttpClient = defaultClient()
) : ChatCompletionProvider {

    override val isConfigured: Boolean = apiKey.isNotBlank()

    override suspend fun complete(messages: List<ChatMessage>): ChatResult = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.4)
            put("max_tokens", 700)
            put(
                "messages",
                JSONArray().apply {
                    messages.forEach { message ->
                        put(
                            JSONObject().apply {
                                put("role", message.role.apiValue)
                                put("content", contentPayload(message))
                            }
                        )
                    }
                }
            )
        }
        val url = baseUrl.trimEnd('/') + "/chat/completions"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("HTTP-Referer", "https://visionmate.edu")
            .header("X-Title", "VisionMate EDU")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when (response.code) {
                    401, 403 -> return@withContext ChatResult.Failure(FailureReason.UNAUTHORIZED)
                    429 -> return@withContext ChatResult.Failure(FailureReason.RATE_LIMITED)
                    in 500..599 -> return@withContext ChatResult.Failure(FailureReason.SERVER)
                }
                if (!response.isSuccessful) {
                    return@withContext ChatResult.Failure(FailureReason.UNKNOWN)
                }
                val text = parseContent(body)
                if (text.isNullOrBlank()) {
                    ChatResult.Failure(FailureReason.EMPTY)
                } else {
                    ChatResult.Success(text)
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: SocketTimeoutException) {
            ChatResult.Failure(FailureReason.TIMEOUT)
        } catch (_: IOException) {
            ChatResult.Failure(FailureReason.OFFLINE)
        } catch (_: Exception) {
            ChatResult.Failure(FailureReason.UNKNOWN)
        }
    }

    private fun parseContent(body: String): String? {
        val root = JSONObject(body)
        val choices = root.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        val message = choices.getJSONObject(0).optJSONObject("message") ?: return null
        val content = message.opt("content") ?: return null
        val text = when (content) {
            is String -> content
            is JSONArray -> buildString {
                for (index in 0 until content.length()) {
                    val part = content.optJSONObject(index) ?: continue
                    if (part.optString("type") == "text") {
                        append(part.optString("text"))
                    }
                }
            }
            else -> content.toString()
        }
        return text.trim().takeIf { it.isNotEmpty() }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private fun contentPayload(message: ChatMessage): Any {
            val image = message.jpegBase64
            if (image.isNullOrBlank()) return message.content
            return JSONArray().apply {
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject()
                                .put("url", "data:image/jpeg;base64,$image")
                                .put("detail", "high")
                        )
                )
                put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", message.content)
                )
            }
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()

        fun fromBuildConfig(): ChatCompletionProvider {
            val key = BuildConfig.AI_API_KEY.trim()
            if (key.isEmpty()) return UnconfiguredChatProvider()
            return OpenAiCompatibleChatProvider(
                baseUrl = BuildConfig.AI_BASE_URL.trim().ifBlank { "https://openrouter.ai/api/v1" },
                apiKey = key,
                model = BuildConfig.AI_MODEL.trim().ifBlank { "openai/gpt-4o-mini" }
            )
        }
    }
}
