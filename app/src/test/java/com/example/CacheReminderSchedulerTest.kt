package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.model.CleanMode
import com.example.model.PreCleanSnapshot
import com.example.model.RamCleanPhase
import com.example.notifications.CacheReminderReceiver
import com.example.notifications.CacheReminderScheduler
import com.example.service.CacheCleanCoordinator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CacheReminderSchedulerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("blueclean_reminder_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        CacheCleanCoordinator.cancelCleaning()
    }

    @After
    fun tearDown() {
        CacheCleanCoordinator.cancelCleaning()
    }

    @Test
    fun ensureScheduled_triggersReminderOnlyAfterFiveDays() {
        val baseTimeMs = 1_700_000_000_000L
        CacheReminderScheduler.ensureScheduled(context, nowMs = baseTimeMs)

        assertFalse(CacheReminderScheduler.hasFiveDaysElapsed(context, nowMs = baseTimeMs))
        assertFalse(
            CacheReminderScheduler.hasFiveDaysElapsed(
                context,
                nowMs = baseTimeMs + CacheReminderScheduler.FIVE_DAYS_MILLIS - 1_000L,
            ),
        )
        assertTrue(
            CacheReminderScheduler.hasFiveDaysElapsed(
                context,
                nowMs = baseTimeMs + CacheReminderScheduler.FIVE_DAYS_MILLIS,
            ),
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val nextAlarm = shadowOf(alarmManager).nextScheduledAlarm
        assertNotNull(nextAlarm)
        assertEquals(baseTimeMs + CacheReminderScheduler.FIVE_DAYS_MILLIS, nextAlarm!!.triggerAtTime)
    }

    @Test
    fun markCacheCleanedAndReschedule_resetsFiveDayTimer() {
        val dayZeroMs = 1_700_000_000_000L
        CacheReminderScheduler.ensureScheduled(context, nowMs = dayZeroMs)

        val dayFiveMs = dayZeroMs + CacheReminderScheduler.FIVE_DAYS_MILLIS + 60_000L
        assertTrue(CacheReminderScheduler.hasFiveDaysElapsed(context, nowMs = dayFiveMs))

        CacheReminderScheduler.markCacheCleanedAndReschedule(context, nowMs = dayFiveMs)

        assertFalse(CacheReminderScheduler.hasFiveDaysElapsed(context, nowMs = dayFiveMs))
        assertEquals(
            dayFiveMs + CacheReminderScheduler.FIVE_DAYS_MILLIS,
            CacheReminderScheduler.getNextReminderAtMillis(context),
        )
    }

    @Test
    fun receiver_postsNotificationWhenFiveDayAlarmFires() {
        val application = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        val receiver = CacheReminderReceiver()
        receiver.onReceive(
            context,
            Intent(CacheReminderScheduler.ACTION_SHOW_CACHE_REMINDER),
        )

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = shadowOf(notificationManager).allNotifications
        assertEquals(1, posted.size)
        assertEquals(
            context.getString(R.string.notification_reminder_title),
            posted.first().extras.getString("android.title"),
        )
    }

    @Test
    fun finishRecentsPhase_completesSessionImmediatelyWithoutForceStopPhase() {
        CacheCleanCoordinator.startCleaning(
            context = context,
            packagesToClean = emptyList(),
            snapshot = PreCleanSnapshot(freeSpaceBeforeBytes = 1000L, freeRamBeforeBytes = 500L),
            mode = CleanMode.FREE_RAM,
        )
        CacheCleanCoordinator.markRecentsWindowClosed("YouTube")
        CacheCleanCoordinator.finishRecentsPhase(context)

        val report = CacheCleanCoordinator.consumePendingReport()
        assertNotNull(report)
        assertFalse(report!!.isActive)
        assertEquals(CleanMode.FREE_RAM, report.mode)
        assertEquals(RamCleanPhase.CLOSING_RECENTS, report.ramPhase)
        assertEquals(listOf("YouTube"), report.closedRecentWindows)
        assertEquals(null, report.currentPackage)
    }
}
