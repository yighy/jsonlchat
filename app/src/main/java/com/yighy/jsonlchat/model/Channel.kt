package com.yighy.jsonlchat.model

data class Channel(
    val name: String,
    val uri: String,
    val messageCount: Int,
    val lastMessage: Message?,
    val lastModified: Long
)
