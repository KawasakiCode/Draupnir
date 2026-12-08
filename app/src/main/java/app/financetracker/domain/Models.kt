package app.financetracker.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

enum class TransactionType { EXPENSE, INCOME, TRANSFER }

enum class CategoryKind { EXPENSE, INCOME }

enum class AccountType(val label: String, val emoji: String) {
    CASH("Cash", "💵"),
    CHECKING("Checking", "🏦"),
    SAVINGS("Savings", "🐷"),
    CREDIT_CARD("Credit card", "💳"),
    LOAN("Loan", "📄"),
    INVESTMENT("Investment", "📈"),
    OTHER("Other", "🗂️"),
}

/** Inclusive range of epoch days covering a month. */
data class DayRange(val from: Long, val to: Long)

fun YearMonth.dayRange(): DayRange = DayRange(atDay(1).toEpochDay(), atEndOfMonth().toEpochDay())

private val monthLabelFormatter = DateTimeFormatter.ofPattern("LLLL yyyy")
private val shortMonthFormatter = DateTimeFormatter.ofPattern("LLL")
private val dayHeaderFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM")
private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

fun YearMonth.label(): String = format(monthLabelFormatter).replaceFirstChar { it.uppercase() }
fun YearMonth.shortLabel(): String = format(shortMonthFormatter).replaceFirstChar { it.uppercase() }

fun LocalDate.dayHeader(today: LocalDate = LocalDate.now()): String = when (this) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> format(dayHeaderFormatter)
}

fun LocalDate.shortLabel(): String = format(shortDateFormatter)
