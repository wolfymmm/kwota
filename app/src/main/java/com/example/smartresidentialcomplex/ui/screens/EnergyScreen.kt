package com.example.smartresidentialcomplex.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartresidentialcomplex.model.DeviceEntity
import com.example.smartresidentialcomplex.ui.components.ProfileSwitch
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.ui.theme.WixMadeforDisplay
import com.example.smartresidentialcomplex.viewmodel.SmartHomeViewModel
import java.util.Locale

@Composable
fun EnergyScreen(
    viewModel: SmartHomeViewModel,
    onBackClick: () -> Unit = {}
) {
    val colors = AppTheme.colors
    val cardBorder = BorderStroke(1.dp, colors.textMuted.copy(alpha = 0.22f))

    // Реактивний список усіх приладів із Room Database
    val devices by viewModel.devices.collectAsStateWithLifecycle()

    val periods = listOf("День", "Тиждень", "Місяць", "Рік")
    var selectedPeriod by remember { mutableStateOf("День") }
    var editingDevice by remember { mutableStateOf<DeviceEntity?>(null) }

    // Множник періоду для відображення споживання у картках
    val periodMultiplier = when (selectedPeriod) {
        "День" -> 1.0
        "Тиждень" -> 7.0
        "Місяць" -> 30.0
        "Рік" -> 365.0
        else -> 1.0
    }

    // Профілі погодинного навантаження для побудови стовпчикової діаграми
    val intervalsCount = 7
    val barValues = remember(devices, selectedPeriod) {
        val totalLoads = FloatArray(intervalsCount) { 0f }

        // Різні патерни розподілу залежно від обраного періоду
        val periodPattern = when (selectedPeriod) {
            "День" -> listOf(0.25f, 0.40f, 0.55f, 0.75f, 0.95f, 1.0f, 0.60f)
            "Тиждень" -> listOf(0.65f, 0.70f, 0.60f, 0.80f, 0.85f, 1.0f, 0.90f)
            "Місяць" -> listOf(0.55f, 0.72f, 0.68f, 0.90f, 0.84f, 0.96f, 0.78f)
            else -> listOf(0.95f, 0.80f, 0.60f, 0.50f, 0.70f, 0.88f, 1.0f)
        }

        devices.filter { it.isEnabled }.forEachIndexed { devIndex, device ->
            val dailyKwh = device.dailyConsumptionKwh.toFloat()
            for (i in 0 until intervalsCount) {
                // Легке зміщення фази для кожного приладу для реалістичного розподілу
                val shift = (i + devIndex) % intervalsCount
                val weight = periodPattern[shift]
                totalLoads[i] += dailyKwh * weight
            }
        }

        val maxVal = totalLoads.maxOrNull()?.takeIf { it > 0f } ?: 1f
        if (devices.none { it.isEnabled }) {
            List(intervalsCount) { 0.08f }
        } else {
            totalLoads.map { load ->
                ((load / maxVal) * 0.85f).coerceIn(0.12f, 0.95f)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp)
        ) {
            // Кнопка назад
            Surface(
                modifier = Modifier
                    .size(44.dp)
                    .clickable { onBackClick() },
                shape = CircleShape,
                color = colors.cardBackground,
                border = cardBorder
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "‹",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Light,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            lineHeight = 28.sp,
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        ),
                        modifier = Modifier.offset(x = (-1).dp, y = (-2).dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Моє споживання",
                fontFamily = WixMadeforDisplay,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Перемикач періоду ("День", "Тиждень", "Місяць", "Рік")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = colors.cardBackground,
                border = cardBorder
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    periods.forEach { period ->
                        val isSelected = period == selectedPeriod
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedPeriod = period }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = period,
                                fontFamily = WixMadeforDisplay,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) colors.textPrimary else colors.textMuted
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .height(2.dp)
                                    .width(36.dp)
                                    .then(if (isSelected) Modifier.padding(horizontal = 2.dp) else Modifier)
                            ) {
                                if (isSelected) {
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        shape = RoundedCornerShape(1.dp),
                                        color = colors.brandPurple
                                    ) {}
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Графік, що динамічно реагує на прилади з Room
            EnergyBarChartCard(
                barValues = barValues,
                barColor = colors.brandPurple.copy(alpha = 0.65f),
                gridColor = colors.textMuted.copy(alpha = 0.25f),
                border = cardBorder
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Сітка карток приладів з БД
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(devices, key = { it.id }) { device ->
                    EnergyDeviceCard(
                        device = device,
                        periodMultiplier = periodMultiplier,
                        border = cardBorder,
                        onClick = { editingDevice = device }
                    )
                }
            }
        }

        // Діалогове вікно редагування параметрів із прямим збереженням у Room
        editingDevice?.let { targetDevice ->
            EditDeviceMetricsDialog(
                device = targetDevice,
                onDismiss = { editingDevice = null },
                onSave = { updatedDevice ->
                    viewModel.updateDevice(updatedDevice)
                    editingDevice = null
                }
            )
        }
    }
}

