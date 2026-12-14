package app.draupnir

import app.draupnir.backup.CsvExport
import app.draupnir.data.LedgerSnapshot
import app.draupnir.data.db.AccountEntity
import app.draupnir.data.db.CategoryEntity
import app.draupnir.data.db.TransactionEntity
import app.draupnir.domain.AccountType
import app.draupnir.domain.CategoryKind
import app.draupnir.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvExportTest {
    private val day = LocalDate.of(2026, 12, 14).toEpochDay()
    private val snapshot = LedgerSnapshot(
        accounts = listOf(
            AccountEntity(id = 1, name = "Main", type = AccountType.CHECKING, currencyCode = "EUR"),
            AccountEntity(id = 2, name = "Savings", type = AccountType.SAVINGS, currencyCode = "EUR"),
        ),
        categories = listOf(
            CategoryEntity(id = 7, name = "Groceries", kind = CategoryKind.EXPENSE, emoji = "🍎", color = 0),
            CategoryEntity(id = 9, name = "Salary", kind = CategoryKind.INCOME, emoji = "💼", color = 0),
        ),
        transactions = listOf(
            TransactionEntity(id = 3, type = TransactionType.TRANSFER, amount = 300_00, epochDay = day, accountId = 1, toAccountId = 2, payee = "Monthly savings"),
            TransactionEntity(id = 2, type = TransactionType.EXPENSE, amount = 1_234_56, epochDay = day - 1, accountId = 1, categoryId = 7, payee = "Market, Hall", note = "Said \"hi\"\nto Anna"),
            TransactionEntity(id = 1, type = TransactionType.INCOME, amount = 2850_00, epochDay = day - 13, accountId = 1, categoryId = 9, payee = "Employer Ltd"),
        ),
        budgets = emptyList(),
    )

    private val csv = CsvExport.transactions(snapshot, "EUR")

    @Test fun `starts with a byte order mark and a header`() {
        assertTrue(csv.startsWith("﻿Date,Type,Name,Category,Account,To Account,Amount,Currency,Note\r\n"))
    }

    @Test fun `one row per transaction, oldest first, spending negative`() {
        val rows = csv.removePrefix("﻿").split("\r\n").drop(1).filter { it.isNotEmpty() }
        assertEquals("2026-12-01,Income,Employer Ltd,Salary,Main,,2850.00,EUR,", rows[0])
        assertEquals("2026-12-13,Expense,\"Market, Hall\",Groceries,Main,,-1234.56,EUR,\"Said \"\"hi\"\"\nto Anna\"", rows[1])
        assertEquals("2026-12-14,Transfer,Monthly savings,,Main,Savings,300.00,EUR,", rows[2])
        assertEquals(3, rows.size)
    }

    @Test fun `amounts follow the currency's decimal places`() {
        val yen = CsvExport.transactions(snapshot.copy(transactions = listOf(snapshot.transactions[2].copy(amount = 2850))), "JPY")
        assertTrue(yen.contains(",2850,JPY,"))
    }

    @Test fun `only fields that need it are quoted`() {
        assertEquals("plain", CsvExport.escape("plain"))
        assertEquals("\"a,b\"", CsvExport.escape("a,b"))
        assertEquals("\"say \"\"x\"\"\"", CsvExport.escape("say \"x\""))
    }
}
