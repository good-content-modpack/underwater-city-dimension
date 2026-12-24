#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
java_home="${JAVA_HOME:-$HOME/.sdkman/candidates/java/17.0.17-tem}"
mkdir -p "$root/planner/build/fast" "$root/planner/build/fast-tmp"
export TMPDIR="$root/planner/build/fast-tmp"
mapfile -t sources < <(find "$root/planner/src" -name '*.java' -type f | sort)
"$java_home/bin/javac" -J-Djava.io.tmpdir="$TMPDIR" --release 17 -d "$root/planner/build/fast" "${sources[@]}"
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx512m -cp "$root/planner/build/fast" com.goodcontent.underwatercity.planning.PlannerContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx1g -cp "$root/planner/build/fast" com.goodcontent.underwatercity.planning.MetropolisContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx256m -cp "$root/planner/build/fast" com.goodcontent.underwatercity.planning.FluidInterfaceContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx512m -cp "$root/planner/build/fast" com.goodcontent.underwatercity.planning.HullContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -Xmx256m -cp "$root/planner/build/fast" com.goodcontent.underwatercity.planning.MetropolisJourneyContracts
"$java_home/bin/java" -Djava.io.tmpdir="$TMPDIR" -XX:ActiveProcessorCount=2 -Xmx512m -cp "$root/planner/build/fast" com.goodcontent.underwatercity.planning.MetropolisSupportContracts
