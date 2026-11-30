package org.halolibre.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.halolibre.core.Gestures
import org.halolibre.core.TapAction

private fun spoken(key: String) = key.map { if (it == 'L') "long" else "court" }.joinToString(", ")

/** Un rythme dessiné : un point par appui court, un trait par appui long. */
@Composable
fun TapMarks(key: String, modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Appuis : ${spoken(key)}" },
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        key.forEach {
            Box(Modifier.size(width = if (it == 'L') 24.dp else 10.dp, height = 10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

private fun describe(key: String) = when (key) {
    "S" -> "Un appui court"
    "L" -> "Un appui long"
    Gestures.DOUBLE -> "Deux appuis courts"
    else -> "${key.length} appuis"
}

@Composable
fun TapSection(ui: DeviceUi, actions: DeviceActions) {
    var editing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val gestures = ui.prefs.gestures
    // Les trois rythmes de base restent toujours visibles.
    val keys = (Gestures.DEFAULT.keys + gestures.keys).sortedWith(compareBy({ it.length }, { it.replace('S', 'A') }))
    SectionTitle("Tapotements")
    Group {
        Text(
            "Choisissez ce que fait chaque rythme quand le téléphone est connecté au SmartHalo.",
            Modifier.padding(16.dp, 10.dp), style = MaterialTheme.typography.bodyMedium,
        )
        if (ui.link is org.halolibre.app.ble.LinkState.Ready) {
            Row(Modifier.padding(16.dp, 4.dp).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                val last = ui.lastTap
                Text(
                    if (last == null) "Pour essayer, touchez le SmartHalo." else "Dernier rythme reçu",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (last != null) TapMarks(Gestures.key(last), Modifier.padding(start = 12.dp))
            }
        }
        keys.forEach { key ->
            val action = gestures[key] ?: if (key == Gestures.DOUBLE) TapAction.LIGHT else TapAction.NONE
            val hidden = Gestures.reserved(key, ui.alarmCode)
            Column(Modifier.fillMaxWidth().clickable { editing = key }.heightIn(min = 64.dp).padding(16.dp, 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TapMarks(key)
                    Text(
                        describe(key), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(action.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
                if (hidden != null) Text(hidden, style = MaterialTheme.typography.bodySmall, color = LocalSignal.current.warn)
            }
        }
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton({ adding = true }, Modifier.heightIn(min = 48.dp)) { Text("Ajouter un rythme") }
            Spacer(Modifier.weight(1f))
            if (gestures != Gestures.DEFAULT) TextButton(actions.resetTaps, Modifier.heightIn(min = 48.dp)) { Text("Réglages d'origine") }
        }
        Text(
            "Sans téléphone, les réglages ci-dessus ne s'appliquent pas : le SmartHalo garde ses raccourcis, dont " +
                "deux appuis courts pour le feu et votre code d'alarme. Certaines actions n'ont d'effet que pendant " +
                "une sortie ou un guidage.",
            Modifier.padding(16.dp, 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    editing?.let { key ->
        ActionDialog(
            describe(key), key, gestures[key] ?: if (key == Gestures.DOUBLE) TapAction.LIGHT else TapAction.NONE,
            onDismiss = { editing = null },
        ) { actions.assignTap(key, it); editing = null }
    }
    if (adding) NewTapDialog(ui.alarmCode, keys.toSet(), onDismiss = { adding = false }) { adding = false; editing = it }
}

@Composable
private fun ActionDialog(title: String, key: String, current: TapAction, onDismiss: () -> Unit, onSelect: (TapAction) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TapMarks(key, Modifier.padding(bottom = 8.dp))
                TapAction.entries.forEach { action ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(action) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(action == current, null)
                        Text(action.title, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun NewTapDialog(alarmCode: List<Boolean>?, used: Set<String>, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var key by remember { mutableStateOf("") }
    val problem = when {
        key.isEmpty() -> null
        key in used -> "Ce rythme est déjà dans la liste."
        else -> Gestures.reserved(key, alarmCode)
    }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Nouveau rythme") },
        text = {
            Column {
                Text("Composez de 1 à ${Gestures.MAX_TAPS} appuis. Un rythme de 3 appuis ou plus évite les déclenchements involontaires.")
                Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.CenterStart) { TapMarks(key) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("S" to "Court", "L" to "Long").forEach { (tap, label) ->
                        QuietButton(label, { key += tap }, Modifier.weight(1f), enabled = key.length < Gestures.MAX_TAPS)
                    }
                }
                TextButton({ key = key.dropLast(1) }, enabled = key.isNotEmpty()) { Text("Effacer le dernier appui") }
                if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton({ onDone(key) }, enabled = key.isNotEmpty() && problem == null) { Text("Choisir l'action") } },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}
