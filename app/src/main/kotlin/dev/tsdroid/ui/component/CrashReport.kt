package dev.tsdroid.ui.component

import java.io.Reader

// Leave plenty of room for Binder metadata and other in-flight transactions.
private const val COPY_LIMIT = 32 * 1024
private const val GAP = "\n\n[…]\n\n"

internal data class CrashReport(val text: String, val shortened: Boolean) {
    fun copyTo(write: (String) -> Unit): Boolean = try {
        write(text)
        true
    } catch (_: Exception) {
        // ClipboardManager can wrap TransactionTooLargeException in RuntimeException.
        false
    }
}

// Keep the exception header and the final "Caused by" even for multi-megabyte traces.
internal fun readCrashReport(reader: Reader): CrashReport {
    val buffer = CharArray(4096)
    val text = StringBuilder()
    var shortened = false
    val head = COPY_LIMIT / 2
    while (true) {
        val count = reader.read(buffer)
        if (count < 0) break
        text.append(buffer, 0, count)
        if (text.length > COPY_LIMIT) {
            shortened = true
            text.delete(head, text.length - (COPY_LIMIT - head - GAP.length))
        }
    }
    if (!shortened) return CrashReport(text.toString(), false)
    val start = if (text[head - 1].isHighSurrogate()) head - 1 else head
    val end = if (text[head].isLowSurrogate()) head + 1 else head
    return CrashReport(text.replace(start, end, GAP).toString(), true)
}
