# Phase 5 scope: (A) IdentityAdministration split, (B) employer ban/deactivate member loop

Status: scoping only (architect, read-only). Evidence is from `main` at commit deed91b; paths are relative to `jobsite/`.
Locked roots are the ones in `build/locks/tests.lock`: tests/modules/<all 15 modules>, tests/kernel, tests/architecture. `tests/system` has no lock root yet (RUNBOOK section 9 backlog), but treat it as frozen.

## Summary

- A is mechanical but wide: 5 production files plus 1 new interface, 14 locked test files in 4 modules (BC-01, BC-04, BC-05, BC-14). No assertion changes, only type or name changes. `tests/system` and `tests/architecture` need no edit.
- B can be done with no edit to any existing locked test. No locked test asserts "the chain stops after the first REJECTED member". Only new test files are needed, plus a re-lock of BC-14.
- Recommended B: "continue and report" (B1), reusing `AdminFollowUp` and `AdminFollowUpRetrier` for every UNAVAILABLE member. Member-lookup failure is the only part that needs a schema change, so it is a separable sub-slice (B1b).
- A and B should be two separate builder passes (A first). They touch different code, and A needs a large locked-test unlock that B does not.

---

## Part A: split BC-01 IdentityProvider

Today `IdentityProvider` (src/modules/identity-access/contracts/src/main/java/org/jobsite/identityaccess/contracts/api/IdentityProvider.java) has 11 methods.
- Provisioning (BC-04, BC-05): `createUserAccount`, `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole`.
- Admin (BC-14): `triggerPasswordReset`, `unlockAccount`, `disableUserAccount`, `enableUserAccount`, `assignRole`, `revokeRole`, `recentAccessHistory`.

`assignRole` and `revokeRole` have no production caller outside tests. They are admin methods, so they move to `IdentityAdministration`.

R26 (tests/architecture/.../rules/JobSiteRules.java:973-1006) lets a `@StaffOnly` type be used only by module `back-office`, the owning module, and the host. `@StaffOnly` is `kernel buildingblocks.contracts.StaffOnly`, used the same way in employer/job-seeker-profile/matching/partner-integration contracts. R26 does not need to change.

### A.1 Production files (6)

1. NEW `src/modules/identity-access/contracts/.../contracts/api/IdentityAdministration.java`. `@StaffOnly` interface with the 7 admin methods, the same signatures, and the javadoc moved from `IdentityProvider`.
2. `.../contracts/api/IdentityProvider.java`. Remove the 7 admin methods and the unused imports (`List`). Fix the class javadoc ("used by BC-04, BC-05 and BC-14" becomes "BC-04, BC-05"). The `AccessLogEntryView` import goes.
3. `src/modules/identity-access/application/.../application/IdentityProviderService.java`. Keep the 4 provisioning methods. Move the 7 admin methods into a new package-private `IdentityAdministrationService` (new file, 7th file). The alternative is one class implementing both interfaces, but then the module wiring is less clear.
4. `.../application/IdentityAccessApplicationModule.java:118-121`. Add the factory `public static IdentityAdministration identityAdministration(CommandBus, QueryBus)`.
5. `src/modules/identity-access/infrastructure/.../config/IdentityAccessModuleConfiguration.java:201-204`. Add a `@Bean IdentityAdministration identityAdministration(CommandBus, QueryBus)` next to the `identityProvider` bean.
6. `src/modules/back-office/infrastructure/.../adapter/IdentityAdminPortAdapter.java:16-18`. Use `ObjectProvider<IdentityAdministration>` instead of `ObjectProvider<IdentityProvider>`, and change the 5 call sites (lines 27-52). `IdentityAdminPort` (the BC-14 domain port) is unchanged, so the BC-14 acceptance fakes are not affected.

BC-04 `IdentityProviderAdapter` and BC-05 `IdentityProvisioningAdapter` use only provisioning methods, so they need no change. The cv-job-analysis `InfraTestApplication.java:40` only mocks `IdentityProvider`, so it needs no change.

