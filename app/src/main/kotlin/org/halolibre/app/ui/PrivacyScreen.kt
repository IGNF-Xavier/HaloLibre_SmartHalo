package org.halolibre.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val TOPICS = listOf(
    "Pas de compte" to "HaloLibre n'a ni serveur, ni publicité, ni mesure d'audience. Vos sorties restent sur le téléphone " +
        "tant que vous ne les exportez pas.",
    "Santé Connect" to "L'application écrit vos sorties : séance de vélo, tracé, distance, vitesse, dénivelé et, si vous avez " +
        "indiqué votre poids, une estimation des calories. Elle ne lit aucune donnée de santé.",
    "Recherche d'adresses" to "Le texte saisi est envoyé à la Géoplateforme (IGN), avec votre position arrondie à environ 1 km " +
        "pour classer les résultats. Le bouton « Chercher hors de France » l'envoie au service Nominatim d'OpenStreetMap.",
    "Itinéraires" to "Les points de départ et d'arrivée sont envoyés au serveur de calcul de l'association FOSSGIS " +
        "(routing.openstreetmap.de).",
    "Fonds de carte" to "Les zones affichées sont demandées à l'IGN ou à OpenFreeMap, selon le fond choisi.",
    "Notifications du téléphone" to "Si vous activez les alertes, seule la catégorie de la notification (appel ou message) est " +
        "lue. Son contenu et son expéditeur ne le sont pas.",
    "Mot de passe et code d'alarme" to "Ils sont enregistrés chiffrés sur ce téléphone.",
)

@Composable
fun PrivacyScreen(onClose: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text("Ce que l'application transmet", style = MaterialTheme.typography.headlineMedium)
            TOPICS.forEach { (title, text) ->
                Text(title, Modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(24.dp))
            BigButton("Fermer", onClose)
        }
    }
}
