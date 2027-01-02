package com.yighy.jsonlchat.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@Serializable
data class Message(
    val id: String,
    val user: String,
    val message: String,
    val timestamp: String,
    /** The id of the message it replies to, if it quotes one. */
    val replyTo: String? = null,
    /** What others think of it, one each at most. Written on lines of their own. */
    @Transient val reactions: List<Reaction> = emptyList()
)

/** An emoji put on the message whose id is [to]. A blank one takes back the previous one. */
@Serializable
data class Reaction(
    val id: String,
    val user: String,
    val reaction: String,
    val to: String,
    val timestamp: String
)

private val TimestampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

fun newMessage(user: String, text: String, replyTo: String? = null) = Message(
    id = UUID.randomUUID().toString(),
    user = user,
    message = text,
    timestamp = LocalDateTime.now().format(TimestampFormat),
    replyTo = replyTo
)

fun newReaction(user: String, reaction: String, to: String) = Reaction(
    id = UUID.randomUUID().toString(),
    user = user,
    reaction = reaction,
    to = to,
    timestamp = LocalDateTime.now().format(TimestampFormat)
)
