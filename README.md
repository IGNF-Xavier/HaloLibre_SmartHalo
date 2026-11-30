# HaloLibre

**Français** · [English](README.en.md)

Application Android libre pour le **SmartHalo 1**, l'accessoire de vélo à anneau lumineux dont le fabricant a cessé son activité. Elle parle directement à l'appareil en Bluetooth : pas de compte, pas de serveur propre au projet.

**[Télécharger la dernière version](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest)** · Android 8 ou plus récent · interface en français et en anglais

> [!IMPORTANT]
> ## La recherche d'adresses est conçue pour la France
> Les **suggestions pendant la frappe** viennent du service de géocodage de la [Géoplateforme (IGN)](https://geoservices.ign.fr/). **Elles ne couvrent que la France.** Une recherche sur un lieu étranger peut afficher des adresses françaises au nom proche.
>
> **Hors de France, un contournement existe :**
> 1. Saisissez le lieu avec la ville et le pays.
> 2. Ignorez les suggestions et touchez **« Chercher hors de France (OpenStreetMap) »**, sous la liste. La touche « Rechercher » du clavier ne lance pas cette recherche.
> 3. Choisissez le résultat.
> 4. Pour le fond de carte, passez sur **OpenFreeMap**, qui couvre le monde entier.
>
> Vous pouvez aussi faire un **appui long sur la carte** pour choisir une destination, ou **importer un fichier GPX**.
>
> Exemple vérifié le 30 novembre 2026, par des requêtes directes aux services : pour « Gare centrale de Bruxelles », la Géoplateforme proposait des adresses françaises (« Allée de Bruxelles ») ; la recherche OpenStreetMap trouvait la gare, et le service d'itinéraire vélo (aujourd'hui celui de secours) répondait à Bruxelles. Le parcours complet dans l'application n'a pas été essayé hors de France.

