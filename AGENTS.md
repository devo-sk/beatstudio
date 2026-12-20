# AGENTS.md — Working Agreement for Beat Studio M3

Operating manual for anyone (human or AI agent) working on this project. Read it before making changes.

---

## 1. Project Overview

| Item | State |
|---|---|
| App | **Beat Studio M3**, application ID / namespace `sk.devo.app.beatstudio`. Java sources stay in `com.lukas.beatstudio` (see Known Issues) |
| Purpose | Idle/clicker game: tap to make beats, buy gear and fans, release albums, catch events, compare scores on an online leaderboard |
| Stack | Pure Java, Android framework only. No Kotlin, no AndroidX, no XML layouts (UI is built in code), no third-party dependencies |
| Build | Gradle 9.6.0 wrapper, AGP 8.7.3, same setup as SonosNoc. Commands in section 7 |
| SDK | compileSdk/targetSdk 35, minSdk 23, Java 11 source/target |
| Tests | None |
| Locales | Strings are hardcoded Slovak in `MainActivity.java`; no `res/values-*` locale folders yet |
| Version control | Git repo on `main`, remote `origin` (`devo-sk/beatstudio`); one commit so far |
| Backend | Supabase (REST RPC) leaderboard, schema in `leaderboard.sql` |

Architecture in one paragraph: the whole game is one `Activity` (`MainActivity.java`, ~770 lines). Game state is held in fields and saved to a `SharedPreferences` file named `"save"`. Sound is generated as PCM in code and played through a pool of four `AudioTrack` voices. A `Handler` runs a 100 ms tick that accrues passive income. The leaderboard talks to Supabase over `HttpURLConnection` on plain `Thread`s, calling the `submit_score` and `top_scores` RPC functions.

### Source layout

