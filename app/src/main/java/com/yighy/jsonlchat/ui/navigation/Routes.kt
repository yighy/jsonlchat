package com.yighy.jsonlchat.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface Route {
    @Serializable
    data object Setup : Route

    @Serializable
    data object ChannelList : Route

    @Serializable
    data class Chat(val channelName: String, val channelUri: String) : Route

    @Serializable
    data object Settings : Route
}
