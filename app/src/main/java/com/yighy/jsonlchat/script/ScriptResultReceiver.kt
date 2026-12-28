package com.yighy.jsonlchat.script

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yighy.jsonlchat.MainApplication

/** Not exported: only the PendingIntent given to Termux reaches it. */
class ScriptResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val run = ScriptRun.from(intent) ?: return
        val result = intent.getBundleExtra("result") ?: return
        val app = context.applicationContext as MainApplication
        app.launchFrom(this) { app.scriptRunner.onResult(run, TermuxLauncher.outcomeOf(result)) }
    }
}
