package dev.tsdroid.bridge

import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal data class ServerEndpoint(val host: String, val port: Int? = null) {
    val address: String
        get() = when {
            port == null -> host
            ':' in host -> "[$host]:$port"
            else -> "$host:$port"
        }

    companion object {
        fun parse(value: String): ServerEndpoint? {
            val host: String
            val suffix: String
            when {
                value.startsWith('[') -> {
                    host = value.substringAfter('[').substringBefore(']')
                    if (':' !in host || ']' !in value) return null
                    suffix = value.substringAfter(']')
                }
                value.count { it == ':' } == 1 -> {
                    host = value.substringBefore(':')
                    suffix = value.removePrefix(host)
                }
                else -> {
                    host = value
                    suffix = ""
                }
            }
            if (host.isBlank()) return null
            if (suffix.isEmpty()) return ServerEndpoint(host)
            if (!suffix.startsWith(':')) return null
            val port = suffix.drop(1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            return ServerEndpoint(host, port)
        }
    }
}

internal class ServerAliasException(val notFound: Boolean = false) : IOException(
    if (notFound) "Server nickname not found" else "Server nickname lookup failed",
)

/** Resolve before JNI adds :9987, which would become part of the nickname query
 * and override any non-default port in the answer. Never cache a session's target. */
internal object ServerAddressResolver {
    private const val MAX_BYTES = 8192L
    private val lookupUrl = "https://named.myteamspeak.com/lookup".toHttpUrl()
    private val client by lazy {
        OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).followRedirects(false).build()
    }

    suspend fun resolve(
        address: String,
        localHost: suspend (String) -> String? = ::localAddress,
        lookup: suspend (String) -> String = { lookup(it, client) },
    ): ServerEndpoint {
        val input = ServerEndpoint.parse(address.trim()) ?: throw IllegalArgumentException("Invalid server address")
        val name = input.host
        if (name.equals("localhost", true) || name.any { it in ".:" } ||
            name.any { !it.isLetterOrDigit() && it !in "-_ " }) return input

        // A LAN bookmark can have the same name as a public nickname. Keep its
        // credentials on the local network and avoid a second lookup by JNI.
        if (' ' !in name && !name.all(Char::isDigit)) {
            localHost(name)?.let { return ServerEndpoint(it, input.port) }
        }
        val reply = lookup(name)
        val target = reply.lineSequence().map { it.trim() }.mapNotNull(ServerEndpoint::parse)
            .firstOrNull { isValidTarget(it.host) } ?: throw ServerAliasException()
        return target.copy(port = input.port ?: target.port)
    }

    private suspend fun localAddress(name: String): String? = withContext(Dispatchers.IO) {
        try {
            InetAddress.getAllByName(name).firstOrNull {
                it.isSiteLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress ||
                    (it.address.size == 16 && (it.address[0].toInt() and 0xfe) == 0xfc)
            }?.hostAddress
        } catch (_: UnknownHostException) {
            null
        }
    }

    private fun isValidTarget(host: String): Boolean {
        if (host.any { it.isWhitespace() || it in "/\\@?#%[]" }) return false
        if (':' in host) return "http://[$host]/".toHttpUrlOrNull() != null
        if (host.all { it.isDigit() || it == '.' }) {
            val octets = host.split('.')
            return octets.size == 4 && octets.all { it.toIntOrNull() in 0..255 }
        }
        return '.' in host && host.trimEnd('.').split('.').all { label ->
            label.length in 1..63 && label.all { it.isLetterOrDigit() || it == '-' }
        }
    }

    internal suspend fun lookup(name: String, calls: Call.Factory): String = suspendCancellableCoroutine { cont ->
        val url = lookupUrl.newBuilder().addQueryParameter("name", name).build()
        val call = calls.newCall(Request.Builder().url(url).build())
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(ServerAliasException())

            override fun onResponse(call: Call, response: Response) {
                try {
                    val reply = response.use {
                        if (!it.isSuccessful) throw ServerAliasException(notFound = it.code == 404)
                        val source = it.body?.source() ?: throw ServerAliasException()
                        if (source.request(MAX_BYTES + 1)) throw ServerAliasException()
                        source.readUtf8()
                    }
                    cont.resume(reply)
                } catch (e: IOException) {
                    cont.resumeWithException(e as? ServerAliasException ?: ServerAliasException())
                }
            }
        })
    }
}
