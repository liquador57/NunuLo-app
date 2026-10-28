package my.ums.nunulo.ui.library

import my.ums.nunulo.data.repository.applyFilter
import my.ums.nunulo.data.repository.LibraryFilter
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.FlowPreview
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import my.ums.nunulo.data.local.LookAlikeEntity
import my.ums.nunulo.data.local.PlantCitation
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.repository.LibraryRepository

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class LibraryViewModel(repo: LibraryRepository, private val workspace: my.ums.nunulo.data.repository.WorkspaceRepository) : ViewModel() {
    val query = MutableStateFlow("")

    val recentSearches: StateFlow<List<String>> =
        workspace.recentSearches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // A search counts once the user stops typing for 1.5 s.
        viewModelScope.launch {
            query.debounce(1_500).collect { workspace.recordSearch(it) }
        }
    }

    fun clearSearches() {
        viewModelScope.launch { workspace.clearSearches() }
    }

    val filter = MutableStateFlow(LibraryFilter())

    val plants: StateFlow<List<PlantEntity>> = query
        .flatMapLatest { repo.plants(it) }
        .combine(filter) { list, f -> applyFilter(list, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

data class PlantDetailUi(
    val plant: PlantEntity? = null,
    val names: List<my.ums.nunulo.data.local.NameVariantEntity> = emptyList(),
    val lookAlikes: List<LookAlikeEntity> = emptyList(),
    val citations: List<PlantCitation> = emptyList(),
    val loaded: Boolean = false,
)

class PlantViewModel(repo: LibraryRepository, private val plantId: Long, private val workspace: my.ums.nunulo.data.repository.WorkspaceRepository) : ViewModel() {
    val isSaved: StateFlow<Boolean> =
        workspace.isSaved(plantId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Returns false for guests (they must sign in to save). */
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
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlantDetailUi())
}
