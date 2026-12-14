package dev.tsdroid.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Two decisions decide whether the keep-alive helps or hurts, and both are pure:
 *
 *  - [KeepAlivePolicy.wasKilled] must not report a deliberate disconnect as "the system killed us",
 *    or the settings screen cries wolf;
 *  - [KeepAlivePolicy.retryDelayMs] must back off, but never so far that a killed call is gone for
 *    longer than the user is willing to wait, and never overflow on a corrupted counter.
 */
class KeepAlivePolicyTest {

    private val now = 1_700_000_000_000L

    @Test fun heartbeatCannotPostponeTaskRemovalAlarm() {
        val due = now + KeepAlivePolicy.TASK_REMOVED_DELAY_MS
        assertFalse(KeepAlivePolicy.shouldSchedule(now + 1_000, due, now + 61_000))
        assertFalse(KeepAlivePolicy.shouldSchedule(now, due, due))
        assertTrue(KeepAlivePolicy.shouldSchedule(now, now + 60_000, due))
    }

    @Test fun missedAlarmOrNewProcessCanRearm() {
        assertTrue(KeepAlivePolicy.shouldSchedule(now, 0, now + 60_000))
        assertTrue(KeepAlivePolicy.shouldSchedule(now, now - 1, now + 60_000))
    }

    @Test fun optOutAndIntentionalDisconnectCancelEvenWithRetriesLeft() {
        assertEquals(KeepAlivePolicy.Action.CANCEL, KeepAlivePolicy.decide(false, true, false, 0))
        assertEquals(KeepAlivePolicy.Action.CANCEL, KeepAlivePolicy.decide(true, false, false, 1))
    }

    @Test fun watchdogDoesNotRaceLiveOrReconnectingService() {
        assertEquals(KeepAlivePolicy.Action.REARM, KeepAlivePolicy.decide(true, true, true, 0))
        assertEquals(KeepAlivePolicy.Action.REARM, KeepAlivePolicy.decide(true, true, true, 12))
    }

    @Test fun lastRetryIsAllowedAndNextWakeStops() {
        val limit = KeepAlivePolicy.MAX_RESUME_ATTEMPTS
        assertEquals(KeepAlivePolicy.Action.RESUME, KeepAlivePolicy.decide(true, true, false, limit - 1))
        assertEquals(KeepAlivePolicy.Action.EXHAUSTED, KeepAlivePolicy.decide(true, true, false, limit))
    }

    @Test
    fun `a heartbeat with no shutdown after it means the process was killed`() {
        assertTrue(KeepAlivePolicy.wasKilled(now - 10 * 60_000L, 0L, now))
    }

    @Test
    fun `the watchdog bringing the service back within a minute is still a kill`() {
        // The heartbeat is only 40 seconds old — the process that wrote it is gone all the same,
        // which is the whole reason the alarm restarted us.
        assertTrue(KeepAlivePolicy.wasKilled(now - 40_000L, 0L, now))
    }

    @Test
    fun `no heartbeat at all means nothing was running`() {
        // A fresh install, or a process that never got as far as connecting.
        assertFalse(KeepAlivePolicy.wasKilled(0L, 0L, now))
    }

    @Test
    fun `a deliberate disconnect after the last heartbeat explains the silence`() {
        val heartbeat = now - 10 * 60_000L
        assertFalse(KeepAlivePolicy.wasKilled(heartbeat, heartbeat + 1_000L, now))
    }

    @Test
    fun `a disconnect that predates the last heartbeat does not cover a later kill`() {
        val cleanShutdown = now - 60 * 60_000L
        val heartbeat = now - 10 * 60_000L
        // The session was started again after that disconnect and then went silent.
        assertTrue(KeepAlivePolicy.wasKilled(heartbeat, cleanShutdown, now))
    }

    @Test
    fun `a heartbeat from the future is a clock change, not a kill`() {
        assertFalse(KeepAlivePolicy.wasKilled(now + 5 * 60_000L, 0L, now))
    }

    @Test
    fun `retry backs off and then stays at the cap`() {
        assertEquals(KeepAlivePolicy.MIN_RETRY_MS, KeepAlivePolicy.retryDelayMs(0))
        assertEquals(KeepAlivePolicy.MIN_RETRY_MS * 2, KeepAlivePolicy.retryDelayMs(1))
        assertEquals(KeepAlivePolicy.MIN_RETRY_MS * 4, KeepAlivePolicy.retryDelayMs(2))
        assertEquals(KeepAlivePolicy.MAX_RETRY_MS, KeepAlivePolicy.retryDelayMs(3))
        assertEquals(KeepAlivePolicy.MAX_RETRY_MS, KeepAlivePolicy.retryDelayMs(4))
    }

    @Test
    fun `retry never overflows on a corrupted counter`() {
        assertEquals(KeepAlivePolicy.MAX_RETRY_MS, KeepAlivePolicy.retryDelayMs(Int.MAX_VALUE))
        assertEquals(KeepAlivePolicy.MIN_RETRY_MS, KeepAlivePolicy.retryDelayMs(-5))
    }

    @Test
    fun `an hour of attempts fits in the attempt budget`() {
        // The chain must be long enough to cover a phone that was offline, and finite enough not to
        // wake the device forever: 12 attempts, the last ones five minutes apart.
        val total = (0 until KeepAlivePolicy.MAX_RESUME_ATTEMPTS)
            .sumOf { KeepAlivePolicy.retryDelayMs(it) }
        assertTrue("a full chain must exceed half an hour, was ${total}ms", total > 30 * 60_000L)
        assertTrue("a full chain must not run for many hours, was ${total}ms", total < 2 * 60 * 60_000L)
    }
}
