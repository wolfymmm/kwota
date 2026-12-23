package com.example.smartresidentialcomplex.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smartresidentialcomplex.R
import com.example.smartresidentialcomplex.data.analytics.AnalyticsPeriodFilter
import com.example.smartresidentialcomplex.data.analytics.AnalyticsSourceType
import com.example.smartresidentialcomplex.data.analytics.LoadAnalyticsFileStorage
import com.example.smartresidentialcomplex.data.auth.AuthSessionManager
import com.example.smartresidentialcomplex.data.auth.UserRole
import com.example.smartresidentialcomplex.data.datasource.ApartmentMeterEntity
import com.example.smartresidentialcomplex.data.datasource.ComplexEnergyNode
import com.example.smartresidentialcomplex.data.datasource.ErrorSimulationType
import com.example.smartresidentialcomplex.data.datasource.HourlyComplexLoadPoint
import com.example.smartresidentialcomplex.data.location.ComplexGpsTracker
import com.example.smartresidentialcomplex.data.location.GpsPosition
import com.example.smartresidentialcomplex.data.notifications.ComplexNotificationHelper
import com.example.smartresidentialcomplex.data.remote.NetworkErrorFileLogger
import com.example.smartresidentialcomplex.data.sensors.DeviceVectorSensorManager
import com.example.smartresidentialcomplex.data.sensors.MultiSensorVectorReading
import com.example.smartresidentialcomplex.data.stream.CombinedTelemetryState
import com.example.smartresidentialcomplex.ui.components.AdminDestination
import com.example.smartresidentialcomplex.ui.components.AdminNavbar
import com.example.smartresidentialcomplex.ui.components.AnimatedTelemetryGauge
import com.example.smartresidentialcomplex.ui.components.NodeAttachmentsCard
import com.example.smartresidentialcomplex.ui.components.ReportsTab
import com.example.smartresidentialcomplex.ui.components.SensorWaveCard
import com.example.smartresidentialcomplex.ui.components.SystemTab
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.ui.theme.WixMadeforDisplay
import com.example.smartresidentialcomplex.viewmodel.AdminFilterOption
import com.example.smartresidentialcomplex.viewmodel.AdminSortOption
import com.example.smartresidentialcomplex.viewmodel.ComplexAdminViewModel
import com.example.smartresidentialcomplex.viewmodel.StationFilterOption
import com.example.smartresidentialcomplex.viewmodel.StationSortOption
import java.util.Locale

