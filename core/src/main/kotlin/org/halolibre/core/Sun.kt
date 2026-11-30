package org.halolibre.core

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.*

/** Hauteur du soleil (formules simplifiées de la NOAA, précision d'environ un degré). */
object Sun {
    fun elevation(timeMs: Long, lat: Double, lon: Double): Double {
        val t = Instant.ofEpochMilli(timeMs).atZone(ZoneOffset.UTC)
        val hours = t.hour + t.minute / 60.0 + t.second / 3600.0
        val g = 2 * PI / 365.0 * (t.dayOfYear - 1 + (hours - 12) / 24)
        val equationOfTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) -
            0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val declination = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) +
            0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val solarMinutes = hours * 60 + equationOfTime + 4 * lon
        val hourAngle = Math.toRadians(solarMinutes / 4 - 180)
        val la = Math.toRadians(lat)
        val s = sin(la) * sin(declination) + cos(la) * cos(declination) * cos(hourAngle)
        return Math.toDegrees(asin(s.coerceIn(-1.0, 1.0)))
    }

    /** Vrai à partir du coucher du soleil et jusqu'à son lever. */
    fun isDark(timeMs: Long, lat: Double, lon: Double) = elevation(timeMs, lat, lon) < -0.8
}
