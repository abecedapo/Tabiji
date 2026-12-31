# Tabiji

A text RPG for phones and computers in which you learn Japanese on the way. 旅路 (tabiji) means a journey.

Every fight is won with Japanese, and teaches it: you answer to hit, and read to block. What you learn opens things to do:
gathering after a few signs, fishing after hiragana, mining, cooking and tracking with each chapter of grammar, and brewing with the first if. Finds become gear,
and gear makes fights easier. Six regions lie between the village at the river and an old fire at the end
of the road: hills with a mine, a valley with a house for you, a coast, a city below the sea, a temple above the clouds
and a plain of ash.

- The whole game works for one player, without a friend and without a connection. Nothing waits for anybody.
- One friend can travel with you. Then new tasks count for both, and you can fight and read side by side, even if one of
  you knows everything and the other one nothing.
- With more friends you fight in parties of up to four, spar, trade, write and see each other in the contests of the day.
- 113 short lessons that come up inside the fights, a final exam for each of 20 chapters, and repetition on the day you
  would forget. A short check at the beginning finds what you know already.
- Five daily quests, tasks that fit what you find hard, a book to read, a voice to listen to, and your own Anki decks.
- One character, and everything you learned, moves between a phone and a computer.

## Play it

The [releases](https://github.com/abecedapo/Tabiji/releases) have an APK for Android 8 or newer and a ZIP for Windows.
The page of each release says how to install it. On Windows the game updates itself after that.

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
| `core/rules` | Fights, duels, contests, the ways below, fishing, digging, tracking, cooking, brewing and skills. Plain Kotlin, no Android, no network |
| `core/learn` | Lessons, exams, repetition and reading puzzles, with all texts in `src/main/resources/learn` |
| `core/world` | Characters, places, people, items and quests, with all texts in `src/main/resources/world` |
| `core/session` | Talking to the server and keeping two devices in step |
| `core/anki` | What the game asks Anki, and AnkiConnect for computers |
| `integration/anki` | Talking to AnkiDroid |
| `ui` | All screens, shared by phone and computer |
| `app` | The Android app around them |
| `desktop` | The computer program around them |
| `backend/supabase` | Database functions and their tests |
| `art` | Source drawings, materials, variants, places and the catalogue |
| `tools` | Checks for texts and drawings, and the sounds, which `sound.py` calculates |
| `docs` | [Learning](docs/learning.md), [world and content](docs/world.md), [building and releasing](docs/build.md), [backend](docs/backend.md), [drawing style](docs/style.md) |

## Dependencies

Compose Multiplatform, AndroidX Activity, kotlinx.coroutines and kotlinx.serialization. Tests use JUnit, Robolectric
and Roborazzi. Exact versions are in `gradle/libs.versions.toml`. The font is M PLUS Rounded 1c (SIL Open
Font License).
