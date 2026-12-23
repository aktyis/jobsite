# Phase 2 Contracts Brief (2026-12-01)

> Written by the orchestrator. It is the shared brief for every `builder` that writes module `contracts` layers in Phase 2 (BUILD_ORCHESTRATOR.md §5 Phase 2).

## Scope
For each module assigned to you, write **only** the `contracts` layer:
`src/modules/<folder>/contracts/src/main/java/org/jobsite/<pkg>/contracts/{events,api}/…`

- `contracts.events`: one Java **record** per integration event the module **publishes**. Take them from the package §8.1, with the Event Map name and number in a Javadoc line (`/** Event Map #22 JobPublished. */`). Use the annotation, envelope and metadata types exactly as Foundations §3.2/§3.8/§6 and the kernel as built prescribe (see existing `org.jobsite.buildingblocks.*`). Every payload field comes from §8.1 plus G-XQ-08 version-1 fields. Use typed IDs (records wrapping UUID) defined in the module's contracts where §8.1/§9.3 needs them.
- `contracts.api`: the public API interface(s) from package §9.3, with their DTO records. Return types follow Foundations (R3 amended: `Result`, `Error`, `ErrorKind` allowed). There is no implementation.
- No domain, application, infrastructure or api code. No tests (contracts have no behaviour; ArchUnit covers structure).

## Sources (read-only)
- `Vault/Handover_Packages/BC-NN-<folder>.md` §8.1, §9.3 (and §9.1–9.2, to know what you consume, but do not write consumer code).
- `Vault/Handover_Packages/00-Shared-Foundations.md`, especially R1–R25, §3 naming and §6 events.
- `Vault/Stories/Event-Map-Phase1.md` (names, numbers, payloads).
- `build/questions.md` §F–§M (all decisions), `build/design/Phase2_Checklist.md` (items for your modules), and Appendix C of your package.
- Already built: `src/building-blocks/**` (kernel types; never redefine `UserAccountId`, `Role`, `CurrentUser`, `Actor` or the schemaorg records, R25).

## Special rules
- `SeekerDataPurged` #46 + `PurgeContext` live **only** in BC-04 `job-seeker-profile` contracts (G-XQ-01).
- No contracts → contracts dependency, except where Foundations explicitly allows it (check R3/R4). If two modules seem to need one, report it; do not add it.
- Enabling a module in Gradle: see `settings.gradle.kts` (a module joins the build when its layer folders have `build.gradle.kts`; copy the pattern from `src/modules/taxonomy`). Enable all five layers with empty sources for domain/application/infrastructure/api, so ArchUnit sees the module.

## Working in a shared tree (other builders run in parallel)
- Touch only `src/modules/<your folders>/**`. Do **not** edit `build/BUILD_LOG.md`, `settings.gradle.kts`, the building-blocks (unless your brief says so), locked tests or `Vault/`.
- Commit with `git add src/modules/<folder>` (never `-A` or `.`). If `index.lock` exists, wait and retry. The message ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Gradle may block briefly on locks while another builder runs it. Wait; don't kill other processes.

## Done when (per module)
`scripts/gate.sh build` and `scripts/gate.sh arch` PASS with your module enabled. Return ≤ 150 words per module: event records (#numbers), API interfaces, anything in §8.1/§9.3 you could not express (with the reason), and cross-module mismatches you noticed (publisher/consumer name or payload differences).
