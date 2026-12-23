# PH5-A test audit (P3-PH5-A-UNLOCK): IdentityProvider / IdentityAdministration split

Branch build/ph5-identity-split, HEAD 1e9b884 (test commit c306e3c, production de33d21). Read-only audit, no gradle run.

## Verdict: APPROVE

## Findings
- BLOCKING: none
- SHOULD: none
- NIT-1: tests.lock re-lock moved the four re-locked roots (BC-01, BC-04, BC-05, BC-14) to the end of the file, so the diff shows header lines moved plus new timestamps. Entry set, per-root counts and all other hashes are unchanged. Cosmetic only.
- NIT-2: IdentityHarness.java: the new field `identityAdministration` is added with no blank line before the `contactLookup` field. Cosmetic.
- NIT-3: BUILD_LOG.md loses two "active" status lines and RUNBOOK.md has one line updated in this branch. Not test files, not a lock concern.

## (1) Hunk by hunk (tests/, 14 files, +59 / -119)
BC-14 back-office integration
- AuditRestIT: 1 hunk, `owners.on(IdentityProvider.class, "disableUserAccount"` becomes `IdentityAdministration.class`. Type name only.
- FollowUpIT: import swap; 5 uses of `IdentityProvider.class` become `IdentityAdministration.class` (owners.on x2, owners.calls x3). Assertions, sizes (hasSize 3/1) and expected values untouched.
- UpstreamFakesConfiguration: import swap; bean `IdentityProvider fakeIdentityProvider` becomes `IdentityAdministration fakeIdentityAdministration` (create(IdentityAdministration.class)). Bean rename plus type. Nothing else in BC-14 tests needs IdentityProvider (grep: no remaining reference).
BC-05 / BC-04 fakes
- FakeIdentityProvider: removes the unused import AccessLogEntryView and the 7 `@Override ... throw UnsupportedOperationException` methods. Other methods, calls list and createRequests untouched.
- StubIdentityProvider: same, 7 methods plus the import removed; `unused()` helper still used by the remaining methods.
BC-01 acceptance
- AdminRecoveryAcceptanceTest: every hunk is `iam.identityProvider.X(` becomes `iam.identityAdministration.X(` for unlockAccount, triggerPasswordReset, disableUserAccount, enableUserAccount, recentAccessHistory, plus google-java-format line wraps. Same arguments, same codes ("BANNED", error codes), same order.
- MfaChallengeTokenMutationTest, NoSecretsAcceptanceTest, RefineRequestMutationTest, TokenAndAccessLogMutationTest: receiver rename only (disable/enable/unlock/triggerPasswordReset), wraps only. TokenAndAccessLog keeps both "FRAUD_REPORT" and "spam from a@b.com".
- RolesAcceptanceTest: receiver rename on assignRole/revokeRole, wraps only; the same 4 failure cases and codes.
- IdentityHarness: adds import and field `identityAdministration = IdentityAccessApplicationModule.identityAdministration(bus, bus)`; `identityProvider` field kept. Pure addition of a field.
BC-01 integration
- RestEndpointsIT: `identityProvider.disableUserAccount` becomes `identityAdministration.disableUserAccount` (wrap).
- IdentityAccessItSupport: import plus `@Autowired protected IdentityAdministration identityAdministration`.

Checks: no `@Test`, `@DisplayName`, `@Disabled` line added or removed (grepped the diff); the only `@Override` lines changed are the 14 removed (7 x 2 fakes); no assertion expression, expected value, setup order or fixture changed; test method count unchanged (no method headers in diff).

## (2) Scope and lock
- Exactly the 14 listed files changed under tests/ (14 .java files in the stat); no tests/system, architecture or kernel change. Only other non-src files: build/locks/tests.lock, BUILD_LOG.md, RUNBOOK.md.
- tests.lock: 922 lines before and after; entry path set identical; per-root entry counts identical; the 14 changed hashes are exactly those 14 files; the 4 root headers got new timestamps. Every hash in the new lock was recomputed (shasum -a 256) against the working tree: no mismatch, none missing. No lock entry removed or relaxed.

## (3) Deleted fake methods not used
The 7 methods only threw UnsupportedOperationException ("not used by BC-05"/`unused()`). BC-05 and BC-04 `calls()` is a recorder of grant/revoke/delete strings written only by the remaining methods; asserts use prefixes grant, revoke, delete or `calls()` empty. No test referenced the removed methods (grep of whole tests/ for the 7 names outside the BC-01 and BC-14 receivers: none).

## (4) Production split
- IdentityAdministrationService: the 7 bodies are identical to the removed IdentityProviderService bodies (same commands and constructor args, same `commands.send`, same `queries.ask(new GetAccessHistory(target, limit))` with `isSuccess ? value : List.of()`). No transaction annotation on either side (transactions live in the bus). Result types unchanged.
- IdentityProviderService: 4 methods untouched; constructor now takes only CommandBus (QueryBus was only needed by recentAccessHistory); unused imports removed.
- IdentityAccessApplicationModule: `identityProvider(commands, queries)` public signature kept (queries param now ignored, harmless, harness still compiles), new `identityAdministration(commands, queries)` factory. IdentityAccessModuleConfiguration: new `@Bean IdentityAdministration`. Correct.
- IdentityAdminPortAdapter: only the generic type changed (ObjectProvider<IdentityAdministration>); all 5 call bodies untouched.
- Contracts: IdentityAdministration declares the same 7 signatures, is `@StaffOnly`; IdentityProvider keeps the 4 provisioning methods; javadoc updated.
- R26: IdentityAdministration referenced only in identity-access (owner module: contracts, application, infrastructure) and back-office adapter, plus tests (grep src and tests). The R26 ArchRule exempts the owner module, back-office and host, so it holds. No host or other module use.

## (5) Gap check
grep of all 7 method names over src/ and tests/: callers are only the back-office (AccountCommands, AdminQueries, RetryAdminFollowUpHandler via its IdentityAdminPort, IdentityAdminPortAdapter) and the BC-01 tests now on IdentityAdministration; `account.revokeRole` hits are the domain aggregate. No main-code caller reaches the 7 methods through IdentityProvider. Residual runtime point: if any other app context needed an IdentityProvider fake for back-office tests, compile would flag it; BC-14 fakes now only supply IdentityAdministration, which is what the adapter needs.

Not verified (by instruction, no gradle): compile and test pass, left to the orchestrator gates.
