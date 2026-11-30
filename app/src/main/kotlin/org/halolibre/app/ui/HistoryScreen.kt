package org.halolibre.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.halolibre.app.R
import org.halolibre.app.data.RideSummary
import org.halolibre.app.health.HealthStatus
import org.halolibre.core.estimateKcal

enum class FileKind { GPX, TCX }

data class HistoryUi(
    val rides: List<RideSummary> = emptyList(),
    val open: Long? = null,
    val health: HealthStatus = HealthStatus.AVAILABLE,
    val sending: Boolean = false,
    val weightKg: Int = 0,
    val now: Long = System.currentTimeMillis(),
)

data class HistoryActions(
    val open: (Long?) -> Unit = {},
    val sendHealth: (Long) -> Unit = {},
    val share: (Long, FileKind) -> Unit = { _, _ -> },
    val strava: (Long) -> Unit = {},
    val delete: (Long) -> Unit = {},
)

@Composable
fun HistoryScreen(ui: HistoryUi, actions: HistoryActions, modifier: Modifier = Modifier) {
    val open = ui.rides.firstOrNull { it.id == ui.open }
    if (open != null) { RideDetail(ui, open, actions, modifier); return }
    if (ui.rides.isEmpty()) {
        Column(
            modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Glyph(R.drawable.ic_history, null, Modifier.size(72.dp), MaterialTheme.colorScheme.primary)
            Text("Pas encore de sortie", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall)
            Text(
                "Depuis l'onglet Rouler, démarrez une sortie. Son trajet, sa distance et sa vitesse apparaîtront ici.",
                Modifier.padding(top = 8.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val week = ui.rides.filter { ui.now - it.id < 7 * 86_400_000L }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text("Vos sorties", style = MaterialTheme.typography.headlineMedium)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Figure("Sur 7 jours", Format.km(week.sumOf { it.stats.distance }), "km", size = 44)
                    Figure("En selle", Format.duration(week.sumOf { it.stats.movingMs }), "", size = 44)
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
                            Figure("Durée", Format.duration(ride.stats.elapsedMs), "", size = 28)
                        }
                    }
                    if (ride.sentToHealth) Glyph(R.drawable.ic_check, "Envoyée à Santé Connect", Modifier.size(20.dp), LocalSignal.current.turn)
                }
            }
        }
    }
}

@Composable
private fun RideDetail(ui: HistoryUi, ride: RideSummary, actions: HistoryActions, modifier: Modifier) {
    var confirmDelete by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ actions.open(null) }) { Glyph(R.drawable.ic_back, "Revenir à la liste") }
            Text(Format.day(ride.id), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton({ confirmDelete = true }) { Glyph(R.drawable.ic_delete, "Supprimer la sortie") }
        }
        Surface(
            Modifier.fillMaxWidth().height(230.dp).padding(vertical = 8.dp), shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) { Trace(ride.trace, Modifier.fillMaxSize().padding(12.dp), width = 4f) }
        val s = ride.stats
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Figure("Distance", Format.km(s.distance), "km")
            Figure("Durée totale", Format.duration(s.elapsedMs), "")
            Figure("En mouvement", Format.duration(s.movingMs), "")
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Figure("Moyenne", Format.average(s.averageSpeed), "km/h")
            Figure("Maximum", Format.average(s.maxSpeed), "km/h")
            Figure("Dénivelé", "${ride.climb.toInt()}", "m")
        }
        estimateKcal(s, ui.weightKg.toDouble())?.let {
            Text(
                "Dépense estimée : environ ${it.toInt()} kcal, d'après votre poids et votre vitesse moyenne.",
                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        BigButton(
            when {
                ui.sending -> "Envoi…"
                ride.sentToHealth -> "Renvoyer vers Santé Connect"
                else -> "Envoyer vers Santé Connect"
            },
            { actions.sendHealth(ride.id) }, enabled = !ui.sending && ui.health != HealthStatus.UNSUPPORTED,
        )
        Text(
            when (ui.health) {
                HealthStatus.UNSUPPORTED -> "Santé Connect n'est pas disponible sur ce téléphone."
                HealthStatus.NEEDS_INSTALL -> "Santé Connect doit d'abord être installé ou mis à jour."
                HealthStatus.AVAILABLE ->
                    "Autorisez ensuite Samsung Health, Withings ou Google Health à lire Santé Connect. Chaque application choisit ce qu'elle reprend."
            },
            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        QuietButton("Envoyer sur Strava", { actions.strava(ride.id) }, Modifier.fillMaxWidth(), R.drawable.ic_share)
        Text(
            "Enregistrez le fichier, puis choisissez-le sur la page d'envoi de Strava qui s'ouvre.",
            Modifier.padding(top = 6.dp, bottom = 14.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton("Partager en GPX", { actions.share(ride.id, FileKind.GPX) }, Modifier.weight(1f))
            QuietButton("Partager en TCX", { actions.share(ride.id, FileKind.TCX) }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
    }
    if (confirmDelete) Confirm(
        "Supprimer cette sortie ?", "Elle sera effacée de HaloLibre. Une copie déjà envoyée à Santé Connect y reste.",
        "Supprimer", danger = true, onDismiss = { confirmDelete = false }, onConfirm = { actions.delete(ride.id) },
    )
}
