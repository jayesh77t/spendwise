package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import java.security.MessageDigest

fun Context?.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

data class GoogleAuthDebugInfo(
    val summary: String,
    val exceptionClass: String = "",
    val credentialType: String = "",
    val rawError: String = "",
    val packageName: String = "",
    val sha1: String = "",
    val webClientIdSuffix: String = "",
    val fallbackAttempted: Boolean = false,
) {
    fun toCopyableText(): String = buildString {
        appendLine("SpendWise Google Sign-In Diagnostics")
        appendLine("Summary: $summary")
        if (packageName.isNotBlank()) appendLine("Package: $packageName")
        if (sha1.isNotBlank()) appendLine("SHA-1: $sha1")
        if (webClientIdSuffix.isNotBlank()) appendLine("Web Client ID (end): ...$webClientIdSuffix")
        if (exceptionClass.isNotBlank()) appendLine("Exception: $exceptionClass")
        if (credentialType.isNotBlank()) appendLine("Type: $credentialType")
        appendLine("Fallback tried: ${if (fallbackAttempted) "Yes" else "No"}")
        if (rawError.isNotBlank()) appendLine("Raw error: $rawError")
    }.trim()
}

class GoogleAuthFailureException(
    val debugInfo: GoogleAuthDebugInfo,
    override val cause: Throwable? = null,
) : IllegalStateException(debugInfo.summary, cause)

object GoogleAuthHelper {

    fun isGoogleClientConfigured(): Boolean {
        val raw = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        return raw.isNotEmpty() && !raw.startsWith("UNCONFIGURED") && !raw.startsWith("YOUR_")
    }

    /**
     * Reads the SHA-1 fingerprint of the certificate that actually signed the installed APK.
     * Helps immediately spot mismatches between AI Studio's keystore and a local USB/Android Studio build.
     */
    fun getInstalledSigningSha1(context: Context): String {
        return try {
            val pm = context.packageManager
            val pkg = context.packageName
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo
                val sigs = if (signingInfo != null) {
                    if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                    else signingInfo.signingCertificateHistory
                } else {
                    emptyArray()
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return "Unavailable"

            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            "Unavailable"
        }
    }

    private fun webClientIdSuffix(): String {
        val raw = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (raw.isEmpty()) return "EMPTY"
        return raw.takeLast(16)
    }

    private fun buildDebugInfo(
        context: Context,
        summary: String,
        exceptionClass: String = "",
        credentialType: String = "",
        rawError: String = "",
        fallbackAttempted: Boolean = false,
    ): GoogleAuthDebugInfo = GoogleAuthDebugInfo(
        summary = summary,
        exceptionClass = exceptionClass,
        credentialType = credentialType,
        rawError = rawError,
        packageName = context.packageName,
        sha1 = getInstalledSigningSha1(context),
        webClientIdSuffix = webClientIdSuffix(),
        fallbackAttempted = fallbackAttempted,
    )

    private fun isLikelyOAuthConfigError(detail: String): Boolean =
        detail.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            detail.contains("10:", ignoreCase = true) ||
            detail.contains("28444", ignoreCase = true) ||
            detail.contains("reauth", ignoreCase = true) ||
            detail.contains("not set up", ignoreCase = true) ||
            detail.contains("not authorized", ignoreCase = true) ||
            detail.contains("cannot find a matching credential", ignoreCase = true) ||
            detail.contains("test user", ignoreCase = true) ||
            detail.contains("client_id", ignoreCase = true)

    private fun isExplicitUserCancel(detail: String): Boolean =
        detail.contains("cancelled by the user", ignoreCase = true) ||
            detail.contains("canceled by the user", ignoreCase = true) ||
            detail.contains("user cancelled", ignoreCase = true) ||
            detail.contains("user canceled", ignoreCase = true)

    private fun oauthMismatchHint(context: Context, detail: String): String {
        val sha1 = getInstalledSigningSha1(context)
        val reason = if (detail.isNotBlank()) " ($detail)" else ""
        return "Google OAuth rejected this app$reason. Verify package ${context.packageName}, SHA-1 $sha1, and that GOOGLE_WEB_CLIENT_ID is your Web Client ID (not Android Client ID)."
    }

    private suspend fun executeCredentialRequest(
        credentialManager: CredentialManager,
        activity: Activity,
        request: GetCredentialRequest,
    ): String {
        val result = credentialManager.getCredential(activity, request)
        val cred = result.credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
            return googleCred.idToken
        }
        throw IllegalStateException("Unexpected credential type returned: ${cred.type}")
    }

