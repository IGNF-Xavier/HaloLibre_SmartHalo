package org.halolibre.app.ui

import org.halolibre.core.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.halolibre.app.R
import org.halolibre.app.map.MapMargins
import org.halolibre.app.ride.GuideMode
import org.halolibre.core.MapStyle
import org.halolibre.core.Place
import org.halolibre.core.Point
import org.halolibre.core.Profile
import org.halolibre.core.RouteKind
import org.halolibre.core.Route
import org.halolibre.core.SavedRoute

/** La destination ou le fichier choisi, et son itinéraire. */
data class Selection(
    val title: String,
    val detail: String = "",
    val place: Place? = null,
    val route: Route? = null,
    val loading: Boolean = false,
    val problem: String? = null,
    /** Renseignés quand le trajet affiché est enregistré. */
    val savedId: Long? = null,
    val savedTitle: String? = null,
    /** Les variantes proposées ; vide pour un fichier, un trajet enregistré ou le service de secours. */
    val options: List<RouteOption> = emptyList(),
    val chosen: Int = 0,
    /** D'autres variantes sont encore en cours de calcul. */
    val comparing: Boolean = false,
    /** Explique pourquoi une seule proposition est affichée. */
    val note: String? = null,
    /** Préférences de l'itinéraire affiché, reprises en cas de recalcul. */
    val kind: RouteKind? = null,
    /** Durée estimée par le service, en secondes. */
    val seconds: Int? = null,
    val profile: Profile? = null,
    val profileLoading: Boolean = false,
) {
    /** La variante [index] devient l'itinéraire affiché. */
    fun showing(index: Int): Selection {
        val o = options.getOrNull(index) ?: return this
        return copy(
            chosen = index, route = o.route, kind = o.kinds.first(), seconds = o.seconds, profile = o.profile,
            profileLoading = o.profileLoading, savedId = o.savedId, savedTitle = o.savedTitle,
        )
    }
}

/** Une variante proposée ; [kinds] en compte plusieurs quand elles suivent le même chemin. */
data class RouteOption(
    val kinds: List<RouteKind>,
    val route: Route,
    val seconds: Int? = null,
    val profile: Profile? = null,
    val profileLoading: Boolean = true,
    val savedId: Long? = null,
    val savedTitle: String? = null,
) {
    val title get() = kinds.joinToString(" · ") { it.title }
}

enum class Endpoint { ORIGIN, DESTINATION }

enum class LaunchOption {
    /** Un nouvel itinéraire de la position actuelle à l'arrivée. */
    FROM_HERE,
    /** Rejoindre le départ prévu, puis suivre le trajet préparé. */
    JOIN_START,
    /** Le trajet tel quel : proposé pour un fichier GPX. */
    AS_IS,
}

/** La question posée au lancement quand on n'est pas sur le trajet préparé. */
data class LaunchChoice(
    /** Distance jusqu'au départ du trajet, en mètres. */
    val toStart: Double,
    val position: Point,
    val imported: Boolean,
    /** Aller directement à l'arrivée a un sens (pas pour une boucle qui finit ici). */
    val direct: Boolean,
)

data class MapUi(
    val query: String = "",
    val searchOpen: Boolean = false,
    val searching: Boolean = false,
    val results: List<Place> = emptyList(),
    val recent: List<Place> = emptyList(),
    val searchNote: String? = null,
    val selection: Selection? = null,
    val style: MapStyle = MapStyle.IGN_PLAN,
    /** Départ choisi ; null signifie « Ma position ». */
    val origin: Place? = null,
    /** Le point que la recherche en cours remplit. */
    val searchFor: Endpoint = Endpoint.DESTINATION,
    /** Saisie d'un trajet complet : l'arrivée est demandée juste après le départ. */
    val planning: Boolean = false,
    /** Point attendu d'un appui long sur la carte. */
    val tapFor: Endpoint? = null,
    val launching: Boolean = false,
    val choice: LaunchChoice? = null,
    val saved: List<SavedRoute> = emptyList(),
)

