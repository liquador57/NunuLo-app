package my.ums.nunulo.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.LookAlikeEntity
import my.ums.nunulo.data.local.NameVariantEntity
import my.ums.nunulo.data.local.PlantCitation
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.LibraryFilter
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.WorkspaceRepository
import my.ums.nunulo.data.repository.applyFilter

// ViewModels for the offline plant library: the searchable list (LibraryViewModel) and one plant's profile
// (PlantViewModel). Both read Room through LibraryRepository as Flows and expose them as StateFlows for the screens.

/** How long a StateFlow keeps its upstream running after the last screen stops watching (survives rotation). */
private const val STOP_TIMEOUT_MS = 5_000L

/** A search is recorded in "recent searches" only after the user stops typing for this long. */
private const val RECORD_SEARCH_DELAY_MS = 1_500L

/**
 * Library list: search text + chip filters → matching plants.
 *
 * Pipeline: [query] → `flatMapLatest` (a new Room query per text; the old one is cancelled) → `combine` with
 * [filter] (category / part / ailment chips, applied in memory) → [plants]. Room flows re-emit when the library is
 * synced, so the list updates by itself.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class LibraryViewModel(repo: LibraryRepository, private val workspace: WorkspaceRepository) : ViewModel() {
    /** Search box text. The screen writes to it directly. */
    val query = MutableStateFlow("")

    val recentSearches: StateFlow<List<String>> =
        workspace.recentSearches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        // A search counts once the user stops typing for 1.5 s, so "t", "tu", "tun"… are not all saved.
        viewModelScope.launch {
            query.debounce(RECORD_SEARCH_DELAY_MS).collect { workspace.recordSearch(it) }
        }
    }

    fun clearSearches() {
        viewModelScope.launch { workspace.clearSearches() }
    }

    /** Selected filter chips. The screen replaces it with a `copy(...)` when a chip is tapped. */
    val filter = MutableStateFlow(LibraryFilter())

    val plants: StateFlow<List<PlantEntity>> = query
        .flatMapLatest { repo.plants(it) }
        .combine(filter) { list, f -> applyFilter(list, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
}

/** Everything the plant profile shows. [loaded] tells "still loading" apart from "plant not found". */
data class PlantDetailUi(
    val plant: PlantEntity? = null,
    val names: List<NameVariantEntity> = emptyList(),
    val lookAlikes: List<LookAlikeEntity> = emptyList(),
    val citations: List<PlantCitation> = emptyList(),
    val loaded: Boolean = false,
)

/**
 * One plant's profile, built by combining four Room flows (plant, local names, look-alikes, citations) into a
 * single [PlantDetailUi]. `combine` waits until each flow has emitted once, then re-emits when any of them changes.
 */
class PlantViewModel(
    repo: LibraryRepository,
    private val plantId: Long,
    private val workspace: WorkspaceRepository,
) : ViewModel() {
    val isSaved: StateFlow<Boolean> =
        workspace.isSaved(plantId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    /** Bookmarks or un-bookmarks the plant. Returns false for guests (they must sign in to save). */
    fun toggleSaved(): Boolean {
        if (!workspace.signedIn()) return false
        viewModelScope.launch { workspace.toggle(plantId) }
        return true
    }

    val ui: StateFlow<PlantDetailUi> = combine(
        repo.plant(plantId),
        repo.names(plantId),
        repo.lookAlikes(plantId),
        repo.citations(plantId),
    ) { plant, names, looks, cites -> PlantDetailUi(plant, names, looks, cites, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlantDetailUi())
}
