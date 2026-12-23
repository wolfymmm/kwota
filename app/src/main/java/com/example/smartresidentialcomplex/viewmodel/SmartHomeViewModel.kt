package com.example.smartresidentialcomplex.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartresidentialcomplex.R
import com.example.smartresidentialcomplex.data.AppDatabase
import com.example.smartresidentialcomplex.data.DeviceRepository
import com.example.smartresidentialcomplex.model.DeviceEntity
import com.example.smartresidentialcomplex.model.DevicePresets
import com.example.smartresidentialcomplex.model.DeviceTemplate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AddDeviceFormState(
    val selectedCategory: String = "Інший",
    val room: String = "",
    val name: String = "",
    val brand: String = "",
    val model: String = "",
    val powerWatt: String = "",
    val roomError: String? = null,
    val nameError: String? = null,
    val powerError: String? = null,
    val isSubmitting: Boolean = false
)

class SmartHomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: DeviceRepository

    init {
        val dao = AppDatabase.getDatabase(application).deviceDao()
        repository = DeviceRepository(dao)
        viewModelScope.launch {
            repository.prepopulateIfEmpty()
        }
    }

    val devices: StateFlow<List<DeviceEntity>> = repository.allDevices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedRoomFilter = MutableStateFlow("Усі прилади")
    val selectedRoomFilter: StateFlow<String> = _selectedRoomFilter.asStateFlow()

    val filteredDevices: StateFlow<List<DeviceEntity>> = combine(
        devices,
        _selectedRoomFilter
    ) { list, room ->
        if (room == "Усі прилади") list else list.filter { it.room == room }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayConsumptionKwh: StateFlow<Double> = devices.map { list ->
        list.sumOf { it.dailyConsumptionKwh }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    private val _formState = MutableStateFlow(AddDeviceFormState())
    val formState: StateFlow<AddDeviceFormState> = _formState.asStateFlow()

    fun selectRoomFilter(room: String) {
        _selectedRoomFilter.value = room
    }

    fun applyTemplate(template: DeviceTemplate) {
        _formState.update {
            it.copy(
                selectedCategory = template.categoryName,
                name = template.defaultName,
                brand = template.defaultBrand,
                model = template.defaultModel,
                powerWatt = if (template.defaultPowerWatt > 0) template.defaultPowerWatt.toString() else "",
                nameError = null,
                powerError = null
            )
        }
    }

    fun updateForm(
        room: String = _formState.value.room,
        name: String = _formState.value.name,
        brand: String = _formState.value.brand,
        model: String = _formState.value.model,
        power: String = _formState.value.powerWatt
    ) {
        _formState.update {
            it.copy(
                room = room,
                name = name,
                brand = brand,
                model = model,
                powerWatt = power,
                roomError = null,
                nameError = null,
                powerError = null
            )
        }
    }

    fun submitDevice(onSuccess: () -> Unit) {
        val current = _formState.value
        val roomErr = if (current.room.isBlank()) "Оберіть кімнату" else null
        val nameErr = if (current.name.trim().length < 2) "Назва має містити мінімум 2 символи" else null
        val powerVal = current.powerWatt.toDoubleOrNull()
        val powerErr = if (powerVal == null || powerVal <= 0.0) "Вкажіть коректну потужність (> 0 Вт)" else null

        if (roomErr != null || nameErr != null || powerErr != null) {
            _formState.update {
                it.copy(roomError = roomErr, nameError = nameErr, powerError = powerErr)
            }
            return
        }

        val selectedIcon = DevicePresets.templates
            .find { it.categoryName == current.selectedCategory }
            ?.iconRes ?: R.drawable.ic_edit

        viewModelScope.launch {
            _formState.update { it.copy(isSubmitting = true) }
            delay(400)
            repository.addDevice(
                DeviceEntity(
                    room = current.room,
                    name = current.name.trim(),
                    brand = current.brand.trim(),
                    model = current.model.trim(),
                    powerWatt = powerVal!!,
                    iconRes = selectedIcon
                )
            )
            _formState.value = AddDeviceFormState()
            onSuccess()
        }
    }

    fun toggleDevice(device: DeviceEntity, enabled: Boolean) {
        viewModelScope.launch { repository.toggleDevice(device, enabled) }
    }

    fun deleteDevice(device: DeviceEntity) {
        viewModelScope.launch { repository.deleteDevice(device) }
    }

    fun updateDevice(device: DeviceEntity) {
        viewModelScope.launch {
            repository.updateDevice(device)
        }
    }
}