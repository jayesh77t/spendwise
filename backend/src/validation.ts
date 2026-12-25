import { z } from "zod";

const base = {
  clientId: z.string().min(1).max(120),
  createdAtMillis: z.number().int().nonnegative(),
  updatedAtMillis: z.number().int().nonnegative(),
  isDeleted: z.boolean().default(false),
};

export const googleAuthSchema = z.object({
  idToken: z.string().min(20).max(4096),
});

export const emailRegisterSchema = z.object({
  name: z.string().trim().min(1, "Name is required").max(80),
  email: z.string().trim().email("Enter a valid email address").max(160).transform((v) => v.toLowerCase()),
  password: z.string().min(8, "Password must be at least 8 characters").max(128),
});

export const emailLoginSchema = z.object({
  email: z.string().trim().email("Enter a valid email address").max(160).transform((v) => v.toLowerCase()),
  password: z.string().min(1, "Password is required").max(128),
});

export const syncPayloadSchema = z.object({
  accounts: z.array(
    z.object({
      ...base,
      name: z.string().min(1).max(80),
      type: z.string().min(1).max(32),
      currency: z.string().min(3).max(5).default("INR"),
      openingBalanceMinor: z.number().int(),
      creditLimitMinor: z.number().int().nonnegative().default(0),
      billingCycleDay: z.number().int().min(1).max(31).default(1),
      dueDay: z.number().int().min(1).max(31).default(15),
      colorHex: z.string().max(16).default("#182C2A"),
      archived: z.boolean().default(false),
    })
  ).max(200).default([]),
  categories: z.array(
    z.object({
      ...base,
      name: z.string().min(1).max(60),
      type: z.enum(["EXPENSE", "INCOME"]),
      iconKey: z.string().max(40).default("category"),
      colorHex: z.string().max(16).default("#607C74"),
      subcategoriesCsv: z.string().max(500).default(""),
      monthlyBudgetMinor: z.number().int().nonnegative().default(0),
      isDefault: z.boolean().default(false),
    })
  ).max(200).default([]),
  transactions: z.array(
    z.object({
      ...base,
      accountId: z.string().min(1).max(120),
      type: z.enum(["EXPENSE", "INCOME", "TRANSFER", "REFUND", "ADJUSTMENT"]),
      amountMinor: z.number().int().nonnegative(),
      currency: z.string().min(3).max(5).default("INR"),
      description: z.string().min(1).max(200),
      categoryId: z.string().min(1).max(120),
      subcategoryName: z.string().max(80).default(""),
      merchant: z.string().max(120).default(""),
      paymentMethod: z.string().max(40).default("UPI"),
      transactionEpochDay: z.number().int(),
      transactionTimeMillis: z.number().int().nonnegative(),
      notes: z.string().max(600).default(""),
      tagsCsv: z.string().max(300).default(""),
      originalTranscript: z.string().max(600).default(""),
      spokenLanguage: z.enum(["en", "hi", "mr", "auto"]).default("en"),
      source: z.enum(["MANUAL", "VOICE", "OCR", "IMPORT", "RECURRING"]).default("MANUAL"),
      recurringId: z.string().max(120).default(""),
      transferGroupId: z.string().max(120).default(""),
      transferDirection: z.enum(["", "IN", "OUT"]).default(""),
    })
  ).max(500).default([]),
  budgets: z.array(
    z.object({
      ...base,
      name: z.string().min(1).max(80),
      amountMinor: z.number().int().nonnegative(),
      currency: z.string().min(3).max(5).default("INR"),
      categoryId: z.string().max(120).default(""),
      period: z.enum(["DAILY", "WEEKLY", "MONTHLY", "YEARLY", "CUSTOM"]),
      startEpochDay: z.number().int(),
      endEpochDay: z.number().int().default(0),
      rolloverEnabled: z.boolean().default(false),
      alertThresholdsCsv: z.string().max(60).default("50,75,90,100"),
    })
  ).max(100).default([]),
  recurring: z.array(
    z.object({
      ...base,
      title: z.string().min(1).max(100),
      type: z.enum(["EXPENSE", "INCOME", "TRANSFER"]),
      amountMinor: z.number().int().nonnegative(),
      currency: z.string().min(3).max(5).default("INR"),
      accountId: z.string().min(1).max(120),
      categoryId: z.string().min(1).max(120),
      paymentMethod: z.string().max(40).default("UPI"),
      frequency: z.enum(["DAILY", "WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY"]),
      startEpochDay: z.number().int(),
      nextDueEpochDay: z.number().int(),
      endEpochDay: z.number().int().default(0),
      lastGeneratedEpochDay: z.number().int().default(0),
      paused: z.boolean().default(false),
      notes: z.string().max(400).default(""),
      toAccountId: z.string().max(120).default(""),
      amountMode: z.enum(["FIXED", "PERCENT_SALARY"]).default("FIXED"),
      percentageBps: z.number().int().min(0).max(10000).default(0),
      salaryBasisMinor: z.number().int().nonnegative().default(0),
      scheduleDayOfMonth: z.number().int().min(0).max(31).default(0),
    })
  ).max(200).default([]),
  goals: z.array(
    z.object({
      ...base,
      name: z.string().min(1).max(80),
      description: z.string().max(300).default(""),
      targetAmountMinor: z.number().int().nonnegative(),
      savedAmountMinor: z.number().int().nonnegative().default(0),
      currency: z.string().min(3).max(5).default("INR"),
      targetEpochDay: z.number().int(),
      monthlyContributionMinor: z.number().int().nonnegative().default(0),
      iconKey: z.string().max(40).default("savings"),
      colorHex: z.string().max(16).default("#16A36A"),
    })
  ).max(100).default([]),
  debts: z.array(
    z.object({
      ...base,
      name: z.string().min(1).max(80),
      lender: z.string().max(100).default(""),
      principalMinor: z.number().int().nonnegative(),
      remainingMinor: z.number().int().nonnegative(),
      interestRateBps: z.number().int().nonnegative().default(0),
      tenureMonths: z.number().int().positive().default(12),
      emiMinor: z.number().int().nonnegative().default(0),
      nextDueEpochDay: z.number().int().default(0),
      currency: z.string().min(3).max(5).default("INR"),
    })
  ).max(100).default([]),
  notifications: z.array(
    z.object({
      ...base,
      title: z.string().min(1).max(120),
      message: z.string().max(500).default(""),
      type: z.string().max(30).default("INFO"),
      isRead: z.boolean().default(false),
    })
  ).max(300).default([]),
});
