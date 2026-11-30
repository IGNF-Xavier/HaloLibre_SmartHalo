package org.halolibre.app.ui

import org.halolibre.app.BuildConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.halolibre.app.R
import org.halolibre.app.ble.LinkState
import org.halolibre.app.data.Prefs
import org.halolibre.app.data.RideDisplay
import org.halolibre.app.health.HealthStatus
import org.halolibre.core.AlarmMode
import org.halolibre.core.AlarmReport
import org.halolibre.core.DeviceState
import org.halolibre.core.FrontMode
import org.halolibre.core.TapAction

data class DeviceUi(
    val link: LinkState,
    val prefs: Prefs = Prefs(),
    val device: DeviceState? = null,
    val alarm: AlarmReport? = null,
    val alarmCode: List<Boolean>? = null,
    val hasSavedDevice: Boolean = false,
    val health: HealthStatus = HealthStatus.AVAILABLE,
    val healthAllowed: Boolean = false,
    val alertsAllowed: Boolean = false,
    val rideActive: Boolean = false,
    val lastTap: List<Boolean>? = null,
)

data class DeviceActions(
    val search: () -> Unit = {},
    val reconnect: () -> Unit = {},
    val connect: (String) -> Unit = {},
    val disconnect: () -> Unit = {},
    val password: (String) -> Unit = {},
    val resetForgotten: () -> Unit = {},
    val setPassword: (String) -> Unit = {},
    val removePassword: () -> Unit = {},
    val frontLight: (Boolean) -> Unit = {},
    val frontSettings: (FrontMode, Int) -> Unit = { _, _ -> },
    val brightness: (Int) -> Unit = {},
    val prefs: ((Prefs) -> Prefs) -> Unit = {},
    val armAlarm: (Boolean) -> Unit = {},
    val saveAlarm: (AlarmMode, Boolean, List<Boolean>?) -> Unit = { _, _, _ -> },
    val findBike: () -> Unit = {},
    val showParked: () -> Unit = {},
    val rename: (String) -> Unit = {},
    val touchSounds: (Boolean) -> Unit = {},
    val calibrate: () -> Unit = {},
    val travel: (Boolean) -> Unit = {},
    val powerOff: () -> Unit = {},
    val testRing: () -> Unit = {},
    val health: () -> Unit = {},
    val phoneAlerts: (Boolean) -> Unit = {},
    val privacy: () -> Unit = {},
    val assignTap: (String, TapAction) -> Unit = { _, _ -> },
    val resetTaps: () -> Unit = {},
)

@Composable
fun DeviceScreen(ui: DeviceUi, actions: DeviceActions, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        Text("SmartHalo", Modifier.padding(20.dp, 20.dp, 20.dp, 4.dp), style = MaterialTheme.typography.headlineMedium)
        val link = ui.link
        if (link is LinkState.Ready) {
            Status(ui, link, actions)
            LightSection(ui, actions)
            AlarmSection(ui, actions)
            PasswordSection(actions)
            DeviceSection(ui, actions)
        } else {
            Connection(ui, actions)
            // Utile surtout sans liaison : c'est là qu'on cherche son vélo.
            if (ui.prefs.parked != null) Group { ParkedRow(ui, actions) }
        }
        TapSection(ui, actions)
        RideSection(ui, actions)
        SharingSection(ui, actions)
    }
}

