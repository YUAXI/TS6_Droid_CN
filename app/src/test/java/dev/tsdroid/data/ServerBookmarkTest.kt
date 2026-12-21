package dev.tsdroid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerBookmarkTest {
    private val saved = ServerBookmark("My server", "my-team", "Player", "secret", "Lobby",
        serverName = "Team", iconId = 12L, emblem = "blue")

    @Test fun repeatedConnectUpdatesOneRowAndRetainsItsAppearance() {
        val form = ServerBookmark("my-team", "my-team", "Player2", channel = "[spacer42]")
        val first = listOf(saved).withBookmark(form, -1)
        val again = first.withBookmark(form, -1)
        assertEquals(saved.copy(nickname = "Player2", password = null, channel = "[spacer42]"), again.single())
    }

    @Test fun bookmarksKeepTheAliasAndDistinguishDifferentPorts() {
        val other = saved.copy(address = "my-team:10000")
        val list = emptyList<ServerBookmark>().withBookmark(saved, -1).withBookmark(other, -1)
        assertEquals(listOf("my-team", "my-team:10000"), list.map { it.address })
    }

    @Test fun editingAddressReplacesSelectedRowAndDropsStaleServerInfo() {
        val next = ServerBookmark("new", "new", "Player")
        val result = listOf(saved, saved).withBookmark(next, 1)
        assertEquals(2, result.size)
        assertEquals(saved, result.first())
        assertEquals(next.copy(emblem = saved.emblem), result.last())
        assertNull(result.last().serverName)
    }
}
