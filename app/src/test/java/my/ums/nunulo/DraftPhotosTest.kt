package my.ums.nunulo

import my.ums.nunulo.data.repository.DRAFT_PHOTOS_DIR
import my.ums.nunulo.data.repository.deleteOldDraftPhotos
import my.ums.nunulo.data.repository.newDraftPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A photo must survive until the sighting is sent. It used to sit in the cache, which Android empties on a phone
 * that is nearly full, so Send failed with "Could not save the sighting on this phone" (found 21 Dec 2026).
 */
class DraftPhotosTest {
    @get:Rule val storage = TemporaryFolder()

    private val hour = 60 * 60 * 1000L
    private val now = 1_800_000_000_000L

    private fun draft(name: String, ageHours: Long): File =
        File(storage.root, "$DRAFT_PHOTOS_DIR/$name").apply {
            parentFile!!.mkdirs()
            writeText("photo")
            setLastModified(now - ageHours * hour)
        }

    @Test fun aNewPhotoGoesInTheDraftsFolderOfTheGivenStorage() {
        val photo = newDraftPhoto(storage.root, now)
        assertEquals(File(storage.root, "$DRAFT_PHOTOS_DIR/photo_$now.jpg"), photo)
        assertTrue("the folder must exist so the camera can write into it", photo.parentFile!!.isDirectory)
    }

    @Test fun onlyDraftsOlderThanADayAreDeleted() {
        val abandoned = draft("photo_old.jpg", ageHours = 25)
        val inUse = draft("photo_new.jpg", ageHours = 2)
        deleteOldDraftPhotos(storage.root, now)
        assertFalse(abandoned.exists())
        assertTrue(inUse.exists())
    }

    @Test fun queuedSightingsAreNeverTouched() {
        val queued = File(storage.newFolder("pending"), "photo_old.jpg").apply {
            writeText("photo")
            setLastModified(now - 100 * hour)
        }
        deleteOldDraftPhotos(storage.root, now)
        assertTrue(queued.exists())
    }

    @Test fun cleaningUpWithNoDraftsFolderDoesNothing() = deleteOldDraftPhotos(storage.root, now)

    /** The camera app can only write to folders listed in file_paths.xml; without this line it would crash. */
    @Test fun theCameraIsAllowedToWriteToTheDraftsFolder() {
        val paths = File("src/main/res/xml/file_paths.xml").readText()
        assertTrue(Regex("""<files-path[^>]*path="$DRAFT_PHOTOS_DIR/"""").containsMatchIn(paths))
    }
}
