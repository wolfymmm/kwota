package com.example.smartresidentialcomplex.data.media

enum class MediaFileType { IMAGE, PDF, DOCX, UNSUPPORTED }

/** Визначає тип за сигнатурою вмісту, а не за розширенням, яке легко підмінити (Завдання 23). */
object FileTypeDetector {
    const val HEADER_SIZE = 12

    fun detect(header: ByteArray, fileName: String): MediaFileType = when {
        header.startsWith(0xFF, 0xD8, 0xFF) -> MediaFileType.IMAGE                       // JPEG
        header.startsWith(0x89, 0x50, 0x4E, 0x47) -> MediaFileType.IMAGE                 // PNG
        header.startsWith(0x47, 0x49, 0x46, 0x38) -> MediaFileType.IMAGE                 // GIF
        header.startsWith(0x52, 0x49, 0x46, 0x46) && header.asciiAt(8, "WEBP") -> MediaFileType.IMAGE
        header.asciiAt(0, "%PDF") -> MediaFileType.PDF
        // DOCX є ZIP-архівом, тому потрібне й розширення
        header.startsWith(0x50, 0x4B, 0x03, 0x04) &&
            fileName.endsWith(".docx", ignoreCase = true) -> MediaFileType.DOCX
        else -> MediaFileType.UNSUPPORTED
    }

    private fun ByteArray.startsWith(vararg bytes: Int): Boolean =
        size >= bytes.size && bytes.indices.all { this[it] == bytes[it].toByte() }

    private fun ByteArray.asciiAt(offset: Int, text: String): Boolean =
        size >= offset + text.length && text.indices.all { this[offset + it] == text[it].code.toByte() }
}
