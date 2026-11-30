package org.halolibre.app.ride

import android.content.Context
import android.os.BatteryManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.halolibre.app.ble.HaloConnection
import org.halolibre.app.data.RoutePlanner
import org.halolibre.app.data.RideDisplay
import org.halolibre.app.data.RideStore
import org.halolibre.app.data.SettingsStore
import org.halolibre.core.Announcer
import org.halolibre.core.Commands
import org.halolibre.core.Cue
import org.halolibre.core.Fix
import org.halolibre.core.FrontMode
import org.halolibre.core.Geo
import org.halolibre.core.Gestures
import org.halolibre.core.Guidance
import org.halolibre.core.HaloEvent
import org.halolibre.core.Hsl
import org.halolibre.core.NavUpdate
import org.halolibre.core.Navigator
import org.halolibre.core.Note
import org.halolibre.core.Point
import org.halolibre.core.RideRecorder
import org.halolibre.core.RideStats
import org.halolibre.core.Route
import org.halolibre.core.RouteKind
import org.halolibre.core.Sun
import org.halolibre.core.TapAction
import org.halolibre.core.followedBy
import java.util.Calendar

enum class GuideMode {
    /** Virage par virage le long de l'itinéraire. */
    TURNS,
    /** Une flèche pointe en permanence vers la destination. */
    COMPASS,
}

data class Guide(
    val route: Route,
    val mode: GuideMode = GuideMode.TURNS,
    /** Connue pour un itinéraire calculé ici : permet de recalculer. Absente pour un fichier GPX. */
    val destination: Point? = null,
    /** Trajet préparé à rejoindre : [route] commence alors par l'approche jusqu'à son départ. */
    val tail: Route? = null,
    /** Variante choisie : un recalcul garde les mêmes préférences. */
    val kind: RouteKind? = null,
)

data class RideState(
    val startedAt: Long? = null,
    val stats: RideStats = RideStats(),
    val position: Point? = null,
    val accuracy: Double? = null,
    val guide: Guide? = null,
    val nav: NavUpdate? = null,
    /** Direction relative de la destination en mode boussole, en degrés. */
    val pointer: Int? = null,
    val rerouting: Boolean = false,
    val arrived: Boolean = false,
    val overlay: RingOverlay? = null,
) {
    val active get() = startedAt != null
}

