package dev.tsdroid.bridge

import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

internal class VoiceCounters {
    val sent = AtomicLong()
    val received = AtomicLong()
    val missing = AtomicLong()
    val discarded = AtomicLong()
    val fecAttempts = AtomicLong()
    val decodeErrors = AtomicLong()
    val encodeErrors = AtomicLong()
    val playbackErrors = AtomicLong()
}

/**
 * One 16-bit sequence space per speaker. A gap counts only when a newer packet
 * exists. Silence at the end of a talk burst must never generate endless PLC.
 * Time is monotonic milliseconds. Only the mixer consumes frames.
 */
internal class VoiceJitterBuffer(private val stats: VoiceCounters) {
    data class Frame(val data: ByteArray?, val fec: Boolean = false)

    private val pending = HashMap<Int, ByteArray>()
    private var expected = 0
    private var started = false
    private var lastArrival = -1L
    private var lastSeq = 0
    private var jitter = 0.0
    private var readyAt = 0L

    @Volatile var targetMs = 20
        private set

    private fun distance(a: Int, b: Int) = (a - b).toShort().toInt()

    @Synchronized fun offer(seq: Int, data: ByteArray, now: Long) {
        val id = seq and 0xffff
        val elapsed = now - lastArrival
        val idle = lastArrival < 0 || elapsed > 300
        val delta = distance(id, expected)
        if (idle || delta > 50) {
            pending.clear()
            expected = id
            started = false
            readyAt = now + targetMs
        } else if (pending.containsKey(id) || (delta < 0 && (started || delta < -3))) {
            stats.discarded.incrementAndGet()
            return
        } else {
            if (delta < 0) expected = id
            if (distance(id, lastSeq) == 1) {
                // Smooth arrival error, ignoring long breaks between speech bursts.
                jitter += (abs(elapsed - 20).coerceAtMost(80) - jitter) / 16
                targetMs = (20 + (jitter * 3).toInt()).coerceIn(20, 80)
            }
            if (started && pending.isEmpty() && now > readyAt + 5) {
                readyAt = now + targetMs
            }
        }
        lastArrival = now
        lastSeq = id
        pending[id] = data
        // Allow a full 15-frame VAD pre-roll and a few live frames.
        if (pending.size > 18) {
            val oldest = pending.keys.minBy { distance(it, expected) }
            pending.remove(oldest)
            expected = (oldest + 1) and 0xffff
            stats.discarded.incrementAndGet()
        }
    }

    @Synchronized fun poll(now: Long): Frame? {
        if (pending.isEmpty() || now < readyAt) return null
        val packet = pending.remove(expected)
        val frame = if (packet != null) {
            Frame(packet)
        } else {
            val next = pending.keys.minBy { distance(it, expected) }
            val gap = distance(next, expected)
            stats.missing.addAndGet(gap.coerceAtLeast(1).toLong())
            if (gap == 1) {
                // Decode the previous 20 ms, leaving this packet for its own slot.
                Frame(pending.getValue(next), fec = true)
            } else {
                // Bound recovery to one slot even on a long loss burst.
                expected = (next - 1) and 0xffff
                Frame(null)
            }
        }
        started = true
        expected = (expected + 1) and 0xffff
        readyAt = (readyAt + 20).coerceAtLeast(now)
        return frame
    }

    @Synchronized fun waitMs(now: Long): Long =
        if (pending.isEmpty()) Long.MAX_VALUE else (readyAt - now).coerceAtLeast(0)

    @Synchronized fun clear() {
        pending.clear()
        lastArrival = -1
    }
}
