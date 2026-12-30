package com.example.laketownturf.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.laketownturf.MainActivity
import com.example.laketownturf.R
import com.example.laketownturf.data.repository.AuthRepository
import com.example.laketownturf.data.repository.UserRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LakeTownTurfFCMService : FirebaseMessagingService() {

    private val authRepository = AuthRepository()
    private val userRepository = UserRepository()
    private val serviceScope = CoroutineScope(Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Refreshed token: $token")
        sendRegistrationToServer(token)
    }

    private fun sendRegistrationToServer(token: String?) {
        val currentUser = authRepository.currentUser
        if (currentUser != null && token != null) {
            serviceScope.launch {
                userRepository.updateFcmToken(currentUser.uid, token)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return
        val data = remoteMessage.data
        if (data["recipientUid"]?.let { it != uid } == true) return
        if (data.containsKey("title")) {
            showTurfNotification(this, data.getValue("title"), data["body"].orEmpty(),
                data["link"], (data["eventId"] ?: remoteMessage.messageId ?: data.toString()).hashCode())
            return
        }
        remoteMessage.notification?.let {
            val title = it.title ?: "Lake Town Turf"
            val body = it.body ?: ""
            val notificationId = remoteMessage.messageId?.hashCode() ?: System.currentTimeMillis().toInt()
            showTurfNotification(this, title, body, remoteMessage.data["link"] ?: it.link?.toString(), notificationId)
        }
    }

    companion object {
        private const val TAG = "FCMService"
    }
}

internal fun showTurfNotification(context: Context, title: String, messageBody: String, link: String?, notificationId: Int) = with(context) {
    val intent = Intent(this, MainActivity::class.java)
    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (link != null) intent.putExtra("link", link)
    val pendingIntent = PendingIntent.getActivity(
        this, notificationId, intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val channelId = getString(R.string.default_notification_channel_id)
    val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    val notificationBuilder = NotificationCompat.Builder(this, channelId)
        .setSmallIcon(R.drawable.notificationlogo) // Using notificationlogo for notification icon
        .setContentTitle(title)
        .setContentText(messageBody)
        .setAutoCancel(true)
        .setSound(defaultSoundUri)
        .setContentIntent(pendingIntent)

    val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    // Since android Oreo notification channel is needed.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            channelId,
            "General Notifications",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        notificationManager.createNotificationChannel(channel)
    }

    if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED) {
        notificationManager.notify(notificationId, notificationBuilder.build())
    }
}
