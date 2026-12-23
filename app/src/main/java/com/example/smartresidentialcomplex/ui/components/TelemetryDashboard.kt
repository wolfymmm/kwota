package com.example.smartresidentialcomplex.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartresidentialcomplex.data.sensors.DeviceVectorSensorManager
import com.example.smartresidentialcomplex.data.sensors.MultiSensorVectorReading
import com.example.smartresidentialcomplex.data.stream.SubstationSensorReading
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import kotlinx.coroutines.delay
import java.util.Locale

/** Показник ТП-1, який можна вивести на анімовану шкалу. */
enum class GaugeMetric(
    val label: String, val unit: String, val min: Double, val max: Double,
    val warning: Double, val critical: Double, val hint: String,
    val read: (SubstationSensorReading) -> Double
) {
    POWER("Потужність", "кВт", 0.0, 120.0, 75.0, 100.0, "Номінал трансформатора 120 кВт", { it.instantLoadKw }),
    TEMPERATURE("Температура", "°C", 20.0, 90.0, 55.0, 65.0, "Автозахист спрацьовує вище 65 °C", { it.transformerTempCelsius }),
    CURRENT("Струм", "А", 0.0, 200.0, 110.0, 145.0, "Автозахист спрацьовує вище 145 А", { it.currentAmperes });

    fun fraction(value: Double): Float = ((value - min) / (max - min)).toFloat().coerceIn(0f, 1f)

    fun level(value: Double): GaugeLevel = when {
        value > critical -> GaugeLevel.CRITICAL
        value > warning -> GaugeLevel.WARNING
        else -> GaugeLevel.NORMAL
    }
}

enum class GaugeLevel(val label: String) { NORMAL("Норма"), WARNING("Підвищене значення"), CRITICAL("Критичне значення") }

enum class Trend(val symbol: String, val label: String) {
    UP("▲", "зростає"), DOWN("▼", "спадає"), STEADY("●", "стабільно");

    companion object {
        /** Зміни до 1% від діапазону шкали вважаються шумом. */
        fun of(previous: Double?, current: Double, range: Double): Trend = when {
            previous == null || kotlin.math.abs(current - previous) < range * 0.01 -> STEADY
            current > previous -> UP
            else -> DOWN
        }
    }
}

/**
 * Анімована шкала телеметрії (Завдання 21).
 *
 * Значення надходять зі StateFlow у ViewModel. updateTransition змінює колір, товщину
 * дуги та масштаб синхронно, а animateFloatAsState плавно веде стрілку від старого
 * значення до нового.
 */
@Composable
fun AnimatedTelemetryGauge(reading: SubstationSensorReading, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var metric by remember { mutableStateOf(GaugeMetric.POWER) }
    var expanded by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<SubstationSensorReading>() }
    LaunchedEffect(reading.timestampMillis) {
        if (history.lastOrNull()?.timestampMillis != reading.timestampMillis) history += reading
        if (history.size > 30) history.removeAt(0)
    }

    val value = metric.read(reading)
    val previous = history.lastOrNull { it.timestampMillis < reading.timestampMillis }?.let(metric.read)
    val trend = Trend.of(previous, value, metric.max - metric.min)

    val fraction by animateFloatAsState(
        metric.fraction(value), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "gauge_fraction"
    )
    val shownValue by animateFloatAsState(value.toFloat(), tween(700), label = "gauge_value")

    val transition = updateTransition(metric.level(value), label = "gauge_level")
    val arcColor by transition.animateColor({ tween(500) }, label = "arc_color") {
        when (it) {
            GaugeLevel.NORMAL -> colors.brandPurple
            GaugeLevel.WARNING -> WarningColor
            GaugeLevel.CRITICAL -> AlertColor
        }
    }
    val arcWidth by transition.animateDp({ spring() }, label = "arc_width") {
        if (it == GaugeLevel.CRITICAL) 20.dp else 14.dp
    }
    val glow by transition.animateFloat({ tween(500) }, label = "arc_glow") {
        if (it == GaugeLevel.NORMAL) 0f else 0.22f
    }

    SectionCard("Анімована шкала ТП-1", "Натисніть на шкалу, щоб побачити подробиці", modifier.testTag("gauge_card")) {
        ChoiceRow(GaugeMetric.entries, metric, { it.label }, { metric = it })
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .testTag("gauge")
                .clickable(remember { MutableInteractionSource() }, indication = null) { expanded = !expanded },
            contentAlignment = Alignment.Center
        ) {
            val track = colors.textMuted.copy(alpha = 0.2f)
            Canvas(Modifier.size(width = 230.dp, height = 150.dp)) {
                val diameter = size.width - 44.dp.toPx()
                val topLeft = Offset((size.width - diameter) / 2, 18.dp.toPx())
                val arc = Size(diameter, diameter)
                fun arc(color: Color, sweep: Float, width: Float) =
                    drawArc(color, 180f, sweep, false, topLeft, arc, style = Stroke(width, cap = StrokeCap.Round))
                arc(track, 180f, 14.dp.toPx())
                arc(arcColor.copy(alpha = glow), 180f * fraction, arcWidth.toPx() * 1.9f)
                arc(arcColor, 180f * fraction, arcWidth.toPx())
            }
            Column(Modifier.padding(top = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppText("${format(shownValue)} ${metric.unit}", size = 24.sp, weight = FontWeight.Bold)
                AnimatedContent(
                    trend,
                    transitionSpec = {
                        val direction = if (targetState == Trend.UP) 1 else -1
                        (slideInVertically { it * direction } + fadeIn()) togetherWith
                            (slideOutVertically { -it * direction } + fadeOut())
                    },
                    label = "trend"
                ) { AppText("${it.symbol} ${it.label}", color = arcColor, weight = FontWeight.SemiBold) }
            }
        }
        AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.testTag("gauge_details"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val values = history.map(metric.read)
                AppText("Стан: ${metric.level(value).label}", color = arcColor, weight = FontWeight.SemiBold)
                AppText(metric.hint, color = colors.textSecondary)
                if (values.size > 1) {
                    AppText(
                        "За ${values.size} вимірів: мін. ${format(values.min().toFloat())}, " +
                            "сер. ${format(values.average().toFloat())}, макс. ${format(values.max().toFloat())} ${metric.unit}"
                    )
                    Sparkline(values.map { metric.fraction(it) }, arcColor, Modifier.fillMaxWidth().height(48.dp))
                }
            }
        }
    }
}

