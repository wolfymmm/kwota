package com.example.smartresidentialcomplex

import com.example.smartresidentialcomplex.data.records.*
import org.junit.Assert.*
import org.junit.Test

/** Серіалізація CSV/JSON: зворотність, спецсимволи та пошкоджені дані. */
class RecordCodecsTest {
    private val record = StationRecord(
        "r1", StationKind.SOLAR, 1_790_000_000_000, 12.5, 31.0, RecordStatus.WARNING,
        "хмарно, \"слабка\" генерація"
    )
    private val records = listOf(record, record.copy(id = "r2", kind = StationKind.HEATING, note = ""))

    @Test fun csv_roundTrip_keepsCommasAndQuotes() {
        assertEquals(DecodeResult(records, 0), CsvRecordCodec.decode(CsvRecordCodec.encode(records)))
    }

    @Test fun json_roundTrip_keepsNestedReadings() {
        val text = JsonRecordCodec.encode(records)
        assertTrue(text.contains("\"readings\""))
        assertEquals(DecodeResult(records, 0), JsonRecordCodec.decode(text))
    }

    @Test fun emptyList_isValidFile() = RecordFileFormat.entries.forEach {
        val codec = RecordCodec.of(it)
        assertEquals(DecodeResult(emptyList(), 0), codec.decode(codec.encode(emptyList())))
    }

    @Test fun csv_skipsBrokenLinesAndKeepsGoodOnes() {
        val text = CsvRecordCodec.encode(listOf(record)) +
            "x,SOLAR,not-a-number,1,1,NORMAL,\n" +   // нечислова дата
            "x,SOLAR,1,1\n" +                         // бракує колонок
            "x,NUCLEAR,1,1,1,NORMAL,\n" +             // невідомий тип
            "x,SOLAR,1,NaN,1,NORMAL,\n" +             // нескінченне значення
            "x,SOLAR,1,1,1,NORMAL,\"обірвано\n"       // незакриті лапки
        assertEquals(DecodeResult(listOf(record), 5), CsvRecordCodec.decode(text))
    }

    @Test fun json_skipsBrokenItems() {
        val good = JsonRecordCodec.encode(listOf(record))
        val text = good.replaceFirst("\"records\": [", "\"records\": [ {\"id\":\"bad\"}, 42,")
        assertEquals(DecodeResult(listOf(record), 2), JsonRecordCodec.decode(text))
    }

    @Test fun csv_withoutHeader_isRejected() {
        assertThrows(RecordFormatException::class.java) { CsvRecordCodec.decode("a,b,c") }
    }

    @Test fun json_invalidDocuments_areRejected() = listOf("", "{", "[]", "{}", "{\"records\": 5}").forEach {
        assertThrows(it, RecordFormatException::class.java) { JsonRecordCodec.decode(it) }
    }
}
