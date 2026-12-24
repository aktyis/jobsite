# Architecture review P3-PH5-C (BC-01, Keycloak sid becomes the session id)

Scope: production commit 7abd4aaa (plus test commits 546da9c1, 5407db78). Read-only review, no gradle run.

## Verdict: APPROVE

No BLOCKING finding. Two SHOULD (documentation, one javadoc line), three NIT.

## Findings

### Layering (check 2): OK
- `com.nimbusds` is imported only in `infrastructure/adapter` (`AccessTokenSession`, `LocalExternalIdentityProvider`). grep of domain, application and api of all modules finds no Nimbus import. The domain only gained a `SessionId` component, which is its own type.
- `AccessTokenSession` reads the token without signature check; the javadoc says why (back channel from Keycloak). Accepted. It never throws and never logs token text (matches the `IssuedTokens.toString` redaction).

### Naming and packages (check 3): OK
- Package-private final class, private constructor, static helper, in `infrastructure.adapter` next to its only user. It depends only on `domain.model.SessionId`; no cycle (R13 holds). Hexagonal rules (domain/application must not see infrastructure) are untouched. I found no rule numbered N07 in Foundations, so I could not check it by name; the class name is a plain noun and breaks no naming rule I can find.

### Other implementers and constructors (check 4): OK
- Production: `LocalExternalIdentityProvider` (3-arg, sid = the given session id, so `null` = "no override" is correct), `KeycloakExternalIdentityProvider` (4-arg).
- Tests: `FakeExternalIdentityProvider` (3-arg), `SessionOverridingIdentityProvider` (4-arg), `OutageSwitchExternalIdentityProvider` and the contract tests delegate. The retained 3-arg constructor keeps every caller source-compatible. No class under `tests/system` constructs `IssuedTokens`.
- `SessionController.tokens(IssuedTokens)` maps field by field to `LogInResponse`, so the new `sessionId` is not leaked in the REST body (verify once by reading the DTO; not changed by the commit).

### Port contract and package coherence (check 1)
- SHOULD-1 (code, one line): the javadoc of `ExternalIdentityProvider.issueTokens` still says "`sid = sessionId`". It is now false for Keycloak. Replace by: "OIDC tokens with `sub = id`; `sid = sessionId` unless the provider fixes the session id itself (Keycloak), in which case it returns it in `IssuedTokens.sessionId` and the caller must store the session under that id; `amr` has mfa if verified."
- SHOULD-2 (package): the package says in 5.2 that the session record is authoritative and the token carries `sid`, and the port line 165 shows `sessionId` as input. Nothing says who wins when the provider cannot honour the id. The concept is coherent with INV-BC01-10 (idle check looks up the `UserSession` by token `sid`): the invariant needs token `sid` == row id, and this change guarantees it for both providers. No new invariant or AC is needed, but an erratum is (text below).
- NIT-1: if Keycloak answers no `sid` (or a non-UUID), `sessionIdOf` returns null and the generated id is used silently; every later call then fails 401 "session expired", the very bug being fixed, with no hint. Suggest a WARN log (no token text) in the adapter when the result is null. Not blocking.
- NIT-2: pre-existing, not caused by this change: the Keycloak adapter ignores `roles` and `mfaVerified` in `issueTokens` (token exchange; roles come from Keycloak realm roles, and `IdentitySessionFilter` overrides them from `role_assignment`). The realm `amr` mapper reads a user attribute `amr` that no adapter code sets, so a Keycloak token never carries `amr=mfa`; staff with mandatory MFA will have `Actor.mfaVerified=false` on Keycloak (G-XQ-14). Record it in the RUNBOOK limitations (text below) and open a follow-up; it is not part of this change.
- NIT-3: `IssuedTokens.sessionId` is nullable in a record. Acceptable (documented, one meaning: "no override"); an `Optional` would be heavier than the codebase style.

### Saga catalog (check 5)
- No saga touches `issueTokens` or the session id. `build/design/Saga_Catalog.md` needs no change.

## Erratum text (apply on main and in Vault/Handover_Packages/BC-01-identity-access.md)

Insert above the "Revision log (2026-12-23 ...)" entry:

