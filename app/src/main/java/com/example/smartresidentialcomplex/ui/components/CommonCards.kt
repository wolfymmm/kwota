package com.example.smartresidentialcomplex.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.ui.theme.WixMadeforDisplay

val AlertColor = Color(0xFFB85C6E)
val WarningColor = Color(0xFFD08A2E)
val PositiveColor = Color(0xFF2A9D8F)

@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 12.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = AppTheme.colors.textPrimary,
    maxLines: Int = Int.MAX_VALUE
) = Text(
    text = text, modifier = modifier, fontFamily = WixMadeforDisplay, fontSize = size,
    fontWeight = weight, color = color, maxLines = maxLines
)

/** Картка розділу з заголовком у стилі панелі адміністратора. */
@Composable
fun SectionCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.cardBackground,
        border = BorderStroke(1.dp, colors.textMuted.copy(alpha = 0.22f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                AppText(title, size = 16.sp, weight = FontWeight.Bold)
                AppText(subtitle, color = colors.textSecondary)
            }
            content()
        }
    }
}

/** Рядок взаємовиключних варіантів, який прокручується горизонтально. */
@Composable
fun <T> ChoiceRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(option) },
                shape = CircleShape,
                color = if (isSelected) colors.brandPurple else Color.Transparent,
                border = BorderStroke(1.dp, if (isSelected) colors.brandPurple else colors.textMuted.copy(alpha = 0.3f))
            ) {
                AppText(
                    label(option),
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    weight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) Color.White else colors.textPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.testTag(tag),
        label = { AppText(label, color = AppTheme.colors.textSecondary) },
        supportingText = error?.let { { AppText(it, size = 11.sp, color = AlertColor) } },
        isError = error != null,
        singleLine = singleLine,
        textStyle = TextStyle(
            fontFamily = WixMadeforDisplay, fontSize = 13.sp, color = AppTheme.colors.textPrimary
        ),
        shape = RoundedCornerShape(14.dp)
    )
}

@Composable
fun StatusMessage(text: String, isError: Boolean) = AppText(
    text, Modifier.testTag("status_message"),
    weight = FontWeight.Medium,
    color = if (isError) AlertColor else AppTheme.colors.textSecondary
)
