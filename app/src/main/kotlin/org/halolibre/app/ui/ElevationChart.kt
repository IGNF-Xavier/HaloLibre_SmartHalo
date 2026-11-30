package org.halolibre.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.halolibre.core.Profile
import org.halolibre.core.tr
import kotlin.math.roundToInt

/** Écart minimal entre le bas et le haut du dessin : un trajet plat ne doit pas ressembler à une montagne. */
private const val MIN_SPAN = 40.0

private fun meters(v: Double) = "${v.roundToInt()} m"
private fun percent(v: Double) = "${v.roundToInt()} %"

/** Résumé chiffré d'un profil. */
fun profileSummary(profile: Profile) = tr(
    "D+ ${meters(profile.ascent)} · D− ${meters(profile.descent)} · montée max ${percent(profile.maxSlope)}",
    "Up ${meters(profile.ascent)} · down ${meters(profile.descent)} · steepest climb ${percent(profile.maxSlope)}",
)

/**
 * Le relief du trajet, du départ (à gauche) à l'arrivée. Les montées de 3 à 6 % sont en ambre, au-delà
 * en rouge. Toucher ou glisser donne l'altitude et la pente à cet endroit.
 */
@Composable
fun ElevationChart(profile: Profile, modifier: Modifier = Modifier, height: Int = 64) {
    var cursor by remember(profile) { mutableStateOf<Double?>(null) }
    val line = MaterialTheme.colorScheme.primary
    val steep = MaterialTheme.colorScheme.error
    val medium = LocalSignal.current.warn
    val mark = MaterialTheme.colorScheme.onSurface
    val low = minOf(profile.min, (profile.min + profile.max - MIN_SPAN) / 2)
    val high = maxOf(profile.max, (profile.min + profile.max + MIN_SPAN) / 2)
    val summary = profileSummary(profile)

    Column(modifier) {
        Text(summary, style = MaterialTheme.typography.titleSmall)
        Canvas(
            Modifier.fillMaxWidth().height(height.dp).padding(top = 4.dp).testTag("profil")
                .semantics { contentDescription = tr("Profil altimétrique. $summary", "Elevation profile. $summary") }
                .pointerInput(profile) {
                    detectTapGestures { cursor = (it.x / size.width).coerceIn(0f, 1f) * profile.length }
                }
                .pointerInput(profile) {
                    detectHorizontalDragGestures { change, _ ->
                        cursor = (change.position.x / size.width).coerceIn(0f, 1f) * profile.length
                    }
                },
        ) {
            val columns = (size.width / 3.dp.toPx()).toInt().coerceIn(2, 200)
            fun x(d: Double) = (d / profile.length * size.width).toFloat()
            fun y(z: Double) = (size.height - 2.dp.toPx() - (z - low) / (high - low) * (size.height - 6.dp.toPx())).toFloat()
            val at = (0..columns).map { profile.length * it / columns }
            drawPath(
                Path().apply {
                    moveTo(0f, size.height)
                    at.forEach { lineTo(x(it), y(profile.altitudeAt(it))) }
                    lineTo(size.width, size.height)
                    close()
                },
                line.copy(alpha = 0.14f),
            )
            for (i in 1..columns) {
                val slope = profile.slopeAt((at[i - 1] + at[i]) / 2)
                val color = if (slope >= 6) steep else if (slope >= 3) medium else line
                drawLine(
                    color, Offset(x(at[i - 1]), y(profile.altitudeAt(at[i - 1]))), Offset(x(at[i]), y(profile.altitudeAt(at[i]))),
                    strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                )
            }
            cursor?.let { d ->
                drawLine(mark.copy(alpha = 0.5f), Offset(x(d), 0f), Offset(x(d), size.height), 1.dp.toPx())
                drawCircle(mark, 4.dp.toPx(), Offset(x(d), y(profile.altitudeAt(d))), style = Stroke(2.dp.toPx()))
            }
        }
        val selected = cursor
        Text(
            if (selected == null) tr(
                "Altitude de ${meters(profile.min)} à ${meters(profile.max)}. ${profile.source.title}",
                "Elevation ${meters(profile.min)} to ${meters(profile.max)}. ${profile.source.title}",
            ) else tr(
                "À ${Format.km(selected)} km : ${meters(profile.altitudeAt(selected))}, pente ${percent(profile.slopeAt(selected))}",
                "At ${Format.km(selected)} km: ${meters(profile.altitudeAt(selected))}, slope ${percent(profile.slopeAt(selected))}",
            ),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
