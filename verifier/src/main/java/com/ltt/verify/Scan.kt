package com.ltt.verify

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.codescanner.*
import com.google.mlkit.vision.barcode.common.Barcode
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.*

private const val BASE = "https://lake-town-turf-admin.netlify.app/.netlify/functions/verify-receipt?token="
private data class ResultCard(val title: String, val details: String, val valid: Boolean = false)

class Scan : ComponentActivity() {
    private var result by mutableStateOf<ResultCard?>(null)
    private var progress by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LakeTownTurfTheme(isSystemInDarkTheme()) {
                LaunchedEffect(result) {
                    if (result != null) {
                        delay(45000)
                        result = null
                    }
                }
                VerifyScreen(result, progress, ::scan)
            }
        }
    }

    private fun scan() {
        if (progress.isNotEmpty()) return
        result = null
        progress = "Opening scanner…"
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        GmsBarcodeScanning.getClient(this, options).startScan()
            .addOnCanceledListener { progress = "" }
            .addOnFailureListener {
                progress = ""
                result = ResultCard("Scanner unavailable", "Check Google Play services and your internet connection.")
            }
            .addOnSuccessListener { code ->
                val url = code.rawValue.orEmpty()
                if (!url.startsWith(BASE) || !url.removePrefix(BASE).matches(Regex("[A-Za-z0-9_-]{43}"))) {
                    progress = ""
                    result = ResultCard("Invalid QR", "Scan the QR code on a Lake Town Turf receipt.")
                } else lifecycleScope.launch {
                    progress = "Checking booking…"
                    result = withContext(Dispatchers.IO) { verify(url) }
                    progress = ""
                }
            }
    }

    private fun verify(url: String): ResultCard {
        val connection = URL(url + "&format=json").openConnection() as HttpURLConnection
        return try {
            connection.apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = 8000
                readTimeout = 8000
            }
            check(connection.responseCode == 200)
            val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            ResultCard(data.getString("title"), data.getString("details"), data.getBoolean("ok"))
        } catch (_: Exception) {
            ResultCard("Unable to verify", "Check your connection and scan again before entry.")
        } finally {
            connection.disconnect()
        }
    }
}

@Composable
private fun VerifyScreen(result: ResultCard?, progress: String, scan: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val accent = if (result?.valid == false) cs.error else cs.primary
    val scroll = rememberScrollState()
    LaunchedEffect(result, progress) { scroll.scrollTo(0) }
    Scaffold { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = MaterialTheme.shapes.medium, color = Color(0xFF0AB95D)) {
                    Icon(painterResource(R.drawable.verify), null, Modifier.size(48.dp), tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("LT Verify", style = type.titleLarge)
                    Text("Lake Town Turf", style = type.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f).widthIn(max = 500.dp).fillMaxWidth().verticalScroll(scroll),
                verticalArrangement = Arrangement.Center) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(shape = MaterialTheme.shapes.extraLarge,
                            color = if (result?.valid == false) cs.errorContainer else cs.primaryContainer) {
                            Box(Modifier.size(if (result == null) 112.dp else 72.dp), contentAlignment = Alignment.Center) {
                                if (progress.isNotEmpty()) CircularProgressIndicator()
                                else Icon(when (result?.valid) {
                                    true -> Icons.Rounded.CheckCircle
                                    false -> Icons.Rounded.Cancel
                                    null -> Icons.Rounded.QrCodeScanner
                                }, null, Modifier.fillMaxSize(.6f), tint = accent)
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        Text(progress.ifEmpty { result?.title ?: "Verify a receipt" }, style = type.headlineSmall,
                            color = if (result == null) cs.onSurface else accent, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        if (result == null) {
                            Text("Scan the QR code on the player’s receipt to check their booking.",
                                style = type.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                        } else {
                            result.details.split("\n\n").forEach { line ->
                                val parts = line.split("  ", limit = 2)
                                if (parts.size == 2) {
                                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = cs.outlineVariant)
                                    Text(parts.first(), Modifier.fillMaxWidth(), style = type.labelMedium, color = cs.onSurfaceVariant)
                                    Text(parts.last(), Modifier.fillMaxWidth(), style = type.titleMedium)
                                } else Text(line, textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.VerifiedUser, null, Modifier.size(20.dp), tint = accent)
                    Text(if (result?.valid == false) "Do not allow entry until the booking is verified."
                        else "Check the player’s name, date and slot time before entry.",
                        style = type.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            Button(onClick = scan, enabled = progress.isEmpty(), shape = MaterialTheme.shapes.large,
                modifier = Modifier.padding(vertical = 16.dp).widthIn(max = 500.dp).fillMaxWidth().heightIn(min = 58.dp)) {
                Icon(Icons.Rounded.QrCodeScanner, null)
                Spacer(Modifier.width(10.dp))
                Text(if (result == null) "Scan receipt" else "Scan next receipt", style = type.titleMedium)
            }
        }
    }
}
