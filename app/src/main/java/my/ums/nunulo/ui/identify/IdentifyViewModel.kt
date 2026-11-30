package my.ums.nunulo.ui.identify

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.Candidate
import my.ums.nunulo.data.repository.LocationFix
import my.ums.nunulo.data.repository.IdentifyKind
import my.ums.nunulo.data.repository.IdentifyOutcome
import my.ums.nunulo.data.repository.IdentifyRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.LocationProvider
import my.ums.nunulo.data.repository.OfflineException
import my.ums.nunulo.data.repository.PhotoSource
import my.ums.nunulo.data.repository.QuotaException
import my.ums.nunulo.data.repository.SessionExpiredException
import my.ums.nunulo.data.repository.SightingDraft
import java.io.File

// ViewModel for the Identify screen. It takes a photo, asks the server (Plant.id) what species it is, and then
// checks the answer against NunuLo's own cited Sabah library stored in Room. The screen only observes [state].

/** Below this Plant.id confidence the user is asked to pick a candidate or search instead. */
const val LOW_CONFIDENCE = 0.5

/**
 * Everything the result view needs after a successful identification.
 *
 * Plant.id only says *what species it looks like*. Medicinal information is shown only when [match] is not null,
 * i.e. the [selected] species was found in the cited library. That keeps the app from showing a "traditional use"
 * for a plant that no published source documents.
 */
data class IdentifyResultUi(
    val photo: File,
    /** The GPS fix read when a camera photo was taken; null for a gallery photo or when there was no fix. */
    val fix: LocationFix?,
    val outcome: IdentifyOutcome,
    val selected: Candidate,
    /** The cited library entry for [selected], or null = not a documented medicinal plant. */
    val match: PlantEntity?,
    val source: PhotoSource = PhotoSource.CAMERA,
    val capturedAt: Long = 0,
) {
    /** Turns this result into a sighting to log. The plant link is the library match, not the raw Plant.id name. */
    fun toDraft() = SightingDraft(
        photo = photo,
        fix = fix,
        plant = match,
        apiSpecies = selected.scientificName,
        apiConfidence = selected.probability * 100,
        photoSource = source,
        capturedAt = capturedAt,
    )
}

/**
 * The steps of identifying, as a sealed type so the screen's `when` must handle every case.
 * Flow: Idle → Working → (Result | NotPlant | Unsure | Failed | Offline) → back to Idle with
 * [IdentifyViewModel.reset].
 */
sealed interface IdentifyState {
    data object Idle : IdentifyState
    data class Working(val message: String) : IdentifyState
    data class Result(val ui: IdentifyResultUi) : IdentifyState
    data class Failed(val message: String) : IdentifyState
    /** The server gate says the photo is not a plant: no species is shown and nothing can be logged from it. */
    data class NotPlant(val photo: File) : IdentifyState
    /** A plant, but too unclear to name. The photo is kept so it can be sent to an expert without an ID. */
    data class Unsure(
        val photo: File,
        val fix: LocationFix?,
        val source: PhotoSource = PhotoSource.CAMERA,
        val capturedAt: Long = 0,
    ) : IdentifyState {
        fun toDraft() = SightingDraft(photo, fix, plant = null, apiSpecies = null, apiConfidence = null, source, capturedAt)
    }
    /** No internet: the photo is kept so the sighting can still be saved for an expert to name. */
    data class Offline(
        val photo: File,
        val fix: LocationFix?,
        val source: PhotoSource = PhotoSource.CAMERA,
        val capturedAt: Long = 0,
    ) : IdentifyState {
        fun toDraft() = SightingDraft(photo, fix, plant = null, apiSpecies = null, apiConfidence = null, source, capturedAt)
    }
}

/** The message shown when identification fails, chosen from the error (kept separate so it can be unit-tested). */
internal fun identifyFailureMessage(e: Throwable): String = when (e) {
    is QuotaException -> e.message.orEmpty()
    is SessionExpiredException -> "Your sign-in has expired. Sign out and sign in again, then try once more."
    else -> "Plant.id could not be reached. Check your connection and try again."
}

