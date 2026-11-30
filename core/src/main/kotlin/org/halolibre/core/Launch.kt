package org.halolibre.core

import kotlin.math.abs

/** Ce qu'il faut savoir au moment de lancer le guidage d'un trajet préparé à l'avance. */
object Launch {
    /** Même tolérance que le guidage : en deçà, on suit le trajet prévu tel quel. */
    fun onRoute(route: Route, position: Point, accuracy: Double = 10.0): Boolean =
        distanceTo(route, position) <= Navigator.OFF_ROUTE_METERS + accuracy.coerceIn(0.0, 40.0) / 2

    /** Distance, en mètres, entre une position et le point le plus proche du trajet. */
    fun distanceTo(route: Route, position: Point): Double =
        (0 until route.points.size - 1).minOf { Geo.project(position, route.points[it], route.points[it + 1]).second }
}

/**
 * Met bout à bout une approche et le trajet à suivre ensuite. Un changement de direction à la
 * jonction est annoncé comme un virage ; [Route.joinAt] repère cette jonction.
 */
fun Route.followedBy(next: Route, window: Double = 20.0): Route {
    val gap = Geo.distance(points.last(), next.points.first())
    val offset = length + gap
    val before = Geo.bearing(pointAt(length - window), pointAt(length))
    val after = Geo.bearing(next.pointAt(0.0), next.pointAt(window))
    val angle = Geo.normalize(after - before).toInt()
    // Les virages des deux parties sont conservés ; le dernier mètre de l'approche n'en ajoute pas en double.
    // Une approche de quelques mètres n'a pas de cap fiable : on n'annonce alors rien.
    val junction = if (length >= window && abs(angle) >= 35 && next.maneuvers.none { it.at < window }) {
        listOf(Maneuver(length, angle, Route.turnLabel(angle)))
    } else emptyList()
    return Route(
        points + next.points,
        maneuvers + junction + next.maneuvers.map { it.copy(at = it.at + offset) },
        next.name, joinAt = offset,
    )
}