Docs (package text, not code):
- BC-01 package: sections 5 (line 145), 9.3 (line 373), the context map (line 109), and the revision log.
- BC-14 package: lines 91 and 298.
- Foundations: the dependency rows at lines 258, 259 and 268.
- RUNBOOK line 156.
- Add one line for R26.

### A.2 Locked tests

All of these fail to compile after the split. Each edit is a type or name change only.

BC-01, tests/modules/identity-access (9 files: harness, 6 acceptance callers, 2 integration):
- `acceptance/.../support/IdentityHarness.java:121`. Add `public final IdentityAdministration identityAdministration = IdentityAccessApplicationModule.identityAdministration(bus, bus);` and keep `identityProvider`.
- Callers of admin methods change `iam.identityProvider.X` to `iam.identityAdministration.X`:
  - `AdminRecoveryAcceptanceTest.java` (19 call sites)
  - `RolesAcceptanceTest.java` (7, lines 50-101)
  - `MfaChallengeTokenMutationTest.java` (3)
  - `NoSecretsAcceptanceTest.java` (2)
  - `TokenAndAccessLogMutationTest.java` (2)
  - `RefineRequestMutationTest.java` (1)
- `integration/.../support/IdentityAccessItSupport.java:53`. Add `@Autowired protected IdentityAdministration identityAdministration;`.
- `integration/.../RestEndpointsIT.java:118`. Change `identityProvider.disableUserAccount` to `identityAdministration.disableUserAccount`.

Fakes pinned to the interface (they carry `@Override` on the admin methods, so they stop compiling):
- BC-05: `tests/modules/employer/integration/.../support/FakeIdentityProvider.java:76-109`. Delete the 7 admin methods. `calls()` and `reset()` stay.
- BC-04: `tests/modules/job-seeker-profile/integration/.../support/StubIdentityProvider.java:58-92`. Delete the 7 admin methods.
- Check that no test in those two modules asserts the recorded admin calls (not found by grep, but the builder must confirm).

BC-14, tests/modules/back-office/integration:
- `support/UpstreamFakesConfiguration.java:51-53`. Change the bean to `IdentityAdministration fakeIdentityAdministration(...)` returning `o.create(IdentityAdministration.class)`.
- `AuditRestIT.java:134`. Change `IdentityProvider.class` to `IdentityAdministration.class`.
- `FollowUpIT.java:70, 116, 137, 153, 186`. Same change (import too).

Not affected:
- tests/architecture: no edit. R26 and its fixtures use their own classes.
- tests/kernel: no edit.
- tests/system: `SystemTest.java:158` and `BackOfficeSystemTest.java:529` and `NotificationFixtures.java:251` use only `createUserAccount`. No edit.
- BC-14 acceptance (`FakeIdentityAdminPort`): no edit.

Total A unlock list: 14 existing locked files (9 + 2 + 3).
- identity-access: `IdentityHarness`, `AdminRecoveryAcceptanceTest`, `RolesAcceptanceTest`, `MfaChallengeTokenMutationTest`, `NoSecretsAcceptanceTest`, `TokenAndAccessLogMutationTest`, `RefineRequestMutationTest`, `IdentityAccessItSupport`, `RestEndpointsIT`
- employer: `FakeIdentityProvider`
- job-seeker-profile: `StubIdentityProvider`
- back-office: `UpstreamFakesConfiguration`, `AuditRestIT`, `FollowUpIT`

Four modules are re-locked: BC-01, BC-04, BC-05, BC-14.

### A.3 Risk and size
- Risk: low. It is a pure interface move. Watch for the second Spring bean of the same implementation: use two bean methods, not component scan. Unit and mutation gates on BC-01 must stay at or above the current 84% (the lowest module).
- Size: 6 production files plus 1 new, 14 locked test files, about 6 doc places. About 4-5 hours with gates. BC-01, BC-04, BC-05 and BC-14 need the full gate plus the BC-01 and BC-14 mutation gates.

---

## Part B: employer ban/deactivate member loop (P3-BC14-DEFER-MEMBERS)

