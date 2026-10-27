# Better Abyssal City — generation workbench

Minecraft 1.20.1 / Forge 47.4.13 / Java 17. **Prototype, not a gameplay-ready mod.**

The current development direction is a large, purpose-built underwater industrial
metropolis, now decaying, centered on exploration. Required routes should remain
intact and dry. Structural physics is a mandatory acceptance condition.
No pressure, spreading not-water, pumping, reclamation, actors or progression is
implemented by this generation work.

## Two explicitly different generators

* `better_abyssal_city:city`, version **11**: preserved twelve-building baseline,
  dimension `better_abyssal_city:abyssal`. Its existing native fixtures still test
  the baseline, **not** the new candidate.
* `better_abyssal_city:metropolis`, version **12**: experimental indexed
  metropolis in `better_abyssal_city:metropolis_preview`. Six districts, 48
  building parcels, twelve purpose-driven room/roof grammars, public atria,
  transit concourses, distributed stair spines, outside surface overlooks,
  backed text signs, a contained flooded ruin bay and east–west intercity rail.
  Its explicit persisted `authored_modded` palette uses exact pack-pinned Create
  Deco / Immersive Weathering assets and required closure. The separately selected
  `vanilla_core` profile is a mechanical/debug choice, never missing-mod fallback.
  Native, ordinary-travel and visual guarantees require their own current-input
  receipts; source features and a successful build do not imply those passes.

The candidate has a distinct codec and dimension so an unreviewed iteration does
not silently replace the baseline. Both codecs reject unsupported versions.
There is no save migration or retroactive chunk regeneration. Use **fresh
disposable review worlds**, never player saves, for development.

## Dependency-free checks and planning diagrams

```sh
scripts/verify_fast.sh
# Compiles planner sources with the installed SDKMAN Java 17.0.17-tem.
# Runs both preserved v11 contracts and the v12 candidate corpus.

java -cp planner/build/fast com.bettercontent.abyssal.planning.MetropolisReview \
  "$HOME/.tmp/abyssal-review-NEW-ID" 7182 0 0
```

The output directory must not exist. The export contains three depth-band SVG
planning diagrams, JSON graph/parcel/room coordinates, the frozen seed corpus,
and a placement TSV with responsible IDs. **Diagrams are not Minecraft renders.**
Pure checks cover final abstract voxels and conservative full-block walking;
they do not prove native stair/slab collision shapes or structural stability.

## Forge build and runtime

Read [`scripts/TOOLING.md`](scripts/TOOLING.md) before invoking wrappers. Run
independent bounded jobs in parallel with isolated mutable state; there is no
global heavy slot or permission queue. Parallel Gradle jobs need separate
checkouts/build outputs as well as fresh owned runtime/cache roots; the wrapper
locks shared outputs within the same checkout.

```sh
# Replace NEW-ID with a fresh run identifier; previous evidence must not be reused.
ABYSSAL_WORK_ROOT="$HOME/.tmp/abyssal-gen12-NEW-ID" scripts/verify_generation.sh
```

This is a build-only generation entry point, not complete native/visual
acceptance. `verifyFull` intentionally remains fail-closed for the unfinished
whole mod. It is not the generation iteration target.

This lane's user has explicitly authorized the Minecraft EULA for fresh owned
review runtimes. With `ABYSSAL_ACCEPT_EULA=true` and isolated runtime preparation, a developer
launch with `-Dabyssal.harness=true` exposes `/abyssal preview 0` and
`/abyssal preview 1` for the two adjacent candidate cities. Permission level 2 is
required. `/abyssal enter 0` still enters the old baseline; `/abyssal inspect`
reports the generator selected by the current dimension. These are development
commands, **not** a production survival entry loop. No server/client launch or
EULA acceptance is implied by the build command.

## Next iterations and evidence

See [`docs/generation-iterations.md`](docs/generation-iterations.md) for completed
slices, known gaps, review gates and the remaining implementation sequence.
[`docs/palette-audit.md`](docs/palette-audit.md) and `palette/` record exact pinned
Create Deco / Immersive Weathering artifact evidence. The original audit is static; the wired runtime resolver additionally checks exact
mod versions, block IDs, state properties, collision group and intentional sign
block entities before placement. Native safety and rendered quality still come
from named runtime/review receipts, not the static audit.

```sh
# Each invocation needs a NEW owned root; parallel jobs also isolate build outputs.
ABYSSAL_ACCEPT_EULA=true ABYSSAL_WORK_ROOT="$HOME/.tmp/abyssal-native-NEW-ID" \
  python3 -B scripts/run_metropolis_native.py --scenario collision \
  --seed 7182 --palette-profile authored_modded
# Other explicit scenarios: bootstrap, structure, restart.
# Real default-light native captures, not diagrams and not natural walking proof:
ABYSSAL_ACCEPT_EULA=true ABYSSAL_WORK_ROOT="$HOME/.tmp/abyssal-render-NEW-ID" \
  python3 -B scripts/capture_metropolis.py --seed 7182 --palette-profile authored_modded
```

Forced collision/structural fixtures are not ordinary player loading. Captures
use ordinary player tickets after camera relocation, not natural traversal.
Every old world, failed log and partial capture is retained. Run results and
review observations are written to owned evidence/runtime locations outside the
source tree, so a frozen candidate can remain identical throughout acceptance.

No main-pack deployment, pack acceptance, commits or pushes are part of this work.
