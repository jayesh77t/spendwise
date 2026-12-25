package com.example.data

import com.example.data.local.AccountEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtEntity
import com.example.data.local.DefaultCatalog
import com.example.data.local.NotificationEntity
import com.example.data.local.PreferencesStore
import com.example.data.local.RecurringEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.SpendWiseDatabase
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.TransactionType
import com.example.data.remote.SyncManager
import com.example.domain.FinancialEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID

class SpendWiseRepository(
    private val db: SpendWiseDatabase,
    val prefs: PreferencesStore,
    val syncManager: SyncManager,
) {
    val accounts: Flow<List<AccountEntity>> = db.accountDao().observeAll()
    val categories: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    val transactions: Flow<List<TransactionEntity>> = db.transactionDao().observeAll()
    val budgets: Flow<List<BudgetEntity>> = db.budgetDao().observeAll()
    val recurring: Flow<List<RecurringEntity>> = db.recurringDao().observeAll()
    val goals: Flow<List<SavingsGoalEntity>> = db.goalDao().observeAll()
    val debts: Flow<List<DebtEntity>> = db.debtDao().observeAll()
    val notifications: Flow<List<NotificationEntity>> = db.notificationDao().observeAll()

    suspend fun ensureDefaultsSeeded(currency: String = "INR") {
        if (db.categoryDao().getAll().isEmpty()) {
            db.categoryDao().upsertAll(DefaultCatalog.defaultCategories())
        }
        if (db.accountDao().getAll().isEmpty()) {
            db.accountDao().upsertAll(DefaultCatalog.starterAccounts(currency))
        }
        processDueRecurringTransactions()
        syncManager.refreshPendingCount()
    }

    suspend fun getAllSnapshot(): LedgerSnapshot = LedgerSnapshot(
        accounts = db.accountDao().getAll(),
        categories = db.categoryDao().getAll(),
        transactions = db.transactionDao().getAll(),
        budgets = db.budgetDao().getAll(),
        recurring = db.recurringDao().getAll(),
        goals = db.goalDao().getAll(),
        debts = db.debtDao().getAll(),
        notifications = db.notificationDao().getAll(),
    )

    suspend fun saveTransaction(tx: TransactionEntity, isEdit: Boolean = false) {
        val now = System.currentTimeMillis()
        val status = if (isEdit && tx.syncStatus == SyncStatus.SYNCED) SyncStatus.PENDING_UPDATE
        else if (isEdit && tx.syncStatus == SyncStatus.PENDING_CREATE) SyncStatus.PENDING_CREATE
        else if (isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE
        val stamped = tx.copy(
            description = tx.description.trim().ifEmpty { "Transaction" },
            updatedAtMillis = now,
            syncStatus = status,
        )
        db.transactionDao().upsert(stamped)
        checkBudgetAlertsAfterExpense(stamped)
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun saveTransactionsBatch(txs: List<TransactionEntity>) {
        val now = System.currentTimeMillis()
        val stamped = txs.map {
            it.copy(
                description = it.description.trim().ifEmpty { "Transaction" },
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING_CREATE,
            )
        }
        db.transactionDao().upsertAll(stamped)
        stamped.forEach { checkBudgetAlertsAfterExpense(it) }
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun deleteTransaction(id: String) {
        val existing = db.transactionDao().getById(id) ?: return
        val now = System.currentTimeMillis()
        if (existing.transferGroupId.isNotEmpty()) {
            val pair = db.transactionDao().getByTransferGroup(existing.transferGroupId)
            pair.forEach {
                db.transactionDao().upsert(
                    it.copy(
                        isDeleted = true,
                        updatedAtMillis = now,
                        syncStatus = if (it.syncStatus == SyncStatus.PENDING_CREATE) SyncStatus.PENDING_DELETE else SyncStatus.PENDING_DELETE,
                    )
                )
            }
        } else {
            db.transactionDao().upsert(
                existing.copy(isDeleted = true, updatedAtMillis = now, syncStatus = SyncStatus.PENDING_DELETE)
            )
        }
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun restoreTransaction(tx: TransactionEntity) {
        val now = System.currentTimeMillis()
        if (tx.transferGroupId.isNotEmpty()) {
            val pair = db.transactionDao().getByTransferGroup(tx.transferGroupId)
            pair.forEach {
                db.transactionDao().upsert(
                    it.copy(isDeleted = false, updatedAtMillis = now, syncStatus = SyncStatus.PENDING_UPDATE)
                )
            }
        } else {
            db.transactionDao().upsert(
                tx.copy(isDeleted = false, updatedAtMillis = now, syncStatus = SyncStatus.PENDING_UPDATE)
            )
        }
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun duplicateTransaction(tx: TransactionEntity) {
        val now = System.currentTimeMillis()
        val copy = tx.copy(
            id = UUID.randomUUID().toString(),
            transactionEpochDay = FinancialEngine.todayEpochDay(),
            transactionTimeMillis = now,
            transferGroupId = "",
            transferDirection = "",
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING_CREATE,
        )
        db.transactionDao().upsert(copy)
        syncManager.triggerAutoSyncIfEnabled()
    }

    /** Atomic double-entry transfer: reduces source account, increases destination, excluded from income/expense. */
    suspend fun createTransfer(
        fromAccountId: String,
        toAccountId: String,
        amountMinor: Long,
        currency: String,
        description: String,
        epochDay: Long,
        notes: String = "",
        source: String = TransactionSource.MANUAL,
        recurringId: String = "",
    ) {
        if (fromAccountId == toAccountId || amountMinor <= 0L) return
        val now = System.currentTimeMillis()
        val groupId = UUID.randomUUID().toString()
        val desc = description.trim().ifEmpty { "Account Transfer" }
        val outTx = TransactionEntity(
            id = UUID.randomUUID().toString(),
            accountId = fromAccountId,
            type = TransactionType.TRANSFER,
            amountMinor = amountMinor,
            currency = currency,
            description = desc,
            categoryId = "cat_other",
            paymentMethod = "Bank Transfer",
            transactionEpochDay = epochDay,
            transactionTimeMillis = now,
            notes = notes,
            source = source,
            recurringId = recurringId,
            transferGroupId = groupId,
            transferDirection = "OUT",
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.PENDING_CREATE,
        )
        val inTx = outTx.copy(
            id = UUID.randomUUID().toString(),
            accountId = toAccountId,
            transferDirection = "IN",
        )
        db.transactionDao().insertTransferPair(outTx, inTx)
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun saveAccount(account: AccountEntity, isEdit: Boolean = false) {
        db.accountDao().upsert(
            account.copy(
                updatedAtMillis = System.currentTimeMillis(),
                syncStatus = if (isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE,
            )
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun deleteAccount(id: String) {
        val acc = db.accountDao().getById(id) ?: return
        db.accountDao().upsert(
            acc.copy(isDeleted = true, updatedAtMillis = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING_DELETE)
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun saveCategory(cat: CategoryEntity, isEdit: Boolean = false) {
        db.categoryDao().upsert(
            cat.copy(
                updatedAtMillis = System.currentTimeMillis(),
                syncStatus = if (isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE,
            )
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun deleteCategory(id: String) {
        val cat = db.categoryDao().getById(id) ?: return
        db.categoryDao().upsert(
            cat.copy(isDeleted = true, updatedAtMillis = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING_DELETE)
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun saveBudget(budget: BudgetEntity, isEdit: Boolean = false) {
        db.budgetDao().upsert(
            budget.copy(
                updatedAtMillis = System.currentTimeMillis(),
                syncStatus = if (isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE,
            )
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun deleteBudget(id: String) {
        val b = db.budgetDao().getById(id) ?: return
        db.budgetDao().upsert(
            b.copy(isDeleted = true, updatedAtMillis = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING_DELETE)
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun saveRecurring(item: RecurringEntity, isEdit: Boolean = false) {
        db.recurringDao().upsert(
            item.copy(
                updatedAtMillis = System.currentTimeMillis(),
                syncStatus = if (isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE,
            )
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun deleteRecurring(id: String) {
        val r = db.recurringDao().getById(id) ?: return
        db.recurringDao().upsert(
            r.copy(isDeleted = true, updatedAtMillis = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING_DELETE)
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun saveGoal(goal: SavingsGoalEntity, isEdit: Boolean = false) {
        db.goalDao().upsert(
            goal.copy(
                updatedAtMillis = System.currentTimeMillis(),
                syncStatus = if (isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE,
            )
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun contributeToGoal(goalId: String, amountMinor: Long) {
        val goal = db.goalDao().getById(goalId) ?: return
        val updatedSaved = goal.savedAmountMinor + amountMinor
        val now = System.currentTimeMillis()
        db.goalDao().upsert(
            goal.copy(
                savedAmountMinor = updatedSaved,
                updatedAtMillis = now,
                syncStatus = SyncStatus.PENDING_UPDATE,
            )
        )
        if (updatedSaved >= goal.targetAmountMinor && goal.savedAmountMinor < goal.targetAmountMinor) {
            addNotification(
                title = "Goal reached!",
                message = "You completed your '${goal.name}' savings goal.",
                type = "GOAL",
            )
        }
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun deleteGoal(id: String) {
        val g = db.goalDao().getById(id) ?: return
        db.goalDao().upsert(
            g.copy(isDeleted = true, updatedAtMillis = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING_DELETE)
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun saveDebt(debt: DebtEntity, isEdit: Boolean = false) {
        db.debtDao().upsert(
            debt.copy(
                updatedAtMillis = System.currentTimeMillis(),
                syncStatus = if (isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE,
            )
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun recordDebtPayment(debtId: String, paymentMinor: Long) {
        val debt = db.debtDao().getById(debtId) ?: return
        val newRemaining = (debt.remainingMinor - paymentMinor).coerceAtLeast(0L)
        db.debtDao().upsert(
            debt.copy(
                remainingMinor = newRemaining,
                nextDueEpochDay = if (debt.nextDueEpochDay > 0) FinancialEngine.nextOccurrence(debt.nextDueEpochDay, "MONTHLY") else 0L,
                updatedAtMillis = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_UPDATE,
            )
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun deleteDebt(id: String) {
        val d = db.debtDao().getById(id) ?: return
        db.debtDao().upsert(
            d.copy(isDeleted = true, updatedAtMillis = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING_DELETE)
        )
        syncManager.triggerAutoSyncIfEnabled()
    }

    suspend fun addNotification(title: String, message: String, type: String = "INFO") {
        db.notificationDao().upsert(
            NotificationEntity(
                title = title,
                message = message,
                type = type,
                syncStatus = SyncStatus.PENDING_CREATE,
            )
        )
    }

    suspend fun markAllNotificationsRead() {
        db.notificationDao().markAllRead(System.currentTimeMillis())
        syncManager.triggerAutoSyncIfEnabled()
    }

    /** Idempotent recurring runner: executes bills, income, and salary-day auto-transfers without duplicates. */
    suspend fun processDueRecurringTransactions() {
        val today = FinancialEngine.todayEpochDay()
        val rules = db.recurringDao().getAll().filter { !it.paused && !it.isDeleted }
        if (rules.isEmpty()) return
        val userPrefs = prefs.prefsFlow.first()
        val accountMap = db.accountDao().getAll().associateBy { it.id }

        for (rule in rules) {
            var nextDay = rule.nextDueEpochDay
            var lastGen = rule.lastGeneratedEpochDay
            var guard = 0
            while (nextDay <= today && (rule.endEpochDay == 0L || nextDay <= rule.endEpochDay) && guard < 12) {
                guard++
                val existing = db.transactionDao().findRecurringInstance(rule.id, nextDay)
                if (existing == null && lastGen < nextDay) {
                    if (rule.isAutoTransfer) {
                        val transferMinor = FinancialEngine.resolveAutoTransferAmountMinor(
                            rule = rule,
                            profileMonthlyIncomeMinor = userPrefs.monthlyIncomeMinor,
                        )
                        val fromName = accountMap[rule.accountId]?.name ?: "Source Account"
                        val toName = accountMap[rule.toAccountId]?.name ?: "Savings Account"
                        if (transferMinor > 0L && rule.accountId != rule.toAccountId) {
                            val noteText = rule.notes.ifEmpty {
                                if (rule.amountMode == com.example.data.local.TransferAmountMode.PERCENT_SALARY) {
                                    "Auto-Save (${FinancialEngine.formatBpsPercent(rule.percentageBps)} of salary)"
                                } else {
                                    "Auto-Save salary transfer"
                                }
                            }
                            createTransfer(
                                fromAccountId = rule.accountId,
                                toAccountId = rule.toAccountId,
                                amountMinor = transferMinor,
                                currency = rule.currency,
                                description = rule.title,
                                epochDay = nextDay,
                                notes = noteText,
                                source = TransactionSource.RECURRING,
                                recurringId = rule.id,
                            )
                            addNotification(
                                title = "Auto-Save completed",
                                message = "${FinancialEngine.formatMoney(transferMinor, rule.currency)} moved from $fromName → $toName.",
                                type = "AUTO_SAVE",
                            )
                        } else if (transferMinor <= 0L) {
                            addNotification(
                                title = "Auto-Save skipped",
                                message = "${rule.title}: set a salary amount in the rule to transfer by percentage.",
                                type = "AUTO_SAVE",
                            )
                        }
                        lastGen = nextDay
                    } else {
                        val now = System.currentTimeMillis()
                        db.transactionDao().upsert(
                            TransactionEntity(
                                accountId = rule.accountId,
                                type = rule.type,
                                amountMinor = rule.amountMinor,
                                currency = rule.currency,
                                description = rule.title,
                                categoryId = rule.categoryId,
                                paymentMethod = rule.paymentMethod,
                                transactionEpochDay = nextDay,
                                transactionTimeMillis = now,
                                notes = rule.notes.ifEmpty { "Recurring entry" },
                                source = TransactionSource.RECURRING,
                                recurringId = rule.id,
                                createdAtMillis = now,
                                updatedAtMillis = now,
                                syncStatus = SyncStatus.PENDING_CREATE,
                            )
                        )
                        addNotification(
                            title = "Recurring recorded",
                            message = "${rule.title} (${FinancialEngine.formatMoney(rule.amountMinor, rule.currency)}) added automatically.",
                            type = "BILL",
                        )
                        lastGen = nextDay
                    }
                }
                nextDay = FinancialEngine.nextOccurrence(nextDay, rule.frequency, rule.scheduleDayOfMonth)
            }
            if (nextDay != rule.nextDueEpochDay || lastGen != rule.lastGeneratedEpochDay) {
                db.recurringDao().upsert(
                    rule.copy(
                        nextDueEpochDay = nextDay,
                        lastGeneratedEpochDay = lastGen,
                        updatedAtMillis = System.currentTimeMillis(),
                        syncStatus = SyncStatus.PENDING_UPDATE,
                    )
                )
            }
        }
    }

    private suspend fun checkBudgetAlertsAfterExpense(tx: TransactionEntity) {
        if (tx.type != TransactionType.EXPENSE) return
        val userPrefs = prefs.prefsFlow.first()
        if (!userPrefs.budgetAlertsEnabled) return
        val allTxs = db.transactionDao().getAll()
        val budgets = db.budgetDao().getAll()
        for (budget in budgets) {
            if (budget.categoryId.isNotEmpty() && budget.categoryId != tx.categoryId) continue
            val status = FinancialEngine.evaluateBudget(budget, allTxs)
            val topThreshold = status.exceededThresholds.maxOrNull() ?: continue
            if (topThreshold >= 75) {
                addNotification(
                    title = if (topThreshold >= 100) "Budget exceeded" else "Budget alert ($topThreshold%)",
                    message = "${budget.name}: ${FinancialEngine.formatMoney(status.spentMinor, budget.currency)} of ${FinancialEngine.formatMoney(budget.amountMinor, budget.currency)} used.",
                    type = "BUDGET",
                )
            }
        }
    }

    suspend fun clearAllLocalAndPrefs() {
        db.clearEverything()
        prefs.resetAll()
    }
}

data class LedgerSnapshot(
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
    val recurring: List<RecurringEntity>,
    val goals: List<SavingsGoalEntity>,
    val debts: List<DebtEntity>,
    val notifications: List<NotificationEntity>,
)
