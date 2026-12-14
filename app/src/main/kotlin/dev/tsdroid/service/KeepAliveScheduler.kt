package dev.tsdroid.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log

/**
 * The alarm behind the keep-alive watchdog.
 *
 * A live session holds a foreground service, which is normally enough — but a Chinese ROM's "battery
 * saver" or the memory cleaner behind the recents screen kills the whole process anyway, and nothing
 * in the app gets a chance to notice. An alarm does survive that: it belongs to `AlarmManager`, not to
 * this process, so it is the one thing left that can start the service again.
 *
 * Exact alarms are exempt from the Android 12+ background-foreground-service launch restriction,
 * which is why this uses one where it is allowed and falls back to an inexact wake-up otherwise
 * (the retry loop in [ConnectionWatchdogReceiver] tolerates the extra delay).
 */
object KeepAliveScheduler {

    private const val TAG = "KeepAliveScheduler"

    /** Action of the alarm this object owns; also what [ConnectionWatchdogReceiver] filters on. */
    const val ACTION_KEEP_ALIVE = "dev.tsdroid.action.KEEP_ALIVE_CHECK"

    private const val REQUEST_CODE = 7301

    // Process-local hint only. After a process restart always install a new alarm.
    private var dueAt = 0L

    @Synchronized
    fun delivered() {
        dueAt = 0L
    }

    @Synchronized
    fun schedule(context: Context, delayMs: Long) {
        val now = SystemClock.elapsedRealtime()
        val at = now + delayMs.coerceAtLeast(0L)
        if (!KeepAlivePolicy.shouldSchedule(now, dueAt, at)) return
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        try {
            val pending = pendingIntent(context)
            if (canScheduleExactAlarms(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
            }
            dueAt = at
        } catch (e: SecurityException) {
            // Revoked between the check and the call, or an OEM build that lies about it.
            Log.w(TAG, "Exact alarm refused; falling back to an inexact wake-up", e)
            runCatching {
                manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pendingIntent(context))
                dueAt = at
            }.onFailure { Log.w(TAG, "Inexact wake-up also refused", it) }
        } catch (e: Exception) {
            Log.w(TAG, "Could not arm the keep-alive alarm", e)
        }
    }

    @Synchronized
    fun cancel(context: Context) {
        dueAt = 0L
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val existing = existingPendingIntent(context) ?: return
        runCatching { manager.cancel(existing) }
        runCatching { existing.cancel() }
    }

    private fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
    }

    private fun existingPendingIntent(context: Context): PendingIntent? {
        val appContext = context.applicationContext
        return runCatching {
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE,
                Intent(appContext, ConnectionWatchdogReceiver::class.java)
                    .setAction(ACTION_KEEP_ALIVE),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
        }.getOrNull()
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val appContext = context.applicationContext
        return PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            Intent(appContext, ConnectionWatchdogReceiver::class.java).setAction(ACTION_KEEP_ALIVE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
