# Wave 6 report: BC-12 Job Discovery, BC-13 Application Tracking (Supporting)

Date: 2026-12-23. Status: integrated, awaiting human gate G-W6.

## Modules
- BC-12 Job Discovery: 9 slices (S0-S8), 41 ACs, 97 acceptance + 44 integration tests (locked, 55 files), 17 unit cases plus adapter tests. Mutation 525/561 = 93% (Supporting gate 70%). Reviews: code 0 BLOCKING; architect APPROVE after B1 (doc) and B2 (purge must not touch the index for seekers with nothing to delete): both resolved in fix loop 1.
- BC-13 Application Tracking: 7 slices (S0-S6), 17 ACs, 103 acceptance + 45 integration tests (locked, 45 files), U01-U17 plus adapter tests. Mutation 255/288 = 88%. Reviews: code 0 BLOCKING / 3 SHOULD; architect approve (B1 doc-only).
- Orchestrator-verified in worktrees: locked (799 files), arch (168), gate all, system tests; engineer re-ran full-tree integration without cache (630 tests in 13 module projects plus kernel 321, 1 skipped, 0 failed) and the full smoke on separate compose projects.

## Integration
- Host wiring for both modules, jobsite.application-tracking.* and jobsite.job-discovery.* / jobsite.opensearch.* keys, flyway schemas in smoke.
- Stand-ins removed (BC-13 then BC-12): all 7 account-deletion saga acks (CVA, MR, JD, ACT, APP, DLS, IAM) now come from real consumers. Remaining stand-ins: BC-14 back-office module/handlers, PublishAsBackOffice, PARTNER_ONBOARDED consumer and V1__system_test_bc14_stand_in.sql; PublishAsMatching (three tests) and PublishAsActivityTracking (late-#37 assertion) seams.
- System tests: 35 -> 40 (T-SYS-84..88) -> 44 (T-SYS-89..92). DEF-W5-01 closed (T-SYS-83 uses a real apply flow).
- Test-auditor: wave-6a (APPROVE, 0206591), wave-6b (APPROVE, ece601a). Scope extensions ratified: 404 for purged seeker's apply, VIEW->VIEWED in the seam, SystemTestConfiguration.java for the OpenSearch container.

## Human decisions in this wave
- P3-BC12-DEFAULTS, P3-BC13-DEFAULTS (defaults accepted), P3-BC12-AUDIT (filter semantics: salary and experience overlap, educationRank <= seeker rank, skills any-of, deadlineBefore inclusive: confirm at G-W6), P3-BC13-AUDIT.
- Unlocks: P3-BC13-UNLOCK (A02 test, A23 IT), P3-W6a-UNLOCK, P3-W6b-UNLOCK.
- P3-BC12-PII: #29 keeps free-text keywords as a named exception to P3-OUTBOX-PII (c); OpenSearch client is thin java.net.http + Jackson (accepted).

## Errata applied (Foundations + Vault)
- Foundations 6.2 rows: BC-13 purge on #8; BC-12 alert state on #9/#48, purge on #8, alert fan-out on #22. Foundations 1.1/1.3 OpenSearch client. BC-13 package G2 (DocumentStore.signedUrl is a nested send, ResumeLinkPort last). BC-12 package revision log.

## Deferred / follow-ups (Phase 5 unless noted)
- P3-BC12-DEFER: DEF-W6-JD-01 no listing rebuild/backfill (BC-07 JobPostingReader has no enumeration), percolator criteria version, alert lock cap follow-ups, OpenSearchHttp response-size cap and stale-connection retry, unused opensearch-java/httpclient5 catalog entries, runbook line for DEAD JD rows.
- P3-BC13-DEFER: closure worker per-item claim (needs V3 schema), narrow apply/closure race, extra connection during nested signedUrl (load-test checklist).
- P3-W6-OPS: OpenSearch health indicator in the aggregate makes /actuator/health 503 while OpenSearch is down (compose healthcheck may move to /readiness); auditor SHOULDs on T-SYS-91/7-of-7 checks.
- tests/system is not hash-locked (gate.sh lock accepts only BC-NN/KERNEL/ARCH): add a SYSTEM lock root after the BC-14 stand-in is gone.
- Carried from earlier waves: P3-BC08-FENCE, P3-BC07-DEFER, P3-BC07-S3, P3-W3-GOV, P3-BC09-DEFER, P3-BC11-DEFER, BC-10 kernel follow-ups, BC10-Q09 (legal), P3-GW1-CR-S2, P3-GATE-REDMAXERRS.
- Docker Desktop was started by an integration engineer in wave 5 and is still running.
