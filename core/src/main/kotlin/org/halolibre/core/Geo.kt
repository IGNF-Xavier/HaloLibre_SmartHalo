package org.halolibre.core

import kotlin.math.*

data class Point(val lat: Double, val lon: Double, val ele: Double? = null)

object Geo {
    private const val R = 6_371_008.8

    fun distance(a: Point, b: Point): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
        return 2 * R * asin(min(1.0, sqrt(h)))
    }

    /** Cap en degrés, 0 = nord, sens horaire. */
    fun bearing(a: Point, b: Point): Double {
        val la = Math.toRadians(a.lat)
        val lb = Math.toRadians(b.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val y = sin(dLon) * cos(lb)
        val x = cos(la) * sin(lb) - sin(la) * cos(lb) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Ramène un angle dans ]-180 ; 180]. Positif = vers la droite. */
    fun normalize(angle: Double): Double {
        var a = angle % 360
        if (a > 180) a -= 360
        if (a <= -180) a += 360
        return a
    }

    /** Projection de [p] sur le segment [a,b] : (fraction 0..1, distance en mètres). */
    fun project(p: Point, a: Point, b: Point): Pair<Double, Double> {
        val k = cos(Math.toRadians(a.lat))
        fun x(q: Point) = Math.toRadians(q.lon - a.lon) * k * R
        fun y(q: Point) = Math.toRadians(q.lat - a.lat) * R
        val bx = x(b); val by = y(b); val px = x(p); val py = y(p)
        val len2 = bx * bx + by * by
        val t = if (len2 == 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
        return t to hypot(px - t * bx, py - t * by)
    }
}
