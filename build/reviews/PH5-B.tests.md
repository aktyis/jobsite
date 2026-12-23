# Test audit: Phase 5 B1 (BC-14 employer member loop)

Verdict: APPROVE (no BLOCKING, no SHOULD; 3 NIT)

Scope: commits b2ee48c, 7b48486. Files: EmployerMemberLoopAcceptanceTest (T-BC14-B1-01..12), EmployerMemberLoopIT (B1-IT01, IT02), trace section "Phase 5 B1 additions" in build/trace/BC-14.md. Inputs: P3-PH5-B, PH5-scope part B, package erratum 2026-12-23, real production code.

## 1. Assertions follow from the erratum
- Owner step stops the chain: B1-11 (deactivate UNAVAILABLE, reinstate INVALID_TRANSITION), plus locked A31.
- Member steps independent, call order owner, memberAccounts, members in lookup order: B1-01, 04, 06, 08.
- UNAVAILABLE member: audited REJECTED with owner code, exactly one follow-up per member, key unchanged; correlation, admin, reason code (BANNED, DEACTIVATED_BY_ADMIN, null for enable), PENDING, next attempt now+5 min: B1-01, 04, 06, 07, 08, IT01, IT02.
- Other rejections (NOT_FOUND, INVALID_STATE): audited, reported, no follow-up: B1-02, 03, 05, 09.
- Command is Success (HTTP 200), steps list, one correlationId, #38 reason null (via assertEntry, per member entry): yes.
- Retry after recovery with original admin/correlation: B1-10. Reinstate symmetric: B1-08, 09. Lookup failure is not asserted as fixed (correct).
- Error codes real: IDENTITY_ACCESS_PROVIDER_UNAVAILABLE, IDENTITY_ACCESS_ACCOUNT_NOT_FOUND, IDENTITY_ACCESS_INVALID_TRANSITION, EMPLOYER_INVALID_TRANSITION, JOB_POSTING_INVALID_TRANSITION, JOB_SEEKER_PROFILE_INVALID_TRANSITION exist in the production error classes.
- NIT-1: B1-11 uses "EMPLOYER_UNAVAILABLE" and B1-12 uses "JOB_SEEKER_ALREADY_DEACTIVATED"; neither exists in production (the second is copied from locked A-test line 164). Only the error KIND matters to the assertions; harmless, but not real codes.

## 2. Coverage
Covered: first member (01, 02, 09), middle member (03, 05), last member (04, 05 and locked A32/A39), all failing (06, IT02), mix of UNAVAILABLE and NOT_FOUND (05, IT01), deactivate and reinstate, retrier, REST + real table.
Missing, all low risk:
- NIT-2: zero members (loop is vacuous; a builder cannot break it except by an index error).
- NIT-3: all members business-rejected (no follow-up at all); single-member employer is pinned by locked I03/A32/A39. Optionally a characterisation guard for the lookup-failure branch (Success, owner step only, no follow-up) to stop over-reach; deliberately not required by P3-PH5-B.

## 3. Red for the right reason, green for a conformant builder
- Worktree now: 10 of 157 acceptance fail, all on member 2/3 assertions (calls stop after first rejected member, follow-up count 1 instead of 2, steps list too short). No compile or setup failures. B1-11 and B1-12 are green by design.
- B1-11/12 are not vacuous: they pin the guard that a naive "make every step independent" change would break (owner step, seeker deactivate/reactivate, job REMOVE), complementing locked A31.
- Scratch copy with a minimal conformant change (Run.stepIndependent; employer member loop only uses it; owner/seeker/job paths keep step()): 157 of 157 acceptance green, including the 12 new tests, A08, A31, A32, A39, failedIamStepIsStoredOnce. Integration module (Docker): 58 of 58 green, including B1-IT01/IT02, FollowUpIT, AuditRestIT.
- Wrong implementations in scratch: (a) follow-up for every rejection: 5 failures (B1-02, 03, 05, 09 and locked A39). (b) continue only after non-UNAVAILABLE rejections: 7 failures (B1-01, 04..08, 10). Both caught.

## 4. Hygiene
- git diff 832abcc..HEAD: only the new test files, trace, and the erratum docs; no existing test edited. (main..HEAD shows a BUILD_LOG.md difference only because main is ahead.)
- No static state, no sleeps, no either-or assertions found; IT uses random admin/employer/member ids.
- Designer caveat resolved: BackOfficeIntegrationTest.cleanSlate deletes admin_follow_up before every test and resets the owner fakes, so the PENDING rows left by IT01/IT02 cannot affect FollowUpIT counts or retrier runs; audit rows are not cleaned but are keyed by random admin id, AuditRestIT passed.

## 5. Gates in the worktree
- scripts/gate.sh build arch: `GATE build PASS exit=0`, `GATE arch PASS exit=0`.

The orchestrator may lock BC-14 tests (this role did not run gate.sh lock).
