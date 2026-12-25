package com.example.voice

import com.example.data.local.CategoryEntity
import com.example.data.local.SpokenLang
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.FinancialEngine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

data class ParsedTransactionDraft(
    val id: String = UUID.randomUUID().toString(),
    val type: String = TransactionType.EXPENSE,
    val amountMinor: Long = 0L,
    val currency: String = "INR",
    val description: String = "", // Always clean English
    val categoryId: String = "cat_other",
    val categoryName: String = "Other",
    val subcategoryName: String = "",
    val merchant: String = "",
    val paymentMethod: String = "UPI",
    val accountId: String = "acc_upi_primary",
    val epochDay: Long = LocalDate.now().toEpochDay(),
    val confidence: Float = 0.5f,
    val needsAmount: Boolean = false,
    val isPossibleDuplicate: Boolean = false,
    val originalClause: String = "",
    val selected: Boolean = true,
)

data class VoiceParseResult(
    val rawTranscript: String,
    val detectedLanguage: String,
    val translatedEnglish: String,
    val translationSource: String, // "ML Kit On-Device", "Offline Dictionary", or "Direct English"
    val isCorrectionCommand: Boolean = false,
    val correctedAmountMinor: Long? = null,
    val drafts: List<ParsedTransactionDraft> = emptyList(),
)

object OfflineVoiceParser {

    private val amountRegex = Regex(
        pattern = """(?<![a-zA-Z0-9])(?:rs\.?|inr|₹|\$)?\s*(\d{1,3}(?:,\d{2,3})+|\d+(?:\.\d{1,2})?)\s*(k|thousand|hazaar|hajar|हजार|lakh|lac|लाख)?(?![a-zA-Z0-9])""",
        option = RegexOption.IGNORE_CASE,
    )

    fun parse(
        rawTranscript: String,
        selectedLang: String = SpokenLang.AUTO,
        mlKitTranslatedEnglish: String? = null,
        existingTransactions: List<TransactionEntity> = emptyList(),
        categories: List<CategoryEntity> = emptyList(),
        defaultAccountId: String = "acc_upi_primary",
        defaultCurrency: String = "INR",
        today: LocalDate = LocalDate.now(),
    ): VoiceParseResult {
        val cleanedRaw = rawTranscript.trim()
        if (cleanedRaw.isEmpty()) {
            return VoiceParseResult(
                rawTranscript = "",
                detectedLanguage = SpokenLang.ENGLISH,
                translatedEnglish = "",
                translationSource = "Direct English",
            )
        }

        val detected = if (selectedLang == SpokenLang.AUTO) {
            OfflineLexicon.detectLanguage(cleanedRaw)
        } else {
            selectedLang
        }

        val normalizedRaw = replaceSpokenNumbers(OfflineLexicon.normalizeDigits(cleanedRaw))
        val translationSource: String
        val englishText: String

        when {
            detected == SpokenLang.ENGLISH && !cleanedRaw.any { it in '\u0900'..'\u097F' } -> {
                englishText = normalizedRaw
                translationSource = "Direct English"
            }
            !mlKitTranslatedEnglish.isNullOrBlank() -> {
                englishText = replaceSpokenNumbers(OfflineLexicon.normalizeDigits(mlKitTranslatedEnglish.trim()))
                translationSource = "ML Kit On-Device"
            }
            else -> {
                englishText = OfflineLexicon.fallbackTranslateToEnglish(normalizedRaw)
                translationSource = "Offline Dictionary"
            }
        }

        // Handle short correction commands like "Actually make that 300" / "नाही ३०० रुपये"
        val isCorrection = OfflineLexicon.correctionKeywords.any {
            normalizedRaw.lowercase(Locale.ENGLISH).contains(it.lowercase(Locale.ENGLISH))
        }
        val firstAmount = extractAmountMinor(normalizedRaw) ?: extractAmountMinor(englishText)
        if (isCorrection && firstAmount != null && normalizedRaw.split(Regex("""\s+""")).size <= 8) {
            return VoiceParseResult(
                rawTranscript = cleanedRaw,
                detectedLanguage = detected,
                translatedEnglish = englishText,
                translationSource = translationSource,
                isCorrectionCommand = true,
                correctedAmountMinor = firstAmount,
            )
        }

        val globalDate = extractEpochDay(normalizedRaw, today) ?: extractEpochDay(englishText, today) ?: today.toEpochDay()
        val globalPayment = extractPaymentMethod(normalizedRaw) ?: extractPaymentMethod(englishText) ?: "UPI"
        val globalCurrency = detectCurrency(normalizedRaw, englishText, defaultCurrency)

        // Split multi-transaction utterances (e.g. "300 on dinner and 100 on tea")
        val rawClauses = splitClauses(normalizedRaw)
        val drafts = mutableListOf<ParsedTransactionDraft>()

        if (rawClauses.size > 1) {
            val enClauses = splitClauses(englishText)
            rawClauses.forEachIndexed { idx, clause ->
                val enClause = enClauses.getOrNull(idx) ?: OfflineLexicon.fallbackTranslateToEnglish(clause)
                val amt = extractAmountMinor(clause) ?: extractAmountMinor(enClause)
                if (amt != null && amt > 0L) {
                    drafts += buildDraft(
                        rawClause = clause,
                        englishClause = enClause,
                        amountMinor = amt,
                        fallbackDate = globalDate,
                        fallbackPayment = globalPayment,
                        currency = globalCurrency,
                        categories = categories,
                        existing = existingTransactions,
                        defaultAccountId = defaultAccountId,
                        today = today,
                    )
                }
            }
        }

        // Single-transaction path (or fallback if clause split found <1 amounts)
        if (drafts.isEmpty()) {
            val amt = extractAmountMinor(normalizedRaw) ?: extractAmountMinor(englishText) ?: 0L
            drafts += buildDraft(
                rawClause = normalizedRaw,
                englishClause = englishText,
                amountMinor = amt,
                fallbackDate = globalDate,
                fallbackPayment = globalPayment,
                currency = globalCurrency,
                categories = categories,
                existing = existingTransactions,
                defaultAccountId = defaultAccountId,
                today = today,
            )
        }

        return VoiceParseResult(
            rawTranscript = cleanedRaw,
            detectedLanguage = detected,
            translatedEnglish = englishText,
            translationSource = translationSource,
            drafts = drafts,
        )
    }

