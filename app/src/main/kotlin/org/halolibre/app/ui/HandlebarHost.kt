package org.halolibre.app.ui

import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halolibre.app.AppModel
import org.halolibre.app.ride.phoneBattery
import java.util.Date

private fun android.content.Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Plein écran, rotation libre et écran allumé le temps du mode guidon ; tout est rétabli en sortant. */
@Composable
private fun HandlebarWindow() {
    val view = LocalView.current
    val activity = LocalContext.current.activity()
    DisposableEffect(activity) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val lightStatus = bars?.isAppearanceLightStatusBars
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.isAppearanceLightStatusBars = false
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if (lightStatus != null) bars.isAppearanceLightStatusBars = lightStatus
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
}

/** Relie le mode guidon à la sortie réelle ou à la démonstration. */
@Composable
fun HandlebarHost(model: AppModel, real: RideUi) {
    HandlebarWindow()
    val graph = model.graph
    val prefs by graph.settings.flow.collectAsStateWithLifecycle()
    val voiceMissing by graph.ride.voiceMissing.collectAsStateWithLifecycle()
    val demo = model.demo
    val simulated = demo?.state?.collectAsStateWithLifecycle()
    val ride = if (demo == null || simulated == null) real else real.copy(
        ride = simulated.value, elapsedMs = demo.elapsedMs, battery = null,
    )
    val clock = remember(model.now / 60_000) { android.text.format.DateFormat.format("HH:mm", Date(model.now)).toString() }
    val context = LocalContext.current
    val battery = remember(model.now / 30_000) { phoneBattery(context) }
    HandlebarScreen(
        HandlebarUi(ride, demo != null, clock, battery, prefs.voice, prefs.vibration, voiceMissing),
        HandlebarActions(
            close = model::closeHandlebar, voice = model::voice, vibration = model::vibration,
            taps = { taps ->
                if (demo == null) graph.ride.onScreenTaps(taps)
                else demo.onScreenTaps(taps).also {
                    if (it == org.halolibre.core.TapAction.END_RIDE || it == org.halolibre.core.TapAction.STOP_GUIDE) model.closeHandlebar()
                }
            },
        ),
    )
}
