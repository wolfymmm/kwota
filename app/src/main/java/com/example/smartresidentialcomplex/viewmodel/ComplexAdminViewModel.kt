package com.example.smartresidentialcomplex.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartresidentialcomplex.data.ComplexAdminRepository
import com.example.smartresidentialcomplex.data.datasource.*
import com.example.smartresidentialcomplex.data.stream.CombinedTelemetryState
import com.example.smartresidentialcomplex.data.stream.LiveTelemetryStreamManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class AdminFilterOption(val label: String) {
    ALL("Усі"),
    OVER_LIMIT("Перевищення"),
    ENTRANCE_1("Під'їзд 1"),
    ENTRANCE_2("Під'їзд 2"),
    ENTRANCE_3("Під'їзд 3")
}

enum class AdminSortOption(val label: String) {
    CONSUMPTION_DESC("Споживання ↓"),
    APARTMENT_ASC("№ квартири ↑"),
    EFFICIENCY_DESC("Ефективність ↓")
}

enum class StationFilterOption(val label: String) {
    ALL("Усі вузли"),
    ACTIVE("Активні"),
    GENERATION("Генерація"),
    CONSUMPTION("Споживання")
}

enum class StationSortOption(val label: String) {
    POWER_DESC("Потужність ↓"),
    LOAD_DESC("Завантаження ↓"),
    TEMP_DESC("Температура ↓")
}

