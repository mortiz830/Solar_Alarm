package com.example.solar_alarm

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.solar_alarm.data.SolarAlarmDatabase
import com.example.solar_alarm.data.daos.LocationDao
import com.example.solar_alarm.data.daos.SolarTimeDao
import com.example.solar_alarm.data.repositories.SolarTimeRepository
import com.example.solar_alarm.data.repositories.SolarTimeRepositoryImpl
import com.example.solar_alarm.data.solarCalculator.NoaaSolarCalculator
import com.example.solar_alarm.data.tables.Location
import com.example.solar_alarm.data.tables.SolarTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@Config(sdk = [Build.VERSION_CODES.P])
@RunWith(AndroidJUnit4::class)
class SolarTimeRepositoryTest {

    private lateinit var database: SolarAlarmDatabase
    private lateinit var locationDao: LocationDao
    private lateinit var solarTimeDao: SolarTimeDao
    private lateinit var solarCalculator: NoaaSolarCalculator
    private lateinit var repository: SolarTimeRepository

    private val testLocation = Location(
        Id = 1,
        Name = "New York",
        Latitude = 40.7128,
        Longitude = -74.0060
    )

    private val testDate = LocalDate.of(2026, 10, 26)

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SolarAlarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        locationDao = database.locationDao()
        solarTimeDao = database.solarTimeDao()

        locationDao.insert(testLocation)

        solarCalculator = NoaaSolarCalculator()
        repository = SolarTimeRepositoryImpl(solarTimeDao, solarCalculator)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getSolarTime_whenCachedInDatabase_returnsFromDatabaseWithoutRecalculating() = runBlocking {
        val existingSolarTime = SolarTime(
            SolarDate = testDate,
            LocationId = testLocation.Id,
            DayLength = 40000,
            SunriseUtc = "2026-10-26T11:00:00Z",
            SunsetUtc = "2026-10-26T22:00:00Z",
            SolarNoonUtc = "2026-10-26T16:30:00Z",
            CivilTwilightBeginUtc = null,
            CivilTwilightEndUtc = null,
            NauticalTwilightBeginUtc = null,
            NauticalTwilightEndUtc = null,
            AstronomicalTwilightBeginUtc = null,
            AstronomicalTwilightEndUtc = null
        )
        solarTimeDao.insert(existingSolarTime)

        val result = repository.getSolarTime(testLocation, testDate).getOrNull()

        assertNotNull(result)
        assertEquals("2026-10-26T11:00:00Z", result?.SunriseUtc)
        assertEquals(40000, result?.DayLength)
    }

    @Test
    fun getSolarTime_whenNotCached_calculatesOfflineAndPersistsInDatabase() = runBlocking {
        val expected = solarCalculator.calculateSolarTime(
            locationId = testLocation.Id,
            latitude = testLocation.Latitude,
            longitude = testLocation.Longitude,
            date = testDate
        )

        val result = repository.getSolarTime(testLocation, testDate).getOrNull()

        assertNotNull(result)
        assertEquals(expected.SunriseUtc, result?.SunriseUtc)
        assertEquals(expected.SunsetUtc, result?.SunsetUtc)
        assertEquals(expected.SolarNoonUtc, result?.SolarNoonUtc)
        assertEquals(expected.DayLength, result?.DayLength)

        val cachedInDb = solarTimeDao.getSolarTime(testLocation.Id, testDate)
        assertNotNull(cachedInDb)
        assertEquals(expected.SunriseUtc, cachedInDb?.SunriseUtc)
        assertEquals(expected.DayLength, cachedInDb?.DayLength)
    }

    @Test
    fun calculateSolarTimeOffline_calculatesAndPersistsInDatabase() = runBlocking {
        val expected = solarCalculator.calculateSolarTime(
            locationId = testLocation.Id,
            latitude = testLocation.Latitude,
            longitude = testLocation.Longitude,
            date = testDate
        )

        val result = repository.calculateSolarTimeOffline(testLocation, testDate)

        assertNotNull(result)
        assertEquals(expected.SunriseUtc, result.SunriseUtc)
        assertEquals(expected.SunsetUtc, result.SunsetUtc)

        val cachedInDb = solarTimeDao.getSolarTime(testLocation.Id, testDate)
        assertNotNull(cachedInDb)
        assertEquals(result.SunriseUtc, cachedInDb?.SunriseUtc)
    }

    @Test
    fun getWeeklySolarTimes_calculatesAndReturns7DaysOfData(): Unit = runBlocking {
        val results = repository.getWeeklySolarTimes(testLocation, testDate).getOrNull()

        assertNotNull(results)
        assertEquals(7, results?.size)

        results?.forEachIndexed { index, solarTime ->
            val expectedDate = testDate.plusDays(index.toLong())
            assertEquals(expectedDate, solarTime.SolarDate)
            assertEquals(testLocation.Id, solarTime.LocationId)
            assertNotNull(solarTimeDao.getSolarTime(testLocation.Id, expectedDate))
        }
    }
}
