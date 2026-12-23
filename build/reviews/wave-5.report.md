# Wave 5 report: BC-11 Matching & Recommendation (Core)

Date: 2026-12-23. Status: integrated, awaiting human gate G-W5.

## Module
- BC-11: 9 slices (S0-S8), 47 ACs, 52 acceptance + 18 integration (49 after unlock fix) + 55 unit cases (U01-U55) plus adapter tests.
- Gates (orchestrator-verified in clean worktrees): build, arch (168), unit, integration, coverage, locked (699 files), gate all: PASS. Mutation 1227/1390 = 88% (Core gate 80%).
- Reviews: code 0 BLOCKING / 6 SHOULD (fixed except S4 deferred); architect 0 module BLOCKING, 5 SHOULD fixed; B1/B2 handled in integration.
- Human decisions: P3-BC11-DEFAULTS, P3-BC11-UNLOCK (1 wrong locked test, auditor APPROVE), P3-W5-UNLOCK (UpstreamStandIns + stand-in migration).

## Integration
- Host: MatchingModuleConfiguration + MatchingApiConfiguration imported; jobsite.matching.* keys (weekly-cron "-" in it/docker/local).
- Stand-in matching module and V1__system_test_bc11_stand_in.sql removed; PublishAsMatching kept as a second HandlerSet of the real module id. T-SYS-11 and WaveFour unedited.
- New system tests T-SYS-80..83 (WaveFiveSystemTest): system 35/35 (31 old + 4 new), run twice; orchestrator re-ran locked, arch, system in the clean worktree: PASS.
- Smoke 97-matching.sh + matching schema in 00-flyway.sh: PASS.
- Account-deletion saga: 7 of 7 acks with the real MR consumer.

## Scope extension (needs human awareness)
- The integration-engineer added PublishAsActivityTracking (second activity-tracking HandlerSet) to UpstreamStandIns, beyond P3-W5-UNLOCK, to fabricate a job-bound #37 for T-SYS-83 (BC-10 #37 jobPostingId is nullable; job-bound signals come from BC-12/13, not built). Test-auditor: legitimate seam, approve (wave-5.system-audit.md).

## Deferred / follow-ups
- DEF-W5-01: replace the fabricated job-bound #37 with a real flow once BC-12/13 land.
- WaveFour latestEvent("matching") could pick a real MatchGenerated row (flaky timeout, not false pass; locked test, fix on first flake).
- Fixture signalType "VIEW" should be VIEWED; T-SYS-80 count helper misuse (NITs).
- tests/system is not hash-locked (gate.sh lock accepts only BC-NN/KERNEL/ARCH); adding a SYSTEM lock root is ~3 lines, recommended once the stand-ins are gone.
- P3-BC11-DEFER (indexed candidate search, scheduler catch-up, shortlist removed_at, behavior-weight bound, inbox retention residual, PostgresTestContainer singleton refactor).
- Carried: P3-BC08-FENCE, P3-BC07-DEFER, P3-BC07-S3, P3-W3-GOV, P3-BC09-DEFER, BC-10 kernel follow-ups, BC10-Q09 (legal), P3-GW1-CR-S2, P3-GATE-REDMAXERRS.
- Shared test infra: PostgresTestContainer.stop() no-op + JVM shutdown hook (arch accepted on conditions: met; full gate all passes).
- Note: Docker Desktop was started by the integration-engineer and is still running.