data class MapActions(
    val query: (String) -> Unit = {},
    val openSearch: (Boolean) -> Unit = {},
    val worldSearch: () -> Unit = {},
    val pick: (Place) -> Unit = {},
    val clear: () -> Unit = {},
    val retry: () -> Unit = {},
    val guide: (GuideMode) -> Unit = {},
    val export: () -> Unit = {},
    val importGpx: () -> Unit = {},
    val style: (MapStyle) -> Unit = {},
    val locate: () -> Unit = {},
    val fixMap: () -> Unit = {},
    val plan: () -> Unit = {},
    val edit: (Endpoint) -> Unit = {},
    val myPosition: () -> Unit = {},
    val chooseOnMap: () -> Unit = {},
    val cancelTap: () -> Unit = {},
    val swap: () -> Unit = {},
    val launch: (LaunchOption) -> Unit = {},
    val dismissChoice: () -> Unit = {},
    val save: (String) -> Unit = {},
    val openSaved: (SavedRoute) -> Unit = {},
    val renameSaved: (Long, String) -> Unit = { _, _ -> },
    val deleteSaved: (Long) -> Unit = {},
    val choose: (Int) -> Unit = {},
)

/** Une attente assumée : le calcul d'itinéraire à vélo viendrait compléter les services de l'IGN. */
val GEOPF_WISH get() = tr(
    "Nous sommes fortement en attente d'un calcul d'itinéraire à vélo par la Géoplateforme.",
    "We are strongly awaiting bicycle routing from the Géoplateforme (IGN).",
)

/** Durée indicative à 16 km/h, allure tranquille en ville. */
fun estimatedMinutes(meters: Double) = maxOf(1, (meters / (16_000.0 / 60)).toInt())

