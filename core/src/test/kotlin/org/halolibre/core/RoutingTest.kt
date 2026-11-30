package org.halolibre.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.test.*

private fun at(east: Double, north: Double, ele: Double? = null) = Point(
    48.85 + north / 111_195.0, 2.35 + east / (111_195.0 * cos(Math.toRadians(48.85))), ele,
)

private fun line(from: Pair<Double, Double>, to: Pair<Double, Double>, steps: Int = 20) = (0..steps).map {
    at(from.first + (to.first - from.first) * it / steps, from.second + (to.second - from.second) * it / steps)
}

/** Compresse un tracé comme le fait le service (polyline à 6 décimales). */
private fun encode(points: List<Point>): String = buildString {
    var lat = 0L
    var lon = 0L
    fun write(delta: Long) {
        var v = if (delta < 0) (delta shl 1).inv() else delta shl 1
        while (v >= 0x20) { append(((0x20L or (v and 0x1f)) + 63).toInt().toChar()); v = v shr 5 }
        append((v + 63).toInt().toChar())
    }
    for (p in points) {
        val a = Math.round(p.lat * 1e6)
        val o = Math.round(p.lon * 1e6)
        write(a - lat); write(o - lon)
        lat = a; lon = o
    }
}

/** Réponse écrite d'après la documentation du service : 300 m au nord, à droite, 300 m à l'est. */
private fun answer(points: List<Point>, corner: Int, type: Int = 10, exits: Int? = null, elevation: List<Double>? = null): String {
    fun maneuver(t: Int, begin: Int, end: Int) =
        JSONObject().put("type", t).put("begin_shape_index", begin).put("end_shape_index", end)
    val turn = maneuver(type, corner, points.lastIndex).apply { exits?.let { put("roundabout_exit_count", it) } }
    val leg = JSONObject().put("shape", encode(points))
        .put("maneuvers", JSONArray().put(maneuver(1, 0, corner)).put(turn).put(maneuver(4, points.lastIndex, points.lastIndex)))
    elevation?.let { leg.put("elevation", JSONArray(it)).put("elevation_interval", 30) }
    return JSONObject().put(
        "trip",
        JSONObject().put("status", 0).put("units", "kilometers")
            .put("summary", JSONObject().put("time", 141.6).put("length", 0.6))
            .put("legs", JSONArray().put(leg)),
    ).toString()
}

class RoutingTest {
    private val corner = line(0.0 to 0.0, 0.0 to 300.0) + line(0.0 to 300.0, 300.0 to 300.0).drop(1)

    @Test fun shapeWithSixDecimalsIsDecoded() {
        val points = listOf(Point(48.853012, 2.349901), Point(48.852101, 2.351234), Point(-33.9, -70.6))
        val decoded = Valhalla.decodeShape(encode(points))
        assertEquals(3, decoded.size)
        points.zip(decoded).forEach { (a, b) ->
            assertEquals(a.lat, b.lat, 1e-6)
            assertEquals(a.lon, b.lon, 1e-6)
        }
        assertFails { Valhalla.decodeShape("_") }
    }

    @Test fun answerGivesRouteTurnsTimeAndHeights() {
        val planned = Valhalla.parse(answer(corner, 20, elevation = List(21) { 40.0 + it }), "Gare", RouteKind.QUIET)
        assertEquals(600.0, planned.route.length, 3.0)
        assertEquals("Gare", planned.route.name)
        assertEquals(142, planned.seconds)
        assertEquals(RouteKind.QUIET, planned.kind)
        val turn = planned.route.maneuvers.single()
        assertEquals(300.0, turn.at, 2.0)
        assertEquals(90.0, turn.angle.toDouble(), 3.0)
        assertEquals("Tournez à droite", turn.label)
        val profile = Profile.of(planned)!!
        assertEquals(HeightSource.ROUTING, profile.source)
        assertEquals(planned.route.length, profile.length, 0.01)
    }

