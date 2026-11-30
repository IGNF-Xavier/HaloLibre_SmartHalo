package org.halolibre.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.halolibre.core.AlarmMode
import org.halolibre.core.FrontMode
import org.halolibre.core.Gestures
import org.halolibre.core.MapStyle
import org.halolibre.core.Online
import org.halolibre.core.Place
import org.halolibre.core.Point
import org.halolibre.core.TapAction
import org.halolibre.core.Valhalla
import org.json.JSONArray
import org.json.JSONObject

/** Ce que l'anneau montre pendant une sortie, hors guidage. */
enum class RideDisplay { SPEED, GOAL, OFF }

data class Prefs(
    val deviceAddress: String? = null,
    val mapStyle: MapStyle = MapStyle.IGN_PLAN,
    val weightKg: Int = 0,
    val goalKm: Int = 0,
    val speedScaleKmh: Int = 35,
    val rideDisplay: RideDisplay = RideDisplay.SPEED,
    val autoLight: Boolean = true,
    val phoneAlerts: Boolean = false,
    val autoHealth: Boolean = false,
    val brightness: Int = 80,
    val frontMode: FrontMode = FrontMode.STEADY,
    val frontPower: Int = 100,
    val alarmMode: AlarmMode = AlarmMode.MANUAL,
    val alarmSensitive: Boolean = false,
    val touchSounds: Boolean = true,
    val parked: Point? = null,
    val parkedAt: Long = 0,
    val recent: List<Place> = emptyList(),
    val routeServer: String = Online.ROUTE_SERVER,
    val proposalServer: String = Valhalla.SERVER,
    /** Annonces parlées et vibrations pendant un guidage, écran éteint compris. */
    val voice: Boolean = true,
    val vibration: Boolean = true,
    val gestures: Map<String, TapAction> = Gestures.DEFAULT,
)

class SettingsStore(context: Context) {
    private val sp = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Prefs> get() = state
    val value: Prefs get() = state.value

    fun update(change: (Prefs) -> Prefs) {
        state.update(change)
        save(state.value)
    }

    private inline fun <reified E : Enum<E>> enum(key: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == sp.getString(key, null) } ?: default

    private fun load(): Prefs {
        val d = Prefs()
        return Prefs(
            deviceAddress = sp.getString("appareil", null),
            mapStyle = MapStyle.fromName(sp.getString("carte", null)),
            weightKg = sp.getInt("poids", d.weightKg),
            goalKm = sp.getInt("objectif", d.goalKm),
            speedScaleKmh = sp.getInt("echelle", d.speedScaleKmh),
            rideDisplay = enum("affichage", d.rideDisplay),
            autoLight = sp.getBoolean("eclairage_auto", d.autoLight),
            phoneAlerts = sp.getBoolean("alertes", d.phoneAlerts),
            autoHealth = sp.getBoolean("sante_auto", d.autoHealth),
            brightness = sp.getInt("luminosite", d.brightness),
            frontMode = enum("feu_mode", d.frontMode),
            frontPower = sp.getInt("feu_puissance", d.frontPower),
            alarmMode = enum("alarme_mode", d.alarmMode),
            alarmSensitive = sp.getBoolean("alarme_vive", d.alarmSensitive),
            touchSounds = sp.getBoolean("sons_tactiles", d.touchSounds),
            parked = sp.getString("gare", null)?.split(';')?.let { Point(it[0].toDouble(), it[1].toDouble()) },
            parkedAt = sp.getLong("gare_quand", 0),
            recent = readPlaces(sp.getString("recents", null)),
            routeServer = sp.getString("serveur_itineraire", null) ?: d.routeServer,
            proposalServer = sp.getString("serveur_variantes", null) ?: d.proposalServer,
            voice = sp.getBoolean("annonces", d.voice),
            vibration = sp.getBoolean("vibrations", d.vibration),
            gestures = Gestures.decode(sp.getString("tapotements", null)),
        )
    }

    private fun save(p: Prefs) = sp.edit()
        .putString("appareil", p.deviceAddress).putString("carte", p.mapStyle.name)
        .putInt("poids", p.weightKg).putInt("objectif", p.goalKm).putInt("echelle", p.speedScaleKmh)
        .putString("affichage", p.rideDisplay.name).putBoolean("eclairage_auto", p.autoLight)
        .putBoolean("alertes", p.phoneAlerts).putBoolean("sante_auto", p.autoHealth)
        .putInt("luminosite", p.brightness).putString("feu_mode", p.frontMode.name).putInt("feu_puissance", p.frontPower)
        .putString("alarme_mode", p.alarmMode.name).putBoolean("alarme_vive", p.alarmSensitive)
        .putBoolean("sons_tactiles", p.touchSounds)
        .putString("gare", p.parked?.let { "${it.lat};${it.lon}" }).putLong("gare_quand", p.parkedAt)
        .putString("recents", writePlaces(p.recent)).putString("serveur_itineraire", p.routeServer)
        .putString("serveur_variantes", p.proposalServer).putBoolean("annonces", p.voice).putBoolean("vibrations", p.vibration)
        .putString("tapotements", Gestures.encode(p.gestures))
        .apply()

    private fun readPlaces(json: String?): List<Place> = runCatching {
        val a = JSONArray(json ?: "[]")
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Place(o.getString("t"), Point(o.getDouble("a"), o.getDouble("o")), o.optString("d"))
        }
    }.getOrDefault(emptyList())

    private fun writePlaces(places: List<Place>) = JSONArray(
        places.map { JSONObject().put("t", it.title).put("d", it.detail).put("a", it.point.lat).put("o", it.point.lon) },
    ).toString()
}
