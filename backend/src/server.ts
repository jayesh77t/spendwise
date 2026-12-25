import "dotenv/config";
import crypto from "crypto";
import { promisify } from "util";
import express, { Request, Response, NextFunction } from "express";
import cors from "cors";
import helmet from "helmet";
import rateLimit from "express-rate-limit";
import mongoose, { Model } from "mongoose";
import jwt from "jsonwebtoken";
import { OAuth2Client } from "google-auth-library";
import {
  UserModel,
  AccountModel,
  CategoryModel,
  TransactionModel,
  BudgetModel,
  RecurringModel,
  GoalModel,
  DebtModel,
  NotificationModel,
  AuditLogModel,
} from "./models";
import { emailLoginSchema, emailRegisterSchema, googleAuthSchema, syncPayloadSchema } from "./validation";

const scryptAsync = promisify(crypto.scrypt);
const STARTED_AT = Date.now();

const PORT = Number(process.env.PORT || 4000);
const MONGODB_URI = (process.env.MONGODB_URI || "").trim();
const GOOGLE_WEB_CLIENT_ID = (process.env.GOOGLE_WEB_CLIENT_ID || "").trim();
const JWT_SECRET = (process.env.JWT_SECRET || "").trim() || crypto.randomBytes(32).toString("hex");
const ALLOWED_ORIGINS = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

if (process.env.VERCEL && !process.env.JWT_SECRET) {
  console.warn("JWT_SECRET is not set on Vercel — sessions will reset on cold starts.");
}

// Keep a cached connection promise across warm serverless invocations
const globalForMongo = globalThis as typeof globalThis & {
  __spendwiseMongoPromise?: Promise<typeof mongoose> | null;
  __spendwiseLastMongoError?: string;
};
globalForMongo.__spendwiseLastMongoError = "";

async function ensureMongoConnected(): Promise<{ ok: boolean; error: string }> {
  if (!MONGODB_URI) {
    const err = "MONGODB_URI is not configured on the server.";
    globalForMongo.__spendwiseLastMongoError = err;
    return { ok: false, error: err };
  }
  if (mongoose.connection.readyState === 1) {
    globalForMongo.__spendwiseLastMongoError = "";
    return { ok: true, error: "" };
  }
  try {
    if (!globalForMongo.__spendwiseMongoPromise) {
      globalForMongo.__spendwiseMongoPromise = mongoose.connect(MONGODB_URI, {
        serverSelectionTimeoutMS: 8000,
        connectTimeoutMS: 8000,
        socketTimeoutMS: 20000,
        maxPoolSize: 5,
      });
    }
    await globalForMongo.__spendwiseMongoPromise;
    globalForMongo.__spendwiseLastMongoError = "";
    return { ok: true, error: "" };
  } catch (err: any) {
    // Reset cached promise so the next request can retry cleanly
    globalForMongo.__spendwiseMongoPromise = null;
    const rawMsg = String(err?.message || "Connection failed");
    const safeMsg = rawMsg
      .replace(/mongodb(\+srv)?:\/\/[^\s@]+@/gi, "mongodb$1://***@")
      .slice(0, 180);
    globalForMongo.__spendwiseLastMongoError = safeMsg;
    console.error("MongoDB Atlas connection failed:", safeMsg);
    return { ok: false, error: safeMsg };
  }
}

const googleClient = new OAuth2Client(GOOGLE_WEB_CLIENT_ID);

interface AuthedRequest extends Request {
  userId?: string;
}

const app = express();
app.set("trust proxy", 1);
app.use(helmet());
app.use(
  cors({
    origin: (origin, callback) => {
      if (!origin || ALLOWED_ORIGINS.includes(origin)) {
        return callback(null, true);
      }
      return callback(new Error("Origin not allowed"));
    },
    credentials: true,
  })
);
app.use(express.json({ limit: "2mb" }));

const authLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 30,
  standardHeaders: true,
  legacyHeaders: false,
  validate: { xForwardedForHeader: false },
  message: { error: "Too many auth attempts. Please wait a few minutes and try again." },
});
const emailAuthLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 20,
  standardHeaders: true,
  legacyHeaders: false,
  validate: { xForwardedForHeader: false },
  message: { error: "Too many sign-in attempts. Please wait a few minutes and try again." },
});
const syncLimiter = rateLimit({
  windowMs: 60 * 1000,
  max: 60,
  standardHeaders: true,
  legacyHeaders: false,
  validate: { xForwardedForHeader: false },
});

async function hashPassword(password: string): Promise<string> {
  const salt = crypto.randomBytes(16).toString("hex");
  const derived = (await scryptAsync(password, salt, 64)) as Buffer;
  return `${salt}:${derived.toString("hex")}`;
}

async function verifyPassword(password: string, storedHash: string): Promise<boolean> {
  const parts = storedHash.split(":");
  if (parts.length !== 2) return false;
  const [salt, keyHex] = parts;
  if (!salt || !keyHex) return false;
  const expected = Buffer.from(keyHex, "hex");
  const derived = (await scryptAsync(password, salt, expected.length)) as Buffer;
  if (derived.length !== expected.length) return false;
  return crypto.timingSafeEqual(derived, expected);
}

function issueAuthResponse(res: Response, user: any, statusCode = 200) {
  const token = jwt.sign({ sub: String(user._id) }, JWT_SECRET, { expiresIn: "30d" });
  res.status(statusCode).json({
    token,
    user: {
      id: String(user._id),
      email: user.email,
      name: user.name,
      avatar: user.avatar || "",
      currency: user.currency || "INR",
      authProvider: user.authProvider || "email",
    },
  });
}

async function measureDbPing(): Promise<{ state: string; pingMs: number }> {
  const rs = mongoose.connection.readyState;
  const state =
    rs === 1 ? "connected" : rs === 2 ? "connecting" : rs === 3 ? "disconnecting" : "disconnected";
  if (rs !== 1 || !mongoose.connection.db) {
    return { state, pingMs: -1 };
  }
  const start = Date.now();
  try {
    await mongoose.connection.db.admin().command({ ping: 1 });
    return { state: "connected", pingMs: Date.now() - start };
  } catch {
    return { state: "degraded", pingMs: -1 };
  }
}

function requireAuth(req: AuthedRequest, res: Response, next: NextFunction) {
  const header = req.headers.authorization || "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!token) {
    res.status(401).json({ error: "Missing authorization token" });
    return;
  }
  try {
    const decoded = jwt.verify(token, JWT_SECRET) as { sub: string };
    if (!decoded?.sub || !mongoose.isValidObjectId(decoded.sub)) {
      res.status(401).json({ error: "Invalid token subject" });
      return;
    }
    req.userId = decoded.sub;
    next();
  } catch {
    res.status(401).json({ error: "Invalid or expired session" });
  }
}

async function requireDatabase(_req: Request, res: Response, next: NextFunction) {
  const conn = await ensureMongoConnected();
  if (!conn.ok) {
    const detail = !MONGODB_URI
      ? "MONGODB_URI is not set in Vercel/server environment variables."
      : "MongoDB Atlas is connecting or unreachable. Verify MONGODB_URI and allow 0.0.0.0/0 in Atlas Network Access.";
    res.status(503).json({
      error: detail,
    });
    return;
  }
  next();
}

async function upsertBatch(
  model: Model<any>,
  userId: string,
  items: Array<{ clientId: string; updatedAtMillis: number; [k: string]: any }>
): Promise<number> {
  if (!items.length) return 0;
  let count = 0;
  for (const item of items) {
    const existing = await model
      .findOne({ userId, clientId: item.clientId })
      .select("updatedAtMillis")
      .lean<{ updatedAtMillis: number }>();
    if (!existing || item.updatedAtMillis >= existing.updatedAtMillis) {
      await model.findOneAndUpdate(
        { userId, clientId: item.clientId },
        { $set: { ...item, userId } },
        { upsert: true, new: true }
      );
      count++;
    }
  }
  return count;
}

