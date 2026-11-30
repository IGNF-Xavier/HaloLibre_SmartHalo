package org.halolibre.app.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.halolibre.app.R
import org.halolibre.app.ride.GuideMode
import org.halolibre.app.ride.RingOverlay
import org.halolibre.core.TapAction
import org.halolibre.core.TapCollector
import org.halolibre.core.tr

data class HandlebarUi(
    val ride: RideUi,
    /** Sortie simulée : rien n'est enregistré ni envoyé à l'appareil. */
    val demo: Boolean = false,
    val clock: String = "",
    val phoneBattery: Int = 0,
    val voice: Boolean = true,
    val vibration: Boolean = true,
    val voiceMissing: Boolean = false,
)

data class HandlebarActions(
    val close: () -> Unit = {},
    val voice: (Boolean) -> Unit = {},
    val vibration: (Boolean) -> Unit = {},
    /** Un rythme tapé sur l'écran ; renvoie l'action exécutée. */
    val taps: (List<Boolean>) -> TapAction = { TapAction.NONE },
)

private fun symbols(taps: List<Boolean>) = taps.joinToString("  ") { if (it) "▬" else "●" }

/**
 * Mode guidon : fond noir, grand anneau fidèle aux couleurs du SmartHalo, consigne lisible d'un coup
 * d'œil. L'écran entier, sous la barre du haut, reconnaît les mêmes tapotements que l'appareil.
 */
