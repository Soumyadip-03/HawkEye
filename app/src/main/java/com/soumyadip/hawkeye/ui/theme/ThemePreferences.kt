package com.soumyadip.hawkeye.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

enum class AppTheme {
    DARK,
    LIGHT,
    SYSTEM;

    companion object {
        fun fromName(name: String?): AppTheme {
            return entries.find { it.name.equals(name, ignoreCase = true) } ?: DARK
        }
    }
}

class ThemePreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun getTheme(): AppTheme {
        val themeName = prefs.getString(KEY_THEME_MODE, AppTheme.DARK.name)
        return AppTheme.fromName(themeName)
    }

    fun saveTheme(theme: AppTheme) {
        prefs.edit { putString(KEY_THEME_MODE, theme.name) }
    }

    companion object {
        private const val PREFS_NAME = "hawkeye_theme_prefs"
        private const val KEY_THEME_MODE = "app_theme_mode"
    }
}
