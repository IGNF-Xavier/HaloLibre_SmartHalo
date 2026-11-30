package org.halolibre.app.ui

import org.halolibre.core.tr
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.halolibre.app.R
import org.halolibre.app.ride.GuideMode
import org.halolibre.core.MapStyle
import org.halolibre.core.Place
import org.halolibre.core.Route

/** La destination ou le fichier choisi, et son itinéraire. */
data class Selection(
    val title: String,
    val detail: String = "",
    val place: Place? = null,
    val route: Route? = null,
    val loading: Boolean = false,
    val problem: String? = null,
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
    TextField(
        value = ui.query, onValueChange = actions.query, singleLine = true,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) actions.openSearch(true) },
        placeholder = { Text(tr("Où allez-vous ?", "Where to?")) },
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

@Composable
private fun RoutePanel(selection: Selection, actions: MapActions, modifier: Modifier) {
    Surface(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = 6.dp)) {
                    Text(selection.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (selection.detail.isNotEmpty()) Text(
                        selection.detail, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(actions.clear) { Glyph(R.drawable.ic_close, tr("Retirer la destination", "Remove destination")) }
            }
            Column(Modifier.padding(end = 8.dp)) {
                val route = selection.route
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
                    route != null -> {
                        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                            Figure("Distance", Format.km(route.length), "km")
                            Figure(tr("Environ", "About"), "${estimatedMinutes(route.length)}", "min")
                            Figure(tr("Virages", "Turns"), "${route.maneuvers.size}", "")
                        }
                        BigButton(tr("Démarrer le guidage", "Start guidance"), { actions.guide(GuideMode.TURNS) }, icon = R.drawable.ic_arrow)
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QuietButton(tr("Boussole", "Compass"), { actions.guide(GuideMode.COMPASS) }, Modifier.weight(1f), R.drawable.ic_locate)
                            QuietButton(tr("Exporter le GPX", "Export GPX"), actions.export, Modifier.weight(1f), R.drawable.ic_share)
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
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(ui: MapUi, actions: MapActions, modifier: Modifier = Modifier, map: @Composable (Modifier) -> Unit) {
    var choosingStyle by remember { mutableStateOf(false) }
    var panelHeight by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(modifier.fillMaxSize()) {
        map(Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
            SearchField(ui, actions)
            if (ui.searchOpen) {
                Surface(
                    Modifier.fillMaxWidth().padding(top = 8.dp).weight(1f, fill = false),
                    shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 8.dp,
                ) {
                    val showRecent = ui.query.length < 3
                    LazyColumn(Modifier.padding(vertical = 4.dp)) {
                        if (showRecent && ui.recent.isEmpty()) item {
                            Text(tr("Saisissez une adresse, une gare, un lieu.", "Type an address, a station, a place."), Modifier.padding(16.dp))
                        }
                        if (showRecent && ui.recent.isNotEmpty()) item {
                            Text(tr("Destinations récentes", "Recent destinations"), Modifier.padding(16.dp, 10.dp), style = MaterialTheme.typography.titleSmall)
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
            val lift = if (ui.selection != null) with(density) { panelHeight.toDp() } else 0.dp
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = lift + 36.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                @Composable
                fun tool(icon: Int, label: String, onClick: () -> Unit) = FilledTonalIconButton(
                    onClick, Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) { Glyph(icon, label) }
                tool(R.drawable.ic_layers, tr("Choisir le fond de carte", "Choose the base map")) { choosingStyle = true }
                tool(R.drawable.ic_import, tr("Importer un fichier GPX", "Import a GPX file"), actions.importGpx)
                tool(R.drawable.ic_locate, tr("Me situer", "Find me"), actions.locate)
            }
        }
        // Mention obligatoire de la source des données.
        Surface(
            Modifier.align(Alignment.BottomStart).padding(
                start = 8.dp, bottom = (if (ui.selection != null) with(density) { panelHeight.toDp() } else 0.dp) + 6.dp,
            ),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), shape = RoundedCornerShape(6.dp),
        ) { Text(ui.style.attribution, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall) }
        if (ui.selection != null && !ui.searchOpen) RoutePanel(
            ui.selection, actions,
            Modifier.align(Alignment.BottomCenter).then(Modifier.onHeight { panelHeight = it }),
        )
    }
    if (choosingStyle) StyleSheet(ui.style, actions.style) { choosingStyle = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StyleSheet(selected: MapStyle, choose: (MapStyle) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss) {
        Text(tr("Fond de carte", "Base map"), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        MapStyle.entries.forEach { style ->
            SettingRow(style.title, style.summary, onClick = { choose(style); onDismiss() }) {
                RadioButton(style == selected, null)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun Modifier.onHeight(report: (Int) -> Unit) =
    this.then(Modifier.onSizeChanged { report(it.height) })
