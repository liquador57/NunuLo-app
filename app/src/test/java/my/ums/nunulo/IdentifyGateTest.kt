package my.ums.nunulo

import my.ums.nunulo.data.repository.IdentifyKind
import my.ums.nunulo.data.repository.identifyKindOf
import org.junit.Assert.assertEquals
import org.junit.Test

/** How the app reads the server's identify outcome. Anything it does not recognise must fail closed. */
class IdentifyGateTest {
    @Test fun notPlantIsRead() = assertEquals(IdentifyKind.NOT_PLANT, identifyKindOf("not_plant", 0))
    @Test fun unsureIsRead() = assertEquals(IdentifyKind.UNSURE, identifyKindOf("unsure", 0))
    @Test fun identifiedIsRead() = assertEquals(IdentifyKind.IDENTIFIED, identifyKindOf("identified", 3))
    @Test fun identifiedWithNoCandidatesIsUnsure() = assertEquals(IdentifyKind.UNSURE, identifyKindOf("identified", 0))
    @Test fun missingOutcomeWithCandidatesIsIdentified() = assertEquals(IdentifyKind.IDENTIFIED, identifyKindOf(null, 2))
    @Test fun missingOutcomeWithoutCandidatesIsUnsure() = assertEquals(IdentifyKind.UNSURE, identifyKindOf(null, 0))
    @Test fun unknownOutcomeFailsClosed() = assertEquals(IdentifyKind.UNSURE, identifyKindOf("maybe", 3))
}
