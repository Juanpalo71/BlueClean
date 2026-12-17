package com.example.notifications

import android.Manifest
import android.app.AlarmManager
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

object CacheReminderScheduler {

    const val FIVE_DAYS_MILLIS: Long = 5L * 24L * 60L * 60L * 1000L
    const val CHANNEL_ID = "blueclean_cache_reminder"
    const val NOTIFICATION_ID = 5001
    const val ACTION_SHOW_CACHE_REMINDER = "blueclean.juanpaloprojects.action.SHOW_CACHE_REMINDER"

    private const val PREFS_NAME = "blueclean_reminder_prefs"
    private const val KEY_LAST_CLEANED_AT_MS = "last_cleaned_at_ms"
    private const val KEY_NEXT_REMINDER_AT_MS = "next_reminder_at_ms"
    private const val REQUEST_CODE_REMINDER = 5001
    private const val REQUEST_CODE_OPEN_APP = 5002

    fun ensureScheduled(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCleaned = prefs.getLong(KEY_LAST_CLEANED_AT_MS, 0L)
        val nextReminder = prefs.getLong(KEY_NEXT_REMINDER_AT_MS, 0L)

        if (lastCleaned <= 0L || nextReminder <= 0L) {
            val triggerAt = nowMs + FIVE_DAYS_MILLIS
            prefs.edit()
                .putLong(KEY_LAST_CLEANED_AT_MS, nowMs)
                .putLong(KEY_NEXT_REMINDER_AT_MS, triggerAt)
                .apply()
            scheduleAlarm(appContext, triggerAt)
        } else if (nextReminder > nowMs) {
            scheduleAlarm(appContext, nextReminder)
        }
    }

    fun markCacheCleanedAndReschedule(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val appContext = context.applicationContext
        val triggerAt = nowMs + FIVE_DAYS_MILLIS
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CLEANED_AT_MS, nowMs)
            .putLong(KEY_NEXT_REMINDER_AT_MS, triggerAt)
            .apply()

        NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
        scheduleAlarm(appContext, triggerAt)
    }

    fun scheduleNextReminderOnly(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val appContext = context.applicationContext
        val triggerAt = nowMs + FIVE_DAYS_MILLIS
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_NEXT_REMINDER_AT_MS, triggerAt)
            .apply()
        scheduleAlarm(appContext, triggerAt)
    }

    fun hasFiveDaysElapsed(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCleaned = prefs.getLong(KEY_LAST_CLEANED_AT_MS, 0L)
        if (lastCleaned <= 0L) return false
        return (nowMs - lastCleaned) >= FIVE_DAYS_MILLIS
    }

    fun getNextReminderAtMillis(context: Context): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_NEXT_REMINDER_AT_MS, 0L)
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            appContext.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = appContext.getString(R.string.reminder_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showCacheReminderNotification(context: Context): Boolean {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        if (!hasNotificationPermission(appContext)) return false
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return false

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE_OPEN_APP,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = appContext.getString(R.string.notification_reminder_title)
        val body = appContext.getString(R.string.notification_reminder_body)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_broom)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    private fun scheduleAlarm(context: Context, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, CacheReminderReceiver::class.java).apply {
            action = ACTION_SHOW_CACHE_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pendingIntent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }
}
