package dev.tsdroid

import android.app.Application
import android.app.ActivityManager
import android.os.Build
import android.content.Context
import android.util.Log
import dev.tsdroid.data.SessionSnapshotStore
import dev.tsdroid.data.SettingsStore
import dev.tsdroid.service.KeepAliveStats
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TsDroidApp : Application() {

    companion object {
        /**
         * Channel of the connection notification.
         *
         * The `_v2` suffix is not cosmetic: a channel's importance can never be raised once it
         * exists, and the old `IMPORTANCE_LOW` channel let some ROMs collapse the foreground
         * notification away — after which their memory cleaners treated the process as a plain
         * background one. The service deletes the old channel on start-up.
         */
        const val CHANNEL_ID_CONNECTION = "ts_connection_v2"
        const val CHANNEL_ID_CONNECTION_LEGACY = "ts_connection"
        const val CHANNEL_ID_POKE = "ts_poke"

        var isAppForeground = false
            internal set

        init {
            System.loadLibrary("tslib_jni")
        }

        /**
         * The language the process is starting in, read while it is still coming up.
         *
         * `attachBaseContext` needs it *before* anything can be inflated, which used to mean blocking
         * the main thread on the first DataStore read of the process as its very first act — before
         * the activity, the theme, or the first frame existed. The read is started here instead; an
         * activity only blocks on it if it somehow loses the race.
         */
        @Volatile
        private var startupLanguage: String? = null

        fun preloadLanguage(context: Context) {
            val appContext = context.applicationContext
            // Process-lifetime scope: nothing to cancel, and losing this read would only mean the
            // activity falls back to reading it itself.
            CoroutineScope(Dispatchers.IO).launch {
                startupLanguage = SettingsStore(appContext).language.first()
            }
        }

        /** What [preloadLanguage] found, or null while that read is still running. */
        fun preloadedLanguage(): String? = startupLanguage
    }

    override fun onCreate() {
        // 崩溃陷阱：未捕获异常的堆栈写入 filesDir/last_crash.txt，下次启动在
        // 界面上展示并可一键复制（无 adb 环境时也能拿到闪退原因）。
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                File(filesDir, "last_crash.txt").writeText(
                    buildString {
                        appendLine("thread=${thread.name}")
                        appendLine(Log.getStackTraceString(throwable))
                    },
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
        super.onCreate()
        preloadLanguage(this)

        // Keep-alive bookkeeping, off the main thread: if a session was supposed to be running when
        // this process started, the previous one was killed by the system rather than stopped by the
        // user. Include the system exit reason in the in-app diagnostic log when available.
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val snapshotExists = SessionSnapshotStore(applicationContext).exists()
                KeepAliveStats(applicationContext).beginProcess(snapshotExists = snapshotExists)
                if (snapshotExists && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val last = getSystemService(ActivityManager::class.java)
                        .getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
                    if (last != null) Log.i(
                        "KeepAlive", "Previous process exit: reason=${last.reason}, " +
                            "status=${last.status}, importance=${last.importance}, time=${last.timestamp}",
                    )
                }
            }.onFailure { Log.w("TsDroidApp", "Keep-alive bookkeeping failed", it) }
        }
    }
}
