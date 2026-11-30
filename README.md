# HaloLibre

Application Android libre pour le **SmartHalo 1**, l'accessoire de vélo à anneau lumineux dont le fabricant a cessé son activité. Elle parle directement à l'appareil en Bluetooth : pas de compte, pas de serveur propre au projet.

> **État : version 0.1.0.** Le protocole a été validé sur un appareil réel avec une page web de prototype. L'application, elle, n'a été testée qu'avec un appareil et un GPS **simulés** : elle n'a pas encore tourné sur un téléphone. Voir la [liste des essais à faire](#essais-à-faire-sur-un-vrai-téléphone).

| Rouler | Guidage de nuit | Itinéraire | Sortie | SmartHalo |
|---|---|---|---|---|
| ![](docs/images/01-rouler.png) | ![](docs/images/02-guidage-nuit.png) | ![](docs/images/05-itineraire.png) | ![](docs/images/07-sortie-nuit.png) | ![](docs/images/11-appareil.png) |

*Images produites par les tests, avec des données d'exemple. La carte y est remplacée par un fond uni.*

## Installer

1. Copiez l'APK sur le téléphone (Android 8 ou plus récent) et ouvrez-le. Android demande d'autoriser l'installation depuis cette source.
2. Fermez la page web de prototype, nRF Connect et toute autre application reliée au SmartHalo.
3. Onglet **SmartHalo**, puis **Chercher mon SmartHalo**. Touchez l'appareil pour le réveiller.
4. S'il est protégé, saisissez le mot de passe. La clé de 64 caractères créée par la page web est acceptée telle quelle.

## Ce que fait l'application

- **Rouler** : vitesse, distance, durée, moyenne, objectif ; enregistrement écran éteint ; l'anneau affiche la vitesse ou l'objectif.
- **Carte** : suggestions d'adresses pendant la frappe en France (Géoplateforme), recherche mondiale sur demande, appui long pour choisir un point, itinéraire vélo, guidage virage par virage ou à la boussole, recalcul si vous sortez du trajet, **export et import GPX**.
- **Fonds de carte** : Plan IGN, photos aériennes IGN avec routes et noms, ou OpenFreeMap (monde entier).
- **Sorties sur la carte** : tracé complet, départ en vert, arrivée en rouge, carte à agrandir. Sans fond disponible, le tracé reste affiché seul.
- **Sorties** : historique, tracé, statistiques, envoi vers Santé Connect, export GPX et TCX.
- **SmartHalo** : éclairage (manuel ou à la nuit), luminosité de l'anneau, alarme et code tactile, mot de passe, nom, sons, boussole, mode transport, extinction, dernier stationnement.
- **Alertes** d'appels et de messages sur l'anneau pendant une sortie.
- **Tapotements** : chaque rythme d'appuis déclenche l'action de votre choix.

## Tapotements

Un appui est **long** s'il dure plus de 0,3 s. Une pause d'une demi-seconde termine le rythme. 8 appuis au maximum.

### Réglables dans l'application (onglet SmartHalo, « Tapotements »)

| Rythme d'origine | Action d'origine |
|---|---|
| Un court | Heure |
| Un long | Objectif, ou batterie sans objectif |
| Deux courts | Feu (fait par le SmartHalo lui-même) |

Vous pouvez changer ces actions et ajouter des rythmes. Actions : rien, heure, objectif, batterie, feu, mode du feu, affichage de l'anneau, arrêter le guidage, terminer la sortie. L'écran montre le dernier rythme reçu, pratique pour s'entraîner. Les actions sont exécutées par le téléphone : il faut qu'il soit connecté et que l'application tourne (c'est assuré pendant une sortie ; hors sortie, Android peut la mettre en veille).

Réattribuer le double appui demande au SmartHalo de ne plus commander le feu. Ce réglage disparaît à la déconnexion et l'application le renvoie à chaque connexion.

### Code d'alarme

- Toujours **5 appuis**, courts ou longs, à choisir dans « Alarme antivol ».
- Il **désarme** l'alarme à tout moment, et l'**arme** seulement sans liaison avec le téléphone (alarme désarmée et appareil en charge : le code est ignoré).
- Alarme armée, les quatre premiers essais faux sont tolérés ; le cinquième déclenche la sirène. **Attendez alors 15 s sans toucher**, puis saisissez le bon code.
- Reconnecter l'application désarme aussi l'alarme.
- Un rythme de l'application identique au code ne lui parvient jamais.

