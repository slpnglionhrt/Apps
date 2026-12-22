package com.example.data

import com.example.model.SolarTelemetry
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure offline two-pass NOAA Solar Calculation engine computing exact local sunrise, sunset,
 * solar noon, daylight duration, and real-time sun progress for any latitude/longitude.
 *
 * Uses UTC-midnight anchoring and separate sunrise/sunset Julian-century refinement passes
 * for sub-minute accuracy year-round across equinoxes and DST transition dates.
 */
object SolarCalculator {

    private const val ZENITH_OFFICIAL = 90.833 // Official sunrise/sunset including atmospheric refraction

    private data class SolarAngles(
        val declinationRad: Double,
        val eqOfTimeMin: Double
    )

    fun calculate(
        latitude: Double,
        longitude: Double,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): SolarTelemetry {
        val localCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        val year = localCal.get(Calendar.YEAR)
        val month = localCal.get(Calendar.MONTH) + 1
        val day = localCal.get(Calendar.DAY_OF_MONTH)

        // Anchor directly to 00:00:00 UTC of the local calendar date (immune to 23h/25h DST days)
        val utcMidnightMillis = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val jd0Utc = julianDayAtUtcMidnight(year, month, day)

        // Pass 1: evaluate at approximate local solar noon (UTC) for this longitude
        val approxNoonUtcMin = 720.0 - 4.0 * longitude
        val noonAngles = computeSolarAngles(jd0Utc + approxNoonUtcMin / 1440.0)
        val solarNoonUtcMin = 720.0 - 4.0 * longitude - noonAngles.eqOfTimeMin
        val solarNoonMillis = utcMidnightMillis + (solarNoonUtcMin * 60_000.0).roundToLong()

        val latRad = Math.toRadians(latitude.coerceIn(-89.9, 89.9))
        val cosHaNoon = computeCosHourAngle(latRad, noonAngles.declinationRad)

        if (cosHaNoon > 1.0) {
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
        if (cosHaNoon < -1.0) {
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

        val haNoonDeg = Math.toDegrees(acos(cosHaNoon))
        val sunriseEstUtcMin = solarNoonUtcMin - haNoonDeg * 4.0
        val sunsetEstUtcMin = solarNoonUtcMin + haNoonDeg * 4.0

        // Pass 2: refine solar declination & equation of time at the actual sunrise & sunset instants
        val sunriseAngles = computeSolarAngles(jd0Utc + sunriseEstUtcMin / 1440.0)
        val cosHaSunrise = computeCosHourAngle(latRad, sunriseAngles.declinationRad).coerceIn(-1.0, 1.0)
        val sunriseUtcMin = 720.0 - 4.0 * longitude - sunriseAngles.eqOfTimeMin -
            Math.toDegrees(acos(cosHaSunrise)) * 4.0

        val sunsetAngles = computeSolarAngles(jd0Utc + sunsetEstUtcMin / 1440.0)
        val cosHaSunset = computeCosHourAngle(latRad, sunsetAngles.declinationRad).coerceIn(-1.0, 1.0)
        val sunsetUtcMin = 720.0 - 4.0 * longitude - sunsetAngles.eqOfTimeMin +
            Math.toDegrees(acos(cosHaSunset)) * 4.0

        val sunriseMillis = utcMidnightMillis + (sunriseUtcMin * 60_000.0).roundToLong()
        val sunsetMillis = utcMidnightMillis + (sunsetUtcMin * 60_000.0).roundToLong()
        val daylightMinutes = ((sunsetMillis - sunriseMillis) / 60_000.0).roundToInt().coerceAtLeast(0)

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

    private fun computeSolarAngles(jdUtc: Double): SolarAngles {
        val jc = (jdUtc - 2451545.0) / 36525.0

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

        return SolarAngles(declinationRad = sunDeclinRad, eqOfTimeMin = eqOfTimeMin)
    }

    private fun computeCosHourAngle(latRad: Double, declinationRad: Double): Double {
        return (cos(Math.toRadians(ZENITH_OFFICIAL)) / (cos(latRad) * cos(declinationRad))) -
            tan(latRad) * tan(declinationRad)
    }

    private fun julianDayAtUtcMidnight(year: Int, month: Int, day: Int): Double {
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
