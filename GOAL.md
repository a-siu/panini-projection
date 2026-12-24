# Goal: Panini Projection for Minecraft (1.18+)

**Objective (persistent):** Build a Kotlin Minecraft mod that replaces Minecraft's
rectilinear FOV projection with a Panini projection, and deliver a verified, working
build for **every Minecraft final release since 1.18** (1.18 through the newest release
present in loader metadata) on **all supported mod loaders**: Fabric, Quilt, Forge, and
NeoForge (each where that loader supports the version).

**Success criteria**
- Shared Kotlin Panini projection math + unit tests pass.
- World rendering path produces Panini-projected output (HUD/UI unaffected).
- Every supported (MC version × loader) target builds to a jar artifact.
- Representative runtime verification (client launch or equivalent evidence) for each
  Minecraft generation/loader family.
- Version/loader support matrix and usage documentation written.

**Constraints / conventions**
- Orchestrator plans, dispatches `task` subagents, verifies gates, and iterates; does
  not implement substantial work inline.
- Subagents edit only; the orchestrator runs checks/builds after each phase.
- Correctness first; no stubs, placeholders, or "follow-up" deferrals.
- Goal mode is persisted here because the session goal tool is only active after
  goal-mode creation; `goal.enabled=true` is already set in omp settings.

**Work surface**
See `todo` list and `docs/research/*.md` + `docs/plan.md` once produced.
