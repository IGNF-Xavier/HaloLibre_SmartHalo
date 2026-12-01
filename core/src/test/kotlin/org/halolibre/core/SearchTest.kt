package org.halolibre.core

import kotlin.test.*

class SearchTest {
    /** Extrait d'une réponse réelle de data.geopf.fr, relevée le 30 novembre 2026. */
    private val sample = """{"status":"OK","results":[{"x":2.374677,"y":48.844162,"country":"PositionOfInterest",
        "names":["Gare de Lyon"],"city":"Paris 12e Arrondissement","zipcode":"75012","zipcodes":["75012"],"metropole":true,
        "poiType":["gare voyageurs uniquement","transport","équipement de transport"],"street":"Gare de Lyon",
        "kind":"gare voyageurs uniquement","fulltext":"Gare de Lyon, 75012 Paris 12e Arrondissement","classification":7}]}"""

    @Test fun completionAnswerIsRead() {
        val p = Online.parseCompletion(sample).single()
        assertEquals("Gare de Lyon", p.title)
        assertEquals("75012 Paris 12e Arrondissement, gare voyageurs uniquement", p.detail)
        assertEquals(48.844162, p.point.lat, 1e-6)
        assertEquals(2.374677, p.point.lon, 1e-6)
        assertEquals(emptyList(), Online.parseCompletion("""{"status":"OK","results":[]}"""))
    }

    @Test fun completionUrlEncodesAndBiases() {
        val u = Online.completionUrl("rue de l'Église & co", Point(48.85, 2.35))
        assertTrue(u.startsWith("https://data.geopf.fr/geocodage/completion/?text=rue+de+l%27%C3%89glise+%26+co&"))
        assertTrue(u.endsWith("&lonlat=2.35,48.85"))
    }

    @Test fun worldSearchSplitsLabel() {
        val p = Online.parsePlaces("""[{"display_name":"Atomium, Bruxelles, Belgique","lat":"50.89","lon":"4.34"}]""").single()
        assertEquals("Atomium", p.title)
        assertEquals("Bruxelles, Belgique", p.detail)
    }
}

class MapStyleTest {
    @Test fun cyclingStyleShippedWithTheAppIsUsable() {
        val name = MapStyle.IGN_VELO.url!!.removePrefix("asset://")
        // Les tests de :core s'exécutent depuis son dossier.
        val j = org.json.JSONObject(java.io.File("../app/src/main/assets/$name").readText())
        assertEquals(8, j.getInt("version"))
        val sources = j.getJSONObject("sources")
        val layers = j.getJSONArray("layers").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        layers.filter { it.has("source") }.forEach { assertTrue(sources.has(it.getString("source"))) }
        assertTrue(layers.count { it.getString("id").startsWith("velo-") } >= 7)
        // Toutes les ressources viennent de la Géoplateforme, en HTTPS.
        val addresses = Regex("[a-z]+://[^\"]+").findAll(j.toString().replace("\\/", "/")).map { it.value }.toList()
        assertTrue(addresses.isNotEmpty() && addresses.all { it.startsWith("https://data.geopf.fr/") })
        // Le surlignage passe sous toutes les couches cyclables, qui restent donc visibles, et au-dessus des routes.
        val corridor = MapStyle.IGN_VELO.corridor!!
        val ids = layers.map { it.getString("id") }
        val at = ids.indexOf(corridor.below)
        assertTrue(at >= 0)
        val cycling = ids.indices.filter { ids[it].startsWith("velo-") || "piste cyclable" in ids[it] }
        assertTrue(cycling.all { it >= at })
        assertTrue(ids.indices.filter { layers[it].optString("source-layer").startsWith("routier_route") && layers[it].getString("type") == "line" }.all { it < at })
        assertTrue(corridor.opacity in 0.3f..0.8f)
        assertEquals(listOf(MapStyle.IGN_VELO), MapStyle.entries.filter { it.corridor != null })
        assertEquals(MapStyle.IGN_VELO, MapStyle.fromName("IGN_VELO"))
    }

    @Test fun rasterStyleIsValidJson() {
        val j = org.json.JSONObject(MapStyle.IGN_ORTHO.json!!)
        assertEquals(2, j.getJSONArray("layers").length())
        val tiles = j.getJSONObject("sources").getJSONObject("routes").getJSONArray("tiles").getString(0)
        assertTrue("LAYER=TRANSPORTNETWORKS.ROADS" in tiles && "{z}" in tiles)
        assertNull(MapStyle.IGN_PLAN.json)
        assertEquals(MapStyle.IGN_PLAN, MapStyle.fromName("inconnu"))
    }
}
