#!/bin/sh
# What a release page says: tools/release_notes.sh 0.13.0 [windows]
# The changelog of this version and of the smaller ones before it with the same first two numbers, and how to install it.
# With "windows" nothing is said about phones.
set -eu
notes=$(awk -v v="## $1" -v same="## ${1%.*}." '$0 == v { on = 1; next } /^## / { on = on && index($0, same) == 1 } on' "$(dirname "$0")/../CHANGELOG.md")
[ -n "$notes" ] || { echo "CHANGELOG.md says nothing about $1" >&2; exit 1; }
printf '%s\n' "$notes" | sed -e '/./,$!d'
cat <<END

## Install it

- **Windows 10 or 11:** download \`Tabiji-$1-Windows.zip\`, unpack it, and start \`Tabiji.exe\`. The program is not signed,
  so Windows warns once: choose More info, then Run anyway. From then on it updates itself. The file with "update" in its
  name is what it fetches for that, nobody needs it by hand.
END
[ "${2:-}" = windows ] || cat <<'END'
- **Android 8 or newer:** download the APK on the phone and open it. Android asks once whether your browser may install
  apps. A newer version goes over the old one, and everything stays.
END
echo '- `SHA256.txt` has the checksums.'
