package app.draupnir.data

import androidx.room.withTransaction
import app.draupnir.data.db.AccountEntity
import app.draupnir.data.db.AccountWithBalance
import app.draupnir.data.db.AppDatabase
import app.draupnir.data.db.BudgetEntity
import app.draupnir.data.db.CategoryEntity
import app.draupnir.data.db.CategorySpend
import app.draupnir.data.db.DailyTotal
import app.draupnir.data.db.NameSpend
import app.draupnir.data.db.SubscriptionDetails
import app.draupnir.data.db.SubscriptionEntity
import app.draupnir.data.db.TransactionDetails
import app.draupnir.data.db.TransactionEntity
import app.draupnir.domain.AccountType
import app.draupnir.domain.CategoryKind
import app.draupnir.domain.DayRange
import app.draupnir.domain.Money
import app.draupnir.domain.SubscriptionInterval
import app.draupnir.domain.TransactionType
import app.draupnir.domain.dayRange
import app.draupnir.domain.dueCharges
import app.draupnir.domain.firstAutomatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.pow

/** All stored data at one moment, used by backup and restore. */
data class LedgerSnapshot(
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
    val subscriptions: List<SubscriptionEntity> = emptyList(),
)

data class PeriodTotals(val income: Long = 0, val expense: Long = 0) {
    val net: Long get() = income - expense

    /** Share of income that was not spent. Never below 0: overspending is what [net] shows. */
    val savedPercent: Int get() = if (net > 0) (net * 100 / income).toInt() else 0
}

data class BudgetProgress(
    val budgetId: Long,
    val categoryId: Long,
    val name: String,
    val emoji: String,
    val color: Long,
    val limit: Long,
    val spent: Long,
) {
    val fraction: Float get() = if (limit <= 0) 0f else spent.toFloat() / limit
    val remaining: Long get() = limit - spent
}

/**
 * Single entry point to the local database for the prototype. Will be split into
 * per-area repositories (accounts, transactions, budgets) as the app grows.
 */
class LedgerRepository(private val db: AppDatabase) {
    private val accounts = db.accountDao()
    private val categories = db.categoryDao()
    private val transactions = db.transactionDao()
    private val budgets = db.budgetDao()
    private val subscriptions = db.subscriptionDao()

    // ---- Accounts ----
    fun accountsWithBalance(): Flow<List<AccountWithBalance>> = accounts.observeWithBalance()
    fun activeAccounts(): Flow<List<AccountEntity>> = accounts.observeActive()

    suspend fun saveAccount(account: AccountEntity): Long =
        if (account.id == 0L) accounts.insert(account) else account.id.also { accounts.update(account) }

    suspend fun deleteAccount(id: Long) = accounts.deleteById(id)

    // ---- Categories ----
    /** Visible categories, for pickers. */
    fun categories(kind: CategoryKind): Flow<List<CategoryEntity>> = categories.observeByKind(kind)

    /** All categories including hidden ones, for the management screen. */
    fun allCategories(kind: CategoryKind): Flow<List<CategoryEntity>> = categories.observeAllByKind(kind)

    fun category(id: Long): Flow<CategoryEntity?> = categories.observeById(id)

    /** Inserts (new categories go to the end of the list) or updates; returns the id. */
    suspend fun saveCategory(category: CategoryEntity): Long =
        if (category.id == 0L) {
            categories.insert(category.copy(sortOrder = categories.maxSortOrder(category.kind) + 1))
        } else {
            categories.update(category)
            category.id
        }

    /** Its transactions are kept but become uncategorised; its budget is removed. */
    suspend fun deleteCategory(id: Long) = categories.deleteById(id)

    suspend fun categoryUsage(id: Long): Int = categories.usageCount(id)

    // ---- Transactions ----
    fun transactions(range: DayRange, query: String = ""): Flow<List<TransactionDetails>> =
        transactions.observeInRange(range.from, range.to, query.trim())

    fun recentTransactions(limit: Int): Flow<List<TransactionDetails>> = transactions.observeRecent(limit)

    fun totals(range: DayRange): Flow<PeriodTotals> =
        transactions.observeTypeTotals(range.from, range.to).map { list ->
            PeriodTotals(
                income = list.firstOrNull { it.type == TransactionType.INCOME }?.total ?: 0,
                expense = list.firstOrNull { it.type == TransactionType.EXPENSE }?.total ?: 0,
            )
        }

    fun categorySpend(range: DayRange): Flow<List<CategorySpend>> =
        transactions.observeCategorySpend(range.from, range.to)

    fun nameSpend(range: DayRange): Flow<List<NameSpend>> =
        transactions.observeNameSpend(range.from, range.to)

    /** [categoryId] -1 means uncategorised expenses. */
    fun transactionsInCategory(categoryId: Long, range: DayRange): Flow<List<TransactionDetails>> =
        transactions.observeByCategory(categoryId, range.from, range.to)

