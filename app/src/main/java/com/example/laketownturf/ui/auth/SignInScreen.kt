package com.example.laketownturf.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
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
fun SignInScreen(landingSeen: Boolean, onStarted: () -> Unit, viewModel: SignInViewModel, onSignInSuccess: (SignInResult) -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableStateOf<AccessMode?>(if (landingSeen) AccessMode.SIGN_IN else null) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val busy = state.isLoading
    val cs = MaterialTheme.colorScheme
    fun switch(next: AccessMode?) {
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
    BackHandler(enabled = mode != null) { back() }
    LaunchedEffect(state.signInResult) {
        state.signInResult?.let { password = ""; onSignInSuccess(it) }
    }

    Crossfade(targetState = mode == null, label = "Authentication") { landing ->
        if (landing) {
            TurfLanding { onStarted(); switch(AccessMode.SIGN_IN) }
        } else {
            val screen = mode ?: AccessMode.SIGN_IN
            val create = screen == AccessMode.CREATE
            val reset = screen == AccessMode.RESET
            fun submit() {
                focus.clearFocus()
                viewModel.emailAction(email, password, screen)
            }
            Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 500.dp).fillMaxSize()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (create || reset) IconButton(onClick = { back() }, enabled = !busy, modifier = Modifier.align(Alignment.CenterStart)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                        Text("Lake Town Turf", style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant)
                    }
                    val retrying = state.retryProfile || state.pending == AuthAction.PROFILE
                    Text(
                        when {
                            retrying -> "Your profile"
                            create -> "Create account"
                            reset -> "Reset password"
                            else -> "Sign in"
                        },
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (retrying) {
                        Text(state.error ?: "Loading your player profile…", style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = viewModel::retryProfile, enabled = !busy, shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                            ActionLabel("Try again", busy)
                        }
                        TextButton(onClick = { back() }, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text("Use another account")
                        }
                        return@Column
                    }
                    if (reset) {
                        Text("Enter your account email to request a password reset link.")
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
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        if (showPassword) "Hide password" else "Show password")
                                }
                            }, imeAction = ImeAction.Done, onImeAction = { submit() })
                        if (create) {
                            Text("Use at least 6 characters. New players need admin approval before booking.",
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        } else {
                            TextButton(onClick = { switch(AccessMode.RESET) }, enabled = !busy,
                                modifier = Modifier.align(Alignment.End)) { Text("Forgot password?") }
                        }
                    }
                    val feedback = state.error ?: state.notice
                    if (feedback != null) {
                        Text(feedback, color = if (state.error != null) cs.error else cs.primary,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    Button(onClick = { submit() }, enabled = !busy, shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                        ActionLabel(when (screen) {
                            AccessMode.CREATE -> "Create account"
                            AccessMode.SIGN_IN -> "Sign in"
                            AccessMode.RESET -> "Send reset link"
                        }, state.pending == AuthAction.EMAIL)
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
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                            if (state.pending == AuthAction.GOOGLE) {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = cs.primary)
                            } else {
                                Image(painterResource(R.drawable.ic_google_logo), null, Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("Continue with Google", color = cs.onSurface)
                        }
                    }
                    TextButton(
                        onClick = { switch(if (create || reset) AccessMode.SIGN_IN else AccessMode.CREATE) },
                        enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(when {
                            reset -> "Back to sign in"
                            create -> "Already registered? Sign in"
                            else -> "New here? Create account"
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionLabel(label: String, loading: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(label, modifier = Modifier.padding(horizontal = 24.dp))
        if (loading) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterStart).size(18.dp),
                strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
