#!/bin/bash
# Builds the portable Windows version on Linux or macOS: tools/windows_zip.sh JDK_ZIP OUT.zip [FOLDER_FOR_THE_UPDATE]
# JDK_ZIP is the Windows x64 JDK from adoptium.net, with the same main version as the local Java.
# On Windows itself, ./gradlew :desktop:packageMsi is simpler.
set -euo pipefail
cd "$(dirname "$0")/.."
jdk=$(realpath "$1"); out=$(realpath -m "$2"); work=$(mktemp -d)
mkdir -p "$(dirname "$out")"
version=$(grep -oP 'val appVersion = "\K[^"]+' desktop/build.gradle.kts)
main=$(grep -oP 'mainClass = "\K[^"]+' desktop/build.gradle.kts)

${GRADLE:-./gradlew} :desktop:windowsLibs -PwindowsJar --console=plain
unzip -q "$jdk" 'jdk*/jmods/*' -d "$work/jdk"
app="$work/Tabiji"; mkdir -p "$app/app"
jlink --module-path "$work"/jdk/*/jmods --output "$app/runtime" --strip-debug --no-header-files --no-man-pages \
    --add-modules java.base,java.desktop,java.datatransfer,java.logging,java.management,java.naming,java.prefs,java.xml,java.instrument,jdk.unsupported,jdk.crypto.ec,jdk.crypto.mscapi
cp desktop/build/windows-libs/*.jar "$app/app/"
cp -r app/src/main/assets/licenses "$app/licenses"
# The graphics library ships for every system in one file. Keep only Windows on Intel and AMD.
for jar in "$app"/app/*skiko-awt-runtime-all*.jar; do
    zip -q -d "$jar" '*linux*' '*macos*' '*windows-arm64*' '*.dylib*' '*.so*' || true
done

# The same small starter that jpackage puts in front of a Java program.
jmod extract --dir "$work/launcher" "$work"/jdk/*/jmods/jdk.jpackage.jmod
cp "$(find "$work/launcher" -name 'jpackageapplauncherw.exe')" "$app/Tabiji.exe"
python3 tools/set_icon.py "$app/Tabiji.exe" desktop/icons/tabiji.ico
{
    echo "[Application]"
    echo "app.mainclass=$main"
    for jar in "$app"/app/*.jar; do echo "app.classpath=\$APPDIR\\$(basename "$jar")"; done
    echo; echo "[JavaOptions]"
    echo "java-options=-Djpackage.app-version=$version"
    echo "java-options=-Xmx512m"
} | sed 's/$/\r/' > "$app/app/Tabiji.cfg"
cp "$app/Tabiji.exe" "$app/Tabiji - second player.exe"
sed 's/^\[JavaOptions\]/[ArgOptions]\r\narguments=--profile=2\r\n\r\n[JavaOptions]/' "$app/app/Tabiji.cfg" > "$app/app/Tabiji - second player.cfg"
rm -f "$out"; (cd "$work" && zip -q -r -9 "$out" Tabiji)
echo "$out, version $version"

# With a third argument, also the small file that the game fetches to update itself, see Updater.kt. It names the Java
# that it needs, because an update only brings the jars.
if [ -n "${3:-}" ]; then
    java=$(sed -nE 's/^JAVA_VERSION="([0-9]+).*/\1/p' "$app/runtime/release")
    update="$(realpath -m "$3")/Tabiji-$version-update-java$java.zip"
    mkdir -p "$(dirname "$update")" "$work/update"
    cp "$app"/app/*.jar "$work/update/"; echo "$main" > "$work/update/main.txt"
    rm -f "$update"; (cd "$work/update" && zip -q -9 "$update" main.txt *.jar)
    echo "$update"
fi
