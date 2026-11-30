package org.halolibre.core

import kotlin.test.*

class SavedRouteTest {
    private val points = listOf(Point(48.85, 2.35, 40.0), Point(48.855, 2.35), Point(48.855, 2.36, 42.5))

    @Test fun routeAndPlacesSurviveStorage() {
        val route = Route(points, listOf(Maneuver(555.0, 90, "Rond-point, sortie 2")), "Gare de Lyon")
        val saved = SavedRoute(
            7, "Trajet du « matin »", route,
            Place("Maison", Point(48.85, 2.35), "75011 Paris"), Place("Gare de Lyon", Point(48.855, 2.36), "75012 Paris, gare"),
        )
        val read = SavedRoute.fromJson(7, saved.toJson())
        assertEquals(saved.title, read.title)
        assertEquals(saved.origin, read.origin)
        assertEquals(saved.destination, read.destination)
        assertEquals(route.points, read.route.points)
        assertEquals(route.maneuvers, read.route.maneuvers)
        assertEquals("Gare de Lyon", read.route.name)
        assertEquals(route.length, read.route.length, 0.001)
    }

    @Test fun importedTrackHasNoEndpoints() {
        // Aucun virage enregistré : on ne les redevine pas à la relecture.
        val saved = SavedRoute(1, "Boucle", Route(points, emptyList()))
        val read = SavedRoute.fromJson(1, saved.toJson())
        assertNull(read.origin)
        assertNull(read.destination)
        assertTrue(read.route.maneuvers.isEmpty())
    }

    @Test fun emptyTitleFallsBackToTheDestination() {
        assertEquals("Gare de Lyon", SavedRoute.title("   ", "Gare de Lyon"))
        assertEquals("Aller au travail", SavedRoute.title("  Aller   au\ntravail ", "Gare de Lyon"))
        assertEquals(SavedRoute.TITLE_LENGTH, SavedRoute.title("a".repeat(500), "x").length)
    }
}
