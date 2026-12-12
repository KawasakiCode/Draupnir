package app.draupnir

import app.draupnir.domain.SubscriptionInterval.MONTHLY
import app.draupnir.domain.SubscriptionInterval.QUARTERLY
import app.draupnir.domain.SubscriptionInterval.WEEKLY
import app.draupnir.domain.SubscriptionInterval.YEARLY
import app.draupnir.domain.dueCharges
import app.draupnir.domain.firstAutomatic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SubscriptionTest {
    private fun day(text: String) = LocalDate.parse(text)

    @Test fun `each interval steps by its own length`() {
        val d = day("2026-01-15")
        assertEquals(day("2026-01-22"), WEEKLY.firstAfter(d, d))
        assertEquals(day("2026-02-15"), MONTHLY.firstAfter(d, d))
        assertEquals(day("2026-04-15"), QUARTERLY.firstAfter(d, d))
        assertEquals(day("2027-01-15"), YEARLY.firstAfter(d, d))
    }

    @Test fun `a charge on the 31st does not drift after a short month`() {
        val due = MONTHLY.dueCharges(day("2026-01-31"), day("2026-02-28"), day("2026-05-31"))
        assertEquals(listOf("2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31").map(::day), due.dates)
        assertEquals(day("2026-06-30"), due.next)
    }

    @Test fun `a yearly charge on 29 February returns to it in leap years`() {
        val anchor = day("2024-02-29")
        assertEquals(day("2025-02-28"), YEARLY.firstAfter(anchor, anchor))
        assertEquals(day("2028-02-29"), YEARLY.firstAfter(anchor, day("2027-02-28")))
    }

    @Test fun `missed charges are all made, each on its own day`() {
        val due = MONTHLY.dueCharges(day("2026-09-12"), day("2026-10-12"), day("2026-12-12"))
        assertEquals(listOf("2026-10-12", "2026-11-12", "2026-12-12").map(::day), due.dates)
        assertEquals(day("2027-01-12"), due.next)
    }

    @Test fun `checking again on the same day charges nothing`() {
        val today = day("2026-12-12")
        val first = WEEKLY.dueCharges(day("2026-12-05"), today, today)
        assertEquals(listOf(today), first.dates)
        assertTrue(WEEKLY.dueCharges(day("2026-12-05"), first.next, today).dates.isEmpty())
    }

    @Test fun `a first charge still to come is the anchor itself`() {
        assertEquals(day("2027-01-03"), MONTHLY.firstAfter(day("2027-01-03"), day("2026-12-12")))
    }

    @Test fun `starting from an old payment does not fill in the months between`() {
        val today = day("2026-12-12")
        assertEquals(day("2027-01-12"), MONTHLY.firstAutomatic(today, today))
        assertEquals(day("2026-12-20"), MONTHLY.firstAutomatic(day("2026-09-20"), today))
        // A charge that falls on today is still to be made.
        assertEquals(today, MONTHLY.firstAutomatic(day("2026-11-12"), today))
    }

    @Test fun `monthly cost averages over the year`() {
        assertEquals(1_000L, YEARLY.perMonth(12_000))
        assertEquals(1_000L, QUARTERLY.perMonth(3_000))
        assertEquals(1_299L, MONTHLY.perMonth(1_299))
        assertEquals(4_333L, WEEKLY.perMonth(1_000))
    }
}
