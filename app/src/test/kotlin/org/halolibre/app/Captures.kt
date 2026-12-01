package org.halolibre.app

import androidx.compose.material3.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.layout.onSizeChanged
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import com.github.takahirom.roborazzi.captureRoboImage
import org.halolibre.app.ble.DeviceInfo
import org.halolibre.app.ble.Found
import org.halolibre.app.ble.LinkState
import org.halolibre.app.data.Prefs
import org.halolibre.app.data.RideSummary
import org.halolibre.app.map.MapContent
import org.junit.Assert.assertEquals
import org.halolibre.app.ride.Guide
import org.halolibre.app.ride.RideState
import org.halolibre.app.ride.RingOverlay
import org.halolibre.app.ui.*
import org.halolibre.core.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.robolectric.RuntimeEnvironment
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sin

/** Images des écrans avec des données d'exemple, pour relire l'interface sans téléphone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-rFR-w393dp-h851dp-440dpi", application = android.app.Application::class)
open class Captures {
    /** La langue suit la configuration du test, comme au démarrage de l'application. */
    @Before fun langue() = Lang.use(RuntimeEnvironment.getApplication().resources.configuration.locales[0].language)
    @After fun francais() = Lang.use("fr")

    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val ready = LinkState.Ready(DeviceInfo("1000-0000", "1.0.0.0"))
    private val trace = (0..80).map { Point(48.85 + it * 0.0003 + sin(it / 7.0) * 0.001, 2.34 + it * 0.0006 + sin(it / 13.0) * 0.003) }
    private val route = Route(trace, name = "Gare de Lyon")
    private val place = Place("Gare de Lyon", trace.last(), "75012 Paris, gare")
    private val stats = RideStats(distance = 7420.0, movingMs = 1_560_000, elapsedMs = 1_790_000, speed = 6.1, maxSpeed = 9.4)
    private val moment = 1_795_000_000_000L
    private val rides = listOf(
        RideSummary(moment, stats, 63.0, trace, true),
        RideSummary(moment - 86_400_000L * 2, RideStats(15_240.0, 3_000_000, 3_500_000, 0.0, 10.8), 140.0, trace.reversed().map { Point(it.lat, it.lon * 1.0003) }, false),
    )

    private fun shot(
        name: String, tab: Tab, dark: Boolean = false, scrollTo: String? = null, open: Boolean = false,
        content: @Composable (Modifier) -> Unit,
    ) {
        rule.setContent { HaloTheme(dark) { AppFrame(tab, {}, SnackbarHostState(), content) } }
        // Le panneau d'itinéraire s'ouvre réduit : [open] le déplie.
        if (open) rule.onNodeWithTag("poignee").performClick()
        if (scrollTo != null) rule.onNodeWithText(scrollTo).performScrollTo()
        val folder = if (Lang.english) "build/captures/en" else "build/captures"
        rule.onRoot().captureRoboImage("$folder/$name.png")
    }

    private val ground: @Composable (Modifier) -> Unit = { Box(it.background(Color(0xFFDDE5D8))) }
    private val fakeMap: @Composable (Modifier, org.halolibre.app.map.MapMargins) -> Unit = { m, _ -> ground(m) }

    @Test fun rouler() = shot("01-rouler", Tab.RIDE) {
        RideScreen(RideUi(ready, battery = 76, goalKm = 12), RideActions(), it)
    }

    @Test fun roulerGuidage() = shot("02-guidage-nuit", Tab.RIDE, dark = true) {
        val turn = Maneuver(500.0, 90, Route.turnLabel(90))
        RideScreen(
            RideUi(
                ready, battery = 76, elapsedMs = 912_000, goalKm = 12,
                ride = RideState(
                    startedAt = 1, stats = stats, position = trace[10], accuracy = 6.0, guide = Guide(route),
                    nav = NavUpdate(420.0, 3180.0, 4.0, false, false, turn, 80.0, null),
                ),
            ),
            RideActions(), it,
        )
    }

    @Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h640dp-320dpi", application = android.app.Application::class)
    @Test fun roulerPetitEcran() = shot("03-petit-ecran", Tab.RIDE) {
        RideScreen(
            RideUi(ready, battery = 18, elapsedMs = 912_000, ride = RideState(startedAt = 1, stats = stats, accuracy = 5.0, guide = Guide(route),
                nav = NavUpdate(420.0, 3180.0, 80.0, true, false, null, 0.0, null))),
            RideActions(), it,
        )
    }

    @Test fun carteRecherche() = shot("04-recherche", Tab.MAP) {
        MapScreen(
            MapUi(query = "gare de lyon", searchOpen = true, results = listOf(place, Place("Rue de Lyon", trace[0], "75012 Paris"), Place("Gare de Lyon-Part-Dieu", trace[1], "69003 Lyon, gare"))),
            MapActions(), it, fakeMap,
        )
    }

    @Test fun carteItineraire() = shot("05-itineraire", Tab.MAP) {
        MapScreen(MapUi(selection = Selection(place.title, place.detail, place, route)), MapActions(), it, fakeMap)
    }

    private val planned = Selection(place.title, place.detail, place, route)
    private val departure = Place("Place de la Nation", trace.first(), "75011 Paris")
    private val saved = listOf(
        SavedRoute(2, "Aller au travail", route, departure, place),
        SavedRoute(1, "Boucle du dimanche", Route(trace.reversed(), emptyList())),
    )

    /** Les boîtes de dialogue ont leur propre fenêtre : on la photographie à part. */
    private fun dialogShot(name: String) {
        val folder = if (Lang.english) "build/captures/en" else "build/captures"
        rule.onNode(isDialog()).captureRoboImage("$folder/$name.png")
    }

    private fun frames() = repeat(30) {
        rule.mainClock.advanceTimeByFrame()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test fun trajetPrepare() = shot("16-trajet-prepare", Tab.MAP) {
        MapScreen(MapUi(selection = planned, origin = departure), MapActions(), it, fakeMap)
    }

    @Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h640dp-320dpi", application = android.app.Application::class)
    @Test fun trajetEnregistrePetitEcran() = shot("17-trajet-enregistre", Tab.MAP, open = true) {
        MapScreen(MapUi(selection = planned.copy(savedId = 2, savedTitle = "Aller au travail"), origin = departure), MapActions(), it, fakeMap)
    }

    @Test fun carteLibre() {
        var opened = false
        shot("39-carte-libre", Tab.MAP) { MapScreen(MapUi(saved = saved), MapActions(openSearch = { o -> opened = o }), it, fakeMap) }
        rule.onNodeWithText(tr("Mes trajets (2)", "My routes (2)")).performClick()
        assertTrue(opened)
    }

    @Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h640dp-320dpi", application = android.app.Application::class)
    @Test fun fondsDeCartePetitEcran() {
        var chosen: MapStyle? = null
        rule.setContent { HaloTheme(false) { Surface { StyleChoices(MapStyle.IGN_VELO) { chosen = it } } } }
        val folder = if (Lang.english) "build/captures/en" else "build/captures"
        rule.onRoot().captureRoboImage("$folder/41-fonds-de-carte.png")
        // Le dernier fond de la liste reste accessible, au besoin en faisant défiler.
        rule.onNodeWithText("OpenFreeMap").performScrollTo().performClick()
        assertEquals(MapStyle.OPEN_FREE_MAP, chosen)
    }

    @Test fun aucunTrajet() = shot("40-aucun-trajet", Tab.MAP) {
        MapScreen(MapUi(searchOpen = true), MapActions(), it, fakeMap)
    }

    @Test fun mesTrajets() = shot("18-mes-trajets", Tab.MAP) {
        MapScreen(MapUi(searchOpen = true, saved = saved, recent = listOf(place)), MapActions(), it, fakeMap)
    }

    @Test fun choixDepart() = shot("19-choix-depart", Tab.MAP) {
        MapScreen(MapUi(searchOpen = true, searchFor = Endpoint.ORIGIN, planning = true, saved = saved, recent = listOf(place)), MapActions(), it, fakeMap)
    }

    @Test fun pointSurLaCarte() = shot("20-point-carte", Tab.MAP) {
        MapScreen(MapUi(tapFor = Endpoint.ORIGIN), MapActions(), it, fakeMap)
    }

    @Test fun enregistrer() {
        var title: String? = null
        shot("21-avant-enregistrement", Tab.MAP) {
            MapScreen(MapUi(selection = planned), MapActions(save = { t -> title = t }), it, fakeMap)
        }
        // Le curseur qui clignote empêche le test de « s'arrêter » : on pilote alors l'horloge à la main.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText(tr("Enregistrer", "Save")).performClick()
        frames()
        dialogShot("22-nommer")
        // Le nom de la destination est proposé : un appui sur le bouton de la fenêtre suffit.
        rule.onNode(hasText(tr("Enregistrer", "Save")) and hasAnyAncestor(isDialog())).performClick()
        frames()
        assertEquals("Gare de Lyon", title)
    }

    @Test fun lancementAilleurs() {
        var chosen: LaunchOption? = null
        shot("23-avant-lancement", Tab.MAP) {
            MapScreen(
                MapUi(selection = planned, origin = departure, choice = LaunchChoice(2400.0, trace[3], false, true)),
                MapActions(launch = { o -> chosen = o }), it, fakeMap,
            )
        }
        dialogShot("24-lancement")
        rule.onNodeWithText(tr("Partir d'ici vers l'arrivée", "Go from here to the destination")).performClick()
        assertEquals(LaunchOption.FROM_HERE, chosen)
    }

    // ---- Variantes, profil et mode guidon (données d'exemple) ----

    private fun relief(r: Route, bumps: Double): Profile {
        val d = (0..200).map { r.length * it / 200 }
        return Profile(d, d.map { x -> val t = x / r.length; 52 + bumps * (sin(t * 3.14) + 0.45 * sin(t * 15.0)) + 18 * t }, HeightSource.IGN)
    }

    private fun proposals(): Selection {
        val other = Route(trace.mapIndexed { i, p -> Point(p.lat + sin(i / 26.0) * 0.002, p.lon) })
        val options = listOf(
            RouteOption(listOf(RouteKind.BALANCED), route, 1010, relief(route, 24.0), false),
            RouteOption(listOf(RouteKind.FAST), Route(listOf(trace.first(), trace[40], trace.last())), 870, relief(route, 31.0), false),
            RouteOption(listOf(RouteKind.QUIET), other, 1150, relief(other, 19.0), false),
            RouteOption(listOf(RouteKind.FLAT), other, 1220, relief(other, 8.0), false),
        )
        return Selection(place.title, place.detail, place, options = options).showing(0)
    }

    @Test fun variantes() {
        var chosen = -1
        shot("25-variantes", Tab.MAP, open = true) {
            MapScreen(MapUi(selection = proposals()), MapActions(choose = { i -> chosen = i }), it, fakeMap)
        }
        rule.onNodeWithText(tr("Rapide", "Fast")).performClick()
        assertEquals(1, chosen)
    }

    @Test fun variantesNuitEnCours() = shot("26-variantes-en-cours", Tab.MAP, dark = true, open = true) {
        val all = proposals()
        val first = all.copy(options = all.options.take(1).map { o -> o.copy(profile = null, profileLoading = true) }, comparing = true).showing(0)
        MapScreen(MapUi(selection = first, origin = departure), MapActions(), it, fakeMap)
    }

    @Test fun variantesPetitEcran() {
        org.robolectric.RuntimeEnvironment.setQualifiers("+w360dp-h640dp")
        shot("27-variantes-petit", Tab.MAP, open = true) { MapScreen(MapUi(selection = proposals(), origin = departure), MapActions(), it, fakeMap) }
    }

    /** Panneau réduit puis déplié : la carte garde la place, et son cadrage ne bouge pas quand on déplie. */
    private fun panneau(name: String, dark: Boolean, ui: MapUi, share: Float = 0.40f) {
        var margins = org.halolibre.app.map.MapMargins(0, 0, 0)
        var mapHeight = 0
        var chosen = -1
        shot(name, Tab.MAP, dark = dark) {
            MapScreen(ui, MapActions(choose = { i -> chosen = i }), it) { m, asked ->
                margins = asked
                ground(m.onSizeChanged { size -> mapHeight = size.height })
            }
        }
        val density = rule.density.density
        val reduced = margins
        // Une part [share] de la hauteur reste au tracé, marges de cadrage déduites.
        val free = mapHeight / density - reduced.top - reduced.bottom
        assertTrue("carte libre : $free dp", free >= mapHeight / density * share)
        assertEquals(48, reduced.side)
        rule.onAllNodesWithTag("profil").assertCountEquals(0)
        rule.onNodeWithText(tr("Rapide", "Fast")).performClick()
        assertEquals(1, chosen)

        rule.onNodeWithText(tr("Détails", "Details")).performClick()
        rule.onNodeWithTag("profil").assertExists()
        rule.waitForIdle()
        assertEquals(reduced, margins)
        // La poignée referme, tout comme le retour d'Android.
        rule.onNodeWithTag("poignee").performClick()
        rule.onAllNodesWithTag("profil").assertCountEquals(0)
        rule.onNodeWithTag("poignee").performTouchInput { swipeUp(startY = bottom, endY = bottom - 200f) }
        rule.onNodeWithTag("profil").assertExists()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onAllNodesWithTag("profil").assertCountEquals(0)
    }

    @Test fun carteVisible() = panneau("36-carte-visible", false, MapUi(selection = proposals(), origin = departure))

    @Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h640dp-320dpi", application = android.app.Application::class)
    @Test fun carteVisiblePetitEcran() = panneau("37-carte-visible-petit", true, MapUi(selection = proposals(), origin = departure), 0.33f)

    @Test fun traceImporteeReduite() = shot("38-gpx-reduit", Tab.MAP) {
        MapScreen(
            MapUi(selection = Selection("Boucle du dimanche", "Fichier GPX", route = route, profile = relief(route, 40.0))),
            MapActions(), it, fakeMap,
        )
    }

    @Test fun traceImportee() = shot("28-gpx-profil", Tab.MAP, open = true) {
        MapScreen(
            MapUi(selection = Selection("Boucle du dimanche", "Fichier GPX", route = route, profile = relief(route, 40.0))),
            MapActions(), it, fakeMap,
        )
    }

    private val turning: RideState
        get() {
            val demo = Demo.route()
            val navigator = Navigator(demo)
            val nav = navigator.update(demo.pointAt(190.0), 5.0)
            return RideState(
                startedAt = moment, stats = RideStats(1240.0, 260_000, 262_000, 4.9, 6.4), position = demo.pointAt(190.0),
                accuracy = 5.0, guide = Guide(demo), nav = nav,
            )
        }

    private fun handlebar(name: String, state: RideState, demo: Boolean = false) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            HandlebarScreen(
                HandlebarUi(RideUi(ready, ride = state, elapsedMs = 262_000), demo, "18:42", 76),
                HandlebarActions(),
            )
        }
        frames()
        val folder = if (Lang.english) "build/captures/en" else "build/captures"
        rule.onRoot().captureRoboImage("$folder/$name.png")
    }

    @Test fun guidonVirage() = handlebar("29-guidon-virage", turning, demo = true)

    @Test fun guidonHeure() = handlebar("30-guidon-heure", turning.copy(overlay = RingOverlay.Clock(18, 42)))

    @Test fun guidonAppel() = handlebar("31-guidon-appel", turning.copy(overlay = RingOverlay.Alert(true)))

    @Test fun guidonSansDestination() = handlebar(
        "32-guidon-vitesse", RideState(startedAt = moment, stats = stats, accuracy = 5.0),
    )

    @Test fun guidonPaysage() {
        org.robolectric.RuntimeEnvironment.setQualifiers("+w851dp-h393dp-land")
        handlebar("33-guidon-paysage", turning)
    }

    @Test fun guidonPetitEcran() {
        org.robolectric.RuntimeEnvironment.setQualifiers("+w360dp-h640dp")
        handlebar("34-guidon-petit", turning, demo = true)
    }

    @Test fun annonces() = shot("35-annonces", Tab.DEVICE, scrollTo = tr("Vibrations", "Vibration")) { DeviceScreen(deviceUi(ready), DeviceActions(), it) }

    @Test fun sorties() = shot("06-sorties", Tab.HISTORY) {
        HistoryScreen(HistoryUi(rides, now = moment + 3_600_000), HistoryActions(), it) { _, _, m -> ground(m) }
    }

    @Test fun sortieDetail() = shot("07-sortie-nuit", Tab.HISTORY, dark = true) {
        HistoryScreen(HistoryUi(rides, open = moment, weightKg = 70, now = moment), HistoryActions(), it) { _, _, m -> ground(m) }
    }

    @Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h640dp-320dpi", application = android.app.Application::class)
    @Test fun sortieCarte() {
        // Le faux fond se déclare chargé : on vérifie la mise en page avec la carte en place.
        var shown: MapContent? = null
        shot("15-sortie-carte", Tab.HISTORY) {
            HistoryScreen(HistoryUi(rides, open = moment, now = moment, track = trace), HistoryActions(), it) { content, onLoaded, m ->
                shown = content
                LaunchedEffect(Unit) { onLoaded(true) }
                ground(m)
            }
        }
        assertEquals(trace, shown!!.route)
        assertEquals(trace.first(), shown!!.origin)
        assertEquals(trace.last(), shown!!.destination)
        rule.onNodeWithContentDescription("Agrandir la carte").performClick()
        rule.onNodeWithText("Renvoyer vers Santé Connect").assertDoesNotExist()
        rule.onNodeWithContentDescription("Réduire la carte").performClick()
        rule.onNodeWithText("Renvoyer vers Santé Connect").assertExists()
        rule.onNodeWithContentDescription("Choisir le fond de carte").performClick()
        rule.onNodeWithText("Aérien et routes").assertExists()
    }

    private fun deviceUi(link: LinkState) = DeviceUi(
        link, Prefs(parked = trace[3], parkedAt = moment), DeviceState(76, false, 0, true, false, 18, false, false),
        AlarmReport(false, 0, false, 0), alarmCode = listOf(false, true, false, false, true), hasSavedDevice = false,
    )

    @Test fun connexion() = shot("08-connexion", Tab.DEVICE) { DeviceScreen(deviceUi(LinkState.Off()), DeviceActions(), it) }

    @Test fun recherche() = shot("09-appareils", Tab.DEVICE) {
        DeviceScreen(deviceUi(LinkState.Searching(listOf(Found("A", "smarthalo", -50)))), DeviceActions(), it)
    }

    @Test fun motDePasse() = shot("10-mot-de-passe-nuit", Tab.DEVICE, dark = true) {
        DeviceScreen(deviceUi(LinkState.NeedPassword(true)), DeviceActions(), it)
    }

    @Test fun reglages() = shot("11-appareil", Tab.DEVICE) { DeviceScreen(deviceUi(ready), DeviceActions(), it) }

    @Test fun reglagesAlarme() = shot("12-alarme", Tab.DEVICE, scrollTo = tr("Retirer le mot de passe", "Remove the password")) {
        DeviceScreen(deviceUi(ready), DeviceActions(), it)
    }

    @Test fun tapotements() = shot("14-tapotements", Tab.DEVICE, scrollTo = tr("Ajouter un rythme", "Add a pattern")) {
        val prefs = Prefs(gestures = Gestures.DEFAULT + ("SSS" to TapAction.RING_DISPLAY) + ("LSL" to TapAction.STOP_GUIDE))
        DeviceScreen(deviceUi(ready).copy(prefs = prefs, lastTap = listOf(false, true)), DeviceActions(), it)
    }

    @Test fun reglagesBas() = shot("13-sante-nuit", Tab.DEVICE, dark = true, scrollTo = tr("Ce que l'application transmet", "What the app sends")) {
        DeviceScreen(deviceUi(ready), DeviceActions(), it)
    }
}

/** Les mêmes écrans sur un téléphone en anglais, pour relire la traduction et sa mise en page. */
@Config(sdk = [35], qualifiers = "en-rGB-w393dp-h851dp-440dpi", application = android.app.Application::class)
class CapturesAnglais : Captures()
