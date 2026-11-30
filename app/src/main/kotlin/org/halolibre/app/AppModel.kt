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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.halolibre.app.ble.LinkState
import org.halolibre.app.data.Http
import org.halolibre.app.data.SecretStore
import org.halolibre.app.health.HealthStatus
import org.halolibre.app.ride.Guide
import org.halolibre.app.ride.GuideMode
import org.halolibre.app.ui.FileKind
import org.halolibre.app.ui.Format
import org.halolibre.app.ui.HistoryUi
import org.halolibre.app.ui.MapUi
import org.halolibre.app.ui.Selection
import org.halolibre.core.AlarmMode
import org.halolibre.core.AlarmReport
import org.halolibre.core.Commands
import org.halolibre.core.Export
import org.halolibre.core.FrontMode
import org.halolibre.core.Gestures
import org.halolibre.core.TapAction
import org.halolibre.core.Gpx
import org.halolibre.core.HaloCrypto
import org.halolibre.core.HaloEvent
import org.halolibre.core.MapStyle
import org.halolibre.core.Note
import org.halolibre.core.Online
import org.halolibre.core.Place
import org.halolibre.core.Point
import org.halolibre.core.Route
import org.halolibre.core.Hsl
import org.halolibre.core.estimateKcal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class Tab { RIDE, MAP, HISTORY, DEVICE }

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
    private suspend fun currentPosition(): Point? {
        graph.ride.state.value.let { if (it.active && it.position != null) return it.position }
        if (!mayLocate()) return null
        val context = getApplication<Application>()
        val manager = context.getSystemService(LocationManager::class.java)
        for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
            if (!runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)) continue
            val found = withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine { continuation ->
                    val cancel = CancellationSignal()
                    continuation.invokeOnCancellation { cancel.cancel() }
                    LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) { l ->
                        continuation.resume(l?.let { Point(it.latitude, it.longitude) })
                    }
                }
            }
            if (found != null) { position = found; return found }
        }
        return position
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

    fun openSearch(open: Boolean) { map = map.copy(searchOpen = open) }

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

    fun pick(place: Place) {
        searchJob?.cancel()
        val recent = (listOf(place) + settings.value.recent.filter { it.point != place.point }).take(6)
        if (place.title != DROPPED_PIN && place.title != PARKED) settings.update { it.copy(recent = recent) }
        map = map.copy(
            searchOpen = false, query = "", results = emptyList(), searching = false, recent = settings.value.recent,
            selection = Selection(place.title, place.detail, place, loading = true),
        )
        computeRoute(place)
    }

    fun pickPoint(point: Point) =
        pick(Place(DROPPED_PIN, point, String.format(Format.locale, tr("%.5f ; %.5f", "%.5f, %.5f"), point.lat, point.lon)))

    fun showParked() {
        val at = settings.value.parked ?: return
        tab = Tab.MAP
        pick(Place(PARKED, at, tr("Dernier stationnement enregistré", "Last saved parking spot")))
    }

    private fun computeRoute(place: Place) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            val base = Selection(place.title, place.detail, place)
            val from = currentPosition()
            val result = if (from == null) {
                base.copy(problem = tr("Position de départ introuvable. Autorisez et activez la localisation.", "Starting position not found. Allow and turn on location."))
            } else try {
                val json = Http.get(Online.routeUrl(from, place.point, settings.value.routeServer))
                base.copy(route = Online.parseRoute(json, place.title))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                base.copy(problem = tr("Itinéraire impossible à calculer. Vérifiez la connexion, ou suivez la boussole.", "Could not compute a route. Check your connection, or follow the compass."))
            }
            map = map.copy(selection = result)
        }
    }

    fun retryRoute() {
        val place = map.selection?.place ?: return
        map = map.copy(selection = Selection(place.title, place.detail, place, loading = true))
        computeRoute(place)
    }

    fun clearSelection() { routeJob?.cancel(); map = map.copy(selection = null) }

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
                Guide(s.route ?: Route(listOf(position ?: target, target), name = s.title), mode, target)
            s.route != null -> Guide(s.route, mode, target)
            else -> null
        }
    }

    fun importGpx(uri: Uri) {
        routeJob?.cancel()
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
                    searchOpen = false,
                    selection = Selection(route.name.ifBlank { tr("Trajet importé", "Imported route") }, tr("Fichier GPX", "GPX file"), route = route),
                )
                tab = Tab.MAP
            }.onFailure { say(tr("Ce fichier n'a pas pu être lu. Choisissez un fichier GPX contenant une trace ou un itinéraire.", "This file could not be read. Choose a GPX file containing a track or a route.")) }
        }
    }

    private fun fileName(text: String) = text.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').take(50).ifEmpty { tr("trajet", "route") }

    fun routeFile(): ExportFile? {
        val route = map.selection?.route ?: return null
        return ExportFile("${fileName(map.selection!!.title)}.gpx", GPX_TYPE, Export.routeGpx(route))
    }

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
    }
}
