# ChoomHub

*A little world for two.*

ChoomHub is a private Android app for exactly two people: a small, dark, quiet shared space for
moods, snaps, songs, dates, gestures, playful points, a shared black cat and a fair number of
tomatoes and crows. It is not a social network: no public profiles, feeds, ads or monetisation.

<p align="center">
  <img src="docs/screenshots/onboarding.png" width="180" alt="First launch: naming your partner" />
  <img src="docs/screenshots/home.png" width="180" alt="Home" />
  <img src="docs/screenshots/pet_house.png" width="180" alt="Pet House" />
  <img src="docs/screenshots/our_world.png" width="180" alt="Our World" />
</p>
<p align="center">
  <img src="docs/screenshots/activities.png" width="180" alt="Activities" />
  <img src="docs/screenshots/focus_room.png" width="180" alt="The focus room" />
  <img src="docs/screenshots/focus_laptop.png" width="180" alt="The focus room's laptop screen" />
  <img src="docs/screenshots/settings.png" width="180" alt="Settings" />
</p>
<p align="center">
  <img src="docs/screenshots/sky.png" width="620" alt="Home's corner at dawn, day, dusk and night" />
</p>

<sub>Screenshots are rendered on the JVM by the Robolectric capture tests (`ScreenshotCaptureTest`,
`FocusRoomFlowTest` and others), not taken on a device. The names in them are sample names.</sub>

## Product vision

Gloomy and alternative rather than cute: rain, ravens and crows, moths and candles, polaroids,
old-book serif type with a typewriter edge, dusty violet and faded rose on near-black. Warm without
being sugary. The feature roadmap lives in [docs/ROADMAP.md](docs/ROADMAP.md).

## What's in it

**Getting started**

- Google sign-in, then one of you starts a space and the other joins with a single-use, 48-hour
  invite code. Two people at most.
- You name your partner and they name you; one of you is the Good Boy, the other the Good Girl.
- The space itself has a name too ("ChoomHub" until either of you changes it), shown at the top
  of Home.

**Home**

- A **meetup countdown** (days, hours, minutes, seconds) with the shared black cat, whose face
  goes from crying (nothing planned) to ecstatic as the day gets closer.
- **Moods** with an optional note, from a mood list you can edit and colour together.
- Their **latest snap** and **latest song**, and **gestures** to send: hugs, forehead kisses,
  head pats and tomatoes (which land on their screen).
- **Points**: award Good Boy / Good Girl points or take some away, with a reason. Totals come from
  a ledger nobody can edit.
- A **sky that follows the time of day**: dawn, day, dusk and night each have their own colours,
  with ravens on a branch by day and sleeping bats at dusk and night.

**Snaps and songs**

- Snaps are camera-only, with a caption. Each of you has one current snap, which replaces your
  last unless one of you kept it. React to theirs with any emoji.
- Share a song, album or playlist from Spotify (Share → ChoomHub). It shows on their Home with
  the cover and a play button, and they rate it out of 10 with a paper sticker stamp.
- A home-screen widget shows their latest snap.

**Pet House**

- A black cat you adopt and name together, with needs that drift in real time: food, water,
  energy, litter, fun and love.
- Hands-on care: feeding, water, litter, petting, brushing, play and nails. Vet trips and baths
  take both of you.
- Gifts, a monthly diary in the cat's voice, trophies, outfits, and a shop paid for in cat coins.
- Gentle reminders on your own phone, never at night.

**Activities**

- **The focus room**: a pixel-art room with a desk each.
  - Going in turns on Do Not Disturb.
  - Breaks put you on a beanbag, with the cat on your lap. There's a record player for a
    Spotify jam link.
  - Every full hour earns points, at a rate you both agree on. Hours you focus together count
    double.
  - Tap your **laptop** for a quiet screen with the timer, what you're focusing on (shared), your
    next point, how they're doing, a today / this week / points scoreboard and a daily goal. It
    keeps the screen on, and can dim when left alone (off unless you turn it on).
  - Optional background sounds, made on the phone and off until you pick one: fire and rain,
    quiet rain, waves, and white, pink or brown noise.
- **The points shop**: spend points on rewards your partner owes you. New rewards and price
  changes need both of you to agree.
- **The bounty board**: post a task with a points reward and a due date for the other one.

**Our World**

