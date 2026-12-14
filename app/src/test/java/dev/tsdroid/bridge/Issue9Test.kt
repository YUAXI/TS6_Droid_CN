package dev.tsdroid.bridge

import android.media.AudioAttributes
import org.junit.Assert.*
import org.junit.Test

class Issue9Test {
    private val gate = ChannelPasswordGate()

    @Test fun playbackUsesThePreviousMediaRoute() {
        assertEquals(AudioAttributes.USAGE_GAME, AudioBridge.PLAYBACK_USAGE)
    }

    @Test fun openChannelDoesNotPromptWhenJoinSucceedsAfterPermissionError() {
        gate.movingTo(2, 0)
        gate.refused(2, 100)
        assertNull(gate.promptAfterRefresh(1, 150) { false })
        assertNull(gate.promptAfterRefresh(2, 450) { false })
        assertNull(gate.promptAfterRefresh(1, 1300) { false })
    }

    @Test fun missingLockFlagRequiresRefusalAndFailedMove() {
        gate.movingTo(2, 0)
        assertNull(gate.promptAfterRefresh(1, 1500) { false })
        gate.refused(2, 1600)
        assertEquals(2L, gate.promptAfterRefresh(1, 2500) { false })
        assertNull(gate.promptAfterRefresh(1, 3000) { false })
    }

    @Test fun lockedChannelPromptsEvenIfRefusalIsMissing() {
        gate.movingTo(2, 0)
        assertNull(gate.promptAfterRefresh(1, 500) { true })
        assertEquals(2L, gate.promptAfterRefresh(1, 1000) { true })
    }

    @Test fun privilegedMoveAndLateRefusalDoNotPrompt() {
        gate.movingTo(2, 0)
        assertNull(gate.promptAfterRefresh(2, 200) { true })
        gate.refused(2, 250)
        assertNull(gate.promptAfterRefresh(3, 1800) { true })
    }

    @Test fun onlyLatestMoveCanPromptAndRetryCanPromptAgain() {
        gate.movingTo(2, 0)
        gate.movingTo(3, 50)
        gate.refused(2, 60)
        assertNull(gate.promptAfterRefresh(1, 100) { true })
        gate.refused(3, 150)
        assertEquals(3L, gate.promptAfterRefresh(1, 160) { true })
        gate.movingTo(3, 300)
        gate.refused(3, 400)
        assertEquals(3L, gate.promptAfterRefresh(1, 450) { true })
    }

    @Test fun disconnectAndExpiryForgetPendingMove() {
        gate.movingTo(2, 0)
        gate.movingTo(null, 0)
        assertNull(gate.promptAfterRefresh(1, 1100) { true })
        gate.movingTo(3, 1200)
        assertNull(gate.promptAfterRefresh(1, 12000) { true })
    }
}
