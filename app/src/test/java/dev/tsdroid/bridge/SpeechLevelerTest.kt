package dev.tsdroid.bridge

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SpeechLevelerTest {
    private val leveler = SpeechLeveler()
    private fun frame(amplitude: Int) = ShortArray(960) {
        (if (it % 2 == 0) amplitude else -amplitude).toShort()
    }

    private fun process(amplitude: Int) = frame(amplitude).also { leveler.apply(it, true) }

    @Test fun raisesQuietVoiceWithBoundedRamp() {
        val before = VadGate.rmsDb(frame(300))
        val first = VadGate.rmsDb(process(300))
        assertTrue(first - before in 0f..1.51f)
        repeat(10) { process(300) }
        val change = VadGate.rmsDb(process(300)) - before
        assertEquals(15f, change, 0.03f)
    }

    @Test fun moderateVoiceApproachesTargetWithoutOverboost() {
        repeat(12) { process(1000) }
        assertEquals(-20f, VadGate.rmsDb(process(1000)), 0.05f)
        assertArrayEquals(frame(9000), process(9000))
    }

    @Test fun silenceAndLowNoiseAreUntouchedEvenAfterSpeech() {
        repeat(12) { process(300) }
        assertArrayEquals(frame(32), process(32))
        assertArrayEquals(frame(0), process(0))
    }

    @Test fun loudOnsetAndNegativeFullScaleNeverWrap() {
        repeat(12) { process(300) }
        val impulse = frame(500)
        impulse[0] = Short.MIN_VALUE
        impulse[1] = Short.MAX_VALUE
        val copy = impulse.copyOf()
        leveler.apply(impulse, true)
        assertArrayEquals(copy, impulse)
        repeat(12) { process(300) }
        val transient = frame(500)
        transient[0] = 12000
        leveler.apply(transient, true)
        assertTrue(transient.all { abs(it.toInt()) <= 29000 })
        assertTrue(transient[0] > 0)
    }

    @Test fun bypassAndResetDoNotCarryOldGainIntoNextPress() {
        val first = process(400)
        repeat(14) { process(400) }
        val bypass = frame(400)
        leveler.apply(bypass, false)
        assertArrayEquals(frame(400), bypass)
        assertArrayEquals(first, process(400))
        repeat(14) { process(400) }
        leveler.reset()
        assertArrayEquals(first, process(400))
    }

    @Test fun manualAttenuationMuteAndPlatformAgcWin() {
        assertTrue(SpeechLeveler.enabled(true, false, 4f))
        assertFalse(SpeechLeveler.enabled(false, false, 4f))
        assertFalse(SpeechLeveler.enabled(true, true, 4f))
        assertFalse(SpeechLeveler.enabled(true, false, 0.75f))
        assertFalse(SpeechLeveler.enabled(true, false, 0f))
    }

    @Test fun levelWindowReportsActualEncodedAudioAndClearsAfterward() {
        val meter = MicLevels()
        meter.capture(frame(328))
        meter.encoded(frame(3277))
        repeat(9) { assertNull(meter.next()) }
        assertEquals(MicLevels.Reading(-40, -20), meter.next())
        repeat(9) { meter.capture(frame(33)); meter.next() }
        assertEquals(MicLevels.Reading(-60, null), meter.next())
        meter.capture(frame(30000))
        meter.encoded(frame(25000))
        meter.reset()
        repeat(9) { meter.next() }
        assertEquals(MicLevels.Reading(-120, null), meter.next())
    }
}
