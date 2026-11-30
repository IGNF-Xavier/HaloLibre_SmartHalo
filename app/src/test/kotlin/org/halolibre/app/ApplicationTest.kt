package org.halolibre.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import org.halolibre.app.ride.Guide
import org.halolibre.core.Fix
import org.halolibre.core.Point
import org.halolibre.core.Route
import org.halolibre.core.TapAction
import org.halolibre.core.Lang
import org.robolectric.annotation.GraphicsMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Une sortie complète avec un GPS simulé, sans SmartHalo connecté. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SortieSimuleeTest {
    private val graph get() = ApplicationProvider.getApplicationContext<HaloApp>().graph
    private val start = 1_795_000_000_000L

    /** Plein nord, environ 5,6 m par seconde. */
    private fun fix(second: Int, accuracy: Double = 5.0) =
        Fix(start + second * 1000L, 48.85 + second * 0.00005, 2.35, 40.0, accuracy, 5.56)

    @Test fun enregistreGuideEtGardeLeStationnement() {
        val finished = mutableListOf<Long>()
        val listener = CoroutineScope(Dispatchers.Unconfined)
        listener.launch { graph.finished.collect { finished += it } }

        val route = Route(listOf(Point(48.85, 2.35), Point(48.86, 2.35)), name = "Essai")
        graph.ride.start(Guide(route))
        assertTrue(graph.ride.state.value.active)
        for (s in 0..60) graph.ride.onFix(fix(s), 0.0)

        val state = graph.ride.state.value
        assertEquals(333.0, state.stats.distance, 5.0)
        assertNotNull(state.nav)
        assertFalse(state.nav!!.offRoute)
        assertTrue(state.nav!!.remaining in 700.0..800.0)

        graph.ride.finish()
        assertFalse(graph.ride.state.value.active)
        assertEquals(1, graph.rides.ids().size)
        val saved = graph.rides.summary(graph.rides.ids().single())!!
        assertEquals(333.0, saved.stats.distance, 5.0)
        assertFalse(saved.sentToHealth)
        assertEquals(48.853, graph.settings.value.parked!!.lat, 0.0001)
        assertEquals(graph.rides.ids(), finished)
        listener.cancel()
    }

    @Test fun unTapotementAttribueTermineLaSortie() {
        graph.ride.start()
        for (s in 0..30) graph.ride.onFix(fix(s), 0.0)
        // Non attribué : sans effet.
        graph.ride.onTouch(listOf(true, true, true))
        assertTrue(graph.ride.state.value.active)
        graph.settings.update { it.copy(gestures = it.gestures + ("LLL" to TapAction.END_RIDE)) }
        graph.ride.onTouch(listOf(true, true, true))
        assertFalse(graph.ride.state.value.active)
        assertEquals(1, graph.rides.ids().size)
    }

    @Test fun uneSortieTropCourteNEstPasConservee() {
        graph.ride.start()
        for (s in 0..3) graph.ride.onFix(fix(s), 0.0)
        graph.ride.finish()
        assertTrue(graph.rides.ids().isEmpty())
        assertNull(graph.settings.value.parked)
    }
}

/** Démarre réellement l'écran principal et change d'onglet (la carte exige un téléphone). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-rFR-w393dp-h851dp-440dpi")
class DemarrageTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun lesOngletsSOuvrent() {
        rule.onNodeWithText("Démarrer une sortie").assertExists()
        rule.onNodeWithText("Sorties").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Pas encore de sortie").assertExists()
        rule.onNodeWithText("SmartHalo").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Chercher mon SmartHalo").assertExists()
    }
}

/** Sur un téléphone ni en français ni en anglais, l'application s'affiche en anglais. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-rDE-w393dp-h851dp-440dpi")
class DemarrageAnglaisTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @After fun francais() = Lang.use("fr")

    @Test fun `l'application s'affiche en anglais`() {
        rule.onNodeWithText("Start a ride").assertExists()
        rule.onNodeWithText("Rides").performClick()
        rule.onNodeWithText("No rides yet").assertExists()
        rule.onNodeWithText("SmartHalo").performClick()
        rule.onNodeWithText("Find my SmartHalo").assertExists()
    }
}
