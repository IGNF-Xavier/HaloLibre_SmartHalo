package org.halolibre.app.ui

import org.halolibre.core.tr
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import kotlin.math.PI
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.halolibre.core.Geo
import org.halolibre.core.Lang
import org.halolibre.core.Point
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object Format {
    /** Décimales et dates suivent la langue de l'interface. */
    val locale: Locale get() = if (Lang.english) Locale.UK else Locale.FRANCE

    fun km(meters: Double) = String.format(locale, "%.1f", meters / 1000)
    fun distance(meters: Double) = when {
        meters < 995 -> "${((meters / 10).toInt() * 10)} m"
        else -> "${km(meters)} km"
    }
    fun speed(metersPerSecond: Double) = String.format(locale, "%.0f", metersPerSecond * 3.6)
    fun average(metersPerSecond: Double) = String.format(locale, "%.1f", metersPerSecond * 3.6)
    fun duration(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d h %02d".format(s / 3600, s % 3600 / 60) else "%d:%02d".format(s / 60, s % 60)
    }
    fun day(ms: Long) = SimpleDateFormat("EEEE d MMMM, HH:mm", locale).format(Date(ms))
        .replaceFirstChar { it.titlecase(locale) }
}

@Composable
fun Glyph(@DrawableRes id: Int, label: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), label, modifier, tint)

/** Ce que montre l'anneau, à l'écran comme sur le guidon. */
sealed interface Ring {
    data object Off : Ring
    data object Ready : Ring
    data class Gauge(val fraction: Float) : Ring
    data class Arrow(val angle: Int, val approach: Float, val turning: Boolean) : Ring
    data object Lost : Ring
    data object Arrived : Ring
    data class Clock(val hour: Int, val minute: Int) : Ring
    data class Battery(val percent: Int) : Ring
    /** Progression vers l'objectif, du violet au vert. */
    data class Goal(val fraction: Float) : Ring
    data object Celebration : Ring
    /** Appel (bleu et blanc) ou message (violet et blanc). */
    data class Alert(val call: Boolean) : Ring

    /** Vrai quand les lumières bougent ou clignotent. */
    val animated get() = this is Lost || this is Arrived || this is Celebration || this is Alert
}

private const val LIGHTS = 36

private fun gap(a: Float, b: Float) = abs(Geo.normalize((a - b).toDouble())).toFloat()

/**
 * Intensité (0 à 1) et couleur de la lumière placée à [degrees] (0 en haut, sens horaire), [phase]
 * secondes après le début. Les couleurs sont celles des commandes envoyées à l'appareil ; les
 * mouvements, eux, sont une imitation.
 */
fun ringLight(ring: Ring, degrees: Float, signal: Signal, phase: Float = 0f): Pair<Color, Float> = when (ring) {
    is Ring.Clock -> when {
        // La minute en blanc par-dessus l'heure en bleu.
        gap(degrees, ring.minute * 6f) <= 5f -> signal.minute to 1f
        gap(degrees, (ring.hour % 12) * 30f + ring.minute / 2f) <= 11f -> signal.cruise to 1f
        else -> signal.unlit to 0f
    }
    is Ring.Battery -> {
        val color = if (ring.percent > 40) signal.turn else if (ring.percent > 15) signal.warn else signal.danger
        if (degrees < ring.percent.coerceIn(0, 100) * 3.6f) color to 1f else signal.unlit to 0f
    }
    is Ring.Goal -> {
        val reached = ring.fraction.coerceIn(0f, 1f) * 360f
        if (degrees < reached) lerp(signal.goal, signal.turn, degrees / 360f) to 1f
        else if (degrees == 0f) signal.goal to 0.2f else signal.unlit to 0f
    }
    Ring.Celebration -> (if ((((degrees + phase * 240f) / 60f).toInt()) % 2 == 0) signal.turn else signal.goal) to 1f
    is Ring.Alert -> {
        val beat = (phase * 3f) % 1f
        if (beat < 0.65f) (if ((degrees / 90).toInt() % 2 == 0) (if (ring.call) signal.cruise else signal.goal) else signal.minute) to 1f
        else signal.unlit to 0f
    }
    Ring.Off -> signal.unlit to 0f
    Ring.Ready -> signal.cruise to 0.2f
    is Ring.Gauge -> {
        // Cadran de 270°, de bas gauche à bas droite.
        val along = (degrees - 225f + 360f) % 360f
        if (along <= 270f && along <= ring.fraction.coerceIn(0f, 1f) * 270f + 0.1f) signal.cruise to 1f
        else signal.unlit to 0f
    }
    is Ring.Arrow -> {
        val gap = gap(degrees, ring.angle.toFloat())
        val width = if (ring.turning) 25f + 30f * ring.approach else 16f
        val color = if (ring.turning) signal.turn else signal.cruise
        if (gap <= width) color to 1f else if (gap <= width + 12f) color to 0.4f else signal.unlit to 0f
    }
    Ring.Lost -> if ((((degrees + phase * 90f) % 360f) / 30).toInt() % 2 == 0) signal.warn to 1f else signal.unlit to 0f
    Ring.Arrived -> signal.turn to (0.7f + 0.3f * cos(phase * 2f * PI.toFloat()))
}

