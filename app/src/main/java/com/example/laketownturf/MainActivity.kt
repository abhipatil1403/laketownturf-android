package com.example.laketownturf

import com.example.laketownturf.navigation.LaunchSession
import com.example.laketownturf.navigation.readLocalSession
import kotlinx.coroutines.withContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.doOnPreDraw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.example.laketownturf.utils.TurfClock
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.laketownturf.data.repository.AuthRepository
import com.example.laketownturf.data.repository.UserRepository
import com.example.laketownturf.navigation.AppNavigation
import com.example.laketownturf.theme.LakeTownTurfTheme
import com.example.laketownturf.utils.ThemePreference
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch

import com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback
import com.cashfree.pg.core.api.utils.CFErrorResponse
import com.example.laketownturf.utils.PaymentManager


class MainActivity : ComponentActivity(), CFCheckoutResponseCallback {
    private var awaitingRoute = true
    private var pendingLink by mutableStateOf<Uri?>(null)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted: Boolean ->
        val reminderUid = pendingProfileReminderUid
        pendingProfileReminderUid = null
        if (isGranted && reminderUid != null) {
            registerProfileReminderTarget(reminderUid)
        } else if (!isGranted) {
            Toast.makeText(this, "Notifications disabled", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        try {
            com.cashfree.pg.api.CFPaymentGatewayService.getInstance().setCheckoutCallback(this)
        } catch (e: com.cashfree.pg.core.api.exception.CFException) {
            android.util.Log.e("LakeTownTurf", "Cashfree checkout callback setup failed", e)
        }
        splash.setKeepOnScreenCondition { awaitingRoute }
        pendingLink = if (savedInstanceState == null) launchLink(intent)
            else savedInstanceState.getString("pendingLink")?.let(Uri::parse)
        // Navigation must never dispatch an external intent before checking account status.
        setIntent(Intent(this, MainActivity::class.java))

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { TurfClock.runWhileVisible() }
        }
        enableEdgeToEdge()
        lifecycleScope.launch {
            val session = withContext(Dispatchers.IO) { readLocalSession() }
            (application as LakeTownTurfApp).themeReady.await()
            showApp(session)
        }
    }

    private fun showApp(session: LaunchSession) {
        setContent {
            val isDark by ThemePreference.isDarkMode.collectAsState()
            // The in-app theme can differ from Android's system appearance.
            androidx.compose.runtime.SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = !isDark
            }

            LakeTownTurfTheme(isDarkTheme = isDark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppNavigation(
                        initial = session,
                        onRouteReady = { awaitingRoute = false },
                        pendingLink = pendingLink,
                        consumeLink = { pendingLink = null },
                        onEnableProfileReminders = ::requestProfileReminderOptIn,
                        onPlayerReady = {
                            if (!requestedNotifications) {
                                requestedNotifications = true
                                window.decorView.doOnPreDraw { view ->
                                    view.post {
                                        if (!isFinishing && !isDestroyed) {
                                            fetchFcmToken()
                                            askNotificationPermission()
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launchLink(intent)?.let { pendingLink = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingLink", pendingLink?.toString())
        super.onSaveInstanceState(outState)
    }

    private fun launchLink(intent: Intent): Uri? =
        intent.getStringExtra("link")?.let(Uri::parse) ?: intent.data

    private var requestedNotifications = false
    private var pendingProfileReminderUid: String? = null

    private fun requestProfileReminderOptIn() {
        val uid = AuthRepository().currentUser?.uid ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingProfileReminderUid = uid
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            registerProfileReminderTarget(uid)
        }
    }

    private fun registerProfileReminderTarget(uid: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                if (AuthRepository().currentUser?.uid == uid) {
                    val result = UserRepository().registerProfileReminderTarget(uid, token)
                    runOnUiThread {
                        if (result.isSuccess) {
                            Toast.makeText(this@MainActivity, "We’ll remind you if your profile is still unfinished.", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(this@MainActivity, "Could not enable profile reminders. Try again later.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Could not enable profile reminders. Try again later.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                // Permission already granted
            } else {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun fetchFcmToken() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val auth = AuthRepository()
                val uid = auth.currentUser?.uid ?: return@launch
                val token = FirebaseMessaging.getInstance().token.await()
                if (auth.currentUser?.uid == uid) UserRepository().updateFcmToken(uid, token)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Play services may be offline. onNewToken and the next launch retry registration.
            }
        }
    }

    override fun onPaymentVerify(orderID: String) {
        com.example.laketownturf.service.CheckoutTaskService.finish(this, orderID)
        PaymentManager.handleSuccess(orderID)
    }

    override fun onPaymentFailure(cfErrorResponse: CFErrorResponse, orderID: String) {
        com.example.laketownturf.service.CheckoutTaskService.finish(this, orderID)
        PaymentManager.handleError(orderID, cfErrorResponse.message)
    }
}
