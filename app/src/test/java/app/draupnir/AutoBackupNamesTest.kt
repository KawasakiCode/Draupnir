package app.draupnir

import app.draupnir.backup.AutoBackupRunner
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoBackupNamesTest {
    @Test fun `keeps the newest five automatic backups, old names and endings included`() {
        val names = listOf(
            "finance-autobackup-2026-11-01-090000.ftbackup",
            "finance-autobackup-2026-11-08-090000.ftbackup",
            "finance-autobackup-2026-11-15-090000.ftbackup",
            "draupnir-autobackup-2026-11-22-090000.draupnir",
            "draupnir-autobackup-2026-11-29-090000.draupnir",
            "draupnir-autobackup-2026-12-06-090000.draupnir",
            "draupnir-autobackup-2026-12-13-090000.draupnir",
            // Never touched: manual backups, CSV files and anything else in the folder.
            "draupnir-backup-2026-10-01.draupnir",
            "finance-backup-2026-09-01.ftbackup",
            "draupnir-transactions-2026-12-14.csv",
            "draupnir-autobackup-notes.txt",
        )
        assertEquals(
            listOf("finance-autobackup-2026-11-08-090000.ftbackup", "finance-autobackup-2026-11-01-090000.ftbackup"),
            AutoBackupRunner.toDelete(names),
        )
    }

    @Test fun `nothing is deleted while there are five or fewer`() {
        val names = (1..5).map { "draupnir-autobackup-2026-12-0$it-090000.draupnir" }
        assertEquals(emptyList<String>(), AutoBackupRunner.toDelete(names))
    }
}
