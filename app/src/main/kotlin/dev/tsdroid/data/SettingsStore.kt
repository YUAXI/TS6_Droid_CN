package dev.tsdroid.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.tsdroid.bridge.MicMode
import dev.tsdroid.bridge.VadGate
import dev.tsdroid.bridge.VoiceRoute
import dev.tsdroid.service.KeepAliveScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

private val KEY_AUDIO_GAIN = floatPreferencesKey("audio_gain")
private val KEY_MIC_GAIN = floatPreferencesKey("mic_gain")
private val KEY_SHOW_LINK_THUMBNAILS = booleanPreferencesKey("show_link_thumbnails")
private val KEY_RECEIVED_PREVIEWS = booleanPreferencesKey("received_link_previews")
private val KEY_AUTO_LOAD_IMAGES = booleanPreferencesKey("auto_load_images")
private val KEY_LANGUAGE = stringPreferencesKey("language")
private val KEY_ENABLE_FLOATING_WINDOW = booleanPreferencesKey("enable_floating_window")
private val KEY_KEEP_ALIVE = booleanPreferencesKey("keep_alive")
private val KEY_ROUTE = stringPreferencesKey("voice_route")
private val KEY_ECHO = booleanPreferencesKey("echo_cancellation")
private val KEY_SPEECH_BOOST = booleanPreferencesKey("speech_boost")
private val KEY_AGC = booleanPreferencesKey("automatic_gain")
private val KEY_NOISE_SUPPRESSION = booleanPreferencesKey("noise_suppression")
// Legacy key (this fork stored a plain PTT boolean before microphone modes
// existed); kept only so pre-2.3 installs migrate to KEY_MIC_MODE.
private val KEY_PUSH_TO_TALK = booleanPreferencesKey("push_to_talk")
private val KEY_PTT_MODE = booleanPreferencesKey("ptt_mode")
private val KEY_MIC_MODE = stringPreferencesKey("mic_mode")
private val KEY_VAD_THRESHOLD_DB = floatPreferencesKey("vad_threshold_db")

enum class ChatPattern {
    BREEZE, COSMOS, OCEAN, FOREST, CAFE, PLAIN;

    companion object {
        fun fromSetting(key: String?) = entries.firstOrNull { it.name == key } ?: BREEZE
    }
}

data class Appearance(
    val mode: Int = 0,
    val accent: ThemeAccent = ThemeAccent.BLUE,
    val radius: Int = 23,
    val liquid: Boolean = true,
    val reducedMotion: Boolean = false,
    val gradient: Boolean = true,
    val overlayOpacity: Int = 95,
    val startCollapsed: Boolean = true,
    val chatPattern: ChatPattern = ChatPattern.BREEZE,
)

private val modeKey = intPreferencesKey("theme_mode")
private val accentKey = intPreferencesKey("theme_accent")
private val radiusKey = intPreferencesKey("theme_radius")
private val glassKey = booleanPreferencesKey("theme_liquid")
private val reducedKey = booleanPreferencesKey("theme_reduced")
private val patternKey = stringPreferencesKey("chat_pattern")
private val gradientKey = booleanPreferencesKey("theme_gradient")
private val opacityKey = intPreferencesKey("overlay_opacity")
private val collapsedKey = booleanPreferencesKey("overlay_collapsed")

class SettingsStore(private val context: Context) {
    val appearance = context.settingsDataStore.data.map { p ->
        Appearance(
            mode = (p[modeKey] ?: 0).coerceIn(0, 2),
            accent = ThemeAccent.fromSetting(p[accentKey]),
            radius = (p[radiusKey] ?: 23).coerceIn(12, 30),
            liquid = p[glassKey] ?: true,
            reducedMotion = p[reducedKey] ?: false,
            gradient = p[gradientKey] ?: true,
            chatPattern = ChatPattern.fromSetting(p[patternKey]),
            overlayOpacity = (p[opacityKey] ?: 95).coerceIn(45, 100),
            startCollapsed = p[collapsedKey] ?: true,
        )
    }.distinctUntilChanged()

    suspend fun setAppearance(value: Appearance) {
        context.settingsDataStore.edit { p ->
            p[modeKey] = value.mode
            p[accentKey] = value.accent.id
            p[radiusKey] = value.radius
            p[glassKey] = value.liquid
            p[reducedKey] = value.reducedMotion
            p[gradientKey] = value.gradient
            p[patternKey] = value.chatPattern.name
            p[opacityKey] = value.overlayOpacity
            p[collapsedKey] = value.startCollapsed
        }
    }


    val audioGain: Flow<Float> = context.settingsDataStore.data
        .map { it[KEY_AUDIO_GAIN] ?: 1.0f }

    /** Manual mic gain multiplier: 0 = mic off, 4 = +12 dB boost. */
    val micGain: Flow<Float> = context.settingsDataStore.data
        .map { it[KEY_MIC_GAIN] ?: 1.0f }

    val receivedPreviews: Flow<Boolean> = context.settingsDataStore.data
        .map { it[KEY_RECEIVED_PREVIEWS] ?: true }

