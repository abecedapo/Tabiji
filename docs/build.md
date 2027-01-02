# Building and releasing

## Three builds

| Build | Command | Signed with | Use |
| --- | --- | --- | --- |
| Debug | `./gradlew :app:assembleDebug` | A throwaway key from your computer | Development |
| Staging | `./gradlew :app:assembleStaging` | The test key | You and your friends |
| Release | `./gradlew :app:assembleRelease` | The release key | Everyone |

They install next to each other, because each has its own application ID.

A debug APK is signed with a key that differs on every computer. Android accepts an update only when it is signed
with the same key as the installed app, so a debug APK from another computer cannot update it. The test key and the
release key are permanent. If one is lost, everyone has to uninstall and start again.

The release leaves out code that is never called, which makes it less than half as large. Crash reports then need
`app/build/outputs/mapping/release/mapping.txt` of the same build to be readable.

## The computer version

`./gradlew :desktop:run` starts it from the source. `./gradlew :desktop:packageMsi` makes an installer, on Windows only.

`tools/windows_zip.sh` builds the portable version on Linux or macOS. It bundles Java, so players install nothing.
GitHub builds it on every push and starts it on a real Windows. `Tabiji - second player.exe` is a separate player,
for testing two players on one computer.

### Updates

With a third argument, `tools/windows_zip.sh` also makes `Tabiji-VERSION-update-javaNN.zip`. It holds only the jars. The
game asks GitHub for the latest release when it starts and then every hour, fetches that file, compares it with the checksum GitHub shows for
it, puts the jars into `app/VERSION` and changes the list of jars that the starter reads. The next start uses them and
removes the old ones. If anything goes wrong before that last step, the old version stays as it was.

- Only releases that are not marked as a test version are found.
- A release with another main version of Java has another file name. The game then says that it has to be downloaded by hand.
- `Tabiji.exe --try-update=FILE.zip` does the same with a file on the computer, and `--try-update` alone with the newest
  release, whatever its number. The checks on GitHub use both.

The program is not signed. Windows warns about that at the first start.

## Local settings

Copy `backend.properties.example` to `backend.properties` and `signing.properties.example` to
`signing.properties`. Git ignores both. Environment variables with the same names win over the files.

## GitHub

| Workflow | Runs | Does |
| --- | --- | --- |
| `Check` | On every push | Texts, drawings, all tests, two games against the backend, a test APK, and the Windows version, started and updated on a real Windows |
| `Phone` | When you start it by hand | Installs the version before and the new one over it on Android 8 and Android 16, plays both, and reviews cards from a real AnkiDroid |
| `Release` | When you start it by hand, or push a tag | Builds, checks and publishes the Windows version |

`tools/phone_test.py` is what plays on the phone. It works with a phone or an emulator on your own computer too.

Add these under Settings, Secrets and variables, Actions:

| Secret | Value |
| --- | --- |
| `SUPABASE_URL` | Project address |
| `SUPABASE_KEY` | Publishable key |
| `RELEASE_KEYSTORE_BASE64` | From the note that `MakeKey` writes |
| `RELEASE_KEYSTORE_PASSWORD` | From the same note |
| `TEST_KEYSTORE_BASE64` | The test key as one line: `base64 -w0 tabiji-test.jks` |
| `TEST_KEYSTORE_PASSWORD` | Its password |

Without them the checks still work, but their APK plays only alone and cannot update an installed one. A release for
Windows needs the first two. An APK needs the next two as well, and with the test key in their place it says that it is a
test version.

The phone version rests since 0.13.0. Its code is still built and tested, but no APK is published. To bring it back, teach
`tools/phone_test.py` the new pages, let `Phone` run on every push again, and set `PHONE` in `release.yml` to `yes`.

## The release key, once

1. Run `java tools/MakeKey.java "C:\Tabiji key"` on your own computer. Any JDK from 17 on will do.
2. Copy the new folder to a second place, such as a USB stick or a password manager.
3. Open `tabiji-release.txt` there and add its two values as secrets on GitHub.

## A release, each time

1. Give the version a higher number in `app/build.gradle.kts` (both numbers) and in `desktop/build.gradle.kts`.
2. Describe it in `CHANGELOG.md` under a heading with exactly that number.
3. Merge it into `main`.
4. On GitHub choose Actions, Release, Run workflow. Pushing a tag such as `v0.13.1` does the same.

The workflow waits until `Check` has passed for that commit, and `Phone` as well for a release with an APK. It stops if the
number is out already, if a secret is missing, or if the server does not accept the address and the key. Nothing is
published in that case. With an APK it also stops if its key is not the one of the release before.

After that a real Windows installs the release before this one and lets it update itself from GitHub. If that does not work,
the release is turned into a test version, so no game fetches it. Everybody else gets the update when they start the game, or
within an hour if it is open.

## From the test version to the release

Tabiji Test and Tabiji are two apps on the phone, because their keys differ. To move a character, open Hero, Settings,
Play on another device in the test version, and choose Continue from another device in the new one. Both need a
connection for that. Then uninstall the test version. On a computer nothing has to be moved.
