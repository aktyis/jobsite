# Code review: G-W1 follow-up (BC-02 4fa7aa9, BC-01 d1dc111)

| Field | Value |
|---|---|
| Target | `git diff 69a51ea 636f8f6 -- src/` |
| Against | questions.md §P (G-W1-BC02-RETIRED, -REPLACEDBY, G-W1-BC01-REENROLL), §Q G-W1-ERRATA; BC-02 INV-04, AC-20/21, U21/U22, I14; BC-01 INV-22, AC-43/44, A39/A40, I14; earlier reviews BC-01.code.md (S5, CR-B1..B3), BC-02.code.md |
| Method | The reviewer had no shell, so `git diff` could not be run. It read the current tree (HEAD) file by file: every path that reaches the changed rules, plus the locked tests RetiredItemFinalAcceptanceTest, RetiredItemRestIT, MfaReEnrollmentAcceptanceTest and MfaReEnrollmentIT. |
| Gates | The reviewer did not run any gate and claims none. |

## BC-02: RETIRED is final

These paths were checked:

- **Aggregate.** `CatalogItem.canChange()` (CatalogItem.java:56-60) guards `rename` (:63-72) and `Skill.changeSynonyms` (Skill.java:114-123). `retire` refuses a RETIRED item (:80-82). `ReferenceList.canRename` / `canChange` / `changeItem` / `renameItem` / `retireItem` (ReferenceList.java:96-155) refuse a non-ACTIVE item. The `ReferenceItem` mutators are package-private (ReferenceItem.java:67-80), so nothing outside the aggregate can bypass the guard. Occupation and TrainingProgram have no other public mutators.
- **Direct commands.** `ChangeProposer.rename` / `changeSynonyms` / `changeReferenceItem` call `publishedChangeable` (ChangeProposer.java:350-373). It asks the published aggregate, so the rule lives in the domain and is not duplicated in a service. `retire` checks RETIRED before the draft conflict (:284-286).
- **CSV.** For skill rows (CsvImportPlanner.java:163-170) and reference rows (:280-285, which cover label, order and attributes), the planner checks the aggregate before splitting into rename and change. Occupation and training rows go through `proposer.rename` and so through `publishedChangeable`. The `status` and `replaced_by` columns are ignored, so a CSV cannot un-retire or retire an item.
- **Publish.** `ReleaseApplier` applies every proposal through the aggregate methods (ReleaseApplier.java:122-137, 141-210), so a stale draft hits the same guard. `checkReplacements` calls `ReplacementSpecification`, which rejects any non-null replacement for `REFERENCE_ITEM` (ReplacementSpecification.java:21-24). Legacy reference-item drafts that carry `replacedBy` are therefore blocked at publish too.
- **Codes.** `itemAlreadyRetired` is `INVALID_STATE`, which gives 409 (TaxonomyErrors.java:94-96). `replacementInvalid` is in `PROPOSE_422` (TaxonomyResponses.java:12-18). A blank `replacedBy` on a reference-item retire counts as absent (ChangeProposer.java:291), which matches U22.

No path is left open.

## BC-01: re-enrollment proof (security-critical)

The new flow is `EnrollMfaHandler.handle` / `proveCurrentFactor` (EnrollMfaHandler.java:38-77).

- **No skip.** When `mfaEnabled()` is true, every failure returns before `beginTotpEnrollment` (:43-49). No pending secret is created, and the confirmed factor stays active in the Local adapter (LocalExternalIdentityProvider.java:184-197 writes only `totp_pending_enc`).
- **First enrollment.** It runs without a code only when `mfaEnabled` is false. The flag is set only by Confirm and CompleteFirstLogin, and nothing clears it.
- **Lock before code.** `isLocked` is checked before the blank check and before `verifyTotp` (:55-57). A locked account answers 423 whatever the code, so there is no oracle.
- **Replay.** The Local adapter's `verifyTotp` accepts a step only through a conditional `totp_last_step < :step` UPDATE (LocalExternalIdentityProvider.java:242-250). A replay fails, and the handler counts it as a wrong code.
- **Counting.** Counting reuses `LoginFailures.count`, the REQUIRES_NEW unit with `lockById` FOR UPDATE (LoginFailures.java:50-94). The outer unit only reads the account with a non-locking `findById` and saves nothing, so arch N-10 holds and nothing stale is written. CR-B1..B3 are not regressed.
- **Outage.** An `UNAVAILABLE` result maps to `PROVIDER_UNAVAILABLE` before counting (:65-67). It is never counted.
- **Admin recovery and first-login handlers.** Unchanged.

