package my.ums.nunulo.data.repository

import my.ums.nunulo.data.local.PlantEntity

// Library screen filter chips (category, plant part, ailment group) and the pure function that applies them.
// No Android code, so it is unit-tested directly (LibraryFilterTest).

/** Library filter chips; null means "any". All set filters must match. */
data class LibraryFilter(val category: String? = null, val part: String? = null, val ailment: String? = null) {
    val isEmpty get() = category == null && part == null && ailment == null
}

val CATEGORIES = listOf("Herb", "Shrub", "Tree", "Climber", "Fern")
val PART_KEYWORDS = listOf("Leaf", "Root", "Stem", "Bark", "Shoot", "Fruit", "Flower", "Rhizome", "Whole plant")
val AILMENT_GROUPS = listOf("Skin & wounds", "Digestive", "Pain & fever", "Respiratory", "Women's health", "Blood pressure")

/** Words in "part used" that count as each keyword (e.g. "leaves" for Leaf). */
private fun partWords(keyword: String): List<String> = when (keyword) {
    "Leaf" -> listOf("leaf", "leaves")
    else -> listOf(keyword.lowercase())
}

/** The plants that match every set field of [f]; an empty filter returns all of them. */
fun applyFilter(plants: List<PlantEntity>, f: LibraryFilter): List<PlantEntity> = plants.filter { p ->
    (f.category == null || p.category.equals(f.category, ignoreCase = true)) &&
        (f.part == null || partWords(f.part).any { p.partUsed.orEmpty().lowercase().contains(it) }) &&
        (f.ailment == null || parseList(p.ailmentTags).any { it.equals(f.ailment, ignoreCase = true) })
}
