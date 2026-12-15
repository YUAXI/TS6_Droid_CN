package dev.tsdroid.bridge

import org.junit.Assert.*
import org.junit.Test

class VoiceJitterBufferTest {
    private val stats = VoiceCounters()
    private val queue = VoiceJitterBuffer(stats)
    private fun send(i: Int, t: Long) = queue.offer(i, byteArrayOf(i.toByte()), t)
    private fun take(t: Long) = queue.poll(t)!!.data!!.single().toInt() and 255

    @Test fun reorderIncludingInitialPacketsAndWrap() {
        send(0, 0)
        send(65535, 4)
        send(1, 12)
        assertNull(queue.poll(19))
        assertEquals(255, take(20))
        assertEquals(0, take(40))
        assertEquals(1, take(60))
        assertEquals(0L, stats.missing.get())
    }

    @Test fun nextPacketCanSupplyFecAndStillPlaysNormally() {
        send(8, 0)
        send(10, 35)
        assertEquals(8, take(20))
        val repair = queue.poll(40)!!
        assertTrue(repair.fec)
        assertEquals(10, repair.data!!.first().toInt())
        assertEquals(10, take(60))
        assertEquals(1L, stats.missing.get())
        assertNull(queue.poll(200))
    }

    @Test fun duplicatesAndLatePacketsDoNotRewind() {
        send(1, 0)
        send(1, 5)
        take(20)
        send(1, 25)
        assertEquals(2L, stats.discarded.get())
        assertNull(queue.poll(50))
    }

    @Test fun longGapAndNewBurstDoNotPlayStaleSpeech() {
        send(1, 0)
        send(7, 10)
        take(20)
        assertNull(queue.poll(40)!!.data)
        assertEquals(7, take(60))
        assertEquals(5L, stats.missing.get())
        send(1, 600)
        assertEquals(1, take(700))
        assertEquals(5L, stats.missing.get())
    }

    @Test fun jitterRaisesTargetAndStableNetworkReducesIt() {
        repeat(16) { send(it, (it / 2) * 40L + it % 2) }
        val peak = queue.targetMs
        assertTrue(peak in 21..80)
        repeat(60) { send(it + 16, 320L + it * 20) }
        assertTrue(queue.targetMs < peak)
        assertTrue(stats.discarded.get() > 0)
        assertEquals(58, take(1600))
    }

    @Test fun clearDropsQueuedSpeechAndResetsSequence() {
        send(98, 0)
        queue.clear()
        assertEquals(Long.MAX_VALUE, queue.waitMs(40))
        send(4, 50)
        assertEquals(4, take(70))
    }
}
