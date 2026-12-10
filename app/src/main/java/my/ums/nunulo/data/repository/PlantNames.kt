package my.ums.nunulo.data.repository

// Pure rules for the plant-name setting (no Android code, unit-tested in PlantNamesTest). The library stores three
// kinds of name: localName (the traditional name as cited, e.g. "Gosing"), scientificName, and commonName, a text
// such as "Senduduk (Malay); Straits rhododendron (English)". English and Malay names are read out of that text.
// A missing name is never invented: the traditional name is shown instead, marked as a fallback.

/** How plant names are shown to the user. English is the default. */
enum class NameMode(val key: String, val label: String) {
    ENGLISH("english", "English"),
    TRADITIONAL("traditional", "Traditional (cited)"),
    SCIENTIFIC("scientific", "Scientific"),
    MALAY("malay", "Malay");

    companion object {
        /** The mode saved under [key]; anything unknown (or nothing saved) means [ENGLISH]. */
        fun fromKey(key: String?): NameMode = entries.firstOrNull { it.key == key } ?: ENGLISH
    }
}

/** The English and Malay names found in a plant's commonName text; null when the text has none. */
data class CommonNames(val english: String?, val malay: String?)

/** A name ready to show: [isFallback] marks a traditional name shown because the chosen one is missing. */
data class ShownName(val text: String, val isFallback: Boolean, val italic: Boolean)

/** One "names (Label)" group, e.g. "noni, Indian mulberry (English)". Semicolons and brackets end a group. */
private val NAME_GROUP = Regex("""([^;()]+?)\s*\(([^)]+)\)""")

/**
 * Reads the English and Malay names out of [text]. Each "names (Label)" group counts: label "Malay" or "Malaysia"
 * is Malay, "English" is English, any other label (e.g. "Sabah") is ignored. Only the first name of a group is used,
 * trimmed, with its first letter upper-cased. The first group for each language wins.
 */
fun parseCommonNames(text: String?): CommonNames {
    if (text.isNullOrBlank()) return CommonNames(null, null)
    var english: String? = null
    var malay: String? = null
    for (match in NAME_GROUP.findAll(text)) {
        val names = match.groupValues[1].trimStart(',', ';', ' ').trim()
        val first = names.substringBefore(',').trim().replaceFirstChar { it.uppercase() }
        if (first.isEmpty()) continue
        when (match.groupValues[2].trim().lowercase()) {
            "malay", "malaysia" -> if (malay == null) malay = first
            "english" -> if (english == null) english = first
        }
    }
    return CommonNames(english, malay)
}

/** The name to show for a plant under [mode] (see [NameMode]); scientific names are shown in italics. */
fun shownName(localName: String, scientificName: String, commonName: String?, mode: NameMode): ShownName {
    val names by lazy { parseCommonNames(commonName) }
    val chosen = when (mode) {
        NameMode.TRADITIONAL -> return ShownName(localName, isFallback = false, italic = false)
        NameMode.SCIENTIFIC -> return ShownName(scientificName, isFallback = false, italic = true)
        NameMode.ENGLISH -> names.english
        NameMode.MALAY -> names.malay
    }
    return if (chosen != null) ShownName(chosen, isFallback = false, italic = false)
    else ShownName(localName, isFallback = true, italic = false)
}