> [!IMPORTANT]
> ## Itinéraire vélo : nous l'attendons de la Géoplateforme
> **Nous sommes fortement en attente d'un calcul d'itinéraire à vélo par la Géoplateforme (IGN).** HaloLibre s'appuie sur elle pour la recherche d'adresses, deux fonds de carte et le profil altimétrique. Pour calculer les itinéraires vélo, l'application passe par des serveurs publics OpenStreetMap (FOSSGIS). En novembre 2026, [la page de l'application Cartes IGN](https://www.ign.fr/telechargez-application-cartographique-cartes-ign) indique que le calcul d'itinéraire à vélo est à l'étude.

> [!NOTE]
> **Version expérimentale.** Le protocole Bluetooth a été validé sur un appareil réel avec un prototype. Les tests automatiques de l'application utilisent un appareil et un GPS **simulés**, et ne couvrent ni la carte ni le Bluetooth réel. Toutes les fonctions n'ont pas encore été vérifiées sur un téléphone : voir la [liste des essais](#essais-à-faire-sur-un-vrai-téléphone). Essayez à l'arrêt avant de compter dessus en roulant.

| Rouler | Recherche | Itinéraire | Sortie | SmartHalo |
|---|---|---|---|---|
| ![Écran Rouler](docs/images/01-rouler.png) | ![Recherche d'une destination](docs/images/04-recherche.png) | ![Itinéraire](docs/images/05-itineraire.png) | ![Détail d'une sortie](docs/images/07-sortie-nuit.png) | ![Réglages du SmartHalo](docs/images/11-appareil.png) |

*Images produites par les tests, avec des données d'exemple. La carte y est absente ou remplacée par un fond uni.*

## Nouveau dans la 0.4 : mode guidon, choix d'itinéraires, profil altimétrique

| Plusieurs itinéraires | Mode guidon | L'heure sur l'anneau |
|---|---|---|
| ![Choix d'itinéraire et profil](docs/images/25-variantes.png) | ![Mode guidon à l'approche d'un virage](docs/images/29-guidon-virage.png) | ![Heure sur l'anneau](docs/images/30-guidon-heure.png) |

### Mode guidon : le téléphone à la place de l'anneau

Écran noir, grand anneau lumineux, vitesse, consigne et distance au prochain virage, en portrait ou en paysage. **Il fonctionne avec ou sans SmartHalo.**

- **Ouvrir** : pendant une sortie, onglet **Rouler**, bouton **Mode guidon**.
- **Essayer sans bouger** : hors sortie, **Démo du guidon**. Un trajet est simulé en accéléré (×3), le long de l'itinéraire affiché sur la carte ou, à défaut, d'un parcours d'exemple. Rien n'est enregistré ni envoyé au SmartHalo.
- **L'anneau** reprend les couleurs que l'application envoie au SmartHalo : flèches de guidage, vitesse ou objectif, heure, batterie, et alertes dans la version avec alertes. Ses animations sont une **imitation** : elles n'ont pas été comparées côte à côte avec l'appareil.
- **Tapotements** : tapez l'écran avec les mêmes rythmes que sur l'appareil. Les actions qui demandent un SmartHalo (le feu, par exemple) restent sans effet s'il n'est pas là.
- L'écran reste allumé tant que le mode est ouvert : prévoyez un **support solide** et surveillez la **batterie** du téléphone.

### Voix et vibrations, pour le téléphone dans la poche

Pendant un guidage, le téléphone peut annoncer chaque virage à l'approche puis au moment de tourner, la sortie du trajet, le nouvel itinéraire et l'arrivée.

- **Voix** : synthèse vocale d'Android, la musique baisse le temps de l'annonce.
- **Vibrations** : une courte à l'approche ; au moment de tourner, **deux impulsions pour la droite, trois pour la gauche**.
- Les deux se règlent dans l'onglet SmartHalo (« Annonces de guidage ») ou en haut du mode guidon.

**Pas encore essayé sur un vrai téléphone**, écran éteint compris. Dans une poche, les vibrations peuvent passer inaperçues en roulant : essayez la voix sur le haut-parleur du téléphone ou sur une enceinte fixée au vélo. **En France, [rien à l'oreille à vélo](https://interieur.gouv.fr/content/download/94729/739637/file/flyer-oreillettes.pdf)** : écouteurs et oreillettes qui émettent du son sont interdits. Ailleurs, vérifiez la règle locale.

### Plusieurs itinéraires

| Proposition | Ce qui est demandé au calcul |
|---|---|
| **Équilibré** | Un compromis entre distance, circulation et relief |
| **Rapide** | Accepte plus volontiers les routes circulées et les côtes |
| **Calme** | Privilégie pistes, chemins et petites rues |
| **Moins de côtes** | Évite les côtes, quitte à allonger |

- Ce sont des **préférences** données au moteur [Valhalla](https://valhalla.github.io/valhalla/) : il les pèse, sans garantie. **« Calme » n'est pas une garantie de sécurité.**
- Il n'y a **pas d'option « touristique »** : le moteur ne propose pas ce réglage, et nous n'avons pas voulu en simuler un.
- Quand deux préférences donnent le même tracé, il n'apparaît qu'une fois. Les autres tracés sont en gris sur la carte.
- Si le service des variantes ne répond pas, l'application propose **un seul itinéraire**, comme dans la version 0.3.
- Le format des échanges a été vérifié avec la documentation officielle de Valhalla et testé avec des réponses simulées, **jamais avec le serveur réel**.

### Profil altimétrique

Montée et descente cumulées, plus forte pente et courbe à explorer du doigt (orange à partir de 3 %, rouge au-delà de 6 %). Il accompagne chaque itinéraire, les trajets enregistrés et les fichiers GPX.

Les altitudes viennent, dans l'ordre : du fichier ou du trajet s'il en contient assez (rien n'est alors envoyé), sinon du **calcul altimétrique de la Géoplateforme (IGN, RGE ALTI)**, sinon du service d'itinéraire. La source est écrite sous la courbe. Le dénivelé reste une **estimation**.

## Langues

L'application est **en français** sur un téléphone réglé en français, et **en anglais** dans les autres cas : écrans, messages, indications de guidage, dates et nombres. Sur Android 13 ou plus récent, la langue de HaloLibre peut aussi être choisie dans les réglages Android. Après un changement de langue, un itinéraire déjà calculé garde ses indications jusqu'au calcul suivant. Les noms de lieux et leur nature viennent des services de recherche et peuvent rester dans leur langue d'origine.

## Installer

Chaque version est proposée en deux fichiers. **La seule différence : les alertes d'appels et de messages sur l'anneau.**

| Fichier | Installation | Alertes |
|---|---|---|
| `HaloLibre-0.4.0-sans-alertes.apk` | **Simple**, depuis le téléphone (recommandée) | Non |
| `HaloLibre-0.4.0.apk` | **Avancée**, avec un ordinateur | Oui |

La version avec alertes demande l'accès aux notifications. Google Play Protect peut, sur certains marchés, [bloquer l'installation d'une application hors boutique](https://developers.google.com/android/play-protect/warning-dev-guidance?hl=fr) qui déclare cet accès, lorsqu'elle est ouverte depuis un navigateur, une messagerie ou un gestionnaire de fichiers. Gardez Play Protect activé.

### Installation simple : sans alertes

1. Sur le téléphone, ouvrez la [page de la dernière version](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest).
2. Téléchargez `HaloLibre-0.4.0-sans-alertes.apk`.
3. Ouvrez le fichier téléchargé.
4. Si Android le demande, autorisez l'installation depuis cette source, puis installez.

### Installation avancée : avec alertes

Cette méthode passe par [ADB](https://developer.android.com/tools/adb), l'outil de Google pour les développeurs. **Son succès n'est pas garanti sur tous les téléphones.**

1. Sur l'ordinateur, téléchargez `HaloLibre-0.4.0.apk` et les [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), puis décompressez ces derniers.
2. Copiez l'APK dans le dossier `platform-tools`.
3. Sur le téléphone, dans « À propos du téléphone », touchez 7 fois « Numéro de build » (ou « Numéro de version » ; l'emplacement varie selon la marque).
4. Dans « Options pour les développeurs », activez « Débogage USB ».
5. Reliez le téléphone à l'ordinateur par un câble USB de données.
6. Ouvrez un terminal dans le dossier `platform-tools` et lancez :
   - Windows (PowerShell) : `.\adb install -r HaloLibre-0.4.0.apk`
   - macOS et Linux : `./adb install -r HaloLibre-0.4.0.apk`
7. Sur le téléphone, acceptez la demande de débogage. Si la commande avait déjà échoué, relancez-la. Elle doit afficher `Success`.
8. **Désactivez le débogage USB.**
9. Dans l'application, onglet **SmartHalo**, activez « Alertes d'appels et de messages » et accordez l'accès aux notifications.
10. Si Android grise cet accès : dans les réglages Android, ouvrez la fiche de HaloLibre, puis son menu, et choisissez [« Autoriser les paramètres restreints »](https://support.google.com/android/answer/12623953?hl=fr). Revenez ensuite à l'étape 9.

L'accès aux notifications permet techniquement de toutes les voir. HaloLibre n'en lit que la **catégorie** (appel ou message) : ni le texte, ni l'expéditeur. Pendant une sortie, l'anneau clignote 3 fois en bleu pour un appel et 2 fois en violet pour un message.

### Changer de version ou mettre à jour

Les deux fichiers ont le même identifiant et la même clé de signature : installez l'un **par-dessus** l'autre, **sans désinstaller**. Désinstaller efface l'historique des sorties et les trajets enregistrés. La version sans alertes se remplace par la version complète avec la méthode avancée.

Pour contrôler un téléchargement, comparez son empreinte SHA-256 à celle du fichier `SHA256SUMS.txt` de la version.

### Première connexion

1. Fermez toute autre application reliée au SmartHalo (nRF Connect, par exemple).
2. Onglet **SmartHalo**, puis **Chercher mon SmartHalo**. Touchez l'appareil pour le réveiller.
3. S'il est protégé, saisissez le mot de passe.

## Préparer, enregistrer et lancer un trajet

**Préparer.** Onglet **Carte**, bouton **Planifier un trajet** (ou, dans la recherche, « Planifier un trajet entre deux points »). Choisissez le départ puis l'arrivée : une adresse, « Ma position » pour le départ, ou un point désigné par un appui long (« Choisir sur la carte »). Le départ et l'arrivée restent affichés en haut : touchez-en un pour le modifier, ou le bouton ⇅ pour préparer le retour. Si vous cherchez directement une destination, le trajet part de votre position.

**Enregistrer.** Touchez **Enregistrer** sous le trajet. Le nom proposé est celui de la destination ; remplacez-le si vous le souhaitez, et renommez-le plus tard au besoin. Les trajets se retrouvent sous **Mes trajets** en touchant la barre « Où allez-vous ? » ; le menu ⋮ permet de renommer ou de supprimer. Un trajet enregistré garde son tracé sur le téléphone : il se rouvre et se suit sans réseau (le fond de carte peut manquer). S'il a été calculé depuis « Ma position », c'est le point de départ de ce calcul qui est gardé.

**Lancer.** Au moment de démarrer le guidage, l'application regarde où vous êtes.

| Situation | Ce qui se passe |
|---|---|
| Vous êtes sur le trajet (à quelques dizaines de mètres) | Le guidage le suit tel quel |
| Ailleurs, avec « Ma position » comme départ | L'itinéraire est recalculé d'ici vers l'arrivée |
| Ailleurs, avec un départ choisi ou un trajet enregistré | Vous choisissez : **Partir d'ici vers l'arrivée**, ou **Rejoindre le départ, puis suivre le trajet** |
| Ailleurs, avec un fichier GPX | Mêmes choix, plus **Démarrer la trace telle quelle** |
| Position pas encore connue | Le guidage suit le trajet affiché |

« Partir d'ici » calcule un nouvel itinéraire, qui peut différer du trajet préparé. Les calculs demandent Internet. Le mode **Boussole** pointe directement vers l'arrivée, sans cette question.

| Départ et arrivée | Mes trajets | Au lancement |
|---|---|---|
| ![Départ et arrivée](docs/images/16-trajet-prepare.png) | ![Mes trajets](docs/images/18-mes-trajets.png) | ![Choix au lancement](docs/images/24-lancement.png) |

## Ce que fait l'application

- **Rouler** : vitesse, distance, durée, moyenne, objectif ; enregistrement écran éteint ; l'anneau affiche la vitesse ou l'objectif.
- **Mode guidon** : grand anneau sur le téléphone, avec ou sans SmartHalo, et démonstration.
- **Annonces** : voix et vibrations à l'approche des virages.
- **Carte** : plusieurs itinéraires au choix, profil altimétrique, trajet entre deux points au choix, trajets enregistrés, suggestions d'adresses en France, recherche hors de France sur demande, appui long pour choisir un point, itinéraire vélo, guidage virage par virage ou à la boussole, recalcul si vous sortez du trajet, **export et import GPX**.
- **Fonds de carte** : Plan IGN, photos aériennes IGN avec routes et noms, ou OpenFreeMap (monde entier).
- **Sorties** : historique, tracé sur la carte (départ en vert, arrivée en rouge, carte à agrandir), statistiques, envoi vers Santé Connect, export GPX et TCX. Tant que le fond de carte n'est pas chargé, le tracé s'affiche seul.
- **SmartHalo** : éclairage (manuel ou à la nuit), luminosité de l'anneau, alarme et code tactile, mot de passe, nom, sons, boussole, mode transport, extinction, dernier stationnement.
- **Alertes** d'appels et de messages sur l'anneau pendant une sortie (version avec alertes).
- **Tapotements** : attribuez des actions aux rythmes d'appuis de votre choix.
- **Langues** : français et anglais.

## Tapotements

Un appui est **long** s'il dure plus de 0,3 s. Une pause d'une demi-seconde termine le rythme. 8 appuis au maximum.

### Réglables dans l'application (onglet SmartHalo, « Tapotements »)

| Rythme d'origine | Action d'origine |
|---|---|
| Un court | Heure |
| Un long | Objectif, ou batterie sans objectif |
| Deux courts | Feu (fait par le SmartHalo lui-même) |

Vous pouvez changer ces actions et ajouter des rythmes. Actions : rien, heure, objectif, batterie, feu, mode du feu, affichage de l'anneau, arrêter le guidage, terminer la sortie. L'écran montre le dernier rythme reçu, pratique pour s'entraîner. Les actions sont exécutées par le téléphone : il faut qu'il soit connecté et que l'application tourne (c'est prévu pendant une sortie ; hors sortie, Android peut la mettre en veille).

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

Ces comportements viennent de la lecture du micrologiciel publié ; la version installée sur votre appareil peut différer.

## Anciennes fonctions et écarts

La liste des anciennes fonctions vient de la fiche Play Store, des notes de version et d'avis d'utilisateurs. Nous ne savons pas **lesquelles dépendaient des serveurs de SmartHalo**. La colonne « Internet » indique ce qu'exige la version actuelle.

| Ancienne fonction | HaloLibre 0.4 | Internet |
|---|---|---|
| Guidage virage par virage sur OpenStreetMap | Oui | Pour calculer et recalculer l'itinéraire |
| GPX | Import et export | Non |
| Éclairage automatique | Oui, au coucher du soleil (calculé sur le téléphone) ; éteint en fin de sortie | Non |
| Alarme antivol | Oui | Non |
| Objectifs, suivi d'activité | Objectif de distance et historique local | Non |
| Notifications d'appels, SMS, messages | Version avec alertes : appels et messages, sans distinction de l'application d'origine | Non |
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
| Strava | [Son aide](https://support.strava.com/en-us/articles/15401554-health-connect-and-strava) décrit l'envoi d'activités vers Santé Connect et la réception du poids, sans mentionner l'import d'activités. Utilisez **Envoyer sur Strava** : le GPX est enregistré, puis la page d'envoi s'ouvre. |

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

## Essais à faire sur un vrai téléphone

À faire à pied ou à l'arrêt avant de compter sur l'application en roulant.

- [ ] Recherche, connexion, mot de passe, reconnexion après éloignement
- [ ] Feu et luminosité
- [ ] Tapotements : vérifier que « Dernier rythme reçu » s'affiche (le prototype ne les écoutait pas)
- [ ] Double appui réattribué : le feu ne doit plus réagir ; puis retour aux réglages d'origine
- [ ] Les trois fonds de carte, appui long, position, tracé de l'itinéraire
- [ ] Trajet entre deux points, départ placé sur la carte, inversion, clavier qui s'ouvre et se ferme au bon moment
- [ ] Enregistrer, renommer, supprimer un trajet ; le rouvrir en mode avion
- [ ] Lancement sur le trajet, puis loin du départ : essayer les deux choix, y compris dehors avec un GPS réel
- [ ] Tracé d'une sortie sur la carte : cadrage, agrandissement, changement de fond, mode avion
- [ ] Sortie courte écran éteint : distance comparée à une référence, absence de coupure par l'économie de batterie
- [ ] Guidage : flèches de l'anneau à l'approche d'un virage, sortie volontaire du trajet
- [ ] Mode boussole
- [ ] Alarme : armement, code tactile, armement à la déconnexion
- [ ] Définir, retirer et réinitialiser le mot de passe
- [ ] Envoi vers Santé Connect, puis contrôle dans chaque application utilisée (séance, distance, vitesse, tracé)
- [ ] Envoi du GPX à Strava
- [ ] Alertes d'appel et de message
- [ ] Plusieurs itinéraires avec le serveur réel : au moins deux propositions, tracés cohérents, indications de virage justes
- [ ] Profil altimétrique en France (source IGN) : comparaison avec un relief connu
- [ ] Mode guidon : lisibilité en plein soleil, portrait et paysage, tapotements à l'écran
- [ ] Voix et vibrations, écran allumé puis éteint, téléphone sur le guidon puis dans la poche
- [ ] Affichage en français et en anglais

Si le système coupe l'enregistrement écran éteint, réglez la batterie de HaloLibre sur « Non restreinte » dans les réglages Android.

## Développer

Compilation, tests, signature et publication : [docs/COMPILER.md](docs/COMPILER.md). Protocole Bluetooth : [docs/PROTOCOLE.md](docs/PROTOCOLE.md).

## Licence et origine

Code sous licence [MIT](LICENSE). Bibliothèques, police et services : [docs/licences/TIERS.md](docs/licences/TIERS.md).

Le protocole a été réimplémenté à partir de la lecture du micrologiciel publié après la fermeture de SmartHalo, [archivé par la communauté](https://github.com/SrPatinhas/smarthalo-firmware). Ce dépôt n'inclut pas ce micrologiciel ; il en reprend une constante nécessaire à la réinitialisation. Projet indépendant, sans lien avec SmartHalo ; les noms de produits appartiennent à leurs détenteurs.
