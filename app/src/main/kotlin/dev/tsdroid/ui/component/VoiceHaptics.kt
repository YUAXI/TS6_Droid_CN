package dev.tsdroid.ui.component

import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** One distinct pulse on press. Never hold the vibrator open for the duration of speech. */
@Composable
internal fun rememberVoiceHaptics(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.pulseForVoice() } }
}

@Suppress("DEPRECATION")
private fun View.pulseForVoice() {
    if (!isHapticFeedbackEnabled) return
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        val pulse = VibrationEffect.createOneShot(55L, 255)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(pulse, VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH).build())
        } else {
            if (Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
            vibrator.vibrate(pulse, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        }
    } catch (_: RuntimeException) {
        // A vendor may refuse direct vibration. Speech must still start on this press.
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}
