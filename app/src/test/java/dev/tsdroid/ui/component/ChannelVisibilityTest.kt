package dev.tsdroid.ui.component

import dev.tslib.Channel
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
