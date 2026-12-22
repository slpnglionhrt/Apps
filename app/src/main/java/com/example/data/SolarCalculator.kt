package com.example.data

import com.example.model.SolarTelemetry
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure offline NOAA Solar Calculation engine computing exact local sunrise, sunset,
 * solar noon, daylight duration, and real-time sun progress for any latitude/longitude.
 */
object SolarCalculator {

    private const val ZENITH_OFFICIAL = 90.833 // Official sunrise/sunset including atmospheric refraction

    fun calculate(
        latitude: Double,
        longitude: Double,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): SolarTelemetry {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val tzOffsetHours = timeZone.getOffset(cal.timeInMillis) / 3_600_000.0

        val jdNoonUtc = julianDay(year, month, day) - tzOffsetHours / 24.0
        val jc = (jdNoonUtc - 2451545.0) / 36525.0

        val geomMeanLongSunDeg = (280.46646 + jc * (36000.76983 + jc * 0.0003032)).mod(360.0)
        val geomMeanAnomSunDeg = 357.52911 + jc * (35999.05029 - 0.0001537 * jc)
        val eccentEarthOrbit = 0.016708634 - jc * (0.000042037 + 0.0000001267 * jc)

        val anomRad = Math.toRadians(geomMeanAnomSunDeg)
        val sunEqOfCtr = sin(anomRad) * (1.914602 - jc * (0.004817 + 0.000014 * jc)) +
            sin(2.0 * anomRad) * (0.019993 - 0.000101 * jc) +
            sin(3.0 * anomRad) * 0.000289

        val sunTrueLongDeg = geomMeanLongSunDeg + sunEqOfCtr
        val sunAppLongDeg = sunTrueLongDeg - 0.00569 - 0.00478 * sin(Math.toRadians(125.04 - 1934.136 * jc))

        val meanObliqEclipticDeg = 23.0 + (26.0 + ((21.448 - jc * (46.815 + jc * (0.00059 - jc * 0.001813))) / 60.0)) / 60.0
        val obliqCorrDeg = meanObliqEclipticDeg + 0.00256 * cos(Math.toRadians(125.04 - 1934.136 * jc))

        val sunDeclinRad = asin(sin(Math.toRadians(obliqCorrDeg)) * sin(Math.toRadians(sunAppLongDeg)))
        val varY = tan(Math.toRadians(obliqCorrDeg / 2.0)).let { it * it }

        val longRad = Math.toRadians(geomMeanLongSunDeg)
        val eqOfTimeMin = 4.0 * Math.toDegrees(
            varY * sin(2.0 * longRad) -
                2.0 * eccentEarthOrbit * sin(anomRad) +
                4.0 * eccentEarthOrbit * varY * sin(anomRad) * cos(2.0 * longRad) -
                0.5 * varY * varY * sin(4.0 * longRad) -
                1.25 * eccentEarthOrbit * eccentEarthOrbit * sin(2.0 * anomRad)
        )

        val latRad = Math.toRadians(latitude.coerceIn(-89.9, 89.9))
        val cosHa = (cos(Math.toRadians(ZENITH_OFFICIAL)) / (cos(latRad) * cos(sunDeclinRad))) -
            tan(latRad) * tan(sunDeclinRad)

        val startOfDayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartMillis = startOfDayCal.timeInMillis

        val solarNoonMinutes = 720.0 - 4.0 * longitude - eqOfTimeMin + tzOffsetHours * 60.0
        val solarNoonMillis = dayStartMillis + (solarNoonMinutes * 60_000.0).toLong()

        if (cosHa > 1.0) {
            return SolarTelemetry(
                sunriseMillis = null,
                sunsetMillis = null,
                solarNoonMillis = solarNoonMillis,
                daylightDurationMinutes = 0,
                sunProgress = 0f,
                isDaytime = false,
                isPolarNight = true
            )
        }
        if (cosHa < -1.0) {
            return SolarTelemetry(
                sunriseMillis = null,
                sunsetMillis = null,
                solarNoonMillis = solarNoonMillis,
                daylightDurationMinutes = 1440,
                sunProgress = 0.5f,
                isDaytime = true,
                isPolarDay = true
            )
        }

        val haDeg = Math.toDegrees(acos(cosHa))
        val sunriseMinutes = solarNoonMinutes - haDeg * 4.0
        val sunsetMinutes = solarNoonMinutes + haDeg * 4.0

        val sunriseMillis = dayStartMillis + (sunriseMinutes * 60_000.0).toLong()
        val sunsetMillis = dayStartMillis + (sunsetMinutes * 60_000.0).toLong()
        val daylightMinutes = (sunsetMinutes - sunriseMinutes).toInt().coerceAtLeast(0)

        val isDaytime = nowMillis in sunriseMillis..sunsetMillis
        val progress = when {
            nowMillis <= sunriseMillis -> 0f
            nowMillis >= sunsetMillis -> 1f
            sunsetMillis > sunriseMillis -> ((nowMillis - sunriseMillis).toFloat() / (sunsetMillis - sunriseMillis).toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

        return SolarTelemetry(
            sunriseMillis = sunriseMillis,
            sunsetMillis = sunsetMillis,
            solarNoonMillis = solarNoonMillis,
            daylightDurationMinutes = daylightMinutes,
            sunProgress = progress,
            isDaytime = isDaytime
        )
    }

    private fun julianDay(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }
}
