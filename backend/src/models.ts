import mongoose, { Schema, Types } from "mongoose";

const syncBase = {
  userId: { type: Schema.Types.ObjectId, ref: "User", required: true, index: true },
  clientId: { type: String, required: true },
  createdAtMillis: { type: Number, required: true },
  updatedAtMillis: { type: Number, required: true, index: true },
  isDeleted: { type: Boolean, default: false },
};

const userSchema = new Schema(
  {
    googleId: { type: String, unique: true, sparse: true, index: true },
    email: { type: String, required: true, unique: true, lowercase: true, trim: true },
    passwordHash: { type: String, default: "", select: false },
    authProvider: { type: String, enum: ["google", "email", "both"], default: "email" },
    name: { type: String, required: true, trim: true },
    avatar: { type: String, default: "" },
    currency: { type: String, default: "INR" },
  },
  { timestamps: true }
);

const accountSchema = new Schema({
  ...syncBase,
  name: { type: String, required: true },
  type: { type: String, required: true },
  currency: { type: String, default: "INR" },
  openingBalanceMinor: { type: Number, required: true },
  creditLimitMinor: { type: Number, default: 0 },
  billingCycleDay: { type: Number, default: 1 },
  dueDay: { type: Number, default: 15 },
  colorHex: { type: String, default: "#182C2A" },
  archived: { type: Boolean, default: false },
});
accountSchema.index({ userId: 1, clientId: 1 }, { unique: true });

const categorySchema = new Schema({
  ...syncBase,
  name: { type: String, required: true },
  type: { type: String, required: true },
  iconKey: { type: String, default: "category" },
  colorHex: { type: String, default: "#607C74" },
  subcategoriesCsv: { type: String, default: "" },
  monthlyBudgetMinor: { type: Number, default: 0 },
  isDefault: { type: Boolean, default: false },
});
categorySchema.index({ userId: 1, clientId: 1 }, { unique: true });

const transactionSchema = new Schema({
  ...syncBase,
  accountId: { type: String, required: true, index: true },
  type: { type: String, required: true },
  amountMinor: { type: Number, required: true },
  currency: { type: String, default: "INR" },
  description: { type: String, required: true },
  categoryId: { type: String, required: true, index: true },
  subcategoryName: { type: String, default: "" },
  merchant: { type: String, default: "" },
  paymentMethod: { type: String, default: "UPI" },
  transactionEpochDay: { type: Number, required: true, index: true },
  transactionTimeMillis: { type: Number, required: true },
  notes: { type: String, default: "" },
  tagsCsv: { type: String, default: "" },
  originalTranscript: { type: String, default: "" },
  spokenLanguage: { type: String, default: "en" },
  source: { type: String, default: "MANUAL" },
  recurringId: { type: String, default: "" },
  transferGroupId: { type: String, default: "" },
  transferDirection: { type: String, default: "" },
});
transactionSchema.index({ userId: 1, clientId: 1 }, { unique: true });
transactionSchema.index({ userId: 1, transactionEpochDay: -1 });

const budgetSchema = new Schema({
  ...syncBase,
  name: { type: String, required: true },
  amountMinor: { type: Number, required: true },
  currency: { type: String, default: "INR" },
  categoryId: { type: String, default: "" },
  period: { type: String, default: "MONTHLY" },
  startEpochDay: { type: Number, required: true },
  endEpochDay: { type: Number, default: 0 },
  rolloverEnabled: { type: Boolean, default: false },
  alertThresholdsCsv: { type: String, default: "50,75,90,100" },
});
budgetSchema.index({ userId: 1, clientId: 1 }, { unique: true });

const recurringSchema = new Schema({
  ...syncBase,
  title: { type: String, required: true },
  type: { type: String, required: true },
  amountMinor: { type: Number, required: true },
  currency: { type: String, default: "INR" },
  accountId: { type: String, required: true },
  categoryId: { type: String, required: true },
  paymentMethod: { type: String, default: "UPI" },
  frequency: { type: String, required: true },
  startEpochDay: { type: Number, required: true },
  nextDueEpochDay: { type: Number, required: true },
  endEpochDay: { type: Number, default: 0 },
  lastGeneratedEpochDay: { type: Number, default: 0 },
  paused: { type: Boolean, default: false },
  notes: { type: String, default: "" },
  toAccountId: { type: String, default: "" },
  amountMode: { type: String, default: "FIXED" },
  percentageBps: { type: Number, default: 0 },
  salaryBasisMinor: { type: Number, default: 0 },
  scheduleDayOfMonth: { type: Number, default: 0 },
});
recurringSchema.index({ userId: 1, clientId: 1 }, { unique: true });

const goalSchema = new Schema({
  ...syncBase,
  name: { type: String, required: true },
  description: { type: String, default: "" },
  targetAmountMinor: { type: Number, required: true },
  savedAmountMinor: { type: Number, default: 0 },
  currency: { type: String, default: "INR" },
  targetEpochDay: { type: Number, required: true },
  monthlyContributionMinor: { type: Number, default: 0 },
  iconKey: { type: String, default: "savings" },
  colorHex: { type: String, default: "#16A36A" },
});
goalSchema.index({ userId: 1, clientId: 1 }, { unique: true });

const debtSchema = new Schema({
  ...syncBase,
  name: { type: String, required: true },
  lender: { type: String, default: "" },
  principalMinor: { type: Number, required: true },
  remainingMinor: { type: Number, required: true },
  interestRateBps: { type: Number, default: 0 },
  tenureMonths: { type: Number, default: 12 },
  emiMinor: { type: Number, default: 0 },
  nextDueEpochDay: { type: Number, default: 0 },
  currency: { type: String, default: "INR" },
});
debtSchema.index({ userId: 1, clientId: 1 }, { unique: true });

const notificationSchema = new Schema({
  ...syncBase,
  title: { type: String, required: true },
  message: { type: String, required: true },
  type: { type: String, default: "INFO" },
  isRead: { type: Boolean, default: false },
});
notificationSchema.index({ userId: 1, clientId: 1 }, { unique: true });

const auditLogSchema = new Schema(
  {
    userId: { type: Schema.Types.ObjectId, ref: "User", required: true, index: true },
    action: { type: String, required: true },
    meta: { type: Schema.Types.Mixed, default: {} },
  },
  { timestamps: true }
);

export const UserModel = mongoose.model("User", userSchema);
export const AccountModel = mongoose.model("Account", accountSchema);
export const CategoryModel = mongoose.model("Category", categorySchema);
export const TransactionModel = mongoose.model("Transaction", transactionSchema);
export const BudgetModel = mongoose.model("Budget", budgetSchema);
export const RecurringModel = mongoose.model("RecurringTransaction", recurringSchema);
export const GoalModel = mongoose.model("SavingsGoal", goalSchema);
export const DebtModel = mongoose.model("Debt", debtSchema);
export const NotificationModel = mongoose.model("Notification", notificationSchema);
export const AuditLogModel = mongoose.model("AuditLog", auditLogSchema);
export type ObjectId = Types.ObjectId;
