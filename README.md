# Better Abyssal City — isolated prototype

## Publication status

Canonical source repository: [better-content/better-abyssal-city](https://github.com/better-content/better-abyssal-city)
(private). This is a published **development checkpoint**, not a completed gameplay MVP or release.
Implementation is paused at the owner's request; generation readiness is incomplete, hydraulics
and actors are not implemented, and integrated/distributable acceptance has not passed.
`verifyFull` remains intentionally fail-closed. No main-pack deployment is authorized or performed.
The pack's [deferred-features inventory](https://github.com/better-content/better-content-modpack/blob/agent/prestige-biome-preferences/docs/deferred-features.md)
owns the decision to revisit completion and integration.

Before resuming, replace exhaustive client steering as the primary navigability oracle with
validated native module movement, explicit connection contracts, assembled-world clearance and
connectivity checks, and short representative client smoke tests. This is a design direction,
not implemented or accepted verification; current traversal tooling is retained as experimental.

## Scope and authority

This repository owns the isolated prototype's implementation, module vocabulary, and test inputs.
Read [local instructions](AGENTS.md) and the
[shared documentation authority map](../../better-content-modpack/docs/README.md)
([online copy](https://github.com/better-content/better-content-modpack/blob/main/docs/README.md)).
Main-pack integration and release authority remain outside this experimental repository.

Experimental Forge 1.20.1 / Java 17 custom mod. **Not installed in Better Content.**
The implementation proceeds through blocking gates: generation and native structural/concurrent
acceptance first, then hydraulics/reclamation, local actor groups, and integrated acceptance.
A passing planner test is not native compatibility, performance, or visual acceptance.

## Current implementation boundary

Implemented: pure immutable regional planning; three inhabited elevation bands at Y=0/64/128;
procedural building sizes/floor counts; reusable framed shells, partitions, windows, corridors,
interior stairs, a vertical circulation spine and surface landing; deterministic damage;
ocean-separated cities and straight powered-rail connections; a chunk-owned Forge generator;
standalone dependency profiles; planner/voxel contracts; native structural test fixtures.

**Gate 1 is incomplete.** Native fixtures now cover twenty module/orientation combinations,
localized destruction and severed footings, partial-then-shuffled nine-chunk comparisons, and a
physical vanilla minecart journey between ocean-separated cities. Two separate JVMs verify saved
construction/destruction. Final transit headroom overrides city foundation intersections; generator
version 11 rejects older persisted generation contracts rather than silently mixing geometry.
Version 11 adds light at the furnishing corners and real generated block-entity instances, so
beds render in the initial chunk packet rather than depending on a later lazy server lookup.
The full native sweep checks actual block-entity maps without lazily initializing missing entries.
Version 10 lights all four room quadrants. Runtime natural spawn lists are explicitly empty,
not merely generation-time population; ordinary biome zombies are not the intended local ecology.
Version 9 adds real terminal stairs at tower landings instead of full-block jump lips and
bridges the one-cell clearance gap at each internal stair landing.
Version 8 differentiates paired furnished dormitories from open industrial workshops and
transverse upper offices, using existing vanilla beds, shelves and working benches. Beds do
not explode in this dimension; its fixed daytime remains unchanged. All furnishings have
finite grounded structural definitions in the standalone harness configuration. Version 7 preserves surviving pre-union frame voxels, including upper-band columns across lower
promenades, without rebuilding intentional stairwell/breach carving. Version 6 preserves ground-floor building ribs through access-route union carving and offsets
entrances into a structural bay rather than through a rib. Version 5 preserves supporting building ribs through room partitions and puts door apertures
between ribs. Version 4 places corridor ribs and footings on both actual outer walls, outside final union
carving; the previous four-cell grid erased the far-wall ribs. Version 3 restores authored lamps after circulation union carving; final-voxel regressions cover
city lamps and periodic transport lighting.
Whole composed-city envelopes for both styles are compared against complete final planned voxels,
checked with native RBP, observed for 1,200 settled ticks and completely reswept. During the
identified structural fixture interval, bounded native engine work is explicitly driven each tick
across both styles; an empty GameTest player list or enabled configuration alone does not prove
active physics. The corpus parser requires those native-work observations. This is bounded corpus
coverage, not proof of every possible world or a real-time performance measurement.
The earlier early-human gate is superseded. Internal readiness now requires eight fresh-seed
full-envelope structural cases, ordinary native player traversal without concealed preloading,
and agent inspection/repair of actual renders. Human architectural/gameplay review occurs only
after the integrated MVP is independently verified. Corpus and real-input traversal drivers are
implemented, but full fresh-candidate acceptance remains pending. Earlier corner/camera fixtures
and source bindings are not verdicts.
No mystery-fluid simulation, bulkhead, pump, Gatherer, or Warden is implemented yet. The generation
slice deliberately uses vanilla water until the hydraulic gate. There are no new aesthetic blocks.

## Completeness contract

`harness/requirements.json` is the authored scope ledger for **all four gates**, not a pass report.
It preserves the original 29 requirements and declares five additional readiness requirements.
Each criterion records implementation/test bindings, profiles, verification kinds, authored scenario
references and separate review-ready/human-acceptance blocking status. `harness/scenarios.json`
owns exact execution identities and counts; declarations never count as results.
Every criterion requires implementation and test bindings. `verifyCoverage` rejects omitted gates,
duplicate criteria, absent bindings, nonexistent files, and repository escapes. Missing gameplay
cannot be hidden by a passing generation slice. `verifyFull` includes this guard and remains blocked
until identity-bound complete verification orchestration is actually implemented. Its unconditional
failure must not be replaced with a success shortcut. Binding presence is not proof that tests ran
or passed; native correctness, performance, agent readiness and final human verdicts remain separate.

Failures require diagnosis and retry within the approved implementation task. They do not authorize
skipping a gate, dropping a requirement, or ending work at the first failed gate. Manual interaction is requested only for final human judgments after review readiness.
Production integration remains outside this repository's scope.

### Acceptable stopping points

Normal stopping status is **integrated MVP ready for player review**, only when all four phases,
the complete player loop, fresh exact-candidate native/multiplayer/restart/performance/visual
checks, agent movement/render assessment, and extracted distributable-payload verification pass.
The player loop includes entry/navigation, dangerous fluid, actors, breach, repair/sealing,
isolation, pumping/reclamation, finite harvest/carry/deposit, intercity travel and persistent
save/reopen consequences. No blocking defect, skipped required case, runtime ERROR/FATAL or
explicit failed operation, stale/mismatched result or required machine-verifiable UNKNOWN may remain.
Warnings remain recorded diagnostic observations, not correctness failures merely by severity/count. Deliver a validated
standalone Prism-compatible ZIP and usable player guide; do not operate Prism or claim an observed
Prism import. Final human acceptance is separate and cannot be synthesized by automation.

An explicit user pause/cancellation/scope change or a demonstrated external blocker outside safe
authorized remedies may pause work. Establish cause, try materially different safe remedies where
available, and request the smallest exact unblock. A failed test, first failed fix, shared-lock
waiting, elapsed effort, missing intermediate human feedback, passing source slice or unset Git
identity is not a stopping reason. Ordinary defects require repair/retry, not reduced scope.
Do not relabel incomplete required gameplay as non-blocking polish.

## Reproducible development

Installed Java: `$HOME/.sdkman/candidates/java/17.0.16-tem` (see workspace SDK inventory).
The checked-in Gradle 8.8 wrapper verifies its distribution hash; Forge is pinned to 47.4.13.
No other custom-mod builds or main-pack release operations are prerequisites.

Before builds/runtime work, register the output roots under the workspace maintenance policy:
`build/`, `planner/build/`, `.gradle/`, and `/home/dev/workspace_artifacts/reviews/abyssal-mvp/`.
Finish the task after stopping its producers; finish closes activity and deletes nothing.
Retain generated worlds and reports across handoffs by default under the
[shared retention policy](../../better-content-modpack/docs/policies/generated-data.md);
they do not become authored test fixtures.
Do not use old test worlds as acceptance inputs.

```sh
./scripts/verify_fast.sh
./scripts/gradle_isolated.sh verifyFast
python3 scripts/prepare_dependencies.py structural
./scripts/gradle_isolated.sh verifyWorld -Pprofile=structural
python3 -B scripts/verify_restart.py
./scripts/gradle_isolated.sh verifyFull -Pprofile=structural
```

`verifyFast` compiles the mod and runs a dependency-free pure core suite. The direct shell command
runs only the pure core, which can be tested without Forge/Minecraft downloads.
`verifyWorld` requires the structural or visual profile and runs native RBP tests with C2ME loaded.
It also requires an exact native PASS witness for every authored required test identity, rejects
missing/duplicate/unknown/failed/optional witnesses, rejects absent/wrong summaries, and rejects
ERROR/FATAL records and explicit failed operations at any severity. Unknown/repeated WARN records
are retained with line, logger, severity, payload and blocking status, but do not fail correctness
merely by their severity or count. A matching count alone is insufficient. Forge's unqualified
names for non-prefixed fixtures are mapped from actual registered methods to unique canonical
`owner.method` identities; ambiguity is rejected and the raw native name remains in each witness.
Bootstrap diagnostics have narrow, independently tested classifications: byte-verified Forge
language/core libraries, exact pinned C2ME absent-target startup groups, and secure userdev union
resource URLs. Partial/repeated groups, changed targets/severity/logger, unverified inputs and later
runtime records do not acquire verified compatibility labels. These evidence predicates are not
warning quotas, and no compatibility label exempts an ERROR/FATAL or explicit failed operation.
Configuration corrections are addressed with authored complete inputs. Empty native fixture terrain is prepared asynchronously and pending block-entity NBT is
explicitly cleared; a native regression checks equal-state air clearing. DUMMY incidents remain
blocking failed operations. Lag warnings remain visible performance diagnostics; only explicit,
scoped workload budgets establish performance failure. A raw GameTest success remains separate from strict runtime
acceptance. Fully parsed positive Forge DeferredWorkQueue
startup durations are recorded as diagnostics, not used as gameplay performance proof.
`verifyFull` deliberately fails while integrated acceptance is incomplete; it is not a shortcut to
calling a partially implemented MVP complete.

The Gradle launcher uses an isolated user home and the **same POSIX record-lock protocol and path**
as the workspace Forge source preparation. The standalone lock does not launch pack workflows.
Gradle component inputs use `gradle/verification-metadata.xml`; native mod inputs are separately
pinned and checked in `dependencies.lock.json`. Two exact local ForgeGradle output coordinates
are excluded from downloaded-artifact checksum verification: the mapped JAR and its project-AT
derivative, whose suffix is the authored AT file's SHA-1. AccessTransformers writes current ZIP
entry timestamps, making the generated container checksum volatile. This does not establish
class-byte equivalence to an unavailable older JAR. The fast dependency-verification contract
rejects broader trust and preserves all existing published artifact, tool and POM pins; wrapper
verification and authored AT content are unchanged. ForgeGradle's separate `maven_downloader`
cache is not fully covered by those component pins, so this is not a claim of complete upstream
supply-chain coverage or a general Forge/mod hash exemption. The download helper checks
mandatory Forge dependency closure, including embedded JarJar artifacts. It never assumes a bundled
main-pack JAR is an available test input.

## Prism test export

For an explicitly requested standalone test delivery (not main-pack integration), register build
and delivery boundaries, then run:

```sh
./scripts/gradle_isolated.sh verifyFast jar > /home/dev/workspace_artifacts/reviews/abyssal-mvp/prism-build.log 2>&1
python3 -B scripts/package_prism.py --output /home/dev/workspace_artifacts/deliverables/abyssal-city-prism.zip
```

The helper requires successful `reobfJar`, bundles the three pinned structural dependencies and
standalone configs, enables harness commands in Prism's JVM arguments, and validates member hashes
and archive layout. It excludes worlds, accounts and machine-specific Java paths. Prism downloads
Minecraft/Forge normally; use Java 17. The ZIP contains a manual testing guide and explicitly pending
runtime/visual/gameplay verdicts. Archive validation is not Prism launch acceptance. A requested
ZIP remains an active delivery only until transfer completes; ending that activity deletes nothing.
Retain the ZIP and other generated build/cache state across handoffs by default under the shared
retention policy; purge is separately gated. Never call this export a completed MVP or a passing main-pack candidate.

## Dedicated harness

```sh
./scripts/gradle_isolated.sh runServer -Pprofile=structural
./scripts/gradle_isolated.sh runClient -Pprofile=structural
```

Connect manually to `127.0.0.1:25576`. Only this fixture uses offline authentication; it binds to
loopback. Grant the harness player operator permission in the dedicated-server console.
The harness-only `/abyssal enter 0` and `/abyssal enter 1` commands enter the two test cities;
`/abyssal inspect` reports local planning identity. Commands are absent without the
`abyssal.harness=true` launch property. There is no production dimensional travel bypass.
No automatic pointer input or automatic gameplay/visual verdict is supplied.

### Ordinary Survival traversal

`python3 -B scripts/traverse_client.py` starts from a fresh, natively verified empty Abyssal save.
It uses exactly one initial dimension entry through the same `ServerPlayer.teleportTo` overload
as vanilla `/teleport`, including vanilla's short-lived `POST_TELEPORT` ticket. It does not add
fixture tickets or prepare destination envelopes. A separately logged 60-second/1,200-client-tick
ordinary Overworld startup warmup lets resource/audio/server initialization settle; the server still
requires zero loaded/forced destination chunks immediately before entry. Subsequent loading, walking, stair collision,
minecart placement/boarding/travel/disembarking and packets use the actual Survival player.
Both rooms on every occupied floor, all entrances/bands, stations and the surface spine are
server-acknowledged; furnishing/stair views settle at the reached player-eye positions.
The complete 24-building walking route has a bounded 72,000-client-tick liveness limit and a
4,200-second native process budget, distinct from shared-cache waiting and performance acceptance.
Headless traversal explicitly disables streamed background music while retaining full master/gameplay
sound volume on the null backend, to isolate the native source-stop error at dimension transition.
This is not music or audio-device acceptance; diagnostics remain strict. Stair captures use an
ordinary reachable supported landing edge, not a relocated camera fixture.
Waypoint bounds distinguish the longer real rail journey; death/screens and progress failures
fail closed. The strict parser requires complete ordered arrivals/captures and no blocking diagnostics;
console WARN and audio `(WW)` records are retained rather than treated as warning-count budgets.
Console ERROR/FATAL, audio `(EE)` and explicit failed operations remain blocking.
These movement observations do not synthesize agent visual or human approval.

### Reproducible native client captures

```sh
python3 -B scripts/review_client.py
```

This harness first runs fresh `verifyFast verifyWorld -Pprofile=structural`, copies only that
invocation's world under native session locks, then opens the integrated client on an owned,
TCP-only cookie-authenticated Xvfb display. It builds narrator libraries from checksum-pinned Flite
source in user space for this invocation. No system package or historical provider binary is used.
The fixture acknowledges only Forge's exact experimental-world Proceed action through its native
button callback; it never injects pointer input or navigates unrelated screens. Sixteen camera
observations cover both cities' three bands, interiors, stations and surface landings after loaded
chunks and exact pose settle. Each relocation explicitly prepares nine FULL chunks with at most
two requests in flight, verifies loaded availability, and holds owned native region tickets until
all observations finish; the strict gate requires their release. Captures are real 1280×720 Minecraft framebuffers, not browser or
Lightpanda screenshots. Owned client/display process groups have bounded deadlines and cleanup. Shared-cache waiting is
bounded independently at 1,200 seconds; each actual Gradle/native phase has a separate 600-second
budget beginning at its source-identity observation.

The strict client gate checks ordered native observations, matching seed/client source identities,
and blocking diagnostics. It narrowly labels byte-verified vanilla empty sound events and
the built-in emissive shader's unused Sampler2 startup probe; changed, partial, repeated or runtime
records cannot acquire those labels. Unknown/repeated WARN records alone are non-gating, without
weakening native observation, source identity, deadline or process-cleanup requirements. Forge client configuration includes its exact pinned specification
comments to prevent comment repairs. A JVM argument provider supplies a final Boolean IPv4
preference after inherited JVM arguments without mutating finalized ForgeGradle inputs. The first
native client tick observes that preference before connection; pinned Netty must not misparse
the JDK's `system` setting. Audio uses the explicit null
backend with no real-time scheduling; this is **not audio-device, visual, movement, gameplay, shader,
DH, or performance acceptance**. Camera observations are evidence for review, not human approval.

Gate-1 agent readiness must use fresh isolated worlds and both styles: inspect each Y=0/64/128
band, occupied rooms and stairs, intersections, stations and rail approaches, and surface access
at normal eye positions. Exercise native player movement/collision and boarding/disembarking,
station-to-surface circulation, ordinary chunk-boundary loading, active physics and saved edits.
Eight fresh seeds cover the authored corpus; whole-envelope comparisons replace corner-only
coverage for readiness. Fixture tickets are allowed for identified structural tests, not ordinary
player-loading scenarios. Correct concrete architectural/readability defects before phase 2;
do not delegate this audit to the user. Final player review assesses the integrated candidate.

Three dependency profiles exist: core (Forge/prototype); structural (RBP/Realistic Physics/C2ME);
visual (also Embeddium/Oculus/DH). Visual dependency pins exist, but shader configuration and actual
visual acceptance are still pending. Shader and DH behavior must be measured in that separate profile;
no long-range submerged visibility claim is made.

## World-generation contract

Regions are 1,024 blocks across. City centers vary deterministically; neighboring cities on a rail
line share a Z alignment, allowing actual vanilla rail transport without a custom vehicle or curved
junction system. Adjacent regions alternate residential and industrial/civic palettes.
Dimension bounds are Y=-64..319, seabed -48, ocean surface 192. Surface tower landing is 224.
City plans and canonical east links are computed without live terrain reads or shared random state.
No global mutable navigation graph or offscreen actor simulation is introduced.

Each chunk receives a palette buffer for its owned 16×16×384 volume. Plans are recomputable and
immutable; overlapping corridor interiors are unioned to avoid sealed junctions. Existing chunks
are not reconstructed on load. Default biome decoration/structures/mob generation are disabled in
this experimental dimension so unrelated ocean structures cannot alter planned geometry.

The pure corpus checks 32 seeds, negative coordinates, building envelope overlaps, chunk-order
permutations and concurrent requests. Voxel tests traverse generated geometry from the station to
every building entrance/floor and the surface landing; native stair collision and physical stability
remain separate gates. Source tests do not establish C2ME runtime determinism.

## Structural authority

The native fixtures use the actual pinned RBP realistic engine, not a copied physics implementation.
Configurations are standalone vanilla-filtered copies of relevant pack material profiles. They enable
RBP for the prototype and test Overworld, keep crushing and falling active, and retain the pack's
C2ME IO compatibility settings. Ground bedrock is an unmanaged anchor; frames are breakable iron,
not frozen or exempt architecture. The isolated `abyssal_frame` definition gives that existing block
finite compressive strength of 3,200,000 N: a 308-block × 2,000 kg × gravity-4 column needs
2,464,000 N, with 736,000 N reserved for attached loads. Horizontal support strength, mass,
beam factor, crushing, and falling are unchanged. This is a prototype functional steel profile,
not a main-pack rebalance; the original iron assignment is removed only in this isolated fixture.
A native control checks the exact definition, sufficient-force destruction, and unsupported falling.
A test fails if an architectural block is unexpectedly unmanaged.

Read RBP's public source mirror and license before integration work. Its source is All Rights Reserved;
no RBP implementation is copied into this repository. Stable module assembly, loaded boundaries,
and settled observation must be tested, not inferred from visual construction.

## Follow-on gates (not implemented)

Hydraulics: water-like distinct fluid, bounded 32,768-cell heuristic, unavailable-boundary uncertainty,
2,048 search visits and 64 flood/drain placements per dimension tick, sealing invalidation,
capped impulses, conspicuous functional bulkhead/pump art, accounted buffered drainage.

Actors: loaded-only persistent pairs, finite real harvesting, nest deposits, local navigation,
iterative bounded Warden destruction, unavailable-versus-dead bond handling. No virtual actors.

Integrated acceptance: unchanged artifacts, two real clients, save/restart, ten-minute fresh and
loaded routes after warmup, p50≤40 ms/p95≤50 ms/p99≤100 ms/max gameplay tick≤250 ms, and separately
reported automated/performance/visual/gameplay verdicts. Main-pack compatibility is not covered.
