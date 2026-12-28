package com.yighy.jsonlchat.monitor

import com.yighy.jsonlchat.model.ChannelRecord
import com.yighy.jsonlchat.model.Message

/** Enough to recognise the end of a conversation without storing all of it. */
internal const val KNOWN_IDS = 100

/**
 * The messages that were not there last time. Only looks past the oldest known message, so
 * deleting the end of a file never makes its older messages look new.
 */
internal fun newMessages(known: List<String>, messages: List<Message>): List<Message> {
    val knownIds = known.toSet()
    val start = messages.indexOfFirst { it.id in knownIds }.coerceAtLeast(0)
    return messages.drop(start).filter { it.id !in knownIds }
}

internal fun knownIdsOf(messages: List<Message>): List<String> =
    messages.takeLast(KNOWN_IDS).map { it.id }

/** What the user has not seen: having written after a message counts as having read it. */
internal fun unreadMessages(record: ChannelRecord?, messages: List<Message>, me: String): List<Message> {
    if (record == null) return emptyList()
    val fromOthers = messages.takeLastWhile { it.user != me }
    val readIndex = fromOthers.indexOfFirst { it.id == record.readId }
    return when {
        readIndex >= 0 -> fromOthers.drop(readIndex + 1)
        // The marker was trimmed or deleted. ISO local timestamps sort as text.
        record.readAt != null -> fromOthers.filter { it.timestamp > record.readAt }
        else -> fromOthers
    }
}

internal fun ChannelRecord.readUpTo(message: Message?): ChannelRecord =
    if (message == null) this else copy(readId = message.id, readAt = message.timestamp)
