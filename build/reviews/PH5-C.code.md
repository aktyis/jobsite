# PH5-C code review (BC-01, Keycloak sid -> session id)

Scope: IssuedTokens, SessionStarter, KeycloakExternalIdentityProvider.issueTokens, AccessTokenSession (+test), JdbcUserSessionRepository.save, SessionController, SessionGuard.
Not run: no shell, gates not claimed. Spec files (questions.md, trace, C01..C18) not re-read in full; review is on the code.

## Verdict: APPROVE with 1 SHOULD (collision hardening) and nits. No BLOCKING.

## (1) Session id selection
- SessionStarter.java:27-35: generated id is passed to the IdP, then `tokens.value().sessionId() != null ? provider : generated`. Correct. "UUID only" is enforced in AccessTokenSession.java:19 (instanceof String + UUID.fromString, any exception -> null).
- Only one SessionStarter.start path exists; Login, VerifyMfaCode and CompleteFirstLoginMfaEnrollment all go through it (the three callers), so all pick up the same rule. issueTokens has exactly one production caller (SessionStarter.java:29).
- Local provider: LocalExternalIdentityProvider.java:169 uses the 3-arg constructor, so sessionId=null and the generated id is used. No behavior change.
- NIT: UUID.fromString accepts short forms like "1-1-1-1-1" (non-canonical). Harmless, but a canonical check (`UUID.fromString(t).toString().equals(t)`) would be stricter. Also the nil UUID is accepted; SessionController.session() maps malformed refs to the nil UUID (SessionController.java:144), so a provider sid of 0000...0 is a pathological value. NIT: reject the nil UUID.

## (2) Security
- Client influence: the access token is obtained by our server from the Keycloak token endpoint using the client secret and an admin subject token (Keycloak.java:231-235). No request input feeds into the token, and requested_subject is the account id. A client cannot influence the sid. Trusting an unsigned parse is acceptable on a back channel; TLS to Keycloak is the real trust anchor (confirm Keycloak base URL is https outside local).
- The session id is never derived from user or request input. Good.
- Collision (SHOULD-1): JdbcUserSessionRepository.java:57-69 is an upsert on session_id. On conflict it does NOT change user_account_id, created_at, or mfa_verified, so user B cannot overwrite A's row (no takeover of the row owner). But the conflict is silent: B receives a token whose sid maps to A's session, and the resulting authenticated requests (/sessions/current, extension, logout) act on A's session and report A's user id (SessionGuard.java:25-43 checks only liveness, not that the token subject equals session.userAccountId). It can also extend A's idle expiry (GREATEST) or end A's session. Keycloak sids are random UUIDs, so natural collision is negligible, but a misconfigured or replaced IdP (or a sid reused per user across exchanges) turns it into a cross-user session binding. Recommend: in SessionStarter, when the provider sid is used, fail (or fall back and treat as error) if `kit.sessions().findById(sessionId)` exists; or add an insert-only path. A cheap alternative is a SessionGuard check that the JWT sub equals session.userAccountId. Also relevant: if the sid repeats for the same user across logins (Keycloak token exchange could reuse a user session for impersonation), a re-login after logout hits an ended row and the new tokens are dead on arrival (upsert keeps ended_at). Worth a test and a decision; I did not verify Keycloak's behaviour here.
- Logging: AccessTokenSession catches Exception and returns null with no logging; no token or claim is logged. SessionId carries only a UUID, no PII. OK.
- NIT: swallowing every Exception hides a malformed token silently; the fallback (generated id) then yields the old "401 session expired" symptom in Keycloak mode with no log. Consider a debug/warn log with no token text ("sid claim missing/invalid").

## (3) Failure atomicity
- Order unchanged: issueTokens first (no local state), then account save, session save, access log. If IdP fails nothing is stored (SessionStarter.java:30-32). If a save fails after tokens were issued, the exception propagates; tokens are never returned to the client, and the Keycloak-side session is orphaned (pre-existing behavior, same as before the change). Atomicity of the three writes depends on the handler's transaction boundary, unchanged by this diff. OK.

## (4) IssuedTokens
- IssuedTokens.java:13-24: record gets a 4th component; toString override masks tokens and omits sessionId (fine, the sid is not secret but not needed). equals/hashCode are the record defaults and include the token strings (comparison is not constant-time; irrelevant, no security use). The 3-arg constructor keeps the Local provider and SessionAndTicketTest.java:84 source compatible. null sessionId allowed and documented.
- Serialization: SessionController.tokens (lines 158-160) copies only accessToken, idToken, expiresAt into LogInResponse. sessionId is NOT in the HTTP response. IssuedTokens itself is not serialized anywhere I found (LogInOutcome.Authenticated holds it in memory only). Confirmed.
- NIT: record in domain model holds a SessionId from the same package, fine.

## (5) Nimbus JWTParser
- build.gradle.kts (infrastructure) declares only spring-boot-starter-oauth2-resource-server; `com.nimbusds.jwt.JWTParser` comes transitively via spring-security-oauth2-jose. LocalExternalIdentityProvider already imports com.nimbusds.jose.* the same way, so this is consistent but SHOULD-2: declare `com.nimbusds:nimbus-jose-jwt` explicitly (version-catalog entry) so a starter change cannot break compilation. Not blocking.
- Exceptions: ParseException, IllegalArgumentException (UUID), ClassCast are all caught; null input gives null (test covers). Size: the token string is already in memory (response body from RestClient/RestTemplate); the parser is linear, no recursion limits needed beyond Nimbus's own JSON parser. NIT: add a length guard (e.g. > 16 KB -> null) to bound work on a hostile or broken IdP. Low risk.
- Test: AccessTokenSessionTest covers valid, missing, non-string, non-UUID, opaque, null. Missing: nil UUID, uppercase UUID, JWE (5-part) token; not needed for approval.

## (6) Known limits / other paths
- ExtendSession (ExtendSessionHandler.java:33) only calls SessionGuard.live(c.sessionId()); it does not issue tokens, so no sid handling is needed. Refresh/re-issue paths: none found; the only issueTokens caller is SessionStarter. The token sid is compared to a session id only via JwtActorConverter.java:32 -> SessionController.session() -> SessionGuard/LogOut/GetCurrentSession (findById). This is the path the fix repairs.
- Document: (a) MFA amr for staff in Keycloak mode needs the realm attribute/mapper (the token-exchange token does not carry mfa unless configured); mfaVerified on the session row is from our flow, not from the token. (b) the sid is taken from the access token only (not the id token); id token fallback equals access when absent. (c) Behaviour when Keycloak omits sid (fallback to generated id yields 401 on every call) should be a documented, logged condition. (d) The orphaned Keycloak session on local save failure.

## Summary table
- BLOCKING: none.
- SHOULD-1: SessionStarter / JdbcUserSessionRepository.save: guard against a provider sid that already exists (silent cross-user session binding via upsert). Add a test with two users and the same sid.
- SHOULD-2: build.gradle.kts: declare nimbus-jose-jwt explicitly.
- NIT: canonical/nil UUID check; log (no token text) when sid is absent or invalid; token length guard; extra tests.
