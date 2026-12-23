#!/usr/bin/env bash
# Maven for CI, run in the project directory. Tests run once: a failed test stays a failure.
# Only when a server refuses a file is it taken from Google's official copy.
set -uo pipefail
# Maven itself, once per job.
if [ -z "${MVNW_REPOURL+set}" ]; then
  for MVNW_REPOURL in '' https://maven-central.storage-download.googleapis.com/maven2 ''; do
    export MVNW_REPOURL
    sh mvnw -B -v && break
    sleep "${CI_MAVEN_PAUSE:-20}"
  done
  echo "MVNW_REPOURL=$MVNW_REPOURL" >> "${GITHUB_ENV:-/dev/null}"
fi
# Then the command with its libraries.
log=$(mktemp)
sh mvnw -B -ntp "$@" 2>&1 | tee "$log" && exit 0
grep -qE 'Could not transfer|could not be resolved' "$log" || exit 1
echo 'Maven Central refused a file. Once more, from the second official server.'
sh mvnw -B -ntp -U -s "$(dirname "$0")/../.mvn/central-mirror.xml" "$@"
