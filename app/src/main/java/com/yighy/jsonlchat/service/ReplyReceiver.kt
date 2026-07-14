package com.yighy.jsonlchat.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.RemoteInput
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.model.Message
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

class ReplyReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ReplyReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val remoteInput = RemoteInput.getResultsFromIntent(intent)
        val replyText = remoteInput?.getCharSequence(NotificationHelper.REMOTE_INPUT_RESULT_KEY)?.toString()
        val channelUri = intent.getStringExtra("channelUri")

        if (replyText == null || channelUri == null) return

        val app = context.applicationContext as MainApplication
        val settingsRepository = app.settingsRepository
        val workspaceRepository = app.workspaceRepository

        // Keep the broadcast alive until the write completes; without
        // goAsync() the process can be killed mid-write and the reply lost.
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val defaultUser = settingsRepository.defaultUserName.first()
                val limit = settingsRepository.maxMessages.first()

                val newMessage = Message(
                    id = UUID.randomUUID().toString(),
                    user = defaultUser,
                    message = replyText,
                    timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
                )
                val saved = workspaceRepository.appendMessage(Uri.parse(channelUri), newMessage, limit)
                if (saved) {
                    settingsRepository.notifyFileChanged()
                    val notificationManager =
                        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val notificationId = channelUri.hashCode()
                    notificationManager.cancel(notificationId)
                    NotificationHelper.clearMessageHistory(notificationId)
                } else {
                    Log.e(TAG, "Reply not saved: channel file is unreadable or corrupt")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
