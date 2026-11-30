package org.halolibre.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.halolibre.app.R

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

/** Chiffres étroits, lisibles à bout de bras. */
val BarlowNumbers = FontFamily(
    Font(R.font.barlow_num_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_num_bold, FontWeight.Bold),
)

fun numeral(size: Int, weight: FontWeight = FontWeight.Bold) = TextStyle(
    fontFamily = BarlowNumbers, fontWeight = weight, fontSize = size.sp, lineHeight = size.sp, fontFeatureSettings = "tnum",
)

/** Couleurs porteuses de sens : bleu = itinéraire, vert = tourner, ambre = attention. */
@Immutable
data class Signal(
    val sign: Color, val onSign: Color, val turn: Color, val cruise: Color, val warn: Color, val unlit: Color,
    val alert: Color = Color(0xFFFFB000), val onAlert: Color = Color(0xFF1F1400),
    /** Les autres couleurs de l'anneau : le blanc des minutes et des alertes (foncé sur fond clair). */
    val minute: Color = Color(0xFF121C33), val goal: Color = Color(0xFF8B2FC9), val danger: Color = Color(0xFFC01F36),
)

private val DaySignal = Signal(
    sign = Color(0xFF1646C4), onSign = Color.White, turn = Color(0xFF008F5A), cruise = Color(0xFF2563EB),
    warn = Color(0xFFB86E00), unlit = Color(0xFFD5DCE8),
)
private val NightSignal = Signal(
    sign = Color(0xFF2456D6), onSign = Color.White, turn = Color(0xFF3DE59B), cruise = Color(0xFF6E9BFF),
    warn = Color(0xFFFFB429), unlit = Color(0xFF263858),
    minute = Color(0xFFF4F7FF), goal = Color(0xFFC77BFF), danger = Color(0xFFFF5A6E),
)

val LocalSignal = staticCompositionLocalOf { DaySignal }

private val Day = lightColorScheme(
    primary = Color(0xFF1646C4), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF0A1F5C),
    secondaryContainer = Color(0xFFDCE6FF), onSecondaryContainer = Color(0xFF0A1F5C),
    background = Color(0xFFF7F9FC), onBackground = Color(0xFF121C33),
    surface = Color(0xFFF7F9FC), onSurface = Color(0xFF121C33),
    surfaceVariant = Color(0xFFE9EEF6), onSurfaceVariant = Color(0xFF4B5873),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9EEF6),
    outline = Color(0xFF8793AB), outlineVariant = Color(0xFFD5DCE8),
    error = Color(0xFFC01F36), onError = Color.White,
)

private val Night = darkColorScheme(
    primary = Color(0xFF8AAEFF), onPrimary = Color(0xFF06163F),
    primaryContainer = Color(0xFF22407F), onPrimaryContainer = Color(0xFFE2EAFF),
    secondaryContainer = Color(0xFF22407F), onSecondaryContainer = Color(0xFFE2EAFF),
    background = Color(0xFF0E1A33), onBackground = Color(0xFFF1F5FF),
    surface = Color(0xFF0E1A33), onSurface = Color(0xFFF1F5FF),
    surfaceVariant = Color(0xFF1C2C4E), onSurfaceVariant = Color(0xFFB3C0DC),
    surfaceContainerLowest = Color(0xFF0B152B), surfaceContainerLow = Color(0xFF16264A),
    surfaceContainer = Color(0xFF16264A), surfaceContainerHigh = Color(0xFF1C2C4E),
    surfaceContainerHighest = Color(0xFF243760),
    outline = Color(0xFF7C8BAD), outlineVariant = Color(0xFF2C4069),
    error = Color(0xFFFF8A98), onError = Color(0xFF48000C),
)

private fun type(): Typography {
    val base = Typography()
    fun TextStyle.barlow(weight: FontWeight? = null) = copy(fontFamily = Barlow, fontWeight = weight ?: fontWeight)
    return Typography(
        headlineLarge = base.headlineLarge.barlow(FontWeight.SemiBold),
        headlineMedium = base.headlineMedium.barlow(FontWeight.SemiBold),
        headlineSmall = base.headlineSmall.barlow(FontWeight.SemiBold),
        titleLarge = base.titleLarge.barlow(FontWeight.SemiBold).copy(fontSize = 22.sp),
        titleMedium = base.titleMedium.barlow(FontWeight.SemiBold).copy(fontSize = 18.sp),
        titleSmall = base.titleSmall.barlow(FontWeight.SemiBold).copy(fontSize = 16.sp),
        bodyLarge = base.bodyLarge.barlow().copy(fontSize = 17.sp),
        bodyMedium = base.bodyMedium.barlow().copy(fontSize = 15.sp),
        bodySmall = base.bodySmall.barlow().copy(fontSize = 13.5.sp, lineHeight = 18.sp),
        labelLarge = base.labelLarge.barlow(FontWeight.SemiBold).copy(fontSize = 16.sp),
        labelMedium = base.labelMedium.barlow(FontWeight.Medium).copy(fontSize = 13.sp),
        labelSmall = base.labelSmall.barlow(FontWeight.Medium),
    )
}

@Composable
fun HaloTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSignal provides if (dark) NightSignal else DaySignal) {
        MaterialTheme(colorScheme = if (dark) Night else Day, typography = type(), content = content)
    }
}
