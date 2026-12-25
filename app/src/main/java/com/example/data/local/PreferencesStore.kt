package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "spendwise_prefs")

data class UserPrefs(
    val displayName: String = "Friend",
    val email: String = "",
    val photoUrl: String = "",
    val authMode: String = "NONE", // NONE, GOOGLE, OFFLINE
    val sessionToken: String = "",
    val serverUserId: String = "",
    val currency: String = "INR",
    val country: String = "India",
    val timezone: String = "Asia/Kolkata",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val preferredVoiceLang: String = SpokenLang.AUTO,
    val monthlyIncomeMinor: Long = 0L,
    val monthlyBudgetMinor: Long = 0L,
    val trackingStartEpochDay: Long = System.currentTimeMillis() / 86_400_000L,
    val onboardingCompleted: Boolean = false,
    val hideBalance: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val lastSyncMillis: Long = 0L,
    val quietHoursStart: Int = 22,
    val quietHoursEnd: Int = 7,
    val budgetAlertsEnabled: Boolean = true,
    val billRemindersEnabled: Boolean = true,
    val unusualSpendAlertsEnabled: Boolean = true,
    val saveOriginalTranscript: Boolean = true,
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val EMAIL = stringPreferencesKey("email")
        val PHOTO_URL = stringPreferencesKey("photo_url")
        val AUTH_MODE = stringPreferencesKey("auth_mode")
        val SESSION_TOKEN = stringPreferencesKey("session_token")
        val SERVER_USER_ID = stringPreferencesKey("server_user_id")
        val CURRENCY = stringPreferencesKey("currency")
        val COUNTRY = stringPreferencesKey("country")
        val TIMEZONE = stringPreferencesKey("timezone")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VOICE_LANG = stringPreferencesKey("voice_lang")
        val MONTHLY_INCOME = longPreferencesKey("monthly_income_minor")
        val MONTHLY_BUDGET = longPreferencesKey("monthly_budget_minor")
        val TRACKING_START = longPreferencesKey("tracking_start_day")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val HIDE_BALANCE = booleanPreferencesKey("hide_balance")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val LAST_SYNC = longPreferencesKey("last_sync_millis")
        val QUIET_START = intPreferencesKey("quiet_hours_start")
        val QUIET_END = intPreferencesKey("quiet_hours_end")
        val BUDGET_ALERTS = booleanPreferencesKey("budget_alerts")
        val BILL_REMINDERS = booleanPreferencesKey("bill_reminders")
        val UNUSUAL_ALERTS = booleanPreferencesKey("unusual_alerts")
        val SAVE_TRANSCRIPT = booleanPreferencesKey("save_original_transcript")
    }

    val prefsFlow: Flow<UserPrefs> = context.dataStore.data.map { p ->
        val themeStr = p[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        UserPrefs(
            displayName = p[Keys.DISPLAY_NAME] ?: "Friend",
            email = p[Keys.EMAIL] ?: "",
            photoUrl = p[Keys.PHOTO_URL] ?: "",
            authMode = p[Keys.AUTH_MODE] ?: "NONE",
            sessionToken = p[Keys.SESSION_TOKEN] ?: "",
            serverUserId = p[Keys.SERVER_USER_ID] ?: "",
            currency = p[Keys.CURRENCY] ?: "INR",
            country = p[Keys.COUNTRY] ?: "India",
            timezone = p[Keys.TIMEZONE] ?: "Asia/Kolkata",
            themeMode = ThemeMode.entries.firstOrNull { it.name == themeStr } ?: ThemeMode.SYSTEM,
            preferredVoiceLang = p[Keys.VOICE_LANG] ?: SpokenLang.AUTO,
            monthlyIncomeMinor = p[Keys.MONTHLY_INCOME] ?: 0L,
            monthlyBudgetMinor = p[Keys.MONTHLY_BUDGET] ?: 0L,
            trackingStartEpochDay = p[Keys.TRACKING_START] ?: (System.currentTimeMillis() / 86_400_000L),
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            hideBalance = p[Keys.HIDE_BALANCE] ?: false,
            autoSyncEnabled = p[Keys.AUTO_SYNC] ?: true,
            lastSyncMillis = p[Keys.LAST_SYNC] ?: 0L,
            quietHoursStart = p[Keys.QUIET_START] ?: 22,
            quietHoursEnd = p[Keys.QUIET_END] ?: 7,
            budgetAlertsEnabled = p[Keys.BUDGET_ALERTS] ?: true,
            billRemindersEnabled = p[Keys.BILL_REMINDERS] ?: true,
            unusualSpendAlertsEnabled = p[Keys.UNUSUAL_ALERTS] ?: true,
            saveOriginalTranscript = p[Keys.SAVE_TRANSCRIPT] ?: true,
        )
    }

    suspend fun updateOnboarding(
        displayName: String,
        currency: String,
        country: String,
        monthlyIncomeMinor: Long,
        monthlyBudgetMinor: Long,
        voiceLang: String,
        trackingStartEpochDay: Long,
    ) {
        context.dataStore.edit { p ->
            p[Keys.DISPLAY_NAME] = displayName.trim().ifEmpty { "Friend" }
            p[Keys.CURRENCY] = currency
            p[Keys.COUNTRY] = country
            p[Keys.MONTHLY_INCOME] = monthlyIncomeMinor
            p[Keys.MONTHLY_BUDGET] = monthlyBudgetMinor
            p[Keys.VOICE_LANG] = voiceLang
            p[Keys.TRACKING_START] = trackingStartEpochDay
            p[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun setGoogleSession(token: String, userId: String, name: String, email: String, photoUrl: String) {
        context.dataStore.edit { p ->
            p[Keys.AUTH_MODE] = "GOOGLE"
            p[Keys.SESSION_TOKEN] = token
            p[Keys.SERVER_USER_ID] = userId
            if (name.isNotBlank()) p[Keys.DISPLAY_NAME] = name
            p[Keys.EMAIL] = email
            p[Keys.PHOTO_URL] = photoUrl
        }
    }

    suspend fun setEmailSession(token: String, userId: String, name: String, email: String) {
        context.dataStore.edit { p ->
            p[Keys.AUTH_MODE] = "EMAIL"
            p[Keys.SESSION_TOKEN] = token
            p[Keys.SERVER_USER_ID] = userId
            if (name.isNotBlank()) p[Keys.DISPLAY_NAME] = name
            p[Keys.EMAIL] = email
            p[Keys.PHOTO_URL] = ""
        }
    }

    suspend fun setOfflineMode() {
        context.dataStore.edit { p ->
            p[Keys.AUTH_MODE] = "OFFLINE"
        }
    }

    suspend fun signOut() {
        context.dataStore.edit { p ->
            p[Keys.AUTH_MODE] = "NONE"
            p[Keys.SESSION_TOKEN] = ""
            p[Keys.SERVER_USER_ID] = ""
            p[Keys.EMAIL] = ""
            p[Keys.PHOTO_URL] = ""
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setCurrency(currency: String) {
        context.dataStore.edit { it[Keys.CURRENCY] = currency }
    }

    suspend fun setVoiceLang(lang: String) {
        context.dataStore.edit { it[Keys.VOICE_LANG] = lang }
    }

    suspend fun setHideBalance(hidden: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_BALANCE] = hidden }
    }

    suspend fun setAutoSync(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun setLastSync(millis: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = millis }
    }

    suspend fun setSaveOriginalTranscript(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SAVE_TRANSCRIPT] = enabled }
    }

    suspend fun setDisplayName(name: String) {
        context.dataStore.edit { it[Keys.DISPLAY_NAME] = name.trim().ifEmpty { "Friend" } }
    }

    suspend fun setNotificationPrefs(
        budget: Boolean,
        bills: Boolean,
        unusual: Boolean,
        quietStart: Int,
        quietEnd: Int,
    ) {
        context.dataStore.edit { p ->
            p[Keys.BUDGET_ALERTS] = budget
            p[Keys.BILL_REMINDERS] = bills
            p[Keys.UNUSUAL_ALERTS] = unusual
            p[Keys.QUIET_START] = quietStart.coerceIn(0, 23)
            p[Keys.QUIET_END] = quietEnd.coerceIn(0, 23)
        }
    }

    suspend fun resetAll() {
        context.dataStore.edit { it.clear() }
    }
}
