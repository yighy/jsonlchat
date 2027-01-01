package com.yighy.jsonlchat

import android.app.Application
import android.content.BroadcastReceiver
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.yighy.jsonlchat.data.SettingsRepository
import com.yighy.jsonlchat.data.WorkspaceRepository
import com.yighy.jsonlchat.monitor.MessageWatcher
import com.yighy.jsonlchat.monitor.MonitorStore
import com.yighy.jsonlchat.script.PeriodicWorker
import com.yighy.jsonlchat.script.ScriptRunner
import com.yighy.jsonlchat.script.TermuxLauncher
import com.yighy.jsonlchat.script.TypingMonitor
import com.yighy.jsonlchat.service.NotificationHelper
import com.yighy.jsonlchat.service.TypingReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class MainApplication : Application() {
    /** Confined to the main thread; the repositories move their file access off it. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settingsRepository by lazy { SettingsRepository(this) }
    val workspaceRepository by lazy { WorkspaceRepository(this) }
    val messageWatcher by lazy {
        MessageWatcher(
            this, settingsRepository, workspaceRepository,
            MonitorStore(File(noBackupFilesDir, "monitor.json")), ::isVisible
        )
    }
    val scriptRunner by lazy {
        ScriptRunner(
            this, settingsRepository, workspaceRepository, messageWatcher,
            TermuxLauncher(this), scope, ::isVisible
        )
    }

    val typingMonitor by lazy { TypingMonitor(scope) }

    private fun isVisible() =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            private var polling: Job? = null
            private val typingReceiver = TypingReceiver(typingMonitor)

            override fun onStart(owner: LifecycleOwner) {
                typingReceiver.register(this@MainApplication)
                polling = scope.launch {
                    while (isActive) {
                        messageWatcher.scan()
                        delay(POLL_MS)
                    }
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                polling?.cancel()
                unregisterReceiver(typingReceiver)
                typingMonitor.clear()
                scriptRunner.flush()
            }
        })

        scope.launch {
            combine(
                settingsRepository.workspaceUri,
                settingsRepository.isMonitoringEnabled,
                settingsRepository.scripts
            ) { workspace, monitoring, scripts ->
                workspace != null && (monitoring || scripts.values.any { !it.isEmpty })
            }.distinctUntilChanged().collect { PeriodicWorker.schedule(this@MainApplication, it) }
        }
    }

    /**
     * Keeps [receiver]'s broadcast open while [block] runs: without it the process may be killed
     * or frozen halfway. Android gives a receiver about ten seconds; past that the work goes on
     * for as long as the process lives.
     */
    fun launchFrom(receiver: BroadcastReceiver, block: suspend () -> Unit) {
        val result = receiver.goAsync()
        val job = scope.launch { block() }
        scope.launch {
            try {
                withTimeoutOrNull(RECEIVER_BUDGET_MS) { job.join() }
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        const val RECEIVER_BUDGET_MS = 9_000L

        // For writers that send no broadcast, such as a synced folder. Cheap: only the files
        // that have changed are read.
        const val POLL_MS = 3_000L
    }
}
