package my.ums.nunulo.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

// Helpers for getting a photo into the app: from the camera app, or copied from the gallery. Photos are saved in
// the app's private cache folder ("photos"), so no storage permission is needed.

/** Creates (but does not write) a new, uniquely named JPEG file in the app's cache "photos" folder. */
fun newPhotoFile(context: Context): File {
    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
    return File(dir, "photo_${System.currentTimeMillis()}.jpg")
}

/**
 * Copies a gallery photo ([uri]) into the app's cache so it can be read like any other file.
 * Returns null if the photo cannot be read.
 */
fun copyToCache(context: Context, uri: Uri): File? = runCatching {
    val file = newPhotoFile(context)
    context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
    file
}.getOrNull()

/**
 * Returns a function that opens the camera app and calls [onPhoto] with the saved file.
 * The camera app writes into our file through a FileProvider URI, because other apps cannot open our private
 * files directly. [onError] is called if the phone has no camera app.
 */
@Composable
fun rememberCamera(onPhoto: (File) -> Unit, onError: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<File?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = pending
        if (saved && file != null) onPhoto(file)
    }
    return {
        val file = newPhotoFile(context)
        pending = file
        try {
            launcher.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        } catch (_: ActivityNotFoundException) {
            onError("No camera app found. Choose a photo from the gallery instead.")
        }
    }
}
