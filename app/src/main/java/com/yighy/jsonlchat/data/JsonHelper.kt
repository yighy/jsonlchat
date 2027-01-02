package com.yighy.jsonlchat.data

import android.util.Log
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.model.Reaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Conversations are JSONL (JSON Lines): one object per line, a message or a reaction to one.
 * Damage is line-local — a truncated or invalid line only loses that
 * message, never the whole conversation.
 */
object JsonHelper {
    private const val TAG = "JsonHelper"

    // No prettyPrint: each message must serialize to a single line.
    private val json = Json {
        ignoreUnknownKeys = true
    }

    /** Either kind of line. A reaction has no message, so that what does not know of them skips it. */
    @Serializable
    private data class Line(
        val id: String,
        val user: String,
        val timestamp: String,
        val message: String? = null,
        val replyTo: String? = null,
        val reaction: String? = null,
        val to: String? = null
    )

    /**
     * Parses JSONL content into messages, each with its reactions. Invalid lines
     * are skipped (partial writes damage one line, not the file). Returns null
     * when non-blank content yields no valid line at all — the file is foreign
     * or fully corrupt, and callers must not treat it as an empty conversation.
     */
    fun parseMessages(text: String): List<Message>? {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()

        val messages = mutableListOf<Message>()
        val reactions = mutableMapOf<String, List<Reaction>>()
        for (line in lines) {
            val read = try {
                json.decodeFromString<Line>(line)
            } catch (e: Exception) {
                Log.w(TAG, "Skipping invalid JSONL line: ${e.message}")
                continue
            }
            if (read.message != null) {
                messages += Message(read.id, read.user, read.message, read.timestamp, read.replyTo)
            } else if (read.reaction != null && read.to != null) {
                val reaction = Reaction(read.id, read.user, read.reaction.trim().take(MAX_REACTION), read.to, read.timestamp)
                // The last word of each one counts
                reactions[read.to] = reactions[read.to].orEmpty().filter { it.user != read.user } +
                    listOf(reaction).filter { it.reaction.isNotEmpty() }
            }
        }
        if (messages.isEmpty() && reactions.isEmpty()) return null
        return messages.map { it.copy(reactions = reactions[it.id].orEmpty()) }
    }

    /** With the reactions to each message right after it. */
    fun serializeMessages(messages: List<Message>): String =
        messages.joinToString(separator = "\n", postfix = "\n") { message ->
            (listOf(serializeMessage(message)) + message.reactions.map { serializeReaction(it) }).joinToString("\n")
        }

    fun serializeMessage(message: Message): String = json.encodeToString(message)

    fun serializeReaction(reaction: Reaction): String = json.encodeToString(reaction)

    /** Long enough for any emoji, some being made of many characters. */
    private const val MAX_REACTION = 24
}
