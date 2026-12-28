package com.yighy.jsonlchat.model

import kotlinx.serialization.Serializable

/** What the app already knows of one conversation file. */
@Serializable
data class ChannelRecord(
    val lastModified: Long = 0,
    val size: Long = -1,
    /** Ids of the latest messages already looked at, oldest first. */
    val knownIds: List<String> = emptyList(),
    /** The last message the user has seen in the chat. */
    val readId: String? = null,
    val readAt: String? = null
)

/**
 * Survives the process: a broadcast may wake the app from nothing, and it must then tell the
 * new messages from the old ones.
 */
@Serializable
data class MonitorState(
    val treeUri: String,
    val channels: Map<String, ChannelRecord> = emptyMap()
)
