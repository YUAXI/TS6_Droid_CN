package dev.tsdroid.ui.component

import org.junit.Assert.*
import org.junit.Test

class CrashReportTest {
    @Test fun smallReportsCopyVerbatimIncludingBoundary() {
        for (text in listOf("thread=main\n异常", "a".repeat(32768))) {
            val report = readCrashReport(text.reader())
            assertFalse(report.shortened)
            var clipboard = ""
            assertTrue(report.copyTo { clipboard = it })
            assertEquals(text, clipboard)
        }
    }

    @Test fun multiMegabyteReportPreservesHeaderAndCauseWithinLimit() {
        val original = "thread=main\nStackOverflowError\n" + "重复调用\n".repeat(520000) + "Caused by: original"
        val report = readCrashReport(original.reader())
        assertTrue(report.shortened)
        assertTrue(report.text.startsWith("thread=main\nStackOverflowError"))
        assertTrue(report.text.endsWith("Caused by: original"))
        assertTrue(report.text.length <= 32768)
        assertTrue(report.text.contains("[…]"))
    }

    @Test fun truncationNeverSplitsEmoji() {
        val report = readCrashReport(("a" + "😀".repeat(25000) + "b").reader())
        assertEquals(report.text, report.text.toByteArray().decodeToString())
    }

    @Test fun clipboardRefusalDoesNotReplaceOriginal() {
        val report = readCrashReport("original".reader())
        assertFalse(report.copyTo { throw RuntimeException("TransactionTooLargeException") })
        assertTrue(report.copyTo { assertEquals("original", it) })
    }
}
