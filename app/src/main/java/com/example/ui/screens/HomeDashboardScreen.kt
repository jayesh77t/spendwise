package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import com.example.domain.TimeRange
import com.example.ui.MainUiState
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.ComparisonBarPoint
import com.example.ui.components.DonutSlice
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.IncomeExpenseBarChart
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.TransactionRow
import com.example.ui.components.parseHexColor
import com.example.ui.theme.SpendWiseThemeExtras
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun HomeDashboardScreen(
    state: MainUiState,
    onSelectRange: (TimeRange) -> Unit,
    onToggleBalance: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenLedgerWithCategory: (String?) -> Unit,
    onOpenTransaction: (TransactionEntity) -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenRecurring: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = SpendWiseThemeExtras.colors
    val currency = state.prefs.currency
    val catMap = state.categories.associateBy { it.id }

    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

    val (rangeStart, rangeEnd) = FinancialEngine.rangeBounds(state.selectedRange)
    val categorySlices = state.transactions
        .filter { !it.isDeleted && it.type == TransactionType.EXPENSE && it.transactionEpochDay in rangeStart..rangeEnd }
        .groupBy { it.categoryId }
        .map { (catId, list) ->
            val cat = catMap[catId]
            DonutSlice(
                id = catId,
                label = cat?.name ?: "Other",
                valueMinor = list.sumOf { it.amountMinor },
                color = parseHexColor(cat?.colorHex ?: "#607C74"),
            )
        }
        .sortedByDescending { it.valueMinor }

    val monthlyBars = (5 downTo 0).map { offset ->
        val m = LocalDate.now().minusMonths(offset.toLong())
        val (ms, me) = FinancialEngine.rangeBounds(TimeRange.MONTH, m)
        val s = FinancialEngine.computeSummary(state.transactions, ms, me)
        ComparisonBarPoint(
            label = m.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() },
            incomeMinor = s.incomeMinor,
            expenseMinor = s.expenseMinor,
        )
    }

    val upcomingBills = state.recurring.filter { !it.paused && !it.isDeleted }.take(3)

    val animatedBalance by animateFloatAsState(
        targetValue = state.totalBalanceMinor.toFloat(),
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "balanceCountUp",
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$greeting, ${state.prefs.displayName}",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "Speak in English, हिन्दी, or मराठी",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SyncStatusPill(
                        syncState = state.syncState,
                        onClick = onOpenSync,
                        modifier = Modifier.testTag("dashboard_sync_pill"),
                    )
                    IconButton(onClick = onOpenNotifications, modifier = Modifier.testTag("notifications_button")) {
                        BadgedBox(
                            badge = {
                                if (state.unreadCount > 0) {
                                    Badge { Text(state.unreadCount.toString()) }
                                }
                            },
                        ) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Notifications")
                        }
                    }
                }
            }
        }

        // Apple-Inspired Hero Balance Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(extras.heroStart, extras.heroEnd)))
                    .padding(22.dp),
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "YOUR TOTAL BALANCE",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.onHeroMuted,
                        )
                        IconButton(onClick = onToggleBalance, modifier = Modifier.testTag("toggle_balance_button")) {
                            Icon(
                                if (state.prefs.hideBalance) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle balance visibility",
                                tint = extras.onHeroMuted,
                            )
                        }
                    }
                    Text(
                        text = if (state.prefs.hideBalance) "••••••"
                        else FinancialEngine.formatMoney(animatedBalance.toLong(), currency),
                        style = MaterialTheme.typography.displayLarge,
                        color = extras.onHero,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HeroMetricChip(
                            label = "Income",
                            value = if (state.prefs.hideBalance) "••••" else FinancialEngine.formatCompactMoney(state.summary.incomeMinor, currency),
                            icon = Icons.Outlined.ArrowDownward,
                            accent = Color(0xFF4ADE80),
                            modifier = Modifier.weight(1f),
                        )
                        HeroMetricChip(
                            label = "Expenses",
                            value = if (state.prefs.hideBalance) "••••" else FinancialEngine.formatCompactMoney(state.summary.expenseMinor, currency),
                            icon = Icons.Outlined.ArrowUpward,
                            accent = Color(0xFFFCA5A5),
                            modifier = Modifier.weight(1f),
                        )
                        HeroMetricChip(
                            label = "Savings",
                            value = String.format(java.util.Locale.ENGLISH, "%.0f%%", state.summary.savingsRatePercent.coerceAtLeast(0.0)),
                            icon = Icons.Outlined.ReceiptLong,
                            accent = extras.accentGlow,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Quick Actions (Signature Voice First!)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionPill(
                    icon = Icons.Outlined.Mic,
                    label = "Voice Entry",
                    highlighted = true,
                    onClick = onOpenVoice,
                    modifier = Modifier.weight(1.3f).testTag("home_voice_button"),
                )
                QuickActionPill(
                    icon = Icons.Outlined.Add,
                    label = "Add",
                    highlighted = false,
                    onClick = onOpenQuickAdd,
                    modifier = Modifier.weight(1f).testTag("home_add_button"),
                )
                QuickActionPill(
                    icon = Icons.Outlined.SwapHoriz,
                    label = "Transfer",
                    highlighted = false,
                    onClick = onOpenTransfer,
                    modifier = Modifier.weight(1f).testTag("home_transfer_button"),
                )
            }
        }

        // Time Range Selector
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TimeRange.entries) { range ->
                    FilterChip(
                        selected = state.selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = { Text(range.label) },
                    )
                }
            }
        }

        // Budget Progress Card
        if (state.budgetStatuses.isNotEmpty()) {
            item {
                GlassCard(onClick = onOpenBudgets) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Budget Pace", style = MaterialTheme.typography.titleLarge)
                        Text("View all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(12.dp))
                    state.budgetStatuses.take(3).forEachIndexed { idx, bs ->
                        val pct = (bs.percentUsed / 100.0).toFloat().coerceIn(0f, 1f)
                        val barColor = when {
                            bs.percentUsed >= 100.0 -> extras.expense
                            bs.percentUsed >= 75.0 -> extras.warning
                            else -> extras.income
                        }
                        if (idx > 0) Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(bs.budget.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${FinancialEngine.formatCompactMoney(bs.spentMinor, bs.budget.currency)} / ${FinancialEngine.formatCompactMoney(bs.budget.amountMinor, bs.budget.currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }
        }

        // Spending by Category Donut
        item {
            GlassCard {
                Text("Spending by Category", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tap any category to filter transactions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                if (categorySlices.isEmpty()) {
                    Text(
                        "No expenses recorded for this period yet. Try speaking an expense in English, Hindi, or Marathi!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    CategoryDonutChart(
                        slices = categorySlices,
                        currency = currency,
                        onSliceClick = { onOpenLedgerWithCategory(it) },
                    )
                }
            }
        }

        // Monthly Income vs Expense Comparison
        item {
            GlassCard {
                Text("Income vs Expenses", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Last 6 months • tap bars to inspect",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                IncomeExpenseBarChart(points = monthlyBars, currency = currency)
            }
        }

        // Upcoming Recurring Bills
        if (upcomingBills.isNotEmpty()) {
            item {
                GlassCard(onClick = onOpenRecurring) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Upcoming Bills", style = MaterialTheme.typography.titleLarge)
                        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(Modifier.height(10.dp))
                    upcomingBills.forEach { bill ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(bill.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Due ${FinancialEngine.formatDate(bill.nextDueEpochDay)} • ${bill.frequency}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                FinancialEngine.formatMoney(bill.amountMinor, bill.currency),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
            }
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Recent Transactions", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { onOpenLedgerWithCategory(null) }) {
                    Text("See all")
                }
            }
        }

        if (state.transactions.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Mic,
                    title = "Ready when you are",
                    subtitle = "Tap Voice Entry and say \"I spent 250 rupees on lunch using UPI\" or speak in Hindi or Marathi — saved cleanly in English.",
                    actionLabel = "Try Voice Entry",
                    onAction = onOpenVoice,
                )
            }
        } else {
            items(state.transactions.take(6), key = { it.id }) { tx ->
                TransactionRow(
                    tx = tx,
                    category = catMap[tx.categoryId],
                    onClick = { onOpenTransaction(tx) },
                )
            }
        }
    }
}

@Composable
private fun HeroMetricChip(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.10f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = if (highlighted) null else androidx.compose.foundation.BorderStroke(1.dp, SpendWiseThemeExtras.colors.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
        }
    }
}
