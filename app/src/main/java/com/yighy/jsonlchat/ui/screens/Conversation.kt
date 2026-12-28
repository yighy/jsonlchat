package com.yighy.jsonlchat.ui.screens

import com.yighy.jsonlchat.model.Message
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** What the chat screen lists, oldest first. */
internal sealed interface ChatItem {
    val key: String

    data class Day(val date: LocalDate, override val key: String) : ChatItem

    /**
     * A message, with its place in the run of bubbles its sender wrote in a row: [opensRun] when
     * it is the first of them, [closesRun] when it is the last.
     */
    data class Bubble(val message: Message, val opensRun: Boolean, val closesRun: Boolean) : ChatItem {
        override val key get() = message.id
    }
}

/** A sender who writes again after that long starts a new run, with its own time. */
private val RUN_GAP = Duration.ofMinutes(10)

/** Gathers the bursts of each sender into runs, and marks the days. */
internal fun chatItemsOf(messages: List<Message>): List<ChatItem> {
    val items = mutableListOf<ChatItem>()
    var previous: Message? = null
    var previousTime: LocalDateTime? = null
    for (message in messages) {
        val time = parseTimestamp(message.timestamp)
        val newDay = time != null && time.toLocalDate() != previousTime?.toLocalDate()
        val paused = time != null && previousTime != null && Duration.between(previousTime, time) > RUN_GAP
        val opensRun = newDay || paused || previous?.user != message.user
        if (!opensRun) items[items.lastIndex] = (items.last() as ChatItem.Bubble).copy(closesRun = false)
        if (newDay) items += ChatItem.Day(time.toLocalDate(), "day_${message.id}")
        items += ChatItem.Bubble(message, opensRun, closesRun = true)
        previous = message
        previousTime = time ?: previousTime
    }
    return items
}

internal fun parseTimestamp(timestamp: String): LocalDateTime? = try {
    LocalDateTime.parse(timestamp)
} catch (e: DateTimeParseException) {
    null
}

private val HourFormat = DateTimeFormatter.ofPattern("HH:mm")

internal fun hourOf(timestamp: String): String = parseTimestamp(timestamp)?.format(HourFormat).orEmpty()
