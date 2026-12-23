package com.example.smartresidentialcomplex.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smartresidentialcomplex.data.media.MediaFileType
import com.example.smartresidentialcomplex.data.records.*
import com.example.smartresidentialcomplex.data.report.ReportInput
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.viewmodel.ReportUiState
import com.example.smartresidentialcomplex.viewmodel.ReportViewModel
import com.example.smartresidentialcomplex.viewmodel.StationRecordsUiState
import com.example.smartresidentialcomplex.viewmodel.StationRecordsViewModel
import java.io.File
import java.util.Locale

/** Вкладка «Звіти»: історія показників у файлах (Завдання 22) та PDF-звіт за нею (Завдання 24). */
@Composable
fun ReportsTab(
    recordsViewModel: StationRecordsViewModel = viewModel(factory = StationRecordsViewModel.Factory),
    reportViewModel: ReportViewModel = viewModel()
) {
    val records by recordsViewModel.uiState.collectAsStateWithLifecycle()
    val form by recordsViewModel.form.collectAsStateWithLifecycle()
    val errors by recordsViewModel.formErrors.collectAsStateWithLifecycle()
    val report by reportViewModel.uiState.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RecordHistoryCard(
            state = records,
            onFormat = recordsViewModel::selectFormat,
            onQuery = recordsViewModel::updateQuery,
            onDelete = recordsViewModel::delete,
            onDemo = recordsViewModel::addDemoData
        )
        RecordFormCard(form, errors, recordsViewModel::updateForm, recordsViewModel::submitForm)
        PdfReportCard(
            state = report,
            recordCount = records.visible.size,
            filterLabel = "${records.query.kind?.label ?: "усі об'єкти"}, ${records.query.period.label.lowercase()}",
            onInput = reportViewModel::updateInput,
            onGenerate = { reportViewModel.generate(records.query, records.visible) },
            onDelete = reportViewModel::delete,
            onExport = reportViewModel::export
        )
    }
}

@Composable
fun RecordFormCard(
    form: RecordForm,
    errors: RecordFormErrors,
    onChange: ((RecordForm) -> RecordForm) -> Unit,
    onSubmit: () -> Unit
) {
    SectionCard("Новий запис", "Дані зберігаються у файли CSV та JSON", Modifier.testTag("record_form")) {
        ChoiceRow(StationKind.entries, form.kind, { it.label }, { kind -> onChange { it.copy(kind = kind) } })
        FormField(
            form.dateTime, { v -> onChange { it.copy(dateTime = v) } }, "Дата і час", "field_date",
            Modifier.fillMaxWidth(), errors.dateTime
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormField(
                form.power, { v -> onChange { it.copy(power = v) } }, "Потужність, кВт", "field_power",
                Modifier.weight(1f), errors.power
            )
            FormField(
                form.temperature, { v -> onChange { it.copy(temperature = v) } }, "Темп., °C", "field_temperature",
                Modifier.weight(1f), errors.temperature
            )
        }
        ChoiceRow(RecordStatus.entries, form.status, { it.label }, { s -> onChange { it.copy(status = s) } })
        FormField(
            form.note, { v -> onChange { it.copy(note = v.take(120)) } }, "Примітка (необов'язково)", "field_note",
            Modifier.fillMaxWidth()
        )
        PrimaryButton("Зберегти запис", "save_record", onClick = onSubmit)
    }
}

