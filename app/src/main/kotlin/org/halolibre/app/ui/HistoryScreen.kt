package org.halolibre.app.ui

import org.halolibre.core.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.halolibre.app.R
import org.halolibre.app.data.RideSummary
import org.halolibre.app.health.HealthStatus
import org.halolibre.app.map.MapContent
import org.halolibre.app.map.MapMargins
import org.halolibre.core.MapStyle
import org.halolibre.core.Point
import org.halolibre.core.estimateKcal

enum class FileKind { GPX, TCX }

data class HistoryUi(
    val rides: List<RideSummary> = emptyList(),
    val open: Long? = null,
    val health: HealthStatus = HealthStatus.AVAILABLE,
    val sending: Boolean = false,
    val weightKg: Int = 0,
    val now: Long = System.currentTimeMillis(),
    /** Tracé complet de la sortie ouverte ; vide tant qu'il n'est pas lu. */
    val track: List<Point> = emptyList(),
    val style: MapStyle = MapStyle.IGN_PLAN,
)

data class HistoryActions(
    val open: (Long?) -> Unit = {},
    val sendHealth: (Long) -> Unit = {},
    val share: (Long, FileKind) -> Unit = { _, _ -> },
    val strava: (Long) -> Unit = {},
    val delete: (Long) -> Unit = {},
    val style: (MapStyle) -> Unit = {},
)

/** La carte est fournie par l'appelant : contenu, signal « fond chargé » et mise en page. */
typealias RideMap = @Composable (MapContent, (Boolean) -> Unit, Modifier) -> Unit

@Composable
fun HistoryScreen(ui: HistoryUi, actions: HistoryActions, modifier: Modifier = Modifier, map: RideMap) {
    val open = ui.rides.firstOrNull { it.id == ui.open }
    if (open != null) { key(open.id) { RideDetail(ui, open, actions, modifier, map) }; return }
    if (ui.rides.isEmpty()) {
        Column(
            modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Glyph(R.drawable.ic_history, null, Modifier.size(72.dp), MaterialTheme.colorScheme.primary)
            Text(tr("Pas encore de sortie", "No rides yet"), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall)
            Text(
                tr("Depuis l'onglet Rouler, démarrez une sortie. Son trajet, sa distance et sa vitesse apparaîtront ici.", "Start a ride from the Ride tab. Its route, distance and speed will show up here."),
                Modifier.padding(top = 8.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val week = ui.rides.filter { ui.now - it.id < 7 * 86_400_000L }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text(tr("Vos sorties", "Your rides"), style = MaterialTheme.typography.headlineMedium)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Figure(tr("Sur 7 jours", "Last 7 days"), Format.km(week.sumOf { it.stats.distance }), "km", size = 44)
                    Figure(tr("En selle", "In the saddle"), Format.duration(week.sumOf { it.stats.movingMs }), "", size = 44)
                }
            }
        }
        items(ui.rides, key = { it.id }) { ride ->
            Surface(
                { actions.open(ride.id) }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Trace(ride.trace, Modifier.size(76.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Format.day(ride.id), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 6.dp)) {
                            Figure("Distance", Format.km(ride.stats.distance), "km", size = 28)
                            Figure(tr("Durée", "Time"), Format.duration(ride.stats.elapsedMs), "", size = 28)
                        }
                    }
                    if (ride.sentToHealth) Glyph(R.drawable.ic_check, tr("Envoyée à Santé Connect", "Sent to Health Connect"), Modifier.size(20.dp), LocalSignal.current.turn)
                }
            }
        }
    }
}

@Composable
private fun RideTrack(
    ui: HistoryUi, ride: RideSummary, expanded: Boolean, expand: () -> Unit, chooseStyle: () -> Unit,
    modifier: Modifier, map: RideMap,
) {
    var loaded by remember { mutableStateOf(false) }
    val track = ui.track.ifEmpty { ride.trace }
    Surface(modifier, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(Modifier.fillMaxSize()) {
            map(
                MapContent(
                    style = ui.style, route = track, origin = track.firstOrNull(), destination = track.lastOrNull(),
                    margins = MapMargins(32, 32, 56), inset = true,
                ),
                { loaded = it }, Modifier.fillMaxSize(),
            )
            // Tant que le fond n'est pas là (hors connexion par exemple), le tracé reste visible seul.
            if (!loaded) Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
                Trace(track, Modifier.fillMaxSize().padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 40.dp), width = 4f)
            }
            if (loaded) Surface(
                Modifier.align(Alignment.BottomStart).padding(8.dp).padding(end = 112.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), shape = RoundedCornerShape(6.dp),
            ) { Text(ui.style.attribution, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall) }
            Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.surface)
                FilledTonalIconButton(chooseStyle, Modifier.size(48.dp), colors = colors) {
                    Glyph(R.drawable.ic_layers, tr("Choisir le fond de carte", "Choose the base map"))
                }
                FilledTonalIconButton(expand, Modifier.size(48.dp), colors = colors) {
                    if (expanded) Glyph(R.drawable.ic_shrink, tr("Réduire la carte", "Shrink the map"))
                    else Glyph(R.drawable.ic_expand, tr("Agrandir la carte", "Expand the map"))
                }
            }
        }
    }
}

