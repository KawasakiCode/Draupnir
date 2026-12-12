package app.draupnir.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How often a subscription is charged. */
enum class SubscriptionInterval(val label: String, private val unit: ChronoUnit, private val step: Long, private val perYear: Int) {
    WEEKLY("Weekly", ChronoUnit.WEEKS, 1, 52),
    MONTHLY("Monthly", ChronoUnit.MONTHS, 1, 12),
    QUARTERLY("Quarterly", ChronoUnit.MONTHS, 3, 4),
    YEARLY("Yearly", ChronoUnit.YEARS, 1, 1);

    /**
     * The charge number [n] of a subscription first charged on [anchor]. Always counted from the
     * anchor, never from the previous charge: 31 Jan, 28 Feb, 31 Mar, not 31 Jan, 28 Feb, 28 Mar.
     */
    private fun occurrence(anchor: LocalDate, n: Long): LocalDate = anchor.plus(n * step, unit)

    /** The first charge date later than [after]; [anchor] itself when that is still to come. */
    fun firstAfter(anchor: LocalDate, after: LocalDate): LocalDate {
        var n = (unit.between(anchor, after) / step).coerceAtLeast(0)
        while (!occurrence(anchor, n).isAfter(after)) n++
        return occurrence(anchor, n)
    }

    /** What [amount] per interval comes to in an average month. */
    fun perMonth(amount: Long): Long = amount * perYear / 12
}

/** Charges that have come due, and when the one after them is. */
data class DueCharges(val dates: List<LocalDate>, val next: LocalDate)

/**
 * Every charge from [next] up to and including [today]. More than one when the app has not been
 * opened for a while: each is dated to its own day, so reports stay right.
 */
fun SubscriptionInterval.dueCharges(anchor: LocalDate, next: LocalDate, today: LocalDate): DueCharges {
    val dates = mutableListOf<LocalDate>()
    var date = next
    while (!date.isAfter(today)) {
        dates += date
        date = firstAfter(anchor, date)
    }
    return DueCharges(dates, date)
}

/**
 * The first automatic charge for a subscription whose first payment, on [paid], is already in
 * the books. Earlier dates are not filled in: those payments may have been entered by hand.
 */
fun SubscriptionInterval.firstAutomatic(paid: LocalDate, today: LocalDate): LocalDate =
    firstAfter(paid, maxOf(paid, today.minusDays(1)))
