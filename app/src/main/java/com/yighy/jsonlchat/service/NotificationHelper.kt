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

object NotificationHelper {
    const val SERVICE_CHANNEL_ID = "chat_monitor_service"
    const val MESSAGE_CHANNEL_ID = "new_messages"
    const val SERVICE_NOTIFICATION_ID = 1
    const val REMOTE_INPUT_RESULT_KEY = "reply_text"

    // Keep track of MessagingStyle per channel to show history
    private val activeMessagingStyles = mutableMapOf<Int, NotificationCompat.MessagingStyle>()

    fun createNotificationChannels(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        val serviceChannel = NotificationChannel(
            SERVICE_CHANNEL_ID,
            "Chat Monitor Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Channel for background chat monitoring service"
        }

        val messageChannel = NotificationChannel(
            MESSAGE_CHANNEL_ID,
            "New Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Channel for incoming chat messages"
        }

        notificationManager.createNotificationChannel(serviceChannel)
        notificationManager.createNotificationChannel(messageChannel)
    }

    fun buildServiceNotification(context: Context) = NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
        .setContentTitle("JSONL Chat is active")
        .setContentText("Monitoring your workspace for updates.")
        .setSmallIcon(android.R.drawable.stat_notify_chat)
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .build()

    fun showMessageNotification(
        context: Context,
        channelName: String,
        channelUri: String,
        sender: String,
        message: String,
        notificationId: Int
    ) {
        val userPerson = Person.Builder()
            .setName("You")
            .build()

        val senderPerson = Person.Builder()
            .setName(sender)
            .build()

        // Get or create MessagingStyle for this channel
        val messagingStyle = activeMessagingStyles.getOrPut(notificationId) {
            NotificationCompat.MessagingStyle(userPerson)
                .setConversationTitle(channelName)
                .setGroupConversation(true)
        }

        // Add the new message to history
        messagingStyle.addMessage(message, System.currentTimeMillis(), senderPerson)

        val replyIntent = Intent(context, ReplyReceiver::class.java).apply {
            putExtra("channelUri", channelUri)
            putExtra("channelName", channelName)
        }
        
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val remoteInput = RemoteInput.Builder(REMOTE_INPUT_RESULT_KEY).run {
            setLabel("Reply to $sender...")
            build()
        }

        val action = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Reply",
            replyPendingIntent
        ).addRemoteInput(remoteInput).build()

        val mainIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("channelPath", channelUri)
            putExtra("channelName", channelName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            notificationId, // Unique ID for PendingIntent
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, MESSAGE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setStyle(messagingStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(mainPendingIntent)
            .addAction(action)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(notificationId, builder.build())
    }

    /**
     * Call this when the user replies or the conversation is seen to clear history
     */
    fun clearMessageHistory(notificationId: Int) {
        activeMessagingStyles.remove(notificationId)
    }

    fun dismissNotification(context: Context, notificationId: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(notificationId)
        clearMessageHistory(notificationId)
    }
}
