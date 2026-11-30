package org.halolibre.core

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Les variantes d'itinéraire proposées. Chacune est un réglage de préférences du service Valhalla : le
 * service pèse ces préférences, il ne garantit ni la sécurité ni l'absence de côtes.
 * [useRoads] : aisance au milieu de la circulation (0 à 1) ; [useHills] : acceptation des côtes (0 à 1).
 */
enum class RouteKind(
    private val fr: String, private val en: String, private val hintFr: String, private val hintEn: String,
    val useRoads: Double, val useHills: Double, val avoidBadSurfaces: Double,
) {
    BALANCED(
        "Équilibré", "Balanced", "Un compromis entre distance, circulation et relief.",
        "A compromise between distance, traffic and hills.", 0.4, 0.4, 0.25,
    ),
    FAST(
        "Rapide", "Fast", "Accepte plus volontiers les routes avec de la circulation et les côtes.",
        "More willing to use busier roads and to climb.", 0.9, 0.9, 0.25,
    ),
    QUIET(
        "Calme", "Quiet", "Privilégie pistes, chemins et petites rues. Ce n'est pas une garantie de sécurité.",
        "Favours cycle paths, tracks and small streets. This is no guarantee of safety.", 0.0, 0.4, 0.4,
    ),
    FLAT(
        "Moins de côtes", "Fewer hills", "Cherche à éviter les côtes, quitte à allonger le trajet.",
        "Tries to avoid hills, even if the ride gets longer.", 0.4, 0.0, 0.25,
    );

    val title get() = tr(fr, en)
    val hint get() = tr(hintFr, hintEn)

    companion object {
        fun fromName(name: String?): RouteKind? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Un itinéraire reçu d'un service. [seconds] : durée estimée par le service ; [heights] : altitudes
 * qu'il fournit, tous les [heightStep] mètres.
 */
data class PlannedRoute(
    val route: Route,
    val kind: RouteKind? = null,
    val seconds: Int? = null,
    val heights: List<Double> = emptyList(),
    val heightStep: Double = 0.0,
)

/**
 * Service d'itinéraire Valhalla, dont l'association FOSSGIS héberge un serveur public.
 * Format : https://valhalla.github.io/valhalla/api/route/api-reference/
 */
object Valhalla {
    const val SERVER = "https://valhalla1.openstreetmap.de"
    /** Demandé aux applications diffusées au public, pour les identifier. */
    val HEADERS = mapOf("X-Client-Id" to "HaloLibre")
    const val ELEVATION_STEP = 30

    private const val ROUNDABOUT_ENTER = 26
    private const val ROUNDABOUT_EXIT = 27

    fun routeUrl(server: String = SERVER) = "${server.trimEnd('/')}/route"

    fun body(from: Point, to: Point, kind: RouteKind): String {
        fun location(p: Point) = JSONObject().put("lat", p.lat).put("lon", p.lon)
        return JSONObject()
            .put("locations", org.json.JSONArray().put(location(from)).put(location(to)))
            .put("costing", "bicycle")
            .put(
                "costing_options",
                JSONObject().put(
                    "bicycle",
                    JSONObject().put("bicycle_type", "hybrid").put("use_roads", kind.useRoads)
                        .put("use_hills", kind.useHills).put("avoid_bad_surfaces", kind.avoidBadSurfaces),
                ),
            )
            .put("units", "kilometers")
            .put("directions_type", "maneuvers")
            .put("elevation_interval", ELEVATION_STEP)
            .toString()
    }

    /** Tracé compressé « polyline » à 6 décimales : latitude puis longitude, chacune en écart au point précédent. */
    fun decodeShape(shape: String): List<Point> {
        val points = ArrayList<Point>()
        var i = 0
        var lat = 0L
        var lon = 0L
        fun next(): Long {
            var shift = 0
            var result = 0L
            while (true) {
                require(i < shape.length && shift < 60) { "polyline" }
                val b = shape[i++].code - 63
                result = result or ((b and 0x1f).toLong() shl shift)
                shift += 5
                if (b < 0x20) break
            }
            return if (result and 1L == 1L) (result shr 1).inv() else result shr 1
        }
        while (i < shape.length) {
            lat += next()
            lon += next()
            points.add(Point(lat / 1e6, lon / 1e6))
        }
        return points
    }

    fun parse(json: String, name: String = "", kind: RouteKind? = null): PlannedRoute {
        val trip = JSONObject(json).optJSONObject("trip")
        require(trip != null && trip.optInt("status", -1) == 0) { tr("aucun itinéraire trouvé", "no route found") }
        val legs = trip.getJSONArray("legs")
        // Deux points demandés : une seule étape.
        require(legs.length() == 1) { tr("réponse inattendue", "unexpected answer") }
        val leg = legs.getJSONObject(0)
        val points = decodeShape(leg.getString("shape"))
        val geometry = Route(points, emptyList())

        val maneuvers = mutableListOf<Maneuver>()
        val list = leg.optJSONArray("maneuvers")
        var skipExit = false
        // La première et la dernière manœuvre sont le départ et l'arrivée.
        for (m in 1 until (list?.length() ?: 0) - 1) {
            val o = list!!.getJSONObject(m)
            val type = o.optInt("type")
            if (type == ROUNDABOUT_EXIT && skipExit) { skipExit = false; continue }
            val begin = o.optInt("begin_shape_index", -1)
            val end = o.optInt("end_shape_index", begin)
            if (begin !in points.indices || end !in points.indices) continue
            val at = geometry.cumulative[begin]
            val exit = o.optInt("roundabout_exit_count", 0)
            if (type == ROUNDABOUT_ENTER) {
                skipExit = true
                // La direction de sortie se lit de part et d'autre du rond-point.
                val out = geometry.cumulative[end]
                val angle = turn(geometry, at - 20, at - 1, out + 1, out + 25)
                val label = if (exit > 0) tr("Rond-point, sortie $exit", "Roundabout, exit $exit") else tr("Rond-point", "Roundabout")
                maneuvers += Maneuver(at, angle, label)
            } else {
                val angle = turn(geometry, at - 20, at, at, at + 20)
                if (abs(angle) >= 25) maneuvers += Maneuver(at, angle, Route.turnLabel(angle))
            }
        }

        val heights = leg.optJSONArray("elevation")?.let { a ->
            (0 until a.length()).map { a.optDouble(it, Double.NaN) }
        }?.takeIf { h -> h.size >= 2 && h.all { it > -1000 && it < 9000 } }.orEmpty()
        val seconds = trip.optJSONObject("summary")?.optDouble("time", Double.NaN)
            ?.takeIf { !it.isNaN() && it > 0 }?.roundToInt()
        return PlannedRoute(
            Route(points, maneuvers, name), kind, seconds, heights,
            if (heights.isEmpty()) 0.0 else leg.optDouble("elevation_interval", ELEVATION_STEP.toDouble()),
        )
    }

    private fun turn(r: Route, a: Double, b: Double, c: Double, d: Double): Int {
        val before = Geo.bearing(r.pointAt(a), r.pointAt(b))
        val after = Geo.bearing(r.pointAt(c), r.pointAt(d))
        return Geo.normalize(after - before).roundToInt()
    }
}

/** Vrai quand deux tracés suivent pratiquement le même chemin : inutile de les proposer deux fois. */
fun Route.sameTrackAs(other: Route, tolerance: Double = 30.0): Boolean {
    if (abs(length - other.length) > maxOf(60.0, length * 0.02)) return false
    fun covers(a: Route, b: Route): Boolean {
        val step = maxOf(100.0, a.length / 60)
        var d = 0.0
        while (d <= a.length) {
            if (Launch.distanceTo(b, a.pointAt(d)) > tolerance) return false
            d += step
        }
        return true
    }
    return covers(this, other) && covers(other, this)
}
