package com.example.smartresidentialcomplex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartresidentialcomplex.R
import com.example.smartresidentialcomplex.model.DeviceEntity
import com.example.smartresidentialcomplex.ui.components.ProfileSwitch
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.ui.theme.WixMadeforDisplay
import com.example.smartresidentialcomplex.viewmodel.SmartHomeViewModel
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: SmartHomeViewModel,
    onNotificationClick: () -> Unit = {},
    onAddDeviceClick: () -> Unit = {},
    onDeviceClick: (DeviceEntity) -> Unit = {}
) {
    val devices by viewModel.filteredDevices.collectAsStateWithLifecycle()
    val selectedRoom by viewModel.selectedRoomFilter.collectAsStateWithLifecycle()
    val todayKwh by viewModel.todayConsumptionKwh.collectAsStateWithLifecycle()

    val rooms = listOf("Усі прилади", "Вітальня", "Кухня", "Спальня", "Ванна")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 20.dp)
    ) {
        HeaderSection(
            onNotificationClick = onNotificationClick,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        EnergyStatsRow(
            todayKwh = todayKwh,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        RoomsFilterRow(
            rooms = rooms,
            selectedRoom = selectedRoom,
            onRoomSelected = { viewModel.selectRoomFilter(it) }
        )

        Spacer(modifier = Modifier.height(18.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                AddDeviceCard(onClick = onAddDeviceClick)
            }

            items(devices, key = { it.id }) { device ->
                DeviceCard(
                    device = device,
                    onClick = { onDeviceClick(device) },
                    onToggle = { isChecked -> viewModel.toggleDevice(device, isChecked) },
                    onDelete = { viewModel.deleteDevice(device) }
                )
            }
        }
    }
}

@Composable
private fun HeaderSection(
    onNotificationClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Олена Коваль",
                fontFamily = WixMadeforDisplay,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Доброго ранку!",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "🌤️", fontSize = 18.sp)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "квартира 22, під'їзд 1",
                fontFamily = WixMadeforDisplay,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textMuted
            )
        }

        Surface(
            modifier = Modifier
                .size(44.dp)
                .clickable { onNotificationClick() },
            shape = CircleShape,
            color = colors.cardBackground
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_notifications),
                    contentDescription = "Сповіщення",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EnergyStatsRow(todayKwh: Double, modifier: Modifier = Modifier) {
    val formattedToday = String.format(Locale.US, "%.1f кВт/год", todayKwh)
    val formattedMonth = String.format(Locale.US, "%.0f кВт/год", todayKwh * 30)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        StatCard(
            modifier = Modifier.weight(1f),
            value = formattedToday,
            label = "Сьогодні",
            iconRes = R.drawable.ic_today
        )
        StatCard(
            modifier = Modifier.weight(1f),
            value = formattedMonth,
            label = "Прогноз за місяць",
            iconRes = R.drawable.ic_energy
        )
    }
}

@Composable
private fun StatCard(
    value: String,
    label: String,
    iconRes: Int,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Surface(
        modifier = modifier.height(130.dp),
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.actionButtonBg)
                    .align(Alignment.End),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Column {
                Text(
                    text = value,
                    fontFamily = WixMadeforDisplay,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    fontFamily = WixMadeforDisplay,
                    fontSize = 11.sp,
                    color = colors.textMuted
                )
            }
        }
    }
}

@Composable
private fun RoomsFilterRow(
    rooms: List<String>,
    selectedRoom: String,
    onRoomSelected: (String) -> Unit
) {
    val colors = AppTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rooms.forEach { room ->
            val isSelected = room == selectedRoom
            Surface(
                modifier = Modifier
                    .height(38.dp)
                    .clickable { onRoomSelected(room) },
                shape = RoundedCornerShape(19.dp),
                color = if (isSelected) colors.brandPurple else colors.cardBackground
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = room,
                        fontFamily = WixMadeforDisplay,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) Color.White else colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun AddDeviceCard(onClick: () -> Unit) {
    val colors = AppTheme.colors

    Surface(
        modifier = Modifier
            .height(160.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = colors.cardBackground
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+",
                fontSize = 36.sp,
                fontWeight = FontWeight.Light,
                color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun DeviceCard(
    device: DeviceEntity,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors

    Surface(
        modifier = Modifier
            .height(160.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(id = device.resolvedIconRes),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    painter = painterResource(id = R.drawable.ic_delete),
                    contentDescription = "Видалити",
                    tint = colors.textMuted.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onDelete() }
                )
            }

            Column {
                Text(
                    text = device.name,
                    fontFamily = WixMadeforDisplay,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${device.room} • ${device.subtitle}",
                    fontFamily = WixMadeforDisplay,
                    fontSize = 10.sp,
                    color = colors.textMuted,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                ProfileSwitch(
                    checked = device.isEnabled,
                    onCheckedChange = onToggle,
                    activeColor = colors.brandPurple,
                    width = 46.dp,
                    height = 26.dp,
                    thumbSize = 20.dp
                )
            }
        }
    }
}