/** Secondes écoulées depuis que l'anneau montre [ring] ; n'avance que s'il est animé. */
@Composable
fun ringPhase(ring: Ring): Float {
    var phase by remember(ring.javaClass) { mutableFloatStateOf(0f) }
    LaunchedEffect(ring.javaClass) {
        while (ring.animated) {
            delay(40)
            phase += 0.04f
        }
    }
    return phase
}

/** L'élément central de l'application : le double à l'écran de l'anneau du SmartHalo. */
@Composable
fun HaloDial(
    ring: Ring, description: String, modifier: Modifier = Modifier, phase: Float = 0f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val signal = LocalSignal.current
    Box(modifier.aspectRatio(1f).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val side = min(size.width, size.height)
            val dot = side * 0.027f
            val radius = side / 2 - dot * 2.3f
            for (i in 0 until LIGHTS) {
                val degrees = i * 360f / LIGHTS
                val a = Math.toRadians(degrees - 90.0)
                val at = Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat())
                val (color, power) = ringLight(ring, degrees, signal, phase)
                if (power > 0.3f) {
                    drawCircle(color.copy(alpha = 0.13f * power), dot * 2.2f, at)
                    drawCircle(color.copy(alpha = 0.25f * power), dot * 1.5f, at)
                    drawCircle(color.copy(alpha = 0.35f + 0.65f * power), dot, at)
                } else if (power > 0f) drawCircle(color.copy(alpha = 0.45f), dot * 0.8f, at)
                else drawCircle(signal.unlit, dot * 0.72f, at)
            }
        }
        Column(Modifier.fillMaxWidth(0.68f), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
fun Figure(label: String, value: String, unit: String, modifier: Modifier = Modifier, size: Int = 36) {
    Column(modifier, horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = numeral(size, androidx.compose.ui.text.font.FontWeight.SemiBold), maxLines = 1)
            if (unit.isNotEmpty()) Text(
                " $unit", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}

@Composable
fun BigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null,
    enabled: Boolean = true, danger: Boolean = false,
) {
    Button(
        onClick, modifier.fillMaxWidth().heightIn(min = 60.dp), enabled = enabled, shape = RoundedCornerShape(18.dp),
        colors = if (danger) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)
        else ButtonDefaults.buttonColors(),
    ) {
        if (icon != null) { Glyph(icon, null, Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null, enabled: Boolean = true) {
    OutlinedButton(
        onClick, modifier.heightIn(min = 56.dp), enabled = enabled, shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (icon != null) { Glyph(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, textAlign = TextAlign.Center)
    }
}

/** Flèche de signalisation : on arrive par le bas, puis on part dans la direction [angle]. */
@Composable
fun TurnArrow(angle: Int, modifier: Modifier, color: Color = LocalContentColor.current) {
    Canvas(modifier) {
        val side = min(size.width, size.height)
        val width = side * 0.13f
        // Au-delà de 150°, la flèche reste lisible sans se confondre avec la tige.
        val a = Math.toRadians(angle.coerceIn(-150, 150).toDouble())
        val dx = sin(a).toFloat()
        val dy = -cos(a).toFloat()
        val bend = Offset(center.x - dx * side * 0.14f, center.y + side * 0.04f)
        val tip = Offset(bend.x + dx * side * 0.40f, bend.y + dy * side * 0.40f)
        val stem = Path().apply {
            moveTo(bend.x, center.y + side * 0.46f)
            lineTo(bend.x, bend.y)
            lineTo(tip.x - dx * width, tip.y - dy * width)
        }
        drawPath(stem, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val head = side * 0.23f
        drawPath(
            Path().apply {
                moveTo(tip.x + dx * head * 0.4f, tip.y + dy * head * 0.4f)
                lineTo(tip.x - dx * head * 0.65f - dy * head * 0.75f, tip.y - dy * head * 0.65f + dx * head * 0.75f)
                lineTo(tip.x - dx * head * 0.65f + dy * head * 0.75f, tip.y - dy * head * 0.65f - dx * head * 0.75f)
                close()
            },
            color,
        )
    }
}

/** Titre d'un groupe de réglages. */
@Composable
fun SectionTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleLarge,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 10.dp),
)

@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp), shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
) { Column(Modifier.padding(vertical = 6.dp), content = content) }

@Composable
fun SettingRow(
    title: String, detail: String? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(
                detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun SwitchRow(title: String, detail: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) =
    SettingRow(title, detail, onClick = { onChange(!checked) }) { Switch(checked, onChange) }

@Composable
fun SliderRow(title: String, value: Int, range: IntRange, unit: String, step: Int = 1, zero: String? = null, onDone: (Int) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    fun snapped() = ((local / step).let { kotlin.math.round(it) } * step).toInt().coerceIn(range)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(if (snapped() == 0 && zero != null) zero else "${snapped()} $unit", style = MaterialTheme.typography.titleSmall)
        }
        Slider(local, { local = it }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { onDone(snapped()) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected, onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size), icon = {},
            ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/** Dessin d'un trajet, nord en haut. */
@Composable
fun Trace(points: List<Point>, modifier: Modifier, color: Color = MaterialTheme.colorScheme.primary, width: Float = 3f) {
    val start = LocalSignal.current.turn
    val end = MaterialTheme.colorScheme.error
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val k = cos(Math.toRadians(points.first().lat))
        val xs = points.map { it.lon * k }
        val ys = points.map { it.lat }
        val spanX = maxOf(xs.max() - xs.min(), 1e-6)
        val spanY = maxOf(ys.max() - ys.min(), 1e-6)
        val margin = (width * 2).dp.toPx()
        val scale = min((size.width - 2 * margin) / spanX, (size.height - 2 * margin) / spanY)
        val offX = (size.width - spanX * scale) / 2
        val offY = (size.height - spanY * scale) / 2
        fun at(i: Int) = Offset((offX + (xs[i] - xs.min()) * scale).toFloat(), (offY + (ys.max() - ys[i]) * scale).toFloat())
        val path = Path().apply {
            moveTo(at(0).x, at(0).y)
            for (i in 1 until points.size) lineTo(at(i).x, at(i).y)
        }
        drawPath(path, color, style = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(start, (width * 1.4f).dp.toPx(), at(0))
        drawCircle(end, (width * 1.4f).dp.toPx(), at(points.lastIndex))
    }
}

@Composable
fun Confirm(title: String, text: String, action: String, danger: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = {
            TextButton({ onDismiss(); onConfirm() }) {
                Text(action, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(tr("Annuler", "Cancel")) } },
    )
}