### B.0 Facts in real code
- Loop: `src/modules/back-office/application/.../command/AccountCommands.java:161-190` (`employerWithMembers`).
  - Line 161: `if (!run.accepted()) return;` after the owner step.
  - Lines 164-177: a failed `memberAccounts` is only logged (`MEMBER_LOOKUP_FAILED`, WARN) and the handler returns.
  - Lines 179-189: the loop calls `disable` or `enable` for each member.
- Why it stops: `Run.step` (`Run.java:46-53`) returns null once the last step was REJECTED. `AdminActionExecutor.record` marks the outcome REJECTED for any owner failure, including UNAVAILABLE (`AdminActionExecutor.java:73-123`). So after an unavailable member, the rest are not tried and not stored. Only the failed member gets a follow-up (only when the error kind is UNAVAILABLE and `step.followUpTarget() != null`, lines 99-114).
- `AdminFollowUp` has a unique key `(correlation_id, action, target_user_account_id)` (V5__admin_follow_up.sql). `target_user_account_id` is NOT NULL. The retrier (`AdminFollowUpRetrier`) and `RetryAdminFollowUpHandler` already do: claim a row, call IAM disable or enable with the stored admin id, audit the retry with the same correlation id, retry every 5 minutes, give up after 24 hours. This can be reused as it is for every member step.
- Second ban: `Employer.endActivity` (src/modules/employer/domain/.../Employer.java:176-190) returns `EMPLOYER_INVALID_TRANSITION` when the status is not ACTIVE. That rule is pinned by locked BC-05 test `AdminActionsAcceptanceTest.java:63` (AC-BC05-25) and by the system test (see B.2).
- IAM disable already succeeds on a DISABLED account (`DisableUserAccountHandler.java:36-47`). It rejects with `invalidTransition` for accounts that are neither ACTIVE nor LOCKED (for example a PENDING_ACTIVATION account).
- Reinstate uses the same loop (`enable` path), so any change of the loop also changes reinstate in the same way.

### B.1 Locked tests that pin the current behaviour (evidence)
No locked test asserts "the chain stops after the first REJECTED member".
- `AccountAdministrationAcceptanceTest.java:298` `rejectedBanStopsTheChain` (T-BC14-A31): this is the BC-05 owner step rejected (`EMPLOYER_INVALID_TRANSITION`). It asserts one REJECTED entry, `memberAccounts` count 0, and no IAM call. Unchanged by B1, since the owner step still stops the chain.
- `:182` `banDisablesEveryMember` (T-BC14-A08): pins the call sequence `employers.ban, employers.memberAccounts, identity.disableUserAccount x2` (lines 186-191). This blocks "look up the members before the ban" (option B3).
- `:318-340` `failedIamStepIsReportedAndRepeatable` (A32): R is the last member, so continuing changes nothing here. It also relies on a repeat ban being accepted, which the fake allows.
- `:362-377` `businessRejectionOfAMemberIsReported` (A32): O (the first member) is rejected, but it asserts only `steps().get(1)`. It does not assert that R is skipped. Continuing the loop passes.
- `FollowUpRetryAcceptanceTest.java:120` `businessRejectionIsNotStored` (A39): a NOT_FOUND rejection of R stores no follow-up. This pins "REJECTED but not UNAVAILABLE gets no follow-up".
- `FollowUpRetryAcceptanceTest.java:84` `failedIamStepIsStoredOnce`: R unavailable and last, exactly one follow-up.
- `AuditRestIT.java:124` (I03): one member, UNAVAILABLE, 200 with the step REJECTED.
- `BackOfficeSystemTest.java:261-301` (T-SYS-96): the ban of an employer with 2 members gives 3 ACCEPTED steps. A second ban gives 409 and a REJECTED BAN_EMPLOYER entry. This blocks option B2 (idempotent BC-05).
- `PrivacyAcceptanceTest.java:110`, `AdminAccessAcceptanceTest.java:142-156`: ban is only called, no member behaviour asserted.

### B.2 Design options

B1 (recommended): continue the loop, per-member independent steps, reuse follow-ups.
- Each member step runs even if an earlier member step was REJECTED.
  - UNAVAILABLE: audited REJECTED with the owner code, and one `AdminFollowUp` row per member (the existing mechanism). The retrier disables the member later.
  - Other REJECTED (NOT_FOUND, INVALID_TRANSITION): audited REJECTED with the code and shown in the step list. No follow-up, because a retry cannot fix it (and A39 pins this).
  - The command stays a Success, with the per-member outcomes in `CompositeAdminActionResult.steps` (HTTP 200, as in AuditRestIT I03).
