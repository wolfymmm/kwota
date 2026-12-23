package com.example.smartresidentialcomplex

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.smartresidentialcomplex.data.auth.AuthSessionManager
import com.example.smartresidentialcomplex.data.auth.UserRole
import com.example.smartresidentialcomplex.data.settings.ThemeMode
import com.example.smartresidentialcomplex.data.settings.ThemePreferences
import com.example.smartresidentialcomplex.ui.components.AppDestination
import com.example.smartresidentialcomplex.ui.components.Navbar
import com.example.smartresidentialcomplex.ui.screens.*
import com.example.smartresidentialcomplex.ui.theme.AppBackground
import com.example.smartresidentialcomplex.ui.theme.AppTheme
import com.example.smartresidentialcomplex.ui.theme.SmartResidentialComplexTheme
import com.example.smartresidentialcomplex.ui.theme.WixMadeforDisplay
import com.example.smartresidentialcomplex.viewmodel.SmartHomeViewModel

// Маршрути навігації застосунку (Завдання 5, 9, 11)
object Routes {
    const val LOGIN = "login"
    const val ADMIN = "admin"
    const val HOME = "home"
    const val ENERGY = "energy"
    const val COMMUNITY = "community"
    const val PROFILE = "profile"
    const val ADD_DEVICE = "add_device"
    const val DEVICE_DETAILS = "device_details/{deviceId}"

    fun deviceDetails(deviceId: Int) = "device_details/$deviceId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ініціалізація менеджера JWT-сесії та перевірка збереженого токена ("Запам'ятати мене")
        AuthSessionManager.init(this)
        ThemePreferences.init(this)
        val initialStartDestination = when {
            !AuthSessionManager.isTokenValid() -> Routes.LOGIN
            AuthSessionManager.getDecodedRole() == UserRole.ADMIN -> Routes.ADMIN
            else -> Routes.HOME
        }

