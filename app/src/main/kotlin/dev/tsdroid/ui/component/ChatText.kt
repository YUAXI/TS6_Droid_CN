package dev.tsdroid.ui.component

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import dev.tsdroid.han.R

internal fun copyChatText(context: Context, text: String, privateChat: Boolean) {
    val clip = ClipData.newPlainText(null, text)
    if (privateChat) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) {
        Toast.makeText(context, R.string.common_copied, Toast.LENGTH_SHORT).show()
    }
}

// TS clients without reply support can read the same single-line quotation.
internal fun chatQuote(sender: String, body: String): String {
    val line = "$sender · $body".replace(Regex("\\s+"), " ").trim()
    return if (line.codePointCount(0, line.length) <= 80) line
        else line.substring(0, line.offsetByCodePoints(0, 80)) + "…"
}

internal fun splitChatQuote(raw: String): Pair<String?, String> {
    val end = raw.indexOf('\n')
    return if (raw.startsWith("› ") && end in 3 until raw.lastIndex) {
        raw.substring(2, end) to raw.substring(end + 1)
    } else null to raw
}
