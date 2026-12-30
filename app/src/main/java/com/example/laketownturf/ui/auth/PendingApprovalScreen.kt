package com.example.laketownturf.ui.auth

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.laketownturf.data.model.UserStatus
import com.example.laketownturf.ui.components.LTTDangerButton
import com.example.laketownturf.ui.components.LTTSecondaryButton

/**
 * Gate screen shown when a user's account status is "pending".
 * Blocks access to the main app until admin approves.
 */
@Composable
fun PendingApprovalScreen(
    status: String = UserStatus.PENDING,
    reason: String? = null,
    onRefreshStatus: () -> Unit,
    onLogout: () -> Unit,
    isLoading: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val isRevoked = status == UserStatus.REJECTED

    var showLogoutDialog by remember { mutableStateOf(false) }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Sign out?") },
            text = { Text("Are you sure you want to sign out?") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) {
                    Text(androidx.compose.ui.res.stringResource(com.example.laketownturf.R.string.sign_out), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancel", color = cs.onSurface)
                }
            },
            containerColor = cs.surface,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SubcomposeAsyncImage(
                model = "file:///android_asset/closures/${if (isRevoked) "access_revoked" else "approval_pending"}.webp",
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(190.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = if (isRevoked) "Access revoked" else "Account pending approval",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = if (isRevoked) "Access to your account has been disabled.\nPlease reach out to the society office to resolve this." 
                       else "We're currently verifying your details.\nYou'll receive a notification as soon as your account is approved.",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
            )

            if (isRevoked && !reason.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cs.surface, RoundedCornerShape(8.dp))
                        .border(1.dp, cs.outlineVariant, RoundedCornerShape(8.dp))
                        .padding(16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Message from the office",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (isRevoked) {
                Spacer(Modifier.height(16.dp))
                Text("Contact office", style = MaterialTheme.typography.titleMedium)
                val office by remember { com.example.laketownturf.data.repository.SettingsRepository().observeSettings() }
                    .collectAsState(initial = null)
                com.example.laketownturf.ui.profile.OfficeContacts(office)
            }
            Spacer(modifier = Modifier.height(24.dp))

            // Refresh button
            LTTSecondaryButton(
                text = "Refresh status",
                isLoading = isLoading,
                onClick = onRefreshStatus,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Logout button
            LTTDangerButton(
                text = androidx.compose.ui.res.stringResource(com.example.laketownturf.R.string.sign_out),
                onClick = { showLogoutDialog = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
