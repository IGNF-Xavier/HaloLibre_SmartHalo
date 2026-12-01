# HaloLibre

**Français** · [English](README.en.md)

Application Android libre pour le **SmartHalo 1**, l'accessoire de vélo à anneau lumineux dont le fabricant a cessé son activité. Elle parle directement à l'appareil en Bluetooth : pas de compte, pas de serveur propre au projet.

**[Télécharger la dernière version](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest)** · Android 8 ou plus récent

> [!IMPORTANT]
> **La recherche d'adresses est conçue pour la France.** Les suggestions pendant la frappe viennent du géocodage de la [Géoplateforme (IGN)](https://geoservices.ign.fr/) et **ne couvrent que la France** : pour un lieu étranger, elles peuvent proposer des adresses françaises au nom proche.
>
> **Hors de France :** saisissez le lieu avec la ville et le pays, puis touchez **« Chercher hors de France (OpenStreetMap) »** sous la liste (la touche « Rechercher » du clavier ne lance pas cette recherche). Prenez le fond de carte **OpenFreeMap**, mondial. Vous pouvez aussi faire un **appui long sur la carte** ou **importer un fichier GPX**.

> [!IMPORTANT]
> **Nous sommes fortement en attente d'un calcul d'itinéraire à vélo par la Géoplateforme (IGN).** En attendant, les itinéraires viennent de serveurs publics OpenStreetMap (FOSSGIS).

| Rouler | Recherche | Itinéraire | Sortie | SmartHalo |
|---|---|---|---|---|
| ![Écran Rouler](docs/images/01-rouler.png) | ![Recherche d'une destination](docs/images/04-recherche.png) | ![Itinéraire](docs/images/05-itineraire.png) | ![Détail d'une sortie](docs/images/07-sortie-nuit.png) | ![Réglages du SmartHalo](docs/images/11-appareil.png) |

*Images avec des données d'exemple. La carte y est absente ou remplacée par un fond uni.*

## Fonctions

- **Rouler** : vitesse, distance, durée, moyenne, objectif ; enregistrement écran éteint.
- **Trajets** : plusieurs itinéraires avec profil altimétrique, guidage virage par virage ou à la boussole, recalcul, trajets enregistrés, import et export GPX.
- **Guidage** : sur l'anneau, en mode guidon sur le téléphone, à la voix et par vibrations.
- **Cartes** : Plan IGN, plan vélo IGN, photos aériennes IGN avec routes et noms, ou OpenFreeMap (monde entier).
- **Sorties** : historique avec tracé et statistiques, envoi vers Santé Connect, export GPX et TCX.
- **SmartHalo** : éclairage (manuel ou à la nuit), luminosité, alarme et code tactile, mot de passe, nom, sons, boussole, mode transport, extinction, dernier stationnement, tapotements.
- **Alertes** d'appels et de messages sur l'anneau (version avec alertes).
- **Langues** : français sur un téléphone en français, anglais sinon (réglable dans Android 13 ou plus récent).

## Installer

Deux fichiers sont proposés. **La seule différence : les alertes d'appels et de messages.** Dans leur nom, `x.y.z` est le numéro de version.

| Fichier | Installation | Alertes |
|---|---|---|
| `HaloLibre-x.y.z-sans-alertes.apk` | **Simple**, depuis le téléphone (recommandée) | Non |
| `HaloLibre-x.y.z.apk` | **Avancée**, avec un ordinateur | Oui |

La version avec alertes demande l'accès aux notifications. Google Play Protect peut, sur certains marchés, [bloquer l'installation d'une application hors boutique](https://developers.google.com/android/play-protect/warning-dev-guidance?hl=fr) qui déclare cet accès, lorsqu'elle est ouverte depuis un navigateur, une messagerie ou un gestionnaire de fichiers. Gardez Play Protect activé.

### Sans alertes (simple)

Sur le téléphone, téléchargez le fichier `-sans-alertes.apk` depuis la [dernière version](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest), ouvrez-le, autorisez l'installation depuis cette source si Android le demande, puis installez.

