package com.voidalliances.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.core.model.GameState
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.raid.RaidIntel

/**
 * [V71b] Планировщик локальных системных уведомлений Android о входящих налётах и штурмах ИИ.
 *
 * Работает на `AlarmManager.setAndAllowWhileIdle` (без фонового слива батареи и без
 * разрешения `SCHEDULE_EXACT_ALARM`). При разрешении, отмене атаки или выключении
 * тумблера в настройках все неактуальные будильники и уведомления отменяются.
 */
object AttackNotificationScheduler {

    private const val PREFS = "va_attack_notifications"
    private const val KEY_SCHEDULED_IDS = "scheduled_raid_ids"

    /** Насколько заранее до прибытия показывать системное предупреждение (мс реального времени). */
    private const val CAPTURE_LEAD_REAL_MS = 10L * 60_000L
    private const val RAID_LEAD_REAL_MS = 2L * 60_000L
    private const val MIN_DELAY_REAL_MS = 5_000L

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * Синхронизирует локальные уведомления с текущим списком `state.activeRaids`:
     * отменяет завершённые/отменённые атаки и планирует актуальные входящие (`arrivesAt > now`).
     */
    fun syncIncomingRaids(context: Context, state: GameState) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previouslyScheduled = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty().toSet()

        if (!PlanetLightSettings.attackNotificationsEnabled || !hasNotificationPermission(appContext)) {
            if (previouslyScheduled.isNotEmpty()) {
                previouslyScheduled.forEach { cancelRaidNotification(appContext, it) }
                prefs.edit().remove(KEY_SCHEDULED_IDS).apply()
            }
            return
        }

        val nowSim = state.serverTimestamp
        val scale = state.timeScale.coerceAtLeast(0.1)
        val incoming = state.activeRaids.filter { it.arrivesAt > nowSim }
        val activeIds = incoming.mapTo(HashSet()) { it.id }

        // Отменяем уведомления для всех атак, которые уже разрешились или были сняты.
        previouslyScheduled
            .filter { it !in activeIds }
            .forEach { cancelRaidNotification(appContext, it) }

        if (incoming.isEmpty()) {
            if (previouslyScheduled.isNotEmpty()) {
                prefs.edit().remove(KEY_SCHEDULED_IDS).apply()
            }
            return
        }

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.let { AttackNotificationReceiver.ensureChannel(it) }

        val wallNow = System.currentTimeMillis()
        incoming.forEach { raid ->
            scheduleRaidAlarm(appContext, alarmManager, state, raid, nowSim, scale, wallNow)
        }
        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, activeIds).apply()
    }

    /** Немедленно отменяет все запланированные уведомления об атаках (например, при выключении тумблера). */
    fun cancelAll(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val scheduled = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()
        scheduled.forEach { cancelRaidNotification(appContext, it) }
        prefs.edit().remove(KEY_SCHEDULED_IDS).apply()
    }

    private fun scheduleRaidAlarm(
        context: Context,
        alarmManager: AlarmManager,
        state: GameState,
        raid: ActiveRaid,
        nowSim: Long,
        scale: Double,
        wallNow: Long,
    ) {
        val remainingSimMs = (raid.arrivesAt - nowSim).coerceAtLeast(0L)
        val remainingRealMs = (remainingSimMs.toDouble() / scale).toLong().coerceAtLeast(MIN_DELAY_REAL_MS)
        val desiredLead = if (raid.isCaptureAssault) CAPTURE_LEAD_REAL_MS else RAID_LEAD_REAL_MS
        val delayRealMs = if (remainingRealMs > desiredLead + MIN_DELAY_REAL_MS) {
            remainingRealMs - desiredLead
        } else {
            (remainingRealMs / 2L).coerceAtLeast(MIN_DELAY_REAL_MS)
        }
        val triggerAtMs = wallNow + delayRealMs

        val planetName = state.planet(raid.targetPlanetId)?.name ?: "колонию"
        val attacker = raid.attackerLabel.ifBlank {
            if (raid.attackerKind == RaidAttackerKind.AI_ALLIANCE) "ИИ-альянс" else "Пираты"
        }
        val title = if (raid.isCaptureAssault) {
            "Штурм колонии $planetName!"
        } else {
            "Входящий налёт на $planetName"
        }
        val etaText = RaidIntel.formatEta(remainingSimMs)
        val body = if (raid.isCaptureAssault) {
            "$attacker идёт на захват $planetName (прибытие через ~$etaText). Успейте перебросить флот или увести флагман."
        } else {
            "$attacker приближается к $planetName (прибытие через ~$etaText)."
        }

        val pending = buildPendingIntent(context, raid.id, title, body)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
    }

    private fun cancelRaidNotification(context: Context, raidId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pending = buildPendingIntent(context, raidId, "", "")
        alarmManager?.cancel(pending)
        pending.cancel()
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(AttackNotificationReceiver.notificationIdFor(raidId))
    }

    private fun buildPendingIntent(
        context: Context,
        raidId: String,
        title: String,
        body: String,
    ): PendingIntent {
        val intent = Intent(context, AttackNotificationReceiver::class.java).apply {
            action = "com.voidalliances.app.ACTION_INCOMING_ATTACK_$raidId"
            putExtra(AttackNotificationReceiver.EXTRA_RAID_ID, raidId)
            putExtra(AttackNotificationReceiver.EXTRA_TITLE, title)
            putExtra(AttackNotificationReceiver.EXTRA_BODY, body)
        }
        return PendingIntent.getBroadcast(
            context,
            AttackNotificationReceiver.notificationIdFor(raidId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
