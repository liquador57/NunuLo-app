package my.ums.nunulo.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File

// Helper used before every photo upload (identify, sighting, retake) to shrink the image.

/**
 * Degrees to turn a photo clockwise so it is upright, from its EXIF [orientation] (the tag's values are fixed by
 * the standard: 1 upright, 3 upside down, 6 and 8 on its side). Phones store portrait photos on their side.
 */
fun photoRotation(orientation: Int): Float = when (orientation) {
    3 -> 180f
    6 -> 90f
    8 -> 270f
    else -> 0f
}

/** Downscales a photo to ~[maxSide] px and JPEG-encodes it, keeping uploads small on mobile data. */
object ImageEncoder {
    fun jpeg(file: File, maxSide: Int = 1280, quality: Int = 85): ByteArray {
        // First read only the size, then decode at a power-of-two scale so a large photo never fills memory.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Could not read the photo")
        // Re-encoding drops the EXIF "rotate me" tag, so the pixels themselves must be turned first.
        val orientation = runCatching { ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        val rotation = photoRotation(orientation)
        val bitmap = if (rotation == 0f) decoded else {
            val turn = Matrix().apply { postRotate(rotation) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, turn, true).also { decoded.recycle() }
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
