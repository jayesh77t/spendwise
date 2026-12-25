package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.GoogleAuthDebugInfo
import com.example.data.local.TransactionEntity
import com.example.ui.SpendWiseViewModel
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.DebtsAndEmiScreen
import com.example.ui.screens.GoalsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.MongoSyncScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RecurringScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpendWiseSplashScreen
import com.example.ui.screens.SubRoutes
import com.example.ui.screens.TransactionEditorSheet
import com.example.ui.screens.TransferSheet
import com.example.ui.screens.VoiceHubScreen
import com.example.ui.screens.VoicePacksScreen
import com.example.ui.screens.WelcomeAuthScreen
import com.example.ui.theme.SpendWiseTheme

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val tag: String,
) {
    HOME("Home", Icons.Outlined.Home, Icons.Filled.Home, "nav_home"),
    LEDGER("Ledger", Icons.AutoMirrored.Outlined.ReceiptLong, Icons.Filled.ReceiptLong, "nav_ledger"),
    VOICE("Voice", Icons.Outlined.Mic, Icons.Filled.Mic, "nav_voice"),
    INSIGHTS("Insights", Icons.Outlined.Insights, Icons.Filled.Insights, "nav_insights"),
    MORE("More", Icons.Outlined.Menu, Icons.Filled.Menu, "nav_more"),
}

private enum class StartupStage {
    LOADING,
    WELCOME,
    ONBOARDING,
    MAIN,
}

private sealed interface AppDestination {
    data class Tab(val tab: MainTab) : AppDestination
    data class Sub(val route: String) : AppDestination
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SpendWiseApp).container
        setContent {
            val vm: SpendWiseViewModel = viewModel(factory = SpendWiseViewModel.Factory(container))
            val state by vm.uiState.collectAsStateWithLifecycle()

            SpendWiseTheme(themeMode = state.prefs.themeMode) {
                SpendWiseRoot(vm = vm)
            }
        }
    }
}

