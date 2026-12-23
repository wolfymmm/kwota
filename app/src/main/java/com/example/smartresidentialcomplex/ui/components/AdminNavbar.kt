package com.example.smartresidentialcomplex.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartresidentialcomplex.R
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.ui.theme.WixMadeforDisplay

enum class AdminDestination(val label: String, val iconRes: Int) {
    OVERVIEW("Огляд", R.drawable.ic_home),
    ANALYTICS("Графіки", R.drawable.ic_energy),
    MAP("Карта ЖК", R.drawable.ic_community),
    REPORTS("Звіти", R.drawable.ic_today),
    SYSTEM("Система", R.drawable.ic_profile)
}

@Composable
fun AdminNavbar(
    currentDestination: AdminDestination,
    onDestinationSelected: (AdminDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp),
        shape = CircleShape,
        color = colors.cardBackground,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, colors.textMuted.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AdminDestination.entries.forEach { destination ->
                val isSelected = destination == currentDestination
                val itemColor = if (isSelected) colors.brandPurple else colors.textMuted

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_${destination.name}")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            onDestinationSelected(destination)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                ) {
                    Icon(
                        painter = painterResource(id = destination.iconRes),
                        contentDescription = destination.label,
                        tint = itemColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = destination.label,
                        fontFamily = WixMadeforDisplay,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = itemColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}