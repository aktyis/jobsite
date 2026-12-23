# HANDOVER – JobSite build

> Human-readable state of the build. Kept current by the orchestrator after every wave. The machine-readable source of truth is `build/state.json`.

## Current status (2026-12-08)

- **Gate G0 PASSED** (2026-11-30). Stack: Java 21, Spring Boot 3.x, Gradle (Kotlin DSL), PostgreSQL schema-per-module, in-process outbox. Event versioning: additive-only.
- **Handover packages:** 16 approved packages in `Vault/Handover_Packages/` (Foundations + BC-01…BC-15). Open follow-ups: `build/design/Phase2_Checklist.md`.
- **Scope:** BC-13 Application Tracking in Phase 1; US-61 / FR-119 deferred.
- **Phase 1 Foundation in progress:** step 1.1 DONE (commit 55f68a8; GATE build PASS, GATE smoke PASS, health 200; local ports overridable via POSTGRES_PORT / APP_PORT / OPENSEARCH_PORT because 5432/8080 are busy on this machine). Step 1.2 DONE (165 ArchUnit tests, tests/architecture locked). Step 1.3 DONE (184 kernel tests, KERNEL locked, auditor APPROVE). Step 1.4 DONE (building-blocks implemented; gate all PASS; 321 kernel tests green; smoke PASS). Step 1.5 DONE (both reviews APPROVE after one fix loop). **G1 PASSED 2026-12-01** (inbox retention 30 days, questions.md §M).
- **Phase 2 + 2b done, G2 PASSED 2026-12-03** (questions.md §N; Saga Catalog in Vault/Stories). G2 errata applied (code verified; 13 packages re-copied to Vault); contracts frozen.
- **Wave 1 DONE** (BC-01, BC-02, BC-03; Phase 3 + Phase 4): gate all, system tests (10), smoke and mutation (84/89/85%) PASS. **G-W1 PASSED 2026-12-08** (`build/reviews/wave-1.report.md`, questions.md §P). **Wave 2 started** (BC-04, BC-05, BC-06): planners running; G-W1 follow-ups for BC-01/BC-02 in progress. Compose stack runs on app :8080, PostgreSQL :55432. Note: Arabic COMMON_* messages (kernel-messages_ar.properties) need native-speaker review.
- **No BLOCKING questions open.** Legal/privacy defaults G-XQ-17, G-XQ-33, G-HQ-05 await MoL/PEF confirmation (non-blocking).

## Where things are

| Path | What |
|---|---|
| `Vault/` | Read-only inputs (design, stories, event map, SRS). See `Vault/README.md`. |
| `build/` | Pipeline state: `state.json`, `BUILD_LOG.md`, `questions.md`, plans, traces, locks, reviews, gate logs |
| `src/host` | Spring Boot application (composition root) |
| `src/building-blocks` | Shared kernel: Entity, AggregateRoot, ValueObject, Result, Error, typed IDs, outbox, inbox |
| `src/modules/<module>/{domain,application,infrastructure,api,contracts}` | One folder per bounded context, five layers each. Builder's own unit tests live in `domain/src/test` and `application/src/test`. |
| `tests/modules/<module>/{acceptance,integration}` | Tests written by the test-designer, **locked** by `gate.sh lock` |
| `tests/kernel` | Locked shared-kernel tests (Phase 1.3) |
| `tests/architecture` | Architecture tests (Phase 1.2) |
| `tests/system` | Cross-module and saga tests (Phase 4–5) |
| `scripts/gate.sh` | The single gate entry point (stub until Phase 1.1) |

## Modules

| BC | Module | Type | Wave |
|---|---|---|---|
| BC-01 | identity-access | Generic | 1 |
| BC-02 | taxonomy | Supporting | 1 |
| BC-03 | document-language | Generic | 1 |
| BC-04 | job-seeker-profile | Supporting | 2 |
| BC-05 | employer | Supporting | 2 |
| BC-06 | content | Generic | 2 |
| BC-07 | job-posting | Supporting | 3 |
| BC-08 | partner-integration | Supporting | 3 |
| BC-09 | cv-job-analysis | **Core** | 4 |
| BC-10 | activity-tracking | Supporting | 4 |
| BC-11 | matching | **Core** | 5 |
| BC-12 | job-discovery | Supporting | 6 |
| BC-13 | application-tracking | Supporting (confirmed 2026-11-28) | 6 |
| BC-14 | back-office | Supporting | 7 |
| BC-15 | notification | Generic | 7 |

## Next step

Phase 1 steps 1.1 → 1.5 (platform-engineer, architect ArchUnit, test-designer kernel tests, builder kernel, reviews), then **gate G1**: the human reviews the kernel and the architecture tests.
