package app.financetracker

import app.financetracker.domain.Period
import app.financetracker.domain.PeriodKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PeriodTest {

    @Test fun `month covers exactly that month`() {
        val r = Period(PeriodKind.MONTH, YearMonth.of(2024, 2)).range
        assertEquals(LocalDate.of(2024, 2, 1).toEpochDay(), r.from)
        assertEquals(LocalDate.of(2024, 2, 29).toEpochDay(), r.to)
    }

    @Test fun `year covers January to December`() {
        val r = Period(PeriodKind.YEAR, YearMonth.of(2025, 7)).range
        assertEquals(LocalDate.of(2025, 1, 1).toEpochDay(), r.from)
        assertEquals(LocalDate.of(2025, 12, 31).toEpochDay(), r.to)
    }

    @Test fun `all time covers any realistic date`() {
        val r = Period(PeriodKind.ALL).range
        assertTrue(r.from < LocalDate.of(1900, 1, 1).toEpochDay())
        assertTrue(r.to > LocalDate.of(2200, 1, 1).toEpochDay())
    }

    @Test fun `shifting moves by the period's own unit`() {
        val m = Period(PeriodKind.MONTH, YearMonth.of(2025, 1))
        assertEquals(YearMonth.of(2024, 12), m.previous().anchor)
        val y = Period(PeriodKind.YEAR, YearMonth.of(2025, 1))
        assertEquals(YearMonth.of(2024, 1), y.previous().anchor)
        val all = Period(PeriodKind.ALL)
        assertEquals(all, all.previous())
    }

    @Test fun `cannot move into the future`() {
        assertFalse(Period(PeriodKind.MONTH, YearMonth.now()).canGoForward)
        assertTrue(Period(PeriodKind.MONTH, YearMonth.now().minusMonths(1)).canGoForward)
        assertFalse(Period(PeriodKind.ALL).canGoBack)
    }

    @Test fun `rebuilds from navigation arguments`() {
        assertEquals(Period(PeriodKind.YEAR, YearMonth.of(2025, 3)), Period.of("YEAR", 2025, 3))
        assertEquals(PeriodKind.MONTH, Period.of("bogus", 2025, 3).kind)
    }
}
