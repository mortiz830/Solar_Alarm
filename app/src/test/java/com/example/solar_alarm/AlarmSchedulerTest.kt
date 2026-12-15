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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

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
}