@Composable
fun ComplexAdminScreen(
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onLogoutClick: () -> Unit,
    viewModel: ComplexAdminViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = AppTheme.colors
    val cardBorder = BorderStroke(1.dp, colors.textMuted.copy(alpha = 0.22f))
    val softAccent = colors.brandPurple.copy(alpha = 0.72f)
    val errorAccent = Color(0xFFB85C6E)

    val decodedRole = remember { AuthSessionManager.getDecodedRole() }
    val userName = remember { AuthSessionManager.getUserDisplayName() }
    val isAdminAuthorized = decodedRole == UserRole.ADMIN

    var currentTab by remember { mutableStateOf(AdminDestination.OVERVIEW) }
    var editingApartment by remember { mutableStateOf<ApartmentMeterEntity?>(null) }
    var selectedMapNodeId by remember { mutableStateOf("tp_1") }
    var showErrorLogDialog by remember { mutableStateOf(false) }
    var logEntries by remember { mutableStateOf<List<String>>(emptyList()) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission =
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    var hasNotificationPermission by remember {
        mutableStateOf(ComplexNotificationHelper.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || ComplexNotificationHelper.hasNotificationPermission(context)
        if (hasNotificationPermission) {
            ComplexNotificationHelper.showAlertNotification(
                context = context,
                title = "Сповіщення ЖК активовано",
                message = "Ви отримуватимете системні сповіщення про перегрів ТП-1 та збої мережі."
            )
        }
    }

    var currentGpsPosition by remember {
        mutableStateOf(ComplexGpsTracker.defaultComplexPosition)
    }

    LaunchedEffect(Unit) {
        ComplexNotificationHelper.createNotificationChannel(context)
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            ComplexGpsTracker.observeDeviceLocation(context).collect { pos ->
                currentGpsPosition = pos
            }
        }
    }

    var wasProtectionActive by remember { mutableStateOf(false) }
    LaunchedEffect(state.liveTelemetry.isAutoProtectionActive) {
        val activeNow = state.liveTelemetry.isAutoProtectionActive
        if (activeNow && !wasProtectionActive) {
            val sensor = state.liveTelemetry.liveSensor
            ComplexNotificationHelper.showAlertNotification(
                context = context,
                title = "АВАРІЙНИЙ АВТОЗАХИСТ ТП-1",
                message = "Температура ${sensor.transformerTempCelsius}°C, струм ${sensor.currentAmperes} А. Активовано резерв BESS."
            )
        }
        wasProtectionActive = activeNow
    }

    var lastRetryMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.liveTelemetry.retryStatusMessage) {
        val msg = state.liveTelemetry.retryStatusMessage
        if (msg != null && msg != lastRetryMessage) {
            ComplexNotificationHelper.showAlertNotification(
                context = context,
                title = "Збій телеметрії підстанції",
                message = msg
            )
        }
        lastRetryMessage = msg
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AdminTopHeader(
                    subtitle = "$userName • ${decodedRole.titleUa}",
                    title = when (currentTab) {
                        AdminDestination.OVERVIEW -> "Панель адміністратора"
                        AdminDestination.ANALYTICS -> "Графіки електроенергії"
                        AdminDestination.MAP -> "Енергооб'єкти ЖК"
                        AdminDestination.REPORTS -> "Записи та звіти"
                        AdminDestination.SYSTEM -> "Стан системи"
                    },
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    onLogoutClick = {
                        AuthSessionManager.clearSession()
                        onLogoutClick()
                    },
                    border = cardBorder
                )
            }

            when (currentTab) {
                AdminDestination.OVERVIEW -> {
                    if (state.errorMessage != null) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = errorAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, errorAccent.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = "Помилка мережевого запиту (активний офлайн-кеш)",
                                        fontFamily = WixMadeforDisplay,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = errorAccent
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = state.errorMessage!!,
                                        fontFamily = WixMadeforDisplay,
                                        fontSize = 12.sp,
                                        color = colors.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Відкрити журнал помилок →",
                                        fontFamily = WixMadeforDisplay,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.brandPurple,
                                        modifier = Modifier.clickable {
                                            logEntries = NetworkErrorFileLogger.readLogs()
                                            showErrorLogDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AdminMetricCard(
                                modifier = Modifier.weight(1f),
                                title = "Споживання ЖК",
                                value = "${String.format(Locale.US, "%.0f", state.totalComplexKwh)} кВт·год",
                                subtitle = "≈ ${String.format(Locale.US, "%.0f", state.estimatedCostUah)} грн",
                                accentColor = colors.brandPurple,
                                border = cardBorder
                            )
                            AdminMetricCard(
                                modifier = Modifier.weight(1f),
                                title = "Генерація СЕС",
                                value = "${String.format(Locale.US, "%.1f", state.solarGenerationKw)} кВт",
                                subtitle = if (state.isFromCache) "Джерело: Кеш" else "Джерело: Онлайн",
                                accentColor = softAccent,
                                border = cardBorder
                            )
                        }
                    }

                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = colors.cardBackground,
                            border = cardBorder
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "Прогноз СЕС (Київ: ${String.format(Locale.US, "%.1f", state.ambientTempCelsius)}°C, хмарність ${state.cloudCoverPercent}%)",
                                    fontFamily = WixMadeforDisplay,
                                    fontSize = 12.sp,
                                    color = colors.textMuted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "За добу: ${String.format(Locale.US, "%.1f", state.dailySolarForecastKwh)} кВт·год • Економія ≈ ${String.format(Locale.US, "%.0f", state.solarSavingsUah)} грн/міс",
                                    fontFamily = WixMadeforDisplay,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }

                    item {
                        LiveStreamTelemetryCard(
                            telemetry = state.liveTelemetry,
                            onSimulateGlitch = { viewModel.simulateStreamGlitch() },
                            onSimulateOverload = { viewModel.simulateThermalOverload() },
                            border = cardBorder
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { viewModel.refreshData(ErrorSimulationType.NONE) },
                                enabled = !state.isLoading,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.brandPurple),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (state.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = "Оновити дані",
                                        fontFamily = WixMadeforDisplay,
                                        fontSize = 12.sp,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        ComplexNotificationHelper.showAlertNotification(
                                            context = context,
                                            title = "Моніторинг ЖК • Статус норми",
                                            message = "Навантаження ТП-1: ${String.format(Locale.US, "%.1f", state.liveTelemetry.liveSensor.instantLoadKw)} кВт, СЕС: ${String.format(Locale.US, "%.1f", state.solarGenerationKw)} кВт."
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = cardBorder
                            ) {
                                Text(
                                    text = if (hasNotificationPermission) "Сповістити" else "Увімк. спов.",
                                    fontFamily = WixMadeforDisplay,
                                    fontSize = 12.sp,
                                    color = colors.brandPurple,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    logEntries = NetworkErrorFileLogger.readLogs()
                                    showErrorLogDialog = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = cardBorder
                            ) {
                                Text(
                                    text = "Журнал",
                                    fontFamily = WixMadeforDisplay,
                                    fontSize = 12.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Перевірка стійкості мережі:",
                                fontFamily = WixMadeforDisplay,
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val errorTests = listOf(
                                    ErrorSimulationType.SERVER_503,
                                    ErrorSimulationType.NOT_FOUND_404,
                                    ErrorSimulationType.UNAUTHORIZED_401
                                )
                                errorTests.forEach { simType ->
                                    Surface(
                                        modifier = Modifier.clickable(enabled = !state.isLoading) {
                                            viewModel.refreshData(simType)
                                        },
                                        shape = CircleShape,
                                        color = colors.brandPurple.copy(alpha = 0.10f),
                                        border = BorderStroke(1.dp, colors.brandPurple.copy(alpha = 0.30f))
                                    ) {
                                        Text(
                                            text = simType.label,
                                            fontFamily = WixMadeforDisplay,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.brandPurple,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        AdminSearchField(
                            query = state.searchQuery,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                            placeholder = "Пошук за № квартири або ПІБ власника...",
                            border = cardBorder
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Фільтрація квартир (${state.apartments.size})",
                                fontFamily = WixMadeforDisplay,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textMuted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AdminFilterOption.entries.forEach { option ->
                                    val isSelected = state.selectedFilter == option
                                    Surface(
                                        modifier = Modifier.clickable { viewModel.setFilter(option) },
                                        shape = CircleShape,
                                        color = if (isSelected) colors.brandPurple else colors.cardBackground,
                                        border = if (isSelected) null else cardBorder
                                    ) {
                                        Text(
                                            text = option.label,
                                            fontFamily = WixMadeforDisplay,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Сортування:",
                                fontFamily = WixMadeforDisplay,
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                            AdminSortOption.entries.forEach { sortOption ->
                                val isSelected = state.selectedSort == sortOption
                                Surface(
                                    modifier = Modifier.clickable { viewModel.setSort(sortOption) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) colors.brandPurple.copy(alpha = 0.16f) else Color.Transparent,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) colors.brandPurple else colors.textMuted.copy(alpha = 0.2f)
                                    )
                                ) {
                                    Text(
                                        text = sortOption.label,
                                        fontFamily = WixMadeforDisplay,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) colors.brandPurple else colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    items(state.apartments, key = { it.apartmentNumber }) { apartment ->
                        ApartmentAdminCard(
                            apartment = apartment,
                            border = cardBorder,
                            canEdit = isAdminAuthorized,
                            onClick = {
                                if (isAdminAuthorized) {
                                    editingApartment = apartment
                                }
                            }
                        )
                    }
                }

                AdminDestination.ANALYTICS -> {
                    item { AnimatedTelemetryGauge(state.liveTelemetry.liveSensor) }

                    item { SensorWaveCard() }

                    item {
                        ComplexHourlyChartCard(
                            points = state.hourlyProfile,
                            gridLoadPercent = state.gridLoadPercent,
                            dailyForecastKwh = state.dailySolarForecastKwh,
                            border = cardBorder
                        )
                    }

                    item {
                        EntranceBreakdownCard(
                            apartments = state.allApartments,
                            border = cardBorder
                        )
                    }

                    item {
                        MultiSensorVectorCompassCard(
                            border = cardBorder
                        )
                    }
                }

                AdminDestination.REPORTS -> item { ReportsTab() }

                AdminDestination.SYSTEM -> item { SystemTab() }

                AdminDestination.MAP -> {
                    item {
                        GpsStatusCard(
                            gpsPosition = currentGpsPosition,
                            hasPermission = hasLocationPermission,
                            nearestNode = state.allEnergyNodes.minByOrNull { node ->
                                ComplexGpsTracker.calculateDistanceMeters(
                                    currentGpsPosition.latitude,
                                    currentGpsPosition.longitude,
                                    node.latitude,
                                    node.longitude
                                )
                            },
                            onRequestPermission = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            onSelectNearest = { nearestId ->
                                selectedMapNodeId = nearestId
                            },
                            border = cardBorder
                        )
                    }

                    item {
                        ComplexEnergyMapBoard(
                            nodes = state.allEnergyNodes,
                            selectedNodeId = selectedMapNodeId,
                            gpsPosition = currentGpsPosition,
                            onSelectNode = { selectedMapNodeId = it },
                            onToggleNode = { viewModel.toggleEnergyNode(it) },
                            border = cardBorder
                        )
                    }

                    val activeMapNode = state.allEnergyNodes.find { it.id == selectedMapNodeId }
                        ?: state.allEnergyNodes.firstOrNull()

                    if (activeMapNode != null) {
                        item {
                            NodeAttachmentsCard(activeMapNode.id, activeMapNode.code)
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Енергетичні об'єкти ЖК (${state.energyNodes.size})",
                                fontFamily = WixMadeforDisplay,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(top = 4.dp)
                            )

                            AdminSearchField(
                                query = state.stationSearchQuery,
                                onQueryChange = { viewModel.setStationSearchQuery(it) },
                                placeholder = "Пошук за кодом, назвою або локацією...",
                                border = cardBorder
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StationFilterOption.entries.forEach { option ->
                                    val isSelected = state.selectedStationFilter == option
                                    Surface(
                                        modifier = Modifier.clickable { viewModel.setStationFilter(option) },
                                        shape = CircleShape,
                                        color = if (isSelected) colors.brandPurple else colors.cardBackground,
                                        border = if (isSelected) null else cardBorder
                                    ) {
                                        Text(
                                            text = option.label,
                                            fontFamily = WixMadeforDisplay,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Сортування:",
                                    fontFamily = WixMadeforDisplay,
                                    fontSize = 12.sp,
                                    color = colors.textMuted
                                )
                                StationSortOption.entries.forEach { sortOption ->
                                    val isSelected = state.selectedStationSort == sortOption
                                    Surface(
                                        modifier = Modifier.clickable { viewModel.setStationSort(sortOption) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) colors.brandPurple.copy(alpha = 0.16f) else Color.Transparent,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) colors.brandPurple else colors.textMuted.copy(alpha = 0.2f)
                                        )
                                    ) {
                                        Text(
                                            text = sortOption.label,
                                            fontFamily = WixMadeforDisplay,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) colors.brandPurple else colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(state.energyNodes, key = { it.id }) { node ->
                        val distanceM = ComplexGpsTracker.calculateDistanceMeters(
                            currentGpsPosition.latitude,
                            currentGpsPosition.longitude,
                            node.latitude,
                            node.longitude
                        )
                        EnergyStationListCard(
                            node = node,
                            distanceMeters = distanceM,
                            isSelected = node.id == selectedMapNodeId,
                            border = cardBorder,
                            onSelect = { selectedMapNodeId = node.id },
                            onToggleActive = { viewModel.toggleEnergyNode(node.id) }
                        )
                    }
                }
            }
        }

        AdminNavbar(
            currentDestination = currentTab,
            onDestinationSelected = { currentTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        )
    }

    if (showErrorLogDialog) {
        AlertDialog(
            onDismissRequest = { showErrorLogDialog = false },
            containerColor = colors.cardBackground,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Журнал мережевих збоїв",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (logEntries.isEmpty()) {
                        Text(
                            text = "Журнал порожній. Збоїв мережі ще не зафіксовано.",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    } else {
                        logEntries.forEach { entry ->
                            Text(
                                text = entry,
                                fontFamily = WixMadeforDisplay,
                                fontSize = 11.sp,
                                color = colors.textPrimary
                            )
                            HorizontalDivider(color = colors.textMuted.copy(alpha = 0.15f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showErrorLogDialog = false }) {
                    Text("Закрити", color = colors.brandPurple, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                if (logEntries.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            NetworkErrorFileLogger.clearLogs()
                            logEntries = emptyList()
                        }
                    ) {
                        Text("Очистити", color = errorAccent)
                    }
                }
            }
        )
    }

    editingApartment?.let { target ->
        var limitInput by remember(target.apartmentNumber) {
            mutableStateOf(target.monthlyLimitKwh.toInt().toString())
        }
        AlertDialog(
            onDismissRequest = { editingApartment = null },
            containerColor = colors.cardBackground,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Ліміт для кв. №${target.apartmentNumber}",
                    fontFamily = WixMadeforDisplay,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { limitInput = it },
                    label = { Text("Місячний ліміт (кВт·год)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = limitInput.toDoubleOrNull()
                        if (parsed != null && parsed > 0) {
                            viewModel.updateLimit(target.apartmentNumber, parsed)
                            if (target.currentMonthKwh > parsed) {
                                ComplexNotificationHelper.showAlertNotification(
                                    context = context,
                                    title = "Перевищено ліміт • Кв. №${target.apartmentNumber}",
                                    message = "Спожито ${String.format(Locale.US, "%.1f", target.currentMonthKwh)} кВт·год при новому ліміті ${parsed.toInt()} кВт·год."
                                )
                            }
                        }
                        editingApartment = null
                    }
                ) {
                    Text("Зберегти", color = colors.brandPurple, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingApartment = null }) {
                    Text("Скасувати", color = colors.textMuted)
                }
            }
        )
    }
}

@Composable
private fun GpsStatusCard(
    gpsPosition: GpsPosition,
    hasPermission: Boolean,
    nearestNode: ComplexEnergyNode?,
    onRequestPermission: () -> Unit,
    onSelectNearest: (String) -> Unit,
    border: BorderStroke
) {
    val colors = AppTheme.colors
    val nearestDistance = nearestNode?.let {
        ComplexGpsTracker.calculateDistanceMeters(
            gpsPosition.latitude,
            gpsPosition.longitude,
            it.latitude,
            it.longitude
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.brandPurple)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasPermission) "GPS-геолокація активна" else "GPS-координати ЖК",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                }

                if (!hasPermission) {
                    Text(
                        text = "Дозволити GPS",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.brandPurple)
                            .clickable { onRequestPermission() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                } else {
                    Text(
                        text = "±${gpsPosition.accuracyMeters.toInt()} м",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }
            }

            Text(
                text = "Позиція: ${ComplexGpsTracker.formatCoordinates(gpsPosition.latitude, gpsPosition.longitude)} (${gpsPosition.sourceLabel})",
                fontFamily = WixMadeforDisplay,
                fontSize = 12.sp,
                color = colors.textPrimary
            )

            if (nearestNode != null && nearestDistance != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Найближчий вузол: ${nearestNode.code} (${nearestDistance} м)",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.brandPurple
                    )
                    Text(
                        text = "Показати →",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.brandPurple,
                        modifier = Modifier.clickable { onSelectNearest(nearestNode.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    border: BorderStroke
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.cardBackground,
        border = border
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = {
                Text(
                    text = placeholder,
                    fontFamily = WixMadeforDisplay,
                    fontSize = 13.sp,
                    color = colors.textMuted
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    Text(
                        text = "Очистити",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.brandPurple,
                        modifier = Modifier
                            .clickable { onQueryChange("") }
                            .padding(end = 12.dp)
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                cursorColor = colors.brandPurple
            )
        )
    }
}

@Composable
private fun LiveStreamTelemetryCard(
    telemetry: CombinedTelemetryState,
    onSimulateGlitch: () -> Unit,
    onSimulateOverload: () -> Unit,
    border: BorderStroke
) {
    val colors = AppTheme.colors
    val alertColor = Color(0xFFB85C6E)
    val statusColor = if (telemetry.isSensorStreamHealthy) colors.brandPurple else alertColor

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.cardBackground,
        border = if (telemetry.isAutoProtectionActive) BorderStroke(1.5.dp, alertColor) else border
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Сенсори ТП-1 (live)",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Перегрів",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = alertColor,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(alertColor.copy(alpha = 0.12f))
                            .clickable { onSimulateOverload() }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )

                    Text(
                        text = "Збій",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.brandPurple,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.brandPurple.copy(alpha = 0.12f))
                            .clickable { onSimulateGlitch() }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (telemetry.retryStatusMessage != null) {
                Text(
                    text = telemetry.retryStatusMessage,
                    fontFamily = WixMadeforDisplay,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = alertColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Напруга (U)", fontFamily = WixMadeforDisplay, fontSize = 11.sp, color = colors.textMuted)
                    Text(
                        text = "${String.format(Locale.US, "%.1f", telemetry.liveSensor.voltageVolts)} В",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
                Column {
                    Text("Струм (I)", fontFamily = WixMadeforDisplay, fontSize = 11.sp, color = colors.textMuted)
                    Text(
                        text = "${String.format(Locale.US, "%.1f", telemetry.liveSensor.currentAmperes)} А",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (telemetry.liveSensor.currentAmperes > 145.0) alertColor else colors.textPrimary
                    )
                }
                Column {
                    Text("Темп. (T)", fontFamily = WixMadeforDisplay, fontSize = 11.sp, color = colors.textMuted)
                    Text(
                        text = "${String.format(Locale.US, "%.1f", telemetry.liveSensor.transformerTempCelsius)}°C",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (telemetry.liveSensor.transformerTempCelsius > 65.0) alertColor else colors.textPrimary
                    )
                }
                Column {
                    Text("Потужність", fontFamily = WixMadeforDisplay, fontSize = 11.sp, color = colors.textMuted)
                    Text(
                        text = "${String.format(Locale.US, "%.1f", telemetry.liveSensor.instantLoadKw)} кВт",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.brandPurple
                    )
                }
            }

            HorizontalDivider(color = colors.textMuted.copy(alpha = 0.15f))

            Text(
                text = "Частота: ${String.format(Locale.US, "%.2f", telemetry.liveSensor.frequencyHz)} Гц • Прогноз: ${String.format(Locale.US, "%.1f", telemetry.forecast.predictedLoadKw)} кВт • Резерв: ${String.format(Locale.US, "%.1f", telemetry.powerReserveKw)} кВт",
                fontFamily = WixMadeforDisplay,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
            Text(
                text = telemetry.forecast.recommendation,
                fontFamily = WixMadeforDisplay,
                fontSize = 11.sp,
                fontWeight = if (telemetry.isAutoProtectionActive) FontWeight.SemiBold else FontWeight.Normal,
                color = statusColor
            )
        }
    }
}

@Composable
private fun AdminTopHeader(
    subtitle: String,
    title: String,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onLogoutClick: () -> Unit,
    border: BorderStroke
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subtitle,
                fontFamily = WixMadeforDisplay,
                fontSize = 12.sp,
                color = colors.textMuted
            )
            Text(
                text = title,
                fontFamily = WixMadeforDisplay,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clickable { onToggleTheme(!isDarkTheme) },
                shape = CircleShape,
                color = colors.cardBackground,
                border = border
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_edit),
                        contentDescription = "Тема",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .height(40.dp)
                    .clickable { onLogoutClick() },
                shape = CircleShape,
                color = colors.cardBackground,
                border = border
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Вийти",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun ComplexHourlyChartCard(
    points: List<HourlyComplexLoadPoint>,
    gridLoadPercent: Int,
    dailyForecastKwh: Double,
    border: BorderStroke
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val loadColor = colors.brandPurple
    val solarColor = colors.brandPurple.copy(alpha = 0.42f)

    var sourceType by remember { mutableStateOf(AnalyticsSourceType.LIVE) }
    var selectedPeriod by remember { mutableStateOf(AnalyticsPeriodFilter.ALL) }
    var selectedWindowCount by remember { mutableIntStateOf(-1) }
    var chartMode by remember { mutableIntStateOf(0) } // 0 = Лінія + Стовпці, 1 = Стовпці, 2 = Лінія
    var zoomFactor by remember { mutableFloatStateOf(1.0f) }
    var statusNote by remember(sourceType, selectedPeriod) {
        mutableStateOf("Джерело: ${sourceType.label}")
    }

    LaunchedEffect(points) {
        if (points.isNotEmpty()) {
            LoadAnalyticsFileStorage.writeCsv(context, points)
            LoadAnalyticsFileStorage.writeJson(context, points)
        }
    }

    val sourcePoints = remember(points, sourceType) {
        when (sourceType) {
            AnalyticsSourceType.LIVE -> points
            AnalyticsSourceType.CSV -> LoadAnalyticsFileStorage.readCsv(context).ifEmpty { points }
            AnalyticsSourceType.JSON -> LoadAnalyticsFileStorage.readJson(context).ifEmpty { points }
        }
    }

    val periodFilteredPoints = remember(sourcePoints, selectedPeriod) {
        if (selectedPeriod == AnalyticsPeriodFilter.ALL) {
            sourcePoints
        } else {
            sourcePoints.filter { LoadAnalyticsFileStorage.resolvePeriodForHourLabel(it.hourLabel) == selectedPeriod }
        }
    }

    val effectiveWindow = if (selectedWindowCount < 0) {
        periodFilteredPoints.size.coerceAtLeast(1)
    } else {
        selectedWindowCount.coerceIn(1, periodFilteredPoints.size.coerceAtLeast(1))
    }

    val visiblePoints = remember(periodFilteredPoints, effectiveWindow) {
        if (periodFilteredPoints.isEmpty()) emptyList()
        else periodFilteredPoints.takeLast(effectiveWindow)
    }

    val avgConsumption = remember(visiblePoints) {
        if (visiblePoints.isEmpty()) 0.0
        else visiblePoints.map { it.consumptionKw.toDouble() }.average()
    }

    val peakConsumption = remember(visiblePoints) {
        visiblePoints.maxOfOrNull { it.consumptionKw } ?: 0f
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Інтерактивний графік потужності ЖК",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "$statusNote • Записів: ${visiblePoints.size}",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }

                Text(
                    text = "Зберегти файли",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.brandPurple,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.brandPurple.copy(alpha = 0.12f))
                        .clickable {
                            LoadAnalyticsFileStorage.writeCsv(context, points)
                            LoadAnalyticsFileStorage.writeJson(context, points)
                            statusNote = "CSV і JSON оновлено (${points.size} точок)"
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            Text(
                text = "Навантаження ТП-1: $gridLoadPercent% • Прогноз СЕС: ${String.format(Locale.US, "%.1f", dailyForecastKwh)} кВт·год",
                fontFamily = WixMadeforDisplay,
                fontSize = 12.sp,
                color = colors.textMuted
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnalyticsSourceType.entries.forEach { src ->
                    val selected = sourceType == src
                    Surface(
                        modifier = Modifier.clickable { sourceType = src },
                        shape = CircleShape,
                        color = if (selected) colors.brandPurple else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.brandPurple else colors.textMuted.copy(alpha = 0.25f)
                        )
                    ) {
                        Text(
                            text = src.label,
                            fontFamily = WixMadeforDisplay,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) Color.White else colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnalyticsPeriodFilter.entries.forEach { period ->
                    val selected = selectedPeriod == period
                    Surface(
                        modifier = Modifier.clickable { selectedPeriod = period },
                        shape = CircleShape,
                        color = if (selected) colors.brandPurple.copy(alpha = 0.16f) else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.brandPurple else colors.textMuted.copy(alpha = 0.2f)
                        )
                    ) {
                        Text(
                            text = period.label,
                            fontFamily = WixMadeforDisplay,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.brandPurple else colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.brandPurple.copy(alpha = 0.08f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Середнє",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", avgConsumption)} кВт",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.brandPurple.copy(alpha = 0.08f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Пікове",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", peakConsumption)} кВт",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.brandPurple
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val intervals = listOf(
                    2 to "2 точки",
                    4 to "4 точки",
                    -1 to "Усі"
                )
                intervals.forEach { (count, label) ->
                    val selected = selectedWindowCount == count
                    Surface(
                        modifier = Modifier.clickable { selectedWindowCount = count },
                        shape = CircleShape,
                        color = if (selected) colors.brandPurple else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.brandPurple else colors.textMuted.copy(alpha = 0.25f)
                        )
                    ) {
                        Text(
                            text = label,
                            fontFamily = WixMadeforDisplay,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) Color.White else colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Surface(
                    modifier = Modifier.clickable {
                        zoomFactor = if (zoomFactor >= 1.5f) 1.0f else zoomFactor + 0.25f
                    },
                    shape = CircleShape,
                    color = colors.brandPurple.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Масштаб ${String.format(Locale.US, "%.2f", zoomFactor)}x",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.brandPurple,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val modes = listOf(
                    0 to "Лінія + Стовпці",
                    1 to "Стовпчики",
                    2 to "Лінія"
                )
                modes.forEach { (modeId, title) ->
                    val selected = chartMode == modeId
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { chartMode = modeId },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.brandPurple.copy(alpha = 0.16f) else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.brandPurple else colors.textMuted.copy(alpha = 0.2f)
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                fontFamily = WixMadeforDisplay,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) colors.brandPurple else colors.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (visiblePoints.isEmpty()) {
                Text(
                    text = "Для вибраного періоду у файлі немає записів.",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            } else {
                val maxVal = ((visiblePoints.maxOfOrNull { maxOf(it.consumptionKw, it.solarKw) } ?: 70f) / zoomFactor)
                    .coerceAtLeast(1f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    val chartWidthDp = (300f * (if (zoomFactor > 1f) zoomFactor else 1f)).dp

                    Canvas(
                        modifier = Modifier
                            .width(chartWidthDp)
                            .height(175.dp)
                    ) {
                        val groupWidth = size.width / visiblePoints.size
                        val barWidth = (groupWidth * 0.28f).coerceAtLeast(8.dp.toPx())
                        val usableHeight = (size.height - 18.dp.toPx()).coerceAtLeast(1f)
                        val linePath = Path()

                        visiblePoints.forEachIndexed { index, pt ->
                            val centerX = groupWidth * index + groupWidth / 2f
                            val consHeight = ((pt.consumptionKw / maxVal) * usableHeight).coerceIn(0f, usableHeight)
                            val solarHeight = ((pt.solarKw / maxVal) * usableHeight).coerceIn(0f, usableHeight)
                            val consTopY = size.height - consHeight

                            if (chartMode == 0 || chartMode == 1) {
                                drawRoundRect(
                                    color = loadColor,
                                    topLeft = Offset(centerX - barWidth - 2.dp.toPx(), consTopY),
                                    size = Size(barWidth, consHeight),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                )

                                if (solarHeight > 0f) {
                                    drawRoundRect(
                                        color = solarColor,
                                        topLeft = Offset(centerX + 2.dp.toPx(), size.height - solarHeight),
                                        size = Size(barWidth, solarHeight),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                }
                            }

                            if (chartMode == 0 || chartMode == 2) {
                                if (index == 0) {
                                    linePath.moveTo(centerX, consTopY)
                                } else {
                                    linePath.lineTo(centerX, consTopY)
                                }
                            }
                        }

                        if (chartMode == 0 || chartMode == 2) {
                            drawPath(
                                path = linePath,
                                color = loadColor,
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            visiblePoints.forEachIndexed { index, pt ->
                                val centerX = groupWidth * index + groupWidth / 2f
                                val consHeight = ((pt.consumptionKw / maxVal) * usableHeight).coerceIn(0f, usableHeight)
                                drawCircle(
                                    color = loadColor,
                                    radius = 4.dp.toPx(),
                                    center = Offset(centerX, size.height - consHeight)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.width(chartWidthDp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        visiblePoints.forEach { pt ->
                            Text(
                                text = pt.hourLabel,
                                fontFamily = WixMadeforDisplay,
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiSensorVectorCompassCard(
    border: BorderStroke
) {
    val context = LocalContext.current
    val colors = AppTheme.colors

    val paletteOptions = remember(colors.brandPurple) {
        listOf(
            "Фіолет" to colors.brandPurple,
            "Бірюза" to Color(0xFF2A9D8F),
            "Корал" to Color(0xFFB85C6E)
        )
    }

    var selectedPaletteIndex by remember { mutableIntStateOf(0) }
    var vectorScale by remember { mutableFloatStateOf(1.0f) }
    var manualPulseCounter by remember { mutableIntStateOf(0) }
    var showTelemetryDetails by remember { mutableStateOf(true) }

    val targetActiveColor = paletteOptions[selectedPaletteIndex].second
    val activeColor by animateColorAsState(
        targetValue = targetActiveColor,
        animationSpec = tween(durationMillis = 350),
        label = "active_palette_color"
    )
    val gyroColor = Color(0xFF3A86FF)

    val animatedScale by animateFloatAsState(
        targetValue = vectorScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "vector_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "sensor_pulse")
    val pulseRadiusFactor by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_radius_factor"
    )

    val hardwareReading by remember {
        DeviceVectorSensorManager.observeMotionSensors(context)
    }.collectAsStateWithLifecycle(initialValue = MultiSensorVectorReading())

    val displayReading = remember(hardwareReading, manualPulseCounter) {
        if (manualPulseCounter == 0) {
            hardwareReading
        } else {
            val shift = (manualPulseCounter % 4) * 2.2f
            hardwareReading.copy(
                accelX = hardwareReading.accelX + shift,
                accelY = hardwareReading.accelY - shift * 0.7f,
                gyroZ = hardwareReading.gyroZ + 0.85f * (if (manualPulseCounter % 2 == 0) 1f else -1f),
                isSimulated = true
            )
        }
    }

    val rawNormX = (displayReading.accelX / 12f * animatedScale).coerceIn(-1f, 1f)
    val rawNormY = (-displayReading.accelY / 12f * animatedScale).coerceIn(-1f, 1f)
    val rawGyroNorm = (displayReading.gyroZ / 3f * animatedScale).coerceIn(-1f, 1f)

    val animNormX by animateFloatAsState(
        targetValue = rawNormX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "accel_norm_x"
    )
    val animNormY by animateFloatAsState(
        targetValue = rawNormY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "accel_norm_y"
    )
    val animGyroNorm by animateFloatAsState(
        targetValue = rawGyroNorm,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "gyro_norm"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(durationMillis = 300)),
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Анімований компас сенсорів",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Акселерометр + Гіроскоп • Кут ${String.format(Locale.US, "%.0f", displayReading.tiltAngleDeg)}°",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (showTelemetryDetails) "Сховати" else "Дані",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textMuted,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.textMuted.copy(alpha = 0.10f))
                            .clickable { showTelemetryDetails = !showTelemetryDetails }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )

                    Text(
                        text = "Тест-вектор",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = activeColor,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(activeColor.copy(alpha = 0.14f))
                            .clickable { manualPulseCounter++ }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                paletteOptions.forEachIndexed { idx, (label, color) ->
                    val selected = idx == selectedPaletteIndex
                    Surface(
                        modifier = Modifier.clickable { selectedPaletteIndex = idx },
                        shape = CircleShape,
                        color = if (selected) color else Color.Transparent,
                        border = BorderStroke(1.dp, if (selected) color else colors.textMuted.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = label,
                            fontFamily = WixMadeforDisplay,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) Color.White else colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Surface(
                    modifier = Modifier.clickable {
                        vectorScale = if (vectorScale >= 1.6f) 0.8f else vectorScale + 0.4f
                    },
                    shape = CircleShape,
                    color = activeColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Масштаб ${String.format(Locale.US, "%.1f", vectorScale)}x",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = activeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp),
                contentAlignment = Alignment.Center
            ) {
                val ringColor = colors.textMuted.copy(alpha = 0.22f)
                Canvas(modifier = Modifier.size(200.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f - 8.dp.toPx()

                    drawCircle(
                        color = ringColor,
                        radius = maxRadius,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(
                        color = ringColor,
                        radius = maxRadius * 0.55f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawLine(
                        color = ringColor,
                        start = Offset(center.x, center.y - maxRadius),
                        end = Offset(center.x, center.y + maxRadius),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = ringColor,
                        start = Offset(center.x - maxRadius, center.y),
                        end = Offset(center.x + maxRadius, center.y),
                        strokeWidth = 1.dp.toPx()
                    )

                    drawCircle(
                        color = activeColor.copy(alpha = 0.18f),
                        radius = 10.dp.toPx() * pulseRadiusFactor,
                        center = center
                    )

                    val accelTip = Offset(
                        x = center.x + animNormX * maxRadius,
                        y = center.y + animNormY * maxRadius
                    )

                    drawLine(
                        color = activeColor,
                        start = center,
                        end = accelTip,
                        strokeWidth = 3.5.dp.toPx()
                    )
                    drawCircle(
                        color = activeColor.copy(alpha = 0.25f),
                        radius = 11.dp.toPx() * pulseRadiusFactor,
                        center = accelTip
                    )
                    drawCircle(
                        color = activeColor,
                        radius = 7.dp.toPx(),
                        center = accelTip
                    )

                    val gyroTip = Offset(
                        x = center.x + animGyroNorm * maxRadius * 0.85f,
                        y = center.y - animGyroNorm * maxRadius * 0.65f
                    )
                    drawLine(
                        color = gyroColor,
                        start = center,
                        end = gyroTip,
                        strokeWidth = 2.5.dp.toPx()
                    )
                    drawCircle(
                        color = gyroColor,
                        radius = 5.5.dp.toPx(),
                        center = gyroTip
                    )
                }
            }

            AnimatedVisibility(
                visible = showTelemetryDetails,
                enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Акселерометр: X=${displayReading.roundedAccelX()}, Y=${displayReading.roundedAccelY()} м/с²",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        color = activeColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Гіроскоп Z: ${displayReading.roundedGyroZ()} рад/с",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        color = gyroColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun EntranceBreakdownCard(
    apartments: List<ApartmentMeterEntity>,
    border: BorderStroke
) {
    val colors = AppTheme.colors
    val byEntrance = listOf(1, 2, 3).map { entrance ->
        val sum = apartments.filter { it.entrance == entrance }.sumOf { it.currentMonthKwh }
        entrance to sum
    }
    val maxEntranceKwh = (byEntrance.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Розподіл споживання за під'їздами",
                fontFamily = WixMadeforDisplay,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            byEntrance.forEach { (entrance, kwh) ->
                val ratio = (kwh / maxEntranceKwh).toFloat().coerceIn(0.05f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Під'їзд №$entrance",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", kwh)} кВт·год",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.brandPurple
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(colors.textMuted.copy(alpha = 0.15f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(colors.brandPurple)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComplexEnergyMapBoard(
    nodes: List<ComplexEnergyNode>,
    selectedNodeId: String,
    gpsPosition: GpsPosition,
    onSelectNode: (String) -> Unit,
    onToggleNode: (String) -> Unit,
    border: BorderStroke
) {
    val colors = AppTheme.colors
    val selectedNode = nodes.find { it.id == selectedNodeId } ?: nodes.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.cardBackground,
            border = border
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val mapWidth = maxWidth
                val mapHeight = maxHeight
                val lineColor = colors.textMuted.copy(alpha = 0.25f)
                val buildingColor = colors.brandPurple.copy(alpha = 0.08f)
                val buildingStroke = colors.brandPurple.copy(alpha = 0.25f)

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val corp1 = Size(size.width * 0.24f, size.height * 0.34f)
                    val corp2 = Size(size.width * 0.26f, size.height * 0.34f)
                    val corp3 = Size(size.width * 0.24f, size.height * 0.30f)

                    drawRoundRect(
                        color = buildingColor,
                        topLeft = Offset(size.width * 0.12f, size.height * 0.14f),
                        size = corp1,
                        cornerRadius = CornerRadius(14.dp.toPx())
                    )
                    drawRoundRect(
                        color = buildingStroke,
                        topLeft = Offset(size.width * 0.12f, size.height * 0.14f),
                        size = corp1,
                        style = Stroke(width = 1.5.dp.toPx()),
                        cornerRadius = CornerRadius(14.dp.toPx())
                    )

                    drawRoundRect(
                        color = buildingColor,
                        topLeft = Offset(size.width * 0.42f, size.height * 0.12f),
                        size = corp2,
                        cornerRadius = CornerRadius(14.dp.toPx())
                    )
                    drawRoundRect(
                        color = buildingStroke,
                        topLeft = Offset(size.width * 0.42f, size.height * 0.12f),
                        size = corp2,
                        style = Stroke(width = 1.5.dp.toPx()),
                        cornerRadius = CornerRadius(14.dp.toPx())
                    )

                    drawRoundRect(
                        color = buildingColor,
                        topLeft = Offset(size.width * 0.22f, size.height * 0.56f),
                        size = corp3,
                        cornerRadius = CornerRadius(14.dp.toPx())
                    )
                    drawRoundRect(
                        color = buildingStroke,
                        topLeft = Offset(size.width * 0.22f, size.height * 0.56f),
                        size = corp3,
                        style = Stroke(width = 1.5.dp.toPx()),
                        cornerRadius = CornerRadius(14.dp.toPx())
                    )

                    val hub = nodes.firstOrNull()
                    if (hub != null) {
                        val start = Offset(size.width * hub.mapXRatio, size.height * hub.mapYRatio)
                        nodes.drop(1).forEach { target ->
                            val end = Offset(size.width * target.mapXRatio, size.height * target.mapYRatio)
                            drawLine(
                                color = lineColor,
                                start = start,
                                end = end,
                                strokeWidth = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .offset(
                            x = (mapWidth * 0.48f) - 18.dp,
                            y = (mapHeight * 0.48f) - 14.dp
                        )
                        .clip(CircleShape)
                        .background(colors.brandPurple.copy(alpha = 0.16f))
                        .border(1.5.dp, colors.brandPurple, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ВИ",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.brandPurple
                    )
                }

                nodes.forEach { node ->
                    val isSelected = node.id == selectedNodeId
                    val pinColor = when {
                        !node.isActive -> colors.textMuted
                        node.isGeneration -> colors.brandPurple.copy(alpha = 0.75f)
                        else -> colors.brandPurple
                    }

                    Box(
                        modifier = Modifier
                            .offset(
                                x = (mapWidth * node.mapXRatio) - 24.dp,
                                y = (mapHeight * node.mapYRatio) - 20.dp
                            )
                            .clip(CircleShape)
                            .background(if (isSelected) pinColor else colors.cardBackground)
                            .border(2.dp, pinColor, CircleShape)
                            .clickable { onSelectNode(node.id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = node.code,
                            fontFamily = WixMadeforDisplay,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else pinColor
                        )
                    }
                }
            }
        }

        selectedNode?.let { node ->
            val accent = if (node.isActive) colors.brandPurple else colors.textMuted
            val distanceM = ComplexGpsTracker.calculateDistanceMeters(
                gpsPosition.latitude,
                gpsPosition.longitude,
                node.latitude,
                node.longitude
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = colors.cardBackground,
                border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${node.code} • ${node.status}",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                        Switch(
                            checked = node.isActive,
                            onCheckedChange = { onToggleNode(node.id) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.brandPurple
                            )
                        )
                    }
                    Text(
                        text = node.title,
                        fontFamily = WixMadeforDisplay,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${node.locationLabel} • Відстань: $distanceM м",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                    Text(
                        text = "GPS: ${ComplexGpsTracker.formatCoordinates(node.latitude, node.longitude)}",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Потужність: ${String.format(Locale.US, "%.1f", node.currentPowerKw)} / ${node.maxCapacityKw.toInt()} кВт",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Завантаження ${node.loadPercent}%",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 13.sp,
                            color = accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnergyStationListCard(
    node: ComplexEnergyNode,
    distanceMeters: Int,
    isSelected: Boolean,
    border: BorderStroke,
    onSelect: () -> Unit,
    onToggleActive: () -> Unit
) {
    val colors = AppTheme.colors
    val accent = if (node.isActive) colors.brandPurple else colors.textMuted

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() },
        shape = RoundedCornerShape(18.dp),
        color = colors.cardBackground,
        border = if (isSelected) BorderStroke(1.5.dp, colors.brandPurple) else border
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${node.code} — ${node.title}",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${node.locationLabel} • $distanceMeters м",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", node.currentPowerKw)} кВт",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = if (node.isActive) "Активна" else "Вимкнена",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        color = accent,
                        modifier = Modifier.clickable { onToggleActive() }
                    )
                }
            }

            if (isSelected) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = colors.textMuted.copy(alpha = 0.15f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Макс: ${node.maxCapacityKw.toInt()} кВт • Завант.: ${node.loadPercent}% • Темп.: ${node.temperatureCelsius}°C",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 11.sp,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun AdminMetricCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    border: BorderStroke
) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                fontFamily = WixMadeforDisplay,
                fontSize = 12.sp,
                color = colors.textMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = WixMadeforDisplay,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontFamily = WixMadeforDisplay,
                fontSize = 11.sp,
                color = accentColor
            )
        }
    }
}

@Composable
private fun ApartmentAdminCard(
    apartment: ApartmentMeterEntity,
    border: BorderStroke,
    canEdit: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val statusColor = if (apartment.isOverLimit) Color(0xFFB85C6E) else colors.brandPurple

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canEdit) { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = colors.cardBackground,
        border = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Кв. №${apartment.apartmentNumber}",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "• ${apartment.entrance} під'їзд",
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = apartment.ownerName,
                    fontFamily = WixMadeforDisplay,
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${String.format(Locale.US, "%.1f", apartment.currentMonthKwh)} кВт·год",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Ліміт: ${apartment.monthlyLimitKwh.toInt()} • КПД ${apartment.efficiencyPercent}%",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 11.sp,
                    color = colors.textMuted
                )
            }
        }
    }
}