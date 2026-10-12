#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/17.0.16-tem}"
export GRADLE_USER_HOME="/home/dev/workspace_artifacts/reviews/abyssal-mvp/gradle-home"
export TMPDIR="/home/dev/workspace_artifacts/reviews/abyssal-mvp/tmp"
export JAVA_OPTS="${JAVA_OPTS:-} -Djava.io.tmpdir=$TMPDIR"
mkdir -p "$GRADLE_USER_HOME" "$TMPDIR"
cd "$root"
exec python3 scripts/locked_gradle.py "$@"
