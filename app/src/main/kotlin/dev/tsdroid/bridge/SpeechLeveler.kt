package dev.tsdroid.bridge

import kotlin.math.abs
import kotlin.math.roundToInt

/** One instance per capture. Runs after VAD so amplification cannot open the microphone. */
internal class SpeechLeveler {
    companion object {
        fun enabled(requested: Boolean, systemAgc: Boolean, manualGain: Float) =
            requested && !systemAgc && manualGain >= 1f
    }

    private var boostDb = 0f
    private var previousGain = 1f

    fun reset() {
        boostDb = 0f
        previousGain = 1f
    }

    /** 20 ms of mono PCM with the user's manual gain already applied. */
    fun apply(frame: ShortArray, enabled: Boolean) {
        if (!enabled) {
            reset()
            return
        }
        val level = VadGate.rmsDb(frame)
        // Below -54 dBFS, leave the noise floor alone. Taper amplification for
        // very quiet input. A louder syllable immediately reduces the target.
        val requested = minOf(-20f - level, (level + 54f) * 1.25f, 15f).coerceAtLeast(0f)
        boostDb = minOf(requested, boostDb + 1.5f)
        val peak = frame.maxOf { abs(it.toInt()) }
        val headroom = (29000f / peak.coerceAtLeast(1)).coerceAtLeast(1f)
        val gain = minOf(VadGate.dbToGain(boostDb), headroom)
        // Never use the previous frame's gain on a sudden loud onset.
        val start = minOf(previousGain, gain)
        previousGain = gain
        if (gain == 1f) return
        val step = (gain - start) / frame.size
        for (i in frame.indices) {
            // Headroom was established against the whole frame. Do not apply
            // the manual gain stage's soft knee a second time.
            frame[i] = (frame[i] * (start + (i + 1) * step)).roundToInt().toShort()
        }
    }
}

/** Highest frame RMS in a short window. No audio samples are retained. */
internal class MicLevels {
    data class Reading(val inputDb: Int, val outputDb: Int?)
    private var input = -120f
    private var output: Float? = null
    private var frames = 0

    fun capture(samples: ShortArray) {
        input = maxOf(input, VadGate.rmsDb(samples))
    }

    fun encoded(samples: ShortArray) {
        output = maxOf(output ?: -120f, VadGate.rmsDb(samples))
    }

    fun next(): Reading? {
        if (++frames < 10) return null
        val reading = Reading(input.roundToInt(), output?.roundToInt())
        reset()
        return reading
    }

    fun reset() {
        input = -120f
        output = null
        frames = 0
    }
}
