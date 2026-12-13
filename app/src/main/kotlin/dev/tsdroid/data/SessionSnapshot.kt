package dev.tsdroid.data

import android.content.Context
import android.util.Log
import java.io.File

/**
 * What a restarted process needs to put the user back into the call.
 *
 * A session lives in the foreground service, and the service lives in the app process: a ROM that
 * kills the process takes the credentials of the call with it. The address, the nickname and the
 * server password are therefore kept on disk too, so a watchdog that starts the service again can
 * rebuild the very same session instead of dumping the user on the connection screen.
 *
 * The identity is deliberately *not* part of this record: it already lives in
 * `filesDir/identity.ini`, and copying the private key around would only create a second copy of a
 * secret that is hard to rotate.
 */
data class SessionSnapshot(
    val address: String,
    val nickname: String,
    val password: String?,
    val channelId: Long?,
    val savedAtMillis: Long,
)

/**
 * Line oriented `key=value` codec for [SessionSnapshot].
 *
 * Text rather than JSON on purpose: the whole point is to read it back in a process that has just
 * been restarted, and a hand-rolled parser on a handful of escaped lines cannot be broken by the
 * version of `org.json` the platform happens to ship (this project already has a scar from a
 * hand-rolled scanner, see MessageStore). Every value is escaped, so a password containing a
 * newline or an `=` survives a round trip.
 */
object SessionSnapshotCodec {

    /** Bumped only if the meaning of a field changes; newer files are ignored instead of guessed. */
    const val VERSION = 1

    fun encode(snapshot: SessionSnapshot): String = buildString {
        append("version=").append(VERSION).append('\n')
        append("address=").append(escape(snapshot.address)).append('\n')
        append("nickname=").append(escape(snapshot.nickname)).append('\n')
        append("password=").append(escape(snapshot.password ?: "")).append('\n')
        append("channelId=").append(snapshot.channelId ?: 0L).append('\n')
        append("savedAt=").append(snapshot.savedAtMillis).append('\n')
    }

    fun decode(text: String): SessionSnapshot? {
        val fields = mutableMapOf<String, String>()
        for (line in text.split('\n')) {
            val trimmed = line.trimEnd('\r')
            if (trimmed.isBlank()) continue
            val separator = trimmed.indexOf('=')
            // A line without a separator is not ours: ignore it rather than reject the file, a
            // half-written tail must not cost the user the server they were connected to.
            if (separator <= 0) continue
            fields[trimmed.substring(0, separator)] = unescape(trimmed.substring(separator + 1))
        }

        val version = fields["version"]?.toIntOrNull() ?: return null
        if (version > VERSION) return null

        val address = fields["address"].orEmpty().trim()
        val nickname = fields["nickname"].orEmpty().trim()
        if (address.isEmpty() || nickname.isEmpty()) return null

        return SessionSnapshot(
            address = address,
            nickname = nickname,
            password = fields["password"]?.takeIf { it.isNotEmpty() },
            channelId = fields["channelId"]?.toLongOrNull()?.takeIf { it > 0L },
            savedAtMillis = fields["savedAt"]?.toLongOrNull() ?: 0L,
        )
    }

    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    private fun unescape(value: String): String {
        if (!value.contains('\\')) return value
        val out = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char != '\\' || index + 1 >= value.length) {
                out.append(char)
                index++
                continue
            }
            when (val next = value[index + 1]) {
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                // Covers "\\\\" as well as an escape this version does not know: keep the character
                // instead of dropping it, so an unrelated change to the writer cannot corrupt a name.
                else -> out.append(next)
            }
            index += 2
        }
        return out.toString()
    }
}

/**
 * Stores the snapshot in app-private storage.
 *
 * Plain text, like the bookmarks this app already keeps (which hold the same server password):
 * keep the snapshot and its temporary file out of backups and device transfers.
 * Blocks on IO; call from a background dispatcher.
 */
class SessionSnapshotStore(context: Context) {

    private val file: File = File(context.applicationContext.noBackupFilesDir, FILE_NAME)

    fun exists(): Boolean = file.exists()

    @Synchronized
    fun save(snapshot: SessionSnapshot, stillActive: () -> Boolean): Boolean {
        if (!stillActive()) return false
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        return try {
            tmp.writeText(SessionSnapshotCodec.encode(snapshot), Charsets.UTF_8)
            tmp.renameTo(file).also { written ->
                if (!written) Log.w(TAG, "Could not store the session snapshot")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not store the session snapshot", e)
            false
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun load(): SessionSnapshot? {
        if (!file.exists()) return null
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the session snapshot", e)
            return null
        }
        val snapshot = SessionSnapshotCodec.decode(text)
        if (snapshot == null) {
            // A truncated or foreign file must not keep resurrecting nothing: drop it and move on.
            Log.w(TAG, "Discarding an unreadable session snapshot")
            clear()
        }
        return snapshot
    }

    @Synchronized
    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }

    private companion object {
        const val TAG = "SessionSnapshot"
        const val FILE_NAME = "session_snapshot.txt"
    }
}
