package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.Flow
import my.ums.nunulo.data.local.CitationEntity
import my.ums.nunulo.data.local.LibraryDao
import my.ums.nunulo.data.local.LookAlikeEntity
import my.ums.nunulo.data.local.PlantCitation
import my.ums.nunulo.data.local.PlantCitationEntity
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.LookAlikeDto
import my.ums.nunulo.data.remote.PlantCitationDto
import my.ums.nunulo.data.remote.PlantDto

/**
 * The verified library. Screens always read from Room (works offline);
 * [refresh] pulls the latest cited entries from Supabase when online.
 */
class LibraryRepository(
    private val dao: LibraryDao,
    private val supabase: SupabaseClient,
) {
    fun plants(query: String): Flow<List<PlantEntity>> = dao.observePlants(query.trim())
    fun plant(id: Long): Flow<PlantEntity?> = dao.observePlant(id)
    fun lookAlikes(plantId: Long): Flow<List<LookAlikeEntity>> = dao.observeLookAlikes(plantId)
    fun citations(plantId: Long): Flow<List<PlantCitation>> = dao.observeCitations(plantId)
    val plantCount: Flow<Int> = dao.observeCount()

    /** Matches a Plant.id species name to a cited library entry (exact species or a listed synonym). */
    suspend fun findMatch(scientificName: String): PlantEntity? {
        // Hybrid names may come back as "Hibiscus × rosa-sinensis".
        val name = scientificName.replace("×", " ").replace(Regex("\\s+"), " ").trim()
        return dao.findByScientificName(name)
    }

    /** All library plants keyed by id, for showing names next to sightings. */
    suspend fun plantsById(): Map<Long, PlantEntity> = dao.allPlants().associateBy { it.id }

    suspend fun refresh(): Result<Int> = runCatching {
        val plants = supabase.from("verified_plants").select().decodeList<PlantDto>()
        val lookAlikes = supabase.from("look_alikes").select().decodeList<LookAlikeDto>()
        val citations = supabase.from("source_citations").select().decodeList<CitationDto>()
        val links = supabase.from("plant_citations").select().decodeList<PlantCitationDto>()
        dao.replaceAll(
            plants = plants.map {
                PlantEntity(
                    id = it.id, scientificName = it.scientificName, localName = it.localName,
                    commonName = it.commonName, family = it.family, category = it.category,
                    partUsed = it.partUsed, preparation = it.preparation,
                    illnessTreated = it.illnessTreated, warnings = it.warnings,
                    imageUrl = it.primaryImageUrl, imageCredit = it.imageCredit, synonyms = it.synonyms, isSensitive = it.isSensitive, isSample = it.isSample,
                )
            },
            lookAlikes = lookAlikes.map { LookAlikeEntity(it.id, it.plantId, it.name, it.isToxic, it.feature) },
            citations = citations.map { CitationEntity(it.id, it.author, it.year, it.title, it.journalOrDoi) },
            plantCitations = links.map { PlantCitationEntity(it.plantId, it.citationId, it.page) },
        )
        plants.size
    }
}
