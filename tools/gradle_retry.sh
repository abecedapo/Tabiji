#!/bin/sh
# Runs Gradle and tries again only when a library server was busy. A failed test fails at once.
for attempt in 1 2 3 4 5 6; do
    ./gradlew "$@" > gradle.log 2>&1 && { tail -n 20 gradle.log; exit 0; }
    grep -qE "status code (429|50[0-9])|Read timed out|Connection reset" gradle.log || break
    echo "A library server was busy, attempt $attempt. Trying again in 30 seconds."
    sleep 30
done
cat gradle.log
exit 1
