package dev.tsdroid.data

import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppLanguageTest {
    @Test fun recreationUsesTheSavedLanguageWithoutRestartingTheProcess() = runBlocking {
        val cache = LanguageCache()
        var disk = "zh"
        assertEquals("zh", cache.load { disk })
        for (next in listOf("en", "fr", "zh")) {
            cache.save(next) { disk = next }
            assertEquals(next, cache.load { error("Already loaded") })
            assertEquals(next, LanguageCache().load { disk })
        }
    }

    @Test fun delayedStartupReadCannotUndoTheChange() = runBlocking {
        val cache = LanguageCache()
        val started = CompletableDeferred<Unit>()
        val read = CompletableDeferred<String>()
        val startup = async { cache.load { started.complete(Unit); read.await() } }
        started.await()
        cache.save("fr") {}
        read.complete("zh")
        assertEquals("fr", startup.await())
        assertEquals("fr", cache.current.value)
    }

    @Test fun failedWriteDoesNotAdvertiseANewLanguage() {
        val cache = LanguageCache()
        runBlocking { cache.load { "en" } }
        assertThrows(IOException::class.java) {
            runBlocking { cache.save("fr") { throw IOException("disk full") } }
        }
        assertEquals("en", cache.current.value)
    }

    @Test fun languageTagsMatchThePackagedResources() {
        assertEquals(Locale.SIMPLIFIED_CHINESE, appLocale("zh"))
        assertEquals(Locale.ENGLISH, appLocale("en"))
        assertEquals(Locale.FRENCH, appLocale("fr"))
        assertEquals(Locale.SIMPLIFIED_CHINESE, appLocale(null))
    }
}