### Figés dans le micrologiciel

| Rythme | Effet |
|---|---|
| Deux courts, sans téléphone | Feu |
| 3 longs puis 4 courts | Démonstration (le même rythme l'arrête) |
| 4 longs puis 3 courts | Animation fixe (le même rythme l'arrête) |
| Court, court, court, long, court, court, court, long | Mélodie cachée |

## Anciennes fonctions et écarts

La liste des anciennes fonctions vient de la fiche Play Store, des notes de version et d'avis d'utilisateurs. Nous ne savons pas **lesquelles dépendaient des serveurs de SmartHalo**. La colonne « Internet » indique ce qu'exige la version actuelle.

| Ancienne fonction | HaloLibre 0.1 | Internet |
|---|---|---|
| Guidage virage par virage sur OpenStreetMap | Oui | Pour calculer et recalculer l'itinéraire |
| GPX | Import et export | Non |
| Éclairage automatique | Oui, au coucher du soleil (calculé sur le téléphone) ; éteint en fin de sortie | Non |
| Alarme antivol | Oui | Non |
| Objectifs, suivi d'activité | Objectif de distance et historique local | Non |
| Notifications d'appels, SMS, messages | Appels et messages, sans distinction de l'application d'origine | Non |
| Alertes météo | **Non** | |
| Strava | Par fichier, en quelques touches (pas d'envoi automatique) | Oui |
| Compte et synchronisation en ligne | **Non** | |
| Mise à jour du micrologiciel | **Non**, volontairement : aucun risque de rendre l'appareil inutilisable par ce biais | |
| Démarrage automatique d'une sortie | **Non**, la sortie se lance à la main | |

La boussole libre (cap au nord), la musique et les animations de démonstration de l'appareil n'ont pas d'écran dédié.

## Applications sportives et de santé

HaloLibre écrit dans **Santé Connect** une séance de type vélo avec son tracé, la distance, la vitesse, le dénivelé et, si le poids est renseigné, une estimation des calories. Un test vérifie que la bibliothèque officielle accepte ces enregistrements. **Écrire dans Santé Connect ne garantit pas qu'une autre application les reprenne** : cela reste à vérifier sur votre téléphone.

| Application | Ce que l'on sait (novembre 2026) |
|---|---|
| Samsung Health | [Se synchronise avec Santé Connect](https://developer.samsung.com/health/health-connect-faq.html), mais des utilisateurs signalent [depuis la mise à jour de juin 2026](https://r1.community.samsung.com/t5/samsung-health/samsung-health-not-reading-workouts-from-health-connect/td-p/38496029) qu'il ne reprend plus les séances d'autres applications. |
| Google Health (successeur de Google Fit) | [Annonce se connecter aux applications via Santé Connect](https://blog.google/products-and-platforms/products/google-health/google-health-app/). Google Fit [doit fermer](https://www.techrepublic.com/article/news-google-health-fitbit-ai-coach-fitbit-air/). La reprise du tracé n'est pas vérifiée. |
| Withings | [A annoncé son intégration à Santé Connect](https://android-developers.googleblog.com/2023/03/withings-reduces-data-sync-code-with--health-and-fitness-api-health-connect.html). La reprise des sorties vélo d'une autre application n'est pas vérifiée. |
| Strava | [Son aide](https://support.strava.com/en-us/articles/15401554-health-connect-and-strava) décrit l'envoi d'activités vers Santé Connect et la réception du poids, pas l'import d'activités. Utilisez **Envoyer sur Strava** : le GPX est enregistré, puis la page d'envoi s'ouvre. |

## Mot de passe et sécurité

- Le mot de passe protège contre les commandes d'un autre téléphone. Il est stocké chiffré sur le vôtre.
- **« J'ai oublié le mot de passe »** utilise la réinitialisation prévue dans le micrologiciel. **Toute personne à portée Bluetooth peut en faire autant** avec les informations publiques du micrologiciel : le mot de passe, et donc l'alarme, ne sont pas une protection forte. Utilisez toujours un vrai antivol.
- Après une réinitialisation, l'appareil garde l'ancien mot de passe en mémoire jusqu'à son **redémarrage complet**.
- Retirer le mot de passe efface aussi les réglages d'alarme et le nom de l'appareil.
- Le chiffrement de la liaison, défini par le fabricant, n'authentifie pas l'appareil. N'y réutilisez pas un mot de passe d'un autre service.
- Quand le téléphone se reconnecte, l'alarme se désarme.

## Données et services utilisés

Les sorties restent sur le téléphone tant que vous ne les exportez pas. L'application n'a ni publicité ni mesure d'audience. La désinstaller efface l'historique : exportez ce que vous voulez garder.

| Usage | Service | Ce qui est envoyé |
|---|---|---|
| Suggestions en France | [Géoplateforme (IGN)](https://geoservices.ign.fr/) | Texte saisi, position arrondie à environ 1 km |
| Recherche mondiale | [Nominatim](https://operations.osmfoundation.org/policies/nominatim/), sur appui d'un bouton | Texte saisi, zone arrondie |
| Itinéraire vélo | [routing.openstreetmap.de (FOSSGIS)](https://routing.openstreetmap.de/about.html) | Départ et arrivée |
| Fonds de carte | Géoplateforme (IGN) ou [OpenFreeMap](https://openfreemap.org/) | Zones affichées |

Les serveurs OpenStreetMap sont publics et destinés à un usage modéré (au plus une requête par seconde, appliqué par l'application). **Avant une diffusion large de l'application**, prévoyez vos propres serveurs ou l'accord des opérateurs, et relisez leurs conditions. Si une carte est fausse : [corrigez OpenStreetMap](https://www.openstreetmap.org/fixthemap).

Hors connexion, le guidage sur un itinéraire déjà calculé ou importé continue ; le fond de carte peut manquer et le recalcul est impossible.

## Essais à faire sur un vrai téléphone

À faire à pied ou à l'arrêt avant de compter sur l'application en roulant.

- [ ] Recherche, connexion, mot de passe, reconnexion après éloignement
- [ ] Feu et luminosité
- [ ] Tapotements : vérifier que « Dernier rythme reçu » s'affiche (**jamais essayé sur un appareil réel**, la page web de prototype ne les écoutait pas)
- [ ] Double appui réattribué : le feu ne doit plus réagir ; puis retour aux réglages d'origine
- [ ] Les trois fonds de carte, appui long, position, tracé de l'itinéraire
- [ ] Tracé d'une sortie sur la carte : cadrage, agrandissement, changement de fond, mode avion
- [ ] Sortie courte écran éteint : distance comparée à une référence, absence de coupure par l'économie de batterie
- [ ] Guidage : flèches de l'anneau à l'approche d'un virage, sortie volontaire du trajet
- [ ] Mode boussole
- [ ] Alarme : armement, code tactile, armement à la déconnexion
- [ ] Définir, retirer et réinitialiser le mot de passe
- [ ] Envoi vers Santé Connect, puis contrôle dans chaque application utilisée (séance, distance, vitesse, tracé)
- [ ] Envoi du GPX à Strava
- [ ] Alertes d'appel et de message

Si le système coupe l'enregistrement écran éteint, réglez la batterie de HaloLibre sur « Non restreinte » dans les réglages Android.

## Développer

Compilation, tests et signature : [docs/COMPILER.md](docs/COMPILER.md). Protocole Bluetooth : [docs/PROTOCOLE.md](docs/PROTOCOLE.md).

## Licence et origine

Code sous licence [MIT](LICENSE). Bibliothèques, police et services : [docs/licences/TIERS.md](docs/licences/TIERS.md).

Le protocole a été réimplémenté à partir de la lecture du micrologiciel publié après la fermeture de SmartHalo, [archivé par la communauté](https://github.com/SrPatinhas/smarthalo-firmware). Ce dépôt n'inclut pas ce micrologiciel ; il en reprend une constante nécessaire à la réinitialisation. Projet indépendant, sans lien avec SmartHalo ; les noms de produits appartiennent à leurs détenteurs.