@Composable
private fun EnergyBarChartCard(
    barValues: List<Float>,
    barColor: Color,
    gridColor: Color,
    border: BorderStroke
) {
    val colors = AppTheme.colors

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasWidth = size.width
                val canvasHeight = size.height

                val gridLines = 5
                val pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                for (i in 0 until gridLines) {
                    val y = (canvasHeight / (gridLines - 1)) * i
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(canvasWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = pathEffect
                    )
                }

                val barCount = barValues.size
                val barSpacing = 10.dp.toPx()
                val totalSpacing = barSpacing * (barCount - 1)
                val barWidth = (canvasWidth - totalSpacing) / barCount

                barValues.forEachIndexed { index, value ->
                    val barHeight = canvasHeight * value
                    val left = index * (barWidth + barSpacing)
                    val top = canvasHeight - barHeight

                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun EnergyDeviceCard(
    device: DeviceEntity,
    periodMultiplier: Double,
    border: BorderStroke,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val calculatedKwh = device.dailyConsumptionKwh * periodMultiplier

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = colors.actionButtonBg
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = device.resolvedIconRes),
                            contentDescription = device.name,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Text(
                    text = if (device.isEnabled) "${device.hoursPerDay.toInt()} год/д" else "Вимкн.",
                    fontSize = 10.sp,
                    color = if (device.isEnabled) colors.brandPurple else colors.textMuted
                )
            }

            Column {
                Text(
                    text = device.name,
                    fontFamily = WixMadeforDisplay,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textMuted,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${String.format(Locale.US, "%.2f", calculatedKwh)} кВт/год",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun EditDeviceMetricsDialog(
    device: DeviceEntity,
    onDismiss: () -> Unit,
    onSave: (DeviceEntity) -> Unit
) {
    val colors = AppTheme.colors

    var nameInput by remember { mutableStateOf(device.name) }
    var powerInput by remember { mutableStateOf(device.powerWatt.toInt().toString()) }
    var hoursInput by remember { mutableStateOf(device.hoursPerDay.toString()) }
    var isEnabledState by remember { mutableStateOf(device.isEnabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Налаштування приладу",
                fontFamily = WixMadeforDisplay,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Враховувати у розрахунках",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 13.sp,
                        color = colors.textPrimary
                    )
                    ProfileSwitch(
                        checked = isEnabledState,
                        onCheckedChange = { isEnabledState = it },
                        activeColor = colors.brandPurple
                    )
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Назва пристрою", fontFamily = WixMadeforDisplay) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                OutlinedTextField(
                    value = powerInput,
                    onValueChange = { powerInput = it },
                    label = { Text("Потужність (Вт)", fontFamily = WixMadeforDisplay) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                OutlinedTextField(
                    value = hoursInput,
                    onValueChange = { hoursInput = it },
                    label = { Text("Годин роботи на день", fontFamily = WixMadeforDisplay) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pWatt = powerInput.toDoubleOrNull() ?: device.powerWatt
                    val hrs = hoursInput.toDoubleOrNull() ?: device.hoursPerDay
                    onSave(
                        device.copy(
                            name = nameInput.trim().ifBlank { device.name },
                            powerWatt = pWatt.coerceAtLeast(1.0),
                            hoursPerDay = hrs.coerceIn(0.0, 24.0),
                            isEnabled = isEnabledState
                        )
                    )
                }
            ) {
                Text(
                    text = "Зберегти",
                    fontFamily = WixMadeforDisplay,
                    color = colors.brandPurple,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Скасувати",
                    fontFamily = WixMadeforDisplay,
                    color = colors.textMuted
                )
            }
        },
        containerColor = colors.cardBackground,
        shape = RoundedCornerShape(22.dp)
    )
}