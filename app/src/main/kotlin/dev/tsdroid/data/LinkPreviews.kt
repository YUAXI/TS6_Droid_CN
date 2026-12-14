package dev.tsdroid.data

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup

internal data class PageSummary(val title: String, val description: String, val image: String?)

/** Anonymous, bounded requests shared by link cards and inline images. */
internal object LinkPreviews {
    private const val HEAD_LIMIT = 256 * 1024
    private const val CACHE_MS = 15 * 60 * 1000L
    private val cache = LinkedHashMap<HttpUrl, Pair<Long, PageSummary>>(64, .75f, true)

    internal fun publicAddress(address: InetAddress): Boolean {
        if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress ||
            address.isAnyLocalAddress || address.isMulticastAddress) return false
        val bytes = address.address
        val first = bytes[0].toInt() and 255
        val second = bytes[1].toInt() and 255
        return if (bytes.size == 16) first in 0x20..0x3f
            else first in 1..223 && !(first == 100 && second in 64..127) &&
                !(first == 198 && second in 18..19)
    }

    internal fun secureUrl(url: HttpUrl): HttpUrl? {
        val host = url.host.trimEnd('.')
        if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.port != HttpUrl.defaultPort(url.scheme) ||
            '.' !in host || host.endsWith(".local") || host.endsWith(".localhost") ||
            host.all { it.isDigit() || it == '.' }) return null
        return url.newBuilder().scheme("https").port(443).fragment(null).build()
    }

    val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    Dns.SYSTEM.lookup(hostname).filter(::publicAddress).ifEmpty {
                        throw UnknownHostException("No public address")
                    }
            })
            .addInterceptor { chain ->
                var url = chain.request().url
                repeat(5) {
                    val target = secureUrl(url) ?: throw IOException("Unsupported preview URL")
                    val request = chain.request().newBuilder().url(target)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Mobile Safari/537.36")
                        .build()
                    val response = chain.proceed(request)
                    if (!response.isRedirect) return@addInterceptor response
                    val location = response.header("Location")
                    response.close()
                    url = location?.let { target.resolve(it) } ?: throw IOException("Invalid redirect")
                }
                throw IOException("Too many redirects")
            }.build()
    }

    internal fun parse(bytes: ByteArray, charset: String?, url: HttpUrl): PageSummary {
        val doc = Jsoup.parse(ByteArrayInputStream(bytes), charset, url.toString())
        val fields = mutableMapOf<String, String>()
        for (meta in doc.head().select("meta[content]")) {
            val key = meta.attr("property").ifBlank { meta.attr("name") }.lowercase()
            val content = meta.attr("content").trim()
            if (content.isNotEmpty()) fields.putIfAbsent(key, content)
        }
        val title = fields["og:title"] ?: fields["twitter:title"] ?: doc.title()
        val summary = fields["og:description"] ?: fields["description"] ?: fields["twitter:description"].orEmpty()
        val image = fields["og:image:secure_url"] ?: fields["og:image"] ?: fields["twitter:image"]
        return PageSummary(title.take(180), summary.take(420), image?.let(url::resolve)?.let(::secureUrl)?.toString())
    }

    private fun read(response: Response): PageSummary? {
        val body = response.body ?: return null
        if (!response.isSuccessful) return null
        val url = response.request.url
        val type = body.contentType()
        if (type?.type == "image") return PageSummary("", "", url.toString())
        if (type != null && type.subtype !in listOf("html", "xhtml+xml")) return null
        val input = body.byteStream()
        val buffer = ByteArray(HEAD_LIMIT)
        var length = 0
        while (length < buffer.size) {
            val count = input.read(buffer, length, buffer.size - length)
            if (count < 0) break
            length += count
        }
        return parse(buffer.copyOf(length), type?.charset()?.name(), url)
            .takeUnless { it.title.isBlank() && it.description.isBlank() && it.image == null }
    }

    suspend fun fetch(url: HttpUrl): PageSummary? {
        val target = secureUrl(url) ?: return null
        synchronized(cache) {
            cache[target]?.let { (at, value) ->
                if (System.currentTimeMillis() - at in 0..CACHE_MS) return value
            }
        }
        val request = Request.Builder().url(target).header("Accept", "text/html,application/xhtml+xml").build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resume(null)
                override fun onResponse(call: Call, response: Response) {
                    val page = try { response.use(::read) } catch (_: Exception) { null }
                    if (page != null && response.cacheControl.noStore.not()) synchronized(cache) {
                        cache[target] = System.currentTimeMillis() to page
                        if (cache.size > 64) cache.remove(cache.keys.first())
                    }
                    continuation.resume(page)
                }
            })
        }
    }
}
