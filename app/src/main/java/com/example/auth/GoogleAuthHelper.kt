package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException

fun Context?.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

object GoogleAuthHelper {

    fun isGoogleClientConfigured(): Boolean {
        val raw = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        return raw.isNotEmpty() && !raw.startsWith("UNCONFIGURED") && !raw.startsWith("YOUR_")
    }

    suspend fun requestGoogleIdToken(context: Context): Result<String> {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (!isGoogleClientConfigured()) {
            return Result.failure(
                IllegalStateException("Add GOOGLE_WEB_CLIENT_ID in the AI Studio Secrets panel to enable Google Sign-In.")
            )
        }
        if (!webClientId.endsWith(".apps.googleusercontent.com")) {
            return Result.failure(
                IllegalStateException("GOOGLE_WEB_CLIENT_ID must end with .apps.googleusercontent.com (use your OAuth Web Client ID).")
            )
        }
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Activity context unavailable."))

        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        return try {
            val credentialManager = CredentialManager.create(activity)
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                Result.success(googleCred.idToken)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned."))
            }
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Sign-in cancelled. Please select a Google account to continue."))
        } catch (_: NoCredentialException) {
            Result.failure(
                IllegalStateException("No Google account found on this device. Add a Google account in phone Settings or use Email Sign-In.")
            )
        } catch (_: GetCredentialProviderConfigurationException) {
            Result.failure(
                IllegalStateException("Google Play Services Credential Manager is unavailable on this device. Use Email Sign-In instead.")
            )
        } catch (_: GetCredentialInterruptedException) {
            Result.failure(IllegalStateException("Google Sign-In was interrupted. Please try again."))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            val friendly = when {
                detail.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                    detail.contains("10:", ignoreCase = true) ||
                    detail.contains("reauth", ignoreCase = true) ||
                    detail.contains("28444", ignoreCase = true) ->
                    "Google OAuth config mismatch. Confirm Android package com.aistudio.spendwise.qvrkzm and SHA-1 are added in Google Cloud Console."
                detail.isNotBlank() -> "Google Sign-In failed: $detail"
                else -> "Google Sign-In failed (${e.type}). Check package/SHA-1 in Google Cloud Console."
            }
            Result.failure(IllegalStateException(friendly))
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val friendly = if (msg.contains("DEVELOPER_ERROR", ignoreCase = true) || msg.contains("10:")) {
                "Google OAuth config mismatch. Confirm package com.aistudio.spendwise.qvrkzm and SHA-1 in Google Cloud Console."
            } else {
                msg.ifBlank { "Google Sign-In failed. Check your OAuth Web Client ID and SHA-1." }
            }
            Result.failure(IllegalStateException(friendly))
        }
    }
}
