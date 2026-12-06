package com.example.ui.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isNullOrBlank()) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    val activityContext: Context = context.findActivity() ?: context

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {},
) {
    val clientId = resolveWebClientId(context)
    if (clientId.isNullOrBlank()) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Unable to launch Google Sign-In without a foreground Activity")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google Sign-In")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            if (isReauth16Failure(e.message)) {
                clearCredentialStateQuietly(credentialManager)
            }
            onAuthCancelled(e.message)
        } catch (e: GoogleIdTokenParsingException) {
            Log.e("Auth", "Invalid Google ID token response", e)
            onAuthError(e.localizedMessage ?: "Invalid Google ID token")
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credentials available on device: ${e.message}", e)
            onAuthError(e.localizedMessage ?: "No Google Account found on this device")
        } catch (e: GetCredentialInterruptedException) {
            Log.w("Auth", "Google Sign-In interrupted: ${e.message}", e)
            onAuthError(e.localizedMessage ?: "Sign-in interrupted. Please try again.")
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e("Auth", "Credential Manager provider configuration error", e)
            onAuthError(e.localizedMessage ?: "Google Play Services Credential Manager is unavailable")
        } catch (e: GetCredentialUnsupportedException) {
            Log.e("Auth", "Credential Manager unsupported on device", e)
            onAuthError(e.localizedMessage ?: "Credential Manager is not supported on this device")
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Credential retrieval failed", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In failed")
        } catch (e: FirebaseAuthException) {
            Log.e("Auth", "Firebase signInWithCredential failed (${e.errorCode})", e)
            onAuthError(e.localizedMessage ?: "Firebase authentication failed (${e.errorCode})")
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

suspend fun reauthenticateWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("User is not signed in"))
    val clientId = resolveWebClientId(context)
        ?: return Result.failure(IllegalStateException("Google Sign-In configuration missing: default_web_client_id"))
    val activity = context.findActivity()
        ?: return Result.failure(IllegalStateException("Foreground Activity required for reauthentication"))

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
            user.reauthenticate(GoogleAuthProvider.getCredential(idToken, null)).await()
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Unexpected credential type"))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Google reauthentication cancelled: ${e.message}", e)
        if (isReauth16Failure(e.message)) {
            clearCredentialStateQuietly(credentialManager)
        }
        Result.failure(e)
    } catch (e: Exception) {
        Log.e("Auth", "Google reauthentication failed", e)
        Result.failure(e)
    }
}

@SuppressLint("DiscouragedApi")
private fun resolveWebClientId(context: Context): String? {
    return try {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId != 0) context.getString(resId).takeIf { it.isNotBlank() } else null
    } catch (_: Exception) {
        null
    }
}

private fun isReauth16Failure(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    return message.contains("16", ignoreCase = true) ||
        message.contains("reauth", ignoreCase = true)
}

private suspend fun clearCredentialStateQuietly(credentialManager: CredentialManager) {
    withContext(NonCancellable) {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w("Auth", "Failed to clear credential state: ${e.message}")
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

data class AppSigningInfo(
    val packageName: String,
    val sha1: String?,
    val sha256: String?,
)

fun getAppSigningInfo(context: Context): AppSigningInfo {
    val pkgName = context.packageName
    return try {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pkgInfo = context.packageManager.getPackageInfo(
                pkgName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signingInfo = pkgInfo.signingInfo
            when {
                signingInfo == null -> emptyArray()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            val pkgInfo = context.packageManager.getPackageInfo(
                pkgName,
                PackageManager.GET_SIGNATURES
            )
            @Suppress("DEPRECATION")
            pkgInfo.signatures ?: emptyArray()
        }
        val certBytes = signatures.firstOrNull()?.toByteArray()
        if (certBytes == null) {
            AppSigningInfo(pkgName, null, null)
        } else {
            AppSigningInfo(
                packageName = pkgName,
                sha1 = digestHex(certBytes, "SHA-1"),
                sha256 = digestHex(certBytes, "SHA-256"),
            )
        }
    } catch (e: Exception) {
        Log.w("Auth", "Could not read app signing info: ${e.message}")
        AppSigningInfo(pkgName, null, null)
    }
}

private fun digestHex(bytes: ByteArray, algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm).digest(bytes)
    return digest.joinToString(":") { "%02X".format(it) }
}
