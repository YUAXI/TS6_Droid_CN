package dev.tsdroid

import android.content.res.Configuration
import android.os.Bundle
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import dev.tsdroid.data.SessionSnapshotStore
import dev.tsdroid.data.appLanguage
import dev.tsdroid.data.appLocale
import dev.tsdroid.han.R
import dev.tsdroid.service.TsConnectionService
import dev.tsdroid.ui.component.CrashReportOverlay
import dev.tsdroid.ui.component.GlassOverlayHost
import dev.tsdroid.ui.component.LocalAppUpdates
import dev.tsdroid.ui.component.LocalGlassOverlayHost
import dev.tsdroid.ui.component.UpdateDialog
import dev.tsdroid.ui.component.rememberGlassOverlayHostState
import dev.tsdroid.ui.screen.AppNavigation
import dev.tsdroid.ui.screen.SplashScreen
import dev.tsdroid.ui.theme.LocalNightMode
import dev.tsdroid.ui.theme.TsDroidTheme
import dev.tsdroid.update.UpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val updateModel by viewModels<UpdateViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Keep the Activity in the context chain while preferences load asynchronously.
            val tag by appLanguage.current.collectAsState()
            val locale = appLocale(tag)
            LaunchedEffect(locale) { java.util.Locale.setDefault(locale) }
            val context = remember(locale, LocalConfiguration.current) {
                ContextThemeWrapper(this@MainActivity, R.style.Theme_TSDroid).apply {
                    applyOverrideConfiguration(Configuration().apply { setLocale(locale) })
                }
            }
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides context.resources.configuration,
            ) {
                AppContent(ready = tag != null)
            }
        }
    }

    @Composable
    private fun AppContent(ready: Boolean) {
        TsDroidTheme {
            val dark = LocalNightMode.current
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (!ready) {
                        SplashScreen()
                    } else {
                        // Host dialogs above the floating bars, outside the calling screen's clip.
                        val overlayHost = rememberGlassOverlayHostState()
                        CompositionLocalProvider(
                            LocalGlassOverlayHost provides overlayHost,
                            LocalAppUpdates provides updateModel.updates,
                        ) {
                            AppNavigation()
                        }
                        GlassOverlayHost(overlayHost)
                        // Let the active dialog finish before showing an update, including after auto-reconnect.
                        if (overlayHost.content == null) UpdateDialog(updateModel.updates)
                    }
                }
                // Sits above everything, including the splash: an uncaught exception
                // from the previous run is written by TsDroidApp and surfaced here so
                // users without adb can still report the stack.
                CrashReportOverlay()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // onStop leaves this flag set across configuration changes.
        if (!TsDroidApp.isAppForeground) updateModel.updates.check()
        TsDroidApp.isAppForeground = true
        // The floating window exists for the time the app is *not* on screen: coming back hides it,
        // and the service brings it back the next time the app goes away. The service decides on its
        // own whether that is wanted (setting, permission, a live connection).
        val service = TsConnectionService.instance
        if (service != null) {
            service.setAppInForeground(true)
        } else {
            lifecycleScope.launch {
                val saved = withContext(Dispatchers.IO) { SessionSnapshotStore(applicationContext).exists() }
                if (saved && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                    TsConnectionService.instance == null
                ) {
                    TsConnectionService.requestResume(this@MainActivity)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        TsDroidApp.isAppForeground = false
        TsConnectionService.instance?.setAppInForeground(false)
    }
}
