package com.example.laketownturf.ui.auth

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.laketownturf.data.model.UserStatus
import com.example.laketownturf.data.repository.AuthRepository
import com.example.laketownturf.data.repository.UserRepository
import kotlinx.coroutines.withTimeoutOrNull
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state for the sign-in flow.
 */
enum class AccessMode { SIGN_IN, CREATE, RESET }

data class SignInUiState(
    val pending: AuthAction? = null,
    val retryProfile: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val signInResult: SignInResult? = null,
) {
    val isLoading get() = pending != null
}

enum class AuthAction { GOOGLE, EMAIL, PROFILE }

/**
 * Possible outcomes after successful sign-in.
 */
sealed class SignInResult {
    /** User is active, proceed to main app. */
    data object Active : SignInResult()
    /** User is pending admin approval. */
    data object Pending : SignInResult()
    /** No user document found â€” new user needs to complete their profile. */
    data object NoAccount : SignInResult()
}

class SignInViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val userRepository: UserRepository = UserRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    fun signInWithGoogle(context: Context) = submit(AuthAction.GOOGLE) {
        checkUserStatus(authRepository.signInWithGoogle(context).getOrThrow().uid)
    }

    fun emailAction(email: String, password: String, mode: AccessMode) {
        if (uiState.value.isLoading) return
        val address = email.trim()
        val error = when {
            !android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches() -> "Enter a valid email address."
            mode == AccessMode.CREATE && password.length < 6 -> "Use at least 6 characters for your password."
            mode != AccessMode.RESET && password.isEmpty() -> "Enter your password."
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(error = error, notice = null) }
            return
        }
        submit(AuthAction.EMAIL) {
            if (mode == AccessMode.RESET) {
                try {
                    authRepository.resetPassword(address)
                } catch (e: FirebaseAuthException) {
                    if (e.errorCode != "ERROR_USER_NOT_FOUND") throw e
                }
                _uiState.update { it.copy(notice = "If this address has an account, check your inbox for a reset link.") }
            } else {
                val user = authRepository.authenticateEmail(address, password, mode == AccessMode.CREATE)
                checkUserStatus(user.uid)
            }
        }
    }

    private fun submit(source: AuthAction, action: suspend () -> Unit) {
        if (uiState.value.isLoading) return
        _uiState.value = SignInUiState(pending = source)
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: GetCredentialCancellationException) {
                _uiState.update { it.copy(error = "Google sign-in didn’t finish. Try again or use email.") }
            } catch (e: Exception) {
                val message = when (e) {
                    is NoCredentialException -> "No Google account available. Add an account in Android Settings or use email."
                    is GetCredentialException -> "Google couldn’t verify this app. Check Google Play services and the app’s signing certificate."
                    is FirebaseNetworkException -> "Check your internet connection and try again."
                    is FirebaseTooManyRequestsException -> "Too many attempts. Try again later."
                    is FirebaseAuthException -> when (e.errorCode) {
                        "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                            "This email already has an account. Sign in with your original method."
                        "ERROR_WEAK_PASSWORD" -> "Choose a stronger password with a mix of letters and numbers."
                        "ERROR_OPERATION_NOT_ALLOWED" -> "This sign-in method is disabled. Contact the turf admin."
                        "ERROR_USER_DISABLED" -> "Your account is disabled. Contact the turf admin."
                        "ERROR_INVALID_EMAIL" -> "Check your email address."
                        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_LOGIN_CREDENTIALS" ->
                            if (source == AuthAction.GOOGLE) "Firebase couldn’t verify your Google account. Check the app’s Google configuration."
                            else "Check your email and password."
                        else -> "Could not authenticate. Please try again."
                    }
                    else -> "Could not complete this request. Please try again."
                }
                _uiState.update { it.copy(error = message) }
            } finally {
                _uiState.update { it.copy(pending = null) }
            }
        }
    }

    fun retryProfile() = submit(AuthAction.PROFILE) {
        val user = authRepository.currentUser
        if (user == null) {
            _uiState.update { it.copy(error = "Your session expired. Sign in again.") }
        } else {
            checkUserStatus(user.uid)
        }
    }

    fun useAnotherAccount() {
        if (uiState.value.isLoading) return
        authRepository.signOut()
        _uiState.value = SignInUiState()
    }

    private suspend fun checkUserStatus(uid: String) {
        val result = withTimeoutOrNull(15_000L) { userRepository.getUser(uid) }
        if (result == null || result.isFailure) {
            val exception = result?.exceptionOrNull() as? FirebaseFirestoreException
            val message = if (exception?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                "You’re signed in, but access to your profile was denied. Contact the turf admin."
            else "You’re signed in. Check your connection and try loading your profile again."
            _uiState.update { it.copy(error = message, retryProfile = true) }
            return
        }
        val user = result.getOrThrow()
        val destination = when {
            user == null || user.needsDetails() -> SignInResult.NoAccount
            user.status == UserStatus.ACTIVE -> SignInResult.Active
            else -> SignInResult.Pending
        }
        _uiState.update { it.copy(signInResult = destination) }
        if (user != null) {
            // Token refresh should not hold up navigation or depend on this screen staying open.
            com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (authRepository.currentUser?.uid == uid) {
                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        .collection("users").document(uid).update("fcmToken", token)
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null, notice = null) }
    }
}
