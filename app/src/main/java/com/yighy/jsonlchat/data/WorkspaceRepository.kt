package com.yighy.jsonlchat.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.yighy.jsonlchat.model.Channel
import com.yighy.jsonlchat.model.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/**
 * Single entry point for every read/write on the SAF workspace. All in-app
 * writers (chat screen, notification reply, monitor service) go through the
 * per-file mutex here, so the app never races against itself.
 */
class WorkspaceRepository(private val context: Context) {

    companion object {
        private const val TAG = "WorkspaceRepository"
        private const val CHANNEL_EXTENSION = ".jsonl"

        /**
         * Trimming rewrites the whole file, so it runs with slack instead of
         * on every message: appends stay O(1) until ~20% over the limit.
         */
        fun trimThreshold(limit: Int): Int = limit + maxOf(5, limit / 5)
    }

    data class ChannelEntry(
        val name: String,
        val documentUri: Uri,
        val lastModified: Long,
        val size: Long
    )

    private val mutexesLock = Any()
    private val fileMutexes = mutableMapOf<String, Mutex>()

    private fun mutexFor(uri: Uri): Mutex = synchronized(mutexesLock) {
        fileMutexes.getOrPut(uri.toString()) { Mutex() }
    }

    fun persistPermission(treeUri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }

    fun hasWorkspaceAccess(treeUri: Uri): Boolean {
        val hasGrant = context.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isReadPermission && it.isWritePermission
        }
        if (!hasGrant) return false
        return try {
            DocumentFile.fromTreeUri(context, treeUri)?.canRead() == true
        } catch (e: Exception) {
            false
        }
    }

    fun workspaceDisplayName(treeUri: Uri): String {
        return try {
            DocumentFile.fromTreeUri(context, treeUri)?.name
                ?: DocumentsContract.getTreeDocumentId(treeUri).substringAfterLast('/')
        } catch (e: Exception) {
            treeUri.lastPathSegment ?: treeUri.toString()
        }
    }

    suspend fun listChannelEntries(treeUri: Uri): List<ChannelEntry> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<ChannelEntry>()
        try {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    DocumentsContract.Document.COLUMN_SIZE
                ),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (!name.endsWith(CHANNEL_EXTENSION)) continue
                    entries.add(
                        ChannelEntry(
                            name = name.removeSuffix(CHANNEL_EXTENSION),
                            documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                            lastModified = if (cursor.isNull(3)) 0L else cursor.getLong(3),
                            size = if (cursor.isNull(4)) 0L else cursor.getLong(4)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list workspace children", e)
        }
        entries.sortedBy { it.name.lowercase() }
    }

    suspend fun loadChannels(treeUri: Uri): List<Channel> = withContext(Dispatchers.IO) {
        listChannelEntries(treeUri).map { entry ->
            val messages = readAndParse(entry.documentUri)
            Channel(
                name = entry.name,
                uri = entry.documentUri.toString(),
                messageCount = messages?.size ?: 0,
                lastMessage = messages?.lastOrNull(),
                lastModified = entry.lastModified
            )
        }
    }

    /**
     * Returns null when the file is unreadable or not valid JSON (e.g. a
     * partial write from an external app). Callers must keep their previous
     * state and retry later instead of treating this as an empty conversation.
     */
    suspend fun loadMessages(documentUri: Uri): List<Message>? = withContext(Dispatchers.IO) {
        readAndParse(documentUri)
    }

    suspend fun saveMessages(documentUri: Uri, messages: List<Message>, maxToKeep: Int? = null): Boolean =
        withContext(Dispatchers.IO) {
            mutexFor(documentUri).withLock {
                writeLocked(documentUri, messages, maxToKeep)
            }
        }

    /**
     * True JSONL append: one line written in "wa" mode, no read-modify-write.
     * The history limit is enforced lazily (see [trimThreshold]) so appends
     * stay cheap and the conflict window stays tiny.
     */
    suspend fun appendMessage(documentUri: Uri, message: Message, maxToKeep: Int? = null): Boolean =
        withContext(Dispatchers.IO) {
            mutexFor(documentUri).withLock {
                try {
                    val stream = context.contentResolver.openOutputStream(documentUri, "wa")
                        ?: return@withLock false
                    stream.bufferedWriter().use {
                        // The leading newline guards against a hand-edited file
                        // missing its trailing newline (a glued line would corrupt
                        // both messages); blank lines are ignored when parsing.
                        it.write("\n" + JsonHelper.serializeMessage(message) + "\n")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to append to $documentUri", e)
                    return@withLock false
                }

                if (maxToKeep != null) {
                    val current = readAndParse(documentUri)
                    if (current != null && current.size > trimThreshold(maxToKeep)) {
                        writeLocked(documentUri, current, maxToKeep)
                    }
                }
                true
            }
        }

    suspend fun createChannel(treeUri: Uri, name: String): Uri? = withContext(Dispatchers.IO) {
        try {
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            // octet-stream keeps providers from appending their own extension
            // on top of .jsonl; an empty file is a valid empty conversation.
            DocumentsContract.createDocument(
                context.contentResolver, parentUri, "application/octet-stream", "$name$CHANNEL_EXTENSION"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create channel '$name'", e)
            null
        }
    }

    private fun readAndParse(documentUri: Uri): List<Message>? {
        val text = try {
            context.contentResolver.openInputStream(documentUri)
                ?.bufferedReader()?.use { it.readText() }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read $documentUri: ${e.message}")
            null
        } ?: return null
        return JsonHelper.parseMessages(text)?.let { sanitize(it) }
    }

    private fun writeLocked(documentUri: Uri, messages: List<Message>, maxToKeep: Int?): Boolean {
        val trimmed = if (maxToKeep != null && messages.size > maxToKeep) {
            messages.takeLast(maxToKeep)
        } else {
            messages
        }
        return try {
            // "wt" truncates; plain "w" can leave stale bytes past the new
            // end on some providers, corrupting the JSON.
            val stream = context.contentResolver.openOutputStream(documentUri, "wt") ?: return false
            stream.bufferedWriter().use { it.write(JsonHelper.serializeMessages(trimmed)) }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write $documentUri", e)
            false
        }
    }

    private fun sanitize(messages: List<Message>): List<Message> {
        val unique = messages.distinctBy { it.id }
        val timestamps = unique.map { parseTimestamp(it.timestamp) }
        // Only reorder when every timestamp parses; otherwise trust file order.
        // sortedBy is stable, so equal timestamps keep their file order.
        return if (timestamps.isNotEmpty() && timestamps.all { it != null }) {
            unique.zip(timestamps).sortedBy { it.second }.map { it.first }
        } else {
            unique
        }
    }

    private fun parseTimestamp(timestamp: String): LocalDateTime? = try {
        LocalDateTime.parse(timestamp)
    } catch (e: Exception) {
        null
    }
}
