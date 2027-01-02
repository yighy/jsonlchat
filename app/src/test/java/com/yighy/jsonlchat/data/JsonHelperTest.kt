package com.yighy.jsonlchat.data

import com.yighy.jsonlchat.model.newMessage
import com.yighy.jsonlchat.model.newReaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class JsonHelperTest {
    private val hello = newMessage("Me", "hello")
    private val answer = newMessage("Bot", "hi", replyTo = hello.id)

    private fun file(vararg lines: String) = JsonHelper.parseMessages(lines.joinToString("\n"))

    private fun reactionsOf(vararg lines: String) =
        file(JsonHelper.serializeMessage(hello), *lines)!!.single().reactions.map { it.user + it.reaction }

    private fun by(user: String, emoji: String) = JsonHelper.serializeReaction(newReaction(user, emoji, hello.id))

    @Test
    fun aReactionBelongsToItsMessage() {
        assertEquals(listOf("Bot👍", "Me😂"), reactionsOf(by("Bot", "👍"), by("Me", "😂")))
        // Even when written first, by another device
        assertEquals(listOf("Bot❤️"), file(by("Bot", "❤️"), JsonHelper.serializeMessage(hello))!!.single().reactions.map { it.user + it.reaction })
    }

    @Test
    fun theLastReactionOfEachOneCounts() {
        assertEquals(listOf("Me😂", "Bot😮"), reactionsOf(by("Bot", "👍"), by("Me", "😂"), by("Bot", "😮")))
        assertEquals(listOf("Me😂"), reactionsOf(by("Bot", "👍"), by("Me", "😂"), by("Bot", "")))
    }

    @Test
    fun whatIsNotAReactionIsSkipped() {
        assertEquals(emptyList<String>(), reactionsOf("{\"id\":\"1\",\"user\":\"Bot\",\"reaction\":\"👍\",\"timestamp\":\"\"}", "{", "[]"))
        assertEquals(emptyList<String>(), reactionsOf(JsonHelper.serializeReaction(newReaction("Bot", "👍", "gone"))))
        assertNull(file("not json"))
    }

    @Test
    fun rewritingKeepsReactionsAndReplies() {
        val messages = file(JsonHelper.serializeMessage(hello), by("Bot", "👍"), JsonHelper.serializeMessage(answer))!!
        assertEquals(hello.id, messages.last().replyTo)
        assertEquals(messages, JsonHelper.parseMessages(JsonHelper.serializeMessages(messages)))
        // Those of a deleted message go with it
        assertEquals(1, JsonHelper.serializeMessages(messages.takeLast(1)).trim().lines().size)
    }

    @Test
    fun aPlainMessageIsWrittenAsBefore() {
        val line = JsonHelper.serializeMessage(hello)
        assertFalse("reply" in line || "reaction" in line)
        assertEquals(
            "Alice: Hello!",
            file("{\"id\":\"1\",\"user\":\"Alice\",\"message\":\"Hello!\",\"timestamp\":\"2026-07-11T14:32:05\",\"more\":1}")!!
                .single().let { "${it.user}: ${it.message}" }
        )
    }
}
