package dev.tsdroid.viewmodel

import kotlinx.coroutines.delay

// Native file mutations return before the server applies them. Query twice, in order:
// only one pending file list can be associated with a given channel and path.
internal suspend inline fun refreshDirectory(afterOperation: Boolean, refresh: () -> Unit) {
    refresh()
    if (afterOperation) {
        delay(2_000)
        refresh()
    }
}
