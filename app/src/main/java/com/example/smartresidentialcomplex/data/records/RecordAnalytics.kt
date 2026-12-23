package com.example.smartresidentialcomplex.data.records

import java.util.Calendar

enum class RecordPeriod(val label: String, val days: Int?) {
    DAY("Доба", 1),
    WEEK("7 днів", 7),
    MONTH("30 днів", 30),
    ALL("Увесь час", null)
}

enum class RecordSort(val label: String) {
    DATE_DESC("Дата ↓"),
    DATE_ASC("Дата ↑"),
    POWER_DESC("Потужність ↓"),
    KIND("Тип об'єкта")
}

data class RecordQuery(
    val period: RecordPeriod = RecordPeriod.WEEK,
    val kind: StationKind? = null,
    val sort: RecordSort = RecordSort.DATE_DESC
)

data class RecordSummary(
    val count: Int = 0,
    val averageKw: Double = 0.0,
    val peakKw: Double = 0.0,
    val maxTemperature: Double = 0.0,
    val issues: Int = 0
)

/** Середня потужність за один календарний день. */
data class DailyPower(val dayStartMillis: Long, val averageKw: Double, val hasFault: Boolean)

/** Чисті функції фільтрації та агрегації: не залежать від Android і легко тестуються. */
object RecordAnalytics {
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    fun apply(records: List<StationRecord>, query: RecordQuery, nowMillis: Long): List<StationRecord> {
        val from = query.period.days?.let { nowMillis - it * DAY_MILLIS } ?: Long.MIN_VALUE
        val filtered = records.filter { r ->
            r.timestampMillis in from..nowMillis && (query.kind == null || r.kind == query.kind)
        }
        return when (query.sort) {
            RecordSort.DATE_DESC -> filtered.sortedByDescending { it.timestampMillis }
            RecordSort.DATE_ASC -> filtered.sortedBy { it.timestampMillis }
            RecordSort.POWER_DESC -> filtered.sortedByDescending { it.powerKw }
            RecordSort.KIND -> filtered.sortedWith(
                compareBy<StationRecord> { it.kind.ordinal }.thenByDescending { it.timestampMillis }
            )
        }
    }

    fun summarize(records: List<StationRecord>): RecordSummary {
        if (records.isEmpty()) return RecordSummary()
        return RecordSummary(
            count = records.size,
            averageKw = records.map { it.powerKw }.average(),
            peakKw = records.maxOf { it.powerKw },
            maxTemperature = records.maxOf { it.temperatureCelsius },
            issues = records.count { it.status != RecordStatus.NORMAL }
        )
    }

    fun dailyPower(records: List<StationRecord>): List<DailyPower> = records
        .groupBy { startOfDay(it.timestampMillis) }
        .toSortedMap()
        .map { (day, items) ->
            DailyPower(
                dayStartMillis = day,
                averageKw = items.map { it.powerKw }.average(),
                hasFault = items.any { it.status == RecordStatus.FAULT }
            )
        }

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/** Відтворюваний демонстраційний набір: 14 днів по 2 записи на кожен об'єкт. */
object DemoRecords {
    private const val HOUR_MILLIS = 60L * 60 * 1000

    fun generate(nowMillis: Long): List<StationRecord> {
        val random = kotlin.random.Random(11)
        return (0 until 14).flatMap { day ->
            StationKind.entries.flatMap { kind ->
                listOf(2, 13).map { hoursAgo ->
                    val load = random.nextDouble(0.30, 0.92)
                    val power = Math.round(kind.maxPowerKw * load * 10) / 10.0
                    val status = when {
                        load > 0.90 -> RecordStatus.FAULT
                        load > 0.82 -> RecordStatus.WARNING
                        else -> RecordStatus.NORMAL
                    }
                    StationRecord(
                        id = "demo-$day-${kind.name}-$hoursAgo",
                        kind = kind,
                        timestampMillis = nowMillis - (day * 24 + hoursAgo) * HOUR_MILLIS,
                        powerKw = power,
                        temperatureCelsius = Math.round((18 + load * 45) * 10) / 10.0,
                        status = status,
                        note = "Демодані"
                    )
                }
            }
        }
    }
}
