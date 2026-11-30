package org.halolibre.app

import org.halolibre.core.tr
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import org.halolibre.core.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halolibre.app.ble.LinkState
import org.halolibre.core.Commands
import org.halolibre.core.Gestures
import org.halolibre.app.ble.HaloConnection
import org.halolibre.app.data.RideStore
import org.halolibre.app.data.RoutePlanner
import org.halolibre.app.data.RouteStore
import org.halolibre.app.data.SecretStore
import org.halolibre.app.data.SettingsStore
import org.halolibre.app.health.HealthExport
import org.halolibre.app.ride.RideController

/** Objets partagés entre l'écran, le service de sortie et l'écoute des notifications. */
class Graph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsStore(context)
    val secrets = SecretStore(context)
    val rides = RideStore(context)
    val routes = RouteStore(context)
    val health = HealthExport(context)
    val halo = HaloConnection(context, settings, secrets, scope)
    val planner = RoutePlanner(settings)
    val ride = RideController(context, halo, settings, rides, planner, scope)

    /** Sortie qui vient de se terminer, pour que l'écran l'affiche. */
    val finished = MutableSharedFlow<Long>(extraBufferCapacity = 4)

    /** Compte rendu d'une tâche faite en arrière-plan. */
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 4)

    init {
        ride.onFinished = { id ->
            finished.tryEmit(id)
            if (settings.value.autoHealth) scope.launch {
                runCatching {
                    health.send(id, withContext(Dispatchers.IO) { rides.load(id) }, settings.value.weightKg)
                    rides.markSent(id)
                }.onSuccess { notices.tryEmit(tr("Sortie envoyée à Santé Connect.", "Ride sent to Health Connect.")) }
                    .onFailure { notices.tryEmit(tr("Envoi à Santé Connect impossible. Réessayez depuis la sortie.", "Could not send to Health Connect. Try again from the ride.")) }
            }
        }
        // La luminosité de l'anneau n'est pas mémorisée par l'appareil : on la renvoie à chaque connexion.
        scope.launch {
            halo.state.map { it is LinkState.Ready }.distinctUntilChanged().filter { it }.collect {
                halo.show(Commands.brightness(settings.value.brightness))
                halo.show(Commands.touchSound(TOUCH_VOLUME, settings.value.touchSounds))
                // Réglage perdu à chaque déconnexion, donc renvoyé à chaque connexion.
                halo.show(Commands.tapLightTakeover(Gestures.takesOverLight(settings.value.gestures)))
            }
        }
        scope.launch {
            settings.flow.map { Gestures.takesOverLight(it.gestures) }.distinctUntilChanged().drop(1).collect {
                halo.show(Commands.tapLightTakeover(it))
            }
        }
    }

    companion object {
        const val TOUCH_VOLUME = 40
    }
}

class HaloApp : Application() {
    val graph by lazy { Graph(this) }

    override fun onCreate() {
        super.onCreate()
        Lang.use(resources.configuration.locales[0].language)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Lang.use(newConfig.locales[0].language)
    }
}

val Context.graph: Graph get() = (applicationContext as HaloApp).graph