        enableEdgeToEdge()
        setContent {
            // Вибір теми зберігається між запусками (Завдання 26)
            val themeMode by ThemePreferences.mode.collectAsStateWithLifecycle()
            val isDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val setDarkTheme = { dark: Boolean ->
                ThemePreferences.setMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
            }

            // Іконки системних панелей мають бути видимими в обох темах
            LaunchedEffect(isDarkTheme) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDarkTheme
                    isAppearanceLightNavigationBars = !isDarkTheme
                }
            }

            SmartResidentialComplexTheme(darkTheme = isDarkTheme) {
                AppBackground {
                    val colors = AppTheme.colors
                    val navController = rememberNavController()
                    // Єдина ViewModel із Room Database для екранів мешканця квартири
                    val smartHomeViewModel: SmartHomeViewModel = viewModel()
                    val allDevices by smartHomeViewModel.devices.collectAsStateWithLifecycle()

                    // Відстежуємо поточний маршрут для синхронізації з Navbar
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route

                    val currentDestination: AppDestination? = when (currentRoute) {
                        Routes.HOME -> AppDestination.HOME
                        Routes.ENERGY -> AppDestination.ENERGY
                        Routes.COMMUNITY -> AppDestination.COMMUNITY
                        Routes.PROFILE -> AppDestination.PROFILE
                        else -> null
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        // Граф навігації Jetpack Navigation Compose
                        NavHost(
                            navController = navController,
                            startDestination = initialStartDestination,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // 1. Головний екран мешканця квартири (список приладів із Room)
                            composable(Routes.HOME) {
                                HomeScreen(
                                    viewModel = smartHomeViewModel,
                                    onNotificationClick = {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Нових сповіщень немає",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onAddDeviceClick = {
                                        navController.navigate(Routes.ADD_DEVICE)
                                    },
                                    onDeviceClick = { device ->
                                        navController.navigate(Routes.deviceDetails(device.id))
                                    }
                                )
                            }

                            // 2. Екран додавання нового пристрою з шаблонами та валідацією
                            composable(Routes.ADD_DEVICE) {
                                AddDeviceScreen(
                                    viewModel = smartHomeViewModel,
                                    onBackClick = {
                                        navController.popBackStack()
                                    }
                                )
                            }

                            // 3. Екран деталей пристрою з аргументом deviceId
                            composable(
                                route = Routes.DEVICE_DETAILS,
                                arguments = listOf(navArgument("deviceId") { type = NavType.IntType })
                            ) { backStackEntry ->
                                val deviceId = backStackEntry.arguments?.getInt("deviceId") ?: -1
                                val device = allDevices.find { it.id == deviceId }

                                if (device != null) {
                                    DeviceScreen(
                                        initialDeviceName = device.name,
                                        initialPowerCurrent = "${String.format("%.2f", device.powerWatt / 1000.0)} кВт зараз",
                                        onBackClick = { navController.popBackStack() },
                                        onDeleteClick = {
                                            smartHomeViewModel.deleteDevice(device)
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Пристрій '${device.name}' видалено",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            navController.popBackStack()
                                        }
                                    )
                                }
                            }

                            // 4. Екран моніторингу споживання мешканця квартири
                            composable(Routes.ENERGY) {
                                EnergyScreen(
                                    viewModel = smartHomeViewModel,
                                    onBackClick = {
                                        navController.navigate(Routes.HOME) {
                                            popUpTo(Routes.HOME) { inclusive = true }
                                        }
                                    }
                                )
                            }

                            // 5. Екран спільноти ЖК
                            composable(Routes.COMMUNITY) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Спільнота ЖК — скоро",
                                        fontFamily = WixMadeforDisplay,
                                        fontSize = 18.sp,
                                        color = colors.textPrimary
                                    )
                                }
                            }

                            // 6. Екран профілю мешканця квартири
                            composable(Routes.PROFILE) {
                                ProfileScreen(
                                    isDarkTheme = isDarkTheme,
                                    onThemeChanged = setDarkTheme,
                                    onLogoutClick = {
                                        AuthSessionManager.clearSession()
                                        navController.navigate(Routes.LOGIN) {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                )
                            }

                            // 7. Екран входу з JWT-авторизацією та маршрутизацією за роллю в токені (Завдання 11)
                            composable(Routes.LOGIN) {
                                LoginScreen(
                                    onAuthenticated = { role ->
                                        val targetRoute = if (role == UserRole.ADMIN) {
                                            Routes.ADMIN
                                        } else {
                                            Routes.HOME
                                        }
                                        navController.navigate(targetRoute) {
                                            popUpTo(Routes.LOGIN) { inclusive = true }
                                        }
                                    },
                                    onForgotPasswordClick = {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Інструкцію надіслано на пошту",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }

                            // 8. Автономний екран адміністратора ЖК (доступний за роллю ADMIN у JWT)
                            composable(Routes.ADMIN) {
                                ComplexAdminScreen(
                                    isDarkTheme = isDarkTheme,
                                    onToggleTheme = setDarkTheme,
                                    onLogoutClick = {
                                        AuthSessionManager.clearSession()
                                        navController.navigate(Routes.LOGIN) {
                                            popUpTo(Routes.ADMIN) { inclusive = true }
                                        }
                                    }
                                )
                            }
                        }

                        // Нижня підсвітка та Navbar показуються тільки на 4 головних вкладках мешканця
                        if (currentDestination != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(130.dp)
                                    .background(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                colors.glowStart,
                                                colors.glowEnd
                                            )
                                        )
                                    )
                            )

                            Navbar(
                                currentDestination = currentDestination,
                                onDestinationSelected = { destination ->
                                    val targetRoute = when (destination) {
                                        AppDestination.HOME -> Routes.HOME
                                        AppDestination.ENERGY -> Routes.ENERGY
                                        AppDestination.COMMUNITY -> Routes.COMMUNITY
                                        AppDestination.PROFILE -> Routes.PROFILE
                                    }
                                    navController.navigate(targetRoute) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 24.dp, vertical = 18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}