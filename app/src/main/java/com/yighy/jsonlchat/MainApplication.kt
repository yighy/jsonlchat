package com.yighy.jsonlchat

import android.app.Application
import com.yighy.jsonlchat.data.SettingsRepository
import com.yighy.jsonlchat.data.WorkspaceRepository

class MainApplication : Application() {
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(this)
    }
    val workspaceRepository: WorkspaceRepository by lazy {
        WorkspaceRepository(this)
    }
}
