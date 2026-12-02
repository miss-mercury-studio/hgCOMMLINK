package studio.missmercury.hgcommlink

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * Decode a character's portrait (the bytes of a PNG or JPEG) shrunk by whole powers of two, as far as the shorter side stays at or
 * above [minSidePx]: a portrait can be a few megabytes, and the list and the sheet draw it small. A bad or unsupported image gives
 * null rather than an error.
 */
internal fun decodePortrait(bytes: ByteArray, minSidePx: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= minSidePx) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()