> **Revision log (2026-12-24, Phase 5 erratum P3-PH5-C)**
>
> Status: REVISED. The provider may decide the session id. `IssuedTokens` gains an optional fifth component `SessionId sessionId` (null = the provider used the id it was given); a three-argument constructor is kept. `ExternalIdentityProvider.issueTokens` still receives the generated `sessionId`, but the identity token `sid` is now defined as: the given `sessionId` for `LocalExternalIdentityProvider`; the `sid` claim that Keycloak puts in the exchanged access token for `KeycloakExternalIdentityProvider` (Keycloak sets `sid` itself and cannot be told a value), which the adapter reads from the access token and returns in `IssuedTokens.sessionId`. The session starter (`LogIn`, `VerifyMfaCode`, `CompleteFirstLoginMfaEnrollment`) creates the `UserSession` under `IssuedTokens.sessionId` when it is present, otherwise under the generated id. So the token `sid` always equals `UserSession.sessionId`, which keeps INV-BC01-10 (idle check by `sid`) and AC-BC01-09 and AC-BC01-15 true for both adapters. The session record stays authoritative for idle timeout and end. No change to `contracts.api`, events, REST or the database. Tests T-BC01-C01 to C18. Sections 2 (Session), 5.1 (port, `IssuedTokens`), 5.2 (`UserSession`) are read with this change.

Edits in the body:
- 5.1 port block, line `Result<IssuedTokens> issueTokens(...)`: append the comment `// sid = sessionId, unless the provider fixes its own (IssuedTokens.sessionId, P3-PH5-C)`.
- 5.1 adapter table, row `ExternalIdentityProvider`, Keycloak entry: append "; reads `sid` from the exchanged access token and returns it as `IssuedTokens.sessionId`".
- 5.3 table, row `IssuedTokens`: components become `String accessToken`, `String idToken`, `Instant expiresAt`, `SessionId sessionId` (nullable: set when the provider fixes the session id).
- 5.2 `UserSession` paragraph: after "Token carries `sid` claim;" add "its value equals `sessionId` (when the provider fixes the id, the row is created under that id, P3-PH5-C);".
- Appendix C: add C-x "No kernel change. Keycloak adapter prerequisites are operational (RUNBOOK section 2a)."

## RUNBOOK text (docs/RUNBOOK.md)

Add after the env-var table in section 2 (new subsection):

> ### 2a. Keycloak identity provider (jobsite.adapters.identity-provider=keycloak)
>
> - Keycloak must start with `--features=token-exchange,admin-fine-grained-authz`. The BC-01 adapter issues login tokens by token exchange with `requested_subject` (impersonation); without the features the exchange answers 400/403 and login fails with `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE`.
> - The client `JOBSITE_KEYCLOAK_CLIENT_ID` (default `jobsite-iam`, confidential, service account on) needs the impersonation permission for users. Run `infra/keycloak/setup-token-exchange.sh` once after the realm import (it enables users-management permissions and adds a client policy to the `impersonate` scope permission; safe to run twice). Local: `docker-compose.keycloak.yml` starts Keycloak with the features and the realm `infra/keycloak/realm-jobsite.json`.
> - Users are created with `username = UserAccountId`. The realm (client scope or client) needs a mapper `username -> sub` (`oidc-usermodel-property-mapper`, claim `sub`, access and id token), because the kernel `CurrentUser` reads `sub` as `UserAccountId`. The imported realm has it (`sub-is-username`).
> - The session id of the token is Keycloak's `sid` claim (P3-PH5-C): the adapter reads it from the exchanged access token and BC-01 stores the `UserSession` under it. The access token must therefore contain `sid` (default scope `basic` in Keycloak 26; do not remove it). A token without a UUID `sid` makes every call answer 401 `IDENTITY_ACCESS_SESSION_EXPIRED`.
> - Realm roles must use the `Role` enum names (for example `ADMIN`, `VERIFICATION_OFFICER`, `CONTENT_EDITOR`, `MATCHING_POLICY_OWNER`, `JOB_SEEKER`, `EMPLOYER`) in `realm_access.roles`; the authoritative roles are still the `role_assignment` rows (INV-BC01-11).
> - MFA claim: `amr` is mapped from a user attribute `amr` (realm mapper `amr`). Limitation: the adapter does not set that attribute after a TOTP check, so Keycloak tokens carry no `amr=mfa`, and staff routes that need `mfaVerified` stay denied. Open item (follow-up of P3-PH5-C).

Add to section 9 (Known limitations): "Keycloak adapter: `amr` (MFA) is not set on issued tokens, see 2a."
