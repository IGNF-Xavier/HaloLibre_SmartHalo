package org.halolibre.app

import org.halolibre.core.tr
import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import android.os.CancellationSignal
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.halolibre.app.ble.LinkState
import org.halolibre.app.data.Http
import org.halolibre.app.ride.DemoRide
import org.halolibre.app.ride.phoneBattery
import org.halolibre.app.data.SecretStore
import org.halolibre.app.health.HealthStatus
import org.halolibre.app.ride.Guide
import org.halolibre.app.ride.GuideMode
import org.halolibre.app.ui.Endpoint
import org.halolibre.app.ui.FileKind
import org.halolibre.app.ui.Format
import org.halolibre.app.ui.HistoryUi
import org.halolibre.app.ui.LaunchChoice
import org.halolibre.app.ui.LaunchOption
import org.halolibre.app.ui.MapUi
import org.halolibre.app.ui.RouteOption
import org.halolibre.app.ui.Selection
import org.halolibre.core.AlarmMode
import org.halolibre.core.AlarmReport
import org.halolibre.core.Commands
import org.halolibre.core.Demo
import org.halolibre.core.PlannedRoute
import org.halolibre.core.RouteKind
import org.halolibre.core.sameTrackAs
import org.halolibre.core.withElevation
import org.halolibre.core.Export
import org.halolibre.core.FrontMode
import org.halolibre.core.Geo
import org.halolibre.core.Gestures
import org.halolibre.core.TapAction
import org.halolibre.core.Gpx
import org.halolibre.core.HaloCrypto
import org.halolibre.core.HaloEvent
import org.halolibre.core.Launch
import org.halolibre.core.followedBy
import org.halolibre.core.MapStyle
import org.halolibre.core.Note
import org.halolibre.core.Online
import org.halolibre.core.Place
import org.halolibre.core.Point
import org.halolibre.core.Route
import org.halolibre.core.SavedRoute
import org.halolibre.core.Hsl
import org.halolibre.core.estimateKcal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class Tab { RIDE, MAP, HISTORY, DEVICE }

/** Une position et sa précision en mètres. */
data class Located(val point: Point, val accuracy: Double)

/** Un fichier prêt à être enregistré ou partagé. */
data class ExportFile(val name: String, val type: String, val content: String)

/** État de l'écran et actions ; les objets durables sont dans [Graph]. */
class AppModel(app: Application) : AndroidViewModel(app) {
    val graph = (app as HaloApp).graph
    private val halo = graph.halo
    private val settings = graph.settings

    var tab by mutableStateOf(Tab.RIDE)
    var map by mutableStateOf(MapUi(style = settings.value.mapStyle, recent = settings.value.recent))
        private set
    var history by mutableStateOf(HistoryUi())
        private set
    var alarm by mutableStateOf<AlarmReport?>(null)
        private set
    /** Dernier rythme reçu du SmartHalo, pour vérifier que les tapotements arrivent bien. */
    var lastTap by mutableStateOf<List<Boolean>?>(null)
        private set
    var alarmCode by mutableStateOf(readAlarmCode())
        private set
    var position by mutableStateOf<Point?>(null)
        private set
    var recenter by mutableIntStateOf(0)
        private set
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set
    var healthStatus by mutableStateOf(HealthStatus.UNSUPPORTED)
        private set
    var healthAllowed by mutableStateOf(false)
        private set
    var alertsAllowed by mutableStateOf(false)
        private set

    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private var searchJob: Job? = null
    private var routeJob: Job? = null
    private var launchJob: Job? = null

    /** Guidage prêt : l'activité le démarre dès qu'elle est à l'écran (Android l'exige pour le GPS). */
    val readyGuide = MutableStateFlow<Guide?>(null)

    private val planner = graph.planner

    /** Mode guidon : l'écran plein qui reproduit l'anneau. */
    var handlebar by mutableStateOf(false)
        private set
    /** Sortie simulée affichée par le mode guidon, ou null pour la sortie réelle. */
    var demo by mutableStateOf<DemoRide?>(null)
        private set

    /** Position de départ ; remplacée dans les tests. */
    internal var locateForLaunch: suspend () -> Located? = ::launchPosition

