package com.browserbro.app.ai

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Gemini API implementation of [AiEngine]. Uses the generateContent endpoint
 * with function-calling to drive the browser. The API key is provided at call
 * time so the user can configure it in settings without hard-coding it.
 */
class GeminiEngine(
    private val http: OkHttpClient,
    private val gson: Gson
) : AiEngine {

    companion object {
        const val DEFAULT_MODEL = "gemini-2.0-flash"
    }

    override suspend fun decide(
        messages: List<ChatMessage>,
        availableActions: List<AiAction>
    ): AgentDecision = withContext(Dispatchers.IO) {
        val apiKey = ApiKeyStore.key
        if (apiKey.isNullOrBlank()) {
            return@withContext AgentDecision(
                text = "No AI API key configured. Open Settings and add your Gemini API key to enable the assistant.",
                actions = emptyList()
            )
        }

        val model = ApiKeyStore.model.ifBlank { DEFAULT_MODEL }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        // Build the request body.
        val contents = JsonArray()
        messages.filter { it.role != Role.ACTION }.forEach { msg ->
            val part = JsonObject()
            part.addProperty("text", msg.text)
            val content = JsonObject()
            content.addProperty("role", if (msg.role == Role.ASSISTANT) "model" else "user")
            content.add("parts", JsonArray().apply { add(part) })
            contents.add(content)
        }

        // Describe available browser tools for function calling.
        val tools = JsonArray()
        val functionDeclarations = JsonArray()
        functionDeclarations.add(toolDeclaration("navigate", "Open a URL in the browser.", mapOf("url" to "The URL to navigate to.")))
        functionDeclarations.add(toolDeclaration("click", "Click an element on the page by its ref id.", mapOf("ref" to "Element ref id.", "description" to "What the element is.")))
        functionDeclarations.add(toolDeclaration("type", "Type text into a field on the page by its ref id.", mapOf("ref" to "Element ref id.", "text" to "Text to type.", "description" to "What the field is.")))
        functionDeclarations.add(toolDeclaration("scroll", "Scroll the page.", mapOf("direction" to "'up' or 'down'.")))
        functionDeclarations.add(toolDeclaration("go_back", "Navigate back in browser history.", emptyMap()))
        functionDeclarations.add(toolDeclaration("go_forward", "Navigate forward in browser history.", emptyMap()))
        functionDeclarations.add(toolDeclaration("get_snapshot", "Get a compact, interactable outline of the current page with ref ids for elements.", emptyMap()))
        functionDeclarations.add(toolDeclaration("get_page_text", "Get the readable text content of the current page.", emptyMap()))
        functionDeclarations.add(toolDeclaration("wait", "Wait for a condition on the page.", mapOf("condition" to "What to wait for.")))
        functionDeclarations.add(toolDeclaration("handoff", "Hand control back to the user for a step only a human can do (login, 2FA, payment, captcha).", mapOf("reason" to "Why handoff is needed.")))
        val toolsObj = JsonObject()
        toolsObj.add("functionDeclarations", functionDeclarations)
        tools.add(toolsObj)

        val body = JsonObject()
        body.add("contents", contents)
        body.add("tools", tools)
        body.add("generationConfig", JsonObject().apply {
            addProperty("temperature", 0.2)
            addProperty("maxOutputTokens", 4096)
        })

        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            http.newCall(req).execute().use { resp ->
                val respBody = resp.body?.string() ?: return@withContext AgentDecision("Empty response from AI.", emptyList())
                if (!resp.isSuccessful) {
                    return@withContext AgentDecision("AI request failed (${resp.code}). Check your API key and model.", emptyList())
                }
                parseResponse(respBody, availableActions)
            }
        } catch (e: Exception) {
            AgentDecision("AI request error: ${e.message ?: e.toString()}", emptyList())
        }
    }

    private fun toolDeclaration(name: String, desc: String, params: Map<String, String>): JsonObject {
        val paramsObj = JsonObject()
        paramsObj.addProperty("type", "object")
        val props = JsonObject()
        val required = JsonArray()
        params.forEach { (k, v) ->
            val p = JsonObject()
            p.addProperty("type", "string")
            p.addProperty("description", v)
            props.add(k, p)
            required.add(k)
        }
        paramsObj.add("properties", props)
        paramsObj.add("required", required)
        return JsonObject().apply {
            addProperty("name", name)
            addProperty("description", desc)
            add("parameters", paramsObj)
        }
    }

    private fun parseResponse(respBody: String, availableActions: List<AiAction>): AgentDecision {
        val root = gson.fromJson(respBody, JsonObject::class.java) ?: return AgentDecision("No parseable response.", emptyList())
        val candidates = root.getAsJsonArray("candidates") ?: return AgentDecision("No candidates.", emptyList())
        val firstCandidate = candidates.firstOrNull()
        val candidate = if (firstCandidate != null && firstCandidate.isJsonObject()) firstCandidate.getAsJsonObject() else null
            ?: return AgentDecision("No content.", emptyList())
        val content = candidate.getAsJsonObject("content") ?: return AgentDecision(null, emptyList())
        val parts = content.getAsJsonArray("parts") ?: return AgentDecision(null, emptyList())

        var text: String? = null
        val actions = mutableListOf<AiAction>()

        for (part in parts) {
            val p = if (part.isJsonObject()) part.getAsJsonObject() else continue
            if (p.has("text")) {
                val t = p.get("text")
                if (t != null && t.isJsonPrimitive()) text = t.getAsString()
            }
            val fnCall = p.getAsJsonObject("functionCall")
            if (fnCall != null) {
                val nameElem = fnCall.get("name")
                val name = if (nameElem != null && nameElem.isJsonPrimitive()) nameElem.getAsString() else ""
                val args = fnCall.getAsJsonObject("args")
                actions.add(actionFromToolCall(name, args))
            }
        }

        return AgentDecision(text, actions)
    }

    private fun jsonStr(elem: com.google.gson.JsonElement?): String {
        return if (elem != null && elem.isJsonPrimitive()) elem.getAsString() else ""
    }

    private fun actionFromToolCall(name: String, args: com.google.gson.JsonObject?): AiAction {
        val a = args ?: com.google.gson.JsonObject()
        return when (name) {
            "navigate" -> AiAction.Navigate(jsonStr(a.get("url")))
            "click" -> AiAction.Click(jsonStr(a.get("ref")), jsonStr(a.get("description")).ifBlank { "element" })
            "type" -> AiAction.Type(jsonStr(a.get("ref")), jsonStr(a.get("text")), jsonStr(a.get("description")).ifBlank { "field" })
            "scroll" -> AiAction.Scroll(jsonStr(a.get("direction")).ifBlank { "down" })
            "go_back" -> AiAction.GoBack("back")
            "go_forward" -> AiAction.GoForward("forward")
            "get_snapshot" -> AiAction.GetSnapshot
            "get_page_text" -> AiAction.GetPageText
            "wait" -> AiAction.Wait(jsonStr(a.get("condition")))
            "handoff" -> AiAction.Handoff(jsonStr(a.get("reason")).ifBlank { "manual" })
            else -> AiAction.GetSnapshot
        }
    }
}

/**
 * Holds the user-configured API key and model. Backed by SharedPreferences.
 */
object ApiKeyStore {
    private const val PREFS = "browser_bro_prefs"
    private const val KEY_KEY = "ai_api_key"
    private const val KEY_MODEL = "ai_model"

    var key: String?
        get() = Prefs.get(PREFS, KEY_KEY, "")
        set(value) = Prefs.set(PREFS, KEY_KEY, value ?: "")

    var model: String
        get() = Prefs.get(PREFS, KEY_MODEL, "")
        set(value) = Prefs.set(PREFS, KEY_MODEL, value)
}

object Prefs {
    fun get(name: String, key: String, def: String): String {
        return SharedPrefsHolder.prefs(name)?.getString(key, def) ?: def
    }

    fun set(name: String, key: String, value: String) {
        SharedPrefsHolder.prefs(name)?.edit()?.putString(key, value)?.apply()
    }
}

object SharedPrefsHolder {
    @Volatile
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: android.content.Context) {
        prefs = context.getSharedPreferences("browser_bro_prefs", android.content.Context.MODE_PRIVATE)
    }

    fun prefs(name: String): android.content.SharedPreferences? = prefs
}
