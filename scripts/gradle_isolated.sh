#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/17.0.17-tem}"
# The wrapper rejects unsafe destinations before SDK lookup, then inspects and
# creates runtime/cache paths under its project lock.
unset GRADLE_USER_HOME
# Only the PT runner with a completed same-workspace repository check supplies this.
if [[ ${1:-} == verifyMetropolis && -n ${GC_PT_CITY_COHORT:-} ]]; then
    set -- "$@" --no-build-cache -I "${GC_PT_RELEASE_ROOT:?}/scripts/pt-city.gradle"
fi
exec python3 -B scripts/locked_gradle.py "$@"
