package dev.tsdroid.service

import dev.tslib.Event
import org.junit.Assert.*
import org.junit.Test

class OverlayChatTest {
    private fun message(target: String, text: String = "hi") = Event(
        "text_message",
        mapOf("sender_id" to 7L, "sender_name" to "Alice", "message" to text, "target" to target),
    )

    @Test fun showsPrivateAndChannelMessagesNewestFirst() {
        val chat = OverlayChat().receive(message("channel"), 1, false)
            .receive(message("private"), 1, false)
        assertEquals(listOf(true, false), chat.messages.map { it.privateChat })
        assertEquals(2, chat.unread)
        assertEquals(0, chat.receive(message("private"), 1, true).unread)
    }

    @Test fun ignoresEchoesAndMalformedEvents() {
        val chat = OverlayChat()
        assertSame(chat, chat.receive(message("private"), 7, false))
        assertSame(chat, chat.receive(message("server"), 1, false))
        assertSame(chat, chat.receive(message("channel", " "), 1, false))
        assertSame(chat, chat.receive(Event("text_message", emptyMap()), 1, false))
    }

    @Test fun limitsPreviewMemoryIndependentlyOfBadge() {
        var chat = OverlayChat()
        repeat(60) { chat = chat.receive(message("channel", "$it" + "x".repeat(1000)), 1, false) }
        assertEquals(60, chat.unread)
        assertEquals(50, chat.messages.size)
        assertTrue(chat.messages.last().text.startsWith("10"))
        assertEquals(512, chat.messages.first().text.length)
    }
}
