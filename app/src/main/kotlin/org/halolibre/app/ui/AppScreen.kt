package org.halolibre.app.ui

import org.halolibre.core.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halolibre.app.AppModel
import org.halolibre.app.Platform
import org.halolibre.app.R
import org.halolibre.app.Tab
import org.halolibre.app.map.HaloMap
import org.halolibre.app.map.MapContent

private fun tabs() = listOf(
    Triple(Tab.RIDE, tr("Rouler", "Ride"), R.drawable.ic_ring),
    Triple(Tab.MAP, tr("Carte", "Map"), R.drawable.ic_map),
    Triple(Tab.HISTORY, tr("Sorties", "Rides"), R.drawable.ic_history),
    Triple(Tab.DEVICE, "SmartHalo", R.drawable.ic_tune),
)

/** Cadre commun : barre d'onglets et messages. Réutilisé par les captures d'écran. */
@Composable
fun AppFrame(tab: Tab, onTab: (Tab) -> Unit, snackbar: SnackbarHostState, content: @Composable (Modifier) -> Unit) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                tabs().forEach { (value, label, icon) ->
                    NavigationBarItem(
                        selected = tab == value, onClick = { onTab(value) },
                        icon = { Glyph(icon, null) }, label = { Text(label, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding -> content(Modifier.padding(padding)) }
}

@Composable
fun AppScreen(model: AppModel, platform: Platform) {
    val graph = model.graph
    val link by graph.halo.state.collectAsStateWithLifecycle()
    val device by graph.halo.device.collectAsStateWithLifecycle()
    val ride by graph.ride.state.collectAsStateWithLifecycle()
    val prefs by graph.settings.flow.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { model.messages.collect { snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long) } }

    val rideUi = RideUi(
        link = link, battery = device?.battery, ride = ride,
        elapsedMs = ride.startedAt?.let { maxOf(0, model.now - it) } ?: 0,
        goalKm = prefs.goalKm, speedScaleKmh = prefs.speedScaleKmh, display = prefs.rideDisplay,
        lightOn = device?.frontEnabled == true,
    )
    if (model.handlebar) {
        // La sortie terminée (bouton de la notification, tapotement…) referme le mode guidon.
        LaunchedEffect(ride.active, model.demo) { if (model.demo == null && !ride.active) model.closeHandlebar() }
        BackHandler { model.closeHandlebar() }
        HandlebarHost(model, rideUi)
        return
    }

    // Pendant une sortie, l'écran « Rouler » reste allumé.
    val view = LocalView.current
    val keepOn = ride.active && model.tab == Tab.RIDE
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    BackHandler(model.tab != Tab.RIDE) { model.tab = Tab.RIDE }
    BackHandler(model.tab == Tab.HISTORY && model.history.open != null) { model.openRide(null) }
    BackHandler(model.tab == Tab.MAP && model.map.selection != null) { model.clearSelection() }
    BackHandler(model.tab == Tab.MAP && model.map.searchOpen) { model.openSearch(false) }
    BackHandler(model.tab == Tab.MAP && model.map.tapFor != null) { model.cancelTap() }

    AppFrame(model.tab, { model.tab = it; if (it == Tab.HISTORY) model.loadHistory() }, snackbar) { modifier ->
        when (model.tab) {
            Tab.RIDE -> RideScreen(
                rideUi,
                RideActions(
                    handlebar = model::openHandlebar, demo = model::openDemo,
                    connection = { model.tab = Tab.DEVICE },
                    start = platform.start,
                    finish = graph.ride::finish,
                    destination = { model.tab = Tab.MAP },
                    stopGuide = graph.ride::stopGuide,
                    toggleLight = { model.toggleLight(device?.frontEnabled != true) },
                    showClock = model::showClock,
                ),
                modifier,
            )
            Tab.MAP -> MapScreen(
                model.map,
                MapActions(
                    query = model::query, openSearch = model::openSearch, worldSearch = model::worldSearch,
                    pick = model::pick, clear = model::clearSelection,
                    // Avec un départ choisi, la localisation n'est pas nécessaire pour réessayer.
                    retry = { if (model.map.origin != null) model.retryRoute() else platform.allowLocation() },
                    plan = model::plan, edit = model::editEndpoint, myPosition = model::useMyPosition,
                    chooseOnMap = model::chooseOnMap, cancelTap = model::cancelTap, swap = model::swap,
                    launch = model::launchWith, dismissChoice = model::dismissChoice,
                    save = model::saveRoute, openSaved = model::openRoute,
                    renameSaved = model::renameRoute, deleteSaved = model::deleteRoute, choose = model::choose,
                    guide = platform.guide, export = platform.exportRoute, importGpx = platform.importGpx,
                    style = model::mapStyle, locate = platform.locate, fixMap = platform.fixMap,
                ),
                modifier,
            ) { mapModifier, margins ->
                val selection = model.map.selection
                val route = selection?.route ?: ride.guide?.route
                HaloMap(
                    MapContent(
                        style = model.map.style, route = route?.points ?: emptyList(),
                        destination = model.map.selection?.place?.point ?: route?.points?.last(),
                        position = ride.position ?: model.position, recenter = model.recenter,
                        origin = model.map.origin?.point
                            ?: model.map.selection?.takeIf { it.place == null }?.route?.points?.first(),
                        margins = margins,
                        others = selection?.options?.filterIndexed { i, _ -> i != selection.chosen }?.map { it.route.points }.orEmpty(),
                    ),
                    model::pickPoint, mapModifier,
                )
            }
            Tab.HISTORY -> HistoryScreen(
                model.history.copy(style = model.map.style),
                HistoryActions(
                    open = model::openRide, sendHealth = platform.sendHealth, share = platform.shareRide,
                    strava = platform.strava, delete = model::deleteRide, style = model::mapStyle,
                ),
                modifier,
            ) { content, onLoaded, mapModifier -> HaloMap(content, {}, mapModifier, onLoaded) }
            Tab.DEVICE -> DeviceScreen(
                DeviceUi(
                    link = link, prefs = prefs, device = device, alarm = model.alarm, alarmCode = model.alarmCode,
                    hasSavedDevice = prefs.deviceAddress != null, health = model.healthStatus,
                    healthAllowed = model.healthAllowed, alertsAllowed = model.alertsAllowed, rideActive = ride.active,
                    lastTap = model.lastTap,
                ),
                DeviceActions(
                    search = platform.search, reconnect = platform.reconnect, connect = graph.halo::connect,
                    disconnect = graph.halo::disconnect, password = graph.halo::submitPassword,
                    resetForgotten = model::resetForgottenPassword, setPassword = model::setPassword,
                    removePassword = model::removePassword, frontLight = model::toggleLight,
                    frontSettings = model::frontSettings, brightness = model::brightness,
                    prefs = graph.settings::update, armAlarm = model::armAlarm, saveAlarm = model::saveAlarm,
                    findBike = model::findBike, showParked = model::showParked, rename = model::rename,
                    touchSounds = model::touchSounds, calibrate = model::calibrate, travel = model::travel,
                    powerOff = model::powerOff, testRing = model::testRing, health = platform.health,
                    phoneAlerts = platform.phoneAlerts, privacy = platform.privacy,
                    assignTap = model::assignTap, resetTaps = model::resetTaps,
                ),
                modifier,
            )
        }
    }
}
