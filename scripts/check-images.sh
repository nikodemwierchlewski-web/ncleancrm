#!/usr/bin/env bash
# The PostgreSQL and Java images are pinned, so they never refresh on their own, and newer releases carry security
# fixes. An outdated pin is a warning after a push and an error in the weekly check.
set -euo pipefail
cd "$(dirname "$0")/.."
outdated=0
check() { # file with the pinned image, command which prints the release
  local pinned tag old new digest
  pinned="$(awk '$1 == "FROM" { print $2; exit }' "$1")"
  tag="${pinned%@*}"
  docker pull -q "$tag" > /dev/null || { echo "::warning::$tag: Docker Hub does not answer, not checked."; return 0; }
  old="$(docker run --rm --entrypoint sh "$pinned" -c "$2")"
  new="$(docker run --rm --entrypoint sh "$tag" -c "$2")"
  if [ -n "$old" ] && [ "$old" = "$new" ]; then echo "$tag: $old is the newest release"; return 0; fi
  digest="$(docker inspect --format '{{index .RepoDigests 0}}' "$tag")"
  echo "::warning file=$1::$tag: $old is pinned, $new is available. Read its release notes, then: git grep -l ${pinned##*:} -- Dockerfile Dockerfile.postgres 'compose*.yaml' scripts src | xargs sed -i 's/${pinned##*:}/${digest##*:}/g'"
  outdated=1
}
check Dockerfile.postgres "postgres --version | awk '{ print \$3 }'"
check Dockerfile "java -version 2>&1 | awk -F '\"' 'NR == 1 { print \$2 }'"
[ "$outdated" = 0 ] || [ "${GITHUB_EVENT_NAME:-}" != schedule ]
