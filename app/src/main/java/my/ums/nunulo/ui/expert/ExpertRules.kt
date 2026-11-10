package my.ums.nunulo.ui.expert

import my.ums.nunulo.data.remote.ExpertForm

// Rules for expert credentials that need no Android or network code, so they can be unit-tested
// (ExpertRulesTest). The database enforces the same limits; these give the user the message before sending.

/** The longest any field of the application may be (the database has the same limit). */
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
    else -> null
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
