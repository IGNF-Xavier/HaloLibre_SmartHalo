package org.halolibre.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Un trajet préparé et gardé sur le téléphone, avec son tracé : il se rouvre et se suit sans réseau.
 * [destination] est absente pour une trace importée d'un fichier GPX, [origin] aussi.
 */
data class SavedRoute(
    val id: Long,
    val title: String,
    val route: Route,
    val origin: Place? = null,
    val destination: Place? = null,
    /** Variante choisie : un recalcul gardera les mêmes préférences. */
    val kind: RouteKind? = null,
    /** Gardé avec le trajet : il se consulte sans réseau. */
    val profile: Profile? = null,
) {
    fun toJson(): String {
        fun place(p: Place?) = p?.let {
            JSONObject().put("t", it.title).put("d", it.detail).put("a", it.point.lat).put("o", it.point.lon)
        }
        return JSONObject()
            .put("version", 1).put("titre", title).put("nom", route.name)
            .putOpt("depart", place(origin)).putOpt("arrivee", place(destination))
            .put("points", JSONArray(route.points.map { p -> JSONArray().put(p.lat).put(p.lon).also { a -> p.ele?.let { a.put(it) } } }))
            .put("virages", JSONArray(route.maneuvers.map { JSONArray().put(it.at).put(it.angle).put(it.label) }))
            .putOpt("variante", kind?.name)
            .putOpt("profil", profile?.toJson())
            .toString()
    }

    companion object {
        const val TITLE_LENGTH = 80

        /** Un titre vide reprend [fallback], c'est-à-dire le nom de la destination. */
        fun title(typed: String, fallback: String): String =
            typed.replace(Regex("\\s+"), " ").trim().ifEmpty { fallback.trim() }.take(TITLE_LENGTH)

        fun fromJson(id: Long, json: String): SavedRoute {
            val root = JSONObject(json)
            fun place(key: String) = root.optJSONObject(key)?.let {
                Place(it.getString("t"), Point(it.getDouble("a"), it.getDouble("o")), it.optString("d"))
            }
            val points = root.getJSONArray("points").let { a ->
                (0 until a.length()).map {
                    val p = a.getJSONArray(it)
                    Point(p.getDouble(0), p.getDouble(1), if (p.length() > 2) p.getDouble(2) else null)
                }
            }
            val turns = root.getJSONArray("virages").let { a ->
                (0 until a.length()).map {
                    val m = a.getJSONArray(it)
                    Maneuver(m.getDouble(0), m.getInt(1), m.getString(2))
                }
            }
            return SavedRoute(
                id, root.getString("titre"), Route(points, turns, root.optString("nom")),
                place("depart"), place("arrivee"),
                RouteKind.fromName(root.optString("variante")), root.optJSONObject("profil")?.let(Profile::fromJson),
            )
        }
    }
}
