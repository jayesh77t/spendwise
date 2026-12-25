package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleAuthHelper
import com.example.data.local.DefaultCatalog
import com.example.data.local.SpokenLang
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import com.example.export.PdfReportGenerator
import com.example.export.ReportPeriod
import com.example.ui.ImportPreviewState
import com.example.ui.MainUiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.SpendWiseThemeExtras
import com.example.ui.theme.ThemeMode
import com.example.voice.OfflineVoiceParser
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(state: MainUiState, onBack: () -> Unit) {
    val extras = SpendWiseThemeExtras.colors
    val currentMonth = YearMonth.now()
    val daysInMonth = (1..currentMonth.lengthOfMonth()).map { currentMonth.atDay(it) }
    var selectedDay by remember { mutableStateOf(LocalDate.now()) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Calendar • ${currentMonth.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${currentMonth.year}", onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.height(270.dp),
            ) {
                items(daysInMonth) { date ->
                    val epochDay = date.toEpochDay()
                    val txsForDay = state.transactions.filter { it.transactionEpochDay == epochDay }
                    val hasExpense = txsForDay.any { it.type == TransactionType.EXPENSE }
                    val hasIncome = txsForDay.any { it.type == TransactionType.INCOME || it.type == TransactionType.REFUND }
                    val hasBill = state.recurring.any { !it.paused && it.nextDueEpochDay == epochDay }
                    val isSelected = date == selectedDay
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                            .clickable { selectedDay = date },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (hasIncome || hasExpense || hasBill) {
                                Spacer(Modifier.height(2.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (hasIncome) {
                                        CalendarDot(extras.income)
                                    }
                                    if (hasExpense) {
                                        CalendarDot(extras.expense)
                                    }
                                    if (hasBill) {
                                        CalendarDot(extras.warning)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact color legend
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CalendarLegendItem(color = extras.income, label = "Income")
                CalendarLegendItem(color = extras.expense, label = "Spent")
                CalendarLegendItem(color = extras.warning, label = "Bill Due")
            }

            GlassCard(
                modifier = Modifier.animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
            ) {
                AnimatedContent(
                    targetState = selectedDay,
                    transitionSpec = {
                        val dir = if (targetState.isAfter(initialState)) 1 else -1
                        (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 * dir } +
                            fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 8 * dir } +
                                fadeOut(tween(140)))
                    },
                    label = "calendar_day_transition",
                ) { activeDay ->
                    val activeTxs = state.transactions.filter { it.transactionEpochDay == activeDay.toEpochDay() }
                    val activeBills = state.recurring.filter { !it.paused && it.nextDueEpochDay == activeDay.toEpochDay() }
                    val activeIncome = activeTxs
                        .filter { it.type == TransactionType.INCOME || it.type == TransactionType.REFUND }
                        .sumOf { it.amountMinor }
                    val activeExpense = activeTxs
                        .filter { it.type == TransactionType.EXPENSE }
                        .sumOf { it.amountMinor }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(FinancialEngine.formatDate(activeDay.toEpochDay()), style = MaterialTheme.typography.titleLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (activeIncome > 0L) {
                                    DayTotalPill(
                                        text = "+${FinancialEngine.formatMoney(activeIncome, state.prefs.currency)}",
                                        color = extras.income,
                                    )
                                }
                                if (activeExpense > 0L) {
                                    DayTotalPill(
                                        text = "-${FinancialEngine.formatMoney(activeExpense, state.prefs.currency)}",
                                        color = extras.expense,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (activeTxs.isEmpty() && activeBills.isEmpty()) {
                            Text(
                                "No transactions or bills scheduled on this day.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            activeTxs.forEach { tx ->
                                val isIncome = tx.type == TransactionType.INCOME || tx.type == TransactionType.REFUND
                                val isExpense = tx.type == TransactionType.EXPENSE
                                val isTransfer = tx.type == TransactionType.TRANSFER
                                val amountColor = when {
                                    isIncome -> extras.income
                                    isExpense -> extras.expense
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val prefix = when {
                                    isIncome -> "+"
                                    isExpense -> "-"
                                    isTransfer -> "⇄ "
                                    else -> ""
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(amountColor),
                                        )
                                        Text(tx.description, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Text(
                                        "$prefix${FinancialEngine.formatMoney(tx.amountMinor, tx.currency)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = amountColor,
                                    )
                                }
                            }
                            activeBills.forEach { b ->
                                val isAutoSave = b.isAutoTransfer
                                val itemColor = if (isAutoSave) extras.income else extras.warning
                                val displayAmount = if (isAutoSave) {
                                    FinancialEngine.resolveAutoTransferAmountMinor(b, state.prefs.monthlyIncomeMinor)
                                } else b.amountMinor
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(itemColor),
                                        )
                                        Text(
                                            if (isAutoSave) "Auto-Save: ${b.title}" else "Due: ${b.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = itemColor,
                                        )
                                    }
                                    Text(
                                        FinancialEngine.formatMoney(displayAmount, b.currency),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = itemColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDot(color: Color) {
    Box(
        modifier = Modifier
            .size(5.dp)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun CalendarLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DayTotalPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun ReportsScreen(
    state: MainUiState,
    importPreview: ImportPreviewState,
    onBack: () -> Unit,
    onExport: (android.net.Uri, String, ReportPeriod) -> Unit,
    onPreviewImport: (android.net.Uri) -> Unit,
    onConfirmImport: (Boolean) -> Unit,
    onDismissImport: () -> Unit,
) {
    val extras = SpendWiseThemeExtras.colors
    var selectedPeriod by remember { mutableStateOf(ReportPeriod.MONTH) }
    val currency = state.prefs.currency
    val catMap = remember(state.categories) { state.categories.associateBy { it.id } }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) onExport(uri, "PDF", selectedPeriod)
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) onExport(uri, "CSV", selectedPeriod)
    }
    val xlsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.ms-excel")) { uri ->
        if (uri != null) onExport(uri, "XLS", selectedPeriod)
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) onExport(uri, "JSON", selectedPeriod)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPreviewImport(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Reports, Exports & Import", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard(
                    modifier = Modifier.animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text("Executive PDF Report", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Choose a period to analyze where money goes and where you save.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ReportPeriod.entries) { period ->
                            FilterChip(
                                selected = selectedPeriod == period,
                                onClick = { selectedPeriod = period },
                                label = { Text(period.label) },
                                modifier = Modifier.testTag("report_period_${period.name.lowercase()}"),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AnimatedContent(
                            targetState = selectedPeriod,
                            transitionSpec = {
                                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 * dir } +
                                    fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { -it / 8 * dir } +
                                        fadeOut(tween(130)))
                            },
                            label = "report_preview_transition",
                        ) { activePeriod ->
                            val (activeStart, activeEnd) = PdfReportGenerator.periodBounds(activePeriod)
                            val activeTxs = state.transactions.filter {
                                !it.isDeleted && it.transactionEpochDay in activeStart..activeEnd
                            }
                            val activeSummary = FinancialEngine.computeSummary(state.transactions, activeStart, activeEnd)
                            val activeTopCategory = activeTxs
                                .filter { it.type == TransactionType.EXPENSE }
                                .groupBy { it.categoryId }
                                .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
                                .maxByOrNull { it.value }
                                ?.let { (catId, total) -> (catMap[catId]?.name ?: "Other") to total }

                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${activePeriod.label} Preview",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        "${activeTxs.size} transaction(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PreviewMetric(
                                        label = "Income",
                                        value = "+${FinancialEngine.formatCompactMoney(activeSummary.incomeMinor, currency)}",
                                        color = extras.income,
                                        modifier = Modifier.weight(1f),
                                    )
                                    PreviewMetric(
                                        label = "Spent",
                                        value = "-${FinancialEngine.formatCompactMoney(activeSummary.expenseMinor, currency)}",
                                        color = extras.expense,
                                        modifier = Modifier.weight(1f),
                                    )
                                    PreviewMetric(
                                        label = "Savings",
                                        value = String.format(java.util.Locale.ENGLISH, "%.0f%%", activeSummary.savingsRatePercent),
                                        color = if (activeSummary.savingsMinor >= 0L) extras.income else extras.expense,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Net: ${if (activeSummary.savingsMinor >= 0L) "+" else "-"}${FinancialEngine.formatMoney(kotlin.math.abs(activeSummary.savingsMinor), currency)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (activeSummary.savingsMinor >= 0L) extras.income else extras.expense,
                                    )
                                    activeTopCategory?.let { (name, amt) ->
                                        Text(
                                            "Top: $name (${FinancialEngine.formatCompactMoney(amt, currency)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Includes KPI summary, executive highlights, top spending chart, payment split, account balances, budgets, goals, debts, and complete English ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { pdfLauncher.launch("SpendWise_${selectedPeriod.name}_Report_${LocalDate.now()}.pdf") },
                        modifier = Modifier.fillMaxWidth().testTag("export_pdf_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export ${selectedPeriod.label} PDF")
                    }
                }
            }
            item {
                GlassCard {
                    Text("Spreadsheet & Full Backup", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text("${state.transactions.size} total transactions ready to export in English via Storage Access Framework.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { csvLauncher.launch("SpendWise_Ledger_${LocalDate.now()}.csv") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Text("CSV")
                        }
                        OutlinedButton(onClick = { xlsLauncher.launch("SpendWise_Ledger_${LocalDate.now()}.xls") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Text("Excel (.xls)")
                        }
                        OutlinedButton(onClick = { jsonLauncher.launch("SpendWise_Backup_${LocalDate.now()}.json") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Text("JSON")
                        }
                    }
                }
            }
            item {
                GlassCard {
                    Text("Import CSV or JSON Backup", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text("SpendWise previews all imported entries and detects duplicates before committing anything.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/json", "*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Select File to Preview")
                    }
                }
            }
        }
    }

    if (importPreview.isVisible) {
        AlertDialog(
            onDismissRequest = onDismissImport,
            title = { Text("Preview Import") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Found ${importPreview.candidates.size} valid transaction(s).")
                    if (importPreview.duplicateCount > 0) {
                        Text("${importPreview.duplicateCount} possible duplicate(s) detected.", color = SpendWiseThemeExtras.colors.warning)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onConfirmImport(true) }) { Text("Import (Skip Dupes)") }
            },
            dismissButton = {
                TextButton(onClick = onDismissImport) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PreviewMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}

@Composable
fun VoicePacksScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onDownload: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var testPhrase by remember { mutableStateOf("मी आज भाजीसाठी UPI ने १८० रुपये दिले") }
    var preview by remember { mutableStateOf<com.example.voice.VoiceParseResult?>(null) }

    LaunchedEffect(testPhrase, state.categories) {
        val currentPhrase = testPhrase
        val currentCats = state.categories
        preview = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            OfflineVoiceParser.parse(currentPhrase, SpokenLang.AUTO, categories = currentCats)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Offline Voice & Translation", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard {
                    Text("ML Kit On-Device Packs", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(state.modelState.statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(14.dp))
                    ModelRow(
                        label = "Hindi (हिन्दी → English)",
                        downloaded = state.modelState.hindiDownloaded,
                        downloading = state.modelState.isDownloadingHindi,
                        onDownload = { onDownload(SpokenLang.HINDI) },
                        onDelete = { onDelete(SpokenLang.HINDI) },
                    )
                    Spacer(Modifier.height(10.dp))
                    ModelRow(
                        label = "Marathi (मराठी → English)",
                        downloaded = state.modelState.marathiDownloaded,
                        downloading = state.modelState.isDownloadingMarathi,
                        onDownload = { onDownload(SpokenLang.MARATHI) },
                        onDelete = { onDelete(SpokenLang.MARATHI) },
                    )
                }
            }
            item {
                GlassCard {
                    Text("Test Offline Translator", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = testPhrase,
                        onValueChange = { testPhrase = it },
                        label = { Text("Hindi / Marathi / Hinglish / EN") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    val res = preview
                    if (res != null) {
                        Text("Detected: ${res.detectedLanguage.uppercase()} • Source: ${res.translationSource}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text("English: \"${res.translatedEnglish}\"", style = MaterialTheme.typography.bodyMedium)
                        res.drafts.firstOrNull()?.let { d ->
                            Text(
                                "Parsed: ${d.description} • ${FinancialEngine.formatMoney(d.amountMinor, d.currency)} • ${d.categoryName} • ${d.paymentMethod}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    } else {
                        Text("Parsing preview…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelRow(
    label: String,
    downloaded: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(if (downloaded) "Installed offline (~30 MB)" else "Using built-in dictionary", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            downloading -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            downloaded -> IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "Remove pack") }
            else -> IconButton(onClick = onDownload) { Icon(Icons.Outlined.CloudDownload, contentDescription = "Download pack") }
        }
    }
}

@Composable
fun NotificationsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onUpdatePrefs: (Boolean, Boolean, Boolean, Int, Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Notifications", onBack) {
            IconButton(onClick = onMarkAllRead) { Icon(Icons.Outlined.DoneAll, contentDescription = "Mark all read") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard {
                    Text("Alert Preferences", style = MaterialTheme.typography.titleMedium)
                    PrefToggle("Budget threshold alerts", state.prefs.budgetAlertsEnabled) {
                        onUpdatePrefs(it, state.prefs.billRemindersEnabled, state.prefs.unusualSpendAlertsEnabled, state.prefs.quietHoursStart, state.prefs.quietHoursEnd)
                    }
                    PrefToggle("Recurring bill reminders", state.prefs.billRemindersEnabled) {
                        onUpdatePrefs(state.prefs.budgetAlertsEnabled, it, state.prefs.unusualSpendAlertsEnabled, state.prefs.quietHoursStart, state.prefs.quietHoursEnd)
                    }
                    PrefToggle("Unusual spending alerts", state.prefs.unusualSpendAlertsEnabled) {
                        onUpdatePrefs(state.prefs.budgetAlertsEnabled, state.prefs.billRemindersEnabled, it, state.prefs.quietHoursStart, state.prefs.quietHoursEnd)
                    }
                }
            }
            items(state.notifications, key = { it.id }) { n ->
                GlassCard(cornerRadius = 16.dp) {
                    Text(n.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (n.isRead) FontWeight.Normal else FontWeight.Bold))
                    Text(n.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PrefToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SettingsScreen(
    state: MainUiState,
    isBusy: Boolean,
    onBack: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onCurrency: (String) -> Unit,
    onDisplayName: (String) -> Unit,
    onSaveTranscript: (Boolean) -> Unit,
    onGoogleSignIn: () -> Unit,
    onEmailLogin: (String, String) -> Unit,
    onEmailRegister: (String, String, String) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val extras = SpendWiseThemeExtras.colors
    val isSignedIn = state.prefs.authMode == "GOOGLE" || state.prefs.authMode == "EMAIL"
    val isApiConfigured = state.syncState.isApiConfigured
    var nameDraft by remember(state.prefs.displayName) { mutableStateOf(state.prefs.displayName) }
    var showEmailDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(isSignedIn) {
        if (isSignedIn) showEmailDialog = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Profile & Settings", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard {
                    Text("Profile", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onDisplayName(nameDraft) }, shape = RoundedCornerShape(14.dp)) { Text("Update Name") }
                }
            }
            item {
                GlassCard {
                    Text("Appearance", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.prefs.themeMode == mode,
                                onClick = { onThemeMode(mode) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Default Currency", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DefaultCatalog.currencies.take(4).forEach { (code, _) ->
                            FilterChip(selected = state.prefs.currency == code, onClick = { onCurrency(code) }, label = { Text(code) })
                        }
                    }
                }
            }
            item {
                GlassCard {
                    PrefToggle("Keep original Hindi/Marathi transcript reference", state.prefs.saveOriginalTranscript, onSaveTranscript)
                    Text(
                        "Saved transaction descriptions and categories are always normalized in English.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                GlassCard(
                    modifier = Modifier.animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
                ) {
                    Text("Account & Cloud Sync", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (isSignedIn) extras.income else MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                        Text(
                            text = when (state.prefs.authMode) {
                                "GOOGLE" -> "Signed in with Google"
                                "EMAIL" -> "Signed in with Email"
                                else -> "Offline local mode"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isSignedIn) extras.income else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (isSignedIn) {
                        if (state.prefs.email.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                state.prefs.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.fillMaxWidth().testTag("settings_sign_out_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign Out")
                        }
                    } else {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Sign in anytime to back up and sync across devices with MongoDB Atlas. Your local vault stays safe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onGoogleSignIn,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_google_login_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text("Sign in with Google")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showEmailDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_email_login_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign in or Register with Email")
                        }
                        if (!isApiConfigured || !GoogleAuthHelper.isGoogleClientConfigured()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (!isApiConfigured) {
                                    "Set MONGODB_API_BASE_URL in AI Studio Secrets after deploying backend/ to enable cloud sign-in."
                                } else {
                                    "Email sign-in is ready! Add GOOGLE_WEB_CLIENT_ID in Secrets if you also want Google Sign-In."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                GlassCard {
                    Text("Danger Zone", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text("Delete Account & All Data")
                    }
                }
            }
        }
    }

    if (showEmailDialog) {
        EmailAuthDialog(
            isBusy = isBusy,
            isApiConfigured = isApiConfigured,
            onDismiss = { showEmailDialog = false },
            onLogin = onEmailLogin,
            onRegister = onEmailRegister,
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete all SpendWise data?") },
            text = { Text("This removes your local vault and requests permanent deletion from your connected MongoDB Atlas account. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete Everything") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
