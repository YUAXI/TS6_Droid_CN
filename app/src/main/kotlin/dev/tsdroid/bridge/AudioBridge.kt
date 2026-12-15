package dev.tsdroid.bridge

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import dev.tslib.AudioConfig
import dev.tslib.OpusCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Arrays
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

class AudioBridge(
    private val context: Context,
    private val tsClient: TsClient,
) {
    companion object {
        private const val TAG = "AudioBridge"
        const val SAMPLE_RATE = 48000
        // Keep playback on the media route used by 2.1.8. Communication playback
        // defaults to the earpiece on some phones. Capture still requests AEC.
        internal const val PLAYBACK_USAGE = AudioAttributes.USAGE_GAME
        const val CODEC_OPUS_VOICE = 4
        const val CODEC_OPUS_MUSIC = 5

        /** Creating a capture effect alone does not guarantee that it is active. */
        internal fun ensureEffectEnabled(isEnabled: () -> Boolean, enable: () -> Unit): Boolean {
            if (!isEnabled()) enable()
            return isEnabled()
        }

        /** Output volume multiplier while another app holds transient focus (can-duck). */
        private const val DUCK_FACTOR = 0.3f

        /**
         * Output gain stage with a soft knee: linear below half scale
         * (unity listening is untouched), smoothly compressed above — an
         * boosted mix tops out near full scale instead of hard-clipping.
         * Slope-continuous at the knee (k=2 keeps the derivative at 1).
         */
        internal fun softClip(x: Float): Short {
            val t = x / 32767f
            val limited = when {
                t > 0.5f -> 0.5f + 0.5f * (1f - 1f / (1f + (t - 0.5f) * 2f))
                t < -0.5f -> -(0.5f + 0.5f * (1f - 1f / (1f + (-t - 0.5f) * 2f)))
                else -> t
            }
            return (limited * 32767f).toInt().toShort()
        }
        private const val FRAME_SIZE_MS = 20
        private const val FRAME_SIZE_SAMPLES = SAMPLE_RATE * FRAME_SIZE_MS / 1000 // 960
        private const val FRAME_SIZE_BYTES = FRAME_SIZE_SAMPLES * 2 // 16-bit PCM = 2 bytes/sample
        private const val TRACK_BUFFER_FRAMES = 3 // Honor the device minimum when larger.

        /**
         * Exact digital silence for this long means the system muted/silenced our
         * capture (another app took the mic, privacy toggle, OEM background policy).
         * A real microphone never returns mathematically zero samples.
         */
        private const val SILENT_FRAMES_BEFORE_RECOVERY = 100 // 100 * 20 ms = 2 s

        /** Empty reads (read() == 0) for this long mean the record stopped delivering. */
        private const val EMPTY_READS_BEFORE_RECOVERY = 25 // 25 * 20 ms = 0.5 s

        /** Ignore recording-configuration callbacks right after a session opens. */
        private const val FRAMES_BEFORE_CONFIG_RECOVERY = 50 // 1 s

        /** Reopen quickly at first, then settle into a slow poll so the mic can come back later. */
        private const val MAX_FAST_RECOVERY_ATTEMPTS = 5
        private const val SLOW_RECOVERY_INTERVAL_MS = 10_000L

        /**
         * The input meter bottoms out here. Mapped from dBFS by [publishInputLevel], a normal
         * speaking voice then lands around the middle of the floating window's ring instead of
         * pinned at either end.
         */
        private const val LEVEL_FLOOR_DB = -55.0

        /** Fast attack, slow release: a meter that drops to zero between syllables reads as broken. */
        private const val LEVEL_ATTACK = 0.6f
        private const val LEVEL_RELEASE = 0.2f

        /** Captured frames per published meter value — 50 Hz of updates is wasted on a ring. */
        private const val LEVEL_FRAMES_PER_UPDATE = 3
    }

    /** Health of the capture path — logged (and available for UI surfacing). */
    enum class MicStatus { IDLE, STARTING, RUNNING, RECOVERING, UNAVAILABLE }

    private val audioConfig = AudioConfig()

    @Volatile private var counters = VoiceCounters()
    private val userQueues = ConcurrentHashMap<Int, VoiceJitterBuffer>()
    private class Speaker(val queue: VoiceJitterBuffer, config: AudioConfig) {
        val decoder = OpusCodec(config)
        val pcm = ShortArray(FRAME_SIZE_SAMPLES)
    }

    // A single wake-up is enough even for simultaneous arrivals from many users.
    private val playbackWake = java.util.concurrent.ArrayBlockingQueue<Boolean>(1)

    @Volatile private var audioTrack: AudioTrack? = null

    private var audioFocusRequest: AudioFocusRequest? = null

    // Retry job for focus acquisition after a permanent loss (the system never
    // dispatches GAIN for those)
    private var focusRetryJob: Job? = null

    // Output pause while another app holds audio focus (navigation, calls…)
    @Volatile
    private var outputSuspendedByFocus = false

    // Output volume reduction while another app plays a short prompt (can-duck)
    @Volatile
    private var duckedByFocus = false


    /**
     * Capture owns its own scope. Handing an Activity/ViewModel scope to the capture
     * loop (as the UI layer used to do) cancels the microphone the moment that scope
     * dies — which silently killed the mic while the app sat in the background, with
     * nothing left to restart it.
     */
    private val captureScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val captureLock = Any()

    @Volatile
    private var mic: MicHandle? = null
    private var captureJob: Job? = null

    /** Bumped on every start/stop so a stale capture loop can never touch newer state. */
    @Volatile
    private var captureGeneration = 0

    internal data class Effects(val aec: Boolean = true, val ns: Boolean = true, val agc: Boolean = false)
    @Volatile internal var effects = Effects()
    @Volatile internal var speechBoost = false
    @Volatile private var levelReading: MicLevels.Reading? = null
    @Volatile private var activeEffects = Effects(false, false, false)

    /** Set by the audio-recording callback when the system silences/reroutes us. */
    @Volatile
    private var recordingConfigDirty = false
    private var recordingCallbackRegistered = false

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @Volatile private var selectedRoute = VoiceRoute.AUTO
    @Volatile private var legacyOutput: android.media.AudioDeviceInfo? = null
    private val router = audioManager?.let { manager ->
        VoiceRouter(manager) { route, device ->
            legacyOutput = if (android.os.Build.VERSION.SDK_INT < 31) device else null
            selectedRoute = route
            playbackWake.offer(true)
        }
    }

    internal fun preferRoute(route: VoiceRoute) { router?.prefer(route) }
    internal fun awaitChannel(waiting: Boolean, confirmed: Boolean = true) {
        transmit.restoreChannel(waiting, confirmed)
        syncMute()
    }

    internal fun startSession() {
        counters = VoiceCounters()
        router?.start()
        requestAudioFocus()
    }

    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            val sessionId = mic?.record?.audioSessionId ?: return
            val own = configs.firstOrNull { it.clientAudioSessionId == sessionId } ?: return
            if (own.isClientSilenced) {
                Log.w(TAG, "System silenced our microphone (session=$sessionId); scheduling recovery")
                recordingConfigDirty = true
            } else {
                Log.i(TAG, "Audio recording config changed (session=$sessionId, silenced=false)")
            }
        }
    }

    // Dedicated single-thread scope for audio playback
    @OptIn(ExperimentalCoroutinesApi::class)
    private val playbackScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1)
    )

    @Volatile
    var gainFactor: Float = 1.0f

    /**
     * Manual mic gain multiplier applied to captured samples before VAD and
     * encoding. 1.0 = unity; 0 = mic off (the capture loop skips VAD and
     * transmission entirely); values above 1 are soft-clipped against
     * full scale so a loud room cannot hard-clip the boosted signal.
     */
    @Volatile
    private var micGainFactor: Float = 1.0f

    private val transmit = TransmitGate()
    @Volatile private var vadThresholdDb = VadGate.DEFAULT_THRESHOLD_DB

    internal fun configureInput(mode: MicMode, gain: Float, threshold: Float) {
        micGainFactor = gain
        vadThresholdDb = threshold
        transmit.configure(mode, gain == 0f)
        syncMute()
    }

    // Written from the service thread, read from the native audio pump thread
    // (incoming frames now arrive on that thread through [audioSink]).
    @Volatile
    private var mutedUserIds: Set<Int> = emptySet()

    // Per-user linear playback gain (keyed by client id, session-scoped)
    private val userGains = ConcurrentHashMap<Int, Float>()

    fun setUserGainDb(userId: Int, db: Float) {
        if (db == 0f) userGains.remove(userId) else userGains[userId] = VadGate.dbToGain(db)
    }

    /**
     * Drop queues, decoders and gains for clients that are no longer on the
     * server, so recycled client ids never inherit old state.
     */
    fun pruneUsers(activeIds: Set<Int>) {
        if (userQueues.keys.retainAll(activeIds)) playbackWake.offer(true)
        userGains.keys.retainAll(activeIds)
    }

    private val _isMuted = MutableStateFlow(true) // Start muted (PTT default)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isOutputMuted = MutableStateFlow(false)
    val isOutputMuted: StateFlow<Boolean> = _isOutputMuted.asStateFlow()

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _isLocalVoiceActive = MutableStateFlow(false)
    val isLocalVoiceActive: StateFlow<Boolean> = _isLocalVoiceActive.asStateFlow()

    /**
     * How loud the microphone is hearing us, 0..1, while we are transmitting.
     *
     * A boolean "is speaking" leaves the user guessing whether their voice is actually getting
     * through, so the floating window draws this instead of an on/off dot. Written from the
     * capture loop, read by the overlay.
     */
    private val _inputLevel = MutableStateFlow(0f)
    val inputLevel: StateFlow<Float> = _inputLevel.asStateFlow()

    /** Smoothing state for [inputLevel]; only ever touched by the capture loop. */
    @Volatile
    private var smoothedLevel = 0f

    @Volatile
    private var levelFrameCount = 0

    private val _micStatus = MutableStateFlow(MicStatus.IDLE)
    val micStatus: StateFlow<MicStatus> = _micStatus.asStateFlow()

    fun initialize() {
        tsClient.setAudioSink(audioSink)
        startPlaybackLoop()
    }

    // Native callback never blocks on decoding, mixing or AudioTrack.
    private val audioSink = object : dev.tslib.AudioSink {
        override fun onAudioFrame(userId: Int, seq: Int, data: ByteArray, isWhisper: Boolean) {
            if (data.isEmpty() || userId in mutedUserIds || _isOutputMuted.value ||
                gainFactor == 0f || outputSuspendedByFocus) return
            val stats = counters
            stats.received.incrementAndGet()
            userQueues.getOrPut(userId) { VoiceJitterBuffer(stats) }
                .offer(seq, data, SystemClock.elapsedRealtime())
            playbackWake.offer(true)
        }
    }

    /**
     * Start microphone capture.
     *
     * The capture loop owns its own scope and rebuilds the [AudioRecord] by itself
     * whenever the system takes the microphone away, so callers never pass a scope
     * and the mic can no longer be killed by a dead Activity/ViewModel scope.
     */
    @SuppressLint("MissingPermission")
    fun startCapture() {
        synchronized(captureLock) {
            if (_isCapturing.value) return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Cannot start capture: RECORD_AUDIO permission is missing")
                return
            }

            recordingConfigDirty = false
            _isCapturing.value = true
            _micStatus.value = MicStatus.STARTING
            val generation = ++captureGeneration
            registerRecordingCallback()
            captureJob = captureScope.launch { runCaptureLoop(generation) }
            Log.i(TAG, "Capture requested (generation=$generation)")
        }
    }

    fun stopCapture() {
        transmit.switch()
        _isMuted.value = true
        router?.stop()
        abandonAudioFocus()
        userQueues.clear()
        playbackWake.offer(true)
        val job: Job?
        val handle: MicHandle?
        synchronized(captureLock) {
            if (!_isCapturing.value && mic == null && captureJob == null) {
                _micStatus.value = MicStatus.IDLE
                return
            }
            _isCapturing.value = false
            captureGeneration++ // Invalidate the running loop
            job = captureJob
            captureJob = null
            handle = mic
            mic = null
            unregisterRecordingCallback()
        }
        // Stopping the record also unblocks a read() parked in the capture loop, which
        // then releases the record itself. A delayed idempotent close covers the case
        // where that loop is wedged inside read().
        handle?.requestStop()
        job?.cancel()
        if (handle != null) {
            captureScope.launch {
                delay(500)
                handle.close()
            }
        }
        _isLocalVoiceActive.value = false
        resetInputLevel()
        _micStatus.value = MicStatus.IDLE
        Log.i(TAG, "Capture stopped")
    }

    /**
     * Supervises one microphone session at a time. Whenever the capture path stops
     * delivering real audio the record is closed and reopened, with backoff, so a
     * silenced or revoked microphone recovers on its own instead of staying dead
     * until the user reconnects.
     */
    private suspend fun runCaptureLoop(generation: Int) {
        var failures = 0
        Log.i(TAG, "Capture loop started (generation=$generation)")
        try {
            while (isLoopActive() && isCurrentGeneration(generation) && _isCapturing.value) {
                val handle = try {
                    openMicrophone()
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    failures++
                    Log.e(TAG, "Microphone open failed (attempt $failures)", t)
                    _micStatus.value =
                        if (failures > MAX_FAST_RECOVERY_ATTEMPTS) MicStatus.UNAVAILABLE
                        else MicStatus.RECOVERING
                    if (recoveryDelay(failures, generation)) break
                    continue
                }

                if (!isCurrentGeneration(generation) || !_isCapturing.value) {
                    handle.close()
                    break
                }

                mic = handle
                _micStatus.value = MicStatus.RUNNING
                failures = 0
                Log.i(
                    TAG,
                    "Microphone open (session=${handle.record.audioSessionId}, " +
                        "source=${handle.record.audioSource}, state=${handle.record.state})",
                )

                val outcome = try {
                    pumpFrames(handle, generation)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.e(TAG, "Capture loop error", t)
                    CaptureOutcome.RECOVER
                } finally {
                    if (mic === handle) mic = null
                    handle.close()
                }

                if (outcome == CaptureOutcome.STOP) break
                if (!isCurrentGeneration(generation) || !_isCapturing.value) break

                failures++
                _micStatus.value =
                    if (failures > MAX_FAST_RECOVERY_ATTEMPTS) MicStatus.UNAVAILABLE
                    else MicStatus.RECOVERING
                Log.w(TAG, "Rebuilding microphone (attempt $failures)")
                if (recoveryDelay(failures, generation)) break
            }
        } finally {
            if (isCurrentGeneration(generation)) {
                _isCapturing.value = false
                _isLocalVoiceActive.value = false
                resetInputLevel()
                _micStatus.value = MicStatus.IDLE
            }
            Log.i(TAG, "Capture loop finished (generation=$generation)")
        }
    }

    /** Reads frames and sends them; returns RECOVER when the capture path went bad. */
    private suspend fun pumpFrames(handle: MicHandle, generation: Int): CaptureOutcome {
        val record = handle.record
        // Codec prediction state and VAD pre-roll must not cross recipients.
        var codec: OpusCodec? = null
        try {
            val vadGate = VadGate()
            val leveler = SpeechLeveler()
            val levels = MicLevels()
            var previous: TransmitGate.Ticket? = null
            val buffer = ShortArray(FRAME_SIZE_SAMPLES)
            val encoderInput = ByteArray(FRAME_SIZE_BYTES)
            var silentFrames = 0
            var emptyReads = 0
            var framesInSession = 0
            var lastManualGain = -1f
            var lastBoost = false

            while (isLoopActive() && isCurrentGeneration(generation) && _isCapturing.value) {
                if (handle.applied != effects) applyEffects(handle)
                val ticket = transmit.ticket
                val micGain = micGainFactor
                val boost = SpeechLeveler.enabled(speechBoost, activeEffects.agc, micGain)
                if (lastManualGain != micGain || lastBoost != boost) {
                    // Only settings are logged. Speech levels stay in the in-memory meter.
                    Log.i(TAG, "Mic gain: manual=$micGain softwareBoost=$boost systemAgc=${activeEffects.agc}")
                    lastManualGain = micGain
                    lastBoost = boost
                    leveler.reset()
                    levels.reset()
                    levelReading = null
                }
                if (previous !== ticket) {
                    // The hardware ring may contain samples from before the switch.
                    // Drain only what is already buffered; never wait for a new frame.
                    if (previous != null && !ticket.muted) {
                        var remaining = record.bufferSizeInFrames
                        while (remaining > 0) {
                            val drained = record.read(buffer, 0, minOf(remaining, buffer.size), AudioRecord.READ_NON_BLOCKING)
                            if (drained <= 0) break
                            remaining -= drained
                        }
                    }
                    vadGate.reset()
                    leveler.reset()
                    levels.reset()
                    levelReading = null
                    silentFrames = 0
                    previous = ticket
                    codec?.close()
                    codec = null
                }
                val read = try {
                    record.read(buffer, 0, FRAME_SIZE_SAMPLES)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.e(TAG, "Microphone read failed", t)
                    return CaptureOutcome.RECOVER
                }

                if (read < 0) {
                    Log.e(TAG, "Microphone read returned error $read")
                    return CaptureOutcome.RECOVER
                }

                if (read == 0) {
                    // An empty read means the record is stopped or no longer fed.
                    emptyReads++
                    if (emptyReads >= EMPTY_READS_BEFORE_RECOVERY) {
                        Log.w(TAG, "Microphone stopped delivering samples ($emptyReads empty reads)")
                        return CaptureOutcome.RECOVER
                    }
                    delay(FRAME_SIZE_MS.toLong()) // Avoid a hot spin
                    continue
                }

                emptyReads = 0
                framesInSession++
                if (read < FRAME_SIZE_SAMPLES) {
                    Arrays.fill(buffer, read, FRAME_SIZE_SAMPLES, 0.toShort())
                }

                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    Log.w(TAG, "Microphone is no longer recording (state=${record.recordingState})")
                    return CaptureOutcome.RECOVER
                }

                if (recordingConfigDirty && framesInSession > FRAMES_BEFORE_CONFIG_RECOVERY) {
                    recordingConfigDirty = false
                    Log.w(TAG, "Audio recording configuration changed; rebuilding microphone")
                    return CaptureOutcome.RECOVER
                }

                if (transmit.accepts(ticket) && isCurrentGeneration(generation)) {
                    // Microphone gain is applied before the VAD gate and the encoder
                    // so "turn it up and be heard" behaves the same in every mic mode.
                    // (micGainFactor == 0 means the user pulled the slider to 0%.)
                    levels.capture(buffer)
                    if (micGain != 1f) {
                        for (i in 0 until read) {
                            // softClip keeps a boosted signal from wrapping around
                            buffer[i] = softClip(buffer[i] * micGain)
                        }
                    }

                    var energy = 0L
                    for (i in 0 until read) {
                        energy += buffer[i].toLong() * buffer[i].toLong()
                    }
                    val rms = Math.sqrt(energy.toDouble() / read)
                    publishInputLevel(rms)

                    if (isDigitalSilence(buffer, read)) {
                        silentFrames++
                        if (silentFrames >= SILENT_FRAMES_BEFORE_RECOVERY) {
                            Log.w(
                                TAG,
                                "Microphone is delivering digital silence " +
                                    "(${silentFrames * FRAME_SIZE_MS} ms); rebuilding",
                            )
                            return CaptureOutcome.RECOVER
                        }
                    } else {
                        silentFrames = 0
                    }

                    val encoder = codec ?: OpusCodec(audioConfig).also { codec = it }
                    fun send(frame: ShortArray) {
                        if (!transmit.accepts(ticket)) return
                        leveler.apply(frame, boost)
                        try {
                            val encoded = encoder.encode(shortsToBytes(frame, encoderInput))
                            levels.encoded(frame)
                            tsClient.sendAudio(encoded, CODEC_OPUS_VOICE, transmit, ticket, counters)
                        } catch (e: Exception) {
                            reportEncodeError(e)
                        }
                    }
                    if (ticket.mode == MicMode.VAD && ticket.route == TransmitGate.Route.CHANNEL) {
                        vadGate.openThresholdDb = vadThresholdDb
                        val toSend = vadGate.process(buffer, SystemClock.elapsedRealtime())
                        if (toSend == null) leveler.reset() else for (frame in toSend) send(frame)
                        _isLocalVoiceActive.value = vadGate.isActive
                    } else {
                        _isLocalVoiceActive.value = rms > 150.0
                        send(buffer)
                    }
                    levels.next()?.let { levelReading = it }
                } else {
                    silentFrames = 0
                    vadGate.reset()
                    _isLocalVoiceActive.value = false
                    resetInputLevel()
                }
            }
            return CaptureOutcome.STOP
        } finally {
            codec?.close()
        }
    }

    /**
     * Publishes the microphone's loudness for the floating window's meter.
     *
     * dBFS mapped from [LEVEL_FLOOR_DB] and then square-rooted, so a quiet voice still moves the
     * ring visibly. Smoothed with a fast attack and a slow release, and published once every
     * [LEVEL_FRAMES_PER_UPDATE] frames: the capture loop runs at 50 Hz and every published value
     * redraws the bubble.
     */
    private fun publishInputLevel(rms: Double) {
        val db = 20.0 * log10((rms / 32768.0).coerceAtLeast(1e-7))
        val target = sqrt(((db - LEVEL_FLOOR_DB) / -LEVEL_FLOOR_DB).coerceIn(0.0, 1.0)).toFloat()
        val rate = if (target > smoothedLevel) LEVEL_ATTACK else LEVEL_RELEASE
        smoothedLevel += (target - smoothedLevel) * rate
        if (++levelFrameCount >= LEVEL_FRAMES_PER_UPDATE) {
            levelFrameCount = 0
            _inputLevel.value = smoothedLevel
        }
    }

    /** Nothing is being transmitted, so the meter reads zero — immediately. */
    private fun resetInputLevel() {
        levelReading = null
        smoothedLevel = 0f
        levelFrameCount = 0
        if (_inputLevel.value != 0f) _inputLevel.value = 0f
    }

    @SuppressLint("MissingPermission")
    private fun openMicrophone(): MicHandle {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, FRAME_SIZE_BYTES * 4),
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            val state = record.state
            runCatching { record.release() }
            throw IllegalStateException("AudioRecord is not initialized (state=$state)")
        }
        val handle = MicHandle(record)
        try {
            val id = record.audioSessionId
            handle.echoCanceler = runCatching { AcousticEchoCanceler.create(id) }.getOrNull()
            handle.noiseSuppressor = runCatching { NoiseSuppressor.create(id) }.getOrNull()
            handle.gainControl = runCatching { AutomaticGainControl.create(id) }.getOrNull()
            applyEffects(handle)
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                "AudioRecord did not start recording (state=${record.recordingState})"
            }
            return handle
        } catch (t: Throwable) {
            handle.close()
            throw t
        }
    }

    // Only the capture worker touches effect instances, including live setting changes.
    private fun applyEffects(handle: MicHandle) {
        val desired = effects
        fun apply(effect: AudioEffect?, requested: Boolean): Boolean {
            if (effect == null) return false
            return try {
                if (requested) ensureEffectEnabled({ effect.enabled }) { effect.setEnabled(true) }
                else {
                    if (effect.enabled) effect.setEnabled(false)
                    effect.enabled
                }
            } catch (e: Exception) {
                Log.w(TAG, "Audio effect control unavailable", e)
                false
            }
        }
        activeEffects = Effects(
            apply(handle.echoCanceler, desired.aec),
            apply(handle.noiseSuppressor, desired.ns),
            apply(handle.gainControl, desired.agc),
        )
        handle.applied = desired
        Log.i(TAG, "Audio effects requested=$desired active=$activeEffects")
    }

    /** @return true when the loop must stop instead of retrying. */
    private suspend fun recoveryDelay(failures: Int, generation: Int): Boolean {
        if (!isCurrentGeneration(generation) || !_isCapturing.value) return true
        val waitMs = if (failures <= MAX_FAST_RECOVERY_ATTEMPTS) {
            failures * 500L
        } else {
            SLOW_RECOVERY_INTERVAL_MS
        }
        logMicrophoneEnvironment(failures)
        delay(waitMs)
        return !isCurrentGeneration(generation) || !_isCapturing.value
    }

    private fun logMicrophoneEnvironment(failures: Int) {
        try {
            val muteState = audioManager?.let { manager ->
                runCatching { manager.isMicrophoneMute }.getOrNull()
            }
            Log.w(
                TAG,
                "Microphone unavailable (attempt $failures): systemMicMute=$muteState, " +
                    "permission=${ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)}",
            )
        } catch (_: Throwable) {
        }
    }

    private fun isCurrentGeneration(generation: Int) = captureGeneration == generation

    /** Cancellation state of the capture coroutine (these helpers have no scope receiver). */
    private suspend fun isLoopActive() = currentCoroutineContext().isActive

    /** True only for mathematically silent frames (a silenced client), not a quiet room. */
    private fun isDigitalSilence(buffer: ShortArray, count: Int): Boolean {
        for (i in 0 until count) {
            if (buffer[i].toInt() != 0) return false
        }
        return true
    }

    private fun registerRecordingCallback() {
        val manager = audioManager ?: return
        if (recordingCallbackRegistered) return
        try {
            manager.registerAudioRecordingCallback(recordingCallback, Handler(Looper.getMainLooper()))
            recordingCallbackRegistered = true
            Log.d(TAG, "Audio recording callback registered")
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to register audio recording callback", e)
        }
    }

    private fun unregisterRecordingCallback() {
        val manager = audioManager ?: return
        if (!recordingCallbackRegistered) return
        recordingCallbackRegistered = false
        try {
            manager.unregisterAudioRecordingCallback(recordingCallback)
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to unregister audio recording callback", e)
        }
    }

    private enum class CaptureOutcome { STOP, RECOVER }

    /**
     * Hold audio focus for the duration of a voice session: without it, incoming
     * calls, navigation prompts and other media apps play over (or under) the
     * voice stream with no coordination.
     */
    private fun requestAudioFocus() {
        if (audioFocusRequest != null) return
        val manager = audioManager
        if (manager == null) {
            Log.w(TAG, "No AudioManager; skipping audio focus request")
            return
        }
        val focusAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            when (change) {
                // Permanent loss never gets a GAIN callback afterwards — duck the
                // output and keep re-requesting in the background until focus comes
                // back, so a finished call or closed media app restores full volume
                // without needing a reconnect.
                AudioManager.AUDIOFOCUS_LOSS -> {
                    duckedByFocus = true
                    suspendOutput(false)
                    startFocusRetry()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> suspendOutput(true)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> duckedByFocus = true
                AudioManager.AUDIOFOCUS_GAIN -> {
                    duckedByFocus = false
                    suspendOutput(false)
                    focusRetryJob?.cancel()
                    focusRetryJob = null
                }
            }
        }
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(focusAttributes)
            .setOnAudioFocusChangeListener(listener)
            .build()
        // Keep the request object even when denied: the retry loop re-uses it
        audioFocusRequest = request
        if (manager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.w(TAG, "Audio focus not granted; ducking output until focus is available")
            duckedByFocus = true
            startFocusRetry()
        }
    }

    /** Re-request focus with exponential backoff until it is granted again. */
    private fun startFocusRetry() {
        if (focusRetryJob?.isActive == true) return
        focusRetryJob = captureScope.launch {
            var backoffMs = 2_000L
            while (isActive && _isCapturing.value) {
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
                val manager = audioManager ?: break
                val request = audioFocusRequest ?: break
                if (manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    Log.i(TAG, "Audio focus regained after retry")
                    duckedByFocus = false
                    suspendOutput(false)
                    break
                }
            }
        }
    }

    private fun abandonAudioFocus() {
        focusRetryJob?.cancel()
        focusRetryJob = null
        audioFocusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        audioFocusRequest = null
        suspendOutput(false)
        duckedByFocus = false
    }

    private fun suspendOutput(suspend: Boolean) {
        if (outputSuspendedByFocus == suspend) return
        outputSuspendedByFocus = suspend
        if (suspend) {
            // Discard anything queued — a resume after a focus gap must not replay
            // audio the user has already missed.
            userQueues.values.forEach { it.clear() }
            playbackWake.offer(true)
        }
    }

    /** Owns one [AudioRecord]; [close] is idempotent so either owner may call it. */
    private class MicHandle(val record: AudioRecord) {
        var echoCanceler: AudioEffect? = null
        var noiseSuppressor: AudioEffect? = null
        var gainControl: AudioEffect? = null
        var applied: Effects? = null
        private val closed = AtomicBoolean(false)
        private val stopped = AtomicBoolean(false)

        /** Unblocks a read() parked on this record without releasing it. */
        fun requestStop() {
            if (!stopped.compareAndSet(false, true)) return
            runCatching { record.stop() }.onFailure { Log.w(TAG, "AudioRecord.stop failed", it) }
        }

        fun close() {
            requestStop()
            if (!closed.compareAndSet(false, true)) return
            runCatching { echoCanceler?.release() }
            runCatching { noiseSuppressor?.release() }
            runCatching { gainControl?.release() }
            runCatching { record.release() }.onFailure { Log.w(TAG, "AudioRecord.release failed", it) }
        }
    }

    private var trackRoute: VoiceRoute? = null
    private var preferredId: Int? = null

    private fun closeTrack() {
        val old = audioTrack
        audioTrack = null
        runCatching { old?.pause() }
        runCatching { old?.flush() }
        runCatching { old?.release() }
        trackRoute = null
    }

    private fun initAudioTrack() {
        trackRoute = selectedRoute
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        audioTrack = runCatching { buildAudioTrack(minBuf, lowLatency = true) }
            .onFailure { Log.w(TAG, "Low-latency voice track rejected", it) }.getOrNull()
        if (audioTrack?.state != AudioTrack.STATE_INITIALIZED) {
            // Some devices reject PERFORMANCE_MODE_LOW_LATENCY for voice-usage
            // tracks — fall back to a plain track rather than going silent
            Log.w(TAG, "Low-latency voice track not initialized; retrying without performance mode")
            audioTrack?.release()
            audioTrack = buildAudioTrack(minBuf, lowLatency = false)
        }
        val output = legacyOutput
        preferredId = output?.id
        if (output != null && audioTrack?.setPreferredDevice(output) != true) {
            Log.w(TAG, "Preferred audio output unavailable")
        }
        audioTrack?.play()
    }

    private fun buildAudioTrack(minBuf: Int, lowLatency: Boolean): AudioTrack {
        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (trackRoute == VoiceRoute.AUTO) PLAYBACK_USAGE else AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, FRAME_SIZE_BYTES * TRACK_BUFFER_FRAMES))
        if (lowLatency) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        return builder.build()
    }

    /**
     * Playback loop: decodes one opus frame per user, mixes PCM, writes
     * one combined frame to AudioTrack. All decoder access is on this
     * single thread so no synchronization is needed on decoders.
     */
    private fun startPlaybackLoop() {
        playbackScope.launch {
            val mixer = VoiceMixer(FRAME_SIZE_SAMPLES)
            val speakers = mutableMapOf<Int, Speaker>()
            var nextMix = 0L
            try {
                while (isActive) {
                    if (trackRoute != selectedRoute || preferredId != legacyOutput?.id || _isOutputMuted.value || outputSuspendedByFocus ||
                        !tsClient.isConnected) {
                        if (audioTrack != null) closeTrack()
                    }
                    // Decoder creation, use and destruction all run on this single worker.
                    speakers.entries.removeAll { (id, speaker) ->
                        (userQueues[id] !== speaker.queue).also { stale ->
                            if (stale) runCatching { speaker.decoder.close() }
                        }
                    }
                    val now = SystemClock.elapsedRealtime()
                    val wait = userQueues.values.minOfOrNull { it.waitMs(now) } ?: Long.MAX_VALUE
                    if (wait == Long.MAX_VALUE) {
                        playbackWake.take()
                        continue
                    }
                    if (wait > 0 || nextMix > now) {
                        playbackWake.poll(maxOf(wait, nextMix - now), java.util.concurrent.TimeUnit.MILLISECONDS)
                        continue
                    }

                    var count = 0
                    for ((id, queue) in userQueues) {
                        val frame = queue.poll(now) ?: continue
                        if (id in mutedUserIds || queue !== userQueues[id]) continue
                        try {
                            val speaker = speakers.getOrPut(id) { Speaker(queue, audioConfig) }
                            if (speaker.queue !== queue) continue
                            val data = frame.data
                            if (data == null) {
                                VoiceMixer.fadeOut(speaker.pcm)
                            } else {
                                val decoded = if (frame.fec) {
                                    counters.fecAttempts.incrementAndGet()
                                    speaker.decoder.decodePrevious(data)
                                } else speaker.decoder.decode(data)
                                bytesToShorts(decoded, speaker.pcm)
                            }
                            mixer.add(speaker.pcm, userGains[id] ?: 1f)
                            count++
                        } catch (e: Exception) {
                            if (counters.decodeErrors.incrementAndGet() % 100 == 1L) Log.w(TAG, "Opus decode failed", e)
                            speakers.remove(id)?.let { runCatching { it.decoder.close() } }
                        }
                    }
                    if (count == 0) continue
                    nextMix = maxOf(nextMix + FRAME_SIZE_MS, now + FRAME_SIZE_MS - 2)
                    val pcm = mixer.finish(gainFactor * if (duckedByFocus) DUCK_FACTOR else 1f)
                    if (_isOutputMuted.value || outputSuspendedByFocus || !tsClient.isConnected) continue
                    try {
                        if (audioTrack == null) initAudioTrack()
                        check(audioTrack?.write(pcm, 0, pcm.size) == pcm.size)
                    } catch (e: Exception) {
                        counters.playbackErrors.incrementAndGet()
                        Log.w(TAG, "Restarting failed playback track", e)
                        closeTrack()
                        userQueues.values.forEach { it.clear() }
                        delay(250)
                    }
                }
            } finally {
                speakers.values.forEach { runCatching { it.decoder.close() } }
                closeTrack()
            }
        }
    }

    private fun reportEncodeError(error: Exception) {
        if (counters.encodeErrors.incrementAndGet() % 100 == 1L) Log.w(TAG, "Opus encode failed", error)
    }

    fun setMutedUserIds(userIds: Set<Int>) {
        mutedUserIds = userIds
        userIds.forEach { userQueues.remove(it) }
        playbackWake.offer(true)
    }

    internal data class Diagnostics(
        val input: Int?, val output: Int?, val effects: Effects?, val ticket: TransmitGate.Ticket,
        val levels: MicLevels.Reading?, val manualGain: Float, val softwareBoost: Boolean,
        val sent: Long, val received: Long, val missing: Long, val dropped: Long, val fec: Long,
        val bufferMs: Int?, val encodeErrors: Long, val decodeErrors: Long, val playbackErrors: Long,
    )

    internal fun diagnostics(): Diagnostics {
        val stats = counters
        val handle = mic
        return Diagnostics(
            runCatching { handle?.record?.routedDevice?.type }.getOrNull(),
            runCatching { audioTrack?.routedDevice?.type }.getOrNull(),
            activeEffects.takeIf { handle != null }, transmit.ticket,
            levelReading.takeIf { handle != null && !transmit.ticket.muted }, micGainFactor,
            handle != null && SpeechLeveler.enabled(speechBoost, activeEffects.agc, micGainFactor),
            stats.sent.get(), stats.received.get(), stats.missing.get(), stats.discarded.get(),
            stats.fecAttempts.get(), userQueues.values.maxOfOrNull { it.targetMs },
            stats.encodeErrors.get(), stats.decodeErrors.get(), stats.playbackErrors.get(),
        )
    }

    private fun syncMute() {
        val muted = transmit.ticket.muted
        if (_isMuted.value == muted) return
        _isMuted.value = muted
        tsClient.setInputMuted(muted)
    }

    internal fun newSession() {
        transmit.newSession()
        syncMute()
    }

    fun setMuted(muted: Boolean) {
        transmit.mute(muted)
        syncMute()
    }

    fun toggleMute() = setMuted(!_isMuted.value)

    fun setForcedMuted(muted: Boolean) {
        transmit.force(muted)
        syncMute()
    }

    internal fun routeVoice(targets: WhisperVoiceTargets, whisper: Boolean, done: (Boolean) -> Unit) {
        val id = transmit.switch()
        syncMute()
        tsClient.routeVoice(targets) { success ->
            if (transmit.complete(id, whisper, success)) {
                syncMute()
                if (!success) android.widget.Toast.makeText(
                    context, dev.tsdroid.han.R.string.voice_route_failed, android.widget.Toast.LENGTH_LONG
                ).show()
                done(success)
            }
        }
    }

    fun setOutputMuted(muted: Boolean) {
        _isOutputMuted.value = muted
        // When output is muted, clear all queued audio so nothing plays
        if (muted) {
            userQueues.values.forEach { it.clear() }
            playbackWake.offer(true)
        }
    }

    fun toggleOutputMute() {
        setOutputMuted(!_isOutputMuted.value)
    }

    suspend fun release() {
        stopCapture()
        playbackScope.cancel()
        playbackWake.offer(true)
        runCatching { audioTrack?.stop() }
        // A codec must outlive the last JNI call made by either audio loop.
        playbackScope.coroutineContext.job.join()
        captureScope.coroutineContext.job.cancelAndJoin()
        userQueues.clear()
    }

    private fun shortsToBytes(shorts: ShortArray, bytes: ByteArray): ByteArray {
        for (i in shorts.indices) {
            bytes[i * 2] = (shorts[i].toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (shorts[i].toInt() shr 8 and 0xFF).toByte()
        }
        return bytes
    }

    private fun bytesToShorts(bytes: ByteArray, out: ShortArray) {
        val count = minOf(bytes.size / 2, out.size)
        for (i in 0 until count) {
            out[i] = ((bytes[i * 2].toInt() and 0xFF) or
                    (bytes[i * 2 + 1].toInt() shl 8)).toShort()
        }
        // A short decode must not replay the tail of the previous frame.
        Arrays.fill(out, count, out.size, 0.toShort())
    }
}
