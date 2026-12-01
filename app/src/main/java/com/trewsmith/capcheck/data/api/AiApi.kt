package com.trewsmith.capcheck.data.api

import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface AiApi {
    @POST("v1/chat/completions")
    suspend fun getCompletion(
        @Header("Authorization") auth: String,
        @Body request: ChatRequest
    ): ChatResponse
}

data class ChatRequest(
    val model: String = "llama-3.3-70b-versatile",
    val messages: List<ChatMessage>,
    val temperature: Double = 0.35,
    /** Metric explanations need room for ~70/30 focused + contextual answer. */
    val max_completion_tokens: Int = 1600
)

data class ChatMessage(
    val role: String,
    val content: String
)

data class ChatResponse(
    val choices: List<Choice>
)

data class Choice(
    val message: ChatMessage
)
