package com.yighy.jsonlchat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yighy.jsonlchat.data.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = (application as MainApplication).settingsRepository
    private val workspaceRepository = (application as MainApplication).workspaceRepository

    val workspaceUri: StateFlow<String?> = settingsRepository.workspaceUri
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val defaultUserName: StateFlow<String> = settingsRepository.defaultUserName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Guest")

    val themePreference: StateFlow<String> = settingsRepository.themePreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsRepository.ThemeConfig.SYSTEM.name)

    val isMonitoringEnabled: StateFlow<Boolean> = settingsRepository.isMonitoringEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val isInstantPushEnabled: StateFlow<Boolean> = settingsRepository.isInstantPushEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val maxMessages: StateFlow<Int?> = settingsRepository.maxMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val pollForegroundSec: StateFlow<Int> = settingsRepository.pollForegroundSec
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsRepository.DEFAULT_POLL_FOREGROUND_SEC)

    val pollBackgroundSec: StateFlow<Int> = settingsRepository.pollBackgroundSec
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsRepository.DEFAULT_POLL_BACKGROUND_SEC)

    val fileChanges = settingsRepository.fileChanges

    fun setOpenedChannel(uri: String?) {
        settingsRepository.setCurrentOpenChannel(uri)
    }

    /** Persists the SAF grant then stores the tree URI as the workspace. */
    fun selectWorkspace(treeUri: Uri) {
        workspaceRepository.persistPermission(treeUri)
        viewModelScope.launch {
            settingsRepository.setWorkspaceUri(treeUri.toString())
        }
    }

    fun setDefaultUserName(name: String) {
        viewModelScope.launch {
            settingsRepository.setDefaultUserName(name)
        }
    }

    fun setThemePreference(theme: SettingsRepository.ThemeConfig) {
        viewModelScope.launch {
            settingsRepository.setThemePreference(theme.name)
        }
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setMonitoringEnabled(enabled)
        }
    }

    fun setInstantPushEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setInstantPushEnabled(enabled)
        }
    }

    fun setMaxMessages(count: Int?) {
        viewModelScope.launch {
            settingsRepository.setMaxMessages(count)
        }
    }

    fun setPollForegroundSec(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setPollForegroundSec(seconds)
        }
    }

    fun setPollBackgroundSec(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setPollBackgroundSec(seconds)
        }
    }
}
