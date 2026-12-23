package com.example.smartresidentialcomplex.data.report

import com.example.smartresidentialcomplex.data.records.DailyPower
import com.example.smartresidentialcomplex.data.records.RecordAnalytics
import com.example.smartresidentialcomplex.data.records.RecordQuery
import com.example.smartresidentialcomplex.data.records.RecordStatus
import com.example.smartresidentialcomplex.data.records.RecordSummary
import com.example.smartresidentialcomplex.data.records.StationKind
import com.example.smartresidentialcomplex.data.records.StationRecord
import java.util.Locale

/** Дані, які вводить користувач перед формуванням звіту (Завдання 24). */
data class ReportInput(
    val title: String = "Звіт про стан енергооб'єктів ЖК",
    val author: String = "",
    val comment: String = "",
    val includeCharts: Boolean = true,
    val includeTable: Boolean = true,
    val includeAdvice: Boolean = true
) {
    val titleError: String? get() = if (title.isBlank()) "Вкажіть назву звіту" else null
    val authorError: String? get() = if (author.isBlank()) "Вкажіть автора" else null
    val isValid: Boolean get() = titleError == null && authorError == null

    companion object {
        const val MAX_TITLE = 80
        const val MAX_AUTHOR = 60
        const val MAX_COMMENT = 1000
    }
}

/** Готовий вміст звіту, відокремлений від малювання PDF. */
data class ReportContent(
    val input: ReportInput,
    val objectLabel: String,
    val periodLabel: String,
    val createdAtMillis: Long,
    val summary: RecordSummary,
    val daily: List<DailyPower>,
    val averageByKind: List<Pair<StationKind, Double>>,
    val statusCounts: Map<RecordStatus, Int>,
    val records: List<StationRecord>,
    val advice: List<String>
)

object ReportComposer {
    /** @param records записи, які вже відфільтровано за [query]. */
    fun compose(
        input: ReportInput,
        query: RecordQuery,
        records: List<StationRecord>,
        nowMillis: Long
    ): ReportContent {
        val byKind = records.groupBy { it.kind }
            .toSortedMap()
            .map { (kind, items) -> kind to items.map { it.powerKw }.average() }
        return ReportContent(
            input = input,
            objectLabel = query.kind?.label ?: "Усі енергооб'єкти",
            periodLabel = query.period.label,
            createdAtMillis = nowMillis,
            summary = RecordAnalytics.summarize(records),
            daily = RecordAnalytics.dailyPower(records),
            averageByKind = byKind,
            statusCounts = RecordStatus.entries.associateWith { s -> records.count { it.status == s } },
            records = records,
            advice = advice(records, byKind)
        )
    }

    private fun advice(
        records: List<StationRecord>,
        averageByKind: List<Pair<StationKind, Double>>
    ): List<String> = buildList {
        records.groupBy { it.kind }.toSortedMap().forEach { (kind, items) ->
            val faults = items.count { it.status == RecordStatus.FAULT }
            if (faults > 0) add("${kind.label}: зафіксовано аварійних записів: $faults. Перевірте обладнання та журнал подій.")
        }
        averageByKind.forEach { (kind, average) ->
            val load = average / kind.maxPowerKw * 100
            if (load > 75) {
                add("${kind.label}: середнє завантаження ${String.format(Locale.US, "%.0f", load)}%. Варто перенести частину навантаження на нічні години.")
            }
        }
        val hottest = records.maxByOrNull { it.temperatureCelsius }
        if (hottest != null && hottest.temperatureCelsius > 65) {
            add("${hottest.kind.label}: температура досягала ${hottest.temperatureCelsius} °C, що перевищує поріг 65 °C.")
        }
        if (isEmpty()) add("Відхилень за обраний період не виявлено. Продовжуйте планове спостереження.")
    }
}
