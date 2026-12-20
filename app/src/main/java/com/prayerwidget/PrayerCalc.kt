package com.prayerwidget

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Prayer times using the Egyptian General Authority of Survey method
 * (Fajr 19.5 deg, Isha 17.5 deg, standard Asr, Maghrib = sunset).
 * Returns local minutes-from-midnight for: Fajr, Dhuhr, Asr, Maghrib, Isha.
 */
object PrayerCalc {

    private const val D2R = Math.PI / 180.0

    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(h: Double) = h - 24.0 * floor(h / 24.0)

    private fun julian(y: Int, m: Int, d: Int): Double {
        var year = y
        var month = m
        if (month <= 2) {
            year -= 1
            month += 12
        }
        val a = floor(year / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (year + 4716)) + floor(30.6001 * (month + 1)) + d + b - 1524.5
    }

    /** returns Pair(declination in degrees, equation of time in hours) */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(g * D2R) + 0.020 * sin(2 * g * D2R))
        val e = 23.439 - 0.00000036 * d
        var ra = atan2(cos(e * D2R) * sin(l * D2R), cos(l * D2R)) / D2R / 15.0
        ra = fixHour(ra)
        val eqt = q / 15.0 - ra
        val decl = asin(sin(e * D2R) * sin(l * D2R)) / D2R
        return Pair(decl, eqt)
    }

    fun minutesOfDay(date: LocalDate, lat: Double, lng: Double, zone: ZoneId): IntArray {
        val tz = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant())
            .totalSeconds / 3600.0
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - lng / 360.0

        fun midDay(t: Double) = fixHour(12 - sunPosition(jd + t).second)

        fun sunAngleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sunPosition(jd + t).first
            val noon = midDay(t)
            val c = (-sin(angle * D2R) - sin(decl * D2R) * sin(lat * D2R)) /
                (cos(decl * D2R) * cos(lat * D2R))
            val tt = acos(c.coerceIn(-1.0, 1.0)) / D2R / 15.0
            return noon + if (ccw) -tt else tt
        }

        fun asrTime(factor: Double, t: Double): Double {
            val decl = sunPosition(jd + t).first
            val angle = -atan(1.0 / (factor + tan(abs(lat - decl) * D2R))) / D2R
            return sunAngleTime(angle, t, false)
        }

        val riseSet = 0.833
        val raw = doubleArrayOf(
            sunAngleTime(19.5, 5.0 / 24, true),  // Fajr
            midDay(12.0 / 24),                   // Dhuhr
            asrTime(1.0, 13.0 / 24),             // Asr
            sunAngleTime(riseSet, 18.0 / 24, false), // Maghrib (sunset)
            sunAngleTime(17.5, 18.0 / 24, false)     // Isha
        )
        return IntArray(5) { i ->
            val h = fixHour(raw[i] + tz - lng / 15.0)
            floor(h * 60.0 + 0.5).toInt() % 1440
        }
    }
}
