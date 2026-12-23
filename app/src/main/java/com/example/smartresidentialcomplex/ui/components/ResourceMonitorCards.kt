package com.example.smartresidentialcomplex.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smartresidentialcomplex.data.resources.ResourceLevel
import com.example.smartresidentialcomplex.data.resources.ResourceMath
import com.example.smartresidentialcomplex.data.resources.ResourceSnapshot
import com.example.smartresidentialcomplex.data.settings.ThemeMode
import com.example.smartresidentialcomplex.data.settings.ThemePreferences
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.viewmodel.ResourceUiState
import com.example.smartresidentialcomplex.viewmodel.ResourceViewModel
import java.util.Locale

private enum class ResourceChart(val label: String, val value: (ResourceSnapshot) -> Float) {
    CPU("CPU", { it.appCpuPercent }),
    MEMORY("Пам'ять", { it.memory.percent }),
    NETWORK("Мережа", { it.downloadKbps + it.uploadKbps })
}

/** Вкладка «Система»: ресурси пристрою та вибір теми (Завдання 26). */
@Composable
fun SystemTab(viewModel: ResourceViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val interval by viewModel.intervalMs.collectAsStateWithLifecycle()
    val stress by viewModel.isStressRunning.collectAsStateWithLifecycle()
    val themeMode by ThemePreferences.mode.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ResourceMonitorCard(state, interval, stress, viewModel::setInterval, viewModel::runStressTest)
        SectionCard("Тема оформлення", "Вибір зберігається після перезапуску") {
            ChoiceRow(ThemeMode.entries, themeMode, { it.label }, ThemePreferences::setMode)
        }
    }
}

@Composable
fun ResourceMonitorCard(
    state: ResourceUiState,
    intervalMs: Long,
    isStressRunning: Boolean,
    onIntervalChange: (Long) -> Unit,
    onStressTest: () -> Unit
) {
    var chart by remember { mutableStateOf(ResourceChart.CPU) }
    val snapshot = state.current
    SectionCard("Ресурси пристрою", "Оновлення кожні ${intervalMs / 1000} с", Modifier.testTag("resource_card")) {
        if (snapshot == null) {
            AppText("Збір перших показників…")
            return@SectionCard
        }
        val memory = snapshot.memory
        val battery = snapshot.battery
        // FlowRow переносить індикатори на вузьких екранах і розтягує ряд на широких
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ResourceRing("CPU застосунку", snapshot.appCpuPercent, "усі ядра", ResourceMath.level(snapshot.appCpuPercent))
            ResourceRing("Пам'ять", memory.percent, "${memory.usedMb} / ${memory.totalMb} МБ", ResourceMath.level(memory.percent))
            ResourceRing(
                "Батарея", battery.percent,
                "${number(battery.temperatureCelsius)} °C" + if (battery.isCharging) ", заряд" else "",
                ResourceMath.batteryLevel(battery.percent, battery.isCharging)
            )
            ResourceRing(
                "Сховище", snapshot.storage.percent,
                "вільно ${String.format(Locale.US, "%.1f", snapshot.storage.freeGb)} ГБ",
                ResourceMath.level(snapshot.storage.percent)
            )
        }
        AppText("Мережа: ↓ ${number(snapshot.downloadKbps)} кбіт/с, ↑ ${number(snapshot.uploadKbps)} кбіт/с")

        ChoiceRow(ResourceChart.entries, chart, { it.label }, { chart = it })
        val values = state.history.map(chart.value)
        // Відсотки мають фіксовану шкалу, мережа масштабується за піком
        val max = if (chart == ResourceChart.NETWORK) values.maxOrNull()?.coerceAtLeast(1f) ?: 1f else 100f
        Sparkline(values.map { it / max }, AppTheme.colors.brandPurple, Modifier.fillMaxWidth().height(80.dp))
        AppText(
            "Пік за період: ${number(values.maxOrNull() ?: 0f)} " + if (chart == ResourceChart.NETWORK) "кбіт/с" else "%",
            color = AppTheme.colors.textSecondary
        )
        ChoiceRow(listOf(1000L, 2000L, 5000L), intervalMs, { "${it / 1000} с" }, onIntervalChange)
        Button(
            onClick = onStressTest,
            enabled = !isStressRunning,
            modifier = Modifier.fillMaxWidth().testTag("stress_button"),
            colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.brandPurple)
        ) {
            AppText(if (isStressRunning) "Триває навантаження…" else "Тест навантаження CPU", color = Color.White, weight = FontWeight.SemiBold)
        }
    }
}

/** Кільцевий індикатор: довжина дуги й колір змінюються плавно разом зі станом ресурсу. */
@Composable
private fun ResourceRing(title: String, percent: Float, details: String, level: ResourceLevel) {
    val colors = AppTheme.colors
    val sweep by animateFloatAsState(percent / 100f, tween(600), label = "ring_sweep")
    val color by animateColorAsState(
        when (level) {
            ResourceLevel.NORMAL -> PositiveColor
            ResourceLevel.ELEVATED -> WarningColor
            ResourceLevel.CRITICAL -> AlertColor
        }, tween(600), label = "ring_color"
    )
    Column(Modifier.width(132.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
            val track = colors.textMuted.copy(alpha = 0.2f)
            Canvas(Modifier.fillMaxSize()) {
                val width = 9.dp.toPx()
                val arc = Size(size.width - width, size.height - width)
                val origin = Offset(width / 2, width / 2)
                drawArc(track, 0f, 360f, false, origin, arc, style = Stroke(width))
                drawArc(color, -90f, 360f * sweep, false, origin, arc, style = Stroke(width, cap = StrokeCap.Round))
            }
            AppText("${number(sweep * 100)}%", size = 15.sp, weight = FontWeight.Bold)
        }
        AppText(title, weight = FontWeight.SemiBold)
        AppText(level.label, size = 11.sp, color = color)
        AppText(details, size = 11.sp, color = colors.textSecondary)
    }
}

private fun number(value: Float) = String.format(Locale.US, "%.1f", value)
