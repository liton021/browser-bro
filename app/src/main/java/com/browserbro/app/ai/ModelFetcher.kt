package com.browserbro.app.ai

import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Asks a provider which models its API key can actually use, so the user picks
 * from a real list instead of typing model ids from memory.
 */
object ModelFetcher {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(
        type: AiProviderType,
        baseUrl: String,
        apiKey: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl.ifBlank { type.defaultBaseUrl }.trimEnd('/')
            if (base.isBlank()) error("Add a base URL first.")
            when (type.apiStyle) {
                AiApiStyle.GEMINI -> fetchGemini(base, apiKey)
                AiApiStyle.OPENAI -> fetchOpenAi(base, apiKey)
            }
        }
    }

    private fun fetchGemini(base: String, apiKey: String): List<String> {
        if (apiKey.isBlank()) error("Add your API key first.")
        val url = "$base/models?pageSize=1000&key=$apiKey"
        val root = get(url, null)
            ?: error("Empty response from Gemini.")
        val models = root.getAsJsonArray("models") ?: error(errorMessage(root, "No models returned."))
        val names = mutableListOf<String>()
        models.forEach { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val name = obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString
                ?.removePrefix("models/")
                ?.takeIf { it.isNotBlank() } ?: return@forEach
            val methods = obj.getAsJsonArray("supportedGenerationMethods")
            val canGenerate = methods == null || methods.any {
                it.isJsonPrimitive && it.asString == "generateContent"
            }
            if (canGenerate && looksLikeTextModel(name)) names.add(name)
        }
        if (names.isEmpty()) error("This key has no usable text models.")
        return names.distinct().sorted()
    }

    private fun fetchOpenAi(base: String, apiKey: String): List<String> {
        val url = "$base/models"
        val root = get(url, apiKey.ifBlank { null })
            ?: error("Empty response from the provider.")
        val data = root.getAsJsonArray("data")
            ?: root.getAsJsonArray("models")
            ?: error(errorMessage(root, "No models returned."))
        val names = mutableListOf<String>()
        data.forEach { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val id = obj.get("id")?.takeIf { it.isJsonPrimitive }?.asString
                ?: obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.removePrefix("models/")
                ?: return@forEach
            if (id.isNotBlank() && looksLikeTextModel(id)) names.add(id)
        }
        if (names.isEmpty()) error("This key has no usable chat models.")
        return names.distinct().sorted().take(300)
    }

    private fun looksLikeTextModel(id: String): Boolean {
        val lower = id.lowercase()
        if (lower.contains("embed")) return false
        if (lower.contains("whisper")) return false
        if (lower.contains("tts")) return false
        if (lower.contains("dall-e") || lower.contains("dalle")) return false
        if (lower.contains("moderation")) return false
        if (lower.contains("audio")) return false
        if (lower.contains("image")) return false
        if (lower.contains("rerank")) return false
        return true
    }

    private fun get(url: String, apiKey: String?): JsonObject? {
        val builder = Request.Builder().url(url).get()
        if (!apiKey.isNullOrBlank()) builder.header("Authorization", "Bearer $apiKey")
        return http.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val root = runCatching {
                com.google.gson.Gson().fromJson(body, JsonObject::class.java)
            }.getOrNull()
            if (!response.isSuccessful) {
                error(errorMessage(root, "HTTP ${response.code}"))
            }
            root
        }
    }

    private fun errorMessage(root: JsonObject?, fallback: String): String {
        val error = root?.get("error")
        if (error != null) {
            if (error.isJsonObject) {
                val msg = error.asJsonObject.get("message")
                if (msg != null && msg.isJsonPrimitive) return msg.asString
            }
            if (error.isJsonPrimitive) return error.asString
        }
        val direct = root?.get("message")
        if (direct != null && direct.isJsonPrimitive) return direct.asString
        return fallback
    }
}
