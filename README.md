# Tabiji

A text RPG for phones and computers in which two friends learn Japanese together. 旅路 (tabiji) means a journey.

Version 0.4 is phase 1, the first chapter: you create a character, meet the people of Riverside, find out why the
Stone Boar charges at every cart, and decide with your friend what happens to its broken charm.

- Everything can be played alone and without a connection. A friend can join at any time with a code.
- New tasks count for both. Friends see each other in the same place, send gifts and fight side by side.
- People speak a little Japanese. Words are taught before they are needed, and kept in the journal.
- One character can move between a phone and a computer.

Lessons, exams and repetition come in phase 2.

## Build it

You need JDK 17 or newer and the Android SDK with platform 37. Android Studio brings both.

```
./gradlew :app:assembleDebug
```

The APK lands in `app/build/outputs/apk/debug`. For the computer version, run:

```
./gradlew :desktop:run
```

The game works at once, but only alone. To play with a friend, set up the backend first:
[docs/backend.md](docs/backend.md).

Run all tests with `./gradlew test`. The screen tests draw every screen into `app/build/screens`.

## Where things are

| Folder | Holds |
| --- | --- |
| `core/rules` | The fight. Plain Kotlin, no Android, no network |
| `core/world` | Characters, places, people, items and quests, with all texts in `src/main/resources/world` |
| `core/session` | Talking to the server and keeping two devices in step |
| `core/anki` | What the game reads from Anki, and AnkiConnect for computers |
| `integration/anki` | Reading AnkiDroid |
| `ui` | All screens, shared by phone and computer |
| `app` | The Android app around them |
| `desktop` | The computer program around them |
| `backend/supabase` | Database functions and their tests |
| `art` | Source drawings, materials, variants, places and the catalogue |
| `tools` | Checks for texts and drawings |
| `docs` | [World and content](docs/world.md), [building and releasing](docs/build.md), [backend](docs/backend.md), [drawing style](docs/style.md) |

## Dependencies

Compose Multiplatform, AndroidX Activity, kotlinx.coroutines and kotlinx.serialization. Tests use JUnit, Robolectric
and Roborazzi. Exact versions are in `gradle/libs.versions.toml`. The font is M PLUS Rounded 1c (SIL Open
Font License).