@Composable
private fun SpendWiseRoot(vm: SpendWiseViewModel) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val authBusy by vm.authBusy.collectAsStateWithLifecycle()
    val healthBusy by vm.healthBusy.collectAsStateWithLifecycle()
    val diagnosticsBusy by vm.diagnosticsBusy.collectAsStateWithLifecycle()
    val atlasHealth by vm.atlasHealth.collectAsStateWithLifecycle()
    val atlasDiagnostics by vm.atlasDiagnostics.collectAsStateWithLifecycle()
    val queueBreakdown by vm.queueBreakdown.collectAsStateWithLifecycle()
    val snackbarMsg by vm.snackbarMessage.collectAsStateWithLifecycle()
    val googleAuthError by vm.googleAuthError.collectAsStateWithLifecycle()
    val lastDeleted by vm.lastDeletedTx.collectAsStateWithLifecycle()
    val voiceResult by vm.voiceResult.collectAsStateWithLifecycle()
    val ocrResult by vm.ocrResult.collectAsStateWithLifecycle()
    val importPreview by vm.importPreview.collectAsStateWithLifecycle()
    val ledgerCatFilter by vm.ledgerCategoryFilter.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (lastDeleted != null && msg.startsWith("Deleted ")) "Undo" else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && lastDeleted != null) {
            vm.undoDelete()
        } else {
            vm.clearUndoCandidate()
        }
        vm.clearMessage()
    }

    val startupStage = when {
        !state.isReady -> StartupStage.LOADING
        !state.prefs.onboardingCompleted && state.prefs.authMode == "NONE" -> StartupStage.WELCOME
        !state.prefs.onboardingCompleted -> StartupStage.ONBOARDING
        else -> StartupStage.MAIN
    }

    AnimatedContent(
        targetState = startupStage,
        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
        modifier = Modifier.fillMaxSize(),
        label = "spendwise_startup_stage",
    ) { stage ->
        when (stage) {
            StartupStage.LOADING -> {
                SpendWiseSplashScreen()
            }
            StartupStage.WELCOME -> {
                Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
                    Box(Modifier.padding(padding)) {
                        WelcomeAuthScreen(
                            isApiConfigured = state.syncState.isApiConfigured,
                            isBusy = authBusy,
                            onGoogleSignIn = { vm.signInWithGoogle(context) },
                            onEmailLogin = { email, pwd -> vm.loginWithEmail(email, pwd) },
                            onEmailRegister = { name, email, pwd -> vm.registerWithEmail(name, email, pwd) },
                            onContinueOffline = { vm.continueOffline() },
                        )
                    }
                }
            }
            StartupStage.ONBOARDING -> {
                OnboardingScreen(
                    initialName = state.prefs.displayName,
                    onComplete = { name, curr, country, inc, bud, lang ->
                        vm.completeOnboarding(name, curr, country, inc, bud, lang)
                    },
                )
            }
            StartupStage.MAIN -> {
                SpendWiseMainShell(
                    vm = vm,
                    state = state,
                    authBusy = authBusy,
                    healthBusy = healthBusy,
                    diagnosticsBusy = diagnosticsBusy,
                    atlasHealth = atlasHealth,
                    atlasDiagnostics = atlasDiagnostics,
                    queueBreakdown = queueBreakdown,
                    snackbarHostState = snackbarHostState,
                    voiceResult = voiceResult,
                    ocrResult = ocrResult,
                    importPreview = importPreview,
                    ledgerCatFilter = ledgerCatFilter,
                )
            }
        }
    }

    googleAuthError?.let { debugInfo ->
        GoogleAuthErrorDialog(
            info = debugInfo,
            onDismiss = { vm.clearGoogleAuthError() },
            onCopy = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("SpendWise Google Sign-In Error", debugInfo.toCopyableText()))
                Toast.makeText(context, "Diagnostic details copied", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun GoogleAuthErrorDialog(
    info: GoogleAuthDebugInfo,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google Sign-In Details") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    info.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DiagnosticField("Package", info.packageName)
                            DiagnosticField("Installed SHA-1", info.sha1)
                            DiagnosticField("Web Client ID (end)", "...${info.webClientIdSuffix}")
                            DiagnosticField("Exception", info.exceptionClass)
                            DiagnosticField("Type", info.credentialType)
                            DiagnosticField("Fallback tried", if (info.fallbackAttempted) "Yes" else "No")
                            DiagnosticField("Raw error", info.rawError)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onCopy,
                modifier = Modifier.testTag("copy_google_auth_error_button"),
            ) {
                Text("Copy Details")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_google_auth_error_button"),
            ) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun DiagnosticField(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SpendWiseMainShell(
    vm: SpendWiseViewModel,
    state: com.example.ui.MainUiState,
    authBusy: Boolean,
    healthBusy: Boolean,
    diagnosticsBusy: Boolean,
    atlasHealth: com.example.data.remote.AtlasHealthState,
    atlasDiagnostics: com.example.data.remote.AtlasDiagnosticsState,
    queueBreakdown: com.example.data.remote.QueueBreakdown,
    snackbarHostState: SnackbarHostState,
    voiceResult: com.example.voice.VoiceParseResult?,
    ocrResult: com.example.ocr.ScannedReceiptResult?,
    importPreview: com.example.ui.ImportPreviewState,
    ledgerCatFilter: String?,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var activeSubRoute by remember { mutableStateOf<String?>(null) }
    var insightsInitialTab by remember { mutableIntStateOf(0) }
    var showTxSheet by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var showTransferSheet by remember { mutableStateOf(false) }

    val destination = activeSubRoute?.let { AppDestination.Sub(it) } ?: AppDestination.Tab(currentTab)

    BackHandler(enabled = activeSubRoute != null || currentTab != MainTab.HOME) {
        if (activeSubRoute != null) {
            activeSubRoute = null
        } else {
            currentTab = MainTab.HOME
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && activeSubRoute == null) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentTab = tab
                                    }
                                },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.icon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail && activeSubRoute == null) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentTab = tab
                                    }
                                },
                                icon = {
                                    Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = tab.label)
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier.fillMaxSize().widthIn(max = if (useRail) 900.dp else 640.dp)
                    AnimatedContent(
                        targetState = destination,
                        transitionSpec = {
                            when {
                                // Main tab -> Main tab: directional slide + fade
                                initialState is AppDestination.Tab && targetState is AppDestination.Tab -> {
                                    val forward = (targetState as AppDestination.Tab).tab.ordinal >=
                                        (initialState as AppDestination.Tab).tab.ordinal
                                    val dir = if (forward) 1 else -1
                                    (slideInHorizontally(
                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                    ) { width -> dir * (width / 5) } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(
                                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                                        ) { width -> -dir * (width / 5) } + fadeOut(tween(160)))
                                }
                                // Push sub-screen from tab
                                initialState is AppDestination.Tab && targetState is AppDestination.Sub -> {
                                    (slideInHorizontally(
                                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                                    ) { width -> width / 4 } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(
                                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                                        ) { width -> -width / 10 } + fadeOut(tween(160)))
                                }
                                // Pop sub-screen back to tab
                                initialState is AppDestination.Sub && targetState is AppDestination.Tab -> {
                                    (slideInHorizontally(
                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                    ) { width -> -width / 10 } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(
                                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                                        ) { width -> width / 4 } + fadeOut(tween(160)))
                                }
                                // Sub -> Sub
                                else -> {
                                    (slideInHorizontally(
                                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                                    ) { width -> width / 5 } + fadeIn(tween(200))) togetherWith
                                        (slideOutHorizontally(
                                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                                        ) { width -> -width / 5 } + fadeOut(tween(140)))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                        label = "spendwise_destination_transition",
                    ) { target ->
                        when (target) {
                            is AppDestination.Sub -> when (target.route) {
                                SubRoutes.ACCOUNTS -> AccountsScreen(
                                    state = state,
                                    onBack = { activeSubRoute = null },
                                    onSaveAccount = { vm.saveAccount(it) },
                                    onDeleteAccount = { vm.deleteAccount(it) },
                                    onSaveRecurring = { r, edit -> vm.saveRecurring(r, edit) },
                                    onDeleteRecurring = { vm.deleteRecurring(it) },
                                    onOpenTransfer = { showTransferSheet = true },
                                )
                                SubRoutes.RECURRING -> RecurringScreen(
                                    state = state,
                                    onBack = { activeSubRoute = null },
                                    onSave = { r, edit -> vm.saveRecurring(r, edit) },
                                    onDelete = { vm.deleteRecurring(it) },
                                )
                                SubRoutes.GOALS -> GoalsScreen(
                                    state = state,
                                    onBack = { activeSubRoute = null },
                                    onSaveGoal = { vm.saveGoal(it) },
                                    onContribute = { id, amt -> vm.contributeToGoal(id, amt) },
                                    onDeleteGoal = { vm.deleteGoal(it) },
                                )
                                SubRoutes.DEBTS -> DebtsAndEmiScreen(
                                    state = state,
                                    onBack = { activeSubRoute = null },
                                    onSaveDebt = { vm.saveDebt(it) },
                                    onPayDebt = { id, amt -> vm.payDebt(id, amt) },
                                    onDeleteDebt = { vm.deleteDebt(it) },
                                )
                                SubRoutes.CATEGORIES -> CategoriesScreen(
                                    state = state,
                                    onBack = { activeSubRoute = null },
                                    onSave = { vm.saveCategory(it) },
                                    onDelete = { vm.deleteCategory(it) },
                                )
                                SubRoutes.CALENDAR -> CalendarScreen(state = state, onBack = { activeSubRoute = null })
                                SubRoutes.REPORTS -> ReportsScreen(
                                    state = state,
                                    importPreview = importPreview,
                                    onBack = { activeSubRoute = null },
                                    onExport = { uri, fmt, period -> vm.exportReport(context, uri, fmt, period) },
                                    onPreviewImport = { uri -> vm.previewImport(context, uri) },
                                    onConfirmImport = { skip -> vm.confirmImport(skip) },
                                    onDismissImport = { vm.dismissImportPreview() },
                                )
                                SubRoutes.SYNC -> MongoSyncScreen(
                                    state = state,
                                    health = atlasHealth,
                                    diagnostics = atlasDiagnostics,
                                    queueBreakdown = queueBreakdown,
                                    healthBusy = healthBusy,
                                    diagnosticsBusy = diagnosticsBusy,
                                    authBusy = authBusy,
                                    onBack = { activeSubRoute = null },
                                    onSyncNow = { vm.syncNow() },
                                    onTestHealth = { vm.testAtlasHealth() },
                                    onRefreshDiagnostics = { vm.refreshAtlasDiagnostics() },
                                    onToggleAutoSync = { vm.setAutoSync(it) },
                                    onGoogleSignIn = { vm.signInWithGoogle(context) },
                                    onEmailLogin = { email, pwd -> vm.loginWithEmail(email, pwd) },
                                    onEmailRegister = { name, email, pwd -> vm.registerWithEmail(name, email, pwd) },
                                )
                                SubRoutes.VOICE_PACKS -> VoicePacksScreen(
                                    state = state,
                                    onBack = { activeSubRoute = null },
                                    onDownload = { vm.translatorManager.downloadModel(it) },
                                    onDelete = { vm.translatorManager.deleteModel(it) },
                                )
                                SubRoutes.NOTIFICATIONS -> NotificationsScreen(
                                    state = state,
                                    onBack = { activeSubRoute = null },
                                    onMarkAllRead = { vm.markAllNotificationsRead() },
                                    onUpdatePrefs = { b, bills, u, qs, qe -> vm.setNotificationPrefs(b, bills, u, qs, qe) },
                                )
                                SubRoutes.SETTINGS -> SettingsScreen(
                                    state = state,
                                    isBusy = authBusy,
                                    onBack = { activeSubRoute = null },
                                    onThemeMode = { vm.setThemeMode(it) },
                                    onCurrency = { vm.setCurrency(it) },
                                    onDisplayName = { vm.setDisplayName(it) },
                                    onSaveTranscript = { vm.setSaveOriginalTranscript(it) },
                                    onGoogleSignIn = { vm.signInWithGoogle(context) },
                                    onEmailLogin = { email, pwd -> vm.loginWithEmail(email, pwd) },
                                    onEmailRegister = { name, email, pwd -> vm.registerWithEmail(name, email, pwd) },
                                    onSignOut = { vm.signOut() },
                                    onDeleteAccount = { vm.deleteAccountAndData() },
                                )
                            }
                            is AppDestination.Tab -> when (target.tab) {
                                MainTab.HOME -> HomeDashboardScreen(
                                    state = state,
                                    onSelectRange = { vm.setRange(it) },
                                    onToggleBalance = { vm.toggleHideBalance() },
                                    onOpenVoice = { currentTab = MainTab.VOICE },
                                    onOpenQuickAdd = {
                                        editingTx = null
                                        showTxSheet = true
                                    },
                                    onOpenTransfer = { showTransferSheet = true },
                                    onOpenSync = { activeSubRoute = SubRoutes.SYNC },
                                    onOpenNotifications = { activeSubRoute = SubRoutes.NOTIFICATIONS },
                                    onOpenLedgerWithCategory = { catId ->
                                        vm.setLedgerCategoryFilter(catId)
                                        currentTab = MainTab.LEDGER
                                    },
                                    onOpenTransaction = { tx ->
                                        editingTx = tx
                                        showTxSheet = true
                                    },
                                    onOpenBudgets = {
                                        insightsInitialTab = 0
                                        currentTab = MainTab.INSIGHTS
                                    },
                                    onOpenRecurring = { activeSubRoute = SubRoutes.RECURRING },
                                    modifier = contentModifier,
                                )
                                MainTab.LEDGER -> LedgerScreen(
                                    state = state,
                                    initialCategoryFilter = ledgerCatFilter,
                                    onClearCategoryFilter = { vm.setLedgerCategoryFilter(null) },
                                    onAddClick = {
                                        editingTx = null
                                        showTxSheet = true
                                    },
                                    onTransferClick = { showTransferSheet = true },
                                    onEditClick = { tx ->
                                        editingTx = tx
                                        showTxSheet = true
                                    },
                                    onDeleteWithUndo = { vm.deleteTransactionWithUndo(it) },
                                    onDuplicate = { vm.duplicateTransaction(it) },
                                    onBulkDelete = { vm.bulkDeleteTransactions(it) },
                                    onScanReceipt = { uri -> vm.scanReceiptUri(context, uri) },
                                    modifier = contentModifier,
                                )
                                MainTab.VOICE -> VoiceHubScreen(
                                    state = state,
                                    voiceResult = voiceResult,
                                    onParseText = { txt, lang -> vm.parseVoiceTranscript(txt, lang) },
                                    onUpdateDraft = { vm.updateVoiceDraft(it) },
                                    onRemoveDraft = { vm.removeVoiceDraft(it) },
                                    onCommitDrafts = { vm.commitVoiceDrafts() },
                                    onClearResult = { vm.clearVoiceResult() },
                                    onOpenLanguagePacks = { activeSubRoute = SubRoutes.VOICE_PACKS },
                                    onDefaultLangChange = { vm.setVoiceLanguage(it) },
                                    modifier = contentModifier,
                                )
                                MainTab.INSIGHTS -> InsightsScreen(
                                    state = state,
                                    initialTab = insightsInitialTab,
                                    onSelectRange = { vm.setRange(it) },
                                    onSaveBudget = { vm.saveBudget(it) },
                                    onDeleteBudget = { vm.deleteBudget(it) },
                                    onOpenCategoryInLedger = { catId ->
                                        vm.setLedgerCategoryFilter(catId)
                                        currentTab = MainTab.LEDGER
                                    },
                                    modifier = contentModifier,
                                )
                                MainTab.MORE -> MoreHubScreen(
                                    state = state,
                                    onNavigate = { activeSubRoute = it },
                                    modifier = contentModifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTxSheet || ocrResult != null) {
        TransactionEditorSheet(
            state = state,
            editing = editingTx,
            ocrPrefill = ocrResult,
            onDismiss = {
                showTxSheet = false
                editingTx = null
                vm.clearOcrResult()
            },
            onSave = { tx, isEdit ->
                vm.saveTransaction(tx, isEdit)
                showTxSheet = false
                editingTx = null
                vm.clearOcrResult()
            },
        )
    }

    if (showTransferSheet) {
        TransferSheet(
            state = state,
            onDismiss = { showTransferSheet = false },
            onConfirm = { from, to, amt, desc, day, notes ->
                vm.createTransfer(from, to, amt, desc, day, notes)
                showTransferSheet = false
            },
        )
    }
}