@Composable
fun HandlebarScreen(ui: HandlebarUi, actions: HandlebarActions, modifier: Modifier = Modifier) {
    HaloTheme(dark = true) {
        Surface(modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                TopBar(ui, actions)
                if (ui.demo) Text(
                    tr("Démonstration en accéléré (×3) : rien n'est enregistré.", "Demo at 3× speed: nothing is recorded."),
                    Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium, color = LocalSignal.current.warn,
                )
                if (ui.voiceMissing && ui.voice) Text(
                    tr("Voix indisponible : vérifiez la synthèse vocale dans les réglages Android.", "Voice unavailable: check text-to-speech in Android settings."),
                    Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium, color = LocalSignal.current.warn,
                )
                TapSurface(actions, Modifier.weight(1f).fillMaxWidth()) { feedback ->
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            val side = min(this@BoxWithConstraints.maxHeight, this@BoxWithConstraints.maxWidth * 0.52f)
                            Dial(ui.ride, side)
                            Column(
                                Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp),
                                verticalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                Instruction(ui.ride, large = false)
                                Totals(ui.ride)
                                Hint(feedback)
                            }
                        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Dial(ui.ride, min(maxWidth, maxHeight))
                            }
                            Instruction(ui.ride, large = true)
                            Spacer(Modifier.height(12.dp))
                            Totals(ui.ride)
                            Hint(feedback)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(ui: HandlebarUi, actions: HandlebarActions) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(ui.clock, style = numeral(26))
            Text(
                tr("Téléphone ${ui.phoneBattery} %", "Phone ${ui.phoneBattery}%"), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        FilterChip(ui.voice, { actions.voice(!ui.voice) }, { Text(tr("Voix", "Voice")) }, Modifier.heightIn(min = 40.dp))
        FilterChip(ui.vibration, { actions.vibration(!ui.vibration) }, { Text(tr("Vibreur", "Buzz")) }, Modifier.heightIn(min = 40.dp))
        IconButton(actions.close) { Glyph(R.drawable.ic_close, tr("Quitter le mode guidon", "Leave handlebar mode")) }
    }
}

/** Reconnaît les appuis courts et longs, et envoie le rythme après un silence. */
@Composable
private fun TapSurface(actions: HandlebarActions, modifier: Modifier, content: @Composable (String?) -> Unit) {
    val collector = remember { TapCollector() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val send by rememberUpdatedState(actions.taps)
    var feedback by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Job?>(null) }
    Box(
        modifier.testTag("tapotements").pointerInput(Unit) {
            detectTapGestures(onPress = {
                pending?.cancel()
                val start = SystemClock.uptimeMillis()
                // Une secousse brève signale que l'appui est devenu long.
                val long = scope.launch { delay(TapCollector.LONG_MS); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                val released = tryAwaitRelease()
                long.cancel()
                if (released) {
                    collector.add(SystemClock.uptimeMillis() - start)
                    feedback = symbols(collector.current)
                }
                pending = scope.launch {
                    delay(TapCollector.GAP_MS)
                    val taps = collector.take()
                    if (taps.isEmpty()) return@launch
                    val action = send(taps)
                    feedback = symbols(taps) + "   " + if (action == TapAction.NONE) tr("aucune action", "no action") else action.title
                    delay(2500)
                    feedback = null
                }
            })
        },
    ) { content(feedback) }
}

@Composable
private fun Dial(ui: RideUi, side: Dp) {
    val ring = ringFor(ui)
    val r = ui.ride
    val big = with(LocalDensity.current) { (side * 0.30f).toSp() }
    val overlay = r.overlay
    val (value, unit) = when (overlay) {
        is RingOverlay.Clock -> "%d:%02d".format(overlay.hour, overlay.minute) to tr("heure", "time")
        is RingOverlay.Battery -> "${overlay.percent}" to
            if (overlay.ofPhone) tr("% téléphone", "% phone") else "% SmartHalo"
        is RingOverlay.Goal -> "${(overlay.fraction * 100).toInt()}" to tr("% de l'objectif", "% of goal")
        is RingOverlay.GoalReached -> "★" to tr("objectif atteint", "goal reached")
        is RingOverlay.Alert -> (if (overlay.call) tr("Appel", "Call") else tr("SMS", "Text")) to
            if (overlay.call) tr("appel entrant", "incoming call") else tr("nouveau message", "new message")
        null -> Format.speed(r.stats.speed) to "km/h"
    }
    HaloDial(ring, "$value $unit", Modifier.size(side), ringPhase(ring)) {
        val size = if (value.length > 3) big * 0.72f else big
        Text(value, style = numeral(100).copy(fontSize = size, lineHeight = size), maxLines = 1, softWrap = false)
        Text(unit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Instruction(ui: RideUi, large: Boolean) {
    val r = ui.ride
    val direction = directionOf(r)
    if (direction == null) {
        Text(
            tr("Sans destination : l'anneau suit vos réglages (vitesse ou objectif).", "No destination: the ring follows your settings (speed or goal)."),
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val attention = !r.arrived && (r.rerouting || r.nav?.offRoute == true)
    val color = if (attention) LocalSignal.current.warn else Color.White
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        val angle = direction.angle
        if (angle != null) {
            val icon = if (large) 84.dp else 64.dp
            if (r.guide?.mode == GuideMode.COMPASS) Glyph(R.drawable.ic_arrow, null, Modifier.size(icon).rotate(angle.toFloat()), color)
            else TurnArrow(angle, Modifier.size(icon), color)
            Spacer(Modifier.width(14.dp))
        }
        Text(direction.big, style = numeral(if (large) 76 else 56), color = color, maxLines = 1)
    }
    Text(
        direction.line, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall,
        color = color, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    val then = r.nav?.then
    if (then != null && !r.arrived && !attention) Text(
        tr("puis ${then.label.replaceFirstChar { it.lowercase() }}", "then ${then.label.replaceFirstChar { it.lowercase() }}"),
        Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Totals(ui: RideUi) {
    val r = ui.ride
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Figure("Distance", Format.km(r.stats.distance), "km", size = 32)
        Figure(tr("Durée", "Time"), Format.duration(ui.elapsedMs), "", size = 32)
        val nav = r.nav
        if (nav != null) Figure(tr("Reste", "To go"), Format.km(nav.remaining), "km", size = 32)
        else Figure(tr("Moyenne", "Average"), Format.average(r.stats.averageSpeed), "km/h", size = 32)
    }
}

@Composable
private fun Hint(feedback: String?) {
    Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(top = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            feedback ?: tr("Tapotez l'écran comme le SmartHalo : appuis courts et longs.", "Tap the screen like the SmartHalo: short and long presses."),
            textAlign = TextAlign.Center,
            style = if (feedback != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
            color = if (feedback != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
