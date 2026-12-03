package com.browserbro.app.ai

import com.google.gson.Gson
import com.google.gson.JsonArray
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
 * OpenAI-compatible /chat/completions API (OpenAI, OpenRouter, Groq, DeepSeek,
 * Together, local servers, ...).
 */
class MultiProviderEngine(
    private val http: OkHttpClient,
    private val gson: Gson
) : AiEngine {

    override suspend fun decide(
        messages: List<ChatMessage>,
        availableActions: List<AiAction>
    ): AgentDecision = withContext(Dispatchers.IO) {
        val provider = AiProviderStore.activeProvider()
            ?: return@withContext AgentDecision(
                "No AI provider configured. Open ⋮ → Settings → AI providers to add one.",
                emptyList()
            )

        val apiKey = provider.apiKey.trim()
        if (apiKey.isBlank() && provider.type != AiProviderType.CUSTOM) {
            return@withContext AgentDecision(
                "No API key for ${provider.name}. Add it in Settings → AI providers.",
                emptyList()
            )
        }

        val model = provider.resolvedModel
        if (model.isBlank()) {
            return@withContext AgentDecision(
                "No model selected for ${provider.name}. Pick one in Settings → AI providers.",
                emptyList()
            )
        }

        when (provider.type.apiStyle) {
            AiApiStyle.GEMINI -> decideGemini(provider, model, apiKey, messages)
            AiApiStyle.OPENAI -> decideOpenAi(provider, model, apiKey, messages)
        }
    }

    // ---------------------------------------------------------------------
    // Gemini native API
    // ---------------------------------------------------------------------
    private fun decideGemini(
        provider: AiProvider,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>
    ): AgentDecision {
        val base = provider.baseUrl.ifBlank { provider.type.defaultBaseUrl }.trimEnd('/')
        val url = "$base/models/$model:generateContent?key=$apiKey"

        val contents = JsonArray()
        messages.filter { it.role != Role.ACTION }.forEach { msg ->
            val part = JsonObject().apply { addProperty("text", msg.text) }
            val content = JsonObject().apply {
                addProperty("role", if (msg.role == Role.ASSISTANT) "model" else "user")
                add("parts", JsonArray().apply { add(part) })
            }
            contents.add(content)
        }

        val body = JsonObject().apply {
            add("contents", contents)
            add("systemInstruction", JsonObject().apply {
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", systemPrompt) })
                })
            })
            add("tools", JsonArray().apply {
                add(JsonObject().apply { add("functionDeclarations", geminiTools()) })
            })
            add("generationConfig", JsonObject().apply {
                addProperty("temperature", 0.2)
                addProperty("maxOutputTokens", 4096)
            })
        }

        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON))
            .build()

        return try {
            http.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                val root = parseObject(payload)
                if (!response.isSuccessful) {
                    return@use AgentDecision(errorText(root, provider, response.code), emptyList())
                }
                parseGeminiResponse(root, provider)
            }
        } catch (e: Exception) {
            AgentDecision("${provider.name}: ${e.message ?: e.toString()}", emptyList())
        }
    }

    private fun parseGeminiResponse(root: JsonObject?, provider: AiProvider): AgentDecision {
        if (root == null) return AgentDecision("${provider.name}: empty response.", emptyList())

        val feedback = root.get("promptFeedback")?.takeIf { it.isJsonObject }?.asJsonObject
        val blockReason = feedback?.get("blockReason")?.takeIf { it.isJsonPrimitive }?.asString
        if (!blockReason.isNullOrBlank()) {
            return AgentDecision("${provider.name} blocked the prompt: $blockReason", emptyList())
        }

        val candidates = root.getAsJsonArray("candidates")
            ?: return AgentDecision("${provider.name}: no candidates.", emptyList())
        val candidate = candidates.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return AgentDecision("${provider.name}: no content.", emptyList())
        val parts = candidate.getAsJsonObject("content")?.getAsJsonArray("parts")
            ?: return AgentDecision(null, emptyList())

        var text: String? = null
        val actions = mutableListOf<AiAction>()

        for (part in parts) {
            val p = part.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            p.get("text")?.takeIf { it.isJsonPrimitive }?.asString?.let { if (it.isNotBlank()) text = it }
            val call = p.get("functionCall")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val name = call.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val args = call.get("args")?.takeIf { it.isJsonObject }?.asJsonObject
            actions.add(actionFromToolCall(name, args))
        }

        return AgentDecision(text, actions)
    }

    // ---------------------------------------------------------------------
    // OpenAI-compatible API
    // ---------------------------------------------------------------------
    private fun decideOpenAi(
        provider: AiProvider,
        model: String,
        apiKey: String,
        messages: List<ChatMessage>
    ): AgentDecision {
        var base = provider.baseUrl.ifBlank { provider.type.defaultBaseUrl }.trimEnd('/')
        if (base.isBlank()) {
            return AgentDecision("${provider.name}: base URL is empty.", emptyList())
        }
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val chat = JsonArray()
        chat.add(JsonObject().apply {
            addProperty("role", "system")
            addProperty("content", systemPrompt)
        })
        messages.filter { it.role != Role.ACTION }.forEach { msg ->
            chat.add(JsonObject().apply {
                addProperty("role", if (msg.role == Role.ASSISTANT) "assistant" else "user")
                addProperty("content", msg.text)
            })
        }

        val body = JsonObject().apply {
            addProperty("model", model)
            add("messages", chat)
            add("tools", openAiTools())
            addProperty("tool_choice", "auto")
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
                val root = parseObject(payload)
                if (!response.isSuccessful) {
                    return@use AgentDecision(errorText(root, provider, response.code), emptyList())
                }
                parseOpenAiResponse(root, provider)
            }
        } catch (e: Exception) {
            AgentDecision("${provider.name}: ${e.message ?: e.toString()}", emptyList())
        }
    }

    private fun parseOpenAiResponse(root: JsonObject?, provider: AiProvider): AgentDecision {
        if (root == null) return AgentDecision("${provider.name}: empty response.", emptyList())

        val choices = root.getAsJsonArray("choices")
            ?: return AgentDecision("${provider.name}: no choices in response.", emptyList())
        val message = choices.firstOrNull()
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?.get("message")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return AgentDecision("${provider.name}: no message in response.", emptyList())

        val text = message.get("content")
            ?.takeIf { it.isJsonPrimitive }
            ?.asString
            ?.takeIf { it.isNotBlank() }

        val actions = mutableListOf<AiAction>()
        message.get("tool_calls")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { element ->
            val call = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val function = call.get("function")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val name = function.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: return@forEach
            val argsElement = function.get("arguments")
            val args: JsonObject? = when {
                argsElement == null -> null
                argsElement.isJsonObject -> argsElement.asJsonObject
                argsElement.isJsonPrimitive ->
                    runCatching {
                        gson.fromJson(argsElement.asString, JsonObject::class.java)
                    }.getOrNull()
                else -> null
            }
            actions.add(actionFromToolCall(name, args))
        }

        return AgentDecision(text, actions)
    }

    // ---------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------
    private fun parseObject(payload: String): JsonObject? = runCatching {
        gson.fromJson(payload, JsonObject::class.java)
    }.getOrNull()

    private fun errorText(root: JsonObject?, provider: AiProvider, code: Int): String {
        val error = root?.get("error")?.takeIf { it.isJsonObject }?.asJsonObject
        val message = error?.get("message")?.takeIf { it.isJsonPrimitive }?.asString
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
                properties.add(param.first, JsonObject().apply {
                    addProperty("type", "string")
                    addProperty("description", param.second)
                })
                required.add(param.first)
            }
            add(JsonObject().apply {
                addProperty("name", spec.name)
                addProperty("description", spec.description)
                add("parameters", JsonObject().apply {
                    addProperty("type", "object")
                    add("properties", properties)
                    add("required", required)
                })
            })
        }
    }

    private fun openAiTools(): JsonArray = JsonArray().apply {
        toolSpecs.forEach { spec ->
            val properties = JsonObject()
            val required = JsonArray()
            spec.params.forEach { param ->
                properties.add(param.first, JsonObject().apply {
                    addProperty("type", "string")
                    addProperty("description", param.second)
                })
                required.add(param.first)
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

    private fun actionFromToolCall(name: String, args: JsonObject?): AiAction {
        val a = args ?: JsonObject()
        fun str(key: String): String =
            a.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

        return when (name) {
            "navigate" -> AiAction.Navigate(str("url"))
            "click" -> AiAction.Click(str("ref"), str("description").ifBlank { "element" })
            "type" -> AiAction.Type(
                str("ref"),
                str("text"),
                str("description").ifBlank { "field" }
            )
            "scroll" -> AiAction.Scroll(str("direction").ifBlank { "down" })
            "go_back" -> AiAction.GoBack("back")
            "go_forward" -> AiAction.GoForward("forward")
            "get_snapshot" -> AiAction.GetSnapshot
            "get_page_text" -> AiAction.GetPageText
            "wait" -> AiAction.Wait(str("condition"))
            "handoff" -> AiAction.Handoff(str("reason").ifBlank { "manual" })
            else -> AiAction.GetSnapshot
        }
    }

    private data class ToolSpec(
        val name: String,
        val description: String,
        val params: List<Pair<String, String>>
    )

    private companion object {
        val JSON = "application/json".toMediaType()

        const val systemPrompt =
            "You are Browser Bro, an AI browsing agent inside the user's Android browser. " +
                "Use the provided tools to inspect and operate the current page. Prefer " +
                "get_snapshot before clicking. Never claim an action happened unless a tool " +
                "result confirms it. If the user has to log in, complete 2FA, pay, or solve a " +
                "captcha, call handoff. Keep final answers short and reply in the user's language."

        val toolSpecs = listOf(
            ToolSpec(
                "navigate",
                "Open a URL in the browser.",
                listOf("url" to "The URL to navigate to.")
            ),
            ToolSpec(
                "click",
                "Click an element on the page by its snapshot ref id.",
                listOf(
                    "ref" to "Element ref id from get_snapshot.",
                    "description" to "What the element is."
                )
            ),
            ToolSpec(
                "type",
                "Type text into a field on the page by its snapshot ref id.",
                listOf(
                    "ref" to "Element ref id from get_snapshot.",
                    "text" to "Text to type.",
                    "description" to "What the field is."
                )
            ),
            ToolSpec(
                "scroll",
                "Scroll the page up or down.",
                listOf("direction" to "'up' or 'down'.")
            ),
            ToolSpec("go_back", "Navigate back in browser history.", emptyList()),
            ToolSpec("go_forward", "Navigate forward in browser history.", emptyList()),
            ToolSpec(
                "get_snapshot",
                "Get a compact outline of the page with ref ids for interactable elements.",
                emptyList()
            ),
            ToolSpec("get_page_text", "Get the readable text of the current page.", emptyList()),
            ToolSpec(
                "wait",
                "Wait briefly for a condition on the page.",
                listOf("condition" to "What to wait for.")
            ),
            ToolSpec(
                "handoff",
                "Hand control back to the user for login, 2FA, payment, or captcha.",
                listOf("reason" to "Why handoff is needed.")
            )
        )
    }
}
