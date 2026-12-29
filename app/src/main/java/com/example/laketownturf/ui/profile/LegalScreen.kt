package com.example.laketownturf.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private data class Policy(val title: String, val summary: String, val sections: List<Pair<String, String>>)

@Composable
internal fun LegalScreen(page: String, back: () -> Unit) {
    val policy = if (page == "privacy") privacyPolicy else termsOfService
    val cs = MaterialTheme.colorScheme
    ProfilePage(policy.title, back) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Updated 30 December 2026", style = MaterialTheme.typography.labelMedium, color = cs.primary)
            Text(policy.summary, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        Surface(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                policy.sections.forEachIndexed { index, (title, body) ->
                    if (index > 0) HorizontalDivider(color = cs.outlineVariant)
                    Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        Text(body, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private val privacyPolicy = Policy(
    "Privacy Policy",
    "How Lake Town Turf uses your information to manage access, bookings and payments.",
    listOf(
        "Your account" to "The society office uses your name, email address, phone number, membership details, flat number and profile photo where provided to identify you, verify eligibility and manage access. Firebase Authentication handles sign-in.",
        "Players and bookings" to "We use booking times, player and guest details, saved favourites and attendance-related booking history to manage slots, show activity, suggest times and calculate badges and streaks. Member names and flat details may appear in player selection. Ask players before entering their details.",
        "Receipts and refunds" to "Cashfree processes new payments. We use order and transaction references, amounts, payment status and refund records for receipts, reconciliation and cancellations. Refund requests may pass through Make. Authorised staff can scan the receipt QR code to check booking validity. Share receipts only with people you trust.",
        "Messages and feedback" to "We use your device notification token and preferences for booking updates, reminders and optional activity alerts. The office can read your feedback and reply. Avoid including passwords, payment credentials or sensitive personal information.",
        "Services and diagnostics" to "Google Firebase supports sign-in, database updates and notifications. Analytics and Crashlytics can process app activity, device identifiers, device information and crash reports. Netlify hosts services that handle booking operations and office requests.",
        "Your choices" to "Use Profile to edit your name and manage favourites and notification preferences. Android settings control delivery of all notifications. For access, correction, deletion or privacy concerns, contact the society office in person or through Profile → Contact office. Signing out leaves your records intact.",
        "Records and retention" to "Booking, payment and support records may be needed after a booking ends for refunds, accounting and dispute resolution. The office can explain retention periods and which records must be kept when you request deletion.",
    )
)

private val termsOfService = Policy(
    "Terms of Service",
    "What to expect when you reserve a slot, pay, cancel or visit the turf.",
    listOf(
        "Account and access" to "By using Lake Town Turf you agree to these terms and the society’s turf rules. Provide accurate details, keep your account private and book only for authorised players. The office reviews eligibility and can restrict access for misuse.",
        "Booking a slot" to "Times are in Indian Standard Time. Check the date, time, guest passes and total including applicable fees before paying. Availability can change. A successful payment may still require office approval. Check Bookings for confirmation before visiting.",
        "Payments" to "Cashfree handles new payments. If money is deducted while confirmation is pending, check Bookings before paying again. Contact the office with the transaction reference if the status stays unresolved. Never share an OTP or PIN.",
        "Cancellation window" to "For eligible bookings, cancellation normally closes four hours before play. If later, the deadline is 15 minutes after booking, capped at the slot start. Cancel before the countdown ends in Bookings. No-shows do not qualify for a refund.",
        "Refunds and closures" to "For an eligible Cashfree cancellation, the app requests the paid amount back to the original payment method. A pending refund is still processing. Check Bookings for updates and contact the office if it fails. If the office cancels a booking for maintenance, weather or an event, the full refund policy applies. A closure notice alone does not confirm a refund.",
        "At the turf" to "Show your current booking receipt for QR verification. Do not alter receipts or use another person’s booking without permission. Follow staff instructions, supervise guests, protect belongings and report damage or unsafe conditions. Abuse, fraud or damage may result in loss of access.",
        "Questions and changes" to "Use Profile → Contact office for help with a booking or dispute. You can also visit the society office. Review the latest terms before booking. These terms do not limit rights that cannot be excluded by law.",
    )
)
