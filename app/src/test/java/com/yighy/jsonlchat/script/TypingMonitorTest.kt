package com.yighy.jsonlchat.script

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TypingMonitorTest {
    @Test
    fun theLastOneAnnouncedIsShownUntilItsMessageComes() = runTest {
        val monitor = TypingMonitor(backgroundScope)
        monitor.announce("Groupe", "Senshi")
        monitor.announce("groupe", "Tatsumaki")
        monitor.announce("nova", "Nova")
        assertEquals(mapOf("groupe" to "Tatsumaki", "nova" to "Nova"), monitor.typing.value)
        monitor.announce("groupe", null)
        assertEquals(mapOf("nova" to "Nova"), monitor.typing.value)
        monitor.clear()
        assertTrue(monitor.typing.value.isEmpty())
    }

    @Test
    fun anAnnouncementExpiresUnlessRenewed() = runTest {
        val monitor = TypingMonitor(backgroundScope)
        monitor.announce("groupe", "Senshi")
        advanceTimeBy(TypingMonitor.EXPIRY_MS - 1_000)
        monitor.announce("groupe", "Senshi")
        advanceTimeBy(2_000)
        assertEquals("Senshi", monitor.typing.value["groupe"])
        advanceTimeBy(TypingMonitor.EXPIRY_MS)
        runCurrent()
        assertTrue(monitor.typing.value.isEmpty())
    }

    @Test
    fun whatOtherAppsMaySendIsBounded() = runTest {
        val monitor = TypingMonitor(backgroundScope)
        monitor.announce(null, "x")
        monitor.announce(" ", "x")
        monitor.announce("c".repeat(1_000), "x")
        assertTrue(monitor.typing.value.isEmpty())
        monitor.announce("groupe", "a\n" + "b".repeat(1_000))
        assertEquals("a" + "b".repeat(TypingMonitor.MAX_NAME - 1), monitor.typing.value["groupe"])
        repeat(100) { monitor.announce("c$it", "x") }
        assertEquals(TypingMonitor.MAX_CONVERSATIONS, monitor.typing.value.size)
    }
}
