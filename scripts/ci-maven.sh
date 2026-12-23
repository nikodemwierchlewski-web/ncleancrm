#!/usr/bin/env bash
# Maven for CI, run in the project directory. Tests run once: a failed test stays a failure.
# Only when Maven Central refuses a library is the command repeated, from Google's official copy.
set -uo pipefail
log=$(mktemp)
sh mvnw -B -ntp "$@" 2>&1 | tee "$log" && exit 0
grep -qE 'Could not transfer|could not be resolved' "$log" || exit 1
echo 'Maven Central refused a file. Once more, from the second official server.'
sh mvnw -B -ntp -U -s "$(dirname "$0")/../.mvn/central-mirror.xml" "$@"