app.get("/", (_req, res) => {
  res.json({
    ok: true,
    service: "SpendWise MongoDB Atlas Sync API",
    health: "/api/health",
    googleAuthEnabled: Boolean(GOOGLE_WEB_CLIENT_ID),
    emailAuthEnabled: true,
  });
});

app.get("/api/health", async (_req, res) => {
  if (mongoose.connection.readyState !== 1) {
    await ensureMongoConnected();
  }
  const dbStatus = await measureDbPing();
  const isHealthy = dbStatus.state === "connected";
  res.status(isHealthy ? 200 : 503).json({
    ok: isHealthy,
    status: isHealthy ? "healthy" : dbStatus.state === "connecting" ? "connecting" : "degraded",
    db: dbStatus.state,
    dbPingMs: dbStatus.pingMs,
    uptimeSeconds: Math.floor((Date.now() - STARTED_AT) / 1000),
    serverTimeMillis: Date.now(),
    googleAuthEnabled: Boolean(GOOGLE_WEB_CLIENT_ID),
    emailAuthEnabled: true,
    mongoUriConfigured: Boolean(MONGODB_URI),
    error: isHealthy ? "" : globalForMongo.__spendwiseLastMongoError || "",
  });
});

app.post("/api/auth/register", emailAuthLimiter, requireDatabase, async (req, res) => {
  const parsed = emailRegisterSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: parsed.error.issues[0]?.message || "Invalid registration details" });
    return;
  }
  const { name, email, password } = parsed.data;
  try {
    const existing = await UserModel.findOne({ email }).lean();
    if (existing) {
      res.status(409).json({ error: "An account with this email already exists. Please sign in instead." });
      return;
    }
    const passwordHash = await hashPassword(password);
    const user = await UserModel.create({
      name,
      email,
      passwordHash,
      authProvider: "email",
    });
    await AuditLogModel.create({ userId: user._id, action: "AUTH_EMAIL_REGISTER" });
    issueAuthResponse(res, user, 201);
  } catch (err: any) {
    if (err?.code === 11000) {
      res.status(409).json({ error: "An account with this email already exists." });
      return;
    }
    res.status(500).json({ error: "Could not create account. Please try again." });
  }
});

app.post("/api/auth/login", emailAuthLimiter, requireDatabase, async (req, res) => {
  const parsed = emailLoginSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: parsed.error.issues[0]?.message || "Invalid login details" });
    return;
  }
  const { email, password } = parsed.data;
  const user = await UserModel.findOne({ email }).select("+passwordHash");
  if (!user || !user.passwordHash) {
    res.status(401).json({
      error: "Invalid email or password. If you created your account with Google, use Sign in with Google.",
    });
    return;
  }
  const valid = await verifyPassword(password, user.passwordHash);
  if (!valid) {
    res.status(401).json({ error: "Invalid email or password." });
    return;
  }
  await AuditLogModel.create({ userId: user._id, action: "AUTH_EMAIL_LOGIN" });
  issueAuthResponse(res, user);
});

