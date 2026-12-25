# Vercel Backend Build & Routing Fix

This fix resolves the TypeScript compilation error blocking your Vercel deployment and cleans up the rewrite warning so all API routes reach the Express app with their exact paths.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> **Root Cause Found in Your Vercel Build Log**
> - **Compile Error (`TS2367`):** After checking that the MongoDB connection isn't ready yet and awaiting reconnection, TypeScript still assumes the connection state couldn't have changed and rejects the second check against `1`.
> - **Vercel Rewrite Warning:** Vercel CLI 69.8.0 automatically detects Express backends, so the catch-all rewrite in the Vercel config triggers a warning and risks rewriting incoming paths away from `/api/*`.

---

## 1. Overview & Core Concept

- **What It Does:** Fixes the server-side database readiness check so `tsc` builds cleanly on Vercel, and removes the conflicting rewrite rule so Vercel routes `/`, `/api/health`, `/api/auth/*`, and `/api/sync/*` directly to Express.
- **Target Audience / Persona:** SpendWise backend hosted on Vercel.
- **Key Value:** Unblocks deployment immediately and guarantees reliable request routing + live MongoDB Atlas diagnostics.

---

## 2. User Experience & Visual Design

- No visual changes to the Android app are needed.
- Once redeployed to Vercel:
  - Opening the root URL returns a JSON service status banner.
  - Opening `/api/health` connects to MongoDB Atlas on demand and returns `"db": "connected"` (or a sanitized connection error reason).
  - Email registration, Email sign-in, Google Sign-In, and cloud sync work end to end.

---

## 3. Key Product Decisions & Trade-Offs

- **Rely on the Connection Helper's Result**
  - *Chosen Approach:* Let the cached connection helper perform the fresh readiness check internally and trust its returned `{ ok, error }` result instead of repeating a narrowed `readyState === 1` comparison in the middleware.
  - *Why:* Eliminates the TypeScript narrowing error cleanly without unsafe casts, and keeps connection checks in one single place.
  - *Alternatives Considered:* Casting `readyState as number` (works, but less clean than trusting the helper return value).

- **Native Vercel Express Routing**
  - *Chosen Approach:* Remove the catch-all `rewrites` rule from the Vercel config and keep the default Express export so Vercel routes requests natively with their original paths intact.
  - *Why:* Clears the Vercel CLI 69.8.0 backend rewrite warning and prevents `/api/*` paths from being altered into `/api/index`.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

```text
┌────────────────────────────┐
│  Incoming Vercel Request   │
│  (/, /api/health, /api/*)  │
└─────────────┬──────────────┘
              ▼
┌────────────────────────────┐
│  Vercel Express Runtime    │
│  (No catch-all rewrite)    │
└─────────────┬──────────────┘
              ▼
┌────────────────────────────┐
│  requireDatabase Guard     │
│  • Calls cached connector  │
│  • Checks returned ok flag │
└─────────────┬──────────────┘
              ▼
┌────────────────────────────┐
│      MongoDB Atlas         │
│  (returns 503 + safe hint  │
│   only if connect fails)   │
└────────────────────────────┘
```

### Data Model & State
- No schema, auth, or Android client changes are required.
- Global connection promise caching remains unchanged so warm invocations reuse the open Atlas connection and failed attempts reset cleanly for retry.

### Interactive Component & State Mapping
- **Health Endpoint:** Awaits cached connection and reports connection state, latency, auth flags, `mongoUriConfigured`, and sanitized error message if disconnected.
- **Database Middleware:** Calls `ensureMongoConnected()` directly, proceeds on `conn.ok`, and otherwise returns `503` with a clear hint (missing `MONGODB_URI` vs. Atlas `0.0.0.0/0` Network Access).
- **Verification Strategy:** Confirm zero remaining narrowed `readyState` comparisons across the backend source and verify the JSON config parses cleanly.
