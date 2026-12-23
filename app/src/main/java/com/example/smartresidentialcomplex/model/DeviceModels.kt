package com.example.smartresidentialcomplex.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.smartresidentialcomplex.R

data class DeviceTemplate(
    val categoryName: String,
    val defaultName: String,
    val defaultBrand: String,
    val defaultModel: String,
    val defaultPowerWatt: Int,
    val iconRes: Int = R.drawable.ic_edit
)

object DevicePresets {
    val templates = listOf(
        DeviceTemplate("Smart TV", "Smart TV", "LG", "C2 OLED 55\"", 180, R.drawable.ic_tv),
        DeviceTemplate("Кондиціонер", "Кондиціонер", "Cooper&Hunter", "CH-S07TXF2-NG", 1200, R.drawable.ic_air_conditioner),
        DeviceTemplate("Smart Lamp", "Smart Lamp", "Philips", "Hue White & Color", 15, R.drawable.ic_lamp),
        DeviceTemplate("Інший", "", "", "", 0, R.drawable.ic_edit)
    )
}

@Entity(tableName = "smart_devices")
data class DeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val room: String,
    val name: String,
    val brand: String,
    val model: String,
    val powerWatt: Double,
    val hoursPerDay: Double = 4.0,
    val isEnabled: Boolean = true,
    val iconRes: Int = R.drawable.ic_edit
) {
    val subtitle: String
        get() = listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { "${powerWatt.toInt()} Вт" }

    val dailyConsumptionKwh: Double
        get() = if (isEnabled) (powerWatt * hoursPerDay) / 1000.0 else 0.0

    // Надійне визначення іконки незалежно від старих ID у SQLite
    val resolvedIconRes: Int
        get() = when {
            name.contains("TV", ignoreCase = true) || name.contains("телевізор", ignoreCase = true) -> R.drawable.ic_tv
            name.contains("Кондиціонер", ignoreCase = true) || name.contains("Air", ignoreCase = true) -> R.drawable.ic_air_conditioner
            name.contains("Lamp", ignoreCase = true) || name.contains("Ламп", ignoreCase = true) -> R.drawable.ic_lamp
            else -> R.drawable.ic_edit
        }
}