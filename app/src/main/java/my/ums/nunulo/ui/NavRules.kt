package my.ums.nunulo.ui

// Rules that decide what each role sees first: which bottom-bar tabs, and the numbers on the citizen's Home.
// Plain functions with no Compose code, so they can be unit-tested (NavRulesTest). Each role lands on its own
// tasks (Nielsen heuristic 7: efficiency of use).

/** One bottom-bar tab: where it goes and the word under its icon. */
data class TabSpec(val route: String, val label: String)

/**
 * The five bottom-bar tabs for a [role] ("citizen", "expert", "admin", or null for a guest).
 * Only the middle tab changes: citizens and guests scan, experts review, admins manage. Experts and admins can
 * still scan from a card on their Home.
 */
internal fun tabSpecsFor(role: String?): List<TabSpec> {
    val middle = when (role) {
        "expert" -> TabSpec(Routes.EXPERT, "Review")
        "admin" -> TabSpec(Routes.ADMIN, "Manage")
        else -> TabSpec(Routes.IDENTIFY, "Scan")
    }
    return listOf(
        TabSpec(Routes.HOME, "Home"),
        TabSpec(Routes.LIBRARY, "Library"),
        middle,
        TabSpec(Routes.MAP, "Map"),
        TabSpec(Routes.ME, "Me"),
    )
}

/** Every route that can be a bottom tab, for any role. */
private val TAB_ROUTES = setOf(Routes.HOME, Routes.LIBRARY, Routes.IDENTIFY, Routes.EXPERT, Routes.ADMIN, Routes.MAP, Routes.ME)

/** True when moving [from] one bottom tab [to] another: that only crossfades, while opening a screen slides. */
internal fun isTabSwitch(from: String?, to: String?): Boolean = from in TAB_ROUTES && to in TAB_ROUTES

/** Just the tab words for a role, in order. */
internal fun tabLabelsFor(role: String?): List<String> = tabSpecsFor(role).map { it.label }

/** The three numbers on the citizen's Home: sightings waiting for an expert, needing a retake, and confirmed. */
data class SightingSummary(val waiting: Int, val retake: Int, val confirmed: Int)

/** Counts a user's sightings by status (the database's status words). Rejected ones are not shown on Home. */
internal fun summariseSightings(statuses: List<String>): SightingSummary = SightingSummary(
    waiting = statuses.count { it == "pending" },
    retake = statuses.count { it == "retake_requested" },
    confirmed = statuses.count { it == "confirmed" },
)
