package dev.tsdroid.ui.component

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockMotionTest {
    private val time = MutableStateFlow(0L)
    private val clock = object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            val start = time.value
            return onFrame(time.first { it > start } * 1_000_000)
        }
    }
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock)
    private val motion = DockMotion(scope)

    @After fun stop() = scope.cancel()

    private fun advance(ms: Int) {
        repeat(ms / 10) { time.value += 10 }
    }

    @Test fun quickTapStaysGlassThroughTravelThenReturnsControlToPager() {
        motion.press(0f, 1)
        motion.release(1) {}
        advance(180)
        assertTrue(motion.position!! in 0.5f..0.99f)
        assertEquals(1f, motion.lift, .001f)
        advance(130)
        assertEquals(1f, motion.position!!, .001f)
        assertEquals(1f, motion.lift, .001f)
        advance(140)
        assertEquals(0f, motion.lift, .001f)
        assertNull(motion.position)
    }

    @Test fun holdTravelsBeforeReleaseAndDoesNotJumpBackWhilePagerCatchesUp() {
        motion.press(0f, 1)
        advance(100)
        assertTrue(motion.position!! > 0f && motion.position!! < 1f)
        advance(900)
        assertEquals(1f, motion.position!!, .001f)
        assertEquals(1f, motion.lift, .001f)
        val pager = CompletableDeferred<Unit>()
        motion.release(1) { pager.await() }
        advance(130)
        assertEquals(0f, motion.lift, .001f)
        assertEquals(1f, motion.position!!, .001f)
        pager.complete(Unit)
        assertNull(motion.position)
    }

    @Test fun reversingATapContinuesFromTheVisiblePosition() {
        motion.press(0f, 1)
        motion.release(1) {}
        advance(120)
        val current = motion.position!!
        motion.press(1f, 0)
        assertEquals(current, motion.position!!, .001f)
        advance(400)
        assertEquals(0f, motion.position!!, .001f)
        assertEquals(1f, motion.lift, .001f)
    }

    @Test fun draggingTakesOverThePreviewAndCancellationReturnsToOrigin() {
        motion.press(0f, 1)
        advance(80)
        motion.drag(.62f)
        advance(350)
        assertEquals(.62f, motion.position!!, .001f)
        motion.release(0) {}
        advance(180)
        assertEquals(0f, motion.position!!, .001f)
        advance(140)
        assertNull(motion.position)
    }
}
