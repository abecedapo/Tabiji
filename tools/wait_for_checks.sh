#!/bin/sh
# Waits for the checks of one commit and fails if one of them did: tools/wait_for_checks.sh OWNER/REPOSITORY COMMIT
set -eu
for try in $(seq 90); do
    all=$(gh api --paginate "repos/$1/commits/$2/check-runs?per_page=100" --jq '.check_runs[] | select(.name != "release") | [.name, .status, .conclusion // ""] | @tsv')
    echo "$all" | grep -qE "$(printf '\t')(failure|cancelled|timed_out)" && { echo "Not everything has passed:"; echo "$all"; exit 1; }
    if echo "$all" | grep -q "^windows-start" && echo "$all" | grep -q "^play" && ! echo "$all" | grep -qvE "$(printf '\t')completed$(printf '\t')"; then
        echo "$all"; exit 0
    fi
    [ "$try" = 1 ] && echo "Waiting for the checks of $2. They start when the commit is on a branch."
    sleep 40
done
echo "The checks did not finish:"; echo "$all"; exit 1
