package dev.tsdroid.ui.component

import dev.tslib.Channel
import dev.tslib.User
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelVisibilityTest {
    private fun row(id: Long, depth: Int) = TreeItem.ChannelNode(
        Channel(id, 0L, "room$id", "", "", 0, true, false, false, false, 0, 0, 0, 0, 0, 0L),
        depth,
    )

    private val parent = row(1, 0)
    private val child = row(2, 1)
    private val leaf = row(3, 2)
    private val other = row(4, 0)
    private val rows = listOf(parent, child, leaf, other)

    @Test fun joiningAnEmptySpacerRevealsItsMembersUnderTheOriginalChannelId() {
        val spacer = Channel(23, 1, "[spacer23]", "", "", 0, true, false, false, false,
            0, 0, 0, 0, 0, 0L)
        val me = User(4, "uid", 9L, 23L, "Ada", 0, false, false, false, true, true, false,
            false, false, false, false, 0, "", longArrayOf(), 0, "", "", "", "", "")
        val rooms = orderedChannels(listOf(parent.channel, spacer))
        val folded = setOf(1L) - channelPath(me.channelId, mapOf(23L to 1L, 1L to 0L))
        assertEquals(listOf(parent, TreeItem.ChannelNode(spacer, 1), TreeItem.UserNode(me, 2)),
            buildTreeItems(visibleTreeItems(rooms, folded), mapOf(23L to listOf(me)), folded))
    }

    @Test fun memberChangesReuseChannelOrderAndRespectFoldedRooms() {
        val rooms = listOf(parent, child, leaf, other)
        fun user(room: Long) = User(5, "uid", 1L, room, "Ada", 0, true, false, false, true, true,
            false, false, false, false, false, 0, "", longArrayOf(), 0, "", "", "", "", "")
        val folded = setOf(2L)
        val visible = visibleTreeItems(rooms, folded)
        assertEquals(visible, buildTreeItems(visible, listOf(user(2), user(3)).groupBy { it.channelId }, folded))
        val moved = user(4)
        val updated = buildTreeItems(visible, mapOf(4L to listOf(moved)), folded)
        assertEquals(listOf(parent, child, other, TreeItem.UserNode(moved, 1)), updated)
        org.junit.Assert.assertSame(parent, updated.first())
    }

    @Test fun collapseKeepsTheRoomAndFollowingSiblings() {
        assertEquals(listOf(parent, other), visibleTreeItems(rows, setOf(1L)))
        assertEquals(listOf(parent, child, other), visibleTreeItems(rows, setOf(2L)))
        assertEquals(rows, visibleTreeItems(rows, emptySet()))
    }

    @Test fun joiningRevealsAncestorsWithoutUnfoldingUnrelatedRooms() {
        val path = channelPath(3L, mapOf(3L to 2L, 2L to 1L, 1L to 0L, 4L to 0L))
        assertEquals(setOf(3L, 2L, 1L), path)
        assertEquals(setOf(4L), setOf(1L, 2L, 3L, 4L) - path)
    }

    @Test fun missingOrCyclicPathsTerminate() {
        assertEquals(emptySet<Long>(), channelPath(null, emptyMap()))
        assertEquals(setOf(1L, 2L), channelPath(1L, mapOf(1L to 2L, 2L to 1L)))
    }
}
