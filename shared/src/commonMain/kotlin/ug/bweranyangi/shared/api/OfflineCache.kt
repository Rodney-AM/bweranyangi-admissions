package ug.bweranyangi.shared.api

import kotlin.concurrent.Volatile

/**
 * The last admissions data each signed-in staff member loaded, kept in memory only (never written to disk).
 * When the internet drops, the dashboard and overview keep showing this data until the connection returns;
 * changes still need the connection. Cleared when the staff member signs out.
 */
object OfflineCache {
    @Volatile
    private var entries: Map<String, String> = emptyMap()

    @Volatile
    private var used: Boolean = false

    fun get(key: String): String? = entries[key]?.also { used = true }

    fun put(key: String, value: String) {
        entries = entries + (key to value)
    }

    /** True if a reading has come from this copy since the last call (then resets) */
    fun takeUsed(): Boolean = used.also { used = false }

    fun clear() {
        entries = emptyMap()
        used = false
    }
}