/** Cœur d'une sortie : reçoit les positions, enregistre, guide et pilote l'anneau. */
class RideController(
    private val context: Context,
    private val halo: HaloConnection,
    private val settings: SettingsStore,
    private val rides: RideStore,
    private val planner: RoutePlanner,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(RideState())
    val state: StateFlow<RideState> = _state

    private var recorder = RideRecorder()
    private var navigator: Navigator? = null
    private var heading: Double? = null
    private var lastReroute = 0L
    private var lastSent: ByteArray? = null
    private var lastSentAt = 0L
    private var overlayUntil = 0L
    private var goalCelebrated = false
    private var lightByUs = false
    private var lightDecided = false
    private var jobs = mutableListOf<Job>()
    var onFinished: (Long) -> Unit = {}
    /** Voix et vibreur ; remplacés dans les tests. */
    internal var cues: CueOutput = PhoneCues(context)
    private var announcer = Announcer()

    init {
        // Les tapotements agissent dès que le SmartHalo est connecté, en sortie ou non.
        scope.launch { halo.events.collect { if (it is HaloEvent.Touch) onTouch(it.taps) } }
    }

    fun start(guide: Guide? = null) {
        if (_state.value.active) { if (guide != null) setGuide(guide); return }
        recorder = RideRecorder()
        goalCelebrated = false
        lightByUs = false
        lightDecided = false
        lastSent = null
        _state.update { RideState(startedAt = System.currentTimeMillis(), position = it.position) }
        setGuide(guide)
        RideService.start(context)
        jobs += scope.launch { while (isActive) { halo.refreshState(); delay(60_000) } }
        jobs += scope.launch { while (isActive) { halo.reconnect(); delay(20_000) } }
    }

    fun setGuide(guide: Guide?) {
        navigator = guide?.takeIf { it.mode == GuideMode.TURNS }?.let { Navigator(it.route) }
        announcer = Announcer()
        if (guide != null && settings.value.voice) cues.prepare()
        lastSent = null
        _state.update { it.copy(guide = guide, nav = null, pointer = null, arrived = false, rerouting = false) }
    }

    private fun deliver(cue: Cue?) {
        if (cue == null) return
        if (settings.value.vibration) cue.buzz?.let(cues::vibrate)
        if (settings.value.voice && cue.speech.isNotEmpty()) cues.speak(cue.speech)
    }

    val voiceMissing get() = cues.voiceMissing

    fun stopGuide() {
        cues.silence()
        setGuide(null)
        scope.launch { halo.show(Commands.navOff()); halo.show(Commands.pointerOff()) }
    }

    fun finish() {
        val id = _state.value.startedAt ?: return
        jobs.forEach { it.cancel() }
        jobs.clear()
        RideService.stop(context)
        val turnLightOff = lightByUs
        scope.launch {
            halo.show(Commands.navOff())
            halo.show(Commands.pointerOff())
            halo.show(Commands.speedometerOff())
            halo.show(Commands.ledsOff())
            if (turnLightOff) halo.show(Commands.frontLight(false))
        }
        navigator = null
        val worthKeeping = recorder.stats.distance >= 50
        if (!worthKeeping) rides.delete(id)
        else _state.value.position?.let { at ->
            settings.update { it.copy(parked = at, parkedAt = System.currentTimeMillis()) }
        }
        // Une annonce en cours (l'arrivée, par exemple) se termine ; rien d'autre ne suivra.
        _state.update { RideState(position = it.position) }
        if (worthKeeping) onFinished(id)
    }

    fun onFix(fix: Fix, bearing: Double?) {
        val id = _state.value.startedAt ?: return
        if (fix.accuracy <= RideRecorder.MAX_ACCURACY) rides.append(id, fix)
        recorder.add(fix)
        if (bearing != null && (fix.speed ?: 0.0) > 1.5) heading = bearing
        val guide = _state.value.guide
        var nav: NavUpdate? = null
        var pointer: Int? = null
        var arrived = _state.value.arrived
        if (guide != null && fix.accuracy <= 50) {
            if (guide.mode == GuideMode.TURNS) {
                nav = navigator?.update(fix.point, fix.accuracy)
                if (nav?.arrived == true) arrived = true
            } else {
                val target = guide.destination ?: guide.route.points.last()
                pointer = Geo.normalize(Geo.bearing(fix.point, target) - (heading ?: 0.0)).toInt()
                if (Geo.distance(fix.point, target) < 30) arrived = true
            }
        }
        val firstArrival = arrived && !_state.value.arrived
        when {
            nav != null -> deliver(announcer.on(nav, fix.speed ?: recorder.stats.speed))
            firstArrival -> deliver(Announcer.arrived())
        }
        _state.update {
            it.copy(
                stats = recorder.stats, position = fix.point, accuracy = fix.accuracy,
                nav = nav ?: it.nav, pointer = pointer, arrived = arrived,
            )
        }
        if (nav?.offRoute == true) reroute(fix.point)
        autoLight(fix)
        celebrateGoal()
        refreshRing(nav, pointer)
    }

    private fun reroute(from: Point) {
        val guide = _state.value.guide ?: return
        // Tant que l'approche n'est pas finie, on vise toujours le départ du trajet préparé.
        val joinAt = guide.route.joinAt ?: 0.0
        val tail = guide.tail?.takeIf { (_state.value.nav?.distanceAlong ?: 0.0) < joinAt - 30 }
        val target = tail?.points?.first() ?: guide.destination ?: return
        val now = System.currentTimeMillis()
        if (_state.value.rerouting || now - lastReroute < 20_000) return
        lastReroute = now
        _state.update { it.copy(rerouting = true) }
        scope.launch {
            val route = try {
                val found = planner.plan(from, target, guide.kind, guide.route.name).route
                if (tail != null) found.followedBy(tail) else found
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (_state.value.guide === guide) {
                if (route != null) {
                    setGuide(guide.copy(route = route, tail = tail))
                    deliver(Announcer.rerouted())
                } else _state.update { it.copy(rerouting = false) }
            }
        }
    }

    private fun refreshRing(nav: NavUpdate?, pointer: Int?) {
        val now = System.currentTimeMillis()
        if (now < overlayUntil) return
        val p = settings.value
        val s = _state.value
        val message = when {
            s.guide != null && pointer != null -> Commands.pointer(Hsl.BLUE, (pointer + 360) % 360)
            s.guide != null && nav != null -> Guidance.command(nav)
            s.guide != null -> return
            p.rideDisplay == RideDisplay.SPEED ->
                Commands.speedometer((recorder.stats.speed * 3.6 / p.speedScaleKmh * 100).toInt())
            p.rideDisplay == RideDisplay.GOAL && p.goalKm > 0 -> goalRing()
            else -> return
        }
        // On évite de répéter le même message, tout en le rafraîchissant après une reconnexion.
        if (lastSent.contentEquals(message) && now - lastSentAt < 10_000) return
        if (now - lastSentAt < 700) return
        lastSent = message
        lastSentAt = now
        scope.launch { if (!halo.show(message)) lastSent = null }
    }

    private fun goalRing(): ByteArray {
        val percent = (recorder.stats.distance / (settings.value.goalKm * 1000.0) * 100).toInt().coerceIn(0, 100)
        return Commands.progress(Hsl.PURPLE, Hsl.GREEN, 2000, percent)
    }

    private fun celebrateGoal() {
        val goal = settings.value.goalKm
        if (goalCelebrated || goal <= 0 || recorder.stats.distance < goal * 1000) return
        goalCelebrated = true
        overlay(4000, RingOverlay.GoalReached()) {
            halo.show(Commands.notification(Hsl.GREEN, Hsl.PURPLE, 200, 400, 200, 100, 3))
            halo.show(Commands.playSound(40, listOf(Note(784, 120), Note(988, 120), Note(1319, 250))))
        }
    }

    /** Montre autre chose quelques secondes, puis revient à l'affichage de la sortie. */
    private fun overlay(ms: Long, shown: RingOverlay, block: suspend () -> Unit) {
        overlayUntil = System.currentTimeMillis() + ms
        mirror(ms, shown)
        scope.launch {
            halo.show(Commands.navOff())
            halo.show(Commands.pointerOff())
            halo.show(Commands.speedometerOff())
            block()
            delay(ms)
            halo.show(Commands.clockOff())
            halo.show(Commands.progressOff())
            lastSent = null
        }
    }

    /** Reproduit à l'écran ce que l'anneau montre, le même temps que lui. */
    private fun mirror(ms: Long, shown: RingOverlay) {
        _state.update { it.copy(overlay = shown) }
        scope.launch {
            delay(ms)
            _state.update { if (it.overlay === shown) it.copy(overlay = null) else it }
        }
    }

    /** Exécute l'action associée au rythme reçu. */
    fun onTouch(taps: List<Boolean>) = perform(Gestures.resolve(settings.value.gestures, Gestures.key(taps)))

    /**
     * Les mêmes rythmes tapés sur l'écran du mode guidon. Contrairement au capteur du SmartHalo, l'écran
     * n'a rien fait de lui-même : l'action attribuée est donc exécutée par l'application. Les actions
     * du feu sont ignorées : on ne le commande pas depuis l'écran.
     */
    fun onScreenTaps(taps: List<Boolean>): TapAction {
        val action = settings.value.gestures[Gestures.key(taps)]?.takeIf { it.onScreen } ?: TapAction.NONE
        perform(action)
        return action
    }

    private fun batteryShown(): RingOverlay.Battery {
        val device = if (halo.ready) halo.device.value?.battery else null
        if (device != null) return RingOverlay.Battery(device, ofPhone = false)
        return RingOverlay.Battery(phoneBattery(context), ofPhone = true)
    }

    private fun goalFraction() = (recorder.stats.distance / (settings.value.goalKm * 1000.0)).toFloat().coerceIn(0f, 1f)

    private fun perform(action: TapAction) {
        when (action) {
            TapAction.NONE -> Unit
            TapAction.CLOCK -> showClock()
            TapAction.GOAL ->
                if (settings.value.goalKm > 0) overlay(4500, RingOverlay.Goal(goalFraction())) { halo.show(goalRing()) }
                else perform(TapAction.BATTERY)
            TapAction.BATTERY -> overlay(4000, batteryShown()) { halo.show(Commands.showBattery()) }
            TapAction.LIGHT -> scope.launch {
                halo.refreshState()
                val on = halo.device.value?.frontEnabled ?: return@launch
                halo.show(Commands.frontLight(!on))
                halo.refreshState()
            }
            TapAction.LIGHT_MODE -> {
                val next = FrontMode.entries[(settings.value.frontMode.ordinal + 1) % FrontMode.entries.size]
                settings.update { it.copy(frontMode = next) }
                scope.launch { halo.show(Commands.frontSettings(next, settings.value.frontPower)) }
            }
            TapAction.RING_DISPLAY -> {
                val next = RideDisplay.entries[(settings.value.rideDisplay.ordinal + 1) % RideDisplay.entries.size]
                settings.update { it.copy(rideDisplay = next) }
                lastSent = null
                scope.launch { halo.show(Commands.speedometerOff()); halo.show(Commands.progressOff()) }
            }
            TapAction.STOP_GUIDE -> if (_state.value.guide != null) {
                stopGuide()
                acknowledge()
            }
            TapAction.END_RIDE -> if (_state.value.active) {
                finish()
                acknowledge()
            }
        }
    }

    /** Un son confirme les actions que l'anneau ne montre pas. */
    private fun acknowledge() {
        if (!settings.value.touchSounds) return
        scope.launch { halo.show(Commands.playSound(40, listOf(Note(988, 90), Note(659, 160)))) }
    }

    /** L'heure sur l'anneau, en sortie ou non. */
    fun showClock() {
        val c = Calendar.getInstance()
        val message = Commands.clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
        val shown = RingOverlay.Clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
        if (_state.value.active) overlay(4500, shown) { halo.show(message) }
        else {
            mirror(4500, shown)
            scope.launch { halo.show(message) }
        }
    }

    private fun autoLight(fix: Fix) {
        if (!settings.value.autoLight || lightDecided || !halo.ready) return
        if (!Sun.isDark(fix.time, fix.lat, fix.lon)) return
        lightDecided = true
        scope.launch { if (halo.show(Commands.frontLight(true))) lightByUs = true else lightDecided = false }
    }

    /** Appel ou message reçu pendant la sortie. */
    fun phoneAlert(call: Boolean) {
        if (!_state.value.active) return
        val color = if (call) Hsl.BLUE else Hsl.PURPLE
        overlay(2500, RingOverlay.Alert(call)) { halo.show(Commands.notification(color, Hsl.WHITE, 150, 300, 150, 150, if (call) 3 else 2)) }
    }
}

/** Niveau de la batterie du téléphone, de 0 à 100. */
fun phoneBattery(context: Context): Int =
    context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
