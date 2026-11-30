# Handover Package Template (Phase 0b)

> Written by the orchestrator on 2026-11-28 as the shared brief for every `planner` drafting a module package.
> Output file: `build/design/packages/BC-NN-<folder>.md` (e.g. `BC-07-job-posting.md`). **Status: DRAFT until the human approves at G0.**

## Sources (read for your module)

| Source | What to take |
|---|---|
| `Vault/Design/Tactical-Design-Phase1.md` | Your module's section (see BUILD_ORCHESTRATOR.md §7.1 "Tactical Design §"), plus §2 (global rules, §2.1 envelope), §3 (shared kernel types), §16 (sagas), §17 (catalog), §18 (code structure), §19 (decisions), §20 (questions + 2026-11-28 status) |
| `Vault/Stories/Event-Map-Phase1.md` | §2 rows where your module publishes or subscribes (events #1–#47; #45–#47 were added on 2026-11-28), §3 your context's row, §6 synchronous calls, §7 design rules |
| `Vault/Stories/user-stories/US-*.md` | Every story whose **Bounded Context** field names your module (grep the folder). Each story AC must be traced in §14.2 / Appendix B. |
| `Vault/Stories/Bounded-Contexts-Phase1.csv` | Your context's row |
| `build/questions.md` §F | Decisions of 2026-11-28 — apply them, do not re-ask |
| `build/state.json` | BC number, folder, wave |

## Conventions (identical in every package and in 00-Shared-Foundations)

- Java package `org.jobsite.<pkg>.{domain,application,infrastructure,api,contracts}`; `<pkg>` = folder without dashes.
- Value objects and integration events are Java **records**. Typed IDs are records wrapping `UUID` (`JobPostingId(UUID value)`).
- Expected failures return `Result<T>` with `Error(code, message)`. Error codes: `<MODULE>_<REASON>`, MODULE = folder in upper snake case (`JOB_POSTING_INVALID_TRANSITION`).
- Times: `java.time.Instant`, UTC, injected `Clock`.
- DB schema = folder with underscores (`job_posting`); tables snake_case; every schema has `outbox` and `inbox`; **no cross-schema foreign keys** (reference other modules by ID only).
- REST: `/api/v1/<resource-plural>`, JSON camelCase, errors as RFC 7807 problem+json with `code`.
- Roles: `GUEST, JOB_SEEKER, EMPLOYER_OWNER, EMPLOYER_RECRUITER, ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER, PARTNER`.
- Integration events use Event Map names and numbers (`JobPublished` #22) and the envelope of Tactical Design §2.1.
- Test IDs: `T-BCNN-U##` unit (domain), `T-BCNN-A##` application, `T-BCNN-I##` integration. Acceptance IDs: `AC-BCNN-##`.
- Decisions to apply (2026-11-28): BC-13 Application Tracking **in scope**; `Suspended` job status (admin-only); IAM publishes `UserAccountActivated` (#45); one `SeekerDataPurged(context)` ack event (#46) from CVA, MR, JD, ACT, APP, IAM, DLS; `BehaviorConsentChanged` (#47), consent opt-in default off; `EmployerMembership` in BC-05 with `EmployerMembershipReader`; partner jobs via CSV/file import behind `PartnerJobFeed`; employers need not be verified to publish; employer gets shortlist summaries, not per-match notifications; taxonomy seeded from ESCO/ISCO-08; CV low-confidence threshold 70 (system setting); Notification looks up contact data via IAM `ContactLookup` port; keep one `JobPublished` (consumers upsert idempotently).
- **Still open** (do not decide; reference if relevant): Q-PROC-01 event versioning; Q-DOM-04 notification channels per event.

## Required structure (keep these exact section numbers)

```
# BC-NN <Module name> — Handover Package
| Field | Value |  (BC, folder, Java package, type Core/Supporting/Generic, wave, Tactical Design §, stories, status DRAFT, date)

§1  Purpose and scope (in / out of scope for Phase 1)
§2  Ubiquitous language (terms used in this module; role terms Candidate/Employer per Domain Analysis §16; no "vector")
§3  Context relationships (upstream/downstream, pattern: ACL, OHS, Shared Kernel, Customer/Supplier, Conformist)
§4  Stories covered (US-xx list with one-line summary)
§5  Aggregates (root, entities, value objects with fields + Java types, state machines as mermaid)
§6  Invariants (numbered INV-BCNN-##, each traced to US-xx ACn or FR-xx; say which aggregate enforces it)
§7  Domain services, policies, specifications, factories (signatures + rule)
§8  Events
    §8.1 Published (name, Event Map #, trigger command, payload fields with Java types, partition key)
    §8.2 Consumed (name, #, publisher module, reaction/command, idempotency key)
§9  Integration
    §9.1 Events consumed → handler (application/subscriber class names)
    §9.2 APIs called (port interface in this module + providing module + method signatures)
    §9.3 Public API exposed (Java interface in `contracts/api`, method signatures, DTO records)
§10 Commands and queries (name, input record, output Result<…>, error codes, events emitted, roles allowed)
§11 Persistence (schema, tables, columns + SQL types, PK, unique keys, indexes, outbox/inbox; Flyway V1 outline)
§12 REST endpoints (method, path, role, request/response DTO, success + error status codes, error codes)
§13 Test cases
    §13.1 Unit (domain invariants, VOs, state machine) — Given/When/Then
    §13.2 Application (command/query handlers with port test doubles; events emitted)
    §13.3 Integration (repository + Flyway on Testcontainers PostgreSQL; outbox written in same transaction; inbox dedupe)
§14 Acceptance
    §14.1 Worked slice (one command end to end: endpoint → handler → aggregate → repository → outbox event)
    §14.2 Acceptance criteria (AC-BCNN-##: testable statement, traced to US-xx ACn)
Appendix A  Open questions (ID BCNN-Q##, BLOCKING/DEFAULTABLE, proposed default, affects)
Appendix B  Traceability (every AC of every story for this module → AC-BCNN-## or "gap: reason")
```

## Rules

1. The design in `Vault/` is the source of truth. **Do not invent domain concepts.** If the design is missing something, write it in Appendix A; do not silently fix it.
2. **Generic modules stay thin** (BC-01, BC-03, BC-06, BC-15): §5–7 describe the port contract, adapter and policy layer, not a rich domain model; 2–4 use cases.
3. Do not edit anything outside your own package files. **Do not edit `build/questions.md`** (several planners run in parallel); the orchestrator copies Appendix A into it.
4. Every story AC for the module appears in Appendix B.
5. Be concrete (names, types, codes, paths). Tables over prose.
