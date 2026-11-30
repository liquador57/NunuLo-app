package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import my.ums.nunulo.data.local.CitationEntity
import my.ums.nunulo.data.local.LibraryDao
import my.ums.nunulo.data.local.LookAlikeEntity
import my.ums.nunulo.data.local.NameVariantEntity
import my.ums.nunulo.data.local.PlantCitation
import my.ums.nunulo.data.local.PlantCitationEntity
import my.ums.nunulo.data.local.PlantEntity
import my.ums.nunulo.data.local.ReferenceLocalityEntity
import my.ums.nunulo.data.remote.CitationDto
import my.ums.nunulo.data.remote.LookAlikeDto
import my.ums.nunulo.data.remote.PlantCitationDto
import my.ums.nunulo.data.remote.PlantDto
import my.ums.nunulo.data.remote.PlantReviewDto
import my.ums.nunulo.data.remote.ReferenceLocalityDto
import my.ums.nunulo.data.remote.PublicNameDto

// Repository layer for the verified plant library: screens observe Room (offline copy) and refresh()
// replaces that copy with the latest data downloaded from Supabase.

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
    fun names(plantId: Long): Flow<List<NameVariantEntity>> = dao.observeNames(plantId)
    fun lookAlikes(plantId: Long): Flow<List<LookAlikeEntity>> = dao.observeLookAlikes(plantId)
    fun citations(plantId: Long): Flow<List<PlantCitation>> = dao.observeCitations(plantId)
    val plantCount: Flow<Int> = dao.observeCount()
    /** Library entries with no real expert sign-off yet. */
    val awaitingReviewCount: Flow<Int> = dao.observeAwaitingReviewCount()

    /** Matches a Plant.id species name to a cited library entry (exact species or a listed synonym). */
    suspend fun findMatch(scientificName: String): PlantEntity? =
        dao.findByScientificName(normalizeSpeciesName(scientificName))

    /** All library plants keyed by id, for showing names next to sightings. */
    suspend fun plantsById(): Map<Long, PlantEntity> = dao.allPlants().associateBy { it.id }

    /**
     * Downloads the whole library (plants, look-alikes, sources, links, approved local names) and replaces the
     * Room copy in one go. Returns the number of plants. If any download fails, Room is left unchanged.
     */
    suspend fun refresh(): Result<Int> = runCatching {
        val plants = supabase.from("verified_plants").select().decodeList<PlantDto>()
        val lookAlikes = supabase.from("look_alikes").select().decodeList<LookAlikeDto>()
        val citations = supabase.from("source_citations").select().decodeList<CitationDto>()
        val links = supabase.from("plant_citations").select().decodeList<PlantCitationDto>()
        val names = supabase.postgrest.rpc("public_name_variants").decodeList<PublicNameDto>()
        // Who signed each entry off (only signed-off entries come back), keyed by plant for the merge below.
        val reviews = supabase.postgrest.rpc("public_plant_reviews").decodeList<PlantReviewDto>().associateBy { it.plantId }
        // Published records for the map (herbarium specimens), kept on the phone so that layer works offline.
        val references = supabase.postgrest.rpc("public_reference_localities").decodeList<ReferenceLocalityDto>()
        dao.replaceAll(
            plants = plants.map {
                PlantEntity(
                    id = it.id, scientificName = it.scientificName, localName = it.localName,
                    commonName = it.commonName, family = it.family, category = it.category,
                    partUsed = it.partUsed, preparation = it.preparation,
                    illnessTreated = it.illnessTreated, warnings = it.warnings,
                    imageUrl = it.primaryImageUrl, imageCredit = it.imageCredit, synonyms = it.synonyms,
                    isSensitive = it.isSensitive, isSample = it.isSample, ailmentTags = it.ailmentTags,
                    reviewedByLabel = reviews[it.id]?.reviewedByLabel,
                    reviewedAt = reviews[it.id]?.reviewedAt,
                    reviewIsDemo = reviews[it.id]?.isDemo ?: false,
                    imageFocusY = it.imageFocusY,
                )
            },
            lookAlikes = lookAlikes.map { LookAlikeEntity(it.id, it.plantId, it.name, it.isToxic, it.feature) },
            citations = citations.map { CitationEntity(it.id, it.author, it.year, it.title, it.journalOrDoi) },
            plantCitations = links.map { PlantCitationEntity(it.plantId, it.citationId, it.page) },
            names = names.map {
                NameVariantEntity(
                    plantId = it.plantId, localName = it.localName, district = it.district,
                    sourcePerson = it.sourcePerson,
                )
            },
        )
        dao.replaceReferenceLocalities(references.map {
            ReferenceLocalityEntity(
                id = it.id, plantId = it.plantId, sourceType = it.sourceType, latitude = it.latitude,
                longitude = it.longitude, precision = it.precision, localityText = it.localityText,
                label = it.label, eventYear = it.eventYear, gbifKey = it.gbifKey,
            )
        })
        plants.size
    }

    /** Published records for the map: one plant's, or every plant's when [plantId] is null. Works offline. */
    fun referenceRecords(plantId: Long?): Flow<List<ReferenceLocalityEntity>> = dao.observeReferenceLocalities(plantId)

    /** How many published records each plant has (plant id to count). */
    suspend fun referenceCounts(): Map<Long, Int> = dao.observeReferenceCounts().first().associate { it.plantId to it.n }
}