### The builder's two choices

- **(a) A valid code does not reset the failure count: safe.** This is the conservative option. It never helps an attacker. The only cost is that a legitimate user who mistyped a few times stays closer to the lock until a successful login. The locked tests allow either behaviour.
- **(b) A blank code counts as missing and is not counted: safe.**
  - It does not let anyone skip the code. A blank code returns `MFA_CODE_INVALID` before `beginTotpEnrollment`.
  - It does not allow probing without counting. A blank code never reaches `verifyTotp`, so it reveals nothing about the secret and does not touch the replay step.
  - The only facts it exposes (MFA enabled, account locked) concern the caller's own account, and the caller already knows them.
  - A whitespace-padded code such as `" 123456"` is not blank, so it goes to `verifyTotp` and counts if it is wrong. There is no bypass through trimming.

## BLOCKING

None.

## SHOULD

- **S1. The Keycloak adapter breaks INV-BC01-22.**
  - KeycloakExternalIdentityProvider.java:278-289: `verifyTotp` has no last-step replay guard, so in Keycloak mode a replayed code proves the factor.
  - KeycloakExternalIdentityProvider.java:249-258: `beginTotpEnrollment` overwrites the active secret and sets confirmed=`false`. The confirmed factor is therefore gone as soon as a proven re-enrollment starts, not when the new one is confirmed.
  - The stub profiles are not affected, and Keycloak is Phase 4 (P3-BC01-KC). INV-22 explicitly names the port's replay guard, so add both points to P3-BC01-KC so they are not lost. This was not regressed by d1dc111, since the old S5 already listed these lines.
- **S2. The lock gate is check-then-act (EnrollMfaHandler.java:55-74).** N parallel wrong codes all pass `isLocked` before any count commits. That gives roughly N guesses per lock window instead of the threshold. Every failure is still counted, so CR-B2 holds, but the gate is not atomic. `VerifyMfaCodeHandler.java:58-73` has the same pattern, so this is not a regression. Carry it as a cross-cutting hardening item: either take the `lockById` lock and check `isLocked` inside the same unit before `verifyTotp`, or rate-limit per account.

## NIT

- **N1.** EnrollMfaHandler.java:58-60 against VerifyMfaCodeHandler.java:62-73: at login a blank MFA code is counted, while at re-enrollment it is not. Both choices are safe, but the inconsistency should be noted in the handler Javadoc or in INV-07.
- **N2.** EnrollMfaHandler.java:49: if `beginTotpEnrollment` fails with an outage after a successful proof, the code's step is already consumed. If the user retries within the same 30 s window, the retry is a replay and is counted. This is rare, but the user could be told to wait for the next code.
- **N3.** TaxonomyResponses.java:31: publish maps `TAXONOMY_ITEM_ALREADY_RETIRED` to 422, but the §10 publish row does not list that code among the re-check codes. It is reachable only through a stale or legacy draft. Add it to the package at the next Vault sync.
- **N4.** ChangeProposer.java:287-295: a reference-item retire that is already in the draft and has a `replacedBy` returns 409 `CHANGE_CONFLICT` instead of 422. That is acceptable, because the conflict check comes first by design.

## Verdict

**APPROVE.** Both G-W1 rules are enforced in the aggregate and on every path. Re-enrollment cannot proceed without a valid, unreplayed current code in the active (stub) adapter. Choices (a) and (b) are both safe. Route S1 to P3-BC01-KC and S2 to the hardening list.
