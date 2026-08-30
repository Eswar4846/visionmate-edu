package com.visionmate.edu.ai.provider

enum class ChatRole(val apiValue: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant")
}

data class ChatMessage(
    val role: ChatRole,
    val content: String,
    val jpegBase64: String? = null
)

sealed interface ChatResult {
    data class Success(val text: String) : ChatResult
    data class Failure(val reason: FailureReason) : ChatResult
}

enum class FailureReason {
    NOT_CONFIGURED,
    OFFLINE,
    UNAUTHORIZED,
    RATE_LIMITED,
    TIMEOUT,
    SERVER,
    EMPTY,
    UNKNOWN
}

interface ChatCompletionProvider {
    val isConfigured: Boolean
    suspend fun complete(messages: List<ChatMessage>): ChatResult
}