- Audit reading: the BAN_EMPLOYER entry, then one DISABLE_USER_ACCOUNT entry per member with ACCEPTED or REJECTED plus code, all with one correlation id. A retry later adds one more entry with the same correlation id and the original admin. #38 is published per entry as today.
- Reuse: yes, without change for the member steps. The only addition is a way for `Run` to run a step without the "previous step rejected" guard.
- Option B1b (separable): member-lookup failure. The lookup fails before any member step exists, so there is no row to retry. Needs an employer-level follow-up: a V6 migration (make `target_user_account_id` nullable and add `employer_id`, adapt `uq_follow_up`), `AdminFollowUp` record and `JdbcAdminFollowUpRepository`, a new follow-up kind handled in `RetryAdminFollowUpHandler` (lookup again, then run the member steps, each member with its own follow-up row on UNAVAILABLE), `AdminFollowUpResponse` and the list endpoint, and a new `AdminAction` value for the kind (check the audit column length and the API enum). The locked fake `InMemoryAdminFollowUpRepository.java:26-31` calls `f.targetUserAccountId().equals(...)` and would throw a NullPointerException on such a row, so one locked file needs a null-safe edit if acceptance tests are to cover B1b.
  Without B1b, the gap "lookup fails, remaining members keep login, nothing to retry and the admin cannot repeat the ban" stays open. Cheaper stop-gap, no schema: audit the failed lookup and return it in the result so the admin sees it, but that still cannot fix the login.
- Trade-offs: simple, no change to the package contract of the owner chain, no BC-05 change. Cost: with IAM fully down each member call fails (N timeouts inside one HTTP request). An optional refinement (after the first UNAVAILABLE, only store follow-ups for the remaining members and do not call IAM) needs a new executor method and leaves those members unaudited until the retry.
- Residual risks: a member whose account is PENDING_ACTIVATION is rejected by BC-01 (not retried) and can still activate and log in later. A member added after the ban is not covered. Both need a BC-01 or BC-05 decision and are outside this change.

B2: idempotent repeat of the whole action (BC-05 treats ban of a BANNED employer as success).
- Changes BC-05 (`Employer.endActivity`, no event on the repeat). Conflicts with locked `AdminActionsAcceptanceTest.java:63` (AC-BC05-25) and `BackOfficeSystemTest.java:295-301` (second ban 409). The admin repeat would write a second ACCEPTED BAN_EMPLOYER audit entry, which reads misleadingly. It does not fix the unavailable-IAM case without the admin noticing and repeating. Not recommended.
- A BC-14-only variant (treat `EMPLOYER_INVALID_TRANSITION` as "continue with the members") cannot tell "already banned" from "deactivated" and breaks A31.

B3: look up the members before the owner step and fail the whole command if the lookup fails.
- Nothing half-done on lookup failure, the admin simply repeats. But it breaks locked A08 (call order, `AccountAdministrationAcceptanceTest.java:186-191`) and A31 (`memberAccounts` count 0, line 310). Needs unlock edits of those two tests. Does not address the rejected or unavailable member step.

B4: a separate explicit "repair members" admin command/endpoint.
- New REST surface, OpenAPI, ACs, package section, role checks, tests. Largest. Not recommended for this change.

Recommendation: B1 first (core), B1b as a second slice if the human wants the lookup case closed. If the human accepts B1 only, the lookup failure remains a logged-only gap and must be written into the RUNBOOK.

