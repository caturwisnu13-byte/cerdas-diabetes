package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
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

const val PATIENT_EMAIL_DOMAIN = "@pasien.cerdasdabetes.app"

/**
 * Converts a patient's username to the Firebase Auth Email/Password address used by the Web Petugas Portal.
 * Example: "Budi01" -> "budi01@pasien.cerdasdabetes.app".
 */
fun formatPatientAuthEmail(rawUsername: String): String {
    val cleaned = rawUsername.trim().lowercase()
    return if (cleaned.contains("@")) cleaned else "$cleaned$PATIENT_EMAIL_DOMAIN"
}

/**
 * Displays a human-friendly username label for patients who log in with the synthetic domain.
 */
fun displayPatientIdentifier(email: String): String {
    val normalized = email.trim().lowercase()
    return if (normalized.endsWith(PATIENT_EMAIL_DOMAIN)) {
        normalized.removeSuffix(PATIENT_EMAIL_DOMAIN)
    } else {
        normalized
    }
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun onUsernamePasswordSignInClicked(
    username: String,
    password: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val trimmedUsername = username.trim()
    if (trimmedUsername.isBlank()) {
        onAuthError("Mohon masukkan username pasien dari petugas kesehatan.")
        return
    }
    if (trimmedUsername.any { it.isWhitespace() }) {
        onAuthError("Username tidak boleh mengandung spasi.")
        return
    }
    if (password.length < 6) {
        onAuthError("Password minimal 6 karakter.")
        return
    }

    val authEmail = formatPatientAuthEmail(trimmedUsername)
    scope.launch {
        try {
            Firebase.auth.signInWithEmailAndPassword(authEmail, password).await()
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.w("Auth", "Patient account not found for username")
            onAuthError("Akun pasien tidak ditemukan. Pastikan username sesuai data dari Petugas Kesehatan.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w("Auth", "Invalid patient credentials")
            onAuthError("Username atau password salah. Silakan periksa kembali.")
        } catch (e: FirebaseNetworkException) {
            Log.w("Auth", "Network error during sign-in")
            onAuthError("Tidak ada koneksi internet. Periksa jaringan Anda lalu coba lagi.")
        } catch (e: Exception) {
            Log.e("Auth", "Username/password sign-in failed", e)
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true)) {
                onAuthError("Login Email/Password belum diaktifkan di Firebase Console proyek ini.")
            } else {
                onAuthError(msg.ifBlank { "Gagal masuk ke akun pasien. Silakan coba lagi." })
            }
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Konfigurasi Google Sign-In tidak ditemukan (default_web_client_id).")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Aktivitas layar tidak tersedia untuk proses masuk.")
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
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Jenis kredensial Google tidak dikenali.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Gagal masuk dengan akun Google.")
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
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
