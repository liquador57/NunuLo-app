package my.ums.nunulo

import my.ums.nunulo.data.remote.ExpertForm
import my.ums.nunulo.ui.expert.expertByline
import my.ums.nunulo.ui.expert.validateExpertForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The expert application form's checks, and the line shown wherever an expert's decision is displayed. */
class ExpertRulesTest {
    private fun form(
        fullName: String = "Jane Doe",
        qualification: String = "PhD Botany",
        affiliation: String = "Universiti Malaysia Sabah",
    ) = ExpertForm(title = "Dr", fullName = fullName, qualification = qualification, affiliation = affiliation, specialty = "", evidence = "")

    @Test fun blankNameIsRefused() = assertEquals("Enter your full name.", validateExpertForm(form(fullName = " ")))
    @Test fun blankQualificationIsRefused() = assertEquals("Enter your qualification.", validateExpertForm(form(qualification = "")))
    @Test fun blankAffiliationIsRefused() = assertEquals("Enter where you work or study.", validateExpertForm(form(affiliation = "")))
    @Test fun over120IsRefused() = assertEquals("Use 120 characters or fewer.", validateExpertForm(form(affiliation = "a".repeat(121))))
    @Test fun completeFormPasses() = assertNull(validateExpertForm(form()))

    @Test fun bylineWithTitle() =
        assertEquals("Dr Jane Doe, Universiti Malaysia Sabah", expertByline("Dr", "Jane Doe", "Universiti Malaysia Sabah", false))
    @Test fun bylineWithoutTitle() = assertEquals("Jane Doe, Sabah Parks", expertByline(null, "Jane Doe", "Sabah Parks", false))
    @Test fun demoBylineNeverNamesAPerson() =
        assertEquals("Demo expert (placeholder account)", expertByline("Dr", "Jane Doe", "UMS", true))
}
