package my.ums.nunulo

import my.ums.nunulo.data.repository.QuotaException
import my.ums.nunulo.data.repository.SessionExpiredException
import my.ums.nunulo.ui.identify.identifyFailureMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which message a failed identification shows. */
class IdentifyFailureMessageTest {
    @Test
    fun quotaShowsTheServersMessage() {
        assertEquals("Used up", identifyFailureMessage(QuotaException("Used up")))
    }

    @Test
    fun expiredSessionAsksToSignInAgain() {
        assertTrue(identifyFailureMessage(SessionExpiredException()).contains("sign in again"))
    }

    @Test
    fun anyOtherErrorBlamesTheConnection() {
        assertTrue(identifyFailureMessage(RuntimeException("boom")).contains("could not be reached"))
    }
}
