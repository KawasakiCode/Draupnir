package app.draupnir.backup

import app.draupnir.data.LedgerSnapshot
import app.draupnir.domain.Money
import app.draupnir.domain.TransactionType
import java.time.LocalDate

/**
 * Every transaction as a CSV file that spreadsheet apps open directly: one row each, oldest
 * first. Unlike a backup it is plain text, meant for reading and sums, and cannot be imported.
 *
 * - Dates are ISO (2026-12-14) and amounts use a dot with no thousands separator, so every
 *   spreadsheet reads them as dates and numbers whatever the phone's language.
 * - Spending is negative and income positive, so a column sum is the net. Transfers are
 *   positive and only move money between the two accounts named.
 * - The file starts with a byte order mark, without which Excel misreads accents and emoji.
 */
object CsvExport {
    val HEADER = listOf("Date", "Type", "Name", "Category", "Account", "To Account", "Amount", "Currency", "Note")

    fun fileName(date: LocalDate = LocalDate.now()) = "draupnir-transactions-$date.csv"

    fun transactions(snapshot: LedgerSnapshot, currencyCode: String): String {
        val accounts = snapshot.accounts.associate { it.id to it.name }
        val categories = snapshot.categories.associate { it.id to it.name }
        val rows = snapshot.transactions
            .sortedWith(compareBy({ it.epochDay }, { it.createdAt }, { it.id }))
            .map { t ->
                val signed = if (t.type == TransactionType.EXPENSE) -t.amount else t.amount
                listOf(
                    LocalDate.ofEpochDay(t.epochDay).toString(),
                    t.type.label,
                    t.payee,
                    t.categoryId?.let { categories[it] }.orEmpty(),
                    accounts[t.accountId].orEmpty(),
                    t.toAccountId?.let { accounts[it] }.orEmpty(),
                    Money.toDecimal(signed, currencyCode).toPlainString(),
                    currencyCode,
                    t.note,
                )
            }
        return BOM + (listOf(HEADER) + rows).joinToString("") { row -> row.joinToString(",") { escape(it) } + "\r\n" }
    }

    /** Quotes a field when it holds a comma, quote or line break, doubling any quotes (RFC 4180). */
    internal fun escape(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\"" else field

    private const val BOM = "﻿"

    private val TransactionType.label: String
        get() = when (this) {
            TransactionType.EXPENSE -> "Expense"
            TransactionType.INCOME -> "Income"
            TransactionType.TRANSFER -> "Transfer"
        }
}
