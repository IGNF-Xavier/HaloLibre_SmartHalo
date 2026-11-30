package org.halolibre.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.halolibre.app.R
import org.halolibre.app.ble.LinkState
import org.halolibre.app.data.RideDisplay
import org.halolibre.app.ride.GuideMode
import org.halolibre.app.ride.RideState
import org.halolibre.core.Guidance

data class RideUi(
    val link: LinkState,
    val battery: Int? = null,
    val ride: RideState = RideState(),
    val elapsedMs: Long = 0,
    val goalKm: Int = 0,
    val speedScaleKmh: Int = 35,
    val display: RideDisplay = RideDisplay.SPEED,
    val lightOn: Boolean = false,
)

data class RideActions(
    val connection: () -> Unit = {},
    val start: () -> Unit = {},
    val finish: () -> Unit = {},
    val destination: () -> Unit = {},
    val stopGuide: () -> Unit = {},
    val toggleLight: () -> Unit = {},
    val showClock: () -> Unit = {},
)

fun ringFor(ui: RideUi): Ring {
    val r = ui.ride
    val nav = r.nav
    return when {
        r.arrived -> Ring.Arrived
        r.rerouting || nav?.offRoute == true -> Ring.Lost
        r.guide?.mode == GuideMode.COMPASS && r.pointer != null -> Ring.Arrow(r.pointer, 0f, false)
        nav?.next != null && nav.toNext <= Guidance.APPROACH_METERS ->
            Ring.Arrow(nav.next!!.angle, (1 - nav.toNext / Guidance.APPROACH_METERS).toFloat(), true)
        nav != null -> Ring.Arrow(0, 0f, false)
        !r.active -> if (ui.link is LinkState.Ready) Ring.Ready else Ring.Off
        ui.display == RideDisplay.GOAL && ui.goalKm > 0 -> Ring.Gauge((r.stats.distance / (ui.goalKm * 1000.0)).toFloat())
        else -> Ring.Gauge((r.stats.speed * 3.6 / ui.speedScaleKmh).toFloat())
    }
}

