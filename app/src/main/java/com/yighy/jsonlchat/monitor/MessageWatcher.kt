package com.yighy.jsonlchat.monitor

import android.content.Context
import android.net.Uri
import com.yighy.jsonlchat.data.SettingsRepository
import com.yighy.jsonlchat.data.WorkspaceRepository
import com.yighy.jsonlchat.model.Channel
import com.yighy.jsonlchat.model.ChannelRecord
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.model.MonitorState
import com.yighy.jsonlchat.service.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Looks at the workspace for new messages and notifies about them.
 *
 * Nothing stays running for this: a scan is triggered by the POKE broadcast, by the end of a
 * script, by the periodic work, and every few seconds while the app is on screen.
 */
class MessageWatcher(
    private val context: Context,
    private val settings: SettingsRepository,
    private val workspace: WorkspaceRepository,
    private val store: MonitorStore,
    private val isAppVisible: () -> Boolean
) {
    private val mutex = Mutex()
    private val scanQueued = AtomicBoolean(false)

    /**
     * Calls made while a scan is already waiting for its turn are dropped, as that scan will see
     * the same files: a flood of broadcasts costs no more than back-to-back scans.
     */
    suspend fun scan() {
        if (!scanQueued.compareAndSet(false, true)) return
        try {
            mutex.lock()
        } finally {
            scanQueued.set(false)
        }
        try {
            withContext(Dispatchers.IO) { scanLocked() }
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun scanLocked() {
        val treeUri = settings.workspaceUri.first() ?: return
        val me = settings.defaultUserName.first()
        val limit = settings.maxMessages.first()
        val notify = settings.isMonitoringEnabled.first()
        val before = store.load()?.takeIf { it.treeUri == treeUri }
        // null means the folder could not be listed: forgetting its files would lose what is read
        val entries = workspace.listChannelEntries(Uri.parse(treeUri)) ?: return

        val records = mutableMapOf<String, ChannelRecord>()
        var changed = false
        for (entry in entries) {
            val key = entry.documentUri.toString()
            val record = before?.channels?.get(key)
            if (record != null && record.lastModified == entry.lastModified && record.size == entry.size) {
                records[key] = record
                continue
            }
            // Unreadable or half-written: the next scan tries again
            val messages = workspace.loadMessages(entry.documentUri)
            if (messages == null) {
                record?.let { records[key] = it }
                continue
            }
            changed = true
            val updated = (record ?: ChannelRecord()).copy(
                lastModified = entry.lastModified,
                size = entry.size,
                knownIds = knownIdsOf(messages)
            )
            // On the very first look at a folder, what is already there is not news
            records[key] = if (before == null) updated.readUpTo(messages.lastOrNull()) else updated

            if (before != null && notify && !isChannelVisible(key)) {
                val news = newMessages(record?.knownIds.orEmpty(), messages).filter { it.user != me }
                NotificationHelper.showMessages(context, entry.name, key, news.takeLast(MAX_NOTIFIED))
            }
            if (limit != null && messages.size > WorkspaceRepository.trimThreshold(limit)) {
                workspace.saveMessages(entry.documentUri, messages, limit)
            }
        }
        val removed = before != null && before.channels.keys.any { it !in records }
        store.save(MonitorState(treeUri, records))
        if (changed || removed) settings.notifyFileChanged()
    }

    private fun isChannelVisible(uri: String) =
        isAppVisible() && settings.currentOpenChannelUri.value == uri

    /** Called with what the chat screen is showing. */
    suspend fun markRead(channelUri: String, messages: List<Message>) = withContext(Dispatchers.IO) {
        val last = messages.lastOrNull() ?: return@withContext
        mutex.withLock {
            val treeUri = settings.workspaceUri.first() ?: return@withLock
            val state = store.load()?.takeIf { it.treeUri == treeUri } ?: return@withLock
            val record = state.channels[channelUri] ?: ChannelRecord(knownIds = knownIdsOf(messages))
            store.save(state.copy(channels = state.channels + (channelUri to record.readUpTo(last))))
        }
    }

    /** The conversations, most recent first. */
    suspend fun loadChannels(): List<Channel> = withContext(Dispatchers.IO) {
        val treeUri = settings.workspaceUri.first() ?: return@withContext emptyList()
        val me = settings.defaultUserName.first()
        val records = mutex.withLock { store.load() }?.takeIf { it.treeUri == treeUri }?.channels.orEmpty()
        workspace.listChannelEntries(Uri.parse(treeUri)).orEmpty().map { entry ->
            val key = entry.documentUri.toString()
            val messages = workspace.loadMessages(entry.documentUri).orEmpty()
            Channel(
                name = entry.name,
                uri = key,
                lastMessage = messages.lastOrNull(),
                unread = unreadMessages(records[key], messages, me),
                lastModified = entry.lastModified
            )
        }.sortedWith(compareByDescending<Channel> { it.lastMessage?.timestamp.orEmpty() }.thenBy { it.name.lowercase() })
    }

    private companion object {
        const val MAX_NOTIFIED = 10
    }
}
