#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
java_home="${JAVA_HOME:-$HOME/.sdkman/candidates/java/17.0.17-tem}"
temp_parent="${TMPDIR:-$HOME/.tmp}"
mkdir -p "$temp_parent"
work="$(mktemp -d "$temp_parent/abyssal-fast.XXXXXXXX")"
trap 'rm -rf -- "$work"' EXIT
mkdir "$work/classes" "$work/tmp"
export TMPDIR="$work/tmp"
# The pipeline, including find's exit code, must succeed before consuming any paths.
find "$root/planner/src" -name '*.java' -type f -print0 | sort -z >"$work/sources"
mapfile -d '' -t sources <"$work/sources"
"$java_home/bin/javac" -J-Djava.io.tmpdir="$TMPDIR" --release 17 -d "$work/classes" "${sources[@]}"
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx512m -cp "$work/classes" com.goodcontent.underwatercity.planning.PlannerContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx1g -cp "$work/classes" com.goodcontent.underwatercity.planning.MetropolisContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx256m -cp "$work/classes" com.goodcontent.underwatercity.planning.FluidInterfaceContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx512m -cp "$work/classes" com.goodcontent.underwatercity.planning.HullContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx256m -cp "$work/classes" com.goodcontent.underwatercity.planning.MetropolisJourneyContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -XX:ActiveProcessorCount=2 -Xmx512m -cp "$work/classes" com.goodcontent.underwatercity.planning.MetropolisSupportContracts
