package com.example.laketownturf.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.example.laketownturf.R
import com.example.laketownturf.ui.components.*

@Composable
fun SignInScreen(viewModel: SignInViewModel, onSignInSuccess: (SignInResult) -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableStateOf(AccessMode.SIGN_IN) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val busy = state.isLoading
    val cs = MaterialTheme.colorScheme
    fun switch(next: AccessMode) {
        if (busy) return
        focus.clearFocus()
        password = ""
        showPassword = false
        viewModel.clearError()
        mode = next
    }
    fun back() {
        if (state.retryProfile) {
            viewModel.useAnotherAccount()
            password = ""
        } else if (mode != AccessMode.SIGN_IN) switch(AccessMode.SIGN_IN)
    }
    BackHandler(enabled = busy || state.retryProfile || mode != AccessMode.SIGN_IN) { if (!busy) back() }
    LaunchedEffect(state.signInResult) {
        state.signInResult?.let { password = ""; onSignInSuccess(it) }
    }

    val scroll = rememberScrollState()
    LaunchedEffect(mode) { scroll.scrollTo(0) }
    val screen = mode
    val create = screen == AccessMode.CREATE
    val reset = screen == AccessMode.RESET
    fun submit() {
        focus.clearFocus()
        viewModel.emailAction(email, password, screen)
    }
    Box(Modifier.fillMaxSize().background(cs.background).safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 500.dp).fillMaxSize()
            .verticalScroll(scroll).padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val retrying = state.retryProfile || state.pending == AuthAction.PROFILE
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
                if (create || reset || retrying) {
                    IconButton(onClick = { back() }, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when {
                        retrying -> "Your profile"
                        create -> "Sign up"
                        reset -> "Reset password"
                        else -> "Sign in"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    when {
                        retrying -> state.error ?: "Loading your player profile…"
                        reset -> "Enter your email to receive a password reset link."
                        create -> "The society office reviews new accounts before you can book."
                        else -> "Sign in to book a slot and manage your matches."
                    },
                    minLines = 2, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant
                )
            }
            if (retrying) {
                LTTButton("Try again", viewModel::retryProfile, Modifier.fillMaxWidth(), isLoading = busy)
                TextButton(onClick = { back() }, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Use another account")
                }
                return@Column
            }
            LTTTextField(email, { email = it; viewModel.clearError() }, "Email address",
                keyboardType = KeyboardType.Email, enabled = !busy,
                imeAction = if (reset) ImeAction.Done else ImeAction.Next,
                onImeAction = { if (reset) submit() else focus.moveFocus(FocusDirection.Down) })
            if (!reset) {
                LTTTextField(password, { password = it; viewModel.clearError() }, "Password",
                    enabled = !busy, keyboardType = KeyboardType.Password,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(enabled = !busy, onClick = { showPassword = !showPassword }) {
                            Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                if (showPassword) "Hide password" else "Show password")
                        }
                    }, imeAction = ImeAction.Done, onImeAction = { submit() })
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (create) {
                        Text("Use at least 6 characters.", style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant)
                    } else {
                        TextButton(onClick = { switch(AccessMode.RESET) }, enabled = !busy,
                            modifier = Modifier.align(Alignment.CenterEnd)) { Text("Forgot password?") }
                    }
                }
            }
            LTTButton(
                text = when (screen) {
                    AccessMode.CREATE -> "Create account"
                    AccessMode.SIGN_IN -> "Sign in"
                    AccessMode.RESET -> "Send reset link"
                },
                onClick = { submit() }, enabled = !busy, isLoading = state.pending == AuthAction.EMAIL,
                modifier = Modifier.fillMaxWidth()
            )
            val feedback = state.error ?: state.notice
            if (feedback != null) {
                Text(feedback, color = if (state.error != null) cs.error else cs.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (!reset) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f))
                    Text("or", Modifier.padding(horizontal = 14.dp),
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    HorizontalDivider(Modifier.weight(1f))
                }
                OutlinedButton(onClick = {
                    focus.clearFocus()
                    password = ""
                    showPassword = false
                    viewModel.signInWithGoogle(context)
                }, enabled = !busy, shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    ActionContent("Continue with Google", state.pending == AuthAction.GOOGLE) {
                        Image(painterResource(R.drawable.ic_google_logo), null, Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Continue with Google", color = cs.onSurface)
                    }
                }
            }
            TextButton(
                onClick = { switch(if (create || reset) AccessMode.SIGN_IN else AccessMode.CREATE) },
                enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(when {
                    reset -> "Back to sign in"
                    create -> "Already registered? Sign in"
                    else -> "New here? Sign up"
                })
            }
        }
    }
}
