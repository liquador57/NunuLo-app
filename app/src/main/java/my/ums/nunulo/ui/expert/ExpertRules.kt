package my.ums.nunulo.ui.expert

import my.ums.nunulo.data.remote.ExpertForm
import my.ums.nunulo.data.remote.OwnWaiting

// Rules for expert credentials that need no Android or network code, so they can be unit-tested
// (ExpertRulesTest). The database enforces the same limits; these give the user the message before sending.

/** The longest a title ("Dr"), the proof and the admin's decision note may be (the same limits as the database). */
const val EXPERT_TITLE_MAX = 30
const val EXPERT_PROOF_MAX = 500
const val EXPERT_NOTE_MAX = 500

/** The longest any other field of the application may be (the database has the same limit). */
const val EXPERT_FIELD_MAX = 120

/** What every demo placeholder account is shown as, wherever an expert's name would appear. */
const val DEMO_EXPERT_LABEL = "Demo expert (placeholder account)"

/** Returns the first problem with [form] as a message for the user, or null when it can be sent. */
fun validateExpertForm(form: ExpertForm): String? = when {
    form.fullName.isBlank() -> "Enter your full name."
    form.qualification.isBlank() -> "Enter your qualification."
    form.affiliation.isBlank() -> "Enter where you work or study."
    listOf(form.fullName, form.qualification, form.affiliation, form.specialty).any { it.trim().length > EXPERT_FIELD_MAX } ->
        "Use $EXPERT_FIELD_MAX characters or fewer."
    form.title.trim().length > EXPERT_TITLE_MAX -> "Use $EXPERT_TITLE_MAX characters or fewer for the title."
    form.evidence.trim().length > EXPERT_PROOF_MAX -> "Use $EXPERT_PROOF_MAX characters or fewer for the proof."
    else -> null
}

/** "1 sighting you sent is waiting for another expert", or null when nothing of theirs waits on this [tab]. */
fun ownWaitingText(tab: QueueTab, own: OwnWaiting): String? {
    val (count, word) = when (tab) {
        QueueTab.SIGHTINGS -> own.sightings to "sighting"
        QueueTab.NAMES -> own.names to "local name"
        QueueTab.CLAIMS -> own.claims to "claim"
    }
    return when (count) {
        0 -> null
        1 -> "1 $word you sent is waiting for another expert"
        else -> "$count ${word}s you sent are waiting for another expert"
    }
}

/**
 * The line shown when a queue tab has no items. "Nothing waiting" is only true once the list has [loaded];
 * after a failed first load it is null, because the error message already says what happened.
 */
fun emptyQueueText(tab: QueueTab, loaded: Boolean, failed: Boolean): String? = when {
    loaded -> "No ${tab.label.lowercase()} waiting."
    failed -> null
    else -> "Loading…"
}

/**
 * The line shown wherever an expert confirmed or signed off something: "Dr Jane Doe, Universiti Malaysia Sabah".
 * A demo account never shows a person's name or an institution. (The server builds the same line in
 * `expert_byline`; this copy is for screens that already hold the profile, such as the admin's list.)
 */
fun expertByline(title: String?, fullName: String, affiliation: String, isDemo: Boolean): String {
    if (isDemo) return DEMO_EXPERT_LABEL
    val name = listOfNotNull(title?.trim()?.takeIf { it.isNotEmpty() }, fullName.trim()).joinToString(" ")
    return "$name, ${affiliation.trim()}"
}
