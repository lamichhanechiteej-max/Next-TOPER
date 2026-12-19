package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import java.util.Calendar

object NotificationHelper {
    private const val CHANNEL_STUDY = "next_study_reminders"
    private const val CHANNEL_ADMIN = "next_study_admin_alerts"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STUDY,
                    "Study Reminders & Announcements",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Daily study streaks, revision tips, and subscription notices."
                }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ADMIN,
                    "Administrator Payment Alerts",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Super admin notifications for payment reports and screenshots."
                }
            )
        }
    }

    fun isInQuietHours(startHour: Int, endHour: Int): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (startHour <= endHour) {
            hour in startHour until endHour
        } else {
            hour >= startHour || hour < endHour
        }
    }

    fun showStudyReminder(
        context: Context,
        title: String,
        body: String,
        enabled: Boolean,
        quietStart: Int,
        quietEnd: Int,
        notificationId: Int = 1001,
    ) {
        if (!enabled || isInQuietHours(quietStart, quietEnd)) return
        post(context, CHANNEL_STUDY, notificationId, title, body)
    }

    fun showAdminAlert(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = (System.currentTimeMillis() % 100000).toInt(),
    ) {
        post(context, CHANNEL_ADMIN, notificationId, title, body)
    }

    private fun post(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
        }
    }
}
