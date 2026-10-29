package my.ums.nunulo.ui.expert

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.SightingRow
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.ReviewDecision
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingRepository

// ViewModel for ExpertReviewScreen: an expert reviews ONE submitted sighting. It loads the sighting and its
// private photo, lets the expert pick the confirmed species, and sends the decision (confirm / retake / reject)
// to the server function `review_sighting`. The app never changes points itself; that happens on the server.

/**
 * State for reviewing sighting [sightingId]. The sighting and the photo link are loaded once in `init`, because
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

    /** Short-lived signed link to the private photo (the storage bucket is not public). */
    var photoUrl by mutableStateOf<String?>(null)
        private set

    /** All library plants, sorted by local name, for the species dropdown. */
    var plants by mutableStateOf<List<PlantEntity>>(emptyList())
        private set
    var selectedPlantId by mutableStateOf<Long?>(null)
    var feedback by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set

    /** True while the decision is being saved, so the buttons cannot send it twice. */
    var busy by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            plants = library.plantsById().values.sortedBy { it.localName }
            reviews.sighting(sightingId)
                .onSuccess { s ->
                    sighting = s
                    selectedPlantId = s.plantId // start from the library plant matched when the sighting was logged (if any)
                    photoUrl = sightings.photoUrl(s.imagePath)
                }
                .onFailure { error = "Could not load this sighting." }
        }
    }

    /**
     * Validates and saves the decision, then calls [onDone] (goes back to the queue).
     * Rules checked here first so the expert gets a clear message without a network call:
     * confirming needs a library species; retake or reject needs a reason so the contributor knows what to do.
     */
    fun decide(decision: ReviewDecision, onDone: () -> Unit) {
        error = when {
            decision == ReviewDecision.CONFIRMED && selectedPlantId == null ->
                "Choose the confirmed species from the library first."
            decision != ReviewDecision.CONFIRMED && feedback.isBlank() ->
                "Write a reason so the contributor knows what to do."
            else -> null
        }
        if (error != null) return
        busy = true
        viewModelScope.launch {
            reviews.reviewSighting(sightingId, decision, selectedPlantId, feedback)
                .onSuccess { onDone() }
                // Server errors are shown by their first line only (e.g. "already reviewed").
                .onFailure { error = it.message?.substringBefore('\n') ?: "Could not save the review." }
            busy = false
        }
    }
}
