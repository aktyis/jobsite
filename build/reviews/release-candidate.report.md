# Release candidate report: JobSite Phase 1 (modular monolith)

Date: 2026-12-23. Status: release candidate verified on `main` (commit d80d390), awaiting the final human gate. Nothing was tagged or pushed.

## Scope
15 bounded contexts (BC-01..BC-15) plus the kernel, built in 8 waves (0..7). Gates G0 and G-W1..G-W7 were passed by the human. Phase 5 added: unused OpenSearch dependency entries removed, operations runbook (docs/RUNBOOK.md), BC-01 IdentityProvider split into IdentityProvider and the staff-only IdentityAdministration (P3-PH5-A), BC-14 employer ban/deactivate/reinstate member steps made independent (P3-PH5-B, option B1), tests/system hash-locked (SYSTEM lock root).

## Verification (clean worktree of main, uncached where marked)
- build PASS, arch PASS (168 tests), locked PASS (934 files: 15 module roots, kernel, architecture, SYSTEM 27 files).
- gate all --rerun-tasks PASS (build, arch, locked, unit, integration, coverage for every module and the kernel).
- system --rerun-tasks PASS: 62 system tests (44 at wave 6, 51 after BC-14, 62 after BC-15).
- smoke PASS: 16 scripts (00-flyway, 10..99 incl. 94-notification, 96-back-office), run on an isolated compose project and ports; the stack was removed with its volumes afterwards.
- Mutation (PIT) per module, all above their gates (Core 80, Supporting and Generic 70):

| Target | Killed / total | Score |
|---|---|---|
| KERNEL | 255/262 | 97% |
| BC-01 Identity & Access | 868/1024 | 84% |
| BC-02 Taxonomy | 937/1052 | 89% |
| BC-03 | 208/244 | 85% |
| BC-04 Job Seeker Profile | 969/1011 | 95% |
| BC-05 Employer | 670/698 | 95% |
| BC-06 | 460/480 | 95% |
| BC-07 Job Posting | 679/779 | 87% |
| BC-08 Partner Integration | 412/457 | 90% |
| BC-09 | 636/696 | 91% |
| BC-10 Activity Tracking | 304/314 | 96% |
| BC-11 Matching | 1227/1390 | 88% |
| BC-12 Job Discovery | 525/561 | 93% |
| BC-13 Application Tracking | 255/288 | 88% |
| BC-14 Back-office | 478/533 | 89% |
| BC-15 Notification | 710/796 | 89% |

(BC-01 and BC-14 re-run after the Phase 5 changes; the others are from the RC verification run on 2026-12-23.)

## Known test-infrastructure notes
- Flake: on the first full `gate all` of the RC verification, two kernel integration tests (T-KRN-172, T-KRN-173) failed with a Docker/Testcontainers SSL connection error while other integration projects ran in parallel; reruns passed. Watch in CI.
- `gate.sh smoke` with the default compose project and default ports failed to start in this environment (compose up failed); it passes with an isolated COMPOSE_PROJECT_NAME and POSTGRES_PORT, OPENSEARCH_PORT, APP_PORT, MINIO_PORT, MINIO_CONSOLE_PORT overrides. Cause not investigated.
- Running arch in the main checkout can fail rule R22 because of stale gitignored `bin/` output (IDE); clean worktrees pass.
- `tests/system` uses a reflection seam to replace the notification gateway delegate (NotificationFixtures); a clean bean would need an unlock.

## Decisions taken by the human in waves 5..7 and Phase 5
P3-BC11/12/13/14/15 defaults, P3-BC12-PII (named exception for #29 keywords), P3-BC14-PII (#38 reason null), P3-BC15 six mandatory notification types, unlocks P3-BC11/BC13/BC14/W5/W6a/W6b/W7a, G-W5, G-W6, G-W7, P3-PH5-A (+ unlock of 14 test files, type and name edits only, audited), P3-PH5-B (B1 only).

## Defects found late by end-to-end runs and reviews (all fixed)
- BC-15: final deletion mail erased the snapshot while the request-received mail was still pending (mandatory mail lost); fixed with a per-seeker lock and a last-mail-erases rule.
- BC-14: CSV report formula injection fixed; optimistic-lock conflicts mapped to 409.

## Open items and owners (not done, documented)
- P21 (legal): the BC-14 audit log keeps user ids and admin reasons forever; BC-14 is not an account-deletion participant. Owner: legal/compliance (to be named).
- P3-BC15-DEFER-SEND-TX: SendDelivery holds a DB connection during the gateway call; acceptable only for the guarded stub gateway; a real SMTP/SMS adapter must not be wired before the send transaction is split. Owner: BC-15 maintainer.
- P3-BC15-DEFER-RETENTION: retention periods for delivery log, notifications and digest items. Owner: product + legal.
- BC-14 residual gaps (RUNBOOK): a failed member lookup after an accepted employer ban is only logged; a member in PENDING_ACTIVATION is not retried; a member added after the ban is not covered; N sequential IAM timeouts inside one request when IAM is down.
- P3-W6-OPS: /actuator/health returns 503 while OpenSearch is down.
- docs/RUNBOOK.md has 5 items marked UNVERIFIED (production datasource env mechanism, bootstrap admin outside dev profiles, JOBSITE_OIDC_ISSUER_URI binding, access-log retention, repair of DEAD job-discovery rows).
- Backlog: clean `notificationGatewayDelegate` bean (SystemTestConfiguration unlock), cosmetic test text (T-SYS-70 DisplayName, HostBootSystemTest display text), error codes next to the BC-14 status assertions.
- Carried deferrals from earlier waves: P3-BC07-DEFER, P3-BC07-S3, P3-BC08-FENCE, P3-W3-GOV, P3-BC09-DEFER, P3-BC11-DEFER (DEF-W5-01 closed), P3-BC12-DEFER (DEF-W6-JD-01), P3-BC13-DEFER, BC-10 kernel follow-ups, BC10-Q09 (legal), P3-GW1-CR-S2, P3-GATE-REDMAXERRS.

## How to run
See docs/RUNBOOK.md. In short: `./gradlew :host:bootJar`, then `docker compose up -d --build` (override POSTGRES_PORT, OPENSEARCH_PORT, APP_PORT, MINIO_PORT if the defaults are taken), `scripts/gate.sh all` and `scripts/gate.sh system` for verification, `scripts/gate.sh smoke` for the smoke set. Required secrets come from the environment (notification unsubscribe HMAC secret, DB credentials, bootstrap admin); the notification gateway is a guarded stub.

## Suggested tag
`v1.0.0-rc1` on commit d80d390 (suggestion only; not created).
