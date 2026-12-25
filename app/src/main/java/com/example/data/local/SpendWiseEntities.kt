package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String = AccountType.SAVINGS,
    val currency: String = "INR",
    val openingBalanceMinor: Long = 0L,
    val creditLimitMinor: Long = 0L,
    val billingCycleDay: Int = 1,
    val dueDay: Int = 15,
    val colorHex: String = "#182C2A",
    val archived: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String = TransactionType.EXPENSE, // EXPENSE or INCOME
    val iconKey: String = "category",
    val colorHex: String = "#607C74",
    val subcategoriesCsv: String = "",
    val monthlyBudgetMinor: Long = 0L,
    val isDefault: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
) {
    val subcategories: List<String>
        get() = subcategoriesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(
    tableName = "transactions",
    indices = [
        Index("accountId"),
        Index("categoryId"),
        Index("transactionEpochDay"),
        Index("transferGroupId"),
        Index("syncStatus"),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val accountId: String,
    val type: String = TransactionType.EXPENSE,
    val amountMinor: Long,
    val currency: String = "INR",
    val description: String, // Always saved normalized in English
    val categoryId: String,
    val subcategoryName: String = "",
    val merchant: String = "", // Normalized in English
    val paymentMethod: String = "UPI", // Normalized in English
    val transactionEpochDay: Long,
    val transactionTimeMillis: Long = System.currentTimeMillis(),
    val notes: String = "",
    val tagsCsv: String = "",
    val originalTranscript: String = "", // Optional reference of raw HI/MR/EN speech
    val spokenLanguage: String = SpokenLang.ENGLISH,
    val receiptUri: String = "",
    val source: String = TransactionSource.MANUAL,
    val recurringId: String = "",
    val transferGroupId: String = "",
    val transferDirection: String = "", // "OUT" or "IN" for transfers
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
) {
    val tags: List<String>
        get() = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val amountMinor: Long,
    val currency: String = "INR",
    val categoryId: String = "", // empty means overall budget
    val period: String = BudgetPeriod.MONTHLY,
    val startEpochDay: Long,
    val endEpochDay: Long = 0L, // 0 means open-ended recurring period
    val rolloverEnabled: Boolean = false,
    val alertThresholdsCsv: String = "50,75,90,100",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
) {
    val alertThresholds: List<Int>
        get() = alertThresholdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.sorted()
}

@Entity(tableName = "recurring_transactions")
data class RecurringEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: String = TransactionType.EXPENSE,
    val amountMinor: Long,
    val currency: String = "INR",
    val accountId: String,
    val categoryId: String,
    val paymentMethod: String = "UPI",
    val frequency: String = RecurrenceFrequency.MONTHLY,
    val startEpochDay: Long,
    val nextDueEpochDay: Long,
    val endEpochDay: Long = 0L,
    val lastGeneratedEpochDay: Long = 0L, // idempotency key
    val paused: Boolean = false,
    val notes: String = "",
    val toAccountId: String = "",
    val amountMode: String = TransferAmountMode.FIXED,
    val percentageBps: Int = 0, // e.g., 2000 = 20.00% of salary
    val salaryBasisMinor: Long = 0L, // 0 uses profile monthlyIncomeMinor
    val scheduleDayOfMonth: Int = 0, // 1..31 for drift-free monthly salary day
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
) {
    val isAutoTransfer: Boolean
        get() = type == TransactionType.TRANSFER && toAccountId.isNotEmpty()
}

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val targetAmountMinor: Long,
    val savedAmountMinor: Long = 0L,
    val currency: String = "INR",
    val targetEpochDay: Long,
    val monthlyContributionMinor: Long = 0L,
    val iconKey: String = "savings",
    val colorHex: String = "#16A36A",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
)

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val lender: String = "",
    val principalMinor: Long,
    val remainingMinor: Long,
    val interestRateBps: Int = 0, // e.g. 950 = 9.50% annual
    val tenureMonths: Int = 12,
    val emiMinor: Long = 0L,
    val nextDueEpochDay: Long = 0L,
    val currency: String = "INR",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val type: String = "INFO", // BUDGET, BILL, GOAL, SYNC, UNUSUAL
    val isRead: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE,
    val isDeleted: Boolean = false,
)
