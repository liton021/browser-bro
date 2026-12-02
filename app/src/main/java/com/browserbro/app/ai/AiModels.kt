package com.browserbro.app.ai

/**
 * A single browser action the AI can request.
 * Every action that changes page state is gated by the user before it runs.
 */
sealed class AiAction {
    data class Navigate(val url: String) : AiAction()
    data class Click(val ref: String, val description: String) : AiAction()
    data class Type(val ref: String, val text: String, val description: String) : AiAction()
    data class Scroll(val direction: String) : AiAction()
    data class GoBack(val description: String) : AiAction()
    data class GoForward(val description: String) : AiAction()
    data class GetSnapshot : AiAction()
    data class GetPageText : AiAction()
    data class Wait(val condition: String) : AiAction()
    data class Handoff(val reason: String) : AiAction()

    /** True when the action mutates page state and needs user approval. */
    val requiresPermission: Boolean
        get() = this is Navigate || this is Click || this is Type ||
            this is Scroll || this is GoBack || this is GoForward || this is Wait

    /** Human-readable summary shown in the permission dialog. */
    val summary: String
        get() = when (this) {
            is Navigate -> "Navigate to $url"
            is Click -> "Click: $description"
            is Type -> "Type \"$text\" into: $description"
            is Scroll -> "Scroll $direction"
            is GoBack -> "Go back"
            is GoForward -> "Go forward"
            is Wait -> "Wait for: $condition"
            is GetSnapshot -> "Read page structure"
            is GetPageText -> "Read page text"
            is Handoff -> "Hand control to you ($reason)"
        }
}

/**
 * Result of executing an AI action against the browser.
 */
data class ActionResult(
    val action: AiAction,
    val success: Boolean,
    val output: String
)

data class ChatMessage(
    val role: Role,
    val text: String,
    val isAction: Boolean = false,
    val action: AiAction? = null
)

enum class Role { USER, ASSISTANT, SYSTEM, ACTION }
