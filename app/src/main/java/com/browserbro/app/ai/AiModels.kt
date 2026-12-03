package com.browserbro.app.ai

/**
 * A single browser action the AI can request.
 * Every action that changes page state is gated by the user before it runs.
 */
sealed class AiAction {
    data class Navigate(val url: String) : AiAction()
    data class Click(val ref: String, val description: String) : AiAction()
    data class Type(
        val ref: String,
        val text: String,
        val description: String,
        val submit: Boolean = false
    ) : AiAction()
    data class SelectOption(
        val ref: String,
        val value: String,
        val description: String
    ) : AiAction()
    data class PressKey(val key: String) : AiAction()
    data class Scroll(val direction: String) : AiAction()
    data class ScrollTo(val ref: String, val description: String) : AiAction()
    data class GoBack(val description: String) : AiAction()
    data class GoForward(val description: String) : AiAction()
    object GetSnapshot : AiAction()
    object GetPageText : AiAction()
    data class Wait(val condition: String) : AiAction()
    data class Handoff(val reason: String) : AiAction()

    /** True when the action mutates page state and needs user approval. */
    val requiresPermission: Boolean
        get() = this is Navigate || this is Click || this is Type ||
            this is SelectOption || this is PressKey || this is Scroll ||
            this is ScrollTo || this is GoBack || this is GoForward || this is Wait

    /** Human-readable summary shown in the permission dialog and step list. */
    val summary: String
        get() = when (this) {
            is Navigate -> "Navigate to $url"
            is Click -> "Click: $description"
            is Type -> "Type \"$text\" into: $description"
            is SelectOption -> "Select \"$value\" in: $description"
            is PressKey -> "Press $key"
            is Scroll -> "Scroll $direction"
            is ScrollTo -> "Scroll to: $description"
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

/**
 * One message in the agent conversation.
 *
 * [toolCallId] / [toolName] / [toolArgs] are set on the assistant message that
 * requested a tool and on the matching tool-result message, so the OpenAI and
 * Gemini function-calling protocols can be reconstructed correctly.
 */
data class ChatMessage(
    val role: Role,
    val text: String,
    val isAction: Boolean = false,
    val action: AiAction? = null,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val toolArgs: String? = null
)

/** A tool call requested by the model, already mapped to a browser action. */
data class ToolCall(
    val id: String,
    val name: String,
    val argsJson: String,
    val action: AiAction
)

enum class Role { USER, ASSISTANT, SYSTEM, ACTION, TOOL, THOUGHT }

enum class StepStatus { RUNNING, DONE, FAILED }

/**
 * A single observable step in the agent's work, used by the chat UI to show
 * the "what is the AI doing right now" timeline.
 */
data class AgentStep(
    val id: Int,
    val label: String,
    val detail: String = "",
    val status: StepStatus = StepStatus.RUNNING
)

/** How much internal reasoning the user wants from the model. */
enum class ThinkingLevel(val label: String, val hint: String) {
    OFF("Off", "Fastest — no extra reasoning"),
    LOW("Low", "Quick answers"),
    MEDIUM("Medium", "Balanced (recommended)"),
    HIGH("High", "Deeper reasoning, slower");

    companion object {
        fun fromKey(key: String?): ThinkingLevel =
            entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: MEDIUM
    }
}