/**
 * Which state a finished identification shows. [match] is the library entry for the best candidate and is only
 * looked up for an identified result. Kept outside the ViewModel so it can be unit-tested without coroutines.
 */
internal fun resultState(
    photo: File,
    fix: LocationFix?,
    outcome: IdentifyOutcome,
    match: PlantEntity?,
    source: PhotoSource = PhotoSource.CAMERA,
    capturedAt: Long = 0,
): IdentifyState =
    when (outcome.kind) {
        IdentifyKind.NOT_PLANT -> IdentifyState.NotPlant(photo)
        IdentifyKind.UNSURE -> IdentifyState.Unsure(photo, fix, source, capturedAt)
        // Plant.id lists its suggestions most likely first, so the first one is its best guess.
        IdentifyKind.IDENTIFIED ->
            IdentifyState.Result(IdentifyResultUi(photo, fix, outcome, outcome.candidates.first(), match, source, capturedAt))
    }

/**
 * Holds the identify flow as a [StateFlow]. The screen collects it with `collectAsStateWithLifecycle()`, so the
 * result survives screen rotation (the ViewModel outlives the composable).
 */
class IdentifyViewModel(
    private val identify: IdentifyRepository,
    private val library: LibraryRepository,
    private val location: LocationProvider,
) : ViewModel() {

    // Private mutable state, public read-only view: only this class can change the state.
    private val _state = MutableStateFlow<IdentifyState>(IdentifyState.Idle)
    val state: StateFlow<IdentifyState> = _state.asStateFlow()

    private val _remaining = MutableStateFlow<Int?>(null)
    /** Identifications left today, as last reported by the server; null until the first one. */
    val remaining: StateFlow<Int?> = _remaining.asStateFlow()

    /**
     * Runs one identification for [photo]:
     * 1. For a camera photo, read GPS now: this is the only moment the phone's position is where the plant is.
     *    (May be null if permission was refused; identifying still works without it.) A gallery photo never
     *    reads GPS, because where the phone is now says nothing about where that photo was taken.
     * 2. Send the photo to the server, which calls Plant.id and counts the daily limit.
     * 3. If the server's gate refused the photo (not a plant, or too unclear), show that and stop: no species.
     * 4. Otherwise take the most likely candidate and look it up in the local cited library
     *    ([LibraryRepository.findMatch] compares the scientific name and listed synonyms). No match means
     *    "not a documented medicinal plant".
     */
    fun onPhotoReady(photo: File, source: PhotoSource) {
        viewModelScope.launch {
            val capturedAt = System.currentTimeMillis()
            val geo = if (source == PhotoSource.CAMERA) {
                _state.value = IdentifyState.Working("Getting your location…")
                location.currentFix()
            } else null
            _state.value = IdentifyState.Working("Identifying the plant…")
            identify.identify(photo, geo?.latitude, geo?.longitude)
                .onSuccess { outcome ->
                    _remaining.value = outcome.remaining
                    // The library is only searched when the server actually named a species.
                    val match = if (outcome.kind == IdentifyKind.IDENTIFIED) {
                        library.findMatch(outcome.candidates.first().scientificName)
                    } else null
                    _state.value = resultState(photo, geo, outcome, match, source, capturedAt)
                }
                .onFailure { e ->
                    _state.value = if (e is OfflineException) {
                        IdentifyState.Offline(photo, geo, source, capturedAt)
                    } else {
                        IdentifyState.Failed(identifyFailureMessage(e))
                    }
                }
        }
    }

    /**
     * User picks another Plant.id candidate; it is matched against the library again, because a different species
     * may (or may not) be documented. Ignored unless a result is showing.
     */
    fun selectCandidate(candidate: Candidate) {
        val current = (_state.value as? IdentifyState.Result)?.ui ?: return
        viewModelScope.launch {
            val match = library.findMatch(candidate.scientificName)
            _state.value = IdentifyState.Result(current.copy(selected = candidate, match = match))
        }
    }

    /** Back to the start (camera prompt). */
    fun reset() {
        _state.value = IdentifyState.Idle
    }
}
