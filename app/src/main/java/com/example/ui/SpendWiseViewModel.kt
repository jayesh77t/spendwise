package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.auth.GoogleAuthDebugInfo
import com.example.auth.GoogleAuthFailureException
import com.example.auth.GoogleAuthHelper
import com.example.data.SpendWiseRepository
import com.example.data.local.AccountEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.PreferencesStore
import com.example.data.local.RecurringEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.SpokenLang
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.UserPrefs
import com.example.data.remote.AtlasDiagnosticsState
import com.example.data.remote.AtlasHealthState
import com.example.data.remote.QueueBreakdown
import com.example.data.remote.SyncManager
import com.example.data.remote.SyncState
import com.example.domain.BudgetStatus
import com.example.domain.FinancialEngine
import com.example.domain.PeriodSummary
import com.example.domain.TimeRange
import com.example.export.ExportImportManager
import com.example.export.ReportPeriod
import com.example.ocr.ReceiptOcrManager
import com.example.ocr.ScannedReceiptResult
import com.example.ui.theme.ThemeMode
import com.example.voice.OfflineLexicon
import com.example.voice.OfflineTranslatorManager
import com.example.voice.OfflineVoiceParser
import com.example.voice.ParsedTransactionDraft
import com.example.voice.TranslationModelState
import com.example.voice.VoiceParseResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val prefs: UserPrefs = UserPrefs(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val recurring: List<RecurringEntity> = emptyList(),
    val goals: List<SavingsGoalEntity> = emptyList(),
    val debts: List<DebtEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val syncState: SyncState = SyncState(),
    val modelState: TranslationModelState = TranslationModelState(),
    val selectedRange: TimeRange = TimeRange.MONTH,
    val totalBalanceMinor: Long = 0L,
    val summary: PeriodSummary = PeriodSummary(),
    val budgetStatuses: List<BudgetStatus> = emptyList(),
    val unreadCount: Int = 0,
    val isReady: Boolean = false,
)

data class ImportPreviewState(
    val candidates: List<TransactionEntity> = emptyList(),
    val duplicateCount: Int = 0,
    val isVisible: Boolean = false,
)

private data class LedgerCore(
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
    val recurring: List<RecurringEntity>,
)

private data class SuiteCore(
    val goals: List<SavingsGoalEntity>,
    val debts: List<DebtEntity>,
    val notifications: List<NotificationEntity>,
    val syncState: SyncState,
    val modelState: TranslationModelState,
)

