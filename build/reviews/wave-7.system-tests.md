# Wave 7 system-test audit (BC-14 integration 456c30c, BC-15 integration 781b112)

| Field | Value |
|---|---|
| Scope | `tests/system` changes in 456c30c (T-SYS-93..99, T-SYS-20, PartnerImportSystemTest, UpstreamStandIns, stand-in migration deleted) and 781b112 (T-SYS-100..109, NotificationFixtures); host yml, smoke 94 and 96 |
| Source of truth | `build/design/packages/BC-14-*.md`, `BC-15-notification.md`, `build/questions.md` (P3-W7a-UNLOCK, P3-BC14-PII, P3-BC15-DEFAULTS, P3-BC15-DEFER-SEND-TX) |
| Reviewer | test-auditor, 2026-12-23, HEAD 8997c29 |
| **Verdict** | **REQUEST_CHANGES** (2 BLOCKING, 7 SHOULD, 6 NIT) |

## Gates (run by this audit, tree at 8997c29)

```
GATE build PASS exit=0
GATE arch FAIL exit=1      (working tree only, see N1; R22 rule on gitignored bin/ output)
GATE system FAIL exit=1    (61 tests, 1 failure: T-SYS-109)
```

- `gate.sh build arch system` stops at the first failure, so `system` was run alone afterwards: `GATE system FAIL exit=1`, failing test `NotificationDeletionSystemTest > T-SYS-109`.
- Two more runs of `NotificationDeletionSystemTest` alone (gradle `--tests`, not gate.sh): one BUILD SUCCESSFUL, one FAILED on T-SYS-109. The test is flaky, about two failures in three runs.
- arch: the only failing rule is `MigrationRulesTest.R22_migration_location`. Every offending path is under `src/**/bin/main/` (stale IDE output, gitignored, `git ls-files | grep /bin/main/` = 0). A detached worktree of HEAD ran `./gradlew :tests-architecture:test` to BUILD SUCCESSFUL (direct gradle call, not gate.sh, so no GATE line to quote). Environmental, not a repo defect.

## 1. Unlock P3-W7a-UNLOCK: stayed inside it

Compared `git show 456c30c -- tests/system`.

