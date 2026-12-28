package com.yighy.jsonlchat.script

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.yighy.jsonlchat.model.ScriptFailure
import com.yighy.jsonlchat.model.ScriptFailure.Reason
import com.yighy.jsonlchat.model.ScriptKind
import kotlin.random.Random

/** One launch, carried through Termux and back so its result makes sense to a new process. */
data class ScriptRun(
    val kind: ScriptKind,
    val channelUri: String,
    val channelName: String,
    /** The last message of the conversation when the script was launched. */
    val lastMessageId: String? = null,
    val attempt: Int = 1
) {
    fun writeTo(intent: Intent): Intent = intent
        .putExtra("kind", kind.name)
        .putExtra("channelUri", channelUri)
        .putExtra("channelName", channelName)
        .putExtra("lastMessageId", lastMessageId)
        .putExtra("attempt", attempt)

    companion object {
        fun from(intent: Intent): ScriptRun? {
            return ScriptRun(
                kind = ScriptKind.entries.find { it.name == intent.getStringExtra("kind") } ?: return null,
                channelUri = intent.getStringExtra("channelUri") ?: return null,
                channelName = intent.getStringExtra("channelName") ?: return null,
                lastMessageId = intent.getStringExtra("lastMessageId"),
                attempt = intent.getIntExtra("attempt", 1)
            )
        }
    }
}

/**
 * Runs a command in Termux through its RUN_COMMAND service, without opening a terminal.
 *
 * The commands come from the app's own settings only. Nothing read from a conversation, from the
 * workspace or from a broadcast ever becomes part of one.
 *
 * See https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent
 */
class TermuxLauncher(private val context: Context) {

    fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Returns why the command could not be handed to Termux, or null when it was. */
    fun launch(command: String, run: ScriptRun): ScriptFailure? {
        if (!isInstalled()) return ScriptFailure(Reason.TERMUX_MISSING)
        if (!hasPermission()) return ScriptFailure(Reason.PERMISSION_DENIED)

        val intent = Intent("$PACKAGE.RUN_COMMAND")
            .setClassName(PACKAGE, "$PACKAGE.app.RunCommandService")
            .putExtra("$PACKAGE.RUN_COMMAND_PATH", "/data/data/$PACKAGE/files/usr/bin/bash")
            .putExtra("$PACKAGE.RUN_COMMAND_ARGUMENTS", arrayOf("-c", command))
            .putExtra("$PACKAGE.RUN_COMMAND_WORKDIR", "/data/data/$PACKAGE/files/home")
            .putExtra("$PACKAGE.RUN_COMMAND_BACKGROUND", true)
            .putExtra("$PACKAGE.RUN_COMMAND_COMMAND_LABEL", "JSONL Chat: ${run.channelName}")
            .putExtra("$PACKAGE.RUN_COMMAND_PENDING_INTENT", resultIntent(run))
        return try {
            // Allowed even when this app is in the background: Android's restriction applies to
            // services of apps targeting API 31 or later, and Termux targets 28.
            if (context.startForegroundService(intent) == null) {
                ScriptFailure(Reason.COULD_NOT_START)
            } else {
                null
            }
        } catch (e: SecurityException) {
            ScriptFailure(Reason.PERMISSION_DENIED)
        } catch (e: IllegalStateException) {
            ScriptFailure(Reason.COULD_NOT_START, e.message.orEmpty().take(200))
        }
    }

    // Mutable because Termux adds the result to it; it can only ever reach our own receiver.
    @SuppressLint("MutableImplicitPendingIntent")
    private fun resultIntent(run: ScriptRun): PendingIntent = PendingIntent.getBroadcast(
        context,
        Random.nextInt(),
        run.writeTo(Intent(context, ScriptResultReceiver::class.java)),
        PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE
    )

    companion object {
        const val PACKAGE = "com.termux"
        const val PERMISSION = "com.termux.permission.RUN_COMMAND"

        fun outcomeOf(result: Bundle): ScriptOutcome = ScriptOutcome(
            exitCode = if (result.containsKey("exitCode")) result.getInt("exitCode") else null,
            stdout = result.getString("stdout").orEmpty(),
            stderr = result.getString("stderr").orEmpty(),
            termuxError = result.getInt("err", ScriptOutcome.TERMUX_OK),
            termuxMessage = result.getString("errmsg").orEmpty()
        )
    }
}
