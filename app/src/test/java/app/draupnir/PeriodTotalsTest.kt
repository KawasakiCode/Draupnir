package app.draupnir

import app.draupnir.data.PeriodTotals
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodTotalsTest {

    @Test fun `saved is the unspent share of income`() {
        assertEquals(43, PeriodTotals(income = 2850_00, expense = 1609_90).savedPercent)
        assertEquals(100, PeriodTotals(income = 2850_00, expense = 0).savedPercent)
    }

    @Test fun `saved is zero when nothing is left`() {
        assertEquals(0, PeriodTotals(income = 2850_00, expense = 2850_00).savedPercent)
        assertEquals(0, PeriodTotals(income = 2850_00, expense = 3609_90).savedPercent)
        assertEquals(0, PeriodTotals(income = 0, expense = 50_00).savedPercent)
        assertEquals(0, PeriodTotals().savedPercent)
    }
}
