#!/usr/bin/env bash
# Build-only generation iteration. No native processes or integrated MVP verdict.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
if (( $# )); then
    printf 'Usage: %s (configure paths through ABYSSAL_WORK_ROOT/JAVA_HOME)\n' "$0" >&2
    exit 2
fi
exec "$root/scripts/gradle_isolated.sh" verifyGeneration -Pprofile=core