- UpstreamStandIns: removed exactly BACK_OFFICE, PARTNER_ONBOARDED_HANDLER, PublishAsBackOffice, its two beans, and the now unused `Consume` helper and imports. `PublishAsMatching` and `PublishAsActivityTracking` stay and are still needed (`PublishAsMatching` is used by WaveFive tests and by T-SYS-108; `PublishAsActivityTracking` by WaveFiveSystemTest). Allowed.
- `V1__system_test_bc14_stand_in.sql` deleted. Allowed.
- PartnerImportSystemTest: one line, handler name `UpstreamStandIns.PARTNER_ONBOARDED_HANDLER` replaced by `OnPartnerOnboarded.NAME`, unused import dropped. Assertion unchanged, same status `PROCESSED`, same timeout. Not weakened.
- T-SYS-20: the publish call is replaced by the real `PUT /admin/system-settings/{key}` (new assertion 200 added, request carries a `reason`); the outbox lookup now filters `event_type = 'SystemSettingChanged'` (required, the PUT also writes #38 in the same correlation). All original assertions (3 wrong passwords do not lock before; lock with 423 after; inbox PROCESSED; setting restored) are untouched. Not weakened.
- HostBootSystemTest untouched. New tests are in a new file. Inside the unlock.
- Outside the unlock but with the 781b112 commit: no edit of an existing system test (new files only, plus host config). Fine.

## 2. Findings

### BLOCKING

**B1. GATE system FAIL: T-SYS-109 is flaky because of a real BC-15 race (production, not only the test).**
`NotificationDeletionSystemTest.java:249` `awaitDelivered(seekerId, "ACCOUNT_DELETION_CONFIRMATION", "EMAIL")` fails with `expected DELIVERED but was SKIPPED`.
Cause, traced in `SendDeliveryHandler.java:90-94,192-199` and `DeletionSnapshots.java:109-121`:
1. Under the scripted outage both the request mail and (after the republished #8 completes the saga) the final mail #53 stay PENDING.
2. After `gateway().clear` and `clock.advance(1h1m)` both are due in the same worker pass.
3. If the final mail is processed first and reaches a non-PENDING state, `SendDeliveryHandler` calls `snapshots.erase(...)`, which nulls the snapshot e-mail.
4. The still-PENDING request mail resolves `DELETION_SNAPSHOT`, finds no e-mail and is marked `SKIPPED NOTIFICATION_NO_CONTACT`. A mandatory mail is silently lost.
In the log of the failing run the saga completed and "final mail queued" 34 ms after the STALLED warning, confirming the order.
This contradicts the test's own claim and the package (snapshot erased "after the #53 delivery reaches a final status"; request mail mandatory, never dropped, B2 purge fix). Do not weaken the test (do not accept SKIPPED). Fix in production: do not erase the snapshot while `request_delivery_id` references a PENDING delivery (leave it to the sweeper `deletion-snapshot-max-days`), or order the worker so the request mail goes first. This needs the builder plus a BC-15 review; check that locked BC-15 integration tests still pass.

**B2. T-SYS-102 does not prove that a mandatory type survives an opt-out (either-or assertion, vacuous claim).**
`NotificationSystemTest.java:193` and `:666` accept any status 200..499 for the opt-out PUT, with the comment "the API may refuse or ignore ... either way it must not stick". The package says the API answers 400 `NOTIFICATION_MANDATORY_NOT_OPTIONAL` (UC2, section 13, AC-BC15-09, U07). If the API refuses, the six types are delivered because nothing was ever switched off, so a defect in the engine override (`ChannelSelection`: mandatory row ignores the preference, U03/A21 "stale data") would still pass this system test, and the DisplayName ("although the recipient switched the type off") is false. Required: assert exactly 400 with error code `NOTIFICATION_MANDATORY_NOT_OPTIONAL` for the types whose channels are allowed (and `NOTIFICATION_CHANNEL_NOT_ALLOWED` where the policy forbids in-app, e.g. ACCOUNT_LOCKED_ALERT inApp=false, state which one it is), then GET the preferences and assert the flag is still enabled. To exercise the engine override end to end, seed a stale preference row by SQL for one mandatory type and assert delivery; label it as such. Also assert in T-SYS-102 the two deletion types (they are covered only indirectly in T-SYS-108).

### SHOULD

**S1. P07 tombstone test has no positive control** (`NotificationDeletionSystemTest.java:113-128`). A #14 for a deleted seeker is asserted to create nothing, but no test in this wave shows that the same `MatchGenerated` (same job, score 88) creates a NEW_MATCH in-app item and a digest item for a live seeker. If the handler created nothing for that payload anyway (job lookup, rate rule, event shape), the test passes with the tombstone guard removed. Add the control in the same test: publish the same event shape for a second live seeker and await 1 in-app item (package A01), then the tombstone case. The unsubscribe-token part (`:130-136`) is a real check because T-SYS-103 shows a live unsubscribe writes a row.

**S2. Redelivery dedupe is asserted before it can fail** (`BackOfficeSystemTest.java:145-157`, T-SYS-94; `NotificationDeletionSystemTest.java:138-155`, T-SYS-108). After resetting the outbox row, the test waits for `PUBLISHED` and immediately counts rows (one `onboarded_partner` row, one inbox row, one request mail). The relay marks PUBLISHED before the inbox processor has necessarily run, and a re-insert of the read model may be an upsert, so the assertion passes even when the dedupe is broken. Await the second delivery explicitly (for example wait until the relay `published_at` changed and the inbox of the subscriber has no non-terminal row), and use a handler-visible side effect that would double (second mail, second ack), not a row count that a UNIQUE constraint hides.

**S3. Either-or and open-ended status assertions** where the package fixes the code:
`BackOfficeSystemTest.java:225` (`is2xxSuccessful` false), `:283` and `:471` (`isNotEqualTo(500)`), `:377` (any 4xx), `:436` (`isIn(401, 403)` for ADMIN without MFA), `NotificationSystemTest.java:321`, `:346`, `:349` (any 4xx), `:413` (`isIn(403, 404)` while the DisplayName says 404). Pin the exact status and, where the package names one, the error code (second suspend, second ban, mandatory unsubscribe, forged token, unknown type). The audit side-effects asserted next to them are good; the status line is what lets a wrong error path pass. If a status is genuinely unspecified (BC14 I08 says only "4xx"), say so in a comment.

**S4. Reflection seam of the gateway** (NotificationFixtures.java:54-69; see section 3). Works, keeps guard/timeout/worker real, but is permanent, not bound to the bean instance, and not needed: the module already has a seam.

**S5. No system-level control for unverified e-mail** (INV-BC15-06). Every fixture marks the address verified first, so no system test shows that an unverified address is SKIPPED `NOTIFICATION_EMAIL_NOT_VERIFIED` and the in-app item still exists. A regression that mails unverified addresses passes all of T-SYS-100..109. Add one test with `givenActiveSeeker()` (no `verifyEmail`) and assert the SKIPPED code and no gateway call (`ScriptedGateway` can count unscripted calls).

**S6. Vacuous and soft assertions in T-SYS-104** (`NotificationSystemTest.java:405` `noneMatch(s -> s.isEmpty())` asserts nothing about the other user's item; `:404`, `:448` `isGreaterThanOrEqualTo` on counts of fresh users that should be exact, since the users are created inside the test). Replace with `doesNotContain(otherItemId)` and exact counts (or assert the delta relative to a value read in the test).

**S7. Shared mutable state that other tests can see.**
(a) T-SYS-106/108/109 advance or set the shared `MutableClock` (up to +1h21m; `clock.set(requestedAt + 72h + 1m)` at `NotificationDeletionSystemTest.java:231`). The clock never returns, so later classes start in a different "now". This is already the pattern of WaveFour/Five/Six and AccountDeletion tests, so it is not new, but the new tests also move BC-15's retry state, so test order can matter. Keep every new test using only values relative to `clock.instant()` read inside the test (they do), and document that the clock only moves forward.
(b) T-SYS-97 changes a global setting (`identity-access.access-log-retention-days`, original+1) and restores it in `finally` with an assertion (`:392`) that can mask the original failure and overflows the range if the stored value is already the maximum (3650). Use `original - 1` or pick the direction from the range.

### NIT

- **N1.** Stale `bin/` build output (`src/**/bin/main/**`, IDE-generated, gitignored) fails arch R22 and holds a copy of `application.yml` with pool 30. Delete the directories locally; consider an arch-rule exclusion for `bin/`.
- **N2.** T-SYS-96 DisplayName says "the owner can no longer log in" but the code logs in the recruiter (`:277`). Assert both.
- **N3.** `ScriptedGateway.never` latch is never counted down; hang mode ends only by `cancel(true)` interrupt (works, GuardedNotificationGateway:62). Fine, but make that explicit in the comment.
- **N4.** T-SYS-105 `digest.runOnce()` is global (flushes every user's digest items); safe today because only this test's users reach it, but the assertion on the second run is limited to this seeker, which is correct.
- **N5.** Smoke 96 has no `trap` to restore the setting if the script fails between the change and the restore, and `cur + 1` can leave the range (same as N7b). Smoke 94 and 96 otherwise OK, see section 7.
- **N6.** The unverified-email SQL (`UPDATE identity_access.user_account SET email_verified = true`) writes the column but not the JPA `version`, if the entity has one; harmless now, a trap if IAM adds a verification event.

## 3. BC-15 fixtures: reflection and SQL shortcuts

Gateway reflection (`NotificationFixtures.install`):
- Not vacuous. `GuardedNotificationGateway.delegate` is replaced by a `ScriptedGateway` that delegates every unscripted recipient to the real `LoggingStubNotificationGateway`. The guard (executor, 2 s timeout from `application-it.yml`, `cancel(true)`, no exception escapes), the `SendDeliveryHandler`, the retry policy and the delivery worker all run for real. T-SYS-107 proves it: with the guard removed the worker would hang (attempts stays 0), with `Mode.HANG` the 2 s cut-off and `NOTIFICATION_GATEWAY_UNAVAILABLE` are observable. T-SYS-106 counts exactly 5 provider calls.
- What it does not run: the delegate construction path of `NotificationModuleConfiguration.notificationGateway` (bean `notificationGatewayDelegate`, `GATEWAY_DELEGATE`). T-SYS-100 does assert the original delegate is the stub (`getSimpleName()` equals LoggingStubNotificationGateway), so a mis-wired provider would be noticed.
- Not restored; installed once per JVM and kept in a `static volatile` that is not tied to the context. Leak into other classes: unscripted recipients behave exactly as before, scripts are removed in `finally`, so no behavioural leak into other classes of the shared context. Risk: if a second Spring context is ever created in the same JVM (other properties or `@DirtiesContext`), `installed` points at the first context's guard, scripts do nothing for the new context and the tests fail rather than pass; compare `installed` to the current bean (identity) instead. JDK 21 allows setting the final field; later JDKs warn on final-field mutation.
- Hidden defects: none found from the reflection itself. The race in B1 was found because the guard and worker are real.
- Clean alternative: the module already consults a bean named `notificationGatewayDelegate` (`NotificationModuleConfiguration.GATEWAY_DELEGATE`, "tests, later a provider") and wraps it with the guard. Add the `ScriptedGateway` as that bean (in `tests/system` `SystemTestConfiguration`, or a new `@TestConfiguration` imported there), keep the same per-recipient scripts, and delete the reflection. **This needs a human unlock of `SystemTestConfiguration`** (locked by the orchestrator rule); I did not do it.
- `email_verified` by SQL: the domain operation behind `POST /email-verifications` is `UserAccount.markEmailVerified()`, which only sets `emailVerified = true` (UserAccount.java:309). The SQL produces the same state, so it does not contradict the real flow, but the real flow (token confirmation) is never run by any system test, see S5 and the fact that the token goes only to the logging sender (not readable). Acceptable with a comment and one control test; a clean alternative is a test-only `MessageSender` bean that records the token (same human unlock).

## 4. Mutation-style thought experiments (does the test fail?)

BC-14
1. #38 published with the free-text note: T-SYS-95 `doesNotContain(note)` and `LIKE` over the back_office outbox, plus null reason for #38 of the audit entry. Fails. Good.
2. Ban chain stops after the first member: T-SYS-96 expects 3 ACCEPTED steps and both accounts DISABLED. Fails. Good.
3. MFA check removed from the admin chain: T-SYS-98 `adminNoMfa` would be 200, not 401/403. Fails (the 401/403 either-or, S3, is the only softness).
4. Audit-log immutability trigger dropped: T-SYS-99 UPDATE succeeds, `assertThatThrownBy` fails. Fails. Good.
5. #21b not consumed or #21a not clearing the entry: T-SYS-93 awaits PENDING then `null`. Fails. Weak: redelivery dedupe (S2) passes with dedupe removed.
6. Range validation removed: T-SYS-97 PUT "1" returns 200, 4xx assertion fails. Fails.

BC-15
1. Tombstone guard removed: T-SYS-108 may still pass (S1). Weak.
2. Mandatory override removed in `ChannelSelection`: T-SYS-102 passes when the API refuses the opt-out (B2). Weak.
3. Retry cap 5 changed to 4 or 6: T-SYS-106 asserts attempts 1..4 PENDING, 5 FAILED, 5 gateway calls. Fails. Good.
4. Guard timeout removed: T-SYS-107 fails (no attempt recorded). Good.
5. Raw address in delivery log or in #44: T-SYS-101 `contains("*")`, `doesNotContain(email)`, T-SYS-106 `doesNotContain("@")`. Fails. Good.
6. BC-15 becomes an ack participant: T-SYS-108/109 and the existing AccountDeletion tests (`containsExactlyInAnyOrder` on 7 contexts, `size()==6` await). Fails. Good.
7. Purge skips the pending request mail (B2 fix reverted): T-SYS-109 asserts 1 request delivery still PENDING and later DELIVERED. Fails. Good (this is the test that currently exposes B1).
8. E-mail sent to an unverified address: no system test fails (S5).

## 5. Saga

T-SYS-108 and T-SYS-109 assert six acks while IAM waits for the grace, then `containsExactlyInAnyOrderElementsOf(SEVEN)` (no BC-15 context, no eighth ack) and `process COMPLETED`; the existing AccountDeletionFanOut and Compensation tests assert the same seven with the real BC-15 now in the host (they pass in the system run: 60 of 61 green). Correct. B1 is a delivery race inside BC-15, it does not affect the ack set.

## 6. application.yml pool and Hikari comments

Checked `RoundLimiter` and the configuration. pool 36, `reserve = max(2, 36/3) = 12`, rounds pinned at 10 by `jobsite.messaging.max-concurrent-rounds` (bound in `MessagingProperties`), `2*10 + 12 = 32 <= 36`, so no WARN; 36 - 20 = 16 for HTTP plus workers, 4 spare. The comment's "HTTP keeps >= 11 worst case (was 10)" is arithmetically right for 36 - 20 - 5 and for 30 - 20 before. Nothing overrides the pool in `application-it`, `-local` or `-docker`. Caveats (no change required): the reserve is a sizing formula, not an enforced partition; the worst case ignores the one connection each of the seven daemon workers holds (already true before BC-15, so the delta statement stays right); the send handler holding a connection during the gateway call is the accepted deferral P3-BC15-DEFER-SEND-TX. Also `notification.delivery.poll` PT2S in production vs 50 ms in `it`. Comments match configuration.

## 7. Smoke scripts

- Numbering: 94 notification (new), 95 activity-tracking, 96 back-office, 97 matching, 98 application-tracking, 99 job-discovery. No duplicate; the order is lexicographic and carries no dependency, so 94 before 95 is fine. 00-flyway adds `back_office notification` to the schema loop in both commits.
- 94: fresh employer, seeker, taxonomy codes (`SN<n>`) per run, so repeatable on a persistent database; each run adds a taxonomy release like the other scripts; waits are `wait_for` loops with a 60 s limit; privacy check greps the app log for the run's own addresses only. The unverified-email `psql` update mirrors the fixture and is commented. Passwords are the dev-only `Smoke-Pass1`, stub-auth headers only, no secrets. Mark-all-read, owner-only 404/403/401, delivery log masked, no raw address. Correct. It was not executed in this audit (needs the compose stack).
- 96: staff-only 401/403, approval with ACCEPTED, `payload::jsonb->>'settingKey'` and `'newValue'` match the record `SystemSettingChanged(settingKey, newValue, changedBy)`, #38 reason null, restore, PUT on audit entry 405. Correct. Gaps: no `trap` restore and `cur + 1` overflow (N5). Not executed in this audit.

## 8. Secrets

- `jobsite.notification.unsubscribe.hmac-secret` is `${JOBSITE_NOTIFICATION_HMAC_SECRET:}` (blank default); `notificationUnsubscribeTokens` throws outside the local, docker and it profiles and uses a random UUID pair per start inside them. No secret committed in `application*.yml`, `docker-compose.yml`, tests or smoke. Docker-compose does not set the variable, so unsubscribe links die on a restart there (documented in the yml comment).
- Pre-existing and out of scope: `dev-only-document-hmac-secret-change-me` for BC-03 in compose, `application-it.yml` and `-local.yml` (dev profiles only).

## 9. Other checks against the brief

- Sleeps: none in the new files (all waits are Awaitility `await(...)` with `until`/`untilAsserted`).
- Unique fixtures: every test creates its own employer, seeker, posting, partner (UUID tags); queries filter by own id. The `LIKE '%key%'` counts in T-SYS-97 use before/after deltas. No absolute accumulating counts except as noted in S6.
- Not order dependent except the clock (S7a). `T-SYS-109` ran first in the failing run and `T-SYS-108` is independent of it.
- Decisions: P3-BC14-PII (#38 reason null) checked in T-SYS-93, 95, 97 against the real audit id, with a non-null input note in T-SYS-95/97 (meaningful). Six mandatory types: flagged list asserted exactly at `:174`; delivery proof, see B2. P07 tombstone: S1. B2 purge keeps the pending request mail: T-SYS-109, good, blocked only by B1.
