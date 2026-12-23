# G-W1 follow-up: test audit (BC-01 identity-access, BC-02 taxonomy, before re-lock)

| Field | Value |
|---|---|
| Auditor | test-auditor (fresh context), 2026-12-08 |
| Scope | Uncommitted changes vs HEAD (3dcc391) under `tests/modules/identity-access/**`, `tests/modules/taxonomy/**`, `build/trace/BC-01.md`, `build/trace/BC-02.md` |
| Against | `build/questions.md` §P (G-W1-BC02-RETIRED, G-W1-BC02-REPLACEDBY, G-W1-BC01-REENROLL, G-W1-BC01-I08-I11), §Q G-W1-ERRATA; `Vault/Handover_Packages/BC-01-identity-access.md` and `BC-02-taxonomy.md` (2026-12-08 revision logs, INV/AC/§10/§12/§13); `build/reviews/BC-01.code.md` (S3, S7c) |
| Gates | `scripts/gate.sh red BC-02` → `GATE red FAIL exit=1`; `scripts/gate.sh red BC-01` → `GATE red FAIL exit=1` (logs `build/gates/BC-02.red.log`, `build/gates/BC-01.red.log`). Both FAIL only because the previously locked tests still pass (expected for a follow-up on an implemented module); details in §3. |
| **Verdict** | **APPROVE** (0 BLOCKING, 2 SHOULD, 5 NIT). S-1 and S-2 are cheap; fix them before `gate.sh lock` if the loop budget allows. |

## 1. Changed existing (locked) assertions: weakening check

| Test | Change | Required by | Weakened? |
|---|---|---|---|
| ReferenceListMutationTest.renameAndRetireReferenceItems | retire `EDUCATION_LEVEL:DIPLOMA` with `replacedBy` `"BACHELOR"` → `null`; javadoc updated | G-W1-BC02-REPLACEDBY (the old "accepted and ignored" now must fail) | No. Every other assertion is unchanged. The removed behaviour is now inverted and covered by RetiredItemFinalAcceptanceTest.referenceRetireRejectsReplacedBy and RetiredItemRestIT. `unknownReferenceReplacement` is unchanged and still valid. |
| StaffAndMfaAcceptanceTest, MfaChallengeTokenMutationTest, ProviderOutageMutationTest, TokenAndAccessLogMutationTest | `new EnrollMfaCommand(self)` → `new EnrollMfaCommand(self, null)` | G-W1-BC01-REENROLL (new record shape; all four are first enrollments, where §10 ignores `currentCode`) | No. Only the constructor arity changed. |
| AccessLogIT.permissionDenied (I08) | adds a PERMISSION_DENIED / FAILURE row assertion for the ADMIN refused with COMMON_MFA_REQUIRED (delta count per source IP) | G-W1-BC01-I08-I11 | No, it is stronger. But see S-1: it does not check `detail_code`. |
| KeycloakIdentityProviderContractIT (I11) | sets `jobsite.identity-access.mfa-secret` | G-W1-BC01-I08-I11, code review S7c | No. Config only, which is what S7c asked for. |
| FakeExternalIdentityProvider | opt-in replay guard (off by default; enabling it clears state), counters `totpEnrollmentsBegun`, `isTotpConfirmed` | supports A39 | No. When the guard is off, behaviour is unchanged (see §4). |

No weakening found.

## 2. Coverage against the packages

