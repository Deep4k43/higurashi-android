package dev.sevenmod.higurashi.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.sevenmod.higurashi.io.GameVfs

/**
 * Decodes 07th-Mod textures with a Mali-G57 MC2 budget in mind:
 *  - reads bounds first, then downsamples anything above MAX_DIM so the GPU
 *    never samples a texture larger than the panel can show,
 *  - keeps opaque scene art in RGB_565 (half the bytes, no visible loss on a
 *    1080p phone), and sprite art with alpha in ARGB_8888,
 *  - caps the LruCache at 256 MB, comfortable on an 8 GB device.
 */
class ImageCache(private val vfs: GameVfs, maxBytes: Int = 256 * 1024 * 1024) {

    companion object {
        /** Longest edge we ever keep in VRAM. 2048 covers 16:9 scenes at 1080p. */
        private const val MAX_DIM = 2048
    }

    private val cache = object : LruCache<String, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            // Upper bound: real RGB_565 images cost half this, so we evict a
            // touch early rather than overshoot the budget. Cheap and safe.
            return value.width * value.height * 4
        }
    }

    fun get(name: String): ImageBitmap? {
        if (name.isBlank()) return null
        val key = vfs.findImage(name) ?: return null
        cache.get(key)?.let { return it }
        val bmp = loadBitmap(key) ?: return null
        val img = bmp.asImageBitmap()
        cache.put(key, img)
        return img
    }

    /** Decode and cache off the UI thread; return value ignored by callers. */
    fun prefetch(name: String) {
        if (name.isBlank()) return
        val key = vfs.findImage(name) ?: return
        if (cache.get(key) != null) return
        val bmp = loadBitmap(key) ?: return
        cache.put(key, bmp.asImageBitmap())
    }

    fun thumbByKey(key: String, sample: Int = 8): ImageBitmap? {
        return try {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            vfs.open(key)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
        } catch (t: Throwable) {
            null
        }
    }

    // ---- internals -------------------------------------------------------

    private fun loadBitmap(key: String): Bitmap? {
        return try {
            // Pass 1: dimensions and mime only, no pixels allocated.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            vfs.open(key)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = sampleFor(bounds.outWidth, bounds.outHeight)
            val mime = bounds.outMimeType ?: ""
            val opaque = mime.contains("jpeg", true) || mime.contains("jpg", true)

            // Pass 2: real decode at the chosen scale and config.
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = if (opaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            vfs.open(key)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (oom: OutOfMemoryError) {
            cache.evictAll()
            null
        } catch (t: Throwable) {
            null
        }
    }

    /** Smallest power-of-two sample that brings the longest edge to <= MAX_DIM. */
    private fun sampleFor(w: Int, h: Int): Int {
        val max = maxOf(w, h)
        if (max <= 0) return 1
        var sample = 1
        while (max / sample > MAX_DIM) sample *= 2
        return sample
    }

    fun clear() = cache.evictAll()
}
