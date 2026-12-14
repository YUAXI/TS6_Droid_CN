package dev.tsdroid.data

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class ChatLinks(val text: String, val images: List<String>, val pages: List<HttpUrl>) {
    fun previewPages(videoEnabled: Boolean): List<HttpUrl> =
        pages.filter { videoEnabled || !ChatLinkParser.isVideo(it) }.take(3)
}

internal fun attachmentPath(folder: String?, name: String): String? {
    val prefix = folder.orEmpty().trim('/')
    val file = name.trimStart('/')
    val path = if (prefix.isEmpty() || file.startsWith("$prefix/")) file else "$prefix/$file"
    return path.takeIf { '\\' !in it && '\u0000' !in it &&
        it.split('/').none { part -> part.isBlank() || part == ".." || part == "." } }
}

internal object ChatLinkParser {
    private val imageTag = Regex("""(?is)\[img(?:=[^]]*)?](.*?)\[/img]|<img\s+[^>]*?\bsrc\s*=\s*["']([^"']+)["'][^>]*>""")
    private val urlTag = Regex("""(?is)\[url(?:=([^]]+))?](.*?)\[/url]""")
    val bareUrl = Regex("""(?i)(?:https?://|www\.)[^\s<>"'，。！？；、【】（）「」]+""")
    private val extensions = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "avif", "heic", "heif")
    fun isImageName(name: String) = name.substringAfterLast('.', "").lowercase() in extensions

    private val videos = listOf("bilibili.com", "b23.tv", "douyin.com", "iesdouyin.com", "kuaishou.com",
        "youtube.com", "youtu.be", "dailymotion.com", "dai.ly", "vimeo.com", "tiktok.com",
        "v.qq.com", "youku.com", "iqiyi.com", "acfun.cn", "ixigua.com")

    fun trimEnd(value: String): String {
        var url = value.trimEnd('.', ',', ';', '!', '?', '：', '”', '’', '》')
        for ((left, right) in listOf('(' to ')', '[' to ']', '{' to '}')) {
            var extra = url.count { it == right } - url.count { it == left }
            while (extra-- > 0 && url.endsWith(right)) url = url.dropLast(1)
        }
        return url
    }

    fun parseUrl(input: String): HttpUrl? {
        val value = input.trim().trim('"', '\'').replace("&amp;", "&")
        val candidate = when {
            value.startsWith("www.", true) -> "https://$value"
            value.startsWith("//") -> "https:$value"
            else -> value
        }
        return candidate.toHttpUrlOrNull()?.takeIf { it.username.isEmpty() && it.password.isEmpty() }
    }

    private fun isImage(url: HttpUrl): Boolean {
        val file = url.pathSegments.last().substringBefore('@').substringBefore('!')
        return isImageName(file) ||
            url.queryParameter("format")?.lowercase() in extensions ||
            url.queryParameter("fm")?.lowercase() in extensions
    }

    fun parse(raw: String): ChatLinks {
        val images = linkedSetOf<String>()
        val pages = linkedSetOf<HttpUrl>()
        val text = imageTag.replace(raw) { tag ->
            val src = tag.groupValues[1].ifBlank { tag.groupValues[2] }
            val url = parseUrl(src) ?: return@replace tag.value
            images.add(url.toString())
            ""
        }
        // Keep labelled links intact for BBCode rendering. Scan their actual targets only once.
        val tagged = urlTag.findAll(text).toList()
        val clean = StringBuilder()
        fun appendPlain(part: String) {
            clean.append(bareUrl.replace(part) { match ->
                val source = trimEnd(match.value)
                val url = parseUrl(source) ?: return@replace match.value
                if (isImage(url)) {
                    images.add(url.toString())
                    match.value.drop(source.length)
                } else {
                    pages.add(url)
                    match.value
                }
            })
        }
        var pos = 0
        for (tag in tagged) {
            appendPlain(text.substring(pos, tag.range.first))
            val label = tag.groupValues[2]
            val url = parseUrl(tag.groupValues[1].ifBlank { label })
            if (url != null && isImage(url)) {
                images.add(url.toString())
                if (parseUrl(label) != url) clean.append(tag.value)
            } else {
                if (url != null) pages.add(url)
                clean.append(tag.value)
            }
            pos = tag.range.last + 1
        }
        appendPlain(text.substring(pos))
        return ChatLinks(clean.toString(), images.toList(), pages.toList())
    }

    private fun HttpUrl.on(domain: String) = host == domain || host.endsWith(".$domain")
    fun isVideo(url: HttpUrl) = videos.any { url.on(it) }

    fun thumbnail(url: HttpUrl): String? {
        val parts = url.pathSegments
        val id = when {
            url.on("youtu.be") -> parts.first()
            url.on("youtube.com") && parts.first() == "watch" -> url.queryParameter("v")
            url.on("youtube.com") && parts.first() in listOf("shorts", "embed", "live") -> parts.getOrNull(1)
            else -> null
        }
        if (id != null && id.matches(Regex("[a-zA-Z0-9_-]{11}"))) return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        val daily = when {
            url.on("dai.ly") -> parts.first()
            url.on("dailymotion.com") && parts.first() == "video" -> parts.getOrNull(1)
            else -> null
        }?.substringBefore('_')
        return daily?.takeIf { it.matches(Regex("[a-zA-Z0-9]+")) }
            ?.let { "https://www.dailymotion.com/thumbnail/video/$it" }
    }
}
