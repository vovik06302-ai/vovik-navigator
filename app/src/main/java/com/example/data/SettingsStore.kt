package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.navigatorDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "navigator_settings"
)

data class NavigatorSettings(
    val voiceAlertsEnabled: Boolean = true,
    val darkMapEnabled: Boolean = true,
    val showTrafficCars: Boolean = true,
    val autoSignScanEnabled: Boolean = false,
    val githubRepoSlug: String = "",
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val VOICE_ALERTS = booleanPreferencesKey("voice_alerts_enabled")
        val DARK_MAP = booleanPreferencesKey("dark_map_enabled")
        val SHOW_TRAFFIC_CARS = booleanPreferencesKey("show_traffic_cars")
        val AUTO_SIGN_SCAN = booleanPreferencesKey("auto_sign_scan_enabled")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
    }

    val settingsFlow: Flow<NavigatorSettings> = context.navigatorDataStore.data.map { prefs ->
        NavigatorSettings(
            voiceAlertsEnabled = prefs[Keys.VOICE_ALERTS] ?: true,
            darkMapEnabled = prefs[Keys.DARK_MAP] ?: true,
            showTrafficCars = prefs[Keys.SHOW_TRAFFIC_CARS] ?: true,
            autoSignScanEnabled = prefs[Keys.AUTO_SIGN_SCAN] ?: false,
            githubRepoSlug = prefs[Keys.GITHUB_REPO_SLUG].orEmpty(),
        )
    }

    suspend fun setVoiceAlerts(enabled: Boolean) {
        context.navigatorDataStore.edit { it[Keys.VOICE_ALERTS] = enabled }
    }

    suspend fun setDarkMap(enabled: Boolean) {
        context.navigatorDataStore.edit { it[Keys.DARK_MAP] = enabled }
    }

    suspend fun setShowTrafficCars(enabled: Boolean) {
        context.navigatorDataStore.edit { it[Keys.SHOW_TRAFFIC_CARS] = enabled }
    }

    suspend fun setAutoSignScan(enabled: Boolean) {
        context.navigatorDataStore.edit { it[Keys.AUTO_SIGN_SCAN] = enabled }
    }

    suspend fun setGitHubRepoSlug(slug: String) {
        context.navigatorDataStore.edit { it[Keys.GITHUB_REPO_SLUG] = slug.trim() }
    }
}
