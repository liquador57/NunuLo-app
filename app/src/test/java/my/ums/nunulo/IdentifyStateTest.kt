package my.ums.nunulo

import my.ums.nunulo.data.repository.Candidate
import my.ums.nunulo.data.repository.IdentifyKind
import my.ums.nunulo.data.repository.IdentifyOutcome
import my.ums.nunulo.ui.identify.IdentifyState
import my.ums.nunulo.ui.identify.resultState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Which screen state a finished identification leads to. */
class IdentifyStateTest {
    private val photo = File("x.jpg")
    private val candidates = listOf(Candidate("Melastoma malabathricum", 0.91), Candidate("Melastoma sanguineum", 0.05))

    private fun outcome(kind: IdentifyKind, list: List<Candidate> = emptyList()) =
        IdentifyOutcome(candidates = list, isPlantProbability = null, demo = false, remaining = 5, kind = kind)

    @Test fun notPlantGivesNotPlantState() =
        assertTrue(resultState(photo, null, outcome(IdentifyKind.NOT_PLANT), null) is IdentifyState.NotPlant)

    @Test fun unsureGivesUnsureState() =
        assertTrue(resultState(photo, null, outcome(IdentifyKind.UNSURE), null) is IdentifyState.Unsure)

    @Test fun identifiedGivesResultWithTopCandidate() {
        val state = resultState(photo, null, outcome(IdentifyKind.IDENTIFIED, candidates), null)
        assertEquals(candidates.first(), (state as IdentifyState.Result).ui.selected)
    }

    @Test fun unsureDraftHasNoAiSpecies() {
        val draft = IdentifyState.Unsure(photo, null).toDraft()
        assertNull(draft.plant)
        assertNull(draft.apiSpecies)
        assertNull(draft.apiConfidence)
    }
}
