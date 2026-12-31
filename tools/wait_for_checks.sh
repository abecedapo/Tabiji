#!/bin/sh
# Waits for the checks of one commit and fails if one of them did: tools/wait_for_checks.sh OWNER/REPOSITORY COMMIT [windows]
# With "windows" at the end, only what a release for Windows alone needs.
set -eu
only='.*'; last='windows-start play'
[ "${3:-}" = windows ] && { only='check|windows-.*'; last='windows-start'; }
tab=$(printf '\t')
for try in $(seq 90); do
    all=$(gh api --paginate "repos/$1/commits/$2/check-runs?per_page=100" --jq '.check_runs[] | select(.name != "release") | [.name, .status, .conclusion // ""] | @tsv' | grep -E "^($only)$tab" || true)
    echo "$all" | grep -qE "$tab(failure|cancelled|timed_out)" && { echo "Not everything has passed:"; echo "$all"; exit 1; }
    ready=yes
    for name in $last; do echo "$all" | grep -q "^$name" || ready=no; done
    if [ $ready = yes ] && ! echo "$all" | grep -qvE "${tab}completed$tab"; then
        echo "$all"; exit 0
    fi
    [ "$try" = 1 ] && echo "Waiting for the checks of $2. They start when the commit is on a branch."
    sleep 40
done
echo "The checks did not finish:"; echo "$all"; exit 1
