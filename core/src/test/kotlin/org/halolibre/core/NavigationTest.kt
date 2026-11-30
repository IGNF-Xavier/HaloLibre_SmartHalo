package org.halolibre.core

import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.*

/** Repère local en mètres autour de Paris. */
private fun at(east: Double, north: Double) = Point(
    48.85 + north / 111_195.0, 2.35 + east / (111_195.0 * cos(Math.toRadians(48.85))),
)

private fun path(vararg corners: Pair<Double, Double>, step: Double = 10.0): List<Point> {
    val out = mutableListOf(at(corners[0].first, corners[0].second))
    for (i in 1 until corners.size) {
        val (x0, y0) = corners[i - 1]
        val (x1, y1) = corners[i]
        val n = maxOf(1, (kotlin.math.hypot(x1 - x0, y1 - y0) / step).toInt())
        for (k in 1..n) out += at(x0 + (x1 - x0) * k / n, y0 + (y1 - y0) * k / n)
    }
    return out
}

class NavigationTest {
    /** 500 m au nord, droite, 300 m à l'est, gauche, 200 m au nord. */
    private val corners = arrayOf(0.0 to 0.0, 0.0 to 500.0, 300.0 to 500.0, 300.0 to 700.0)

    @Test fun turnsAreFoundInGeometry() {
        val r = Route(path(*corners))
        assertEquals(1000.0, r.length, 5.0)
        assertEquals(2, r.maneuvers.size, r.maneuvers.toString())
        assertEquals(500.0, r.maneuvers[0].at, 12.0)
        assertTrue(r.maneuvers[0].angle in 75..105)
        assertTrue(r.maneuvers[1].angle in -105..-75)
        assertEquals("Tournez à droite", r.maneuvers[0].label)
    }

    @Test fun sparsePointsAlsoGiveTurns() {
        val r = Route(path(*corners, step = 100.0))
        assertEquals(2, r.maneuvers.size, r.maneuvers.toString())
    }

    @Test fun gentleCurveIsNotATurn() {
        val pts = (0..90).map { val a = Math.toRadians(it.toDouble()); at(400 * (1 - cos(a)), 400 * kotlin.math.sin(a)) }
        assertEquals(emptyList(), Route(pts).maneuvers)
    }

    @Test fun simulatedRideFollowsRouteToArrival() {
        val route = Route(path(*corners))
        val nav = Navigator(route)
        var sawRightArrow = false
        var d = 0.0
        var last: NavUpdate? = null
        while (d <= route.length) {
            val u = nav.update(route.pointAt(d))
            assertFalse(u.offRoute, "hors trace à $d")
            if (d in 350.0..495.0) {
                val cmd = Guidance.command(u)
                assertEquals(17, cmd[1].toInt())
                val angle = ((cmd[5].toInt() and 0xff) shl 8 or (cmd[6].toInt() and 0xff)).toShort().toInt()
                assertTrue(angle in 75..105, "angle $angle à $d")
                sawRightArrow = true
            }
            last = u
            d += 7.0
        }
        assertTrue(sawRightArrow)
        assertTrue(nav.update(route.pointAt(route.length)).arrived)
        assertNotNull(last)
    }

    @Test fun leavingTheRouteAsksForRerouteThenRecovers() {
        val nav = Navigator(Route(path(*corners)))
        nav.update(at(0.0, 100.0))
        var u = nav.update(at(150.0, 120.0))
        assertFalse(u.offRoute, "une seule position aberrante ne suffit pas")
        nav.update(at(160.0, 130.0)); u = nav.update(at(170.0, 140.0))
        assertTrue(u.offRoute)
        assertContentEquals(Commands.navReroute(), Guidance.command(u))
        assertFalse(nav.update(at(2.0, 150.0)).offRoute)
    }

    @Test fun loopDoesNotArriveAtStart() {
        val loop = Route(path(0.0 to 0.0, 0.0 to 300.0, 300.0 to 300.0, 300.0 to 0.0, 5.0 to 0.0))
        val u = Navigator(loop).update(at(1.0, 0.0))
        assertFalse(u.arrived)
        assertTrue(u.remaining > 1100)
    }

