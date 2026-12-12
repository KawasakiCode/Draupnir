package app.draupnir.domain

/** How close spending is to a budget's limit; decides the colour of its bar. */
enum class BudgetLevel {
    FINE,
    /** At or past the warning percentage chosen in Settings. */
    NEAR,
    /** The whole limit is spent, or more. */
    FULL;

    companion object {
        const val DEFAULT_WARNING = 85

        /** 100 means no early warning: the bar goes straight to [FULL]. */
        val WARNING_RANGE = 1..100

        /** Compares whole minor units, so a budget spent to the cent counts as full. */
        fun of(spent: Long, limit: Long, warningPercent: Int): BudgetLevel = when {
            limit <= 0 -> FINE
            spent >= limit -> FULL
            spent * 100 >= limit * warningPercent -> NEAR
            else -> FINE
        }

        /** The typed percentage, or null when it is not one the setting accepts. */
        fun parseWarning(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in WARNING_RANGE }
    }
}
