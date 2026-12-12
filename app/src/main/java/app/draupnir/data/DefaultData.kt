package app.draupnir.data

import app.draupnir.data.db.CategoryEntity
import app.draupnir.data.db.TransactionEntity
import app.draupnir.domain.CategoryKind
import app.draupnir.domain.TransactionType
import java.time.LocalDate
import kotlin.math.pow
import kotlin.random.Random

object DefaultData {

    /** The built-in categories whose transactions repeat. */
    const val SUBSCRIPTIONS = "Subscriptions"
    const val SALARY = "Salary"

    /** Whether a category of this name repeats unless the user decides otherwise. */
    fun repeatsByDefault(kind: CategoryKind, name: String): Boolean =
        name == if (kind == CategoryKind.EXPENSE) SUBSCRIPTIONS else SALARY

    /** Category colours, also offered in the category editor. */
    val palette = listOf(
        0xFF4CAF50, 0xFFFF7043, 0xFF42A5F5, 0xFF8D6E63, 0xFFFFCA28, 0xFFEF5350, 0xFFAB47BC,
        0xFF26C6DA, 0xFF5C6BC0, 0xFF29B6F6, 0xFF9CCC65, 0xFFEC407A, 0xFF78909C,
    )

    /** Quick picks in the category editor; any emoji can also be typed. */
    val suggestedEmojis = listOf(
        // Solid, colourful emoji first: thin line drawings such as 🛒 almost vanish on a
        // coloured badge, so they are offered but never picked by default.
        "🍎", "🍽️", "☕", "🥤", "🍺", "🍔", "🍕", "🛒",
        "🚌", "🚗", "⛽", "🏠", "💡", "📱", "💻",
        "💊", "🏋️", "🛍️", "👕", "🎬", "🎮",
        "🎵", "📚", "✈️", "🎁", "🐶", "👶", "🚬",
        "💼", "💰", "🏦", "🔁", "📦",
    )

    private val expense = listOf(
        "Groceries" to "🍎",
        "Restaurants" to "🍽️",
        "Transport" to "🚌",
        "Housing" to "🏠",
        "Utilities" to "💡",
        "Health" to "💊",
        "Shopping" to "🛍️",
        "Entertainment" to "🎬",
        SUBSCRIPTIONS to "🔁",
        "Travel" to "✈️",
        "Education" to "📚",
        "Gifts" to "🎁",
        "Other" to "📦",
    )

    private val income = listOf(
        SALARY to "💼",
        "Freelance" to "🧾",
        "Gifts" to "🎁",
        "Interest" to "🏦",
        "Other" to "💰",
    )

    fun categories(): List<CategoryEntity> =
        expense.mapIndexed { i, (name, emoji) ->
            CategoryEntity(
                name = name,
                kind = CategoryKind.EXPENSE,
                emoji = emoji,
                color = palette[i % palette.size],
                sortOrder = i,
                subscription = repeatsByDefault(CategoryKind.EXPENSE, name),
            )
        } + income.mapIndexed { i, (name, emoji) ->
            CategoryEntity(
                name = name,
                kind = CategoryKind.INCOME,
                emoji = emoji,
                color = palette[(i + 3) % palette.size],
                sortOrder = i,
                subscription = repeatsByDefault(CategoryKind.INCOME, name),
            )
        }

    data class SampleSubscription(val type: TransactionType, val name: String, val amount: Long, val first: LocalDate)

    /** Monthly repeating transactions whose past ones are part of [sampleTransactions]. */
    fun sampleSubscriptions(currencyDigits: Int, today: LocalDate = LocalDate.now()): List<SampleSubscription> {
        val start = today.withDayOfMonth(1).minusMonths(2)
        val unit = 10.0.pow(currencyDigits)
        return listOf(
            SampleSubscription(TransactionType.INCOME, "Employer Ltd", (2850.0 * unit).toLong(), start),
            SampleSubscription(TransactionType.TRANSFER, "Monthly savings", (300.0 * unit).toLong(), start.withDayOfMonth(2)),
            SampleSubscription(TransactionType.EXPENSE, "StreamFlix", (12.99 * unit).toLong(), start.withDayOfMonth(15)),
            SampleSubscription(TransactionType.EXPENSE, "Music+", (9.99 * unit).toLong(), start.withDayOfMonth(18)),
        )
    }

