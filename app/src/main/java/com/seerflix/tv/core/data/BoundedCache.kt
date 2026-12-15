package com.seerflix.tv.core.data

/** Access-order reads mutate the map, so reads and writes use the same lock. */
internal class BoundedCache<K : Any, V : Any>(private val limit: Int) {
    private val entries = LinkedHashMap<K, V>(16, 0.75f, true)

    init { require(limit > 0) }

    @Synchronized operator fun get(key: K): V? = entries[key]

    @Synchronized fun containsKey(key: K): Boolean = entries.containsKey(key)

    @Synchronized fun clear() = entries.clear()

    @Synchronized fun remove(key: K): V? = entries.remove(key)

    @Synchronized fun valuesSnapshot(): List<V> = entries.values.toList()

    @Synchronized operator fun set(key: K, value: V) {
        entries[key] = value
        if (entries.size > limit) entries.remove(entries.keys.first())
    }
}
