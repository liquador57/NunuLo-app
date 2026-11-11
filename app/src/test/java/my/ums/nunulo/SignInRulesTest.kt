package my.ums.nunulo

import my.ums.nunulo.ui.auth.SignInErrors
import my.ums.nunulo.ui.auth.signInErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which sign-in fields are wrong, so each message can be shown beside its own field. */
class SignInRulesTest {
    @Test fun goodSignInHasNoErrors() =
        assertEquals(SignInErrors(), signInErrors(isRegister = false, name = "", email = "a@b.my", password = "12345678"))

    @Test fun signInDoesNotNeedAName() =
        assertNull(signInErrors(isRegister = false, name = "", email = "a@b.my", password = "12345678").name)

    @Test fun registerNeedsAName() =
        assertNotNull(signInErrors(isRegister = true, name = "  ", email = "a@b.my", password = "12345678").name)

    @Test fun emailWithoutAtIsWrong() =
        assertNotNull(signInErrors(isRegister = false, name = "", email = "ab.my", password = "12345678").email)

    @Test fun sevenCharacterPasswordIsTooShort() =
        assertNotNull(signInErrors(isRegister = false, name = "", email = "a@b.my", password = "1234567").password)

    @Test fun everyWrongFieldIsReportedAtOnce() {
        val errors = signInErrors(isRegister = true, name = "", email = "", password = "")
        assertTrue(errors.name != null && errors.email != null && errors.password != null)
        assertFalse(errors.none)
    }
}
