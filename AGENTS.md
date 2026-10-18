# Better Abyssal City

Forge 1.20.1 / Java 17. Experimental isolated project; not an active pack mod.
Read ../../better-content-modpack/docs/policies/workspace.md and generated-data.md.
Do not modify or deploy into the main modpack. No unrelated mod builds.

- `./scripts/verify_fast.sh`: dependency-free planner contracts using installed Java 17.
- `./scripts/gradle_isolated.sh verifyFast`: Gradle source compilation and planner contracts.
- `./scripts/gradle_isolated.sh verifyWorld -Pprofile=structural`: native world gate.
- `./scripts/gradle_isolated.sh verifyFull`: automated gates; must fail if required native checks are incomplete.
- Runtime acceptance, agent readiness and final human acceptance are separate; never infer them from bindings/planner tests. Human review is final, not a gate after generation.
- Continue sequentially through internal generation readiness, hydraulics, actors and final integrated/distributable verification. No generation-only stopping point, first-failure handoff, elapsed-effort excuse or Git-identity implementation blocker.
- Review readiness requires all blocking criteria in harness/requirements.json and exact authored scenario identities in harness/scenarios.json. Keep verifyFull fail-closed until complete fresh identity-bound orchestration exists.
- Standalone Prism-compatible review packaging and extracted-payload native tests are authorized; operating/modifying Prism is not required. Preserve scripts/package_prism.py unchanged.

Generated roots: build/, planner/build/, .gradle/, run/, and /home/dev/workspace_artifacts/reviews/abyssal-mvp/.
Register task boundaries before verification; finish closes activity and deletes nothing.
Retain outputs across handoffs by default; purge follows the separately gated
[shared retention policy](../../better-content-modpack/docs/policies/generated-data.md).
Use the wrapper and isolated Gradle user home. No global cache warming.
