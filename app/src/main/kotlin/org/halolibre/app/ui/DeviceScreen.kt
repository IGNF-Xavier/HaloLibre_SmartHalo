package org.halolibre.app.ui

import org.halolibre.core.tr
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
        GuidanceSection(ui, actions)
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
                HaloDial(Ring.Off, tr("SmartHalo non connecté", "SmartHalo not connected"), Modifier.size(150.dp).align(Alignment.CenterHorizontally)) {
                    Glyph(R.drawable.ic_ring, null, Modifier.size(38.dp), MaterialTheme.colorScheme.outline)
                }
                Text(
                    link.problem ?: tr("Gardez le SmartHalo près du téléphone, bougez-le puis touchez-le pour le réveiller. S'il ne réagit toujours pas, branchez-le en USB.", "Keep the SmartHalo near the phone, move it, then tap it to wake it up. If it still does not react, plug it into USB."),
                    Modifier.fillMaxWidth().padding(vertical = 16.dp), textAlign = TextAlign.Center,
                    color = if (link.problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ui.hasSavedDevice) {
                    BigButton(tr("Reconnecter mon SmartHalo", "Reconnect my SmartHalo"), actions.reconnect)
                    TextButton(actions.search, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) { Text(tr("Chercher un autre appareil", "Look for another device")) }
                } else BigButton(tr("Chercher mon SmartHalo", "Find my SmartHalo"), actions.search, icon = R.drawable.ic_search)
            }
            is LinkState.Searching -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
                Text(if (link.found.isEmpty()) tr("Recherche en cours. Touchez le SmartHalo.", "Searching. Tap the SmartHalo.") else tr("Choisissez votre appareil.", "Choose your device."))
                link.found.forEach { f ->
                    Surface(
                        { actions.connect(f.address) }, Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) { SettingRow(f.name, if (f.rssi > -65) tr("Tout près", "Very close") else if (f.rssi > -80) tr("À portée", "In range") else tr("Signal faible", "Weak signal")) }
                }
                TextButton(actions.disconnect, Modifier.heightIn(min = 48.dp)) { Text(tr("Arrêter la recherche", "Stop searching")) }
            }
            is LinkState.Connecting -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
                Text("${link.step}…")
                TextButton(actions.disconnect, Modifier.heightIn(min = 48.dp)) { Text(tr("Annuler", "Cancel")) }
            }
            is LinkState.NeedPassword -> {
                Text(tr("Ce SmartHalo est protégé", "This SmartHalo is protected"), style = MaterialTheme.typography.titleLarge)
                Text(tr("Vous avez une minute pour saisir le mot de passe avant que l'appareil coupe la liaison.", "You have one minute to enter the password before the device drops the connection."), Modifier.padding(vertical = 8.dp))
                OutlinedTextField(
                    typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text(tr("Mot de passe", "Password")) }, singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    isError = link.rejected,
                    supportingText = if (link.rejected) ({ Text(tr("Mot de passe refusé.", "Wrong password.")) }) else null,
                    trailingIcon = { TextButton({ visible = !visible }) { Text(if (visible) tr("Masquer", "Hide") else tr("Voir", "Show")) } },
                )
                Spacer(Modifier.height(10.dp))
                BigButton(tr("Se connecter", "Connect"), { actions.password(typed.trim()); typed = "" }, enabled = typed.isNotBlank())
                TextButton({ confirmReset = true }, Modifier.heightIn(min = 48.dp)) { Text(tr("J'ai oublié le mot de passe", "I forgot the password")) }
            }
            is LinkState.Ready -> Unit
        }
    }
    if (confirmReset) Confirm(
        tr("Effacer le mot de passe oublié ?", "Erase the forgotten password?"),
        tr("Cette fonction est prévue par le fabricant. Après l'effacement, redémarrez le SmartHalo : jusque-là il demande encore ", "This feature was built in by the manufacturer. After erasing, restart the SmartHalo: until then it still asks for ") +
            tr("l'ancien mot de passe. Attention, toute personne à portée Bluetooth peut en faire autant.", "the old password. Note that anyone within Bluetooth range can do the same."),
        tr("Effacer", "Erase"), danger = true, onDismiss = { confirmReset = false }, onConfirm = actions.resetForgotten,
    )
}

