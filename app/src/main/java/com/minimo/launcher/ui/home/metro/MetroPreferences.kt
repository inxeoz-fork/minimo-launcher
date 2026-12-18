package com.minimo.launcher.ui.home.metro

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.metroDataStore: DataStore<Preferences> by preferencesDataStore(name = "metro_launcher")

private val HOME_APPS = stringSetPreferencesKey("home_apps")
private val PUZZLE_APPS = stringSetPreferencesKey("puzzle_apps")
private val PUZZLE_CONFIGURED = booleanPreferencesKey("puzzle_configured")

/** Stores only the two sets the launcher design uses. */
class MetroPreferences(private val dataStore: DataStore<Preferences>) {
    val homeApps: Flow<Set<String>> = dataStore.data.map { it[HOME_APPS] ?: emptySet() }

    /** Null means every app needs the arithmetic gate. */
    val puzzleApps: Flow<Set<String>?> = dataStore.data.map { prefs ->
        if (prefs[PUZZLE_CONFIGURED] == true) prefs[PUZZLE_APPS] ?: emptySet() else null
    }

    suspend fun setHomeApps(ids: Set<String>) {
        dataStore.edit { prefs ->
            if (ids.isEmpty()) prefs.remove(HOME_APPS) else prefs[HOME_APPS] = ids
        }
    }

    suspend fun setPuzzleApps(ids: Set<String>) {
        dataStore.edit { prefs ->
            prefs[PUZZLE_APPS] = ids
            prefs[PUZZLE_CONFIGURED] = true
        }
    }
}
