package org.halolibre.app.ride

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.halolibre.app.data.RideDisplay
import org.halolibre.app.data.SettingsStore
import org.halolibre.core.Announcer
import org.halolibre.core.Gestures
import org.halolibre.core.Navigator
import org.halolibre.core.RideStats
import org.halolibre.core.Route
import org.halolibre.core.TapAction
import java.util.Calendar
import kotlin.math.sin

/**
 * Sortie simulée le long d'un trajet, pour découvrir le guidage sans bouger et sans SmartHalo.
 * Rien n'est enregistré et rien n'est envoyé à l'appareil. Le temps passe [PACE] fois plus vite.
 */
class DemoRide(
    val route: Route,
    private val settings: SettingsStore,
    private val cues: CueOutput,
    private val scope: CoroutineScope,
    /** Montrer aussi un appel et un message : seulement dans la version avec alertes. */
    private val alerts: Boolean,
    private val battery: () -> Int,
) {
    private val navigator = Navigator(route)
    private val announcer = Announcer()
    private var travelled = 0.0
    private var seconds = 0.0
    private var moving: Job? = null
    private var overlayJob: Job? = null
    private val shown = mutableSetOf<Double>()

    private val _state = MutableStateFlow(
        RideState(startedAt = 0, position = route.points.first(), accuracy = 5.0, guide = Guide(route)),
    )
    val state: StateFlow<RideState> = _state
    val elapsedMs get() = (seconds * 1000).toLong()

    fun start() {
        if (settings.value.voice) cues.prepare()
        moving = scope.launch {
            while (!_state.value.arrived) {
                delay(TICK_MS)
                advance(TICK_MS / 1000.0 * PACE)
            }
        }
    }

    fun stop() {
        moving?.cancel()
        overlayJob?.cancel()
        cues.silence()
    }

    /** Avance de [dt] secondes de trajet simulé. */
    internal fun advance(dt: Double) {
        if (_state.value.arrived) return
        seconds += dt
        // Une allure de ville qui varie un peu, autour de 17 km/h.
        val speed = 4.7 + 0.8 * sin(seconds / 11)
        travelled = minOf(route.length, travelled + speed * dt)
        val nav = navigator.update(route.pointAt(travelled), 5.0)
        announcer.on(nav, speed)?.let { cue ->
            if (settings.value.vibration) cue.buzz?.let(cues::vibrate)
            if (settings.value.voice) cues.speak(cue.speech)
        }
        _state.update {
            it.copy(
                stats = RideStats(travelled, elapsedMs, elapsedMs, speed, 5.5),
                position = route.pointAt(travelled), nav = nav, arrived = nav.arrived,
            )
        }
        val part = travelled / route.length
        episode(part, 0.30) { if (alerts) show(2.5, RingOverlay.Alert(call = true)) }
        episode(part, 0.55) { showClock() }
        episode(part, 0.78) { if (alerts) show(2.5, RingOverlay.Alert(call = false)) }
    }

    private fun episode(part: Double, at: Double, action: () -> Unit) {
        if (part >= at && shown.add(at)) action()
    }

    private fun show(duration: Double, overlay: RingOverlay) {
        overlayJob?.cancel()
        _state.update { it.copy(overlay = overlay) }
        overlayJob = scope.launch {
            delay((duration * 1000).toLong())
            _state.update { it.copy(overlay = null) }
        }
    }

    private fun showClock() {
        val c = Calendar.getInstance()
        show(4.0, RingOverlay.Clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)))
    }

    /** Les tapotements à l'écran ; comme en sortie réelle, le feu ne s'y commande pas. */
    fun onScreenTaps(taps: List<Boolean>): TapAction {
        val action = settings.value.gestures[Gestures.key(taps)]?.takeIf { it.onScreen } ?: TapAction.NONE
        val goal = settings.value.goalKm
        when (action) {
            TapAction.CLOCK -> showClock()
            TapAction.BATTERY -> show(4.0, RingOverlay.Battery(battery(), ofPhone = true))
            TapAction.GOAL ->
                if (goal > 0) show(4.5, RingOverlay.Goal((travelled / (goal * 1000.0)).toFloat().coerceIn(0f, 1f)))
                else show(4.0, RingOverlay.Battery(battery(), ofPhone = true))
            TapAction.RING_DISPLAY -> settings.update {
                it.copy(rideDisplay = RideDisplay.entries[(it.rideDisplay.ordinal + 1) % RideDisplay.entries.size])
            }
            else -> Unit
        }
        return action
    }

    companion object {
        const val PACE = 3.0
        private const val TICK_MS = 100L
    }
}
