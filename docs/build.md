# Building and releasing

## Three builds

| Build | Command | Signed with | Use |
| --- | --- | --- | --- |
| Debug | `./gradlew :app:assembleDebug` | A throwaway key from your computer | Development |
| Staging | `./gradlew :app:assembleStaging` | The test key | You and your friends |
| Release | `./gradlew :app:assembleRelease` | The release key, which does not exist yet | Phase 8 |

They install next to each other, because each has its own application ID.

A debug APK is signed with a key that differs on every computer. Android accepts an update only when it is signed
with the same key as the installed app, so a debug APK from another computer cannot update it. The test key is
permanent. If it is lost, everyone has to uninstall and start again.

## The computer version

`./gradlew :desktop:run` starts it from the source. `./gradlew :desktop:packageMsi` makes an installer, on Windows only.

`tools/windows_zip.sh` builds the portable version on Linux or macOS. It bundles Java, so players install nothing.
GitHub builds it on every push and starts it on a real Windows. `Tabiji - second player.exe` is a separate player,
for testing two players on one computer.

The program is not signed. Windows warns about that at the first start.

## Local settings

Copy `backend.properties.example` to `backend.properties` and `signing.properties.example` to
`signing.properties`. Git ignores both. Environment variables with the same names win over the files.

## GitHub

`Check` runs on every push: texts, drawings, tests and a test APK, which you find under the run's artifacts.
`Release` runs when you push a tag such as `v0.1.0` and publishes the APK under Releases.

Add these under Settings, Secrets and variables, Actions:

| Secret | Value |
| --- | --- |
| `SUPABASE_URL` | Project address |
| `SUPABASE_KEY` | Publishable key |
| `TEST_KEYSTORE_BASE64` | The key file as one line: `base64 -w0 tabiji-test.jks` |
| `TEST_KEYSTORE_PASSWORD` | Its password |

Without them the build still works, but the APK plays only alone and cannot update an installed one.
