package com.example.ocr

import android.content.Context
import android.net.Uri
import com.example.domain.FinancialEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

data class ScannedReceiptResult(
    val rawText: String,
    val merchant: String,
    val totalAmountMinor: Long?,
    val taxAmountMinor: Long?,
    val receiptNumber: String,
    val detectedDateEpochDay: Long,
    val confidenceLabel: String,
)

object ReceiptOcrManager {

    suspend fun scanUri(context: Context, uri: Uri): Result<ScannedReceiptResult> {
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    recognizer.close()
                    val parsed = extractFields(visionText.text)
                    if (cont.isActive) cont.resume(Result.success(parsed))
                }
                .addOnFailureListener { err ->
                    recognizer.close()
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
            cont.invokeOnCancellation { recognizer.close() }
        }
    }

    internal fun extractFields(rawText: String): ScannedReceiptResult {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val merchant = lines.firstOrNull { line ->
            line.length in 3..40 && line.any { it.isLetter() } &&
                !line.contains("tax invoice", true) && !line.contains("receipt", true)
        } ?: "Receipt Merchant"

        val totalRegex = Regex("""(?:grand\s*total|net\s*total|total|amount\s*due|payable)[^\d]{0,12}([\d,]+\.\d{2}|\d[\d,]*)""", RegexOption.IGNORE_CASE)
        val taxRegex = Regex("""(?:gst|cgst|sgst|vat|tax)[^\d]{0,10}([\d,]+\.\d{2}|\d[\d,]*)""", RegexOption.IGNORE_CASE)
        val invoiceRegex = Regex("""(?:inv|invoice|bill|receipt)\s*(?:no|#|:)?\s*([A-Z0-9\-/]{4,20})""", RegexOption.IGNORE_CASE)
        val anyAmountRegex = Regex("""(\d{1,3}(?:,\d{2,3})*\.\d{2})""")

        val totalStr = totalRegex.findAll(rawText).lastOrNull()?.groupValues?.get(1)
            ?: anyAmountRegex.findAll(rawText).mapNotNull { m ->
                m.groupValues[1].replace(",", "").toDoubleOrNull()?.let { m.groupValues[1] to it }
            }.maxByOrNull { it.second }?.first

        val taxStr = taxRegex.find(rawText)?.groupValues?.get(1)
        val invoiceNo = invoiceRegex.find(rawText)?.groupValues?.get(1) ?: ""

        val totalMinor = totalStr?.let { FinancialEngine.parseToMinorUnits(it) }
        val taxMinor = taxStr?.let { FinancialEngine.parseToMinorUnits(it) }
        val epochDay = parseDateFromReceipt(rawText) ?: LocalDate.now().toEpochDay()

        val confidence = when {
            totalMinor != null && merchant != "Receipt Merchant" -> "High confidence — please review"
            totalMinor != null -> "Medium confidence — verify merchant"
            else -> "Low confidence — enter total manually"
        }

        return ScannedReceiptResult(
            rawText = rawText,
            merchant = merchant,
            totalAmountMinor = totalMinor,
            taxAmountMinor = taxMinor,
            receiptNumber = invoiceNo,
            detectedDateEpochDay = epochDay,
            confidenceLabel = confidence,
        )
    }

    private fun parseDateFromReceipt(text: String): Long? {
        val slash = Regex("""\b(\d{1,2})[/\-](\d{1,2})[/\-](20\d{2})\b""").find(text) ?: return null
        val d = slash.groupValues[1].toIntOrNull() ?: return null
        val m = slash.groupValues[2].toIntOrNull() ?: return null
        val y = slash.groupValues[3].toIntOrNull() ?: return null
        return try {
            LocalDate.of(y, m, d).toEpochDay()
        } catch (_: Exception) {
            null
        }
    }
}