@Composable
private fun Status(ui: DeviceUi, link: LinkState.Ready, actions: DeviceActions) {
    Group {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val battery = ui.device?.battery
            HaloDial(
                if (battery != null) Ring.Gauge(battery / 100f) else Ring.Ready, tr("Batterie du SmartHalo", "SmartHalo battery"),
                Modifier.size(104.dp),
            ) { Text(battery?.let { "$it %" } ?: "…", style = numeral(26)) }
            Column(Modifier.padding(start = 16.dp)) {
                Text(
                    when {
                        ui.device?.charging == true -> tr("En charge", "Charging")
                        ui.device?.plugged == true -> tr("Branché", "Plugged in")
                        else -> tr("Sur batterie", "On battery")
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    tr("Numéro ${link.info.serial}\nMicrologiciel ${link.info.firmware}", "Serial ${link.info.serial}\nFirmware ${link.info.firmware}"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(actions.disconnect, contentPadding = PaddingValues(0.dp)) { Text(tr("Déconnecter", "Disconnect")) }
            }
        }
        SettingRow(tr("Faire sonner le vélo", "Ring the bike"), tr("Pour le retrouver tout près", "To find it when you are nearby"), onClick = actions.findBike) { Glyph(R.drawable.ic_bell, null) }
        if (ui.prefs.parked != null) ParkedRow(ui, actions)
    }
}

@Composable
private fun ParkedRow(ui: DeviceUi, actions: DeviceActions) = SettingRow(
    tr("Dernier stationnement", "Last parking spot"), tr("Fin de la sortie du ${Format.day(ui.prefs.parkedAt).replaceFirstChar { it.lowercase() }}", "End of the ride on ${Format.day(ui.prefs.parkedAt)}"),
    onClick = actions.showParked,
) { Glyph(R.drawable.ic_pin, null) }

@Composable
private fun LightSection(ui: DeviceUi, actions: DeviceActions) {
    val p = ui.prefs
    SectionTitle(tr("Éclairage", "Lights"))
    Group {
        SwitchRow(
            tr("Feu avant", "Front light"), tr("Une fois allumé, il se met en veille à l'arrêt et revient quand vous roulez", "Once on, it sleeps when the bike stops and comes back when you ride"),
            ui.device?.frontEnabled == true, actions.frontLight,
        )
        SwitchRow(tr("Allumer la nuit", "Turn on at night"), tr("Au démarrage d'une sortie après le coucher du soleil, puis à la tombée de la nuit", "When a ride starts after sunset, then at nightfall"), p.autoLight) { v ->
            actions.prefs { it.copy(autoLight = v) }
        }
        Choices(
            listOf(FrontMode.STEADY to tr("Fixe", "Steady"), FrontMode.BLINK to tr("Clignotant", "Blinking"), FrontMode.STROBE to tr("Flashs", "Flashes")),
            p.frontMode, { actions.frontSettings(it, p.frontPower) },
        )
        if (p.frontMode != FrontMode.STEADY) Text(
            tr("Avant de rouler ainsi, vérifiez que la réglementation l'autorise.", "Before riding like this, check that the law allows it."), Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall, color = LocalSignal.current.warn,
        )
        SliderRow(tr("Puissance du feu", "Light power"), p.frontPower, 10..100, "%", 5) { actions.frontSettings(p.frontMode, it) }
        SliderRow(tr("Luminosité de l'anneau", "Ring brightness"), p.brightness, 10..100, "%", 5, onDone = actions.brightness)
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
    SectionTitle(tr("Alarme antivol", "Anti-theft alarm"))
    Group {
        val armed = ui.alarm?.armed == true
        SettingRow(
            if (armed) tr("Alarme armée", "Alarm armed") else tr("Alarme désarmée", "Alarm disarmed"),
            ui.alarm?.let { if (it.triggers > 0) tr("Déclenchements depuis le dernier armement : ${it.triggers}", "Times triggered since last armed: ${it.triggers}") else null },
        ) { FilledTonalButton({ actions.armAlarm(!armed) }) { Text(if (armed) tr("Désarmer", "Disarm") else tr("Armer", "Arm")) } }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        listOf(
            Triple(AlarmMode.MANUAL, tr("Armement à la main", "Manual arming"), tr("Avec le bouton ci-dessus ou le code tactile", "With the button above or the tap code")),
            Triple(AlarmMode.ON_DISCONNECT, tr("À la déconnexion", "On disconnection"), tr("S'arme 5 s après la coupure avec le téléphone", "Arms 5 s after losing the phone")),
            Triple(AlarmMode.PROXIMITY, tr("Quand je m'éloigne", "When I walk away"), tr("Selon la force du signal, et à la déconnexion", "Based on signal strength, and on disconnection")),
        ).forEach { (value, title, detail) ->
            SettingRow(title, detail, onClick = { mode = value }) { RadioButton(mode == value, null) }
        }
        SwitchRow(tr("Réaction rapide", "Quick reaction"), tr("Sirène après environ 8 s de mouvement au lieu de 14", "Siren after about 8 s of movement instead of 14"), quick) { quick = it }
        SwitchRow(tr("Code tactile", "Tap code"), tr("5 appuis sur le SmartHalo pour le désarmer, ou l'armer sans liaison avec le téléphone", "5 taps on the SmartHalo to disarm it, or to arm it with no phone connected"), useCode) {
            useCode = it
        }
        if (useCode) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                taps.forEachIndexed { i, long ->
                    TapKey(i, long, Modifier.weight(1f)) { taps = taps.toMutableList().also { it[i] = !long } }
                }
            }
            Text(
                tr("Touchez une case pour changer court en long. Sur le SmartHalo, un appui long dure plus de 0,3 s ; ", "Touch a box to switch between short and long. On the SmartHalo, a long tap lasts more than 0.3 s; ") +
                    tr("une pause d'une demi-seconde termine la saisie. Alarme armée, le cinquième essai faux déclenche ", "a half-second pause ends the entry. When armed, the fifth wrong attempt sets off ") +
                    tr("la sirène : attendez alors 15 s sans toucher avant de saisir le bon code.", "the siren: then wait 15 s without touching before entering the correct code."),
                Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.padding(16.dp, 12.dp)) {
            BigButton(tr("Enregistrer l'alarme", "Save alarm settings"), { actions.saveAlarm(mode, quick, if (useCode) taps else null) }, enabled = changed)
            Text(
                tr("Quand l'application se reconnecte, l'alarme se désarme toute seule.", "When the app reconnects, the alarm disarms itself."), Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Un appui du code : un point pour court, un trait pour long. */
@Composable
private fun TapKey(index: Int, long: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    Surface(
        onToggle, modifier.heightIn(min = 64.dp).semantics { contentDescription = tr("Appui ${index + 1} : ", "Tap ${index + 1}: ") + if (long) "long" else tr("court", "short") },
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = if (long) 30.dp else 12.dp, height = 12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
            Text(if (long) "long" else tr("court", "short"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun PasswordSection(actions: DeviceActions) {
    var editing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    SectionTitle(tr("Mot de passe", "Password"))
    Group {
        Text(
            tr(
                "Pour garder le SmartHalo allumé, définissez un mot de passe. Sans lui, il s'éteint après 8 h sans connexion au téléphone : il faut alors le brancher en USB. Avec, il reste allumé et continue d'utiliser sa batterie. Sans téléphone et au repos, le tactile se met en veille : bougez-le avant de le toucher.",
                "To keep the SmartHalo on, set a password. Without one, it powers off after 8 hours with no phone connection, and must then be plugged into USB. With one, it stays on and keeps using its battery. With no phone and at rest, touch goes to sleep: move it before tapping.",
            ),
            Modifier.padding(16.dp, 10.dp), style = MaterialTheme.typography.bodyMedium,
        )
        SettingRow(tr("Définir ou changer le mot de passe", "Set or change the password"), tr("Empêche une autre personne de commander votre SmartHalo", "Stops other people from controlling your SmartHalo"), onClick = { editing = true })
        SettingRow(tr("Retirer le mot de passe", "Remove the password"), tr("Efface aussi le code d'alarme et le nom de l'appareil", "Also erases the alarm code and device name"), onClick = { removing = true })
        Text(
            tr("Protection limitée : le fabricant a prévu une réinitialisation que toute personne à portée Bluetooth peut lancer.", "Limited protection: the manufacturer built in a reset that anyone within Bluetooth range can trigger."),
            Modifier.padding(16.dp, 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (editing) PasswordDialog({ editing = false }, actions.setPassword)
    if (removing) Confirm(
        tr("Retirer le mot de passe ?", "Remove the password?"), tr("Le SmartHalo efface aussi les réglages de l'alarme et reprend le nom « smarthalo ».", "The SmartHalo also erases the alarm settings and goes back to the name “smarthalo”."),
        tr("Retirer", "Remove"), danger = true, onDismiss = { removing = false }, onConfirm = actions.removePassword,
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
        onDismissRequest = onDismiss, title = { Text(tr("Nouveau mot de passe", "New password")) },
        text = {
            Column {
                Text(tr("Au moins 8 caractères. Notez-le : il sera demandé sur un autre téléphone.", "At least 8 characters. Write it down: another phone will ask for it."))
                field(first, { first = it }, tr("Mot de passe", "Password"))
                field(second, { second = it }, tr("Le même, pour vérifier", "Same again, to check"))
                if (first.isNotEmpty() && tooShort) Text(tr("Encore ${8 - first.length} caractère(s).", "${8 - first.length} more character(s)."))
                else if (second.isNotEmpty() && different) Text(tr("Les deux saisies diffèrent.", "The two entries differ."), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton({ onSet(first); onDismiss() }, enabled = !tooShort && !different) { Text(tr("Enregistrer", "Save")) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("Annuler", "Cancel")) } },
    )
}

@Composable
private fun DeviceSection(ui: DeviceUi, actions: DeviceActions) {
    var renaming by remember { mutableStateOf(false) }
    var powering by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    SectionTitle(tr("Appareil", "Device"))
    Group {
        SettingRow(tr("Tester l'anneau", "Test the ring"), tr("Joue l'animation de démarrage", "Plays the start-up animation"), onClick = actions.testRing)
        SettingRow(tr("Renommer", "Rename"), onClick = { renaming = true })
        SwitchRow(tr("Sons des appuis", "Tap sounds"), checked = ui.prefs.touchSounds, onChange = actions.touchSounds)
        SettingRow(tr("Calibrer la boussole", "Calibrate the compass"), tr("Faites ensuite tourner le vélo sur lui-même", "Then turn the bike around on itself"), onClick = actions.calibrate)
        SwitchRow(tr("Mode transport", "Travel mode"), tr("Éteint les lumières et coupe les messages vers le téléphone", "Turns the lights off and stops messages to the phone"), ui.device?.travelMode == true, actions.travel)
        SettingRow(tr("Éteindre le SmartHalo", "Power off the SmartHalo"), onClick = { powering = true })
    }
    if (renaming) AlertDialog(
        onDismissRequest = { renaming = false }, title = { Text(tr("Nom de l'appareil", "Device name")) },
        text = { OutlinedTextField(name, { if (it.toByteArray().size <= 19) name = it }, singleLine = true) },
        confirmButton = { TextButton({ actions.rename(name.trim()); renaming = false }, enabled = name.isNotBlank()) { Text(tr("Renommer", "Rename")) } },
        dismissButton = { TextButton({ renaming = false }) { Text(tr("Annuler", "Cancel")) } },
    )
    if (powering) Confirm(
        tr("Éteindre le SmartHalo ?", "Power off the SmartHalo?"), tr("L'application ne pourra pas le rallumer : il faudra le brancher en USB.", "The app will not be able to turn it back on: you will have to plug it into USB."), tr("Éteindre", "Power off"),
        onDismiss = { powering = false }, onConfirm = actions.powerOff,
    )
}

@Composable
private fun RideSection(ui: DeviceUi, actions: DeviceActions) {
    val p = ui.prefs
    SectionTitle(tr("Pendant la sortie", "During a ride"))
    Group {
        Text(tr("L'anneau affiche, hors guidage", "Without guidance, the ring shows"), Modifier.padding(16.dp, 10.dp, 16.dp, 0.dp), style = MaterialTheme.typography.bodyLarge)
        Choices(
            listOf(RideDisplay.SPEED to tr("Vitesse", "Speed"), RideDisplay.GOAL to tr("Objectif", "Goal"), RideDisplay.OFF to tr("Rien", "Nothing")),
            p.rideDisplay, { v -> actions.prefs { it.copy(rideDisplay = v) } },
        )
        SliderRow(tr("Vitesse en bout de cadran", "Speed at full dial"), p.speedScaleKmh, 15..60, "km/h", 5) { v -> actions.prefs { it.copy(speedScaleKmh = v) } }
        SliderRow(tr("Objectif de distance", "Distance goal"), p.goalKm, 0..100, "km", 1, zero = tr("aucun", "none")) { v -> actions.prefs { it.copy(goalKm = v) } }
        SliderRow(tr("Poids, pour les calories", "Weight, for calories"), p.weightKg, 0..150, "kg", 1, zero = tr("non indiqué", "not set")) { v -> actions.prefs { it.copy(weightKg = v) } }
        if (BuildConfig.PHONE_ALERTS) SwitchRow(
            tr("Alertes d'appels et de messages", "Call and message alerts"),
            if (p.phoneAlerts && !ui.alertsAllowed) tr("Accès aux notifications à accorder dans les réglages Android", "Grant notification access in Android settings")
            else tr("L'anneau clignote. Le contenu des notifications n'est pas lu.", "The ring flashes. Notification content is not read."),
            p.phoneAlerts && ui.alertsAllowed, actions.phoneAlerts,
        )
    }
}

@Composable
private fun GuidanceSection(ui: DeviceUi, actions: DeviceActions) {
    val p = ui.prefs
    SectionTitle(tr("Annonces de guidage", "Guidance announcements"))
    Group {
        SwitchRow(
            tr("Voix", "Voice"),
            tr("Les virages sont annoncés par la synthèse vocale du téléphone, écran éteint compris.", "Turns are spoken by your phone's text-to-speech, even with the screen off."),
            p.voice,
        ) { v -> actions.prefs { it.copy(voice = v) } }
        SwitchRow(
            tr("Vibrations", "Vibration"),
            tr("Deux impulsions pour tourner à droite, trois pour tourner à gauche.", "Two pulses to turn right, three to turn left."),
            p.vibration,
        ) { v -> actions.prefs { it.copy(vibration = v) } }
    }
}

@Composable
private fun SharingSection(ui: DeviceUi, actions: DeviceActions) {
    SectionTitle(tr("Santé et confidentialité", "Health and privacy"))
    Group {
        SettingRow(
            tr("Santé Connect", "Health Connect"),
            when {
                ui.health == HealthStatus.UNSUPPORTED -> tr("Indisponible sur ce téléphone", "Not available on this phone")
                ui.health == HealthStatus.NEEDS_INSTALL -> tr("À installer ou mettre à jour", "Needs to be installed or updated")
                ui.healthAllowed -> tr("Autorisé. Toucher pour revoir les autorisations.", "Allowed. Touch to review permissions.")
                else -> tr("Toucher pour autoriser l'écriture de vos sorties", "Touch to allow your rides to be written")
            },
            onClick = if (ui.health == HealthStatus.UNSUPPORTED) null else actions.health,
        )
        SwitchRow(tr("Envoyer chaque sortie", "Send every ride"), tr("Dès la fin de la sortie", "As soon as the ride ends"), ui.prefs.autoHealth && ui.healthAllowed) { v ->
            if (v && !ui.healthAllowed) actions.health()
            actions.prefs { it.copy(autoHealth = v) }
        }
        SettingRow(tr("Ce que l'application transmet", "What the app sends"), onClick = actions.privacy)
    }
}
