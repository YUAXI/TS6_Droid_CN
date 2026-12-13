package dev.tsdroid.service

/**
 * The numbers behind "the app was killed and came back".
 *
 * Kept free of Android types so the decisions — how soon to try again, and whether the previous
 * process really died — can be unit tested; the platform plumbing lives in [KeepAliveScheduler] and
 * [KeepAliveStats].
 */
object KeepAlivePolicy {
    enum class Action { CANCEL, REARM, RESUME, EXHAUSTED }

    /** A busy service owns its own connection. Never expire its snapshot mid-attempt. */
    fun decide(enabled: Boolean, hasSnapshot: Boolean, busy: Boolean, attempts: Int): Action = when {
        !enabled || !hasSnapshot -> Action.CANCEL
        busy -> Action.REARM
        attempts >= MAX_RESUME_ATTEMPTS -> Action.EXHAUSTED
        else -> Action.RESUME
    }

    /** Only replace the one-shot alarm if this brings it forward, or it is already overdue. */
    fun shouldSchedule(now: Long, existing: Long, requested: Long): Boolean =
        existing <= now || requested < existing


    /** How often a live session writes a heartbeat to disk. */
    const val HEARTBEAT_INTERVAL_MS = 60_000L

    /**
     * Delay of the first watchdog alarm after the task card was swiped away.
     *
     * A ROM's "clear all" kills the process a moment *after* `onTaskRemoved`, and an alarm that fires
     * while the process is still alive is a no-op — so the short delay costs nothing when nothing
     * happened and is the whole recovery when something did.
     */
    const val TASK_REMOVED_DELAY_MS = 30_000L

    /** Exponential retry, clamped: a phone that is simply offline must not burn a battery. */
    const val MIN_RETRY_MS = 60_000L
    const val MAX_RETRY_MS = 5 * 60_000L

    /**
     * How many alarms may try to bring a session back before giving up.
     *
     * With the clamp above this is about an hour of attempts. Past that the server is not coming
     * back on its own, and a chain of wake-ups every five minutes is just battery drain.
     */
    const val MAX_RESUME_ATTEMPTS = 12

    /** Attempts made in one wake-up, before the session is left to the next alarm. */
    const val ATTEMPTS_PER_WAKE = 2

    /** Gap between the attempts of a single wake-up. */
    const val ATTEMPT_GAP_MS = 5_000L

    /**
     * Delay before the next resurrection attempt.
     *
     * @param failedAttempts attempts already spent, as counted by [KeepAliveStats.resumeAttempts]
     */
    fun retryDelayMs(failedAttempts: Int): Long {
        // 1, 2, 4, 8, 16 … capped. The shift is computed from a clamped value so a corrupted
        // counter cannot turn into an overflow.
        val factor = 1L shl failedAttempts.coerceIn(0, 4)
        return (MIN_RETRY_MS * factor).coerceAtMost(MAX_RETRY_MS)
    }

    /**
     * Whether the process that wrote [lastHeartbeatMs] was killed instead of shut down.
     *
     * Deliberately not a "heartbeat is old" check: the watchdog usually gets the service back within
     * a minute, so at the next process start the last heartbeat *is* recent — and it is still true
     * that the process which wrote it was killed. What separates a kill from a normal end is that no
     * clean shutdown was recorded after the last beat:
     *
     *  - the user disconnected → [KeepAliveStats.recordCleanShutdown] stamped a later time, and the
     *    snapshot file was deleted, so this is not called at all;
     *  - the process was killed → the last thing it wrote was a heartbeat, with nothing after it.
     *
     * @param lastHeartbeatMs last heartbeat written by that process, 0 when it never got that far
     * @param cleanShutdownMs when the user disconnected on purpose, 0 when they never did
     * @param nowMs wall clock, same origin as the other two
     */
    fun wasKilled(lastHeartbeatMs: Long, cleanShutdownMs: Long, nowMs: Long): Boolean {
        // No heartbeat means no session was running; nothing to be killed.
        if (lastHeartbeatMs <= 0L) return false
        // A shutdown stamped after that heartbeat explains the silence.
        if (cleanShutdownMs >= lastHeartbeatMs) return false
        // A heartbeat from the future means the clock was moved, not that the app was killed.
        if (lastHeartbeatMs > nowMs + HEARTBEAT_INTERVAL_MS) return false
        return true
    }
}
