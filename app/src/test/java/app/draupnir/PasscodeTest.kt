package app.draupnir

import app.draupnir.security.Lockout
import app.draupnir.security.PasscodeKind
import app.draupnir.security.Passcodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasscodeTest {
    // Fewer rounds than the app uses, to keep the tests quick; the code path is the same.
    private val rounds = 1_000

    @Test fun `only the right passcode matches`() {
        val pin = Passcodes.create(PasscodeKind.PIN, "2580", rounds)
        assertTrue(Passcodes.matches(pin, "2580"))
        assertFalse(Passcodes.matches(pin, "2581"))
        assertFalse(Passcodes.matches(pin, "25800"))
        assertEquals(4, pin.length)

        val password = Passcodes.create(PasscodeKind.PASSWORD, "Ring of Odin", rounds)
        assertTrue(Passcodes.matches(password, "Ring of Odin"))
        assertFalse(Passcodes.matches(password, "ring of odin"))
    }

    @Test fun `the passcode itself is not stored`() {
        val a = Passcodes.create(PasscodeKind.PIN, "1234", rounds)
        val b = Passcodes.create(PasscodeKind.PIN, "1234", rounds)
        // A fresh salt each time: the same PIN never gives the same stored value.
        assertFalse(a.hash.contentEquals(b.hash))
        assertFalse(a.hash.contentEquals("1234".toByteArray()))
    }

    @Test fun `PINs are 4 to 8 digits, passwords at least 4 characters`() {
        assertTrue(Passcodes.isValid(PasscodeKind.PIN, "0000"))
        assertTrue(Passcodes.isValid(PasscodeKind.PIN, "12345678"))
        listOf("", "123", "123456789", "12a4", "12 4").forEach { assertFalse(it, Passcodes.isValid(PasscodeKind.PIN, it)) }
        assertTrue(Passcodes.isValid(PasscodeKind.PASSWORD, "abcd"))
        assertTrue(Passcodes.isValid(PasscodeKind.PASSWORD, "1234"))
        listOf("", "abc", "    ").forEach { assertFalse(it, Passcodes.isValid(PasscodeKind.PASSWORD, it)) }
    }

    @Test fun `wrong guesses wait longer and longer`() {
        assertEquals(0, Lockout.delayMillis(4))
        assertEquals(60_000, Lockout.delayMillis(5))
        assertEquals(5 * 60_000, Lockout.delayMillis(6))
        assertEquals(15 * 60_000, Lockout.delayMillis(7))
        assertEquals(60 * 60_000, Lockout.delayMillis(8))
        assertEquals(60 * 60_000, Lockout.delayMillis(50))
    }

    @Test fun `the wait counts down and cannot be stretched by the clock`() {
        assertEquals(60_000, Lockout.waitMillis(5, lastFailureAt = 1_000_000, now = 1_000_000))
        assertEquals(20_000, Lockout.waitMillis(5, lastFailureAt = 1_000_000, now = 1_040_000))
        assertEquals(0, Lockout.waitMillis(5, lastFailureAt = 1_000_000, now = 2_000_000))
        // Clock set back a day: still at most the full minute, never a day.
        assertEquals(60_000, Lockout.waitMillis(5, lastFailureAt = 1_000_000_000, now = 1_000_000_000 - 86_400_000))
        assertEquals(0, Lockout.waitMillis(3, lastFailureAt = 1_000_000, now = 1_000_000))
    }
}
