# Wave 3 report (BC-07 Job Posting, BC-08 Partner Integration)

Date: 2026-12-22. Status: awaiting human gate G-W3.

## Gates (orchestrator, clean worktree wave3-integration @69a6e1a)
locked PASS (567+ files), `gate all` (whole build) PASS, system 27/27 PASS, arch 168 PASS. Integration-engineer: smoke PASS (POSTGRES_PORT=55432, 8 schemas, BC-01..08 happy paths), stack down.

## Modules
| Module | Mutation | Reviews | Notes |
|---|---|---|---|
| BC-07 | 679/779 (87%) | code 1B/7S/6N, arch 1B/4S/5N; blockers fixed in loop 1 | tests locked, formatting-only unlock approved by human |
| BC-08 | 412/457 (90%) | code APPROVE, arch 0B/3S/4N; loop 1 applied | N07 rename unlock approved by human |

## Decisions needed at G-W3
1. P3-BC08-FENCE: fencing of reclaimed import runs needs a test-lock amendment (claim token).
2. P3-BC07-DEFER: countPublished SQL grouping (new repository method pinned by locked fakes), flag-worker poison tasks, per-call reference cache -> Phase 5 unless decided.
3. P3-BC07-S3: locked test A18 pins stored admin remove reason to free text (employer view shows REMOVED_BY_ADMIN).
4. P3-W3-GOV: governorate validation gap between BC-08 and BC-07; row errors lack external reference.
Also Phase 5: P3-GW1-CR-S2 (TOTP race), P3-GATE-REDMAXERRS, BC-08 arch N4 and doc errata.

## Resolved
P3-BC08-HOST (host wiring), P3-BC07-ERRATUM (pause task re-arm).

## Local note
Main checkout has stale gitignored bin/main IDE output dirs that make `gate arch` fail locally (R22); clean worktrees pass.