@Composable
private fun Connection(ui: DeviceUi, actions: DeviceActions) {
    var typed by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        when (val link = ui.link) {
            is LinkState.Off -> {
                HaloDial(Ring.Off, "SmartHalo non connecté", Modifier.size(150.dp).align(Alignment.CenterHorizontally)) {
                    Glyph(R.drawable.ic_ring, null, Modifier.size(38.dp), MaterialTheme.colorScheme.outline)
                }
                Text(
                    link.problem ?: "Gardez le SmartHalo près du téléphone et touchez-le pour le réveiller.",
                    Modifier.fillMaxWidth().padding(vertical = 16.dp), textAlign = TextAlign.Center,
                    color = if (link.problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ui.hasSavedDevice) {
                    BigButton("Reconnecter mon SmartHalo", actions.reconnect)
                    TextButton(actions.search, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) { Text("Chercher un autre appareil") }
                } else BigButton("Chercher mon SmartHalo", actions.search, icon = R.drawable.ic_search)
            }
            is LinkState.Searching -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
                Text(if (link.found.isEmpty()) "Recherche en cours. Touchez le SmartHalo." else "Choisissez votre appareil.")
                link.found.forEach { f ->
                    Surface(
                        { actions.connect(f.address) }, Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) { SettingRow(f.name, if (f.rssi > -65) "Tout près" else if (f.rssi > -80) "À portée" else "Signal faible") }
                }
                TextButton(actions.disconnect, Modifier.heightIn(min = 48.dp)) { Text("Arrêter la recherche") }
            }
            is LinkState.Connecting -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
                Text("${link.step}…")
                TextButton(actions.disconnect, Modifier.heightIn(min = 48.dp)) { Text("Annuler") }
            }
            is LinkState.NeedPassword -> {
                Text("Ce SmartHalo est protégé", style = MaterialTheme.typography.titleLarge)
                Text("Vous avez une minute pour saisir le mot de passe avant que l'appareil coupe la liaison.", Modifier.padding(vertical = 8.dp))
                OutlinedTextField(
                    typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text("Mot de passe") }, singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    isError = link.rejected,
                    supportingText = if (link.rejected) ({ Text("Mot de passe refusé.") }) else null,
                    trailingIcon = { TextButton({ visible = !visible }) { Text(if (visible) "Masquer" else "Voir") } },
                )
                Spacer(Modifier.height(10.dp))
                BigButton("Se connecter", { actions.password(typed.trim()); typed = "" }, enabled = typed.isNotBlank())
                TextButton({ confirmReset = true }, Modifier.heightIn(min = 48.dp)) { Text("J'ai oublié le mot de passe") }
            }
            is LinkState.Ready -> Unit
        }
    }
    if (confirmReset) Confirm(
        "Effacer le mot de passe oublié ?",
        "Cette fonction est prévue par le fabricant. Après l'effacement, redémarrez le SmartHalo : jusque-là il demande encore " +
            "l'ancien mot de passe. Attention, toute personne à portée Bluetooth peut en faire autant.",
        "Effacer", danger = true, onDismiss = { confirmReset = false }, onConfirm = actions.resetForgotten,
    )
}