    init {
        viewModelScope.launch { graph.notices.collect { say(it); loadHistory() } }
        viewModelScope.launch {
            graph.finished.collect { id ->
                loadHistory()
                openRide(id)
                tab = Tab.HISTORY
            }
        }
        viewModelScope.launch {
            halo.state.collect { if (it is LinkState.Ready) refreshDevice() else alarm = null }
        }
        viewModelScope.launch {
            halo.events.collect {
                if (it is HaloEvent.Touch) lastTap = it.taps
                else if (it !is HaloEvent.Movement) refreshDevice()
            }
        }
        viewModelScope.launch {
            while (isActive) { now = System.currentTimeMillis(); delay(1000) }
        }
        refreshAccess()
        loadHistory()
        loadRoutes()
    }

    private fun say(text: String) { messages.tryEmit(text) }

    /** Les autorisations peuvent changer dans les réglages Android : à relire au retour dans l'application. */
    fun refreshAccess() {
        val context = getApplication<Application>()
        alertsAllowed = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
        healthStatus = graph.health.status()
        viewModelScope.launch {
            healthAllowed = runCatching { graph.health.canWrite() }.getOrDefault(false)
            history = history.copy(health = healthStatus)
        }
        locate(move = false)
    }

    // ---- SmartHalo ----

    private fun refreshDevice() {
        viewModelScope.launch {
            halo.refreshState()
            if (halo.ready) runCatching { halo.client.alarmReport() }.onSuccess { alarm = it }
        }
    }

