# Wave 6a system audit: BC-13 integration (build/w6a-integration, diff vs main 7f0ce3f)

Auditor: test-auditor. Method: static review of `git diff 7f0ce3f HEAD` (5d6e982, ef79fd0, 5626511). No tests were executed by the auditor; no gate claimed.
Approval basis: P3-W6a-UNLOCK (build/questions.md).

## Verdict: APPROVE (0 BLOCKING, 2 SHOULD, 3 NIT; 2 SCOPE EXTENSIONs for the human, both benign)

## (1) T-SYS-11/12/13 and fan-out: unedited, semantics kept
- `git diff --stat 7f0ce3f HEAD -- '*AccountDeletion*'` is empty: AccountDeletionCompensationSystemTest and AccountDeletionFanOutSystemTest are byte-identical.
- `APPLICATION_TRACKING` constant kept, re-pointed to `ApplicationTrackingApplicationModule.ID` (same value "application-tracking"). `purgeHandler(APPLICATION_TRACKING)` returns the real `OnAccountDeletionRequested.NAME`; T-SYS-12/13 use it for the inbox-row lookups, so they now watch the real row.
- PurgeFaultInjector (BeanPostProcessor on the BC-13 HandlerSet) wraps the real #8 handler; same name and event type (no registry duplicate). `PurgeFaults.next(APP, seeker)` is consulted at handler entry, exactly where the old PurgeAndAck consulted it. REJECT returns the identical Failure (code SYSTEM_TEST_PURGE_REJECTED), THROW the identical exception, ACK delegates to the real handler (real purge + real #46(APP) from BC-13's own outbox) instead of publishing a fake #46. Counts and contexts asserted by the tests (6 acks before IAM, 7 at the end, APP missing while faulted) are unchanged in meaning. PurgeFaults itself is untouched.
- Removed: stand-in module descriptor, HandlerSet and V1__system_test_bc13_stand_in.sql only. job-discovery/back-office stand-ins and migrations intact.
- NIT-1: PurgeFaultInjector is test-only, no production change: confirmed.

