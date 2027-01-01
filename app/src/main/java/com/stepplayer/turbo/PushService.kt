package com.stepplayer.turbo

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * إشعارات FCM عبر الموضوع all_users. والتطبيق في الخلفية يعرض النظام الإشعار بنفسه،
 * وهذه الخدمة تعرضه حين يكون التطبيق مفتوحاً.
 */
class PushService : FirebaseMessagingService() {

    override fun onNewToken(token: String) = subscribe()

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"]
        val body = message.notification?.body ?: message.data["body"]
        if (title == null && body == null) return
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, SplashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = android.app.Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title ?: getString(R.string.app_name))
            .setContentText(body.orEmpty())
            .setStyle(android.app.Notification.BigTextStyle().bigText(body.orEmpty()))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(message.messageId.hashCode(), notification)
    }

    companion object {
        private const val CHANNEL = "updates"
        private const val TOPIC = "all_users"

        fun subscribe() {
            FirebaseMessaging.getInstance().subscribeToTopic(TOPIC)
        }

        fun createChannel(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.push_channel), NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }
}
