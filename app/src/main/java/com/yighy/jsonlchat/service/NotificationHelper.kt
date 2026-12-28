package com.yighy.jsonlchat.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import com.yighy.jsonlchat.MainActivity
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.model.ScriptFailure
import com.yighy.jsonlchat.ui.components.describe

object NotificationHelper {
    const val REMOTE_INPUT_RESULT_KEY = "reply_text"
    private const val MESSAGE_CHANNEL_ID = "new_messages"
    private const val FAILURE_CHANNEL_ID = "script_failures"

    /** Channel of the foreground service the app had until 0.5.0. */
    private const val OLD_SERVICE_CHANNEL_ID = "chat_monitor_service"

    private const val FAILURE_TAG = "failure"

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun createChannels(context: Context) {
        manager(context).apply {
            createNotificationChannel(
                NotificationChannel(
                    MESSAGE_CHANNEL_ID,
                    context.getString(R.string.notification_channel_messages),
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
            createNotificationChannel(
                NotificationChannel(
                    FAILURE_CHANNEL_ID,
                    context.getString(R.string.notification_channel_failures),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
            deleteNotificationChannel(OLD_SERVICE_CHANNEL_ID)
        }
    }

    fun showMessages(context: Context, channelName: String, channelUri: String, messages: List<Message>) {
        if (messages.isEmpty()) return
        val id = channelUri.hashCode()
        // Taken from the notification on screen rather than from memory: the process may have
        // been stopped since the previous message.
        val style = manager(context).activeNotifications
            .firstOrNull { it.id == id && it.tag == null }
            ?.let { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it.notification) }
            ?: NotificationCompat.MessagingStyle(
                Person.Builder().setName(context.getString(R.string.you)).build()
            ).setConversationTitle(channelName).setGroupConversation(true)
        for (message in messages) {
            style.addMessage(
                message.message,
                System.currentTimeMillis(),
                Person.Builder().setName(message.user).build()
            )
        }

        val replyIntent = PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, ReplyReceiver::class.java)
                .putExtra("channelUri", channelUri)
                .putExtra("channelName", channelName),
            // Mutable: the system adds the typed text to it
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val reply = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            context.getString(R.string.notification_reply),
            replyIntent
        ).addRemoteInput(
            RemoteInput.Builder(REMOTE_INPUT_RESULT_KEY)
                .setLabel(context.getString(R.string.message_placeholder))
                .build()
        ).build()

        val notification = NotificationCompat.Builder(context, MESSAGE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openChat(context, channelName, channelUri))
            .addAction(reply)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()
        manager(context).notify(id, notification)
    }

    /** Tells that a message got no answer, when the user is not there to see it in the chat. */
    fun showFailure(context: Context, channelName: String, channelUri: String, failure: ScriptFailure) {
        val text = failure.describe(context)
        val notification = NotificationCompat.Builder(context, FAILURE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.failure_notification_title, channelName))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openChat(context, channelName, channelUri))
            .build()
        manager(context).notify(FAILURE_TAG, channelUri.hashCode(), notification)
    }

    private fun openChat(context: Context, channelName: String, channelUri: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            channelUri.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra("channelPath", channelUri)
                .putExtra("channelName", channelName)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Removes what is shown about a conversation, once it is open or answered. */
    fun dismiss(context: Context, channelUri: String) {
        manager(context).cancel(channelUri.hashCode())
        manager(context).cancel(FAILURE_TAG, channelUri.hashCode())
    }
}
