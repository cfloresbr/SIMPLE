package cl.simple.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import cl.simple.app.MainActivity
import cl.simple.app.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class SimpleFirebaseMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        ensureChannel(this)

        val title = message.notification?.title ?: titleFor(message.data["eventType"])
        val body = message.notification?.body ?: bodyFor(message.data["eventType"])
        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_NOTIFICATIONS, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(
                message.data["deliveryId"]?.toLongOrNull()?.hashCode()
                    ?: message.messageId?.hashCode()
                    ?: System.currentTimeMillis().toInt(),
                notification
            )
        } catch (_: SecurityException) {
            // Android 13+ may deny notification permission. The in-app inbox remains available.
        }
    }

    private fun titleFor(eventType: String?): String = when (eventType) {
        "REPORT_RECEIVED" -> "Nuevo reporte pendiente"
        "REPORT_STATUS_CHANGED" -> "Actualización de SIMPLE"
        else -> "Aviso de SIMPLE"
    }

    private fun bodyFor(eventType: String?): String = when (eventType) {
        "REPORT_RECEIVED" -> "Ingresa a SIMPLE para revisar un nuevo reporte."
        "REPORT_STATUS_CHANGED" -> "Hay una actualización sobre uno de tus reportes. Inicia sesión para revisarla."
        else -> "Ingresa a SIMPLE para revisar tus avisos."
    }

    companion object {
        const val CHANNEL_ID = "simple_updates"
        const val EXTRA_OPEN_NOTIFICATIONS = "cl.simple.app.OPEN_NOTIFICATIONS"
        private const val CHANNEL_NAME = "Avisos de SIMPLE"
        private const val REQUEST_CODE = 4102

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    manager.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            CHANNEL_NAME,
                            NotificationManager.IMPORTANCE_DEFAULT
                        ).apply {
                            description = "Avisos privados sobre reportes y revisiones internas de SIMPLE."
                        }
                    )
                }
            }
        }
    }
}
