package com.yighy.jsonlchat.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.RemoteInput
import com.yighy.jsonlchat.MainApplication
import com.yighy.jsonlchat.model.newMessage
import kotlinx.coroutines.flow.first

/** Saves an answer typed in a notification. */
class ReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(NotificationHelper.REMOTE_INPUT_RESULT_KEY)?.toString() ?: return
        val channelUri = intent.getStringExtra("channelUri") ?: return
        val channelName = intent.getStringExtra("channelName") ?: return

        val app = context.applicationContext as MainApplication
        val settings = app.settingsRepository
        app.launchFrom(this) {
            val message = newMessage(settings.defaultUserName.first(), text)
            if (app.workspaceRepository.appendMessage(Uri.parse(channelUri), message, settings.maxMessages.first())) {
                settings.notifyFileChanged()
                NotificationHelper.dismiss(context, channelUri)
                // Waited for, so that the process is not frozen before the script is launched
                app.scriptRunner.onMessageSent(channelUri, channelName).join()
            } else {
                Log.e("ReplyReceiver", "Reply not saved: the conversation file is unreadable")
            }
        }
    }
}
