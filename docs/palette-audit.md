# Authored industrial palette audit — 2026-10-26

## Scope and confidence

This is a **static exact-artifact audit, not a native registry dump or gameplay acceptance**. The pack was read only. No Gradle build, server, client, deployment, download, or commit was performed. Source was unavailable for the two upstream decorative mods; their actual cached release JARs were inspected with Python `zipfile` and the installed Java 17 `javap -p -c -v`. Pack configuration and the local offline-weathering source were inspected separately; that source is contextual evidence, not proof it matches the deployed custom JAR.

Deliverables:

- `palette/candidates.json`: semantic roles, explicit states, strict authored-profile preflight, separate explicitly selected vanilla-core material choices, route and decay constraints.
- `palette/static-evidence.json`: exact hashes, dependency metadata including nested JARs, candidate blockstate documents and loot-table paths.
- `palette/audit_local.py`: read-only reproducible artifact/state-document check (Python 3.11+); emits evidence to stdout, never starts Minecraft.

`properties` in the manifest are deliberately authored placement choices. They must still pass actual server state-definition validation. Asset existence alone is **not** runtime registration, collision, support, waterproofing, or physics evidence. Static registration bytecode provides additional name provenance below. All candidates remain subject to loaded-registry preflight.

## Exact releases and dependency closure

Read from `/home/dev/better-content-modpack/mods/*.pw.toml` and matched against `/home/dev/.cache/bc/packwiz-downloads/mods/`:

| Artifact | Curse project/file | Exact SHA-1 |
|---|---|---|
| createdeco-2.0.3-1.20.1-forge.jar | 509285 / 6373226 | `54c8ad5686b846310bca9e69982a455e668dede3` |
| immersive_weathering-1.20.1-2.0.5-forge.jar | 592449 / 6116941 | `d89ad3793ffb97df27f415ac6cc07c61460dd9f3` |
| create-1.20.1-6.0.8.jar | 328085 / 7178761 | `b13d912b9247a38d66d11598c121442585a1c1e9` |
| moonlight-1.20-2.16.34-forge.jar | 499980 / 8261419 | `5e20f2f0ce56a534accb32f80853d5a246599a4d` |

The four metadata files are respectively `create-deco.pw.toml`, `immersive-weathering-forge.pw.toml`, `create.pw.toml`, and `selene.pw.toml`.

Actual `META-INF/mods.toml` declarations:

- Deco: Forge `[47,)`, Minecraft literal `1.20.1`, Create literal `6.0.2`, mandatory BOTH and ordering AFTER Create. The installed provider is **6.0.8**, not 6.0.2. The literal declaration is preserved rather than rewritten as an invented interval; this audit does not claim successful Forge resolution or binary compatibility.
- Weathering: Forge `[40,)`, Minecraft `[1.20.1]`, Moonlight `[1.20-2.7.0,]`, all mandatory BOTH.
- Create 6.0.8: Forge `[47.1.3,)`, Minecraft `[1.20.1]`, Ponder `[0.8,)` BOTH, Flywheel `[1.0.0,2.0)` CLIENT. JEI is optional CLIENT, not necessary closure.
- Moonlight 1.20-2.16.34: Forge `[43.0.0,)`, Minecraft `[1.20,1.20.2)`; no further mandatory mod declared.
- Create embeds Ponder 1.0.91, Flywheel 1.0.5, Registrate 1.3.3 and MixinExtras 0.4.1 in `META-INF/jarjar/`. Ponder requires Forge `[47,)`, Minecraft `[1.20.1, 1.21)`, Flywheel CLIENT `[1.0.0,2.0)`. Flywheel requires Forge CLIENT `[47.0.0,)`, Minecraft CLIENT `[1.20.1,1.20.2)`; its Embeddium and Sodium declarations are optional. Registrate has no `mods.toml`; MixinExtras declares no dependency block. Nested hashes and jarjar constraints are captured in the JSON snapshot. Actual Forge nested-library selection is not exercised.

The repository dependency lock currently specifies Forge 47.4.13 and does not include these four decorative/provider artifacts. **Do not infer that the isolated generation profile loads this palette.** No lock or build changes were made here; integration belongs to the root/tooling owners.

## Verified static names and placement requirements