@Composable
fun RecordHistoryCard(
    state: StationRecordsUiState,
    onFormat: (RecordFileFormat) -> Unit,
    onQuery: ((RecordQuery) -> RecordQuery) -> Unit,
    onDelete: (String) -> Unit,
    onDemo: () -> Unit
) {
    val colors = AppTheme.colors
    var shownRows by remember(state.query) { mutableIntStateOf(PAGE_SIZE) }
    SectionCard("Історія показників", "Записів за фільтром: ${state.visible.size} з ${state.totalCount}", Modifier.testTag("record_history")) {
        ChoiceRow(RecordFileFormat.entries, state.format, { "Файл ${it.label}" }, onFormat)
        state.message?.let { StatusMessage(it, state.isError) }
        if (state.totalCount == 0) {
            PrimaryButton("Заповнити демоданими", "demo_button", onClick = onDemo)
            return@SectionCard
        }
        ChoiceRow(RecordPeriod.entries, state.query.period, { it.label }, { p -> onQuery { it.copy(period = p) } })
        ChoiceRow(
            listOf<StationKind?>(null) + StationKind.entries, state.query.kind,
            { it?.label ?: "Усі об'єкти" }, { k -> onQuery { it.copy(kind = k) } }
        )
        ChoiceRow(RecordSort.entries, state.query.sort, { it.label }, { s -> onQuery { it.copy(sort = s) } })

        if (state.visible.isEmpty()) {
            AppText("За обраними умовами записів немає", color = colors.textSecondary)
            return@SectionCard
        }
        val s = state.summary
        AppText(
            "Середня ${num(s.averageKw)} кВт, пік ${num(s.peakKw)} кВт, макс. ${num(s.maxTemperature)} °C, відхилень: ${s.issues}",
            weight = FontWeight.SemiBold
        )
        DailyPowerChart(state.daily)
        TableRow("Дата", "Об'єкт", "кВт", "°C", "Статус", header = true)
        state.visible.take(shownRows).forEach { record ->
            key(record.id) {
                var confirm by remember { mutableStateOf(false) }
                Column(Modifier.animateContentSize().clickable { confirm = !confirm }.testTag("record_row")) {
                    TableRow(
                        RecordDates.format(record.timestampMillis, "dd.MM HH:mm"), record.kind.label,
                        num(record.powerKw), num(record.temperatureCelsius), record.status.label,
                        statusColor = statusColor(record.status)
                    )
                    if (confirm) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            AppText(record.note.ifBlank { "Без примітки" }, Modifier.weight(1f), color = colors.textSecondary)
                            TextButton({ onDelete(record.id) }) { AppText("Видалити", color = AlertColor) }
                        }
                    }
                }
            }
        }
        if (state.visible.size > shownRows) {
            TextButton({ shownRows += PAGE_SIZE * 2 }, Modifier.align(Alignment.CenterHorizontally)) {
                AppText("Показати ще (${state.visible.size - shownRows})", color = colors.brandPurple, weight = FontWeight.SemiBold)
            }
        }
    }
}

private const val PAGE_SIZE = 5

@Composable
private fun TableRow(
    date: String, kind: String, power: String, temperature: String, status: String,
    header: Boolean = false, statusColor: Color = AppTheme.colors.textPrimary
) {
    val weight = if (header) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        AppText(date, Modifier.weight(1.35f), weight = weight, maxLines = 1)
        AppText(kind, Modifier.weight(0.9f), weight = weight, maxLines = 1)
        AppText(power, Modifier.weight(0.75f), weight = weight, maxLines = 1)
        AppText(temperature, Modifier.weight(0.7f), weight = weight, maxLines = 1)
        AppText(status, Modifier.weight(1.45f), weight = weight, color = statusColor, maxLines = 1)
    }
}

/** Стовпчикова діаграма за днями; натискання на стовпчик показує точне значення. */
@Composable
private fun DailyPowerChart(days: List<DailyPower>) {
    val colors = AppTheme.colors
    val max = days.maxOf { it.averageKw }.coerceAtLeast(1.0)
    var selected by remember(days) { mutableIntStateOf(days.lastIndex) }
    // Після зміни фільтра стовпчики виростають від нуля
    val growth = remember { Animatable(0f) }
    LaunchedEffect(days) { growth.snapTo(0f); growth.animateTo(1f, tween(600)) }

    Row(Modifier.fillMaxWidth().height(110.dp).testTag("daily_chart")) {
        days.forEachIndexed { i, day ->
            val color = if (day.hasFault) AlertColor else colors.brandPurple
            Canvas(Modifier.weight(1f).fillMaxHeight().clickable { selected = i }) {
                val barHeight = size.height * (day.averageKw / max).toFloat() * growth.value
                val barWidth = minOf(size.width * 0.7f, 26.dp.toPx())
                drawRoundRect(
                    color.copy(alpha = if (i == selected) 1f else 0.5f),
                    Offset((size.width - barWidth) / 2, size.height - barHeight),
                    Size(barWidth, barHeight), CornerRadius(4.dp.toPx())
                )
            }
        }
    }
    days.getOrNull(selected)?.let {
        AppText(
            "${RecordDates.format(it.dayStartMillis, "dd.MM.yyyy")}: середня ${num(it.averageKw)} кВт" +
                if (it.hasFault) ", була аварія" else "",
            color = if (it.hasFault) AlertColor else colors.textSecondary
        )
    }
}

