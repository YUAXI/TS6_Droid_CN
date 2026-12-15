package dev.tsdroid.bridge

import org.junit.Assert.*
import org.junit.Test

class VoiceMixerTest {
    @Test fun opposingLoudVoicesCancelWithoutIntermediateClipping() {
        val mix = VoiceMixer(1)
        mix.add(shortArrayOf(30000), 2f)
        mix.add(shortArrayOf(-26000), 2f)
        assertEquals(8000, mix.finish(1f)[0].toInt())
        assertEquals(0, mix.finish(1f)[0].toInt())
    }

    @Test fun masterAndMemberGainApplyBeforeLimiter() {
        val mix = VoiceMixer(2)
        mix.add(shortArrayOf(1000, -1000), 2f)
        mix.add(shortArrayOf(500, -500), 4f)
        assertArrayEquals(shortArrayOf(2000, -2000), mix.finish(.5f))
        repeat(10) { mix.add(shortArrayOf(32767, -32767), 4f) }
        val pcm = mix.finish(8f)
        assertTrue(pcm[0] > 30000 && pcm[1] < -30000)
    }

    @Test fun missingBurstFadesToSilence() {
        val pcm = ShortArray(960) { 12000 }
        VoiceMixer.fadeOut(pcm)
        assertEquals(0, pcm.last().toInt())
        assertTrue(pcm.first() > pcm[480] && pcm[480] > 0)
    }
}
