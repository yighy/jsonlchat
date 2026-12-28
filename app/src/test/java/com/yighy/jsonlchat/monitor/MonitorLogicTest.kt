package com.yighy.jsonlchat.monitor

import com.yighy.jsonlchat.model.ChannelRecord
import com.yighy.jsonlchat.model.Message
import org.junit.Assert.assertEquals
import org.junit.Test

class MonitorLogicTest {
    private fun message(id: Int, user: String = "Bot") =
        Message("m$id", user, "text $id", "2026-01-01T10:%02d:%02d".format(id / 60, id % 60))

    private fun ids(messages: List<Message>) = messages.map { it.id }

    @Test
    fun onlyMessagesAfterTheKnownOnesAreNew() {
        val messages = (1..5).map { message(it) }
        assertEquals(listOf("m4", "m5"), ids(newMessages(listOf("m1", "m2", "m3"), messages)))
        assertEquals(emptyList<String>(), ids(newMessages(knownIdsOf(messages), messages)))
    }

    @Test
    fun everythingIsNewInAFileSeenForTheFirstTime() {
        assertEquals(listOf("m1", "m2"), ids(newMessages(emptyList(), listOf(message(1), message(2)))))
    }

    @Test
    fun oldMessagesPastTheMemoryAreNotNewWhenTheEndIsDeleted() {
        val messages = (1..KNOWN_IDS + 50).map { message(it) }
        val known = knownIdsOf(messages)
        assertEquals(KNOWN_IDS, known.size)
        assertEquals(emptyList<String>(), ids(newMessages(known, messages.dropLast(20))))
    }

    @Test
    fun aMessageInsertedAmongTheKnownOnesIsNew() {
        val messages = listOf(message(1), message(2), message(3))
        assertEquals(listOf("m2"), ids(newMessages(listOf("m1", "m3"), messages)))
    }

    @Test
    fun unreadStartsAfterTheReadMarker() {
        val messages = (1..4).map { message(it) }
        val record = ChannelRecord().readUpTo(messages[1])
        assertEquals(listOf("m3", "m4"), ids(unreadMessages(record, messages, "Me")))
        assertEquals(emptyList<String>(), ids(unreadMessages(record.readUpTo(messages[3]), messages, "Me")))
    }

    @Test
    fun havingAnsweredCountsAsHavingRead() {
        val messages = listOf(message(1), message(2, "Me"), message(3))
        assertEquals(listOf("m3"), ids(unreadMessages(ChannelRecord(), messages, "Me")))
        assertEquals(emptyList<String>(), ids(unreadMessages(ChannelRecord(), messages.take(2), "Me")))
    }

    @Test
    fun unreadFallsBackOnTimeWhenTheMarkerIsGone() {
        val messages = (1..4).map { message(it) }
        val record = ChannelRecord().readUpTo(messages[1])
        assertEquals(listOf("m3", "m4"), ids(unreadMessages(record, messages.drop(2), "Me")))
    }

    @Test
    fun nothingIsUnreadBeforeTheFirstLook() {
        assertEquals(emptyList<String>(), ids(unreadMessages(null, listOf(message(1)), "Me")))
    }
}