    @Test fun gpxRoundTripAndHostileInput() {
        val r = Route(path(*corners), name = "Test <&>")
        val back = Gpx.parse(Export.routeGpx(r).toByteArray())
        assertEquals(r.length, back.length, 1.0)
        assertEquals("Test <&>", back.name)
        assertFailsWith<IllegalArgumentException> {
            Gpx.parse("""<!DOCTYPE x [<!ENTITY a SYSTEM "file:///etc/passwd">]><gpx/>""".toByteArray())
        }
        assertFailsWith<IllegalArgumentException> { Gpx.parse("<gpx></gpx>".toByteArray()) }
    }

    @Test fun routingAnswerIsRead() {
        val pts = path(0.0 to 0.0, 0.0 to 500.0, 300.0 to 500.0)
        val coords = pts.joinToString(",") { "[${it.lon},${it.lat}]" }
        val json = """{"code":"Ok","routes":[{"geometry":{"coordinates":[$coords]},"legs":[{"steps":[
            {"distance":500,"maneuver":{"type":"depart","bearing_before":0,"bearing_after":0}},
            {"distance":300,"maneuver":{"type":"turn","modifier":"right","bearing_before":0,"bearing_after":90}},
            {"distance":0,"maneuver":{"type":"arrive","bearing_before":90,"bearing_after":0}}]}]}]}"""
        val r = Online.parseRoute(json, "x")
        assertEquals(1, r.maneuvers.size)
        assertEquals(90, r.maneuvers[0].angle)
        assertEquals(500.0, r.maneuvers[0].at, 5.0)
        assertFailsWith<IllegalArgumentException> { Online.parseRoute("""{"code":"NoRoute"}""") }
    }

    @Test fun rideIgnoresDriftAndJumps() {
        val rec = RideRecorder()
        var t = 0L
        // 60 s à 5 m/s
        for (i in 0..60) { val p = at(0.0, i * 5.0); rec.add(Fix(t, p.lat, p.lon, 35.0 + i * 0.5, 5.0, 5.0)); t += 1000 }
        // 60 s à l'arrêt avec un GPS qui dérive
        for (i in 0..60) { val p = at((i % 3).toDouble(), 300.0 + (i % 2)); rec.add(Fix(t, p.lat, p.lon, 65.0, 8.0, 0.1)); t += 1000 }
        val jump = at(5000.0, 300.0)
        assertFalse(rec.add(Fix(t, jump.lat, jump.lon, accuracy = 5.0)))
        assertFalse(rec.add(Fix(t + 1000, 48.85, 2.35, accuracy = 80.0)))
        assertEquals(300.0, rec.stats.distance, 3.0)
        assertEquals(60_000L, rec.stats.movingMs)
        assertEquals(5.0, rec.stats.averageSpeed, 0.1)
        assertEquals(28.0, elevationGain(rec.samples), 5.0)
        assertTrue(Export.gpx(rec.samples).contains("<time>1970-01-01T00:00:00Z</time>"))
        val tcx = Export.tcx(rec.samples, rec.stats, 42)
        assertTrue(tcx.contains("Sport=\"Biking\"") && tcx.contains("<Calories>42</Calories>"))
        java.io.File("build/exemples").apply { mkdirs() }.let {
            it.resolve("sortie.gpx").writeText(Export.gpx(rec.samples))
            it.resolve("sortie.tcx").writeText(tcx)
        }
    }

    @Test fun logSurvivesTruncatedLine() {
        val a = at(0.0, 0.0); val b = at(0.0, 20.0)
        val lines = sequenceOf(
            FixLog.line(Fix(0, a.lat, a.lon)), FixLog.line(Fix(4000, b.lat, b.lon, speed = 5.0)), "8000;48.8",
        )
        assertEquals(20.0, FixLog.replay(lines).stats.distance, 0.5)
    }

    @Test fun caloriesNeedAWeight() {
        val s = RideStats(distance = 15_000.0, movingMs = 3_600_000)
        assertNull(estimateKcal(s, 0.0))
        assertEquals(280.0, estimateKcal(s, 70.0)!!, 1.0)
    }

    @Test fun sunInParis() {
        fun dark(t: String) = Sun.isDark(Instant.parse(t).toEpochMilli(), 48.85, 2.35)
        assertFalse(dark("2026-11-30T12:00:00Z"))
        assertTrue(dark("2026-11-30T17:00:00Z"))   // 18 h à Paris
        assertFalse(dark("2026-11-30T15:00:00Z"))
        assertFalse(dark("2026-06-21T19:00:00Z"))  // 21 h l'été
        assertTrue(abs(Sun.elevation(Instant.parse("2026-06-21T11:50:00Z").toEpochMilli(), 48.85, 2.35) - 64.6) < 1.5)
    }
}
