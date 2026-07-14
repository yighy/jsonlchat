package com.yighy.jsonlchat.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.data.SettingsRepository
import com.yighy.jsonlchat.data.WorkspaceRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * Foreground service that polls the SAF workspace for changes.
 *
 * The poll loop uses a plain coroutine delay (via [withTimeoutOrNull]), which
 * never wakes the CPU: when the device deep-sleeps the loop is simply frozen
 * until something else wakes it. The interval adapts to whether the app is in
 * the foreground, and screen-on / app-foreground events trigger an immediate
 * catch-up poll through [pokeSignal].
 */
class ChatMonitorService : Service() {
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var workspaceRepository: WorkspaceRepository

    private data class FileState(
        val lastModified: Long,
        val size: Long,
        val messageIds: Set<String>
    )

    // Keyed by document URI; entries for deleted files are dropped each poll,
    // so this stays bounded by the workspace contents.
    private val fileStates = mutableMapOf<String, FileState>()

    private val pokeSignal = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var isAppInForeground = false
    @Volatile private var isInstantPushEnabled = true
    private var pollJob: Job? = null

    private val foregroundObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            isAppInForeground = true
            pokeSignal.trySend(Unit)
        }

        override fun onStop(owner: LifecycleOwner) {
            isAppInForeground = false
        }
    }

    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            pokeSignal.trySend(Unit)
        }
    }

    // External writers (e.g. a Termux bot appending to a JSONL file) broadcast
    // ACTION_POKE right after writing so the change shows up immediately
    // instead of waiting for the next poll tick. Exported on purpose: the
    // sender is another app, and the worst a rogue broadcast can do is
    // trigger one extra poll.
    private val pokeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (isInstantPushEnabled) pokeSignal.trySend(Unit)
        }
    }

    companion object {
        private const val TAG = "ChatMonitorService"
        const val ACTION_POKE = "com.yighy.jsonlchat.POKE"
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as MainApplication
        settingsRepository = app.settingsRepository
        workspaceRepository = app.workspaceRepository

        NotificationHelper.createNotificationChannels(this)
        startForeground(NotificationHelper.SERVICE_NOTIFICATION_ID, NotificationHelper.buildServiceNotification(this))

        ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundObserver)
        ContextCompat.registerReceiver(
            this,
            screenOnReceiver,
            IntentFilter(Intent.ACTION_SCREEN_ON),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            pokeReceiver,
            IntentFilter(ACTION_POKE),
            ContextCompat.RECEIVER_EXPORTED
        )

        serviceScope.launch {
            settingsRepository.isInstantPushEnabled.collect { isInstantPushEnabled = it }
        }

        serviceScope.launch {
            combine(
                settingsRepository.workspaceUri,
                settingsRepository.isMonitoringEnabled
            ) { uri, isEnabled -> uri to isEnabled }
                .collect { (uriString, isEnabled) ->
                    pollJob?.cancel()
                    pollJob = null
                    if (uriString != null && isEnabled) {
                        pollJob = serviceScope.launch { pollLoop(Uri.parse(uriString)) }
                    } else {
                        stopSelf()
                    }
                }
        }
    }

    private suspend fun pollLoop(treeUri: Uri) {
        fileStates.clear()
        var initial = true
        while (currentCoroutineContext().isActive) {
            try {
                pollOnce(treeUri, initial)
                initial = false
            } catch (e: Exception) {
                Log.e(TAG, "Poll failed", e)
            }
            val seconds = if (isAppInForeground) {
                settingsRepository.pollForegroundSec.first()
            } else {
                settingsRepository.pollBackgroundSec.first()
            }
            // Sleep until the next tick, or earlier if poked (screen on,
            // app brought to foreground).
            withTimeoutOrNull(seconds.coerceAtLeast(1) * 1000L) { pokeSignal.receive() }
        }
    }

    private suspend fun pollOnce(treeUri: Uri, initial: Boolean) {
        val entries = workspaceRepository.listChannelEntries(treeUri)
        val defaultUser = settingsRepository.defaultUserName.first()
        val limit = settingsRepository.maxMessages.first()
        val openChannelUri = settingsRepository.currentOpenChannelUri.value
        var anyChange = false

        val presentUris = mutableSetOf<String>()
        for (entry in entries) {
            val key = entry.documentUri.toString()
            presentUris.add(key)
            val previous = fileStates[key]
            if (previous != null && previous.lastModified == entry.lastModified && previous.size == entry.size) {
                continue
            }

            // Corrupt or partially-written file: keep previous state and let
            // the next poll retry once the writer is done.
            val messages = workspaceRepository.loadMessages(entry.documentUri) ?: continue

            if (!initial) {
                anyChange = true
                val previousIds = previous?.messageIds ?: emptySet()
                val newMessages = messages.filter { it.id !in previousIds }
                for (msg in newMessages) {
                    if (msg.user != defaultUser && key != openChannelUri) {
                        NotificationHelper.showMessageNotification(
                            this, entry.name, key, msg.user, msg.message, key.hashCode()
                        )
                    }
                }
            }

            if (limit != null && messages.size > WorkspaceRepository.trimThreshold(limit)) {
                workspaceRepository.saveMessages(entry.documentUri, messages, limit)
            }

            fileStates[key] = FileState(entry.lastModified, entry.size, messages.mapTo(mutableSetOf()) { it.id })
        }

        val removedAny = fileStates.keys.retainAll(presentUris)
        if ((anyChange || removedAny) && !initial) {
            settingsRepository.notifyFileChanged()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(foregroundObserver)
        try {
            unregisterReceiver(screenOnReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Receiver already unregistered")
        }
        try {
            unregisterReceiver(pokeReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Poke receiver already unregistered")
        }
        serviceScope.cancel()
    }
}
