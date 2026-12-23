package com.example.smartresidentialcomplex.data.attachments

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.smartresidentialcomplex.data.media.FileTypeDetector
import com.example.smartresidentialcomplex.data.media.ImageLoader
import com.example.smartresidentialcomplex.data.media.MediaFileType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class AttachmentKind(val label: String) {
    PHOTO("Фото"),
    DOCUMENT("Документ")
}

enum class AttachmentSortOption(val label: String) {
    DATE_DESC("За датою (новіші)"),
    TYPE("За типом (Фото/Док)")
}

data class EnergyNodeAttachment(
    val id: String,
    val nodeId: String,
    val displayName: String,
    val kind: AttachmentKind,
    val mimeType: String,
    val filePath: String,
    val sizeBytes: Long,
    val addedAtMillis: Long
) {
    val fileType: MediaFileType
        get() = when {
            kind == AttachmentKind.PHOTO -> MediaFileType.IMAGE
            mimeType == "application/pdf" -> MediaFileType.PDF
            mimeType == DOCX_MIME -> MediaFileType.DOCX
            else -> MediaFileType.UNSUPPORTED
        }

    fun formattedDate(): String {
        val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        return sdf.format(Date(addedAtMillis))
    }

    fun formattedSizeKb(): String {
        val kb = (sizeBytes / 1024.0).coerceAtLeast(0.1)
        return String.format(Locale.US, "%.1f КБ", kb)
    }
}

internal const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

sealed interface ImportResult {
    data class Success(val attachment: EnergyNodeAttachment) : ImportResult
    data class Failure(val reason: String) : ImportResult
}

object EnergyNodeAttachmentStorage {

    val DOCUMENT_MIME_TYPES = arrayOf("application/pdf", DOCX_MIME)

    private const val MAX_FILE_BYTES = 25L * 1024 * 1024
    private const val MAX_PHOTO_SIDE = 2048

    private const val ROOT_DIR = "node_attachments"
    private const val INDEX_FILE = "attachments_index.json"

    private fun indexFile(context: Context): File = File(context.filesDir, INDEX_FILE)

    private fun nodeDir(context: Context, nodeId: String): File {
        return File(File(context.filesDir, ROOT_DIR), nodeId).apply { mkdirs() }
    }

    fun loadAll(context: Context): List<EnergyNodeAttachment> {
        val file = indexFile(context)
        if (!file.exists()) return emptyList()

        return try {
            val raw = file.readText(Charsets.UTF_8)
            val root = JSONObject(raw)
            val arr = root.optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("filePath", "")
                    if (path.isBlank() || !File(path).exists()) continue
                    val kindName = obj.optString("kind", AttachmentKind.DOCUMENT.name)
                    val kind = runCatching { AttachmentKind.valueOf(kindName) }
                        .getOrDefault(AttachmentKind.DOCUMENT)
                    add(
                        EnergyNodeAttachment(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            nodeId = obj.optString("nodeId", ""),
                            displayName = obj.optString("displayName", "Файл"),
                            kind = kind,
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            filePath = path,
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            addedAtMillis = obj.optLong("addedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAll(context: Context, items: List<EnergyNodeAttachment>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("nodeId", item.nodeId)
                    put("displayName", item.displayName)
                    put("kind", item.kind.name)
                    put("mimeType", item.mimeType)
                    put("filePath", item.filePath)
                    put("sizeBytes", item.sizeBytes)
                    put("addedAtMillis", item.addedAtMillis)
                }
            )
        }
        val root = JSONObject().apply {
            put("items", arr)
        }
        indexFile(context).writeText(root.toString(2), Charsets.UTF_8)
    }

    /**
     * Копіює вибраний файл у внутрішнє сховище. Тип перевіряється за вмістом,
     * а великі фото зменшуються. Викликати лише з фонового потоку.
     */
    fun importAttachment(context: Context, nodeId: String, uri: Uri): ImportResult {
        val name = queryDisplayName(context, uri) ?: "Файл"
        val extension = name.substringAfterLast('.', missingDelimiterValue = "").take(8)
        val target = File(
            nodeDir(context, nodeId),
            UUID.randomUUID().toString() + if (extension.isNotBlank()) ".$extension" else ""
        )
        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return ImportResult.Failure("Файл недоступний")
            input.use { copyLimited(it, target) }

            val header = ByteArray(FileTypeDetector.HEADER_SIZE)
            val headerSize = target.inputStream().use { it.read(header) }.coerceAtLeast(0)
            val type = FileTypeDetector.detect(header.copyOf(headerSize), name)
            if (type == MediaFileType.UNSUPPORTED) {
                target.delete()
                return ImportResult.Failure("Підтримуються лише фото, PDF та DOCX")
            }
            if (type == MediaFileType.IMAGE) optimizePhoto(target)

            val attachment = EnergyNodeAttachment(
                id = UUID.randomUUID().toString(),
                nodeId = nodeId,
                displayName = name,
                kind = if (type == MediaFileType.IMAGE) AttachmentKind.PHOTO else AttachmentKind.DOCUMENT,
                mimeType = when (type) {
                    MediaFileType.PDF -> "application/pdf"
                    MediaFileType.DOCX -> DOCX_MIME
                    else -> context.contentResolver.getType(uri) ?: "image/*"
                },
                filePath = target.absolutePath,
                sizeBytes = target.length(),
                addedAtMillis = System.currentTimeMillis()
            )
            saveAll(context, loadAll(context) + attachment)
            ImportResult.Success(attachment)
        } catch (e: IOException) {
            target.delete()
            ImportResult.Failure("Не вдалося додати файл: ${e.message}")
        } catch (_: SecurityException) {
            target.delete()
            ImportResult.Failure("Немає доступу до файлу")
        }
    }

    private fun copyLimited(input: InputStream, target: File) {
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_FILE_BYTES) throw IOException("розмір перевищує 25 МБ")
                output.write(buffer, 0, read)
            }
        }
    }

    // Фото з довшою стороною понад 2048 px перекодовується у JPEG меншого розміру
    private fun optimizePhoto(file: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (maxOf(bounds.outWidth, bounds.outHeight) <= MAX_PHOTO_SIDE) return
        val decoded = ImageLoader.decode(file.path, MAX_PHOTO_SIDE) ?: return
        val ratio = MAX_PHOTO_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
        val scaled = if (ratio >= 1f) decoded else Bitmap.createScaledBitmap(
            decoded, (decoded.width * ratio).toInt(), (decoded.height * ratio).toInt(), true
        )
        FileOutputStream(file).use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    fun renameAttachment(context: Context, attachmentId: String, newName: String): List<EnergyNodeAttachment> {
        val trimmed = newName.trim()
        val current = loadAll(context)
        if (trimmed.isEmpty()) return current

        val updated = current.map { item ->
            if (item.id == attachmentId) item.copy(displayName = trimmed) else item
        }
        saveAll(context, updated)
        return updated
    }

    fun deleteAttachment(context: Context, attachmentId: String): List<EnergyNodeAttachment> {
        val current = loadAll(context)
        val target = current.find { it.id == attachmentId }
        target?.let { runCatching { File(it.filePath).delete() } }
        val updated = current.filterNot { it.id == attachmentId }
        saveAll(context, updated)
        return updated
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(nameIdx)
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}