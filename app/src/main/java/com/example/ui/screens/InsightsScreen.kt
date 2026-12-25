package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.BudgetEntity
import com.example.data.local.BudgetPeriod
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
import com.example.ui.components.SpendingSparklineChart
import com.example.ui.components.parseHexColor
import com.example.ui.theme.SpendWiseThemeExtras
import java.time.LocalDate

@Composable
fun InsightsScreen(
    state: MainUiState,
    initialTab: Int = 0,
    onSelectRange: (TimeRange) -> Unit,
    onSaveBudget: (BudgetEntity) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onOpenCategoryInLedger: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = SpendWiseThemeExtras.colors
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var showBudgetDialog by remember { mutableStateOf(false) }

    val currency = state.prefs.currency
    val catMap = state.categories.associateBy { it.id }
    val (startDay, endDay) = FinancialEngine.rangeBounds(state.selectedRange)

    val expenseTxs = state.transactions.filter {
        !it.isDeleted && it.type == TransactionType.EXPENSE && it.transactionEpochDay in startDay..endDay
    }

    val categorySlices = expenseTxs.groupBy { it.categoryId }
        .map { (id, list) ->
            val cat = catMap[id]
            DonutSlice(id, cat?.name ?: "Other", list.sumOf { it.amountMinor }, parseHexColor(cat?.colorHex ?: "#607C74"))
        }.sortedByDescending { it.valueMinor }

    val paymentBreakdown = expenseTxs.groupBy { it.paymentMethod }
        .map { (pm, list) -> pm to list.sumOf { it.amountMinor } }
        .sortedByDescending { it.second }

    val merchantBreakdown = expenseTxs.filter { it.merchant.isNotBlank() }
        .groupBy { it.merchant }
        .map { (m, list) -> m to list.sumOf { it.amountMinor } }
        .sortedByDescending { it.second }
        .take(5)

    val last14Days = (13 downTo 0).map { offset ->
        val day = LocalDate.now().minusDays(offset.toLong()).toEpochDay()
        state.transactions.filter { !it.isDeleted && it.type == TransactionType.EXPENSE && it.transactionEpochDay == day }
            .sumOf { it.amountMinor }
    }

    val sixMonthBars = (5 downTo 0).map { offset ->
        val m = LocalDate.now().minusMonths(offset.toLong())
        val (ms, me) = FinancialEngine.rangeBounds(TimeRange.MONTH, m)
        val s = FinancialEngine.computeSummary(state.transactions, ms, me)
        ComparisonBarPoint(
            label = m.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() },
            incomeMinor = s.incomeMinor,
            expenseMinor = s.expenseMinor,
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Insights", style = MaterialTheme.typography.displayMedium)
                AnimatedVisibility(
                    visible = selectedTab == 0,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140)),
                ) {
                    IconButton(onClick = { showBudgetDialog = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add budget")
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Budgets", "Analytics").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(idx, 2),
                    ) { Text(label) }
                }
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 * dir } +
                    fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 5 * dir } +
                        fadeOut(tween(160)))
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "insights_tab_transition",
        ) { activeTab ->
            if (activeTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (state.budgetStatuses.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Outlined.PieChart,
                                title = "No budgets yet",
                                subtitle = "Set a monthly, weekly, daily, or category spending limit with customizable 50/75/90/100% alert thresholds.",
                                actionLabel = "Create Budget",
                                onAction = { showBudgetDialog = true },
                            )
                        }
                    } else {
                        items(state.budgetStatuses, key = { it.budget.id }) { bs ->
                            val ratio = (bs.percentUsed / 100.0).toFloat().coerceIn(0f, 1f)
                            val color = when {
                                bs.isOverBudget -> extras.expense
                                bs.percentUsed >= 75.0 -> extras.warning
                                else -> extras.income
                            }
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bs.budget.name, style = MaterialTheme.typography.titleLarge)
                                        Text(
                                            "${bs.budget.period} • ${bs.paceLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = color,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteBudget(bs.budget.id) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete budget", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${FinancialEngine.formatMoney(bs.spentMinor, bs.budget.currency)} spent",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        String.format(java.util.Locale.ENGLISH, "%.1f%%", bs.percentUsed),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = color,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                                    color = color,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        if (bs.remainingMinor >= 0) "${FinancialEngine.formatMoney(bs.remainingMinor, bs.budget.currency)} left"
                                        else "${FinancialEngine.formatMoney(-bs.remainingMinor, bs.budget.currency)} over limit",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (bs.remainingMinor >= 0) MaterialTheme.colorScheme.onSurfaceVariant else extras.expense,
                                    )
                                    Text(
                                        "Limit ${FinancialEngine.formatMoney(bs.budget.amountMinor, bs.budget.currency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (bs.exceededThresholds.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                                        Text(
                                            "Reached ${bs.exceededThresholds.joinToString("%, ")}% threshold",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = color,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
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

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            GlassCard(modifier = Modifier.weight(1f)) {
                                Text("Avg Daily Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(FinancialEngine.formatCompactMoney(state.summary.avgDailySpendMinor, currency), style = MaterialTheme.typography.headlineMedium)
                            }
                            GlassCard(modifier = Modifier.weight(1f)) {
                                Text("Savings Rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    String.format(java.util.Locale.ENGLISH, "%.1f%%", state.summary.savingsRatePercent),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = if (state.summary.savingsRatePercent >= 0) extras.income else extras.expense,
                                )
                            }
                        }
                    }

                    item {
                        GlassCard {
                            Text("14-Day Spending Trend", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(10.dp))
                            SpendingSparklineChart(valuesMinor = last14Days, lineColor = extras.expense)
                        }
                    }

                    item {
                        GlassCard {
                            Text("Income vs Expense (6 Months)", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(12.dp))
                            IncomeExpenseBarChart(points = sixMonthBars, currency = currency)
                        }
                    }

                    item {
                        GlassCard {
                            Text("Category Breakdown", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(14.dp))
                            if (categorySlices.isEmpty()) {
                                Text("No expense data in this range.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                CategoryDonutChart(slices = categorySlices, currency = currency, onSliceClick = onOpenCategoryInLedger)
                            }
                        }
                    }

                    item {
                        GlassCard {
                            Text("Highlights", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(10.dp))
                            state.summary.highestSpendDay?.let { (day, amt) ->
                                HighlightRow("Highest spending day", "${FinancialEngine.formatShortDate(day)} • ${FinancialEngine.formatMoney(amt, currency)}")
                            }
                            state.summary.lowestSpendDay?.let { (day, amt) ->
                                HighlightRow("Lowest spending day", "${FinancialEngine.formatShortDate(day)} • ${FinancialEngine.formatMoney(amt, currency)}")
                            }
                            state.summary.largestExpense?.let { tx ->
                                HighlightRow("Largest expense", "${tx.description} • ${FinancialEngine.formatMoney(tx.amountMinor, tx.currency)}")
                            }
                            HighlightRow("Total net worth (assets − debts)", FinancialEngine.formatMoney(state.totalBalanceMinor - state.debts.sumOf { it.remainingMinor }, currency))
                        }
                    }

                    if (paymentBreakdown.isNotEmpty()) {
                        item {
                            GlassCard {
                                Text("Payment Methods", style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.height(10.dp))
                                val maxPm = paymentBreakdown.first().second.coerceAtLeast(1L)
                                paymentBreakdown.forEach { (pm, amt) ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(pm, style = MaterialTheme.typography.bodyMedium)
                                        Text(FinancialEngine.formatMoney(amt, currency), style = MaterialTheme.typography.titleSmall)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (amt.toFloat() / maxPm.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    )
                                }
                            }
                        }
                    }

                    if (merchantBreakdown.isNotEmpty()) {
                        item {
                            GlassCard {
                                Text("Top Merchants", style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.height(10.dp))
                                merchantBreakdown.forEach { (m, amt) ->
                                    HighlightRow(m, FinancialEngine.formatMoney(amt, currency))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBudgetDialog) {
        var name by remember { mutableStateOf("Monthly Budget") }
        var limitStr by remember { mutableStateOf("") }
        var period by remember { mutableStateOf(BudgetPeriod.MONTHLY) }
        var catId by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Create Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Budget Name") }, singleLine = true)
                    OutlinedTextField(
                        value = limitStr,
                        onValueChange = { limitStr = it },
                        label = { Text("Spending Limit") },
                        prefix = { Text(FinancialEngine.currencySymbol(currency)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                    Text("Period", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(BudgetPeriod.DAILY, BudgetPeriod.WEEKLY, BudgetPeriod.MONTHLY, BudgetPeriod.YEARLY)) { p ->
                            FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p) })
                        }
                    }
                    Text("Category (optional)", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = catId.isEmpty(), onClick = { catId = "" }, label = { Text("All") }) }
                        items(state.categories.filter { it.type == TransactionType.EXPENSE }) { cat ->
                            FilterChip(selected = catId == cat.id, onClick = { catId = cat.id }, label = { Text(cat.name) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val minor = FinancialEngine.parseToMinorUnits(limitStr) ?: 0L
                    if (minor > 0L) {
                        onSaveBudget(
                            BudgetEntity(
                                name = name.ifBlank { "Budget" },
                                amountMinor = minor,
                                currency = currency,
                                categoryId = catId,
                                period = period,
                                startEpochDay = FinancialEngine.todayEpochDay(),
                            )
                        )
                        showBudgetDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showBudgetDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HighlightRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
    }
}
