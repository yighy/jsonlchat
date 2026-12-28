package com.yighy.jsonlchat.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yighy.jsonlchat.model.ScriptConfig
import com.yighy.jsonlchat.model.ScriptFailure
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    companion object {
        const val DEFAULT_POLL_FOREGROUND_SEC = 3
    }

    private val json = Json { ignoreUnknownKeys = true }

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
        val SCRIPTS = stringPreferencesKey("scripts")
        val SCRIPT_FAILURES = stringPreferencesKey("script_failures")
        val LAST_CHECK_AT = longPreferencesKey("last_check_at")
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

    /** The Termux commands of each conversation, keyed by the URI of its file. */
    val scripts: Flow<Map<String, ScriptConfig>> = context.dataStore.data.map { preferences ->
        decodeMap<ScriptConfig>(preferences[Keys.SCRIPTS])
    }.distinctUntilChanged()

    suspend fun scriptFor(channelUri: String): ScriptConfig =
        scripts.first()[channelUri] ?: ScriptConfig()

    /** Why the last script of a conversation gave nothing, until it is launched again. */
    val scriptFailures: Flow<Map<String, ScriptFailure>> = context.dataStore.data.map { preferences ->
        decodeMap<ScriptFailure>(preferences[Keys.SCRIPT_FAILURES])
    }.distinctUntilChanged()

    val lastCheckAt: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[Keys.LAST_CHECK_AT] ?: 0L
    }

    private inline fun <reified T> decodeMap(text: String?): Map<String, T> = try {
        text?.let { json.decodeFromString<Map<String, T>>(it) }.orEmpty()
    } catch (e: IllegalArgumentException) {
        emptyMap()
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

    suspend fun setScript(channelUri: String, script: ScriptConfig) {
        context.dataStore.edit { preferences ->
            val all = decodeMap<ScriptConfig>(preferences[Keys.SCRIPTS]) - channelUri
            preferences[Keys.SCRIPTS] = json.encodeToString(if (script.isEmpty) all else all + (channelUri to script))
        }
    }

    suspend fun setScriptFailure(channelUri: String, failure: ScriptFailure?) {
        context.dataStore.edit { preferences ->
            val all = decodeMap<ScriptFailure>(preferences[Keys.SCRIPT_FAILURES]) - channelUri
            preferences[Keys.SCRIPT_FAILURES] = json.encodeToString(if (failure == null) all else all + (channelUri to failure))
        }
    }

    suspend fun setLastCheckAt(time: Long) {
        context.dataStore.edit { preferences ->
            preferences[Keys.LAST_CHECK_AT] = time
        }
    }

    enum class ThemeConfig {
        LIGHT, DARK, SYSTEM
    }
}
