package com.example.smartresidentialcomplex.data.records

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class RecordsFileState(
    val records: List<StationRecord> = emptyList(),
    val format: RecordFileFormat = RecordFileFormat.CSV,
    val message: String? = null,
    val isError: Boolean = false
)

/**
 * Історія показників у внутрішньому сховищі (Завдання 22).
 *
 * Кожна зміна записується в обидва файли, CSV і JSON, тож вони містять однакові дані,
 * а користувач обирає, з якого з них читати. Якщо обраний файл пошкоджено, дані
 * відновлюються з другого, а зіпсований зберігається поруч як *.bak.
 */
class StationRecordRepository(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _state = MutableStateFlow(RecordsFileState())
    val state: StateFlow<RecordsFileState> = _state.asStateFlow()

    // Послідовний доступ: паралельні додавання не перезаписують одне одного
    private val mutex = Mutex()

    suspend fun load(format: RecordFileFormat) = withContext(ioDispatcher) {
        mutex.withLock { _state.value = readWithFallback(format) }
    }

    suspend fun add(record: StationRecord) = update("Запис збережено у CSV та JSON") { it + record }

    suspend fun delete(id: String) = update("Запис видалено") { list -> list.filterNot { it.id == id } }

    suspend fun addAll(records: List<StationRecord>) =
        update("Додано записів: ${records.size}") { current ->
            val known = current.mapTo(HashSet()) { it.id }
            current + records.filterNot { it.id in known }
        }

    private suspend fun update(
        successMessage: String,
        transform: (List<StationRecord>) -> List<StationRecord>
    ): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _state.value
            val updated = transform(current.records)
            try {
                writeAll(updated)
                _state.value = current.copy(records = updated, message = successMessage, isError = false)
                true
            } catch (e: IOException) {
                _state.value = current.copy(message = "Не вдалося зберегти: ${e.message}", isError = true)
                false
            }
        }
    }

    private fun readWithFallback(format: RecordFileFormat): RecordsFileState {
        val primary = read(format)
        val result = primary.getOrNull()
        if (result != null && result.skipped == 0) {
            return RecordsFileState(result.records, format, "Прочитано з ${format.fileName}: ${result.records.size}")
        }
        val file = fileOf(format)
        val missing = !file.exists()
        if (!missing) runCatching { file.copyTo(File(directory, "${format.fileName}.bak"), overwrite = true) }

        val otherFormat = RecordFileFormat.entries.first { it != format }
        val other = read(otherFormat).getOrNull()
        // Беремо другий файл, лише якщо він повніший за те, що вдалося прочитати
        if (other != null && other.records.size > (result?.records?.size ?: 0)) {
            runCatching { writeAll(other.records) }
            return RecordsFileState(
                other.records, format,
                "${format.fileName} ${if (missing) "відсутній" else "пошкоджено"}: дані відновлено з ${otherFormat.fileName}",
                isError = !missing
            )
        }
        return when {
            result != null -> RecordsFileState(
                result.records, format, "Пропущено пошкоджених записів: ${result.skipped}", isError = true
            )
            missing -> RecordsFileState(format = format, message = "Файл ще не створено. Додайте перший запис.")
            else -> RecordsFileState(
                format = format, isError = true,
                message = "Не вдалося прочитати ${format.fileName}: ${primary.exceptionOrNull()?.message}"
            )
        }
    }

    private fun read(format: RecordFileFormat): Result<DecodeResult> = runCatching {
        RecordCodec.of(format).decode(fileOf(format).readText(Charsets.UTF_8))
    }

    private fun writeAll(records: List<StationRecord>) {
        if (!directory.exists() && !directory.mkdirs()) throw IOException("каталог недоступний")
        RecordFileFormat.entries.forEach { format ->
            // Спершу тимчасовий файл: обірваний запис не зіпсує попередні дані
            val temp = File(directory, "${format.fileName}.tmp")
            temp.writeText(RecordCodec.of(format).encode(records), Charsets.UTF_8)
            temp.copyTo(fileOf(format), overwrite = true)
            temp.delete()
        }
    }

    private fun fileOf(format: RecordFileFormat) = File(directory, format.fileName)
}
