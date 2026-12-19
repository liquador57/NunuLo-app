package my.ums.nunulo.ui.expert

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.ClaimRow
import my.ums.nunulo.data.remote.NameVariantRow
import my.ums.nunulo.data.remote.OwnWaiting
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.admin.dbMessage

// ViewModel for the expert "Review queue" screen (ExpertQueueScreen.kt). It loads the three kinds of community
// submissions that wait for an expert (sightings, local names, traditional-use claims) and sends the expert's
// decisions to the server. Every decision is a Supabase function, so the server checks the expert role.

/** The three tabs of the review queue. [label] is the text shown on the filter chip. */
enum class QueueTab(val label: String) { SIGHTINGS("Sightings"), NAMES("Local names"), CLAIMS("Claims") }

/**
 * Holds the review queue. The lists are plain Compose state (`mutableStateOf`) so the screen redraws when they change.
 * After every decision the whole queue is reloaded, so a handled item disappears and the counts stay correct.
 */
class ExpertQueueViewModel(
    private val reviews: ReviewRepository,
    private val library: LibraryRepository,
    private val sightingPhotos: SightingRepository,
) : ViewModel() {
    var tab by mutableStateOf(QueueTab.SIGHTINGS)
    var sightings by mutableStateOf<List<SightingRow>>(emptyList())
        private set
    var names by mutableStateOf<List<NameVariantRow>>(emptyList())
        private set
    var claims by mutableStateOf<List<ClaimRow>>(emptyList())
        private set

    /** Library plants by id, used to show a plant's name instead of its number. */
    var plants by mutableStateOf<Map<Long, PlantEntity>>(emptyMap())
        private set
    /** Plant id → how many published records it has, for the flag count on each sighting card. */
    var recordCounts by mutableStateOf<Map<Long, Int>>(emptyMap())
        private set
    /** Sighting id → short-lived link to its main photo, so each queue row can show the user's picture. */
    var photoUrls by mutableStateOf<Map<Long, String>>(emptyMap())
        private set
    /** The expert's own submissions, which are left out of the three lists above. */
    var own by mutableStateOf(OwnWaiting())
        private set
    /** The tabs whose list has arrived at least once; before that an empty list means "not known yet". */
    var loadedTabs by mutableStateOf<Set<QueueTab>>(emptySet())
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /**
     * How many warnings sighting [s] has, from what is known without asking the server about each one: the
     * distance to the nearest record is only worked out when the sighting is opened.
     */
    fun flagCount(s: SightingRow): Int = reviewFlags(s, null, s.plantId?.let { recordCounts[it] ?: 0 }).size

    /**
     * Loads all three lists. A list that fails to load keeps what it showed before, so one failed
     * request never looks like an empty queue; any failure shows the error line.
     */
    fun load() {
        viewModelScope.launch { reload() }
    }

    private suspend fun reload() {
        plants = library.plantsById()
        recordCounts = library.referenceCounts()
        val sightingsResult = reviews.pendingSightings()
        val namesResult = reviews.pendingNames()
        val claimsResult = reviews.unlabelledClaims()
        sightingsResult.onSuccess {
            sightings = it
            loadedTabs = loadedTabs + QueueTab.SIGHTINGS
            loadPhotoLinks(it) // runs on its own, so slow links never hold back the lists, counts or errors
        }
        namesResult.onSuccess { names = it; loadedTabs = loadedTabs + QueueTab.NAMES }
        claimsResult.onSuccess { claims = it; loadedTabs = loadedTabs + QueueTab.CLAIMS }
        reviews.ownWaiting().onSuccess { own = it }
        val anyFailed = sightingsResult.isFailure || namesResult.isFailure || claimsResult.isFailure
        error = if (anyFailed) "Could not load the queue. Check your internet connection." else null
    }

    /**
     * Fetches a signed link for each sighting's photo (the bucket is private). The links are fetched side by side
     * and each photo appears as soon as its own link arrives. The repository caches the links.
     */
    private fun loadPhotoLinks(list: List<SightingRow>) {
        list.forEach { s ->
            viewModelScope.launch {
                sightingPhotos.photoUrl(s.imagePath)?.let { photoUrls = photoUrls + (s.id to it) }
            }
        }
    }

    /** Sends one decision, then reloads. A failure is shown after the reload, which would otherwise clear it. */
    private fun decide(failure: String, action: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            val result = action()
            reload()
            result.onFailure { error = dbMessage(it, failure) }
        }
    }

    /** Approves or rejects a suggested local name. */
    fun reviewName(id: Long, approve: Boolean) {
        decide("Could not save the decision. Check your connection.") { reviews.reviewName(id, approve) }
    }

    /** Labels a traditional-use claim (`needs_research` or `rejected`). Claims are never shown as advice. */
    fun labelClaim(id: Long, label: String) {
        decide("Could not save the label. Check your connection.") { reviews.labelClaim(id, label) }
    }

    /**
     * Deletes spam, duplicates or a submission whose source withdrew consent.
     * [kind] is `"name"` or `"claim"`, the value the server function `delete_community_item` expects.
     */
    fun deleteItem(kind: String, id: Long) {
        decide("Could not delete it. Check your connection.") { reviews.deleteCommunityItem(kind, id) }
    }
}
