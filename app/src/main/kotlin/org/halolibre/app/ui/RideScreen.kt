package org.halolibre.app.ui

import org.halolibre.core.tr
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
import org.halolibre.app.ride.RingOverlay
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
    val handlebar: () -> Unit = {},
    val demo: () -> Unit = {},
)

fun ringFor(ui: RideUi): Ring {
    val r = ui.ride
    val nav = r.nav
    when (val o = r.overlay) {
        is RingOverlay.Clock -> return Ring.Clock(o.hour, o.minute)
        is RingOverlay.Battery -> return Ring.Battery(o.percent)
        is RingOverlay.Goal -> return Ring.Goal(o.fraction)
        is RingOverlay.GoalReached -> return Ring.Celebration
        is RingOverlay.Alert -> return Ring.Alert(o.call)
        null -> Unit
    }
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
        is LinkState.Ready -> signal.turn to (tr("SmartHalo connecté", "SmartHalo connected") + (battery?.let { tr(", batterie $it %", ", battery $it %") } ?: ""))
        is LinkState.Connecting -> signal.warn to "${link.step}…"
        is LinkState.Searching -> signal.warn to tr("Recherche…", "Searching…")
        is LinkState.NeedPassword -> signal.warn to tr("Mot de passe demandé", "Password required")
        is LinkState.Off -> MaterialTheme.colorScheme.outline to tr("SmartHalo non connecté. Toucher pour connecter", "SmartHalo not connected. Touch to connect")
    }
    Surface(onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** La consigne du moment : une grande valeur, une phrase et, s'il y a lieu, la direction. */
data class Direction(val big: String, val line: String, val angle: Int?)

fun directionOf(r: RideState): Direction? {
    val guide = r.guide ?: return null
    val nav = r.nav
    val (big, line, angle) = when {
        r.arrived -> Triple(tr("Arrivé", "Arrived"), guide.route.name.ifBlank { tr("Destination atteinte", "Destination reached") }, null)
        r.rerouting -> Triple(tr("Recalcul", "Rerouting"), tr("Nouvel itinéraire en cours", "Finding a new route"), null)
        nav?.offRoute == true -> Triple(Format.distance(nav.offRouteBy), tr("Vous êtes à l'écart du trajet", "You are off the route"), null)
        guide.mode == GuideMode.COMPASS -> Triple(
            if (r.position != null) Format.distance(org.halolibre.core.Geo.distance(r.position, guide.destination ?: guide.route.points.last())) else "…",
            tr("À vol d'oiseau, suivez la flèche", "As the crow flies, follow the arrow"), r.pointer,
        )
        nav?.next != null -> Triple(Format.distance(nav.toNext), nav.next!!.label, nav.next!!.angle)
        nav != null -> Triple(Format.distance(nav.remaining), tr("Continuez jusqu'à l'arrivée", "Carry on to your destination"), 0)
        else -> Triple("GPS…", tr("En attente d'une position précise", "Waiting for an accurate position"), null)
    }
    return Direction(big, line, angle)
}

/** Panneau de direction, sur le modèle de la signalisation routière. */
@Composable
private fun DirectionSign(ui: RideUi, onStop: () -> Unit) {
    val signal = LocalSignal.current
    val r = ui.ride
    val guide = r.guide ?: return
    val nav = r.nav
    val (big, line, angle) = directionOf(r) ?: return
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
                    tr("Encore ${Format.distance(nav.remaining)}", "${Format.distance(nav.remaining)} to go"), style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconButton(onStop) { Glyph(R.drawable.ic_close, tr("Arrêter le guidage", "Stop guidance")) }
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
                val ring = ringFor(ui)
                HaloDial(ring, tr("Vitesse ${Format.speed(r.stats.speed)} kilomètres par heure", "Speed ${Format.speed(r.stats.speed)} kilometres per hour"), Modifier.size(side), ringPhase(ring)) {
                    Text(Format.speed(r.stats.speed), style = numeral(100).copy(fontSize = speedSize, lineHeight = speedSize))
                    if (side > 170.dp) Text(
                        "km/h", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val size = if (compact) 30 else 38
                Figure("Distance", Format.km(r.stats.distance), "km", size = size)
                Figure(tr("Durée", "Time"), Format.duration(ui.elapsedMs), "", size = size)
                Figure(tr("Moyenne", "Average"), Format.average(r.stats.averageSpeed), "km/h", size = size)
            }
            if (ui.goalKm > 0 && !compact) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (r.stats.distance / (ui.goalKm * 1000.0)).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = LocalSignal.current.turn,
                    trackColor = LocalSignal.current.unlit, gapSize = 0.dp, drawStopIndicator = {},
                )
                Text(
                    tr("Objectif : ${Format.km(r.stats.distance)} sur ${ui.goalKm} km", "Goal: ${Format.km(r.stats.distance)} of ${ui.goalKm} km"), Modifier.fillMaxWidth().padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (r.active && (r.accuracy == null || r.accuracy > 30)) Text(
                tr("Signal GPS faible : la distance n'avance pas encore.", "Weak GPS signal: distance is not counting yet."), Modifier.padding(top = 8.dp),
                color = LocalSignal.current.warn, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
            if (ui.link is LinkState.Ready && !(compact && r.guide != null)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuietButton(
                        if (ui.lightOn) tr("Éteindre le feu", "Light off") else tr("Allumer le feu", "Light on"), actions.toggleLight,
                        Modifier.weight(1f), R.drawable.ic_light,
                    )
                    QuietButton(tr("Voir l'heure", "Show time"), actions.showClock, Modifier.weight(1f), R.drawable.ic_clock)
                }
                Spacer(Modifier.height(10.dp))
            }
            if (r.active) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    QuietButton(tr("Mode guidon", "Handlebar mode"), actions.handlebar, Modifier.weight(1f).heightIn(min = 60.dp), R.drawable.ic_ring)
                    BigButton(tr("Terminer", "End ride"), { confirmFinish = true }, Modifier.weight(1f), icon = R.drawable.ic_stop, danger = true)
                }
            } else {
                BigButton(tr("Démarrer une sortie", "Start a ride"), actions.start, icon = R.drawable.ic_play)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(actions.destination, Modifier.heightIn(min = 48.dp)) { Text(tr("Choisir une destination", "Choose a destination")) }
                    TextButton(actions.demo, Modifier.heightIn(min = 48.dp)) { Text(tr("Démo du guidon", "Handlebar demo")) }
                }
            }
        }
    }
    if (confirmFinish) Confirm(
        tr("Terminer la sortie ?", "End this ride?"),
        if (r.stats.distance < 50) tr("Moins de 50 m parcourus : la sortie ne sera pas conservée.", "Less than 50 m covered: the ride will not be kept.") else tr("Elle sera ajoutée à vos sorties.", "It will be added to your rides."),
        tr("Terminer", "End"), onDismiss = { confirmFinish = false }, onConfirm = actions.finish,
    )
}
