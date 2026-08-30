package com.visionmate.edu.ai.provider

class UnconfiguredChatProvider : ChatCompletionProvider {
    override val isConfigured: Boolean = false

    override suspend fun complete(messages: List<ChatMessage>): ChatResult {
        return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
    }
}
