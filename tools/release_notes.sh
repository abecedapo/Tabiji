#!/bin/sh
# What a release page says: tools/release_notes.sh 0.12.0
# The part of the changelog about this version, and how to install it.
set -eu
notes=$(awk -v v="## $1" '$0 == v { on = 1; next } /^## / { on = 0 } on' "$(dirname "$0")/../CHANGELOG.md")
[ -n "$notes" ] || { echo "CHANGELOG.md says nothing about $1" >&2; exit 1; }
printf '%s\n' "$notes" | sed -e '/./,$!d'
cat <<'END'

## Install it

- **Android 8 or newer:** download the APK on the phone and open it. Android asks once whether your browser may install
  apps. A newer version goes over the old one, and everything stays.
- **Windows 10 or 11:** download the ZIP, unpack it, and start `Tabiji.exe`. The program is not signed, so Windows warns
  once: choose More info, then Run anyway. For an update, replace the folder. Your character is not in it.
- `SHA256.txt` has the checksums.
END
