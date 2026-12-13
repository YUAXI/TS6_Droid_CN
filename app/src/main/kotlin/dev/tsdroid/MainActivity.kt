package dev.tsdroid

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import dev.tsdroid.data.SessionSnapshotStore
import dev.tsdroid.data.SettingsStore
import dev.tsdroid.service.TsConnectionService
import dev.tsdroid.ui.component.CrashReportOverlay
import dev.tsdroid.ui.component.GlassOverlayHost
import dev.tsdroid.ui.component.LocalGlassOverlayHost
import dev.tsdroid.ui.component.rememberGlassOverlayHostState
import dev.tsdroid.ui.screen.AppNavigation
import dev.tsdroid.ui.screen.SplashScreen
import dev.tsdroid.ui.theme.LocalNightMode
import dev.tsdroid.ui.theme.TsDroidTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        // The language has to be settled before anything is inflated, so it is the first thing the
        // activity needs. It is normally already read by now — TsDroidApp starts that read on a
        // background thread while the process comes up — and blocking here is only the fallback for
        // having lost that race.
        val languageTag = TsDroidApp.preloadedLanguage()
            ?: runBlocking(Dispatchers.IO) { SettingsStore(newBase).language.first() }
        val locale = java.util.Locale.forLanguageTag(languageTag)
        java.util.Locale.setDefault(locale)
        val config = newBase.resources.configuration
        config.setLocale(locale)
        config.setLocales(android.os.LocaleList(locale))
        val updatedContext = newBase.createConfigurationContext(config)
        super.attachBaseContext(updatedContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var showSplash by remember { mutableStateOf(true) }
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
                        if (showSplash) {
                            SplashScreen(onReady = { showSplash = false })
                        } else {
                            // Host dialogs above the floating bars, outside the calling screen's clip.
                            val overlayHost = rememberGlassOverlayHostState()
                            CompositionLocalProvider(LocalGlassOverlayHost provides overlayHost) {
                                AppNavigation()
                            }
                            GlassOverlayHost(overlayHost)
                        }
                    }
                    // Sits above everything, including the splash: an uncaught exception
                    // from the previous run is written by TsDroidApp and surfaced here so
                    // users without adb can still report the stack.
                    CrashReportOverlay()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        TsDroidApp.isAppForeground = true
        // The floating window exists for the time the app is *not* on screen: coming back hides it,
        // and the service brings it back the next time the app goes away. The service decides on its
        // own whether that is wanted (setting, permission, a live connection).
        val service = TsConnectionService.instance
        if (service != null) {
            service.setAppInForeground(true)
        } else if (SessionSnapshotStore(this).exists()) {
            // A background start may have been denied. The service checks the
            // preference and attempt budget again before it opens a socket.
            TsConnectionService.requestResume(this)
        }
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        TsDroidApp.isAppForeground = false
        TsConnectionService.instance?.setAppInForeground(false)
    }
}
