package my.ums.nunulo

import my.ums.nunulo.ui.me.initialsOf
import my.ums.nunulo.ui.me.validateDisplayName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileRulesTest {
    @Test fun blankNameIsRejected() = assertEquals("Enter your name.", validateDisplayName("  "))
    @Test fun nameOver40IsRejected() = assertEquals("Use 40 characters or fewer.", validateDisplayName("a".repeat(41)))
    @Test fun nameIsTrimmedBeforeChecking() = assertNull(validateDisplayName(" Ana "))
    @Test fun initialsOfTwoWords() = assertEquals("ED", initialsOf("Ervince David"))
    @Test fun initialsOfOneWord() = assertEquals("A", initialsOf("ana"))
    @Test fun initialsUseFirstAndLastWord() = assertEquals("AC", initialsOf("Ana Binti Chong"))
    @Test fun initialsOfBlankName() = assertEquals("?", initialsOf("  "))
    @Test fun exactly40IsAllowed() = assertNull(validateDisplayName("b".repeat(40)))
}
