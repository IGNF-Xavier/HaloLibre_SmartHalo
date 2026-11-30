# Compiler, tester et signer

## Prérequis

- JDK 17 ou 21
- SDK Android avec la plateforme 36 (Android Studio l'installe). Indiquez son emplacement dans `local.properties` (`sdk.dir=…`) ou dans la variable `ANDROID_HOME`.

Android Studio peut ouvrir le dossier tel quel.

## Commandes

Sous Windows, remplacez `./gradlew` par `gradlew.bat`.

```sh
./gradlew :core:test                # protocole, navigation, GPX
./gradlew :app:testDebugUnitTest    # sortie simulée, Santé Connect, démarrage, images des écrans
./gradlew :app:lintDebug            # analyse statique
./gradlew :app:assembleRelease      # APK dans app/build/outputs/apk/release/
./gradlew :app:assembleRelease -PsansAlertes   # variante sans accès aux notifications
```

La configuration Gradle charge aussi le module Android ; sans SDK, retirez temporairement `":app"` de `settings.gradle.kts` pour ne tester que `:core`.

Chaque texte de l'interface est écrit dans les deux langues, côte à côte : `tr("français", "english")` (voir `core/…/Lang.kt`). Seul le libellé du service d'alertes est dans les ressources Android.

Les images des écrans sont écrites dans `app/build/captures/` (version anglaise dans `en/`). Elles servent à relire l'interface ; elles ne sont pas comparées automatiquement.

## Signature

Android n'accepte une mise à jour que si elle est signée avec **la même clé**. Le dossier `signature/` est ignoré par Git : sauvegardez-le en lieu sûr et ne le publiez jamais. Sans lui, la version « release » est signée avec la clé de débogage de la machine.

`signature/signature.properties` :

```properties
storeFile=halolibre.jks
storePassword=…
keyAlias=halolibre
keyPassword=…
```

Pour créer une nouvelle clé :

```sh
keytool -genkeypair -keystore signature/halolibre.jks -alias halolibre -keyalg RSA -keysize 4096 -validity 20000
```

Changer de clé oblige à désinstaller l'application, ce qui efface l'historique des sorties.

## Organisation

| Dossier | Contenu |
|---|---|
| `core/` | Kotlin sans dépendance Android : protocole, guidage, annonces, itinéraires, profil altimétrique, GPX, enregistrement, services en ligne |
| `app/…/ble`, `ride`, `health`, `notify`, `data` | Couche Android |
| `app/…/ui` | Écrans Compose, sans état propre à la plateforme |
| `app/…/map` | Carte MapLibre |

La carte (bibliothèque native) et le Bluetooth réel ne sont pas couverts par les tests.

## Publier une version

1. Augmentez `versionCode` et `versionName` dans `app/build.gradle.kts`.
2. Construisez les deux variantes à partir d'un dépôt sans modification en cours, en copiant chaque APK avant de construire le suivant : `HaloLibre-X.Y.Z-sans-alertes.apk` et `HaloLibre-X.Y.Z.apk`.
3. Calculez les empreintes : `sha256sum HaloLibre-*.apk > SHA256SUMS.txt`.
4. Rédigez les notes en français et en anglais dans `docs/releases/`.
5. Créez la « Release » GitHub et joignez les trois fichiers. Les APK ne vont pas dans l'historique Git.

## Si l'installation de l'APK est bloquée

Google Play Protect peut, sur certains marchés, [bloquer l'installation d'un APK hors boutique](https://developers.google.com/android/play-protect/warning-dev-guidance?hl=fr) qui déclare l'accès aux notifications. La variante `-PsansAlertes` ne le déclare pas ; elle perd les alertes d'appels et de messages. Les deux variantes ont le même identifiant et la même signature : l'une s'installe par-dessus l'autre.

Pour garder les alertes, on peut essayer d'installer l'APK complet depuis un ordinateur avec [ADB](https://developer.android.com/tools/releases/platform-tools) : `adb install -r HaloLibre-0.4.0.apk`. Ce n'est pas garanti sur tous les téléphones. Si Android grise ensuite l'accès aux notifications, voir [les paramètres restreints](https://support.google.com/android/answer/12623953?hl=fr).
