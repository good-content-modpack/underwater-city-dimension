#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
ABYSSAL_WORK_ROOT="$(python3 -B scripts/work_paths.py)"
export ABYSSAL_WORK_ROOT
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/17.0.17-tem}"
if [[ ! -x "$JAVA_HOME/bin/java" ]]; then
    printf 'Missing Java 17 SDK: %s; set JAVA_HOME to an installed Java 17 SDK\n' "$JAVA_HOME" >&2
    exit 2
fi
export PATH="$JAVA_HOME/bin:$PATH"
case "${ABYSSAL_SHARED_GRADLE_CACHE:-false}" in
    false) export GRADLE_USER_HOME="$ABYSSAL_WORK_ROOT/gradle-home" ;;
    true)
        # Explicit opt-in only. The wrapper holds the genuine shared Forge
        # cache record lock; independent isolated jobs use only a project lock.
        export GRADLE_USER_HOME="$HOME/.gradle"
        python3 -B - <<'PY'
from pathlib import Path
import os
import sys
sys.path.insert(0, str(Path.cwd() / 'scripts'))
from work_paths import no_symlinks
cache = Path.home() / '.gradle'
no_symlinks(cache)
if cache.exists() and (not cache.is_dir() or cache.stat().st_uid != os.getuid()):
    raise SystemExit('Shared Gradle cache must be an owned nonsymlink directory: ' + str(cache))
PY
        ;;
    *) printf 'ABYSSAL_SHARED_GRADLE_CACHE must be true or false\n' >&2; exit 2 ;;
esac
export TMPDIR="$ABYSSAL_WORK_ROOT/tmp"
export JAVA_OPTS="${JAVA_OPTS:-} -Djava.io.tmpdir=$TMPDIR"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djava.io.tmpdir=$TMPDIR"
mkdir -p "$GRADLE_USER_HOME" "$TMPDIR"
exec python3 scripts/locked_gradle.py "$@"