    private fun buildDraft(
        rawClause: String,
        englishClause: String,
        amountMinor: Long,
        fallbackDate: Long,
        fallbackPayment: String,
        currency: String,
        categories: List<CategoryEntity>,
        existing: List<TransactionEntity>,
        defaultAccountId: String,
        today: LocalDate,
    ): ParsedTransactionDraft {
        val combinedLower = "${rawClause.lowercase(Locale.ENGLISH)} ${englishClause.lowercase(Locale.ENGLISH)}"
        val matchedEntry = findBestLexiconEntry(rawClause, englishClause)
        val payment = extractPaymentMethod(rawClause) ?: extractPaymentMethod(englishClause) ?: fallbackPayment
        val epochDay = extractEpochDay(rawClause, today) ?: extractEpochDay(englishClause, today) ?: fallbackDate

        val customMatch = findBestCustomCategoryMatch(
            rawClause = rawClause,
            englishClause = englishClause,
            categories = categories,
            hintedType = when {
                OfflineLexicon.refundKeywords.any { combinedLower.contains(it.lowercase(Locale.ENGLISH)) } -> TransactionType.REFUND
                OfflineLexicon.transferKeywords.any { combinedLower.contains(it.lowercase(Locale.ENGLISH)) } -> TransactionType.TRANSFER
                OfflineLexicon.incomeKeywords.any { combinedLower.contains(it.lowercase(Locale.ENGLISH)) } -> TransactionType.INCOME
                else -> null
            },
        )

        val type = when {
            OfflineLexicon.refundKeywords.any { combinedLower.contains(it.lowercase(Locale.ENGLISH)) } -> TransactionType.REFUND
            OfflineLexicon.transferKeywords.any { combinedLower.contains(it.lowercase(Locale.ENGLISH)) } -> TransactionType.TRANSFER
            OfflineLexicon.incomeKeywords.any { combinedLower.contains(it.lowercase(Locale.ENGLISH)) } -> TransactionType.INCOME
            customMatch != null && customMatch.category.type == TransactionType.INCOME && matchedEntry == null -> TransactionType.INCOME
            matchedEntry?.suggestedType == TransactionType.INCOME -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        // Prefer custom user-added categories/subcategories whenever matched,
        // or exact full-phrase matches (e.g. a user-added subcategory inside a default category),
        // or default category word matches only when the built-in lexicon had no match.
        val useCustomMatch = customMatch != null && (
            !customMatch.category.isDefault ||
                customMatch.isExactPhrase ||
                matchedEntry == null
            )

        val finalCatId: String
        val finalCatName: String
        val finalSubcategory: String
        val description: String

        if (useCustomMatch && customMatch != null) {
            finalCatId = customMatch.category.id
            finalCatName = customMatch.category.name
            finalSubcategory = customMatch.subcategory.ifBlank { matchedEntry?.subcategory ?: "" }
            description = customMatch.subcategory.takeIf { it.isNotBlank() }
                ?: matchedEntry?.englishLabel
                ?: extractCleanEnglishDescription(englishClause)
                ?: customMatch.category.name
        } else {
            val resolvedCatId = matchedEntry?.categoryId ?: if (type == TransactionType.INCOME) "cat_salary" else "cat_other"
            val catEntity = categories.firstOrNull { !it.isDeleted && it.id == resolvedCatId }
                ?: categories.firstOrNull { !it.isDeleted && it.name.equals(matchedEntry?.englishLabel, ignoreCase = true) }
            finalCatId = catEntity?.id ?: resolvedCatId
            finalCatName = catEntity?.name ?: defaultCategoryName(resolvedCatId)
            finalSubcategory = matchedEntry?.subcategory ?: ""
            description = matchedEntry?.englishLabel
                ?: extractCleanEnglishDescription(englishClause)
                ?: if (type == TransactionType.INCOME) "Income" else "Expense"
        }

        val merchant = extractMerchant(englishClause)

        val hasAmount = amountMinor > 0L
        var confidence = 0.35f
        if (hasAmount) confidence += 0.35f
        if (useCustomMatch || matchedEntry != null) confidence += 0.20f
        if (extractPaymentMethod(rawClause) != null || extractPaymentMethod(englishClause) != null) confidence += 0.08f
        confidence = confidence.coerceIn(0.25f, 0.98f)

        val duplicate = hasAmount && FinancialEngine.isLikelyDuplicate(
            candidateAmountMinor = amountMinor,
            candidateDesc = description,
            candidateEpochDay = epochDay,
            existing = existing,
        )

        return ParsedTransactionDraft(
            type = type,
            amountMinor = amountMinor,
            currency = currency,
            description = description,
            categoryId = finalCatId,
            categoryName = finalCatName,
            subcategoryName = finalSubcategory,
            merchant = merchant,
            paymentMethod = payment,
            accountId = defaultAccountId,
            epochDay = epochDay,
            confidence = confidence,
            needsAmount = !hasAmount,
            isPossibleDuplicate = duplicate,
            originalClause = rawClause.trim(),
        )
    }

    private fun replaceSpokenNumbers(input: String): String {
        var out = input
        for ((word, digits) in OfflineLexicon.spokenNumberPhrases) {
            out = OfflineLexicon.replaceWholePhrase(out, word, " $digits ")
        }
        return out.replace(Regex("""\s+"""), " ").trim()
    }

    private fun splitClauses(text: String): List<String> =
        text.split(OfflineLexicon.clauseSplitRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    private fun extractAmountMinor(text: String): Long? {
        val matches = amountRegex.findAll(text).toList()
        if (matches.isEmpty()) return null
        val chosen = matches.firstOrNull { m ->
            val num = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: 0.0
            num > 0.0 && num != 2024.0 && num != 2025.0 && num != 2026.0 && num != 2027.0
        } ?: matches.first()

        val rawNum = chosen.groupValues[1].replace(",", "")
        val multiplier = when (chosen.groupValues[2].lowercase(Locale.ENGLISH)) {
            "k", "thousand", "hazaar", "hajar", "हजार" -> 1000.0
            "lakh", "lac", "लाख" -> 100000.0
            else -> 1.0
        }
        val base = rawNum.toDoubleOrNull() ?: return null
        val major = base * multiplier
        return (major * 100.0).toLong().takeIf { it > 0L }
    }

    private data class PhraseMatchScore(
        val score: Int,
        val isExactPhrase: Boolean,
    )

    private data class CustomCategoryMatch(
        val category: CategoryEntity,
        val subcategory: String,
        val score: Int,
        val isExactPhrase: Boolean,
    )

    private fun simpleStem(word: String): String = when {
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 3 && word.endsWith("es") -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }

    private fun matchesPhraseOrStem(rawLower: String, enLower: String, candidate: String): PhraseMatchScore {
        val clean = candidate.trim().lowercase(Locale.ENGLISH)
        if (clean.length < 2) return PhraseMatchScore(0, false)
        // 1. Exact phrase match (strongest signal)
        if (containsWordOrPhrase(rawLower, clean) || containsWordOrPhrase(enLower, clean)) {
            return PhraseMatchScore(clean.length + 10, true)
        }
        // 2. Split compound category names like "Pets & Animals" or "Home Maintenance"
        val words = clean.split(Regex("""[\s/&,\-]+"""))
            .map { it.trim() }
            .filter { it.length >= 3 && it !in setOf("and", "the", "for", "misc", "other", "fees", "bill", "bills") }
        var bestWordScore = 0
        for (w in words) {
            if (containsWordOrPhrase(rawLower, w) || containsWordOrPhrase(enLower, w)) {
                bestWordScore = maxOf(bestWordScore, w.length + 4)
            } else {
                val stem = simpleStem(w)
                if (stem.length >= 3 && (containsWordOrPhrase(rawLower, stem) || containsWordOrPhrase(enLower, stem))) {
                    bestWordScore = maxOf(bestWordScore, stem.length + 2)
                }
            }
        }
        return PhraseMatchScore(bestWordScore, false)
    }

    private fun containsWordOrPhrase(text: String, phrase: String): Boolean {
        if (!text.contains(phrase)) return false
        return if (phrase.length <= 4 && phrase.all { it.isLetterOrDigit() }) {
            shortWordRegex(phrase).containsMatchIn(text)
        } else {
            val escaped = Regex.escape(phrase)
            Regex("""(?<![\p{L}\p{M}\p{N}])$escaped(?![\p{L}\p{M}\p{N}])""").containsMatchIn(text)
        }
    }

    private val shortWordCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private fun shortWordRegex(word: String): Regex = shortWordCache.getOrPut(word) {
        Regex("""(?<![\p{L}\p{M}\p{N}])${Regex.escape(word)}(?![\p{L}\p{M}\p{N}])""")
    }

    private fun findBestCustomCategoryMatch(
        rawClause: String,
        englishClause: String,
        categories: List<CategoryEntity>,
        hintedType: String?,
    ): CustomCategoryMatch? {
        if (categories.isEmpty()) return null
        val lowerRaw = rawClause.lowercase(Locale.ENGLISH)
        val lowerEn = englishClause.lowercase(Locale.ENGLISH)
        val active = categories.filter { !it.isDeleted }
        var best: CustomCategoryMatch? = null

        for (cat in active) {
            // Skip clearly mismatched type only when the user explicitly spoke income/expense intent
            if (hintedType == TransactionType.INCOME && cat.type != TransactionType.INCOME) continue
            val customBonus = if (!cat.isDefault) 8 else 0

            // Check subcategories first (more specific)
            for (sub in cat.subcategories) {
                val match = matchesPhraseOrStem(lowerRaw, lowerEn, sub)
                if (match.score > 0) {
                    val total = match.score + customBonus + 6
                    if (best == null || total > best.score) {
                        best = CustomCategoryMatch(cat, sub, total, match.isExactPhrase)
                    }
                }
            }
            // Check category name itself
            val catMatch = matchesPhraseOrStem(lowerRaw, lowerEn, cat.name)
            if (catMatch.score > 0) {
                val total = catMatch.score + customBonus
                if (best == null || total > best.score) {
                    best = CustomCategoryMatch(cat, "", total, catMatch.isExactPhrase)
                }
            }
        }
        return best
    }

    private fun findBestLexiconEntry(rawClause: String, englishClause: String): LexiconEntry? {
        val lowerRaw = rawClause.lowercase(Locale.ENGLISH)
        val lowerEn = englishClause.lowercase(Locale.ENGLISH)
        var best: Pair<LexiconEntry, Int>? = null
        for (entry in OfflineLexicon.itemLexicon) {
            for (token in entry.tokens) {
                val lt = token.lowercase(Locale.ENGLISH)
                val isMatch = if (lt.length <= 3 && lt.all { it.isLetter() }) {
                    (lowerRaw.contains(lt) && shortWordRegex(lt).containsMatchIn(lowerRaw)) ||
                        (lowerEn.contains(lt) && shortWordRegex(lt).containsMatchIn(lowerEn))
                } else {
                    lowerRaw.contains(lt) || lowerEn.contains(lt)
                }
                if (isMatch) {
                    val score = lt.length
                    if (best == null || score > best.second) {
                        best = entry to score
                    }
                }
            }
        }
        return best?.first
    }

    private fun extractPaymentMethod(text: String): String? {
        val lower = text.lowercase(Locale.ENGLISH)
        for ((patterns, label) in OfflineLexicon.paymentMethodPatterns) {
            if (patterns.any { p -> lower.contains(p.lowercase(Locale.ENGLISH)) }) {
                return label
            }
        }
        return null
    }

    private fun extractEpochDay(text: String, today: LocalDate): Long? {
        val lower = text.lowercase(Locale.ENGLISH)
        return when {
            lower.contains("day before yesterday") || lower.contains("परवा") || lower.contains("परसों") || lower.contains("parva") || lower.contains("parso") ->
                today.minusDays(2).toEpochDay()
            lower.contains("yesterday") || lower.contains("काल") || lower.contains("कल") || lower.contains("kal") || lower.contains("kaal") ->
                today.minusDays(1).toEpochDay()
            lower.contains("tomorrow") || lower.contains("उद्या") || lower.contains("udya") ->
                today.plusDays(1).toEpochDay()
            lower.contains("today") || lower.contains("आज") || lower.contains("aaj") ->
                today.toEpochDay()
            lower.contains("last monday") || lower.contains("सोमवार") ->
                today.with(TemporalAdjusters.previous(DayOfWeek.MONDAY)).toEpochDay()
            lower.contains("last tuesday") || lower.contains("मंगळवार") || lower.contains("मंगलवार") ->
                today.with(TemporalAdjusters.previous(DayOfWeek.TUESDAY)).toEpochDay()
            lower.contains("last wednesday") || lower.contains("बुधवार") ->
                today.with(TemporalAdjusters.previous(DayOfWeek.WEDNESDAY)).toEpochDay()
            lower.contains("last thursday") || lower.contains("गुरुवार") ->
                today.with(TemporalAdjusters.previous(DayOfWeek.THURSDAY)).toEpochDay()
            lower.contains("last friday") || lower.contains("शुक्रवार") ->
                today.with(TemporalAdjusters.previous(DayOfWeek.FRIDAY)).toEpochDay()
            lower.contains("last saturday") || lower.contains("शनिवार") ->
                today.with(TemporalAdjusters.previous(DayOfWeek.SATURDAY)).toEpochDay()
            lower.contains("last sunday") || lower.contains("रविवार") ->
                today.with(TemporalAdjusters.previous(DayOfWeek.SUNDAY)).toEpochDay()
            else -> null
        }
    }

    private fun detectCurrency(raw: String, english: String, defaultCurrency: String): String {
        val combined = "$raw $english".lowercase(Locale.ENGLISH)
        return when {
            combined.contains("dollar") || combined.contains("usd") || combined.contains("$") -> "USD"
            combined.contains("euro") || combined.contains("eur") || combined.contains("€") -> "EUR"
            combined.contains("pound") || combined.contains("gbp") || combined.contains("£") -> "GBP"
            combined.contains("rupee") || combined.contains("rs") || combined.contains("₹") || combined.contains("रुपये") -> "INR"
            else -> defaultCurrency
        }
    }

    private fun extractCleanEnglishDescription(englishText: String): String? {
        val stopWords = setOf(
            "i", "spent", "paid", "for", "on", "at", "using", "via", "with", "in", "my", "the", "a", "an",
            "rupees", "rupee", "rs", "inr", "dollars", "today", "yesterday", "tomorrow", "upi", "cash",
            "card", "gpay", "phonepe", "paytm", "received", "got", "from", "to", "bought", "purchase",
            "credit", "debit", "bank", "transfer", "by", "this", "morning", "evening", "night",
        )
        val asciiWords = englishText
            .replace(amountRegex, " ")
            .replace(Regex("""[^a-zA-Z\s]"""), " ")
            .split(Regex("""\s+"""))
            .map { it.trim() }
            .filter { it.length >= 2 && it.lowercase(Locale.ENGLISH) !in stopWords }

        if (asciiWords.isEmpty()) return null
        return asciiWords.take(4).joinToString(" ").replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString()
        }
    }

    private fun extractMerchant(englishText: String): String {
        val match = Regex("""\bat\s+([A-Z][a-zA-Z0-9\s&]{2,24})""").find(englishText)
        return match?.groupValues?.get(1)?.trim() ?: ""
    }

    private fun defaultCategoryName(catId: String): String = when (catId) {
        "cat_food" -> "Food & Dining"
        "cat_groceries" -> "Groceries"
        "cat_transport" -> "Transportation"
        "cat_shopping" -> "Shopping"
        "cat_health" -> "Healthcare"
        "cat_housing" -> "Housing"
        "cat_education" -> "Education"
        "cat_entertainment" -> "Entertainment"
        "cat_salary" -> "Salary"
        "cat_freelance" -> "Freelance"
        "cat_business" -> "Business"
        "cat_investment" -> "Investment"
        "cat_cashback" -> "Cashback & Gifts"
        else -> "Other"
    }
}
