package dev.tsdroid.bridge

import org.junit.Assert.*
import org.junit.Test

class TransmitGateTest {
    private val gate = TransmitGate()

    @Test fun modeChangesAndUnrelatedPreferences() {
        assertTrue(gate.ticket.muted)
        gate.configure(MicMode.VAD, false)
        assertFalse(gate.ticket.muted)
        gate.mute(true)
        gate.configure(MicMode.VAD, false)
        assertTrue(gate.ticket.muted)
        gate.configure(MicMode.OPEN, false)
        assertFalse(gate.ticket.muted)
        gate.configure(MicMode.PTT, false)
        assertTrue(gate.ticket.muted)
    }

    @Test fun failuresBlockBothDirectionsUntilAcknowledged() {
        gate.configure(MicMode.OPEN, false)
        val channel = gate.ticket
        val start = gate.switch()
        assertFalse(gate.accepts(channel))
        assertTrue(gate.ticket.muted)
        gate.complete(start, true, false)
        gate.mute(false)
        assertTrue(gate.ticket.muted)
        gate.complete(gate.switch(), true, true)
        val whisper = gate.ticket
        assertTrue(gate.accepts(whisper))
        gate.complete(gate.switch(), false, false)
        assertFalse(gate.accepts(whisper))
        assertTrue(gate.ticket.muted)
        gate.complete(gate.switch(), false, true)
        assertFalse(gate.ticket.muted)
        assertFalse(gate.accepts(channel))
    }

    @Test fun latePressDoesNotReopenAfterReleaseOrReconnect() {
        val press = gate.switch()
        val release = gate.switch()
        assertFalse(gate.complete(press, true, true))
        assertTrue(gate.complete(release, false, true))
        assertTrue(gate.ticket.muted)
        val old = gate.switch()
        gate.newSession()
        assertFalse(gate.complete(old, true, true))
        assertTrue(gate.ticket.muted)
    }

    @Test fun forcedMuteAndZeroGainOverrideAllButtons() {
        gate.force(true)
        gate.mute(false)
        gate.complete(gate.switch(), true, true)
        assertTrue(gate.ticket.muted)
        gate.configure(MicMode.OPEN, true)
        gate.force(false)
        assertTrue(gate.ticket.muted)
        gate.complete(gate.switch(), false, true)
        assertTrue(gate.ticket.muted)
    }

    @Test fun zeroGainDoesNotLatchPushToTalk() {
        gate.mute(false)
        gate.configure(MicMode.PTT, true)
        gate.mute(false)
        gate.configure(MicMode.PTT, false)
        assertTrue(gate.ticket.muted)
    }

    @Test fun notificationMuteSilencesActiveWhisperAndChannel() {
        gate.configure(MicMode.OPEN, false)
        gate.complete(gate.switch(), true, true)
        gate.mute(true)
        assertTrue(gate.ticket.muted)
        gate.complete(gate.switch(), false, true)
        assertTrue(gate.ticket.muted)
    }

    @Test fun reconnectCannotTransmitIntoFallbackChannel() {
        gate.configure(MicMode.OPEN, false)
        gate.restoreChannel(true)
        gate.newSession()
        gate.mute(false)
        assertTrue(gate.ticket.muted)
        gate.restoreChannel(false, confirmed = false)
        assertTrue(gate.ticket.muted)
        gate.mute(false)
        assertFalse(gate.ticket.muted)
    }

    @Test fun confirmedChannelResumesOpenMode() {
        gate.configure(MicMode.OPEN, false)
        gate.restoreChannel(true)
        gate.newSession()
        assertTrue(gate.ticket.muted)
        gate.restoreChannel(false)
        assertFalse(gate.ticket.muted)
    }

    @Test fun manualMuteSurvivesWhisper() {
        gate.configure(MicMode.OPEN, false)
        gate.mute(true)
        gate.complete(gate.switch(), true, true)
        assertFalse(gate.ticket.muted)
        gate.complete(gate.switch(), false, true)
        assertTrue(gate.ticket.muted)
    }
}