| File | Role |
|---|---|
| `src/com/lukas/beatstudio/MainActivity.java` | All game logic, UI, sound, persistence and leaderboard network code |
| `AndroidManifest.xml` | Single launcher activity, portrait, `INTERNET` permission |
| `res/values/colors.xml` | Color resources (`icon_bg`) |
| `res/drawable/ic_disc.xml` | Vector drawable used in the UI |
| `res/mipmap-anydpi-v26/ic_launcher.xml` | Adaptive launcher icon |
| `leaderboard.sql` | Supabase schema: `scores` table, RLS, `submit_score` and `top_scores` functions |
| `README.md` | User-facing description, build and install steps (English) |
| `LICENSE` | MIT, `Copyright (c) 2026 devo.sk`, same as SonosNoc |
| `BeatStudio-M3.iml` | IntelliJ/Android Studio module file (source folder `src`) |
| `settings.gradle`, `build.gradle`, `gradle.properties`, `app/build.gradle` | Gradle build. The app module points its source sets at the root `src/`, `res/` and `AndroidManifest.xml`; files are not moved |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/` | Gradle 9.6.0 wrapper (copied from SonosNoc) |
| `local.properties` | `sdk.dir` for this machine; not committed |

### Save data (SharedPreferences file `"save"`)

| Key | Meaning |
|---|---|
| `beats`, `total`, `lifetime` | Current beats, earned total, lifetime beats (stored as strings, doubles) |
| `albums`, `tap`, `ach`, `events`, `maxCombo` | Album count, tap upgrade level, achievement bitmask, caught events, best combo |
| `taps`, `fans`, `fansEarned`, `time` | Tap count, fans, fans earned total, last save timestamp (long) |
| `gear0`…`gearN`, `fan0`…`fanN` | Owned gear count and fan upgrade levels per index |
| `name` | Leaderboard display name (max 16 chars) |

Older saves without `fans` are migrated in `load()`. Keep that migration when changing the save format.

---

## 2. Collaboration Rules

- **Language.** Talk to the user in Slovak. In-game text is Slovak and stays Slovak. Code, comments and commit messages are English (assumed from the sibling project; confirm if this differs).
- **Dependency minimalism.** Do not add Kotlin, AndroidX, View Binding, layout XML or third-party libraries without asking.
- **Self-documenting code.** Expressive naming over comments. Comments only for non-obvious *why*, never to restate code.
- **Ask before** you add a dependency, change the signing setup, restructure the source layout, rename the package, or add a feature beyond the current scope.
- **Do not commit or create branches** unless the user asks. There is no git repo yet.
- **Never commit secrets.** The Supabase URL and publishable key are in `MainActivity.java`. The publishable key is designed to be public, but do not add service-role or other private keys to the repo.
- **Reporting.** State what you verified (which commands, which results) and what you did not.

---

## 3. Architecture Rules

- **Game logic and UI stay together in `MainActivity` for now.** Do not split files unless the user asks; the single-file layout is the current design.
- **The UI thread must never block.** Network calls run on a `Thread` and post results back via `runOnUiThread` (see `showBoard`).
- **Sound is synthesized, not loaded.** Keep audio as generated PCM in `buildSound()`. Do not add audio asset files without asking.
- **Voices are a fixed pool.** `voices` holds four `AudioTrack`s in `MODE_STATIC`; `hit()` rotates through them with `nextVoice`. Release them in `onDestroy()`.
- **Persist through `save()` / `load()` only.** Add every new persisted field to both, with a default for older saves.
- **Leaderboard is server-authoritative for storage, client-authoritative for score.** The server keeps the max score per player UUID (`greatest(...)`), so a lower score never overwrites a higher one. The UUID is the player's identity; do not key anything on name.
- **Stored score is the same double as the displayed lifetime total.** Do not change the leaderboard score source without checking `leaderboard.sql` constraints (`0 <= score < 1e18`, name 1–16 chars).

---

## 4. Commit Style

Use **Conventional Commits**, written in English, imperative mood, lowercase subject, max 72 chars.

```
<type>(<scope>): <imperative summary>
```

Types: `feat`, `fix`, `refactor`, `perf`, `docs`, `style`, `build`, `chore`.
Scopes: `game`, `sound`, `ui`, `save`, `board`, `build`, `docs`, `db`.

One logical change per commit. Do not mix refactors with behavior changes. (Applies once the repo is under git.)

---

## 5. Coding Guidelines

- Java source level: match what the Gradle build will define (none yet). Write in the conservative style already used: anonymous inner classes over lambdas, no `var`, no records. Match the surrounding code.
- No code comments except non-obvious *why* notes.
- Game balance constants (`NAMES`, `COST`, `BPS`, `ALBUM_AT`, `FAN_*`, `ACH_*`) live at the top of `MainActivity`. Do not duplicate them.
- Numbers shown to the user go through the existing formatting helpers; do not hand-format.
- Everything in the UI is programmatic. Keep that style; do not introduce XML layouts.
- Achievements and fan bonuses are index-based arrays. Adding one means updating every parallel array (`*_NAMES`, `*_DESC`, `*_BASE`, `*_MAX`, `ACH_*`) and the matching `save()`/`load()` key.

---

## 6. Working Principles (Karpathy-inspired)

Behavioral guidelines for LLM-written code, based on Andrej Karpathy's observations about common coding-agent failure modes. Bias toward caution over speed; for trivial tasks, use judgment.

### Think Before Coding

- State assumptions explicitly. If uncertain, ask instead of guessing.
- If a request has multiple reasonable interpretations, present them rather than silently picking one.
- If a simpler approach exists, say so and push back when warranted.
- If something is unclear, stop, name what is confusing, and ask.

### Simplicity First

- Write the minimum code that solves the stated problem.
- No features beyond what was asked, no abstractions for single-use code, no configurability nobody requested.
- No error handling for scenarios that cannot happen in this app's context.
- If the solution is much longer than the problem warrants, rewrite it shorter.

### Surgical Changes

- Touch only what the request requires. Do not "improve" adjacent code, comments, or formatting.
- Match the existing style even if you would write it differently.
- Remove only imports, variables, and functions that your own change made unused; mention pre-existing dead code instead of deleting it.
- Every changed line must trace back to the request.

### Goal-Driven Execution

- Turn the task into a verifiable goal before starting.
- For multi-step work, state a short plan where each step has a check.
- Loop until the check passes, then report what was verified and what was not.

---

## 7. Verification Commands

| Command | Purpose |
|---|---|
| `./gradlew assembleDebug` | Compile and package a debug APK to `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew clean assembleDebug` | Same, from a clean state |

**JDK requirement.** The system default JDK (`/usr/lib/jvm/java-25-openjdk-amd64`) has no `javac`, so Gradle fails with "does not provide the required capabilities: [JAVA_COMPILER]". Run Gradle with a full JDK:

```
export JAVA_HOME=/home/lukas/work/android/.jdk/jdk-21.0.13.1+2
./gradlew assembleDebug
```

**Verified (2026-12-20):** `./gradlew clean assembleDebug` succeeds with JDK 21.0.13; `aapt dump badging` on the APK reports `sk.devo.app.beatstudio`, minSdk 23, targetSdk 35, versionCode 1, INTERNET permission.

**Release build:** `./gradlew assembleRelease` signs with `key.jks` in the project root (git-ignored; password from `KEYSTORE_PASSWORD`, default `android`). The CI workflow in `.github/workflows/build.yml` decodes that key from the `KEYSTORE_BASE64` secret and publishes `BeatStudio-M3-release` plus the R8 `mapping.txt`; it runs only when that secret is set. A `v*` tag also creates a GitHub Release. `versionCode` is `100 + commit count`; `versionName` comes from `git describe --tags --match 'v[0-9]*'`. Do not commit `key.jks`.

**Project keystore:** `key.jks` (alias `app`, RSA 2048, PKCS12, valid 10 000 days, `CN=Beat Studio M3, O=devo.sk, C=SK`) was generated on 2026-12-20 with the default password `android`. It exists only on this machine and is git-ignored. Back it up somewhere safe; without it, an installed update cannot be signed with the same key.

**Verified release (2026-12-20):** `assembleRelease` succeeded with that `key.jks`; apksigner verifies the APK (v1 and v2) with the signer DN above, `versionCode 101`, `versionName 0.0.0-dev` (no tags yet). The CI run has not been executed; it needs the GitHub secrets set (`KEYSTORE_BASE64` from `base64 key.jks`, plus the password/alias secrets if they differ from the defaults).

There are no tests. Runtime behavior (sound, leaderboard, persistence, animations) is not verified by any build step; it needs a device or emulator. Say so explicitly when reporting.

---

## 8. Known Issues (raise with the user before fixing)

1. **Package mismatch.** Application ID and namespace are `sk.devo.app.beatstudio`, but the Java sources live in `com.lukas.beatstudio` and the manifest references `com.lukas.beatstudio.MainActivity`. This builds, but moving the sources to `sk/devo/app/beatstudio/` would be a structural change; ask first. The `package` attribute was removed from the manifest because Gradle 9 rejects it.
2. **Hardcoded Slovak strings.** All UI text is in `MainActivity.java`. Localization would need `strings.xml` and locale folders; ask first.
3. **Single large Activity.** Game logic, UI, sound and networking are in one file (~770 lines). Splitting is a structural change; ask first.
4. **Leaderboard has no client-side rate limit or validation beyond DB constraints.** The score is sent as the client computes it. This is a known trust boundary of a casual game.
5. **Save and leaderboard run on separate paths.** `save()` uses `apply()` (async) and is called from several points; a crash between a score change and a save can lose progress. Not yet investigated.
