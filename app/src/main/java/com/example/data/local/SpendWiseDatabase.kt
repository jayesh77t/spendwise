package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        RecurringEntity::class,
        SavingsGoalEntity::class,
        DebtEntity::class,
        NotificationEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class SpendWiseDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun goalDao(): GoalDao
    abstract fun debtDao(): DebtDao
    abstract fun notificationDao(): NotificationDao

    suspend fun clearEverything() {
        accountDao().clearAll()
        categoryDao().clearAll()
        transactionDao().clearAll()
        budgetDao().clearAll()
        recurringDao().clearAll()
        goalDao().clearAll()
        debtDao().clearAll()
        notificationDao().clearAll()
    }

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recurring_transactions ADD COLUMN toAccountId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recurring_transactions ADD COLUMN amountMode TEXT NOT NULL DEFAULT 'FIXED'")
                db.execSQL("ALTER TABLE recurring_transactions ADD COLUMN percentageBps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recurring_transactions ADD COLUMN salaryBasisMinor INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recurring_transactions ADD COLUMN scheduleDayOfMonth INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: SpendWiseDatabase? = null

        fun getInstance(context: Context): SpendWiseDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpendWiseDatabase::class.java,
                    "spendwise_vault.db",
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
