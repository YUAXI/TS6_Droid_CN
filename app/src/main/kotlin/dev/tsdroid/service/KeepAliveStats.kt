package dev.tsdroid.service

import android.content.Context
import android.util.Log

/**
 * Survives the process it describes.
 *
 * Everything here is a plain `SharedPreferences` read/write, because the interesting events happen
 * exactly when the process is starting (a kill was noticed) or dying (nothing is left to tell the
 * user about it afterwards). The settings screen reads [report] to answer "is it actually being
 * killed, and is the keep-alive bringing it back?" with numbers instead of a guess.
 */
class KeepAliveStats(context: Context) {

    /**
     * What the settings screen shows. [processStartedAt] is the current process, the rest are
     * carry-over from previous ones.
     */
    data class Report(
        val processStartedAt: Long,
        val uncleanKills: Int,
        val lastKillAt: Long,
        val autoRecoveries: Int,
        val lastRecoveryAt: Long,
        val resumeAttempts: Int,
    )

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

        val editor = prefs.edit().putLong(KEY_PROCESS_STARTED_AT, now)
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
        prefs.edit().putInt(KEY_RESUME_ATTEMPTS, resumeAttempts() + 1).apply()
    }

    fun resumeAttempts(): Int = prefs.getInt(KEY_RESUME_ATTEMPTS, 0)

    fun resetResumeAttempts() {
        prefs.edit().putInt(KEY_RESUME_ATTEMPTS, 0).apply()
    }

    fun report(): Report = Report(
        processStartedAt = prefs.getLong(KEY_PROCESS_STARTED_AT, 0L),
        uncleanKills = prefs.getInt(KEY_UNCLEAN_KILLS, 0),
        lastKillAt = prefs.getLong(KEY_LAST_KILL_AT, 0L),
        autoRecoveries = prefs.getInt(KEY_AUTO_RECOVERIES, 0),
        lastRecoveryAt = prefs.getLong(KEY_LAST_RECOVERY_AT, 0L),
        resumeAttempts = prefs.getInt(KEY_RESUME_ATTEMPTS, 0),
    )

    private companion object {
        const val TAG = "KeepAliveStats"
        const val FILE_NAME = "keep_alive"
        const val KEY_LAST_HEARTBEAT = "last_heartbeat_at"
        const val KEY_COUNTED_HEARTBEAT = "counted_heartbeat_at"
        const val KEY_CLEAN_SHUTDOWN = "clean_shutdown_at"
        const val KEY_PROCESS_STARTED_AT = "process_started_at"
        const val KEY_UNCLEAN_KILLS = "unclean_kills"
        const val KEY_LAST_KILL_AT = "last_kill_at"
        const val KEY_AUTO_RECOVERIES = "auto_recoveries"
        const val KEY_LAST_RECOVERY_AT = "last_recovery_at"
        const val KEY_RESUME_ATTEMPTS = "resume_attempts"
    }
}
