package dev.tsdroid.bridge

import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerAddressResolverTest {
    private val resolver = ServerAddressResolver

    @Test fun directAddressesNeverGoToNicknameService() = runBlocking {
        for (value in listOf("localhost", "localhost:9988", "127.0.0.1", "192.168.1.1:10123",
            "ts.example.com", "game.local:7777", "2001:db8::1", "[2001:db8::2]:7777")) {
            val actual = resolver.resolve(value, { error("Unexpected DNS") }, { error("Unexpected HTTPS") })
            assertEquals(value, actual.address)
        }
    }

    @Test fun preferLocalMachineToPublicNameOfSameSpelling() = runBlocking {
        val endpoint = resolver.resolve("office:9000", {
            assertEquals("office", it)
            "192.168.0.7"
        }, { error("Local names must stay local") })
        assertEquals("192.168.0.7:9000", endpoint.address)
    }

    @Test fun lookupUsesOnlyTheNameAndRefreshesOnReconnect() = runBlocking {
        val replies = listOf("voice.example.org:10222", "192.0.2.3:10001", "[2001:db8::1]:4040")
        val names = mutableListOf<String>()
        suspend fun connect(input: String) = resolver.resolve(input, { null }) {
            names.add(it)
            replies[names.lastIndex]
        }.address
        assertEquals("voice.example.org:10222", connect(" Game-Team "))
        assertEquals("192.0.2.3:10001", connect("Game-Team"))
        assertEquals("[2001:db8::1]:9987", connect("Game-Team:9987"))
        assertEquals(List(3) { "Game-Team" }, names)
    }

    @Test fun supportsMultipleLinesAndBareIpv6() = runBlocking {
        val result = resolver.resolve("team:12345", { null }) {
            "\r\ninvalid:port\r\n 2001:db8::a \r\n192.0.2.3\r\n"
        }
        assertEquals("[2001:db8::a]:12345", result.address)
    }

    @Test fun invalidRepliesNeverBecomeConnectionTargets() {
        for (body in listOf("", " \n", "<html>error</html>", "https://example.org", "user@ts.example.org",
            "host.example.org/path", "127.0.0.1:0", "127.0.0.1:65536", "999.1.2.3", "[bad::ip]:23")) {
            assertThrows(body, ServerAliasException::class.java) {
                runBlocking { resolver.resolve("team", { null }) { body } }
            }
        }
    }

    private fun client(code: Int, body: String) = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        if (code == 0) throw IOException("offline")
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code)
            .message("test").body(body.toResponseBody()).build()
    }.build()

    @Test fun sendsOneEncodedQueryParameterWithNoCredentials() = runBlocking {
        var url = ""
        val calls = client(200, "voice.example.org:1919").newBuilder().apply {
            interceptors().add(0) { chain ->
                url = chain.request().url.toString()
                chain.proceed(chain.request())
            }
        }.build()
        val result = resolver.resolve("Some Team:9010", { null }) { resolver.lookup(it, calls) }
        assertEquals("https://named.myteamspeak.com/lookup?name=Some%20Team", url)
        assertEquals("voice.example.org:9010", result.address)
    }

    @Test fun distinguishesMissingAliasFromBadResponseOrNetworkFailure() {
        fun failure(code: Int, body: String = "") = assertThrows(ServerAliasException::class.java) {
            runBlocking { resolver.lookup("team", client(code, body)) }
        }
        assertTrue(failure(404).notFound)
        assertFalse(failure(500).notFound)
        assertFalse(failure(0).notFound)
        assertFalse(failure(200, "a".repeat(8193)).notFound)
    }
}
