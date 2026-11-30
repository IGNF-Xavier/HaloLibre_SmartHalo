package org.halolibre.app.data

import kotlinx.coroutines.CancellationException
import org.halolibre.core.Altimetry
import org.halolibre.core.Online
import org.halolibre.core.PlannedRoute
import org.halolibre.core.Point
import org.halolibre.core.Profile
import org.halolibre.core.Route
import org.halolibre.core.RouteKind
import org.halolibre.core.Valhalla

/**
 * Calcul des itinéraires et des altitudes. [fetch] lit une adresse, [send] y envoie du JSON ;
 * les deux sont remplacés dans les tests.
 */
class RoutePlanner(private val settings: SettingsStore) {
    internal var fetch: suspend (String) -> String = { Http.get(it) }
    internal var send: suspend (String, String, Map<String, String>) -> String = { url, body, headers -> Http.post(url, body, headers) }

    /** Une variante précise ; échoue si le service des variantes ne répond pas. */
    suspend fun variant(from: Point, to: Point, kind: RouteKind, name: String): PlannedRoute =
        Valhalla.parse(
            send(Valhalla.routeUrl(settings.value.proposalServer), Valhalla.body(from, to, kind), Valhalla.HEADERS),
            name, kind,
        )

    /** L'itinéraire unique du service historique, en secours. */
    suspend fun simple(from: Point, to: Point, name: String) =
        PlannedRoute(Online.parseRoute(fetch(Online.routeUrl(from, to, settings.value.routeServer)), name))

    /** La variante demandée si possible, sinon l'itinéraire unique ([PlannedRoute.kind] devient alors null). */
    suspend fun plan(from: Point, to: Point, kind: RouteKind?, name: String): PlannedRoute {
        if (kind != null) try {
            return variant(from, to, kind, name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Le service de secours prend le relais.
        }
        return simple(from, to, name)
    }

    /**
     * Le profil d'un tracé : ses propres altitudes s'il en a (rien n'est alors envoyé), sinon l'IGN en
     * France ; ailleurs, ou sans réponse, les altitudes du service d'itinéraire. Null si aucune source.
     */
    suspend fun profile(route: Route, planned: PlannedRoute? = null): Profile? {
        Profile.of(route)?.let { return it }
        val ign = try {
            val distances = Altimetry.samples(route)
            Altimetry.parse(send(Altimetry.URL, Altimetry.body(route, distances), emptyMap()), distances)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return ign ?: planned?.let { Profile.of(it) }
    }
}
