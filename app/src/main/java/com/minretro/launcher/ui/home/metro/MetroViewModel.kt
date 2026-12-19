package com.minretro.launcher.ui.home.metro

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DEFAULT_HOME_NAMES = listOf("Phone", "Messages", "Maps", "Camera", "Clock")

data class MetroState(
    val initialLoaded: Boolean = false,
    val allApps: List<MetroAppInfo> = emptyList(),
    val filteredApps: List<MetroAppInfo> = emptyList(),
    val homeAppIds: Set<String> = emptySet(),
    val puzzleAppIds: Set<String>? = null
) {
    val homeApps: List<MetroAppInfo>
        get() = allApps.filter { it.id in homeAppIds }
}

/** Only the data the launcher design needs: installed apps and the two saved app sets. */
class MetroViewModel(
    private val context: Context,
    private val preferences: MetroPreferences
) : ViewModel() {
    private val _state = MutableStateFlow(MetroState())
    val state: StateFlow<MetroState> = _state
    val searchState = TextFieldState()

    init {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.Default) { loadApps() }
            _state.update { it.copy(initialLoaded = true, allApps = apps, filteredApps = apps) }
            if (!preferences.homeConfigured) {
                val defaults = DEFAULT_HOME_NAMES
                    .mapNotNull { name -> apps.firstOrNull { it.name.equals(name, ignoreCase = true) } }
                    .map { it.id }
                    .toSet()
                if (defaults.isNotEmpty()) {
                    preferences.setHomeApps(defaults)
                    _state.update { it.copy(homeAppIds = defaults) }
                }
            }
            val loader = MetroIconLoader()
            val iconApps = withContext(Dispatchers.Default) {
                apps.map { app -> app.copy(icon = loader.load(context.packageManager, app)) }
            }
            _state.update { current ->
                val filtered = iconApps.filteredBy(searchState.text.toString().trim())
                current.copy(allApps = iconApps, filteredApps = filtered)
            }
        }

        viewModelScope.launch {
            snapshotFlow { searchState.text.toString().trim() }.collect { query ->
                _state.update { current ->
                    current.copy(filteredApps = current.allApps.filteredBy(query))
                }
            }
        }

        viewModelScope.launch {
            preferences.homeApps.collect { ids ->
                _state.update { it.copy(homeAppIds = ids) }
            }
        }

        viewModelScope.launch {
            preferences.puzzleApps.collect { ids ->
                _state.update { it.copy(puzzleAppIds = ids) }
            }
        }
    }

    private fun loadApps(): List<MetroAppInfo> {
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .asSequence()
            .map { info ->
                MetroAppInfo(
                    packageName = info.activityInfo.packageName,
                    activityName = info.activityInfo.name,
                    name = info.loadLabel(packageManager).toString()
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }
            .toList()
    }

    private fun List<MetroAppInfo>.filteredBy(query: String): List<MetroAppInfo> =
        if (query.isEmpty()) this else filter { it.name.contains(query, ignoreCase = true) }

    fun toggleHome(app: MetroAppInfo) {
        val current = _state.value.homeAppIds
        val updated = if (app.id in current) current - app.id else current + app.id
        preferences.setHomeApps(updated)
    }

    fun togglePuzzle(app: MetroAppInfo) {
        val state = _state.value
        val current = state.puzzleAppIds ?: state.allApps.map { it.id }.toSet()
        val updated = if (app.id in current) current - app.id else current + app.id
        preferences.setPuzzleApps(updated)
    }

    fun launch(app: MetroAppInfo) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(app.packageName, app.activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // A removed or disabled app must not close the launcher.
        }
    }

    companion object {
        fun factory(context: Context) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = context.applicationContext
                return MetroViewModel(appContext, MetroPreferences(appContext)) as T
            }
        }
    }
}
