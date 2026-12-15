package com.example.solar_alarm

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.solar_alarm.broadcastReceiver.AlarmBroadcastReceiver
import com.example.solar_alarm.createAlarm.AlarmScheduler
import com.example.solar_alarm.data.enums.OffsetTypeEnum
import com.example.solar_alarm.data.enums.SolarTimeTypeEnum
import com.example.solar_alarm.data.tables.SolarAlarm
import com.example.solar_alarm.data.tables.SolarTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

@Config(sdk = [Build.VERSION_CODES.TIRAMISU])
@RunWith(AndroidJUnit4::class)
class AlarmSchedulerTest {

    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager

    private val sampleSolarTime = SolarTime(
        SolarDate = LocalDate.of(2026, 12, 15),
        LocationId = 1,
        DayLength = 36000,
        SunriseUtc = "2026-12-15T12:00:00Z",
        SunsetUtc = "2026-12-15T22:00:00Z",
        SolarNoonUtc = "2026-12-15T17:00:00Z",
        CivilTwilightBeginUtc = null,
        CivilTwilightEndUtc = null,
        NauticalTwilightBeginUtc = null,
        NauticalTwilightEndUtc = null,
        AstronomicalTwilightBeginUtc = null,
        AstronomicalTwilightEndUtc = null
    ).apply { Id = 1 }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    }

    @Test
    fun schedule_whenAlarmEdited_updatesPendingIntentExtras() {
        val originalAlarm = SolarAlarm(
            Active = true,
            Name = "Original Alarm",
            LocationId = 1,
            SolarTimeId = 1,
            Recurring = false,
            Monday = false, Tuesday = false, Wednesday = false, Thursday = false, Friday = false,
            Saturday = false, Sunday = false,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        ).apply { Id = 42 }

        AlarmScheduler(originalAlarm, sampleSolarTime, 0, 0).schedule(context, showToast = false)

        val shadowAlarmManager = shadowOf(alarmManager)
        val firstScheduled = shadowAlarmManager.peekNextScheduledAlarm()!!

        val firstPendingIntent = shadowOf(firstScheduled.operation!!)
        assertEquals(42, firstPendingIntent.requestCode)
        val firstExtra = AlarmBroadcastReceiver.getSolarAlarmFromIntent(firstPendingIntent.savedIntent)
        assertEquals("Original Alarm", firstExtra?.Name)
        assertEquals(0, firstExtra?.OffsetMinutes)

        // Edit the alarm and reschedule with the same ID
        val updatedAlarm = originalAlarm.copy(
            Name = "Updated Alarm",
            OffsetTypeId = OffsetTypeEnum.Before,
            OffsetMinutes = 25,
            Recurring = true,
            Monday = true
        ).apply { Id = 42 }

        AlarmScheduler(updatedAlarm, sampleSolarTime, 0, 25).schedule(context, showToast = false)

        val secondScheduled = shadowAlarmManager.peekNextScheduledAlarm()!!

        val secondPendingIntent = shadowOf(secondScheduled.operation!!)
        assertEquals(42, secondPendingIntent.requestCode)
        val secondExtra = AlarmBroadcastReceiver.getSolarAlarmFromIntent(secondPendingIntent.savedIntent)
        assertEquals("Updated Alarm", secondExtra?.Name)
        assertEquals(25, secondExtra?.OffsetMinutes)
        assertEquals(true, secondExtra?.Recurring)
        assertEquals(true, secondExtra?.Monday)
    }

    @Test
    fun cancel_removesScheduledAlarmAndCancelsPendingIntent() {
        val alarm = SolarAlarm(
            Active = true,
            Name = "Cancelable Alarm",
            LocationId = 1,
            SolarTimeId = 1,
            Recurring = false,
            Monday = false, Tuesday = false, Wednesday = false, Thursday = false, Friday = false,
            Saturday = false, Sunday = false,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        ).apply { Id = 7 }

        val scheduler = AlarmScheduler(alarm, sampleSolarTime, 0, 0)
        scheduler.schedule(context, showToast = false)

        val shadowAlarmManager = shadowOf(alarmManager)
        assertNotNull(shadowAlarmManager.peekNextScheduledAlarm())

        scheduler.cancel(context)
        assertNull(shadowAlarmManager.peekNextScheduledAlarm())
    }

    @Test
    fun resolveTargetSolarTime_withStaleSolarTime_fetchesTodayWhenUpcoming(): Unit = runBlocking {
        val staleSolarTime = sampleSolarTime.copy(
            SolarDate = LocalDate.of(2026, 12, 10),
            SunriseUtc = "2026-12-10T12:00:00Z",
            SunsetUtc = "2026-12-10T22:00:00Z",
            SolarNoonUtc = "2026-12-10T17:00:00Z"
        ).apply { Id = 1 }

        val todayDate = LocalDate.of(2026, 12, 15)
        val todaySolarTime = sampleSolarTime.copy(SolarDate = todayDate).apply { Id = 2 }

        val alarm = SolarAlarm(
            Active = true,
            Name = "Re-enabled Alarm",
            LocationId = 1,
            SolarTimeId = staleSolarTime.Id,
            Recurring = false,
            Monday = false, Tuesday = false, Wednesday = false, Thursday = false, Friday = false,
            Saturday = false, Sunday = false,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        ).apply { Id = 9 }

        // 08:00 UTC is before 12:00 UTC sunrise on 2026-12-15
        val now = ZonedDateTime.of(2026, 12, 15, 8, 0, 0, 0, ZoneOffset.UTC)

        val resolved = AlarmScheduler.resolveTargetSolarTime(
            alarm = alarm,
            solarTimes = listOf(staleSolarTime),
            fetchSolarTime = { date ->
                when (date) {
                    todayDate -> todaySolarTime
                    else -> sampleSolarTime.copy(
                        SolarDate = date,
                        SunriseUtc = "${date}T12:00:00Z",
                        SunsetUtc = "${date}T22:00:00Z",
                        SolarNoonUtc = "${date}T17:00:00Z"
                    ).apply { Id = 3 }
                }
            },
            now = now
        )

        assertEquals(todayDate, resolved.SolarDate)
        assertEquals(todaySolarTime.Id, resolved.Id)
    }

    @Test
    fun resolveTargetSolarTime_withStaleSolarTime_fetchesTomorrowWhenTodayPassed(): Unit = runBlocking {
        val staleSolarTime = sampleSolarTime.copy(
            SolarDate = LocalDate.of(2026, 12, 10),
            SunriseUtc = "2026-12-10T12:00:00Z",
            SunsetUtc = "2026-12-10T22:00:00Z",
            SolarNoonUtc = "2026-12-10T17:00:00Z"
        ).apply { Id = 1 }

        val todayDate = LocalDate.of(2026, 12, 15)
        val tomorrowDate = LocalDate.of(2026, 12, 16)
        val todaySolarTime = sampleSolarTime.copy(SolarDate = todayDate).apply { Id = 2 }
        val tomorrowSolarTime = sampleSolarTime.copy(
            SolarDate = tomorrowDate,
            SunriseUtc = "2026-12-16T12:00:00Z",
            SunsetUtc = "2026-12-16T22:00:00Z",
            SolarNoonUtc = "2026-12-16T17:00:00Z"
        ).apply { Id = 3 }

        val alarm = SolarAlarm(
            Active = true,
            Name = "Re-enabled Alarm",
            LocationId = 1,
            SolarTimeId = staleSolarTime.Id,
            Recurring = false,
            Monday = false, Tuesday = false, Wednesday = false, Thursday = false, Friday = false,
            Saturday = false, Sunday = false,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        ).apply { Id = 9 }

        // 15:00 UTC is after 12:00 UTC sunrise on 2026-12-15
        val now = ZonedDateTime.of(2026, 12, 15, 15, 0, 0, 0, ZoneOffset.UTC)

        val resolved = AlarmScheduler.resolveTargetSolarTime(
            alarm = alarm,
            solarTimes = listOf(staleSolarTime),
            fetchSolarTime = { date ->
                when (date) {
                    todayDate -> todaySolarTime
                    tomorrowDate -> tomorrowSolarTime
                    else -> null
                }
            },
            now = now
        )

        assertEquals(tomorrowDate, resolved.SolarDate)
        assertEquals(tomorrowSolarTime.Id, resolved.Id)
    }

    @Test
    fun snooze_whenExactAlarmPermissionMissing_fallsBackToInexactAlarm() {
        val alarm = SolarAlarm(
            Active = true,
            Name = "Snooze Test Alarm",
            LocationId = 1,
            SolarTimeId = 1,
            Recurring = false,
            Monday = false, Tuesday = false, Wednesday = false, Thursday = false, Friday = false,
            Saturday = false, Sunday = false,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        ).apply { Id = 12 }

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        try {
            AlarmScheduler.snooze(context, alarm, snoozeMinutes = 10, showToast = false)

            val scheduled = shadowOf(alarmManager).peekNextScheduledAlarm()
            assertNotNull(scheduled)
            assertTrue(scheduled!!.allowWhileIdle)

            val pendingIntent = shadowOf(scheduled.operation!!)
            assertEquals(alarm.Id + AlarmScheduler.SNOOZE_REQUEST_CODE_OFFSET, pendingIntent.requestCode)
            assertTrue(pendingIntent.savedIntent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false))
        } finally {
            ShadowAlarmManager.setCanScheduleExactAlarms(true)
        }
    }

    @Test
    fun schedule_whenPolarEventNull_doesNotCrashOrSchedule() {
        val polarSolarTime = SolarTime(
            SolarDate = LocalDate.of(2026, 12, 21),
            LocationId = 3,
            DayLength = 0,
            SunriseUtc = null,
            SunsetUtc = null,
            SolarNoonUtc = "2026-12-21T11:00:00Z",
            CivilTwilightBeginUtc = null,
            CivilTwilightEndUtc = null,
            NauticalTwilightBeginUtc = null,
            NauticalTwilightEndUtc = null,
            AstronomicalTwilightBeginUtc = null,
            AstronomicalTwilightEndUtc = null
        ).apply { Id = 99 }

        val alarm = SolarAlarm(
            Active = true,
            Name = "Polar Sunrise Alarm",
            LocationId = 3,
            SolarTimeId = polarSolarTime.Id,
            Recurring = false,
            Monday = false, Tuesday = false, Wednesday = false, Thursday = false, Friday = false,
            Saturday = false, Sunday = false,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        ).apply { Id = 15 }

        assertNull(AlarmScheduler.calculateTriggerDateTimeOrNull(alarm, polarSolarTime))
        val targetDate = AlarmScheduler.findTargetDate(
            alarm,
            polarSolarTime,
            ZonedDateTime.of(2026, 12, 21, 8, 0, 0, 0, ZoneOffset.UTC)
        )
        assertEquals(LocalDate.of(2026, 12, 22), targetDate)

        AlarmScheduler(alarm, polarSolarTime, 0, 0).schedule(context, showToast = false)
        assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())
    }
}
