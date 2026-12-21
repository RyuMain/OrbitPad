package com.example.orbitpad.ui.editor.annotation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.core.graphics.createBitmap
import com.example.orbitpad.domain.content.PageSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Renders the pages of an imported document to bitmaps (white paper background).
 * PdfRenderer isn't thread-safe, so all access goes through one single-threaded dispatcher.
 */
sealed class PageSource : Closeable {
    abstract val pages: List<PageSize>

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Renders page [index] at [widthPx] wide (height follows the page's aspect ratio). */
    suspend fun render(index: Int, widthPx: Int): Bitmap? = withContext(renderDispatcher) {
        val key = "$index@$widthPx"
        cache.get(key) ?: runCatching { renderUncached(index, widthPx) }.getOrNull()?.also { cache.put(key, it) }
    }

    protected abstract fun renderUncached(index: Int, widthPx: Int): Bitmap

    /**
     * Renders just part of page [index], as if the whole page were [pageWidthPx] wide: the
     * [width] x [height] pixels starting at ([left], [top]). Lets a deep zoom stay sharp
     * without rendering a huge full page. Null where unsupported (photos are already decoded
     * at their own resolution).
     */
    open suspend fun renderRegion(index: Int, pageWidthPx: Int, left: Int, top: Int, width: Int, height: Int): Bitmap? = null

    class Pdf(file: File) : PageSource() {
        private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        private val renderer = PdfRenderer(descriptor)

        override val pages: List<PageSize> = (0 until renderer.pageCount).map { i ->
            renderer.openPage(i).use { PageSize(it.width.toFloat(), it.height.toFloat()) }
        }

        override fun renderUncached(index: Int, widthPx: Int): Bitmap {
            val size = pages[index]
            val heightPx = (widthPx * size.height / size.width).roundToInt().coerceAtLeast(1)
            val bitmap = createBitmap(widthPx, heightPx).apply { eraseColor(Color.WHITE) }
            renderer.openPage(index).use { it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
            return bitmap
        }

        override suspend fun renderRegion(index: Int, pageWidthPx: Int, left: Int, top: Int, width: Int, height: Int): Bitmap? =
            withContext(renderDispatcher) {
                if (width <= 0 || height <= 0) return@withContext null
                runCatching {
                    val scale = pageWidthPx / pages[index].width
                    val bitmap = createBitmap(width, height).apply { eraseColor(Color.WHITE) }
                    val transform = Matrix().apply {
                        setScale(scale, scale)
                        postTranslate(-left.toFloat(), -top.toFloat())
                    }
                    renderer.openPage(index).use { it.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                    bitmap
                }.getOrNull()
            }

        override fun close() {
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
        }
    }

    class Image(private val file: File) : PageSource() {
        override val pages: List<PageSize> = run {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            listOf(PageSize(bounds.outWidth.toFloat().coerceAtLeast(1f), bounds.outHeight.toFloat().coerceAtLeast(1f)))
        }

        override fun renderUncached(index: Int, widthPx: Int): Bitmap {
            val size = pages[0]
            var sample = 1
            while (size.width / (sample * 2) >= widthPx) sample *= 2
            val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: error("Unreadable image")
            val heightPx = (widthPx * size.height / size.width).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(decoded, widthPx, max(1, heightPx), true).also { if (it !== decoded) decoded.recycle() }
        }

        override fun close() = Unit
    }

    companion object {
        private const val CACHE_BYTES = 48 * 1024 * 1024

        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val renderDispatcher = Dispatchers.IO.limitedParallelism(1)

        /** Opens a source on the render thread; null if the file can't be read (e.g. password-protected PDF). */
        suspend fun open(file: File, isPdf: Boolean): PageSource? = withContext(renderDispatcher) {
            runCatching { if (isPdf) Pdf(file) else Image(file) }.getOrNull()?.takeIf { it.pages.isNotEmpty() }
        }
    }
}
