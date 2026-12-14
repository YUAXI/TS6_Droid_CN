package dev.tsdroid.ui.icon

import dev.tsdroid.data.Appearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconsTest {
    @Test fun newInstallUsesGradient() {
        assertTrue(Appearance().gradient)
    }

    @Test fun controlIconsHaveValidPathsAndConsistentBounds() {
        val icons = with(AppIcons) {
            listOf(
                Headset, Add, GroupChat, Profile, AddPerson, SelectedPerson, Identity, Overlay,
                Palette, Tune, Chevron, Expand, Confirm, Close, Search, Edit, Trash, Folder,
                Attach, Send, Upload, Download, Retry, Star, More, ReturnHome,
            )
        }
        for (icon in icons) {
            assertEquals(icon.name, 24f, icon.viewportWidth, 0f)
            assertEquals(icon.name, 24f, icon.viewportHeight, 0f)
            assertTrue(icon.name, icon.root.size > 0)
        }
    }
}
