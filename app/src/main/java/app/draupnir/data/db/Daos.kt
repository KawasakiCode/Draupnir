package app.draupnir.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import app.draupnir.domain.CategoryKind
import kotlinx.coroutines.flow.Flow

/** Shared SELECT for [TransactionDetails]: a transaction plus its account and category names. */
private const val TX_DETAILS = """
    SELECT t.*, a.name AS accountName, ta.name AS toAccountName,
           c.name AS categoryName, c.emoji AS categoryEmoji, c.color AS categoryColor
    FROM transactions t
    JOIN accounts a ON a.id = t.accountId
    LEFT JOIN accounts ta ON ta.id = t.toAccountId
    LEFT JOIN categories c ON c.id = t.categoryId
"""

@Dao
interface AccountDao {
    /** Balance = opening balance + income − expenses − transfers out + transfers in. */
    @Query(
        """
        SELECT a.*, a.openingBalance
            + COALESCE((SELECT SUM(CASE t.type WHEN 'INCOME' THEN t.amount ELSE -t.amount END)
                        FROM transactions t WHERE t.accountId = a.id), 0)
            + COALESCE((SELECT SUM(t.amount) FROM transactions t
                        WHERE t.type = 'TRANSFER' AND t.toAccountId = a.id), 0) AS balance
        FROM accounts a
        WHERE a.archived = 0
        ORDER BY a.sortOrder, a.name COLLATE NOCASE
        """,
    )
    fun observeWithBalance(): Flow<List<AccountWithBalance>>

