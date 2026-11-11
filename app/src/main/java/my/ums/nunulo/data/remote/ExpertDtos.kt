package my.ums.nunulo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Data for expert credentials (the `expert_profiles` table). An expert's status is not just a role flag: it is
// this record, checked by an admin who must write down how they checked it.

/** What an applicant (or an admin entering it for them) types into the expert application form. */
data class ExpertForm(
    val title: String,
    val fullName: String,
    val qualification: String,
    val affiliation: String,
    val specialty: String,
    /** A staff page link or other proof. Only admins ever see it. */
    val evidence: String,
)

/** One row of `expert_profiles`. A user can read their own row; admins can read all of them. */
@Serializable
data class ExpertProfileDto(
    @SerialName("user_id") val userId: String,
    val title: String? = null,
    @SerialName("full_name") val fullName: String,
    val qualification: String,
    val affiliation: String,
    val specialty: String? = null,
    val evidence: String? = null,
    /** "pending", "approved", "rejected" or "revoked". */
    val status: String,
    /** A placeholder account for demonstrations; always shown as "Demo expert (placeholder account)". */
    @SerialName("is_demo") val isDemo: Boolean = false,
    /** Set when an admin typed the details in on the expert's behalf. */
    @SerialName("entered_by") val enteredBy: String? = null,
    /** How the admin checked the credentials (or why the application was not approved). */
    @SerialName("verification_note") val verificationNote: String? = null,
)
