package com.example.wordmind.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager as AndroidClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

data class ClipboardEntry(
    val id: String,
    val text: String,
    val timestampMs: Long,
    val isPinned: Boolean = false
)

/**
 * WordMind offline local clipboard history manager.
 *
 * Respects Android sensitive clip flags (never stores passwords/secrets),
 * persists recent entries in private SharedPreferences, and supports Pin / Delete / Clear.
 */
class ClipboardManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_CLIPBOARD, Context.MODE_PRIVATE)

    @Synchronized
    fun getHistory(): List<ClipboardEntry> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val items = mutableListOf<ClipboardEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("text", "")
                if (text.isNotEmpty()) {
                    items.add(
                        ClipboardEntry(
                            id = obj.optString("id", "$i"),
                            text = text,
                            timestampMs = obj.optLong("ts", 0L),
                            isPinned = obj.optBoolean("pinned", false)
                        )
                    )
                }
            }
            // Pinned first, then newest
            items.sortedWith(compareByDescending<ClipboardEntry> { it.isPinned }.thenByDescending { it.timestampMs })
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun syncFromSystemClipboard() {
        val sys = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? AndroidClipboardManager ?: return
        val clip = try {
            sys.primaryClip
        } catch (_: Exception) {
            null
        } ?: return

        if (isClipSensitive(clip.description)) return
        if (clip.itemCount <= 0) return
        val text = clip.getItemAt(0)?.coerceToText(appContext)?.toString()?.trim()
        if (!text.isNullOrEmpty()) {
            recordClip(text)
        }
    }

    @Synchronized
    fun recordClip(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        val existing = getHistory().toMutableList()
        val existingPinned = existing.firstOrNull { it.text == trimmed }?.isPinned ?: false
        existing.removeAll { it.text == trimmed }

        val entry = ClipboardEntry(
            id = "${System.nanoTime()}",
            text = trimmed.take(1_000),
            timestampMs = System.currentTimeMillis(),
            isPinned = existingPinned
        )
        existing.add(0, entry)

        val pinned = existing.filter { it.isPinned }
        val unpinned = existing.filterNot { it.isPinned }.take(MAX_UNPINNED)
        saveHistory(pinned + unpinned)
    }

    @Synchronized
    fun togglePin(id: String) {
        val updated = getHistory().map { entry ->
            if (entry.id == id) entry.copy(isPinned = !entry.isPinned) else entry
        }
        saveHistory(updated)
    }

    @Synchronized
    fun deleteEntry(id: String) {
        val updated = getHistory().filterNot { it.id == id }
        saveHistory(updated)
    }

    @Synchronized
    fun clearUnpinned() {
        val pinnedOnly = getHistory().filter { it.isPinned }
        saveHistory(pinnedOnly)
    }

    @Synchronized
    fun clearAll() {
        prefs.edit().remove(KEY_ITEMS).apply()
    }

    private fun isClipSensitive(description: ClipDescription?): Boolean {
        if (description == null) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val extras = description.extras
            if (extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true) {
                return true
            }
        }
        return false
    }

    private fun saveHistory(entries: List<ClipboardEntry>) {
        val arr = JSONArray()
        entries.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("text", item.text)
                put("ts", item.timestampMs)
                put("pinned", item.isPinned)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_CLIPBOARD = "wordmind_clipboard"
        private const val KEY_ITEMS = "clipboard_items_v1"
        private const val MAX_UNPINNED = 25
    }
}