    suspend fun requestGoogleIdToken(context: Context): Result<String> {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (!isGoogleClientConfigured()) {
            return Result.failure(
                GoogleAuthFailureException(
                    buildDebugInfo(
                        context = context,
                        summary = "Add GOOGLE_WEB_CLIENT_ID in the AI Studio Secrets panel to enable Google Sign-In.",
                        rawError = "GOOGLE_WEB_CLIENT_ID is empty or placeholder.",
                    )
                )
            )
        }
        if (!webClientId.endsWith(".apps.googleusercontent.com")) {
            return Result.failure(
                GoogleAuthFailureException(
                    buildDebugInfo(
                        context = context,
                        summary = "GOOGLE_WEB_CLIENT_ID must end with .apps.googleusercontent.com (use your OAuth Web Client ID).",
                        rawError = "Invalid client ID format.",
                    )
                )
            )
        }
        val activity = context.findActivity()
            ?: return Result.failure(
                GoogleAuthFailureException(
                    buildDebugInfo(
                        context = context,
                        summary = "Activity context unavailable for Google Sign-In.",
                    )
                )
            )

        val credentialManager = CredentialManager.create(activity)
        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
            .build()

        return try {
            Result.success(executeCredentialRequest(credentialManager, activity, primaryRequest))
        } catch (e: GetCredentialCancellationException) {
            val detail = e.errorMessage?.toString().orEmpty().trim()
            if (isLikelyOAuthConfigError(detail)) {
                return Result.failure(
                    GoogleAuthFailureException(
                        debugInfo = buildDebugInfo(
                            context = context,
                            summary = oauthMismatchHint(context, detail),
                            exceptionClass = e.javaClass.simpleName,
                            credentialType = e.type,
                            rawError = detail.ifBlank { e.message.orEmpty() },
                        ),
                        cause = e,
                    )
                )
            }
            if (isExplicitUserCancel(detail)) {
                return Result.failure(
                    IllegalStateException("Sign-in cancelled. Please select a Google account to continue.")
                )
            }
            // Retry once with standard non-filtered Google ID option for OEM/MIUI Credential Manager quirks
            try {
                val fallbackOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
                Result.success(executeCredentialRequest(credentialManager, activity, fallbackRequest))
            } catch (ce: CancellationException) {
                throw ce
            } catch (fe: GetCredentialException) {
                val fDetail = fe.errorMessage?.toString().orEmpty().trim()
                val combined = when {
                    detail.isNotBlank() && fDetail.isNotBlank() && fDetail != detail ->
                        "Primary: $detail | Fallback: $fDetail"
                    fDetail.isNotBlank() -> fDetail
                    detail.isNotBlank() -> detail
                    else -> fe.message.orEmpty().trim()
                }
                val summary = when {
                    isLikelyOAuthConfigError(combined) -> oauthMismatchHint(context, combined)
                    isExplicitUserCancel(fDetail) && detail.isBlank() ->
                        "Sign-in was cancelled after choosing an account. See details below to diagnose Play Services / OAuth rejection."
                    else -> "Google Sign-In failed. Copy the diagnostic details below and share them to pinpoint the exact cause."
                }
                Result.failure(
                    GoogleAuthFailureException(
                        debugInfo = buildDebugInfo(
                            context = context,
                            summary = summary,
                            exceptionClass = "${e.javaClass.simpleName} -> ${fe.javaClass.simpleName}",
                            credentialType = "${e.type} -> ${fe.type}",
                            rawError = combined.ifBlank { "(empty errorMessage from Credential Manager)" },
                            fallbackAttempted = true,
                        ),
                        cause = fe,
                    )
                )
            } catch (fe: Exception) {
                val fMsg = fe.message.orEmpty().trim()
                val combined = listOfNotNull(
                    detail.takeIf { it.isNotBlank() }?.let { "Primary: $it" },
                    fMsg.takeIf { it.isNotBlank() }?.let { "Fallback: $it" },
                ).joinToString(" | ")
                Result.failure(
                    GoogleAuthFailureException(
                        debugInfo = buildDebugInfo(
                            context = context,
                            summary = "Google Sign-In failed. Copy the diagnostic details below for inspection.",
                            exceptionClass = "${e.javaClass.simpleName} -> ${fe.javaClass.simpleName}",
                            credentialType = e.type,
                            rawError = combined.ifBlank { "(empty errorMessage)" },
                            fallbackAttempted = true,
                        ),
                        cause = fe,
                    )
                )
            }
        } catch (e: NoCredentialException) {
            Result.failure(
                GoogleAuthFailureException(
                    debugInfo = buildDebugInfo(
                        context = context,
                        summary = "No Google account found on this device. Add a Google account in phone Settings or use Email Sign-In.",
                        exceptionClass = e.javaClass.simpleName,
                        credentialType = e.type,
                        rawError = e.errorMessage?.toString().orEmpty().trim().ifBlank { e.message.orEmpty() },
                    ),
                    cause = e,
                )
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Result.failure(
                GoogleAuthFailureException(
                    debugInfo = buildDebugInfo(
                        context = context,
                        summary = "Google Play Services Credential Manager is unavailable on this device. Use Email Sign-In instead.",
                        exceptionClass = e.javaClass.simpleName,
                        credentialType = e.type,
                        rawError = e.errorMessage?.toString().orEmpty().trim().ifBlank { e.message.orEmpty() },
                    ),
                    cause = e,
                )
            )
        } catch (e: GetCredentialInterruptedException) {
            Result.failure(
                GoogleAuthFailureException(
                    debugInfo = buildDebugInfo(
                        context = context,
                        summary = "Google Sign-In was interrupted. Please try again.",
                        exceptionClass = e.javaClass.simpleName,
                        credentialType = e.type,
                        rawError = e.errorMessage?.toString().orEmpty().trim().ifBlank { e.message.orEmpty() },
                    ),
                    cause = e,
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString().orEmpty().trim().ifBlank { e.message.orEmpty().trim() }
            val summary = when {
                isLikelyOAuthConfigError(detail) -> oauthMismatchHint(context, detail)
                detail.isNotBlank() -> "Google Sign-In failed: $detail"
                else -> "Google Sign-In failed (${e.type}). Copy diagnostic details to inspect."
            }
            Result.failure(
                GoogleAuthFailureException(
                    debugInfo = buildDebugInfo(
                        context = context,
                        summary = summary,
                        exceptionClass = e.javaClass.simpleName,
                        credentialType = e.type,
                        rawError = detail.ifBlank { "(empty errorMessage)" },
                    ),
                    cause = e,
                )
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty().trim()
            val summary = if (isLikelyOAuthConfigError(msg)) {
                oauthMismatchHint(context, msg)
            } else {
                msg.ifBlank { "Google Sign-In failed. Check your OAuth Web Client ID and SHA-1 in Atlas Diagnostics." }
            }
            Result.failure(
                GoogleAuthFailureException(
                    debugInfo = buildDebugInfo(
                        context = context,
                        summary = summary,
                        exceptionClass = e.javaClass.simpleName,
                        rawError = msg.ifBlank { "(empty errorMessage)" },
                    ),
                    cause = e,
                )
            )
        }
    }
}
