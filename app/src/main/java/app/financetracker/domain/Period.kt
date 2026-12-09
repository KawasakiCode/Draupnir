package app.financetracker.domain

import java.time.LocalDate
import java.time.YearMonth

enum class PeriodKind(val label: String) { MONTH("Month"), YEAR("Year"), ALL("All time") }

/**
 * The time window a report covers. [anchor] is the month being shown; for [PeriodKind.YEAR]
 * only its year matters, and [PeriodKind.ALL] ignores it.
 */
data class Period(
    val kind: PeriodKind = PeriodKind.MONTH,
    val anchor: YearMonth = YearMonth.now(),
) {
    val range: DayRange
        get() = when (kind) {
            PeriodKind.MONTH -> anchor.dayRange()
            PeriodKind.YEAR -> DayRange(
                LocalDate.of(anchor.year, 1, 1).toEpochDay(),
                LocalDate.of(anchor.year, 12, 31).toEpochDay(),
            )
            PeriodKind.ALL -> DayRange(ALL_FROM, ALL_TO)
        }

    val label: String
        get() = when (kind) {
            PeriodKind.MONTH -> anchor.label()
            PeriodKind.YEAR -> anchor.year.toString()
            PeriodKind.ALL -> "All time"
        }

    val canGoBack: Boolean get() = kind != PeriodKind.ALL

    val canGoForward: Boolean
        get() = when (kind) {
            PeriodKind.MONTH -> anchor < YearMonth.now()
            PeriodKind.YEAR -> anchor.year < YearMonth.now().year
            PeriodKind.ALL -> false
        }

    fun previous(): Period = shift(-1)
    fun next(): Period = shift(1)

    private fun shift(by: Long): Period = when (kind) {
        PeriodKind.MONTH -> copy(anchor = anchor.plusMonths(by))
        PeriodKind.YEAR -> copy(anchor = anchor.plusYears(by))
        PeriodKind.ALL -> this
    }

    companion object {
        // Far enough apart to cover any real date (roughly years 1700 to 2300).
        private const val ALL_FROM = -100_000L
        private const val ALL_TO = 120_000L

        /** Rebuilds a period from navigation arguments. */
        fun of(kind: String, year: Int, month: Int): Period = Period(
            kind = runCatching { PeriodKind.valueOf(kind) }.getOrDefault(PeriodKind.MONTH),
            anchor = YearMonth.of(year, month),
        )
    }
}
