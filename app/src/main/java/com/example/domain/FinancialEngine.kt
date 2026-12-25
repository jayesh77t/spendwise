package com.example.domain

import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.BudgetEntity
import com.example.data.local.BudgetPeriod
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.TransferAmountMode
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

enum class TimeRange(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    ALL("All"),
}

data class PeriodSummary(
    val incomeMinor: Long = 0L,
    val expenseMinor: Long = 0L,
    val savingsMinor: Long = 0L,
    val savingsRatePercent: Double = 0.0,
    val avgDailySpendMinor: Long = 0L,
    val highestSpendDay: Pair<Long, Long>? = null,
    val lowestSpendDay: Pair<Long, Long>? = null,
    val largestExpense: TransactionEntity? = null,
    val txCount: Int = 0,
)

data class BudgetStatus(
    val budget: BudgetEntity,
    val spentMinor: Long,
    val remainingMinor: Long,
    val percentUsed: Double,
    val exceededThresholds: List<Int>,
    val isOverBudget: Boolean,
    val paceLabel: String,
)

data class EmiResult(
    val emiMinor: Long,
    val totalPaymentMinor: Long,
    val totalInterestMinor: Long,
)

object FinancialEngine {

    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

    fun epochDayToDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    fun formatDate(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        val today = LocalDate.now()
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            today.plusDays(1) -> "Tomorrow"
            else -> date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
        }
    }

    fun formatShortDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH))

    fun formatTimestamp(millis: Long): String {
        val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return dt.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH))
    }

    fun currencySymbol(code: String): String = when (code.uppercase(Locale.ENGLISH)) {
        "INR" -> "₹"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "AED" -> "د.إ"
        "SGD" -> "S$"
        "JPY" -> "¥"
        else -> "$code "
    }

    /** Formats integer minor units (e.g., 25050L -> "₹250.50") using Indian grouping for INR. */
    fun formatMoney(amountMinor: Long, currency: String = "INR", showDecimals: Boolean = true, signed: Boolean = false): String {
        val isNegative = amountMinor < 0
        val absMinor = abs(amountMinor)
        val major = absMinor / 100.0
        val locale = if (currency.equals("INR", ignoreCase = true)) Locale("en", "IN") else Locale.US
        val formatter = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = if (showDecimals && absMinor % 100L != 0L) 2 else if (showDecimals) 2 else 0
            maximumFractionDigits = if (showDecimals) 2 else 0
        }
        val signPrefix = when {
            isNegative -> "−"
            signed && amountMinor > 0 -> "+"
            else -> ""
        }
        return "$signPrefix${currencySymbol(currency)}${formatter.format(major)}"
    }

    fun formatCompactMoney(amountMinor: Long, currency: String = "INR"): String {
        val symbol = currencySymbol(currency)
        val absMinor = abs(amountMinor)
        val major = absMinor / 100.0
        val prefix = if (amountMinor < 0) "−" else ""
        return when {
            currency.equals("INR", true) && major >= 10_000_000 -> String.format(Locale.ENGLISH, "%s%s%.1fCr", prefix, symbol, major / 10_000_000)
            currency.equals("INR", true) && major >= 100_000 -> String.format(Locale.ENGLISH, "%s%s%.1fL", prefix, symbol, major / 100_000)
            major >= 1_000 -> String.format(Locale.ENGLISH, "%s%s%.1fk", prefix, symbol, major / 1_000)
            else -> String.format(Locale.ENGLISH, "%s%s%.0f", prefix, symbol, major)
        }
    }

    /** Safely parses a user-entered decimal string (e.g. "250.5") to integer minor units (25050L). */
    fun parseToMinorUnits(raw: String): Long? {
        val cleaned = raw.replace(",", "").replace("₹", "").replace("$", "").replace("€", "").replace("£", "").trim()
        if (cleaned.isEmpty()) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        if (bd.signum() < 0) return null
        return try {
            bd.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun rangeBounds(range: TimeRange, anchor: LocalDate = LocalDate.now()): Pair<Long, Long> = when (range) {
        TimeRange.DAY -> anchor.toEpochDay() to anchor.toEpochDay()
        TimeRange.WEEK -> {
            val start = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val end = start.plusDays(6)
            start.toEpochDay() to end.toEpochDay()
        }
        TimeRange.MONTH -> {
            val start = anchor.withDayOfMonth(1)
            val end = anchor.withDayOfMonth(anchor.lengthOfMonth())
            start.toEpochDay() to end.toEpochDay()
        }
        TimeRange.YEAR -> {
            val start = anchor.withDayOfYear(1)
            val end = anchor.withDayOfYear(anchor.lengthOfYear())
            start.toEpochDay() to end.toEpochDay()
        }
        TimeRange.ALL -> 0L to LocalDate.now().plusYears(10).toEpochDay()
    }

    /** Transfers NEVER inflate income or expenses. Refunds offset expenses cleanly. */
    fun computeSummary(transactions: List<TransactionEntity>, startDay: Long, endDay: Long): PeriodSummary {
        val inRange = transactions.filter { it.transactionEpochDay in startDay..endDay && !it.isDeleted }
        var income = 0L
        var expense = 0L
        val expenseByDay = mutableMapOf<Long, Long>()
        var largestExpense: TransactionEntity? = null

        for (tx in inRange) {
            when (tx.type) {
                TransactionType.INCOME -> income += tx.amountMinor
                TransactionType.EXPENSE -> {
                    expense += tx.amountMinor
                    expenseByDay[tx.transactionEpochDay] = (expenseByDay[tx.transactionEpochDay] ?: 0L) + tx.amountMinor
                    if (largestExpense == null || tx.amountMinor > largestExpense.amountMinor) {
                        largestExpense = tx
                    }
                }
                TransactionType.REFUND -> {
                    expense = (expense - tx.amountMinor).coerceAtLeast(0L)
                }
                TransactionType.ADJUSTMENT -> {
                    if (tx.amountMinor >= 0) income += tx.amountMinor else expense += abs(tx.amountMinor)
                }
                TransactionType.TRANSFER -> Unit // Excluded from income/expense summaries
            }
        }
        val savings = income - expense
        val savingsRate = if (income > 0L) ((savings.toDouble() / income.toDouble()) * 100.0).coerceIn(-999.0, 100.0) else 0.0
        val dayCount = if (startDay <= 0L) {
            val minDay = inRange.minOfOrNull { it.transactionEpochDay } ?: todayEpochDay()
            (todayEpochDay() - minDay + 1L).coerceAtLeast(1L)
        } else {
            (endDay.coerceAtMost(todayEpochDay()) - startDay + 1L).coerceAtLeast(1L)
        }
        val avgDaily = expense / dayCount
        val highestDay = expenseByDay.maxByOrNull { it.value }?.let { it.key to it.value }
        val lowestDay = expenseByDay.minByOrNull { it.value }?.let { it.key to it.value }

        return PeriodSummary(
            incomeMinor = income,
            expenseMinor = expense,
            savingsMinor = savings,
            savingsRatePercent = savingsRate,
            avgDailySpendMinor = avgDaily,
            highestSpendDay = highestDay,
            lowestSpendDay = lowestDay,
            largestExpense = largestExpense,
            txCount = inRange.size,
        )
    }

    /** Derives single-source-of-truth account balance from openingBalance + ledger entries. */
    fun deriveAccountBalance(account: AccountEntity, transactions: List<TransactionEntity>): Long {
        var balance = account.openingBalanceMinor
        for (tx in transactions) {
            if (tx.isDeleted || tx.accountId != account.id) continue
            when (tx.type) {
                TransactionType.INCOME, TransactionType.REFUND -> balance += tx.amountMinor
                TransactionType.EXPENSE -> balance -= tx.amountMinor
                TransactionType.ADJUSTMENT -> balance += tx.amountMinor
                TransactionType.TRANSFER -> {
                    if (tx.transferDirection == "IN") balance += tx.amountMinor else balance -= tx.amountMinor
                }
            }
        }
        return balance
    }

    fun deriveTotalBalance(accounts: List<AccountEntity>, transactions: List<TransactionEntity>): Long {
        val active = accounts.filter { !it.isDeleted && !it.archived }
        return active.sumOf { acc ->
            val bal = deriveAccountBalance(acc, transactions)
            if (acc.type == AccountType.CREDIT_CARD) -abs(0L) + bal else bal
        }
    }

    fun evaluateBudget(budget: BudgetEntity, transactions: List<TransactionEntity>, anchor: LocalDate = LocalDate.now()): BudgetStatus {
        val (startDay, endDay) = when (budget.period) {
            BudgetPeriod.DAILY -> anchor.toEpochDay() to anchor.toEpochDay()
            BudgetPeriod.WEEKLY -> rangeBounds(TimeRange.WEEK, anchor)
            BudgetPeriod.MONTHLY -> rangeBounds(TimeRange.MONTH, anchor)
            BudgetPeriod.YEARLY -> rangeBounds(TimeRange.YEAR, anchor)
            else -> budget.startEpochDay to (if (budget.endEpochDay > 0L) budget.endEpochDay else anchor.toEpochDay())
        }
        var spent = 0L
        for (tx in transactions) {
            if (tx.isDeleted) continue
            if (tx.transactionEpochDay !in startDay..endDay) continue
            if (budget.categoryId.isNotEmpty() && tx.categoryId != budget.categoryId) continue
            when (tx.type) {
                TransactionType.EXPENSE -> spent += tx.amountMinor
                TransactionType.REFUND -> spent = (spent - tx.amountMinor).coerceAtLeast(0L)
                else -> Unit
            }
        }
        val remaining = budget.amountMinor - spent
        val pct = if (budget.amountMinor > 0L) (spent.toDouble() / budget.amountMinor.toDouble()) * 100.0 else 0.0
        val exceeded = budget.alertThresholds.filter { pct >= it.toDouble() }
        val totalDays = (endDay - startDay + 1L).coerceAtLeast(1L)
        val elapsedDays = (anchor.toEpochDay() - startDay + 1L).coerceIn(1L, totalDays)
        val expectedPct = (elapsedDays.toDouble() / totalDays.toDouble()) * 100.0
        val paceLabel = when {
            pct >= 100.0 -> "Exceeded"
            pct > expectedPct + 12.0 -> "Fast pace"
            pct < expectedPct - 10.0 -> "On track"
            else -> "Steady pace"
        }
        return BudgetStatus(
            budget = budget,
            spentMinor = spent,
            remainingMinor = remaining,
            percentUsed = pct,
            exceededThresholds = exceeded,
            isOverBudget = spent > budget.amountMinor,
            paceLabel = paceLabel,
        )
    }

    fun nextOccurrence(currentEpochDay: Long, frequency: String, targetDayOfMonth: Int = 0): Long {
        val date = LocalDate.ofEpochDay(currentEpochDay)
        val next = when (frequency) {
            RecurrenceFrequency.DAILY -> date.plusDays(1)
            RecurrenceFrequency.WEEKLY -> date.plusWeeks(1)
            RecurrenceFrequency.MONTHLY -> {
                val nextMonth = date.plusMonths(1)
                if (targetDayOfMonth in 1..31) {
                    nextMonth.withDayOfMonth(targetDayOfMonth.coerceAtMost(nextMonth.lengthOfMonth()))
                } else {
                    nextMonth
                }
            }
            RecurrenceFrequency.QUARTERLY -> date.plusMonths(3)
            RecurrenceFrequency.YEARLY -> date.plusYears(1)
            else -> date.plusMonths(1)
        }
        return next.toEpochDay()
    }

    /** Returns the next valid epochDay on or after [today] for a monthly salary day (1..31). */
    fun firstDueEpochDayForDayOfMonth(dayOfMonth: Int, today: LocalDate = LocalDate.now()): Long {
        val clampedDay = dayOfMonth.coerceIn(1, 31)
        val thisMonthCandidate = today.withDayOfMonth(clampedDay.coerceAtMost(today.lengthOfMonth()))
        return if (!thisMonthCandidate.isBefore(today)) {
            thisMonthCandidate.toEpochDay()
        } else {
            val nextMonth = today.plusMonths(1)
            nextMonth.withDayOfMonth(clampedDay.coerceAtMost(nextMonth.lengthOfMonth())).toEpochDay()
        }
    }

    /** Computes exact transfer amount in minor units using integer math (zero floating-point drift). */
    fun resolveAutoTransferAmountMinor(rule: RecurringEntity, profileMonthlyIncomeMinor: Long): Long {
        return if (rule.amountMode == TransferAmountMode.PERCENT_SALARY) {
            val basis = if (rule.salaryBasisMinor > 0L) rule.salaryBasisMinor else profileMonthlyIncomeMinor
            if (basis <= 0L || rule.percentageBps <= 0) 0L
            else ((basis * rule.percentageBps.toLong()) + 5_000L) / 10_000L
        } else {
            rule.amountMinor.coerceAtLeast(0L)
        }
    }

    /** Converts percentage string like "20" or "12.5" to integer basis points (2000 / 1250). */
    fun parsePercentToBps(input: String): Int? {
        val cleaned = input.trim().replace("%", "")
        if (cleaned.isEmpty()) return null
        val pct = cleaned.toDoubleOrNull() ?: return null
        if (pct <= 0.0 || pct > 100.0) return null
        return (pct * 100.0).roundToLong().toInt().coerceIn(1, 10_000)
    }

    fun formatBpsPercent(bps: Int): String {
        return if (bps % 100 == 0) "${bps / 100}%"
        else String.format(Locale.ENGLISH, "%.2f%%", bps / 100.0).trimEnd('0').trimEnd('.') + "%"
    }

    fun calculateEmi(principalMinor: Long, annualRateBps: Int, tenureMonths: Int): EmiResult {
        if (principalMinor <= 0L || tenureMonths <= 0) return EmiResult(0L, 0L, 0L)
        val principal = principalMinor.toDouble()
        val monthlyRate = (annualRateBps / 10000.0) / 12.0
        if (monthlyRate <= 0.0) {
            val emi = (principal / tenureMonths).roundToLong()
            return EmiResult(emi, principalMinor, 0L)
        }
        val factor = (1.0 + monthlyRate).pow(tenureMonths.toDouble())
        val emi = ((principal * monthlyRate * factor) / (factor - 1.0)).roundToLong()
        val total = emi * tenureMonths
        return EmiResult(
            emiMinor = emi,
            totalPaymentMinor = total,
            totalInterestMinor = (total - principalMinor).coerceAtLeast(0L),
        )
    }

    fun isLikelyDuplicate(
        candidateAmountMinor: Long,
        candidateDesc: String,
        candidateEpochDay: Long,
        existing: List<TransactionEntity>,
    ): Boolean {
        val normDesc = candidateDesc.trim().lowercase(Locale.ENGLISH)
        return existing.any {
            !it.isDeleted &&
                it.amountMinor == candidateAmountMinor &&
                abs(it.transactionEpochDay - candidateEpochDay) <= 1L &&
                (it.description.trim().lowercase(Locale.ENGLISH) == normDesc ||
                    it.description.lowercase(Locale.ENGLISH).contains(normDesc) ||
                    normDesc.contains(it.description.lowercase(Locale.ENGLISH)))
        }
    }
}
