package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.BuildConfig
import com.example.data.local.AccountEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.PreferencesStore
import com.example.data.local.RecurringEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.SpendWiseDatabase
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

enum class SyncPhase {
    NOT_CONFIGURED,
    OFFLINE_MODE,
    IDLE,
    SYNCING,
    SYNCED,
    ERROR,
}

data class SyncState(
    val phase: SyncPhase = SyncPhase.OFFLINE_MODE,
    val isOnline: Boolean = false,
    val pendingCount: Int = 0,
    val lastSyncMillis: Long = 0L,
    val lastSyncDurationMs: Long = 0L,
    val message: String = "Local offline vault active",
    val troubleshootingHint: String = "",
    val isApiConfigured: Boolean = false,
)

data class AtlasHealthState(
    val status: String = "unchecked", // unchecked, checking, healthy, connecting, degraded, unreachable, unconfigured
    val dbState: String = "unknown",
    val roundTripMs: Long = -1L,
    val dbPingMs: Long = -1L,
    val uptimeSeconds: Long = 0L,
    val googleAuthEnabled: Boolean = false,
    val emailAuthEnabled: Boolean = true,
    val checkedAtMillis: Long = 0L,
    val message: String = "Run a live test to verify MongoDB Atlas connectivity.",
)

data class QueueBreakdown(
    val accounts: Int = 0,
    val categories: Int = 0,
    val transactions: Int = 0,
    val budgets: Int = 0,
    val recurring: Int = 0,
    val goals: Int = 0,
    val debts: Int = 0,
    val notifications: Int = 0,
) {
    val total: Int
        get() = accounts + categories + transactions + budgets + recurring + goals + debts + notifications
}

data class AtlasDiagnosticsState(
    val loaded: Boolean = false,
    val serverTimeMillis: Long = 0L,
    val dbState: String = "unknown",
    val dbPingMs: Long = -1L,
    val uptimeSeconds: Long = 0L,
    val email: String = "",
    val authProvider: String = "",
    val cloudCounts: CollectionCountsDto = CollectionCountsDto(),
    val totalCloudDocs: Int = 0,
    val lastPushAtMillis: Long = 0L,
    val errorMessage: String = "",
)

