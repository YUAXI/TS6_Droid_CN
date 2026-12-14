package dev.tsdroid.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DockLensTest {
    @Test fun restingInkIsUnchangedAndRaisedInkStretches() {
        val rest = DockLens(0f, 0f, 0f)
        for (x in 0..100) assertEquals(0f, rest.displacement(x.toFloat(), 50f, 50f, 100f), .001f)
        val lifted = rest.copy(lift = 1f)
        assertTrue(lifted.displacement(60f, 50f, 58.5f, 100f) > 0f)
        assertTrue(lifted.displacement(40f, 50f, 58.5f, 100f) < 0f)
    }

    @Test fun movingLensKeepsRimFixedAndNeverReversesStrokeOrder() {
        for (lift in listOf(0f, .5f, 1f, 1.06f)) {
            for (strain in listOf(-.2f, 0f, .2f)) {
                val lens = DockLens(0f, lift, strain)
                val half = 50f * lens.widthScale
                for (center in -50..150 step 5) {
                    val c = center.toFloat()
                    for (edge in listOf(c - half, c + half)) {
                        assertTrue(abs(lens.displacement(edge, c, half, 100f)) < .001f)
                    }
                    var previous = Float.NEGATIVE_INFINITY
                    for (x in 0..100) {
                        val sample = x - lens.displacement(x.toFloat(), c, half, 100f)
                        assertTrue(sample > previous)
                        previous = sample
                    }
                }
            }
        }
    }
}
