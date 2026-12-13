package dev.tsdroid.bridge

import org.junit.Assert.*
import org.junit.Test

class AudioEffectTest {
    @Test fun enablesNewEffectAndChecksActualState() {
        var enabled = false
        assertTrue(AudioBridge.ensureEffectEnabled({ enabled }) { enabled = true })
    }

    @Test fun preservesPlatformEnabledEffect() {
        assertTrue(AudioBridge.ensureEffectEnabled({ true }) { fail("Already enabled") })
    }

    @Test fun refusedRequestIsNotReportedAsSuccess() {
        var requested = false
        assertFalse(AudioBridge.ensureEffectEnabled({ false }) { requested = true })
        assertTrue(requested)
    }
}
