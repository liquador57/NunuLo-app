package my.ums.nunulo

import my.ums.nunulo.ui.me.validateDisplayName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileRulesTest {
    @Test fun blankNameIsRejected() = assertEquals("Enter your name.", validateDisplayName("  "))
    @Test fun nameOver40IsRejected() = assertEquals("Use 40 characters or fewer.", validateDisplayName("a".repeat(41)))
    @Test fun nameIsTrimmedBeforeChecking() = assertNull(validateDisplayName(" Ana "))
    @Test fun exactly40IsAllowed() = assertNull(validateDisplayName("b".repeat(40)))
}
