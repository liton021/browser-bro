package com.browserbro.app.ai

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Talks to whichever provider the user picked in Settings. Gemini uses its
 * native generateContent API; every other provider goes through the
 * OpenAI-compatible /chat/completions API.
 *
 * Both paths implement real function calling (tool_calls / functionCall), so
 * the model sees the results of its own actions and can plan multi-step work.
 */
class MultiProviderEngine(
    private val http: OkHttpClient,
    private val gson: Gson
) : AiEngine {

    override suspend fun decide(
        messages: List<ChatMessage>,
        pageState: String?,
        thinking: ThinkingLevel
    ): AgentDecision = withContext(Dispatchers.IO) {
        val provider = AiProviderStore.activeProvider()
            ?: return@withContext AgentDecision(
                text = "No AI provider configured. Open Settings → AI providers to add one.",
                calls = emptyList()
            )

        val apiKey = provider.apiKey.trim()
        if (apiKey.isBlank() && provider.type != AiProviderType.CUSTOM) {
            return@withContext AgentDecision(
                text = "No API key for ${provider.name}. Add it in Settings → AI providers.",
                calls = emptyList()
            )
        }

        val model = provider.resolvedModel
        if (model.isBlank()) {
            return@withContext AgentDecision(
                text = "No model selected for ${provider.name}. Pick one in Settings → AI providers.",
                calls = emptyList()
            )
        }

        when (provider.type.apiStyle) {
            AiApiStyle.GEMINI -> decideGemini(provider, model, apiKey, messages, pageState, thinking)
            AiApiStyle.OPENAI -> decideOpenAi(provider, model, apiKey, messages, pageState, thinking)
        }
    }

    // ---------------------------------------------------------------------
    // Gemini native API
    // ---------------------------------------------------------------------
    private fun decideGemini(
        provider: AiProvider,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>,
        pageState: String?,
        thinking: ThinkingLevel
    ): AgentDecision {
        val base = provider.baseUrl.ifBlank { provider.type.defaultBaseUrl }.trimEnd('/')
        val url = "$base/models/$model:generateContent?key=$apiKey"

        val contents = JsonArray()
        messages.forEach { msg ->
            when (msg.role) {
                Role.USER, Role.SYSTEM -> contents.add(geminiText("user", msg.text))
                Role.ASSISTANT -> {
                    val parts = JsonArray()
                    if (!msg.text.isNullOrBlank()) {
                        parts.add(JsonObject().apply { addProperty("text", msg.text) })
                    }
                    if (!msg.toolName.isNullOrBlank()) {
                        parts.add(JsonObject().apply {
                            add("functionCall", JsonObject().apply {
                                addProperty("name", msg.toolName)
                                add("args", argsObject(msg.toolArgs))
                            })
                        })
                    }
                    if (parts.size() > 0) {
                        contents.add(JsonObject().apply {
                            addProperty("role", "model")
                            add("parts", parts)
                        })
                    }
                }
                Role.TOOL -> {
                    if (!msg.toolName.isNullOrBlank()) {
                        contents.add(JsonObject().apply {
                            addProperty("role", "user")
                            add("parts", JsonArray().apply {
                                add(JsonObject().apply {
                                    add("functionResponse", JsonObject().apply {
                                        addProperty("name", msg.toolName)
                                        add("response", JsonObject().apply {
                                            addProperty("result", msg.text)
                                        })
                                    })
                                })
                            })
                        })
                    }
                }
                else -> Unit
            }
        }

        if (!pageState.isNullOrBlank()) {
            // Gemini prefers alternating turns, so fold the page state into the
            // pending user turn (the user request or the tool result) instead of
            // appending a second consecutive user message.
            val last = contents.lastOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
            val lastRole = last?.get("role")?.takeIf { it.isJsonPrimitive }?.asString
            if (last != null && lastRole == "user") {
                last.getAsJsonArray("parts")?.add(JsonObject().apply {
                    addProperty("text", "Current page state:\n$pageState")
                })
            } else {
                contents.add(geminiText("user", "Current page state:\n$pageState"))
            }
        }

        val generation = JsonObject().apply {
            addProperty("temperature", 0.2)
            addProperty("maxOutputTokens", 8192)
        }
        if (model.contains("2.5") || model.contains("thinking")) {
            val budget = when (thinking) {
                ThinkingLevel.OFF -> if (model.contains("pro")) 128 else 0
                ThinkingLevel.LOW -> 1024
                ThinkingLevel.MEDIUM -> 4096
                ThinkingLevel.HIGH -> 8192
            }
            generation.add("thinkingConfig", JsonObject().apply {
                addProperty("includeThoughts", true)
                addProperty("thinkingBudget", budget)
            })
        }

        val body = JsonObject().apply {
            add("contents", contents)
            add("systemInstruction", JsonObject().apply {
                add("parts", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("text", systemPrompt(thinking))
                    })
                })
            })
            add("tools", JsonArray().apply {
                add(JsonObject().apply { add("functionDeclarations", geminiTools()) })
            })
            add("generationConfig", generation)
        }

        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON))
            .build()

        return try {
            http.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                val root = parseResponse(payload)
                if (!response.isSuccessful) {
                    return@use AgentDecision(errorText(root, provider, response.code), calls = emptyList())
                }
                parseGeminiResponse(root, provider)
            }
        } catch (e: Exception) {
            AgentDecision("${provider.name}: ${e.message ?: e.toString()}", calls = emptyList())
        }
    }

    private fun parseGeminiResponse(root: JsonObject?, provider: AiProvider): AgentDecision {
        if (root == null) return AgentDecision("${provider.name}: empty response.", calls = emptyList())

        val feedback = root.get("promptFeedback")?.takeIf { it.isJsonObject }?.asJsonObject
        val blockReason = feedback?.get("blockReason")?.takeIf { it.isJsonPrimitive }?.asString
        if (!blockReason.isNullOrBlank()) {
            return AgentDecision("${provider.name} blocked the prompt: $blockReason", calls = emptyList())
        }

        val candidates = root.getAsJsonArray("candidates")
            ?: return AgentDecision("${provider.name}: no candidates.", calls = emptyList())
        val candidate = candidates.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return AgentDecision("${provider.name}: no content.", calls = emptyList())
        val parts = candidate.getAsJsonObject("content")?.getAsJsonArray("parts")
        if (parts == null) {
            val reason = candidate.get("finishReason")
                ?.takeIf { it.isJsonPrimitive }?.asString
            val message = if (!reason.isNullOrBlank() && reason != "STOP") {
                "${provider.name} stopped before answering ($reason). " +
                    "Try another model or rephrase the request."
            } else {
                "${provider.name} returned an empty answer. Try again."
            }
            return AgentDecision(message, calls = emptyList())
        }

        val text = StringBuilder()
        val thoughts = StringBuilder()
        val calls = mutableListOf<ToolCall>()
        var index = 0

        for (part in parts) {
            val p = part.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val isThought = p.get("thought")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            p.get("text")?.takeIf { it.isJsonPrimitive }?.asString?.let { value ->
                if (value.isNotBlank()) {
                    if (isThought) thoughts.append(value).append('\n') else text.append(value)
                }
            }
            val call = p.get("functionCall")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val name = call.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val args = call.get("args")?.takeIf { it.isJsonObject }?.asJsonObject
            val argsJson = args?.toString() ?: "{}"
            val action = actionFromToolCall(name, args)
            calls.add(
                ToolCall(
                    id = "g_${System.nanoTime()}_${index++}",
                    // Echoing a tool name we never declared makes Gemini reject
                    // the follow-up turn, so report the snapshot fallback.
                    name = if (isKnownTool(name)) name else "get_snapshot",
                    argsJson = argsJson,
                    action = action
                )
            )
        }

        return AgentDecision(
            text = text.toString().trim().takeIf { it.isNotBlank() },
            thoughts = thoughts.toString().trim().takeIf { it.isNotBlank() }?.take(3000),
            calls = calls
        )
    }

    // ---------------------------------------------------------------------
    // OpenAI-compatible API
    // ---------------------------------------------------------------------
    private fun decideOpenAi(
        provider: AiProvider,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>,
        pageState: String?,
        thinking: ThinkingLevel
    ): AgentDecision {
        var base = provider.baseUrl.ifBlank { provider.type.defaultBaseUrl }.trimEnd('/')
        if (base.isBlank()) {
            return AgentDecision("${provider.name}: base URL is empty.", calls = emptyList())
        }
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val chat = JsonArray()
        chat.add(JsonObject().apply {
            addProperty("role", "system")
            addProperty("content", systemPrompt(thinking))
        })

        messages.forEach { msg ->
            when (msg.role) {
                Role.USER, Role.SYSTEM -> chat.add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty("content", msg.text)
                })

                Role.ASSISTANT -> {
                    val obj = JsonObject()
                    obj.addProperty("role", "assistant")
                    if (msg.text.isBlank()) {
                        obj.add("content", JsonNull.INSTANCE)
                    } else {
                        obj.addProperty("content", msg.text)
                    }
                    if (!msg.toolName.isNullOrBlank()) {
                        obj.add("tool_calls", JsonArray().apply {
                            add(JsonObject().apply {
                                addProperty("id", msg.toolCallId ?: "call_0")
                                addProperty("type", "function")
                                add("function", JsonObject().apply {
                                    addProperty("name", msg.toolName)
                                    addProperty("arguments", msg.toolArgs ?: "{}")
                                })
                            })
                        })
                    }
                    chat.add(obj)
                }

                Role.TOOL -> chat.add(JsonObject().apply {
                    addProperty("role", "tool")
                    addProperty("tool_call_id", msg.toolCallId ?: "call_0")
                    addProperty("content", msg.text)
                })

                else -> Unit
            }
        }

        if (!pageState.isNullOrBlank()) {
            chat.add(JsonObject().apply {
                addProperty("role", "user")
                addProperty("content", "Current page state:\n$pageState")
            })
        }

        val wantsReasoning = model.contains("o1") || model.contains("o3") ||
            model.contains("o4") || model.contains("gpt-5") ||
            model.contains("reason") || model.contains("r1") || model.contains("thinking")

        val body = JsonObject().apply {
            addProperty("model", model)
            add("messages", chat)
            add("tools", openAiTools())
            addProperty("tool_choice", "auto")
            if (!wantsReasoning) addProperty("temperature", 0.2)
        }

        if (wantsReasoning && thinking != ThinkingLevel.OFF) {
            body.addProperty(
                "reasoning_effort",
                when (thinking) {
                    ThinkingLevel.LOW -> "low"
                    ThinkingLevel.HIGH -> "high"
                    else -> "medium"
                }
            )
        }
        if (provider.type == AiProviderType.OPENROUTER && thinking != ThinkingLevel.OFF) {
            val reasoner = model.contains("reason") || model.contains("thinking") ||
                model.contains("r1") || model.contains("o1") || model.contains("o3")
            if (reasoner) {
                body.add("reasoning", JsonObject().apply {
                    addProperty("effort", thinking.name.lowercase())
                })
            }
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON))
        if (apiKey.isNotBlank()) requestBuilder.header("Authorization", "Bearer $apiKey")
        if (provider.type == AiProviderType.OPENROUTER) {
            requestBuilder.header("HTTP-Referer", "https://github.com/liton021/browser-bro")
            requestBuilder.header("X-Title", "Browser Bro")
        }

        return try {
            http.newCall(requestBuilder.build()).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                val root = parseResponse(payload)
                if (!response.isSuccessful) {
                    return@use AgentDecision(errorText(root, provider, response.code), calls = emptyList())
                }
                parseOpenAiResponse(root, provider)
            }
        } catch (e: Exception) {
            AgentDecision("${provider.name}: ${e.message ?: e.toString()}", calls = emptyList())
        }
    }

    private fun parseOpenAiResponse(root: JsonObject?, provider: AiProvider): AgentDecision {
        if (root == null) return AgentDecision("${provider.name}: empty response.", calls = emptyList())

        val choices = root.getAsJsonArray("choices")
            ?: return AgentDecision("${provider.name}: no choices in response.", calls = emptyList())
        val message = choices.firstOrNull()
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?.get("message")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return AgentDecision("${provider.name}: no message in response.", calls = emptyList())

        val text = contentOf(message)

        val thoughts = reasoningOf(message)

        val calls = mutableListOf<ToolCall>()
        val toolCalls = message.get("tool_calls")?.takeIf { it.isJsonArray }?.asJsonArray
        if (toolCalls != null) {
            toolCalls.forEach { element ->
                val call = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
                val function = call.get("function")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
                val name = function.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: return@forEach
                val args = parseArgs(function.get("arguments"))
                calls.add(
                    ToolCall(
                        id = call.get("id")?.takeIf { it.isJsonPrimitive }?.asString
                            ?: "call_${System.nanoTime()}",
                        name = if (isKnownTool(name)) name else "get_snapshot",
                        argsJson = args.toString(),
                        action = actionFromToolCall(name, args)
                    )
                )
            }
        }

        // Legacy single function_call shape.
        val legacy = message.get("function_call")?.takeIf { it.isJsonObject }?.asJsonObject
        if (legacy != null) {
            val name = legacy.get("name")?.takeIf { it.isJsonPrimitive }?.asString
            if (!name.isNullOrBlank()) {
                val args = parseArgs(legacy.get("arguments"))
                calls.add(
                    ToolCall(
                        id = "call_${System.nanoTime()}",
                        name = name,
                        argsJson = args.toString(),
                        action = actionFromToolCall(name, args)
                    )
                )
            }
        }

        return AgentDecision(
            text = text,
            thoughts = thoughts?.take(3000),
            calls = calls
        )
    }

    /** Providers may return content as a string or a list of text parts. */
    private fun contentOf(message: JsonObject): String? {
        val content = message.get("content") ?: return null
        if (content.isJsonPrimitive) {
            return runCatching { content.asString }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        if (content.isJsonArray) {
            val joined = content.asJsonArray.mapNotNull { element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                obj.get("text")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
            }.joinToString(" ")
            return joined.takeIf { it.isNotBlank() }
        }
        return null
    }

    /** Providers disagree on where they put reasoning; check the usual fields. */
    private fun reasoningOf(message: JsonObject): String? {
        val direct = message.get("reasoning_content") ?: message.get("reasoning")
            ?: message.get("thinking")
        if (direct == null) return null
        if (direct.isJsonPrimitive) {
            return direct.asString.takeIf { it.isNotBlank() }
        }
        if (direct.isJsonObject) {
            val obj = direct.asJsonObject
            val nested = obj.get("content") ?: obj.get("text") ?: obj.get("summary")
            if (nested != null && nested.isJsonPrimitive) {
                return nested.asString.takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun parseArgs(element: com.google.gson.JsonElement?): JsonObject = when {
        element == null -> JsonObject()
        element.isJsonObject -> element.asJsonObject
        element.isJsonPrimitive -> runCatching {
            gson.fromJson(element.asString, JsonObject::class.java)
        }.getOrNull() ?: JsonObject()
        else -> JsonObject()
    }

    // ---------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------
    private fun parseResponse(payload: String?): JsonObject? {
        if (payload.isNullOrBlank()) return null
        return runCatching { gson.fromJson(payload, JsonObject::class.java) }.getOrNull()
    }

    private fun argsObject(json: String?): JsonObject {
        if (json.isNullOrBlank()) return JsonObject()
        return runCatching { gson.fromJson(json, JsonObject::class.java) }.getOrNull()
            ?: JsonObject()
    }

    private fun geminiText(role: String, text: String): JsonObject = JsonObject().apply {
        addProperty("role", role)
        add("parts", JsonArray().apply {
            add(JsonObject().apply { addProperty("text", text) })
        })
    }

    private fun errorText(root: JsonObject?, provider: AiProvider, code: Int): String {
        val error = root?.get("error")?.takeIf { it.isJsonObject }?.asJsonObject
        val message = error?.get("message")?.takeIf { it.isJsonPrimitive }?.asString
            ?: root?.get("message")?.takeIf { it.isJsonPrimitive }?.asString
        return if (message.isNullOrBlank()) {
            "${provider.name}: request failed (HTTP $code)."
        } else {
            "${provider.name}: $message"
        }
    }

    private fun geminiTools(): JsonArray = JsonArray().apply {
        toolSpecs.forEach { spec ->
            val properties = JsonObject()
            val required = JsonArray()
            spec.params.forEach { param ->
                properties.add(param.name, JsonObject().apply {
                    addProperty("type", param.type)
                    addProperty("description", param.description)
                })
                required.add(param.name)
            }
            add(JsonObject().apply {
                addProperty("name", spec.name)
                addProperty("description", spec.description)
                if (spec.params.isNotEmpty()) {
                    add("parameters", JsonObject().apply {
                        addProperty("type", "object")
                        add("properties", properties)
                        add("required", required)
                    })
                }
            })
        }
    }

    private fun openAiTools(): JsonArray = JsonArray().apply {
        toolSpecs.forEach { spec ->
            val properties = JsonObject()
            val required = JsonArray()
            spec.params.forEach { param ->
                properties.add(param.name, JsonObject().apply {
                    addProperty("type", param.type)
                    addProperty("description", param.description)
                })
                required.add(param.name)
            }
            add(JsonObject().apply {
                addProperty("type", "function")
                add("function", JsonObject().apply {
                    addProperty("name", spec.name)
                    addProperty("description", spec.description)
                    add("parameters", JsonObject().apply {
                        addProperty("type", "object")
                        add("properties", properties)
                        add("required", required)
                    })
                })
            })
        }
    }

    private fun isKnownTool(name: String): Boolean = toolSpecs.any { it.name == name }

    private fun actionFromToolCall(name: String, args: JsonObject?): AiAction {
        val a = args ?: JsonObject()
        fun str(key: String): String =
            runCatching { a.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty() }
                .getOrDefault("")
        fun bool(key: String): Boolean =
            runCatching { a.get(key)?.takeIf { it.isJsonPrimitive }?.asBoolean }
                .getOrNull() ?: false

        return when (name) {
            "navigate" -> AiAction.Navigate(str("url"))
            "click" -> AiAction.Click(str("ref"), str("description").ifBlank { "element" })
            "type" -> AiAction.Type(
                str("ref"),
                str("text"),
                str("description").ifBlank { "field" },
                submit = bool("submit")
            )
            "select_option" -> AiAction.SelectOption(
                str("ref"),
                str("value"),
                str("description").ifBlank { "dropdown" }
            )
            "press_key" -> AiAction.PressKey(str("key").ifBlank { "Enter" })
            "scroll" -> AiAction.Scroll(str("direction").ifBlank { "down" })
            "scroll_to" -> AiAction.ScrollTo(
                str("ref"),
                str("description").ifBlank { "element" }
            )
            "go_back" -> AiAction.GoBack("back")
            "go_forward" -> AiAction.GoForward("forward")
            "get_snapshot" -> AiAction.GetSnapshot
            "get_page_text" -> AiAction.GetPageText
            "wait" -> AiAction.Wait(str("condition"))
            "handoff" -> AiAction.Handoff(str("reason").ifBlank { "manual" })
            else -> AiAction.GetSnapshot
        }
    }

    private data class ToolParam(
        val name: String,
        val description: String,
        val type: String = "string"
    )

    private data class ToolSpec(
        val name: String,
        val description: String,
        val params: List<ToolParam>
    )

    private companion object {
        val JSON = "application/json".toMediaType()

        fun systemPrompt(thinking: ThinkingLevel): String {
            val depth = when (thinking) {
                ThinkingLevel.OFF -> "Do not overthink. Act directly."
                ThinkingLevel.LOW -> "Think briefly before acting."
                ThinkingLevel.MEDIUM -> "Think one step ahead before each action."
                ThinkingLevel.HIGH -> "Think carefully, consider alternatives, and verify each result."
            }
            return "You are Browser Bro, an AI browsing agent inside the user's Android browser. " +
                "You can read the page and operate it with tools. Rules:\n" +
                "- The CURRENT PAGE STATE is attached to every message. Use its [eN] refs for click/type.\n" +
                "- The snapshot shows roughly 70 elements and the start of the page text. " +
                "For a summary or a factual question about a long page, call get_page_text first.\n" +
                "- Request exactly ONE tool call per turn, then wait for its result.\n" +
                "- Never claim something happened unless a tool result confirms it.\n" +
                "- If an action fails twice, try a different element or call get_snapshot.\n" +
                "- Prefer typing into a site's own search box over navigating away.\n" +
                "- For login, 2FA, captcha, payment or file uploads, call handoff.\n" +
                "- When the task is done, reply with a short final answer in the user's language. " +
                "Use Markdown (headings, bold, lists) when it helps readability.\n" +
                "Reasoning depth: ${thinking.label}. $depth"
        }

        val toolSpecs = listOf(
            ToolSpec(
                "navigate",
                "Open a URL in the current tab. Prefer clicking links when possible.",
                listOf(ToolParam("url", "Absolute URL to open."))
            ),
            ToolSpec(
                "click",
                "Tap an element on the page using its ref id from the page state.",
                listOf(
                    ToolParam("ref", "Element ref, e.g. e12."),
                    ToolParam("description", "What the element is, in a few words.")
                )
            ),
            ToolSpec(
                "type",
                "Tap a text field and type into it as a real user would.",
                listOf(
                    ToolParam("ref", "Field ref, e.g. e7."),
                    ToolParam("text", "Text to type."),
                    ToolParam("description", "What the field is."),
                    ToolParam("submit", "Set true to press Enter after typing.", "boolean")
                )
            ),
            ToolSpec(
                "select_option",
                "Choose an option in a <select> dropdown.",
                listOf(
                    ToolParam("ref", "Select element ref."),
                    ToolParam("value", "Visible option text or value."),
                    ToolParam("description", "What the dropdown is.")
                )
            ),
            ToolSpec(
                "press_key",
                "Press a key on the page: Enter, Tab, Escape, Backspace, ArrowDown, ArrowUp.",
                listOf(ToolParam("key", "Key name."))
            ),
            ToolSpec(
                "scroll",
                "Scroll the page (or the inner scrollable area) up or down.",
                listOf(ToolParam("direction", "'up' or 'down'."))
            ),
            ToolSpec(
                "scroll_to",
                "Scroll an element into view without clicking it.",
                listOf(
                    ToolParam("ref", "Element ref."),
                    ToolParam("description", "What the element is.")
                )
            ),
            ToolSpec("go_back", "Go back in browser history.", emptyList()),
            ToolSpec("go_forward", "Go forward in browser history.", emptyList()),
            ToolSpec(
                "get_snapshot",
                "Re-read the page and get fresh element refs.",
                emptyList()
            ),
            ToolSpec("get_page_text", "Read the full visible text of the page.", emptyList()),
            ToolSpec(
                "wait",
                "Wait until the page shows text, a selector, or a URL. Prefix with text:, selector:, url: or gone:.",
                listOf(ToolParam("condition", "Condition to wait for."))
            ),
            ToolSpec(
                "handoff",
                "Hand control to the user for login, 2FA, payment, captcha or uploads.",
                listOf(ToolParam("reason", "Why the user must take over."))
            )
        )
    }
}
