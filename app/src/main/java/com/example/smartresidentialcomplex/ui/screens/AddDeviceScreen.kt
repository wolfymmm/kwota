package com.example.smartresidentialcomplex.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartresidentialcomplex.R
import com.example.smartresidentialcomplex.model.DevicePresets
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.ui.theme.WixMadeforDisplay
import com.example.smartresidentialcomplex.viewmodel.SmartHomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDeviceScreen(
    viewModel: SmartHomeViewModel,
    onBackClick: () -> Unit = {}
) {
    val colors = AppTheme.colors
    val formState by viewModel.formState.collectAsStateWithLifecycle()

    var isRoomDropdownExpanded by remember { mutableStateOf(false) }
    val rooms = listOf("Кухня", "Ванна", "Вітальня", "Спальня")
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = 32.dp)
            .imePadding()
    ) {
        // Кнопка назад "‹"
        Surface(
            modifier = Modifier
                .size(42.dp)
                .clickable { onBackClick() },
            shape = CircleShape,
            color = colors.cardBackground
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "‹",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "Новий пристрій",
            fontFamily = WixMadeforDisplay,
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Оберіть пристрій із переліку або\nдодайте власний.",
            fontFamily = WixMadeforDisplay,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(22.dp))

        // Горизонтальний вибір шаблонів із DevicePresets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DevicePresets.templates.forEach { template ->
                val isSelected = template.categoryName == formState.selectedCategory
                Surface(
                    modifier = Modifier
                        .height(44.dp)
                        .clickable { viewModel.applyTemplate(template) },
                    shape = RoundedCornerShape(22.dp),
                    color = if (isSelected) colors.brandPurple else colors.cardBackground
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = template.categoryName,
                            fontFamily = WixMadeforDisplay,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) Color.White else colors.textPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Біла картка форми з валідацією та підказками
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = colors.cardBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Випадаючий список кімнати
                ExposedDropdownMenuBox(
                    expanded = isRoomDropdownExpanded,
                    onExpandedChange = { isRoomDropdownExpanded = !isRoomDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = formState.room,
                        onValueChange = {},
                        readOnly = true,
                        isError = formState.roomError != null,
                        supportingText = formState.roomError?.let { err ->
                            { Text(text = err, fontSize = 11.sp) }
                        },
                        placeholder = {
                            Text(
                                text = "Кімната",
                                fontFamily = WixMadeforDisplay,
                                fontSize = 14.sp,
                                color = colors.textMuted
                            )
                        },
                        trailingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_arrow_down),
                                contentDescription = "Обрати кімнату",
                                tint = colors.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.brandPurple,
                            unfocusedBorderColor = colors.textMuted.copy(alpha = 0.25f),
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )

                    ExposedDropdownMenu(
                        expanded = isRoomDropdownExpanded,
                        onDismissRequest = { isRoomDropdownExpanded = false }
                    ) {
                        rooms.forEach { room ->
                            DropdownMenuItem(
                                text = { Text(text = room, fontFamily = WixMadeforDisplay, fontSize = 14.sp) },
                                onClick = {
                                    viewModel.updateForm(room = room)
                                    isRoomDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                ValidatedDeviceInputField(
                    value = formState.name,
                    onValueChange = { viewModel.updateForm(name = it) },
                    placeholder = "Назва пристрою",
                    errorText = formState.nameError
                )

                ValidatedDeviceInputField(
                    value = formState.brand,
                    onValueChange = { viewModel.updateForm(brand = it) },
                    placeholder = "Виробник, назва бренду"
                )

                ValidatedDeviceInputField(
                    value = formState.model,
                    onValueChange = { viewModel.updateForm(model = it) },
                    placeholder = "Модель пристрою"
                )

                ValidatedDeviceInputField(
                    value = formState.powerWatt,
                    onValueChange = { viewModel.updateForm(power = it) },
                    placeholder = "Номінальна потужність (Вт)",
                    helperText = "Наприклад: 150 для ТВ або 1200 для кондиціонера",
                    errorText = formState.powerError,
                    keyboardType = KeyboardType.Number
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Кнопка зі станом завантаження
                Button(
                    onClick = { viewModel.submitDevice(onSuccess = onBackClick) },
                    enabled = !formState.isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF141316)
                    )
                ) {
                    if (formState.isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = "Додати пристрій",
                            fontFamily = WixMadeforDisplay,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ValidatedDeviceInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    helperText: String? = null,
    errorText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    val colors = AppTheme.colors

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        isError = errorText != null,
        supportingText = when {
            errorText != null -> ({ Text(text = errorText, fontSize = 11.sp) })
            helperText != null -> ({ Text(text = helperText, fontSize = 11.sp, color = colors.textMuted) })
            else -> null
        },
        placeholder = {
            Text(
                text = placeholder,
                fontFamily = WixMadeforDisplay,
                fontSize = 14.sp,
                color = colors.textMuted
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(22.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.brandPurple,
            unfocusedBorderColor = colors.textMuted.copy(alpha = 0.25f),
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary
        ),
        modifier = Modifier.fillMaxWidth()
    )
}