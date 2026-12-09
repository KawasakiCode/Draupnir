package app.financetracker

import app.financetracker.backup.AutoBackupFrequency
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AutoBackupFrequencyTest {
    private val jan31 = LocalDate.of(2026, 1, 31)

    @Test fun `off is never due`() {
        assertFalse(AutoBackupFrequency.OFF.isDue(null, jan31))
    }

    @Test fun `first backup is due straight away`() {
        AutoBackupFrequency.entries.filter { it != AutoBackupFrequency.OFF }.forEach {
            assertTrue(it.name, it.isDue(null, jan31))
        }
    }

    @Test fun `weekly waits seven days`() {
        val f = AutoBackupFrequency.WEEKLY
        assertFalse(f.isDue(jan31, jan31.plusDays(6)))
        assertTrue(f.isDue(jan31, jan31.plusDays(7)))
        assertTrue(f.isDue(jan31, jan31.plusDays(30))) // a missed run catches up
    }

    @Test fun `monthly follows calendar months, clamping short months`() {
        val f = AutoBackupFrequency.MONTHLY
        assertFalse(f.isDue(jan31, LocalDate.of(2026, 2, 27)))
        assertTrue(f.isDue(jan31, LocalDate.of(2026, 2, 28)))
    }

    @Test fun `quarterly and yearly`() {
        assertFalse(AutoBackupFrequency.QUARTERLY.isDue(jan31, LocalDate.of(2026, 4, 29)))
        assertTrue(AutoBackupFrequency.QUARTERLY.isDue(jan31, LocalDate.of(2026, 4, 30)))
        assertFalse(AutoBackupFrequency.YEARLY.isDue(jan31, LocalDate.of(2027, 1, 30)))
        assertTrue(AutoBackupFrequency.YEARLY.isDue(jan31, LocalDate.of(2027, 1, 31)))
    }
}
