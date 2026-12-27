#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/17.0.17-tem}"
if [[ ! -x "$JAVA_HOME/bin/java" ]]; then
    printf 'Missing Java 17 SDK: %s; set JAVA_HOME to an installed Java 17 SDK\n' "$JAVA_HOME" >&2
    exit 2
fi
export PATH="$JAVA_HOME/bin:$PATH"
# The Python wrapper inspects and creates runtime/cache paths under its project lock.
unset GRADLE_USER_HOME
exec python3 -B scripts/locked_gradle.py "$@"
