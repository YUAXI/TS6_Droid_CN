package dev.tsdroid.service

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

/**
 * Wakes up on the keep-alive alarm and puts the session back.
 *
 * This is the only code that runs when the process has already been killed: the ROM took the
 * foreground service with it, so there is no service left to notice. Three outcomes:
 *
 *  - the session is still up — write a heartbeat and arm the next check;
 *  - the session is not up — start the service again (it rebuilds the connection from the snapshot);
 *  - nothing is supposed to run — drop the alarm and stop bothering the device.
 *
 * The alarm is always re-armed here rather than from the service, so a crash in the middle of a
 * resurrection cannot silently end the chain.
 */
class ConnectionWatchdogReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != KeepAliveScheduler.ACTION_KEEP_ALIVE) return
        val appContext = context.applicationContext
        // Work from a coroutine: the keep-alive setting lives in DataStore, and a broadcast receiver
        // must not block the main thread on it. `goAsync` is what buys the time.
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                check(appContext)
            } catch (t: Throwable) {
                Log.w(TAG, "Keep-alive check failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun check(context: Context) {
        val keepAliveEnabled = runCatching { SettingsStore(context).keepAlive.first() }
            .getOrDefault(true)
        val store = SessionSnapshotStore(context)
        if (!keepAliveEnabled || !store.exists()) {
            KeepAliveScheduler.cancel(context)
            return
        }

        val stats = KeepAliveStats(context)
        val service = TsConnectionService.instance

        // Still connected: this is just a heartbeat, and the chain continues from here.
        if (service != null && service.hasActiveConnection()) {
            stats.recordHeartbeat()
            stats.resetResumeAttempts()
            KeepAliveScheduler.schedule(context, KeepAlivePolicy.HEARTBEAT_INTERVAL_MS)
            return
        }

        // The service exists but is busy with its own retry loop (a dropped connection, not a kill):
        // let it work and look again later instead of starting a second connection.
        if (service != null && service.isSessionBusy) {
            KeepAliveScheduler.schedule(context, KeepAlivePolicy.MIN_RETRY_MS)
            return
        }

        val attempts = stats.resumeAttempts()
        if (attempts >= KeepAlivePolicy.MAX_RESUME_ATTEMPTS) {
            Log.w(
                TAG,
                "Giving up on the killed session after $attempts attempts " +
                    "(${KeepAlivePolicy.MAX_RESUME_ATTEMPTS} is the limit)",
            )
            store.clear()
            KeepAliveScheduler.cancel(context)
            return
        }

        stats.recordResumeAttempt()
        Log.i(TAG, "Session is gone; restarting the service (attempt ${attempts + 1})")
        TsConnectionService.requestResume(context)
        // The service replaces this with the heartbeat cadence once it is connected again.
        KeepAliveScheduler.schedule(context, KeepAlivePolicy.retryDelayMs(attempts + 1))
    }

    private companion object {
        const val TAG = "KeepAliveWatchdog"
    }
}