All names below have matching exact-JAR blockstates and loot paths in the snapshot. The namespace is part of each ID; no abbreviation is valid for registry lookup.

| Exact ID | Static registration provenance | Authored state / restriction |
|---|---|---|
| `createdeco:industrial_iron_sheet_metal` | `BlockRegistry.registerSheetMetal` → `api.SheetMetal.buildBlock`; `ItemRegistry.METAL_TYPES` includes Industrial Iron | `axis=y` cladding, `axis=x` horizontal trim; variants x/y/z. Not a verified load-bearing material. |
| `createdeco:industrial_iron_hull` | `BlockRegistry.registerHulls` → `api.Hulls.build` | `facing=north` template; rotate per surface (six facings). **Not a full-solid pressure-boundary assumption.** |
| `createdeco:pearl_bricks`, `createdeco:mossy_pearl_bricks` | `BlockRegistry.registerBricks`, `BRICK_COLORS`, `api.Bricks` variant builders | No authored properties; noncritical backed infill. |
| `createdeco:industrial_iron_window` | `BlockRegistry.INDUSTRIAL_IRON_WINDOW`, `api.Windows` → Create `WindowBlock` | No authored properties. Full window candidate, not `_pane`; native fluid/collision checks still required. |
| `createdeco:industrial_iron_catwalk` | `BlockRegistry` → `api.Catwalks` → `CatwalkBlock` | `bottom=false,waterlogged=false`; not a sole required floor or seal. `waterlogged` exists in class state construction but is absent from model conditions: model JSON is not the complete state domain. |
| `createdeco:decal_warning`, `createdeco:decal_right` | `BlockRegistry.registerDecals` → `api.Decals` → `DecalBlock` | `face=wall,facing=north`; face also floor/ceiling; horizontal facings. Orient with wall and intended route direction. |
| `immersive_weathering:rusted_plate_iron`, `immersive_weathering:waxed_rusted_plate_iron` | `reg.ModBlocks` static initializer, `regWithItem` at bytecode offsets 1909 and 2077 respectively | No authored properties. Distinct registry blocks, not a guessed `rust=` or `waxed=` property. Prefer waxed authored patches, but no global immutability claim. |
| `immersive_weathering:mossy_bricks`, `immersive_weathering:cracked_bricks` | `reg.ModBlocks` static initializer `regWithItem` calls following strings at offsets 177 and 667 | No authored properties; optional aged infill only. |

Bytecode evidence retained under `/home/dev/.tmp/abyssal-city-palette/`: fully qualified class name plus `.javap.txt` (compact) or `.verbose.txt` (including bootstrap concatenation recipes). The inspected Deco classes use material-derived registration names; `api.Hulls` explicitly concatenates `_hull`, `api.Windows` `_window`, and the packaged generated resources corroborate the exact concrete names.

## Collision, block entities and mutable-world risks

