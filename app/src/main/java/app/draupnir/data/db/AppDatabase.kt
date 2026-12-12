package app.draupnir.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class, CategoryEntity::class, SubscriptionEntity::class, TransactionEntity::class, BudgetEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = AppDatabase.AddSubscriptions::class),
        AutoMigration(from = 2, to = 3, spec = AppDatabase.AddRepeatingIncomeAndTransfers::class),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun subscriptionDao(): SubscriptionDao

    /** Marks the built-in category, unless it was renamed; any category can be marked by hand. */
    class AddSubscriptions : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE categories SET subscription = 1 WHERE kind = 'EXPENSE' AND name = 'Subscriptions'")
        }
    }

    class AddRepeatingIncomeAndTransfers : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE categories SET subscription = 1 WHERE kind = 'INCOME' AND name = 'Salary'")
        }
    }

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "finance.db").build()
    }
}