    /** Expenses with [name] (case-insensitive) in [categoryId]; -1 means uncategorised. */
    fun transactionsWithName(name: String, categoryId: Long, range: DayRange): Flow<List<TransactionDetails>> =
        transactions.observeByName(name, categoryId, range.from, range.to)

    fun dailyTotals(range: DayRange): Flow<List<DailyTotal>> =
        transactions.observeDailyTotals(range.from, range.to)

    suspend fun getTransaction(id: Long): TransactionEntity? = transactions.getById(id)

    suspend fun saveTransaction(tx: TransactionEntity): Long =
        if (tx.id == 0L) {
            transactions.insert(tx)
        } else {
            transactions.update(tx.copy(updatedAt = System.currentTimeMillis()))
            tx.id
        }

    suspend fun deleteTransaction(id: Long) = transactions.deleteById(id)

    suspend fun recentPayees(): List<String> = transactions.recentPayees(100)

    suspend fun lastCategoryForPayee(payee: String): Long? = transactions.lastCategoryForPayee(payee)

    // ---- Repeating transactions: subscriptions, salaries, savings transfers ----
    fun subscriptions(): Flow<List<SubscriptionDetails>> = subscriptions.observeDetails()

    fun subscription(id: Long): Flow<SubscriptionEntity?> = subscriptions.observeById(id)

    /**
     * Makes [tx] the first of a repeating transaction. One dated in the future is not
     * recorded yet: it becomes the first automatic charge. Returns the next charge date.
     */
    suspend fun startSubscription(
        tx: TransactionEntity,
        interval: SubscriptionInterval,
        today: LocalDate = LocalDate.now(),
    ): LocalDate = db.withTransaction {
        val date = LocalDate.ofEpochDay(tx.epochDay)
        val paid = tx.id != 0L || !date.isAfter(today)
        val next = if (paid) interval.firstAutomatic(date, today) else date
        val id = subscriptions.insert(
            SubscriptionEntity(
                payee = tx.payee,
                amount = tx.amount,
                interval = interval,
                accountId = tx.accountId,
                categoryId = tx.categoryId,
                note = tx.note,
                anchorDay = tx.epochDay,
                nextDay = next.toEpochDay(),
                type = tx.type,
                toAccountId = tx.toAccountId,
            ),
        )
        if (paid) saveTransaction(tx.copy(subscriptionId = id))
        chargeDueSubscriptions(today)
        interval.firstAfter(date, maxOf(today, next.minusDays(1)))
    }

    /** Saves an edited charge and gives every future charge the same details. */
    suspend fun saveChargeAndSubscription(tx: TransactionEntity, subscription: SubscriptionEntity) = db.withTransaction {
        saveTransaction(tx)
        saveSubscription(subscription)
    }

    suspend fun saveSubscription(subscription: SubscriptionEntity) = db.withTransaction {
        subscriptions.update(subscription)
        chargeDueSubscriptions()
    }

    /** Stops future charges. Charges already made stay, as ordinary transactions. */
    suspend fun cancelSubscription(id: Long) = subscriptions.deleteById(id)

    /**
     * Adds a transaction for every subscription charge up to [today]. Runs whenever the app
     * opens: nothing can be seen while it is closed, so charges need no background work, and
     * any that were missed get their proper dates. Adding a charge and moving to the next date
     * are one database transaction, so no charge can be added twice.
     */
    suspend fun chargeDueSubscriptions(today: LocalDate = LocalDate.now()) = db.withTransaction {
        subscriptions.getDue(today.toEpochDay()).forEach { s ->
            val due = s.interval.dueCharges(LocalDate.ofEpochDay(s.anchorDay), LocalDate.ofEpochDay(s.nextDay), today)
            transactions.insertAll(
                due.dates.map { date ->
                    TransactionEntity(
                        type = s.type,
                        amount = s.amount,
                        epochDay = date.toEpochDay(),
                        accountId = s.accountId,
                        toAccountId = s.toAccountId,
                        categoryId = s.categoryId,
                        payee = s.payee,
                        note = s.note,
                        subscriptionId = s.id,
                    )
                },
            )
            subscriptions.setNextDay(s.id, due.next.toEpochDay())
        }
    }

    // ---- Budgets ----
    fun budgetProgress(month: YearMonth): Flow<List<BudgetProgress>> {
        val range = month.dayRange()
        return combine(budgets.observeWithCategory(), transactions.observeCategorySpend(range.from, range.to)) { list, spend ->
            val spentByCategory = spend.associate { it.categoryId to it.total }
            list.map {
                BudgetProgress(
                    budgetId = it.budget.id,
                    categoryId = it.budget.categoryId,
                    name = it.categoryName,
                    emoji = it.categoryEmoji,
                    color = it.categoryColor,
                    limit = it.budget.amount,
                    spent = spentByCategory[it.budget.categoryId] ?: 0,
                )
            }
        }
    }