app.post("/api/auth/google", authLimiter, requireDatabase, async (req, res) => {
  const parsed = googleAuthSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: "Invalid Google ID token payload" });
    return;
  }
  if (!GOOGLE_WEB_CLIENT_ID) {
    res.status(503).json({ error: "Server GOOGLE_WEB_CLIENT_ID is not configured" });
    return;
  }
  try {
    const ticket = await googleClient.verifyIdToken({
      idToken: parsed.data.idToken,
      audience: GOOGLE_WEB_CLIENT_ID,
    });
    const payload = ticket.getPayload();
    if (!payload?.sub || !payload.email) {
      res.status(401).json({ error: "Unverified Google identity" });
      return;
    }

    const emailNormalized = payload.email.trim().toLowerCase();
    let user = await UserModel.findOne({ googleId: payload.sub });

    if (!user && payload.email_verified) {
      const byEmail = await UserModel.findOne({ email: emailNormalized });
      if (byEmail) {
        byEmail.googleId = payload.sub;
        byEmail.authProvider = byEmail.authProvider === "email" ? "both" : byEmail.authProvider;
        if (!byEmail.avatar && payload.picture) byEmail.avatar = payload.picture;
        user = await byEmail.save();
      }
    }

    if (!user) {
      user = await UserModel.create({
        googleId: payload.sub,
        email: emailNormalized,
        name: payload.name || emailNormalized.split("@")[0],
        avatar: payload.picture || "",
        authProvider: "google",
      });
    } else if (user.email !== emailNormalized || (payload.picture && user.avatar !== payload.picture)) {
      user.email = emailNormalized;
      if (payload.name) user.name = payload.name;
      if (payload.picture) user.avatar = payload.picture;
      await user.save();
    }

    await AuditLogModel.create({ userId: user._id, action: "AUTH_GOOGLE_LOGIN" });
    issueAuthResponse(res, user);
  } catch (err: any) {
    const raw = String(err?.message || "").toLowerCase();
    const detail = raw.includes("audience") || raw.includes("recipient")
      ? "Google token audience mismatch — ensure GOOGLE_WEB_CLIENT_ID on Vercel matches the Android app exactly."
      : raw.includes("expired") || raw.includes("used too late")
        ? "Google sign-in token expired. Please try again."
        : "Google token verification failed on the server.";
    res.status(401).json({ error: detail });
  }
});

app.get("/api/auth/me", requireAuth, requireDatabase, async (req: AuthedRequest, res) => {
  const user = await UserModel.findById(req.userId).lean();
  if (!user) {
    res.status(404).json({ error: "User not found" });
    return;
  }
  res.json({
    id: String(user._id),
    email: user.email,
    name: user.name,
    avatar: user.avatar || "",
    currency: user.currency || "INR",
    authProvider: user.authProvider || "email",
  });
});

app.delete("/api/auth/account", requireAuth, requireDatabase, async (req: AuthedRequest, res) => {
  const userId = req.userId!;
  await Promise.all([
    AccountModel.deleteMany({ userId }),
    CategoryModel.deleteMany({ userId }),
    TransactionModel.deleteMany({ userId }),
    BudgetModel.deleteMany({ userId }),
    RecurringModel.deleteMany({ userId }),
    GoalModel.deleteMany({ userId }),
    DebtModel.deleteMany({ userId }),
    NotificationModel.deleteMany({ userId }),
    AuditLogModel.deleteMany({ userId }),
    UserModel.findByIdAndDelete(userId),
  ]);
  res.json({ ok: true, deleted: true });
});

app.get("/api/sync/diagnostics", requireAuth, requireDatabase, syncLimiter, async (req: AuthedRequest, res) => {
  const userId = req.userId!;
  const activeFilter = { userId, isDeleted: false };
  const [
    dbStatus,
    user,
    accounts,
    categories,
    transactions,
    budgets,
    recurring,
    goals,
    debts,
    notifications,
    lastPush,
  ] = await Promise.all([
    measureDbPing(),
    UserModel.findById(userId).select("email authProvider").lean(),
    AccountModel.countDocuments(activeFilter),
    CategoryModel.countDocuments(activeFilter),
    TransactionModel.countDocuments(activeFilter),
    BudgetModel.countDocuments(activeFilter),
    RecurringModel.countDocuments(activeFilter),
    GoalModel.countDocuments(activeFilter),
    DebtModel.countDocuments(activeFilter),
    NotificationModel.countDocuments(activeFilter),
    AuditLogModel.findOne({ userId, action: "SYNC_PUSH" }).sort({ createdAt: -1 }).lean<{ createdAt?: Date }>(),
  ]);

  const counts = {
    accounts,
    categories,
    transactions,
    budgets,
    recurring,
    goals,
    debts,
    notifications,
  };
  const totalDocuments = Object.values(counts).reduce((sum, n) => sum + n, 0);

  res.json({
    serverTimeMillis: Date.now(),
    db: dbStatus.state,
    dbPingMs: dbStatus.pingMs,
    uptimeSeconds: Math.floor((Date.now() - STARTED_AT) / 1000),
    email: user?.email || "",
    authProvider: user?.authProvider || "email",
    counts,
    totalDocuments,
    lastPushAtMillis: lastPush?.createdAt ? new Date(lastPush.createdAt).getTime() : 0,
  });
});

