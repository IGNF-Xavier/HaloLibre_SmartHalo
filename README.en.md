# HaloLibre

[Français](README.md) · **English**

Free, open-source Android app for the **SmartHalo 1**, the LED-ring bike accessory whose maker has gone out of business. It talks to the device directly over Bluetooth: no account, no server run by this project.

**[Download the latest release](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest)** · Android 8 or later

> [!IMPORTANT]
> **Address search was designed for France.** Type-ahead suggestions come from the geocoding service of the French national platform, [Géoplateforme (IGN)](https://geoservices.ign.fr/), and **only cover France**: for a foreign place, you may be offered French addresses with a similar name.
>
> **Outside France:** type the place with its city and country, then tap **“Search outside France (OpenStreetMap)”** below the list (the keyboard's search key does not start this search). Use the worldwide **OpenFreeMap** base map. You can also **long-press the map** or **import a GPX file**.

> [!IMPORTANT]
> **We are strongly awaiting bicycle routing from the Géoplateforme (IGN).** In the meantime, routes come from public OpenStreetMap servers (FOSSGIS).

| Ride | Search | Route | Past ride | Device |
|---|---|---|---|---|
| ![Ride screen](docs/images/en/01-rouler.png) | ![Destination search](docs/images/en/04-recherche.png) | ![Route](docs/images/en/05-itineraire.png) | ![Ride details](docs/images/en/07-sortie-nuit.png) | ![Device settings](docs/images/en/11-appareil.png) |

*Pictures with sample data. The map is missing or replaced by a flat colour.*

## Features

- **Ride**: speed, distance, time, average, goal; recording with the screen off.
- **Routes**: several route options with elevation profile, turn-by-turn or compass guidance, rerouting, saved routes, GPX import and export.
- **Guidance**: on the ring, in handlebar mode on the phone, by voice and by vibration.
- **Maps**: Plan IGN (French national map), IGN cycling map, IGN aerial imagery with roads and names, or OpenFreeMap (worldwide).
- **Past rides**: history with track and statistics, export to Health Connect, GPX and TCX.
- **Device**: front light (manual or after dark), brightness, alarm and tap code, password, name, sounds, compass, travel mode, power off, last parking spot, tap patterns.
- **Alerts** for calls and messages on the ring (version with alerts).
- **Languages**: French on a phone set to French, English otherwise (selectable on Android 13 or later).

## Installation

There are two files. **The only difference is call and message alerts.** In their names, `x.y.z` is the version number.

| File | Installation | Alerts |
|---|---|---|
| `HaloLibre-x.y.z-sans-alertes.apk` (*without alerts*) | **Simple**, from the phone (recommended) | No |
| `HaloLibre-x.y.z.apk` | **Advanced**, with a computer | Yes |

The version with alerts requires notification access. In some markets, Google Play Protect may [block an app installed from outside a store](https://developers.google.com/android/play-protect/warning-dev-guidance) that declares this access, when it is opened from a browser, a chat app or a file manager. Keep Play Protect turned on.

### Without alerts (simple)

On your phone, download the `-sans-alertes.apk` file from the [latest release](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest), open it, allow installation from this source if Android asks, then install.

### With alerts (advanced)

This method uses [ADB](https://developer.android.com/tools/adb), Google's developer tool. **It is not guaranteed to work on every phone.**

1. On a computer, download `HaloLibre-x.y.z.apk` and [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), then unzip the latter.
2. Copy the APK into the `platform-tools` folder.
3. On the phone, in “About phone”, tap “Build number” 7 times (its location varies between brands).
4. In “Developer options”, turn on “USB debugging”.
5. Connect the phone to the computer with a USB data cable.
6. Open a terminal in the `platform-tools` folder and run:
   - Windows (PowerShell): `.\adb install -r HaloLibre-x.y.z.apk`
   - macOS and Linux: `./adb install -r HaloLibre-x.y.z.apk`
7. Accept the debugging prompt on the phone. If the command had already failed, run it again. It should print `Success`.
8. **Turn USB debugging off.**
9. In the app, open the **SmartHalo** tab, turn on “Call and message alerts” and grant notification access.
10. If Android greys this out: in Android settings, open the HaloLibre app info page, open its menu and choose [“Allow restricted settings”](https://support.google.com/android/answer/12623953). Then go back to step 9.

Notification access technically lets an app see all notifications. HaloLibre only reads their **category** (call or message): neither the text nor the sender. During a ride, the ring flashes blue 3 times for a call and purple twice for a message.

### Updating

Install the new file **over** the old one, **without uninstalling**: uninstalling erases your history and saved routes. You can switch between the two variants the same way (use the advanced method for the one with alerts). SHA-256 hashes are in `SHA256SUMS.txt`.

## Setting up the SmartHalo

It has no power button.

1. **If it does not react, move it** (or move the bike), then tap it. With no phone connected, the touch sensor goes to sleep about 15 seconds after the last movement.
2. **If it stays dead, plug it into USB**, then unplug it. Leave it charging if needed.
3. Close any other app connected to the device, then, in the **SmartHalo** tab, tap **“Find my SmartHalo”** (and enter its password if it has one).

> [!IMPORTANT]
> **To keep it on, set a password** (SmartHalo tab). Without one, it powers off after **8 hours with no phone connection**. With one, it stays on and keeps using its battery.

It also powers off when the battery is empty and it is not charging, or with the “Power off the SmartHalo” button. **That button cannot turn it back on**: once off, the device answers neither touch nor Bluetooth. These behaviours come from the published firmware; your device's version may differ.

## Using the app

| Route options | My routes | Handlebar mode |
|---|---|---|
| ![Route options and profile](docs/images/en/25-variantes.png) | ![My routes](docs/images/en/18-mes-trajets.png) | ![Handlebar mode near a turn](docs/images/en/29-guidon-virage.png) |

### Planning and following a route

- **Plan**: in the **Map** tab, search for a destination (starting where you are) or tap **Plan a route** to pick both ends, by address or long press.
- **Save**: the suggested name is the destination, and you can change it. Routes are under **My routes** and can be followed offline (the base map may be missing).
- **Starting away from the start point**: with “My location”, the route is recalculated; otherwise you choose between going from here to the destination and going to the start first (a GPX track can also be followed as it is). A new computation needs the Internet and may differ from the route you prepared.

### Route options and elevation profile

Four preferences are given to the [Valhalla](https://valhalla.github.io/valhalla/) engine: **Balanced**, **Fast** (more willing to use busier roads and to climb), **Quiet** (cycle paths, tracks, small streets) and **Fewer hills**. It weighs them with no guarantee: **“Quiet” is no guarantee of safety.** Identical lines are merged; if the service does not answer, a single route is offered.

Tap **Details** for the profile (amber from 3%, red above 6%). Elevations come from the file or saved route, otherwise from the Géoplateforme (RGE ALTI, France), otherwise from the routing service; the source is shown, and climb figures are **estimates**.

### IGN cycling map

<img src="docs/images/plan-velo.png" width="300" alt="IGN cycling map with a route highlighted in pink">

*Rendered in a browser, Bastille – Austerlitz area, Paris. Map © IGN Géoplateforme; route © OpenStreetMap contributors.*

This base map, for France, combines the Plan IGN and BD TOPO vector tiles from the Géoplateforme. Zoom in to see the details.

| Colour | Meaning |
|---|---|
| Blue, solid or dashed | Cycle track or cycle lane |
| Green, solid or dashed | Greenway or shared-use path |
| Purple | Cycle route |
| Pink | Your route, placed beneath the cycling network |

A blue or green line inside the pink band indicates a cycle facility followed or run alongside. It is read by eye: a nearby track may fall inside the band, and the route (OpenStreetMap) may differ from the network shown (IGN).

### Handlebar mode and announcements

**Handlebar mode turns your phone screen into the ring**, with or without a SmartHalo: large ring, speed and next turn. Open it from the **Ride** tab during a ride; outside a ride, **Handlebar demo** simulates one (3×) without recording anything. You can tap the screen as you would the device, except to control the front light. Use a **sturdy phone mount** and watch the **battery**.

**Voice and vibration** (a short one on approach, then two for right and three for left) are set under “Guidance announcements”. While riding, you may not feel the vibration: try the voice through the phone's speaker or a speaker mounted on the bike. **In France, [nothing on your ears while cycling](https://interieur.gouv.fr/content/download/94729/739637/file/flyer-oreillettes.pdf)** (document in French): earphones and headsets that play sound are banned. Elsewhere, check your local rules.

### Tap patterns

A tap is **long** if it lasts more than 0.3 s. A half-second pause ends the pattern. Up to 8 taps.

#### Configurable in the app (SmartHalo tab, “Taps”)

| Default pattern | Default action |
|---|---|
| One short | Time |
| One long | Goal, or battery when no goal is set |
| Two short | Front light (handled by the SmartHalo itself) |

You can change these actions and add patterns. Actions: nothing, time, goal, battery, light, light mode, ring display, stop guidance, end ride. The screen shows the last pattern received, which is handy for practice. Actions are run by the phone, so it must be connected with the app running (intended during a ride; otherwise Android may put the app to sleep).

Reassigning the double tap tells the SmartHalo to stop toggling the light itself. This setting is lost on disconnection, and the app sends it again each time it connects.

#### Alarm code

- Always **5 taps**, short or long, set under “Anti-theft alarm”.
- It **disarms** the alarm at any time, and **arms** it only when no phone is connected (the code is ignored when the alarm is disarmed and the device is charging).
- When armed, four wrong attempts are tolerated; the fifth sets off the siren. **Then wait 15 s without touching**, and enter the correct code.
- Reconnecting the app also disarms the alarm.
- An app pattern identical to the code never reaches the app.

#### Built into the firmware

| Pattern | Effect |
|---|---|
| Two short, without phone | Front light |
| 3 long then 4 short | Demo (same pattern stops it) |
| 4 long then 3 short | Still animation (same pattern stops it) |
| Short, short, short, long, short, short, short, long | Hidden tune |

These behaviours come from reading the published firmware; the version on your device may differ.

## Fitness and health apps

HaloLibre writes a cycling session to **Health Connect** with its route, distance, speed, elevation gain and, if you enter your weight, a calorie estimate. **Writing to Health Connect does not guarantee that another app will import them**: check on your own phone.

| App | What is known (November 2026) |
|---|---|
| Samsung Health | [Syncs with Health Connect](https://developer.samsung.com/health/health-connect-faq.html), but users report that [since the June 2026 update](https://r1.community.samsung.com/t5/samsung-health/samsung-health-not-reading-workouts-from-health-connect/td-p/38496029) it no longer reads workouts from other apps. |
| Google Health (successor to Google Fit) | [Says it connects to apps through Health Connect](https://blog.google/products-and-platforms/products/google-health/google-health-app/). Google Fit [is to be shut down](https://www.techrepublic.com/article/news-google-health-fitbit-ai-coach-fitbit-air/). Route import is unverified. |
| Withings | [Announced its Health Connect integration](https://android-developers.googleblog.com/2023/03/withings-reduces-data-sync-code-with--health-and-fitness-api-health-connect.html). Import of rides from another app is unverified. |
| Strava | [Its help page](https://support.strava.com/en-us/articles/15401554-health-connect-and-strava) describes sending activities to Health Connect and receiving weight, with no mention of importing activities. Use **“Send to Strava”**: the GPX is saved, then the upload page opens. |

## Differences from the original app

Based on the Play Store listing, release notes and user reviews, HaloLibre **does not offer**:

- weather alerts;
- an online account and sync;
- firmware updates, on purpose, to avoid any risk of bricking the device;
- automatic ride start;
- dedicated screens for the free compass, music and demo animations.

Uploading to Strava goes through a file. Notifications are limited to calls and messages, whatever app they come from (version with alerts).

## Password and security

- The password protects against commands from another phone. It is stored encrypted on yours.
- **“I forgot the password”** uses the reset built into the firmware. **Anyone within Bluetooth range can do the same** using public information from the firmware: neither the password nor the alarm is strong protection. Always use a real bike lock.
- After a reset, the device keeps the old password in memory until it is **fully restarted**.
- Removing the password also erases the alarm settings and the device name.
- The link encryption, designed by the manufacturer, does not authenticate the device. Do not reuse a password from another service.
- When the phone reconnects, the alarm is disarmed.

## Data and services

Rides and saved routes stay on the phone; rides are sent (Health Connect, GPX, TCX) when you ask, or according to the automatic export setting. Map services receive the areas on screen, including those of a past ride you are viewing. The app has no ads and no analytics. Uninstalling it erases your history and saved routes: export what you want to keep.

| Purpose | Service | What is sent |
|---|---|---|
| Suggestions in France | [Géoplateforme (IGN)](https://geoservices.ign.fr/) | Typed text, position rounded to about 1 km |
| Search outside France | [Nominatim](https://operations.osmfoundation.org/policies/nominatim/), only when you tap the button | Typed text, rounded area |
| Bike route options | [valhalla1.openstreetmap.de (FOSSGIS)](https://valhalla1.openstreetmap.de/) | Start, destination, preferences and the name “HaloLibre” |
| Fallback route | [routing.openstreetmap.de (FOSSGIS)](https://routing.openstreetmap.de/about.html) | Start and destination |
| Elevation profile (France) | [Géoplateforme (IGN) elevation service](https://cartes.gouv.fr/aide/fr/guides-utilisateur/utiliser-les-services-de-la-geoplateforme/calcul-altimetrique/) | Points taken along the route |
| Voice announcements | Text-to-speech engine chosen in Android | The sentences to read |
| Base maps | Géoplateforme (IGN) or [OpenFreeMap](https://openfreemap.org/) | Areas on screen |

The OpenStreetMap servers are public and meant for moderate use (at most one request per second, enforced by the app). **Before distributing the app widely**, set up your own servers or get the operators' agreement, and read the [FOSSGIS server terms](https://fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen) (in German; a single server, no availability guarantee). If a map is wrong: [fix OpenStreetMap](https://www.openstreetmap.org/fixthemap).

Offline, guidance continues on a route already computed or imported; the base map may be missing and rerouting is not possible.

If the system stops recording when the screen is off, set HaloLibre's battery usage to “Unrestricted” in Android settings.

## Development

Building, testing, signing and releasing: [docs/COMPILER.md](docs/COMPILER.md) (in French). Bluetooth protocol: [docs/PROTOCOLE.md](docs/PROTOCOLE.md) (in French).

## Licence and origin

Code released under the [MIT](LICENSE) licence. Libraries, font and services: [docs/licences/TIERS.md](docs/licences/TIERS.md).

The protocol was reimplemented from reading the firmware published after SmartHalo shut down, [archived by the community](https://github.com/SrPatinhas/smarthalo-firmware). This repository does not include that firmware; it reuses one constant needed for the reset. Independent project, not affiliated with SmartHalo; product names belong to their owners.
