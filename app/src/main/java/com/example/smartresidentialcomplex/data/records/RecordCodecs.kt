package com.example.smartresidentialcomplex.data.records

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser

enum class RecordFileFormat(val label: String, val fileName: String) {
    CSV("CSV", "station_records.csv"),
    JSON("JSON", "station_records.json")
}

/** Результат читання: коректні записи та кількість пошкоджених, які довелося пропустити. */
data class DecodeResult(val records: List<StationRecord>, val skipped: Int)

/** Файл загалом не відповідає очікуваному формату. */
class RecordFormatException(message: String) : Exception(message)

interface RecordCodec {
    fun encode(records: List<StationRecord>): String

    @Throws(RecordFormatException::class)
    fun decode(text: String): DecodeResult

    companion object {
        fun of(format: RecordFileFormat): RecordCodec = when (format) {
            RecordFileFormat.CSV -> CsvRecordCodec
            RecordFileFormat.JSON -> JsonRecordCodec
        }
    }
}

object CsvRecordCodec : RecordCodec {
    const val HEADER = "id,kind,timestamp,powerKw,temperatureC,status,note"
    private const val COLUMNS = 7

    override fun encode(records: List<StationRecord>): String = buildString {
        appendLine(HEADER)
        records.forEach { r ->
            appendLine(
                listOf(
                    r.id, r.kind.name, r.timestampMillis.toString(), r.powerKw.toString(),
                    r.temperatureCelsius.toString(), r.status.name, r.note
                ).joinToString(",") { escape(it) }
            )
        }
    }

    override fun decode(text: String): DecodeResult {
        val lines = text.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
        if (lines.firstOrNull()?.trim() != HEADER) {
            throw RecordFormatException("CSV не містить очікуваного заголовка")
        }
        val parsed = lines.drop(1).map { parseLine(it) }
        return DecodeResult(parsed.filterNotNull(), parsed.count { it == null })
    }

    private fun parseLine(line: String): StationRecord? {
        val cells = splitLine(line) ?: return null
        if (cells.size != COLUMNS) return null
        return buildRecord(
            id = cells[0], kind = cells[1], timestamp = cells[2].toLongOrNull(),
            power = cells[3].toDoubleOrNull(), temperature = cells[4].toDoubleOrNull(),
            status = cells[5], note = cells[6]
        )
    }

    // Коми та лапки у примітці екрануються за правилами RFC 4180
    private fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' }) "\"${value.replace("\"", "\"\"")}\"" else value

    private fun splitLine(line: String): List<String>? {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && quoted && line.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> { cells += cell.toString(); cell.clear() }
                else -> cell.append(ch)
            }
            i++
        }
        if (quoted) return null // незакриті лапки: рядок обірвано
        cells += cell.toString()
        return cells
    }
}

object JsonRecordCodec : RecordCodec {
    private const val VERSION = 1
    private val gson = GsonBuilder().setPrettyPrinting().create()

    // Вкладена структура: показники зберігаються окремим об'єктом readings
    private data class ReadingsDto(val powerKw: Double, val temperatureC: Double)
    private data class RecordDto(
        val id: String, val kind: String, val timestamp: Long,
        val readings: ReadingsDto, val status: String, val note: String
    )
    private data class FileDto(val version: Int, val records: List<RecordDto>)

    override fun encode(records: List<StationRecord>): String = gson.toJson(
        FileDto(VERSION, records.map {
            RecordDto(
                it.id, it.kind.name, it.timestampMillis,
                ReadingsDto(it.powerKw, it.temperatureCelsius), it.status.name, it.note
            )
        })
    )

    override fun decode(text: String): DecodeResult {
        val items = try {
            JsonParser.parseString(text).asJsonObject.getAsJsonArray("records")
        } catch (e: JsonParseException) {
            throw RecordFormatException("JSON пошкоджено: ${e.message}")
        } catch (_: IllegalStateException) {
            null
        } catch (_: ClassCastException) {
            null
        } ?: throw RecordFormatException("JSON не містить масиву records")
        val parsed = items.map { parseItem(it) }
        return DecodeResult(parsed.filterNotNull(), parsed.count { it == null })
    }

    // Розбір поелементний, щоб один пошкоджений запис не зіпсував усю історію
    private fun parseItem(element: JsonElement): StationRecord? = runCatching {
        val item = element.asJsonObject
        val readings: JsonObject = item.getAsJsonObject("readings")
        buildRecord(
            id = item["id"].asString, kind = item["kind"].asString,
            timestamp = item["timestamp"].asLong, power = readings["powerKw"].asDouble,
            temperature = readings["temperatureC"].asDouble,
            status = item["status"].asString, note = item["note"]?.asString.orEmpty()
        )
    }.getOrNull()
}

private fun buildRecord(
    id: String, kind: String, timestamp: Long?, power: Double?,
    temperature: Double?, status: String, note: String
): StationRecord? {
    if (id.isBlank() || timestamp == null || power == null || temperature == null) return null
    if (!power.isFinite() || !temperature.isFinite() || power < 0) return null
    return StationRecord(
        id = id,
        kind = StationKind.entries.find { it.name == kind } ?: return null,
        timestampMillis = timestamp,
        powerKw = power,
        temperatureCelsius = temperature,
        status = RecordStatus.entries.find { it.name == status } ?: return null,
        note = note
    )
}
