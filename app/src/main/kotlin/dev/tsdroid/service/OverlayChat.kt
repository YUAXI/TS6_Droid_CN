package dev.tsdroid.service

import dev.tslib.Event

internal data class OverlayMessage(val sender: String, val text: String, val privateChat: Boolean)

/** Short-lived previews for one visible overlay. Full history belongs to the main chat. */
internal data class OverlayChat(
    val messages: List<OverlayMessage> = emptyList(),
    val unread: Int = 0,
) {
    fun receive(event: Event, myId: Int?, reading: Boolean): OverlayChat {
        if (event.type != "text_message") return this
        val id = (event.data["sender_id"] as? Number)?.toInt() ?: return this
        if (id <= 0 || id == myId) return this
        val privateChat = when (event.data["target"]) {
            "private" -> true
            "channel" -> false
            else -> return this
        }
        val sender = event.data["sender_name"] as? String ?: return this
        val text = event.data["message"] as? String ?: return this
        if (sender.isBlank() || text.isBlank()) return this
        val preview = if (text.length > 512) text.take(511) + "…" else text
        val message = OverlayMessage(sender.take(64), preview, privateChat)
        return OverlayChat(listOf(message) + messages.take(49), if (reading) 0 else unread + 1)
    }
}
