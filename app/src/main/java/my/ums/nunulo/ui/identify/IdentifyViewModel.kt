package my.ums.nunulo.ui.identify

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.Candidate
import my.ums.nunulo.data.repository.GeoPoint
import my.ums.nunulo.data.repository.IdentifyOutcome
import my.ums.nunulo.data.repository.IdentifyRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.LocationProvider
import my.ums.nunulo.data.repository.OfflineException
import my.ums.nunulo.data.repository.QuotaException
import my.ums.nunulo.data.repository.SightingDraft
import java.io.File

/** Below this Plant.id confidence the user is asked to pick a candidate or search instead. */
const val LOW_CONFIDENCE = 0.5

data class IdentifyResultUi(
    val photo: File,
    val location: GeoPoint?,
    val outcome: IdentifyOutcome,
    val selected: Candidate,
    /** The cited library entry for [selected], or null = not a documented medicinal plant. */
    val match: PlantEntity?,
) {
    fun toDraft() = SightingDraft(
        photo = photo,
        location = location,
        plant = match,
        apiSpecies = selected.scientificName,
        apiConfidence = selected.probability * 100,
    )
}

sealed interface IdentifyState {
    data object Idle : IdentifyState
    data class Working(val message: String) : IdentifyState
    data class Result(val ui: IdentifyResultUi) : IdentifyState
    data class Failed(val message: String) : IdentifyState
    /** No internet: the photo is kept so the sighting can still be saved for an expert to name. */
    data class Offline(val photo: File, val location: GeoPoint?) : IdentifyState {
        fun toDraft() = SightingDraft(photo, location, plant = null, apiSpecies = null, apiConfidence = null)
    }
}

class IdentifyViewModel(
    private val identify: IdentifyRepository,
    private val library: LibraryRepository,
    private val location: LocationProvider,
) : ViewModel() {

    private val _state = MutableStateFlow<IdentifyState>(IdentifyState.Idle)
    val state: StateFlow<IdentifyState> = _state.asStateFlow()

    fun onPhotoReady(photo: File) {
        viewModelScope.launch {
            _state.value = IdentifyState.Working("Getting your location…")
            val geo = location.current()
            _state.value = IdentifyState.Working("Identifying the plant…")
            identify.identify(photo, geo?.latitude, geo?.longitude)
                .onSuccess { outcome ->
                    val top = outcome.candidates.firstOrNull()
                    _state.value = if (top == null) {
                        IdentifyState.Failed("No plant was recognised. Try a closer photo of the leaves or flowers.")
                    } else {
                        IdentifyState.Result(IdentifyResultUi(photo, geo, outcome, top, library.findMatch(top.scientificName)))
                    }
                }
                .onFailure { e ->
                    _state.value = when (e) {
                        is OfflineException -> IdentifyState.Offline(photo, geo)
                        is QuotaException -> IdentifyState.Failed(e.message.orEmpty())
                        else -> IdentifyState.Failed("Plant.id could not be reached. Check your connection and try again.")
                    }
                }
        }
    }

    /** User picks another Plant.id candidate; it is matched against the library again. */
    fun selectCandidate(candidate: Candidate) {
        val current = (_state.value as? IdentifyState.Result)?.ui ?: return
        viewModelScope.launch {
            _state.value = IdentifyState.Result(current.copy(selected = candidate, match = library.findMatch(candidate.scientificName)))
        }
    }

    fun reset() {
        _state.value = IdentifyState.Idle
    }
}
