package com.browserbro.app.ai

import com.browserbro.app.browser.BrowserController
import com.browserbro.app.browser.ActionOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Drives the AI agent: asks the model what to do, executes actions, and
 * enforces the user-permission gate on every state-changing action.
 *
 * The loop is paused (awaiting user approval) whenever a [AiAction] with
 * [AiAction.requiresPermission] is produced. The UI observes
 * [pendingAction] and calls [approve]/[deny] to resume.
 */
class AgentLoop(
    private val engine: AiEngine,
    private val browser: BrowserController,
    private val onMessage: (ChatMessage) -> Unit,
    private val onActionResult: (ActionResult) -> Unit
) {

    private val scope = CoroutineScope(Dispatchers.Main + kotlinx.coroutines.SupervisorJob())

    /** The currently running agent job, so Stop can actually cancel it. */
    private var job: kotlinx.coroutines.Job? = null

    /** Guards the "running" flag when an old cancelled job finishes late. */
    private var generation = 0

    private val _pendingAction = MutableStateFlow<AiAction?>(null)
    val pendingAction: StateFlow<AiAction?> = _pendingAction.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Conversation history for context. */
    private val conversation = mutableListOf<ChatMessage>()

    /** Stop any running loop. */
    fun stop() {
        generation++
        _pendingAction.value = null
        job?.cancel()
        job = null
        _running.value = false
    }

    /** Clears the conversation. Ignored while the agent is working. */
    fun reset() {
        if (_running.value) return
        conversation.clear()
        approvalFlags.clear()
        _pendingAction.value = null
    }

    /**
     * Run a user request to completion. The loop may pause for permissions.
     */
    fun run(userText: String) {
        if (_running.value) return
        conversation.add(ChatMessage(Role.USER, userText))
        onMessage(ChatMessage(Role.USER, userText))
        _running.value = true
        val myGeneration = ++generation

        job = scope.launch {
            try {
            var step = 0
            while (step < 20) {
                step++
                // Ask the model for the next decision.
                val decision = engine.decide(conversation.toList(), availableActions())

                if (decision.actions.isEmpty()) {
                    // Final answer.
                    if (!decision.text.isNullOrBlank()) {
                        val msg = ChatMessage(Role.ASSISTANT, decision.text)
                        conversation.add(msg)
                        onMessage(msg)
                    }
                    break
                }

                // Execute each requested action, gating on permission.
                for (action in decision.actions) {
                    if (action.requiresPermission) {
                        // Pause for user approval.
                        _pendingAction.value = action
                        val approved = awaitApproval(action)
                        _pendingAction.value = null
                        if (!approved) {
                            onMessage(ChatMessage(Role.ASSISTANT, "Action blocked by user: ${action.summary}"))
                            continue
                        }
                    }

                    onMessage(ChatMessage(Role.ACTION, "Performing: ${action.summary}", isAction = true, action = action))
                    val result = execute(action)
                    onActionResult(result)

                    // Reflect the result back to the model.
                    conversation.add(ChatMessage(Role.USER, "Action result (${action.summary}): ${result.output}"))
                }
            }
            } finally {
                if (myGeneration == generation) _running.value = false
            }
        }
    }

    private suspend fun awaitApproval(action: AiAction): Boolean {
        // Poll the approval flag; the UI sets it via approve()/deny().
        var approved = false
        while (_pendingAction.value != null) {
            // Wait a short tick, checking a flag set by the UI.
            delay(200)
            if (approvalFlags[action] != null) {
                approved = approvalFlags[action]!!
                approvalFlags.remove(action)
                return approved
            }
        }
        return false
    }

    private val approvalFlags = mutableMapOf<AiAction, Boolean>()

    fun approve(action: AiAction) {
        approvalFlags[action] = true
    }

    fun deny(action: AiAction) {
        approvalFlags[action] = false
    }

    private suspend fun execute(action: AiAction): ActionResult {
        val outcome: ActionOutcome = when (action) {
            is AiAction.Navigate -> browser.navigate(action.url)
            is AiAction.Click -> browser.click(action.ref)
            is AiAction.Type -> browser.type(action.ref, action.text)
            is AiAction.Scroll -> browser.scroll(action.direction)
            is AiAction.GoBack -> browser.goBack()
            is AiAction.GoForward -> browser.goForward()
            is AiAction.GetSnapshot -> browser.getSnapshot()
            is AiAction.GetPageText -> browser.getPageText()
            is AiAction.Wait -> browser.wait(action.condition)
            is AiAction.Handoff -> {
                onMessage(ChatMessage(Role.ASSISTANT, "Please take over: ${action.reason}. Tap 'Done' when finished."))
                // In a real app, pause until the user taps done. Here we wait briefly.
                delay(3000)
                ActionOutcome(true, "Handoff completed")
            }
        }
        return ActionResult(action, outcome.success, outcome.output)
    }

    private fun availableActions(): List<AiAction> {
        return listOf(
            AiAction.GetSnapshot,
            AiAction.GetPageText,
            AiAction.Navigate(""),
            AiAction.Click("", ""),
            AiAction.Type("", "", ""),
            AiAction.Scroll("down"),
            AiAction.GoBack("back"),
            AiAction.GoForward("forward"),
            AiAction.Wait("")
        )
    }
}
