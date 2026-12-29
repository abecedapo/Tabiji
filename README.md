# Tabiji

A text RPG for phones and computers in which you learn Japanese on the way. 旅路 (tabiji) means a journey.

Version 0.5 is phase 2. It teaches hiragana and katakana, and adds a second story in which reading is what opens the
way: signs in the reeds, an island with a light, and crates with foreign labels.

- The whole game works for one player, without a friend and without a connection. Nothing waits for anybody.
- A friend can join at any time with a code. Then new tasks count for both, and you can fight and read side by side,
  even if one of you knows everything and the other one nothing.
- 16 short lessons, two exams that can be taken without any lesson, and repetition on the day you would forget.
- One character, and everything you learned, moves between a phone and a computer.

Vocabulary, grammar and Anki decks come in the next phases.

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
| `core/learn` | Lessons, exams, repetition and reading puzzles, with all texts in `src/main/resources/learn` |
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
| `docs` | [Learning](docs/learning.md), [world and content](docs/world.md), [building and releasing](docs/build.md), [backend](docs/backend.md), [drawing style](docs/style.md) |

## Dependencies

Compose Multiplatform, AndroidX Activity, kotlinx.coroutines and kotlinx.serialization. Tests use JUnit, Robolectric
and Roborazzi. Exact versions are in `gradle/libs.versions.toml`. The font is M PLUS Rounded 1c (SIL Open
Font License).
