package com.yighy.jsonlchat.data

import android.util.Log
import com.yighy.jsonlchat.model.Message
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Conversations are JSONL (JSON Lines): one message object per line.
 * Damage is line-local — a truncated or invalid line only loses that
 * message, never the whole conversation.
 */
object JsonHelper {
    private const val TAG = "JsonHelper"

    // No prettyPrint: each message must serialize to a single line.
    private val json = Json {
        ignoreUnknownKeys = true
    }

    /**
     * Parses JSONL content. Invalid lines are skipped (partial writes damage
     * one line, not the file). Returns null when non-blank content yields no
     * valid message at all — the file is foreign or fully corrupt, and
     * callers must not treat it as an empty conversation.
     */
    fun parseMessages(text: String): List<Message>? {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()

        val messages = lines.mapNotNull { line ->
            try {
                json.decodeFromString<Message>(line)
            } catch (e: Exception) {
                Log.w(TAG, "Skipping invalid JSONL line: ${e.message}")
                null
            }
        }
        return messages.ifEmpty { null }
    }

    fun serializeMessages(messages: List<Message>): String =
        messages.joinToString(separator = "\n", postfix = "\n") { json.encodeToString(it) }

    fun serializeMessage(message: Message): String = json.encodeToString(message)
}
