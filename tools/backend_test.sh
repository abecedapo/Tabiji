#!/usr/bin/env bash
# Starts a throwaway copy of the backend on this computer: PostgreSQL with all migrations and PostgREST,
# the web layer that Supabase uses. Then runs the SQL tests and two complete games against it.
# Needs PostgreSQL 15 or newer. Usage: tools/backend_test.sh [gradle command]
set -euo pipefail
cd "$(dirname "$0")/.."
GRADLE="${1:-./gradlew}"
VERSION=v14.1
BIN="$(ls -d /usr/lib/postgresql/*/bin 2>/dev/null | sort -V | tail -1)"
DIR="$(mktemp -d)"
RUN=()
if [ "$(id -u)" = 0 ]; then
    # PostgreSQL refuses to run as root.
    id tabijipg >/dev/null 2>&1 || useradd -m tabijipg
    chown tabijipg "$DIR"
    RUN=(runuser -u tabijipg --)
fi
finish() { [ -n "${REST:-}" ] && kill "$REST" 2>/dev/null; "${RUN[@]}" "$BIN/pg_ctl" -D "$DIR/data" -m immediate stop >/dev/null 2>&1; rm -rf "$DIR"; }
trap finish EXIT

"${RUN[@]}" "$BIN/initdb" -D "$DIR/data" -U tabiji -A trust -E UTF8 --locale=C >/dev/null
"${RUN[@]}" "$BIN/pg_ctl" -D "$DIR/data" -o "-p 5599 -k $DIR -c listen_addresses=127.0.0.1" -l "$DIR/log" -w start >/dev/null
SQL=(psql -h 127.0.0.1 -p 5599 -U tabiji -d postgres -v ON_ERROR_STOP=1 -qAt)
"${SQL[@]}" -c "create role anon" -c "create role authenticated" -c "create schema extensions" -c "create extension pgcrypto schema extensions" -c "grant usage on schema public to anon, authenticated"
for f in backend/supabase/migrations/*.sql; do "${SQL[@]}" -1 -f "$f"; done
for f in backend/supabase/tests/*.sql; do
    answer="$("${SQL[@]}" -f "$f" | tail -1)"
    echo "$(basename "$f"): $answer"
    [ "$answer" = "all checks passed" ]
done

if [ -z "${POSTGREST:-}" ]; then
    curl -sfL --retry 3 "https://github.com/PostgREST/postgrest/releases/download/$VERSION/postgrest-$VERSION-linux-static-x86-64.tar.xz" | tar xJ -C "$DIR"
    POSTGREST="$DIR/postgrest"
fi
PGRST_DB_URI="postgres://tabiji@127.0.0.1:5599/postgres" PGRST_DB_SCHEMAS=public PGRST_DB_ANON_ROLE=anon PGRST_SERVER_PORT=3399 PGRST_SERVER_HOST=127.0.0.1 "$POSTGREST" >"$DIR/rest.log" 2>&1 &
REST=$!
for _ in $(seq 50); do curl -s -o /dev/null http://127.0.0.1:3399/ && break; sleep 0.2; done
TABIJI_TEST_SERVER=http://127.0.0.1:3399 "$GRADLE" :app:testDebugUnitTest --tests "${TESTS:-*BackendTest*}" --rerun
grep -q 'skipped="0"' app/build/test-results/testDebugUnitTest/*BackendTest.xml && echo "Games played over the real server functions"
