package app.draupnir

import app.draupnir.domain.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class MoneyTest {

    @Test fun `parses dot and comma decimals`() {
        assertEquals(1240L, Money.parse("12.40", "EUR"))
        assertEquals(1240L, Money.parse("12,40", "EUR"))
        assertEquals(1240L, Money.parse("12,4", "EUR"))
        assertEquals(1200L, Money.parse("12", "EUR"))
        assertEquals(1200L, Money.parse("12.", "EUR"))
    }

    @Test fun `parses grouping separators`() {
        assertEquals(123450L, Money.parse("1.234,50", "EUR"))
        assertEquals(123450L, Money.parse("1,234.50", "EUR"))
        assertEquals(123450L, Money.parse("1 234,50", "EUR"))
    }

    @Test fun `respects currency decimal places`() {
        assertEquals(500L, Money.parse("500", "JPY"))
        assertNull(Money.parse("5.5", "JPY"))
        assertEquals(1500L, Money.parse("1.5", "BHD"))
    }

    @Test fun `rejects invalid input`() {
        assertNull(Money.parse("", "EUR"))
        assertNull(Money.parse("abc", "EUR"))
        assertNull(Money.parse("-5", "EUR"))
        assertNull(Money.parse("1.234", "EUR"))
    }

    @Test fun `formats with currency`() {
        assertEquals("€12.40", Money.format(1240, "EUR", Locale.UK))
        assertEquals("+€5.00", Money.formatSigned(500, "EUR", Locale.UK))
        assertEquals("−€5.00", Money.formatSigned(-500, "EUR", Locale.UK))
        assertEquals("€0.00", Money.formatSigned(0, "EUR", Locale.UK))
    }

    @Test fun `round trips input text`() {
        assertEquals("12.40", Money.toInputText(1240, "EUR"))
        assertEquals("", Money.toInputText(0, "EUR"))
    }
}
