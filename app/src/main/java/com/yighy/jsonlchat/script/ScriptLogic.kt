package com.yighy.jsonlchat.script

import com.yighy.jsonlchat.model.CheckHistory
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.model.ScriptFailure
import com.yighy.jsonlchat.model.ScriptFailure.Reason

/** What Termux reports once a command has ended, or could not start. */
data class ScriptOutcome(
    val exitCode: Int?,
    val stdout: String = "",
    val stderr: String = "",
    /** Termux's own status, [TERMUX_OK] when the command could run. */
    val termuxError: Int = TERMUX_OK,
    val termuxMessage: String = ""
) {
    companion object {
        /** `Errno.ERRNO_SUCCESS` in Termux, which is `Activity.RESULT_OK`. */
        const val TERMUX_OK = -1
    }
}

private const val MAX_DETAIL = 240

internal fun failureOf(outcome: ScriptOutcome): ScriptFailure? = when {
    "allow-external-apps" in outcome.termuxMessage -> ScriptFailure(Reason.EXTERNAL_APPS_BLOCKED)
    outcome.termuxError != ScriptOutcome.TERMUX_OK || outcome.exitCode == null ->
        ScriptFailure(Reason.COULD_NOT_START, outcome.termuxMessage.trim().take(MAX_DETAIL))
    outcome.exitCode != 0 -> ScriptFailure(
        Reason.SCRIPT_FAILED,
        // The last line is where a Python traceback, or a shell, says what went wrong
        (lastLine(outcome.stderr) ?: lastLine(outcome.stdout) ?: "exit code ${outcome.exitCode}").take(MAX_DETAIL)
    )
    else -> null
}

private fun lastLine(text: String) = text.lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() }

/**
 * Whether the conversation ends on the user's own words, i.e. an answer is expected. A reaction
 * to them is one: « see you tomorrow » needs no more than a thumbs up.
 */
internal fun isWaiting(messages: List<Message>, me: String): Boolean {
    val last = messages.lastOrNull() ?: return false
    return last.user == me && last.reactions.all { it.user == me }
}

internal sealed interface NextStep {
    data object Done : NextStep
    data class Launch(val attempt: Int, val delaySeconds: Long) : NextStep
    data class GiveUp(val failure: ScriptFailure) : NextStep
}

/**
 * A script may end well without having answered: another run held its lock, or the user wrote
 * again after it had read the file. Those are worth another run; a failure is not, as it would
 * most likely fail again.
 */
internal fun nextStep(
    failure: ScriptFailure?,
    waiting: Boolean,
    wroteSinceLaunch: Boolean,
    attempt: Int
): NextStep = when {
    !waiting -> NextStep.Done
    failure != null -> NextStep.GiveUp(failure)
    wroteSinceLaunch -> NextStep.Launch(attempt = 1, delaySeconds = 0)
    attempt <= RETRY_DELAYS.size -> NextStep.Launch(attempt + 1, RETRY_DELAYS[attempt - 1])
    else -> NextStep.GiveUp(ScriptFailure(Reason.NO_ANSWER))
}

private val RETRY_DELAYS = listOf(5L, 20L, 60L)

/**
 * When to launch after the user wrote or typed at [now], for a wait begun at [firstAt]. People
 * send several short messages in a row, and a script reads the file only once.
 */
internal fun launchTime(firstAt: Long, now: Long): Long =
    minOf(now + QUIET_MS, firstAt + MAX_WAIT_MS).coerceAtLeast(now)

internal const val QUIET_MS = 4_000L
internal const val MAX_WAIT_MS = 30_000L

/** The history of a check command once a run has ended at [at], with [failure] if it went wrong. */
internal fun afterCheck(before: CheckHistory?, at: Long, failure: ScriptFailure?) = CheckHistory(
    lastAt = at,
    lastFailure = failure,
    failedAt = if (failure != null) at else before?.failedAt,
    failure = failure ?: before?.failure
)

/** The failure still worth telling although the last run went well, if there is one. */
internal fun pastFailure(history: CheckHistory, now: Long): ScriptFailure? =
    history.failure.takeIf {
        history.lastFailure == null && now - (history.failedAt ?: 0) < PAST_FAILURE_SHOWN_MS
    }

private const val PAST_FAILURE_SHOWN_MS = 24 * 60 * 60_000L
