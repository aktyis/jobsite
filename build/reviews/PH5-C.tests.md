# P3-PH5-C test audit (BC-01, provider session id)

| Field | Value |
|---|---|
| Auditor | test-auditor (fresh context), 2026-12-24 |
| Branch / commit | build/ph5-kc-sid, c1738ded |
| Verdict | **APPROVE** (0 BLOCKING, 2 SHOULD, 3 NIT) |

## Gates (worktree)

- `GATE build PASS exit=0`
- `GATE arch PASS exit=0` (arch: 168 tests, 0 failures)

## 1. Spec conformance

Every assertion follows from the planned contract (IssuedTokens 4th nullable `sessionId`, 3-arg ctor kept; Keycloak adapter reads `sid` of the exchanged access token, UUID or null; SessionStarter stores under `tokens.sessionId()` else generated; Local unchanged). Nothing invented.
Callers (grep): `SessionStarter` is used by exactly LogInHandler, VerifyMfaCodeHandler, CompleteFirstLoginMfaEnrollmentHandler; `issueTokens` is called only there; all three are covered (C01..C07 login, C08 enrollment, C09 MFA verify, C10 both without override). Local adapter, `OutageSwitchExternalIdentityProvider`, `ExternalIdentityProviderContract` and `SessionAndTicketTest` use the 3-arg shape and stay valid (C11).

## 2. Non-vacuity (scratch copy, worktree untouched)

Minimal conformant change (IssuedTokens 4-arg + 3-arg ctor, adapter `sid` parse, SessionStarter): acceptance 152 tests, 0 fail (incl. all of C01..C12 and the existing BC-01 tests); integration 57 tests, 0 fail (incl. KeycloakSessionIdStubIT C13..C16; Docker ITs green).

(a) API stub only (4-arg ctor + accessor, SessionStarter and adapter unchanged): 7 acceptance failures (C01, C02, C04, C05, C06, C08, C09) plus C13, all `AssertionError` / `AssertionFailedError`, none compile or setup errors. C03, C07, C10..C12, C14..C16 pass by design (guards and the null-path of the contract).

(b) Wrong implementations:

| Mutant | Result |
|---|---|
| ignores the override (= stub) | caught, see (a) |
| stores the session under BOTH ids | caught: C01, C02, C04, C06, C08, C09 |
| override used only when `!mfaVerified` (login only, MFA paths ignore it) | caught: C08, C09 |
| override used only when `mfaVerified` | caught: C01, C02, C04, C05, C06 |
| adapter: sid without UUID validation (exception escapes) | caught: C15, C16 |
| adapter: non-string sid via `String.valueOf`, exceptions swallowed | SURVIVES, but it is an equivalent mutant (a number never parses as a UUID); C16 is a harmless guard |
| adapter: falls back to the user id when sid is missing | caught: C14, C15, C16 |

## 3. Stub IT

- JDK `HttpServer` on `127.0.0.1:0` (ephemeral port, loopback), started and stopped per test, no sleeps, no static mutable state. No flakiness found.
- JWT shape: sid is a payload claim of the access token (base64url JSON, 2nd segment). Compared with a real exchanged token from the local Keycloak (localhost:8180, realm jobsite): response has no `id_token`, `session_state` equals the access token `sid`, `sid` is a UUID in the access token payload. The stub matches; the adapter's `id_token == null -> access token` fallback is the real path.
- Stub distinguishes the admin token (`grant_type=client_credentials`) from the exchange by grant type, same as the real adapter's two calls. It does not hide a real-Keycloak mismatch for `sid`.

## Findings

SHOULD
1. Spec line "null also for a missing or unparsable payload" has no test. Add one stub IT case: access token that is opaque (no dots) or has a non-base64 / non-JSON payload gives `sessionId == null` and `issueTokens` still succeeds (a mutant that lets the parse exception escape or maps it to PROVIDER_UNAVAILABLE passes today).
2. The stub IT does not assert the exchange form (`requested_subject`, `subject_token=admin-token`, `requested_token_type`); only `token-exchange` is checked. A builder who accidentally changes the exchange request would not be caught. Assert `requested_subject=<USER>` and `subject_token=admin-token`.

NIT
1. Access token vs id token: nothing pins that the sid comes from the access token (real exchange returns no id_token). A stub answering an `id_token` with another sid would pin it.
2. No test for a provider sid that equals an already stored session (overwrite). Out of the stated scope; Keycloak sids are unique per exchange.
3. C07 passes before and after by design (documented in trace); fine.

## 4. Hygiene

`git diff main..HEAD --numstat`: 5 files, 662 insertions, 0 deletions; no existing file edited (BC-01.md append only). No sleeps, no either-or in the trace section, constants only as static state. Scratch copy deleted.
