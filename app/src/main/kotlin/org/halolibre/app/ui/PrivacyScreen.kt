package org.halolibre.app.ui

import org.halolibre.core.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private fun topics() = listOf(
    tr("Pas de compte", "No account") to tr("HaloLibre n'a ni serveur, ni publicité, ni mesure d'audience. Vos sorties restent sur le téléphone ", "HaloLibre has no server, no ads and no analytics. Your rides stay on the phone ") +
        tr("tant que vous ne les exportez pas.", "until you export them."),
    tr("Santé Connect", "Health Connect") to tr("L'application écrit vos sorties : séance de vélo, tracé, distance, vitesse, dénivelé et, si vous avez ", "The app writes your rides: cycling session, route, distance, speed, elevation gain and, if you have ") +
        tr("indiqué votre poids, une estimation des calories. Elle ne lit aucune donnée de santé.", "entered your weight, a calorie estimate. It reads no health data."),
    tr("Recherche d'adresses", "Address search") to tr("Le texte saisi est envoyé à la Géoplateforme (IGN), avec votre position arrondie à environ 1 km ", "What you type is sent to Géoplateforme (IGN, France), with your position rounded to about 1 km, ") +
        tr("pour classer les résultats. Le bouton « Chercher hors de France » l'envoie au service Nominatim d'OpenStreetMap.", "to rank the results. The “Search outside France” button sends it to OpenStreetMap's Nominatim service."),
    tr("Itinéraires", "Routes") to tr("Les points de départ et d'arrivée sont envoyés aux serveurs de calcul de l'association FOSSGIS ", "Start and destination are sent to the routing servers run by the FOSSGIS association ") +
        "(valhalla1.openstreetmap.de, routing.openstreetmap.de). " + GEOPF_WISH,
    tr("Profil altimétrique", "Elevation profile") to tr("Des points pris le long du tracé sont envoyés à la Géoplateforme (IGN) pour en connaître l'altitude. ", "Points taken along the route are sent to Géoplateforme (IGN, France) to get their elevation. ") +
        tr("Un fichier GPX qui contient déjà les altitudes n'est pas envoyé.", "A GPX file that already holds elevations is not sent."),
    tr("Annonces vocales", "Voice announcements") to tr("Les phrases sont confiées au moteur de synthèse vocale choisi dans les réglages Android.", "Sentences are handed to the text-to-speech engine chosen in Android settings."),
    tr("Trajets enregistrés", "Saved routes") to tr("Les trajets que vous enregistrez, avec leur départ et leur arrivée, restent sur ce téléphone.", "The routes you save, with their start and destination, stay on this phone."),
    tr("Fonds de carte", "Base maps") to tr("Les zones affichées sont demandées à l'IGN ou à OpenFreeMap, selon le fond choisi.", "The areas on screen are requested from IGN or OpenFreeMap, depending on the base map."),
    tr("Notifications du téléphone", "Phone notifications") to tr("Si vous activez les alertes, seule la catégorie de la notification (appel ou message) est ", "If you turn alerts on, only the notification category (call or message) is ") +
        tr("lue. Son contenu et son expéditeur ne le sont pas.", "read. Its content and sender are not."),
    tr("Mot de passe et code d'alarme", "Password and alarm code") to tr("Ils sont enregistrés chiffrés sur ce téléphone.", "They are stored encrypted on this phone."),
)

@Composable
fun PrivacyScreen(onClose: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text(tr("Ce que l'application transmet", "What the app sends"), style = MaterialTheme.typography.headlineMedium)
            topics().forEach { (title, text) ->
                Text(title, Modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(24.dp))
            BigButton(tr("Fermer", "Close"), onClose)
        }
    }
}