- **The Archive**: every time you met, logged as it happens or afterwards. Each entry holds:
  - places, numbered in order, with Google search links
  - what you did, and your firsts
  - **where you ate**, each place scored 1–10 by both of you
  - photos as polaroids with film-camera date stamps
- **Memory Lane**: kept snaps hang in collections as strings of polaroids. Long-press a photo to
  make it the cover or tick which collections it's in. Only whoever kept a photo can take it out.
- **The record shelf**: every song, album and playlist you've sent each other.
- **The atlas**: a map of Delhi with a pin for everywhere you've been.
- **The constellation**: your dates as stars, brighter the longer you were together.

**Settings and notifications**

- Titles (your space's name, what you call each other, your roles), the shared mood list and the
  focus points rate.
- Push notifications for almost everything your partner does, each category with its own
  switch, plus a test button.

Without Firebase config the app runs in device-only mode on one phone.

## Technology stack

| Area | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3 (heavily customised) |
| Architecture | MVVM + Clean Architecture layering, feature packages |
| DI | Hilt (KSP) |
| Navigation | Navigation Compose with type-safe `@Serializable` routes |
| Backend | Firebase, free Spark plan: Authentication (Google), Cloud Firestore + security rules |
| Sign-in | Credential Manager with Google ID |
| Offline / sync | Firestore on-device cache and queued writes |
| Push | Firebase Cloud Messaging, sent by a free Cloudflare Worker ([`push-worker/`](push-worker)) |
| Background | WorkManager (retrying push sends, pet reminders) |
| Widget | Jetpack Glance |
| Images | Decoded and compressed on the phone (ExifInterface for rotation), stored in Firestore |
| Sound | Generated on the phone with `AudioTrack`; no sound files |
| Preferences | DataStore (device-only mode), SharedPreferences for small per-phone settings |
| Build | Gradle Kotlin DSL, version catalog, AGP 9 built-in Kotlin |

Exact versions are in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). Only libraries the
code actually uses are declared.

SDK levels: min 26 (Android 8.0), target 36, compile 37.2.

## Development requirements

- **Android Studio**: a recent stable release that supports **Android Gradle Plugin 9.5**. If
  Gradle sync reports that the AGP version is unsupported, update Android Studio.
- **JDK 17 or newer** for Gradle (Android Studio's bundled JDK works).
- **Android SDK Platform 37.2** (Studio will offer to install it on first sync).
- An Android phone or emulator running Android 8.0+.
- **Node.js** and **Java**, only for the Firestore rules tests and the push Worker.

## Build and run

From Android Studio: open the project folder, let Gradle sync, choose the `app` run configuration
and press Run.

From a terminal:

```bash
# Windows: use gradlew.bat instead of ./gradlew
./gradlew assembleDebug          # builds app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # installs on a connected device
./gradlew testDebugUnitTest      # unit + Robolectric UI tests
./gradlew lintDebug              # Android lint
```

After `testDebugUnitTest`, rendered screenshots of the screens are written to
`app/build/outputs/screenshots/`.

Backend config goes in your git-ignored `local.properties` (four Firebase values, plus the push
Worker URL; see [docs/ARCHITECTURE.md § Configuration](docs/ARCHITECTURE.md#9-configuration) and
[docs/NOTIFICATIONS_SETUP.md](docs/NOTIFICATIONS_SETUP.md)). Without it the app builds and runs in
device-only mode.

Firestore security rules live in `firebase/firestore.rules`. Test them, then deploy them whenever
they change:

```bash
cd firebase
npm install
npm run test:rules                                                        # needs Java
npx firebase deploy --only firestore:rules --project choomhub-72344
```

Everything is designed to stay on free tiers with no card on file (see ADR-020).

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): layers, offline-first plan, sync, notifications,
  security, widget.
- [docs/ROADMAP.md](docs/ROADMAP.md): milestones and status.
- [docs/DECISIONS.md](docs/DECISIONS.md): architectural decision log.
- [docs/NOTIFICATIONS_SETUP.md](docs/NOTIFICATIONS_SETUP.md): one-time push setup (Cloudflare + Firebase key).
- [docs/RELEASING.md](docs/RELEASING.md): release key, versions, and sending builds through Firebase App Distribution.

## Licences

- Bundled fonts: Cormorant Garamond and Space Mono, both under the SIL Open Font License 1.1
  (texts in `app/src/main/assets/licenses/`).
- The atlas's map of Delhi is simplified from OpenStreetMap data, © OpenStreetMap contributors,
  under the ODbL.
