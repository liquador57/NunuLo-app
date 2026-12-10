package my.ums.nunulo.ui.expert

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.ReviewContext
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.ReviewDecision
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.admin.dbMessage

// ViewModel for the expert's "Review sighting" screen. It loads the sighting, both photos and the published
// records near it, and sends the expert's decision to the server function `review_sighting`. The app never
// changes points or the map itself; that happens on the server.

/** The four things an expert can decide. Wild and cultivated are both "confirmed" for the species. */
enum class ReviewChoice { CONFIRM_WILD, CONFIRM_CULTIVATED, RETAKE, REJECT }

/**
 * State for reviewing sighting [sightingId]. The sighting and the photo links are loaded once in `init`, because
 * the ViewModel lives exactly as long as this screen.
 */
class ExpertReviewViewModel(
    private val sightingId: Long,
    private val reviews: ReviewRepository,
    private val sightings: SightingRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    var sighting by mutableStateOf<SightingRow?>(null)
        private set

    /** Short-lived signed links to the private photos (the storage bucket is not public). */
    var photoUrl by mutableStateOf<String?>(null)
        private set
    var contextPhotoUrl by mutableStateOf<String?>(null)
        private set

    /** Published records of the selected species near this sighting; null until loaded. */
    var context by mutableStateOf<ReviewContext?>(null)
        private set

    /** True when the published records could not be loaded, which is not the same as there being none. */
    var contextFailed by mutableStateOf(false)
        private set
    private var contextJob: Job? = null

    /** All library plants, sorted by local name, for the species dropdown. */
    var plants by mutableStateOf<List<PlantEntity>>(emptyList())
        private set
    var selectedPlantId by mutableStateOf<Long?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** True while the decision is being saved, so the buttons cannot send it twice. */
    var busy by mutableStateOf(false)
        private set

    /** The warnings for this sighting, worked out from the sighting and the published records. */
    val flags: List<ReviewFlag>
        get() {
            val s = sighting ?: return emptyList()
            return reviewFlags(s, context?.nearestDistanceM, context?.recordCount)
        }

    init {
        viewModelScope.launch {
            plants = library.plantsById().values.sortedBy { it.localName }
            reviews.sighting(sightingId)
                .onSuccess { s ->
                    sighting = s
                    // Start from the library plant matched when the sighting was logged (if any).
                    s.plantId?.let { selectPlant(it) }
                    photoUrl = sightings.photoUrl(s.imagePath)
                    contextPhotoUrl = s.contextImagePath?.let { sightings.photoUrl(it) }
                }
                .onFailure { error = "Could not load this sighting. Check your connection." }
        }
    }

    /** The expert picked another species: the published records to compare against change with it. */
    fun selectPlant(plantId: Long) {
        selectedPlantId = plantId
        error = null // "choose the species first" no longer applies
        context = null // the old species' records must not stand beside the new name
        contextFailed = false
        contextJob?.cancel() // a slow answer for the previous species must not replace this one
        contextJob = viewModelScope.launch {
            reviews.reviewContext(sightingId, plantId)
                .onSuccess { context = it }
                // Without the records the expert can still decide, but the screen says they are missing.
                .onFailure { contextFailed = true }
        }
    }

    /**
     * Saves the decision, then calls [onDone] (goes back to the queue).
     * Rules checked here first so the expert gets a clear message without a network call:
     * confirming needs a library species; retake or reject needs a [reason] so the contributor knows what to do.
     * If the server refuses (for example the expert's credentials were revoked), its message is shown and the
     * screen stays as it was: nothing is half-saved, because the server does it all in one transaction.
     */
    fun decide(choice: ReviewChoice, reason: String, onDone: () -> Unit) {
        val confirming = choice == ReviewChoice.CONFIRM_WILD || choice == ReviewChoice.CONFIRM_CULTIVATED
        error = when {
            confirming && selectedPlantId == null -> "Choose the confirmed species from the library first."
            !confirming && reason.isBlank() -> "Write a reason so the contributor knows what to do."
            else -> null
        }
        if (error != null || busy) return
        busy = true
        val decision = when (choice) {
            ReviewChoice.CONFIRM_WILD, ReviewChoice.CONFIRM_CULTIVATED -> ReviewDecision.CONFIRMED
            ReviewChoice.RETAKE -> ReviewDecision.RETAKE
            ReviewChoice.REJECT -> ReviewDecision.REJECTED
        }
        val isWild = when (choice) {
            ReviewChoice.CONFIRM_WILD -> true
            ReviewChoice.CONFIRM_CULTIVATED -> false
            else -> null
        }
        viewModelScope.launch {
            reviews.reviewSighting(sightingId, decision, selectedPlantId, reason, isWild)
                .onSuccess { onDone() }
                // A refusal by the server is shown as it is (e.g. "Sighting is not pending").
                .onFailure { error = dbMessage(it, "Could not save the review. Check your connection and try again.") }
            busy = false
        }
    }
}
