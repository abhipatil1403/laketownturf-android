package com.example.laketownturf.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.example.laketownturf.data.model.UserType
import com.example.laketownturf.ui.components.LTTButton
import com.example.laketownturf.ui.components.LTTTextField

@Composable
fun CompleteProfileScreen(
    viewModel: CompleteProfileViewModel,
    onProfileComplete: () -> Unit,
    onLegal: (String) -> Unit,
    onSignOut: () -> Unit,
    onEnableReminders: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val cs = MaterialTheme.colorScheme

    // Handle completion
    LaunchedEffect(uiState.isComplete) {
        if (uiState.isComplete) {
            onProfileComplete()
        }
    }

    // Handle errors
    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    val focus = LocalFocusManager.current
    val phone = remember { FocusRequester() }
    val location = remember { FocusRequester() }
    val flat = remember { FocusRequester() }
    val resident = uiState.type == UserType.SOCIETY
    val editable = !uiState.isLoading
    val type = MaterialTheme.typography

    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = cs.background,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            PlayerHeader()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Email, null, Modifier.size(18.dp), tint = cs.primary)
                Text(uiState.email.ifBlank { "Signed in" }, Modifier.weight(1f).padding(start = 8.dp),
                    style = type.bodySmall, color = cs.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = onSignOut, enabled = editable) { Text("Switch account") }
            }
            ProfileSection("Contact details") {
                LTTTextField(
                    value = uiState.name, onValueChange = viewModel::onNameChange,
                    label = "Full name", enabled = editable,
                    leadingIcon = { Icon(Icons.Outlined.Person, null) },
                    keyboardCapitalization = KeyboardCapitalization.Words,
                    onImeAction = { phone.requestFocus() },
                )
                LTTTextField(
                    value = uiState.phone, onValueChange = viewModel::onPhoneChange,
                    modifier = Modifier.focusRequester(phone), enabled = editable,
                    label = "Phone number", placeholder = "9876543210",
                    leadingIcon = { Icon(Icons.Outlined.Phone, null) },
                    prefix = { Text("+91 ") },
                    keyboardType = KeyboardType.Phone, error = uiState.phoneError,
                    onImeAction = { location.requestFocus() },
                )
            }
            Spacer(Modifier.height(14.dp))
            ProfileSection("Are you a Lake Town resident?") {
                Row(Modifier.fillMaxWidth().selectableGroup()
                    .background(cs.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(4.dp)) {
                    listOf(UserType.SOCIETY, UserType.OUTSIDER).forEach { option ->
                        val selected = uiState.type == option
                        val society = option == UserType.SOCIETY
                        Surface(
                            selected = selected, enabled = editable,
                            onClick = {
                                if (!selected) {
                                    focus.clearFocus()
                                    viewModel.onTypeChange(option)
                                }
                            },
                            modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                            color = if (selected) cs.primary else Color.Transparent,
                            contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                        ) {
                            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (society) Icons.Outlined.Apartment else Icons.Outlined.PersonOutline,
                                    null, Modifier.size(18.dp))
                                Text(if (society) "Resident" else "Guest", style = type.labelLarge)
                            }
                        }
                    }
                }
                if (resident) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LTTTextField(
                            value = uiState.blockNo, onValueChange = viewModel::onBlockNoChange,
                            label = "Block", placeholder = "D1", enabled = editable,
                            modifier = Modifier.weight(1f).focusRequester(location),
                            keyboardCapitalization = KeyboardCapitalization.Characters,
                            onImeAction = { flat.requestFocus() },
                        )
                        LTTTextField(
                            value = uiState.flatNo, onValueChange = viewModel::onFlatNoChange,
                            label = "Flat number", placeholder = "101", enabled = editable,
                            modifier = Modifier.weight(1f).focusRequester(flat),
                            keyboardType = KeyboardType.Number, imeAction = ImeAction.Done,
                            onImeAction = { focus.clearFocus() },
                        )
                    }
                } else {
                    LTTTextField(
                        value = uiState.address, onValueChange = viewModel::onAddressChange,
                        label = "Full address", placeholder = "Building, street and locality",
                        modifier = Modifier.fillMaxWidth().focusRequester(location),
                        keyboardCapitalization = KeyboardCapitalization.Words,
                        singleLine = false, enabled = editable, imeAction = ImeAction.Done,
                        onImeAction = { focus.clearFocus() },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    enabled = editable,
                    checked = uiState.isAgreedToTerms,
                    onCheckedChange = { viewModel.onTermsAgreementChange(it) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = cs.primary,
                        uncheckedColor = cs.outline
                    )
                )
                val annotatedString = buildAnnotatedString {
                    append("I agree to the ")

                    pushLink(LinkAnnotation.Clickable("terms") { onLegal("terms") })
                    withStyle(style = SpanStyle(color = cs.primary, fontWeight = FontWeight.Bold)) {
                        append("Terms of Service")
                    }
                    pop()

                    append(" and ")

                    pushLink(LinkAnnotation.Clickable("privacy") { onLegal("privacy") })
                    withStyle(style = SpanStyle(color = cs.primary, fontWeight = FontWeight.Bold)) {
                        append("Privacy Policy")
                    }
                    pop()

                    append(".")
                }

                Text(
                    text = annotatedString,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            // Submit Button
            LTTButton(
                text = "Request approval",
                onClick = {
                    focus.clearFocus()
                    viewModel.submitProfile()
                },
                isLoading = uiState.isLoading,
                enabled = editable && uiState.name.isNotBlank() && uiState.phone.length == 10 &&
                          uiState.isAgreedToTerms &&
                          ((uiState.type == UserType.OUTSIDER && uiState.address.isNotBlank()) ||
                           (uiState.type == UserType.SOCIETY && uiState.flatNo.isNotBlank() && uiState.blockNo.isNotBlank())),
                modifier = Modifier.fillMaxWidth(),
            )

            TextButton(onClick = onEnableReminders, enabled = editable,
                modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Outlined.Notifications, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Remind me to finish later")
            }
        }
    }
}

@Composable
private fun ProfileSection(title: String, fields: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            fields()
        }
    }
}

@Composable
private fun PlayerHeader() {
    Box(Modifier.fillMaxWidth().background(
        Brush.linearGradient(listOf(Color(0xFF005742), Color(0xFF07332D))),
        RoundedCornerShape(24.dp)
    )) {
        Canvas(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(82.dp, 104.dp)) {
            val ink = Color(0xFF91FFBD).copy(alpha = 0.32f)
            val line = Stroke(1.5.dp.toPx())
            drawRect(ink, style = line)
            drawLine(ink, Offset(0f, center.y), Offset(size.width, center.y), line.width)
            drawCircle(ink, size.width * .18f, style = line)
            drawCircle(ink, 2.dp.toPx())
            val area = Size(size.width * .54f, size.height * .17f)
            for (y in listOf(0f, size.height - area.height)) {
                drawRect(ink, Offset(center.x - area.width / 2, y), area, style = line)
            }
        }
        Column(Modifier.padding(20.dp).heightIn(min = 112.dp),
            verticalArrangement = Arrangement.Center) {
            Text("Complete your profile", Modifier.padding(end = 88.dp),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text("The society office will review your details before you can book.",
                Modifier.padding(end = 88.dp), style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD3F6E5))
        }
    }
}