    suspend fun setReceivedPreviews(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_RECEIVED_PREVIEWS] = enabled }
    }

    val showLinkThumbnails: Flow<Boolean> = context.settingsDataStore.data
        .map { it[KEY_SHOW_LINK_THUMBNAILS] ?: true }

    val autoLoadImages: Flow<Boolean> = context.settingsDataStore.data
        .map { it[KEY_AUTO_LOAD_IMAGES] ?: true }

    suspend fun loadLanguage(): String = appLanguage.load {
        try {
            context.settingsDataStore.data.first()[KEY_LANGUAGE] ?: "zh"
        } catch (e: java.io.IOException) {
            android.util.Log.w("SettingsStore", "Unable to load language", e)
            "zh"
        }
    }

    val enableFloatingWindow: Flow<Boolean> = context.settingsDataStore.data
        .map { it[KEY_ENABLE_FLOATING_WINDOW] ?: true }

    suspend fun setAudioGain(gain: Float) {
        context.settingsDataStore.edit { it[KEY_AUDIO_GAIN] = gain }
    }

    suspend fun setMicGain(gain: Float) {
        context.settingsDataStore.edit { it[KEY_MIC_GAIN] = gain }
    }

    suspend fun setShowLinkThumbnails(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_SHOW_LINK_THUMBNAILS] = enabled }
    }

    suspend fun setAutoLoadImages(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTO_LOAD_IMAGES] = enabled }
    }

    suspend fun setLanguage(language: String) {
        appLanguage.save(language) {
            context.settingsDataStore.edit { it[KEY_LANGUAGE] = language }
        }
    }

    /**
     * Keep a live session alive across a process kill.
     *
     * On by default, because this is a voice client: swiping the app away and having the call end is
     * exactly the surprise the setting exists to remove. Turning it off restores the old behaviour
     * (removing the task disconnects, nothing is ever resumed).
     */
    val keepAlive: Flow<Boolean> = context.settingsDataStore.data
        .map { it[KEY_KEEP_ALIVE] ?: true }
        .distinctUntilChanged()

    suspend fun setKeepAlive(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_KEEP_ALIVE] = enabled }
        // There may be no service collecting preferences between recovery attempts.
        if (!enabled) withContext(NonCancellable + Dispatchers.IO) {
            SessionSnapshotStore(context).clear()
            KeepAliveScheduler.cancel(context)
        }
    }

    suspend fun setEnableFloatingWindow(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_ENABLE_FLOATING_WINDOW] = enabled }
    }

    val voiceRoute = context.settingsDataStore.data.map { prefs ->
        VoiceRoute.entries.firstOrNull { it.name == prefs[KEY_ROUTE] } ?: VoiceRoute.AUTO
    }.distinctUntilChanged()

    suspend fun setVoiceRoute(route: VoiceRoute) {
        context.settingsDataStore.edit { it[KEY_ROUTE] = route.name }
    }

    val echoCancellation = context.settingsDataStore.data.map { it[KEY_ECHO] ?: true }
    val speechBoost = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_SPEECH_BOOST] ?: ((prefs[KEY_MIC_GAIN] ?: 1f) >= 3f)
    }.distinctUntilChanged()

    suspend fun setSpeechBoost(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_SPEECH_BOOST] = enabled }
    }

    val automaticGain = context.settingsDataStore.data.map { it[KEY_AGC] ?: false }

    suspend fun setEchoCancellation(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_ECHO] = enabled }
    }

    suspend fun setAutomaticGain(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AGC] = enabled }
    }

    val noiseSuppression: Flow<Boolean> = context.settingsDataStore.data
        .map { it[KEY_NOISE_SUPPRESSION] ?: true }

    /**
     * Push-to-talk instead of voice activity.
     *
     * Persisted (rather than living in the server screen's view model) because the floating window
     * needs it too: without knowing the mode it cannot offer a talk button that does not fight the
     * voice-activity setting.
     */
    val pushToTalk: Flow<Boolean> = context.settingsDataStore.data
        .map { it[KEY_PUSH_TO_TALK] ?: true }

    suspend fun setPushToTalk(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_PUSH_TO_TALK] = enabled }
    }

    suspend fun setNoiseSuppression(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_NOISE_SUPPRESSION] = enabled }
    }

    /**
     * Microphone mode. Migrates the legacy boolean: true was push-to-talk;
     * false was an ungated open microphone (the old UI mislabeled it
     * "voice activation", but mapping it to VAD would silence users after
     * upgrade, so it maps to OPEN to keep behavior unchanged).
     *
     * Two legacy keys are honoured: [KEY_PTT_MODE] from the upstream fork and
     * [KEY_PUSH_TO_TALK], which is what this fork stored before microphone
     * modes existed. Both being absent means a fresh install, i.e. PTT.
     */
    val micMode: Flow<MicMode> = context.settingsDataStore.data
        .map { prefs ->
            prefs[KEY_MIC_MODE]?.let { MicMode.from(it) }
                ?: run {
                    val ptt = prefs[KEY_PTT_MODE] ?: prefs[KEY_PUSH_TO_TALK] ?: true
                    if (ptt) MicMode.PTT else MicMode.OPEN
                }
        }

    suspend fun setMicMode(mode: MicMode) {
        context.settingsDataStore.edit { it[KEY_MIC_MODE] = mode.toRaw() }
    }

    /** VAD activation threshold in dBFS. */
    val vadThresholdDb: Flow<Float> = context.settingsDataStore.data
        .map { it[KEY_VAD_THRESHOLD_DB] ?: VadGate.DEFAULT_THRESHOLD_DB }

    suspend fun setVadThresholdDb(db: Float) {
        context.settingsDataStore.edit { it[KEY_VAD_THRESHOLD_DB] = db }
    }
}