    /**
     * Realistic-looking demo data for the last two months plus the current month, so the
     * prototype can be explored without typing everything in. Deterministic (fixed seed).
     */
    fun sampleTransactions(
        mainAccountId: Long,
        savingsAccountId: Long,
        categoryIds: Map<Pair<CategoryKind, String>, Long>,
        currencyDigits: Int,
        /** Subscription ids by name, to link each charge to its subscription. */
        subscriptionIds: Map<String, Long> = emptyMap(),
        today: LocalDate = LocalDate.now(),
    ): List<TransactionEntity> {
        val rnd = Random(42)
        val unit = 10.0.pow(currencyDigits)
        fun money(major: Double): Long = (major * unit).toLong()
        fun exp(name: String) = categoryIds[CategoryKind.EXPENSE to name]
        fun inc(name: String) = categoryIds[CategoryKind.INCOME to name]

        val out = mutableListOf<TransactionEntity>()
        fun add(type: TransactionType, amount: Long, day: LocalDate, cat: Long?, payee: String, to: Long? = null, from: Long = mainAccountId) {
            if (day.isAfter(today)) return
            out += TransactionEntity(type = type, amount = amount, epochDay = day.toEpochDay(), accountId = from, toAccountId = to, categoryId = cat, payee = payee, subscriptionId = subscriptionIds[payee])
        }

        val start = today.withDayOfMonth(1).minusMonths(2)
        var month = start
        while (!month.isAfter(today)) {
            sampleSubscriptions(currencyDigits, today).forEach {
                val day = month.withDayOfMonth(it.first.dayOfMonth)
                when (it.type) {
                    TransactionType.INCOME -> add(it.type, it.amount, day, inc(SALARY), it.name)
                    TransactionType.EXPENSE -> add(it.type, it.amount, day, exp(SUBSCRIPTIONS), it.name)
                    TransactionType.TRANSFER -> add(it.type, it.amount, day, null, it.name, to = savingsAccountId)
                }
            }
            add(TransactionType.EXPENSE, money(950.0), month.withDayOfMonth(3), exp("Housing"), "Rent")
            add(TransactionType.EXPENSE, money(62.0 + rnd.nextInt(30)), month.withDayOfMonth(8), exp("Utilities"), "Power & Water")
            add(TransactionType.EXPENSE, money(39.0), month.withDayOfMonth(2), exp("Transport"), "Monthly transit pass")
            if (rnd.nextBoolean()) add(TransactionType.INCOME, money(180.0 + rnd.nextInt(250)), month.withDayOfMonth(20), inc("Freelance"), "Side project")

            var d = month
            val end = month.plusMonths(1)
            while (d.isBefore(end)) {
                if (rnd.nextInt(3) == 0) add(TransactionType.EXPENSE, money(15.0 + rnd.nextInt(70) + rnd.nextInt(100) / 100.0), d, exp("Groceries"), listOf("FreshMart", "Corner Shop", "Market Hall").random(rnd))
                if (rnd.nextInt(6) == 0) add(TransactionType.EXPENSE, money(11.0 + rnd.nextInt(35) + 0.5), d, exp("Restaurants"), listOf("Pizza Place", "Cafe Aroma", "Noodle Bar").random(rnd))
                if (rnd.nextInt(12) == 0) add(TransactionType.EXPENSE, money(20.0 + rnd.nextInt(90)), d, exp("Shopping"), listOf("Bookstore", "Clothing Co", "Home Goods").random(rnd))
                if (rnd.nextInt(14) == 0) add(TransactionType.EXPENSE, money(8.0 + rnd.nextInt(25)), d, exp("Entertainment"), listOf("Cinema", "Concert Hall").random(rnd))
                if (rnd.nextInt(20) == 0) add(TransactionType.EXPENSE, money(6.0 + rnd.nextInt(40)), d, exp("Health"), "Pharmacy")
                if (rnd.nextInt(10) == 0) add(TransactionType.EXPENSE, money(3.2), d, exp("Restaurants"), "Coffee")
                d = d.plusDays(1)
            }
            month = month.plusMonths(1)
        }
        return out
    }

    /** Default monthly budgets used with the sample data, in major units. */
    val sampleBudgets = mapOf(
        "Groceries" to 400.0,
        "Restaurants" to 150.0,
        "Shopping" to 120.0,
        "Entertainment" to 60.0,
        SUBSCRIPTIONS to 25.0,
    )
}
