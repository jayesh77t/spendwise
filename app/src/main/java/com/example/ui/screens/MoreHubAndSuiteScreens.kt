package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CreditScore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtEntity
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.accountIcon
import com.example.ui.components.categoryIcon
import com.example.ui.components.parseHexColor
import com.example.ui.theme.SpendWiseThemeExtras
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object SubRoutes {
    const val ACCOUNTS = "sub_accounts"
    const val RECURRING = "sub_recurring"
    const val GOALS = "sub_goals"
    const val DEBTS = "sub_debts"
    const val CATEGORIES = "sub_categories"
    const val CALENDAR = "sub_calendar"
    const val REPORTS = "sub_reports"
    const val SYNC = "sub_sync"
    const val VOICE_PACKS = "sub_voice_packs"
    const val NOTIFICATIONS = "sub_notifications"
    const val SETTINGS = "sub_settings"
}

@Composable
fun MoreHubScreen(
    state: MainUiState,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("More", style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "${state.prefs.displayName} • ${if (state.prefs.authMode == "GOOGLE") state.prefs.email else "Local Offline Vault"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            HubRow(Icons.Outlined.AccountBalanceWallet, "Accounts & Wallets", "${state.accounts.size} accounts • auto-save salary transfers") { onNavigate(SubRoutes.ACCOUNTS) }
        }
        item {
            HubRow(Icons.Outlined.Repeat, "Recurring Bills & Auto-Save", "${state.recurring.size} schedules • bills, income & transfers") { onNavigate(SubRoutes.RECURRING) }
        }
        item {
            HubRow(Icons.Outlined.Flag, "Savings Goals", "${state.goals.size} active goals & milestones") { onNavigate(SubRoutes.GOALS) }
        }
        item {
            HubRow(Icons.Outlined.CreditScore, "Debts & EMI Calculator", "${state.debts.size} tracked loans + EMI estimator") { onNavigate(SubRoutes.DEBTS) }
        }
        item {
            HubRow(Icons.Outlined.Category, "Categories & Subcategories", "${state.categories.size} categories • fully customizable") { onNavigate(SubRoutes.CATEGORIES) }
        }
        item {
            HubRow(Icons.Outlined.CalendarMonth, "Financial Calendar", "Daily spend heatmap & upcoming bills") { onNavigate(SubRoutes.CALENDAR) }
        }
        item {
            HubRow(Icons.Outlined.Description, "Reports, Exports & Import", "PDF, CSV, Excel (.xls), JSON backup") { onNavigate(SubRoutes.REPORTS) }
        }
        item {
            HubRow(Icons.Outlined.CloudSync, "MongoDB Cloud Sync", state.syncState.message) { onNavigate(SubRoutes.SYNC) }
        }
        item {
            HubRow(Icons.Outlined.Translate, "Offline Voice & Translation Packs", state.modelState.statusMessage) { onNavigate(SubRoutes.VOICE_PACKS) }
        }
        item {
            HubRow(Icons.Outlined.Notifications, "Notifications & Alerts", "${state.unreadCount} unread alerts") { onNavigate(SubRoutes.NOTIFICATIONS) }
        }
        item {
            HubRow(Icons.Outlined.Settings, "Profile & Settings", "Theme, currency, privacy, account") { onNavigate(SubRoutes.SETTINGS) }
        }
    }
}

