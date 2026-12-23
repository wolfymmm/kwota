package com.example.smartresidentialcomplex.data.records

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Тип енергетичного об'єкта ЖК; [nodeId] збігається з id вузла на карті. */
enum class StationKind(val nodeId: String, val label: String, val maxPowerKw: Double) {
    SUBSTATION("tp_1", "ТП-1", 120.0),
    SOLAR("ses_roof", "СЕС", 35.0),
    BATTERY("bess_1", "BESS", 40.0),
    HEATING("heat_pump", "ІТП", 50.0),
    EV_HUB("ev_hub", "EV", 44.0)
}

enum class RecordStatus(val label: String) {
    NORMAL("Норма"),
    WARNING("Увага"),
    FAULT("Аварія")
}

/** Один запис історії показників енергооб'єкта (Завдання 22). */
data class StationRecord(
    val id: String = UUID.randomUUID().toString(),
    val kind: StationKind,
    val timestampMillis: Long,
    val powerKw: Double,
    val temperatureCelsius: Double,
    val status: RecordStatus,
    val note: String = ""
)

object RecordDates {
    const val INPUT_PATTERN = "dd.MM.yyyy HH:mm"

    // SimpleDateFormat не є потокобезпечним, тому створюється на кожен виклик
    private fun formatter(pattern: String) =
        SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }

    fun format(millis: Long, pattern: String = INPUT_PATTERN): String =
        formatter(pattern).format(Date(millis))

    fun parse(text: String): Long? = try {
        val trimmed = text.trim()
        // SimpleDateFormat ігнорує «хвіст» рядка, тому формат перевіряється повністю
        if (!trimmed.matches(Regex("""\d{2}\.\d{2}\.\d{4} \d{2}:\d{2}"""))) null
        else formatter(INPUT_PATTERN).parse(trimmed)?.time
    } catch (_: ParseException) {
        null
    }
}

/** Поля форми у тому вигляді, як їх увів користувач. */
data class RecordForm(
    val kind: StationKind = StationKind.SUBSTATION,
    val dateTime: String = "",
    val power: String = "",
    val temperature: String = "",
    val status: RecordStatus = RecordStatus.NORMAL,
    val note: String = ""
)

data class RecordFormErrors(
    val dateTime: String? = null,
    val power: String? = null,
    val temperature: String? = null
) {
    val hasErrors: Boolean get() = dateTime != null || power != null || temperature != null
}

object RecordValidator {
    private const val MIN_TEMP = -40.0
    private const val MAX_TEMP = 150.0

    private fun parseNumber(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    fun validate(form: RecordForm, nowMillis: Long): RecordFormErrors {
        val time = RecordDates.parse(form.dateTime)
        val power = parseNumber(form.power)
        val temperature = parseNumber(form.temperature)
        return RecordFormErrors(
            dateTime = when {
                time == null -> "Формат: ДД.ММ.РРРР ГГ:ХХ"
                time > nowMillis -> "Дата не може бути в майбутньому"
                else -> null
            },
            power = when {
                power == null -> "Введіть число"
                power < 0 || power > form.kind.maxPowerKw ->
                    "Від 0 до ${form.kind.maxPowerKw.toInt()} кВт"
                else -> null
            },
            temperature = when {
                temperature == null -> "Введіть число"
                temperature < MIN_TEMP || temperature > MAX_TEMP -> "Від -40 до 150 °C"
                else -> null
            }
        )
    }

    /** Повертає запис або null, якщо форма містить помилки. */
    fun toRecord(form: RecordForm, nowMillis: Long): StationRecord? {
        if (validate(form, nowMillis).hasErrors) return null
        return StationRecord(
            kind = form.kind,
            timestampMillis = RecordDates.parse(form.dateTime) ?: return null,
            powerKw = parseNumber(form.power) ?: return null,
            temperatureCelsius = parseNumber(form.temperature) ?: return null,
            status = form.status,
            note = form.note.trim().replace(Regex("\\s+"), " ")
        )
    }
}
