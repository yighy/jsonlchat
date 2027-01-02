package com.yighy.jsonlchat.script

import android.content.Context
import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.yighy.jsonlchat.data.SettingsRepository
import com.yighy.jsonlchat.data.WorkspaceRepository
import com.yighy.jsonlchat.model.ScriptFailure
import com.yighy.jsonlchat.model.ScriptFailure.Reason
import com.yighy.jsonlchat.model.ScriptKind
import com.yighy.jsonlchat.monitor.MessageWatcher
import com.yighy.jsonlchat.service.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Launches the scripts tied to conversations and follows them until they have answered.
 *
 * Everything here runs on [scope], which is confined to the main thread, so the state needs no
 * lock.
 */
class ScriptRunner(
    private val context: Context,
    private val settings: SettingsRepository,
    private val workspace: WorkspaceRepository,
    private val watcher: MessageWatcher,
    val launcher: TermuxLauncher,
    private val scope: CoroutineScope,
    private val isAppVisible: () -> Boolean
) {
    private class Pending(val channelName: String, val firstAt: Long, var launchAt: Long) {
        lateinit var job: Job
    }

    private val pending = mutableMapOf<String, Pending>()

    private val _answering = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** Conversations whose script is preparing an answer, with the time it was launched. */
    val answering = _answering.asStateFlow()

    private val _testResult = MutableStateFlow<TestResult?>(null)

    /** Outcome of the last [test], null while there is none. */
    val testResult = _testResult.asStateFlow()

    data class TestResult(val failure: ScriptFailure?)

    /**
     * To call once a message of the user is in the file. The script is launched after a short
     * silence, as people write in bursts. The returned job ends when it has been launched.
     */
    fun onMessageSent(channelUri: String, channelName: String): Job = scope.launch {
        settings.setScriptFailure(channelUri, null)
        if (settings.scriptFor(channelUri).replyCommand.isBlank()) return@launch
        // The result of the current run will show that something was written since
        if (channelUri in _answering.value) return@launch
        pending[channelUri]?.let {
            postpone(channelUri)
            return@launch it.job.join()
        }
        val now = now()
        val entry = Pending(channelName, now, launchTime(now, now))
        pending[channelUri] = entry
        entry.job = scope.launch {
            while (true) {
                val left = entry.launchAt - now()
                if (left <= 0) break
                delay(left)
            }
            launchPending(channelUri)
        }
        entry.job.join()
    }

    /**
     * To call once a reaction of the user to the last message is in the file. The script is told
     * at once, as a thumbs up may be the answer to its question. But it owes nothing: no sign of
     * writing is shown, and its silence is not a failure.
     */
    fun onReaction(channelUri: String, channelName: String) {
        scope.launch {
            val command = settings.scriptFor(channelUri).replyCommand
            if (command.isBlank() || channelUri in _answering.value || channelUri in pending) return@launch
            launcher.launch(command, ScriptRun(ScriptKind.REPLY, channelUri, channelName))
        }
    }

    /** The user is typing again: gives them the time to finish. */
    fun postpone(channelUri: String) {
        pending[channelUri]?.let { it.launchAt = launchTime(it.firstAt, now()) }
    }

    /** The app is leaving the screen, after which its timers may be frozen: launches now. */
    fun flush() {
        pending.keys.toList().forEach { uri ->
            val job = pending[uri]?.job
            scope.launch {
                launchPending(uri)
                job?.cancel()
            }
        }
    }

    private suspend fun launchPending(channelUri: String) {
        val entry = pending.remove(channelUri) ?: return
        launchReply(channelUri, entry.channelName)
    }

    /** Launches the reply command if the conversation still waits for an answer. */
    suspend fun launchReply(channelUri: String, channelName: String, attempt: Int = 1) =
        withContext(Dispatchers.Main.immediate) {
            val command = settings.scriptFor(channelUri).replyCommand
            if (command.isBlank() || channelUri in _answering.value) return@withContext
            val startedAt = now()
            _answering.update { it + (channelUri to startedAt) }

            val messages = workspace.loadMessages(Uri.parse(channelUri))
            if (messages == null || !isWaiting(messages, settings.defaultUserName.first())) {
                stopAnswering(channelUri)
                return@withContext
            }
            settings.setScriptFailure(channelUri, null)
            val run = ScriptRun(ScriptKind.REPLY, channelUri, channelName, messages.last().id, attempt)
            val failure = launcher.launch(command, run)
            if (failure != null) {
                stopAnswering(channelUri)
                giveUp(channelUri, channelName, failure)
                return@withContext
            }
            scope.launch {
                delay(RUN_TIMEOUT_MS)
                // Termux never reported back, for instance because it was killed
                if (_answering.value[channelUri] == startedAt) {
                    stopAnswering(channelUri)
                    if (waitingMessageId(channelUri) != null) {
                        giveUp(channelUri, channelName, ScriptFailure(Reason.TIMED_OUT))
                    }
                }
            }
        }

    /** Termux has reported how a command ended. */
    suspend fun onResult(run: ScriptRun, outcome: ScriptOutcome) {
        val failure = failureOf(outcome)
        if (run.kind == ScriptKind.TEST) {
            _testResult.value = TestResult(failure)
            return
        }
        // A script that does not broadcast POKE is noticed all the same
        watcher.scan()
        if (run.kind == ScriptKind.CHECK) {
            settings.recordCheck(run.channelUri, now(), failure)
            // Being offline for one check is not worth a word in the chat, a setup problem is
            if (failure != null && failure.reason != Reason.SCRIPT_FAILED) {
                settings.setScriptFailure(run.channelUri, failure)
            }
            return
        }
        stopAnswering(run.channelUri)
        val waitingId = waitingMessageId(run.channelUri)
        val step = nextStep(
            failure = failure,
            waiting = waitingId != null,
            wroteSinceLaunch = waitingId != run.lastMessageId,
            attempt = run.attempt
        )
        when (step) {
            NextStep.Done -> Unit
            is NextStep.GiveUp -> giveUp(run.channelUri, run.channelName, step.failure)
            is NextStep.Launch ->
                if (step.delaySeconds == 0L) launchReply(run.channelUri, run.channelName, step.attempt)
                else launchLater(run, step)
        }
    }

    // Through WorkManager, as the app may be closed and frozen by then
    private fun launchLater(run: ScriptRun, step: NextStep.Launch) {
        val work = OneTimeWorkRequestBuilder<ReplyWorker>()
            .setInitialDelay(step.delaySeconds, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    ReplyWorker.CHANNEL_URI to run.channelUri,
                    ReplyWorker.CHANNEL_NAME to run.channelName,
                    ReplyWorker.ATTEMPT to step.attempt
                )
            )
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("reply:${run.channelUri}", ExistingWorkPolicy.REPLACE, work)
    }

    /** Lets every script that wants to speak first do so. */
    suspend fun runChecks() {
        val scripts = settings.scripts.first().filterValues { !it.isEmpty }
        if (scripts.isEmpty()) return
        val treeUri = settings.workspaceUri.first() ?: return
        val failures = settings.scriptFailures.first()
        for (entry in workspace.listChannelEntries(Uri.parse(treeUri)).orEmpty()) {
            val uri = entry.documentUri.toString()
            val script = scripts[uri] ?: continue
            if (uri in _answering.value || uri in pending) continue
            if (script.replyCommand.isNotBlank() && uri !in failures && waitingMessageId(uri) != null) {
                // A message left without an answer, say because the phone was turned off meanwhile
                launchReply(uri, entry.name)
            } else if (script.checkCommand.isNotBlank()) {
                val failure = launcher.launch(script.checkCommand, ScriptRun(ScriptKind.CHECK, uri, entry.name))
                if (failure != null) {
                    settings.setScriptFailure(uri, failure)
                    settings.recordCheck(uri, now(), failure)
                }
            }
        }
    }

    /** Runs an empty command, to tell whether Termux accepts commands from this app. */
    fun test(channelUri: String, channelName: String) {
        _testResult.value = null
        launcher.launch("true", ScriptRun(ScriptKind.TEST, channelUri, channelName))
            ?.let { _testResult.value = TestResult(it) }
    }

    fun clearTest() {
        _testResult.value = null
    }

    private fun stopAnswering(channelUri: String) = _answering.update { it - channelUri }

    private suspend fun waitingMessageId(channelUri: String): String? =
        workspace.loadMessages(Uri.parse(channelUri))
            ?.takeIf { isWaiting(it, settings.defaultUserName.first()) }
            ?.last()?.id

    private suspend fun giveUp(channelUri: String, channelName: String, failure: ScriptFailure) {
        settings.setScriptFailure(channelUri, failure)
        val onScreen = isAppVisible() && settings.currentOpenChannelUri.value == channelUri
        if (!onScreen) NotificationHelper.showFailure(context, channelName, channelUri, failure)
    }

    private fun now() = System.currentTimeMillis()

    private companion object {
        const val RUN_TIMEOUT_MS = 5 * 60_000L
    }
}
