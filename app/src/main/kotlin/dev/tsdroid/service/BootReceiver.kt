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
 * Brings a session back after the device rebooted or the app was updated.
 *
 * Both broadcasts are on Android's list of exemptions from the "no foreground service from the
 * background" restriction, so starting the service here is allowed even though no activity is
 * visible. Nothing is resumed unless the user had a session running when the device went down: the
 * snapshot is cleared on every deliberate disconnect.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val keepAliveEnabled = runCatching { SettingsStore(appContext).keepAlive.first() }
                    .getOrDefault(true)
                if (!keepAliveEnabled) return@launch
                val store = SessionSnapshotStore(appContext)
                if (!store.exists()) return@launch
                Log.i(TAG, "Resuming the last session after $action")
                val stats = KeepAliveStats(appContext)
                stats.recordResumeAttempt()
                TsConnectionService.requestResume(appContext)
                // Alarms do not survive a reboot, and a resume that was refused here (a platform
                // restriction, no network yet) must still be retried: arm the same chain the
                // watchdog uses, so the session is not simply lost.
                KeepAliveScheduler.schedule(
                    appContext,
                    KeepAlivePolicy.retryDelayMs(stats.resumeAttempts()),
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Could not resume the session after $action", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"

        /**
         * `QUICKBOOT_POWERON` is what several Chinese ROMs send instead of `BOOT_COMPLETED`; both
         * spellings are in the manifest filter, so both are accepted here.
         */
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )
    }
}
