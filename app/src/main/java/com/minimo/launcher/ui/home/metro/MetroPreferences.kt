package com.minimo.launcher.ui.home.metro

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Stores only the two sets the launcher design uses, without a database or DataStore. */
class MetroPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "metro_launcher",
        Context.MODE_PRIVATE
    )

    private val _homeApps = MutableStateFlow(readSet(HOME_APPS))
    val homeApps: StateFlow<Set<String>> = _homeApps.asStateFlow()

    private val _puzzleApps = MutableStateFlow(readPuzzleApps())
    val puzzleApps: StateFlow<Set<String>?> = _puzzleApps.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            HOME_APPS -> _homeApps.value = readSet(HOME_APPS)
            PUZZLE_APPS, PUZZLE_CONFIGURED -> _puzzleApps.value = readPuzzleApps()
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun setHomeApps(ids: Set<String>) {
        prefs.edit().apply {
            if (ids.isEmpty()) remove(HOME_APPS) else putStringSet(HOME_APPS, ids)
        }.apply()
    }

    fun setPuzzleApps(ids: Set<String>) {
        prefs.edit().apply {
            putStringSet(PUZZLE_APPS, ids)
            putBoolean(PUZZLE_CONFIGURED, true)
        }.apply()
    }

    private fun readSet(key: String): Set<String> =
        prefs.getStringSet(key, emptySet()) ?: emptySet()

    /** Null means every app needs the arithmetic gate. */
    private fun readPuzzleApps(): Set<String>? =
        if (prefs.getBoolean(PUZZLE_CONFIGURED, false)) readSet(PUZZLE_APPS) else null

    private companion object {
        const val HOME_APPS = "home_apps"
        const val PUZZLE_APPS = "puzzle_apps"
        const val PUZZLE_CONFIGURED = "puzzle_configured"
    }
}