@Composable
private fun RideDetail(ui: HistoryUi, ride: RideSummary, actions: HistoryActions, modifier: Modifier, map: RideMap) {
    var confirmDelete by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var choosingStyle by remember { mutableStateOf(false) }
    BackHandler(expanded) { expanded = false }
    BoxWithConstraints(modifier.fillMaxSize()) {
    val mapHeight = (maxHeight * 0.45f).coerceIn(220.dp, 380.dp)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ actions.open(null) }) { Glyph(R.drawable.ic_back, tr("Revenir à la liste", "Back to the list")) }
            Text(Format.day(ride.id), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton({ confirmDelete = true }) { Glyph(R.drawable.ic_delete, tr("Supprimer la sortie", "Delete ride")) }
        }
        // La carte reste hors de la zone défilante : on peut la déplacer et zoomer sans faire défiler la page.
        RideTrack(
            ui, ride, expanded, { expanded = !expanded }, { choosingStyle = true },
            Modifier.fillMaxWidth().then(if (expanded) Modifier.weight(1f) else Modifier.height(mapHeight))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            map,
        )
        if (!expanded) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
        val s = ride.stats
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Figure("Distance", Format.km(s.distance), "km")
            Figure(tr("Durée totale", "Total time"), Format.duration(s.elapsedMs), "")
            Figure(tr("En mouvement", "Moving"), Format.duration(s.movingMs), "")
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Figure(tr("Moyenne", "Average"), Format.average(s.averageSpeed), "km/h")
            Figure(tr("Maximum", "Top speed"), Format.average(s.maxSpeed), "km/h")
            Figure(tr("Dénivelé", "Climb"), "${ride.climb.toInt()}", "m")
        }
        estimateKcal(s, ui.weightKg.toDouble())?.let {
            Text(
                tr("Dépense estimée : environ ${it.toInt()} kcal, d'après votre poids et votre vitesse moyenne.", "Estimated energy: about ${it.toInt()} kcal, from your weight and average speed."),
                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        BigButton(
            when {
                ui.sending -> tr("Envoi…", "Sending…")
                ride.sentToHealth -> tr("Renvoyer vers Santé Connect", "Send to Health Connect again")
                else -> tr("Envoyer vers Santé Connect", "Send to Health Connect")
            },
            { actions.sendHealth(ride.id) }, enabled = !ui.sending && ui.health != HealthStatus.UNSUPPORTED,
        )
        Text(
            when (ui.health) {
                HealthStatus.UNSUPPORTED -> tr("Santé Connect n'est pas disponible sur ce téléphone.", "Health Connect is not available on this phone.")
                HealthStatus.NEEDS_INSTALL -> tr("Santé Connect doit d'abord être installé ou mis à jour.", "Health Connect must be installed or updated first.")
                HealthStatus.AVAILABLE ->
                    tr("Autorisez ensuite Samsung Health, Withings ou Google Health à lire Santé Connect. Chaque application choisit ce qu'elle reprend.", "Then allow Samsung Health, Withings or Google Health to read Health Connect. Each app decides what it imports.")
            },
            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        QuietButton(tr("Envoyer sur Strava", "Send to Strava"), { actions.strava(ride.id) }, Modifier.fillMaxWidth(), R.drawable.ic_share)
        Text(
            tr("Enregistrez le fichier, puis choisissez-le sur la page d'envoi de Strava qui s'ouvre.", "Save the file, then pick it on the Strava upload page that opens."),
            Modifier.padding(top = 6.dp, bottom = 14.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(tr("Partager en GPX", "Share as GPX"), { actions.share(ride.id, FileKind.GPX) }, Modifier.weight(1f))
            QuietButton(tr("Partager en TCX", "Share as TCX"), { actions.share(ride.id, FileKind.TCX) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        }
    }
    }
    if (choosingStyle) StyleSheet(ui.style, actions.style) { choosingStyle = false }
    if (confirmDelete) Confirm(
        tr("Supprimer cette sortie ?", "Delete this ride?"), tr("Elle sera effacée de HaloLibre. Une copie déjà envoyée à Santé Connect y reste.", "It will be erased from HaloLibre. A copy already sent to Health Connect stays there."),
        tr("Supprimer", "Delete"), danger = true, onDismiss = { confirmDelete = false }, onConfirm = { actions.delete(ride.id) },
    )
}
