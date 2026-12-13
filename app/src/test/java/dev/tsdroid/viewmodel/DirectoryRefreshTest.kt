package dev.tsdroid.viewmodel

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DirectoryRefreshTest {
    @Test fun manualRefreshRunsOnce() = runBlocking {
        var calls = 0
        refreshDirectory(false) { calls++ }
        assertEquals(1, calls)
    }

    @Test(timeout = 6000) fun mutationRefreshTerminatesAfterTwoQueries() = runBlocking {
        var calls = 0
        refreshDirectory(true) { calls++ }
        assertEquals(2, calls)
    }

    @Test fun closingBeforeRetryCancelsSecondQuery() = runBlocking {
        var calls = 0
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            refreshDirectory(true) { calls++ }
        }
        job.cancelAndJoin()
        assertEquals(1, calls)
    }
}