@Composable
private fun PlaceRow(place: Place, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(R.drawable.ic_pin, null, Modifier.size(22.dp), MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(place.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (place.detail.isNotEmpty()) Text(
                place.detail, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchField(ui: MapUi, actions: MapActions) {
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    // Le clavier suit la recherche : ouvert pour saisir un point, fermé dès qu'il est choisi.
    LaunchedEffect(ui.searchOpen, ui.searchFor) {
        if (!ui.searchOpen) focus.clearFocus()
        else if (ui.planning || ui.selection != null) requester.requestFocus()
    }
    TextField(
        value = ui.query, onValueChange = actions.query, singleLine = true,
        modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { if (it.isFocused) actions.openSearch(true) },
        placeholder = {
            Text(if (ui.searchFor == Endpoint.ORIGIN) tr("D'où partez-vous ?", "Where from?") else tr("Où allez-vous ?", "Where to?"))
        },
        shape = CircleShape,
        leadingIcon = {
            if (ui.searchOpen) IconButton({ focus.clearFocus(); actions.openSearch(false) }) { Glyph(R.drawable.ic_back, tr("Fermer la recherche", "Close search")) }
            else Glyph(R.drawable.ic_search, null)
        },
        trailingIcon = {
            if (ui.searching) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            else if (ui.query.isNotEmpty()) IconButton({ actions.query("") }) { Glyph(R.drawable.ic_close, tr("Effacer", "Clear")) }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Search),
        // Le clavier se replie ; seul le bouton dédié interroge le service mondial.
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    )
}

/** Ligne d'action en tête de recherche : « Ma position », « Choisir sur la carte »… */
@Composable
private fun SearchAction(icon: Int, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, null, Modifier.size(22.dp), MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun EndpointRow(color: Color, role: String, value: String, compact: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = tr("Modifier", "Change"), onClick = onClick)
            // Sans son intitulé, la ligne le garde pour la lecture d'écran.
            .semantics { if (compact) contentDescription = tr("$role : $value", "$role: $value") }
            .heightIn(min = if (compact) 48.dp else 56.dp).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Les couleurs reprennent les points de la carte.
        Box(Modifier.size(14.dp).background(color, CircleShape))
        Spacer(Modifier.width(14.dp))
        Column {
            if (!compact) Text(role, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Départ et arrivée du trajet affiché, chacun modifiable d'un toucher. */
@Composable
private fun Endpoints(ui: MapUi, actions: MapActions, compact: Boolean) {
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 8.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                EndpointRow(LocalSignal.current.turn, tr("Départ", "From"), ui.origin?.title ?: tr("Ma position", "My location"), compact) {
                    actions.edit(Endpoint.ORIGIN)
                }
                HorizontalDivider(Modifier.padding(start = 44.dp))
                EndpointRow(MaterialTheme.colorScheme.error, tr("Arrivée", "To"), ui.selection!!.title, compact) { actions.edit(Endpoint.DESTINATION) }
            }
            Column(Modifier.padding(end = 4.dp)) {
                IconButton(actions.clear) { Glyph(R.drawable.ic_close, tr("Retirer le trajet", "Remove route")) }
                IconButton(actions.swap) { Glyph(R.drawable.ic_swap, tr("Inverser départ et arrivée", "Swap start and destination")) }
            }
        }
    }
}

@Composable
private fun TapPrompt(end: Endpoint, onCancel: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 8.dp,
    ) {
        Row(Modifier.padding(start = 18.dp, top = 10.dp, bottom = 10.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (end == Endpoint.ORIGIN) tr("Appuyez longuement sur la carte pour placer le départ.", "Long press the map to set the start.")
                else tr("Appuyez longuement sur la carte pour placer l'arrivée.", "Long press the map to set the destination."),
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
            )
            TextButton(onCancel, Modifier.heightIn(min = 48.dp)) { Text(tr("Annuler", "Cancel")) }
        }
    }
}

@Composable
private fun LaunchDialog(choice: LaunchChoice, actions: MapActions) {
    val distance = Format.distance(choice.toStart)
    AlertDialog(
        onDismissRequest = actions.dismissChoice,
        title = { Text(tr("Vous n'êtes pas sur ce trajet", "You are not on this route")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Son départ est à $distance d'ici.", "Its start is $distance from here."), Modifier.padding(bottom = 4.dp))
                if (choice.direct) BigButton(
                    tr("Partir d'ici vers l'arrivée", "Go from here to the destination"), { actions.launch(LaunchOption.FROM_HERE) },
                )
                QuietButton(
                    if (choice.imported) tr("Rejoindre le début de la trace, puis la suivre", "Go to the start of the track, then follow it")
                    else tr("Rejoindre le départ, puis suivre le trajet", "Go to the start, then follow the route"),
                    { actions.launch(LaunchOption.JOIN_START) }, Modifier.fillMaxWidth(),
                )
                // Une trace importée peut être rejointe en cours de route, sans calcul ni réseau.
                if (choice.imported) QuietButton(
                    tr("Démarrer la trace telle quelle", "Start the track as it is"), { actions.launch(LaunchOption.AS_IS) }, Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(actions.dismissChoice) { Text(tr("Annuler", "Cancel")) } },
    )
}

/** Saisie du titre d'un trajet, préremplie et sélectionnée pour être remplacée d'un seul geste. */
@Composable
private fun TitleDialog(heading: String, initial: String, action: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val requester = remember { FocusRequester() }
    fun confirm() { onDismiss(); onConfirm(value.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(heading) },
        text = {
            OutlinedTextField(
                value, { if (it.text.length <= SavedRoute.TITLE_LENGTH) value = it },
                Modifier.fillMaxWidth().focusRequester(requester), singleLine = true,
                label = { Text(tr("Nom du trajet", "Route name")) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
            )
            LaunchedEffect(Unit) { requester.requestFocus() }
        },
        confirmButton = { TextButton(::confirm) { Text(action) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("Annuler", "Cancel")) } },
    )
}

@Composable
private fun SavedRow(saved: SavedRoute, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(R.drawable.ic_route, null, Modifier.size(22.dp), MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(saved.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val from = saved.origin?.title
            val climb = saved.profile?.let { tr(" · D+ ${it.ascent.roundToInt()} m", " · up ${it.ascent.roundToInt()} m") }.orEmpty()
            val distance = "${Format.km(saved.route.length)} km$climb"
            Text(
                if (from == null) distance else tr("$distance, départ : $from", "$distance, from: $from"),
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton({ menu = true }) { Glyph(R.drawable.ic_more, tr("Options de ${saved.title}", "Options for ${saved.title}")) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(tr("Renommer", "Rename")) }, { menu = false; onRename() })
                DropdownMenuItem({ Text(tr("Supprimer", "Delete")) }, { menu = false; onDelete() })
            }
        }
    }
}

private fun minutes(seconds: Int?, meters: Double) = seconds?.let { maxOf(1, (it + 30) / 60) } ?: estimatedMinutes(meters)

@Composable
private fun OptionCard(option: RouteOption, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.width(150.dp).fillMaxHeight().selectable(selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(option.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${minutes(option.seconds, option.route.length)} min · ${Format.km(option.route.length)} km",
                style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            )
            val profile = option.profile
            Text(
                when {
                    profile != null -> tr("D+ ${profile.ascent.roundToInt()} m", "Up ${profile.ascent.roundToInt()} m")
                    option.profileLoading -> tr("D+ …", "Up …")
                    else -> tr("D+ inconnu", "Up: unknown")
                },
                style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            )
        }
    }
}

@Composable
private fun Proposals(selection: Selection, actions: MapActions, compact: Boolean) {
    val state = rememberLazyListState()
    // Deux lignes de titre et deux de chiffres, quelle que soit la taille de police du système.
    val cards = with(androidx.compose.ui.platform.LocalDensity.current) { 82.sp.toDp() } + 16.dp
    LazyRow(
        Modifier.fillMaxWidth().height(cards).selectableGroup(), state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 8.dp),
    ) {
        itemsIndexed(selection.options) { i, option -> OptionCard(option, i == selection.chosen) { actions.choose(i) } }
        if (selection.comparing) item {
            Column(Modifier.width(110.dp).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                Text(tr("Autres choix…", "More options…"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    // Sur un petit écran, la place va au profil.
    if (compact) return
    val option = selection.options.getOrNull(selection.chosen) ?: return
    Text(
        if (option.kinds.size == 1) option.kinds.first().hint
        else tr("Ces choix suivent le même chemin ici.", "These options follow the same way here."),
        Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Un geste vertical sur le panneau le déplie (vers le haut) ou le réduit (vers le bas). */
@Composable
private fun Modifier.swipePanel(onExpanded: (Boolean) -> Unit): Modifier {
    val change by rememberUpdatedState(onExpanded)
    return pointerInput(Unit) {
        val threshold = 32.dp.toPx()
        var moved = 0f
        detectVerticalDragGestures(
            onDragStart = { moved = 0f },
            onDragEnd = { if (moved <= -threshold) change(true) else if (moved >= threshold) change(false) },
        ) { pointer, delta -> pointer.consume(); moved += delta }
    }
}

/** La poignée du panneau : un toucher ou un glissement change sa taille. */
@Composable
private fun PanelHandle(expanded: Boolean, onExpanded: (Boolean) -> Unit) {
    val label = if (expanded) tr("Réduire le panneau", "Collapse the panel") else tr("Afficher le détail", "Show details")
    Column(
        Modifier.fillMaxWidth().testTag("poignee").swipePanel(onExpanded).clickable(onClickLabel = label) { onExpanded(!expanded) }
            .semantics { contentDescription = label }.heightIn(min = if (expanded) 44.dp else 24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(36.dp, 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        if (expanded) Text(
            tr("Voir la carte", "Show the map"), Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Les variantes en petit : de quoi comparer sans cacher la carte. */
@Composable
private fun OptionStrip(selection: Selection, actions: MapActions) {
    val colors = MaterialTheme.colorScheme
    val state = rememberLazyListState()
    LazyRow(
        Modifier.fillMaxWidth().selectableGroup(), state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(selection.options) { i, option ->
            val selected = i == selection.chosen
            Surface(
                Modifier.widthIn(max = 200.dp).selectable(selected, role = Role.RadioButton) { actions.choose(i) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
                contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(option.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${minutes(option.seconds, option.route.length)} min · ${Format.km(option.route.length)} km",
                        style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    )
                }
            }
        }
        if (selection.comparing) item { CircularProgressIndicator(Modifier.padding(horizontal = 12.dp).size(22.dp), strokeWidth = 2.5.dp) }
    }
}

/** Panneau réduit : le choix, le relief en une ligne ; tout le reste est à un toucher. */
@Composable
private fun RouteSummary(
    selection: Selection, route: Route, actions: MapActions, onExpanded: (Boolean) -> Unit, onSave: () -> Unit,
) {
    if (selection.options.isNotEmpty()) OptionStrip(selection, actions)
    else Text(
        "${Format.km(route.length)} km · ${minutes(selection.seconds, route.length)} min",
        style = MaterialTheme.typography.titleMedium,
    )
    selection.note?.let {
        Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = LocalSignal.current.warn)
    }
    val profile = selection.profile
    Row(
        Modifier.fillMaxWidth().swipePanel(onExpanded).clickable { onExpanded(true) }.heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                profile != null -> tr(
                    "D+ ${profile.ascent.roundToInt()} m · max ${profile.maxSlope.roundToInt()} %",
                    "Up ${profile.ascent.roundToInt()} m · max ${profile.maxSlope.roundToInt()}%",
                )
                selection.profileLoading -> tr("Calcul du relief…", "Computing elevation…")
                else -> tr("Relief inconnu", "Elevation unknown")
            },
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (selection.savedId == null) TextButton(onSave, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(tr("Enregistrer", "Save"), style = MaterialTheme.typography.titleSmall)
        } else Text(
            tr("Enregistré ✓", "Saved ✓"), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            tr("Détails", "Details"), Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun RoutePanel(
    ui: MapUi, selection: Selection, actions: MapActions, compact: Boolean, maxHeight: Dp,
    expanded: Boolean, onExpanded: (Boolean) -> Unit, modifier: Modifier,
) {
    Surface(
        modifier.fillMaxWidth().heightIn(max = maxHeight), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 12.dp,
    ) {
        var naming by remember { mutableStateOf(false) }
        if (naming) TitleDialog(
            if (selection.savedId == null) tr("Enregistrer le trajet", "Save route") else tr("Renommer le trajet", "Rename route"),
            selection.savedTitle ?: selection.title,
            if (selection.savedId == null) tr("Enregistrer", "Save") else tr("Renommer", "Rename"),
            { naming = false }, actions.save,
        )
        val route = selection.route
        val ready = route != null && !selection.loading && selection.problem == null
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = if (ready) 0.dp else 12.dp, bottom = 10.dp)) {
            if (ready) PanelHandle(expanded, onExpanded)
            // Le détail défile ; le bouton de départ reste toujours sous le pouce.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                // Pour un trajet calculé, départ et arrivée sont déjà affichés en haut de l'écran.
                if (selection.place == null) Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f).padding(top = 6.dp)) {
                        Text(
                            selection.title, style = MaterialTheme.typography.titleLarge,
                            maxLines = if (expanded || !ready) 2 else 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (selection.detail.isNotEmpty() && (expanded || !ready)) Text(
                            selection.detail, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(actions.clear) { Glyph(R.drawable.ic_close, tr("Retirer la destination", "Remove destination")) }
                }
                Column(Modifier.padding(end = 8.dp)) {
                    // Pour un fichier importé, le titre figure déjà dans l'en-tête.
                    val saved = selection.savedTitle
                    when {
                        selection.loading -> {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 20.dp))
                            Text(tr("Calcul de l'itinéraire vélo…", "Computing the bike route…"))
                        }
                        selection.problem != null -> {
                            Text(selection.problem, Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.error)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                QuietButton(tr("Réessayer", "Try again"), actions.retry, Modifier.weight(1f))
                                if (selection.place != null) QuietButton(tr("Boussole", "Compass"), { actions.guide(GuideMode.COMPASS) }, Modifier.weight(1f))
                            }
                        }
                        route != null && !expanded -> RouteSummary(selection, route, actions, onExpanded) { naming = true }
                        route != null -> {
                            if (saved != null) Row(
                                Modifier.fillMaxWidth().clickable(onClickLabel = tr("Renommer", "Rename")) { naming = true }.heightIn(min = 44.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    tr("Enregistré : $saved", "Saved: $saved"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(tr("Renommer", "Rename"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            if (selection.options.isNotEmpty()) Proposals(selection, actions, compact)
                            else Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                                Figure("Distance", Format.km(route.length), "km")
                                Figure(tr("Environ", "About"), "${minutes(selection.seconds, route.length)}", "min")
                                Figure(tr("Virages", "Turns"), "${route.maneuvers.size}", "")
                            }
                            selection.note?.let {
                                Text(it, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = LocalSignal.current.warn)
                            }
                            val profile = selection.profile
                            if (profile != null) ElevationChart(profile, Modifier.padding(top = 10.dp), height = if (compact) 40 else 60)
                            else Text(
                                if (selection.profileLoading) tr("Calcul du profil altimétrique…", "Computing the elevation profile…")
                                else tr("Profil altimétrique indisponible pour ce trajet.", "No elevation profile for this route."),
                                Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (ui.origin != null && !compact) Text(
                                tr("Pas encore au départ ? Au lancement, vous pourrez partir d'ici.", "Not at the start yet? When you begin, you can leave from where you are."),
                                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (saved == null) QuietButton(tr("Enregistrer", "Save"), { naming = true }, Modifier.weight(1.25f))
                                QuietButton(tr("Boussole", "Compass"), { actions.guide(GuideMode.COMPASS) }, Modifier.weight(1.1f))
                                QuietButton(tr("Exporter GPX", "Export GPX"), actions.export, Modifier.weight(1.25f))
                            }
                            // Mentions demandées par le service d'itinéraire.
                            if (selection.place != null) {
                                Text(
                                    tr("Itinéraire : FOSSGIS, © contributeurs OpenStreetMap", "Route: FOSSGIS, © OpenStreetMap contributors"),
                                    Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    tr("Corriger la carte", "Fix the map"), Modifier.clickable(onClick = actions.fixMap).padding(vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    GEOPF_WISH, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (ready) BigButton(
                if (ui.launching) tr("Préparation du guidage…", "Preparing guidance…") else tr("Démarrer le guidage", "Start guidance"),
                { actions.guide(GuideMode.TURNS) }, Modifier.padding(top = if (expanded) 8.dp else 2.dp, end = 8.dp), icon = R.drawable.ic_arrow, enabled = !ui.launching,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    ui: MapUi, actions: MapActions, modifier: Modifier = Modifier,
    /** La carte reçoit les marges à laisser libres, d'après la hauteur des cadres posés dessus. */
    map: @Composable (Modifier, MapMargins) -> Unit,
) {
    var choosingStyle by remember { mutableStateOf(false) }
    var panelHeight by remember { mutableIntStateOf(0) }
    var topHeight by remember { mutableIntStateOf(0) }
    // La carte d'abord : le panneau s'ouvre réduit, et le redevient pour un autre trajet.
    var expanded by remember(ui.selection?.title, ui.selection?.place?.point, ui.origin?.point) { mutableStateOf(false) }
    // Le cadrage suit le panneau réduit : le déplier ne déplace pas la carte.
    var reducedPanel by remember { mutableIntStateOf(0) }
    var reducedTop by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val height = maxHeight
        val compact = height < 640.dp
        val panelShown = ui.selection != null && !ui.searchOpen && ui.tapFor == null
        // Le tracé est cadré dans l'espace laissé libre ; s'il en reste trop peu, les marges se resserrent.
        val measured = with(density) {
            // La marge du haut compte l'espace autour du bandeau et la taille des points.
            val top = (if (panelShown && reducedTop > 0) reducedTop else topHeight).toDp().value.toInt() + 32
            val bottom = if (panelShown) (if (reducedPanel > 0) reducedPanel else panelHeight).toDp().value.toInt() + 36 else 110
            val room = (height.value.toInt() - 110).coerceAtLeast(0)
            if (top + bottom <= room) MapMargins(48, top, bottom)
            else MapMargins(32, top * room / (top + bottom), bottom * room / (top + bottom))
        }
        map(Modifier.fillMaxSize(), measured)
        val endpoints = ui.selection?.place != null && !ui.searchOpen && ui.tapFor == null
        val panel = ui.selection != null && !ui.searchOpen && ui.tapFor == null
        Column(Modifier.align(Alignment.TopCenter).padding(12.dp).onHeight { topHeight = it; if (!expanded) reducedTop = it }) {
            when {
                ui.tapFor != null -> TapPrompt(ui.tapFor, actions.cancelTap)
                endpoints -> Endpoints(ui, actions, compact = ui.selection?.route != null && !expanded)
                else -> SearchField(ui, actions)
            }
            // L'accès aux trajets gardés se voit sans avoir à ouvrir la recherche.
            if (!ui.searchOpen && ui.tapFor == null && ui.selection == null) {
                AssistChip(
                    { actions.openSearch(true) },
                    { Text(tr("Mes trajets", "My routes") + if (ui.saved.isEmpty()) "" else " (${ui.saved.size})") },
                    Modifier.padding(top = 4.dp).heightIn(min = 40.dp),
                    leadingIcon = { Glyph(R.drawable.ic_route, null, Modifier.size(18.dp)) },
                    shape = CircleShape,
                    colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    elevation = AssistChipDefaults.assistChipElevation(elevation = 4.dp),
                )
            }
            if (ui.searchOpen) {
                Surface(
                    Modifier.fillMaxWidth().padding(top = 8.dp).weight(1f, fill = false),
                    shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 8.dp,
                ) {
                    val showRecent = ui.query.length < 3
                    val choosingEnd = ui.planning || ui.selection?.place != null
                    var renaming by remember { mutableStateOf<SavedRoute?>(null) }
                    var deleting by remember { mutableStateOf<SavedRoute?>(null) }
                    renaming?.let { r ->
                        TitleDialog(tr("Renommer le trajet", "Rename route"), r.title, tr("Renommer", "Rename"), { renaming = null }) {
                            actions.renameSaved(r.id, it)
                        }
                    }
                    deleting?.let { r ->
                        Confirm(
                            tr("Supprimer ce trajet ?", "Delete this route?"),
                            tr("« ${r.title} » sera effacé de ce téléphone.", "“${r.title}” will be removed from this phone."),
                            tr("Supprimer", "Delete"), danger = true, onDismiss = { deleting = null }, onConfirm = { actions.deleteSaved(r.id) },
                        )
                    }
                    LazyColumn(Modifier.padding(vertical = 4.dp)) {
                        if (ui.planning && ui.searchFor == Endpoint.DESTINATION) item {
                            val from = ui.origin?.title ?: tr("Ma position", "My location")
                            Text(
                                tr("Départ : $from", "From: $from"), Modifier.padding(16.dp, 10.dp),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (showRecent && ui.searchFor == Endpoint.ORIGIN) item {
                            SearchAction(R.drawable.ic_locate, tr("Ma position", "My location"), actions.myPosition)
                        }
                        if (showRecent && choosingEnd) item {
                            SearchAction(R.drawable.ic_pin, tr("Choisir sur la carte", "Pick on the map"), actions.chooseOnMap)
                        }
                        if (showRecent && !choosingEnd) item {
                            SearchAction(R.drawable.ic_route, tr("Planifier un trajet entre deux points", "Plan a route between two points"), actions.plan)
                        }
                        if (showRecent && !choosingEnd) {
                            item {
                                Text(tr("Mes trajets", "My routes"), Modifier.padding(16.dp, 10.dp), style = MaterialTheme.typography.titleSmall)
                            }
                            if (ui.saved.isEmpty()) item {
                                Text(
                                    tr("Aucun trajet enregistré. Calculez un itinéraire, puis touchez Enregistrer.", "No saved route yet. Compute a route, then tap Save."),
                                    Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            items(ui.saved, key = { it.id }) { r ->
                                SavedRow(r, { actions.openSaved(r) }, { renaming = r }, { deleting = r })
                            }
                        }
                        if (showRecent && ui.recent.isEmpty()) item {
                            Text(tr("Saisissez une adresse, une gare, un lieu.", "Type an address, a station, a place."), Modifier.padding(16.dp))
                        }
                        if (showRecent && ui.recent.isNotEmpty()) item {
                            Text(tr("Lieux récents", "Recent places"), Modifier.padding(16.dp, 10.dp), style = MaterialTheme.typography.titleSmall)
                        }
                        items(if (showRecent) ui.recent else ui.results) { place -> PlaceRow(place) { actions.pick(place) } }
                        if (!showRecent) item {
                            ui.searchNote?.let { Text(it, Modifier.padding(16.dp, 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            TextButton(actions.worldSearch, Modifier.padding(horizontal = 6.dp).heightIn(min = 48.dp)) {
                                Text(tr("Chercher hors de France (OpenStreetMap)", "Search outside France (OpenStreetMap)"))
                            }
                        }
                    }
                }
            }
        }
        if (!ui.searchOpen) {
            val lift = if (panel) with(density) { panelHeight.toDp() } else 0.dp
            val routeShown = ui.selection != null || ui.tapFor != null
            // Place restante entre le cadre du haut et le panneau du bas.
            val free = height - lift - with(density) { topHeight.toDp() } - 24.dp
            val tools = buildList<Triple<Int, String, () -> Unit>> {
                if (!routeShown) add(Triple(R.drawable.ic_route, tr("Planifier un trajet", "Plan a route"), actions.plan))
                add(Triple(R.drawable.ic_layers, tr("Choisir le fond de carte", "Choose the base map")) { choosingStyle = true })
                if (!routeShown) add(Triple(R.drawable.ic_import, tr("Importer un fichier GPX", "Import a GPX file"), actions.importGpx))
                add(Triple(R.drawable.ic_locate, tr("Me situer", "Find me"), actions.locate))
            }
            @Composable
            fun buttons() = tools.forEach { (icon, label, onClick) ->
                FilledTonalIconButton(
                    onClick, Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) { Glyph(icon, label) }
            }
            val place = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = lift + 36.dp)
            // En colonne si la hauteur le permet, sinon en ligne ; jamais par-dessus le cadre du haut.
            if (free >= 62.dp * tools.size + 36.dp) Column(place, verticalArrangement = Arrangement.spacedBy(10.dp)) { buttons() }
            else if (free >= 96.dp) Row(place, horizontalArrangement = Arrangement.spacedBy(10.dp)) { buttons() }
        }
        // Mention obligatoire de la source des données.
        Surface(
            Modifier.align(Alignment.BottomStart).padding(
                start = 8.dp, bottom = (if (panel) with(density) { panelHeight.toDp() } else 0.dp) + 6.dp,
            ),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), shape = RoundedCornerShape(6.dp),
        ) { Text(ui.style.attribution, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall) }
        if (panel) {
            BackHandler(expanded) { expanded = false }
            RoutePanel(
                ui, ui.selection!!, actions, compact, height * if (compact) 0.58f else 0.62f,
                expanded, { expanded = it },
                Modifier.align(Alignment.BottomCenter).then(
                    Modifier.onHeight { panelHeight = it; if (!expanded) reducedPanel = it },
                ),
            )
        }
    }
    ui.choice?.let { LaunchDialog(it, actions) }
    if (choosingStyle) StyleSheet(ui.style, actions.style) { choosingStyle = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StyleSheet(selected: MapStyle, choose: (MapStyle) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss) {
        StyleChoices(selected) { choose(it); onDismiss() }
    }
}

/** La liste des fonds ; elle défile si l'écran est trop petit pour la montrer entière. */
@Composable
fun StyleChoices(selected: MapStyle, choose: (MapStyle) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(tr("Fond de carte", "Base map"), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        MapStyle.entries.forEach { style ->
            SettingRow(style.title, style.summary, onClick = { choose(style) }) {
                RadioButton(style == selected, null)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun Modifier.onHeight(report: (Int) -> Unit) =
    this.then(Modifier.onSizeChanged { report(it.height) })
