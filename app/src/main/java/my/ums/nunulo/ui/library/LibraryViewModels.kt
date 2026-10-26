package my.ums.nunulo.ui.library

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

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(repo: LibraryRepository) : ViewModel() {
    val query = MutableStateFlow("")

    val plants: StateFlow<List<PlantEntity>> = query
        .flatMapLatest { repo.plants(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

data class PlantDetailUi(
    val plant: PlantEntity? = null,
    val lookAlikes: List<LookAlikeEntity> = emptyList(),
    val citations: List<PlantCitation> = emptyList(),
    val loaded: Boolean = false,
)

class PlantViewModel(repo: LibraryRepository, plantId: Long) : ViewModel() {
    val ui: StateFlow<PlantDetailUi> = combine(
        repo.plant(plantId),
        repo.lookAlikes(plantId),
        repo.citations(plantId),
    ) { plant, looks, cites -> PlantDetailUi(plant, looks, cites, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlantDetailUi())
}
