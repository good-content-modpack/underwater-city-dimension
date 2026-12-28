#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/17.0.17-tem}"
# The wrapper rejects unsafe destinations before SDK lookup, then inspects and
# creates runtime/cache paths under its project lock.
unset GRADLE_USER_HOME
exec python3 -B scripts/locked_gradle.py "$@"
