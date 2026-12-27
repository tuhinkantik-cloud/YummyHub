package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object DeliveryNotificationHelper {

    private const val CHANNEL_RIDER_ALERTS = "khowaibites_rider_alerts"
    private const val CHANNEL_ORDER_UPDATES = "khowaibites_order_updates"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val riderChannel = NotificationChannel(
                CHANNEL_RIDER_ALERTS,
                "Rider Delivery Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant alerts when food orders are ready for pickup in Khowai, Kalyanpur, or Teliamura."
                enableVibration(true)
            }
            val orderChannel = NotificationChannel(
                CHANNEL_ORDER_UPDATES,
                "Order Status Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Live updates for your food delivery orders."
            }
            manager.createNotificationChannel(riderChannel)
            manager.createNotificationChannel(orderChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showRiderReadyNotification(
        context: Context,
        orderId: String,
        restaurantName: String,
        zoneName: String,
        payoutInr: Int
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            orderId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_RIDER_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("New Delivery Ready • $zoneName")
            .setContentText("Pick up from $restaurantName • Earn ₹$payoutInr")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Order #${orderId.takeLast(5).uppercase()} is ready at $restaurantName ($zoneName). Tap to accept pickup & start live GPS tracking.")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(orderId.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked mid-session
        }
    }

    fun showOrderStatusNotification(
        context: Context,
        orderId: String,
        title: String,
        body: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (orderId + title).hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ORDER_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify((orderId + title).hashCode(), notification)
        } catch (_: SecurityException) {
            // Ignore
        }
    }
}
