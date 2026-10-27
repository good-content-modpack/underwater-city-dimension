# Isolated generation tooling

All generated runtime state defaults to `<project>/.runtime`. Set
`ABYSSAL_WORK_ROOT=/home/dev/.tmp/abyssal-my-fresh-run` to use another **new,
empty, dedicated directory beneath HOME**. The validator claims it with
`.abyssal-runtime-owner`; future invocations require that marker. Never point it
at a player world, shared review artifacts, HOME, a project ancestor, or source
files. Nonempty unmarked roots, traversal components and symlinked managed
runtime paths fail with actionable errors. Do not mark another directory by hand
to bypass this check. Existing baseline/evidence directories are not migrated or
removed. Use a new root per candidate when retaining native failures.

The Python validator also runs during direct Gradle configuration; shell and
Gradle therefore agree on the root. Under it:

* `client/<profile>`: integrated client worlds, options and logs;
* `server/<profile>`: dedicated development server;
* `gametest/<profile>`: disposable authored native fixtures/restart world;
* `tmp`, `gradle-home`, `dependencies`, `native-deps`: isolated support files;
* `client-captures`, `traversal-captures`, `generation-corpus`: scoped evidence.

No client/server/GameTest working directory is shared. Existing worlds, saves,
captures, restart markers, crash reports or native/console log destinations are
**refused**, never deleted, moved into a hidden archive or overwritten. Even an
empty existing log or captures directory is evidence of an earlier attempt.
Choose a NEW owned `ABYSSAL_WORK_ROOT` for each attempt, including after failure.
Log files use exclusive creation, and guards run before downloads/native startup.
Prepared configuration files may be reused only if byte-identical; changed
inputs are refused rather than reset. No player save is ever an input.

Native preparation requires explicit applicable
EULA authorization, then `ABYSSAL_ACCEPT_EULA=true`; absent that opt-in it fails
before downloads or writing EULA files. This variable is an assertion of prior
authorization, not a grant of it.

## Retained native preparation and explicit restart copy

`ABYSSAL_PREPARE_TARGET=client|server|gametest` restricts preparation to the
selected runtime. The default `all` validates every runtime and therefore refuses
any existing world or log in any of them. Review/traversal drivers explicitly
prepare `gametest` for their fresh seed and then `client` for their first client
launch; the completed seed world's logs are not revisited. Restart phases require
`ABYSSAL_PREPARE_TARGET=gametest`. These selectors do not bypass freshness checks
in the selected runtime. Bare Gradle native runs should select the relevant target
and still require scheduling clearance and EULA authorization.

`verify_restart.py` is an explicit **restart-from-copy**, not same-path reuse:

1. Refuse historical writer worlds, marker, log or provenance paths before launch.
2. Run the fresh writer and close its owned process group.
3. Hold the writer world's POSIX `session.lock`, reject symlinks/special files/
   hardlinks, and hash the persisted tree and marker.
4. Copy only that just-closed fresh writer world and marker into a unique new
   `restart-reader-<uuid>` owned root. Verify tree/marker hashes before and after
   copying. Publish `restart-provenance.json` in the writer root and
   `gametest/structural/restart-copy.json` in the reader root using exclusive
   creation. Receipts name both roots, the copy mode and world/marker/writer-log
   SHA-256 digests. Nothing is moved or removed from the writer.
5. Launch the reader with its explicit child `ABYSSAL_WORK_ROOT`. Reader
   preparation verifies its copy receipt before startup; its native logs/cache
   are separate. Preserve both roots on success **and failure**. Successful
   completion additionally verifies that writer save/marker/log bytes stayed
   unchanged and the copied marker stayed unchanged.

This demonstrates persisted fresh-writer data reopened by another process from
an explicit copy; it is not proof of same-path save reuse. The isolated reader
defaults to its own Gradle/dependency/native cache roots and may require fresh
setup work. Explicit `ABYSSAL_SHARED_GRADLE_CACHE=true` may share only the
validated `$HOME/.gradle` cache as described below; dependency/native/runtime
outputs remain isolated. No hidden shared-cache optimization is introduced. The low-level pinned
`native-deps` Flite build may still replace its own source/build outputs; that
is not permission to prune worlds, captures, native logs or restart evidence.
Ephemeral Xauthority cookies are removed after owned displays close; they are
credentials, not retained world/capture evidence.

