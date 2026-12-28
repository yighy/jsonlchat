package com.yighy.jsonlchat.model

data class Channel(
    val name: String,
    val uri: String,
    val lastMessage: Message?,
    /** Messages from others the user has not seen yet, oldest first. */
    val unread: List<Message>,
    val lastModified: Long
)
