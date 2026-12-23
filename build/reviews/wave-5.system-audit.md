# Wave 5 system-test audit (test-auditor)

Scope: branch build/w5-integration, 146f7f0 + bda9fcf vs main 7f7c86b / unlock 93d234c. Static review only; I did not run the system suite (no gate line claimed).

## Verdict: no BLOCKING. 2 SHOULD, 3 NIT. Approve the seam (with conditions below).

## 1. Unlock scope (P3-W5-UNLOCK)
- `git diff --name-only 7f7c86b HEAD -- tests`: only WaveFiveSystemTest (new), UpstreamStandIns, V1__system_test_bc11_stand_in.sql (deleted). AccountDeletionCompensationSystemTest (T-SYS-11), AccountDeletionFanOutSystemTest and WaveFourSystemTest are UNEDITED. Confirmed.
- PublishAsMatching is now a second HandlerSet under the real `matching` module id (publish-only, no subscribers). Same command, same K-43 publisher frame, writes to the real matching.outbox. T-SYS-11 asserts: early MR ack from the outbox -> UNAVAILABLE/retry, then recorded, then the real #8 MR ack is a duplicate, one #53. The real BC-11 purge now emits the genuine MR ack (idempotent, INV-30), which is the same "duplicate ignored" path. Equivalent for its assertions.
- Fault injection: the old stand-in purger supported PurgeFaults for MR. Grep shows Compensation test only injects faults on APP, so no loss.
- SHOULD-1 (residual race, WaveFour line 260): `latestEvent("matching")` = newest row of the real matching.outbox, selected right after publish(). The real BC-11 can append rows (MatchGenerated, SeekerDataPurged ack for the purged seeker, recommendations) concurrently. If a row lands between publish and the SELECT, `late` is some other event and `allProcessed("activity_tracking", late)` waits on an id BC-10 never receives (or one it ignores): flaky timeout, not a false pass. Likelihood is low (publish is synchronous and the #8 ack is written before) but non-zero. Cheap hardening without touching the locked file's intent: not possible from outside; if the test is ever unlocked, select by `event_id` returned from publish or `ORDER BY position DESC` filtered to `event_type = 'CandidateAddedToTalentPool'`. Recommendation: leave as is, add to deferral list, fix on first observed flake.

## 2. PublishAsActivityTracking (beyond the unlock)
Not covered by P3-W5-UNLOCK (which named only the matching stand-in and its migration). It is a pure addition to a test-support file, but it should be recorded as a scope extension for the human.
Gap analysis:
- BC-10 package s5.2/s6: `BehaviorSignalRecorded.jobPostingId` is nullable. #37 is produced from #17 (null job), #29-#31 (job views/saves/searches), #40 JobApplied, #41 SHORTLISTED, #42 hired (all job-bound). #52, #14, #48 produce none.
- BC-11 s7 row for #37: `jobPostingId` null -> ignored; stored in `behavior_signal` only with a job (table column NOT NULL).
- Unbuilt today: BC-12 (#29-31) and BC-13 (#40-42). Real BC-10 therefore only emits #37 from #17 (no job) in the current build. Once BC-12/13 exist, job-bound #37 is normal production traffic.
- Conclusion: NOT a hidden design gap. It is a seam standing in for unbuilt upstream sources. Without it the BC-11 behavior_signal purge (INV-BC11-27/36, T-SAGA-AccountDeletion-14/21) would have no system-level coverage until BC-12/13 land. The seam still travels the real BC-10 outbox, real relay, real BC-11 inbox and purge, so the only fabricated piece is the payload origin.
- Recommendation: APPROVE, conditions: (a) record in BUILD_LOG as scope extension beyond P3-W5-UNLOCK; (b) NIT: payload uses signalType "VIEW"; BC-10 SignalType is `VIEWED` (BC-10 s5.2). BC-11 stores the string unvalidated so the test passes, but use "VIEWED" so the fixture is contract-true; (c) deferral candidate **DEF-W5-01**: when BC-12/BC-13 are integrated, replace the fabricated #37 in T-SYS-83 (and the late-#37 step) by a real JobSaved/JobApplied flow, then delete PublishAsActivityTracking. Not a production gap, so no spec defect to raise.
- SHOULD-2: the seam can fabricate events real BC-10 would never emit in this wave. Keep PublishAsActivityTracking used only by T-SYS-83 (currently true); do not reuse it to "prove" consent/weighting behaviour, which is BC-10's own tests.

## 3. T-SYS-80..83 quality
- 80: #12/#22->#13 both PROCESSED in matching inbox; ABOVE_THRESHOLD match with score >= 60; #14 in outbox and relayed; REST list with matchPercentage; view -> recommendation state VIEWED (DB); dismissal -> 204 and gone from list; employer 403, anonymous 401. Covers plan.
- 81: employer candidate ranking without name/contact, other employer / seeker / anon refused, shortlist 201/409/204, #52 and #17 consumed by BC-10, BC-10's #37 consumed by BC-11 (null-job path). Covers plan.
- 82: #6 PROCESSED, preference revision raised; #7 PRIVATE removes from candidate list, PUBLIC restores. Observable.
- 83: both seekers get view, match, signal, #6/#37 inbox rows; deletion + 61 min clock advance; 7 acks exactly (CVA MR JD ACT APP DLS IAM); all 7 seeker tables empty, #6/#37 inbox rows deleted, tombstone present, exactly one MR #46 in matching.outbox, control seeker untouched in all four places, late #37 PROCESSED with nothing stored and no REJECTED/FAILED/DEAD inbox rows. Strong, not tautological; the control seeker guards against a blanket delete.
- Flakiness: no Thread.sleep; all waits are Awaitility with timeouts 20-40 s; clock is the injected test clock. The post-dismissal null check follows a synchronous 204, so no race.
- NIT-1: `count("SELECT overall_score ...")` (T-SYS-80) abuses the count helper for a non-count query; works only if the helper returns column 1 as a number. Use a typed query.
- NIT-2: T-SYS-83 asserts `AccountDeletionRequested` inbox row with `isGreaterThanOrEqualTo(1)`; fine (re-delivery), but `exactly one MR ack` is the load-bearing check and is present.
- Matching smoke (97-matching.sh) and 00-flyway.sh changes are consistent with the removal of the stand-in V1 migration (no duplicate matching V1).

## 4. Locking tests/system
- Confirmed: build/locks/tests.lock has lock-roots only for KERNEL, ARCH and tests/modules/*; gate.sh `lock_root_of` knows only KERNEL, ARCH, BC-NN. tests/system is unlocked, so the unlock was a human gate by convention, not by hash.
- Cheap extension: add `SYSTEM) echo "tests/system"` to `lock_root_of` and the usage/target validation (~3 lines), then `gate.sh lock SYSTEM`. Orchestrator step, not mine.
- Caveat: the stand-in file shrinks every wave (BC-12, BC-13, BC-14 each remove a stand-in), so a lock means one human-gated unlock per wave plus a re-lock. Recommend locking only after wave 7 / when stand-ins are gone, or lock now and accept the per-wave cost. SHOULD (process), not blocking.
