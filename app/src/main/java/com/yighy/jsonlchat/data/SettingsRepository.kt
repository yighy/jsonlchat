package com.yighy.jsonlchat.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.*

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    companion object {
        const val DEFAULT_POLL_FOREGROUND_SEC = 3
        const val DEFAULT_POLL_BACKGROUND_SEC = 30
    }

    private val _fileChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val fileChanges = _fileChanges.asSharedFlow()

    private val _currentOpenChannelUri = MutableStateFlow<String?>(null)
    val currentOpenChannelUri = _currentOpenChannelUri.asStateFlow()

    fun setCurrentOpenChannel(uri: String?) {
        _currentOpenChannelUri.value = uri
    }

    fun notifyFileChanged() {
        _fileChanges.tryEmit(Unit)
    }

    private object Keys {
        val WORKSPACE_URI = stringPreferencesKey("workspace_uri")
        val DEFAULT_USER_NAME = stringPreferencesKey("default_user_name")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val INSTANT_PUSH_ENABLED = booleanPreferencesKey("instant_push_enabled")
        val MAX_MESSAGES = intPreferencesKey("max_messages")
        val POLL_FOREGROUND_SEC = intPreferencesKey("poll_foreground_sec")
        val POLL_BACKGROUND_SEC = intPreferencesKey("poll_background_sec")
    }

    val workspaceUri: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[Keys.WORKSPACE_URI]
    }

    val defaultUserName: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[Keys.DEFAULT_USER_NAME] ?: "Guest"
    }

    val themePreference: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[Keys.THEME_PREFERENCE] ?: ThemeConfig.SYSTEM.name
    }

    val isMonitoringEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[Keys.MONITORING_ENABLED] ?: true
    }

    val isInstantPushEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[Keys.INSTANT_PUSH_ENABLED] ?: true
    }

    val maxMessages: Flow<Int?> = context.dataStore.data.map { preferences ->
        preferences[Keys.MAX_MESSAGES]
    }

    val pollForegroundSec: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[Keys.POLL_FOREGROUND_SEC] ?: DEFAULT_POLL_FOREGROUND_SEC
    }

    val pollBackgroundSec: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[Keys.POLL_BACKGROUND_SEC] ?: DEFAULT_POLL_BACKGROUND_SEC
    }

    suspend fun setWorkspaceUri(uri: String) {
        context.dataStore.edit { preferences ->
            preferences[Keys.WORKSPACE_URI] = uri
        }
    }

    suspend fun setDefaultUserName(name: String) {
        context.dataStore.edit { preferences ->
            preferences[Keys.DEFAULT_USER_NAME] = name
        }
    }

    suspend fun setThemePreference(theme: String) {
        context.dataStore.edit { preferences ->
            preferences[Keys.THEME_PREFERENCE] = theme
        }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[Keys.MONITORING_ENABLED] = enabled
        }
    }

    suspend fun setInstantPushEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[Keys.INSTANT_PUSH_ENABLED] = enabled
        }
    }

    suspend fun setMaxMessages(count: Int?) {
        context.dataStore.edit { preferences ->
            if (count == null) {
                preferences.remove(Keys.MAX_MESSAGES)
            } else {
                preferences[Keys.MAX_MESSAGES] = count
            }
        }
    }

    suspend fun setPollForegroundSec(seconds: Int) {
        context.dataStore.edit { preferences ->
            preferences[Keys.POLL_FOREGROUND_SEC] = seconds.coerceIn(1, 60)
        }
    }

    suspend fun setPollBackgroundSec(seconds: Int) {
        context.dataStore.edit { preferences ->
            preferences[Keys.POLL_BACKGROUND_SEC] = seconds.coerceIn(5, 600)
        }
    }

    enum class ThemeConfig {
        LIGHT, DARK, SYSTEM
    }
}
