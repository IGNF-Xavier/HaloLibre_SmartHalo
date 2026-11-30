package org.halolibre.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil

enum class HeightSource {
    /** Géoplateforme (IGN) : France. */
    IGN,
    /** Altitudes jointes à la réponse du service d'itinéraire. */
    ROUTING,
    /** Altitudes contenues dans le fichier ou le trajet. */
    FILE;

    val title get() = when (this) {
        IGN -> tr("Altitudes : IGN (Géoplateforme)", "Elevation: IGN (Géoplateforme)")
        ROUTING -> tr("Altitudes : service d'itinéraire", "Elevation: routing service")
        FILE -> tr("Altitudes : fichier GPX", "Elevation: GPX file")
    }
}

/**
 * Profil altimétrique : [altitudes] aux [distances] depuis le départ, en mètres.
 * Le dénivelé est une estimation : il dépend de la finesse et de la précision des altitudes.
 */
class Profile(val distances: List<Double>, val altitudes: List<Double>, val source: HeightSource) {
    init { require(distances.size == altitudes.size && distances.size >= 2) { "profil" } }

    val length get() = distances.last()
    val min = altitudes.min()
    val max = altitudes.max()

    private val smoothed: List<Double> = smooth(SMOOTHING_METERS)

    /** Montée et descente cumulées : une variation ne compte qu'au-delà de [THRESHOLD] mètres. */
    private val totals: Pair<Double, Double> = run {
        var up = 0.0
        var down = 0.0
        var reference = smoothed.first()
        for (z in smoothed) {
            val delta = z - reference
            if (delta >= THRESHOLD) { up += delta; reference = z }
            else if (delta <= -THRESHOLD) { down -= delta; reference = z }
        }
        up to down
    }
    val ascent get() = totals.first
    val descent get() = totals.second

    /** Plus forte montée, en pourcentage, mesurée sur [SLOPE_METERS] au moins. */
    val maxSlope: Double = run {
        var best = 0.0
        var j = 0
        for (i in smoothed.indices) {
            while (j < smoothed.lastIndex && distances[j] - distances[i] < SLOPE_METERS) j++
            val span = distances[j] - distances[i]
            if (span >= SLOPE_METERS * 0.99) best = maxOf(best, (smoothed[j] - smoothed[i]) / span * 100)
        }
        best
    }

    private fun smooth(window: Double): List<Double> {
        var from = 0
        var to = 0
        return altitudes.indices.map { i ->
            while (distances[i] - distances[from] > window / 2) from++
            while (to < altitudes.lastIndex && distances[to + 1] - distances[i] <= window / 2) to++
            // La moyenne reste centrée : aux extrémités, la fenêtre se réduit des deux côtés.
            val half = minOf(i - from, to - i)
            var sum = 0.0
            for (k in i - half..i + half) sum += altitudes[k]
            sum / (2 * half + 1)
        }
    }

    private fun interpolate(values: List<Double>, d: Double): Double {
        val x = d.coerceIn(0.0, length)
        var i = distances.binarySearch(x)
        if (i >= 0) return values[i]
        i = (-i - 2).coerceIn(0, values.size - 2)
        val span = distances[i + 1] - distances[i]
        val t = if (span <= 0) 0.0 else (x - distances[i]) / span
        return values[i] + (values[i + 1] - values[i]) * t
    }

    fun altitudeAt(d: Double) = interpolate(altitudes, d)

    /** Pente autour de [d], en pourcentage ; positive en montée. */
    fun slopeAt(d: Double, window: Double = SLOPE_METERS): Double {
        val a = (d - window / 2).coerceAtLeast(0.0)
        val b = (a + window).coerceAtMost(length)
        val start = (b - window).coerceAtLeast(0.0)
        return if (b - start < 1) 0.0 else (interpolate(smoothed, b) - interpolate(smoothed, start)) / (b - start) * 100
    }

    fun toJson(): JSONObject = JSONObject().put("source", source.name)
        .put("points", JSONArray(distances.indices.map {
            JSONArray().put(round1(distances[it])).put(round1(altitudes[it]))
        }))