    @Test fun roundaboutKeepsItsExitNumber() {
        val planned = Valhalla.parse(answer(corner, 20, type = 26, exits = 2))
        assertEquals("Rond-point, sortie 2", planned.route.maneuvers.single().label)
    }

    @Test fun errorAnswerIsRefused() {
        assertFails { Valhalla.parse("""{"error_code":442,"error":"No path could be found"}""") }
        assertFails { Valhalla.parse("""{"trip":{"status":1,"legs":[]}}""") }
    }

    @Test fun eachKindSendsItsPreferences() {
        val body = JSONObject(Valhalla.body(at(0.0, 0.0), at(0.0, 500.0), RouteKind.FLAT))
        assertEquals("bicycle", body.getString("costing"))
        val options = body.getJSONObject("costing_options").getJSONObject("bicycle")
        assertEquals(0.0, options.getDouble("use_hills"))
        assertEquals(30, body.getInt("elevation_interval"))
        assertTrue(RouteKind.QUIET.useRoads < RouteKind.BALANCED.useRoads)
        assertTrue(RouteKind.FAST.useRoads > RouteKind.BALANCED.useRoads)
    }

    @Test fun nearlyIdenticalTracksAreRecognised() {
        val a = Route(line(0.0 to 0.0, 0.0 to 1000.0), emptyList())
        assertTrue(a.sameTrackAs(Route(line(8.0 to 0.0, 8.0 to 1000.0, 33), emptyList())))
        assertFalse(a.sameTrackAs(Route(line(150.0 to 0.0, 150.0 to 1000.0), emptyList())))
        assertFalse(a.sameTrackAs(Route(line(0.0 to 0.0, 0.0 to 1300.0), emptyList())))
    }
}

class ElevationTest {
    /** 2 km : 1 km à plat, puis 500 m à 6 %, puis 500 m de descente à 4 %. */
    private val distances = (0..100).map { it * 20.0 }
    private val hill = distances.map { d -> if (d <= 1000) 100.0 else if (d <= 1500) 100 + (d - 1000) * 0.06 else 130 - (d - 1500) * 0.04 }

    @Test fun climbDescentAndSteepestSlope() {
        val p = Profile(distances, hill, HeightSource.IGN)
        assertEquals(30.0, p.ascent, 2.5)
        // Le seuil de 2 m peut laisser de côté la toute fin d'une pente.
        assertEquals(20.0, p.descent, 3.0)
        assertEquals(6.0, p.maxSlope, 0.3)
        assertEquals(6.0, p.slopeAt(1250.0), 0.2)
        assertEquals(-4.0, p.slopeAt(1750.0), 0.2)
        assertEquals(115.0, p.altitudeAt(1250.0), 0.1)
    }

    @Test fun smallNoiseDoesNotAddUp() {
        val noisy = distances.mapIndexed { i, _ -> 50.0 + if (i % 2 == 0) 0.9 else -0.9 }
        val p = Profile(distances, noisy, HeightSource.IGN)
        assertEquals(0.0, p.ascent)
        assertTrue(p.maxSlope < 1.5)
    }

    private val route = Route(line(0.0 to 0.0, 0.0 to 2000.0, 10), emptyList())

    @Test fun samplesEveryTwentyMetresWithALimit() {
        val count = Altimetry.samples(route).size
        assertTrue(count in 101..102)
        val long = Route(line(0.0 to 0.0, 0.0 to 90_000.0, 10), emptyList())
        assertEquals(1000, Altimetry.samples(long).size)
        val body = JSONObject(Altimetry.body(route))
        assertEquals(count, body.getString("lon").split('|').size)
        assertEquals("ign_rge_alti_wld", body.getString("resource"))
    }

    private fun response(values: List<Double>) =
        JSONObject().put("elevations", JSONArray(values.map { JSONObject().put("z", it) })).toString()

    @Test fun outsideCoverageThereIsNoProfileButSmallGapsAreFilled() {
        val d = Altimetry.samples(route)
        assertNull(Altimetry.parse(response(List(d.size) { -99999.0 }), d))
        val holes = List(d.size) { if (it == 0 || it == 50) -99999.0 else 10.0 + it }
        val p = Altimetry.parse(response(holes), d)!!
        assertEquals(60.0, p.altitudes[50], 1e-9)
        assertEquals(11.0, p.altitudes[0], 1e-9)
        assertNull(Altimetry.parse(response(listOf(1.0, 2.0)), d))
    }

