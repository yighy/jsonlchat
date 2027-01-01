package com.yighy.jsonlchat.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.yighy.jsonlchat.script.TypingMonitor

/**
 * Hears a script say who is about to write.
 *
 * Registered only while the app is on screen, so that it never wakes the app. Open to other apps,
 * as the sender is one: all they can do is have a name shown as writing for a moment.
 */
class TypingReceiver(private val monitor: TypingMonitor) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TYPING) return
        // Extras that cannot be read are those of a broken or hostile sender
        runCatching { intent.getStringExtra(EXTRA_CONVERSATION) to intent.getStringExtra(EXTRA_USER) }
            .onSuccess { (conversation, user) -> monitor.announce(conversation, user) }
    }

    fun register(context: Context) {
        ContextCompat.registerReceiver(
            context, this, IntentFilter(ACTION_TYPING), ContextCompat.RECEIVER_EXPORTED
        )
    }

    companion object {
        const val ACTION_TYPING = "com.yighy.jsonlchat.TYPING"
        const val EXTRA_CONVERSATION = "conversation"
        const val EXTRA_USER = "user"
    }
}