private enum class VectorSource(val label: String, val range: Float) {
    ACCELEROMETER("Акселерометр", 12f), GYROSCOPE("Гіроскоп", 4f), BOTH("Обидва", 1f)
}

private val palettes = listOf(
    "Класична" to listOf(Color(0xFF9E7BB5), Color(0xFF2A9D8F), Color(0xFFD08A2E)),
    "Контрастна" to listOf(Color(0xFFE63946), Color(0xFF3A86FF), Color(0xFF38B000))
)

/**
 * Осцилограма векторів акселерометра та гіроскопа (Завдання 21): показує зміну осей
 * X, Y, Z у часі й доповнює компас, який відображає лише поточне положення.
 */
@Composable
fun SensorWaveCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    var source by remember { mutableStateOf(VectorSource.BOTH) }
    var palette by remember { mutableStateOf(palettes.first()) }
    var scale by remember { mutableFloatStateOf(1f) }
    val animatedScale by animateFloatAsState(scale, spring(stiffness = Spring.StiffnessLow), label = "wave_scale")
    val samples = remember { mutableStateListOf<MultiSensorVectorReading>() }
    val reading by remember { DeviceVectorSensorManager.observeMotionSensors(context) }
        .collectAsStateWithLifecycle(MultiSensorVectorReading())
    val latest by rememberUpdatedState(reading)
    LaunchedEffect(Unit) {
        // Стала частота дискретизації: графік рухається, навіть коли телефон нерухомий
        while (true) {
            samples += latest
            if (samples.size > 90) samples.removeAt(0)
            delay(60)
        }
    }

    SectionCard("Осцилограма сенсорів", "Осі X, Y, Z у реальному часі", modifier.testTag("wave_card")) {
        ChoiceRow(VectorSource.entries, source, { it.label }, { source = it })
        ChoiceRow(palettes, palette, { it.first }, { palette = it })
        if (source != VectorSource.GYROSCOPE) {
            AppText("Акселерометр, м/с²: ${axes(reading.accelX, reading.accelY, reading.accelZ)}")
            Wave(samples.map { floatArrayOf(it.accelX, it.accelY, it.accelZ) }, VectorSource.ACCELEROMETER.range, animatedScale, palette.second)
        }
        if (source != VectorSource.ACCELEROMETER) {
            AppText("Гіроскоп, рад/с: ${axes(reading.gyroX, reading.gyroY, reading.gyroZ)}")
            Wave(samples.map { floatArrayOf(it.gyroX, it.gyroY, it.gyroZ) }, VectorSource.GYROSCOPE.range, animatedScale, palette.second)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("X", "Y", "Z").forEachIndexed { i, axis ->
                AppText("● вісь $axis", color = palette.second[i], weight = FontWeight.SemiBold)
            }
        }
        AppText("Масштаб: ×${format(scale)}", color = colors.textSecondary)
        Slider(
            scale, { scale = it }, valueRange = 0.5f..3f,
            colors = SliderDefaults.colors(thumbColor = colors.brandPurple, activeTrackColor = colors.brandPurple)
        )
    }
}

@Composable
private fun Wave(samples: List<FloatArray>, range: Float, scale: Float, axisColors: List<Color>) {
    val grid = AppTheme.colors.textMuted.copy(alpha = 0.25f)
    Canvas(Modifier.fillMaxWidth().height(84.dp)) {
        val middle = size.height / 2
        drawLine(grid, Offset(0f, middle), Offset(size.width, middle), 1.dp.toPx())
        if (samples.size < 2) return@Canvas
        val step = size.width / 89f
        axisColors.forEachIndexed { axis, color ->
            val path = Path()
            samples.forEachIndexed { i, sample ->
                val y = middle - (sample[axis] / range * scale).coerceIn(-1f, 1f) * (middle - 2.dp.toPx())
                if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
            }
            drawPath(path, color, style = Stroke(2.dp.toPx()))
        }
    }
}

/** Мінілінія історії; значення нормалізовані до діапазону 0..1. */
@Composable
fun Sparkline(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val step = size.width / (values.size - 1)
        val inset = 2.dp.toPx()
        val line = Path()
        values.forEachIndexed { i, v ->
            val y = inset + (size.height - 2 * inset) * (1 - v.coerceIn(0f, 1f))
            if (i == 0) line.moveTo(0f, y) else line.lineTo(i * step, y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, color.copy(alpha = 0.14f))
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun format(value: Float) = String.format(Locale.US, "%.1f", value)
private fun axes(x: Float, y: Float, z: Float) = "X ${format(x)}  Y ${format(y)}  Z ${format(z)}"
