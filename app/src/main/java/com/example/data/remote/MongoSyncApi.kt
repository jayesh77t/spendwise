package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class GoogleAuthRequest(
    val idToken: String,
)

@JsonClass(generateAdapter = true)
data class EmailRegisterRequest(
    val name: String,
    val email: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class EmailLoginRequest(
    val email: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String,
    val email: String,
    val name: String,
    val avatar: String? = null,
    val currency: String = "INR",
    val authProvider: String = "email",
)

@JsonClass(generateAdapter = true)
data class AuthResponse(
    val token: String,
    val user: AuthUserDto,
)

@JsonClass(generateAdapter = true)
data class SyncAccountDto(
    val clientId: String,
    val name: String,
    val type: String,
    val currency: String,
    val openingBalanceMinor: Long,
    val creditLimitMinor: Long = 0L,
    val billingCycleDay: Int = 1,
    val dueDay: Int = 15,
    val colorHex: String = "#182C2A",
    val archived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncCategoryDto(
    val clientId: String,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorHex: String,
    val subcategoriesCsv: String = "",
    val monthlyBudgetMinor: Long = 0L,
    val isDefault: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncTransactionDto(
    val clientId: String,
    val accountId: String,
    val type: String,
    val amountMinor: Long,
    val currency: String,
    val description: String,
    val categoryId: String,
    val subcategoryName: String = "",
    val merchant: String = "",
    val paymentMethod: String = "UPI",
    val transactionEpochDay: Long,
    val transactionTimeMillis: Long,
    val notes: String = "",
    val tagsCsv: String = "",
    val originalTranscript: String = "",
    val spokenLanguage: String = "en",
    val source: String = "MANUAL",
    val recurringId: String = "",
    val transferGroupId: String = "",
    val transferDirection: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncBudgetDto(
    val clientId: String,
    val name: String,
    val amountMinor: Long,
    val currency: String,
    val categoryId: String = "",
    val period: String,
    val startEpochDay: Long,
    val endEpochDay: Long = 0L,
    val rolloverEnabled: Boolean = false,
    val alertThresholdsCsv: String = "50,75,90,100",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncRecurringDto(
    val clientId: String,
    val title: String,
    val type: String,
    val amountMinor: Long,
    val currency: String,
    val accountId: String,
    val categoryId: String,
    val paymentMethod: String = "UPI",
    val frequency: String,
    val startEpochDay: Long,
    val nextDueEpochDay: Long,
    val endEpochDay: Long = 0L,
    val lastGeneratedEpochDay: Long = 0L,
    val paused: Boolean = false,
    val notes: String = "",
    val toAccountId: String = "",
    val amountMode: String = "FIXED",
    val percentageBps: Int = 0,
    val salaryBasisMinor: Long = 0L,
    val scheduleDayOfMonth: Int = 0,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncGoalDto(
    val clientId: String,
    val name: String,
    val description: String = "",
    val targetAmountMinor: Long,
    val savedAmountMinor: Long = 0L,
    val currency: String = "INR",
    val targetEpochDay: Long,
    val monthlyContributionMinor: Long = 0L,
    val iconKey: String = "savings",
    val colorHex: String = "#16A36A",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncDebtDto(
    val clientId: String,
    val name: String,
    val lender: String = "",
    val principalMinor: Long,
    val remainingMinor: Long,
    val interestRateBps: Int = 0,
    val tenureMonths: Int = 12,
    val emiMinor: Long = 0L,
    val nextDueEpochDay: Long = 0L,
    val currency: String = "INR",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncNotificationDto(
    val clientId: String,
    val title: String,
    val message: String,
    val type: String = "INFO",
    val isRead: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isDeleted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncPayload(
    val accounts: List<SyncAccountDto> = emptyList(),
    val categories: List<SyncCategoryDto> = emptyList(),
    val transactions: List<SyncTransactionDto> = emptyList(),
    val budgets: List<SyncBudgetDto> = emptyList(),
    val recurring: List<SyncRecurringDto> = emptyList(),
    val goals: List<SyncGoalDto> = emptyList(),
    val debts: List<SyncDebtDto> = emptyList(),
    val notifications: List<SyncNotificationDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SyncPushResponse(
    val ok: Boolean,
    val syncedAtMillis: Long,
    val acceptedCounts: Map<String, Int> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class SyncPullResponse(
    val serverTimeMillis: Long,
    val accounts: List<SyncAccountDto> = emptyList(),
    val categories: List<SyncCategoryDto> = emptyList(),
    val transactions: List<SyncTransactionDto> = emptyList(),
    val budgets: List<SyncBudgetDto> = emptyList(),
    val recurring: List<SyncRecurringDto> = emptyList(),
    val goals: List<SyncGoalDto> = emptyList(),
    val debts: List<SyncDebtDto> = emptyList(),
    val notifications: List<SyncNotificationDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val ok: Boolean,
    val status: String = "unknown",
    val db: String = "unknown",
    val dbPingMs: Long = -1L,
    val uptimeSeconds: Long = 0L,
    val serverTimeMillis: Long = 0L,
    val googleAuthEnabled: Boolean = false,
    val emailAuthEnabled: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class CollectionCountsDto(
    val accounts: Int = 0,
    val categories: Int = 0,
    val transactions: Int = 0,
    val budgets: Int = 0,
    val recurring: Int = 0,
    val goals: Int = 0,
    val debts: Int = 0,
    val notifications: Int = 0,
)

@JsonClass(generateAdapter = true)
data class SyncDiagnosticsResponse(
    val serverTimeMillis: Long = 0L,
    val db: String = "unknown",
    val dbPingMs: Long = -1L,
    val uptimeSeconds: Long = 0L,
    val email: String = "",
    val authProvider: String = "email",
    val counts: CollectionCountsDto = CollectionCountsDto(),
    val totalDocuments: Int = 0,
    val lastPushAtMillis: Long = 0L,
)

interface MongoSyncApi {
    @GET("api/health")
    suspend fun health(): Response<HealthResponse>

    @POST("api/auth/register")
    suspend fun registerWithEmail(@Body body: EmailRegisterRequest): Response<AuthResponse>

    @POST("api/auth/login")
    suspend fun loginWithEmail(@Body body: EmailLoginRequest): Response<AuthResponse>

    @POST("api/auth/google")
    suspend fun signInWithGoogle(@Body body: GoogleAuthRequest): Response<AuthResponse>

    @GET("api/auth/me")
    suspend fun me(@Header("Authorization") bearer: String): Response<AuthUserDto>

    @DELETE("api/auth/account")
    suspend fun deleteAccount(@Header("Authorization") bearer: String): Response<Map<String, Any>>

    @GET("api/sync/diagnostics")
    suspend fun diagnostics(@Header("Authorization") bearer: String): Response<SyncDiagnosticsResponse>

    @POST("api/sync/push")
    suspend fun push(
        @Header("Authorization") bearer: String,
        @Body payload: SyncPayload,
    ): Response<SyncPushResponse>

    @GET("api/sync/pull")
    suspend fun pull(
        @Header("Authorization") bearer: String,
        @Query("since") sinceMillis: Long,
    ): Response<SyncPullResponse>
}