**BC-02**
- AC-BC02-20 / INV-04: direct rename of a RETIRED skill, occupation and training program, plus skill synonym change; reference rename, reorder (order 9) and GOVERNORATE attribute change (valid region, so only the retired check is left to fail). Each fails `TAXONOMY_ITEM_ALREADY_RETIRED`, and "nothing proposed" is shown by `TAXONOMY_CHANGE_SET_EMPTY` plus unchanged reads. CSV: skill rename row, skill synonyms row (a valid S10 row in the same file is not proposed either) and reference label / order rows. Each gives `TAXONOMY_CSV_INVALID` with row error `{code}:TAXONOMY_ITEM_ALREADY_RETIRED`. This covers U21's scenario at acceptance level too.
- AC-BC02-21: `MASTER` (ACTIVE, same list), `EDUCATION_LEVEL:MASTER` and `UNKNOWN` each fail `TAXONOMY_REPLACEMENT_INVALID` and propose nothing. `null` and blank `" "` succeed and publish as RETIRED. This matches U22.
- T-BC02-I14: 409 ×3 (renames, synonym-changes, reference-item-changes) and 422 for the reference retire with `replacedBy`. Problem+json `code` and a UUID `correlationId` are checked, and the OPEN change set holds 0 proposals; a retire without `replacedBy` returns 201. All match §12 and §13.

**BC-01**
- A39 / AC-43 / INV-22: no code → `MFA_CODE_INVALID`, not counted, no pending secret. Wrong code → `MFA_CODE_INVALID`, `MFA_FAILED` logged, factor still confirmed, no pending secret. Valid code → view, one pending secret, old factor still active. Replay → `MFA_CODE_INVALID`, nothing created. Then a single #43, and LogIn → `ACCOUNT_LOCKED`. Lockout counting is pinned exactly by `missingCodeNotCountedWrongCodeCounted`: 6 missing + 4 wrong codes leave the account open, the 5th wrong code returns `ACCOUNT_LOCKED` (§10 "locked by this attempt") with one #43. Also covered: the factor still verifies after a refusal; a first enrollment needs no code and ignores a given one without `MFA_FAILED`; a LOCKED account → `ACCOUNT_LOCKED`; an outage → `PROVIDER_UNAVAILABLE`, not counted (§10).
- A40 / AC-44: reusing ProviderOutageMutationTest is acceptable. Its 5 outages followed by 4 real failures without a lock, then a successful login / MFA verify, prove at least what A40's 6 outages prove.
- I14: 400 ×2 (no body, wrong) with problem+json `code`, 201 with otpauthUri and secret, replay → 400, `MFA_FAILED` row, and the old secret still verifies a later login. Outage: 503 ×5 on `/sessions` and `/sessions/mfa-verifications`, no LOGIN_FAILED / MFA_FAILED / ACCOUNT_LOCKED rows, ACTIVE, 4 wrong passwords later still not locked.

## 3. Red for the right reason

- **BC-02** (`red: 255 tests, 7 failures, 0 errors, 248 passing`): the 7 failures are exactly the trace's expected red (RetiredItemFinalAcceptanceTest ×5, RetiredItemRestIT ×2). Every one fails on `Success` / `201` where the new code or status is expected. `referenceRetireWithoutReplacedBy` and the changed ReferenceListMutationTest pass. Right reason.
- **BC-01**: acceptance is compile-red with 6 javac errors, all `constructor EnrollMfaCommand … cannot be applied` (found `Actor,<null>`). No other symbol is missing. Integration: 53 tests, 1 failure (`MfaReEnrollmentIT.reEnrollmentNeedsCurrentCode`: 201 instead of 400 on the no-body request, so `currentCode` is ignored), 52 pass, including the strengthened I08 and the AC-44 IT. Right reason.
- Extra check (scratch copy outside the repo, deleted afterwards): I added only the 2-arg `EnrollMfaCommand` record component, with the handler unchanged, and ran the BC-01 acceptance suite. Result: 139 tests, 134 pass (every older test, including the four edited ones, plus `firstEnrollmentNeedsNoCode`), and the 5 other A39 tests fail on `Success(MfaEnrollmentView)` where `MFA_CODE_INVALID` / `ACCOUNT_LOCKED` is expected. So once the seam exists, the acceptance red is behavioural and for the right reason.

## 4. Test-support changes do not disturb locked tests

