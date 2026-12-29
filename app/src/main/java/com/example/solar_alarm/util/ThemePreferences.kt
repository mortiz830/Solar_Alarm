package com.example.solar_alarm.util

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit

object ThemePreferences {
    private const val PREFS_NAME = "solar_alarm_theme_prefs"
    private const val KEY_NIGHT_MODE = "night_mode"

    fun getSavedNightMode(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    fun setNightMode(context: Context, nightMode: Int) {
        val validMode = when (nightMode) {
            AppCompatDelegate.MODE_NIGHT_NO,
            AppCompatDelegate.MODE_NIGHT_YES,
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM -> nightMode
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putInt(KEY_NIGHT_MODE, validMode)
        }
        AppCompatDelegate.setDefaultNightMode(validMode)
    }

    fun applySavedTheme(context: Context) {
        AppCompatDelegate.setDefaultNightMode(getSavedNightMode(context))
    }

    fun isNightModeActive(context: Context): Boolean {
        val uiModeNight = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiModeNight == Configuration.UI_MODE_NIGHT_YES
    }
}
