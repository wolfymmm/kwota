package com.example.smartresidentialcomplex.data.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.smartresidentialcomplex.data.records.RecordDates
import com.example.smartresidentialcomplex.data.records.RecordStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.CoroutineContext

/**
 * Генерація багатосторінкового PDF засобами android.graphics.pdf (Завдання 24).
 * Уся робота виконується у фоновому потоці й може бути скасована між сторінками.
 */
class PdfReportGenerator(
    private val directory: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    data class Result(val file: File, val pageCount: Int)

    suspend fun generate(content: ReportContent): Result = withContext(dispatcher) {
        directory.mkdirs()
        val name = "report_${RecordDates.format(content.createdAtMillis, "yyyyMMdd_HHmmss")}.pdf"
        val file = File(directory, name)
        val document = PdfDocument()
        try {
            val writer = PageWriter(document, content.input.title, coroutineContext)
            drawSummary(writer, content)
            if (content.input.includeCharts) drawCharts(writer, content)
            if (content.input.includeTable) drawTable(writer, content)
            if (content.input.includeAdvice || content.input.comment.isNotBlank()) {
                drawExplanations(writer, content)
            }
            writer.finish()
            file.outputStream().use { document.writeTo(it) }
            Result(file, writer.pageNumber)
        } catch (e: Throwable) {
            file.delete() // не лишаємо недописаний документ
            throw e
        } finally {
            document.close()
        }
    }

    private fun drawSummary(w: PageWriter, c: ReportContent) {
        w.newPage()
        w.text(c.input.title, size = 22f, bold = true, color = ACCENT)
        w.space(8f)
        w.text("Енергоефективний житловий комплекс", size = 12f, color = MUTED)
        w.space(16f)
        listOf(
            "Об'єкт" to c.objectLabel,
            "Період" to c.periodLabel,
            "Автор" to c.input.author,
            "Сформовано" to RecordDates.format(c.createdAtMillis)
        ).forEach { (label, value) -> w.text("$label: $value", size = 12f) }

        w.heading("1. Загальні показники")
        val rows = listOf(
            listOf("Показник", "Значення"),
            listOf("Кількість записів", c.summary.count.toString()),
            listOf("Середня потужність", "${num(c.summary.averageKw)} кВт"),
            listOf("Пікова потужність", "${num(c.summary.peakKw)} кВт"),
            listOf("Максимальна температура", "${num(c.summary.maxTemperature)} °C"),
            listOf("Записів з відхиленнями", c.summary.issues.toString())
        )
        rows.forEachIndexed { i, row -> w.tableRow(row, floatArrayOf(0.6f, 0.4f), header = i == 0) }
        w.space(10f)
        w.text(
            "Показники обчислено за записами, збереженими в локальних файлах застосунку. " +
                "Відхиленнями вважаються записи зі статусом «Увага» або «Аварія».",
            size = 11f, color = MUTED
        )
    }

    private fun drawCharts(w: PageWriter, c: ReportContent) {
        w.newPage()
        w.heading("2. Графіки та діаграми")
        if (c.records.isEmpty()) {
            w.text("За обраний період записів немає.", size = 12f)
            return
        }
        w.text("Середня потужність за днями, кВт", size = 12f, bold = true)
        w.block(190f) { canvas, top, height -> lineChart(canvas, top, height, c) }
        w.space(14f)
        w.text("Середня потужність за об'єктами, кВт", size = 12f, bold = true)
        w.block(190f) { canvas, top, height -> barChart(canvas, top, height, c) }
        w.space(14f)
        w.text("Розподіл записів за статусом", size = 12f, bold = true)
        w.block(60f) { canvas, top, _ -> statusBar(canvas, top, c) }
    }

    private fun drawTable(w: PageWriter, c: ReportContent) {
        w.newPage()
        w.heading("3. Таблиця показників")
        val widths = floatArrayOf(0.26f, 0.14f, 0.18f, 0.18f, 0.24f)
        val header = listOf("Дата і час", "Об'єкт", "кВт", "°C", "Статус")
        w.tableRow(header, widths, header = true)
        c.records.forEach { r ->
            // Заголовок таблиці повторюється на кожній новій сторінці
            if (w.ensureSpace(PageWriter.ROW_HEIGHT)) w.tableRow(header, widths, header = true)
            w.tableRow(
                listOf(
                    RecordDates.format(r.timestampMillis), r.kind.label, num(r.powerKw),
                    num(r.temperatureCelsius), r.status.label
                ),
                widths,
                textColor = statusColor(r.status).takeIf { r.status != RecordStatus.NORMAL }
            )
        }
        if (c.records.isEmpty()) w.text("Записів немає.", size = 12f)
    }

    private fun drawExplanations(w: PageWriter, c: ReportContent) {
        w.newPage()
        w.heading("4. Пояснення та рекомендації")
        if (c.input.includeAdvice) c.advice.forEach { w.text("• $it", size = 12f); w.space(4f) }
        if (c.input.comment.isNotBlank()) {
            w.space(8f)
            w.text("Коментар автора", size = 13f, bold = true)
            w.space(4f)
            w.text(c.input.comment.trim(), size = 12f)
        }
    }

    private fun lineChart(canvas: Canvas, top: Float, height: Float, c: ReportContent) {
        val left = PageWriter.MARGIN + 30f
        val right = PageWriter.WIDTH - PageWriter.MARGIN
        val bottom = top + height - 22f
        val max = c.daily.maxOf { it.averageKw }.coerceAtLeast(1.0) * 1.15
        drawGrid(canvas, left, right, top + 10f, bottom, max)
        val step = (right - left) / c.daily.size
        val path = Path()
        val label = paint(8f, MUTED).apply { textAlign = Paint.Align.CENTER }
        val labelEvery = (c.daily.size + 9) / 10
        val points = c.daily.mapIndexed { i, day ->
            val x = left + step * (i + 0.5f)
            val y = bottom - (day.averageKw / max * (bottom - top - 10f)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            if (i % labelEvery == 0) {
                canvas.drawText(RecordDates.format(day.dayStartMillis, "dd.MM"), x, bottom + 13f, label)
            }
            Triple(x, y, day.hasFault)
        }
        canvas.drawPath(path, paint(0f, ACCENT).apply { style = Paint.Style.STROKE; strokeWidth = 2f })
        points.forEach { (x, y, fault) -> canvas.drawCircle(x, y, 3.2f, paint(0f, if (fault) FAULT else ACCENT)) }
    }

    private fun barChart(canvas: Canvas, top: Float, height: Float, c: ReportContent) {
        val left = PageWriter.MARGIN + 30f
        val right = PageWriter.WIDTH - PageWriter.MARGIN
        val bottom = top + height - 22f
        val max = c.averageByKind.maxOf { it.second }.coerceAtLeast(1.0) * 1.15
        drawGrid(canvas, left, right, top + 10f, bottom, max)
        val step = (right - left) / c.averageByKind.size
        val label = paint(9f, TEXT).apply { textAlign = Paint.Align.CENTER }
        c.averageByKind.forEachIndexed { i, (kind, average) ->
            val center = left + step * (i + 0.5f)
            val y = bottom - (average / max * (bottom - top - 10f)).toFloat()
            canvas.drawRoundRect(center - 22f, y, center + 22f, bottom, 4f, 4f, paint(0f, ACCENT))
            canvas.drawText(num(average), center, y - 4f, label)
            canvas.drawText(kind.label, center, bottom + 13f, label)
        }
    }

    private fun statusBar(canvas: Canvas, top: Float, c: ReportContent) {
        val total = c.records.size.toFloat()
        var x = PageWriter.MARGIN
        var legendX = PageWriter.MARGIN
        c.statusCounts.forEach { (status, count) ->
            val width = PageWriter.CONTENT_WIDTH * count / total
            canvas.drawRect(x, top + 10f, x + width, top + 28f, paint(0f, statusColor(status)))
            x += width
            canvas.drawCircle(legendX + 4f, top + 45f, 4f, paint(0f, statusColor(status)))
            canvas.drawText("${status.label}: $count", legendX + 13f, top + 49f, paint(10f, TEXT))
            legendX += 140f
        }
    }

    private fun drawGrid(canvas: Canvas, left: Float, right: Float, top: Float, bottom: Float, max: Double) {
        val line = paint(0f, GRID).apply { strokeWidth = 0.7f }
        val label = paint(8f, MUTED).apply { textAlign = Paint.Align.RIGHT }
        for (i in 0..4) {
            val y = bottom - (bottom - top) * i / 4
            canvas.drawLine(left, y, right, y, line)
            canvas.drawText(String.format(Locale.US, "%.0f", max * i / 4), left - 5f, y + 3f, label)
        }
    }

    private fun statusColor(status: RecordStatus) = when (status) {
        RecordStatus.NORMAL -> OK
        RecordStatus.WARNING -> WARN
        RecordStatus.FAULT -> FAULT
    }

    private fun num(value: Double) = String.format(Locale.US, "%.1f", value)

    companion object {
        private val ACCENT = Color.rgb(126, 96, 143)
        private val TEXT = Color.rgb(30, 35, 44)
        private val MUTED = Color.rgb(105, 100, 112)
        private val GRID = Color.rgb(220, 215, 225)
        private val OK = Color.rgb(42, 157, 143)
        private val WARN = Color.rgb(176, 112, 20)
        private val FAULT = Color.rgb(184, 60, 80)

        private fun paint(size: Float, color: Int, bold: Boolean = false) =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                if (size > 0) textSize = size
                if (bold) typeface = Typeface.DEFAULT_BOLD
            }
    }

    /** Веде поточну позицію на аркуші A4 та сама починає нову сторінку, коли місце закінчилося. */
    private class PageWriter(
        private val document: PdfDocument,
        private val headerText: String,
        private val context: CoroutineContext
    ) {
        var pageNumber = 0
            private set
        private var page: PdfDocument.Page? = null
        private var y = MARGIN
        private val canvas: Canvas get() = checkNotNull(page).canvas

        fun newPage() {
            context.ensureActive()
            finish()
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH.toInt(), HEIGHT.toInt(), pageNumber).create())
            val small = paint(9f, MUTED)
            canvas.drawText(headerText, MARGIN, 30f, small)
            canvas.drawText("Сторінка $pageNumber", WIDTH - MARGIN, HEIGHT - 24f, small.apply { textAlign = Paint.Align.RIGHT })
            y = MARGIN
        }

        fun finish() {
            page?.let { document.finishPage(it) }
            page = null
        }

        /** Повертає true, якщо довелося почати нову сторінку. */
        fun ensureSpace(height: Float): Boolean {
            if (y + height <= HEIGHT - MARGIN) return false
            newPage()
            return true
        }

        fun space(height: Float) { y += height }

        fun heading(text: String) {
            if (y > MARGIN) space(18f)
            ensureSpace(60f)
            text(text, size = 16f, bold = true, color = ACCENT)
            space(8f)
        }

        fun text(text: String, size: Float, bold: Boolean = false, color: Int = TEXT) {
            val paint = paint(size, color, bold)
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, CONTENT_WIDTH.toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            // Порядкове малювання дозволяє розірвати довгий абзац між сторінками
            for (i in 0 until layout.lineCount) {
                val height = size * 1.4f
                ensureSpace(height)
                val line = text.substring(layout.getLineStart(i), layout.getLineEnd(i)).trimEnd()
                canvas.drawText(line, MARGIN, y + size, paint)
                y += height
            }
        }

        fun block(height: Float, draw: (Canvas, Float, Float) -> Unit) {
            ensureSpace(height)
            draw(canvas, y, height)
            y += height
        }

        fun tableRow(cells: List<String>, widths: FloatArray, header: Boolean = false, textColor: Int? = null) {
            if (header) canvas.drawRect(MARGIN, y, WIDTH - MARGIN, y + ROW_HEIGHT, paint(0f, ACCENT))
            val paint = paint(10f, if (header) Color.WHITE else textColor ?: TEXT, bold = header)
            var x = MARGIN
            cells.forEachIndexed { i, cell ->
                canvas.drawText(cell, x + 6f, y + 14f, paint)
                x += CONTENT_WIDTH * widths[i]
            }
            y += ROW_HEIGHT
            canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, paint(0f, GRID).apply { strokeWidth = 0.7f })
        }

        companion object {
            const val WIDTH = 595f   // A4 у пунктах (1/72 дюйма)
            const val HEIGHT = 842f
            const val MARGIN = 48f
            const val CONTENT_WIDTH = WIDTH - 2 * MARGIN
            const val ROW_HEIGHT = 20f
        }
    }
}
