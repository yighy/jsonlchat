package com.yighy.jsonlchat.model

import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@Serializable
data class Message(
    val id: String,
    val user: String,
    val message: String,
    val timestamp: String
)

private val TimestampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

fun newMessage(user: String, text: String) = Message(
    id = UUID.randomUUID().toString(),
    user = user,
    message = text,
    timestamp = LocalDateTime.now().format(TimestampFormat)
)
