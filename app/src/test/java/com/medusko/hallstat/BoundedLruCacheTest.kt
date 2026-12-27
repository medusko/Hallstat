package com.medusko.hallstat

import com.medusko.hallstat.data.BoundedLruCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class BoundedLruCacheTest {

    private fun byteCache(max: Long) = BoundedLruCache<String, ByteArray>(max) { _, v -> v.size.toLong() }

    @Test
    fun evictsLeastRecentlyUsedWhenOverByteBudget() {
        val cache = byteCache(100)
        cache.put("a", ByteArray(40))
        cache.put("b", ByteArray(40))
        cache.get("a") // touch a so b becomes eldest
        cache.put("c", ByteArray(40))
        assertNull(cache.get("b"))
        assertEquals(80L, cache.size())
        assertEquals(2, cache.count())
    }

    @Test
    fun neverExceedsBudgetAcrossManyInserts() {
        val cache = byteCache(1_000)
        repeat(500) { i -> cache.put("radar:$i", ByteArray(37 + (i % 50))) }
        assert(cache.size() <= 1_000)
    }

    @Test
    fun replacingKeyUpdatesSize() {
        val cache = byteCache(100)
        cache.put("a", ByteArray(60))
        cache.put("a", ByteArray(10))
        assertEquals(10L, cache.size())
        assertEquals(1, cache.count())
    }

    @Test
    fun itemLargerThanBudgetIsNotCachedAndDropsOldValue() {
        val cache = byteCache(50)
        val small = ByteArray(10)
        cache.put("a", small)
        cache.put("a", ByteArray(51))
        assertNull(cache.get("a"))
        assertEquals(0L, cache.size())
        cache.put("b", small)
        assertSame(small, cache.get("b"))
    }

    @Test
    fun trimAndEvictAll() {
        val cache = byteCache(100)
        cache.put("a", ByteArray(30))
        cache.put("b", ByteArray(30))
        cache.put("c", ByteArray(30))
        cache.trimToSize(40)
        assertEquals(30L, cache.size())
        assertSame(null, cache.get("a"))
        cache.evictAll()
        assertEquals(0L, cache.size())
        assertEquals(0, cache.count())
    }

    @Test
    fun defaultSizeIsEntryCount() {
        val cache = BoundedLruCache<String, String>(2)
        cache.put("a", "1")
        cache.put("b", "2")
        cache.put("c", "3")
        assertNull(cache.get("a"))
        assertEquals(2, cache.count())
    }

    @Test
    fun trimTargetPolicy() {
        val max = 1_000L
        assertEquals(max, BoundedLruCache.trimTargetFor(0, max))
        assertEquals(500L, BoundedLruCache.trimTargetFor(BoundedLruCache.TRIM_MEMORY_RUNNING_MODERATE, max))
        assertEquals(250L, BoundedLruCache.trimTargetFor(BoundedLruCache.TRIM_MEMORY_RUNNING_LOW, max))
        assertEquals(0L, BoundedLruCache.trimTargetFor(BoundedLruCache.TRIM_MEMORY_RUNNING_CRITICAL, max))
        assertEquals(0L, BoundedLruCache.trimTargetFor(BoundedLruCache.TRIM_MEMORY_UI_HIDDEN, max))
        assertEquals(
            500L,
            BoundedLruCache.trimTargetFor(BoundedLruCache.TRIM_MEMORY_UI_HIDDEN, max, keepHalfWhenHidden = true)
        )
        assertEquals(0L, BoundedLruCache.trimTargetFor(BoundedLruCache.TRIM_MEMORY_BACKGROUND, max, keepHalfWhenHidden = true))
        assertEquals(0L, BoundedLruCache.trimTargetFor(80, max, keepHalfWhenHidden = true))
    }
}
