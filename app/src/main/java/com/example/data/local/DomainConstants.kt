package com.example.data.local

object SyncStatus {
    const val SYNCED = "SYNCED"
    const val PENDING_CREATE = "PENDING_CREATE"
    const val PENDING_UPDATE = "PENDING_UPDATE"
    const val PENDING_DELETE = "PENDING_DELETE"
}

object TransactionType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
    const val TRANSFER = "TRANSFER"
    const val REFUND = "REFUND"
    const val ADJUSTMENT = "ADJUSTMENT"
}

object TransactionSource {
    const val MANUAL = "MANUAL"
    const val VOICE = "VOICE"
    const val OCR = "OCR"
    const val IMPORT = "IMPORT"
    const val RECURRING = "RECURRING"
}

object AccountType {
    const val CASH = "CASH"
    const val SAVINGS = "SAVINGS"
    const val CURRENT = "CURRENT"
    const val CREDIT_CARD = "CREDIT_CARD"
    const val DEBIT_CARD = "DEBIT_CARD"
    const val UPI = "UPI"
    const val WALLET = "WALLET"
    const val INVESTMENT = "INVESTMENT"
}

object BudgetPeriod {
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"
    const val YEARLY = "YEARLY"
    const val CUSTOM = "CUSTOM"
}

object RecurrenceFrequency {
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
    const val MONTHLY = "MONTHLY"
    const val QUARTERLY = "QUARTERLY"
    const val YEARLY = "YEARLY"
}

object SpokenLang {
    const val AUTO = "auto"
    const val ENGLISH = "en"
    const val HINDI = "hi"
    const val MARATHI = "mr"
}

object TransferAmountMode {
    const val FIXED = "FIXED"
    const val PERCENT_SALARY = "PERCENT_SALARY"
}
