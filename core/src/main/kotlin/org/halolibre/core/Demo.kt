package org.halolibre.core

import kotlin.math.cos
import kotlin.math.sin

/** Trajet d'exemple pour essayer le guidage sans bouger : quelques virages en une petite boucle ouverte. */
object Demo {
    fun route(origin: Point = Point(48.8530, 2.3499)): Route {
        // Suite de tronçons : cap en degrés, longueur en mètres.
        val legs = listOf(0.0 to 260.0, 90.0 to 240.0, 45.0 to 220.0, 315.0 to 200.0, 45.0 to 180.0)
        var here = origin
        val points = mutableListOf(here)
        for ((heading, length) in legs) {
            val steps = (length / 20).toInt()
            repeat(steps) {
                here = move(here, heading, length / steps)
                points.add(here)
            }
        }
        return Route(points, name = tr("Parcours de démonstration", "Demo route"))
    }

    private fun move(p: Point, heading: Double, meters: Double): Point {
        val rad = Math.toRadians(heading)
        val dLat = meters * cos(rad) / 111_195.0
        val dLon = meters * sin(rad) / (111_195.0 * cos(Math.toRadians(p.lat)))
        return Point(p.lat + dLat, p.lon + dLon)
    }
}
