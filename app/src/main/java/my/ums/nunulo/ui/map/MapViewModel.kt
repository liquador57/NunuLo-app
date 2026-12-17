package my.ums.nunulo.ui.map

import my.ums.nunulo.data.repository.shownName
import my.ums.nunulo.data.repository.NameMode
import my.ums.nunulo.data.local.PlantEntity
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.local.ReferenceLocalityEntity
import my.ums.nunulo.data.remote.PublicSighting
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.MapRepository

// ViewModel for the public map. The map has two layers that answer the question "where does this herb really grow?":
//  1. Published records  - herbarium specimens from GBIF, kept in the phone's database (Room), so they show offline.
//  2. Confirmed sightings - sightings an expert confirmed as growing WILD, loaded from the server.
// A sighting sent from someone's garden is never here: the server only returns the wild ones.

/** What the user tapped on the map: a published record or a confirmed sighting. */
sealed interface MapSelection {
    data class Record(val record: ReferenceLocalityEntity) : MapSelection
    data class Sighting(val sighting: PublicSighting) : MapSelection
}

/**
 * Holds both layers, the plant filter, which layers are switched on, and the selected item.
 *
 * Uses Compose `mutableStateOf` instead of StateFlow: the screen reads these properties directly and Compose
 * recomposes when they change. `private set` means only this class can change the loaded data.
 */
class MapViewModel(private val repo: MapRepository, private val library: LibraryRepository) : ViewModel() {
    var sightings by mutableStateOf<List<PublicSighting>>(emptyList())
        private set
    var records by mutableStateOf<List<ReferenceLocalityEntity>>(emptyList())
        private set
    /** Confirmed sightings with a place reported by the photographer (orange pins, their own layer). */
    var reported by mutableStateOf<List<PublicSighting>>(emptyList())
        private set

    /** Library plants by id, for the filter and for naming a published record. */
    private var plantsById by mutableStateOf<Map<Long, PlantEntity>>(emptyMap())

    /** The plant-name setting; the screen keeps it in step with LocalNameMode. */
    var nameMode by mutableStateOf(NameMode.ENGLISH)

    /**
     * Plant id → name under the current setting, for the filter, records and sightings. `derivedStateOf` caches the
     * map and rebuilds it only when the library or the setting changes, not on every read during drawing.
     */
    private val plantNamesState = derivedStateOf {
        plantsById.mapValues { (_, p) -> shownName(p.localName, p.scientificName, p.commonName, nameMode).text }
    }
    val plantNames: Map<Long, String> get() = plantNamesState.value

    /** Plant chosen in the filter; null = show all plants. */
    var filterPlantId by mutableStateOf<Long?>(null)
        private set
    var showRecords by mutableStateOf(true)
    var showSightings by mutableStateOf(true)
    var showReported by mutableStateOf(true)
    var selected by mutableStateOf<MapSelection?>(null)

    /** True when the sightings could not be loaded. The published records still show, because they are on the phone. */
    var offline by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set

    init {
        // The records are a Room Flow: this keeps [records] up to date whenever the library is synced.
        viewModelScope.launch {
            library.referenceRecords(null).collect {
                records = it
                plantsById = library.plantsById()
            }
        }
    }

    /** Records and sightings of the filtered plant (or of every plant), whether or not their layer is switched on. */
    val filteredRecords get() = records.filter { filterPlantId == null || it.plantId == filterPlantId }
    val filteredSightings get() = sightings.filter { filterPlantId == null || it.plantId == filterPlantId }
    val filteredReported get() = reported.filter { filterPlantId == null || it.plantId == filterPlantId }

    /** Plants that have something to show, for the filter menu: (plantId, shown name), A to Z. */
    private val plantsState = derivedStateOf {
        val names = plantNames
        (records.map { it.plantId } + sightings.map { it.plantId } + reported.map { it.plantId }).distinct()
            .mapNotNull { id -> names[id]?.let { id to it } }
            .sortedBy { it.second.lowercase() }
    }
    val plants: List<Pair<Long, String>> get() = plantsState.value

    /** Changes the plant filter. The details card closes, because that item may now be hidden. */
    fun choosePlant(plantId: Long?) {
        filterPlantId = plantId
        selected = null
    }

    /** Fetches sightings. On failure the previous list is kept and [offline] is set, so the map is not wiped. */
    fun load() {
        viewModelScope.launch {
            loading = true
            repo.confirmedSightings()
                .onSuccess { sightings = it; offline = false }
                .onFailure { offline = true }
            // A failure here keeps the previous list; the offline note above already covers the sightings layer.
            repo.reportedSightings().onSuccess { reported = it }
            loading = false
        }
    }
}
