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

fun newPhotoFile(context: Context): File {
    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
    return File(dir, "photo_${System.currentTimeMillis()}.jpg")
}

fun copyToCache(context: Context, uri: Uri): File? = runCatching {
    val file = newPhotoFile(context)
    context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
    file
}.getOrNull()

/** Returns a function that opens the camera app and calls [onPhoto] with the saved file. */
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