@Composable
private fun Status(ui: DeviceUi, link: LinkState.Ready, actions: DeviceActions) {
    Group {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val battery = ui.device?.battery
            HaloDial(
                if (battery != null) Ring.Gauge(battery / 100f) else Ring.Ready, "Batterie du SmartHalo",
                Modifier.size(104.dp),
            ) { Text(battery?.let { "$it %" } ?: "…", style = numeral(26)) }
            Column(Modifier.padding(start = 16.dp)) {
                Text(
                    when {
                        ui.device?.charging == true -> "En charge"
                        ui.device?.plugged == true -> "Branché"
                        else -> "Sur batterie"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Numéro ${link.info.serial}\nMicrologiciel ${link.info.firmware}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(actions.disconnect, contentPadding = PaddingValues(0.dp)) { Text("Déconnecter") }
            }
        }
        SettingRow("Faire sonner le vélo", "Pour le retrouver tout près", onClick = actions.findBike) { Glyph(R.drawable.ic_bell, null) }
        if (ui.prefs.parked != null) ParkedRow(ui, actions)
    }
}

@Composable
private fun ParkedRow(ui: DeviceUi, actions: DeviceActions) = SettingRow(
    "Dernier stationnement", "Fin de la sortie du ${Format.day(ui.prefs.parkedAt).replaceFirstChar { it.lowercase() }}",
    onClick = actions.showParked,
) { Glyph(R.drawable.ic_pin, null) }

@Composable
private fun LightSection(ui: DeviceUi, actions: DeviceActions) {
    val p = ui.prefs
    SectionTitle("Éclairage")
    Group {
        SwitchRow(
            "Feu avant", "Une fois allumé, il se met en veille à l'arrêt et revient quand vous roulez",
            ui.device?.frontEnabled == true, actions.frontLight,
        )
        SwitchRow("Allumer la nuit", "Au démarrage d'une sortie après le coucher du soleil, puis à la tombée de la nuit", p.autoLight) { v ->
            actions.prefs { it.copy(autoLight = v) }
        }
        Choices(
            listOf(FrontMode.STEADY to "Fixe", FrontMode.BLINK to "Clignotant", FrontMode.STROBE to "Flashs"),
            p.frontMode, { actions.frontSettings(it, p.frontPower) },
        )
        if (p.frontMode != FrontMode.STEADY) Text(
            "Avant de rouler ainsi, vérifiez que la réglementation l'autorise.", Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall, color = LocalSignal.current.warn,
        )
        SliderRow("Puissance du feu", p.frontPower, 10..100, "%", 5) { actions.frontSettings(p.frontMode, it) }
        SliderRow("Luminosité de l'anneau", p.brightness, 10..100, "%", 5, onDone = actions.brightness)
    }
}

@Composable
private fun AlarmSection(ui: DeviceUi, actions: DeviceActions) {
    val p = ui.prefs
    var mode by remember(p.alarmMode) { mutableStateOf(p.alarmMode) }
    var quick by remember(p.alarmSensitive) { mutableStateOf(p.alarmSensitive) }
    var taps by remember(ui.alarmCode) { mutableStateOf(ui.alarmCode ?: List(5) { false }) }
    var useCode by remember(ui.alarmCode) { mutableStateOf(ui.alarmCode != null) }
    val changed = mode != p.alarmMode || quick != p.alarmSensitive || (if (useCode) taps else null) != ui.alarmCode
    SectionTitle("Alarme antivol")
    Group {
        val armed = ui.alarm?.armed == true
        SettingRow(
            if (armed) "Alarme armée" else "Alarme désarmée",
            ui.alarm?.let { if (it.triggers > 0) "Déclenchements depuis le dernier armement : ${it.triggers}" else null },
        ) { FilledTonalButton({ actions.armAlarm(!armed) }) { Text(if (armed) "Désarmer" else "Armer") } }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        listOf(
            Triple(AlarmMode.MANUAL, "Armement à la main", "Avec le bouton ci-dessus ou le code tactile"),
            Triple(AlarmMode.ON_DISCONNECT, "À la déconnexion", "S'arme 5 s après la coupure avec le téléphone"),
            Triple(AlarmMode.PROXIMITY, "Quand je m'éloigne", "Selon la force du signal, et à la déconnexion"),
        ).forEach { (value, title, detail) ->
            SettingRow(title, detail, onClick = { mode = value }) { RadioButton(mode == value, null) }
        }
        SwitchRow("Réaction rapide", "Sirène après environ 8 s de mouvement au lieu de 14", quick) { quick = it }
        SwitchRow("Code tactile", "5 appuis sur le SmartHalo pour le désarmer, ou l'armer sans liaison avec le téléphone", useCode) {
            useCode = it
        }
        if (useCode) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                taps.forEachIndexed { i, long ->
                    TapKey(i, long, Modifier.weight(1f)) { taps = taps.toMutableList().also { it[i] = !long } }
                }
            }
            Text(
                "Touchez une case pour changer court en long. Sur le SmartHalo, un appui long dure plus de 0,3 s ; " +
                    "une pause d'une demi-seconde termine la saisie. Alarme armée, le cinquième essai faux déclenche " +
                    "la sirène : attendez alors 15 s sans toucher avant de saisir le bon code.",
                Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.padding(16.dp, 12.dp)) {
            BigButton("Enregistrer l'alarme", { actions.saveAlarm(mode, quick, if (useCode) taps else null) }, enabled = changed)
            Text(
                "Quand l'application se reconnecte, l'alarme se désarme toute seule.", Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Un appui du code : un point pour court, un trait pour long. */
@Composable
private fun TapKey(index: Int, long: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    Surface(
        onToggle, modifier.heightIn(min = 64.dp).semantics { contentDescription = "Appui ${index + 1} : ${if (long) "long" else "court"}" },
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = if (long) 30.dp else 12.dp, height = 12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
            Text(if (long) "long" else "court", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun PasswordSection(actions: DeviceActions) {
    var editing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    SectionTitle("Mot de passe")
    Group {
        SettingRow("Définir ou changer le mot de passe", "Empêche une autre personne de commander votre SmartHalo", onClick = { editing = true })
        SettingRow("Retirer le mot de passe", "Efface aussi le code d'alarme et le nom de l'appareil", onClick = { removing = true })
        Text(
            "Protection limitée : le fabricant a prévu une réinitialisation que toute personne à portée Bluetooth peut lancer.",
            Modifier.padding(16.dp, 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (editing) PasswordDialog({ editing = false }, actions.setPassword)
    if (removing) Confirm(
        "Retirer le mot de passe ?", "Le SmartHalo efface aussi les réglages de l'alarme et reprend le nom « smarthalo ».",
        "Retirer", danger = true, onDismiss = { removing = false }, onConfirm = actions.removePassword,
    )
}

@Composable
private fun PasswordDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val tooShort = first.length < 8
    val different = first != second
    @Composable
    fun field(value: String, onChange: (String) -> Unit, label: String) = OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    )
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Nouveau mot de passe") },
        text = {
            Column {
                Text("Au moins 8 caractères. Notez-le : il sera demandé sur un autre téléphone.")
                field(first, { first = it }, "Mot de passe")
                field(second, { second = it }, "Le même, pour vérifier")
                if (first.isNotEmpty() && tooShort) Text("Encore ${8 - first.length} caractère(s).")
                else if (second.isNotEmpty() && different) Text("Les deux saisies diffèrent.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton({ onSet(first); onDismiss() }, enabled = !tooShort && !different) { Text("Enregistrer") } },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun DeviceSection(ui: DeviceUi, actions: DeviceActions) {
    var renaming by remember { mutableStateOf(false) }
    var powering by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    SectionTitle("Appareil")
    Group {
        SettingRow("Tester l'anneau", "Joue l'animation de démarrage", onClick = actions.testRing)
        SettingRow("Renommer", onClick = { renaming = true })
        SwitchRow("Sons des appuis", checked = ui.prefs.touchSounds, onChange = actions.touchSounds)
        SettingRow("Calibrer la boussole", "Faites ensuite tourner le vélo sur lui-même", onClick = actions.calibrate)
        SwitchRow("Mode transport", "Éteint les lumières et coupe les messages vers le téléphone", ui.device?.travelMode == true, actions.travel)
        SettingRow("Éteindre le SmartHalo", onClick = { powering = true })
    }
    if (renaming) AlertDialog(
        onDismissRequest = { renaming = false }, title = { Text("Nom de l'appareil") },
        text = { OutlinedTextField(name, { if (it.toByteArray().size <= 19) name = it }, singleLine = true) },
        confirmButton = { TextButton({ actions.rename(name.trim()); renaming = false }, enabled = name.isNotBlank()) { Text("Renommer") } },
        dismissButton = { TextButton({ renaming = false }) { Text("Annuler") } },
    )
    if (powering) Confirm(
        "Éteindre le SmartHalo ?", "L'appareil s'arrête et la liaison est coupée.", "Éteindre",
        onDismiss = { powering = false }, onConfirm = actions.powerOff,
    )
}

@Composable
private fun RideSection(ui: DeviceUi, actions: DeviceActions) {
    val p = ui.prefs
    SectionTitle("Pendant la sortie")
    Group {
        Text("L'anneau affiche, hors guidage", Modifier.padding(16.dp, 10.dp, 16.dp, 0.dp), style = MaterialTheme.typography.bodyLarge)
        Choices(
            listOf(RideDisplay.SPEED to "Vitesse", RideDisplay.GOAL to "Objectif", RideDisplay.OFF to "Rien"),
            p.rideDisplay, { v -> actions.prefs { it.copy(rideDisplay = v) } },
        )
        SliderRow("Vitesse en bout de cadran", p.speedScaleKmh, 15..60, "km/h", 5) { v -> actions.prefs { it.copy(speedScaleKmh = v) } }
        SliderRow("Objectif de distance", p.goalKm, 0..100, "km", 1, zero = "aucun") { v -> actions.prefs { it.copy(goalKm = v) } }
        SliderRow("Poids, pour les calories", p.weightKg, 0..150, "kg", 1, zero = "non indiqué") { v -> actions.prefs { it.copy(weightKg = v) } }
        if (BuildConfig.PHONE_ALERTS) SwitchRow(
            "Alertes d'appels et de messages",
            if (p.phoneAlerts && !ui.alertsAllowed) "Accès aux notifications à accorder dans les réglages Android"
            else "L'anneau clignote. Le contenu des notifications n'est pas lu.",
            p.phoneAlerts && ui.alertsAllowed, actions.phoneAlerts,
        )
    }
}

@Composable
private fun SharingSection(ui: DeviceUi, actions: DeviceActions) {
    SectionTitle("Santé et confidentialité")
    Group {
        SettingRow(
            "Santé Connect",
            when {
                ui.health == HealthStatus.UNSUPPORTED -> "Indisponible sur ce téléphone"
                ui.health == HealthStatus.NEEDS_INSTALL -> "À installer ou mettre à jour"
                ui.healthAllowed -> "Autorisé. Toucher pour revoir les autorisations."
                else -> "Toucher pour autoriser l'écriture de vos sorties"
            },
            onClick = if (ui.health == HealthStatus.UNSUPPORTED) null else actions.health,
        )
        SwitchRow("Envoyer chaque sortie", "Dès la fin de la sortie", ui.prefs.autoHealth && ui.healthAllowed) { v ->
            if (v && !ui.healthAllowed) actions.health()
            actions.prefs { it.copy(autoHealth = v) }
        }
        SettingRow("Ce que l'application transmet", onClick = actions.privacy)
    }
}
