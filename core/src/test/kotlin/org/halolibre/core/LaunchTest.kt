package org.halolibre.core

import kotlin.math.cos
import kotlin.test.*

private fun at(east: Double, north: Double) = Point(
    48.85 + north / 111_195.0, 2.35 + east / (111_195.0 * cos(Math.toRadians(48.85))),
)

private fun line(from: Pair<Double, Double>, to: Pair<Double, Double>, steps: Int = 40) = (0..steps).map {
    at(from.first + (to.first - from.first) * it / steps, from.second + (to.second - from.second) * it / steps)
}

class LaunchTest {
    private val planned = Route(line(0.0 to 0.0, 0.0 to 400.0), name = "Essai")

    @Test fun nearTheRouteCountsAsOnIt() {
        assertTrue(Launch.onRoute(planned, at(30.0, 200.0)))
        assertEquals(30.0, Launch.distanceTo(planned, at(30.0, 200.0)), 1.0)
        assertFalse(Launch.onRoute(planned, at(80.0, 200.0)))
        // Au-delà du départ, c'est la distance à l'extrémité qui compte.
        assertEquals(500.0, Launch.distanceTo(planned, at(0.0, -500.0)), 2.0)
    }

    @Test fun accuracyWidensTheToleranceOnlyALittle() {
        assertTrue(Launch.onRoute(planned, at(60.0, 200.0), accuracy = 40.0))
        assertFalse(Launch.onRoute(planned, at(90.0, 200.0), accuracy = 500.0))
    }

    @Test fun approachAndPlannedRouteAreChained() {
        // 300 m vers l'est jusqu'au départ prévu, puis 400 m vers le nord : on tourne à gauche.
        val approach = Route(line(-300.0 to 0.0, 0.0 to 0.0))
        val whole = approach.followedBy(planned)
        assertEquals(700.0, whole.length, 3.0)
        assertEquals(300.0, whole.joinAt!!, 2.0)
        assertEquals("Essai", whole.name)
        val turn = whole.maneuvers.single()
        assertEquals(300.0, turn.at, 2.0)
        assertTrue(turn.angle in -95..-85, "angle ${turn.angle}")
    }

    @Test fun straightJunctionAddsNothingAndKeepsLaterTurns() {
        val approach = Route(line(0.0 to -200.0, 0.0 to 0.0))
        val bent = Route(line(0.0 to 0.0, 0.0 to 400.0) + line(0.0 to 400.0, 300.0 to 400.0).drop(1))
        val whole = approach.followedBy(bent)
        assertEquals(1, whole.maneuvers.size, whole.maneuvers.toString())
        assertEquals(600.0, whole.maneuvers.single().at, 25.0)
    }

    @Test fun guidanceRunsFromTheApproachToTheEnd() {
        val whole = Route(line(-300.0 to 0.0, 0.0 to 0.0)).followedBy(planned)
        val navigator = Navigator(whole)
        var d = 0.0
        var last: NavUpdate? = null
        while (d <= whole.length) {
            last = navigator.update(whole.pointAt(d))
            assertFalse(last.offRoute, "à $d m")
            d += 8.0
        }
        assertTrue(navigator.update(whole.points.last()).arrived)
    }
}
