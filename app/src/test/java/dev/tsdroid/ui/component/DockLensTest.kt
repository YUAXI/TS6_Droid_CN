package dev.tsdroid.ui.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.tsdroid.data.ThemeAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DockLensTest {
    @Test fun accentsChangeOnlyTheSelectionAndKeepLabelsReadable() {
        fun contrast(a: Color, b: Color): Float {
            val x = a.luminance() + .05f
            val y = b.luminance() + .05f
            return maxOf(x, y) / minOf(x, y)
        }
        for (night in listOf(false, true)) {
            val palettes = ThemeAccent.entries.map { accent ->
                val colors = DockColors(Color(if (night) accent.dark else accent.light), night)
                // Check both ends of the fade, including the opaque non-glass mode.
                for (background in listOf(colors.rail, colors.selection)) {
                    assertTrue("$accent night=$night", contrast(colors.selectedInk, background) >= 4.5f)
                }
                colors
            }
            assertEquals(1, palettes.distinctBy { it.rail }.size)
            assertEquals(1, palettes.distinctBy { it.inactiveInk }.size)
            assertEquals(palettes.size, palettes.distinctBy { it.selection }.size)
        }
    }

    @Test fun liftedGlassExtendsBeyondBothBarsAndSettlesInsideThem() {
        for (height in listOf(52f, 60f, 64f)) {
            val rest = DockLens(position = 0f, lift = 0f, strain = 0f)
            val held = rest.copy(lift = 1f)
            val inner = height - 8f
            assertTrue(inner * rest.heightScale < height)
            assertTrue(inner * held.heightScale > height + 2f * 3f * held.rimAt(0f) - 1f)
            val crossing = held.copy(position = .5f, strain = .16f)
            assertTrue(crossing.widthScale > held.widthScale)
            assertTrue(inner * crossing.heightScale > height)
            assertTrue(crossing.heightScale < held.heightScale)
        }
    }

    @Test fun flatSelectionClearsAsItLiftsAndNeverDarkensDuringTravel() {
        for (strain in listOf(-.2f, 0f, .2f)) {
            val rest = DockLens(0f, 0f, strain)
            assertEquals(.85f, rest.glassFillAlpha, .001f)
            assertEquals(.425f, rest.copy(position = .5f, lift = .5f).glassFillAlpha, .001f)
            assertEquals(0f, rest.copy(lift = 1f).glassFillAlpha, .001f)
            assertEquals(0f, rest.copy(lift = 1.05f).glassFillAlpha, .001f)
            assertEquals(rest.glassFillAlpha, rest.copy(position = 1f).glassFillAlpha, .001f)
        }
    }

    @Test fun rimExpandsLocallyAndRelaxesCompletely() {
        val lens = DockLens(0f, 1f, 0f)
        assertEquals(1f, lens.rimAt(0f), .001f)
        assertEquals(0f, lens.rimAt(1f), .001f)
        val moving = DockLens(.5f, 0f, -.15f)
        assertTrue(moving.rimAt(.5f) > moving.rimAt(0f))
        assertEquals(moving.rimAt(0f), moving.rimAt(1f), .001f)
        val rest = DockLens(1f, 0f, 0f)
        assertEquals(0f, rest.rimAt(1f), .001f)
        assertEquals(1f, rest.widthScale, .001f)
        assertEquals(1f, rest.heightScale, .001f)
    }

    @Test fun rimIsBoundedAndMirrorsAcrossTabs() {
        for (step in -1..11) {
            val lens = DockLens(step / 10f, .9f, .2f)
            val mirrored = DockLens(1f - lens.position, .9f, -.2f)
            for (i in -5..15) {
                val tab = i / 10f
                assertTrue(lens.rimAt(tab) in 0f..1f)
                assertEquals(lens.rimAt(tab), mirrored.rimAt(1f - tab), .0001f)
            }
        }
    }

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