### Avec alertes (avancée)

Cette méthode passe par [ADB](https://developer.android.com/tools/adb), l'outil de Google pour les développeurs. **Son succès n'est pas garanti sur tous les téléphones.**

1. Sur l'ordinateur, téléchargez `HaloLibre-x.y.z.apk` et les [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), puis décompressez ces derniers.
2. Copiez l'APK dans le dossier `platform-tools`.
3. Sur le téléphone, dans « À propos du téléphone », touchez 7 fois « Numéro de build » (ou « Numéro de version » ; l'emplacement varie selon la marque).
4. Dans « Options pour les développeurs », activez « Débogage USB ».
5. Reliez le téléphone à l'ordinateur par un câble USB de données.
6. Ouvrez un terminal dans le dossier `platform-tools` et lancez :
   - Windows (PowerShell) : `.\adb install -r HaloLibre-x.y.z.apk`
   - macOS et Linux : `./adb install -r HaloLibre-x.y.z.apk`
7. Sur le téléphone, acceptez la demande de débogage. Si la commande avait déjà échoué, relancez-la. Elle doit afficher `Success`.
8. **Désactivez le débogage USB.**
9. Dans l'application, onglet **SmartHalo**, activez « Alertes d'appels et de messages » et accordez l'accès aux notifications.
10. Si Android grise cet accès : dans les réglages Android, ouvrez la fiche de HaloLibre, puis son menu, et choisissez [« Autoriser les paramètres restreints »](https://support.google.com/android/answer/12623953?hl=fr). Revenez ensuite à l'étape 9.

L'accès aux notifications permet techniquement de toutes les voir. HaloLibre n'en lit que la **catégorie** (appel ou message) : ni le texte, ni l'expéditeur. Pendant une sortie, l'anneau clignote 3 fois en bleu pour un appel et 2 fois en violet pour un message.

### Mettre à jour

Installez le nouveau fichier **par-dessus** l'ancien, **sans désinstaller** : la désinstallation efface l'historique et les trajets enregistrés. On peut passer d'une variante à l'autre de la même façon (vers celle avec alertes, par la méthode avancée). Les empreintes SHA-256 sont dans `SHA256SUMS.txt`.

## Mettre en route le SmartHalo

Il n'a pas de bouton marche.

1. **S'il ne réagit pas, bougez-le** (ou bougez le vélo), puis touchez-le. Sans téléphone connecté, le capteur tactile se met en veille environ 15 s après le dernier mouvement.
2. **S'il reste inerte, branchez-le en USB**, puis débranchez-le. Au besoin, laissez-le charger.
3. Fermez toute autre application reliée à l'appareil, puis, dans l'onglet **SmartHalo**, touchez **Chercher mon SmartHalo** (et saisissez son mot de passe s'il en a un).

> [!IMPORTANT]
> **Pour le garder allumé, définissez un mot de passe** (onglet SmartHalo). Sans mot de passe, il s'éteint après **8 h sans connexion au téléphone**. Avec, il reste allumé et continue d'utiliser sa batterie.

Il s'éteint aussi quand la batterie est vide, hors charge, ou avec le bouton « Éteindre le SmartHalo ». **Ce bouton ne permet pas de le rallumer** : éteint, l'appareil ne répond plus au toucher ni en Bluetooth. Ces comportements viennent du micrologiciel publié ; la version de votre appareil peut différer.

## Utiliser

| Plusieurs itinéraires | Mes trajets | Mode guidon |
|---|---|---|
| ![Choix d'itinéraire et profil](docs/images/25-variantes.png) | ![Mes trajets](docs/images/18-mes-trajets.png) | ![Mode guidon à l'approche d'un virage](docs/images/29-guidon-virage.png) |

### Préparer et suivre un trajet

- **Préparer** : dans l'onglet **Carte**, cherchez une destination (départ : votre position) ou touchez **Planifier un trajet** pour choisir les deux points, par une adresse ou un appui long.
- **Enregistrer** : le nom proposé est celui de la destination, modifiable. Les trajets sont sous **Mes trajets** et se suivent sans réseau (le fond de carte peut manquer).
- **Démarrer ailleurs qu'au départ** : avec « Ma position », l'itinéraire est recalculé ; sinon vous choisissez entre partir d'ici vers l'arrivée et rejoindre le départ (une trace GPX peut aussi être suivie telle quelle). Un nouveau calcul demande Internet et peut différer du trajet préparé.

### Itinéraires et profil altimétrique

Quatre préférences sont données au moteur [Valhalla](https://valhalla.github.io/valhalla/) : **Équilibré**, **Rapide** (accepte plus volontiers routes circulées et côtes), **Calme** (pistes, chemins, petites rues) et **Moins de côtes**. Il les pèse sans garantie : **« Calme » n'est pas une garantie de sécurité.** Les tracés identiques sont regroupés ; si le service ne répond pas, un seul itinéraire est proposé.

Touchez **Détails** pour le profil (orange à partir de 3 %, rouge au-delà de 6 %). Les altitudes viennent du fichier ou du trajet, sinon de la Géoplateforme (RGE ALTI), sinon du service d'itinéraire ; la source est indiquée et le dénivelé reste une **estimation**.

### Plan vélo IGN

<img src="docs/images/plan-velo.png" width="300" alt="Fond Plan vélo IGN avec un trajet surligné en rose">

*Rendu dans un navigateur, secteur Bastille – Austerlitz. Carte © IGN Géoplateforme ; itinéraire © contributeurs OpenStreetMap.*

Ce fond, pour la France, associe les tuiles vectorielles Plan IGN et BD TOPO de la Géoplateforme. Zoomez pour voir les détails.

| Couleur | Signification |
|---|---|
| Bleu, continu ou en tirets | Piste ou bande cyclable |
| Vert, continu ou en tirets | Voie verte ou aménagement mixte |
| Violet | Itinéraire cyclable |
| Rose | Votre trajet, placé sous le réseau cyclable |

Une ligne bleue ou verte dans la bande rose signale un aménagement suivi ou longé. C'est une lecture à l'œil : une piste voisine peut tomber dans la bande, et l'itinéraire (OpenStreetMap) peut différer du réseau affiché (IGN).

### Mode guidon et annonces

**Le mode guidon remplace l'anneau par l'écran du téléphone**, avec ou sans SmartHalo : grand anneau, vitesse et prochain virage. Ouvrez-le depuis l'onglet **Rouler** pendant une sortie ; hors sortie, **Démo du guidon** simule un trajet (×3) sans rien enregistrer. On peut y tapoter l'écran comme l'appareil, sauf pour commander le feu. Prévoyez un **support solide** et surveillez la **batterie**.

**La voix et les vibrations** (une courte à l'approche, puis deux pour la droite et trois pour la gauche) se règlent dans « Annonces de guidage ». En roulant, les vibrations peuvent passer inaperçues : essayez la voix sur le haut-parleur ou une enceinte fixée au vélo. **En France, [rien à l'oreille à vélo](https://interieur.gouv.fr/content/download/94729/739637/file/flyer-oreillettes.pdf)** : écouteurs et oreillettes qui émettent du son sont interdits. Ailleurs, vérifiez la règle locale.

### Tapotements

Un appui est **long** s'il dure plus de 0,3 s. Une pause d'une demi-seconde termine le rythme. 8 appuis au maximum.

#### Réglables dans l'application (onglet SmartHalo, « Tapotements »)

| Rythme d'origine | Action d'origine |
|---|---|
| Un court | Heure |
| Un long | Objectif, ou batterie sans objectif |
| Deux courts | Feu (fait par le SmartHalo lui-même) |

Vous pouvez changer ces actions et ajouter des rythmes. Actions : rien, heure, objectif, batterie, feu, mode du feu, affichage de l'anneau, arrêter le guidage, terminer la sortie. L'écran montre le dernier rythme reçu, pratique pour s'entraîner. Les actions sont exécutées par le téléphone : il faut qu'il soit connecté et que l'application tourne (c'est prévu pendant une sortie ; hors sortie, Android peut la mettre en veille).

Réattribuer le double appui demande au SmartHalo de ne plus commander le feu. Ce réglage disparaît à la déconnexion et l'application le renvoie à chaque connexion.

#### Code d'alarme

- Toujours **5 appuis**, courts ou longs, à choisir dans « Alarme antivol ».
- Il **désarme** l'alarme à tout moment, et l'**arme** seulement sans liaison avec le téléphone (alarme désarmée et appareil en charge : le code est ignoré).
- Alarme armée, les quatre premiers essais faux sont tolérés ; le cinquième déclenche la sirène. **Attendez alors 15 s sans toucher**, puis saisissez le bon code.
- Reconnecter l'application désarme aussi l'alarme.
- Un rythme de l'application identique au code ne lui parvient jamais.

#### Figés dans le micrologiciel

| Rythme | Effet |
|---|---|
| Deux courts, sans téléphone | Feu |
| 3 longs puis 4 courts | Démonstration (le même rythme l'arrête) |
| 4 longs puis 3 courts | Animation fixe (le même rythme l'arrête) |
| Court, court, court, long, court, court, court, long | Mélodie cachée |

Ces comportements viennent de la lecture du micrologiciel publié ; la version installée sur votre appareil peut différer.

## Applications sportives et de santé

HaloLibre écrit dans **Santé Connect** une séance de type vélo avec son tracé, la distance, la vitesse, le dénivelé et, si le poids est renseigné, une estimation des calories. **Écrire dans Santé Connect ne garantit pas qu'une autre application les reprenne** : cela reste à vérifier sur votre téléphone.

| Application | Ce que l'on sait (novembre 2026) |
|---|---|
| Samsung Health | [Se synchronise avec Santé Connect](https://developer.samsung.com/health/health-connect-faq.html), mais des utilisateurs signalent [depuis la mise à jour de juin 2026](https://r1.community.samsung.com/t5/samsung-health/samsung-health-not-reading-workouts-from-health-connect/td-p/38496029) qu'il ne reprend plus les séances d'autres applications. |
| Google Health (successeur de Google Fit) | [Annonce se connecter aux applications via Santé Connect](https://blog.google/products-and-platforms/products/google-health/google-health-app/). Google Fit [doit fermer](https://www.techrepublic.com/article/news-google-health-fitbit-ai-coach-fitbit-air/). La reprise du tracé n'est pas vérifiée. |
| Withings | [A annoncé son intégration à Santé Connect](https://android-developers.googleblog.com/2023/03/withings-reduces-data-sync-code-with--health-and-fitness-api-health-connect.html). La reprise des sorties vélo d'une autre application n'est pas vérifiée. |
| Strava | [Son aide](https://support.strava.com/en-us/articles/15401554-health-connect-and-strava) décrit l'envoi d'activités vers Santé Connect et la réception du poids, sans mentionner l'import d'activités. Utilisez **Envoyer sur Strava** : le GPX est enregistré, puis la page d'envoi s'ouvre. |

## Différences avec l'application d'origine

D'après la fiche Play Store, les notes de version et des avis d'utilisateurs, HaloLibre **ne propose pas** :

- les alertes météo ;
- le compte et la synchronisation en ligne ;
- la mise à jour du micrologiciel, volontairement, pour ne pas risquer de rendre l'appareil inutilisable ;
- le démarrage automatique d'une sortie ;
- d'écran dédié à la boussole libre, à la musique et aux animations de démonstration.

L'envoi vers Strava passe par un fichier. Les notifications se limitent aux appels et messages, sans distinction de l'application d'origine (version avec alertes).

## Mot de passe et sécurité

- Le mot de passe protège contre les commandes d'un autre téléphone. Il est stocké chiffré sur le vôtre.
- **« J'ai oublié le mot de passe »** utilise la réinitialisation prévue dans le micrologiciel. **Toute personne à portée Bluetooth peut en faire autant** avec les informations publiques du micrologiciel : le mot de passe, et donc l'alarme, ne sont pas une protection forte. Utilisez toujours un vrai antivol.
- Après une réinitialisation, l'appareil garde l'ancien mot de passe en mémoire jusqu'à son **redémarrage complet**.
- Retirer le mot de passe efface aussi les réglages d'alarme et le nom de l'appareil.
- Le chiffrement de la liaison, défini par le fabricant, n'authentifie pas l'appareil. N'y réutilisez pas un mot de passe d'un autre service.
- Quand le téléphone se reconnecte, l'alarme se désarme.

## Données et services utilisés

Les sorties et les trajets enregistrés restent sur le téléphone ; l'envoi des sorties (Santé Connect, GPX, TCX) se fait à votre demande ou selon le réglage d'envoi automatique. Les services de carte reçoivent les zones affichées, y compris celles d'une sortie que vous consultez. L'application n'a ni publicité ni mesure d'audience. La désinstaller efface l'historique et les trajets enregistrés : exportez ce que vous voulez garder.

| Usage | Service | Ce qui est envoyé |
|---|---|---|
| Suggestions en France | [Géoplateforme (IGN)](https://geoservices.ign.fr/) | Texte saisi, position arrondie à environ 1 km |
| Recherche hors de France | [Nominatim](https://operations.osmfoundation.org/policies/nominatim/), sur appui d'un bouton | Texte saisi, zone arrondie |
| Itinéraires vélo au choix | [valhalla1.openstreetmap.de (FOSSGIS)](https://valhalla1.openstreetmap.de/) | Départ, arrivée, préférences, et le nom « HaloLibre » |
| Itinéraire de secours | [routing.openstreetmap.de (FOSSGIS)](https://routing.openstreetmap.de/about.html) | Départ et arrivée |
| Profil altimétrique (France) | [Géoplateforme (IGN), calcul altimétrique](https://cartes.gouv.fr/aide/fr/guides-utilisateur/utiliser-les-services-de-la-geoplateforme/calcul-altimetrique/) | Des points pris le long du tracé |
| Annonces vocales | Moteur de synthèse vocale choisi dans Android | Les phrases à lire |
| Fonds de carte | Géoplateforme (IGN) ou [OpenFreeMap](https://openfreemap.org/) | Zones affichées |

Les serveurs OpenStreetMap sont publics et destinés à un usage modéré (au plus une requête par seconde, appliqué par l'application). **Avant une diffusion large de l'application**, prévoyez vos propres serveurs ou l'accord des opérateurs, et relisez les [conditions des serveurs FOSSGIS](https://fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen) (serveur unique, sans garantie de disponibilité). Si une carte est fausse : [corrigez OpenStreetMap](https://www.openstreetmap.org/fixthemap).

Hors connexion, le guidage sur un itinéraire déjà calculé ou importé continue ; le fond de carte peut manquer et le recalcul est impossible.

Si le système coupe l'enregistrement écran éteint, réglez la batterie de HaloLibre sur « Non restreinte » dans les réglages Android.

## Développer

Compilation, tests, signature et publication : [docs/COMPILER.md](docs/COMPILER.md). Protocole Bluetooth : [docs/PROTOCOLE.md](docs/PROTOCOLE.md).

## Licence et origine

Code sous licence [MIT](LICENSE). Bibliothèques, police et services : [docs/licences/TIERS.md](docs/licences/TIERS.md).

Le protocole a été réimplémenté à partir de la lecture du micrologiciel publié après la fermeture de SmartHalo, [archivé par la communauté](https://github.com/SrPatinhas/smarthalo-firmware). Ce dépôt n'inclut pas ce micrologiciel ; il en reprend une constante nécessaire à la réinitialisation. Projet indépendant, sans lien avec SmartHalo ; les noms de produits appartiennent à leurs détenteurs.