    @Query("SELECT * FROM accounts WHERE archived = 0 ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeActive(): Flow<List<AccountEntity>>

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM accounts")
    suspend fun getAllIncludingArchived(): List<AccountEntity>

    @Insert
    suspend fun insertAll(accounts: List<AccountEntity>)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()

    @Query("UPDATE accounts SET currencyCode = :code")
    suspend fun setCurrencyForAll(code: String)

    @Query("UPDATE accounts SET openingBalance = CAST(ROUND(openingBalance * :factor) AS INTEGER)")
    suspend fun scaleOpeningBalances(factor: Double)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE kind = :kind AND archived = 0 ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeByKind(kind: CategoryKind): Flow<List<CategoryEntity>>

    /** Every category of a kind, hidden ones included, for the management screen. */
    @Query("SELECT * FROM categories WHERE kind = :kind ORDER BY archived, sortOrder, name COLLATE NOCASE")
    fun observeAllByKind(kind: CategoryKind): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    fun observeById(id: Long): Flow<CategoryEntity?>

    @Query("SELECT * FROM categories WHERE archived = 0 ORDER BY kind, sortOrder")
    suspend fun getAll(): List<CategoryEntity>

    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM categories WHERE kind = :kind")
    suspend fun maxSortOrder(kind: CategoryKind): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :id")
    suspend fun usageCount(id: Long): Int

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("SELECT * FROM categories")
    suspend fun getAllIncludingArchived(): List<CategoryEntity>

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT t.*, a.name AS accountName, ta.name AS toAccountName,
               c.name AS categoryName, c.emoji AS categoryEmoji, c.color AS categoryColor
        FROM transactions t
        JOIN accounts a ON a.id = t.accountId
        LEFT JOIN accounts ta ON ta.id = t.toAccountId
        LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.epochDay BETWEEN :from AND :to
          AND (:query = '' OR t.payee LIKE '%' || :query || '%'
               OR t.note LIKE '%' || :query || '%'
               OR c.name LIKE '%' || :query || '%')
        ORDER BY t.epochDay DESC, t.id DESC
        """,
    )
    fun observeInRange(from: Long, to: Long, query: String): Flow<List<TransactionDetails>>

    @Query(
        """
        SELECT t.*, a.name AS accountName, ta.name AS toAccountName,
               c.name AS categoryName, c.emoji AS categoryEmoji, c.color AS categoryColor
        FROM transactions t
        JOIN accounts a ON a.id = t.accountId
        LEFT JOIN accounts ta ON ta.id = t.toAccountId
        LEFT JOIN categories c ON c.id = t.categoryId
        ORDER BY t.epochDay DESC, t.id DESC
        LIMIT :limit
        """,
    )
    fun observeRecent(limit: Int): Flow<List<TransactionDetails>>

    @Query(
        """
        SELECT type, SUM(amount) AS total FROM transactions
        WHERE type != 'TRANSFER' AND epochDay BETWEEN :from AND :to
        GROUP BY type
        """,
    )
    fun observeTypeTotals(from: Long, to: Long): Flow<List<TypeTotal>>

    @Query(
        """
        SELECT t.categoryId AS categoryId, c.name AS name, c.emoji AS emoji, c.color AS color,
               SUM(t.amount) AS total
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.type = 'EXPENSE' AND t.epochDay BETWEEN :from AND :to
        GROUP BY t.categoryId
        ORDER BY total DESC
        """,
    )
    fun observeCategorySpend(from: Long, to: Long): Flow<List<CategorySpend>>

    @Query(
        """
        SELECT epochDay, type, SUM(amount) AS total FROM transactions
        WHERE type != 'TRANSFER' AND epochDay BETWEEN :from AND :to
        GROUP BY epochDay, type
        """,
    )
    fun observeDailyTotals(from: Long, to: Long): Flow<List<DailyTotal>>

    /** Expenses grouped by name and category, biggest first. */
    @Query(
        """
        SELECT TRIM(t.payee) AS name, t.categoryId AS categoryId, c.name AS categoryName,
               c.emoji AS emoji, c.color AS color, SUM(t.amount) AS total, COUNT(*) AS count
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.type = 'EXPENSE' AND t.epochDay BETWEEN :from AND :to
        GROUP BY LOWER(TRIM(t.payee)), t.categoryId
        ORDER BY total DESC
        """,
    )
    fun observeNameSpend(from: Long, to: Long): Flow<List<NameSpend>>

    /** Transactions in one category; [categoryId] -1 means uncategorised expenses. */
    @Query(
        TX_DETAILS + """
        WHERE t.epochDay BETWEEN :from AND :to
          AND ((:categoryId = -1 AND t.categoryId IS NULL AND t.type = 'EXPENSE') OR t.categoryId = :categoryId)
        ORDER BY t.epochDay DESC, t.id DESC
        """,
    )
    fun observeByCategory(categoryId: Long, from: Long, to: Long): Flow<List<TransactionDetails>>

    /** Expenses with one name (case-insensitive) in one category; -1 means uncategorised. */
    @Query(
        TX_DETAILS + """
        WHERE t.epochDay BETWEEN :from AND :to AND t.type = 'EXPENSE'
          AND LOWER(TRIM(t.payee)) = LOWER(TRIM(:name))
          AND ((:categoryId = -1 AND t.categoryId IS NULL) OR t.categoryId = :categoryId)
        ORDER BY t.epochDay DESC, t.id DESC
        """,
    )
    fun observeByName(name: String, categoryId: Long, from: Long, to: Long): Flow<List<TransactionDetails>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query(
        """
        SELECT payee FROM transactions WHERE payee != ''
        GROUP BY payee ORDER BY MAX(epochDay) DESC LIMIT :limit
        """,
    )
    suspend fun recentPayees(limit: Int): List<String>

    @Query(
        """
        SELECT categoryId FROM transactions
        WHERE payee = :payee COLLATE NOCASE AND categoryId IS NOT NULL
        ORDER BY epochDay DESC, id DESC LIMIT 1
        """,
    )
    suspend fun lastCategoryForPayee(payee: String): Long?

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Insert
    suspend fun insertAll(txs: List<TransactionEntity>)

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE transactions SET amount = CAST(ROUND(amount * :factor) AS INTEGER)")
    suspend fun scaleAmounts(factor: Double)

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<TransactionEntity>

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query(
        """
        SELECT b.*, c.name AS categoryName, c.emoji AS categoryEmoji, c.color AS categoryColor
        FROM budgets b JOIN categories c ON c.id = b.categoryId
        ORDER BY c.sortOrder, c.name COLLATE NOCASE
        """,
    )
    fun observeWithCategory(): Flow<List<BudgetWithCategory>>

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId")
    suspend fun getByCategory(categoryId: Long): BudgetEntity?

    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE budgets SET amount = CAST(ROUND(amount * :factor) AS INTEGER)")
    suspend fun scaleAmounts(factor: Double)

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<BudgetEntity>

    @Insert
    suspend fun insertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface SubscriptionDao {
    @Query(
        """
        SELECT s.*, a.name AS accountName, ta.name AS toAccountName,
               CASE WHEN a.archived THEN a.name WHEN ta.archived THEN ta.name END AS archivedAccountName,
               c.name AS categoryName, c.emoji AS categoryEmoji, c.color AS categoryColor
        FROM subscriptions s
        JOIN accounts a ON a.id = s.accountId
        LEFT JOIN accounts ta ON ta.id = s.toAccountId
        LEFT JOIN categories c ON c.id = s.categoryId
        ORDER BY s.nextDay, s.payee COLLATE NOCASE
        """,
    )
    fun observeDetails(): Flow<List<SubscriptionDetails>>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    fun observeById(id: Long): Flow<SubscriptionEntity?>

    /** Subscriptions with at least one charge to add; archived accounts are left alone. */
    @Query(
        """
        SELECT s.* FROM subscriptions s
        JOIN accounts a ON a.id = s.accountId
        LEFT JOIN accounts ta ON ta.id = s.toAccountId
        WHERE s.nextDay <= :today AND a.archived = 0 AND COALESCE(ta.archived, 0) = 0
        """,
    )
    suspend fun getDue(today: Long): List<SubscriptionEntity>

    @Insert
    suspend fun insert(subscription: SubscriptionEntity): Long

    @Update
    suspend fun update(subscription: SubscriptionEntity)

    @Query("UPDATE subscriptions SET nextDay = :nextDay WHERE id = :id")
    suspend fun setNextDay(id: Long, nextDay: Long)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE subscriptions SET amount = CAST(ROUND(amount * :factor) AS INTEGER)")
    suspend fun scaleAmounts(factor: Double)

    @Query("SELECT * FROM subscriptions")
    suspend fun getAll(): List<SubscriptionEntity>

    @Insert
    suspend fun insertAll(subscriptions: List<SubscriptionEntity>)

    @Query("DELETE FROM subscriptions")
    suspend fun deleteAll()
}
