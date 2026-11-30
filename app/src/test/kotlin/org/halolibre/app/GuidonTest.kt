package org.halolibre.app

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.halolibre.app.ride.DemoRide
import org.halolibre.app.ride.Guide
import org.halolibre.app.ride.RingOverlay
import org.halolibre.app.ui.RideUi
import org.halolibre.app.ui.Ring
import org.halolibre.app.ui.ringFor
import org.halolibre.app.ble.LinkState
import org.halolibre.core.Altimetry
import org.halolibre.core.Buzz
import org.halolibre.core.Demo
import org.halolibre.core.Fix
import org.halolibre.core.HeightSource
import org.halolibre.core.Place
import org.halolibre.core.Point
import org.halolibre.core.RouteKind
import org.halolibre.core.TapAction
import org.json.JSONArray
import org.json.JSONObject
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

/** Variantes d'itinéraire, profil, annonces et mode guidon, avec des services simulés. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-rFR")
class GuidonTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val home = Place("Maison", Point(48.85, 2.35), "75011 Paris")
    private val station = Place("Gare de Lyon", Point(48.86, 2.35), "75012 Paris, gare")
    private val cues = SilentCues()
    private val sent = mutableListOf<Pair<String, String>>()
    private lateinit var model: AppModel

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

    /**
     * Quatre réglages : « Rapide » suit le même chemin qu'« Équilibré » ; « Calme » et « Moins de côtes »
     * font chacun un détour différent.
     */
    private fun variant(body: String): String {
        val request = JSONObject(body)
        val ends = request.getJSONArray("locations").let { a -> (0..1).map { a.getJSONObject(it) } }
        val options = request.getJSONObject("costing_options").getJSONObject("bicycle")
        val detour = when {
            options.getDouble("use_roads") == 0.0 -> 0.004
            options.getDouble("use_hills") == 0.0 -> -0.004
            else -> 0.0
        }
        val points = (0..40).map { i ->
            val t = i / 40.0
            val a = ends[0]; val b = ends[1]
            Point(
                a.getDouble("lat") + (b.getDouble("lat") - a.getDouble("lat")) * t,
                a.getDouble("lon") + (b.getDouble("lon") - a.getDouble("lon")) * t + detour * kotlin.math.sin(Math.PI * t),
            )
        }
        val leg = JSONObject().put("shape", encode(points)).put("maneuvers", JSONArray())
        return JSONObject().put(
            "trip",
            JSONObject().put("status", 0).put("summary", JSONObject().put("time", 300)).put("legs", JSONArray().put(leg)),
        ).toString()
    }

    private fun heights(body: String): String {
        val n = JSONObject(body).getString("lon").split('|').size
        return JSONObject().put("elevations", JSONArray(List(n) { JSONObject().put("z", 40 + 20.0 * it / n) })).toString()
    }

    @Before fun prepare() {
        model = AppModel(app)
        model.graph.ride.cues = cues
        model.graph.planner.fetch = { throw IOException("le service de secours ne doit pas être appelé") }
        model.graph.planner.send = { url, body, headers ->
            sent += url to body
            if (url == Altimetry.URL) heights(body) else {
                assertEquals("HaloLibre", headers["X-Client-Id"])
                variant(body)
            }
        }
    }

    private fun await(what: String, condition: () -> Boolean) {
        repeat(300) { shadowOf(Looper.getMainLooper()).idle(); if (condition()) return; Thread.sleep(10) }
        fail("attente dépassée : $what")
    }

    private fun plan() {
        model.plan()
        model.pick(home)
        model.pick(station)
        await("variantes") {
            val s = model.map.selection
            s != null && s.options.isNotEmpty() && !s.comparing && s.options.none { it.profileLoading }
        }
    }

    @Test fun lesVariantesIdentiquesSontRegroupeesEtChacuneASonProfil() {
        plan()
        val s = model.map.selection!!
        assertEquals(listOf("Équilibré · Rapide", "Calme", "Moins de côtes"), s.options.map { it.title })
        assertEquals(RouteKind.BALANCED, s.kind)
        assertEquals(300, s.seconds)
        assertEquals(HeightSource.IGN, s.profile!!.source)
        assertTrue(s.options.all { it.profile != null })
        model.choose(1)
        val quiet = model.map.selection!!
        assertEquals(RouteKind.QUIET, quiet.kind)
        assertTrue(quiet.route === quiet.options[1].route)
        assertTrue(quiet.profile === quiet.options[1].profile)
    }

    @Test fun laVarianteChoisieEstEnregistreeEtGardeSesPreferencesAuRecalcul() {
        plan()
        model.choose(1)
        model.saveRoute("Au calme")
        val saved = model.map.saved.first { it.title == "Au calme" }
        assertEquals(RouteKind.QUIET, saved.kind)
        assertNotNull(saved.profile)
        // Une autre variante n'est pas « enregistrée » ; en revenant, la première l'est toujours.
        model.choose(0)
        assertNull(model.map.selection!!.savedId)
        model.choose(1)
        assertEquals(saved.id, model.map.selection!!.savedId)

        val guide = model.guideFor(org.halolibre.app.ride.GuideMode.TURNS)!!
        assertEquals(RouteKind.QUIET, guide.kind)
        model.graph.ride.start(guide)
        val first = model.graph.ride.state.value.guide!!
        sent.clear()
        for (s in 1..3) model.graph.ride.onFix(Fix(s * 1000L, 48.853, 2.38, null, 5.0, 4.0), 90.0)
        await("recalcul") { model.graph.ride.state.value.guide !== first }
        assertEquals(0.0, JSONObject(sent.single().second).getJSONObject("costing_options").getJSONObject("bicycle").getDouble("use_roads"), 0.0)
        assertTrue(cues.spoken.toString(), "Vous quittez le trajet." in cues.spoken && "Nouvel itinéraire." in cues.spoken)
        assertTrue(Buzz.OFF_ROUTE in cues.buzzed)
        model.graph.ride.finish()
        model.graph.routes.delete(saved.id)
    }

    @Test fun sansVoixNiVibrationRienNEstAnnonce() {
        model.graph.settings.update { it.copy(voice = false, vibration = false) }
        val route = Demo.route()
        model.graph.ride.start(Guide(route))
        var t = 0L
        var d = 0.0
        while (d <= route.length) {
            val p = route.pointAt(d)
            model.graph.ride.onFix(Fix(t, p.lat, p.lon, null, 5.0, 5.0), null)
            t += 2000; d += 10
        }
        assertTrue(model.graph.ride.state.value.arrived)
        assertTrue(cues.spoken.isEmpty() && cues.buzzed.isEmpty())
        model.graph.ride.finish()
        model.graph.settings.update { it.copy(voice = true, vibration = true) }
    }

    @Test fun laDemonstrationRouleAnnonceEtNEnregistreRien() {
        val demo = DemoRide(Demo.route(), model.graph.settings, cues, model.graph.scope, alerts = true) { 80 }
        val seen = mutableSetOf<String>()
        repeat(600) {
            demo.advance(1.0)
            demo.state.value.overlay?.let { seen += it.javaClass.simpleName }
        }
        assertTrue(demo.state.value.arrived)
        assertEquals(Ring.Arrived, ringFor(RideUi(LinkState.Off(), ride = demo.state.value.copy(overlay = null))))
        assertEquals(setOf("Alert", "Clock"), seen)
        assertTrue(cues.spoken.last(), cues.spoken.last() == "Vous êtes arrivé.")
        assertTrue(cues.buzzed.containsAll(listOf(Buzz.RIGHT, Buzz.LEFT, Buzz.ARRIVED)))
        assertTrue(!model.graph.ride.state.value.active)
        assertTrue(model.graph.rides.all().isEmpty())
        demo.stop()
    }

    @Test fun lesTapotementsALEcranSuiventLesReglagesMemeSansAppareil() {
        model.graph.ride.start()
        // Un appui court : l'heure, reproduite à l'écran.
        assertEquals(TapAction.CLOCK, model.graph.ride.onScreenTaps(listOf(false)))
        val clock = model.graph.ride.state.value.overlay
        assertTrue(clock is RingOverlay.Clock)
        assertTrue(ringFor(RideUi(LinkState.Off(), ride = model.graph.ride.state.value)) is Ring.Clock)
        // Sans objectif, l'appui long montre la batterie du téléphone.
        model.graph.ride.onScreenTaps(listOf(true))
        assertEquals(true, (model.graph.ride.state.value.overlay as RingOverlay.Battery).ofPhone)
        assertEquals(TapAction.NONE, model.graph.ride.onScreenTaps(listOf(true, true, true)))
        // Le double appui, réglé d'origine sur le feu, n'a pas cours sur l'écran ; le mode du feu non plus.
        assertEquals(TapAction.NONE, model.graph.ride.onScreenTaps(listOf(false, false)))
        model.graph.settings.update { it.copy(gestures = it.gestures + ("SSS" to TapAction.LIGHT_MODE)) }
        val mode = model.graph.settings.value.frontMode
        assertEquals(TapAction.NONE, model.graph.ride.onScreenTaps(listOf(false, false, false)))
        assertEquals(mode, model.graph.settings.value.frontMode)
        val demo = DemoRide(Demo.route(), model.graph.settings, cues, model.graph.scope, alerts = false) { 80 }
        assertEquals(TapAction.NONE, demo.onScreenTaps(listOf(false, false)))
        demo.stop()
        model.graph.ride.finish()
        assertNull(model.graph.ride.state.value.overlay)
    }

    @Test fun leModeGuidonSeFermeAvecLaDemonstration() {
        model.openDemo()
        assertTrue(model.handlebar)
        assertNotNull(model.demo)
        model.closeHandlebar()
        assertNull(model.demo)
        assertTrue(!model.handlebar && cues.silenced > 0)
    }
}
