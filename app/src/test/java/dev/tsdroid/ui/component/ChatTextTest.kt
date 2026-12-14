package dev.tsdroid.ui.component

import dev.tsdroid.data.ChatPattern
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatTextTest {
    @Test fun previousInstallAndUnknownPatternUseBreeze() {
        assertEquals(ChatPattern.BREEZE, ChatPattern.fromSetting(null))
        assertEquals(ChatPattern.BREEZE, ChatPattern.fromSetting("unknown"))
        ChatPattern.entries.forEach { assertEquals(it, ChatPattern.fromSetting(it.name)) }
    }

    @Test fun plainMessagesKeepLineBreaksAndLeadingPunctuation() {
        for (text in listOf("多行\n\n消息", "› 文本", "› \n正文", "› 引文\n")) {
            assertEquals(null to text, splitChatQuote(text))
        }
    }

    @Test fun quotationIsOneLineAndBodyIsPreserved() {
        val quote = chatQuote("北岛", "我在湖边\r\n 等你")
        assertEquals("北岛 · 我在湖边 等你", quote)
        assertEquals(quote to "好\n马上到", splitChatQuote("› $quote\n好\n马上到"))
    }

    @Test fun longQuoteDoesNotSplitSurrogatePair() {
        val quote = chatQuote("A", "🌙".repeat(90))
        assertEquals("A · " + "🌙".repeat(76) + "…", quote)
    }
}
