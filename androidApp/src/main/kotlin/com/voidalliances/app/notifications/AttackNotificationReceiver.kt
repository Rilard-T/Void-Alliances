package com.voidalliances.app.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.voidalliances.app.R
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.ui.MainActivity

/**
 * [V71b] Локальный приёмник уведомлений о входящем налёте или штурме колонии.
 *
 * Запускается по разовому сигналу `AlarmManager` без фонового сервиса и слива батареи.
 */
class AttackNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        PlanetLightSettings.load(context)
        if (!PlanetLightSettings.attackNotificationsEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val raidId = intent.getStringExtra(EXTRA_RAID_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Угроза колонии" }
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty().ifBlank { "Обнаружен приближающийся враждебный флот" }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(manager)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationIdFor(raidId),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        manager.notify(notificationIdFor(raidId), notification)
    }

    companion object {
        const val CHANNEL_ID = "va_incoming_attacks"
        const val EXTRA_RAID_ID = "raid_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"

        fun ensureChannel(manager: NotificationManager) {
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Уведомления об атаках",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Предупреждения о входящих налётах и штурмах ИИ-альянсов"
            }
            manager.createNotificationChannel(channel)
        }

        fun notificationIdFor(raidId: String): Int =
            71_000 + (raidId.hashCode() and 0x7FFF)
    }
}
