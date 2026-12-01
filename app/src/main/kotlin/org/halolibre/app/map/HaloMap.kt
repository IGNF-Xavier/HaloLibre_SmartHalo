package org.halolibre.app.map

import android.os.Bundle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.halolibre.core.Geo
import org.halolibre.core.MapStyle
import org.halolibre.core.Point
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point as GeoPoint

/** Ce que la carte doit montrer. [recenter] change à chaque appui sur « Me situer ». */
data class MapContent(
    val style: MapStyle,
    val route: List<Point> = emptyList(),
    val destination: Point? = null,
    val position: Point? = null,
    val recenter: Int = 0,
    val origin: Point? = null,
    /** Marges du cadrage ; par défaut, elles laissent la place à la recherche et au panneau d'itinéraire. */
    val margins: MapMargins = MapMargins(48, 110, 320),
    /** Carte insérée dans un écran : rendu par texture (coins arrondis) et recadrage quand sa taille change. */
    val inset: Boolean = false,
    /** Les autres variantes proposées, dessinées en retrait. */
    val others: List<List<Point>> = emptyList(),
)

/** Marges en dp autour du tracé cadré. */
data class MapMargins(val side: Int, val top: Int, val bottom: Int)

private const val ROUTE = "trajet"
private const val DESTINATION = "arrivee"
private const val POSITION = "position"
private const val ORIGIN = "depart"
private const val OTHERS = "variantes"

private fun Point.geo() = GeoPoint.fromLngLat(lon, lat)
private fun Point.latLng() = LatLng(lat, lon)

private fun collection(point: Point?) =
    FeatureCollection.fromFeatures(if (point == null) emptyList() else listOf(Feature.fromGeometry(point.geo())))

private fun lineOf(points: List<Point>) = FeatureCollection.fromFeatures(
    if (points.size < 2) emptyList() else listOf(Feature.fromGeometry(LineString.fromLngLats(points.map { it.geo() }))),
)