@Composable
private fun HubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    GlassCard(onClick = onClick, cornerRadius = 18.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SubScreenTopBar(title: String, onBack: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Navigate back")
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun AccountsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSaveAccount: (AccountEntity) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onSaveRecurring: (RecurringEntity, Boolean) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    onOpenTransfer: () -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    var showAutoSaveDialog by remember { mutableStateOf(false) }
    var editingAutoSave by remember { mutableStateOf<RecurringEntity?>(null) }
    val extras = SpendWiseThemeExtras.colors
    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val autoTransfers = remember(state.recurring) { state.recurring.filter { it.isAutoTransfer } }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Accounts & Wallets", onBack) {
            IconButton(onClick = onOpenTransfer) { Icon(Icons.Outlined.SwapHoriz, contentDescription = "Transfer") }
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add account") }
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.accounts, key = { it.id }) { acc ->
                val balance = FinancialEngine.deriveAccountBalance(acc, state.transactions)
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(parseHexColor(acc.colorHex).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(accountIcon(acc.type), contentDescription = null, tint = parseHexColor(acc.colorHex))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(acc.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                acc.type.replace("_", " ") + if (acc.type == AccountType.CREDIT_CARD) " • Due day ${acc.dueDay}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                FinancialEngine.formatMoney(balance, acc.currency),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (balance >= 0) extras.income else extras.expense,
                            )
                            IconButton(onClick = { onDeleteAccount(acc.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Archive account", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Salary Auto-Save Rules", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Auto-transfer fixed amount or % of salary on payday.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = {
                        editingAutoSave = null
                        showAutoSaveDialog = true
                    }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Rule")
                    }
                }
            }

            if (autoTransfers.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.SwapHoriz,
                        title = "No salary auto-save rules yet",
                        subtitle = "Automatically move a fixed amount (like ₹30,000) or a percentage of salary into savings every payday.",
                        actionLabel = "Set Auto-Save Rule",
                        onAction = {
                            editingAutoSave = null
                            showAutoSaveDialog = true
                        },
                    )
                }
            } else {
                items(autoTransfers, key = { "acc_at_${it.id}" }) { rule ->
                    AutoTransferRuleCard(
                        rule = rule,
                        accountMap = accountMap,
                        profileMonthlyIncomeMinor = state.prefs.monthlyIncomeMinor,
                        onEdit = {
                            editingAutoSave = rule
                            showAutoSaveDialog = true
                        },
                        onTogglePause = { onSaveRecurring(rule.copy(paused = !rule.paused), true) },
                        onDelete = { onDeleteRecurring(rule.id) },
                    )
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(AccountType.SAVINGS) }
        var opening by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Account Name") }, singleLine = true)
                    OutlinedTextField(
                        value = opening,
                        onValueChange = { opening = it },
                        label = { Text("Opening Balance") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(AccountType.SAVINGS, AccountType.CASH, AccountType.UPI, AccountType.CREDIT_CARD, AccountType.WALLET, AccountType.INVESTMENT)) { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.replace("_", " ")) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveAccount(
                            AccountEntity(
                                name = name.trim(),
                                type = type,
                                currency = state.prefs.currency,
                                openingBalanceMinor = FinancialEngine.parseToMinorUnits(opening) ?: 0L,
                            )
                        )
                        showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }

    if (showAutoSaveDialog) {
        AutoTransferRuleDialog(
            accounts = state.accounts,
            currency = state.prefs.currency,
            profileMonthlyIncomeMinor = state.prefs.monthlyIncomeMinor,
            existing = editingAutoSave,
            onDismiss = {
                showAutoSaveDialog = false
                editingAutoSave = null
            },
            onSave = { rule, isEdit ->
                onSaveRecurring(rule, isEdit)
                showAutoSaveDialog = false
                editingAutoSave = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSave: (RecurringEntity, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    var showAutoSaveDialog by remember { mutableStateOf(false) }
    var editingAutoSave by remember { mutableStateOf<RecurringEntity?>(null) }
    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val autoTransfers = remember(state.recurring) { state.recurring.filter { it.isAutoTransfer } }
    val regularRules = remember(state.recurring) { state.recurring.filterNot { it.isAutoTransfer } }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Recurring & Auto-Save", onBack) {
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add recurring bill or income") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Salary Auto-Save Transfers", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        editingAutoSave = null
                        showAutoSaveDialog = true
                    }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Auto-Save")
                    }
                }
            }
            if (autoTransfers.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.SwapHoriz,
                        title = "No salary auto-save rules",
                        subtitle = "Schedule automatic transfers from your salary account to savings on payday.",
                        actionLabel = "Add Auto-Save",
                        onAction = {
                            editingAutoSave = null
                            showAutoSaveDialog = true
                        },
                    )
                }
            } else {
                items(autoTransfers, key = { "rec_at_${it.id}" }) { rule ->
                    AutoTransferRuleCard(
                        rule = rule,
                        accountMap = accountMap,
                        profileMonthlyIncomeMinor = state.prefs.monthlyIncomeMinor,
                        onEdit = {
                            editingAutoSave = rule
                            showAutoSaveDialog = true
                        },
                        onTogglePause = { onSave(rule.copy(paused = !rule.paused), true) },
                        onDelete = { onDelete(rule.id) },
                    )
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Bills, Subscriptions & Income", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { showAdd = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Bill")
                    }
                }
            }
            if (regularRules.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Repeat,
                        title = "No recurring bills or income",
                        subtitle = "Track rent, internet bills, subscriptions, EMIs, or monthly salary without duplicates.",
                        actionLabel = "Add Schedule",
                        onAction = { showAdd = true },
                    )
                }
            } else {
                items(regularRules, key = { it.id }) { rule ->
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${rule.frequency} • Next due ${FinancialEngine.formatDate(rule.nextDueEpochDay)}${if (rule.paused) " (Paused)" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(FinancialEngine.formatMoney(rule.amountMinor, rule.currency), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            IconButton(onClick = { onSave(rule.copy(paused = !rule.paused), true) }) {
                                Icon(if (rule.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = "Pause or resume")
                            }
                            IconButton(onClick = { onDelete(rule.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete recurring", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAutoSaveDialog) {
        AutoTransferRuleDialog(
            accounts = state.accounts,
            currency = state.prefs.currency,
            profileMonthlyIncomeMinor = state.prefs.monthlyIncomeMinor,
            existing = editingAutoSave,
            onDismiss = {
                showAutoSaveDialog = false
                editingAutoSave = null
            },
            onSave = { rule, isEdit ->
                onSave(rule, isEdit)
                showAutoSaveDialog = false
                editingAutoSave = null
            },
        )
    }

    if (showAdd) {
        var title by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var freq by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }
        var type by remember { mutableStateOf(TransactionType.EXPENSE) }
        var selectedEpochDay by remember { mutableStateOf(FinancialEngine.todayEpochDay()) }
        var showBillDatePicker by remember { mutableStateOf(false) }
        val formattedDate = remember(selectedEpochDay) {
            LocalDate.ofEpochDay(selectedEpochDay)
                .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
        }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Recurring Entry") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title (e.g., Internet Bill)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Due / Start Date", style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = { showBillDatePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recurring_date_picker_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = "Select due or start date",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(formattedDate, modifier = Modifier.weight(1f))
                        Text("Change", color = MaterialTheme.colorScheme.primary)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(TransactionType.EXPENSE, TransactionType.INCOME)) { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    showAdd = false
                                    editingAutoSave = null
                                    showAutoSaveDialog = true
                                },
                                label = { Text("Auto-Save Transfer") },
                                modifier = Modifier.testTag("switch_to_auto_save_chip"),
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(RecurrenceFrequency.DAILY, RecurrenceFrequency.WEEKLY, RecurrenceFrequency.MONTHLY, RecurrenceFrequency.QUARTERLY, RecurrenceFrequency.YEARLY)) { f ->
                            FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val minor = FinancialEngine.parseToMinorUnits(amountStr) ?: 0L
                    if (title.isNotBlank() && minor > 0L) {
                        val dayOfMonth = LocalDate.ofEpochDay(selectedEpochDay).dayOfMonth
                        onSave(
                            RecurringEntity(
                                title = title.trim(),
                                type = type,
                                amountMinor = minor,
                                currency = state.prefs.currency,
                                accountId = state.accounts.firstOrNull()?.id ?: "acc_upi_primary",
                                categoryId = if (type == TransactionType.INCOME) "cat_salary" else "cat_housing",
                                frequency = freq,
                                startEpochDay = selectedEpochDay,
                                nextDueEpochDay = selectedEpochDay,
                                scheduleDayOfMonth = if (freq == RecurrenceFrequency.MONTHLY) dayOfMonth else 0,
                            ),
                            false,
                        )
                        showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )

        if (showBillDatePicker) {
            val initialMillis = remember(selectedEpochDay) {
                LocalDate.ofEpochDay(selectedEpochDay)
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            }
            val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
            DatePickerDialog(
                onDismissRequest = { showBillDatePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { millis ->
                                selectedEpochDay = Instant.ofEpochMilli(millis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                                    .toEpochDay()
                            }
                            showBillDatePicker = false
                        },
                    ) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = { showBillDatePicker = false }) { Text("Cancel") }
                },
            ) {
                DatePicker(state = datePickerState)
            }
        }
    }
}

@Composable
fun GoalsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSaveGoal: (SavingsGoalEntity) -> Unit,
    onContribute: (String, Long) -> Unit,
    onDeleteGoal: (String) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    var contributeTarget by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    val extras = SpendWiseThemeExtras.colors

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Savings Goals", onBack) {
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add savings goal") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.goals.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Flag,
                        title = "Start a savings goal",
                        subtitle = "Create targets for an emergency fund, laptop, trip, or education and track milestones.",
                        actionLabel = "Create Goal",
                        onAction = { showAdd = true },
                    )
                }
            } else {
                items(state.goals, key = { it.id }) { goal ->
                    val pct = if (goal.targetAmountMinor > 0) (goal.savedAmountMinor.toFloat() / goal.targetAmountMinor.toFloat()).coerceIn(0f, 1f) else 0f
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(goal.name, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "${FinancialEngine.formatMoney(goal.savedAmountMinor, goal.currency)} of ${FinancialEngine.formatMoney(goal.targetAmountMinor, goal.currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDeleteGoal(goal.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete goal", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)),
                            color = extras.income,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${(pct * 100).toInt()}% • Target ${FinancialEngine.formatShortDate(goal.targetEpochDay)}", style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { contributeTarget = goal }) { Text("+ Contribute") }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var targetStr by remember { mutableStateOf("") }
        var savedStr by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Savings Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name") }, singleLine = true)
                    OutlinedTextField(value = targetStr, onValueChange = { targetStr = it }, label = { Text("Target Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = savedStr, onValueChange = { savedStr = it }, label = { Text("Already Saved") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val t = FinancialEngine.parseToMinorUnits(targetStr) ?: 0L
                    if (name.isNotBlank() && t > 0L) {
                        onSaveGoal(
                            SavingsGoalEntity(
                                name = name.trim(),
                                targetAmountMinor = t,
                                savedAmountMinor = FinancialEngine.parseToMinorUnits(savedStr) ?: 0L,
                                currency = state.prefs.currency,
                                targetEpochDay = LocalDate.now().plusMonths(6).toEpochDay(),
                            )
                        )
                        showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }

    contributeTarget?.let { g ->
        var amtStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { contributeTarget = null },
            title = { Text("Add to ${g.name}") },
            text = {
                OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Contribution Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    val minor = FinancialEngine.parseToMinorUnits(amtStr) ?: 0L
                    if (minor > 0L) {
                        onContribute(g.id, minor)
                        contributeTarget = null
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { contributeTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun DebtsAndEmiScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSaveDebt: (DebtEntity) -> Unit,
    onPayDebt: (String, Long) -> Unit,
    onDeleteDebt: (String) -> Unit,
) {
    var principalStr by remember { mutableStateOf("500000") }
    var rateStr by remember { mutableStateOf("9.5") }
    var monthsStr by remember { mutableStateOf("36") }
    val principalMinor = FinancialEngine.parseToMinorUnits(principalStr) ?: 0L
    val rateBps = ((rateStr.toDoubleOrNull() ?: 0.0) * 100).toInt()
    val months = monthsStr.toIntOrNull() ?: 12
    val emiResult = remember(principalMinor, rateBps, months) {
        FinancialEngine.calculateEmi(principalMinor, rateBps, months)
    }
    var showAddDebt by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Debts & EMI Calculator", onBack) {
            IconButton(onClick = { showAddDebt = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add loan") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                GlassCard {
                    Text("EMI Calculator", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = principalStr, onValueChange = { principalStr = it }, label = { Text("Loan Principal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = rateStr, onValueChange = { rateStr = it }, label = { Text("Interest % / yr") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = monthsStr, onValueChange = { monthsStr = it }, label = { Text("Months") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Monthly EMI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FinancialEngine.formatMoney(emiResult.emiMinor, state.prefs.currency), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Total Interest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FinancialEngine.formatMoney(emiResult.totalInterestMinor, state.prefs.currency), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            items(state.debts, key = { it.id }) { debt ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(debt.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Remaining ${FinancialEngine.formatMoney(debt.remainingMinor, debt.currency)} • EMI ${FinancialEngine.formatMoney(debt.emiMinor, debt.currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { onPayDebt(debt.id, debt.emiMinor.coerceAtLeast(10000L)) }) { Text("Pay EMI") }
                        IconButton(onClick = { onDeleteDebt(debt.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete loan") }
                    }
                }
            }
        }
    }

    if (showAddDebt) {
        var name by remember { mutableStateOf("") }
        var lender by remember { mutableStateOf("") }
        var amt by remember { mutableStateOf("") }
        var emi by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDebt = false },
            title = { Text("Track Loan / Debt") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Loan Name") }, singleLine = true)
                    OutlinedTextField(value = lender, onValueChange = { lender = it }, label = { Text("Lender (optional)") }, singleLine = true)
                    OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("Outstanding Balance") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = emi, onValueChange = { emi = it }, label = { Text("Monthly EMI") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = FinancialEngine.parseToMinorUnits(amt) ?: 0L
                    if (name.isNotBlank() && p > 0L) {
                        onSaveDebt(DebtEntity(name = name.trim(), lender = lender.trim(), principalMinor = p, remainingMinor = p, emiMinor = FinancialEngine.parseToMinorUnits(emi) ?: 0L, currency = state.prefs.currency))
                        showAddDebt = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDebt = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun CategoriesScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSave: (CategoryEntity) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Categories", onBack) {
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add category") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.categories, key = { it.id }) { cat ->
                GlassCard(cornerRadius = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(parseHexColor(cat.colorHex).copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(categoryIcon(cat.iconKey), contentDescription = null, tint = parseHexColor(cat.colorHex), modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${cat.type} • ${cat.subcategories.joinToString(", ").ifEmpty { "No subcategories" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (!cat.isDefault) {
                            IconButton(onClick = { onDelete(cat.id) }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete category") }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var subs by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(TransactionType.EXPENSE) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Custom Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = subs, onValueChange = { subs = it }, label = { Text("Subcategories (comma separated)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == TransactionType.EXPENSE, onClick = { type = TransactionType.EXPENSE }, label = { Text("Expense") })
                        FilterChip(selected = type == TransactionType.INCOME, onClick = { type = TransactionType.INCOME }, label = { Text("Income") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSave(CategoryEntity(name = name.trim(), type = type, subcategoriesCsv = subs.trim(), colorHex = "#3E8E7E"))
                        showAdd = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }
}
