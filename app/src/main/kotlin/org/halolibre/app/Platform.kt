package org.halolibre.app

import org.halolibre.app.ride.GuideMode
import org.halolibre.app.ui.FileKind

/** Actions qui passent par l'activité Android. */
class Platform(
    val search: () -> Unit,
    val reconnect: () -> Unit,
    val start: () -> Unit,
    val guide: (GuideMode) -> Unit,
    val locate: () -> Unit,
    val allowLocation: () -> Unit,
    val importGpx: () -> Unit,
    val exportRoute: () -> Unit,
    val shareRide: (Long, FileKind) -> Unit,
    val strava: (Long) -> Unit,
    val sendHealth: (Long) -> Unit,
    val health: () -> Unit,
    val phoneAlerts: (Boolean) -> Unit,
    val privacy: () -> Unit,
    val fixMap: () -> Unit,
)
