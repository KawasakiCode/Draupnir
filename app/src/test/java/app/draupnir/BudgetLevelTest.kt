package app.draupnir

import app.draupnir.domain.BudgetLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BudgetLevelTest {

    @Test fun `warns from the chosen percentage and is full at the limit`() {
        assertEquals(BudgetLevel.FINE, BudgetLevel.of(0, 400_00, 85))
        assertEquals(BudgetLevel.FINE, BudgetLevel.of(339_99, 400_00, 85))
        assertEquals(BudgetLevel.NEAR, BudgetLevel.of(340_00, 400_00, 85))
        assertEquals(BudgetLevel.NEAR, BudgetLevel.of(399_99, 400_00, 85))
        assertEquals(BudgetLevel.FULL, BudgetLevel.of(400_00, 400_00, 85))
        assertEquals(BudgetLevel.FULL, BudgetLevel.of(500_00, 400_00, 85))
    }

    @Test fun `the percentage moves the warning`() {
        assertEquals(BudgetLevel.NEAR, BudgetLevel.of(200_00, 400_00, 50))
        assertEquals(BudgetLevel.FINE, BudgetLevel.of(399_99, 400_00, 100))
        assertEquals(BudgetLevel.FULL, BudgetLevel.of(400_00, 400_00, 100))
    }

    @Test fun `no limit never warns`() {
        assertEquals(BudgetLevel.FINE, BudgetLevel.of(10_00, 0, 85))
    }

    @Test fun `only whole percentages from 1 to 100 are accepted`() {
        assertEquals(1, BudgetLevel.parseWarning("1"))
        assertEquals(85, BudgetLevel.parseWarning(" 85 "))
        assertEquals(100, BudgetLevel.parseWarning("100"))
        listOf("", "0", "101", "-5", "8.5", "abc").forEach { assertNull(it, BudgetLevel.parseWarning(it)) }
    }
}
