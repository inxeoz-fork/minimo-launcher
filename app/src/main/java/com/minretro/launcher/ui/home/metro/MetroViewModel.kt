package com.minretro.launcher.ui.home.metro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private val cache = MetroIconCache(context)
    private val refreshMutex = Mutex()
    private var refreshJob: Job? = null
    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_PACKAGE_ADDED,
                Intent.ACTION_PACKAGE_REMOVED,
                Intent.ACTION_PACKAGE_REPLACED,
                Intent.ACTION_PACKAGE_CHANGED -> scheduleRefresh()
            }
        }
    }

    init {
        viewModelScope.launch {
            val cached = withContext(Dispatchers.Default) { cache.read() }
            if (cached.isNotEmpty()) publish(cached.map { it.toAppInfo() })
            refreshNow()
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

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            context,
            packageReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onCleared() {
        refreshJob?.cancel()
        context.unregisterReceiver(packageReceiver)
        super.onCleared()
    }

    private fun publish(apps: List<MetroAppInfo>) {
        val defaultsNeeded = !preferences.homeConfigured
        _state.update { current ->
            current.copy(
                initialLoaded = true,
                allApps = apps,
                filteredApps = apps.filteredBy(searchState.text.toString().trim())
            )
        }
        if (defaultsNeeded) {
            val defaults = DEFAULT_HOME_NAMES
                .mapNotNull { name -> apps.firstOrNull { it.name.equals(name, ignoreCase = true) } }
                .map { it.id }
                .toSet()
            if (defaults.isNotEmpty()) preferences.setHomeApps(defaults)
        }
    }

    private fun scheduleRefresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch { refreshNow() }
    }

    private suspend fun refreshNow() = refreshMutex.withLock {
        val installed = withContext(Dispatchers.Default) { loadInstalledApps() }
        val cached = withContext(Dispatchers.Default) { cache.read().associateBy { it.id } }
        val loader = MetroIconLoader()
        val entries = installed.map { item ->
            val old = cached[item.app.id]
            if (old != null && old.name == item.app.name && old.lastUpdate == item.lastUpdate) {
                old
            } else {
                val pixels = withContext(Dispatchers.Default) {
                    loader.loadPixels(context.packageManager, item.app)
                }
                CachedAppIcon(
                    id = item.app.id,
                    packageName = item.app.packageName,
                    activityName = item.app.activityName,
                    name = item.app.name,
                    lastUpdate = item.lastUpdate,
                    pixels = pixels
                )
            }
        }
        publish(entries.map { it.toAppInfo() })
        withContext(Dispatchers.Default) { cache.write(entries) }
    }

    private data class InstalledApp(val app: MetroAppInfo, val lastUpdate: Long)

    private fun loadInstalledApps(): List<InstalledApp> {
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .asSequence()
            .map { info ->
                val packageName = info.activityInfo.packageName
                val lastUpdate = try {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, 0).lastUpdateTime
                } catch (_: Exception) {
                    0L
                }
                InstalledApp(
                    app = MetroAppInfo(
                        packageName = packageName,
                        activityName = info.activityInfo.name,
                        name = info.loadLabel(packageManager).toString()
                    ),
                    lastUpdate = lastUpdate
                )
            }
            .distinctBy { it.app.packageName }
            .sortedBy { it.app.name.lowercase() }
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
