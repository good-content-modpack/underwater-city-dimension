# Canonical Abyssal Metropolis (fresh worlds only)

The mod now ships one dimension, `better_abyssal_city:abyssal`, using
`better_abyssal_city:metropolis` generator version 12. The `metropolis_preview`
dimension and the registered v11 `city` generator are removed. Minecraft's
Overworld and player spawn are unchanged.

**Create a fresh world.** Existing worlds are unsupported: there is no migration,
compatibility alias, chunk regeneration, or automatic save deletion. Old evidence
is retained, not rewritten or grandfathered into canonical-dimension acceptance.

Production still resolves the `authored_modded` palette; isolated development
runs explicitly choose `vanilla_core` or `authored_modded`. Encoded generators
retain their resolved profile. Missing authored assets remain fatal.

## Commands and development entry points

Harness-only, permission-level-2 `/abyssal enter <0|1>` now enters the canonical
Metropolis. `/abyssal inspect` reports that world's actual planner metadata and
version; it rejects unrelated dimensions. `/abyssal preview` is removed. No
survival travel mechanism is introduced.

Use `metropolisScenario=bootstrap|collision|structure|restart-write|restart-read`,
`metropolisJourney=walk|rail`, and `metropolisReview=true`. Existing Metropolis
runner scripts orchestrate fresh roots and copy provenance. The default native
GameTest registration and `verifyWorld` now exercise Metropolis structure checks.
Legacy `clientReview`, `clientTraversal`, `emptyFixture`, and `restartPhase`
launch switches fail with replacement instructions instead of applying v11 routes
or assertions to v12 architecture. Review-world directory names remain unchanged.

The preparation pipeline adds `abyssal_harness:control`, a vanilla flat dimension,
through a **world-local test datapack**, never through the mod jar. Both physics
providers manage this fixture. Sign scope controls use it and the distinct helper
world, retaining five negative controls, restoration checks, and ticket cleanup.
Copied bootstrap/restart worlds retain this datapack without rewriting provenance.

## Coverage and verification

- `scripts/gradle_isolated.sh verifyGeneration` runs `verifyFast`, builds the jar,
  and inspects the actual distribution for the sole canonical dimension and
  absence of the legacy codec registration.
- Native scenarios assert canonical dimension/generator identity, absent preview
  dimension, command surface, v12/profile serialization, and wrong-version
  rejection. Restart checks retain modified architecture, construction, sign
  text/NBT, and dimension/generator/profile identity.
- Native, journey, and capture evidence must identify `better_abyssal_city:abyssal`.
  Synthetic contracts explicitly reject historical preview identities.
- `harness/scenarios.json` records retired v11 scenarios and their Metropolis
  replacements. Requirements for layered cities, restart, rail, and ordinary
  traversal point to those replacements. Legacy/shared pure geometry tests remain
  implementation regressions, not evidence of the shipped city's layout.
- Some broader legacy requirements (all-orientation module damage tests,
  deterministic partial-load equivalence, and the multiseed native corpus) are
  **not fully replaced** by Metropolis structure/collision fixtures. Their retired
  scenario references deliberately keep completeness/readiness gates blocked.
  A successful source/package build does not waive those gaps or imply gameplay,
  physics, ordinary-loading, visual, or human acceptance.

Native execution requires prior explicit EULA acceptance
(`ABYSSAL_ACCEPT_EULA=true`), available structural/authored dependencies, fresh
owned roots, and scheduling clearance. Walk/rail runs and real captures require a
working graphical client. Never reuse player saves or old evidence directories.
