package com.example.solar_alarm

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.solar_alarm.data.SolarAlarmDatabase
import com.example.solar_alarm.data.enums.OffsetTypeEnum
import com.example.solar_alarm.data.enums.SolarTimeTypeEnum
import com.example.solar_alarm.data.repositories.LocationRepository
import com.example.solar_alarm.data.repositories.LocationRepositoryImpl
import com.example.solar_alarm.data.repositories.SolarAlarmRepository
import com.example.solar_alarm.data.repositories.SolarAlarmRepositoryImpl
import com.example.solar_alarm.data.repositories.SolarTimeRepository
import com.example.solar_alarm.data.repositories.SolarTimeRepositoryImpl
import com.example.solar_alarm.data.solarCalculator.NoaaSolarCalculator
import com.example.solar_alarm.data.tables.Location
import com.example.solar_alarm.data.tables.SolarAlarm
import com.example.solar_alarm.service.RescheduleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.time.LocalDate

@Config(sdk = [Build.VERSION_CODES.TIRAMISU])
@RunWith(AndroidJUnit4::class)
class RescheduleHelperTest {

    private lateinit var context: Context
    private lateinit var database: SolarAlarmDatabase
    private lateinit var locationRepository: LocationRepository
    private lateinit var solarTimeRepository: SolarTimeRepository
    private lateinit var solarAlarmRepository: SolarAlarmRepository
    private lateinit var rescheduleHelper: RescheduleHelper
    private lateinit var alarmManager: AlarmManager

    private val testLocation = Location(
        Id = 1,
        Name = "Chicago",
        Latitude = 41.8781,
        Longitude = -87.6298
    )

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        database = Room.inMemoryDatabaseBuilder(context, SolarAlarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        locationRepository = LocationRepositoryImpl(database.locationDao())
        solarTimeRepository = SolarTimeRepositoryImpl(database.solarTimeDao(), NoaaSolarCalculator())
        solarAlarmRepository = SolarAlarmRepositoryImpl(
            database,
            database.solarAlarmDao(),
            database.solarTimeDao()
        )

        locationRepository.insert(testLocation)

        rescheduleHelper = RescheduleHelper(
            solarAlarmRepository,
            locationRepository,
            solarTimeRepository
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun rescheduleNext_whenOneTimeAlarmDismissed_marksInactiveAndDoesNotReschedule() = runBlocking {
        val todaySolarTime = solarTimeRepository.getSolarTime(testLocation, LocalDate.now()).getOrThrow()

        val oneTimeAlarm = SolarAlarm(
            Active = true,
            Name = "One-Time Sunrise",
            LocationId = testLocation.Id,
            SolarTimeId = todaySolarTime.Id,
            Recurring = false,
            Monday = false, Tuesday = false, Wednesday = false, Thursday = false, Friday = false,
            Saturday = false, Sunday = false,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        )
        solarAlarmRepository.insert(oneTimeAlarm)

        rescheduleHelper.rescheduleNext(context, oneTimeAlarm)

        val updatedAlarm = solarAlarmRepository.getById(oneTimeAlarm.Id)
        assertNotNull(updatedAlarm)
        assertFalse(updatedAlarm!!.Active)
        assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())

        // Verify boot/reboot rescheduling skips the dismissed one-time alarm
        rescheduleHelper.rescheduleAllActiveAlarms(context)
        assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())
    }

    @Test
    fun rescheduleNext_whenRecurringAlarmDismissed_staysActiveAndSchedulesNextOccurrence() = runBlocking {
        val todaySolarTime = solarTimeRepository.getSolarTime(testLocation, LocalDate.now()).getOrThrow()

        val recurringAlarm = SolarAlarm(
            Active = true,
            Name = "Daily Sunrise",
            LocationId = testLocation.Id,
            SolarTimeId = todaySolarTime.Id,
            Recurring = true,
            Monday = true, Tuesday = true, Wednesday = true, Thursday = true, Friday = true,
            Saturday = true, Sunday = true,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        )
        solarAlarmRepository.insert(recurringAlarm)

        rescheduleHelper.rescheduleNext(context, recurringAlarm)

        val updatedAlarm = solarAlarmRepository.getById(recurringAlarm.Id)
        assertNotNull(updatedAlarm)
        assertTrue(updatedAlarm!!.Active)
        assertTrue(updatedAlarm.SolarTimeId != todaySolarTime.Id)
        assertNotNull(shadowOf(alarmManager).peekNextScheduledAlarm())
        assertEquals(recurringAlarm.Id, shadowOf(shadowOf(alarmManager).peekNextScheduledAlarm()!!.operation!!).requestCode)
    }

    @Test
    fun rescheduleNext_fromIoDispatcher_doesNotShowToastOrCrash(): Unit = runBlocking {
        val todaySolarTime = solarTimeRepository.getSolarTime(testLocation, LocalDate.now()).getOrThrow()

        val recurringAlarm = SolarAlarm(
            Active = true,
            Name = "IO Thread Alarm",
            LocationId = testLocation.Id,
            SolarTimeId = todaySolarTime.Id,
            Recurring = true,
            Monday = true, Tuesday = true, Wednesday = true, Thursday = true, Friday = true,
            Saturday = true, Sunday = true,
            OffsetTypeId = OffsetTypeEnum.At,
            SolarTimeTypeId = SolarTimeTypeEnum.Sunrise,
            OffsetHours = 0,
            OffsetMinutes = 0
        )
        solarAlarmRepository.insert(recurringAlarm)

        withContext(Dispatchers.IO) {
            rescheduleHelper.rescheduleNext(context, recurringAlarm)
        }

        assertEquals(0, ShadowToast.shownToastCount())
        assertNotNull(shadowOf(alarmManager).peekNextScheduledAlarm())
    }
}
