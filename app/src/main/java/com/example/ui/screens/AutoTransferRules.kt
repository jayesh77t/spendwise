package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringEntity
import com.example.data.local.TransactionType
import com.example.data.local.TransferAmountMode
import com.example.domain.FinancialEngine
import com.example.ui.components.GlassCard
import com.example.ui.theme.SpendWiseThemeExtras
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AutoTransferRuleCard(
    rule: RecurringEntity,
    accountMap: Map<String, AccountEntity>,
    profileMonthlyIncomeMinor: Long,
    onEdit: () -> Unit,
    onTogglePause: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = SpendWiseThemeExtras.colors
    val fromName = accountMap[rule.accountId]?.name ?: "Source Account"
    val toName = accountMap[rule.toAccountId]?.name ?: "Savings Account"
    val resolvedMinor = FinancialEngine.resolveAutoTransferAmountMinor(rule, profileMonthlyIncomeMinor)
    val dayLabel = if (rule.scheduleDayOfMonth in 1..31) "Day ${rule.scheduleDayOfMonth}" else "Monthly"
    val amountLabel = if (resolvedMinor > 0L) {
        FinancialEngine.formatMoney(resolvedMinor, rule.currency)
    } else {
        "Set salary"
    }

    GlassCard(onClick = onEdit, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(extras.income.copy(alpha = if (rule.paused) 0.08f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Savings,
                    contentDescription = null,
                    tint = if (rule.paused) MaterialTheme.colorScheme.onSurfaceVariant else extras.income,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    rule.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (rule.paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        fromName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = "to",
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        toName,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (rule.paused) MaterialTheme.colorScheme.onSurfaceVariant else extras.income,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "$dayLabel • Next: ${FinancialEngine.formatShortDate(rule.nextDueEpochDay)}${if (rule.paused) " • Paused" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    amountLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (rule.paused) MaterialTheme.colorScheme.onSurfaceVariant else extras.income,
                )
                if (rule.amountMode == TransferAmountMode.PERCENT_SALARY && rule.percentageBps > 0) {
                    Text(
                        "${FinancialEngine.formatBpsPercent(rule.percentageBps)} salary",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier.testTag("auto_save_pause_${rule.id}"),
            ) {
                Icon(
                    if (rule.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    contentDescription = if (rule.paused) "Resume auto-save" else "Pause auto-save",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("auto_save_delete_${rule.id}"),
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "Delete auto-save rule",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoTransferRuleDialog(
    accounts: List<AccountEntity>,
    currency: String,
    profileMonthlyIncomeMinor: Long,
    existing: RecurringEntity? = null,
    onDismiss: () -> Unit,
    onSave: (RecurringEntity, Boolean) -> Unit,
) {
    val activeAccounts = remember(accounts) { accounts.filter { !it.isDeleted && !it.archived } }
    val extras = SpendWiseThemeExtras.colors

    val defaultFromId = existing?.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
        ?: activeAccounts.firstOrNull { it.type != AccountType.CREDIT_CARD }?.id
        ?: activeAccounts.firstOrNull()?.id.orEmpty()

    val defaultToId = existing?.toAccountId?.takeIf { id -> activeAccounts.any { it.id == id } }
        ?: activeAccounts.firstOrNull { it.id != defaultFromId && it.type == AccountType.SAVINGS }?.id
        ?: activeAccounts.firstOrNull { it.id != defaultFromId }?.id.orEmpty()

    var title by remember { mutableStateOf(existing?.title ?: "Salary Auto-Save") }
    var fromAccountId by remember { mutableStateOf(defaultFromId) }
    var toAccountId by remember { mutableStateOf(defaultToId) }
    var amountMode by remember { mutableStateOf(existing?.amountMode ?: TransferAmountMode.FIXED) }
    var fixedAmountStr by remember {
        mutableStateOf(
            if (existing != null && existing.amountMode == TransferAmountMode.FIXED && existing.amountMinor > 0L) {
                (existing.amountMinor / 100.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
            } else "",
        )
    }
    var percentStr by remember {
        mutableStateOf(
            if (existing != null && existing.percentageBps > 0) {
                (existing.percentageBps / 100.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
            } else "20",
        )
    }
    var customSalaryStr by remember {
        mutableStateOf(
            if (existing != null && existing.salaryBasisMinor > 0L) {
                (existing.salaryBasisMinor / 100.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
            } else "",
        )
    }
    var salaryDayStr by remember {
        mutableStateOf(
            (existing?.scheduleDayOfMonth?.takeIf { it in 1..31 } ?: 1).toString(),
        )
    }
    var customStartEpochDay by remember {
        mutableStateOf<Long?>(existing?.nextDueEpochDay?.takeIf { it > 0L })
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedDay = salaryDayStr.toIntOrNull()?.takeIf { it in 1..31 }
    val nextDueEpochDay = customStartEpochDay ?: parsedDay?.let { FinancialEngine.firstDueEpochDayForDayOfMonth(it) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH) }
    val selectedDateLabel = nextDueEpochDay?.let { LocalDate.ofEpochDay(it).format(dateFormatter) } ?: "Choose date"
    val parsedFixedMinor = FinancialEngine.parseToMinorUnits(fixedAmountStr) ?: 0L
    val parsedBps = FinancialEngine.parsePercentToBps(percentStr) ?: 0
    val parsedSalaryOverrideMinor = FinancialEngine.parseToMinorUnits(customSalaryStr) ?: 0L
    val effectiveSalaryMinor = if (parsedSalaryOverrideMinor > 0L) parsedSalaryOverrideMinor else profileMonthlyIncomeMinor

    val previewMinor = if (amountMode == TransferAmountMode.PERCENT_SALARY) {
        if (effectiveSalaryMinor > 0L && parsedBps > 0) {
            ((effectiveSalaryMinor * parsedBps.toLong()) + 5_000L) / 10_000L
        } else 0L
    } else parsedFixedMinor

    val sameAccount = fromAccountId.isNotEmpty() && fromAccountId == toAccountId
    val canSave = activeAccounts.size >= 2 &&
        title.isNotBlank() &&
        fromAccountId.isNotEmpty() &&
        toAccountId.isNotEmpty() &&
        !sameAccount &&
        parsedDay != null &&
        previewMinor > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "New Salary Auto-Save" else "Edit Auto-Save Rule")
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(animationSpec = tween(200, easing = FastOutSlowInEasing)),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (activeAccounts.size < 2) {
                    Text(
                        "Add at least two accounts (for example, your Salary Bank and Savings Account) to set up automatic transfers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Rule Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("auto_save_title_input"),
                )

                Text("Salary Date (Monthly Payday)", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("auto_save_date_picker_button"),
                ) {
                    Icon(
                        Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$selectedDateLabel${parsedDay?.let { " (Day $it)" } ?: ""}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(1, 5, 10, 15, 25, 28, 30, 31)) { d ->
                        FilterChip(
                            selected = parsedDay == d,
                            onClick = {
                                salaryDayStr = d.toString()
                                customStartEpochDay = FinancialEngine.firstDueEpochDayForDayOfMonth(d)
                            },
                            label = { Text("Day $d") },
                        )
                    }
                }

                Text("From Account (Source)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(activeAccounts, key = { "from_${it.id}" }) { acc ->
                        FilterChip(
                            selected = fromAccountId == acc.id,
                            onClick = { fromAccountId = acc.id },
                            label = { Text(acc.name) },
                        )
                    }
                }

                Text("To Account (Savings)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(activeAccounts, key = { "to_${it.id}" }) { acc ->
                        FilterChip(
                            selected = toAccountId == acc.id,
                            onClick = { toAccountId = acc.id },
                            label = { Text(acc.name) },
                        )
                    }
                }
                if (sameAccount) {
                    Text(
                        "Source and destination accounts must be different.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Text("Transfer Amount Type", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = amountMode == TransferAmountMode.FIXED,
                        onClick = { amountMode = TransferAmountMode.FIXED },
                        label = { Text("Fixed Amount") },
                        modifier = Modifier.testTag("auto_save_mode_fixed"),
                    )
                    FilterChip(
                        selected = amountMode == TransferAmountMode.PERCENT_SALARY,
                        onClick = { amountMode = TransferAmountMode.PERCENT_SALARY },
                        label = { Text("% of Salary") },
                        modifier = Modifier.testTag("auto_save_mode_percent"),
                    )
                }

                if (amountMode == TransferAmountMode.FIXED) {
                    OutlinedTextField(
                        value = fixedAmountStr,
                        onValueChange = { fixedAmountStr = it },
                        label = { Text("Amount (e.g., 30000 or 50000)") },
                        prefix = { Text(FinancialEngine.currencySymbol(currency)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("auto_save_amount_input"),
                    )
                } else {
                    OutlinedTextField(
                        value = percentStr,
                        onValueChange = { percentStr = it },
                        label = { Text("Percentage of Salary (1–100%)") },
                        suffix = { Text("%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("auto_save_percent_input"),
                    )
                    OutlinedTextField(
                        value = customSalaryStr,
                        onValueChange = { customSalaryStr = it },
                        label = {
                            Text(
                                if (profileMonthlyIncomeMinor > 0L) {
                                    "Monthly Salary (optional override)"
                                } else {
                                    "Monthly Salary Amount"
                                }
                            )
                        },
                        placeholder = {
                            if (profileMonthlyIncomeMinor > 0L) {
                                Text(FinancialEngine.formatMoney(profileMonthlyIncomeMinor, currency))
                            }
                        },
                        prefix = { Text(FinancialEngine.currencySymbol(currency)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("auto_save_salary_input"),
                    )
                }

                if (nextDueEpochDay != null && previewMinor > 0L) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.income.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Auto-transfers ${FinancialEngine.formatMoney(previewMinor, currency)} / month",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = extras.income,
                            )
                            Text(
                                "Next run: ${FinancialEngine.formatDate(nextDueEpochDay)} • Excluded from expense totals",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val day = parsedDay ?: return@Button
                    val nextDay = customStartEpochDay ?: FinancialEngine.firstDueEpochDayForDayOfMonth(day)
                    val todayEpoch = LocalDate.now().toEpochDay()
                    val rule = (existing ?: RecurringEntity(
                        title = title.trim(),
                        type = TransactionType.TRANSFER,
                        amountMinor = previewMinor,
                        currency = currency,
                        accountId = fromAccountId,
                        categoryId = "cat_other",
                        paymentMethod = "Bank Transfer",
                        frequency = RecurrenceFrequency.MONTHLY,
                        startEpochDay = todayEpoch,
                        nextDueEpochDay = nextDay,
                    )).copy(
                        title = title.trim(),
                        type = TransactionType.TRANSFER,
                        amountMinor = if (amountMode == TransferAmountMode.FIXED) parsedFixedMinor else previewMinor,
                        currency = currency,
                        accountId = fromAccountId,
                        toAccountId = toAccountId,
                        categoryId = "cat_other",
                        paymentMethod = "Bank Transfer",
                        frequency = RecurrenceFrequency.MONTHLY,
                        nextDueEpochDay = nextDay,
                        amountMode = amountMode,
                        percentageBps = if (amountMode == TransferAmountMode.PERCENT_SALARY) parsedBps else 0,
                        salaryBasisMinor = if (amountMode == TransferAmountMode.PERCENT_SALARY) parsedSalaryOverrideMinor else 0L,
                        scheduleDayOfMonth = day,
                    )
                    onSave(rule, existing != null)
                },
                modifier = Modifier.testTag("auto_save_confirm_button"),
            ) {
                Text(if (existing == null) "Save Rule" else "Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )

    if (showDatePicker) {
        val initialMillis = (nextDueEpochDay ?: LocalDate.now().toEpochDay()).let { epoch ->
            LocalDate.ofEpochDay(epoch).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedMillis = datePickerState.selectedDateMillis
                        if (pickedMillis != null) {
                            val pickedDate = Instant.ofEpochMilli(pickedMillis).atZone(ZoneOffset.UTC).toLocalDate()
                            salaryDayStr = pickedDate.dayOfMonth.toString()
                            customStartEpochDay = pickedDate.toEpochDay()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
