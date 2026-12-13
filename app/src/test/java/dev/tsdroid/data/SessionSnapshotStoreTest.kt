package dev.tsdroid.data

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionSnapshotStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val initial = SessionSnapshot("server", "name", "secret", 3L, 100L)

    @Test fun channelChangeSurvivesRestart() {
        val store = SessionSnapshotStore(folder.root)
        val moved = initial.copy(channelId = 7L)
        assertTrue(store.save(initial) { true })
        assertTrue(store.save(moved) { true })
        assertEquals(moved, SessionSnapshotStore(folder.root).load())
    }

    @Test fun staleWriteCannotOverwriteNewerChannel() {
        val store = SessionSnapshotStore(folder.root)
        assertTrue(store.save(initial) { true })
        var checks = 0
        assertFalse(store.save(initial.copy(channelId = 9L)) { ++checks == 1 })
        assertEquals(initial, store.load())
        assertEquals(1, folder.root.listFiles()!!.size)
    }

    @Test fun disconnectRemovesSnapshotAndStaleTempFile() {
        val service = SessionSnapshotStore(folder.root)
        assertTrue(service.save(initial) { true })
        folder.newFile("session_snapshot.txt.tmp")
        SessionSnapshotStore(folder.root).clear()
        assertFalse(service.save(initial) { false })
        assertNull(service.load())
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }
}
