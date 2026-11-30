package org.halolibre.core

import kotlin.math.abs

/** Changement de direction situé à [at] mètres du départ ; [angle] positif vers la droite. */
data class Maneuver(val at: Double, val angle: Int, val label: String)

/** [joinAt] : pour un trajet précédé d'une approche, distance à laquelle commence le trajet préparé. */
class Route(
    val points: List<Point>, maneuvers: List<Maneuver>? = null, val name: String = "",
    val joinAt: Double? = null,
) {
    init { require(points.size >= 2) { tr("un itinéraire compte au moins deux points", "a route needs at least two points") } }

    val cumulative: DoubleArray = DoubleArray(points.size).also {
        for (i in 1 until points.size) it[i] = it[i - 1] + Geo.distance(points[i - 1], points[i])
    }
    val length: Double get() = cumulative.last()
    val maneuvers: List<Maneuver> = (maneuvers ?: detectTurns()).sortedBy { it.at }

    fun pointAt(distance: Double): Point {
        val d = distance.coerceIn(0.0, length)
        var i = cumulative.binarySearch(d)
        if (i >= 0) return points[i]
        i = -i - 2
        val span = cumulative[i + 1] - cumulative[i]
        val t = if (span == 0.0) 0.0 else (d - cumulative[i]) / span
        val a = points[i]; val b = points[i + 1]
        return Point(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    private fun turnAt(d: Double, window: Double): Double {
        val before = Geo.bearing(pointAt(d - window), pointAt(d))
        val after = Geo.bearing(pointAt(d), pointAt(d + window))
        return Geo.normalize(after - before)
    }

    /**
     * Déduit les virages de la géométrie (cas d'un fichier GPX, qui n'a pas d'instructions).
     * Le cap est comparé 20 m avant et 20 m après chaque point ; dans un groupe de points proches,
     * on garde le plus marqué.
     */
    private fun detectTurns(window: Double = 20.0, threshold: Double = 35.0): List<Maneuver> {
        val candidates = (1 until points.size - 1)
            .filter { cumulative[it] > window / 2 && length - cumulative[it] > window / 2 }
            .map { cumulative[it] to turnAt(cumulative[it], window) }
            .filter { abs(it.second) >= threshold }
        val result = mutableListOf<Maneuver>()
        var group = mutableListOf<Pair<Double, Double>>()
        fun flush() {
            if (group.isEmpty()) return
            val peak = group.maxOf { abs(it.second) }
            val best = group.filter { abs(it.second) >= peak - 1.0 }.let { it[it.size / 2] }
            result += Maneuver(best.first, best.second.toInt(), turnLabel(best.second.toInt()))
            group = mutableListOf()
        }
        for (c in candidates) {
            val last = group.lastOrNull()
            if (last != null && (c.first - last.first > window || c.second * last.second < 0)) flush()
            group += c
        }
        flush()
        return result
    }

    companion object {
        fun turnLabel(angle: Int): String {
            val side = if (angle >= 0) tr("à droite", "right") else tr("à gauche", "left")
            return when (abs(angle)) {
                in 0..19 -> tr("Tout droit", "Straight on")
                in 20..59 -> tr("Légèrement $side", "Slight $side")
                in 60..134 -> tr("Tournez $side", "Turn $side")
                in 135..169 -> tr("Virage serré $side", "Sharp $side")
                else -> tr("Faites demi-tour", "Make a U-turn")
            }
        }
    }
}

data class NavUpdate(
    val distanceAlong: Double,
    val remaining: Double,
    val offRouteBy: Double,
    val offRoute: Boolean,
    val arrived: Boolean,
    val next: Maneuver?,
    val toNext: Double,
    /** Virage qui suit de près le prochain (moins de 60 m). */
    val then: Maneuver?,
)

class Navigator(
    val route: Route,
    private val offRouteMeters: Double = OFF_ROUTE_METERS,
    private val arrivalMeters: Double = 25.0,
) {
    private var along = 0.0
    private var started = false
    private var strikes = 0

    private data class Match(val along: Double, val distance: Double)

    companion object {
        const val OFF_ROUTE_METERS = 45.0
    }

    private fun match(p: Point, from: Double, to: Double): Match? {
        var best: Match? = null
        for (i in 0 until route.points.size - 1) {
            if (route.cumulative[i + 1] < from || route.cumulative[i] > to) continue
            val (t, d) = Geo.project(p, route.points[i], route.points[i + 1])
            val a = route.cumulative[i] + t * (route.cumulative[i + 1] - route.cumulative[i])
            if (best == null || d < best.distance) best = Match(a, d)
        }
        return best
    }

    fun update(position: Point, accuracy: Double = 10.0): NavUpdate {
        val tolerance = offRouteMeters + accuracy.coerceIn(0.0, 40.0) / 2
        // On cherche d'abord près de la dernière position : une boucle ne fait pas sauter à l'arrivée.
        var m = if (started) match(position, along - 60, along + 300) else match(position, 0.0, 300.0)
        if (m == null || m.distance > tolerance) {
            val anywhere = match(position, 0.0, route.length)!!
            if (m == null || anywhere.distance < m.distance - 5) m = anywhere
        }
        val onRoute = m.distance <= tolerance
        if (onRoute) { along = m.along; started = true; strikes = 0 } else strikes++
        val remaining = route.length - along
        val upcoming = route.maneuvers.filter { it.at > along - 8 }
        val next = upcoming.firstOrNull()
        val then = upcoming.getOrNull(1)?.takeIf { next != null && it.at - next.at < 60 }
        return NavUpdate(
            distanceAlong = along,
            remaining = remaining,
            offRouteBy = m.distance,
            offRoute = strikes >= 3,
            arrived = onRoute && remaining <= arrivalMeters,
            next = next,
            toNext = if (next != null) maxOf(0.0, next.at - along) else remaining,
            then = then,
        )
    }
}

/** Traduit l'état de navigation en commande d'affichage. */
object Guidance {
    const val APPROACH_METERS = 200.0

    fun command(u: NavUpdate): ByteArray = when {
        u.arrived -> Commands.navShow(Hsl.GREEN, Heading.DESTINATION, 100)
        u.offRoute -> Commands.navReroute()
        u.next != null && u.toNext <= APPROACH_METERS -> {
            val progress = ((1 - u.toNext / APPROACH_METERS) * 100).toInt().coerceIn(1, 100)
            Commands.navAngle(Hsl.GREEN, u.next.angle, progress, u.then?.angle)
        }
        else -> Commands.navAngle(Hsl.BLUE, 0, 0)
    }
}
