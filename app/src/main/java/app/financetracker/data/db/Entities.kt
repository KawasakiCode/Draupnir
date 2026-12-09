package app.financetracker.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.financetracker.domain.AccountType
import app.financetracker.domain.CategoryKind
import app.financetracker.domain.TransactionType

// All money amounts are Long minor units (cents). Dates are epoch days (LocalDate.toEpochDay()).

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    /** Stored per account so real multi-currency can be added later without a data migration. */
    val currencyCode: String,
    val openingBalance: Long = 0,
    val includeInNetWorth: Boolean = true,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("parentId")],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentId: Long? = null,
    val name: String,
    val kind: CategoryKind,
    val emoji: String,
    /** ARGB colour. */
    val color: Long,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["toAccountId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("accountId"), Index("toAccountId"), Index("categoryId"), Index("epochDay")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    /** Always positive; [type] decides the direction. */
    val amount: Long,
    val epochDay: Long,
    val accountId: Long,
    /** Destination account for transfers, null otherwise. */
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    val payee: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** A monthly spending limit for one expense category. */
@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["categoryId"], unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val amount: Long,
)

// ---- Query result types ----

data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    val balance: Long,
)

data class TransactionDetails(
    @Embedded val tx: TransactionEntity,
    val accountName: String,
    val toAccountName: String?,
    val categoryName: String?,
    val categoryEmoji: String?,
    val categoryColor: Long?,
)

data class TypeTotal(val type: TransactionType, val total: Long)

data class CategorySpend(
    val categoryId: Long?,
    val name: String?,
    val emoji: String?,
    val color: Long?,
    val total: Long,
)

/**
 * Spending grouped by transaction name (e.g. every "Monster") within one category.
 * Names match case-insensitively and ignore surrounding spaces.
 */
data class NameSpend(
    val name: String,
    val categoryId: Long?,
    val categoryName: String?,
    val emoji: String?,
    val color: Long?,
    val total: Long,
    val count: Int,
)

data class DailyTotal(val epochDay: Long, val type: TransactionType, val total: Long)

data class BudgetWithCategory(
    @Embedded val budget: BudgetEntity,
    val categoryName: String,
    val categoryEmoji: String,
    val categoryColor: Long,
)
