package com.browserbro.app.ai

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

/** An AI answer the user chose to keep. */
data class SavedAnswer(
    val id: String,
    val text: String,
    val createdAt: Long,
    val url: String = "",
    val title: String = ""
)

/** Persists saved AI answers as JSON in the app's SharedPreferences. */
object SavedAnswerStore {
    private const val PREFS = "browser_bro_prefs"
    private const val KEY = "saved_answers_v1"
    private const val LIMIT = 100

    private val gson = Gson()
    private val listType = object : TypeToken<List<SavedAnswer>>() {}.type

    fun all(): List<SavedAnswer> {
        val raw = Prefs.get(PREFS, KEY, "")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            gson.fromJson<List<SavedAnswer>>(raw, listType) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun save(text: String, url: String = "", title: String = ""): SavedAnswer? {
        val clean = text.trim()
        if (clean.isBlank()) return null
        val answer = SavedAnswer(
            id = UUID.randomUUID().toString(),
            text = clean,
            createdAt = System.currentTimeMillis(),
            url = url,
            title = title
        )
        val list = (listOf(answer) + all()).take(LIMIT)
        Prefs.set(PREFS, KEY, gson.toJson(list))
        return answer
    }

    fun delete(id: String) {
        val list = all().filterNot { it.id == id }
        Prefs.set(PREFS, KEY, gson.toJson(list))
    }

    fun clear() {
        Prefs.set(PREFS, KEY, "")
    }
}
