package com.example.smartresidentialcomplex.data.analytics

import android.content.Context
import com.example.smartresidentialcomplex.data.datasource.HourlyComplexLoadPoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

enum class AnalyticsSourceType(val label: String) {
    LIVE("Поточні"),
    CSV("Файл CSV"),
    JSON("Файл JSON")
}

enum class AnalyticsPeriodFilter(val label: String) {
    ALL("Усі періоди"),
    MORNING_DAY("День (06–17)"),
    EVENING("Вечір (18–22)"),
    NIGHT("Ніч (23–05)")
}

object LoadAnalyticsFileStorage {

    private const val CSV_FILE_NAME = "complex_load_profile.csv"
    private const val JSON_FILE_NAME = "complex_load_profile.json"

    fun resolvePeriodForHourLabel(hourLabel: String): AnalyticsPeriodFilter {
        val hour = hourLabel.substringBefore(":").trim().toIntOrNull() ?: 12
        return when (hour) {
            in 6..17 -> AnalyticsPeriodFilter.MORNING_DAY
            in 18..22 -> AnalyticsPeriodFilter.EVENING
            else -> AnalyticsPeriodFilter.NIGHT
        }
    }

    fun writeCsv(context: Context, points: List<HourlyComplexLoadPoint>): File {
        val file = File(context.filesDir, CSV_FILE_NAME)
        val sb = StringBuilder()
        sb.appendLine("hourLabel,period,consumptionKw,solarKw")
        points.forEach { pt ->
            val period = resolvePeriodForHourLabel(pt.hourLabel).name
            sb.appendLine(
                String.format(
                    Locale.US,
                    "%s,%s,%.2f,%.2f",
                    escapeCsv(pt.hourLabel),
                    period,
                    pt.consumptionKw,
                    pt.solarKw
                )
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun readCsv(context: Context): List<HourlyComplexLoadPoint> {
        val file = File(context.filesDir, CSV_FILE_NAME)
        if (!file.exists()) return emptyList()

        return file.readLines(Charsets.UTF_8)
            .drop(1)
            .mapNotNull { line ->
                if (line.isBlank()) return@mapNotNull null
                val parts = splitCsvLine(line)
                if (parts.size < 4) return@mapNotNull null
                val hourLabel = parts[0].trim()
                val consumption = parts[2].trim().toFloatOrNull() ?: return@mapNotNull null
                val solar = parts[3].trim().toFloatOrNull() ?: 0f
                HourlyComplexLoadPoint(
                    hourLabel = hourLabel,
                    consumptionKw = consumption,
                    solarKw = solar
                )
            }
    }

    fun writeJson(context: Context, points: List<HourlyComplexLoadPoint>): File {
        val file = File(context.filesDir, JSON_FILE_NAME)
        val array = JSONArray()
        points.forEach { pt ->
            val obj = JSONObject().apply {
                put("hourLabel", pt.hourLabel)
                put("period", resolvePeriodForHourLabel(pt.hourLabel).name)
                put("consumptionKw", pt.consumptionKw.toDouble())
                put("solarKw", pt.solarKw.toDouble())
            }
            array.put(obj)
        }
        val root = JSONObject().apply {
            put("format", "smart_complex_load_v1")
            put("count", array.length())
            put("items", array)
        }
        file.writeText(root.toString(2), Charsets.UTF_8)
        return file
    }

    fun readJson(context: Context): List<HourlyComplexLoadPoint> {
        val file = File(context.filesDir, JSON_FILE_NAME)
        if (!file.exists()) return emptyList()

        return try {
            val raw = file.readText(Charsets.UTF_8)
            val root = JSONObject(raw)
            val array = root.optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val hourLabel = obj.optString("hourLabel", "").trim()
                    if (hourLabel.isEmpty()) continue
                    val consumption = obj.optDouble("consumptionKw", Double.NaN).toFloat()
                    if (consumption.isNaN()) continue
                    val solar = obj.optDouble("solarKw", 0.0).toFloat()
                    add(
                        HourlyComplexLoadPoint(
                            hourLabel = hourLabel,
                            consumptionKw = consumption,
                            solarKw = solar
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}