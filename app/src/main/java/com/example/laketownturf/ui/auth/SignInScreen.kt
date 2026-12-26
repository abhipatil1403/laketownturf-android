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
import com.example.laketownturf.R
import com.example.laketownturf.ui.components.*

@Composable
fun SignInScreen(viewModel: SignInViewModel, onSignInSuccess: (SignInResult) -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableStateOf<AccessMode?>(null) }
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
    fun back() = switch(if (mode == AccessMode.SIGN_IN) null else AccessMode.SIGN_IN)
    BackHandler(enabled = mode != null) { back() }
    LaunchedEffect(state.signInResult) {
        state.signInResult?.let { password = ""; onSignInSuccess(it) }
    }

    Crossfade(targetState = mode == null, label = "Player access") { landing ->
        if (landing) {
            TurfLanding { switch(AccessMode.SIGN_IN) }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { back() }, enabled = !busy) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                        Text("Lake Town Turf", style = MaterialTheme.typography.titleMedium)
                    }
                    TurfHeader(when (screen) {
                        AccessMode.SIGN_IN -> "Welcome back"
                        AccessMode.CREATE -> "Join the squad"
                        AccessMode.RESET -> "Reset password"
                    }, "PLAYER ACCESS")
                    if (!reset) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(AccessMode.SIGN_IN, AccessMode.CREATE).forEach { option ->
                                val selected = option == screen
                                Surface(selected = selected, onClick = { if (!selected) switch(option) },
                                    enabled = !busy, modifier = Modifier.weight(1f),
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (selected) cs.primaryContainer else cs.surface,
                                    contentColor = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant) {
                                    Box(Modifier.heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                                        Text(if (option == AccessMode.CREATE) "Create account" else "Sign in",
                                            style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                        OutlinedButton(onClick = {
                            focus.clearFocus()
                            password = ""
                            showPassword = false
                            viewModel.signInWithGoogle(context)
                        }, enabled = !busy, shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                            Image(painterResource(R.drawable.ic_google_logo), null, Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Continue with Google", color = cs.onSurface)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HorizontalDivider(Modifier.weight(1f))
                            Text("or use email", Modifier.padding(horizontal = 14.dp),
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            HorizontalDivider(Modifier.weight(1f))
                        }
                    } else {
                        Text("Enter your account email to request a password reset link.")
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.error?.let { Text(it, color = cs.error, style = MaterialTheme.typography.bodyMedium) }
                    state.notice?.let { Text(it, color = cs.primary, style = MaterialTheme.typography.bodyMedium) }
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
                    Button(onClick = { submit() }, enabled = !busy, shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                        Text(when (screen) {
                            AccessMode.CREATE -> "Create account"
                            AccessMode.SIGN_IN -> "Sign in"
                            AccessMode.RESET -> "Send reset link"
                        })
                    }
                    if (reset) TextButton(onClick = { back() }, enabled = !busy) { Text("Back to sign in") }
                }
            }
        }
    }
}
