package dev.tsdroid.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAccentTest {
    @Test fun storedIdsAreStableAndAllSevenChoicesRoundTrip() {
        assertEquals(listOf(ThemeAccent.BLUE, ThemeAccent.PURPLE, ThemeAccent.GREEN, ThemeAccent.RED),
            (0..3).map { ThemeAccent.fromSetting(it) })
        assertEquals(7, ThemeAccent.entries.size)
        for (accent in ThemeAccent.entries) assertEquals(accent, ThemeAccent.fromSetting(accent.id))
        assertEquals(ThemeAccent.BLUE, ThemeAccent.fromSetting(null))
        assertEquals(ThemeAccent.BLUE, ThemeAccent.fromSetting(99))
    }

    @Test fun swatchesAndDarkModeAccentsHaveReadableContrast() {
        for (accent in ThemeAccent.entries) {
            assertTrue(accent.name, 1.05f / (Color(accent.light).luminance() + .05f) >= 4.5f)
            assertTrue(accent.name, (Color(accent.dark).luminance() + .05f) /
                (Color(0xFF1C2533).luminance() + .05f) >= 4.5f)
        }
    }
}