## (2) WaveFiveSystemTest T-SYS-83
- Core change as approved: fabricated `PublishAsActivityTracking(BehaviorSignalRecorded VIEW)` replaced by `POST /api/v1/job-seekers/me/applications` (asserts 201). Chain exercised for real: BC-13 #40 -> BC-10 job-bound #37 APPLIED -> BC-11 `behavior_signal`. The following `await ... behavior_signal count == 1` (assertion unchanged) can only be satisfied through that chain now. Rest of the assertions in the test are untouched (diff shows none). DEF-W5-01 is closed.
- SCOPE EXTENSION A (benign): new assertion "purged seeker's real apply returns 404". Strengthens T-SAGA-AccountDeletion-23 end to end; not in the unlock list. Recommend human accepts. Risk: couples to BC-13 mapping the tombstone to 404 (it passes per the integration engineer's run; auditor did not re-run).
- SCOPE EXTENSION B (benign): retained late-#37 seam changed signalType "VIEW" to "VIEWED". The BehaviorSignalRecorded contract lists VIEWED/SAVED/SEARCHED/APPLIED/DISMISSED; BC-11 passes the string through (OnBehaviorSignalRecorded -> RecordBehaviorSignal), so the old "VIEW" was off-contract but the "creates nothing for a tombstoned seeker" assertion was not weakened or strengthened by the change. Recommend accepting; it is an edit outside the four approved items though.
- SHOULD-1: the retained seam is justified (no real producer can emit a #37 for an already purged seeker after BC-10 purged), but the class javadoc is the only place that says so. Keep DEF note in the wave report so the seam is not mistaken for an open deferral. Unlock covered "replace the fabricated job-bound #37" and the late one is not job-bound-fabricated-for-setup, so retaining it is within the spirit.

## (3) WaveSixSystemTest T-SYS-84..88
- Real auth: all calls go through the real filter chain with stub headers (seekerHeader / employer stub / admin); 401 (no header), 403 (wrong role) and 404 (other employer, cross-tenant) are asserted. Good.
- Not tautological: every "absent/hidden" assertion is preceded by a positive one (T-SYS-87 lists the application, hides, shows again; T-SYS-88 compares against a control seeker; T-SYS-86 compares against a withdrawn application that must stay WITHDRAWN and have exactly one #41). Cross-module effects checked at the receiving side (inbox PROCESSED in activity_tracking and matching; `match_outcome.applied_at`, `hired_at`, `score_at_hire`; one `behavior_signal`), plus `assertNoBadInboxRows` on four schemas scoped by aggregate id (safe against other tests' data).
- Waiting: Awaitility (`await(Duration)`) throughout, no `Thread.sleep`. Timeouts 30-40 s are generous.
- Frozen clock: `clock.advance(5s)` between #9 and #48 is sound (the guard needs #48 strictly newer than #9, and no other time source is involved); advance is cumulative on a shared clock but only moves forward, as other tests already do. T-SYS-88 advances 61 min for the IAM grace, as T-SYS-83 does.
- CV link: `resumeUrl` is a MinIO presigned URL fetched with `RestTemplate.getForEntity(URI)` (no re-encoding: correct). The SDK signs with the system clock (S3PresignedUrlIssuer javadoc), TTL is PT5M real time and the fetch is immediate, so the frozen/advanced kernel clock cannot invalidate it. Not flaky by design. The byte-equality with the uploaded PDF is a strong assertion. Residual: depends on Testcontainers MinIO being reachable at the URL host that the app signed (the already-used SystemTest wiring); other system tests (RestHappyPath) rely on the same.
- SHOULD-2: T-SYS-85 asserts the employer view contains no "Lina"/"Haddad"/email/mobile by substring on the body; that is a fixed-name negative. It would silently pass if the fixture name changed. Prefer deriving the names from the fixture. Non-blocking.
- NIT-2: T-SYS-84 asserts `activity_record` count 1 by `source_event_id` only (selects actor/subject/type but does not assert them). Asserting `activity_type = JOB_APPLIED` and subject = seeker would match the DisplayName.
- NIT-3: T-SYS-86 DisplayName promises "an application already HIRED or WITHDRAWN would stay untouched"; only WITHDRAWN is exercised (HIRED not). Reword or add.

## (4) Host
- `JobSiteApplication` @Import adds `ApplicationTrackingModuleConfiguration` and `ApplicationTrackingApiConfiguration`, same pattern as Matching. Modules are auto-wired as host dependencies by build-logic (no gradle edit needed).
- YAML keys match `ApplicationTrackingProperties` (`@ConfigurationProperties("jobsite.application-tracking")`, record `(Closure(enabled, delay, batch), Duration resumeLinkTtl)`): `closure.enabled`, `closure.delay`, `closure.batch`, `resume-link-ttl` (relaxed binding). Duration formats PT1S/PT5M/50ms are valid. `-it` shortens the delay to 50 ms (needed for the closure test), local/docker enable the worker, which only closes applications and sends nothing outbound. Defaults are explicit in application.yml.
- NIT-4: local/docker `closure.enabled: true` repeats the base default; harmless, documents intent.
- Flyway: the stand-in V1 for application_tracking is removed (its schema collided with the real V1); the real module's migration owns schema `application_tracking`; smoke `00-flyway.sh` now checks that schema. Confirmed in diff; the host start with the real migration is proven by the system tests per the integration engineer (not re-run by auditor).
- Smoke 98-application-tracking.sh: fresh data per run, asserts 201/409/401/403 and 200 VIEWED, #40 PROCESSED by BC-10, #41 count, and no identity leak (5626511 narrowed the leak check to the seeker name value, fixing a false positive). Polling loops use bounded `sleep 1` retries, normal for smoke. NIT-5: the leak regex checks "Applicant", the e-mail prefix and the mobile prefix only; the first name "Smoke" is not checked (it collides with the company name).

## (5) Full-tree gate.sh integration failure
Expected and unrelated: `src/modules/job-discovery` contains only package-info.java and contracts event records; the 53 BC-12 test files under it (locked) reference production classes that do not exist yet, so test compilation of that module fails. None of the failing files is touched by this branch (diff touches src/host, scripts, tests/system and nothing under job-discovery). Not a regression from BC-13 integration.

## Summary for the human
Approve the integration. Decide on the two scope extensions (A: added 404 assertion, B: "VIEW" to "VIEWED" in the retained late-#37 seam); both strengthen or correct and neither weakens an assertion. Re-lock after the decision.
