package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE isDeleted = 0 ORDER BY createdAtMillis ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isDeleted = 0 ORDER BY createdAtMillis ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(accounts: List<AccountEntity>)

    @Query("UPDATE accounts SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM accounts")
    suspend fun clearAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY isDefault DESC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE isDeleted = 0")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(categories: List<CategoryEntity>)

    @Query("UPDATE categories SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM categories")
    suspend fun clearAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY transactionEpochDay DESC, transactionTimeMillis DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY transactionEpochDay DESC, transactionTimeMillis DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE recurringId = :recurringId AND transactionEpochDay = :epochDay AND isDeleted = 0 LIMIT 1")
    suspend fun findRecurringInstance(recurringId: String, epochDay: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE transferGroupId = :groupId")
    suspend fun getByTransferGroup(groupId: String): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tx: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(txs: List<TransactionEntity>)

    @Transaction
    suspend fun insertTransferPair(outTx: TransactionEntity, inTx: TransactionEntity) {
        upsert(outTx)
        upsert(inTx)
    }

    @Query("UPDATE transactions SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM transactions")
    suspend fun clearAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE isDeleted = 0 ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE isDeleted = 0")
    suspend fun getAll(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(budgets: List<BudgetEntity>)

    @Query("UPDATE budgets SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM budgets")
    suspend fun clearAll()
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_transactions WHERE isDeleted = 0 ORDER BY nextDueEpochDay ASC")
    fun observeAll(): Flow<List<RecurringEntity>>

    @Query("SELECT * FROM recurring_transactions WHERE isDeleted = 0")
    suspend fun getAll(): List<RecurringEntity>

    @Query("SELECT * FROM recurring_transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecurringEntity?

    @Query("SELECT * FROM recurring_transactions WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<RecurringEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RecurringEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<RecurringEntity>)

    @Query("UPDATE recurring_transactions SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM recurring_transactions")
    suspend fun clearAll()
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM savings_goals WHERE isDeleted = 0 ORDER BY targetEpochDay ASC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE isDeleted = 0")
    suspend fun getAll(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goals WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: SavingsGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(goals: List<SavingsGoalEntity>)

    @Query("UPDATE savings_goals SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM savings_goals")
    suspend fun clearAll()
}

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts WHERE isDeleted = 0 ORDER BY remainingMinor DESC")
    fun observeAll(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE isDeleted = 0")
    suspend fun getAll(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<DebtEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(debt: DebtEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(debts: List<DebtEntity>)

    @Query("UPDATE debts SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM debts")
    suspend fun clearAll()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE isDeleted = 0 ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE isDeleted = 0")
    suspend fun getAll(): List<NotificationEntity>

    @Query("SELECT * FROM notifications WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<NotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(notification: NotificationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notifications: List<NotificationEntity>)

    @Query("UPDATE notifications SET isRead = 1, syncStatus = 'PENDING_UPDATE', updatedAtMillis = :now WHERE isDeleted = 0")
    suspend fun markAllRead(now: Long)

    @Query("UPDATE notifications SET syncStatus = 'SYNCED' WHERE id IN (:ids) AND updatedAtMillis <= :syncedAt")
    suspend fun markSynced(ids: List<String>, syncedAt: Long)

    @Query("DELETE FROM notifications")
    suspend fun clearAll()
}
