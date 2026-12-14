package dev.tsdroid.bridge

import dev.tsdroid.ui.component.Emblem
import dev.tslib.Channel
import dev.tslib.User
import org.junit.Assert.*
import org.junit.Test

class SessionSnapshotsTest {
    private fun member(avatar: String? = "a", speaking: Boolean = false, group: Long = 42) =
        User(4, "uid", 9L, 12L, "Ada", 0, speaking, false, false, true, true, false,
            false, false, false, false, 5, null, longArrayOf(group), 0L, null, null, null, null, avatar, 0L)

    @Test fun duplicatePollIsIgnoredButAvatarReplacementAndRemovalPropagate() {
        val before = listOf(member())
        assertTrue(before.sameSnapshot(listOf(member()), User::sameMember))
        for (changed in listOf(member("b"), member(null), member(speaking = true), member(group = 4))) {
            assertFalse(before.sameSnapshot(listOf(changed), User::sameMember))
        }
        assertFalse(before.sameSnapshot(emptyList(), User::sameMember))
    }

    @Test fun comparisonPreservesOrderingAndPermissionUpdates() {
        fun room(id: Long, hints: Long = 0) = Channel(id, 0L, "TS", "", "", 0, false,
            false, false, false, 0, 0, 20, 20, 0, 0L, hints)
        val rooms = listOf(room(1), room(2))
        assertTrue(rooms.sameSnapshot(listOf(room(1), room(2)), Channel::sameChannel))
        assertFalse(rooms.sameSnapshot(rooms.reversed(), Channel::sameChannel))
        assertFalse(rooms.sameSnapshot(listOf(room(1, 64), room(2)), Channel::sameChannel))
    }

    @Test fun digestMatchesTheUploadedBytes() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", avatarDigest("abc".toByteArray()))
    }

    @Test fun serverBadgeChoiceIsStableAndRecoverable() {
        val address = "test.invalid:9987"
        assertEquals(6, Emblem.entries.size)
        assertEquals(Emblem.resolve(null, address), Emblem.resolve("obsolete", address))
        for (badge in Emblem.entries) assertEquals(badge, Emblem.resolve(badge.name, address))
    }
}
