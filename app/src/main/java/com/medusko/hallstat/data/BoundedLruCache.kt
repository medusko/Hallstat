package com.medusko.hallstat.data

/**
 * Thread-safe least-recently-used cache bounded by a caller-defined size (bytes for tile caches,
 * entry count by default). Hallstat runs 24/7 on wall-mounted tablets, so every long-lived cache
 * must have a hard ceiling instead of growing until the OS kills the process.
 *
 * Pure Kotlin (no android.util.LruCache) so the bounding logic is covered by JVM unit tests.
 */
class BoundedLruCache<K : Any, V : Any>(
    val maxSize: Long,
    private val sizeOf: (K, V) -> Long = { _, _ -> 1L }
) {
    private class Entry<V>(val value: V, val size: Long)

    private val map = LinkedHashMap<K, Entry<V>>(16, 0.75f, true)
    private var currentSize = 0L

    init {
        require(maxSize > 0) { "maxSize must be positive" }
    }

    @Synchronized
    fun get(key: K): V? = map[key]?.value

    /**
     * Inserts [value], evicting least-recently-used entries until the cache fits [maxSize].
     * A single item larger than the whole budget is not cached at all.
     */
    @Synchronized
    fun put(key: K, value: V) {
        val itemSize = sizeOf(key, value).coerceAtLeast(0L)
        map.remove(key)?.let { currentSize -= it.size }
        if (itemSize > maxSize) return
        map[key] = Entry(value, itemSize)
        currentSize += itemSize
        trimToSizeLocked(maxSize)
    }

    @Synchronized
    fun remove(key: K): V? = map.remove(key)?.also { currentSize -= it.size }?.value

    /** Evicts least-recently-used entries until the total size is at most [targetSize]. */
    @Synchronized
    fun trimToSize(targetSize: Long) = trimToSizeLocked(targetSize.coerceAtLeast(0L))

    @Synchronized
    fun evictAll() {
        map.clear()
        currentSize = 0L
    }

    /** Total size of all entries, in the units returned by [sizeOf]. */
    @Synchronized
    fun size(): Long = currentSize

    @Synchronized
    fun count(): Int = map.size

    private fun trimToSizeLocked(targetSize: Long) {
        val it = map.entries.iterator()
        while (currentSize > targetSize && it.hasNext()) {
            val eldest = it.next()
            it.remove()
            currentSize -= eldest.value.size
        }
    }

    companion object {
        // Mirrors android.content.ComponentCallbacks2 levels (stable platform constants).
        const val TRIM_MEMORY_RUNNING_MODERATE = 5
        const val TRIM_MEMORY_RUNNING_LOW = 10
        const val TRIM_MEMORY_RUNNING_CRITICAL = 15
        const val TRIM_MEMORY_UI_HIDDEN = 20
        const val TRIM_MEMORY_BACKGROUND = 40

        /**
         * Target size for a cache after an onTrimMemory callback. [keepHalfWhenHidden] keeps half of
         * the budget when only the UI is hidden (for caches that are expensive to refill, such as
         * downloaded tile bytes); everything else is dropped once the UI is hidden or memory is
         * critical.
         */
        fun trimTargetFor(level: Int, maxSize: Long, keepHalfWhenHidden: Boolean = false): Long = when {
            level >= TRIM_MEMORY_BACKGROUND -> 0L
            level >= TRIM_MEMORY_UI_HIDDEN -> if (keepHalfWhenHidden) maxSize / 2 else 0L
            level >= TRIM_MEMORY_RUNNING_CRITICAL -> 0L
            level >= TRIM_MEMORY_RUNNING_LOW -> maxSize / 4
            level >= TRIM_MEMORY_RUNNING_MODERATE -> maxSize / 2
            else -> maxSize
        }
    }
}
