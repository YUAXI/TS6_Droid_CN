package dev.tsdroid.update

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class AppUpdatesTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val newer = UpdateInfo("v2.3.0-Han", "2.3.0", "Changes", "https://example.org/app.apk", 64L)

    @After fun stop() = scope.cancel()

    @Test fun aNewVersionPromptsOnceUntilDismissedAndChecksAgainNextOpen() {
        var requests = 0
        val updates = AppUpdates(scope) {
            requests++
            CheckResult(newer, null)
        }
        updates.check()
        assertEquals(newer, updates.state.value.prompt)
        assertFalse(updates.state.value.downloading)
        updates.check()
        assertEquals(1, requests)
        updates.dismiss()
        assertNull(updates.state.value.prompt)
        updates.check()
        assertEquals(2, requests)
        assertEquals(newer, updates.state.value.prompt)
    }

    @Test fun automaticChecksStayQuietForCurrentVersionAndNetworkErrors() {
        for (reply in listOf(CheckResult(null, null), CheckResult(null, "offline"))) {
            val updates = AppUpdates(scope) { reply }
            updates.check()
            assertEquals(UpdateState(), updates.state.value)
            updates.check(manual = true)
            assertEquals(reply, updates.state.value.result)
            assertNull(updates.state.value.prompt)
        }
    }

    @Test fun manualCheckSharesAnInFlightAutomaticRequest() {
        val reply = CompletableDeferred<CheckResult>()
        var requests = 0
        val updates = AppUpdates(scope) {
            requests++
            reply.await()
        }
        updates.check()
        updates.check()
        updates.check(manual = true)
        assertTrue(updates.state.value.checking)
        assertEquals(1, requests)
        reply.complete(CheckResult(null, "offline"))
        assertFalse(updates.state.value.checking)
        assertEquals("offline", updates.state.value.result?.error)
        updates.check()
        assertEquals(2, requests)
        assertEquals(UpdateState(), updates.state.value)
    }
}
