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
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.ReviewRepository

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
    var error by mutableStateOf<String?>(null)
        private set

    /**
     * How many warnings sighting [s] has, from what is known without asking the server about each one: the
     * distance to the nearest record is only worked out when the sighting is opened.
     */
    fun flagCount(s: SightingRow): Int = reviewFlags(s, null, s.plantId?.let { recordCounts[it] } ?: 0).size

    /**
     * Loads all three lists. Each list falls back to empty on its own, so one failed request still shows the
     * others, but any failure shows the error line.
     */
    fun load() {
        viewModelScope.launch {
            plants = library.plantsById()
            recordCounts = library.referenceCounts()
            val sightingsResult = reviews.pendingSightings()
            val namesResult = reviews.pendingNames()
            val claimsResult = reviews.unlabelledClaims()
            sightings = sightingsResult.getOrDefault(emptyList())
            names = namesResult.getOrDefault(emptyList())
            claims = claimsResult.getOrDefault(emptyList())
            val anyFailed = sightingsResult.isFailure || namesResult.isFailure || claimsResult.isFailure
            error = if (anyFailed) "Could not load the queue. Check your internet connection." else null
        }
    }

    /** Approves or rejects a suggested local name. */
    fun reviewName(id: Long, approve: Boolean) {
        viewModelScope.launch {
            reviews.reviewName(id, approve).onFailure { error = "Could not save the decision." }
            load()
        }
    }

    /** Labels a traditional-use claim (`needs_research` or `rejected`). Claims are never shown as advice. */
    fun labelClaim(id: Long, label: String) {
        viewModelScope.launch {
            reviews.labelClaim(id, label).onFailure { error = "Could not save the label." }
            load()
        }
    }

    /**
     * Deletes spam, duplicates or a submission whose source withdrew consent.
     * [kind] is `"name"` or `"claim"`, the value the server function `delete_community_item` expects.
     */
    fun deleteItem(kind: String, id: Long) {
        viewModelScope.launch {
            reviews.deleteCommunityItem(kind, id).onFailure { error = "Could not delete it." }
            load()
        }
    }
}