@Composable
fun PdfReportCard(
    state: ReportUiState,
    recordCount: Int,
    filterLabel: String,
    onInput: ((ReportInput) -> ReportInput) -> Unit,
    onGenerate: () -> Unit,
    onDelete: (File) -> Unit,
    onExport: (File, android.net.Uri) -> Unit
) {
    val colors = AppTheme.colors
    var preview by remember { mutableStateOf<File?>(null) }
    var exporting by remember { mutableStateOf<File?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = exporting
        if (uri != null && file != null) onExport(file, uri)
        exporting = null
    }

    SectionCard("PDF-звіт", "Записів: $recordCount ($filterLabel)", Modifier.testTag("report_card")) {
        val input = state.input
        FormField(
            input.title, { v -> onInput { it.copy(title = v.take(ReportInput.MAX_TITLE)) } }, "Назва звіту", "report_title",
            Modifier.fillMaxWidth(), input.titleError.takeIf { state.showErrors }
        )
        FormField(
            input.author, { v -> onInput { it.copy(author = v.take(ReportInput.MAX_AUTHOR)) } }, "Автор", "report_author",
            Modifier.fillMaxWidth(), input.authorError.takeIf { state.showErrors }
        )
        FormField(
            input.comment, { v -> onInput { it.copy(comment = v.take(ReportInput.MAX_COMMENT)) } }, "Коментар", "report_comment",
            Modifier.fillMaxWidth(), singleLine = false
        )
        SectionToggle("Графіки та діаграми", input.includeCharts) { v -> onInput { it.copy(includeCharts = v) } }
        SectionToggle("Таблиця показників", input.includeTable) { v -> onInput { it.copy(includeTable = v) } }
        SectionToggle("Рекомендації", input.includeAdvice) { v -> onInput { it.copy(includeAdvice = v) } }
        PrimaryButton(
            if (state.isGenerating) "Створення…" else "Створити PDF", "generate_report",
            enabled = !state.isGenerating, onClick = onGenerate
        )
        state.message?.let { StatusMessage(it, state.isError) }
        state.reports.take(5).forEach { file ->
            Column {
                AppText(file.name, weight = FontWeight.SemiBold, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ preview = file }) { AppText("Переглянути", color = colors.brandPurple) }
                    TextButton({ exporting = file; exportLauncher.launch(file.name) }) { AppText("Зберегти копію", color = colors.brandPurple) }
                    TextButton({ onDelete(file) }) { AppText("Видалити", color = AlertColor) }
                }
            }
        }
    }
    preview?.let { FilePreviewDialog(it.path, it.name, MediaFileType.PDF) { preview = null } }
}

@Composable
private fun SectionToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AppText(label, Modifier.weight(1f), size = 13.sp)
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = AppTheme.colors.brandPurple))
    }
}

@Composable
private fun PrimaryButton(text: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick, Modifier.fillMaxWidth().testTag(tag), enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.brandPurple)
    ) { AppText(text, size = 13.sp, color = Color.White, weight = FontWeight.SemiBold) }
}

@Composable
private fun statusColor(status: RecordStatus) = when (status) {
    RecordStatus.NORMAL -> AppTheme.colors.textPrimary
    RecordStatus.WARNING -> WarningColor
    RecordStatus.FAULT -> AlertColor
}

private fun num(value: Double) = String.format(Locale.US, "%.1f", value)
