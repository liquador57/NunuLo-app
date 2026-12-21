package my.ums.nunulo.data.repository

import java.io.File

// Where a photo waits between being taken (or chosen) and its sighting being sent. This is a folder in the app's
// own storage, not the cache: Android empties the cache when the phone is nearly full, and that used to lose the
// photo while the user was still filling in the form.

/** The drafts folder, inside the app's files folder. The same name is listed in res/xml/file_paths.xml. */
const val DRAFT_PHOTOS_DIR = "drafts"

private const val ONE_DAY_MS = 24 * 60 * 60 * 1000L

/** Names (but does not write) a new JPEG in the drafts folder of [filesDir], creating the folder if needed. */
fun newDraftPhoto(filesDir: File, now: Long = System.currentTimeMillis()): File {
    val dir = File(filesDir, DRAFT_PHOTOS_DIR).apply { mkdirs() }
    return File(dir, "photo_$now.jpg")
}

/**
 * Deletes drafts older than a day. Android never clears this folder, so the app does it when it starts.
 * Sightings waiting to upload are safe: [SightingRepository.queue] copies their photos to another folder.
 */
fun deleteOldDraftPhotos(filesDir: File, now: Long = System.currentTimeMillis()) {
    File(filesDir, DRAFT_PHOTOS_DIR).listFiles()
        ?.filter { now - it.lastModified() > ONE_DAY_MS }
        ?.forEach { it.delete() }
}
