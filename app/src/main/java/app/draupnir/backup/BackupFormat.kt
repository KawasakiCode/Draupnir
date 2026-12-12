package app.draupnir.backup

import app.draupnir.data.DefaultData
import app.draupnir.data.LedgerSnapshot
import app.draupnir.data.db.AccountEntity
import app.draupnir.data.db.BudgetEntity
import app.draupnir.data.db.CategoryEntity
import app.draupnir.data.db.SubscriptionEntity
import app.draupnir.data.db.TransactionEntity
import app.draupnir.domain.AccountType
import app.draupnir.domain.BudgetLevel
import app.draupnir.domain.CategoryKind
import app.draupnir.domain.SubscriptionInterval
import app.draupnir.domain.TransactionType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * What a backup contains, before encryption. Kept separate from the Room entities so the file
 * format only changes on purpose: new fields must have defaults so older backups still load.
 */
@Serializable
data class BackupFile(
    /** Version of this JSON layout (not of the encryption envelope). */
    val contentVersion: Int = CONTENT_VERSION,
    val createdAt: Long,
    val appVersion: String,
    val settings: BackupSettings,
    val accounts: List<BackupAccount>,
    val categories: List<BackupCategory>,
    val transactions: List<BackupTransaction>,
    val budgets: List<BackupBudget>,
    val subscriptions: List<BackupSubscription> = emptyList(),
) {
    companion object {
        const val CONTENT_VERSION = 1
    }
}

@Serializable
data class BackupSettings(
    val currencyCode: String,
    val themeMode: String = "SYSTEM",
    val budgetWarning: Int = BudgetLevel.DEFAULT_WARNING,
)

@Serializable
data class BackupAccount(
    val id: Long,
    val name: String,
    val type: AccountType,
    val currencyCode: String,
    val openingBalance: Long,
    val includeInNetWorth: Boolean = true,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
)

@Serializable
data class BackupCategory(
    val id: Long,
    val parentId: Long? = null,
    val name: String,
    val kind: CategoryKind,
    val emoji: String,
    val color: Long,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    /** Null in backups made before subscriptions existed. */
    val subscription: Boolean? = null,
)

@Serializable
data class BackupTransaction(
    val id: Long,
    val type: TransactionType,
    val amount: Long,
    val epochDay: Long,
    val accountId: Long,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    val name: String = "",
    val note: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val subscriptionId: Long? = null,
)

@Serializable
data class BackupSubscription(
    val id: Long,
    val name: String,
    val amount: Long,
    val interval: SubscriptionInterval,
    val accountId: Long,
    val categoryId: Long? = null,
    val note: String = "",
    val anchorDay: Long,
    val nextDay: Long,
    val createdAt: Long = 0,
    val type: TransactionType = TransactionType.EXPENSE,
    val toAccountId: Long? = null,
)

@Serializable
data class BackupBudget(val id: Long, val categoryId: Long, val amount: Long)

/** Short description shown before an import replaces anything. */
data class BackupSummary(
    val createdAt: Long,
    val currencyCode: String,
    val accounts: Int,
    val categories: Int,
    val transactions: Int,
    val budgets: Int,
)

fun BackupFile.summary() = BackupSummary(
    createdAt = createdAt,
    currencyCode = settings.currencyCode,
    accounts = accounts.size,
    categories = categories.size,
    transactions = transactions.size,
    budgets = budgets.size,
)

object BackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true // a newer app may add fields; older apps skip them
        encodeDefaults = true
    }

    /** JSON, gzip-compressed: backups shrink to a fraction and compress before encrypting. */
    fun encode(file: BackupFile): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(json.encodeToString(BackupFile.serializer(), file).toByteArray()) }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): BackupFile {
        val text = try {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }.decodeToString()
        } catch (e: Exception) {
            throw NotABackupException()
        }
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            throw NotABackupException()
        }
        if (file.contentVersion > BackupFile.CONTENT_VERSION) throw UnsupportedBackupException()
        return file
    }
}

// ---- Mapping between database rows and backup records ----

fun LedgerSnapshot.toBackup(settings: BackupSettings, appVersion: String, now: Long) = BackupFile(
    createdAt = now,
    appVersion = appVersion,
    settings = settings,
    accounts = accounts.map {
        BackupAccount(it.id, it.name, it.type, it.currencyCode, it.openingBalance, it.includeInNetWorth, it.archived, it.sortOrder, it.createdAt)
    },
    categories = categories.map {
        BackupCategory(it.id, it.parentId, it.name, it.kind, it.emoji, it.color, it.archived, it.sortOrder, it.subscription)
    },
    transactions = transactions.map {
        BackupTransaction(
            it.id, it.type, it.amount, it.epochDay, it.accountId, it.toAccountId, it.categoryId,
            it.payee, it.note, it.createdAt, it.updatedAt, it.subscriptionId,
        )
    },
    budgets = budgets.map { BackupBudget(it.id, it.categoryId, it.amount) },
    subscriptions = subscriptions.map {
        BackupSubscription(
            it.id, it.payee, it.amount, it.interval, it.accountId, it.categoryId, it.note,
            it.anchorDay, it.nextDay, it.createdAt, it.type, it.toAccountId,
        )
    },
)

fun BackupFile.toSnapshot() = LedgerSnapshot(
    accounts = accounts.map {
        AccountEntity(it.id, it.name, it.type, it.currencyCode, it.openingBalance, it.includeInNetWorth, it.archived, it.sortOrder, it.createdAt)
    },
    categories = categories.map {
        // Older backups do not say which categories repeat: the built-in ones do, as in the
        // database upgrade.
        val repeats = it.subscription ?: DefaultData.repeatsByDefault(it.kind, it.name)
        CategoryEntity(it.id, it.parentId, it.name, it.kind, it.emoji, it.color, it.archived, it.sortOrder, repeats)
    },
    transactions = transactions.map {
        TransactionEntity(
            it.id, it.type, it.amount, it.epochDay, it.accountId, it.toAccountId, it.categoryId,
            it.name, it.note, it.createdAt, it.updatedAt, it.subscriptionId,
        )
    },
    budgets = budgets.map { BudgetEntity(it.id, it.categoryId, it.amount) },
    subscriptions = subscriptions.map {
        SubscriptionEntity(
            it.id, it.name, it.amount, it.interval, it.accountId, it.categoryId, it.note,
            it.anchorDay, it.nextDay, it.createdAt, it.type, it.toAccountId,
        )
    },
)
