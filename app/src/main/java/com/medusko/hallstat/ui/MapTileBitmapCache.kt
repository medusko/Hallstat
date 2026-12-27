package com.medusko.hallstat.ui

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.medusko.hallstat.data.BoundedLruCache
import com.medusko.hallstat.model.PositionedTileBytes

/**
 * Process-wide cache of decoded map tiles keyed by the repository tile key. Each weather refresh
 * produces a new PrecipitationMapData whose base and label tiles (and most radar frames) are the
 * same images as before, so caching the decoded bitmaps avoids re-decoding up to ~90 PNGs every
 * refresh. Bounded by decoded pixel bytes and cleared from onTrimMemory.
 */
internal object MapTileBitmapCache {
    private val maxBytes: Long = (Runtime.getRuntime().maxMemory() / 6)
        .coerceIn(16L * 1024 * 1024, 48L * 1024 * 1024)

    private val cache = BoundedLruCache<String, ImageBitmap>(maxBytes) { _, bmp ->
        try {
            bmp.asAndroidBitmap().allocationByteCount.toLong()
        } catch (_: Throwable) {
            bmp.width.toLong() * bmp.height * 4L
        }
    }

    /** Returns the decoded tile, decoding (and caching) on a miss. Call off the main thread. */
    fun decode(tile: PositionedTileBytes): ImageBitmap? {
        val key = tile.cacheKey
        if (key.isNotEmpty()) cache.get(key)?.let { return it }
        val bmp = try {
            BitmapFactory.decodeByteArray(tile.bytes, 0, tile.bytes.size)?.asImageBitmap()
        } catch (_: Throwable) {
            null
        } ?: return null
        if (key.isNotEmpty()) cache.put(key, bmp)
        return bmp
    }

    fun trimMemory(level: Int) {
        cache.trimToSize(BoundedLruCache.trimTargetFor(level, maxBytes))
    }
}
