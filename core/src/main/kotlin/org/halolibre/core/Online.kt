package org.halolibre.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** [title] : l'adresse ou le nom du lieu ; [detail] : commune et nature du lieu. */
data class Place(val title: String, val point: Point, val detail: String = "") {
    val label get() = if (detail.isEmpty()) title else "$title, $detail"
}

/** Adresses et lecture des réponses des services OpenStreetMap (recherche et itinéraire vélo). */
object Online {
    const val GEOPF_SERVER = "https://data.geopf.fr/geocodage"
    const val SEARCH_SERVER = "https://nominatim.openstreetmap.org"
    const val ROUTE_SERVER = "https://routing.openstreetmap.de/routed-bike"

    /** Suggestions pendant la frappe (Géoplateforme, France). Limite du service : 10 requêtes/s par adresse IP. */
    fun completionUrl(text: String, near: Point? = null, server: String = GEOPF_SERVER): String {
        var url = "${server.trimEnd('/')}/completion/?text=" + URLEncoder.encode(text.trim().take(200), "UTF-8") +
            "&type=StreetAddress,PositionOfInterest&maximumResponses=8"
        if (near != null) url += "&lonlat=${near.lon},${near.lat}"
        return url
    }

    fun parseCompletion(json: String): List<Place> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val o = results.getJSONObject(i)
            val lon = o.optDouble("x")
            val lat = o.optDouble("y")
            if (lon.isNaN() || lat.isNaN()) return@mapNotNull null
            val full = o.optString("fulltext")
            val city = listOf(o.optString("zipcode"), o.optString("city")).filter { it.isNotBlank() }.joinToString(" ")
            val place = o.optString("country") == "PositionOfInterest"
            val name = if (place) o.optJSONArray("names")?.optString(0).orEmpty() else full.substringBefore(',')
            val kind = if (place) o.optString("kind") else ""
            val title = name.ifBlank { full }
            if (title.isBlank()) return@mapNotNull null
            Place(title, Point(lat, lon), listOf(city, kind).filter { it.isNotBlank() }.joinToString(", "))
        }
    }

    /** Recherche mondiale (Nominatim), lancée uniquement par un appui sur un bouton. [near] favorise les résultats proches sans exclure les autres. */
    fun searchUrl(query: String, near: Point? = null, server: String = SEARCH_SERVER): String {
        var url = "${server.trimEnd('/')}/search?format=jsonv2&limit=8&accept-language=${Lang.code}&q=" +
            URLEncoder.encode(query, "UTF-8")
        if (near != null) url += "&viewbox=${near.lon - 0.5},${near.lat + 0.35},${near.lon + 0.5},${near.lat - 0.35}"
        return url
    }

    fun routeUrl(from: Point, to: Point, server: String = ROUTE_SERVER) =
        "${server.trimEnd('/')}/route/v1/driving/" +
            "${from.lon},${from.lat};${to.lon},${to.lat}?overview=full&geometries=geojson&steps=true"

    fun parsePlaces(json: String): List<Place> {
        val a = JSONArray(json)
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            val full = o.getString("display_name")
            Place(
                full.substringBefore(", "), Point(o.getString("lat").toDouble(), o.getString("lon").toDouble()),
                full.substringAfter(", ", ""),
            )
        }
    }

    fun parseRoute(json: String, name: String = ""): Route {
        val root = JSONObject(json)
        require(root.optString("code") == "Ok") { tr("aucun itinéraire trouvé", "no route found") }
        val route = root.getJSONArray("routes").getJSONObject(0)
        val coords = route.getJSONObject("geometry").getJSONArray("coordinates")
        val points = (0 until coords.length()).map {
            val c = coords.getJSONArray(it)
            Point(c.getDouble(1), c.getDouble(0))
        }
        val geometry = Route(points, emptyList())
        val maneuvers = mutableListOf<Maneuver>()
        var travelled = 0.0
        var total = 0.0
        val legs = route.getJSONArray("legs")
        for (l in 0 until legs.length()) {
            val steps = legs.getJSONObject(l).getJSONArray("steps")
            for (s in 0 until steps.length()) total += steps.getJSONObject(s).getDouble("distance")
        }
        // Les distances du service sont recalées sur la longueur mesurée de la géométrie.
        val scale = if (total > 0) geometry.length / total else 1.0
        for (l in 0 until legs.length()) {
            val steps = legs.getJSONObject(l).getJSONArray("steps")
            for (s in 0 until steps.length()) {
                val step = steps.getJSONObject(s)
                val m = step.getJSONObject("maneuver")
                val type = m.getString("type")
                if (type != "depart" && type != "arrive") {
                    val angle = if (m.has("bearing_before") && m.has("bearing_after")) {
                        Geo.normalize(m.getDouble("bearing_after") - m.getDouble("bearing_before")).toInt()
                    } else 0
                    val roundabout = type.contains("roundabout") || type == "rotary"
                    val exit = m.optInt("exit", 0)
                    if (roundabout && exit > 0) {
                        // L'angle à la sortie du rond-point est lu sur la géométrie, de part et d'autre.
                        val at = travelled * scale
                        val out = at + step.getDouble("distance") * scale
                        val a = Geo.bearing(geometry.pointAt(at - 20), geometry.pointAt(at - 1))
                        val b = Geo.bearing(geometry.pointAt(out + 1), geometry.pointAt(out + 25))
                        maneuvers += Maneuver(at, Geo.normalize(b - a).toInt(), tr("Rond-point, sortie $exit", "Roundabout, exit $exit"))
                    } else if (!type.startsWith("exit ") && kotlin.math.abs(angle) >= 25) {
                        maneuvers += Maneuver(travelled * scale, angle, Route.turnLabel(angle))
                    }
                }
                travelled += step.getDouble("distance")
            }
        }
        return Route(points, maneuvers, name)
    }
}