    companion object {
        private const val SMOOTHING_METERS = 60.0
        private const val THRESHOLD = 2.0
        const val SLOPE_METERS = 100.0

        private fun round1(v: Double) = Math.round(v * 10) / 10.0

        fun fromJson(o: JSONObject): Profile? = runCatching {
            val a = o.getJSONArray("points")
            Profile(
                (0 until a.length()).map { a.getJSONArray(it).getDouble(0) },
                (0 until a.length()).map { a.getJSONArray(it).getDouble(1) },
                HeightSource.valueOf(o.getString("source")),
            )
        }.getOrNull()

        /** Profil tiré des altitudes du tracé lui-même, si presque tous ses points en ont une. */
        fun of(route: Route): Profile? {
            val known = route.points.indices.filter { route.points[it].ele != null }
            if (known.size < 2 || known.size < route.points.size * 0.9) return null
            // Des points trop espacés ne décrivent pas le relief.
            if (route.length / known.size > 250) return null
            return Profile(known.map { route.cumulative[it] }, known.map { route.points[it].ele!! }, HeightSource.FILE)
        }

        /** Profil à partir des altitudes régulières du service d'itinéraire. */
        fun of(planned: PlannedRoute): Profile? {
            val h = planned.heights
            if (h.size < 2 || planned.heightStep <= 0) return null
            val length = planned.route.length
            // Les mesures sont régulières ; la dernière correspond à l'arrivée.
            val distances = h.indices.map { if (it == h.lastIndex) length else minOf(it * planned.heightStep, length) }
            return Profile(distances, h, HeightSource.ROUTING)
        }
    }
}

/**
 * Calcul altimétrique de la Géoplateforme (IGN), France.
 * https://cartes.gouv.fr/aide/fr/guides-utilisateur/utiliser-les-services-de-la-geoplateforme/calcul-altimetrique/
 */
object Altimetry {
    const val URL = "https://data.geopf.fr/altimetrie/1.0/calcul/alti/rest/elevation.json"
    private const val RESOURCE = "ign_rge_alti_wld"
    private const val STEP = 20.0
    private const val MAX_POINTS = 1000
    /** Valeur renvoyée pour un point hors de la zone couverte. */
    private const val NO_DATA = -99999.0

    /** Distances auxquelles lire l'altitude : tous les 20 m, 1000 points au plus. */
    fun samples(route: Route): List<Double> {
        val count = ceil(route.length / STEP).toInt().coerceIn(1, MAX_POINTS - 1)
        return (0..count).map { route.length * it / count }
    }

    fun body(route: Route, distances: List<Double> = samples(route)): String {
        val points = distances.map { route.pointAt(it) }
        fun list(value: (Point) -> Double) = points.joinToString("|") { String.format(java.util.Locale.ROOT, "%.6f", value(it)) }
        return JSONObject()
            .put("lon", list { it.lon }).put("lat", list { it.lat })
            .put("resource", RESOURCE).put("delimiter", "|")
            .put("indent", "false").put("measures", "false").put("zonly", "false")
            .toString()
    }

    /** Null hors de France, ou si la réponse est trop incomplète. */
    fun parse(json: String, distances: List<Double>): Profile? {
        val list = JSONObject(json).optJSONArray("elevations") ?: return null
        if (list.length() != distances.size) return null
        val values = (0 until list.length()).map { i ->
            list.getJSONObject(i).optDouble("z", NO_DATA).takeIf { it > -1000 }
        }
        val known = values.indices.filter { values[it] != null }
        if (known.size < 2 || known.size < values.size * 0.9) return null
        // Les rares trous sont comblés à partir des voisins.
        val filled = values.indices.map { i ->
            values[i] ?: run {
                val before = known.lastOrNull { it < i }
                val after = known.firstOrNull { it > i }
                if (before == null) values[after!!]!! else if (after == null) values[before]!!
                else values[before]!! + (values[after]!! - values[before]!!) * (i - before) / (after - before)
            }
        }
        return Profile(distances, filled, HeightSource.IGN)
    }
}

/** Le même tracé, avec les altitudes du [profile] sur chacun de ses points (pour l'export GPX). */
fun Route.withElevation(profile: Profile): Route {
    if (abs(profile.length - length) > maxOf(50.0, length * 0.02)) return this
    return Route(
        points.mapIndexed { i, p -> p.copy(ele = p.ele ?: profile.altitudeAt(cumulative[i])) },
        maneuvers, name, joinAt,
    )
}
