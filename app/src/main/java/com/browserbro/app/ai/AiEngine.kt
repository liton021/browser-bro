package com.browserbro.app.ai

/**
 * Abstraction over an LLM backend. The app talks to any implementation through
 * this interface, so the model can be swapped (Gemini, Claude, GPT, ...) without
 * touching the agent loop. The default implementation calls the Gemini API.
 */
interface AiEngine {
    /**
     * Given the conversation so far and the list of available browser tools,
     * decide the next step. The model either returns a final text answer or
     * requests one or more [AiAction]s to perform.
     */
    suspend fun decide(
        messages: List<ChatMessage>,
        availableActions: List<AiAction>
    ): AgentDecision
}

data class AgentDecision(
    val text: String?,
    val actions: List<AiAction>
)