- Fake: the replay guard defaults to off, and the counters only record. All older acceptance tests pass with the changed fake (scratch run above).
- `OutageSwitchExternalIdentityProvider` `@Primary` (stub mode only, delegates unchanged while up): the full BC-01 IT suite runs with it (52/53 green, 1 expected red), so there is no bean ambiguity and no behaviour change. MfaReEnrollmentIT switches it back up in `finally` and in `@AfterEach`.
- I11: I ran `./gradlew :tests-identity-access-integration:keycloakTest --rerun`: 7 tests, 2 failed (`totpEnrollment` confirm, `issueTokens` PROVIDER_UNAVAILABLE). These are the 2 known failures carried under P3-BC01-KC (custom TOTP attributes vs the default user profile; token exchange not enabled), so the change did not cause them. The "mfa-secret is not set" fallback WARN no longer appears in the log, so the property takes effect. The trace says "not run"; update it with this result.

## 5. Is "CSV reorder-only row of a RETIRED item rejected" a fair reading of AC-20?

Yes. AC-BC02-20 says a RETIRED item cannot "be reordered … (directly or by CSV import)". In this module a reference CSV row with a new `order` is a real change (CsvRowRulesMutationTest T4: "a new label or a new order proposes"), and G-W1-ERRATA extends the rule to attribute changes and "the matching CSV row error". Only the revision-log bullet and the §10 `ImportTaxonomyCsv` error text name just rename and synonym rows; that is a package wording gap, not a test problem (N-5).

## Findings

### BLOCKING
None.

### SHOULD
- **S-1 (I08 detail code)** AccessLogIT.permissionDenied: the new admin-row assertion checks event type, IP and outcome, but not `detail_code = 'COMMON_MFA_REQUIRED'`. The code review asked for exactly that (BC-01.code.md:73), and Q-BC01-P04 says detail = the error code. As written, a row logged with the wrong detail (for example `COMMON_FORBIDDEN`) would pass. Add `detail_code` to the final SELECT and assert it.
- **S-2 (replay counting not isolated)** MfaReEnrollmentAcceptanceTest.reEnrollmentNeedsCurrentCode deliberately leaves open whether a valid code resets the failure count (trace interpretation 1). Under a "no reset" implementation, a mutant that does not count replays still locks on the 4th extra wrong code, so it survives. No other test pins "a replayed code counts toward lockout" (package revision log, INV-22). Add a small case that works under both readings: valid code once, then 5 replays, and the 5th returns `ACCOUNT_LOCKED` with one #43.

### NIT
- **N-1** AccessLogIT picks the source IP with `ThreadLocalRandom` (192.0.2.100–249). The before/after delta already isolates the row, so a fixed unused IP would keep the test deterministic.
- **N-2** MfaReEnrollmentIT checks `MFA_FAILED` with `>= 1`. It could assert `== 2` (wrong + replay; the missing-body request does not log). The acceptance test does not assert that a replay logs `MFA_FAILED` either.
- **N-3** In red, `retiredReferenceItemsAreFinal` and `retiredItemChangesAre409` stop at their first assertion, so the reorder / attribute / synonym parts have not been seen failing on their own. This is acceptable because they are the same guard, but the builder's green run is their first real check.
- **N-4** A CSV attribute change (GOVERNORATE `region` column) on a RETIRED item is not covered. AC-20 "directly or by CSV" arguably includes it. Optional.
- **N-5** Package wording: the BC-02 §10 `ImportTaxonomyCsv` row-error text and the revision log name only rename and synonym rows, while AC-20 also covers reorder (and, per G-W1-ERRATA, attribute change) by CSV. Have the architect align §10 at the next Vault sync. No test change.

## Trace

Both trace sections match the code and the gate results: every named method exists, the BC-02 "FAIL ×4 / FAIL / PASS / FAIL ×2" statuses equal the 7 observed failures, and BC-01 shows 53 IT tests with 1 expected red plus the compile-missing seam. Only fix needed: the I11 status (§4).