class SyncManager(
    private val context: Context,
    private val db: SpendWiseDatabase,
    private val prefs: PreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _syncState = MutableStateFlow(SyncState(isApiConfigured = isConfigured()))
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _healthState = MutableStateFlow(
        AtlasHealthState(
            status = if (isConfigured()) "unchecked" else "unconfigured",
            message = if (isConfigured()) {
                "Tap Test Connection to ping your MongoDB Atlas backend."
            } else {
                "Set MONGODB_API_BASE_URL in AI Studio Secrets after deploying backend/."
            },
        )
    )
    val healthState: StateFlow<AtlasHealthState> = _healthState.asStateFlow()

    private val _queueBreakdown = MutableStateFlow(QueueBreakdown())
    val queueBreakdown: StateFlow<QueueBreakdown> = _queueBreakdown.asStateFlow()

    private val _diagnosticsState = MutableStateFlow(AtlasDiagnosticsState())
    val diagnosticsState: StateFlow<AtlasDiagnosticsState> = _diagnosticsState.asStateFlow()

    private val api: MongoSyncApi? by lazy { buildApi() }

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    init {
        refreshPendingCount()
        registerNetworkWatcher()
    }

    fun isConfigured(): Boolean {
        val raw = BuildConfig.MONGODB_API_BASE_URL.trim()
        return raw.startsWith("https://") && raw.length > 10
    }

    private fun buildApi(): MongoSyncApi? {
        if (!isConfigured()) return null
        val baseUrl = BuildConfig.MONGODB_API_BASE_URL.trim().let {
            if (it.endsWith("/")) it else "$it/"
        }
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
        return try {
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(MongoSyncApi::class.java)
        } catch (_: Exception) {
            null
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkWatcher() {
        val cm = connectivityManager ?: return
        try {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _syncState.value = _syncState.value.copy(isOnline = true)
                    scope.launch {
                        val userPrefs = prefs.prefsFlow.first()
                        if (userPrefs.autoSyncEnabled && userPrefs.sessionToken.isNotBlank()) {
                            syncNow(silent = true)
                        }
                    }
                }

                override fun onLost(network: Network) {
                    _syncState.value = _syncState.value.copy(isOnline = false)
                }
            })
        } catch (_: Exception) {
            // Safe ignore if callback cannot be registered
        }
    }

    fun refreshPendingCount() {
        scope.launch {
            val count = computePendingCount()
            val userPrefs = prefs.prefsFlow.first()
            val configured = isConfigured()
            val online = isNetworkAvailable()
            val phase = when {
                !configured -> SyncPhase.NOT_CONFIGURED
                userPrefs.sessionToken.isBlank() -> SyncPhase.OFFLINE_MODE
                count > 0 && !online -> SyncPhase.OFFLINE_MODE
                _syncState.value.phase == SyncPhase.SYNCING -> SyncPhase.SYNCING
                else -> _syncState.value.phase.let { if (it == SyncPhase.ERROR) it else SyncPhase.IDLE }
            }
            val msg = when {
                !configured -> "MongoDB API URL not set yet — saving safely offline"
                userPrefs.sessionToken.isBlank() -> "Offline vault • Sign in with Google to sync"
                count > 0 && !online -> "$count change(s) queued for sync"
                count > 0 -> "$count pending change(s)"
                userPrefs.lastSyncMillis > 0L -> "All records synced with MongoDB Atlas"
                else -> "Ready to sync with MongoDB Atlas"
            }
            _syncState.value = SyncState(
                phase = phase,
                isOnline = online,
                pendingCount = count,
                lastSyncMillis = userPrefs.lastSyncMillis,
                message = msg,
                isApiConfigured = configured,
            )
        }
    }

    private suspend fun computePendingCount(): Int {
        val breakdown = QueueBreakdown(
            accounts = db.accountDao().getPendingSync().size,
            categories = db.categoryDao().getPendingSync().size,
            transactions = db.transactionDao().getPendingSync().size,
            budgets = db.budgetDao().getPendingSync().size,
            recurring = db.recurringDao().getPendingSync().size,
            goals = db.goalDao().getPendingSync().size,
            debts = db.debtDao().getPendingSync().size,
            notifications = db.notificationDao().getPendingSync().size,
        )
        _queueBreakdown.value = breakdown
        return breakdown.total
    }

    private fun extractErrorMessage(response: Response<*>, fallback: String): String {
        return try {
            val raw = response.errorBody()?.string().orEmpty()
            if (raw.isNotBlank()) {
                val obj = JSONObject(raw)
                obj.optString("error").takeIf { it.isNotBlank() } ?: "$fallback (${response.code()})"
            } else {
                "$fallback (${response.code()})"
            }
        } catch (_: Exception) {
            "$fallback (${response.code()})"
        }
    }

    private fun hintForError(msg: String): String = when {
        msg.contains("401") || msg.contains("expired", ignoreCase = true) ->
            "Your session token expired or JWT_SECRET changed on the server. Sign in again to resume syncing."
        msg.contains("503") || msg.contains("Atlas", ignoreCase = true) || msg.contains("MONGODB_URI", ignoreCase = true) ->
            "Check that MONGODB_URI is set in Vercel/Render/Cloud Run and Atlas Network Access allows 0.0.0.0/0."
        msg.contains("Unable to resolve", ignoreCase = true) || msg.contains("timeout", ignoreCase = true) ->
            "Server may be cold-starting (wait 10–30s) or MONGODB_API_BASE_URL may be incorrect."
        else -> ""
    }

    suspend fun registerWithEmail(name: String, email: String, password: String): Result<AuthResponse> =
        withContext(Dispatchers.IO) {
            val service = api ?: return@withContext Result.failure(
                IllegalStateException("Configure MONGODB_API_BASE_URL in AI Studio Secrets first.")
            )
            try {
                val response = service.registerWithEmail(
                    EmailRegisterRequest(name = name.trim(), email = email.trim(), password = password)
                )
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    prefs.setEmailSession(
                        token = body.token,
                        userId = body.user.id,
                        name = body.user.name,
                        email = body.user.email,
                    )
                    refreshPendingCount()
                    Result.success(body)
                } else {
                    Result.failure(IllegalStateException(extractErrorMessage(response, "Registration failed")))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.message ?: "Unable to reach MongoDB Atlas backend."))
            }
        }

    suspend fun loginWithEmail(email: String, password: String): Result<AuthResponse> =
        withContext(Dispatchers.IO) {
            val service = api ?: return@withContext Result.failure(
                IllegalStateException("Configure MONGODB_API_BASE_URL in AI Studio Secrets first.")
            )
            try {
                val response = service.loginWithEmail(
                    EmailLoginRequest(email = email.trim(), password = password)
                )
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    prefs.setEmailSession(
                        token = body.token,
                        userId = body.user.id,
                        name = body.user.name,
                        email = body.user.email,
                    )
                    refreshPendingCount()
                    Result.success(body)
                } else {
                    Result.failure(IllegalStateException(extractErrorMessage(response, "Sign-in failed")))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.message ?: "Unable to reach MongoDB Atlas backend."))
            }
        }

    suspend fun checkHealth(): Result<AtlasHealthState> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            val state = AtlasHealthState(
                status = "unconfigured",
                checkedAtMillis = System.currentTimeMillis(),
                message = "Set MONGODB_API_BASE_URL in AI Studio Secrets to connect to MongoDB Atlas.",
            )
            _healthState.value = state
            return@withContext Result.failure(IllegalStateException(state.message))
        }
        val service = api ?: run {
            val state = AtlasHealthState(
                status = "unreachable",
                checkedAtMillis = System.currentTimeMillis(),
                message = "MONGODB_API_BASE_URL must be a valid HTTPS URL.",
            )
            _healthState.value = state
            return@withContext Result.failure(IllegalStateException(state.message))
        }
        _healthState.value = _healthState.value.copy(
            status = "checking",
            message = "Pinging backend API and MongoDB Atlas…",
        )
        val started = System.currentTimeMillis()
        try {
            val response = service.health()
            val roundTrip = System.currentTimeMillis() - started
            val body = response.body()
            if (body != null) {
                val state = AtlasHealthState(
                    status = if (response.isSuccessful && body.ok) "healthy" else body.status.ifBlank { "degraded" },
                    dbState = body.db,
                    roundTripMs = roundTrip,
                    dbPingMs = body.dbPingMs,
                    uptimeSeconds = body.uptimeSeconds,
                    googleAuthEnabled = body.googleAuthEnabled,
                    emailAuthEnabled = body.emailAuthEnabled,
                    checkedAtMillis = System.currentTimeMillis(),
                    message = if (response.isSuccessful && body.ok) {
                        "MongoDB Atlas connected (${body.dbPingMs.coerceAtLeast(0)} ms DB ping)"
                    } else {
                        "Server reachable, but Atlas database is ${body.db}. Check MONGODB_URI and IP allowlist."
                    },
                )
                _healthState.value = state
                Result.success(state)
            } else {
                val msg = extractErrorMessage(response, "Health check failed")
                val state = AtlasHealthState(
                    status = "degraded",
                    roundTripMs = roundTrip,
                    checkedAtMillis = System.currentTimeMillis(),
                    message = msg,
                )
                _healthState.value = state
                Result.failure(IllegalStateException(msg))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = e.message ?: "Backend unreachable"
            val state = AtlasHealthState(
                status = "unreachable",
                checkedAtMillis = System.currentTimeMillis(),
                message = "Cannot reach server: $msg",
            )
            _healthState.value = state
            Result.failure(IllegalStateException(state.message))
        }
    }

    suspend fun refreshDiagnostics(): Result<AtlasDiagnosticsState> = withContext(Dispatchers.IO) {
        computePendingCount()
        if (!isConfigured()) {
            val st = AtlasDiagnosticsState(errorMessage = "MONGODB_API_BASE_URL is not configured.")
            _diagnosticsState.value = st
            return@withContext Result.failure(IllegalStateException(st.errorMessage))
        }
        val token = prefs.prefsFlow.first().sessionToken
        if (token.isBlank()) {
            val st = AtlasDiagnosticsState(errorMessage = "Sign in with Google or Email to view your Atlas document counts.")
            _diagnosticsState.value = st
            return@withContext Result.failure(IllegalStateException(st.errorMessage))
        }
        val service = api ?: return@withContext Result.failure(IllegalStateException("Invalid API URL."))
        try {
            val resp = service.diagnostics("Bearer $token")
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val st = AtlasDiagnosticsState(
                    loaded = true,
                    serverTimeMillis = body.serverTimeMillis,
                    dbState = body.db,
                    dbPingMs = body.dbPingMs,
                    uptimeSeconds = body.uptimeSeconds,
                    email = body.email,
                    authProvider = body.authProvider,
                    cloudCounts = body.counts,
                    totalCloudDocs = body.totalDocuments,
                    lastPushAtMillis = body.lastPushAtMillis,
                    errorMessage = "",
                )
                _diagnosticsState.value = st
                Result.success(st)
            } else {
                val msg = extractErrorMessage(resp, "Diagnostics unavailable")
                _diagnosticsState.value = _diagnosticsState.value.copy(errorMessage = msg)
                Result.failure(IllegalStateException(msg))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = e.message ?: "Unable to fetch cloud diagnostics."
            _diagnosticsState.value = _diagnosticsState.value.copy(errorMessage = msg)
            Result.failure(IllegalStateException(msg))
        }
    }

    fun clearDiagnostics() {
        _diagnosticsState.value = AtlasDiagnosticsState()
    }

    suspend fun exchangeGoogleIdToken(idToken: String): Result<AuthResponse> = withContext(Dispatchers.IO) {
        val service = api ?: return@withContext Result.failure(
            IllegalStateException("Configure MONGODB_API_BASE_URL in AI Studio Secrets first.")
        )
        try {
            val response = service.signInWithGoogle(GoogleAuthRequest(idToken))
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                prefs.setGoogleSession(
                    token = body.token,
                    userId = body.user.id,
                    name = body.user.name,
                    email = body.user.email,
                    photoUrl = body.user.avatar ?: "",
                )
                refreshPendingCount()
                Result.success(body)
            } else {
                Result.failure(IllegalStateException(extractErrorMessage(response, "Sign-in verification failed")))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCloudAccount(): Result<Unit> = withContext(Dispatchers.IO) {
        val service = api ?: return@withContext Result.success(Unit)
        val token = prefs.prefsFlow.first().sessionToken
        if (token.isBlank()) return@withContext Result.success(Unit)
        try {
            val response = service.deleteAccount("Bearer $token")
            if (response.isSuccessful) Result.success(Unit)
            else Result.failure(IllegalStateException("Cloud account deletion failed (${response.code()})."))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun triggerAutoSyncIfEnabled() {
        scope.launch {
            refreshPendingCount()
            val userPrefs = prefs.prefsFlow.first()
            if (userPrefs.autoSyncEnabled && userPrefs.sessionToken.isNotBlank() && isNetworkAvailable() && isConfigured()) {
                syncNow(silent = true)
            }
        }
    }

    suspend fun syncNow(silent: Boolean = false): Result<Unit> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val userPrefs = prefs.prefsFlow.first()
            if (!isConfigured()) {
                _syncState.value = _syncState.value.copy(
                    phase = SyncPhase.NOT_CONFIGURED,
                    message = "Set MONGODB_API_BASE_URL in Secrets to enable MongoDB Atlas sync.",
                    pendingCount = computePendingCount(),
                )
                return@withContext Result.failure(IllegalStateException("MongoDB API URL not configured."))
            }
            if (userPrefs.sessionToken.isBlank()) {
                _syncState.value = _syncState.value.copy(
                    phase = SyncPhase.OFFLINE_MODE,
                    message = "Sign in with Google to sync with MongoDB Atlas.",
                    pendingCount = computePendingCount(),
                )
                return@withContext Result.failure(IllegalStateException("Not signed in."))
            }
            if (!isNetworkAvailable()) {
                _syncState.value = _syncState.value.copy(
                    phase = SyncPhase.OFFLINE_MODE,
                    isOnline = false,
                    message = "You're offline. Changes stay queued safely on device.",
                    pendingCount = computePendingCount(),
                )
                return@withContext Result.failure(IllegalStateException("Device offline."))
            }
            val service = api ?: return@withContext Result.failure(IllegalStateException("Invalid API URL."))
            val bearer = "Bearer ${userPrefs.sessionToken}"
            val syncSnapshotTime = System.currentTimeMillis()
            _syncState.value = _syncState.value.copy(phase = SyncPhase.SYNCING, message = "Syncing with MongoDB Atlas…")

            try {
                // 1) PUSH local pending mutations
                val pendingAccounts = db.accountDao().getPendingSync()
                val pendingCats = db.categoryDao().getPendingSync()
                val pendingTxs = db.transactionDao().getPendingSync()
                val pendingBudgets = db.budgetDao().getPendingSync()
                val pendingRecurring = db.recurringDao().getPendingSync()
                val pendingGoals = db.goalDao().getPendingSync()
                val pendingDebts = db.debtDao().getPendingSync()
                val pendingNotes = db.notificationDao().getPendingSync()

                val hasPending = pendingAccounts.isNotEmpty() || pendingCats.isNotEmpty() ||
                    pendingTxs.isNotEmpty() || pendingBudgets.isNotEmpty() ||
                    pendingRecurring.isNotEmpty() || pendingGoals.isNotEmpty() ||
                    pendingDebts.isNotEmpty() || pendingNotes.isNotEmpty()

                if (hasPending) {
                    val pushResp = service.push(
                        bearer = bearer,
                        payload = SyncPayload(
                            accounts = pendingAccounts.map { it.toDto() },
                            categories = pendingCats.map { it.toDto() },
                            transactions = pendingTxs.map { it.toDto() },
                            budgets = pendingBudgets.map { it.toDto() },
                            recurring = pendingRecurring.map { it.toDto() },
                            goals = pendingGoals.map { it.toDto() },
                            debts = pendingDebts.map { it.toDto() },
                            notifications = pendingNotes.map { it.toDto() },
                        ),
                    )
                    if (!pushResp.isSuccessful) {
                        val msg = if (pushResp.code() == 401) "Session expired. Please sign in again."
                        else extractErrorMessage(pushResp, "Sync push failed")
                        _syncState.value = _syncState.value.copy(
                            phase = SyncPhase.ERROR,
                            message = msg,
                            troubleshootingHint = hintForError(msg),
                        )
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                    if (pendingAccounts.isNotEmpty()) db.accountDao().markSynced(pendingAccounts.map { it.id }, syncSnapshotTime)
                    if (pendingCats.isNotEmpty()) db.categoryDao().markSynced(pendingCats.map { it.id }, syncSnapshotTime)
                    if (pendingTxs.isNotEmpty()) db.transactionDao().markSynced(pendingTxs.map { it.id }, syncSnapshotTime)
                    if (pendingBudgets.isNotEmpty()) db.budgetDao().markSynced(pendingBudgets.map { it.id }, syncSnapshotTime)
                    if (pendingRecurring.isNotEmpty()) db.recurringDao().markSynced(pendingRecurring.map { it.id }, syncSnapshotTime)
                    if (pendingGoals.isNotEmpty()) db.goalDao().markSynced(pendingGoals.map { it.id }, syncSnapshotTime)
                    if (pendingDebts.isNotEmpty()) db.debtDao().markSynced(pendingDebts.map { it.id }, syncSnapshotTime)
                    if (pendingNotes.isNotEmpty()) db.notificationDao().markSynced(pendingNotes.map { it.id }, syncSnapshotTime)
                }

                // 2) PULL remote deltas since last sync cursor (preserving any newer un-synced local edit)
                val pullResp = service.pull(bearer, userPrefs.lastSyncMillis)
                if (!pullResp.isSuccessful || pullResp.body() == null) {
                    val msg = extractErrorMessage(pullResp, "Sync pull failed")
                    _syncState.value = _syncState.value.copy(
                        phase = SyncPhase.ERROR,
                        message = msg,
                        troubleshootingHint = hintForError(msg),
                    )
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val remote = pullResp.body()!!
                mergeRemote(remote)

                prefs.setLastSync(remote.serverTimeMillis)
                val remaining = computePendingCount()
                val durationMs = (System.currentTimeMillis() - syncSnapshotTime).coerceAtLeast(1L)
                _syncState.value = SyncState(
                    phase = SyncPhase.SYNCED,
                    isOnline = true,
                    pendingCount = remaining,
                    lastSyncMillis = remote.serverTimeMillis,
                    lastSyncDurationMs = durationMs,
                    message = if (remaining == 0) "Synced with MongoDB Atlas in ${durationMs} ms" else "$remaining change(s) pending",
                    troubleshootingHint = "",
                    isApiConfigured = true,
                )
                Result.success(Unit)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val rawErr = e.message ?: "Network unreachable"
                val msg = if (silent) "Sync paused — will retry when connected" else "Sync error: $rawErr"
                _syncState.value = _syncState.value.copy(
                    phase = SyncPhase.ERROR,
                    pendingCount = computePendingCount(),
                    message = msg,
                    troubleshootingHint = hintForError(rawErr),
                )
                Result.failure(e)
            }
        }
    }

    private suspend fun mergeRemote(remote: SyncPullResponse) {
        remote.accounts.forEach { dto ->
            val local = db.accountDao().getById(dto.clientId)
            if (local == null || local.syncStatus == SyncStatus.SYNCED || dto.updatedAtMillis >= local.updatedAtMillis) {
                db.accountDao().upsert(dto.toEntity())
            }
        }
        remote.categories.forEach { dto ->
            val local = db.categoryDao().getById(dto.clientId)
            if (local == null || local.syncStatus == SyncStatus.SYNCED || dto.updatedAtMillis >= local.updatedAtMillis) {
                db.categoryDao().upsert(dto.toEntity())
            }
        }
        remote.transactions.forEach { dto ->
            val local = db.transactionDao().getById(dto.clientId)
            if (local == null || local.syncStatus == SyncStatus.SYNCED || dto.updatedAtMillis >= local.updatedAtMillis) {
                db.transactionDao().upsert(dto.toEntity())
            }
        }
        remote.budgets.forEach { dto ->
            val local = db.budgetDao().getById(dto.clientId)
            if (local == null || local.syncStatus == SyncStatus.SYNCED || dto.updatedAtMillis >= local.updatedAtMillis) {
                db.budgetDao().upsert(dto.toEntity())
            }
        }
        remote.recurring.forEach { dto ->
            val local = db.recurringDao().getById(dto.clientId)
            if (local == null || local.syncStatus == SyncStatus.SYNCED || dto.updatedAtMillis >= local.updatedAtMillis) {
                db.recurringDao().upsert(dto.toEntity())
            }
        }
        remote.goals.forEach { dto ->
            val local = db.goalDao().getById(dto.clientId)
            if (local == null || local.syncStatus == SyncStatus.SYNCED || dto.updatedAtMillis >= local.updatedAtMillis) {
                db.goalDao().upsert(dto.toEntity())
            }
        }
        remote.debts.forEach { dto ->
            val local = db.debtDao().getById(dto.clientId)
            if (local == null || local.syncStatus == SyncStatus.SYNCED || dto.updatedAtMillis >= local.updatedAtMillis) {
                db.debtDao().upsert(dto.toEntity())
            }
        }
        remote.notifications.forEach { dto ->
            db.notificationDao().upsert(dto.toEntity())
        }
    }
}

private fun AccountEntity.toDto() = SyncAccountDto(
    id, name, type, currency, openingBalanceMinor, creditLimitMinor, billingCycleDay, dueDay, colorHex, archived, createdAtMillis, updatedAtMillis, isDeleted
)
private fun SyncAccountDto.toEntity() = AccountEntity(
    clientId, name, type, currency, openingBalanceMinor, creditLimitMinor, billingCycleDay, dueDay, colorHex, archived, createdAtMillis, updatedAtMillis, SyncStatus.SYNCED, isDeleted
)

private fun CategoryEntity.toDto() = SyncCategoryDto(
    id, name, type, iconKey, colorHex, subcategoriesCsv, monthlyBudgetMinor, isDefault, createdAtMillis, updatedAtMillis, isDeleted
)
private fun SyncCategoryDto.toEntity() = CategoryEntity(
    clientId, name, type, iconKey, colorHex, subcategoriesCsv, monthlyBudgetMinor, isDefault, createdAtMillis, updatedAtMillis, SyncStatus.SYNCED, isDeleted
)

private fun TransactionEntity.toDto() = SyncTransactionDto(
    id, accountId, type, amountMinor, currency, description, categoryId, subcategoryName, merchant, paymentMethod, transactionEpochDay, transactionTimeMillis, notes, tagsCsv, originalTranscript, spokenLanguage, source, recurringId, transferGroupId, transferDirection, createdAtMillis, updatedAtMillis, isDeleted
)
private fun SyncTransactionDto.toEntity() = TransactionEntity(
    clientId, accountId, type, amountMinor, currency, description, categoryId, subcategoryName, merchant, paymentMethod, transactionEpochDay, transactionTimeMillis, notes, tagsCsv, originalTranscript, spokenLanguage, "", source, recurringId, transferGroupId, transferDirection, createdAtMillis, updatedAtMillis, SyncStatus.SYNCED, isDeleted
)

private fun BudgetEntity.toDto() = SyncBudgetDto(
    id, name, amountMinor, currency, categoryId, period, startEpochDay, endEpochDay, rolloverEnabled, alertThresholdsCsv, createdAtMillis, updatedAtMillis, isDeleted
)
private fun SyncBudgetDto.toEntity() = BudgetEntity(
    clientId, name, amountMinor, currency, categoryId, period, startEpochDay, endEpochDay, rolloverEnabled, alertThresholdsCsv, createdAtMillis, updatedAtMillis, SyncStatus.SYNCED, isDeleted
)

private fun RecurringEntity.toDto() = SyncRecurringDto(
    clientId = id,
    title = title,
    type = type,
    amountMinor = amountMinor,
    currency = currency,
    accountId = accountId,
    categoryId = categoryId,
    paymentMethod = paymentMethod,
    frequency = frequency,
    startEpochDay = startEpochDay,
    nextDueEpochDay = nextDueEpochDay,
    endEpochDay = endEpochDay,
    lastGeneratedEpochDay = lastGeneratedEpochDay,
    paused = paused,
    notes = notes,
    toAccountId = toAccountId,
    amountMode = amountMode,
    percentageBps = percentageBps,
    salaryBasisMinor = salaryBasisMinor,
    scheduleDayOfMonth = scheduleDayOfMonth,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    isDeleted = isDeleted,
)
private fun SyncRecurringDto.toEntity() = RecurringEntity(
    id = clientId,
    title = title,
    type = type,
    amountMinor = amountMinor,
    currency = currency,
    accountId = accountId,
    categoryId = categoryId,
    paymentMethod = paymentMethod,
    frequency = frequency,
    startEpochDay = startEpochDay,
    nextDueEpochDay = nextDueEpochDay,
    endEpochDay = endEpochDay,
    lastGeneratedEpochDay = lastGeneratedEpochDay,
    paused = paused,
    notes = notes,
    toAccountId = toAccountId,
    amountMode = amountMode,
    percentageBps = percentageBps,
    salaryBasisMinor = salaryBasisMinor,
    scheduleDayOfMonth = scheduleDayOfMonth,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    syncStatus = SyncStatus.SYNCED,
    isDeleted = isDeleted,
)

private fun SavingsGoalEntity.toDto() = SyncGoalDto(
    id, name, description, targetAmountMinor, savedAmountMinor, currency, targetEpochDay, monthlyContributionMinor, iconKey, colorHex, createdAtMillis, updatedAtMillis, isDeleted
)
private fun SyncGoalDto.toEntity() = SavingsGoalEntity(
    clientId, name, description, targetAmountMinor, savedAmountMinor, currency, targetEpochDay, monthlyContributionMinor, iconKey, colorHex, createdAtMillis, updatedAtMillis, SyncStatus.SYNCED, isDeleted
)

private fun DebtEntity.toDto() = SyncDebtDto(
    id, name, lender, principalMinor, remainingMinor, interestRateBps, tenureMonths, emiMinor, nextDueEpochDay, currency, createdAtMillis, updatedAtMillis, isDeleted
)
private fun SyncDebtDto.toEntity() = DebtEntity(
    clientId, name, lender, principalMinor, remainingMinor, interestRateBps, tenureMonths, emiMinor, nextDueEpochDay, currency, createdAtMillis, updatedAtMillis, SyncStatus.SYNCED, isDeleted
)

private fun NotificationEntity.toDto() = SyncNotificationDto(
    id, title, message, type, isRead, createdAtMillis, updatedAtMillis, isDeleted
)
private fun SyncNotificationDto.toEntity() = NotificationEntity(
    clientId, title, message, type, isRead, createdAtMillis, updatedAtMillis, SyncStatus.SYNCED, isDeleted
)
