package org.halolibre.app.ui

import org.halolibre.core.tr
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

private fun spoken(key: String) = key.map { if (it == 'L') tr("long", "long") else tr("court", "short") }.joinToString(", ")

/** Un rythme dessiné : un point par appui court, un trait par appui long. */
@Composable
fun TapMarks(key: String, modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = tr("Appuis : ${spoken(key)}", "Taps: ${spoken(key)}") },
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        key.forEach {
            Box(Modifier.size(width = if (it == 'L') 24.dp else 10.dp, height = 10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

private fun describe(key: String) = when (key) {
    "S" -> tr("Un appui court", "One short tap")
    "L" -> tr("Un appui long", "One long tap")
    Gestures.DOUBLE -> tr("Deux appuis courts", "Two short taps")
    else -> tr("${key.length} appuis", "${key.length} taps")
}

@Composable
fun TapSection(ui: DeviceUi, actions: DeviceActions) {
    var editing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val gestures = ui.prefs.gestures
    // Les trois rythmes de base restent toujours visibles.
    val keys = (Gestures.DEFAULT.keys + gestures.keys).sortedWith(compareBy({ it.length }, { it.replace('S', 'A') }))
    SectionTitle(tr("Tapotements", "Taps"))
    Group {
        Text(
            tr("Choisissez ce que fait chaque rythme quand le téléphone est connecté au SmartHalo.", "Choose what each pattern does when the phone is connected to the SmartHalo."),
            Modifier.padding(16.dp, 10.dp), style = MaterialTheme.typography.bodyMedium,
        )
        if (ui.link is org.halolibre.app.ble.LinkState.Ready) {
            Row(Modifier.padding(16.dp, 4.dp).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                val last = ui.lastTap
                Text(
                    if (last == null) tr("Pour essayer, touchez le SmartHalo.", "To try it, tap the SmartHalo.") else tr("Dernier rythme reçu", "Last pattern received"),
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
            TextButton({ adding = true }, Modifier.heightIn(min = 48.dp)) { Text(tr("Ajouter un rythme", "Add a pattern")) }
            Spacer(Modifier.weight(1f))
            if (gestures != Gestures.DEFAULT) TextButton(actions.resetTaps, Modifier.heightIn(min = 48.dp)) { Text(tr("Réglages d'origine", "Restore defaults")) }
        }
        Text(
            tr("Sans téléphone, les réglages ci-dessus ne s'appliquent pas : le SmartHalo garde ses raccourcis, dont ", "Without a phone, the settings above do not apply: the SmartHalo keeps its own shortcuts, including ") +
                tr("deux appuis courts pour le feu et votre code d'alarme. Certaines actions n'ont d'effet que pendant ", "two short taps for the light and your alarm code. Some actions only work during ") +
                tr("une sortie ou un guidage. Tapés sur l'écran du mode guidon, les rythmes du feu ne font rien.", "a ride or guidance. Tapped on the handlebar mode screen, light patterns do nothing."),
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
        confirmButton = { TextButton(onDismiss) { Text(tr("Annuler", "Cancel")) } },
    )
}

@Composable
private fun NewTapDialog(alarmCode: List<Boolean>?, used: Set<String>, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var key by remember { mutableStateOf("") }
    val problem = when {
        key.isEmpty() -> null
        key in used -> tr("Ce rythme est déjà dans la liste.", "This pattern is already in the list.")
        else -> Gestures.reserved(key, alarmCode)
    }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(tr("Nouveau rythme", "New pattern")) },
        text = {
            Column {
                Text(tr("Composez de 1 à ${Gestures.MAX_TAPS} appuis. Un rythme de 3 appuis ou plus évite les déclenchements involontaires.", "Enter 1 to ${Gestures.MAX_TAPS} taps. Patterns of 3 taps or more avoid accidental triggers."))
                Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.CenterStart) { TapMarks(key) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("S" to tr("Court", "Short"), "L" to tr("Long", "Long")).forEach { (tap, label) ->
                        QuietButton(label, { key += tap }, Modifier.weight(1f), enabled = key.length < Gestures.MAX_TAPS)
                    }
                }
                TextButton({ key = key.dropLast(1) }, enabled = key.isNotEmpty()) { Text(tr("Effacer le dernier appui", "Delete the last tap")) }
                if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton({ onDone(key) }, enabled = key.isNotEmpty() && problem == null) { Text(tr("Choisir l'action", "Choose the action")) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("Annuler", "Cancel")) } },
    )
}
