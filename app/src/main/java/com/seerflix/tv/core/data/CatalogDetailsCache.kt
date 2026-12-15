package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.UnifiedMediaItem

/**
 * Thread-safe, bounded details cache. Access-order reads are synchronized because they mutate LRU
 * order. The time source is injectable so TTL behavior is deterministic in unit tests.
 */
internal class CatalogDetailsCache(
    private val maxEntries: Int = 64,
    private val ttlMs: Long = 120_000L,
    private val nowMs: () -> Long = System::currentTimeMillis
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
        require(ttlMs > 0L) { "ttlMs must be positive" }
    }

    private data class Entry(val item: UnifiedMediaItem, val savedAtMs: Long)

    private val entries = object : LinkedHashMap<String, Entry>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    operator fun get(key: String): UnifiedMediaItem? {
        val entry = entries[key] ?: return null
        if (nowMs() - entry.savedAtMs > ttlMs) {
            entries.remove(key)
            return null
        }
        return entry.item
    }

    @Synchronized
    operator fun set(key: String, item: UnifiedMediaItem) {
        entries[key] = Entry(item, nowMs())
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
