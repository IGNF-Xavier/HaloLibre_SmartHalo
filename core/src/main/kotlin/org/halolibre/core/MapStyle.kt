package org.halolibre.core

/** Fonds de carte proposés. Un fond est soit une adresse de style, soit un style décrit en JSON. */
enum class MapStyle(
    val title: String, val summary: String, val attribution: String, val url: String?, private val rasters: List<Raster>,
) {
    IGN_PLAN(
        "Plan IGN", "La carte de l'IGN. Détaillée sur la France.", "© IGN Géoplateforme",
        "https://data.geopf.fr/annexes/ressources/vectorTiles/styles/PLAN.IGN/standard.json", emptyList(),
    ),
    IGN_ORTHO(
        "Aérien et routes", "Photos aériennes de l'IGN avec les routes et leurs noms.", "© IGN Géoplateforme", null,
        listOf(
            Raster("ortho", "ORTHOIMAGERY.ORTHOPHOTOS", "image/jpeg", 0, 19),
            Raster("routes", "TRANSPORTNETWORKS.ROADS", "image/png", 6, 18),
        ),
    ),
    OPEN_FREE_MAP(
        "OpenFreeMap", "Carte OpenStreetMap, pour le monde entier.",
        "© contributeurs OpenStreetMap, OpenMapTiles, OpenFreeMap",
        "https://tiles.openfreemap.org/styles/liberty", emptyList(),
    );

    class Raster(val id: String, val layer: String, val format: String, val minZoom: Int, val maxZoom: Int) {
        val tiles = "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=$layer" +
            "&STYLE=normal&FORMAT=$format&TILEMATRIXSET=PM&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}"
    }

    /** Style au format MapLibre pour les fonds composés d'images. */
    val json: String? get() = if (rasters.isEmpty()) null else {
        val sources = rasters.joinToString(",") {
            """"${it.id}":{"type":"raster","tiles":["${it.tiles}"],"tileSize":256,"minzoom":${it.minZoom},""" +
                """"maxzoom":${it.maxZoom},"attribution":"$attribution"}"""
        }
        val layers = rasters.joinToString(",") { """{"id":"${it.id}","type":"raster","source":"${it.id}"}""" }
        """{"version":8,"sources":{$sources},"layers":[$layers]}"""
    }

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: IGN_PLAN
    }
}
