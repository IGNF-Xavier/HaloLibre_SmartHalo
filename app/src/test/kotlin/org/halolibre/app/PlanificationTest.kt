package org.halolibre.app

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.halolibre.app.ride.GuideMode
import org.halolibre.app.ui.Endpoint
import org.halolibre.app.ui.LaunchOption
import org.halolibre.core.Fix
import org.halolibre.core.Geo
import org.halolibre.core.Place
import org.halolibre.core.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

/** Préparer, enregistrer et lancer un trajet, avec un service d'itinéraire et une position simulés. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-rFR")
class PlanificationTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val home = Place("Maison", Point(48.85, 2.35), "75011 Paris")
    private val station = Place("Gare de Lyon", Point(48.86, 2.35), "75012 Paris, gare")
    private val requests = mutableListOf<String>()
    private var offline = false
    private lateinit var model: AppModel

    /** Réponse en ligne droite entre les deux points demandés, au format du service. */
    private fun answer(url: String): String {
        requests += url
        if (offline) throw IOException("hors ligne")
        val (a, b) = url.substringAfter("/driving/").substringBefore('?').split(';')
            .map { pair -> pair.split(',').map { it.toDouble() } }
        val coordinates = (0..40).joinToString(",") { "[${a[0] + (b[0] - a[0]) * it / 40},${a[1] + (b[1] - a[1]) * it / 40}]" }
        return """{"code":"Ok","routes":[{"geometry":{"coordinates":[$coordinates]},"legs":[{"steps":[]}]}]}"""
    }

    private fun newModel() = AppModel(app).also { m ->
        m.graph.planner.fetch = ::answer
        // Variantes et altitudes muettes : c'est l'itinéraire unique de secours qui répond.
        m.graph.planner.send = { _, _, _ -> throw IOException("service muet") }
        m.graph.ride.cues = SilentCues()
    }

    @Before fun prepare() { model = newModel() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun await(what: String, condition: () -> Boolean) {
        repeat(300) { idle(); if (condition()) return; Thread.sleep(10) }
        fail("attente dépassée : $what")
    }

    private fun here(point: Point?) { model.locateForLaunch = { point?.let { Located(it, 8.0) } } }

    private fun planHomeToStation() {
        model.plan()
        model.pick(home)
        model.pick(station)
        await("itinéraire") { model.map.selection?.route != null }
    }

    private fun start() { model.startGuidance(GuideMode.TURNS); idle() }

    @Test fun leDepartPuisLArriveeDonnentUnItineraireSansLocalisation() {
        model.plan()
        assertEquals(Endpoint.ORIGIN, model.map.searchFor)
        model.pick(home)
        // L'arrivée est demandée dans la foulée.
        assertTrue(model.map.searchOpen)
        assertEquals(Endpoint.DESTINATION, model.map.searchFor)
        model.pick(station)
        await("itinéraire") { model.map.selection?.route != null }
        assertEquals(home, model.map.origin)
        assertEquals("Gare de Lyon", model.map.selection!!.title)
        assertTrue(requests.single(), requests.single().contains("/driving/2.35,48.85;2.35,48.86?"))
    }

    @Test fun inverserEchangeLesDeuxPoints() {
        planHomeToStation()
        model.swap()
        await("retour") { model.map.selection?.route != null }
        assertEquals(station, model.map.origin)
        assertEquals("Maison", model.map.selection!!.title)
        assertTrue(requests.last().contains("/driving/2.35,48.86;2.35,48.85?"))
    }

    @Test fun lePointDeDepartPeutEtrePlaceSurLaCarte() {
        model.plan()
        model.chooseOnMap()
        assertEquals(Endpoint.ORIGIN, model.map.tapFor)
        model.pickPoint(Point(48.84, 2.36))
        assertEquals(48.84, model.map.origin!!.point.lat, 1e-9)
        assertNull(model.map.selection)
        assertEquals(Endpoint.DESTINATION, model.map.searchFor)
    }

    @Test fun unDepartAbandonneNeResertPas() {
        model.plan()
        model.pick(home)
        model.openSearch(false)
        assertNull(model.map.origin)
        planHomeToStation()
        model.clearSelection()
        assertNull(model.map.origin)
    }

    @Test fun surLeTrajetPrevuLeGuidageLeSuitTelQuel() {
        planHomeToStation()
        val planned = model.map.selection!!.route!!
        here(Point(48.8551, 2.3502))
        start()
        assertNull(model.map.choice)
        assertTrue(model.readyGuide.value!!.route === planned)
        assertEquals(1, requests.size)
        model.begin(model.readyGuide.value!!)
        assertTrue(model.graph.ride.state.value.active)
        assertEquals(Tab.RIDE, model.tab)
        model.graph.ride.finish()
    }

    @Test fun ailleursOnPeutPartirDIciVersLArrivee() {
        planHomeToStation()
        here(Point(48.85, 2.38))
        start()
        assertNull(model.readyGuide.value)
        val choice = model.map.choice!!
        assertEquals(2195.0, choice.toStart, 20.0)
        model.launchWith(LaunchOption.FROM_HERE)
        idle()
        val guide = model.readyGuide.value!!
        assertTrue(requests.last().contains("/driving/2.38,48.85;2.35,48.86?"))
        assertEquals(station.point, guide.destination)
        assertNull(guide.tail)
    }

    @Test fun ailleursOnPeutRejoindreLeDepartEtGarderLeTrajetPrevu() {
        planHomeToStation()
        val planned = model.map.selection!!.route!!
        here(Point(48.85, 2.38))
        start()
        model.launchWith(LaunchOption.JOIN_START)
        idle()
        val guide = model.readyGuide.value!!
        assertTrue(requests.last().contains("/driving/2.38,48.85;2.35,48.85?"))
        assertTrue(guide.tail === planned)
        assertEquals(Geo.distance(Point(48.85, 2.38), home.point), guide.route.joinAt!!, 10.0)
        assertEquals(guide.route.joinAt!! + planned.length, guide.route.length, 10.0)
    }

    @Test fun unEcartPendantLApprocheRameneAuDepartPuisAuTrajet() {
        planHomeToStation()
        here(Point(48.85, 2.38))
        start()
        model.launchWith(LaunchOption.JOIN_START)
        idle()
        model.begin(model.readyGuide.value!!)
        val first = model.graph.ride.state.value.guide!!
        // Trois positions à 500 m au sud de l'approche : le recalcul doit viser le départ prévu.
        for (s in 1..3) model.graph.ride.onFix(Fix(s * 1000L, 48.8455, 2.37, null, 5.0, 4.0), 270.0)
        await("recalcul") { model.graph.ride.state.value.guide !== first }
        val rerouted = model.graph.ride.state.value.guide!!
        assertTrue(requests.last().contains("/driving/2.37,48.8455;2.35,48.85?"))
        assertNotNull(rerouted.tail)
        assertEquals(station.point, rerouted.route.points.last())
        model.graph.ride.finish()
    }

    @Test fun avecMaPositionLeTrajetRepartDOuLOnEstSansQuestion() {
        // La sortie en cours fournit la position de départ du calcul.
        model.graph.ride.start()
        model.graph.ride.onFix(Fix(1000L, 48.85, 2.35, null, 5.0, 0.0), null)
        model.pick(station)
        await("itinéraire") { model.map.selection?.route != null }
        assertNull(model.map.origin)
        here(Point(48.85, 2.38))
        start()
        assertNull(model.map.choice)
        assertTrue(requests.last().contains("/driving/2.38,48.85;2.35,48.86?"))
        assertNotNull(model.readyGuide.value)
        model.graph.ride.finish()
    }

    @Test fun sansReseauLaQuestionRestePoseeEtRienNeDemarre() {
        planHomeToStation()
        here(Point(48.85, 2.38))
        start()
        offline = true
        model.launchWith(LaunchOption.FROM_HERE)
        idle()
        assertNull(model.readyGuide.value)
        assertNotNull(model.map.choice)
        assertTrue(!model.map.launching)
    }

    @Test fun retirerLeTrajetAnnuleLeLancement() {
        planHomeToStation()
        here(Point(48.8551, 2.3502))
        start()
        model.clearSelection()
        assertNull(model.readyGuide.value)
    }

    @Test fun leTrajetEnregistrePorteLeNomDeLaDestinationEtSeRouvreSansReseau() {
        planHomeToStation()
        model.saveRoute("   ")
        assertEquals("Gare de Lyon", model.map.selection!!.savedTitle)
        model.renameRoute(model.map.saved.single().id, "Aller au train")
        assertEquals("Aller au train", model.map.selection!!.savedTitle)
        assertEquals("Aller-au-train.gpx", model.routeFile()!!.name)

        offline = true
        val calls = requests.size
        val later = newModel()
        model = later
        await("lecture des trajets") { later.map.saved.isNotEmpty() }
        later.openRoute(later.map.saved.single())
        assertEquals("Aller au train", later.map.selection!!.savedTitle)
        assertEquals("Gare de Lyon", later.map.selection!!.title)
        assertEquals(home, later.map.origin)
        assertNotNull(later.map.selection!!.route)
        assertEquals(calls, requests.size)

        later.deleteRoute(later.map.saved.single().id)
        assertTrue(later.map.saved.isEmpty())
        assertNull(later.map.selection!!.savedId)
        assertTrue(later.graph.routes.all().isEmpty())
    }

    @Test fun unDepuisMaPositionGardeLePointDeDepartCalcule() {
        model.graph.ride.start()
        model.graph.ride.onFix(Fix(1000L, 48.85, 2.35, null, 5.0, 0.0), null)
        model.pick(station)
        await("itinéraire") { model.map.selection?.route != null }
        model.saveRoute("")
        val saved = model.map.saved.single()
        assertEquals("Départ enregistré", saved.origin!!.title)
        assertEquals(48.85, saved.origin!!.point.lat, 1e-6)
        // L'écran en cours reste « depuis ma position ».
        assertNull(model.map.origin)
        model.graph.ride.finish()
    }
}
