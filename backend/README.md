# SpendWise — MongoDB Atlas Cloud Backend

This **Node.js + Express + TypeScript + Mongoose** API connects the SpendWise Android app's offline-first Room sync queue to your **MongoDB Atlas** cluster securely—keeping `MONGODB_URI` completely off the Android APK.

## 1. Prepare MongoDB Atlas
1. Create a free M0 (or higher) cluster in [MongoDB Atlas](https://www.mongodb.com/atlas).
2. Under **Database Access**, create a database user with read/write access to the `spendwise` database.
3. Under **Network Access**, allow your cloud host's outbound IP (or `0.0.0.0/0` temporarily while testing Render / Cloud Run).
4. Copy your `mongodb+srv://...` connection string and append `/spendwise?retryWrites=true&w=majority`.

## 2. Deploy to Render (Blueprint)
1. Push this repo to GitHub.
2. In Render, choose **New → Blueprint** and select this repository. Render reads `backend/render.yaml`.
3. Fill in `MONGODB_URI` (required). `JWT_SECRET` is generated automatically. Optionally set `GOOGLE_WEB_CLIENT_ID` to enable Google Sign-In alongside email/password login.
4. Once live, note your HTTPS URL (e.g., `https://spendwise-mongodb-api.onrender.com`).

## 3. Deploy to Google Cloud Run
From the `backend/` directory (with `gcloud` installed and authenticated):
```bash
gcloud run deploy spendwise-mongodb-api \
  --source . \
  --region asia-south1 \
  --allow-unauthenticated \
  --set-env-vars "MONGODB_URI=mongodb+srv://<user>:<pass>@<cluster>.mongodb.net/spendwise?retryWrites=true&w=majority,JWT_SECRET=$(openssl rand -hex 32)"
```
Optionally add `,GOOGLE_WEB_CLIENT_ID=<your-web-client-id>.apps.googleusercontent.com` to `--set-env-vars`. For production, prefer storing `MONGODB_URI` and `JWT_SECRET` in Secret Manager (`--set-secrets`).

## 4. Connect the Android App
1. Open the **Secrets panel in AI Studio**.
2. Set `MONGODB_API_BASE_URL` to your deployed HTTPS URL (must start with `https://`).
3. Optionally set `GOOGLE_WEB_CLIENT_ID` if using Google Sign-In.
4. Rebuild SpendWise, create an email/password account (or sign in with Google), and open **More → MongoDB Cloud Sync** to run a live **Test Connection** and **Refresh Diagnostics**.

## Endpoints
- `GET /api/health` — Public health + live Atlas ping latency (no secrets exposed)
- `POST /api/auth/register` — Create an email/password account (salted `scrypt` hash)
- `POST /api/auth/login` — Sign in with email/password & receive session JWT
- `POST /api/auth/google` — Verify Google ID token & receive session JWT
- `GET /api/auth/me` — Authenticated user profile
- `DELETE /api/auth/account` — Permanently delete user & all cloud collections
- `GET /api/sync/diagnostics` — Authenticated per-collection document counts & Atlas health
- `POST /api/sync/push` — Idempotent last-write-wins batch upsert (user-scoped)
- `GET /api/sync/pull?since=<ms>` — Incremental delta pull since last cursor
