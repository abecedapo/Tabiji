# Tabiji

A text RPG for phones and computers in which two friends learn Japanese together. 旅路 (tabiji) means a journey.

This is phase 0, a test build. It has to prove three things before the real game is built:

- Two players, each on a phone or a computer, can play one fight and always reach the same result.
- One consistent drawing style works at every size and in several colours.
- The game can read AnkiDroid on the phone and Anki on the computer.

## Build it

You need JDK 17 or newer and the Android SDK with platform 37. Android Studio brings both.

```
./gradlew :app:assembleDebug
```

The APK lands in `app/build/outputs/apk/debug`. For the computer version, run:

```
./gradlew :desktop:run
```

Practice works at once. To play with a friend, set up the
backend first: [docs/backend.md](docs/backend.md).

Run all tests with `./gradlew test`. The screen tests draw every screen into `app/build/screens`.

## Where things are

| Folder | Holds |
| --- | --- |
| `core/rules` | The fight. Plain Kotlin, no Android, no network |
| `core/session` | Keeping two phones in step |
| `core/anki` | What the game reads from Anki, and AnkiConnect for computers |
| `integration/anki` | Reading AnkiDroid |
| `ui` | All screens, shared by phone and computer |
| `app` | The Android app around them |
| `desktop` | The computer program around them |
| `backend/supabase` | Database functions and their tests |
| `art` | Source drawings, materials, variants, places and the catalogue |
| `tools` | Checks for texts and drawings |
| `docs` | [Building and releasing](docs/build.md), [backend](docs/backend.md), [drawing style](docs/style.md) |

## Dependencies

Compose Multiplatform, AndroidX Activity, kotlinx.coroutines and kotlinx.serialization. Tests use JUnit, Robolectric
and Roborazzi. Exact versions are in `gradle/libs.versions.toml`. The font is Noto Sans JP (SIL Open Font License).
