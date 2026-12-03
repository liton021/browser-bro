package com.browserbro.app.ai

/**
 * Abstraction over an LLM backend. The app talks to any implementation through
 * this interface, so the model can be swapped without touching the agent loop.
 */
interface AiEngine {
    /**
     * Given the conversation so far and a compact snapshot of the page the user
     * is looking at, decide the next step. The model either returns a final text
     * answer or requests tool calls to perform.
     */
    suspend fun decide(
        messages: List<ChatMessage>,
        pageState: String?,
        thinking: ThinkingLevel
    ): AgentDecision
}

data class AgentDecision(
    val text: String?,
    val thoughts: String? = null,
    val calls: List<ToolCall> = emptyList()
)
