# Code review: Phase 5 B1 (BC-14 employer member loop)

Scope read: Run.java, AccountCommands.java, AdminActionExecutor.java, AdminCommandSupport.java, EmployerMemberLoopTest.java, Stubs.java, BC-14 package revision log and INV-BC14-12, build/trace/BC-14.md (Phase 5 B1), docs/RUNBOOK.md. No shell: diff read as whole files, gates not run by me.

## Verdict: APPROVE (no BLOCKING). 2 SHOULD, 4 NIT.

## Checks 1-9

1. Chain semantics: OK. Owner step uses `run.step()` (AccountCommands.java:154); `if (!run.accepted()) return;` (161) stops on any owner REJECTED, so no lookup and no member call (test `ownerRejectionStops`). Members use `stepIndependent` (Run.java:59). UNAVAILABLE member -> executor audits REJECTED and calls `followUps.insertIfAbsent` once per member (AdminActionExecutor.java:99-113; unique index `uq_follow_up (correlation_id, action, target_user_account_id)` in V5). Other kinds: audited, no follow-up. Command stays Success (`AdminCommandSupport.execute` only converts AuditWriteFailedException). One correlationId (Run field).
2. `stepIndependent` scope: ONLY partly. Job moderation: untouched (ModerateJobPostingHandler.java:111 still uses `rejected()`). Employer loop: yes. BUT the shared helpers `disable()` / `enable()` (AccountCommands.java:191-208) are also called by seeker deactivate (line 72) and seeker reactivate (line 91), so those now go through `stepIndependent`. See S1.
3. Reinstate symmetric: OK (`disableCode == null` -> `enable`, lines 182-184; test `reinstate`).
4. Lookup-failure branch: unchanged behaviour (log WARN, return, lines 164-178). The comment was reworded to "S2, not fixed by B1". No personal data in the log (employer id, correlation id, error code). Documented in package revision log, trace, scope. OK.
5. Budget risk (documentation only): with IAM down, N members = N sequential `disableUserAccount` calls inside one HTTP request and one DB transaction, each up to the IAM client timeout, plus 2 inserts each. Latency is about N x timeout; the transaction and its connection stay open for the whole loop. Before B1 the loop stopped at the first failure (1 timeout). This is a new worst case. Not in the package revision log nor the runbook. Flag for RUNBOOK (see S2). Not a code blocker (employer member counts are small; scope doc part B acknowledged it).
6. Transactions / Foundations 6.2 BC-14 row: one audit entry per member under one correlationId is within the row (steps already produce one entry per step). One related behaviour change: an `AuditWriteFailedException` thrown at member k now aborts the remaining members (members k+1..N keep their login) and rolls back the audit rows of members 1..k-1 although their IAM calls already happened (cross-module calls are not undone). This existed before for the sequential chain but its exposure grows with the loop. Not covered by a test; see N2.
7. PII: only reason codes (`BANNED`, `DEACTIVATED_BY_ADMIN`) go to BC-01 (`disable`, line 198). Free text `run.reason()` goes only to the BC-05 owner call and the owner audit step, as before. `AUDIT_PENDING` and `MEMBER_LOOKUP_FAILED` lines carry action, target, correlation id, code only. Follow-up row gets reason code, not free text. OK.
8. Tests: meaningful, not vacuous. They pin outcome lists, exact call order (`containsExactly`), follow-up count, distinct targets, follow-up action on reinstate, the owner error code kept on the REJECTED step, audit count, zero members, and the owner-reject stop. Stubs throw on any unscripted call, which is a good guard (it fails if the loop calls anything unexpected). Weak spots: N3, N4.
9. Leftovers: the `P3-BC14-DEFER-MEMBERS (S1)` comment is gone from AccountCommands (grep clean; only the S2 comment remains, intended). Stale text listed below.

## Findings

### SHOULD
- S1 `AccountCommands.java:191-208` (and callers 72, 91): `disable()`/`enable()` call `stepIndependent` for the seeker chains too. Contract (trace line 211, scope part B item 1) says seeker keeps the guarded `step()`. Behaviour today is identical (the call is already inside `if (run.accepted())` and it is the last step), so no test can show a difference, but the guard is silently gone and any later extra step added to the seeker chain would run after a rejection. Fix: give the helpers a boolean/second method (`step` for seeker, `stepIndependent` for the employer loop), or pass a `Function<Step,...>`. The T-BC14-B1-12 regression guard cannot catch this.
- S2 `docs/RUNBOOK.md:147` is stale (see list) and the new latency/transaction exposure of item 5 is not documented anywhere.

### NIT
- N1 Run.java:14-16 class Javadoc still says "no step runs after a rejected one"; add "except stepIndependent". Also `rejected()` / `accepted()` Javadoc ("last step") now depend on step order; after independent steps they describe the last member, not the chain. Today's only caller after the loop is none, so safe, but say so.
- N2 No test for an audit-write failure in the middle of the loop (AUDIT_FAILED -> remaining members not called, tx rollback). Document as known behaviour in the runbook sentence.
- N3 `EmployerMemberLoopTest`: no assertion of the reason code passed to IAM or stored in the follow-up (`BANNED`, null on reinstate) and no deactivate variant; trace says the acceptance tests (T-BC14-B1-07) cover it. `insertIfAbsent` stub always returns true, so the "unique key" claim is covered only by the IT (T-BC14-B1-IT01/02), not by this unit test. Acceptable if those ITs ran green.
- N4 `Stubs.depsForMembers` duplicates the 20-argument constructor of `deps(...)`; fold into one helper with defaults to avoid drift when `BackOfficeDependencies` gains a field. `Stubs.deps(...)` is untouched, fine.
- N5 `build/trace/BC-14.md:187` says the tests are RED against current production code and not locked yet; stale after this change lands (update to GREEN / locked at re-lock).

## Stale lines (exact)
- `docs/RUNBOOK.md:147`: "P3-BC14-DEFER-MEMBERS: employer ban or deactivation stops the member loop at the first rejected member; the remaining members keep their login and a second ban is rejected by BC-05. A failing member lookup is only logged. Product decision needed." Now wrong for the first half. Suggested replacement: member steps are independent (P3-PH5-B1); UNAVAILABLE members get a follow-up (retrier 5 min, give up 24 h), other rejections are audited without follow-up and show in the per-member steps; remaining gaps: a failed `memberAccounts` lookup is only logged (`MEMBER_LOOKUP_FAILED`, no retry), a PENDING_ACTIVATION member is rejected and not retried, members added after the ban are not covered, N members with IAM down means N sequential timeouts in one request and transaction, an audit write failure mid-loop stops the rest.
- `build/trace/BC-14.md:187` (RED/not locked wording), N5.
- `build/BUILD_LOG.md:359` and `build/questions.md:476` mention P3-BC14-DEFER-MEMBERS as open; add a "resolved by P3-PH5-B1 (lookup gap remains)" line when closing.
- Package (`Vault/Handover_Packages/BC-14-back-office.md:225`) INV-BC14-12 refers to `AdminActionExecutor.chain`, which does not exist in the code (pre-existing, not from B1).