private fun addOverlays(style: Style, look: MapStyle) {
    style.addSource(GeoJsonSource(OTHERS))
    style.addSource(GeoJsonSource(ROUTE))
    style.addSource(GeoJsonSource(DESTINATION))
    style.addSource(GeoJsonSource(POSITION))
    style.addSource(GeoJsonSource(ORIGIN))
    // Sur un fond à surlignage, les tracés se glissent sous le réseau cyclable et les noms.
    val corridor = look.corridor
    val below = corridor?.below?.takeIf { style.getLayer(it) != null }
    fun put(layer: Layer) = if (below != null) style.addLayerBelow(layer, below) else style.addLayer(layer)
    fun stroke(id: String, source: String, color: String) = LineLayer(id, source).withProperties(
        PropertyFactory.lineColor(color),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
    fun line(id: String, source: String, color: String, width: Float) =
        stroke(id, source, color).withProperties(PropertyFactory.lineWidth(width))
    put(line("variantes-liseret", OTHERS, "#FFFFFF", 7f))
    put(line("variantes-ligne", OTHERS, "#6B7385", 4f))
    if (corridor != null && below != null) {
        // La bande s'élargit avec le zoom pour contenir les bandes cyclables dessinées au bord de la chaussée.
        fun band() = Expression.interpolate(
            Expression.exponential(1.4f), Expression.zoom(),
            Expression.stop(12, 9f), Expression.stop(15, 14f), Expression.stop(16, 19f), Expression.stop(18, 34f),
        )
        put(
            stroke("trajet-bande", ROUTE, corridor.fill)
                .withProperties(PropertyFactory.lineWidth(band()), PropertyFactory.lineOpacity(corridor.opacity)),
        )
        // Deux filets nets gardent le tracé lisible dehors.
        put(line("trajet-bords", ROUTE, corridor.edge, 1.5f).withProperties(PropertyFactory.lineGapWidth(band())))
    } else {
        // Un liseré blanc détache l'itinéraire des photos aériennes comme du plan.
        put(line("trajet-liseret", ROUTE, "#FFFFFF", 10f))
        put(line("trajet-ligne", ROUTE, corridor?.edge ?: "#1646C4", 6f))
    }
    fun dot(id: String, source: String, color: String, radius: Float) = CircleLayer(id, source).withProperties(
        PropertyFactory.circleColor(color), PropertyFactory.circleRadius(radius),
        PropertyFactory.circleStrokeColor("#FFFFFF"), PropertyFactory.circleStrokeWidth(3f),
    )
    style.addLayer(dot("depart-point", ORIGIN, "#15803D", 8f))
    style.addLayer(dot("arrivee-point", DESTINATION, "#C01F36", 9f))
    style.addLayer(dot("position-point", POSITION, "#2563EB", 7f))
}

/** Carte MapLibre. Un appui long choisit une destination. */
@Composable
fun HaloMap(
    content: MapContent, onLongPress: (Point) -> Unit, modifier: Modifier = Modifier,
    onLoaded: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val density = LocalDensity.current
    val longPress by rememberUpdatedState(onLongPress)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var loaded by remember { mutableStateOf<Style?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val reportLoaded by rememberUpdatedState(onLoaded)
    LaunchedEffect(loaded) { reportLoaded(loaded != null) }
    val view = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(content.inset)
        MapView(context, options).apply { onCreate(Bundle()) }
    }

    DisposableEffect(lifecycle, view) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        // L'ajout de l'observateur rejoue les événements déjà passés.
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }

    LaunchedEffect(view) {
        view.getMapAsync { m ->
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isAttributionEnabled = false // La source est citée par l'interface.
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            val start = content.position
            m.cameraPosition = CameraPosition.Builder()
                .target(start?.latLng() ?: LatLng(46.6, 2.4)).zoom(if (start != null) 14.0 else 5.0).build()
            m.addOnMapLongClickListener { at -> longPress(Point(at.latitude, at.longitude)); true }
            map = m
        }
    }

    LaunchedEffect(map, content.style) {
        val m = map ?: return@LaunchedEffect
        loaded = null
        val json = content.style.json
        val builder = if (json != null) Style.Builder().fromJson(json) else Style.Builder().fromUri(content.style.url!!)
        val look = content.style
        m.setStyle(builder) { addOverlays(it, look); loaded = it }
    }

    LaunchedEffect(loaded, content.route, content.others, content.destination, content.position, content.origin) {
        val style = loaded?.takeIf { it.isFullyLoaded } ?: return@LaunchedEffect
        style.getSourceAs<GeoJsonSource>(ROUTE)?.setGeoJson(lineOf(content.route))
        style.getSourceAs<GeoJsonSource>(OTHERS)?.setGeoJson(
            FeatureCollection.fromFeatures(
                content.others.filter { it.size >= 2 }.map { points -> Feature.fromGeometry(LineString.fromLngLats(points.map { it.geo() })) },
            ),
        )
        style.getSourceAs<GeoJsonSource>(DESTINATION)?.setGeoJson(collection(content.destination))
        style.getSourceAs<GeoJsonSource>(POSITION)?.setGeoJson(collection(content.position))
        style.getSourceAs<GeoJsonSource>(ORIGIN)?.setGeoJson(collection(content.origin))
    }

    // Cadrage : tout le tracé, à défaut la destination. La carte doit d'abord avoir une taille.
    val fitSize = if (content.inset) size else if (size == IntSize.Zero) IntSize.Zero else IntSize(1, 1)
    LaunchedEffect(map, content.route, content.destination, content.margins, fitSize) {
        val m = map ?: return@LaunchedEffect
        if (fitSize == IntSize.Zero) return@LaunchedEffect
        fun go(update: CameraUpdate) = if (content.inset) m.moveCamera(update) else m.animateCamera(update)
        if (content.route.size >= 2) {
            val bounds = LatLngBounds.Builder().apply { content.route.forEach { include(it.latLng()) } }.build()
            // Un tracé minuscule donnerait un zoom sans tuiles.
            val span = Geo.distance(
                Point(bounds.latitudeSouth, bounds.longitudeWest), Point(bounds.latitudeNorth, bounds.longitudeEast),
            )
            with(density) {
                val side = content.margins.side.dp.roundToPx()
                runCatching {
                    go(
                        if (span < 150) CameraUpdateFactory.newLatLngZoom(bounds.center, 16.0)
                        else CameraUpdateFactory.newLatLngBounds(
                            bounds, side, content.margins.top.dp.roundToPx(), side, content.margins.bottom.dp.roundToPx(),
                        ),
                    )
                }
            }
        } else content.destination?.let { go(CameraUpdateFactory.newLatLngZoom(it.latLng(), 14.0)) }
    }

    var handled by remember { mutableIntStateOf(content.recenter) }
    LaunchedEffect(map, content.recenter, content.position) {
        val m = map ?: return@LaunchedEffect
        val at = content.position ?: return@LaunchedEffect
        if (handled != content.recenter) {
            handled = content.recenter
            m.animateCamera(CameraUpdateFactory.newLatLngZoom(at.latLng(), 15.0))
        }
    }

    AndroidView({ view }, modifier.onSizeChanged { size = it })
}
