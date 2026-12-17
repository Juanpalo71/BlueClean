package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CacheReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()

        when (action) {
            CacheReminderScheduler.ACTION_SHOW_CACHE_REMINDER -> {
                CacheReminderScheduler.showCacheReminderNotification(appContext)
                CacheReminderScheduler.scheduleNextReminderOnly(appContext, now)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                val scheduledAt = CacheReminderScheduler.getNextReminderAtMillis(appContext)
                if (scheduledAt in 1L..now) {
                    CacheReminderScheduler.showCacheReminderNotification(appContext)
                    CacheReminderScheduler.scheduleNextReminderOnly(appContext, now)
                } else {
                    CacheReminderScheduler.ensureScheduled(appContext, now)
                }
            }
        }
    }
}
