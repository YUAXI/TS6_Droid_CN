package dev.tsdroid.bridge

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decode with EXIF orientation, crop centrally and discard metadata before uploading. */
internal suspend fun encodeAvatar(resolver: ContentResolver, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val width = info.size.width
        val height = info.size.height
        val scale = minOf(1f, 256f / minOf(width, height), 2048f / maxOf(width, height))
        decoder.setTargetSize((width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1))
    }
    val size = minOf(bitmap.width, bitmap.height)
    val square = Bitmap.createBitmap(bitmap, (bitmap.width - size) / 2, (bitmap.height - size) / 2, size, size)
    val buffer = ByteArrayOutputStream()
    for (quality in listOf(92, 80, 65, 45)) {
        buffer.reset()
        if (square.compress(Bitmap.CompressFormat.JPEG, quality, buffer) && buffer.size() in 1..65536) {
            return@withContext buffer.toByteArray()
        }
    }
    error("Avatar exceeds size limit")
}
