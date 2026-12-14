package dev.tsdroid.bridge

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.tslib.User
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

// TeamSpeak uses an MD5 content identifier, not a credential.
internal fun avatarDigest(bytes: ByteArray): String =
    MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

/** Session-owned cache. Reconcile versions on Main and do all decoding and transfers on IO. */
class AvatarCache(cacheDir: File) {
    private val directory = File(cacheDir, "avatar-content")
    private val images = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val avatars = images.asStateFlow()
    private val versions = mutableMapOf<String, String>()
    private val pending = mutableSetOf<String>()
    private val transfers = Semaphore(3)

    fun sync(users: List<User>, client: TsClient, scope: CoroutineScope) {
        val active = mutableSetOf<String>()
        for (user in users) {
            val uid = user.uid?.takeIf { it.isNotBlank() && !user.isQuery } ?: continue
            val version = user.avatarId?.lowercase()?.takeIf { it.isNotBlank() && it != "0" } ?: continue
            active.add(uid)
            if (versions.put(uid, version) == version) continue
            if (!pending.add(uid)) continue
            scope.launch {
                try {
                    // Serialize requests for the same remote path, including rapid avatar changes.
                    while (true) {
                        val expected = versions[uid] ?: break
                        var image: ImageBitmap? = null
                        for (wait in listOf(0L, 700L, 2500L, 10000L)) {
                            delay(wait)
                            if (versions[uid] != expected) break
                            image = transfers.withPermit {
                                if (versions[uid] == expected) load(uid, expected, client) else null
                            }
                            if (image != null) break
                        }
                        if (versions[uid] != expected) continue
                        if (image != null) images.value = images.value + (uid to image)
                        else images.value = images.value - uid
                        break
                    }
                } finally {
                    pending.remove(uid)
                }
            }
        }
        val removed = versions.keys - active
        if (removed.isNotEmpty()) {
            versions.keys.removeAll(removed)
            images.value = images.value - removed
        }
    }

    private suspend fun load(uid: String, version: String, client: TsClient): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val hash = version.takeIf { it.matches(Regex("[0-9a-f]{32}")) }
            val disk = hash?.let { File(directory, it) }
            val cached = runCatching { disk?.takeIf { it.length() in 1..MAX_BYTES }?.readBytes() }.getOrNull()
            if (cached != null && avatarDigest(cached) == hash) {
                decode(cached)?.let { return@withContext it }
            }
            val path = runCatching { uidToAvatarPath(uid) }.getOrNull() ?: return@withContext null
            val bytes = client.downloadFile(0L, path) ?: return@withContext null
            if (bytes.size.toLong() !in 1..MAX_BYTES || (hash != null && avatarDigest(bytes) != hash)) {
                return@withContext null
            }
            val image = decode(bytes) ?: return@withContext null
            if (disk != null) runCatching {
                directory.mkdirs()
                disk.writeBytes(bytes)
            }
            image
        }

    /** Seed the exact version we just uploaded, before publishing its digest. */
    suspend fun seed(bytes: ByteArray, digest: String) = withContext(Dispatchers.IO) {
        runCatching { directory.mkdirs(); File(directory, digest).writeBytes(bytes) }
        Unit
    }

    private fun decode(bytes: ByteArray): ImageBitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize.coerceAtLeast(1) > 512) {
            opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
        }
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    }

    private companion object { const val MAX_BYTES = 4L * 1024 * 1024 }

    /**
     * Convert a TS3 base64 UID to the avatar file path used by the server.
     *
     * The server stores avatars at `/avatar_{encoded}` where each byte of the
     * decoded UID is encoded as two characters in [a-p] (nibble + 'a').
     */
    fun uidToAvatarPath(base64Uid: String): String {
        val bytes = Base64.decode(base64Uid, Base64.DEFAULT)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val unsigned = b.toInt() and 0xFF
            sb.append(('a' + (unsigned shr 4)))
            sb.append(('a' + (unsigned and 0x0F)))
        }
        return "/avatar_$sb"
    }
}
