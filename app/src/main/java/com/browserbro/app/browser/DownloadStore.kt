package com.browserbro.app.browser

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** A download handed over by the WebView's DownloadListener. */
data class DownloadRequest(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val userAgent: String,
    val cookies: String,
)

/** Persisted metadata for a DownloadManager entry. */
data class DownloadRecord(
    val id: Long,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val startedAt: Long,
)

enum class DownloadState { PENDING, RUNNING, PAUSED, COMPLETE, FAILED, MISSING }

/** A download as shown in the UI, with live state from DownloadManager. */
data class DownloadItem(
    val id: Long,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val state: DownloadState,
    val progress: Int,
    val sizeBytes: Long,
    val startedAt: Long,
)

/**
 * Stores the small amount of metadata DownloadManager doesn't keep (original
 * URL, file name, mime type) so the Downloads sheet can list our downloads.
 */
class DownloadStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("browserbro_downloads", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val type = object : TypeToken<List<DownloadRecord>>() {}.type

    fun all(): List<DownloadRecord> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return try {
            gson.fromJson<List<DownloadRecord>>(raw, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(record: DownloadRecord) {
        val list = all().toMutableList()
        list.removeAll { it.id == record.id }
        list.add(0, record)
        // Keep the history bounded; DownloadManager entries stay valid, they
        // just stop appearing in our sheet.
        while (list.size > 100) list.removeAt(list.lastIndex)
        save(list)
    }

    fun remove(id: Long) {
        save(all().filterNot { it.id == id })
    }

    private fun save(list: List<DownloadRecord>) {
        prefs.edit().putString(KEY, gson.toJson(list)).apply()
    }

    companion object {
        private const val KEY = "records"
    }
}