app.post("/api/sync/push", requireAuth, requireDatabase, syncLimiter, async (req: AuthedRequest, res) => {
  const parsed = syncPayloadSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: "Invalid sync payload" });
    return;
  }
  const userId = req.userId!;
  const data = parsed.data;
  const acceptedCounts = {
    accounts: await upsertBatch(AccountModel, userId, data.accounts),
    categories: await upsertBatch(CategoryModel, userId, data.categories),
    transactions: await upsertBatch(TransactionModel, userId, data.transactions),
    budgets: await upsertBatch(BudgetModel, userId, data.budgets),
    recurring: await upsertBatch(RecurringModel, userId, data.recurring),
    goals: await upsertBatch(GoalModel, userId, data.goals),
    debts: await upsertBatch(DebtModel, userId, data.debts),
    notifications: await upsertBatch(NotificationModel, userId, data.notifications),
  };

  await AuditLogModel.create({ userId, action: "SYNC_PUSH", meta: acceptedCounts });
  res.json({ ok: true, syncedAtMillis: Date.now(), acceptedCounts });
});

app.get("/api/sync/pull", requireAuth, requireDatabase, syncLimiter, async (req: AuthedRequest, res) => {
  const userId = req.userId!;
  const sinceRaw = Number(req.query.since ?? 0);
  const since = Number.isFinite(sinceRaw) && sinceRaw >= 0 ? sinceRaw : 0;
  const filter = { userId, updatedAtMillis: { $gt: since } };
  const projection = { _id: 0, __v: 0, userId: 0 };

  const [accounts, categories, transactions, budgets, recurring, goals, debts, notifications] = await Promise.all([
    AccountModel.find(filter, projection).lean(),
    CategoryModel.find(filter, projection).lean(),
    TransactionModel.find(filter, projection).lean(),
    BudgetModel.find(filter, projection).lean(),
    RecurringModel.find(filter, projection).lean(),
    GoalModel.find(filter, projection).lean(),
    DebtModel.find(filter, projection).lean(),
    NotificationModel.find(filter, projection).lean(),
  ]);

  res.json({
    serverTimeMillis: Date.now(),
    accounts,
    categories,
    transactions,
    budgets,
    recurring,
    goals,
    debts,
    notifications,
  });
});

app.use((err: Error, _req: Request, res: Response, _next: NextFunction) => {
  console.error("API error:", err.message);
  res.status(500).json({ error: "Internal server error" });
});

let retryTimer: NodeJS.Timeout | null = null;
async function connectMongoWithRetry() {
  if (!MONGODB_URI) {
    console.warn("MONGODB_URI is not set. /api/health will report disconnected until configured.");
    return;
  }
  const conn = await ensureMongoConnected();
  if (conn.ok) {
    console.log("Connected to MongoDB Atlas");
  } else if (!retryTimer && !process.env.VERCEL) {
    retryTimer = setTimeout(() => {
      retryTimer = null;
      void connectMongoWithRetry();
    }, 10000);
  }
}

export default app;

if (!process.env.VERCEL) {
  const server = app.listen(PORT, "0.0.0.0", () => {
    console.log(`SpendWise API listening on 0.0.0.0:${PORT}`);
    void connectMongoWithRetry();
  });

  const shutdown = (signal: string) => {
    console.log(`Received ${signal}, shutting down gracefully...`);
    if (retryTimer) clearTimeout(retryTimer);
    server.close(async () => {
      try {
        await mongoose.disconnect();
      } catch {
        // ignore disconnect errors during shutdown
      }
      process.exit(0);
    });
    setTimeout(() => process.exit(1), 10000).unref();
  };

  process.on("SIGTERM", () => shutdown("SIGTERM"));
  process.on("SIGINT", () => shutdown("SIGINT"));
}
