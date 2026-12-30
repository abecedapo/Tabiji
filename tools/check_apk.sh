#!/bin/sh
# Checks an APK before it goes out: tools/check_apk.sh NEW.apk [THE ONE THAT IS OUT.apk]
# Android only installs an update with the same ID, the same key and a higher number.
set -eu
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)
name() { "$tools/aapt2" dump badging "$1" | sed -n "s/^package: .*name='\([^']*\)' versionCode='\([^']*\)' versionName='\([^']*\)'.*/\1 \2 \3/p"; }
key() { "$tools/apksigner" verify --print-certs "$1" 2> /dev/null | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1; }
set -- "$1" "${2:-}" $(name "$1")
new_key=$(key "$1")
[ -n "$new_key" ] || { echo "$1 is not signed"; exit 1; }
echo "$3, version $5 with number $4, key $new_key, $(wc -c < "$1") bytes"
[ -n "$2" ] || { echo "Nothing is out yet, so there is nothing to compare"; exit 0; }
old_key=$(key "$2")
set -- "$@" $(name "$2")
echo "Out: $6, version $8 with number $7, key $old_key"
[ "$3" = "$6" ] || { echo "The ID changed, so this would be a second app"; exit 1; }
[ "$new_key" = "$old_key" ] || { echo "The key changed, so nobody could update"; exit 1; }
[ "$4" -gt "$7" ] || { echo "The number has to be higher than $7"; exit 1; }
echo "It updates the version that is out"
