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
import com.example.laketownturf.utils.ErrorMessageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.google.firebase.messaging.FirebaseMessaging
import com.google.android.gms.tasks.OnCompleteListener

/**
 * UI state for the sign-in flow.
 */
enum class AccessMode { SIGN_IN, CREATE, RESET }

data class SignInUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val signInResult: SignInResult? = null,
)

/**
 * Possible outcomes after successful sign-in.
 */
sealed class SignInResult {
    /** User is active, proceed to main app. */
    data object Active : SignInResult()
    /** User is pending admin approval. */
    data object Pending : SignInResult()
    /** No user document found — new user needs to complete their profile. */
    data object NoAccount : SignInResult()
}

class SignInViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val userRepository: UserRepository = UserRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    fun signInWithGoogle(context: Context) = submit {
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
        submit {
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

    private fun submit(action: suspend () -> Unit) {
        if (uiState.value.isLoading) return
        _uiState.value = SignInUiState(isLoading = true)
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: GetCredentialCancellationException) {
                // Closing the Google account chooser is a normal way to return.
            } catch (e: Exception) {
                val message = when (e) {
                    is NoCredentialException -> "No Google account available. Add an account in Android Settings or use email."
                    is GetCredentialException -> "Google sign-in is unavailable. Check Google Play services or use email."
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
                            "Check your sign-in details or try another method."
                        else -> "Could not authenticate. Please try again."
                    }
                    else -> "Could not complete this request. Please try again."
                }
                _uiState.update { it.copy(error = message) }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    private suspend fun checkUserStatus(uid: String) {
        val userResult = userRepository.getUser(uid)
        userResult.fold(
            onSuccess = { user ->
                val signInResult = when {
                    user == null -> SignInResult.NoAccount
                    user.status == UserStatus.ACTIVE -> SignInResult.Active
                    else -> SignInResult.Pending
                }
                
                // Fetch and update FCM token if user exists
                if (user != null) {
                    FirebaseMessaging.getInstance().token.addOnCompleteListener(OnCompleteListener { task ->
                        if (task.isSuccessful) {
                            viewModelScope.launch {
                                userRepository.updateFcmToken(uid, task.result)
                            }
                        }
                    })
                }

                _uiState.update {
                    it.copy(isLoading = false, signInResult = signInResult)
                }
            },
            onFailure = { exception ->
                authRepository.signOut()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = ErrorMessageHelper.getFriendlyMessage(exception)
                    )
                }
            },
        )
    }

    fun clearError() {
        _uiState.update { it.copy(error = null, notice = null) }
    }
}
