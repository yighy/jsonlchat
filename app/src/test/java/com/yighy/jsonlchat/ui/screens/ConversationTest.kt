package com.yighy.jsonlchat.ui.screens

import com.yighy.jsonlchat.model.Message
import org.junit.Assert.assertEquals
import org.junit.Test

class ConversationTest {
    private var next = 0
    private fun message(user: String, timestamp: String) = Message("m${next++}", user, "text", timestamp)

    /** One word per item: "day", or the sender with "(" where a run opens and ")" where it closes. */
    private fun outline(vararg messages: Message) = chatItemsOf(messages.toList()).joinToString(" ") {
        when (it) {
            is ChatItem.Day -> "day"
            is ChatItem.Bubble ->
                (if (it.opensRun) "(" else "") + it.message.user + (if (it.closesRun) ")" else "")
        }
    }

    @Test
    fun aBurstIsOneRun() = assertEquals(
        "day (Bot Bot Bot) (Me)",
        outline(
            message("Bot", "2026-01-01T10:00:00"), message("Bot", "2026-01-01T10:00:03"),
            message("Bot", "2026-01-01T10:00:07"), message("Me", "2026-01-01T10:01:00")
        )
    )

    @Test
    fun aLongSilenceStartsANewRun() = assertEquals(
        "day (Bot Bot) (Bot)",
        outline(
            message("Bot", "2026-01-01T10:00:00"), message("Bot", "2026-01-01T10:09:00"),
            message("Bot", "2026-01-01T12:00:00")
        )
    )

    @Test
    fun midnightSplitsABurst() = assertEquals(
        "day (Bot) day (Bot)",
        outline(message("Bot", "2026-01-01T23:59:58"), message("Bot", "2026-01-02T00:00:01"))
    )

    @Test
    fun anUnreadableTimeBreaksNothing() {
        assertEquals("(Bot Bot)", outline(message("Bot", "soon"), message("Bot", "")))
        assertEquals("", hourOf("soon"))
        assertEquals("09:05", hourOf("2026-01-01T09:05:59"))
        assertEquals("", outline())
    }
}
