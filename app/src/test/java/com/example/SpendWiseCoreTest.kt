package com.example

import com.example.data.local.AccountEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.BudgetPeriod
import com.example.data.local.CategoryEntity
import com.example.data.local.DefaultCatalog
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringEntity
import com.example.data.local.SpokenLang
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.TransferAmountMode
import com.example.domain.FinancialEngine
import com.example.voice.OfflineVoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SpendWiseCoreTest {

    private val today = LocalDate.of(2026, 12, 24)
    private val categories = DefaultCatalog.defaultCategories()

    @Test
    fun englishVoiceCommand_extractsLunchAmountCategoryAndUpi() {
        val res = OfflineVoiceParser.parse(
            rawTranscript = "I spent 250 rupees on lunch at a restaurant using UPI.",
            selectedLang = SpokenLang.AUTO,
            categories = categories,
            today = today,
        )
        assertEquals(SpokenLang.ENGLISH, res.detectedLanguage)
        assertEquals(1, res.drafts.size)
        val draft = res.drafts.first()
        assertEquals(TransactionType.EXPENSE, draft.type)
        assertEquals(25000L, draft.amountMinor)
        assertEquals("UPI", draft.paymentMethod)
        assertEquals("cat_food", draft.categoryId)
        assertFalse(draft.needsAmount)
    }

    @Test
    fun marathiDevanagariVoice_translatesAndSavesInEnglish() {
        val res = OfflineVoiceParser.parse(
            rawTranscript = "मी आज जेवणासाठी UPI ने २५० रुपये खर्च केले",
            selectedLang = SpokenLang.AUTO,
            categories = categories,
            today = today,
        )
        assertEquals(SpokenLang.MARATHI, res.detectedLanguage)
        val draft = res.drafts.first()
        assertEquals(TransactionType.EXPENSE, draft.type)
        assertEquals(25000L, draft.amountMinor)
        assertEquals("UPI", draft.paymentMethod)
        assertEquals("Lunch", draft.description)
        assertEquals("cat_food", draft.categoryId)
        assertEquals(today.toEpochDay(), draft.epochDay)
    }

    @Test
    fun hindiDevanagariVoice_handlesYesterdayAndCashAndSpokenNumber() {
        val res = OfflineVoiceParser.parse(
            rawTranscript = "कल भाजी और दूध के लिए अडीचशे रुपये नकद दिए",
            selectedLang = SpokenLang.AUTO,
            categories = categories,
            today = today,
        )
        assertTrue(res.drafts.isNotEmpty())
        val first = res.drafts.first()
        assertEquals(25000L, first.amountMinor)
        assertEquals("Cash", first.paymentMethod)
        assertEquals(today.minusDays(1).toEpochDay(), first.epochDay)
    }

    @Test
    fun multiTransactionUtterance_splitsIntoTwoDrafts() {
        val res = OfflineVoiceParser.parse(
            rawTranscript = "Yesterday I spent 300 on dinner and 100 on tea.",
            selectedLang = SpokenLang.AUTO,
            categories = categories,
            today = today,
        )
        assertEquals(2, res.drafts.size)
        assertEquals(30000L, res.drafts[0].amountMinor)
        assertEquals("Dinner", res.drafts[0].description)
        assertEquals(10000L, res.drafts[1].amountMinor)
        assertEquals("Tea & snacks", res.drafts[1].description)
        assertEquals(today.minusDays(1).toEpochDay(), res.drafts[0].epochDay)
    }

    @Test
    fun marathiIncomeSalary_detectedAsIncome() {
        val res = OfflineVoiceParser.parse(
            rawTranscript = "मला आज पगार २५००० रुपये बँक खात्यात मिळाले",
            selectedLang = SpokenLang.AUTO,
            categories = categories,
            today = today,
        )
        assertEquals(SpokenLang.MARATHI, res.detectedLanguage)
        val draft = res.drafts.first()
        assertEquals(TransactionType.INCOME, draft.type)
        assertEquals(2_500_000L, draft.amountMinor)
        assertEquals("Salary", draft.description)
    }

    @Test
    fun transfersExcludedFromIncomeAndExpenses_andDerivedBalancesMatch() {
        val acc1 = AccountEntity(id = "a1", name = "Bank", openingBalanceMinor = 100_000L)
        val acc2 = AccountEntity(id = "a2", name = "Savings", openingBalanceMinor = 50_000L)
        val txs = listOf(
            TransactionEntity(accountId = "a1", type = TransactionType.INCOME, amountMinor = 50_000L, description = "Salary", categoryId = "cat_salary", transactionEpochDay = today.toEpochDay()),
            TransactionEntity(accountId = "a1", type = TransactionType.EXPENSE, amountMinor = 20_000L, description = "Groceries", categoryId = "cat_groceries", transactionEpochDay = today.toEpochDay()),
            TransactionEntity(accountId = "a1", type = TransactionType.TRANSFER, amountMinor = 30_000L, description = "Move", categoryId = "cat_other", transferGroupId = "g1", transferDirection = "OUT", transactionEpochDay = today.toEpochDay()),
            TransactionEntity(accountId = "a2", type = TransactionType.TRANSFER, amountMinor = 30_000L, description = "Move", categoryId = "cat_other", transferGroupId = "g1", transferDirection = "IN", transactionEpochDay = today.toEpochDay()),
        )
        val summary = FinancialEngine.computeSummary(txs, today.toEpochDay(), today.toEpochDay())
        assertEquals(50_000L, summary.incomeMinor)
        assertEquals(20_000L, summary.expenseMinor)
        assertEquals(30_000L, summary.savingsMinor)
        assertEquals(100_000L, FinancialEngine.deriveAccountBalance(acc1, txs))
        assertEquals(80_000L, FinancialEngine.deriveAccountBalance(acc2, txs))
    }

    @Test
    fun budgetAndEmiCalculationsAreExact() {
        val budget = BudgetEntity(name = "Food", amountMinor = 100_000L, categoryId = "cat_food", period = BudgetPeriod.MONTHLY, startEpochDay = today.toEpochDay())
        val txs = listOf(
            TransactionEntity(accountId = "a1", type = TransactionType.EXPENSE, amountMinor = 80_000L, description = "Dinner", categoryId = "cat_food", transactionEpochDay = today.toEpochDay()),
        )
        val status = FinancialEngine.evaluateBudget(budget, txs, today)
        assertEquals(80_000L, status.spentMinor)
        assertEquals(20_000L, status.remainingMinor)
        assertTrue(status.exceededThresholds.contains(75))

        val emi = FinancialEngine.calculateEmi(principalMinor = 10_000_000L, annualRateBps = 1000, tenureMonths = 12)
        assertTrue(emi.emiMinor > 800_000L && emi.totalInterestMinor > 0L)
    }

    @Test
    fun parseToMinorUnits_handlesDecimalsSafelyWithoutFloatingPointDrift() {
        assertEquals(25050L, FinancialEngine.parseToMinorUnits("250.50"))
        assertEquals(1999L, FinancialEngine.parseToMinorUnits("19.99"))
        assertEquals(1250000L, FinancialEngine.parseToMinorUnits("₹12,500"))
    }

    @Test
    fun salaryAutoSave_monthEndDay31_doesNotDriftAcrossFebruary() {
        val jan31 = LocalDate.of(2026, 1, 31)
        val feb = LocalDate.ofEpochDay(
            FinancialEngine.nextOccurrence(jan31.toEpochDay(), RecurrenceFrequency.MONTHLY, targetDayOfMonth = 31)
        )
        assertEquals(LocalDate.of(2026, 2, 28), feb)

        val mar = LocalDate.ofEpochDay(
            FinancialEngine.nextOccurrence(feb.toEpochDay(), RecurrenceFrequency.MONTHLY, targetDayOfMonth = 31)
        )
        assertEquals(LocalDate.of(2026, 3, 31), mar)

        val nextFromDec24 = LocalDate.ofEpochDay(
            FinancialEngine.firstDueEpochDayForDayOfMonth(dayOfMonth = 5, today = today)
        )
        assertEquals(LocalDate.of(2027, 1, 5), nextFromDec24)
    }

    @Test
    fun salaryAutoSave_resolvesFixedAndPercentageAmountsExactly() {
        val fixedRule = RecurringEntity(
            title = "Fixed Save",
            type = TransactionType.TRANSFER,
            amountMinor = 3_000_000L,
            accountId = "a1",
            toAccountId = "a2",
            categoryId = "cat_other",
            frequency = RecurrenceFrequency.MONTHLY,
            startEpochDay = today.toEpochDay(),
            nextDueEpochDay = today.toEpochDay(),
            amountMode = TransferAmountMode.FIXED,
            scheduleDayOfMonth = 1,
        )
        assertTrue(fixedRule.isAutoTransfer)
        assertEquals(3_000_000L, FinancialEngine.resolveAutoTransferAmountMinor(fixedRule, 10_000_000L))

        val pctBps = FinancialEngine.parsePercentToBps("12.5")
        assertEquals(1250, pctBps)
        val pctRule = fixedRule.copy(
            amountMode = TransferAmountMode.PERCENT_SALARY,
            percentageBps = pctBps!!,
            salaryBasisMinor = 0L,
        )
        // 12.5% of ₹80,000 (8,000,000 minor) = ₹10,000 (1,000,000 minor)
        assertEquals(1_000_000L, FinancialEngine.resolveAutoTransferAmountMinor(pctRule, 8_000_000L))
        // Missing salary basis safely resolves to 0L
        assertEquals(0L, FinancialEngine.resolveAutoTransferAmountMinor(pctRule, 0L))
        // Per-rule override takes precedence over profile salary
        assertEquals(1_250_000L, FinancialEngine.resolveAutoTransferAmountMinor(pctRule.copy(salaryBasisMinor = 10_000_000L), 8_000_000L))
    }

    @Test
    fun customExpenseCategory_detectedByVoiceInsteadOfOther() {
        val petsCat = CategoryEntity(
            id = "cat_pets",
            name = "Pets",
            type = TransactionType.EXPENSE,
            subcategoriesCsv = "Dog Food, Vet Visit",
            isDefault = false,
        )
        val gymCat = CategoryEntity(
            id = "cat_gym",
            name = "Gym",
            type = TransactionType.EXPENSE,
            subcategoriesCsv = "Whey Protein",
            isDefault = false,
        )
        val extendedCategories = categories + listOf(petsCat, gymCat)

        // Direct custom category name match
        val gymRes = OfflineVoiceParser.parse(
            rawTranscript = "Paid 2500 rupees for gym using UPI",
            selectedLang = SpokenLang.AUTO,
            categories = extendedCategories,
            today = today,
        )
        val gymDraft = gymRes.drafts.first()
        assertEquals("cat_gym", gymDraft.categoryId)
        assertEquals("Gym", gymDraft.categoryName)
        assertEquals(250_000L, gymDraft.amountMinor)

        // Custom subcategory match should beat generic lexicon 'Food'
        val dogFoodRes = OfflineVoiceParser.parse(
            rawTranscript = "Spent 850 on dog food by cash",
            selectedLang = SpokenLang.AUTO,
            categories = extendedCategories,
            today = today,
        )
        val dogDraft = dogFoodRes.drafts.first()
        assertEquals("cat_pets", dogDraft.categoryId)
        assertEquals("Pets", dogDraft.categoryName)
        assertEquals("Dog Food", dogDraft.subcategoryName)
        assertEquals("Dog Food", dogDraft.description)
        assertEquals("Cash", dogDraft.paymentMethod)

        // Plural/stem matching on custom category ("Pets" -> "pet")
        val petRes = OfflineVoiceParser.parse(
            rawTranscript = "Spent 400 on pet shampoo",
            selectedLang = SpokenLang.AUTO,
            categories = extendedCategories,
            today = today,
        )
        assertEquals("cat_pets", petRes.drafts.first().categoryId)
    }

    @Test
    fun customIncomeCategory_detectedByVoice() {
        val freelanceCat = CategoryEntity(
            id = "cat_freelance_design",
            name = "Freelance Design",
            type = TransactionType.INCOME,
            subcategoriesCsv = "UI Prototype",
            isDefault = false,
        )
        val res = OfflineVoiceParser.parse(
            rawTranscript = "Received 15000 rupees for freelance design",
            selectedLang = SpokenLang.AUTO,
            categories = categories + freelanceCat,
            today = today,
        )
        val draft = res.drafts.first()
        assertEquals(TransactionType.INCOME, draft.type)
        assertEquals("cat_freelance_design", draft.categoryId)
        assertEquals("Freelance Design", draft.categoryName)
        assertEquals(1_500_000L, draft.amountMinor)
    }
}