### B.3 Production files for B1 (core)
1. `src/modules/back-office/application/.../command/Run.java:46-53`. Add `stepIndependent(Step<T>)` (runs without the `rejected()` guard, adds the result to `steps`). `step()` stays for the other commands (seeker deactivate, job moderation).
2. `.../command/AccountCommands.java:161-203`. Member loop calls the independent variant for `disable` and `enable`. Remove the `P3-BC14-DEFER-MEMBERS (S1)` comment. Keep the lookup-failure branch (S2) as it is for B1, or replace it in B1b.
3. Docs: BC-14 package line 233 (`AdminActionChain` row: "stops after the first REJECTED step" becomes "the owner step stops the chain; member steps are independent"), section 7 flow text, C-3 at line 649, INV-BC14-12 (line 221 wording is about the owner step and needs only a clarification), INV-BC14-14 (line 223, only if B1b). Plan `build/plan/BC-14.slices.md` S4 (line 139). `build/design/Saga_Catalog.md` step 4 of the SAGA-MA-1 text. RUNBOOK section 9 line 150 item. `build/questions.md` line 474 close P3-BC14-DEFER-MEMBERS.
4. Foundations section 6.2 BC-14 row (line 784) needs no change: one `AdminAuditEntry` per member under one `correlationId` and follow-up rows are already covered (revision log lines 22-23). Only if B1b adds a new row type the clause "work items not counted" must be checked.

B1b adds: `V6__admin_follow_up_employer.sql`, `AdminFollowUp.java`, `JdbcAdminFollowUpRepository.java`, `AdminActionExecutor.java`, `RetryAdminFollowUpHandler.java`, `AdminAction.java`, the API response and DTOs (`AdminFollowUpResponse`, `Dtos`, `AuditController`).

### B.4 Locked tests for B
- B1 core: none of the existing locked files needs an edit. New tests go into new files in tests/modules/back-office (acceptance: member 1 of 3 REJECTED or UNAVAILABLE, members 2 and 3 are still disabled, one follow-up per UNAVAILABLE member; reinstate symmetric; integration: REST response with mixed steps, the real follow-up table). New files in a locked root fail the `locked` gate until BC-14 is locked again, so a re-lock by the human is needed.
- B1b: additionally the one-line null-safe edit in `acceptance/.../support/InMemoryAdminFollowUpRepository.java:26-31`, only if acceptance tests drive the employer-level follow-up through that fake. A schema test for V6 goes into a new file, not into `SchemaIT`.
- tests/system: no edit. T-SYS-96 stays valid. A new system test (in a new file) may cover a mixed outcome.
- Mutation: BC-14 mutation gate (89%) must be rerun, since `AccountCommands` and `Run` are in the mutated scope.

### B.5 Risk and size
- B1 core: low to medium. About 2 production files plus about 6 doc places, 2 new test files. About 3-4 hours with the gates. Main risk: the change of reinstate semantics (same loop) and the N-timeouts case, both should be named in the tests.
- B1b: medium. About 8 more production files, a migration, 1 locked-fake edit. About 5-6 hours more.

---

## Order of work and A + B together

Two separate builder passes: A first, B second.
- A touches BC-01, BC-04, BC-05 and BC-14 infrastructure and 14 locked test files in four modules (re-lock four modules). B touches only BC-14 application (and BC-14 persistence for B1b), with new test files.
- A has no behaviour change; B changes behaviour and needs package text changes. Mixing them makes the mutation and review results hard to attribute, and a failure in B would block the mechanical A.
- They overlap only in BC-14 integration tests (A edits `UpstreamFakesConfiguration`, `AuditRestIT`, `FollowUpIT`; B adds new files), so do A first and B on top of it.

Pipeline:
- A: planner (short slice note) and architect check that R26 holds; no test-designer (the test edits are mechanical, a builder under unlock does them); auditor confirms that the 14 test diffs contain only type or name changes and no assertion edit. Human unlocks the 14 files above (exact list in A.2), then re-lock BC-01, BC-04, BC-05, BC-14.
- B: human decision B1 vs B1+B1b, and a package erratum (BC-14 section 7, INV text, C-3) first; planner; test-designer (new files only, red first); builder; auditor (review of the audit and follow-up semantics, mutation). Human unlock: none for B1; for B1b only `InMemoryAdminFollowUpRepository.java` if needed. Re-lock BC-14 for the new tests.
- Both: full `gate.sh all`, BC-01 and BC-14 mutation, 62 system tests, smoke `96-back-office` and `30-identity-access`.
