package dev.tsdroid.data

import java.net.InetAddress
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class ChatLinksTest {
    @Test fun videoSwitchDoesNotHideRegularPagesOrImages() {
        val links = ChatLinkParser.parse("https://b23.tv/a https://example.org/page https://example.org/a.jpg")
        assertEquals(listOf("example.org"), links.previewPages(false).map { it.host })
        assertEquals(listOf("b23.tv", "example.org"), links.previewPages(true).map { it.host })
        assertEquals(listOf("https://example.org/a.jpg"), links.images)
    }

    @Test fun nestedAttachmentsKeepTheirFolder() {
        assertEquals("相册/a.png", attachmentPath("/相册/", "a.png"))
        assertEquals("相册/a.png", attachmentPath("/相册/", "/相册/a.png"))
        assertEquals("a.png", attachmentPath("/", "/a.png"))
        assertNull(attachmentPath("../", "a.png"))
        assertNull(attachmentPath("/", "../a.png"))
    }

    @Test fun imageWithQueryAndPunctuationIsNotAWebPage() {
        val links = ChatLinkParser.parse("图：https://example.org/cat.JPG?w=300&v=2，喜欢吗？")
        assertEquals(listOf("https://example.org/cat.JPG?w=300&v=2"), links.images)
        assertEquals("图：，喜欢吗？", links.text)
        assertTrue(links.pages.isEmpty())
    }

    @Test fun taggedImagesAndDuplicateUrls() {
        val src = "https://example.org/cat.webp?size=2"
        val links = ChatLinkParser.parse("[img]$src[/img] [url=$src]$src[/url] <img src='$src'>")
        assertEquals(listOf(src), links.images)
        assertTrue(links.pages.isEmpty())
        assertTrue(links.text.isBlank())
    }

    @Test fun labelledUrlUsesRealDestination() {
        val text = "[URL=https://example.org/foo]这里[/URL]"
        val links = ChatLinkParser.parse(text)
        assertEquals(text, links.text)
        assertEquals("example.org", links.pages.single().host)
    }

    @Test fun shareTextAndVideoShortLinks() {
        val links = ChatLinkParser.parse("【示例】 https://b23.tv/Abc。 https://www.bilibili.com/video/BV123?from=test")
        assertEquals(2, links.pages.size)
        assertTrue(links.pages.all(ChatLinkParser::isVideo))
        assertFalse(ChatLinkParser.isVideo("https://notbilibili.com/".toHttpUrl()))
    }

    @Test fun youtubeQueryOrderAndShorts() {
        val expected = "https://i.ytimg.com/vi/ab012345678/hqdefault.jpg"
        for (path in listOf("www.youtube.com/watch?t=3&v=ab012345678", "youtu.be/ab012345678",
            "m.youtube.com/shorts/ab012345678")) {
            assertEquals(expected, ChatLinkParser.thumbnail("https://$path".toHttpUrl()))
        }
    }

    @Test fun balancedBracketsAndWwwLinks() {
        val links = ChatLinkParser.parse("(www.example.org/test_(a))")
        assertEquals("https://www.example.org/test_(a)", links.pages.single().toString())
    }

    @Test fun openGraphSupportsRelativeCoverAndEntities() {
        val html = """<html><head><title>Fallback</title><meta property="og:title" content="猫 &amp; 狗">
            <meta content="简介" name="description">
            <meta property="og:image" content="../cover.jpg"></head></html>"""
        val data = LinkPreviews.parse(html.toByteArray(), "UTF-8", "https://example.org/x/y".toHttpUrl())
        assertEquals(PageSummary("猫 & 狗", "简介", "https://example.org/cover.jpg"), data)
    }

    @Test fun normalTitleAndTwitterDescription() {
        val html = """<title>首页</title><meta name="twitter:description" content="介绍">"""
        val data = LinkPreviews.parse(html.toByteArray(), null, "https://example.org/".toHttpUrl())
        assertEquals(PageSummary("首页", "介绍", null), data)
    }

    @Test fun rejectLocalNetworkAndCredentials() {
        for (url in listOf("https://127.0.0.1/", "https://localhost/", "https://host.local/",
            "https://example.org:8080/", "https://user:pass@example.org/")) {
            assertNull(LinkPreviews.secureUrl(url.toHttpUrl()))
        }
        for (ip in listOf("127.0.0.1", "192.168.1.1", "169.254.169.254", "::1", "fd00::1")) {
            assertFalse(LinkPreviews.publicAddress(InetAddress.getByName(ip)))
        }
        assertEquals("https://example.org/", LinkPreviews.secureUrl("http://example.org/".toHttpUrl()).toString())
    }
}
