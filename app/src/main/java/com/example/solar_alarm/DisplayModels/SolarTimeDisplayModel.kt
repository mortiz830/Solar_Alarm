package com.example.solar_alarm.displayModels

// Repair: Fixed broken package/import lines
import androidx.annotation.RequiresApi
import android.os.Build
import android.app.Application
import com.example.solar_alarm.data.enums.SolarTimeTypeEnum
import com.example.solar_alarm.data.tables.SolarTime
import java.time.ZonedDateTime

@RequiresApi(api = Build.VERSION_CODES.O)
class SolarTimeDisplayModel(private val _Application: Application, private val _SolarTime: SolarTime?) {
    val sunrise: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.Sunrise)

    val sunset: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.Sunset)

    val solarNoon: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.SolarNoon)

    val civilTwilightBegin: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.CivilTwilightBegin)

    val civilTwilightEnd: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.CivilTwilightEnd)

    val nauticalTwilightBegin: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.NauticalTwilightBegin)

    val nauticalTwilightEnd: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.NauticalTwilightEnd)

    val astronomicalTwilightBegin: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.AstronomicalTwilightBegin)

    val astronomicalTwilightEnd: ZonedDateTime?
        get() = _SolarTime?.getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.AstronomicalTwilightEnd)
}