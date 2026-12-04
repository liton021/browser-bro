package com.browserbro.app.ai

import com.browserbro.app.browser.ActionOutcome
import com.browserbro.app.browser.BrowserController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Drives the AI agent: reads the page, asks the model what to do, executes the
 * requested tool through real browser input, and feeds the result back.
 *
 * Every step is published to [steps] so the chat UI can show a live timeline,
 * and every model "thought" is published as a [Role.THOUGHT] message.
 *
 * Actions that change page state pause on [pendingAction] until the user calls
 * [approve] or [deny].
 */
class AgentLoop(
    private val engine: AiEngine,
    private val browser: BrowserController,
    private val onMessage: (ChatMessage) -> Unit,
    private val onActionResult: (ActionResult) -> Unit,
    private val userName: () -> String = { "" }
) {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val conversation = mutableListOf<ChatMessage>()
    private val approvalFlags = mutableMapOf<AiAction, Boolean>()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _pendingAction = MutableStateFlow<AiAction?>(null)
    val pendingAction: StateFlow<AiAction?> = _pendingAction.asStateFlow()

    private val _steps = MutableStateFlow<List<AgentStep>>(emptyList())
    val steps: StateFlow<List<AgentStep>> = _steps.asStateFlow()

    /** Last failure, surfaced in the chat with a retry action. */
    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearError() { _lastError.value = null }

    private var job: Job? = null

    /** When true, actions run without asking again for this task. */
    private var allowAll = false

    /** Guards the "running" flag when an old cancelled job finishes late. */
    private var generation = 0
    private var stepCounter = 0

    /**
     * Run a user request to completion. The loop may pause for permissions.
     */
    fun run(userText: String) {
        if (_running.value) return
        val text = userText.trim()
        if (text.isEmpty()) return

        conversation.add(ChatMessage(Role.USER, text))
        onMessage(ChatMessage(Role.USER, text))
        _lastError.value = null
        // Light personalisation: the assistant knows who it is helping without
        // the user having to repeat their name in every thread.
        val name = userName().trim()
        if (conversation.size == 1 && name.isNotBlank()) {
            conversation.add(
                0,
                ChatMessage(
                    Role.SYSTEM,
                    "The user's name is $name. Use it naturally when it helps, " +
                        "but never repeat it unnecessarily."
                )
            )
        }
        _steps.value = emptyList()
        stepCounter = 0
        allowAll = false
        _running.value = true
        val myGeneration = ++generation

        job = scope.launch {
            try {
                var step = 0
                var failures = 0
                var finished = false

                while (step < 12) {
                    step++

                    val readId = pushStep("Reading the page", "Looking at what is on screen")
                    val page = browser.getPageState()
                    finishStep(
                        readId,
                        if (page.success) StepStatus.DONE else StepStatus.FAILED,
                        if (page.success) pageHint(page.output) else page.output.take(160)
                    )
                    if (!page.success) {
                        val msg = ChatMessage(Role.ASSISTANT, page.output)
                        conversation.add(msg)
                        onMessage(msg)
                        finished = true
                        break
                    }

                    val thinkId = pushStep("Thinking", "Planning the next step")
                    val thinking = AiProviderStore.activeProvider()?.thinkingLevel
                        ?: ThinkingLevel.MEDIUM
                    val decision = engine.decide(conversation.toList(), page.output, thinking)
                    finishStep(thinkId, StepStatus.DONE, thoughtHint(decision))

                    decision.thoughts?.let {
                        onMessage(ChatMessage(Role.THOUGHT, it.take(3000)))
                    }

                    if (decision.calls.isEmpty()) {
                        val answer = decision.text?.trim()
                        val msg = ChatMessage(
                            Role.ASSISTANT,
                            if (!answer.isNullOrBlank()) {
                                answer
                            } else {
                                "I didn't get a usable answer from the model. " +
                                    "Try again, or switch to another model."
                            }
                        )
                        conversation.add(msg)
                        onMessage(msg)
                        finished = true
                        break
                    }

                    // The model's plan sentence (if any) is reasoning, not the answer.
                    val plan = decision.text?.trim()
                    if (!plan.isNullOrBlank()) {
                        onMessage(ChatMessage(Role.THOUGHT, plan.take(1200)))
                    }

                    // One tool call per turn keeps refs fresh and the UI readable.
                    val call = decision.calls.first()
                    conversation.add(
                        ChatMessage(
                            role = Role.ASSISTANT,
                            text = plan.orEmpty(),
                            toolCallId = call.id,
                            toolName = call.name,
                            toolArgs = call.argsJson
                        )
                    )

                    if (call.action.requiresPermission && !allowAll) {
                        val waitId = pushStep("Waiting for your approval", call.action.summary)
                        _pendingAction.value = call.action
                        val approved = awaitApproval(call.action)
                        _pendingAction.value = null
                        finishStep(
                            waitId,
                            if (approved) StepStatus.DONE else StepStatus.FAILED,
                            if (approved) "Approved" else "Declined"
                        )
                        if (!approved) {
                            conversation.add(
                                ChatMessage(
                                    role = Role.TOOL,
                                    text = "The user declined this action. Do not repeat it.",
                                    toolCallId = call.id,
                                    toolName = call.name
                                )
                            )
                            continue
                        }
                    }

                    val actId = pushStep(call.action.summary, "Working on it")
                    val result = execute(call.action)
                    onActionResult(result)
                    finishStep(
                        actId,
                        if (result.success) StepStatus.DONE else StepStatus.FAILED,
                        result.output.take(180)
                    )
                    conversation.add(
                        ChatMessage(
                            role = Role.TOOL,
                            text = result.output,
                            toolCallId = call.id,
                            toolName = call.name
                        )
                    )

                    failures = if (result.success) 0 else failures + 1
                    if (failures >= 3) {
                        conversation.add(
                            ChatMessage(
                                Role.USER,
                                "Three actions in a row failed. Stop repeating the same approach. " +
                                    "Take a fresh snapshot, try different elements, or call handoff."
                            )
                        )
                        failures = 0
                    }

                    // A handoff means a human is now driving; stop touching the
                    // page until the user asks again.
                    if (call.action is AiAction.Handoff) {
                        finished = true
                        break
                    }
                }

                if (!finished) {
                    val msg = ChatMessage(
                        Role.ASSISTANT,
                        "I stopped after 12 steps. Tell me how you'd like to continue."
                    )
                    onMessage(msg)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Never leave the user with a frozen "running" state and no reason.
                if (myGeneration == generation) {
                    val message = failure.message?.take(240) ?: failure.javaClass.simpleName
                    _lastError.value = message
                    onMessage(
                        ChatMessage(
                            Role.ASSISTANT,
                            "I hit an error while working: $message\n\n" +
                                "Try again, or switch to another model in Settings."
                        )
                    )
                }
            } finally {
                if (myGeneration == generation) {
                    _running.value = false
                    _pendingAction.value = null
                    _steps.value = _steps.value.map {
                        if (it.status == StepStatus.RUNNING) {
                            it.copy(status = StepStatus.DONE, detail = it.detail)
                        } else {
                            it
                        }
                    }
                }
            }
        }
    }

    /** Stop any running loop. */
    fun stop() {
        generation++
        _pendingAction.value = null
        job?.cancel()
        job = null
        _running.value = false
        _steps.value = _steps.value.map {
            if (it.status == StepStatus.RUNNING) {
                it.copy(status = StepStatus.FAILED, detail = "Stopped")
            } else {
                it
            }
        }
    }

    /** Clears the conversation. Ignored while the agent is working. */
    fun reset() {
        if (_running.value) return
        conversation.clear()
        approvalFlags.clear()
        _pendingAction.value = null
        _steps.value = emptyList()
        stepCounter = 0
    }

    /**
     * Restores a saved thread so follow-up questions keep their context. Only
     * real user/assistant turns are replayed to the model; tool traffic from the
     * previous session would be meaningless to it.
     */
    fun restoreContext(messages: List<ChatMessage>) {
        if (_running.value) return
        reset()
        conversation.addAll(
            messages.filter {
                (it.role == Role.USER || it.role == Role.ASSISTANT) && it.toolName == null
            }
        )
    }

    fun approve(action: AiAction) {
        approvalFlags[action] = true
    }

    /** Trust the agent for the rest of this task. */
    fun approveAll() {
        allowAll = true
        _pendingAction.value?.let { approvalFlags[it] = true }
    }

    fun deny(action: AiAction) {
        approvalFlags[action] = false
    }

    private suspend fun awaitApproval(action: AiAction): Boolean {
        while (_pendingAction.value != null) {
            val flag = approvalFlags.remove(action)
            if (flag != null) return flag
            delay(150)
        }
        return false
    }

    private suspend fun execute(action: AiAction): ActionResult {
        val outcome: ActionOutcome = when (action) {
            is AiAction.Navigate -> browser.navigate(action.url)
            is AiAction.Click -> browser.click(action.ref)
            is AiAction.Type -> browser.type(action.ref, action.text, action.submit)
            is AiAction.SelectOption -> browser.selectOption(action.ref, action.value)
            is AiAction.PressKey -> browser.pressKey(action.key)
            is AiAction.Scroll -> browser.scroll(action.direction)
            is AiAction.ScrollTo -> browser.scrollTo(action.ref)
            is AiAction.GoBack -> browser.goBack()
            is AiAction.GoForward -> browser.goForward()
            is AiAction.GetSnapshot -> browser.getSnapshot()
            is AiAction.GetPageText -> browser.getPageText()
            is AiAction.Wait -> browser.wait(action.condition)
            is AiAction.Handoff -> {
                onMessage(
                    ChatMessage(
                        Role.ASSISTANT,
                        "Please take over: ${action.reason}. Tell me when you're done."
                    )
                )
                ActionOutcome(true, "Handed control to the user: ${action.reason}")
            }
        }
        return ActionResult(action, outcome.success, outcome.output)
    }

    private fun pageHint(state: String): String {
        val url = state.lineSequence()
            .firstOrNull { it.startsWith("URL: ") }
            ?.removePrefix("URL: ")
            .orEmpty()
        val count = state.lineSequence()
            .firstOrNull { it.startsWith("Interactive elements") }
            ?.substringAfter('(', "")
            ?.substringBefore(')')
            .orEmpty()
        return if (count.isNotBlank()) "$count elements · ${url.take(46)}" else url.take(60)
    }

    private fun thoughtHint(decision: AgentDecision): String {
        if (decision.calls.isNotEmpty()) return "Chose: ${decision.calls.first().name}"
        return if (decision.text.isNullOrBlank()) "Done" else "Answer ready"
    }

    private fun pushStep(label: String, detail: String): Int {
        val id = ++stepCounter
        _steps.value = _steps.value + AgentStep(
            id = id,
            label = label,
            detail = detail,
            status = StepStatus.RUNNING
        )
        return id
    }

    private fun finishStep(id: Int, status: StepStatus, detail: String? = null) {
        _steps.value = _steps.value.map {
            if (it.id == id) it.copy(status = status, detail = detail ?: it.detail) else it
        }
    }
}
