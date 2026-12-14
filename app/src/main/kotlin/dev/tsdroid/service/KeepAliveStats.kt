package dev.tsdroid.service

import android.content.Context
import android.util.Log

/** Persist the retry budget across process restarts and log interrupted sessions. */
class KeepAliveStats(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /**
     * Called once per process, from `Application.onCreate`.
     *
     * @param snapshotExists whether a session was supposed to be running when the process started
     */
    fun beginProcess(snapshotExists: Boolean, now: Long = System.currentTimeMillis()) {
        val lastHeartbeat = prefs.getLong(KEY_LAST_HEARTBEAT, 0L)
        val cleanShutdown = prefs.getLong(KEY_CLEAN_SHUTDOWN, 0L)
        val countedHeartbeat = prefs.getLong(KEY_COUNTED_HEARTBEAT, 0L)
        val killed = snapshotExists &&
            KeepAlivePolicy.wasKilled(lastHeartbeat, cleanShutdown, now)

        val editor = prefs.edit()
        if (killed && lastHeartbeat != countedHeartbeat) {
            // One count per heartbeat: a process that fails to reconnect and dies again leaves the
            // same last heartbeat behind, and that is the same kill, not a new one.
            val kills = prefs.getInt(KEY_UNCLEAN_KILLS, 0) + 1
            editor.putInt(KEY_UNCLEAN_KILLS, kills).putLong(KEY_LAST_KILL_AT, now)
            editor.putLong(KEY_COUNTED_HEARTBEAT, lastHeartbeat)
            Log.w(
                TAG,
                "Previous process was killed while a session was live (kills=$kills, " +
                    "lastHeartbeat=$lastHeartbeat)",
            )
        }
        editor.apply()
    }

    fun recordHeartbeat(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_HEARTBEAT, now).apply()
    }

    /** The user disconnected on purpose: the silence that follows is not a kill. */
    fun recordCleanShutdown(now: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_CLEAN_SHUTDOWN, now)
            .putLong(KEY_LAST_HEARTBEAT, 0L)
            .putLong(KEY_COUNTED_HEARTBEAT, 0L)
            .putInt(KEY_RESUME_ATTEMPTS, 0)
            .apply()
    }

    /** A session that the system killed has just been rebuilt. */
    fun recordResurrection(now: Long = System.currentTimeMillis()) {
        val recoveries = prefs.getInt(KEY_AUTO_RECOVERIES, 0) + 1
        prefs.edit()
            .putInt(KEY_AUTO_RECOVERIES, recoveries)
            .putLong(KEY_LAST_RECOVERY_AT, now)
            .putInt(KEY_RESUME_ATTEMPTS, 0)
            .apply()
        Log.i(TAG, "Session restored by the keep-alive watchdog (recoveries=$recoveries)")
    }

    /** One watchdog wake-up spent trying to restore the session. */
    fun recordResumeAttempt() {
        val attempt = (resumeAttempts() + 1).coerceAtMost(KeepAlivePolicy.MAX_RESUME_ATTEMPTS)
        prefs.edit().putInt(KEY_RESUME_ATTEMPTS, attempt).apply()
        Log.i(TAG, "Session recovery round $attempt")
    }

    fun resumeAttempts(): Int = prefs.getInt(KEY_RESUME_ATTEMPTS, 0).coerceIn(0, KeepAlivePolicy.MAX_RESUME_ATTEMPTS)

    fun resetResumeAttempts() {
        prefs.edit().putInt(KEY_RESUME_ATTEMPTS, 0).apply()
    }

    private companion object {
        const val TAG = "KeepAliveStats"
        const val FILE_NAME = "keep_alive"
        const val KEY_LAST_HEARTBEAT = "last_heartbeat_at"
        const val KEY_COUNTED_HEARTBEAT = "counted_heartbeat_at"
        const val KEY_CLEAN_SHUTDOWN = "clean_shutdown_at"
        const val KEY_UNCLEAN_KILLS = "unclean_kills"
        const val KEY_LAST_KILL_AT = "last_kill_at"
        const val KEY_AUTO_RECOVERIES = "auto_recoveries"
        const val KEY_LAST_RECOVERY_AT = "last_recovery_at"
        const val KEY_RESUME_ATTEMPTS = "resume_attempts"
    }
}