- **Hull geometry:** exact `blocks.HullBlock` static initializer constructs OUTER `(0,0,0)-(16,16,16)` and INNER `(2,2,2)-(14,14,14)` and combines them through `Shapes`/`BooleanOp`; `m_5940_` returns that custom shape. This is custom hollow-shell geometry, not evidence of a monolithic full cube or native waterproofing. Never use its industrial name as a structural contract.
- **Catwalk geometry and fluid:** `blocks.CatwalkBlock` implements Create `ProperWaterloggedBlock`. Its static initializer constructs a top surface `(0,14,0)-(16,16,16)`. `m_6079_` chooses a supported shape when `BOTTOM` is true; `m_7417_` handles waterlogged neighbor updates. Visual model holes, collision, occlusion, support and fluids are separate concerns. Keep required circulation on continuous vanilla floors, with galleries outside reserved route volume.
- **Decals:** `DecalBlock` extends the face-attached horizontal block class and defines thin floor/ceiling and side shapes. Keep decals attached to a real approved wall; no full cube may be inserted into route air. Colored wall bands and district geometry supplement navigation. A missing selected decal in the authored profile still fails preflight; only an explicitly selected separate vanilla-core design may omit decals.
- **BE exclusions:** `BlockRegistry` explicitly registers `PLACARD_ENTITIES` and `CONTAINER_ENTITIES`; `DyedPlacardBlock$Entity` and `ShippingContainerBlock$Entity` are present, with corresponding entity-block classes. Do not mass-place placards or shipping containers as anonymous geometry: registry state alone would omit their BE requirements and could incur rendering/storage overhead. They are deliberately excluded. Candidate classes inspected here do not establish a universal BE-free guarantee under all Create/pack mixins; validate actual placed blocks and BEs natively.
- **Weathering:** exact `blocks.rusty.RustableBlock` constructor calls `Rustable.setRandomTicking`; its random-tick implementation calls `tryWeather`. `reg.ModBlocks` registers separate normal and waxed families; waxed full plate lambdas construct ordinary `Block`, whereas rust-stage full plate lambdas construct `RustableBlock`. Do not generalize this to immunity from player actions or other mods.
- **Pack settings are live risk:** `config/immersive_weathering-common.toml` enables block growths with empty blacklist, mossing, cracking (`needs_air=false`), rusting (`rate=0.06`, influence radius 4) and streaking. Item interactions include sponge rusting, axe rusting and pickaxe cracking. A static authored texture is not a frozen world.
- **Unload/reload matters:** pack `config/better_weathering_offline_progress-common.toml` enables endpoint sampling after 100 unloaded ticks, density 1.0. Local `EndpointSampler.java:110-141` samples Rustable, Mossable and Crackable endpoints and calls `level.setBlock`. This is a contextual additional mutation path; it requires native exact-custom-artifact testing, not source-only acceptance.
- **Structural simulation:** no RBP/Realistic Physics support classification, falling/collapse behavior, adhesion, neighbor-update endurance, or native dry-route preservation was tested. No asset, recipe or mining tag establishes stability. Even the provisional vanilla cores must pass the actual generation profile's structural/fluid tests.

## Authored use and acceptance gate

Use dark continuous plinths and load-looking ribs, pale administrative/residential infill, repeated industrial window bays and service galleries, broad district-colored wall bands, and rust/moss patches concentrated around noncritical flooded exterior skins. Required dry routes retain full floors, envelope, headroom and redundant wayfinding. Do not achieve decay by random holes in critical circulation. No operating Create contraptions are part of this palette.

The manifest is **not automatically wired into Java/planner**. The user-locked **authored_modded profile fails closed**, including for decorative candidates. Before any world mutation, preflight the complete selected palette and dependency closure: explicitly check registry membership rather than accepting default air, then validate every requested property/value against the actual state definition. Missing mods/providers, absent IDs, invalid properties or values, missing vanilla core blocks, and missing mandatory wayfinding all abort generation. An actionable error must identify the profile, candidate key, requested ID/state, relevant exact artifact pin, actual allowed state domain where applicable, and remediation. Do not substitute vanilla, omit a missing decorative block, strip an invalid property, or silently downgrade the profile.

The candidate `fallback` fields are material choices **only for an explicitly selected separate `vanilla_core` profile**; they are ignored for authored-profile error handling. That core-only rendition uses the listed vanilla materials with empty properties, validates them before mutation, and is not evidence of the authored modded result. Profile selection must be explicit in invocation and recorded in output/provenance; no automatic retry may change profiles. Its placement design must preserve cell/role reservations: wall-color replacements occupy approved wall cells, while decorative overlays in route air may be omitted by core-only design. Never insert concrete into route headroom. Structural cores stay vanilla in both profiles pending native verification; this does not make authored decorative dependencies optional.

Future authorized native acceptance must include exact closure resolution, collision/fluid tests, actual BE inventory, neighbor/random ticks, unload/reload weathering, structural-mod support/collapse behavior, route connectivity/headroom after decay, and human in-game visual review. None is marked passed by this document.

Reproduce the static snapshot without downloads/builds:

```sh
python palette/audit_local.py --jars /home/dev/.cache/bc/packwiz-downloads/mods \
  > /home/dev/.tmp/abyssal-city-palette/recheck.json
```

This verifies four exact SHA-1 pins and existence of packaged candidate state documents. It intentionally does not validate Minecraft state parsing or bootstrap a runtime registry. No native Java preflight helper was added: runtime profile selection, atomic validation and planner integration remain root-owned work, not an acceptance claim from this static audit.