data class ComplexAdminUiState(
    val apartments: List<ApartmentMeterEntity> = emptyList(),
    val allApartments: List<ApartmentMeterEntity> = emptyList(),
    val hourlyProfile: List<HourlyComplexLoadPoint> = emptyList(),
    val energyNodes: List<ComplexEnergyNode> = emptyList(),
    val allEnergyNodes: List<ComplexEnergyNode> = emptyList(),
    val totalComplexKwh: Double = 0.0,
    val estimatedCostUah: Double = 0.0,
    val overLimitCount: Int = 0,
    val solarGenerationKw: Double = 0.0,
    val dailySolarForecastKwh: Double = 0.0,
    val solarSavingsUah: Double = 0.0,
    val ambientTempCelsius: Double = 0.0,
    val cloudCoverPercent: Int = 0,
    val gridLoadPercent: Int = 0,
    val isFromCache: Boolean = true,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val selectedFilter: AdminFilterOption = AdminFilterOption.ALL,
    val selectedSort: AdminSortOption = AdminSortOption.CONSUMPTION_DESC,
    val stationSearchQuery: String = "",
    val selectedStationFilter: StationFilterOption = StationFilterOption.ALL,
    val selectedStationSort: StationSortOption = StationSortOption.POWER_DESC,
    val liveTelemetry: CombinedTelemetryState = CombinedTelemetryState()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ComplexAdminViewModel : ViewModel() {

    private val repository = ComplexAdminRepository(
        localMetersDataSource = InMemoryLocalMetersDataSource(),
        telemetryDataSource = RemoteRetrofitTelemetryDataSource()
    )

    private val streamManager = LiveTelemetryStreamManager()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(AdminFilterOption.ALL)
    private val _selectedSort = MutableStateFlow(AdminSortOption.CONSUMPTION_DESC)

    private val _stationSearchQuery = MutableStateFlow("")
    private val _selectedStationFilter = MutableStateFlow(StationFilterOption.ALL)
    private val _selectedStationSort = MutableStateFlow(StationSortOption.POWER_DESC)

    private val _isLoading = MutableStateFlow(false)

    private val dashboardFlow = repository.observeDashboardData()

    private val liveTelemetryFlow: Flow<CombinedTelemetryState> = dashboardFlow
        .map { it.solarGenerationKw }
        .distinctUntilChanged()
        .flatMapLatest { solarKw ->
            streamManager.observeCombinedTelemetry(solarKw)
        }

    private val apartmentFilterState = combine(
        _searchQuery,
        _selectedFilter,
        _selectedSort
    ) { query, filter, sort -> Triple(query, filter, sort) }

    private val stationFilterState = combine(
        _stationSearchQuery,
        _selectedStationFilter,
        _selectedStationSort
    ) { query, filter, sort -> Triple(query, filter, sort) }

    val uiState: StateFlow<ComplexAdminUiState> = combine(
        dashboardFlow,
        apartmentFilterState,
        stationFilterState,
        _isLoading,
        liveTelemetryFlow
    ) { dashboard, aptControls, stationControls, loading, liveTelemetry ->
        val (aptQuery, aptFilter, aptSort) = aptControls
        val (stQuery, stFilter, stSort) = stationControls

        val filteredApartments = dashboard.apartments
            .filter { apt ->
                when (aptFilter) {
                    AdminFilterOption.ALL -> true
                    AdminFilterOption.OVER_LIMIT -> apt.isOverLimit
                    AdminFilterOption.ENTRANCE_1 -> apt.entrance == 1
                    AdminFilterOption.ENTRANCE_2 -> apt.entrance == 2
                    AdminFilterOption.ENTRANCE_3 -> apt.entrance == 3
                }
            }
            .filter { apt ->
                val q = aptQuery.trim()
                q.isEmpty() ||
                        apt.apartmentNumber.toString().contains(q) ||
                        apt.ownerName.contains(q, ignoreCase = true)
            }

        val sortedApartments = when (aptSort) {
            AdminSortOption.CONSUMPTION_DESC -> filteredApartments.sortedByDescending { it.currentMonthKwh }
            AdminSortOption.APARTMENT_ASC -> filteredApartments.sortedBy { it.apartmentNumber }
            AdminSortOption.EFFICIENCY_DESC -> filteredApartments.sortedByDescending { it.efficiencyPercent }
        }

        val filteredNodes = dashboard.energyNodes
            .filter { node ->
                when (stFilter) {
                    StationFilterOption.ALL -> true
                    StationFilterOption.ACTIVE -> node.isActive
                    StationFilterOption.GENERATION -> node.isGeneration
                    StationFilterOption.CONSUMPTION -> !node.isGeneration
                }
            }
            .filter { node ->
                val q = stQuery.trim()
                q.isEmpty() ||
                        node.code.contains(q, ignoreCase = true) ||
                        node.title.contains(q, ignoreCase = true) ||
                        node.locationLabel.contains(q, ignoreCase = true)
            }

        val sortedNodes = when (stSort) {
            StationSortOption.POWER_DESC -> filteredNodes.sortedByDescending { it.currentPowerKw }
            StationSortOption.LOAD_DESC -> filteredNodes.sortedByDescending { it.loadPercent }
            StationSortOption.TEMP_DESC -> filteredNodes.sortedByDescending { it.temperatureCelsius }
        }

        ComplexAdminUiState(
            apartments = sortedApartments,
            allApartments = dashboard.apartments,
            hourlyProfile = dashboard.hourlyProfile,
            energyNodes = sortedNodes,
            allEnergyNodes = dashboard.energyNodes,
            totalComplexKwh = dashboard.totalComplexConsumptionKwh,
            estimatedCostUah = dashboard.estimatedTotalCostUah,
            overLimitCount = dashboard.overLimitCount,
            solarGenerationKw = dashboard.solarGenerationKw,
            dailySolarForecastKwh = dashboard.dailySolarForecastKwh,
            solarSavingsUah = dashboard.solarSavingsUah,
            ambientTempCelsius = dashboard.ambientTempCelsius,
            cloudCoverPercent = dashboard.cloudCoverPercent,
            gridLoadPercent = dashboard.gridLoadPercent,
            isFromCache = dashboard.isFromCache,
            isLoading = loading,
            errorMessage = dashboard.errorMessage,
            searchQuery = aptQuery,
            selectedFilter = aptFilter,
            selectedSort = aptSort,
            stationSearchQuery = stQuery,
            selectedStationFilter = stFilter,
            selectedStationSort = stSort,
            liveTelemetry = liveTelemetry
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ComplexAdminUiState(isLoading = true)
    )

    init {
        refreshData(ErrorSimulationType.NONE)
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: AdminFilterOption) {
        _selectedFilter.value = filter
    }

    fun setSort(sort: AdminSortOption) {
        _selectedSort.value = sort
    }

    fun setStationSearchQuery(query: String) {
        _stationSearchQuery.value = query
    }

    fun setStationFilter(filter: StationFilterOption) {
        _selectedStationFilter.value = filter
    }

    fun setStationSort(sort: StationSortOption) {
        _selectedStationSort.value = sort
    }

    fun refreshData(simulationType: ErrorSimulationType = ErrorSimulationType.NONE) {
        viewModelScope.launch {
            _isLoading.value = true
            repository.refreshTelemetry(simulationType = simulationType)
            _isLoading.value = false
        }
    }

    fun updateLimit(apartmentNumber: Int, newLimit: Double) {
        viewModelScope.launch {
            repository.updateApartmentLimit(apartmentNumber, newLimit)
        }
    }

    fun toggleEnergyNode(nodeId: String) {
        repository.toggleEnergyNode(nodeId)
    }

    fun simulateStreamGlitch() {
        streamManager.triggerSensorGlitch()
    }

    fun simulateThermalOverload() {
        streamManager.triggerThermalOverload()
    }
}