    suspend fun saveBudget(categoryId: Long, amount: Long) {
        val existing = budgets.getByCategory(categoryId)
        budgets.upsert(BudgetEntity(id = existing?.id ?: 0, categoryId = categoryId, amount = amount))
    }

    suspend fun deleteBudget(id: Long) = budgets.deleteById(id)

    // ---- Setup & maintenance ----

    suspend fun setupInitialData(
        currencyCode: String,
        accountName: String,
        accountType: AccountType,
        openingBalance: Long,
        withSampleData: Boolean,
    ) = db.withTransaction {
        if (categories.count() == 0) categories.insertAll(DefaultData.categories())
        val mainId = accounts.insert(
            AccountEntity(name = accountName, type = accountType, currencyCode = currencyCode, openingBalance = openingBalance),
        )
        if (withSampleData) {
            val savingsId = accounts.insert(
                AccountEntity(name = "Savings", type = AccountType.SAVINGS, currencyCode = currencyCode, sortOrder = 1),
            )
            val ids = categories.getAll().associate { (it.kind to it.name) to it.id }
            val digits = Money.digits(currencyCode)
            transactions.insertAll(DefaultData.sampleTransactions(mainId, savingsId, ids, digits, sampleSubscriptions(mainId, savingsId, ids, digits)))
            DefaultData.sampleBudgets.forEach { (name, major) ->
                ids[CategoryKind.EXPENSE to name]?.let { catId ->
                    budgets.upsert(BudgetEntity(categoryId = catId, amount = (major * 10.0.pow(digits)).toLong()))
                }
            }
        }
    }

    /** Turns the repeating payments of the sample data into real subscriptions; returns their ids by name. */
    private suspend fun sampleSubscriptions(
        mainAccountId: Long,
        savingsAccountId: Long,
        categoryIds: Map<Pair<CategoryKind, String>, Long>,
        currencyDigits: Int,
    ): Map<String, Long> {
        val today = LocalDate.now()
        return DefaultData.sampleSubscriptions(currencyDigits, today).associate { s ->
            s.name to subscriptions.insert(
                SubscriptionEntity(
                    payee = s.name,
                    amount = s.amount,
                    interval = SubscriptionInterval.MONTHLY,
                    accountId = mainAccountId,
                    categoryId = when (s.type) {
                        TransactionType.EXPENSE -> categoryIds[CategoryKind.EXPENSE to DefaultData.SUBSCRIPTIONS]
                        TransactionType.INCOME -> categoryIds[CategoryKind.INCOME to DefaultData.SALARY]
                        TransactionType.TRANSFER -> null
                    },
                    anchorDay = s.first.toEpochDay(),
                    nextDay = SubscriptionInterval.MONTHLY.firstAfter(s.first, today).toEpochDay(),
                    type = s.type,
                    toAccountId = savingsAccountId.takeIf { s.type == TransactionType.TRANSFER },
                ),
            )
        }
    }

    /**
     * Changes the currency label only: no exchange-rate conversion. If the two currencies use a
     * different number of decimal places (EUR 2 vs JPY 0), stored minor units are rescaled so the
     * displayed numbers stay the same.
     */
    suspend fun relabelCurrency(oldCode: String, newCode: String) = db.withTransaction {
        val diff = Money.digits(newCode) - Money.digits(oldCode)
        if (diff != 0) {
            val factor = 10.0.pow(diff)
            transactions.scaleAmounts(factor)
            accounts.scaleOpeningBalances(factor)
            budgets.scaleAmounts(factor)
            subscriptions.scaleAmounts(factor)
        }
        accounts.setCurrencyForAll(newCode)
    }

    /** Every row of every table, archived ones included, read in one transaction for a backup. */
    suspend fun snapshot(): LedgerSnapshot = db.withTransaction {
        LedgerSnapshot(
            accounts = accounts.getAllIncludingArchived(),
            categories = categories.getAllIncludingArchived(),
            transactions = transactions.getAll(),
            budgets = budgets.getAll(),
            subscriptions = subscriptions.getAll(),
        )
    }

    /**
     * Replaces all data with [snapshot], keeping its ids so references between rows survive.
     * Runs in one transaction: if any row is rejected, nothing changes.
     */
    suspend fun replaceAll(snapshot: LedgerSnapshot) = db.withTransaction {
        transactions.deleteAll()
        budgets.deleteAll()
        subscriptions.deleteAll()
        categories.deleteAll()
        accounts.deleteAll()
        accounts.insertAll(snapshot.accounts)
        // Parents before children, for the category self-reference.
        categories.insertAll(snapshot.categories.sortedBy { it.parentId != null })
        subscriptions.insertAll(snapshot.subscriptions)
        transactions.insertAll(snapshot.transactions)
        budgets.insertAll(snapshot.budgets)
        // An older backup is behind: add what has been charged since it was made.
        chargeDueSubscriptions()
    }

    suspend fun wipeAll() = withContext(Dispatchers.IO) {
        db.clearAllTables()
    }
}