    @Test fun profileFromAFileOnlyWhenHeightsAreThereAndDenseEnough() {
        val dense = Route((0..40).map { at(0.0, it * 25.0, 20.0 + it) }, emptyList())
        assertEquals(HeightSource.FILE, Profile.of(dense)!!.source)
        assertNull(Profile.of(route))
        assertNull(Profile.of(Route(listOf(at(0.0, 0.0, 1.0), at(0.0, 5000.0, 50.0)), emptyList())))
    }

    @Test fun profileFollowsTheSavedRouteAndTheGpxExport() {
        val p = Profile(distances, hill, HeightSource.IGN)
        val saved = SavedRoute(1, "Colline", route, kind = RouteKind.FLAT, profile = p)
        val back = SavedRoute.fromJson(1, saved.toJson())
        assertEquals(RouteKind.FLAT, back.kind)
        assertEquals(p.ascent, back.profile!!.ascent, 0.3)
        val gpx = Export.routeGpx(route.withElevation(p))
        assertEquals(route.points.size, Regex("<ele>").findAll(gpx).count())
        // Un ancien trajet, sans variante ni profil, se relit comme avant.
        val old = SavedRoute.fromJson(2, SavedRoute(2, "Ancien", route).toJson())
        assertNull(old.kind)
        assertNull(old.profile)
    }
}

class AnnouncerTest {
    private val route = Route(line(0.0 to 0.0, 0.0 to 600.0, 60) + line(0.0 to 600.0, 400.0 to 600.0, 40).drop(1))

    private fun ride(announcer: Announcer, speed: Double = 5.0): List<Cue> {
        val navigator = Navigator(route)
        val cues = mutableListOf<Cue>()
        var d = 0.0
        while (d < route.length + speed) {
            announcer.on(navigator.update(route.pointAt(d), 5.0), speed)?.let(cues::add)
            d += speed
        }
        return cues
    }

    @Test fun oneApproachOneTurnThenArrival() {
        val cues = ride(Announcer())
        assertEquals(3, cues.size, cues.toString())
        assertTrue(cues[0].speech.startsWith("Dans 200 mètres"), cues[0].speech)
        assertEquals(Buzz.SOON, cues[0].buzz)
        assertEquals("Tournez à droite.", cues[1].speech)
        assertEquals(Buzz.RIGHT, cues[1].buzz)
        assertEquals(Buzz.ARRIVED, cues[2].buzz)
    }

    @Test fun leftAndRightFeelDifferent() {
        // Le nombre d'impulsions est la moitié du nombre de durées.
        assertEquals(2, Buzz.RIGHT.timings.size / 2)
        assertEquals(3, Buzz.LEFT.timings.size / 2)
    }

    @Test fun leavingTheRouteIsSaidOnce() {
        val navigator = Navigator(route)
        val announcer = Announcer()
        val cues = (1..8).mapNotNull { announcer.on(navigator.update(at(300.0, 100.0), 5.0), 4.0) }
        assertEquals(listOf(Buzz.OFF_ROUTE), cues.map { it.buzz })
    }

    @Test fun englishAnnouncements() {
        Lang.use("en")
        try {
            val cues = ride(Announcer())
            assertTrue(cues.any { it.speech == "You have arrived." }, cues.toString())
        } finally {
            Lang.use("fr")
        }
    }
}

class TapCollectorTest {
    @Test fun shortAndLongPressesFormAPattern() {
        val c = TapCollector()
        c.add(80); c.add(TapCollector.LONG_MS); c.add(399)
        assertEquals("SLS", Gestures.key(c.take()))
        assertTrue(c.current.isEmpty())
        repeat(20) { c.add(10) }
        assertEquals(Gestures.MAX_TAPS, c.take().size)
    }
}
