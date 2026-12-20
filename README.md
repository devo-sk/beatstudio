# Beat Studio M3

A small Android idle game. Tap to make beats, buy studio gear and fans to earn more, release albums, and climb the online leaderboard.

The game is written in Slovak. The whole app is a single screen, drawn in code, with no third-party libraries.

## Features

- **Tapping and combos** — tap to make beats; rhythmic taps build a combo.
- **Passive income** — gear and fans keep earning while you play.
- **Gear** — seven tiers, from a drum machine up to a world tour.
- **Fans** — five upgrades: fan base (+25 % passive income), fan concert (+25 % tap strength), member discount (−5 % gear cost each level), starter pack (+5 drum machines after each album), and offline studio (+10 % offline earnings).
- **Offline earnings** — when you return, passive income for the time away is added: 50 % of the rate, plus 10 % per level of offline studio, for at most 8 hours.
- **Albums** — release an album once your total reaches 1 000 000 beats; albums also give fans.
- **Events** — bubbles appear on screen; catch them for a bonus.
- **Achievements** — twelve goals, from the first beat to a billion beats.
- **Leaderboard** — submit your score under a name and compare with other players (needs internet).
- **Synthesized sound** — tap sounds are generated in code, not loaded from files.

## How it works

- Game state is saved locally in a `SharedPreferences` file named `save`.
- Passive income is computed on a 100 ms tick while the app is open.
- The leaderboard talks to a Supabase backend over HTTPS. Each device gets a random ID (UUID); a lower score never overwrites a higher one. The database schema is in `leaderboard.sql`.

## Requirements

- Android 6.0 (API 23) or newer
- Internet access, only for the leaderboard (the game works offline)

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | Submit and fetch leaderboard scores |

## Build

Requires the Android SDK (compileSdk 35) and a JDK 11+ with a compiler (`javac`).

```sh
./gradlew assembleDebug    # debug APK -> app/build/outputs/apk/debug/
```

The Gradle project uses the sources in the repository root (`src/`, `res/`, `AndroidManifest.xml`). Application ID: `sk.devo.app.beatstudio`.

## Install

```sh
./gradlew installDebug     # with a device connected via adb
# or
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Limitations

- Release builds are signed with a development keystore; replace it for real distribution.
- The CI release job runs only when the `KEYSTORE_BASE64` secret is set.
- The leaderboard trusts the score sent by the app. It is a casual game, not an anti-cheat system.
- No automated tests. Gameplay, sound, and leaderboard behavior are checked by hand on a device.
