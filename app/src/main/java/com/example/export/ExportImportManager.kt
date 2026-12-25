package com.example.export

import android.content.Context
import android.net.Uri
import com.example.data.LedgerSnapshot
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDate
import java.util.UUID

object ExportImportManager {

    fun writeCsv(context: Context, uri: Uri, snapshot: LedgerSnapshot): Result<Unit> = runCatching {
        val catMap = snapshot.categories.associateBy { it.id }
        val accMap = snapshot.accounts.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("Date,Type,Description,Category,Subcategory,Merchant,PaymentMethod,Account,Amount,Currency,Source,Notes,OriginalTranscript,SpokenLanguage")
        for (tx in snapshot.transactions) {
            val date = LocalDate.ofEpochDay(tx.transactionEpochDay).toString()
            val cat = catMap[tx.categoryId]?.name ?: "Other"
            val acc = accMap[tx.accountId]?.name ?: "Account"
            val amount = String.format(java.util.Locale.ENGLISH, "%.2f", tx.amountMinor / 100.0)
            sb.appendLine(
                listOf(
                    date, tx.type, tx.description, cat, tx.subcategoryName, tx.merchant,
                    tx.paymentMethod, acc, amount, tx.currency, tx.source, tx.notes,
                    tx.originalTranscript, tx.spokenLanguage
                ).joinToString(",") { csvEscape(it) }
            )
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output file")
    }

    /** Writes Excel-compatible SpreadsheetML (.xls) with zero heavy external dependency bloat. */
    fun writeExcelSpreadsheet(context: Context, uri: Uri, snapshot: LedgerSnapshot): Result<Unit> = runCatching {
        val catMap = snapshot.categories.associateBy { it.id }
        val accMap = snapshot.accounts.associateBy { it.id }
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0"?><?mso-application progid="Excel.Sheet"?>""")
        sb.append("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
        sb.append("""<Worksheet ss:Name="SpendWise Ledger"><Table>""")
        val headers = listOf("Date", "Type", "Description", "Category", "Merchant", "Payment Method", "Account", "Amount", "Currency", "Source")
        sb.append("<Row>")
        headers.forEach { sb.append("""<Cell><Data ss:Type="String">${xmlEscape(it)}</Data></Cell>""") }
        sb.append("</Row>")
        for (tx in snapshot.transactions) {
            val amount = String.format(java.util.Locale.ENGLISH, "%.2f", tx.amountMinor / 100.0)
            sb.append("<Row>")
            listOf(
                LocalDate.ofEpochDay(tx.transactionEpochDay).toString(),
                tx.type,
                tx.description,
                catMap[tx.categoryId]?.name ?: "Other",
                tx.merchant,
                tx.paymentMethod,
                accMap[tx.accountId]?.name ?: "Account",
            ).forEach { sb.append("""<Cell><Data ss:Type="String">${xmlEscape(it)}</Data></Cell>""") }
            sb.append("""<Cell><Data ss:Type="Number">$amount</Data></Cell>""")
            sb.append("""<Cell><Data ss:Type="String">${xmlEscape(tx.currency)}</Data></Cell>""")
            sb.append("""<Cell><Data ss:Type="String">${xmlEscape(tx.source)}</Data></Cell>""")
            sb.append("</Row>")
        }
        sb.append("</Table></Worksheet></Workbook>")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output file")
    }

    fun writeJsonBackup(context: Context, uri: Uri, snapshot: LedgerSnapshot, userName: String): Result<Unit> = runCatching {
        val root = JSONObject().apply {
            put("app", "SpendWise")
            put("schemaVersion", 1)
            put("exportedAt", System.currentTimeMillis())
            put("userName", userName)
            put("transactions", JSONArray().apply {
                snapshot.transactions.forEach { tx ->
                    put(JSONObject().apply {
                        put("id", tx.id)
                        put("accountId", tx.accountId)
                        put("type", tx.type)
                        put("amountMinor", tx.amountMinor)
                        put("currency", tx.currency)
                        put("description", tx.description)
                        put("categoryId", tx.categoryId)
                        put("subcategoryName", tx.subcategoryName)
                        put("merchant", tx.merchant)
                        put("paymentMethod", tx.paymentMethod)
                        put("transactionEpochDay", tx.transactionEpochDay)
                        put("transactionTimeMillis", tx.transactionTimeMillis)
                        put("notes", tx.notes)
                        put("tagsCsv", tx.tagsCsv)
                        put("originalTranscript", tx.originalTranscript)
                        put("spokenLanguage", tx.spokenLanguage)
                        put("source", tx.source)
                    })
                }
            })
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output file")
    }

    fun writePdfReport(
        context: Context,
        uri: Uri,
        snapshot: LedgerSnapshot,
        userName: String,
        currency: String,
        period: ReportPeriod = ReportPeriod.MONTH,
    ): Result<Unit> = PdfReportGenerator.generate(
        context = context,
        uri = uri,
        snapshot = snapshot,
        userName = userName,
        currency = currency,
        period = period,
    )

    /** Parses CSV or JSON backup into preview drafts without committing silently. */
    fun parseImportPreview(
        context: Context,
        uri: Uri,
        defaultAccountId: String,
        defaultCurrency: String,
        existing: List<TransactionEntity>,
    ): Result<Pair<List<TransactionEntity>, Int>> = runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        } ?: error("Cannot read selected file")

        val candidates = mutableListOf<TransactionEntity>()
        val trimmed = text.trim()
        if (trimmed.startsWith("{")) {
            val arr = JSONObject(trimmed).optJSONArray("transactions") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                candidates += TransactionEntity(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    accountId = obj.optString("accountId").ifBlank { defaultAccountId },
                    type = obj.optString("type").ifBlank { TransactionType.EXPENSE },
                    amountMinor = obj.optLong("amountMinor", 0L),
                    currency = obj.optString("currency").ifBlank { defaultCurrency },
                    description = obj.optString("description").ifBlank { "Imported transaction" },
                    categoryId = obj.optString("categoryId").ifBlank { "cat_other" },
                    paymentMethod = obj.optString("paymentMethod").ifBlank { "UPI" },
                    transactionEpochDay = obj.optLong("transactionEpochDay", FinancialEngine.todayEpochDay()),
                    source = TransactionSource.IMPORT,
                    syncStatus = SyncStatus.PENDING_CREATE,
                )
            }
        } else {
            val lines = trimmed.lines().drop(1).filter { it.isNotBlank() }
            for (line in lines) {
                val cols = parseCsvLine(line)
                if (cols.size >= 9) {
                    val epoch = try { LocalDate.parse(cols[0]).toEpochDay() } catch (_: Exception) { FinancialEngine.todayEpochDay() }
                    val amt = FinancialEngine.parseToMinorUnits(cols[8]) ?: continue
                    candidates += TransactionEntity(
                        accountId = defaultAccountId,
                        type = cols[1].uppercase().ifBlank { TransactionType.EXPENSE },
                        amountMinor = amt,
                        currency = cols.getOrNull(9)?.ifBlank { defaultCurrency } ?: defaultCurrency,
                        description = cols[2].ifBlank { "Imported item" },
                        categoryId = "cat_other",
                        merchant = cols.getOrNull(5) ?: "",
                        paymentMethod = cols.getOrNull(6)?.ifBlank { "UPI" } ?: "UPI",
                        transactionEpochDay = epoch,
                        source = TransactionSource.IMPORT,
                        syncStatus = SyncStatus.PENDING_CREATE,
                    )
                }
            }
        }
        val dupCount = candidates.count {
            FinancialEngine.isLikelyDuplicate(it.amountMinor, it.description, it.transactionEpochDay, existing)
        }
        candidates.filter { it.amountMinor > 0L } to dupCount
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains("\n")) "\"$clean\"" else clean
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    result += current.toString()
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result += current.toString()
        return result
    }
}
