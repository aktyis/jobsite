# Wave 4 report (BC-09 CV & Job Posting Analysis, BC-10 Activity & Behavior Tracking)

Date: 2026-12-23. Status: awaiting human gate G-W4.

## Gates (orchestrator, clean worktree wave4-integration @a60d7b4)
locked PASS (644 files), arch PASS (168), `gate all` (whole build) PASS, system 31/31 PASS (27 old + 4 new: T-SYS-70..73). Integration-engineer: smoke PASS (POSTGRES_PORT=55432, 11 scripts incl. new 90 and 95), stack down.

## Modules
| Module | Mutation | Reviews | Notes |
|---|---|---|---|
| BC-09 (Core) | 636/696 (91%), Core gate >= 80 | code 1B/4S/8N, arch 0 module B; blockers fixed in loop 1 | tests locked; 3 locked acceptance tests fixed under human-approved unlock P3-BC09-UNLOCK (auditor APPROVE) |
| BC-10 | 304/314 (96%) | code 0B/4S/5N, arch outbox ruling; loop 1 applied; mutation audit closed 15 GAP | @StaffOnly added to PurgeRunReader contract (architect) |

## Integration
Host imports BC-09 and BC-10 modules (+ BC-10 api). P3-W4-UNLOCK (human): ACT and CVA stand-ins and their stand-in migrations deleted from tests/system; T-SYS-13 fault injection moved to the APP stand-in, assertions unchanged. AccountDeletion saga now runs with real CVA + ACT acks (7 of 7). No module defects found.

## Decisions needed at G-W4
1. P3-BC09-DEFER: BC-09 events for a seeker in DELETION_REQUESTED end REJECTED (SEEKER_NOT_FOUND) because locked tests A16 and ReNormalizationAcceptanceTest:188 require it; BC-09 cannot tell 'being deleted' from 'unknown'. Default: keep, Phase 5.
2. BC10-Q09: delete vs anonymise on seeker purge: awaits MoL/PEF legal confirmation (current package behaviour: delete non-business, anonymise business).
3. P3-BC10-OUTBOX: kernel follow-ups: OutboxStore.deleteQueued(eventType, aggregateId) API + ArchUnit rule on outbox/inbox references (kernel work); BC-11 must purge its own copy of #37 on #8 (carry into BC-11 plan).
4. Kernel/arch S2/S3 for BC-10 (relay lease), BC-09 two-worker task-claim IT.

## Carried to Phase 5 (cumulative)
P3-BC08-FENCE, P3-BC07-DEFER, P3-BC07-S3, P3-W3-GOV, P3-GW1-CR-S2 (TOTP race), P3-GATE-REDMAXERRS, BC-08 arch N4 + doc errata, BC-09/BC-10 nits.

## Local note
Main checkout has stale gitignored bin/main IDE output dirs that make `gate arch` fail locally (R22); clean worktrees pass.
