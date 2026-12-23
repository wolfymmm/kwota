package com.example.smartresidentialcomplex.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("Системна"),
    LIGHT("Світла"),
    DARK("Темна")
}

/** Збережений вибір теми (Завдання 26): відновлюється після перезапуску застосунку. */
object ThemePreferences {
    private const val PREFS_NAME = "kwota_ui_prefs"
    private const val KEY_THEME = "theme_mode"

    private var prefs: SharedPreferences? = null
    private val _mode = MutableStateFlow(ThemeMode.LIGHT)
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun init(context: Context) {
        val stored = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .also { prefs = it }
            .getString(KEY_THEME, null)
        _mode.value = ThemeMode.entries.find { it.name == stored } ?: ThemeMode.LIGHT
    }

    fun setMode(mode: ThemeMode) {
        _mode.value = mode
        prefs?.edit()?.putString(KEY_THEME, mode.name)?.apply()
    }
}