    /** Commande demandée par un bouton : un échec doit se voir. */
    private fun command(done: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            if (!halo.ready) { say(tr("Connectez d'abord le SmartHalo.", "Connect the SmartHalo first.")); return@launch }
            runCatching { block() }
                .onSuccess { done?.let(::say); refreshDevice() }
                .onFailure { say(tr("Le SmartHalo n'a pas accepté la commande. Réessayez près de l'appareil.", "The SmartHalo did not accept the command. Try again close to the device.")) }
        }
    }

    fun toggleLight(on: Boolean) = command { halo.client.call(Commands.frontLight(on)) }
    fun showClock() = graph.ride.showClock()

    fun assignTap(key: String, action: TapAction) =
        settings.update { it.copy(gestures = Gestures.assign(it.gestures, key, action)) }

    fun resetTaps() = settings.update { it.copy(gestures = Gestures.DEFAULT) }

    fun frontSettings(mode: FrontMode, power: Int) {
        settings.update { it.copy(frontMode = mode, frontPower = power) }
        if (halo.ready) command { halo.client.call(Commands.frontSettings(mode, power)) }
    }

    fun brightness(percent: Int) {
        settings.update { it.copy(brightness = percent) }
        if (halo.ready) command { halo.client.call(Commands.brightness(percent)) }
    }

    fun armAlarm(armed: Boolean) = command(if (armed) tr("Alarme armée.", "Alarm armed.") else tr("Alarme désarmée.", "Alarm disarmed.")) { halo.client.alarmArm(armed) }

    private fun readAlarmCode() = graph.secrets.get(SecretStore.ALARM_CODE)?.takeIf { it.size == 5 }?.map { it.toInt() == 1 }

    /** L'appareil remplace le code à chaque réglage : on renvoie toujours le code choisi. */
    fun saveAlarm(mode: AlarmMode, quick: Boolean, code: List<Boolean>?) = command(tr("Alarme enregistrée.", "Alarm saved.")) {
        halo.client.alarmConfigure(code, mode, quick)
        graph.secrets.put(SecretStore.ALARM_CODE, code?.let { c -> ByteArray(c.size) { if (c[it]) 1 else 0 } })
        alarmCode = code
        settings.update { it.copy(alarmMode = mode, alarmSensitive = quick) }
    }

    fun findBike() = command {
        halo.client.call(Commands.notification(Hsl.RED, Hsl.WHITE, 100, 300, 100, 100, 8))
        halo.client.call(Commands.playSound(100, listOf(Note(1568, 180), Note(1047, 180)), repeat = 5))
    }

    fun rename(name: String) = command(tr("Nom enregistré.", "Name saved.")) { halo.client.call(Commands.setName(name)) }

    fun touchSounds(on: Boolean) {
        settings.update { it.copy(touchSounds = on) }
        if (halo.ready) command { halo.client.call(Commands.touchSound(Graph.TOUCH_VOLUME, on)) }
    }

    fun calibrate() = command(tr("Calibrage lancé : faites tourner le vélo sur lui-même.", "Calibration started: turn the bike around on itself.")) {
        halo.client.call(Commands.calibrateCompass())
    }

    fun travel(on: Boolean) = command { halo.client.call(Commands.travelMode(on)) }

    fun powerOff() {
        viewModelScope.launch {
            runCatching { halo.client.call(Commands.shutdown()) }
            halo.disconnect()
        }
    }

    fun testRing() = command { halo.client.call(Commands.logo()) }

    fun setPassword(text: String) = command(tr("Mot de passe enregistré.", "Password saved.")) {
        val bytes = HaloCrypto.passwordBytes(text)
        halo.client.setPassword(bytes)
        graph.secrets.put(SecretStore.PASSWORD, bytes)
    }

    fun removePassword() = command(tr("Mot de passe retiré.", "Password removed.")) {
        halo.client.setPassword(ByteArray(0))
        graph.secrets.put(SecretStore.PASSWORD, null)
        graph.secrets.put(SecretStore.ALARM_CODE, null)
        alarmCode = null
        settings.update { it.copy(alarmMode = AlarmMode.MANUAL, alarmSensitive = false) }
    }

    fun resetForgottenPassword() {
        viewModelScope.launch {
            runCatching { halo.resetForgottenPassword() }
                .onSuccess { say(tr("Mot de passe effacé. Redémarrez complètement le SmartHalo, puis reconnectez-vous.", "Password erased. Fully restart the SmartHalo, then reconnect.")) }
                .onFailure { say(tr("Effacement impossible. Reconnectez-vous et réessayez sans attendre.", "Could not erase it. Reconnect and try again right away.")) }
            halo.disconnect()
        }
    }

    // ---- Position, recherche et itinéraire ----

    private fun mayLocate() = ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private suspend fun read(provider: String, timeoutMs: Long): Located? {
        val context = getApplication<Application>()
        val manager = context.getSystemService(LocationManager::class.java)
        if (!runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { continuation ->
                val cancel = CancellationSignal()
                continuation.invokeOnCancellation { cancel.cancel() }
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) { l ->
                    continuation.resume(l?.let { Located(Point(it.latitude, it.longitude), if (it.hasAccuracy()) it.accuracy.toDouble() else 50.0) })
                }
            }
        }
    }

    private suspend fun currentPosition(): Point? {
        graph.ride.state.value.let { if (it.active && it.position != null) return it.position }
        if (!mayLocate()) return null
        for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
            val found = read(provider, 12_000)?.point
            if (found != null) { position = found; return found }
        }
        return position
    }

    /** Au lancement, la précision compte : le GPS d'abord, et jamais une position ancienne. */
    private suspend fun launchPosition(): Located? {
        graph.ride.state.value.let {
            if (it.active && it.position != null) return Located(it.position, it.accuracy ?: 50.0)
        }
        if (!mayLocate()) return null
        val found = read(LocationManager.GPS_PROVIDER, 8_000) ?: read(LocationManager.NETWORK_PROVIDER, 5_000)
        if (found != null) position = found.point
        return found
    }

    fun locate(move: Boolean = true) {
        viewModelScope.launch {
            val at = currentPosition()
            if (move) {
                if (at == null) say(tr("Position introuvable. Activez la localisation du téléphone.", "Position not found. Turn on location on your phone.")) else recenter++
            }
        }
    }

    /** Précision d'environ 1 km, suffisante pour classer les résultats d'une recherche. */
    private fun coarse(p: Point?) = p?.let { Point((it.lat * 100).roundToInt() / 100.0, (it.lon * 100).roundToInt() / 100.0) }

    fun openSearch(open: Boolean) {
        if (open) { map = map.copy(searchOpen = true, tapFor = null); return }
        searchJob?.cancel()
        map = map.copy(
            searchOpen = false, searchFor = Endpoint.DESTINATION, planning = false,
            query = "", results = emptyList(), searching = false, searchNote = null,
            // Un départ choisi sans arrivée est abandonné : il ne doit pas resservir à l'insu de l'utilisateur.
            origin = map.origin.takeIf { map.selection != null },
        )
    }

    private fun emptySearch(ui: MapUi) = ui.copy(query = "", results = emptyList(), searching = false, searchNote = null)

    /** Nouveau trajet entre deux points : le départ d'abord, puis l'arrivée. */
    fun plan() {
        cancelRoute()
        map = emptySearch(map).copy(
            selection = null, origin = null, searchOpen = true, searchFor = Endpoint.ORIGIN, planning = true, tapFor = null,
        )
    }

    fun editEndpoint(end: Endpoint) {
        cancelLaunch()
        searchJob?.cancel()
        map = emptySearch(map).copy(searchOpen = true, searchFor = end, planning = false, tapFor = null)
    }

    fun chooseOnMap() {
        searchJob?.cancel()
        map = emptySearch(map).copy(searchOpen = false, tapFor = map.searchFor)
    }

    fun cancelTap() {
        map = map.copy(
            tapFor = null, searchFor = Endpoint.DESTINATION, planning = false,
            origin = map.origin.takeIf { map.selection != null },
        )
    }

    fun useMyPosition() = setOrigin(null)

    /** Aller et retour : l'arrivée devient le départ. */
    fun swap() {
        val destination = map.selection?.place ?: return
        val origin = map.origin
        if (origin != null) { route(destination, origin); return }
        cancelLaunch()
        viewModelScope.launch {
            val here = currentPosition()
            if (map.selection?.place != destination) return@launch
            if (here == null) say(tr("Position introuvable. Activez la localisation du téléphone.", "Position not found. Turn on location on your phone."))
            else route(destination, Place(MY_SPOT, here, coordinates(here)))
        }
    }

    private fun route(origin: Place?, destination: Place) {
        cancelLaunch()
        searchJob?.cancel()
        map = emptySearch(map).copy(
            origin = origin, searchOpen = false, searchFor = Endpoint.DESTINATION, planning = false, tapFor = null,
            recent = settings.value.recent,
            selection = Selection(destination.title, destination.detail, destination, loading = true),
        )
        computeRoute(destination)
    }

    fun query(text: String) {
        searchJob?.cancel()
        map = map.copy(query = text, searchNote = null, searching = false)
        if (text.trim().length < 3) { map = map.copy(results = emptyList()); return }
        searchJob = viewModelScope.launch {
            delay(300)
            map = map.copy(searching = true)
            map = try {
                val found = Online.parseCompletion(Http.get(Online.completionUrl(text, coarse(position))))
                map.copy(
                    results = found, searching = false,
                    searchNote = if (found.isEmpty()) tr("Aucun résultat en France.", "No results in France.") else null,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                map.copy(results = emptyList(), searching = false, searchNote = tr("Recherche impossible. Vérifiez la connexion Internet.", "Search failed. Check your Internet connection."))
            }
        }
    }

    fun worldSearch() {
        val text = map.query.trim()
        if (text.length < 3) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            map = map.copy(searching = true, searchNote = null)
            map = try {
                val found = Online.parsePlaces(Http.get(Online.searchUrl(text, coarse(position))))
                map.copy(
                    results = found, searching = false,
                    searchNote = if (found.isEmpty()) tr("Aucun résultat. Précisez la ville ou le pays.", "No results. Add the city or country.")
                    else tr("Résultats © contributeurs OpenStreetMap", "Results © OpenStreetMap contributors"),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                map.copy(searching = false, searchNote = tr("Recherche impossible. Vérifiez la connexion Internet.", "Search failed. Check your Internet connection."))
            }
        }
    }

    private fun remember(place: Place) {
        if (place.title == DROPPED_PIN || place.title == PARKED || place.title == MY_SPOT || place.title == SAVED_START) return
        val recent = (listOf(place) + settings.value.recent.filter { it.point != place.point }).take(6)
        settings.update { it.copy(recent = recent) }
        map = map.copy(recent = recent)
    }

    /** Un lieu choisi dans la liste : départ ou arrivée selon le champ en cours de saisie. */
    fun pick(place: Place) {
        if (map.searchOpen && map.searchFor == Endpoint.ORIGIN) setOrigin(place) else setDestination(place)
    }

    private fun setOrigin(place: Place?) {
        place?.let(::remember)
        val destination = map.selection?.place
        if (destination != null) { route(place, destination); return }
        searchJob?.cancel()
        // Pas encore d'arrivée : on la demande dans la foulée.
        map = emptySearch(map).copy(
            origin = place, searchOpen = true, searchFor = Endpoint.DESTINATION, planning = true, tapFor = null,
        )
    }

    private fun setDestination(place: Place) {
        remember(place)
        route(map.origin, place)
    }

    private fun coordinates(point: Point) = String.format(Format.locale, tr("%.5f ; %.5f", "%.5f, %.5f"), point.lat, point.lon)

    /** Appui long sur la carte. */
    fun pickPoint(point: Point) {
        val place = Place(DROPPED_PIN, point, coordinates(point))
        if (map.tapFor == Endpoint.ORIGIN) setOrigin(place) else setDestination(place)
    }

    fun showParked() {
        val at = settings.value.parked ?: return
        tab = Tab.MAP
        route(null, Place(PARKED, at, tr("Dernier stationnement enregistré", "Last saved parking spot")))
    }

    private fun computeRoute(place: Place) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            val base = Selection(place.title, place.detail, place)
            val from = map.origin?.point ?: currentPosition()
            if (from == null) {
                map = map.copy(selection = base.copy(problem = tr("Position de départ introuvable. Activez la localisation, ou choisissez un autre départ.", "Starting position not found. Turn on location, or choose another start.")))
            } else propose(base, from, place)
        }
    }

    /**
     * Les variantes arrivent l'une après l'autre : la première est utilisable aussitôt. Le serveur public
     * admet une requête par seconde.
     */
    private suspend fun propose(base: Selection, from: Point, place: Place) {
        val first = try {
            planner.plan(from, place.point, RouteKind.BALANCED, place.title)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            map = map.copy(selection = base.copy(problem = tr("Itinéraire impossible à calculer. Vérifiez la connexion, ou suivez la boussole.", "Could not compute a route. Check your connection, or follow the compass.")))
            return
        }
        if (first.kind == null) {
            map = map.copy(
                selection = base.copy(
                    route = first.route, profileLoading = true,
                    note = tr("Les variantes ne répondent pas : un seul itinéraire.", "Route options are not answering: single route only."),
                ),
            )
            val profile = planner.profile(first.route, first)
            updateSelection { it.copy(profile = profile, profileLoading = false) }
            keepProfile()
            return
        }
        val options = listOf(RouteOption(listOf(RouteKind.BALANCED), first.route, first.seconds))
        map = map.copy(selection = base.copy(options = options, comparing = true).showing(0))
        addProfile(first)
        for (kind in RouteKind.entries - RouteKind.BALANCED) {
            val found = try {
                planner.variant(from, place.point, kind, place.title)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                continue
            }
            val same = map.selection?.options?.indexOfFirst { it.route.sameTrackAs(found.route) } ?: -1
            if (same >= 0) updateOption(same) { it.copy(kinds = it.kinds + kind) }
            else {
                updateSelection { it.copy(options = it.options + RouteOption(listOf(kind), found.route, found.seconds)) }
                addProfile(found)
            }
        }
        updateSelection { it.copy(comparing = false) }
    }

    private fun updateSelection(change: (Selection) -> Selection) {
        map.selection?.let { map = map.copy(selection = change(it)) }
    }

    private fun updateOption(index: Int, change: (RouteOption) -> RouteOption) = updateSelection { s ->
        val options = s.options.mapIndexed { i, o -> if (i == index) change(o) else o }
        s.copy(options = options).showing(s.chosen)
    }

    private suspend fun addProfile(planned: PlannedRoute) {
        val profile = planner.profile(planned.route, planned)
        val index = map.selection?.options?.indexOfFirst { it.route === planned.route } ?: -1
        if (index < 0) return
        updateOption(index) { it.copy(profile = profile, profileLoading = false) }
        keepProfile()
    }

    /** Un trajet enregistré avant l'arrivée de son profil le reçoit ensuite. */
    private fun keepProfile() {
        val saved = map.saved.mapNotNull { route ->
            if (route.profile != null) return@mapNotNull null
            val selection = map.selection ?: return@mapNotNull null
            val profile = selection.options.firstOrNull { it.savedId == route.id }?.profile
                ?: selection.profile.takeIf { selection.savedId == route.id }
            profile?.let { route.copy(profile = it) }
        }
        for (updated in saved) if (write(updated)) {
            map = map.copy(saved = map.saved.map { if (it.id == updated.id) updated else it })
        }
    }

    /** Affiche une autre variante. */
    fun choose(index: Int) {
        val selection = map.selection ?: return
        if (index == selection.chosen || index !in selection.options.indices) return
        cancelLaunch()
        map = map.copy(selection = selection.showing(index))
    }

    /** Profil d'un trajet qui n'en a pas encore : fichier importé ou trajet ancien. */
    private fun loadProfile(route: Route) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            val profile = planner.profile(route)
            if (map.selection?.route !== route) return@launch
            updateSelection { it.copy(profile = profile, profileLoading = false) }
            keepProfile()
        }
    }

    fun retryRoute() {
        val place = map.selection?.place ?: return
        map = map.copy(selection = Selection(place.title, place.detail, place, loading = true))
        computeRoute(place)
    }

    private fun cancelLaunch() {
        launchJob?.cancel()
        readyGuide.value = null
        map = map.copy(launching = false, choice = null)
    }

    private fun cancelRoute() { routeJob?.cancel(); cancelLaunch() }

    fun clearSelection() {
        cancelRoute()
        map = map.copy(selection = null, origin = null, searchFor = Endpoint.DESTINATION, planning = false, tapFor = null)
    }

    // ---- Lancement du guidage ----

    private fun ready(guide: Guide) {
        map = map.copy(launching = false, choice = null)
        readyGuide.value = guide
    }

    /**
     * Un trajet préparé à l'avance ne commence pas forcément là où l'on se trouve : on regarde la
     * position avant de lancer le guidage.
     */
    fun startGuidance(mode: GuideMode) {
        if (mode == GuideMode.COMPASS) { guideFor(mode)?.let(::ready); return }
        val selection = map.selection ?: return
        val planned = selection.route ?: return
        if (map.launching) return
        map = map.copy(launching = true, choice = null)
        launchJob = viewModelScope.launch {
            val asIs = Guide(planned, GuideMode.TURNS, selection.place?.point, kind = selection.kind)
            val here = locateForLaunch()
            when {
                here == null -> {
                    say(tr("Position pas encore connue : le guidage suit le trajet affiché.", "Position not known yet: guidance follows the route shown."))
                    ready(asIs)
                }
                Launch.onRoute(planned, here.point, here.accuracy) -> ready(asIs)
                // Le départ était « Ma position » et l'on s'est déplacé : le trajet repart d'ici.
                selection.place != null && map.origin == null -> try {
                    val fresh = planner.plan(here.point, selection.place.point, selection.kind, planned.name).route
                    ready(Guide(fresh, GuideMode.TURNS, selection.place.point, kind = selection.kind))
                    say(tr("Itinéraire recalculé depuis votre position.", "Route recalculated from your position."))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    say(tr("Recalcul impossible : le guidage suit le trajet affiché.", "Could not recalculate: guidance follows the route shown."))
                    ready(asIs)
                }
                else -> map = map.copy(
                    launching = false,
                    choice = LaunchChoice(
                        toStart = Geo.distance(here.point, planned.points.first()), position = here.point,
                        imported = selection.place == null,
                        direct = selection.place != null || Geo.distance(here.point, planned.points.last()) > 100,
                    ),
                )
            }
        }
    }

    fun launchWith(option: LaunchOption) {
        val choice = map.choice ?: return
        val selection = map.selection ?: return
        val planned = selection.route ?: return
        val kind = selection.kind
        if (option == LaunchOption.AS_IS) { ready(Guide(planned, GuideMode.TURNS, selection.place?.point, kind = kind)); return }
        map = map.copy(launching = true, choice = null)
        launchJob = viewModelScope.launch {
            try {
                ready(
                    if (option == LaunchOption.FROM_HERE) {
                        val end = selection.place?.point ?: planned.points.last()
                        Guide(planner.plan(choice.position, end, kind, planned.name).route, GuideMode.TURNS, end, kind = kind)
                    } else {
                        val approach = planner.plan(choice.position, planned.points.first(), kind, planned.name).route
                        Guide(approach.followedBy(planned), GuideMode.TURNS, selection.place?.point, tail = planned, kind = kind)
                    },
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                say(tr("Calcul impossible. Vérifiez la connexion Internet.", "Could not compute the route. Check your Internet connection."))
                map = map.copy(launching = false, choice = choice)
            }
        }
    }

    fun dismissChoice() { map = map.copy(choice = null) }

    fun begin(guide: Guide) {
        readyGuide.value = null
        closeHandlebar()
        graph.ride.start(guide)
        clearSelection()
        tab = Tab.RIDE
    }

    fun mapStyle(style: MapStyle) {
        settings.update { it.copy(mapStyle = style) }
        map = map.copy(style = style)
    }

    /** Construit le guidage pour la destination affichée ; null si rien n'est prêt. */
    fun guideFor(mode: GuideMode): Guide? {
        val s = map.selection ?: return null
        val target = s.place?.point
        return when {
            mode == GuideMode.COMPASS && target != null ->
                Guide(s.route ?: Route(listOf(position ?: target, target), name = s.title), mode, target, kind = s.kind)
            s.route != null -> Guide(s.route, mode, target, kind = s.kind)
            else -> null
        }
    }

    fun importGpx(uri: Uri) {
        cancelRoute()
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                        // Lecture bornée : au-delà de la limite, le fichier est refusé.
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(65536)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            require(out.size() <= 20_000_000)
                        }
                        Gpx.parse(out.toByteArray())
                    }
                }
            }.onSuccess { route ->
                map = map.copy(
                    searchOpen = false, origin = null, searchFor = Endpoint.DESTINATION, planning = false, tapFor = null,
                    selection = Selection(
                        route.name.ifBlank { tr("Trajet importé", "Imported route") }, tr("Fichier GPX", "GPX file"),
                        route = route, profileLoading = true,
                    ),
                )
                tab = Tab.MAP
                loadProfile(route)
            }.onFailure { say(tr("Ce fichier n'a pas pu être lu. Choisissez un fichier GPX contenant une trace ou un itinéraire.", "This file could not be read. Choose a GPX file containing a track or a route.")) }
        }
    }

    private fun fileName(text: String) = text.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').take(50).ifEmpty { tr("trajet", "route") }

    fun routeFile(): ExportFile? {
        val route = map.selection?.route ?: return null
        val selection = map.selection!!
        val title = selection.savedTitle ?: selection.title
        val named = Route(route.points, route.maneuvers, title)
        val complete = selection.profile?.let { named.withElevation(it) } ?: named
        return ExportFile("${fileName(title)}.gpx", GPX_TYPE, Export.routeGpx(complete))
    }

    // ---- Trajets enregistrés ----

    private fun loadRoutes() {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { graph.routes.all() }
            map = map.copy(saved = saved)
        }
    }

    /** Enregistre le trajet affiché ; sans titre saisi, il porte le nom de la destination. */
    fun saveRoute(typed: String) {
        val selection = map.selection ?: return
        val route = selection.route ?: return
        if (selection.savedId != null) { renameRoute(selection.savedId, typed); return }
        val title = SavedRoute.title(typed, selection.title)
        // « Ma position » change à chaque fois : on garde le point d'où le tracé a été calculé.
        val origin = selection.place?.let { map.origin ?: Place(SAVED_START, route.points.first(), coordinates(route.points.first())) }
        val saved = SavedRoute(freeId(), title, route, origin, selection.place, selection.kind, selection.profile)
        if (write(saved)) {
            map = map.copy(saved = listOf(saved) + map.saved)
            markSaved(saved.id, title)
            say(tr("Trajet enregistré. Il est sous « Mes trajets ».", "Route saved. Find it under “My routes”."))
        }
    }

    /** Note sur l'itinéraire affiché (et sa variante) qu'il est enregistré sous ce titre. */
    private fun markSaved(id: Long, title: String) = updateSelection { s ->
        val options = s.options.mapIndexed { i, o -> if (i == s.chosen) o.copy(savedId = id, savedTitle = title) else o }
        s.copy(options = options, savedId = id, savedTitle = title)
    }

    private fun freeId(): Long = maxOf(System.currentTimeMillis(), (map.saved.maxOfOrNull { it.id } ?: 0) + 1)

    private fun write(route: SavedRoute): Boolean = runCatching { graph.routes.save(route) }
        .onFailure { say(tr("Enregistrement impossible. Libérez de la place sur le téléphone.", "Could not save. Free up space on your phone.")) }
        .isSuccess

    fun renameRoute(id: Long, typed: String) {
        val old = map.saved.firstOrNull { it.id == id } ?: return
        val renamed = old.copy(title = SavedRoute.title(typed, old.destination?.title ?: old.title))
        if (!write(renamed)) return
        val selection = map.selection?.let { s ->
            val options = s.options.map { if (it.savedId == id) it.copy(savedTitle = renamed.title) else it }
            if (s.savedId != id) s.copy(options = options)
            else s.copy(options = options, savedTitle = renamed.title, title = if (s.place == null) renamed.title else s.title)
        }
        map = map.copy(saved = map.saved.map { if (it.id == id) renamed else it }, selection = selection)
    }

    fun deleteRoute(id: Long) {
        graph.routes.delete(id)
        // Le trajet reste affiché s'il est ouvert : il redevient simplement non enregistré.
        val selection = map.selection?.let { s ->
            val options = s.options.map { if (it.savedId == id) it.copy(savedId = null, savedTitle = null) else it }
            if (s.savedId == id) s.copy(options = options, savedId = null, savedTitle = null) else s.copy(options = options)
        }
        map = map.copy(saved = map.saved.filter { it.id != id }, selection = selection)
    }

    fun openRoute(saved: SavedRoute) {
        cancelRoute()
        searchJob?.cancel()
        val place = saved.destination
        map = emptySearch(map).copy(
            searchOpen = false, searchFor = Endpoint.DESTINATION, planning = false, tapFor = null, origin = saved.origin,
            selection = Selection(
                place?.title ?: saved.title, place?.detail ?: tr("Trace GPX", "GPX track"), place, saved.route,
                savedId = saved.id, savedTitle = saved.title, kind = saved.kind,
                profile = saved.profile, profileLoading = saved.profile == null,
            ),
        )
        tab = Tab.MAP
        if (saved.profile == null) loadProfile(saved.route)
    }

    // ---- Mode guidon ----

    fun openHandlebar() { handlebar = true }

    /** Démonstration : le long du trajet affiché sur la carte, à défaut d'un parcours d'exemple. */
    fun openDemo() {
        if (graph.ride.state.value.active) return
        demo?.stop()
        val route = map.selection?.route ?: Demo.route()
        demo = DemoRide(
            route, settings, graph.ride.cues, viewModelScope, BuildConfig.PHONE_ALERTS,
        ) { phoneBattery(getApplication()) }.also { it.start() }
        handlebar = true
    }

    fun closeHandlebar() {
        handlebar = false
        demo?.stop()
        demo = null
    }

    fun voice(on: Boolean) {
        settings.update { it.copy(voice = on) }
        if (!on) graph.ride.cues.silence()
    }

    fun vibration(on: Boolean) = settings.update { it.copy(vibration = on) }

    // ---- Sorties ----

    fun loadHistory() {
        viewModelScope.launch {
            val current = graph.ride.state.value.startedAt
            val rides = withContext(Dispatchers.IO) { graph.rides.all().filter { it.id != current } }
            history = history.copy(rides = rides, health = healthStatus, weightKg = settings.value.weightKg)
        }
    }

    fun openRide(id: Long?) {
        history = history.copy(open = id, weightKg = settings.value.weightKg, track = emptyList())
        if (id == null) return
        viewModelScope.launch {
            // La liste ne garde qu'un tracé simplifié : la carte a besoin de tous les points.
            val track = withContext(Dispatchers.IO) {
                runCatching { graph.rides.load(id).samples.map { it.fix.point } }.getOrDefault(emptyList())
            }
            if (history.open == id) history = history.copy(track = track)
        }
    }

    fun deleteRide(id: Long) {
        graph.rides.delete(id)
        history = history.copy(open = null)
        loadHistory()
    }

    fun sendHealth(id: Long) {
        if (history.sending) return
        viewModelScope.launch {
            history = history.copy(sending = true)
            runCatching {
                graph.health.send(id, withContext(Dispatchers.IO) { graph.rides.load(id) }, settings.value.weightKg)
                graph.rides.markSent(id)
            }.onSuccess { say(tr("Sortie envoyée à Santé Connect.", "Ride sent to Health Connect.")) }
                .onFailure { say(tr("Envoi impossible. Vérifiez les autorisations de Santé Connect.", "Could not send. Check Health Connect permissions.")) }
            history = history.copy(sending = false)
            loadHistory()
        }
    }

    suspend fun rideFile(id: Long, kind: FileKind): ExportFile = withContext(Dispatchers.IO) {
        val ride = graph.rides.load(id)
        val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(Date(id))
        when (kind) {
            FileKind.GPX -> ExportFile(tr("sortie-$stamp.gpx", "ride-$stamp.gpx"), GPX_TYPE, Export.gpx(ride.samples))
            FileKind.TCX -> ExportFile(
                tr("sortie-$stamp.tcx", "ride-$stamp.tcx"), "application/vnd.garmin.tcx+xml",
                Export.tcx(ride.samples, ride.stats, estimateKcal(ride.stats, settings.value.weightKg.toDouble())?.toInt() ?: 0),
            )
        }
    }

    companion object {
        const val GPX_TYPE = "application/gpx+xml"
        private val DROPPED_PIN get() = tr("Point choisi sur la carte", "Point picked on the map")
        private val PARKED get() = tr("Votre vélo", "Your bike")
        private val MY_SPOT get() = tr("Ma position de départ", "My starting spot")
        private val SAVED_START get() = tr("Départ enregistré", "Saved start")
    }
}
