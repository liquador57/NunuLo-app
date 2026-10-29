package my.ums.nunulo.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File

// Helper used before every photo upload (identify, sighting, retake) to shrink the image.

/** Downscales a photo to ~[maxSide] px and JPEG-encodes it, keeping uploads small on mobile data. */
object ImageEncoder {
    fun jpeg(file: File, maxSide: Int = 1280, quality: Int = 85): ByteArray {
        // First read only the size, then decode at a power-of-two scale so a large photo never fills memory.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Could not read the photo")
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
