package com.example.smartresidentialcomplex

import com.example.smartresidentialcomplex.data.records.*
import com.example.smartresidentialcomplex.data.report.ReportComposer
import com.example.smartresidentialcomplex.data.report.ReportInput
import org.junit.Assert.*
import org.junit.Test

/** Валідація форми, фільтрація, сортування, агрегація та вміст звіту. */
class RecordLogicTest {
    private val now = checkNotNull(RecordDates.parse("20.12.2026 12:00"))
    private val day = 24 * 60 * 60 * 1000L

    private fun record(id: String, daysAgo: Int, power: Double, kind: StationKind = StationKind.SUBSTATION,
                       status: RecordStatus = RecordStatus.NORMAL, temperature: Double = 40.0) =
        StationRecord(id, kind, now - daysAgo * day, power, temperature, status)

    private val validForm = RecordForm(StationKind.SOLAR, "20.12.2026 11:30", "12,5", "30", note = "  a \n b ")

    @Test fun validForm_createsRecord() {
        val record = checkNotNull(RecordValidator.toRecord(validForm, now))
        assertEquals(12.5, record.powerKw, 0.0)
        assertEquals("a b", record.note)
    }

    @Test fun power_boundaries() {
        fun error(power: String) = RecordValidator.validate(validForm.copy(power = power), now).power
        assertNull(error("0"))
        assertNull(error("35"))
        listOf("35.1", "-1", "", "abc", "NaN", "Infinity").forEach { assertNotNull(it, error(it)) }
    }

    @Test fun date_rejectsFutureAndImpossibleValues() {
        fun error(date: String) = RecordValidator.validate(validForm.copy(dateTime = date), now).dateTime
        assertNull(error("20.12.2026 12:00"))
        listOf("20.12.2026 12:01", "31.02.2026 10:00", "20.12.2026", "20.12.2026 10:00x").forEach {
            assertNotNull(it, error(it))
        }
    }

    @Test fun invalidForm_doesNotCreateRecord() {
        assertNull(RecordValidator.toRecord(validForm.copy(temperature = "200"), now))
    }

    @Test fun filter_byPeriodAndKind_includesBoundary() {
        val data = listOf(
            record("edge", 7, 10.0), record("old", 8, 10.0),
            record("sun", 1, 10.0, StationKind.SOLAR), record("future", -1, 10.0)
        )
        fun ids(query: RecordQuery) = RecordAnalytics.apply(data, query, now).map { it.id }
        assertEquals(listOf("sun", "edge"), ids(RecordQuery()))
        assertEquals(listOf("sun"), ids(RecordQuery(kind = StationKind.SOLAR)))
        assertEquals(listOf("sun", "edge", "old"), ids(RecordQuery(period = RecordPeriod.ALL)))
    }

    @Test fun sort_allOptions() {
        val data = listOf(record("a", 2, 5.0, StationKind.SOLAR), record("b", 1, 1.0), record("c", 3, 9.0))
        fun ids(sort: RecordSort) = RecordAnalytics.apply(data, RecordQuery(sort = sort), now).joinToString("") { it.id }
        assertEquals("bac", ids(RecordSort.DATE_DESC))
        assertEquals("cab", ids(RecordSort.DATE_ASC))
        assertEquals("cab", ids(RecordSort.POWER_DESC))
        assertEquals("bca", ids(RecordSort.KIND))
    }

    @Test fun summary_andDailyAverage() {
        val data = listOf(
            record("a", 0, 10.0), record("b", 0, 20.0, status = RecordStatus.FAULT), record("c", 1, 30.0)
        )
        assertEquals(RecordSummary(3, 20.0, 30.0, 40.0, 1), RecordAnalytics.summarize(data))
        val daily = RecordAnalytics.dailyPower(data)
        assertEquals(listOf(30.0, 15.0), daily.map { it.averageKw })
        assertEquals(listOf(false, true), daily.map { it.hasFault })
        assertEquals(RecordSummary(), RecordAnalytics.summarize(emptyList()))
    }

    @Test fun demoData_isReproducibleAndWithinLimits() {
        val demo = DemoRecords.generate(now)
        assertEquals(demo, DemoRecords.generate(now))
        assertEquals(140, demo.map { it.id }.toSet().size)
        assertTrue(demo.all { it.powerKw in 0.0..it.kind.maxPowerKw && it.timestampMillis < now })
    }

    @Test fun report_containsAdviceForFaultsOverloadAndHeat() {
        val data = listOf(record("a", 0, 110.0, status = RecordStatus.FAULT, temperature = 70.0))
        val content = ReportComposer.compose(ReportInput(author = "Я"), RecordQuery(), data, now)
        assertEquals(3, content.advice.size)
        assertEquals(1, content.statusCounts[RecordStatus.FAULT])
        assertEquals(listOf(StationKind.SUBSTATION to 110.0), content.averageByKind)
    }

    @Test fun report_withoutRecords_hasNeutralAdvice() {
        val content = ReportComposer.compose(ReportInput(), RecordQuery(), emptyList(), now)
        assertEquals(1, content.advice.size)
        assertEquals(0, content.summary.count)
    }

    @Test fun reportInput_requiresTitleAndAuthor() {
        assertFalse(ReportInput().isValid)
        assertFalse(ReportInput(title = " ", author = "Я").isValid)
        assertTrue(ReportInput(author = "Я").isValid)
    }
}
