# Tabiji

A text RPG for Android in which two friends learn Japanese together. 旅路 (tabiji) means a journey.

This is phase 0, a test build. It has to prove three things before the real game is built:

- Two phones can play one fight and always reach the same result.
- One consistent drawing style works at every size and in several colours.
- The game can read AnkiDroid on the same phone.

## Build it

You need JDK 17 or newer and the Android SDK with platform 37. Android Studio brings both.

```
./gradlew :app:assembleDebug
```

The APK lands in `app/build/outputs/apk/debug`. Practice works at once. To play with a friend, set up the
backend first: [docs/backend.md](docs/backend.md).

Run all tests with `./gradlew test`. The screen tests draw every screen into `app/build/screens`.

## Where things are

| Folder | Holds |
| --- | --- |
| `core/rules` | The fight. Plain Kotlin, no Android, no network |
| `core/session` | Keeping two phones in step |
| `integration/anki` | Reading AnkiDroid |
| `app` | Screens and everything Android |
| `backend/supabase` | Database functions and their tests |
| `assets-src` | Source drawings and palettes |
| `tools` | Checks for texts and drawings, font preparation |
| `docs` | [Building and releasing](docs/build.md), [backend](docs/backend.md), [drawing style](docs/style.md) |

## Dependencies

Jetpack Compose, AndroidX Activity, kotlinx.coroutines and kotlinx.serialization. Tests use JUnit, Robolectric
and Roborazzi. Exact versions are in `gradle/libs.versions.toml`. The font is Noto Sans JP (SIL Open Font License).