## Build-only generation iteration

```sh
scripts/verify_generation.sh
```

This calls `verifyGeneration -Pprofile=core`: `verifyFast` (production classes,
pure planner contracts and Python contracts), `jar`/`reobfJar`, and isolated
tooling contracts. It does **not** invoke incomplete `verifyFull`, MVP coverage,
Minecraft, native physics, client capture, severity-only log gates, or integrated
gameplay readiness. A passing build is only a generation-iteration build, not
native, visual, traversal, performance, Prism launch or final human acceptance.
Existing strict native tasks and their oracles are retained, not waived.

## Java, isolated caches and parallel runs

`scripts/gradle_isolated.sh` defaults to the already installed SDKMAN Java
`17.0.17-tem` at `$HOME/.sdkman/candidates/java/17.0.17-tem`; `JAVA_HOME` may
select another installed Java 17 SDK. It sets PATH, both launcher/child Java temp
properties, TMPDIR and Gradle user home to owned locations. No SDK is installed
by this tooling change.

`ABYSSAL_SHARED_GRADLE_CACHE=false` (the default) keeps the Gradle cache under
`ABYSSAL_WORK_ROOT/gradle-home`. Explicit `ABYSSAL_SHARED_GRADLE_CACHE=true`
opts into **only** `$HOME/.gradle`, after its ownership/no-symlink validation.
Arbitrary shared-cache paths and other boolean values are not accepted. This
option shares build dependencies only; it never permits reuse, overwrite or
pruning of runtime worlds, captures, markers or logs, and is not native acceptance.

Use this wrapper rather than bare `./gradlew`. It acquires, in order:

1. `<project>/.gradle/abyssal-build.lock` using `flock`, protecting that checkout's
   actual shared build outputs in both cache modes;
2. **only with explicit shared-cache mode**, the existing Forge POSIX record lock
   at `<ROOT.parents[1]>/.worklane/forge-cache.lock` (`$HOME/.worklane/forge-cache.lock`
   in the normal checkout layout), compatible with the Java FileChannel protocol.

There is **no home-wide heavy flock, slot or permission queue**. Independent
bounded functional jobs may run in parallel when checkouts/build outputs, Gradle
homes, runtimes, worlds, ports, displays and logs are isolated. A fresh runtime
root alone does not isolate the same checkout's build outputs. Preserve narrow
locks for actual shared-state conflicts; do not bypass them. Serialize only real
dependencies, unavoidable shared-state conflicts, demonstrated resource pressure,
or explicitly coordinated quiet windows for timing-sensitive measurements.

The wrapper uses no daemon and at most two workers by default. Do **not** nest
another acquisition of the same project flock: that deadlocks. Direct `./gradlew`
validates output paths but bypasses these wrapper locks.
Generated `.runtime`, build and cache files do not enter authored source identity;
changes to authored files during a run still invalidate acceptance.

Bounded Python checks (no Gradle/native processes):

```sh
python3 -B -m unittest discover -s scripts -p 'test_*.py'
bash -n scripts/gradle_isolated.sh scripts/verify_generation.sh
```

Tooling tests use unique synthetic directories beneath `$HOME/.tmp` and only
synthetic lock files. Restart/retention contracts retain success/failure fixtures
under `$HOME/.tmp/abyssal-synthetic-evidence`, outside the managed runtime root.
Adversarial link fixtures must never be placed inside a real runtime root: its
validator correctly rejects them on the next invocation. Tests never launch
Gradle, Minecraft or native compilation. If a root already contains unsafe or
historical evidence, do not delete it to make a check pass: use a fresh explicit
`ABYSSAL_WORK_ROOT` and report the retained failure separately.
