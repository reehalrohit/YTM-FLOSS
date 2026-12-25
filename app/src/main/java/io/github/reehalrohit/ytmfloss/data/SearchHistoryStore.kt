package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight on-device search history stored in app-private SharedPreferences.
 */
class SearchHistoryStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _history = MutableStateFlow(deserialize(prefs.getString(KEY_HISTORY, null)))
    val history: StateFlow<List<String>> = _history.asStateFlow()

    fun add(query: String) {
        val updated = addQuery(_history.value, query, MAX_ITEMS)
        if (updated == _history.value) return
        persist(updated)
    }

    fun remove(query: String) {
        val updated = removeQuery(_history.value, query)
        if (updated == _history.value) return
        persist(updated)
    }

    fun clear() {
        if (_history.value.isEmpty()) return
        persist(emptyList())
    }

    private fun persist(list: List<String>) {
        prefs.edit { putString(KEY_HISTORY, serialize(list)) }
        _history.value = list
    }

    companion object {
        private const val PREFS_NAME = "ytm_floss_search_history"
        private const val KEY_HISTORY = "queries"
        private const val DELIMITER = "\u001F" // ASCII Unit Separator — never appears in search queries
        internal const val MAX_ITEMS = 12

        @Volatile
        private var instance: SearchHistoryStore? = null

        fun getInstance(context: Context): SearchHistoryStore =
            instance ?: synchronized(this) {
                instance ?: SearchHistoryStore(context).also { instance = it }
            }

        internal fun addQuery(existing: List<String>, rawQuery: String, maxItems: Int = MAX_ITEMS): List<String> {
            val cleaned = rawQuery.trim().replace(DELIMITER, " ")
            if (cleaned.length < 2) return existing
            val deduped = existing.filterNot { it.equals(cleaned, ignoreCase = true) }
            return (listOf(cleaned) + deduped).take(maxItems)
        }

        internal fun removeQuery(existing: List<String>, target: String): List<String> =
            existing.filterNot { it.equals(target.trim(), ignoreCase = true) }

        internal fun serialize(list: List<String>): String = list.joinToString(DELIMITER)

        internal fun deserialize(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split(DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(MAX_ITEMS)
        }
    }
}
