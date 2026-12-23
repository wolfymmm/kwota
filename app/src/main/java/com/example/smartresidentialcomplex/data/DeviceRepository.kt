package com.example.smartresidentialcomplex.data

import com.example.smartresidentialcomplex.R
import com.example.smartresidentialcomplex.model.DeviceEntity
import kotlinx.coroutines.flow.Flow

class DeviceRepository(private val deviceDao: DeviceDao) {

    val allDevices: Flow<List<DeviceEntity>> = deviceDao.observeAllDevices()

    suspend fun prepopulateIfEmpty() {
        if (deviceDao.getDevicesCount() == 0) {
            val initialDevices = listOf(
                DeviceEntity(
                    room = "Вітальня",
                    name = "Smart TV",
                    brand = "LG",
                    model = "C2 LED",
                    powerWatt = 180.0,
                    hoursPerDay = 5.0,
                    isEnabled = true,
                    iconRes = R.drawable.ic_tv
                ),
                DeviceEntity(
                    room = "Спальня",
                    name = "Кондиціонер",
                    brand = "Cooper&Hunter",
                    model = "CH-S07TXF2-NG",
                    powerWatt = 1200.0,
                    hoursPerDay = 6.0,
                    isEnabled = true,
                    iconRes = R.drawable.ic_air_conditioner
                ),
                DeviceEntity(
                    room = "Кухня",
                    name = "Smart Lamp",
                    brand = "Philips",
                    model = "Hue LED",
                    powerWatt = 25.0,
                    hoursPerDay = 7.0,
                    isEnabled = true,
                    iconRes = R.drawable.ic_lamp
                )
            )
            initialDevices.forEach { deviceDao.insertDevice(it) }
        }
    }

    suspend fun addDevice(device: DeviceEntity): Result<Unit> = runCatching {
        deviceDao.insertDevice(device)
    }

    suspend fun toggleDevice(device: DeviceEntity, isEnabled: Boolean) {
        deviceDao.updateDevice(device.copy(isEnabled = isEnabled))
    }

    suspend fun updateDevice(device: DeviceEntity) {
        deviceDao.updateDevice(device)
    }

    suspend fun deleteDevice(device: DeviceEntity) {
        deviceDao.deleteDevice(device)
    }
}