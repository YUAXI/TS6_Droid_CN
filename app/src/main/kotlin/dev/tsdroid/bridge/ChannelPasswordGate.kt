package dev.tsdroid.bridge

import dev.tslib.Event

// ChannelMaxclientsReached and ChannelMaxfamilyReached are final move failures.
internal fun Event.isChannelFull(): Boolean = type == "command_error" &&
    (data["error_id"] as? Number)?.toInt() in 0x0309..0x030a

/** Accessed on the native dispatcher. A generic permission error can also
 * produce channel_password_required, even after a successful move. */
internal class ChannelPasswordGate {
    private var pending: Long? = null
    private var startedAt = 0L
    private var refusedAt: Long? = null

    fun movingTo(channelId: Long?, now: Long) {
        pending = channelId
        startedAt = now
        refusedAt = null
    }

    fun refused(channelId: Long, now: Long) {
        if (pending == channelId && refusedAt == null) refusedAt = now
    }

    // Evaluate only after refreshing the member list. The native move command
    // updates the client's channel optimistically before the server replies.
    fun promptAfterRefresh(current: Long?, now: Long, locked: (Long) -> Boolean?): Long? {
        val id = pending ?: return null
        if (current == id || now - startedAt >= 10_000L) {
            pending = null
            return null
        }
        val protected = locked(id) ?: return null
        val refused = refusedAt
        // Missing password metadata is exposed as false by JNI. In that case
        // require a rejection and allow an in-flight successful move to settle.
        if (protected) {
            if (refused == null && now - startedAt < 1_000L) return null
        } else if (refused == null || now - refused < 750L || current == null) {
            return null
        }
        pending = null
        return id
    }
}
