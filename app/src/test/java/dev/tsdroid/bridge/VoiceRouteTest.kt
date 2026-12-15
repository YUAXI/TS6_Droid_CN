package dev.tsdroid.bridge

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceRouteTest {
    @Test fun preferWiredThenBluetoothThenMedia() {
        val connected = setOf(VoiceRoute.WIRED, VoiceRoute.BLUETOOTH, VoiceRoute.SPEAKER)
        assertEquals(VoiceRoute.WIRED, VoiceRoute.AUTO.resolve(connected))
        assertEquals(VoiceRoute.BLUETOOTH, VoiceRoute.WIRED.resolve(connected - VoiceRoute.WIRED))
        assertEquals(VoiceRoute.AUTO, VoiceRoute.BLUETOOTH.resolve(setOf(VoiceRoute.SPEAKER)))
    }

    @Test fun explicitSelectionWinsWhenAvailable() {
        for (device in VoiceRoute.entries.drop(1)) {
            assertEquals(device, device.resolve(VoiceRoute.entries.toSet()))
        }
    }
}
