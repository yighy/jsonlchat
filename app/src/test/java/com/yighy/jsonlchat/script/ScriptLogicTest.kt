package com.yighy.jsonlchat.script

import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.model.Reaction
import com.yighy.jsonlchat.model.ScriptFailure
import com.yighy.jsonlchat.model.ScriptFailure.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptLogicTest {
    private fun by(user: String) = Message("id", user, "text", "2026-01-01T10:00:00")

    @Test
    fun aCleanExitIsNotAFailure() {
        assertNull(failureOf(ScriptOutcome(exitCode = 0, stderr = "[10:00:00] already running")))
    }

    @Test
    fun aRefusalOfExternalAppsIsRecognised() {
        val outcome = ScriptOutcome(
            exitCode = null, termuxError = 2,
            termuxMessage = "RunCommandService requires `allow-external-apps` property to be set to `true`"
        )
        assertEquals(ScriptFailure(Reason.EXTERNAL_APPS_BLOCKED), failureOf(outcome))
    }

    @Test
    fun anErrorOfTermuxKeepsItsMessage() {
        val failure = failureOf(ScriptOutcome(exitCode = null, termuxError = 2, termuxMessage = " no bash \n"))
        assertEquals(ScriptFailure(Reason.COULD_NOT_START, "no bash"), failure)
    }

    @Test
    fun aFailedScriptIsExplainedByItsLastLine() {
        val traceback = "Traceback (most recent call last):\n  File \"x.py\"\nKeyError: 'name'\n\n"
        assertEquals(
            ScriptFailure(Reason.SCRIPT_FAILED, "KeyError: 'name'"),
            failureOf(ScriptOutcome(exitCode = 1, stdout = "hello", stderr = traceback))
        )
        assertEquals("exit code 3", failureOf(ScriptOutcome(exitCode = 3))?.detail)
    }

    @Test
    fun anAnswerIsExpectedOnlyAfterTheUsersWords() {
        assertTrue(isWaiting(listOf(by("Bot"), by("Me")), "Me"))
        assertFalse(isWaiting(listOf(by("Me"), by("Bot")), "Me"))
        assertFalse(isWaiting(emptyList(), "Me"))
    }

    @Test
    fun aReactionIsAnAnswer() {
        fun mine(vararg users: String) = by("Me").copy(reactions = users.map { Reaction("r", it, "👍", "id", "") })
        assertFalse(isWaiting(listOf(mine("Bot")), "Me"))
        assertTrue(isWaiting(listOf(mine("Me")), "Me"))
        assertTrue(isWaiting(listOf(mine("Bot"), by("Me")), "Me"))
    }

    @Test
    fun nothingMoreToDoOnceAnswered() {
        val failure = ScriptFailure(Reason.SCRIPT_FAILED)
        assertEquals(NextStep.Done, nextStep(null, waiting = false, wroteSinceLaunch = false, attempt = 1))
        assertEquals(NextStep.Done, nextStep(failure, waiting = false, wroteSinceLaunch = false, attempt = 1))
    }

    @Test
    fun aFailureIsReportedRatherThanRepeated() {
        val failure = ScriptFailure(Reason.SCRIPT_FAILED, "boom")
        assertEquals(NextStep.GiveUp(failure), nextStep(failure, waiting = true, wroteSinceLaunch = true, attempt = 1))
    }

    @Test
    fun aMessageWrittenDuringTheRunIsAnsweredAtOnce() {
        assertEquals(NextStep.Launch(1, 0), nextStep(null, waiting = true, wroteSinceLaunch = true, attempt = 4))
    }

    @Test
    fun aRunWithoutAnswerIsRepeatedLessAndLessThenGivenUp() {
        val steps = (1..4).map { nextStep(null, waiting = true, wroteSinceLaunch = false, attempt = it) }
        assertEquals(
            listOf(
                NextStep.Launch(2, 5), NextStep.Launch(3, 20), NextStep.Launch(4, 60),
                NextStep.GiveUp(ScriptFailure(Reason.NO_ANSWER))
            ),
            steps
        )
    }

    @Test
    fun typingPostponesTheLaunchButNotForever() {
        assertEquals(QUIET_MS, launchTime(firstAt = 0, now = 0))
        assertEquals(10_000 + QUIET_MS, launchTime(firstAt = 0, now = 10_000))
        assertEquals(MAX_WAIT_MS, launchTime(firstAt = 0, now = MAX_WAIT_MS - 1))
        assertEquals(MAX_WAIT_MS + 5, launchTime(firstAt = 0, now = MAX_WAIT_MS + 5))
    }

    private val offline = ScriptFailure(Reason.SCRIPT_FAILED, "offline")

    @Test
    fun aFailedCheckIsTheLastRun() {
        val history = afterCheck(null, 1_000, offline)
        assertEquals(offline, history.lastFailure)
        assertNull("already told as the last run", pastFailure(history, 2_000))
    }

    @Test
    fun aFailureIsStillToldOnceLaterChecksGoWell() {
        val history = afterCheck(afterCheck(null, 1_000, offline), 5_000, null)
        assertNull(history.lastFailure)
        assertEquals(5_000L, history.lastAt)
        assertEquals(1_000L, history.failedAt)
        assertEquals(offline, pastFailure(history, 6_000))
    }

    @Test
    fun anOldFailureIsForgotten() {
        val history = afterCheck(afterCheck(null, 1_000, offline), 5_000, null)
        assertNull(pastFailure(history, 1_000 + 24 * 60 * 60_000L))
    }

    @Test
    fun checksThatGoWellHaveNothingToTell() {
        assertNull(pastFailure(afterCheck(null, 1_000, null), 2_000))
    }
}
