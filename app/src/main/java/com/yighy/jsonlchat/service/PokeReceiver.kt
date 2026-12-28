package com.yighy.jsonlchat.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yighy.jsonlchat.MainApplication
import kotlinx.coroutines.flow.first

/**
 * Wakes the app when a script has written a message.
 *
 * Exported on purpose, as the sender is another app. It therefore reads nothing from the intent
 * and only looks at the workspace again: any app may cause that, and none can choose what is
 * read, shown or run. Repeated broadcasts are merged by the watcher.
 */
class PokeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_POKE) return
        val app = context.applicationContext as MainApplication
        app.launchFrom(this) {
            if (app.settingsRepository.isInstantPushEnabled.first()) app.messageWatcher.scan()
        }
    }

    companion object {
        const val ACTION_POKE = "com.yighy.jsonlchat.POKE"
    }
}
