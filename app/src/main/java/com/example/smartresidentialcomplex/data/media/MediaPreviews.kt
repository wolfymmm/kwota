package com.example.smartresidentialcomplex.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** Декодування фото у потрібному розмірі з кешем мініатюр у пам'яті (Завдання 23). */
object ImageLoader {
    // Кеш обмежено 1/16 доступної пам'яті; розмір елементів рахується в кілобайтах
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 16).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    suspend fun thumbnail(path: String, targetPx: Int): Bitmap? {
        val key = "$path@$targetPx"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) { decode(path, targetPx)?.also { cache.put(key, it) } }
    }

    suspend fun full(path: String, targetPx: Int): Bitmap? =
        withContext(Dispatchers.IO) { decode(path, targetPx) }

    /** Найбільший степінь двійки, за якого довша сторона не менша за [targetPx]. */
    fun sampleSize(width: Int, height: Int, targetPx: Int): Int {
        var sample = 1
        while (maxOf(width, height) / (sample * 2) >= targetPx) sample *= 2
        return sample
    }

    fun decode(path: String, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetPx)
        }
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
        val degrees = exifRotation(path)
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun exifRotation(path: String): Float = try {
        when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } catch (_: IOException) {
        0f
    }
}

data class PdfPagePreview(val bitmap: Bitmap, val pageIndex: Int, val pageCount: Int)

object DocumentPreviews {
    /** Рендерить лише одну сторінку, тож великий документ не займає всю пам'ять. */
    suspend fun pdfPage(path: String, pageIndex: Int, widthPx: Int): PdfPagePreview? =
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val index = pageIndex.coerceIn(0, renderer.pageCount - 1)
                        renderer.openPage(index).use { page ->
                            val height = widthPx * page.height / page.width
                            val bitmap = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            PdfPagePreview(bitmap, index, renderer.pageCount)
                        }
                    }
                }
            }.getOrNull()
        }

    /** Текст DOCX: абзаци з word/document.xml без форматування. */
    suspend fun docxText(path: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            ZipFile(path).use { zip ->
                val entry = zip.getEntry("word/document.xml") ?: return@use null
                zip.getInputStream(entry).bufferedReader().use { reader ->
                    val buffer = CharArray(MAX_DOCX_CHARS)
                    var length = 0
                    while (length < buffer.size) {
                        val read = reader.read(buffer, length, buffer.size - length)
                        if (read < 0) break
                        length += read
                    }
                    docxXmlToText(String(buffer, 0, length))
                }
            }
        }.getOrNull()
    }

    fun docxXmlToText(xml: String): String = xml
        .replace(Regex("<w:(tab|br)[ /][^>]*>"), " ")
        .replace("</w:p>", "\n")
        .replace(Regex("<[^>]*>"), "")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    private const val MAX_DOCX_CHARS = 2_000_000
}