class SpendWiseViewModel(
    private val repository: SpendWiseRepository,
    val prefsStore: PreferencesStore,
    val syncManager: SyncManager,
    val translatorManager: OfflineTranslatorManager,
) : ViewModel() {

    private val _selectedRange = MutableStateFlow(TimeRange.MONTH)
    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _diagnosticsBusy = MutableStateFlow(false)
    val diagnosticsBusy: StateFlow<Boolean> = _diagnosticsBusy.asStateFlow()

    private val _healthBusy = MutableStateFlow(false)
    val healthBusy: StateFlow<Boolean> = _healthBusy.asStateFlow()

    val atlasHealth: StateFlow<AtlasHealthState> = syncManager.healthState
    val atlasDiagnostics: StateFlow<AtlasDiagnosticsState> = syncManager.diagnosticsState
    val queueBreakdown: StateFlow<QueueBreakdown> = syncManager.queueBreakdown

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _googleAuthError = MutableStateFlow<GoogleAuthDebugInfo?>(null)
    val googleAuthError: StateFlow<GoogleAuthDebugInfo?> = _googleAuthError.asStateFlow()

    private val _lastDeletedTx = MutableStateFlow<TransactionEntity?>(null)
    val lastDeletedTx: StateFlow<TransactionEntity?> = _lastDeletedTx.asStateFlow()

    private val _voiceResult = MutableStateFlow<VoiceParseResult?>(null)
    val voiceResult: StateFlow<VoiceParseResult?> = _voiceResult.asStateFlow()

    private val _ocrResult = MutableStateFlow<ScannedReceiptResult?>(null)
    val ocrResult: StateFlow<ScannedReceiptResult?> = _ocrResult.asStateFlow()

    private val _importPreview = MutableStateFlow(ImportPreviewState())
    val importPreview: StateFlow<ImportPreviewState> = _importPreview.asStateFlow()

    private val _ledgerCategoryFilter = MutableStateFlow<String?>(null)
    val ledgerCategoryFilter: StateFlow<String?> = _ledgerCategoryFilter.asStateFlow()

    private val ledgerCoreFlow = combine(
        repository.accounts,
        repository.categories,
        repository.transactions,
        repository.budgets,
        repository.recurring,
    ) { a, c, t, b, r -> LedgerCore(a, c, t, b, r) }

    private val suiteCoreFlow = combine(
        repository.goals,
        repository.debts,
        repository.notifications,
        syncManager.syncState,
        translatorManager.state,
    ) { g, d, n, s, m -> SuiteCore(g, d, n, s, m) }

    val uiState: StateFlow<MainUiState> = combine(
        prefsStore.prefsFlow,
        ledgerCoreFlow,
        suiteCoreFlow,
        _selectedRange,
    ) { prefs, ledger, suite, range ->
        val (startDay, endDay) = FinancialEngine.rangeBounds(range)
        val summary = FinancialEngine.computeSummary(ledger.transactions, startDay, endDay)
        val totalBalance = FinancialEngine.deriveTotalBalance(ledger.accounts, ledger.transactions)
        val budgetStatuses = ledger.budgets.map { FinancialEngine.evaluateBudget(it, ledger.transactions) }
        MainUiState(
            prefs = prefs,
            accounts = ledger.accounts,
            categories = ledger.categories,
            transactions = ledger.transactions,
            budgets = ledger.budgets,
            recurring = ledger.recurring,
            goals = suite.goals,
            debts = suite.debts,
            notifications = suite.notifications,
            syncState = suite.syncState,
            modelState = suite.modelState,
            selectedRange = range,
            totalBalanceMinor = totalBalance,
            summary = summary,
            budgetStatuses = budgetStatuses,
            unreadCount = suite.notifications.count { !it.isRead },
            isReady = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultsSeeded()
            translatorManager.refreshDownloadedModels(autoDownloadMissing = true)
            syncManager.triggerAutoSyncIfEnabled()
        }
    }

    fun emitMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }

    fun clearGoogleAuthError() {
        _googleAuthError.value = null
    }

    fun setRange(range: TimeRange) {
        _selectedRange.value = range
    }

    fun setLedgerCategoryFilter(categoryId: String?) {
        _ledgerCategoryFilter.value = categoryId
    }

    fun signInWithGoogle(context: Context) {
        viewModelScope.launch {
            _authBusy.value = true
            _googleAuthError.value = null
            val tokenResult = GoogleAuthHelper.requestGoogleIdToken(context)
            tokenResult.fold(
                onSuccess = { idToken ->
                    val authRes = syncManager.exchangeGoogleIdToken(idToken)
                    authRes.fold(
                        onSuccess = {
                            emitMessage("Signed in as ${it.user.name}. Syncing MongoDB Atlas…")
                            syncManager.syncNow(silent = true)
                        },
                        onFailure = { err ->
                            val msg = err.message ?: "Backend verification failed."
                            _googleAuthError.value = GoogleAuthDebugInfo(
                                summary = msg,
                                exceptionClass = err.javaClass.simpleName,
                                credentialType = "Backend /api/auth/google",
                                rawError = msg,
                                packageName = context.packageName,
                                sha1 = GoogleAuthHelper.getInstalledSigningSha1(context),
                                webClientIdSuffix = com.example.BuildConfig.GOOGLE_WEB_CLIENT_ID.trim().takeLast(16),
                            )
                            emitMessage(msg)
                        },
                    )
                },
                onFailure = { err ->
                    if (err is GoogleAuthFailureException) {
                        _googleAuthError.value = err.debugInfo
                    }
                    emitMessage(err.message ?: "Google Sign-In unavailable.")
                },
            )
            _authBusy.value = false
        }
    }

    fun registerWithEmail(name: String, email: String, password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            val res = syncManager.registerWithEmail(name, email, password)
            res.fold(
                onSuccess = {
                    emitMessage("Account created for ${it.user.name}. Syncing MongoDB Atlas…")
                    syncManager.syncNow(silent = true)
                    syncManager.refreshDiagnostics()
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Could not create account.")
                },
            )
            _authBusy.value = false
        }
    }

    fun loginWithEmail(email: String, password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            val res = syncManager.loginWithEmail(email, password)
            res.fold(
                onSuccess = {
                    emitMessage("Welcome back, ${it.user.name}! Syncing MongoDB Atlas…")
                    syncManager.syncNow(silent = true)
                    syncManager.refreshDiagnostics()
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Sign-in failed.")
                },
            )
            _authBusy.value = false
        }
    }

    fun testAtlasHealth() {
        viewModelScope.launch {
            _healthBusy.value = true
            val res = syncManager.checkHealth()
            res.fold(
                onSuccess = { emitMessage(it.message) },
                onFailure = { emitMessage(it.message ?: "Atlas health check failed.") },
            )
            _healthBusy.value = false
        }
    }

    fun refreshAtlasDiagnostics() {
        viewModelScope.launch {
            _diagnosticsBusy.value = true
            syncManager.refreshPendingCount()
            val res = syncManager.refreshDiagnostics()
            res.onFailure {
                // Error already displayed inside Diagnostics card
            }
            _diagnosticsBusy.value = false
        }
    }

    fun continueOffline() {
        viewModelScope.launch {
            prefsStore.setOfflineMode()
            syncManager.refreshPendingCount()
        }
    }

    fun completeOnboarding(
        displayName: String,
        currency: String,
        country: String,
        monthlyIncomeMinor: Long,
        monthlyBudgetMinor: Long,
        voiceLang: String,
    ) {
        viewModelScope.launch {
            prefsStore.updateOnboarding(
                displayName = displayName,
                currency = currency,
                country = country,
                monthlyIncomeMinor = monthlyIncomeMinor,
                monthlyBudgetMinor = monthlyBudgetMinor,
                voiceLang = voiceLang,
                trackingStartEpochDay = FinancialEngine.todayEpochDay(),
            )
            if (monthlyBudgetMinor > 0L && uiState.value.budgets.none { it.categoryId.isEmpty() }) {
                repository.saveBudget(
                    BudgetEntity(
                        name = "Monthly Budget",
                        amountMinor = monthlyBudgetMinor,
                        currency = currency,
                        categoryId = "",
                        startEpochDay = FinancialEngine.todayEpochDay(),
                    )
                )
            }
            emitMessage("Welcome to SpendWise, ${displayName.ifBlank { "Friend" }}!")
        }
    }

    fun toggleHideBalance() {
        viewModelScope.launch {
            prefsStore.setHideBalance(!uiState.value.prefs.hideBalance)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsStore.setThemeMode(mode) }
    }

    fun setCurrency(currency: String) {
        viewModelScope.launch { prefsStore.setCurrency(currency) }
    }

    fun setVoiceLanguage(lang: String) {
        viewModelScope.launch { prefsStore.setVoiceLang(lang) }
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoSync(enabled) }
    }

    fun setSaveOriginalTranscript(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setSaveOriginalTranscript(enabled) }
    }

    fun setDisplayName(name: String) {
        viewModelScope.launch { prefsStore.setDisplayName(name) }
    }

    fun setNotificationPrefs(budget: Boolean, bills: Boolean, unusual: Boolean, qStart: Int, qEnd: Int) {
        viewModelScope.launch { prefsStore.setNotificationPrefs(budget, bills, unusual, qStart, qEnd) }
    }

    fun syncNow() {
        viewModelScope.launch {
            val res = syncManager.syncNow(silent = false)
            res.fold(
                onSuccess = {
                    emitMessage("Synced with MongoDB Atlas.")
                    syncManager.refreshDiagnostics()
                },
                onFailure = { emitMessage(it.message ?: "Sync unavailable.") },
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            prefsStore.signOut()
            syncManager.clearDiagnostics()
            syncManager.refreshPendingCount()
            emitMessage("Signed out. Local offline vault stays safe on device.")
        }
    }

    fun deleteAccountAndData() {
        viewModelScope.launch {
            val cloudRes = syncManager.deleteCloudAccount()
            repository.clearAllLocalAndPrefs()
            repository.ensureDefaultsSeeded()
            emitMessage(
                if (cloudRes.isSuccess) "All local and cloud data deleted."
                else "Local data cleared. (${cloudRes.exceptionOrNull()?.message ?: "Cloud offline"})"
            )
        }
    }

    // ---- Offline Voice & Translation ----
    fun parseVoiceTranscript(rawTranscript: String, selectedLang: String) {
        if (rawTranscript.isBlank()) return
        viewModelScope.launch {
            val detected = if (selectedLang == SpokenLang.AUTO) OfflineLexicon.detectLanguage(rawTranscript) else selectedLang
            val mlKitTranslation = try {
                translatorManager.translateOfflineIfReady(rawTranscript, detected)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
            val current = uiState.value
            val defaultAccount = current.accounts.firstOrNull { !it.archived }?.id ?: "acc_upi_primary"
            val result = OfflineVoiceParser.parse(
                rawTranscript = rawTranscript,
                selectedLang = selectedLang,
                mlKitTranslatedEnglish = mlKitTranslation,
                existingTransactions = current.transactions,
                categories = current.categories,
                defaultAccountId = defaultAccount,
                defaultCurrency = current.prefs.currency,
            )
            if (result.isCorrectionCommand && result.correctedAmountMinor != null && _voiceResult.value != null) {
                val prev = _voiceResult.value!!
                val updatedDrafts = prev.drafts.mapIndexed { idx, d ->
                    if (idx == 0) d.copy(amountMinor = result.correctedAmountMinor, needsAmount = false, confidence = 0.95f) else d
                }
                _voiceResult.value = prev.copy(drafts = updatedDrafts)
                emitMessage("Updated amount to ${FinancialEngine.formatMoney(result.correctedAmountMinor, current.prefs.currency)}.")
            } else {
                _voiceResult.value = result
            }
        }
    }

    fun updateVoiceDraft(draft: ParsedTransactionDraft) {
        val prev = _voiceResult.value ?: return
        _voiceResult.value = prev.copy(drafts = prev.drafts.map { if (it.id == draft.id) draft else it })
    }

    fun removeVoiceDraft(id: String) {
        val prev = _voiceResult.value ?: return
        val remaining = prev.drafts.filterNot { it.id == id }
        _voiceResult.value = if (remaining.isEmpty()) null else prev.copy(drafts = remaining)
    }

    fun clearVoiceResult() {
        _voiceResult.value = null
    }

    fun commitVoiceDrafts() {
        val result = _voiceResult.value ?: return
        val selected = result.drafts.filter { it.selected && it.amountMinor > 0L }
        if (selected.isEmpty()) {
            emitMessage("Please enter a valid amount before saving.")
            return
        }
        viewModelScope.launch {
            val saveTranscript = uiState.value.prefs.saveOriginalTranscript
            val entities = selected.map { draft ->
                TransactionEntity(
                    accountId = draft.accountId,
                    type = draft.type,
                    amountMinor = draft.amountMinor,
                    currency = draft.currency,
                    description = draft.description.ifBlank { "Voice Expense" },
                    categoryId = draft.categoryId,
                    subcategoryName = draft.subcategoryName,
                    merchant = draft.merchant,
                    paymentMethod = draft.paymentMethod,
                    transactionEpochDay = draft.epochDay,
                    transactionTimeMillis = System.currentTimeMillis(),
                    notes = "Saved in English from ${langLabel(result.detectedLanguage)} (${result.translationSource})",
                    originalTranscript = if (saveTranscript) result.rawTranscript else "",
                    spokenLanguage = result.detectedLanguage,
                    source = TransactionSource.VOICE,
                    syncStatus = SyncStatus.PENDING_CREATE,
                )
            }
            repository.saveTransactionsBatch(entities)
            _voiceResult.value = null
            emitMessage("Saved ${entities.size} transaction(s) in English!")
        }
    }

    // ---- Transactions & Transfers ----
    fun saveTransaction(tx: TransactionEntity, isEdit: Boolean = false) {
        viewModelScope.launch {
            repository.saveTransaction(tx, isEdit = isEdit)
            emitMessage(if (isEdit) "Transaction updated." else "Transaction added.")
        }
    }

    fun createTransfer(fromId: String, toId: String, amountMinor: Long, desc: String, epochDay: Long, notes: String) {
        viewModelScope.launch {
            repository.createTransfer(fromId, toId, amountMinor, uiState.value.prefs.currency, desc, epochDay, notes)
            emitMessage("Transfer recorded without affecting income or expenses.")
        }
    }

    fun deleteTransactionWithUndo(tx: TransactionEntity) {
        viewModelScope.launch {
            _lastDeletedTx.value = tx
            repository.deleteTransaction(tx.id)
            emitMessage("Deleted \"${tx.description}\".")
        }
    }

    fun undoDelete() {
        val tx = _lastDeletedTx.value ?: return
        viewModelScope.launch {
            repository.restoreTransaction(tx)
            _lastDeletedTx.value = null
            emitMessage("Restored \"${tx.description}\".")
        }
    }

    fun clearUndoCandidate() {
        _lastDeletedTx.value = null
    }

    fun bulkDeleteTransactions(ids: Set<String>) {
        viewModelScope.launch {
            ids.forEach { repository.deleteTransaction(it) }
            emitMessage("Deleted ${ids.size} transaction(s).")
        }
    }

    fun duplicateTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.duplicateTransaction(tx)
            emitMessage("Duplicated \"${tx.description}\" for today.")
        }
    }

    // ---- Receipt OCR ----
    fun scanReceiptUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ReceiptOcrManager.scanUri(context, uri) }
            res.fold(
                onSuccess = { _ocrResult.value = it },
                onFailure = { emitMessage("Could not read receipt text: ${it.localizedMessage}") },
            )
        }
    }

    fun clearOcrResult() {
        _ocrResult.value = null
    }

    // ---- Accounts / Categories / Budgets / Recurring / Goals / Debts / Notifications ----
    fun saveAccount(account: AccountEntity, isEdit: Boolean = false) = viewModelScope.launch {
        repository.saveAccount(account, isEdit)
        emitMessage(if (isEdit) "Account updated." else "Account added.")
    }

    fun deleteAccount(id: String) = viewModelScope.launch { repository.deleteAccount(id) }

    fun saveCategory(cat: CategoryEntity, isEdit: Boolean = false) = viewModelScope.launch {
        repository.saveCategory(cat, isEdit)
        emitMessage(if (isEdit) "Category updated." else "Category created.")
    }

    fun deleteCategory(id: String) = viewModelScope.launch { repository.deleteCategory(id) }

    fun saveBudget(budget: BudgetEntity, isEdit: Boolean = false) = viewModelScope.launch {
        repository.saveBudget(budget, isEdit)
        emitMessage(if (isEdit) "Budget updated." else "Budget saved.")
    }

    fun deleteBudget(id: String) = viewModelScope.launch { repository.deleteBudget(id) }

    fun saveRecurring(rule: RecurringEntity, isEdit: Boolean = false) = viewModelScope.launch {
        repository.saveRecurring(rule, isEdit)
        repository.processDueRecurringTransactions()
        emitMessage(
            when {
                rule.isAutoTransfer && isEdit -> "Auto-Save rule updated."
                rule.isAutoTransfer -> "Auto-Save rule scheduled."
                isEdit -> "Recurring rule updated."
                else -> "Recurring bill scheduled."
            }
        )
    }

    fun deleteRecurring(id: String) = viewModelScope.launch { repository.deleteRecurring(id) }

    fun saveGoal(goal: SavingsGoalEntity, isEdit: Boolean = false) = viewModelScope.launch {
        repository.saveGoal(goal, isEdit)
        emitMessage(if (isEdit) "Goal updated." else "Savings goal created.")
    }

    fun contributeToGoal(goalId: String, amountMinor: Long) = viewModelScope.launch {
        repository.contributeToGoal(goalId, amountMinor)
        emitMessage("Contribution added to savings goal!")
    }

    fun deleteGoal(id: String) = viewModelScope.launch { repository.deleteGoal(id) }

    fun saveDebt(debt: DebtEntity, isEdit: Boolean = false) = viewModelScope.launch {
        repository.saveDebt(debt, isEdit)
        emitMessage(if (isEdit) "Loan updated." else "Loan added.")
    }

    fun payDebt(debtId: String, paymentMinor: Long) = viewModelScope.launch {
        repository.recordDebtPayment(debtId, paymentMinor)
        emitMessage("Repayment recorded.")
    }

    fun deleteDebt(id: String) = viewModelScope.launch { repository.deleteDebt(id) }

    fun markAllNotificationsRead() = viewModelScope.launch { repository.markAllNotificationsRead() }

    // ---- Exports & Imports ----
    fun exportReport(context: Context, uri: Uri, format: String, period: ReportPeriod = ReportPeriod.MONTH) {
        viewModelScope.launch {
            val snap = repository.getAllSnapshot()
            val prefs = uiState.value.prefs
            val res = withContext(Dispatchers.IO) {
                when (format) {
                    "PDF" -> ExportImportManager.writePdfReport(context, uri, snap, prefs.displayName, prefs.currency, period)
                    "CSV" -> ExportImportManager.writeCsv(context, uri, snap)
                    "XLS" -> ExportImportManager.writeExcelSpreadsheet(context, uri, snap)
                    else -> ExportImportManager.writeJsonBackup(context, uri, snap, prefs.displayName)
                }
            }
            emitMessage(if (res.isSuccess) "$format exported (${period.label})!" else "Export failed: ${res.exceptionOrNull()?.message}")
        }
    }

    fun previewImport(context: Context, uri: Uri) {
        viewModelScope.launch {
            val current = uiState.value
            val defaultAcc = current.accounts.firstOrNull()?.id ?: "acc_upi_primary"
            val res = withContext(Dispatchers.IO) {
                ExportImportManager.parseImportPreview(context, uri, defaultAcc, current.prefs.currency, current.transactions)
            }
            res.fold(
                onSuccess = { (items, dups) ->
                    if (items.isEmpty()) emitMessage("No valid transactions found in selected file.")
                    else _importPreview.value = ImportPreviewState(items, dups, true)
                },
                onFailure = { emitMessage("Import read error: ${it.localizedMessage}") },
            )
        }
    }

    fun confirmImport(skipDuplicates: Boolean) {
        val state = _importPreview.value
        val existing = uiState.value.transactions
        val toSave = if (skipDuplicates) {
            state.candidates.filterNot {
                FinancialEngine.isLikelyDuplicate(it.amountMinor, it.description, it.transactionEpochDay, existing)
            }
        } else state.candidates
        viewModelScope.launch {
            if (toSave.isNotEmpty()) repository.saveTransactionsBatch(toSave)
            _importPreview.value = ImportPreviewState()
            emitMessage("Imported ${toSave.size} transaction(s).")
        }
    }

    fun dismissImportPreview() {
        _importPreview.value = ImportPreviewState()
    }

    private fun langLabel(code: String): String = when (code) {
        SpokenLang.HINDI -> "Hindi"
        SpokenLang.MARATHI -> "Marathi"
        else -> "English"
    }

    class Factory(private val container: com.example.AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SpendWiseViewModel(
                repository = container.repository,
                prefsStore = container.preferences,
                syncManager = container.syncManager,
                translatorManager = container.translatorManager,
            ) as T
    }
}
