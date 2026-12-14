package dev.tsdroid.service

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.tsdroid.data.SessionSnapshotStore
import dev.tsdroid.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One recovery path for the watchdog, reboots, upgrades and renewed alarm permission. */
class ConnectionWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            KeepAliveScheduler.ACTION_KEEP_ALIVE,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON", "com.htc.intent.action.QUICKBOOT_POWERON" ->
                KeepAliveScheduler.delivered()
            else -> return
        }
        val app = context.applicationContext
        val store = SessionSnapshotStore(app)
        if (!store.exists()) return

        // The alarm is one-shot. Even a slow preference read or a failed service start
        // must leave another chance to resume the session.
        KeepAliveScheduler.schedule(app, KeepAlivePolicy.MAX_RETRY_MS)
        val result = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                val enabled = SettingsStore(app).keepAlive.first()
                val stats = KeepAliveStats(app)
                val attempts = stats.resumeAttempts()
                val busy = TsConnectionService.instance?.isSessionBusy == true
                when (KeepAlivePolicy.decide(enabled, store.exists(), busy, attempts)) {
                    KeepAlivePolicy.Action.CANCEL -> {
                        if (!enabled) store.clear()
                        KeepAliveScheduler.cancel(app)
                    }
                    KeepAlivePolicy.Action.REARM ->
                        KeepAliveScheduler.schedule(app, KeepAlivePolicy.HEARTBEAT_INTERVAL_MS)
                    KeepAlivePolicy.Action.EXHAUSTED -> {
                        Log.w(TAG, "Resume budget exhausted after $attempts attempts")
                        store.clear()
                        KeepAliveScheduler.cancel(app)
                    }
                    KeepAlivePolicy.Action.RESUME -> {
                        KeepAliveScheduler.schedule(app, KeepAlivePolicy.retryDelayMs(attempts))
                        // An accepted start spends its attempt in the service, just like
                        // a sticky restart. A refused one never reaches the service.
                        if (!TsConnectionService.requestResume(app)) stats.recordResumeAttempt()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Recovery check failed, retry is armed", e)
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        const val TAG = "KeepAliveWatchdog"
    }
}