@Composable
fun ConnectionChip(link: LinkState, battery: Int?, onClick: () -> Unit) {
    val signal = LocalSignal.current
    val (dot, text) = when (link) {
        is LinkState.Ready -> signal.turn to ("SmartHalo connecté" + (battery?.let { ", batterie $it %" } ?: ""))
        is LinkState.Connecting -> signal.warn to "${link.step}…"
        is LinkState.Searching -> signal.warn to "Recherche…"
        is LinkState.NeedPassword -> signal.warn to "Mot de passe demandé"
        is LinkState.Off -> MaterialTheme.colorScheme.outline to "SmartHalo non connecté. Toucher pour connecter"
    }
    Surface(onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Panneau de direction, sur le modèle de la signalisation routière. */
@Composable
private fun DirectionSign(ui: RideUi, onStop: () -> Unit) {
    val signal = LocalSignal.current
    val r = ui.ride
    val guide = r.guide ?: return
    val nav = r.nav
    val (big, line, angle) = when {
        r.arrived -> Triple("Arrivé", guide.route.name.ifBlank { "Destination atteinte" }, null)
        r.rerouting -> Triple("Recalcul", "Nouvel itinéraire en cours", null)
        nav?.offRoute == true -> Triple(Format.distance(nav.offRouteBy), "Vous êtes à l'écart du trajet", null)
        guide.mode == GuideMode.COMPASS -> Triple(
            if (r.position != null) Format.distance(org.halolibre.core.Geo.distance(r.position, guide.destination ?: guide.route.points.last())) else "…",
            "À vol d'oiseau, suivez la flèche", r.pointer,
        )
        nav?.next != null -> Triple(Format.distance(nav.toNext), nav.next!!.label, nav.next!!.angle)
        nav != null -> Triple(Format.distance(nav.remaining), "Continuez jusqu'à l'arrivée", 0)
        else -> Triple("GPS…", "En attente d'une position précise", null)
    }
    val attention = !r.arrived && (r.rerouting || nav?.offRoute == true)
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        color = if (attention) signal.alert else signal.sign,
        contentColor = if (attention) signal.onAlert else signal.onSign,
    ) {
        Row(Modifier.padding(start = 18.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (angle != null) {
                if (guide.mode == GuideMode.COMPASS) Glyph(R.drawable.ic_arrow, null, Modifier.size(52.dp).rotate(angle.toFloat()))
                else TurnArrow(angle, Modifier.size(60.dp))
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(big, style = numeral(48), maxLines = 1)
                Text(line, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (nav != null && !r.arrived) Text(
                    "Encore ${Format.distance(nav.remaining)}", style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconButton(onStop) { Glyph(R.drawable.ic_close, "Arrêter le guidage") }
        }
    }
}

@Composable
fun RideScreen(ui: RideUi, actions: RideActions, modifier: Modifier = Modifier) {
    var confirmFinish by remember { mutableStateOf(false) }
    val r = ui.ride
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < 640.dp
        // Rien ne défile : l'anneau prend la place restante et le bouton principal reste sous le pouce.
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!(compact && r.guide != null)) ConnectionChip(ui.link, ui.battery, actions.connection)
            if (r.guide != null) {
                Spacer(Modifier.height(10.dp))
                DirectionSign(ui, actions.stopGuide)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight, 360.dp)
                // La vitesse suit la taille de l'anneau, indépendamment de la taille de police du système.
                val speedSize = with(LocalDensity.current) { (side * 0.33f).toSp() }
                HaloDial(ringFor(ui), "Vitesse ${Format.speed(r.stats.speed)} kilomètres par heure", Modifier.size(side)) {
                    Text(Format.speed(r.stats.speed), style = numeral(100).copy(fontSize = speedSize, lineHeight = speedSize))
                    if (side > 170.dp) Text(
                        "km/h", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val size = if (compact) 30 else 38
                Figure("Distance", Format.km(r.stats.distance), "km", size = size)
                Figure("Durée", Format.duration(ui.elapsedMs), "", size = size)
                Figure("Moyenne", Format.average(r.stats.averageSpeed), "km/h", size = size)
            }
            if (ui.goalKm > 0 && !compact) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (r.stats.distance / (ui.goalKm * 1000.0)).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = LocalSignal.current.turn,
                    trackColor = LocalSignal.current.unlit, gapSize = 0.dp, drawStopIndicator = {},
                )
                Text(
                    "Objectif : ${Format.km(r.stats.distance)} sur ${ui.goalKm} km", Modifier.fillMaxWidth().padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (r.active && (r.accuracy == null || r.accuracy > 30)) Text(
                "Signal GPS faible : la distance n'avance pas encore.", Modifier.padding(top = 8.dp),
                color = LocalSignal.current.warn, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
            if (ui.link is LinkState.Ready && !(compact && r.guide != null)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuietButton(
                        if (ui.lightOn) "Éteindre le feu" else "Allumer le feu", actions.toggleLight,
                        Modifier.weight(1f), R.drawable.ic_light,
                    )
                    QuietButton("Voir l'heure", actions.showClock, Modifier.weight(1f), R.drawable.ic_clock)
                }
                Spacer(Modifier.height(10.dp))
            }
            if (r.active) {
                BigButton("Terminer la sortie", { confirmFinish = true }, icon = R.drawable.ic_stop, danger = true)
            } else {
                BigButton("Démarrer une sortie", actions.start, icon = R.drawable.ic_play)
                TextButton(actions.destination, Modifier.heightIn(min = 48.dp)) { Text("Choisir une destination") }
            }
        }
    }
    if (confirmFinish) Confirm(
        "Terminer la sortie ?",
        if (r.stats.distance < 50) "Moins de 50 m parcourus : la sortie ne sera pas conservée." else "Elle sera ajoutée à vos sorties.",
        "Terminer", onDismiss = { confirmFinish = false }, onConfirm = actions.finish,
    )
}
