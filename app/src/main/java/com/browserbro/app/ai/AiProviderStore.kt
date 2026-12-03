package com.browserbro.app.ai

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

/** How a provider's HTTP API is shaped. */
enum class AiApiStyle { GEMINI, OPENAI }

/**
 * Built-in provider presets. Any OpenAI-compatible endpoint can also be added
 * through [CUSTOM], so the list below is just a convenience.
 */
enum class AiProviderType(
    val label: String,
    val defaultBaseUrl: String,
    val defaultModels: List<String>,
    val apiStyle: AiApiStyle
) {
    GEMINI(
        label = "Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
            "gemini-2.0-flash-lite"
        ),
        apiStyle = AiApiStyle.GEMINI
    ),
    OPENAI(
        label = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModels = listOf(
            "gpt-4o-mini",
            "gpt-4o",
            "gpt-4.1-mini",
            "gpt-4.1",
            "o4-mini"
        ),
        apiStyle = AiApiStyle.OPENAI
    ),
    OPENROUTER(
        label = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModels = listOf(
            "google/gemini-2.0-flash-001",
            "anthropic/claude-3.5-sonnet",
            "openai/gpt-4o-mini",
            "deepseek/deepseek-chat"
        ),
        apiStyle = AiApiStyle.OPENAI
    ),
    GROQ(
        label = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModels = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "mixtral-8x7b-32768"
        ),
        apiStyle = AiApiStyle.OPENAI
    ),
    DEEPSEEK(
        label = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModels = listOf("deepseek-chat", "deepseek-reasoner"),
        apiStyle = AiApiStyle.OPENAI
    ),
    TOGETHER(
        label = "Together",
        defaultBaseUrl = "https://api.together.xyz/v1",
        defaultModels = listOf(
            "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            "Qwen/Qwen2.5-72B-Instruct-Turbo"
        ),
        apiStyle = AiApiStyle.OPENAI
    ),
    CUSTOM(
        label = "Custom",
        defaultBaseUrl = "",
        defaultModels = emptyList(),
        apiStyle = AiApiStyle.OPENAI
    );

    companion object {
        fun fromKey(key: String): AiProviderType =
            entries.firstOrNull { it.name == key } ?: CUSTOM
    }
}

/**
 * One configured AI provider. Users can add as many as they want (two OpenAI
 * keys, Gemini + DeepSeek, a local server, ...), and each keeps its own list of
 * models plus the currently selected one.
 */
data class AiProvider(
    val id: String,
    val typeKey: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val models: List<String>,
    val activeModel: String,
    /** Nullable so old saved providers (without this field) still load. */
    val thinkingKey: String? = null
) {
    val type: AiProviderType get() = AiProviderType.fromKey(typeKey)

    /** Model that requests should use, with a safe fallback. */
    val resolvedModel: String
        get() = activeModel.ifBlank { models.firstOrNull().orEmpty() }

    /** Reasoning depth the user picked for this provider. */
    val thinkingLevel: ThinkingLevel
        get() = ThinkingLevel.fromKey(thinkingKey)
}

/**
 * Persists providers as JSON in SharedPreferences and tracks which provider
 * (and model) the assistant should use.
 */
object AiProviderStore {
    private const val PREFS = "browser_bro_prefs"
    private const val KEY_PROVIDERS = "ai_providers_v2"
    private const val KEY_ACTIVE = "ai_active_provider"

    // Old single-provider keys, migrated on first run.
    private const val LEGACY_KEY = "ai_api_key"
    private const val LEGACY_MODEL = "ai_model"
    private const val LEGACY_MIGRATED = "ai_providers_migrated"

    private val gson = Gson()
    private val listType = object : TypeToken<List<AiProvider>>() {}.type

    fun all(): List<AiProvider> {
        val raw = Prefs.get(PREFS, KEY_PROVIDERS, "")
        if (raw.isBlank()) return migrateLegacy()
        return runCatching {
            gson.fromJson<List<AiProvider>>(raw, listType) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    /** Turns the old single Gemini key/model into a normal provider. */
    private fun migrateLegacy(): List<AiProvider> {
        if (Prefs.get(PREFS, LEGACY_MIGRATED, "") == "1") return emptyList()
        Prefs.set(PREFS, LEGACY_MIGRATED, "1")
        val legacyKey = Prefs.get(PREFS, LEGACY_KEY, "")
        if (legacyKey.isBlank()) return emptyList()
        val legacyModel = Prefs.get(PREFS, LEGACY_MODEL, "")
            .ifBlank { AiProviderType.GEMINI.defaultModels.first() }
        val provider = AiProvider(
            id = newId(),
            typeKey = AiProviderType.GEMINI.name,
            name = "Gemini",
            baseUrl = AiProviderType.GEMINI.defaultBaseUrl,
            apiKey = legacyKey,
            models = listOf(legacyModel),
            activeModel = legacyModel
        )
        saveAll(listOf(provider))
        setActiveProvider(provider.id)
        return listOf(provider)
    }

    fun saveAll(providers: List<AiProvider>) {
        Prefs.set(PREFS, KEY_PROVIDERS, gson.toJson(providers))
    }

    fun upsert(provider: AiProvider) {
        val list = all().toMutableList()
        val index = list.indexOfFirst { it.id == provider.id }
        if (index >= 0) list[index] = provider else list.add(0, provider)
        saveAll(list)
    }

    fun delete(id: String) {
        val list = all().filterNot { it.id == id }
        saveAll(list)
        if (Prefs.get(PREFS, KEY_ACTIVE, "") == id) {
            Prefs.set(PREFS, KEY_ACTIVE, list.firstOrNull()?.id.orEmpty())
        }
    }

    /** Stored active id, falling back to the first provider. */
    fun activeProviderId(): String? {
        val list = all()
        if (list.isEmpty()) return null
        val stored = Prefs.get(PREFS, KEY_ACTIVE, "")
        return if (list.any { it.id == stored }) stored else list.first().id
    }

    fun setActiveProvider(id: String) {
        Prefs.set(PREFS, KEY_ACTIVE, id)
    }

    fun activeProvider(): AiProvider? {
        val id = activeProviderId() ?: return null
        return all().firstOrNull { it.id == id }
    }

    /** Switches the active provider and the model used inside it. */
    fun setActiveModel(providerId: String, model: String) {
        val list = all().map {
            if (it.id == providerId) it.copy(activeModel = model) else it
        }
        saveAll(list)
        setActiveProvider(providerId)
    }

    /** Remembers the reasoning depth for a provider. */
    fun setThinkingLevel(providerId: String, level: ThinkingLevel) {
        val list = all().map {
            if (it.id == providerId) it.copy(thinkingKey = level.name) else it
        }
        saveAll(list)
    }

    fun newId(): String = UUID.randomUUID().toString()
}

/** SharedPreferences helpers (kept here so all AI storage lives in one file). */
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
        prefs = context.getSharedPreferences(
            "browser_bro_prefs",
            android.content.Context.MODE_PRIVATE
        )
    }

    fun prefs(name: String): android.content.SharedPreferences? = prefs
}
