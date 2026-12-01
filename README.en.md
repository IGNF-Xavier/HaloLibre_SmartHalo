# HaloLibre

[Français](README.md) · **English**

Free, open-source Android app for the **SmartHalo 1**, the LED-ring bike accessory whose maker has gone out of business. It talks to the device directly over Bluetooth: no account, no server run by this project.

**[Download the latest release](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest)** · Android 8 or later · interface in English and French

> [!IMPORTANT]
> ## Address search was designed for France
> The **type-ahead suggestions** come from the geocoding service of the French national platform, [Géoplateforme (IGN)](https://geoservices.ign.fr/). **They only cover France.** When you type a foreign place, you may be offered French addresses with a similar name.
>
> **Outside France, there is a workaround:**
> 1. Type the place with its city and country.
> 2. Ignore the suggestions and tap **“Search outside France (OpenStreetMap)”**, below the list. The keyboard's search key does not start this search.
> 3. Pick a result.
> 4. For the base map, switch to **OpenFreeMap**, which covers the whole world.
>
> You can also **long-press the map** to choose a destination, or **import a GPX file**.
>
> Example checked on 30 November 2026 with direct requests to the services: for “Gare centrale de Bruxelles” (Brussels Central station), Géoplateforme suggested French addresses (“Allée de Bruxelles”); the OpenStreetMap search found the station, and the bike routing service (now the fallback one) answered in Brussels.

> [!IMPORTANT]
> ## Bike routing: we are waiting for Géoplateforme
> **We are strongly awaiting bicycle routing from the Géoplateforme (IGN), the French national mapping platform.** HaloLibre relies on it for address search, three base maps and the elevation profile. For bike routes, the app uses public OpenStreetMap servers (FOSSGIS). In November 2026, [the page of IGN's own map app](https://www.ign.fr/telechargez-application-cartographique-cartes-ign) (in French) says bike routing is under study.

| Ride | Search | Route | Past ride | Device |
|---|---|---|---|---|
| ![Ride screen](docs/images/en/01-rouler.png) | ![Destination search](docs/images/en/04-recherche.png) | ![Route](docs/images/en/05-itineraire.png) | ![Ride details](docs/images/en/07-sortie-nuit.png) | ![Device settings](docs/images/en/11-appareil.png) |

*Pictures with sample data. The map is missing or replaced by a flat colour.*

## New in 0.5: the IGN cycling map

<img src="docs/images/plan-velo.png" width="300" alt="IGN cycling map with a route highlighted in pink">

*Preview rendered in a browser, Bastille – Austerlitz area, Paris. Map © IGN Géoplateforme; route © OpenStreetMap contributors.*

In the Map tab, pick the **IGN cycling map**: cycle tracks in blue, cycle lanes dashed blue, greenways in green, cycle routes in purple. Details appear as you zoom in. France.

Your route is **highlighted in pink, beneath the cycling network**: a blue or green line following the band means the route follows or runs alongside a cycle facility; an empty band means none is drawn there. It is read by eye: a nearby track may fall inside the band, and the route (OpenStreetMap) may differ from the network shown (IGN).

## Added in 0.4: handlebar mode, route options, elevation profile

| Route options | Handlebar mode | Time on the ring |
|---|---|---|
| ![Route options and profile](docs/images/en/25-variantes.png) | ![Handlebar mode near a turn](docs/images/en/29-guidon-virage.png) | ![Time on the ring](docs/images/en/30-guidon-heure.png) |

### Handlebar mode: your phone instead of the ring

Black screen, large LED-style ring, speed, instruction and distance to the next turn, in portrait or landscape. **It works with or without a SmartHalo.**

- **Open it**: during a ride, **Ride** tab, **Handlebar mode** button.
- **Try it without moving**: outside a ride, **Handlebar demo**. A ride is simulated at 3× speed along the route shown on the map, or along a sample route. Nothing is recorded or sent to the SmartHalo.
- **The ring** uses the colours the app sends to the SmartHalo: guidance arrows, speed or goal, time, battery, and alerts in the version with alerts. Its animations **imitate** the device's.
- **Taps**: tap the screen with the same patterns as on the device. **The front light and its mode cannot be controlled from the screen**: those patterns do nothing there.
- The screen stays on while this mode is open: use a **sturdy phone mount** and watch the phone's **battery**.

### Voice and vibration, for a phone in your pocket

During guidance, the phone can announce each turn as you approach and when it is time to turn, as well as leaving the route, a new route and arrival.

- **Voice**: Android text-to-speech; music is lowered while it speaks.
- **Vibration**: a short one on approach; when it is time to turn, **two pulses for right, three for left**.
- Both can be set in the SmartHalo tab (“Guidance announcements”) or at the top of handlebar mode.

In a pocket, you may not feel the vibration while riding: try the voice through the phone's speaker or a speaker mounted on the bike. **In France, [nothing on your ears while cycling](https://interieur.gouv.fr/content/download/94729/739637/file/flyer-oreillettes.pdf)** (document in French): earphones and headsets that play sound are banned. Elsewhere, check your local rules.

### Route options

The bottom panel opens **collapsed**, so you can see the map: the options, the climb in one line and the start button. Tap **Details** (or swipe the panel up) for the elevation profile, saving, compass and export; the handle or the back button collapses it.

| Option | What the router is asked for |
|---|---|
| **Balanced** | A compromise between distance, traffic and hills |
| **Fast** | More willing to use busier roads and to climb |
| **Quiet** | Favours cycle paths, tracks and small streets |
| **Fewer hills** | Avoids climbs, even if the ride gets longer |

- These are **preferences** given to the [Valhalla](https://valhalla.github.io/valhalla/) routing engine: it weighs them, with no guarantee. **“Quiet” is no guarantee of safety.**
- There is **no “scenic” option**: the engine has no such setting, and we chose not to fake one.
- When two preferences give the same line, it is shown once. The other lines are grey on the map.
- If the route options service does not answer, the app offers **a single route**, as in version 0.3.

### Elevation profile

Total climb and descent, steepest slope, and a chart you can explore with your finger (amber from 3%, red above 6%). It comes with each route option, saved routes and GPX files.

Elevations come, in this order: from the file or saved route if it has enough of them (nothing is sent then), otherwise from the **Géoplateforme elevation service (IGN, RGE ALTI, France)**, otherwise from the routing service. The source is written under the chart. Climb figures are **estimates**.

## Languages

The app is in **French** on a phone set to French, and in **English** otherwise: screens, messages, guidance instructions, dates and numbers. On Android 13 or later, you can also pick HaloLibre's language in Android settings. After a language change, a route already computed keeps its instructions until the next computation. Place names and place types come from the search services and may stay in their original language (French, for Géoplateforme).

## Installation

Each release comes as two files. **The only difference is call and message alerts on the ring.**

| File | Installation | Alerts |
|---|---|---|
| `HaloLibre-0.5.0-sans-alertes.apk` (*without alerts*) | **Simple**, from the phone (recommended) | No |
| `HaloLibre-0.5.0.apk` | **Advanced**, with a computer | Yes |

The version with alerts requires notification access. In some markets, Google Play Protect may [block an app installed from outside a store](https://developers.google.com/android/play-protect/warning-dev-guidance) that declares this access, when it is opened from a browser, a chat app or a file manager. Keep Play Protect turned on.

### Simple installation: without alerts

1. On your phone, open the [latest release page](https://github.com/IGNF-Xavier/HaloLibre_SmartHalo/releases/latest).
2. Download `HaloLibre-0.5.0-sans-alertes.apk`.
3. Open the downloaded file.
4. If Android asks, allow installation from this source, then install.

### Advanced installation: with alerts

This method uses [ADB](https://developer.android.com/tools/adb), Google's developer tool. **It is not guaranteed to work on every phone.**

1. On a computer, download `HaloLibre-0.5.0.apk` and [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), then unzip the latter.
2. Copy the APK into the `platform-tools` folder.
3. On the phone, in “About phone”, tap “Build number” 7 times (its location varies between brands).
4. In “Developer options”, turn on “USB debugging”.
5. Connect the phone to the computer with a USB data cable.
6. Open a terminal in the `platform-tools` folder and run:
   - Windows (PowerShell): `.\adb install -r HaloLibre-0.5.0.apk`
   - macOS and Linux: `./adb install -r HaloLibre-0.5.0.apk`
7. Accept the debugging prompt on the phone. If the command had already failed, run it again. It should print `Success`.
8. **Turn USB debugging off.**
9. In the app, open the **SmartHalo** tab, turn on “Call and message alerts” and grant notification access.
10. If Android greys this out: in Android settings, open the HaloLibre app info page, open its menu and choose [“Allow restricted settings”](https://support.google.com/android/answer/12623953). Then go back to step 9.

Notification access technically lets an app see all notifications. HaloLibre only reads their **category** (call or message): neither the text nor the sender. During a ride, the ring flashes blue 3 times for a call and purple twice for a message.

### Switching versions or updating

Both files share the same app ID and signing key: install one **over** the other, **without uninstalling**. Uninstalling erases your ride history and saved routes. To go from the version without alerts to the full one, use the advanced method.

To check a download, compare its SHA-256 hash with the release's `SHA256SUMS.txt`.

### Turning the SmartHalo on

It has no power button.

1. **If it does not react, move it** (or move the bike), then tap it. With no phone connected, the touch sensor goes to sleep about 15 seconds after the last movement.
2. **If it stays dead, plug it into USB**, then unplug it. Leave it charging if needed.

According to the published firmware (your device's version may differ), it powers off completely:

- **without a password, after 8 hours with no phone connection**;
- when the battery is empty and it is not charging;
- with the “Power off the SmartHalo” button in the app.

> [!IMPORTANT]
> **To keep it on, set a password** (SmartHalo tab). It removes the 8-hour shutdown; the device then stays on and keeps using its battery.

Once off, its touch sensor is no longer powered and it no longer answers over Bluetooth: **the “Power off” button cannot turn it back on**.

### First connection

1. Close any other app connected to the SmartHalo (nRF Connect, for instance).
2. In the **SmartHalo** tab, tap **“Find my SmartHalo”**. Tap the device to wake it up; if it does not react, see “Turning the SmartHalo on”.
3. If it is password-protected, enter the password.

## Plan, save and start a route

**Plan.** In the **Map** tab, tap **Plan a route** (or, in the search, “Plan a route between two points”). Pick the start, then the destination: an address, “My location” for the start, or a point you long-press (“Pick on the map”). Both ends stay at the top of the screen: tap one to change it, or tap ⇅ to prepare the way back. If you search for a destination directly, the route starts where you are.

**Save.** Tap **Save** under the route. The suggested name is the destination; replace it if you like, and rename it later if needed. **Save** is also offered in the collapsed panel. You will find your routes with the **My routes** button, on the map when no route is shown (close it with ✕); the ⋮ menu renames or deletes them. A saved route keeps its line on the phone: you can reopen and follow it offline (the base map may be missing). If it was computed from “My location”, the starting point used for that computation is the one kept.

**Start.** When you start guidance, the app checks where you are.

| Situation | What happens |
|---|---|
| You are on the route (within a few tens of metres) | Guidance follows it as it is |
| Elsewhere, with “My location” as the start | The route is recalculated from here to the destination |
| Elsewhere, with a chosen start or a saved route | You choose: **Go from here to the destination**, or **Go to the start, then follow the route** |
| Elsewhere, with a GPX file | The same choices, plus **Start the track as it is** |
| Position not known yet | Guidance follows the route shown |

“Go from here” computes a new route, which may differ from the one you prepared. Computations need the Internet. **Compass** mode points straight at the destination, without asking.

| Start and destination | My routes | When you start |
|---|---|---|
| ![Start and destination](docs/images/en/16-trajet-prepare.png) | ![My routes](docs/images/en/18-mes-trajets.png) | ![Choice at start](docs/images/en/24-lancement.png) |

## Features

The four tabs are **Ride**, **Map**, **Rides** and **SmartHalo** (device).

- **Ride**: speed, distance, time, average, goal; recording with the screen off; speed or goal shown on the ring.
- **Handlebar mode**: a large ring on the phone, with or without a SmartHalo, plus a demo.
- **Announcements**: voice and vibration near turns.
- **Map**: route options, elevation profile, routes between any two points, saved routes, address suggestions in France, on-demand search outside France, long-press to pick a point, bike routing, turn-by-turn or compass guidance, rerouting when you leave the route, **GPX export and import**.
- **Base maps**: Plan IGN (French national map), **IGN cycling map** (cycle tracks in blue, cycle lanes dashed blue, greenways in green, cycle routes in purple; zoom in to see them all. Your route is highlighted in pink beneath the network: where a cycling line runs inside the band, the route follows or runs alongside a cycle facility), “Aerial and roads” (IGN imagery with roads and names), or OpenFreeMap (worldwide).
- **Past rides**: history, track on the map (green start, red finish, expandable map), statistics, export to Health Connect, GPX and TCX. Until the base map has loaded, the track is shown on its own.
- **Device**: front light (manual or after dark), ring brightness, alarm and tap code, password, name, sounds, compass, travel mode, power off, last parking spot.
- **Alerts** for calls and messages on the ring during a ride (version with alerts).
- **Taps**: assign actions to the tap patterns of your choice.
- **Languages**: English and French.

## Tap patterns

A tap is **long** if it lasts more than 0.3 s. A half-second pause ends the pattern. Up to 8 taps.

### Configurable in the app (SmartHalo tab, “Taps”)

| Default pattern | Default action |
|---|---|
| One short | Time |
| One long | Goal, or battery when no goal is set |
| Two short | Front light (handled by the SmartHalo itself) |

You can change these actions and add patterns. Actions: nothing, time, goal, battery, light, light mode, ring display, stop guidance, end ride. The screen shows the last pattern received, which is handy for practice. Actions are run by the phone, so it must be connected with the app running (intended during a ride; otherwise Android may put the app to sleep).

Reassigning the double tap tells the SmartHalo to stop toggling the light itself. This setting is lost on disconnection, and the app sends it again each time it connects.

### Alarm code

- Always **5 taps**, short or long, set under “Anti-theft alarm”.
- It **disarms** the alarm at any time, and **arms** it only when no phone is connected (the code is ignored when the alarm is disarmed and the device is charging).
- When armed, four wrong attempts are tolerated; the fifth sets off the siren. **Then wait 15 s without touching**, and enter the correct code.
- Reconnecting the app also disarms the alarm.
- An app pattern identical to the code never reaches the app.

### Built into the firmware

| Pattern | Effect |
|---|---|
| Two short, without phone | Front light |
| 3 long then 4 short | Demo (same pattern stops it) |
| 4 long then 3 short | Still animation (same pattern stops it) |
| Short, short, short, long, short, short, short, long | Hidden tune |

These behaviours come from reading the published firmware; the version on your device may differ.

## Compared with the original features

The list of original features comes from the Play Store listing, release notes and user reviews. We do not know **which of them depended on SmartHalo's servers**. The “Internet” column shows what the current version needs.

| Original feature | HaloLibre 0.5 | Internet |
|---|---|---|
| Turn-by-turn guidance on OpenStreetMap | Yes | To compute and recompute routes |
| GPX | Import and export | No |
| Automatic light | Yes, at sunset (computed on the phone); off when the ride ends | No |
| Anti-theft alarm | Yes | No |
| Goals, activity tracking | Distance goal and local history | No |
| Call, SMS and message notifications | Version with alerts: calls and messages, whatever app they come from | No |
| Weather alerts | **No** | |
| Strava | Through a file, in a few taps (no automatic upload) | Yes |
| Online account and sync | **No** | |
| Firmware update | **No**, on purpose: no risk of bricking the device this way | |
| Automatic ride start | **No**, rides are started by hand | |

There is no dedicated screen for the free compass (heading north), music or the device's demo animations.

## Fitness and health apps

HaloLibre writes a cycling session to **Health Connect** with its route, distance, speed, elevation gain and, if you enter your weight, a calorie estimate. **Writing to Health Connect does not guarantee that another app will import them**: check on your own phone.

| App | What is known (November 2026) |
|---|---|
| Samsung Health | [Syncs with Health Connect](https://developer.samsung.com/health/health-connect-faq.html), but users report that [since the June 2026 update](https://r1.community.samsung.com/t5/samsung-health/samsung-health-not-reading-workouts-from-health-connect/td-p/38496029) it no longer reads workouts from other apps. |
| Google Health (successor to Google Fit) | [Says it connects to apps through Health Connect](https://blog.google/products-and-platforms/products/google-health/google-health-app/). Google Fit [is to be shut down](https://www.techrepublic.com/article/news-google-health-fitbit-ai-coach-fitbit-air/). Route import is unverified. |
| Withings | [Announced its Health Connect integration](https://android-developers.googleblog.com/2023/03/withings-reduces-data-sync-code-with--health-and-fitness-api-health-connect.html). Import of rides from another app is unverified. |
| Strava | [Its help page](https://support.strava.com/en-us/articles/15401554-health-connect-and-strava) describes sending activities to Health Connect and receiving weight, with no mention of importing activities. Use **“Send to Strava”**: the GPX is saved, then the upload page opens. |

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
