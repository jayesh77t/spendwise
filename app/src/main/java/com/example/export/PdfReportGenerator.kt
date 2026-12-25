package com.example.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.LedgerSnapshot
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class ReportPeriod(val label: String) {
    MONTH("This Month"),
    QUARTER("Last 3 Months"),
    YEAR("This Year"),
    ALL_TIME("All Time"),
}

object PdfReportGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - MARGIN * 2f
    private const val FOOTER_Y = PAGE_H - 22f
    private const val MAX_Y = PAGE_H - 42f

    private val colPrimary = Color.parseColor("#182C2A")
    private val colSage = Color.parseColor("#607C74")
    private val colMint = Color.parseColor("#A8E6CF")
    private val colIncome = Color.parseColor("#16A36A")
    private val colExpense = Color.parseColor("#E66B68")
    private val colWarning = Color.parseColor("#E9A23B")
    private val colText = Color.parseColor("#172421")
    private val colMuted = Color.parseColor("#62726C")
    private val colSurface = Color.parseColor("#F5F8F6")
    private val colBorder = Color.parseColor("#DDE6E2")
    private val colWhite = Color.WHITE

    private val barPalette = listOf(
        "#182C2A", "#16A36A", "#607C74", "#E66B68", "#E9A23B", "#3B82F6", "#8B5CF6", "#14B8A6",
    ).map { Color.parseColor(it) }

    fun periodBounds(period: ReportPeriod, anchor: LocalDate = LocalDate.now()): Pair<Long, Long> = when (period) {
        ReportPeriod.MONTH -> {
            val start = anchor.withDayOfMonth(1)
            val end = anchor.withDayOfMonth(anchor.lengthOfMonth())
            start.toEpochDay() to end.toEpochDay()
        }
        ReportPeriod.QUARTER -> {
            val start = anchor.minusMonths(2).withDayOfMonth(1)
            val end = anchor.withDayOfMonth(anchor.lengthOfMonth())
            start.toEpochDay() to end.toEpochDay()
        }
        ReportPeriod.YEAR -> {
            val start = anchor.withDayOfYear(1)
            val end = anchor.withDayOfYear(anchor.lengthOfYear())
            start.toEpochDay() to end.toEpochDay()
        }
        ReportPeriod.ALL_TIME -> 0L to anchor.plusYears(10).toEpochDay()
    }

    fun generate(
        context: Context,
        uri: Uri,
        snapshot: LedgerSnapshot,
        userName: String,
        currency: String,
        period: ReportPeriod,
    ): Result<Unit> = runCatching {
        val (startDay, endDay) = periodBounds(period)
        val today = LocalDate.now()
        val periodTxs = snapshot.transactions
            .filter { !it.isDeleted && it.transactionEpochDay in startDay..endDay }
            .sortedWith(compareByDescending<TransactionEntity> { it.transactionEpochDay }.thenByDescending { it.transactionTimeMillis })

        val summary = FinancialEngine.computeSummary(periodTxs, startDay, endDay)
        val catMap = snapshot.categories.associateBy { it.id }
        val accMap = snapshot.accounts.associateBy { it.id }

        val expenses = periodTxs.filter { it.type == TransactionType.EXPENSE }
        val incomes = periodTxs.filter { it.type == TransactionType.INCOME }
        val totalExpense = summary.expenseMinor.coerceAtLeast(0L)
        val totalIncome = summary.incomeMinor.coerceAtLeast(0L)

        val categorySpend = expenses.groupBy { it.categoryId }
            .map { (id, list) -> (catMap[id]?.name ?: "Other") to list.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }

        val incomeByCat = incomes.groupBy { it.categoryId }
            .map { (id, list) -> (catMap[id]?.name ?: "Income") to list.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }

        val paymentSplit = expenses.groupBy { it.paymentMethod.ifBlank { "Other" } }
            .map { (pm, list) -> Triple(pm, list.size, list.sumOf { it.amountMinor }) }
            .sortedByDescending { it.third }

        val topMerchant = expenses.filter { it.merchant.isNotBlank() }
            .groupBy { it.merchant.trim() }
            .map { (m, list) -> m to list.sumOf { it.amountMinor } }
            .maxByOrNull { it.second }

        val rangeLabel = if (period == ReportPeriod.ALL_TIME) {
            val minD = periodTxs.minOfOrNull { it.transactionEpochDay }
            if (minD != null) "${FinancialEngine.formatShortDate(minD)} – ${today.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))}"
            else "All Records"
        } else {
            "${LocalDate.ofEpochDay(startDay).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))} – ${LocalDate.ofEpochDay(endDay).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))}"
        }

        val doc = PdfDocument()
        val writer = PageWriter(doc, userName, period.label, rangeLabel)

        // ---- PAGE 1: BRANDED MASTHEAD ----
        writer.drawMasthead()

        // ---- 4 KPI CARDS ----
        writer.ensureSpace(78f)
        val cardGap = 8f
        val cardW = (CONTENT_W - cardGap * 3f) / 4f
        val kpis = listOf(
            Kpi("TOTAL INCOME", FinancialEngine.formatMoney(totalIncome, currency, showDecimals = false), "${incomes.size} entries", colIncome),
            Kpi("TOTAL SPENT", FinancialEngine.formatMoney(totalExpense, currency, showDecimals = false), "${expenses.size} entries", colExpense),
            Kpi(
                if (summary.savingsMinor >= 0L) "NET SAVINGS" else "NET DEFICIT",
                FinancialEngine.formatMoney(abs(summary.savingsMinor), currency, showDecimals = false),
                "Avg ${FinancialEngine.formatCompactMoney(summary.avgDailySpendMinor, currency)}/day",
                if (summary.savingsMinor >= 0L) colIncome else colExpense,
            ),
            Kpi(
                "SAVINGS RATE",
                String.format(Locale.ENGLISH, "%.1f%%", summary.savingsRatePercent),
                "${periodTxs.size} total records",
                when {
                    summary.savingsRatePercent >= 25.0 -> colIncome
                    summary.savingsRatePercent >= 0.0 -> colWarning
                    else -> colExpense
                },
            ),
        )
        kpis.forEachIndexed { idx, kpi ->
            val left = MARGIN + idx * (cardW + cardGap)
            drawKpiCard(writer.canvas, left, writer.y, cardW, 66f, kpi)
        }
        writer.y += 82f

        // ---- SMART INSIGHTS: WHERE MONEY GOES & WHERE YOU SAVE ----
        val insights = buildInsights(
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            savingsMinor = summary.savingsMinor,
            savingsRate = summary.savingsRatePercent,
            topCategory = categorySpend.firstOrNull(),
            largestExpense = summary.largestExpense,
            topPayment = paymentSplit.firstOrNull(),
            topMerchant = topMerchant,
            topIncome = incomeByCat.firstOrNull(),
            lowestSpendDay = summary.lowestSpendDay,
            currency = currency,
            catMap = catMap.mapValues { it.value.name },
        )
        val insightsH = 34f + insights.size * 18f + 10f
        writer.ensureSpace(insightsH + 10f)
        val boxRect = RectF(MARGIN, writer.y, PAGE_W - MARGIN, writer.y + insightsH)
        writer.canvas.drawRoundRect(boxRect, 10f, 10f, fillPaint(colSurface))
        writer.canvas.drawRoundRect(boxRect, 10f, 10f, strokePaint(colBorder, 1f))
        writer.canvas.drawRoundRect(RectF(MARGIN, writer.y, MARGIN + 4f, writer.y + insightsH), 2f, 2f, fillPaint(colPrimary))
        writer.canvas.drawText("Executive Highlights — Where Money Goes & Where You Save", MARGIN + 14f, writer.y + 21f, textPaint(11.5f, colPrimary, bold = true))
        var iy = writer.y + 40f
        for ((lead, detail, accent) in insights) {
            writer.canvas.drawCircle(MARGIN + 18f, iy - 3.5f, 3f, fillPaint(accent))
            writer.canvas.drawText(lead, MARGIN + 28f, iy, textPaint(9.5f, colText, bold = true))
            val leadW = textPaint(9.5f, colText, bold = true).measureText(lead)
            writer.canvas.drawText(truncate(detail, CONTENT_W - 44f - leadW, 9.5f), MARGIN + 33f + leadW, iy, textPaint(9.5f, colMuted))
            iy += 18f
        }
        writer.y += insightsH + 18f

        // ---- CATEGORY SPENDING BAR CHART ----
        writer.ensureSpace(120f)
        writer.drawSectionTitle("Where Your Money Went — Top Spending Categories")
        if (categorySpend.isEmpty()) {
            writer.canvas.drawText("No expenses recorded in this period.", MARGIN, writer.y + 12f, textPaint(10f, colMuted))
            writer.y += 28f
        } else {
            val topCats = categorySpend.take(8)
            val maxVal = topCats.maxOf { it.second }.coerceAtLeast(1L)
            val denom = expenses.sumOf { it.amountMinor }.coerceAtLeast(1L)
            topCats.forEachIndexed { idx, (name, amount) ->
                writer.ensureSpace(22f)
                val pct = (amount.toDouble() / denom.toDouble()) * 100.0
                val barStartX = MARGIN + 124f
                val barMaxW = 278f
                val barW = ((amount.toFloat() / maxVal.toFloat()) * barMaxW).coerceAtLeast(4f)
                val color = barPalette[idx % barPalette.size]

                writer.canvas.drawText(truncate(name, 116f, 9.5f), MARGIN, writer.y + 11f, textPaint(9.5f, colText, bold = idx == 0))
                writer.canvas.drawRoundRect(RectF(barStartX, writer.y + 2f, barStartX + barMaxW, writer.y + 13f), 5f, 5f, fillPaint(colSurface))
                writer.canvas.drawRoundRect(RectF(barStartX, writer.y + 2f, barStartX + barW, writer.y + 13f), 5f, 5f, fillPaint(color))
                val amtLabel = FinancialEngine.formatMoney(amount, currency, showDecimals = false)
                writer.canvas.drawText(amtLabel, barStartX + barMaxW + 10f, writer.y + 11f, textPaint(9.5f, colText, bold = true))
                val pctPaint = textPaint(9f, colMuted).apply { textAlign = Paint.Align.RIGHT }
                writer.canvas.drawText(String.format(Locale.ENGLISH, "%.1f%%", pct), PAGE_W - MARGIN, writer.y + 11f, pctPaint)
                writer.y += 20f
            }
            writer.y += 12f
        }

        // ---- SIDE-BY-SIDE: PAYMENT METHODS & ACCOUNT BALANCES ----
        val sideRows = maxOf(paymentSplit.take(5).size, snapshot.accounts.take(5).size, 1)
        val sideNeeded = 42f + sideRows * 17f
        writer.ensureSpace(sideNeeded)
        val halfW = (CONTENT_W - 14f) / 2f
        val leftX = MARGIN
        val rightX = MARGIN + halfW + 14f
        val startSideY = writer.y

        writer.canvas.drawText("Spending by Payment Method", leftX, startSideY + 12f, textPaint(11f, colPrimary, bold = true))
        writer.canvas.drawLine(leftX, startSideY + 18f, leftX + halfW, startSideY + 18f, strokePaint(colBorder, 1f))
        var ly = startSideY + 33f
        if (paymentSplit.isEmpty()) {
            writer.canvas.drawText("No spending recorded.", leftX, ly, textPaint(9f, colMuted))
        } else {
            val expTotal = expenses.sumOf { it.amountMinor }.coerceAtLeast(1L)
            paymentSplit.take(5).forEach { (pm, count, amt) ->
                val pct = (amt.toDouble() / expTotal.toDouble()) * 100.0
                writer.canvas.drawText("$pm ($count)", leftX, ly, textPaint(9f, colText))
                val rightP = textPaint(9f, colText, bold = true).apply { textAlign = Paint.Align.RIGHT }
                writer.canvas.drawText(
                    "${FinancialEngine.formatMoney(amt, currency, showDecimals = false)} (${String.format(Locale.ENGLISH, "%.0f%%", pct)})",
                    leftX + halfW,
                    ly,
                    rightP,
                )
                ly += 17f
            }
        }

        writer.canvas.drawText("Current Account Balances", rightX, startSideY + 12f, textPaint(11f, colPrimary, bold = true))
        writer.canvas.drawLine(rightX, startSideY + 18f, rightX + halfW, startSideY + 18f, strokePaint(colBorder, 1f))
        var ry = startSideY + 33f
        snapshot.accounts.filter { !it.archived }.take(5).forEach { acc ->
            val bal = FinancialEngine.deriveAccountBalance(acc, snapshot.transactions)
            writer.canvas.drawText(truncate(acc.name, halfW * 0.56f, 9f), rightX, ry, textPaint(9f, colText))
            val rightP = textPaint(9f, if (bal >= 0) colIncome else colExpense, bold = true).apply { textAlign = Paint.Align.RIGHT }
            writer.canvas.drawText(FinancialEngine.formatMoney(bal, acc.currency, showDecimals = false), rightX + halfW, ry, rightP)
            ry += 17f
        }
        writer.y = maxOf(ly, ry) + 18f

        // ---- BUDGET PERFORMANCE ----
        if (snapshot.budgets.isNotEmpty()) {
            writer.ensureSpace(70f)
            writer.drawSectionTitle("Budget Utilization & Savings Control")
            snapshot.budgets.forEach { b ->
                writer.ensureSpace(30f)
                val status = FinancialEngine.evaluateBudget(b, snapshot.transactions)
                val color = when {
                    status.isOverBudget -> colExpense
                    status.percentUsed >= 75.0 -> colWarning
                    else -> colIncome
                }
                val ratio = (status.percentUsed / 100.0).toFloat().coerceIn(0f, 1f)
                writer.canvas.drawText(truncate("${b.name} (${b.period})", 200f, 9.5f), MARGIN, writer.y + 10f, textPaint(9.5f, colText, bold = true))
                val label = if (status.remainingMinor >= 0) {
                    "${FinancialEngine.formatMoney(status.remainingMinor, b.currency, showDecimals = false)} saved/left"
                } else {
                    "${FinancialEngine.formatMoney(-status.remainingMinor, b.currency, showDecimals = false)} over limit"
                }
                val rp = textPaint(9f, color, bold = true).apply { textAlign = Paint.Align.RIGHT }
                writer.canvas.drawText(
                    "${FinancialEngine.formatMoney(status.spentMinor, b.currency, showDecimals = false)} / ${FinancialEngine.formatMoney(b.amountMinor, b.currency, showDecimals = false)}  •  $label",
                    PAGE_W - MARGIN,
                    writer.y + 10f,
                    rp,
                )
                writer.canvas.drawRoundRect(RectF(MARGIN, writer.y + 14f, PAGE_W - MARGIN, writer.y + 20f), 3f, 3f, fillPaint(colSurface))
                writer.canvas.drawRoundRect(RectF(MARGIN, writer.y + 14f, MARGIN + CONTENT_W * ratio, writer.y + 20f), 3f, 3f, fillPaint(color))
                writer.y += 28f
            }
            writer.y += 10f
        }

        // ---- GOALS & DEBTS SNAPSHOT ----
        if (snapshot.goals.isNotEmpty() || snapshot.debts.isNotEmpty()) {
            writer.ensureSpace(64f)
            writer.drawSectionTitle("Savings Goals & Active Loans")
            snapshot.goals.forEach { g ->
                writer.ensureSpace(22f)
                val pct = if (g.targetAmountMinor > 0) (g.savedAmountMinor.toDouble() / g.targetAmountMinor.toDouble()) * 100.0 else 0.0
                writer.canvas.drawText("Goal: ${truncate(g.name, 190f, 9.5f)}", MARGIN, writer.y + 11f, textPaint(9.5f, colText))
                val rp = textPaint(9f, colIncome, bold = true).apply { textAlign = Paint.Align.RIGHT }
                writer.canvas.drawText(
                    "${FinancialEngine.formatMoney(g.savedAmountMinor, g.currency, showDecimals = false)} / ${FinancialEngine.formatMoney(g.targetAmountMinor, g.currency, showDecimals = false)} (${String.format(Locale.ENGLISH, "%.0f%%", pct)})",
                    PAGE_W - MARGIN,
                    writer.y + 11f,
                    rp,
                )
                writer.y += 18f
            }
            snapshot.debts.forEach { d ->
                writer.ensureSpace(22f)
                writer.canvas.drawText("Loan: ${truncate(d.name, 190f, 9.5f)}", MARGIN, writer.y + 11f, textPaint(9.5f, colText))
                val rp = textPaint(9f, colExpense, bold = true).apply { textAlign = Paint.Align.RIGHT }
                writer.canvas.drawText(
                    "Remaining ${FinancialEngine.formatMoney(d.remainingMinor, d.currency, showDecimals = false)}  •  EMI ${FinancialEngine.formatMoney(d.emiMinor, d.currency, showDecimals = false)}",
                    PAGE_W - MARGIN,
                    writer.y + 11f,
                    rp,
                )
                writer.y += 18f
            }
            writer.y += 12f
        }

        // ---- COMPLETE PAGINATED TRANSACTION LEDGER ----
        writer.ensureSpace(68f)
        writer.drawSectionTitle("Complete Transaction Ledger (${periodTxs.size} records)")
        writer.canvas.drawText(
            "All descriptions normalized in English. Account transfers are shown neutrally and excluded from income/expense totals.",
            MARGIN,
            writer.y + 2f,
            textPaint(8.5f, colMuted),
        )
        writer.y += 14f
        drawLedgerHeader(writer.canvas, writer.y)
        writer.y += 22f

        if (periodTxs.isEmpty()) {
            writer.canvas.drawText("No transactions found in the selected period.", MARGIN + 6f, writer.y + 10f, textPaint(9.5f, colMuted))
            writer.y += 24f
        } else {
            periodTxs.forEachIndexed { idx, tx ->
                if (writer.y + 20f > MAX_Y) {
                    writer.newPage()
                    writer.drawSectionTitle("Transaction Ledger (continued)")
                    drawLedgerHeader(writer.canvas, writer.y)
                    writer.y += 22f
                }
                if (idx % 2 == 1) {
                    writer.canvas.drawRect(MARGIN, writer.y - 2f, PAGE_W - MARGIN, writer.y + 16f, fillPaint(colSurface))
                }
                val dateStr = LocalDate.ofEpochDay(tx.transactionEpochDay).format(DateTimeFormatter.ofPattern("dd MMM yy", Locale.ENGLISH))
                val catName = catMap[tx.categoryId]?.name ?: "Other"
                val accName = accMap[tx.accountId]?.name ?: "Account"
                val isInc = tx.type == TransactionType.INCOME || tx.type == TransactionType.REFUND
                val isExp = tx.type == TransactionType.EXPENSE
                val isTrf = tx.type == TransactionType.TRANSFER
                val amtColor = when {
                    isInc -> colIncome
                    isExp -> colExpense
                    else -> colMuted
                }
                val prefix = when {
                    isInc -> "+"
                    isExp -> "-"
                    isTrf -> "⇄ "
                    else -> ""
                }

                writer.canvas.drawText(dateStr, MARGIN + 6f, writer.y + 10f, textPaint(8.5f, colMuted))
                writer.canvas.drawText(truncate(tx.description, 158f, 9f), MARGIN + 66f, writer.y + 10f, textPaint(9f, colText))
                writer.canvas.drawText(truncate(catName, 92f, 8.5f), MARGIN + 234f, writer.y + 10f, textPaint(8.5f, colMuted))
                writer.canvas.drawText(truncate("${tx.paymentMethod} • $accName", 112f, 8.5f), MARGIN + 334f, writer.y + 10f, textPaint(8.5f, colMuted))
                val rp = textPaint(9f, amtColor, bold = true).apply { textAlign = Paint.Align.RIGHT }
                writer.canvas.drawText("$prefix${FinancialEngine.formatMoney(tx.amountMinor, tx.currency)}", PAGE_W - MARGIN - 6f, writer.y + 10f, rp)
                writer.y += 18f
            }
        }

        writer.finishAll()
        context.contentResolver.openOutputStream(uri)?.use { out ->
            doc.writeTo(out)
        } ?: error("Unable to open PDF output stream")
        doc.close()
    }

    private data class Kpi(val label: String, val value: String, val sub: String, val accent: Int)

    private fun buildInsights(
        totalIncome: Long,
        totalExpense: Long,
        savingsMinor: Long,
        savingsRate: Double,
        topCategory: Pair<String, Long>?,
        largestExpense: TransactionEntity?,
        topPayment: Triple<String, Int, Long>?,
        topMerchant: Pair<String, Long>?,
        topIncome: Pair<String, Long>?,
        lowestSpendDay: Pair<Long, Long>?,
        currency: String,
        catMap: Map<String, String>,
    ): List<Triple<String, String, Int>> {
        val list = mutableListOf<Triple<String, String, Int>>()
        if (topCategory != null && totalExpense > 0L) {
            val pct = (topCategory.second.toDouble() / totalExpense.toDouble()) * 100.0
            list += Triple(
                "Highest spending:",
                "${topCategory.first} (${FinancialEngine.formatMoney(topCategory.second, currency, showDecimals = false)} • ${String.format(Locale.ENGLISH, "%.1f%%", pct)} of expenses)",
                colExpense,
            )
        }
        if (largestExpense != null) {
            val cat = catMap[largestExpense.categoryId] ?: "Other"
            list += Triple(
                "Largest expense:",
                "${largestExpense.description} — ${FinancialEngine.formatMoney(largestExpense.amountMinor, largestExpense.currency, showDecimals = false)} on ${FinancialEngine.formatShortDate(largestExpense.transactionEpochDay)} ($cat)",
                colWarning,
            )
        }
        if (topPayment != null) {
            list += Triple(
                "Primary payment method:",
                "${topPayment.first} (${topPayment.second} txns • ${FinancialEngine.formatMoney(topPayment.third, currency, showDecimals = false)})",
                colSage,
            )
        }
        if (topMerchant != null) {
            list += Triple(
                "Top merchant:",
                "${topMerchant.first} (${FinancialEngine.formatMoney(topMerchant.second, currency, showDecimals = false)})",
                colPrimary,
            )
        }
        if (topIncome != null) {
            list += Triple(
                "Top income source:",
                "${topIncome.first} (${FinancialEngine.formatMoney(topIncome.second, currency, showDecimals = false)})",
                colIncome,
            )
        }
        if (totalIncome > 0L || totalExpense > 0L) {
            val savingText = when {
                savingsMinor > 0L && savingsRate >= 25.0 ->
                    "Saved ${FinancialEngine.formatMoney(savingsMinor, currency, showDecimals = false)} (${String.format(Locale.ENGLISH, "%.1f%%", savingsRate)}) — strong savings cushion."
                savingsMinor >= 0L ->
                    "Saved ${FinancialEngine.formatMoney(savingsMinor, currency, showDecimals = false)} (${String.format(Locale.ENGLISH, "%.1f%%", savingsRate)}). Reducing ${topCategory?.first ?: "top spend"} can lift savings."
                else ->
                    "Spent ${FinancialEngine.formatMoney(-savingsMinor, currency, showDecimals = false)} more than income. Focus on trimming ${topCategory?.first ?: "discretionary items"}."
            }
            list += Triple("Savings summary:", savingText, if (savingsMinor >= 0L) colIncome else colExpense)
        }
        if (lowestSpendDay != null && lowestSpendDay.second > 0L) {
            list += Triple(
                "Most frugal active day:",
                "${FinancialEngine.formatShortDate(lowestSpendDay.first)} (${FinancialEngine.formatMoney(lowestSpendDay.second, currency, showDecimals = false)} spent)",
                colIncome,
            )
        }
        if (list.isEmpty()) {
            list += Triple("Getting started:", "Add income and expenses in SpendWise to unlock detailed cash-flow insights.", colSage)
        }
        return list
    }

    private fun drawKpiCard(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, kpi: Kpi) {
        val rect = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, 9f, 9f, fillPaint(colSurface))
        canvas.drawRoundRect(rect, 9f, 9f, strokePaint(colBorder, 0.9f))
        canvas.drawRoundRect(RectF(x, y, x + w, y + 3.5f), 2f, 2f, fillPaint(kpi.accent))
        canvas.drawText(kpi.label, x + 10f, y + 18f, textPaint(7.2f, colMuted, bold = true))
        canvas.drawText(truncate(kpi.value, w - 18f, 13.5f), x + 10f, y + 39f, textPaint(13.5f, kpi.accent, bold = true))
        canvas.drawText(truncate(kpi.sub, w - 18f, 7.8f), x + 10f, y + 54f, textPaint(7.8f, colMuted))
    }

    private fun drawLedgerHeader(canvas: Canvas, y: Float) {
        canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 18f, fillPaint(colPrimary))
        canvas.drawText("DATE", MARGIN + 6f, y + 12f, textPaint(8f, colWhite, bold = true))
        canvas.drawText("DESCRIPTION", MARGIN + 66f, y + 12f, textPaint(8f, colWhite, bold = true))
        canvas.drawText("CATEGORY", MARGIN + 234f, y + 12f, textPaint(8f, colWhite, bold = true))
        canvas.drawText("METHOD / ACCOUNT", MARGIN + 334f, y + 12f, textPaint(8f, colWhite, bold = true))
        val rp = textPaint(8f, colWhite, bold = true).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("AMOUNT", PAGE_W - MARGIN - 6f, y + 12f, rp)
    }

    private class PageWriter(
        private val doc: PdfDocument,
        private val userName: String,
        private val periodLabel: String,
        private val rangeLabel: String,
    ) {
        private var pageNumber = 1
        private var currentPage: PdfDocument.Page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
        var canvas: Canvas = currentPage.canvas
        var y: Float = 0f

        fun drawMasthead() {
            canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 102f, fillPaint(colPrimary))
            canvas.drawRect(0f, 99f, PAGE_W.toFloat(), 102f, fillPaint(colMint))
            canvas.drawText("SpendWise Financial Report", MARGIN, 44f, textPaint(21f, colWhite, bold = true))
            canvas.drawText(
                "$periodLabel  •  $rangeLabel",
                MARGIN,
                66f,
                textPaint(10.5f, colMint, bold = true),
            )
            canvas.drawText(
                "Prepared for $userName  •  Generated ${LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))}",
                MARGIN,
                84f,
                textPaint(9.5f, Color.parseColor("#D4E6DF")),
            )
            y = 122f
        }

        fun drawSectionTitle(title: String) {
            canvas.drawText(title, MARGIN, y + 10f, textPaint(12f, colPrimary, bold = true))
            canvas.drawLine(MARGIN, y + 16f, PAGE_W - MARGIN, y + 16f, strokePaint(colMint, 1.5f))
            y += 28f
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > MAX_Y) newPage()
        }

        fun newPage() {
            drawFooter()
            doc.finishPage(currentPage)
            pageNumber++
            currentPage = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
            canvas = currentPage.canvas
            // Compact running header on pages 2+
            canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 36f, fillPaint(colPrimary))
            canvas.drawText("SpendWise • $periodLabel ($rangeLabel)", MARGIN, 22f, textPaint(9.5f, colMint, bold = true))
            val rp = textPaint(9f, colWhite).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(userName, PAGE_W - MARGIN, 22f, rp)
            y = 54f
        }

        private fun drawFooter() {
            canvas.drawLine(MARGIN, FOOTER_Y - 12f, PAGE_W - MARGIN, FOOTER_Y - 12f, strokePaint(colBorder, 0.8f))
            canvas.drawText("SpendWise Offline-First Financial Statement • Amounts normalized in English", MARGIN, FOOTER_Y, textPaint(7.8f, colMuted))
            val rp = textPaint(7.8f, colMuted, bold = true).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("Page $pageNumber", PAGE_W - MARGIN, FOOTER_Y, rp)
        }

        fun finishAll() {
            drawFooter()
            doc.finishPage(currentPage)
        }
    }

    private fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private fun strokePaint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    private fun textPaint(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        isFakeBoldText = bold
    }

    private fun truncate(text: String, maxWidth: Float, size: Float): String {
        val p = textPaint(size, colText)
        if (p.measureText(text) <= maxWidth) return text
        var out = text
        while (out.length > 3 && p.measureText("$out…") > maxWidth) {
            out = out.dropLast(1)
        }
        return "$out…"
    }
}
