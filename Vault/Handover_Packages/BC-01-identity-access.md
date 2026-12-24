# BC-01 Identity & Access — Handover Package

| Field | Value |
|---|---|
| BC | BC-01 |
| Module folder | `identity-access` |
| Java package | `org.jobsite.identityaccess.{domain,application,infrastructure,api,contracts}` |
| DB schema | `identity_access` |
| Error code prefix | `IDENTITY_ACCESS_` |
| Type | **Generic** (port + adapter + policy layer; Keycloak adapter, local stub adapter for dev/test) |
| Wave | 1 |
| Tactical Design § | §15 (plus §2, §2.1, §3, §6.1 `jobSeekerId = userAccountId`, §7.1 `EmployerMembership`, §13.1 BO routing `ResetPassword`/`UnlockAccount`, §16.1) |
| Stories | US-06, US-29 (activation part), US-53 (recovery part), US-60, US-62, US-63, US-64, US-65, US-66; partial: US-02, US-05; deferred: US-61 (G-EV-07) |
| Status | **REVISED (G-W1 errata, 2026-12-08)** |
| Date | 2026-11-28 (draft), 2026-11-30 (revision), 2026-12-03 (G2 errata), 2026-12-08 (G-W1 errata) |

> **Revision log (2026-12-24, Phase 5 erratum P3-PH5-C)**
>
> Status: REVISED. The provider may decide the session id. `IssuedTokens` gains an optional fifth component `SessionId sessionId` (null = the provider used the id it was given); a three-argument constructor is kept. `ExternalIdentityProvider.issueTokens` still receives the generated `sessionId`, but the identity token `sid` is now defined as: the given `sessionId` for `LocalExternalIdentityProvider`; the `sid` claim that Keycloak puts in the exchanged access token for `KeycloakExternalIdentityProvider` (Keycloak sets `sid` itself and cannot be told a value), which the adapter reads from the access token and returns in `IssuedTokens.sessionId`. The session starter (`LogIn`, `VerifyMfaCode`, `CompleteFirstLoginMfaEnrollment`) creates the `UserSession` under `IssuedTokens.sessionId` when it is present, otherwise under the generated id. So the token `sid` always equals `UserSession.sessionId`, which keeps INV-BC01-10 (idle check by `sid`) and AC-BC01-09 and AC-BC01-15 true for both adapters. The session record stays authoritative for idle timeout and end. No change to `contracts.api`, events, REST or the database. Tests T-BC01-C01 to C18. Sections 2 (Session), 5.1 (port, `IssuedTokens`), 5.2 (`UserSession`) are read with this change. Operational prerequisites of the Keycloak adapter: RUNBOOK section 2a.

**Revision log (2026-12-23, Phase 5 erratum P3-PH5-A)**

Status: REVISED. `IdentityProvider` is split: it keeps the four provisioning methods (`createUserAccount`, `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole`, used by BC-04 and BC-05). The seven admin methods (`triggerPasswordReset`, `unlockAccount`, `disableUserAccount`, `enableUserAccount`, `assignRole`, `revokeRole`, `recentAccessHistory`) move unchanged to the new `@StaffOnly` interface `IdentityAdministration` (R26), used only by BC-14. Behaviour, transactions, error codes and audit are unchanged. Wherever this package text says `IdentityProvider.<admin method>` (AC-BC01-25, AC-BC01-26, BC01-Q07, section 9.3), read `IdentityAdministration.<admin method>`.

**Revision log (2026-12-08, G-W1 errata)**
- MFA re-enrollment needs proof of the current factor (G-W1-BC01-REENROLL, resolves P3-BC01-S5). `EnrollMfaCommand` gains `String currentCode`; `POST /users/me/mfa-enrollments` takes `MfaEnrollmentStartRequest(currentCode)`. When `mfaEnabled` is true the current TOTP code is required and verified (with replay protection) before a pending secret is created. A missing, wrong or replayed code fails `IDENTITY_ACCESS_MFA_CODE_INVALID` (400). A wrong or replayed code counts toward lockout as on `VerifyMfaCode`. The confirmed factor stays unchanged and `MFA_FAILED` is logged. A first enrollment (`mfaEnabled` false) needs no code. The first-login enrollment flow and the admin recovery path (BC-14 → `IdentityProvider`, e.g. `unlockAccount`, `triggerPasswordReset`, `disableUserAccount`) are unchanged; a user who lost the authenticator goes through admin recovery, not self-service. New INV-BC01-22, AC-BC01-43, tests T-BC01-A39, T-BC01-I14. The command record and the REST DTO are module-local (`application`, `api/dto`), so this needs no change to `contracts.api` (`IdentityProvider` has no MFA method).
- `LogIn` and `VerifyMfaCode` return `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (kind `UNAVAILABLE`, HTTP 503) when the IdP is down. An outage never counts toward lockout (INV-BC01-07 wording; P3-BC01-MUT-T2b). New AC-BC01-44, test T-BC01-A40.
- Accepted deviations recorded (P3-BC01-DEV, architect S-3): `OtpPurpose` gains `MFA_LOGIN` (the MFA challenge behind `mfaChallengeToken`); both schedulers (`IdentityPurgeScheduler`, `AccessLogRetentionScheduler`) live in `org.jobsite.identityaccess.infrastructure.messaging`; `MfaEnrollmentTicket` is an entity owned by the account, not an `AggregateRoot` (Foundations §6.2 named exception, P3-BC01-B1).

**Revision log (2026-12-03, G2 errata)**
- `AccountType` moved from `contracts.api` to `org.jobsite.identityaccess.contracts.events`, so the #45 subscribers (BC-04, BC-05, BC-10) can read it without importing `contracts.api` in `application` (R10). `CreateUserAccountRequest` (api) imports it from `events` (same-module api → events). Javadoc: `STAFF` is never published in #45; subscribers filter by equality (CX-01; §8.1, §9.3).
- Payload enum `AccountType` is a closed set: adding a constant is a breaking change and needs `UserAccountActivatedV2` (CX-07, Foundations §6.5 item 7; §8.1).
- Saga Catalog (G2): IAM has no new slice; T-SAGA-AccountDeletion-19 runs in the existing purge slice (§13.2 note). `disableUserAccount` / `enableUserAccount` idempotency is relied on by the BC-14 follow-up retrier (Q-SAGA-03).

**Revision log (2026-11-30)**
- Kernel identity: removed `UserAccountId`, `Role`, `CurrentUser`, `AuthenticatedUser` from `contracts.api`; the module uses `sharedkernel` `UserAccountId`, `Role`, `Actor`, `CurrentUser.actor()` (XR-03, G-XQ-03, G-XQ-12). `SpringCurrentUser` is gone; IAM contributes a post-authentication session/role filter instead (§5.1, Appendix C-1).
- Events: #43 and #45 use `UserAccountId userAccountId` (XR-23, XR-49, G-XQ-44). The local `SeekerDataPurged` copy is deleted; IAM publishes the BC-04 record with `PurgeContext.IAM` (XR-01, G-XQ-01).
- `IdentityProvider` gains `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole` (XR-13, G-XQ-13); `disableUserAccount` / `enableUserAccount` confirmed as the BC-14 path for bans and reinstatements (G-XQ-11). `Result` in `contracts.api` is allowed (XR-02, G-XQ-02).
- Settings: all keys renamed `iam.*` → `identity-access.*`; IAM subscribes to #39 (XR-26, G-XQ-15; Event Map #39 re-synced). Full key list in §11 for BC-14 to seed.
- #8 handling: login disabled at once; contact erasure and the #46 ack happen after `identity-access.deletion-contact-grace-minutes` (default 60) via new status `PURGE_PENDING` and a purge scheduler (G-EV-06, #53 context).
- `COMMON_UNAUTHENTICATED` / `COMMON_FORBIDDEN` replace `IDENTITY_ACCESS_UNAUTHENTICATED` / `IDENTITY_ACCESS_FORBIDDEN` (XR-39).
- Staff accounts: `CreateStaffAccount` confirmed (ADMIN, set-password code by SMS, TOTP enrollment at first login via an enrollment token); bootstrap ADMIN per environment (G-XQ-13). TOTP MFA mandatory for the 4 administrative roles (G-XQ-14).
- Mobile format `^\+97[02]5[69]\d{7}$` validated in IAM (G-XQ-25). `IdentityMessageSender` sends activation and reset codes by SMS, email verification by email only (G-XQ-43, Q-DOM-04).
- US-60 AC1 custom roles = gap (G-HQ-01). US-61 deferred, no `SessionReader` in Phase 1 (G-EV-07). Access-log retention key per G-XQ-16. Event versioning additive-only (Q-PROC-01).
- New ACs AC-BC01-34…42, new tests; Appendix A resolutions; Appendix B updated; Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Give every module one way to know *who* is calling and *what they may do*, and give the platform account activation, login, recovery and security logging. Identity mechanics are bought (Keycloak, OIDC). This module owns the **port contract**, the **adapter**, and a thin **policy layer** (OTP, lockout, password, session, MFA policies) plus the events the rest of the domain needs. The caller identity type itself (`Actor`, `CurrentUser`, `Role`, `UserAccountId`) is **kernel** (Foundations §5.2, §5.5); IAM feeds it.

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| Create user accounts for seekers and employers (called by BC-04 / BC-05) in `PENDING_ACTIVATION`; compensation delete of unactivated accounts | Seeker / employer profile data (BC-04, BC-05) |
| Mobile OTP activation by SMS (FR-02, FR-14) → `UserAccountActivated` (#45) | Employer membership (who acts for which employer) — BC-05 `EmployerMembership` |
| Email verification by link (US-62 AC2) | Notification templates, preferences, digests (BC-15); account-locked SMS/email (BC-15 on #43) |
| Login with email or mobile + password, OIDC-compliant tokens (US-62 AC1, AC4) | Admin audit log `AdminAuditEntry` (BC-14) |
| TOTP MFA, mandatory for administrative roles (US-62 AC3, NFR-22, G-XQ-14) | Social login, government identity integration (FR-104–109, Phase 2) |
| Password policy (configurable), password change, self-service reset by SMS code | Partner API credentials (FR-23, Phase 2) |
| Account lockout after failed logins → `AccountLocked` (#43) | Live login dashboard and `SessionReader` (US-61, deferred by G-EV-07) |
| Session idle timeout + extension (FR-52) | Creating new custom roles / permission catalog (G-HQ-01, gap) |
| Fixed role set, role assignment by ADMIN, employer-role grant/revoke for BC-05 (FR-51) | Recruiter invitation flow (G-XQ-13, deferred) |
| Staff account creation by ADMIN; bootstrap ADMIN | Front-end prompts, strength meter, timeout dialog (G-XQ-36) |
| Immutable access log (FR-53, NFR-25) | |
| `ContactLookup` port for BC-15 (Q-GAP-05) | |
| Admin recovery operations as Java API called by BC-14 (unlock, trigger reset, disable/enable) | |
| Purge identity on `AccountDeletionRequested` (#8) after a contact grace period → `SeekerDataPurged(context=IAM)` (#46) | |
| Security settings from `SystemSettingChanged` (#39, keys `identity-access.*`) | |

**Use cases (thin module, 4 groups):**

| UC | Name | Commands |
|---|---|---|
| UC1 | Provision and activate account | `CreateUserAccount`, `DeleteUnactivatedAccount`, `CreateStaffAccount`, `VerifyActivationCode`, `ResendActivationCode`, `RequestEmailVerification`, `VerifyEmail` |
| UC2 | Authenticate and keep session | `LogIn`, `VerifyMfaCode`, `BeginFirstLoginMfaEnrollment`, `CompleteFirstLoginMfaEnrollment`, `LogOut`, `ExtendSession`, `EnrollMfa`, `ConfirmMfaEnrollment`, `ChangePassword` |
| UC3 | Recover credentials | `RequestPasswordReset`, `ResetPassword`, `AdminTriggerPasswordReset`, `UnlockAccount`, `DisableUserAccount`, `EnableUserAccount` |
| UC4 | Authorize, audit, purge | `AssignRole`, `RevokeRole`, `GrantEmployerRole`, `RevokeEmployerRole`, `RecordPermissionDenied`, `StartIdentityPurge`, `CompleteIdentityPurge`, `ApplySecuritySetting`; queries `SearchAccessLog`, `GetAccessHistory`, `FindContact`, `GetCurrentSession` |

---

## §2 Ubiquitous language

| Term | Meaning in this module | Source |
|---|---|---|
| **User Account** | Login identity of any person (seeker, employer user, staff). Identified by kernel `UserAccountId`. Generic, owned by the identity product; this module keeps a local record for policies. | DDD §14 row "User Account" |
| **Account Type** | `SEEKER`, `EMPLOYER`, `STAFF` (G-XQ-13). Event #45 carries only SEEKER/EMPLOYER. | Event Map #45 |
| **Login Name** | The email address or mobile number the user types to log in (US-62 AC1). | US-62 |
| **Mobile Number** | Palestinian mobile in E.164, `^\+97[02]5[69]\d{7}$` (G-XQ-25). IAM is the validating owner; BC-04/05 pass it through. | G-XQ-25 |
| **OTP / Activation Code** | One-time numeric code sent **by SMS** to activate an account (FR-02, FR-14; Q-DOM-04 essential SMS). | DDD "Verify OTP" |
| **Reset Code** | One-time SMS code used to reset or (staff) first-set a password (US-65). | US-65 |
| **OTP Challenge** | Local record of one issued code: purpose, hash, expiry, attempts, consumed. Purposes `ACCOUNT_ACTIVATION`, `PASSWORD_RESET`, `EMAIL_VERIFICATION` (link token). | this package |
| **Role** | Kernel `Role` (Foundations §5.5): `GUEST, JOB_SEEKER, EMPLOYER_OWNER, EMPLOYER_RECRUITER, ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER, PARTNER`. `GUEST` is implicit (no account). | Foundations §3.7 |
| **Administrative role** | `Role.isAdministrative()`: `ADMIN`, `VERIFICATION_OFFICER`, `CONTENT_EDITOR`, `MATCHING_POLICY_OWNER`. TOTP MFA is mandatory for these (G-XQ-14). | NFR-22 |
| **Employer role** | `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER`; granted/revoked by BC-05 (system caller) through `grantEmployerRole` / `revokeEmployerRole`. | XR-13, G-XQ-13 |
| **Session** | An authenticated period with an idle timeout (FR-52). Identified by `SessionId`; the token carries it as `sid`. | DDD "Session" |
| **Lock Account** | System-initiated temporary block after too many failed logins (NFR-26). | DDD "Lock Account" |
| **Disable Account** | Admin-initiated block (BC-14 on ban/admin deactivation); login refused until enabled (US-52 AC4, G-XQ-11). | G-XQ-11 |
| **Purge Pending** | The account of a seeker who requested deletion: login refused, contact data still held for the grace period so NTF can confirm (G-EV-06). | G-EV-06 |
| **Contact Grace Period** | `identity-access.deletion-contact-grace-minutes` (default 60) between the #8 reaction and the contact erasure + #46 ack. | G-EV-06 |
| **Access Log Entry** | Immutable record of a login, logout, failed login, lockout, permission denial or security change (FR-53). | US-66 |
| **Security Setting** | Configurable value used by a policy (password rules, lockout threshold, OTP expiry, session timeout, grace period). Key prefix `identity-access.` (G-XQ-15). | US-55 AC1, US-63 |
| **Candidate / Employer** | Role terms used by other contexts; IAM only knows user accounts and roles. | DDD §16 |

No "vector" wording is used.

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| All modules (API layer) | IAM upstream | **OHS / Conformist** via the **kernel** `CurrentUser.actor()` (OIDC tokens issued by IAM) | Authentication and roles on every request (Event Map §6). No module calls BC-01 for the caller (R10, XR-03). |
| BC-04 Job Seeker Profile | IAM upstream | Customer/Supplier (sync `IdentityProvider.createUserAccount`, `deleteUnactivatedAccount`) + event #45 | JSP registers seeker → IAM creates account; IAM → `UserAccountActivated` → JSP `ActivateJobSeeker` |
| BC-04 Job Seeker Profile | IAM downstream | Conformist (consumes #8; publishes BC-04's #46 record) | `AccountDeletionRequested` → disable login now → after grace: purge → `SeekerDataPurged(IAM)` → JSP saga |
| BC-05 Employer | IAM upstream | Customer/Supplier (sync `createUserAccount`, `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole`) + event #45 | EMP registers employer → IAM account; #45 → EMP `ActivateEmployerAccount`; `AddMember`/`RemoveMember` → role grant/revoke |
| BC-14 Back-Office | IAM upstream | Customer/Supplier (sync admin operations on `IdentityAdministration`) | BO routes `ResetPassword`, `UnlockAccount`, disable/enable per member on ban/reinstate (TD §13.1, G-XQ-11) and writes its own `AdminAuditEntry` |
| BC-14 Back-Office | IAM downstream | Conformist (#39) | `SystemSettingChanged` for `identity-access.*` keys (Event Map #39) |
| BC-15 Notification | IAM upstream | OHS (sync `ContactLookup`) + event #43 | Contact data by `UserAccountId` (still available during the deletion grace period); `AccountLocked` → security alert (SMS + email, Q-DOM-04) |
| BC-10 Activity Tracking | IAM upstream | Published events | #43, #45 → log |
| Keycloak (external) | IAM downstream | **ACL** (adapter `KeycloakExternalIdentityProvider`) | Credentials, token issuing, TOTP |
| SMS gateway / SMTP (external) | IAM downstream | ACL (`IdentityMessageSender` adapter) | Activation SMS, reset SMS (incl. staff set-password), email verification link (G-XQ-43, Q-DOM-04) |

---

## §4 Stories covered

| Story | Summary | Part owned here |
|---|---|---|
| US-06 | Activate my account with a mobile code | All ACs |
| US-29 | Activate employer account with OTP | AC1, AC2 (OTP); AC3 is BC-05 |
| US-53 | Admin helps with account recovery | Unlock / reset / history as API; audit entry in BO is BC-14 |
| US-60 | Manage roles and permissions | Role assignment, effect at next request, audit; custom roles = gap (G-HQ-01) |
| US-62 | Log in securely | All ACs |
| US-63 | Strong password policy | AC1, AC3; AC2 rules endpoint (indicator is front-end) |
| US-64 | Session timeout | AC1, AC2 (API); AC3 front-end |
| US-65 | Reset password, lockout | All ACs |
| US-66 | Access logs | All ACs |
| US-05 *(partial)* | Self-register as job seeker | AC2 uniqueness of email/mobile in IAM, AC3 password policy, AC4 not-activated + code sent. AC1, AC5 are BC-04 |
| US-02 *(partial)* | Prompt to register when guest acts | No backend AC here (front-end / BC-12); listed for traceability |
| US-61 *(deferred)* | Live login dashboard | Out of Phase 1 until MoL confirms (G-EV-07). If confirmed: `SessionReader` API read by BC-14; no event. |

---

## §5 Aggregates (port contract, adapter, policy layer)

Generic module: there is no rich domain model. §5 lists the local records the policies need, the ports, and the adapters.

### 5.1 Ports owned by this module

| Port | Side | Location | Implemented by |
|---|---|---|---|
| `IdentityProvider` | public API (provisioning: `createUserAccount`, `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole`; used by JSP, EMP) | `contracts/api` | `application` (facade over policies + `ExternalIdentityProvider`) |
| `IdentityAdministration` | staff-only public API (`@StaffOnly`, R26; admin operations `triggerPasswordReset`, `unlockAccount`, `disableUserAccount`, `enableUserAccount`, `assignRole`, `revokeRole`, `recentAccessHistory`; used by BO) | `contracts/api` | `application` (`IdentityAdministrationService`) |
| `ContactLookup` | public API (used by BC-15) | `contracts/api` | `application/query/ContactLookupService` |
| `ExternalIdentityProvider` | outbound (ACL) | `domain/port` | `infrastructure/adapter/KeycloakExternalIdentityProvider` (runtime), `LocalExternalIdentityProvider` (dev/test, bcrypt + module-signed JWT; this is the Phase 1 "`StubIdentityProvider`" of Foundations §7.3) |
| `IdentityMessageSender` | outbound (ACL) | `domain/port` | `SmsGatewayMessageSender` (codes) + `SmtpMessageSender` (email link); `LoggingMessageSender` stub (profiles `local`, `docker`, `it` only; logs the code at INFO as in Foundations §7.3, refused at startup in other profiles) |
| `OtpCodeGenerator` | outbound | `domain/port` | `SecureRandomOtpCodeGenerator`; fixed-code generator in tests |
| `SecretHasher` | outbound | `domain/port` | `BCryptSecretHasher` |

**No `CurrentUser` port here (XR-03).** The kernel `CurrentUser.actor()` (Foundations §5.5, implemented in `building-blocks-infrastructure`) builds the `Actor` from the token: `sub` → `UserAccountId`, `realm_access.roles` → roles, `amr` → `mfaVerified`. IAM contributes one post-authentication filter, `infrastructure/security/IdentitySessionFilter` (OIDC mode only), that (a) rejects requests whose `sid` session is idle-expired or ended (401 `IDENTITY_ACCESS_SESSION_EXPIRED`, INV-BC01-10) and touches `lastSeenAt`, and (b) replaces the token roles with the current rows of `role_assignment` (INV-BC01-11). The kernel extension point it plugs into is requested in Appendix C-1. In stub security mode (`X-Stub-User` header) the filter is inactive and the header is authoritative.

```java
// domain/port
public interface ExternalIdentityProvider {
    Result<Void> createUser(UserAccountId id, LoginIdentity identity, RawPassword password /* nullable for STAFF */);
    Result<Void> setPassword(UserAccountId id, RawPassword password);
    Result<Void> verifyPassword(UserAccountId id, RawPassword password);          // IDENTITY_ACCESS_INVALID_CREDENTIALS
    Result<IssuedTokens> issueTokens(UserAccountId id, SessionId sessionId, Set<Role> roles, boolean mfaVerified);
    Result<MfaEnrollment> beginTotpEnrollment(UserAccountId id);
    Result<Void> confirmTotpEnrollment(UserAccountId id, String code);
    Result<Void> verifyTotp(UserAccountId id, String code);
    Result<Void> enableUser(UserAccountId id);
    Result<Void> disableUser(UserAccountId id);
    Result<Void> deleteUser(UserAccountId id);                                     // idempotent: unknown = ok
    Result<Void> revokeSessions(UserAccountId id);
}

public interface IdentityMessageSender {
    // SMS (Q-DOM-04 "essentials": activation/OTP, password reset, employer registration)
    Result<Void> sendActivationCode(MobileNumber to, OtpCode code, Language language);    // welcome + code (US-06 AC1, US-29 AC1)
    Result<Void> sendPasswordResetCode(MobileNumber to, OtpCode code, Language language); // also staff set-password (G-XQ-13)
    // email
    Result<Void> sendEmailVerificationLink(EmailAddress to, URI link, Language language);
}
```

Codes never travel in events (G-XQ-43); BC-15 may still send a separate welcome email on #1/#19.

### 5.2 Local records (policy state)

**`UserAccount`** (root, table `user_account`)

| Field | Java type | Notes |
|---|---|---|
| `id` | kernel `UserAccountId(UUID value)` | Generated by IAM (G-XQ-12). Seekers: `JobSeekerId.value = id.value`; staff: `AdminId.value = id.value`. |
| `accountType` | `AccountType` enum `SEEKER, EMPLOYER, STAFF` | |
| `email` | `EmailAddress(String value)` (nullable after purge) | normalized lower-case |
| `mobile` | `MobileNumber(String value)` (nullable after purge) | E.164, `^\+97[02]5[69]\d{7}$` (G-XQ-25) |
| `preferredLanguage` | kernel `Language` | Language of SMS/email texts |
| `status` | `AccountStatus` enum `PENDING_ACTIVATION, ACTIVE, LOCKED, DISABLED, PURGE_PENDING, PURGED` | see state machine |
| `emailVerified` | `boolean` | US-62 AC2 |
| `mobileVerified` | `boolean` | true after activation OTP |
| `mfaEnabled` | `boolean` | US-62 AC3 |
| `failedLoginCount` | `int` | reset on success / unlock |
| `lockedUntil` | `Instant` (nullable) | temporary lock (US-65 AC3) |
| `roles` | `Set<Role>` (kernel) | table `role_assignment` |
| `purgeRequestedAt`, `purgeDueAt` | `Instant` (nullable) | set on #8 (G-EV-06) |
| `purgeCausationEventId` | `UUID` (nullable) | eventId of the first #8, used as `causationId` of the #46 ack |
| `createdAt`, `activatedAt`, `purgedAt` | `Instant` | |
| `version` | `long` | optimistic lock |

```mermaid
stateDiagram-v2
    [*] --> PENDING_ACTIVATION: CreateUserAccount (SEEKER/EMPLOYER)
    [*] --> ACTIVE: CreateStaffAccount (STAFF, G-XQ-13)
    PENDING_ACTIVATION --> ACTIVE: VerifyActivationCode ok / UserAccountActivated #45
    PENDING_ACTIVATION --> [*]: DeleteUnactivatedAccount (compensation, row removed)
    ACTIVE --> LOCKED: failed logins >= threshold / AccountLocked #43
    LOCKED --> ACTIVE: lockedUntil passed / UnlockAccount (admin)
    ACTIVE --> DISABLED: DisableUserAccount (BC-14)
    LOCKED --> DISABLED: DisableUserAccount
    DISABLED --> ACTIVE: EnableUserAccount (BC-14)
    PENDING_ACTIVATION --> PURGE_PENDING: StartIdentityPurge (#8)
    ACTIVE --> PURGE_PENDING: StartIdentityPurge (#8)
    LOCKED --> PURGE_PENDING: StartIdentityPurge (#8)
    DISABLED --> PURGE_PENDING: StartIdentityPurge (#8)
    PURGE_PENDING --> PURGED: CompleteIdentityPurge (purgeDueAt reached) / SeekerDataPurged(IAM) #46
    PURGED --> [*]
```

`LOCKED → ACTIVE` on expiry is evaluated lazily at the next login (`LockoutPolicy.isLocked(now)`), no scheduler. `PURGE_PENDING → PURGED` is driven by `IdentityPurgeScheduler` (every minute, §7; package `infrastructure.messaging`, P3-BC01-DEV).

**`OtpChallenge`** (root, table `otp_challenge`)

| Field | Java type | Notes |
|---|---|---|
| `id` | `OtpChallengeId(UUID value)` | |
| `userAccountId` | `UserAccountId` | |
| `purpose` | `OtpPurpose` enum `ACCOUNT_ACTIVATION, PASSWORD_RESET, EMAIL_VERIFICATION, MFA_LOGIN` | `MFA_LOGIN` (P3-BC01-DEV): the short-lived challenge behind `LogIn`'s `mfaChallengeToken`, consumed by `VerifyMfaCode`; module-local, never in an event |
| `secretHash` | `String` | bcrypt of code / token; plain value never stored |
| `issuedAt`, `expiresAt` | `Instant` | TTL from `OtpPolicy` |
| `attemptCount`, `maxAttempts` | `int` | |
| `consumedAt`, `invalidatedAt` | `Instant` (nullable) | |

```mermaid
stateDiagram-v2
    [*] --> OPEN: issue
    OPEN --> CONSUMED: correct code before expiresAt
    OPEN --> INVALIDATED: attempts == maxAttempts / newer challenge issued / purge start
    OPEN --> EXPIRED: now > expiresAt (derived)
    CONSUMED --> [*]
    INVALIDATED --> [*]
    EXPIRED --> [*]
```

**`UserSession`** (table `user_session`): `SessionId(UUID)`, `userAccountId`, `createdAt`, `lastSeenAt`, `idleExpiresAt`, `mfaVerified: boolean`, `endedAt?`, `endReason?: SessionEndReason {LOGOUT, IDLE_TIMEOUT, REVOKED}`. Token carries `sid` claim; the session record is authoritative for idle timeout, so the policy is adapter-independent.

**`MfaEnrollmentTicket`** (entity owned by `UserAccount`, not an `AggregateRoot`; written in the account's transaction under the Foundations §6.2 named exception, P3-BC01-B1 / P3-BC01-DEV; table `mfa_enrollment_ticket`): `ticketId UUID`, `userAccountId`, `tokenHash`, `issuedAt`, `expiresAt` (10 min), `consumedAt?`. Issued by `LogIn` when a user with an administrative role has no MFA enrolled (first staff login, G-XQ-13); only usable on the first-login enrollment endpoints.

**`AccessLogEntry`** (append-only, table `access_log_entry`): `AccessLogEntryId(UUID)`, `occurredAt: Instant`, `eventType: AccessEventType`, `userAccountId?: UserAccountId`, `actorId?: UserAccountId` (admin or owner who acted; null for SYSTEM), `sourceIp?: InetAddress`, `userAgent?: String(≤256)`, `outcome: {SUCCESS, FAILURE}`, `detailCode?: String` (an error code, never free text).
`AccessEventType`: `LOGIN_SUCCEEDED, LOGIN_FAILED, LOGOUT, SESSION_EXPIRED, ACCOUNT_LOCKED, ACCOUNT_UNLOCKED, ACCOUNT_DISABLED, ACCOUNT_ENABLED, PERMISSION_DENIED, OTP_VERIFIED, OTP_FAILED, PASSWORD_CHANGED, PASSWORD_RESET_REQUESTED, PASSWORD_RESET_COMPLETED, PASSWORD_RESET_TRIGGERED_BY_ADMIN, MFA_ENABLED, MFA_FAILED, ROLE_ASSIGNED, ROLE_REVOKED, EMAIL_VERIFIED, STAFF_ACCOUNT_CREATED, UNACTIVATED_ACCOUNT_DELETED, ACCOUNT_PURGE_STARTED, ACCOUNT_PURGED`.

### 5.3 Value objects

| VO | Fields (Java types) | Validation |
|---|---|---|
| `LoginIdentity` | `EmailAddress email`, `MobileNumber mobile` | both required at creation |
| `MobileNumber` | `String value` | `static Result<MobileNumber> of(String)`: trimmed, matches `^\+97[02]5[69]\d{7}$` else `IDENTITY_ACCESS_INVALID_MOBILE` (G-XQ-25) |
| `EmailAddress` | `String value` | lower-cased, ≤ 254, one `@`, else `IDENTITY_ACCESS_INVALID_EMAIL` |
| `LoginName` | `String value` | resolves to email if it contains `@`, else mobile |
| `RawPassword` | `char[] value` | never logged, `toString()` returns `"***"` |
| `OtpCode` | `String value` | 6 digits; `toString()` masked |
| `PasswordPolicy` | `int minLength`, `boolean requireUpper`, `requireLower`, `requireDigit`, `requireSymbol` | `minLength ≥ 8` |
| `LockoutPolicy` | `int maxFailedAttempts`, `Duration lockDuration` | > 0 |
| `OtpPolicy` | `int codeLength` (fixed 6), `Duration ttl`, `int maxAttempts`, `Duration resendMinInterval`, `int maxResendsPerHour`, `Duration resetCodeTtl`, `Duration emailLinkTtl` | > 0 |
| `SessionPolicy` | `Duration idleTimeout`, `Duration warningBefore` | `warningBefore < idleTimeout` |
| `MfaPolicy` | `boolean requiresMfa(Set<Role>)` = any `Role.isAdministrative()` | fixed (G-XQ-14), not a setting |
| `PurgePolicy` | `Duration contactGrace` | 0–1440 min |
| `IssuedTokens` | `String accessToken`, `String idToken`, `Instant expiresAt` | OIDC JWT |
| `PasswordPolicyViolation` | `List<PasswordRule> failedRules` | for error detail |

Default setting values: §11 key table (BC01-Q04 resolution).

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC01-01 | Email and mobile are each unique across non-purged user accounts. | `CreateUserAccountHandler` + unique partial indexes | US-05 AC2 |
| INV-BC01-02 | A new or changed password must satisfy the **current** `PasswordPolicy`; existing passwords are not re-validated when rules change. | `PasswordPolicy.check` in `CreateUserAccount`, `ChangePassword`, `ResetPassword` | US-63 AC1, AC3; US-05 AC3 |
| INV-BC01-03 | A `PENDING_ACTIVATION` account cannot obtain a session. | `UserAccount.canLogIn()` | US-06 AC4 |
| INV-BC01-04 | `PENDING_ACTIVATION → ACTIVE` only via a correct, unexpired, unconsumed `ACCOUNT_ACTIVATION` challenge; on success `UserAccountActivated` (#45) is written to the outbox in the same transaction. | `UserAccount.activate`, `OtpChallenge.verify` | US-06 AC2, US-29 AC2, Q-GAP-01 |
| INV-BC01-05 | An OTP challenge is single use, expires at `expiresAt`, and is invalidated after `maxAttempts` wrong codes or when a newer challenge of the same purpose is issued. Only one OPEN challenge per (account, purpose). | `OtpChallenge` | US-06 AC3, US-29 AC2, US-65 AC2 |
| INV-BC01-06 | Code resends respect `resendMinInterval` and `maxResendsPerHour`. | `OtpResendPolicy` | US-06 AC3, US-29 AC2 |
| INV-BC01-07 | After `maxFailedAttempts` consecutive failed logins the account is `LOCKED` until `lockedUntil`; a correct password is refused while locked; `AccountLocked` (#43) is published once per lock. An IdP outage (`IDENTITY_ACCESS_PROVIDER_UNAVAILABLE`) is not a failed attempt and never counts toward lockout (P3-BC01-MUT-T2b). | `UserAccount.recordFailedLogin`, `LockoutPolicy` | US-65 AC3, NFR-26 |
| INV-BC01-08 | Responses to login failure, reset request and resend never reveal whether an account exists for a login name (same code, same status, same body). | `AccountEnumerationGuard` (application) | US-65 AC4 |
| INV-BC01-09 | A user holding any administrative role cannot get a full session without TOTP enrolled and verified; without enrollment, `LogIn` returns only an `MfaEnrollmentTicket`. | `MfaPolicy`, `LogInHandler` | US-62 AC3, NFR-22, G-XQ-14 |
| INV-BC01-10 | A session whose `idleExpiresAt < now` is rejected (`IDENTITY_ACCESS_SESSION_EXPIRED`) and ended with `IDLE_TIMEOUT`. Activity or explicit extension moves `idleExpiresAt = now + idleTimeout`. | `UserSession`, `SessionPolicy`, `IdentitySessionFilter` | US-64 AC1, AC2 |
| INV-BC01-11 | Roles are read from `role_assignment` on every authenticated request (request-scoped cache only), so a role change takes effect on the user's next request. | `IdentitySessionFilter` feeding the kernel `Actor` (Appendix C-1) | US-60 AC3 |
| INV-BC01-12 | `SEEKER` accounts hold exactly `JOB_SEEKER`; `EMPLOYER` accounts hold at most one of `EMPLOYER_OWNER` / `EMPLOYER_RECRUITER` (zero after `revokeEmployerRole`); administrative roles only on `STAFF` accounts; `PARTNER` only on `STAFF`-created partner users (no Phase 1 endpoint needs it, G-XQ-13). | `RoleAssignmentPolicy` | US-60 AC2, DoD-5 |
| INV-BC01-13 | Access log entries are append-only: no update or delete path in code; DB trigger rejects `UPDATE`/`DELETE`. Rows older than `identity-access.access-log-retention-days` are dropped by partition (G-XQ-16). | `AccessLogRepository`, trigger, retention job | US-66 AC2 |
| INV-BC01-14 | Passwords, OTP codes, reset codes and email tokens never appear in access log rows, events, exceptions or application logs. Sole exception: the `LoggingMessageSender` stub (profiles `local`/`docker`/`it`, Foundations §7.3). | `RawPassword`/`OtpCode` masking, `detailCode` only, log-capture test | US-66 AC3, NFR-39 |
| INV-BC01-15 | Every login success/failure, logout, session expiry, lock, unlock, disable, enable, permission denial, password reset, role change, staff creation and purge step writes one access log entry with time, user (if known), source IP (if any). | application handlers, `AccessDeniedLogger` | US-66 AC1, US-53 AC3, US-60 AC4 |
| INV-BC01-16 | Login is refused for `DISABLED`, `PURGE_PENDING` and `PURGED` accounts (`IDENTITY_ACCESS_ACCOUNT_DISABLED`). | `UserAccount.canLogIn()` | US-52 AC4 (BC-14), US-16 AC3 |
| INV-BC01-17 | On #8: the account goes to `PURGE_PENDING` at once (sessions revoked, OTPs invalidated, IdP user disabled, `purgeDueAt = now + contactGrace`). When `purgeDueAt` is reached: email and mobile erased, IdP user deleted, status `PURGED`, and exactly one `SeekerDataPurged(context=IAM)` per seeker is written. A repeated #8 (new eventId, STALLED retry) neither restarts the grace period nor duplicates the ack; on an already `PURGED` (or unknown) account it re-publishes the ack. | `StartIdentityPurgeHandler`, `CompleteIdentityPurgeHandler`, inbox | US-16 AC3, TD §16.1, G-EV-06, G-XQ-18 |
| INV-BC01-18 | Event payloads carry IDs, enums and timestamps only (no email, mobile, name). | event records | NFR-39, TD §2 rule 7 |
| INV-BC01-19 | `deleteUnactivatedAccount` removes only `PENDING_ACTIVATION` accounts (row, roles, OTPs, IdP user); on any other status it fails `IDENTITY_ACCESS_INVALID_TRANSITION`; an unknown id succeeds (idempotent compensation). | `DeleteUnactivatedAccountHandler` | XR-13a |
| INV-BC01-20 | `grantEmployerRole` / `revokeEmployerRole` accept only `EMPLOYER_OWNER` / `EMPLOYER_RECRUITER` on an `ACTIVE` `EMPLOYER` account, and only from a SYSTEM or employer caller via BC-05 (never from a REST endpoint). | `RoleAssignmentPolicy`, handler | XR-13b, G-XQ-13 |
| INV-BC01-21 | `ContactLookup.findContact` returns contact data for every status except `PURGED` (so NTF can snapshot during `PURGE_PENDING`). | `ContactLookupService` | G-EV-06, Q-GAP-05 |
| INV-BC01-22 | A user whose MFA is enabled can start TOTP re-enrollment only with a valid, unreplayed current TOTP code. Without it no pending secret is created and the confirmed factor stays active. A wrong or replayed code counts as a failed MFA attempt (INV-BC01-07). The admin recovery path is the only way to replace a lost factor. | `EnrollMfaHandler`, `ExternalIdentityProvider.verifyTotp` (last-step replay guard) | G-W1-BC01-REENROLL, US-62 AC3, NFR-22 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `PasswordPolicy` | Policy (VO) | `Result<Void> check(RawPassword p)` | Returns `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` with `failedRules` |
| `LockoutPolicy` | Policy (VO) | `boolean shouldLock(int failedCount)`; `Instant lockUntil(Instant now)`; `boolean isLocked(Instant lockedUntil, Instant now)` | INV-BC01-07 |
| `OtpPolicy` / `OtpResendPolicy` | Policy | `Result<Void> mayResend(List<Instant> recentIssues, Instant now)` | INV-BC01-06 |
| `SessionPolicy` | Policy | `Instant nextIdleExpiry(Instant now)`; `Instant warnAt(Instant idleExpiresAt)` | INV-BC01-10 |
| `MfaPolicy` | Policy | `boolean requiresMfa(Set<Role> roles)` | any `Role.isAdministrative()` (INV-BC01-09) |
| `PurgePolicy` | Policy | `Instant dueAt(Instant now)` | `now + contactGrace` (INV-BC01-17) |
| `RoleAssignmentPolicy` | Specification | `Result<Void> canAssign(AccountType t, Set<Role> current, Role r, CallerKind caller)` | INV-BC01-12, INV-BC01-20 → `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE` |
| `AccountEnumerationGuard` | Application service | `<T> T uniform(Supplier<T> realPath, Supplier<T> decoyPath)` | Same response and comparable timing for known/unknown login names (INV-BC01-08) |
| `SecuritySettingsProvider` | Application service | `PasswordPolicy password()`, `LockoutPolicy lockout()`, `OtpPolicy otp()`, `SessionPolicy session()`, `PurgePolicy purge()`, `Duration accessLogRetention()` | Reads `security_setting`; updated by `ApplySecuritySetting` from #39 |
| `IdentityPurgeScheduler` | Infrastructure (scheduled, every 60 s; `org.jobsite.identityaccess.infrastructure.messaging`, P3-BC01-DEV) | `void run()` | Selects `PURGE_PENDING` accounts with `purgeDueAt ≤ now` (batch 50) and sends one `CompleteIdentityPurge` per account (one transaction each) |
| `AccessLogRetentionScheduler` | Infrastructure (scheduled, daily; `org.jobsite.identityaccess.infrastructure.messaging`, P3-BC01-DEV) | `void run()` | INV-BC01-13 / G-XQ-16 (P3-BC01-B2): creates the next monthly `access_log_entry` partitions ahead and drops partitions wholly older than `identity-access.access-log-retention-days`; DDL failures are logged at ERROR, not swallowed |
| `BootstrapAdminInitializer` | Infrastructure (startup) | `void ensureBootstrapAdmin()` | If no account holds `ADMIN`, creates one STAFF account from `jobsite.identity-access.bootstrap-admin.email/mobile` and sends a set-password code (G-XQ-13); no-op otherwise |
| `UserAccountFactory` | Factory | `UserAccount create(AccountType, LoginIdentity, Language, Role initialRole, Clock)` | Status `PENDING_ACTIVATION` (SEEKER/EMPLOYER) or `ACTIVE` (STAFF) |
| `OtpChallengeFactory` | Factory | `IssuedChallenge issue(UserAccountId, OtpPurpose, OtpPolicy, OtpCodeGenerator, SecretHasher, Clock)` | returns challenge + plain code (code only passed to `IdentityMessageSender`) |

---

## §8 Events

Envelope: Tactical Design §2.1 (`eventId, eventType, version=1, occurredAt, aggregateType, aggregateId, correlationId, causationId, payload`). Versioning: **additive-only** (Q-PROC-01). Kernel typed IDs in payloads (Foundations §3.8, G-XQ-44).

### §8.1 Published

| Event | # | Trigger command | Payload (Java record fields) | aggregateType / aggregateId (partition) |
|---|---|---|---|---|
| `AccountLocked` | 43 | `LogIn` / `VerifyMfaCode` (failed attempt reaching threshold) | `record AccountLocked(UserAccountId userAccountId, Instant lockedAt)` | `UserAccount` / `userAccountId` |
| `UserAccountActivated` | 45 | `VerifyActivationCode` | `record UserAccountActivated(UserAccountId userAccountId, AccountType accountType /* SEEKER, EMPLOYER */, Instant activatedAt)` | `UserAccount` / `userAccountId` |
| `SeekerDataPurged` | 46 | `CompleteIdentityPurge` (after the #8 grace period) | **BC-04 record** `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context = IAM, Instant purgedAt)`; `jobSeekerId = new JobSeekerId(userAccountId.value())` | `JobSeeker` / `jobSeekerId` (defined by BC-04); `causationId` = first #8 eventId |

Records #43 and #45 live in `org.jobsite.identityaccess.contracts.events`. `AccountType` (`enum AccountType { SEEKER, EMPLOYER, STAFF }`) also lives in `org.jobsite.identityaccess.contracts.events` (CX-01): it is part of the #45 payload, and subscribers' `application` layers may import `contracts.events` but not `contracts.api` (R10). The API record `CreateUserAccountRequest` imports it from `events`. Javadoc on the enum: `STAFF` is never published in #45 (staff accounts are created `ACTIVE`); #45 subscribers compare by equality (`== SEEKER`, `== EMPLOYER`) and ignore every other value. Adding a constant to `AccountType` is a breaking change of #45 (new `UserAccountActivatedV2`, CX-07, Foundations §6.5 item 7). IAM keeps **no** copy of `SeekerDataPurged` / `PurgeContext` (XR-01); its `application` layer imports the BC-04 contracts (already needed for #8), so BC-01 `contracts` gain no dependency.
Not published (CSV lists them, Event Map does not; G-XQ-37): `UserAuthenticated`, `PasswordReset`. No login/session events (G-EV-07).

### §8.2 Consumed

| Event | # | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|---|
| `AccountDeletionRequested` | 8 | BC-04 JSP | `StartIdentityPurge(jobSeekerId, eventId)`: disable login now; schedule `CompleteIdentityPurge` at `now + identity-access.deletion-contact-grace-minutes` (G-EV-06) | `eventId` in `identity_access.inbox`; account already `PURGE_PENDING` → no-op; `PURGED` or unknown → re-publish ack (safe) |
| `SystemSettingChanged` | 39 | BC-14 BO | `ApplySecuritySetting(settingKey, newValue, eventId)` for keys starting `identity-access.`; other keys ignored; unknown `identity-access.*` keys logged and ignored | `eventId` in inbox |

Not consumed, by decision: #48 `JobSeekerReactivated` and #51 `EmployerReactivated` (BC-14 re-enables logins synchronously via `enableUserAccount`, G-XQ-11, G-EV-01, G-EV-04); #53 `AccountDeletionCompleted` (NTF only; IAM's grace period exists so that NTF's #8 contact snapshot succeeds, G-EV-06).

---

## §9 Integration

### §9.1 Events consumed → handler

| Event | Handler class |
|---|---|
| `AccountDeletionRequested` (#8) | `org.jobsite.identityaccess.application.subscriber.AccountDeletionRequestedSubscriber` → `StartIdentityPurgeHandler` |
| `SystemSettingChanged` (#39) | `org.jobsite.identityaccess.application.subscriber.SystemSettingChangedSubscriber` → `ApplySecuritySettingHandler` |
| (scheduled) | `org.jobsite.identityaccess.infrastructure.messaging.IdentityPurgeScheduler` → `CompleteIdentityPurgeHandler` (package per P3-BC01-DEV; Foundations N01 allowed set) |

### §9.2 APIs called

IAM calls no other module synchronously (wave 1). Outbound calls are to external systems only, through the ports in §5.1 (`ExternalIdentityProvider`, `IdentityMessageSender`). The caller identity comes from the kernel `CurrentUser.actor()`; IAM does not consume a `CurrentUser` from any module.

### §9.3 Public API exposed (`org.jobsite.identityaccess.contracts.api`)

Uses kernel `org.jobsite.buildingblocks.sharedkernel.{UserAccountId, Role, Language}` and `org.jobsite.buildingblocks.domain.Result` (R3 as amended by G-XQ-02).

```java
public interface IdentityProvider {
    // provisioning (BC-04, BC-05)
    Result<UserAccountId> createUserAccount(CreateUserAccountRequest request);
    Result<Void> deleteUnactivatedAccount(UserAccountId id);              // compensation; INVALID_TRANSITION once activated (XR-13a)
    // employer roles (BC-05 AddMember / RemoveMember; system caller, XR-13b)
    Result<Void> grantEmployerRole(UserAccountId target, Role role);      // EMPLOYER_OWNER | EMPLOYER_RECRUITER only
    Result<Void> revokeEmployerRole(UserAccountId target, Role role);
    // admin operations (BC-14 routes these, TD §13.1, G-XQ-11)
    Result<Void> triggerPasswordReset(UserAccountId target, UserAccountId actingAdmin);
    Result<Void> unlockAccount(UserAccountId target, UserAccountId actingAdmin);
    Result<Void> disableUserAccount(UserAccountId target, UserAccountId actingAdmin, String reasonCode);
    Result<Void> enableUserAccount(UserAccountId target, UserAccountId actingAdmin);
    Result<Void> assignRole(UserAccountId target, Role role, UserAccountId actingAdmin);
    Result<Void> revokeRole(UserAccountId target, Role role, UserAccountId actingAdmin);
    List<AccessLogEntryView> recentAccessHistory(UserAccountId target, int limit);   // US-53 AC2
}

public interface ContactLookup {
    Optional<ContactDetails> findContact(UserAccountId userAccountId);   // empty if unknown or PURGED (INV-BC01-21)
}

// DTO records (contracts/api)
public record CreateUserAccountRequest(AccountType accountType, Role initialRole, String email, String mobile,
                                       char[] password, Language preferredLanguage) {}
public record ContactDetails(UserAccountId userAccountId, String email, boolean emailVerified,
                             String mobile, boolean mobileVerified, Language preferredLanguage) {}
public record AccessLogEntryView(UUID entryId, Instant occurredAt, String eventType,
                                 UserAccountId userAccountId, UserAccountId actorId, String sourceIp,
                                 String outcome, String detailCode) {}
// AccountType is imported from org.jobsite.identityaccess.contracts.events (CX-01, §8.1)
```

`actingAdmin` is the admin's `UserAccountId`; BC-14 maps its `AdminId` (`AdminId.value = UserAccountId.value`, G-XQ-12). For `grantEmployerRole` / `revokeEmployerRole` the access-log `actorId` is taken from the current `MessageContext` actor (the OWNER who ran `AddMember`), or null for SYSTEM.

Errors: `createUserAccount`: `IDENTITY_ACCESS_EMAIL_TAKEN`, `IDENTITY_ACCESS_MOBILE_TAKEN`, `IDENTITY_ACCESS_INVALID_EMAIL`, `IDENTITY_ACCESS_INVALID_MOBILE`, `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION`, `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE`, `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE`. `deleteUnactivatedAccount`: `IDENTITY_ACCESS_INVALID_TRANSITION`, `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE`. Employer roles: `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`, `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE`, `IDENTITY_ACCESS_INVALID_TRANSITION` (account not ACTIVE). Admin operations: `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`, `IDENTITY_ACCESS_INVALID_TRANSITION`, `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE`. `disableUserAccount` on a DISABLED account and `enableUserAccount` on an ACTIVE account succeed without change (idempotent for BC-14 per-member loops).

Removed (XR-03): `UserAccountId`, `Role`, `CurrentUser`, `AuthenticatedUser` (now kernel `UserAccountId`, `Role`, `CurrentUser`, `Actor`).
Deferred (G-EV-07): `SessionReader { List<ActiveSessionView> activeSessions(int limit); List<AccessLogEntryView> recentLogins(Instant since, int limit); }`, added additively only if MoL confirms US-61.

Note: TD §15 lists "verify OTP" in `IdentityProvider`. After the #45 decision OTP verification is a public REST endpoint of IAM; no caller module needs it in the Java API.

---

## §10 Commands and queries

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `CreateUserAccount` | `CreateUserAccountRequest` | `Result<UserAccountId>` | see §9.3 | – (activation SMS sent) | internal (BC-04, BC-05) |
| `DeleteUnactivatedAccount` | `DeleteUnactivatedAccountCommand(UserAccountId id)` | `Result<Void>` | `IDENTITY_ACCESS_INVALID_TRANSITION`, `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` | – | internal (BC-04, BC-05 compensation) |
| `CreateStaffAccount` | `CreateStaffAccountCommand(String email, String mobile, Set<Role> roles, Language preferredLanguage, Actor actor)` | `Result<UserAccountId>` | `IDENTITY_ACCESS_EMAIL_TAKEN`, `IDENTITY_ACCESS_MOBILE_TAKEN`, `IDENTITY_ACCESS_INVALID_EMAIL`, `IDENTITY_ACCESS_INVALID_MOBILE`, `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE` | – (set-password SMS sent) | ADMIN |
| `VerifyActivationCode` | `VerifyActivationCodeCommand(String mobile, String code)` | `Result<Void>` | `IDENTITY_ACCESS_OTP_INVALID`, `IDENTITY_ACCESS_OTP_EXPIRED`, `IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED` | `UserAccountActivated` #45 | GUEST |
| `ResendActivationCode` | `ResendActivationCodeCommand(String mobile)` | `Result<Void>` | `IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED` | – | GUEST |
| `RequestEmailVerification` | `RequestEmailVerificationCommand(Actor actor)` | `Result<Void>` | `IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED` | – | any authenticated |
| `VerifyEmail` | `VerifyEmailCommand(String token)` | `Result<Void>` | `IDENTITY_ACCESS_EMAIL_TOKEN_INVALID` | – | GUEST |
| `LogIn` | `LogInCommand(String loginName, char[] password, String sourceIp, String userAgent)` | `Result<LogInOutcome>` (sealed: `Authenticated(IssuedTokens)`, `MfaRequired(String mfaChallengeToken)`, `MfaEnrollmentRequired(String mfaEnrollmentToken)`) | `IDENTITY_ACCESS_INVALID_CREDENTIALS`, `IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED`, `IDENTITY_ACCESS_ACCOUNT_LOCKED`, `IDENTITY_ACCESS_ACCOUNT_DISABLED`, `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (IdP down; not counted toward lockout, P3-BC01-MUT-T2b) | `AccountLocked` #43 (on threshold) | GUEST |
| `VerifyMfaCode` | `VerifyMfaCodeCommand(String mfaChallengeToken, String code)` | `Result<IssuedTokens>` | `IDENTITY_ACCESS_MFA_CODE_INVALID` (counts as failed login), `IDENTITY_ACCESS_ACCOUNT_LOCKED`, `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (IdP down; not counted toward lockout, P3-BC01-MUT-T2b) | `AccountLocked` #43 (on threshold) | GUEST |
| `BeginFirstLoginMfaEnrollment` | `(String mfaEnrollmentToken)` | `Result<MfaEnrollmentView(otpauthUri, secretForManualEntry)>` | `IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID` | – | GUEST (token holder) |
| `CompleteFirstLoginMfaEnrollment` | `(String mfaEnrollmentToken, String code)` | `Result<IssuedTokens>` (`mfaVerified=true`) | `IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID`, `IDENTITY_ACCESS_MFA_CODE_INVALID` | – | GUEST (token holder) |
| `LogOut` | `LogOutCommand(SessionId)` | `Result<Void>` | – | – | authenticated |
| `ExtendSession` | `ExtendSessionCommand(SessionId)` | `Result<SessionView>` | `IDENTITY_ACCESS_SESSION_EXPIRED` | – | authenticated |
| `EnrollMfa` | `EnrollMfaCommand(Actor actor, String currentCode)` (`currentCode` required when `mfaEnabled`, i.e. re-enrollment; ignored for a first enrollment; G-W1-BC01-REENROLL) | `Result<MfaEnrollmentView>` | `IDENTITY_ACCESS_MFA_CODE_INVALID` (current code missing, wrong or replayed; a wrong or replayed code counts as a failed MFA attempt, INV-BC01-07/22; `MFA_FAILED` logged; no pending secret created), `IDENTITY_ACCESS_ACCOUNT_LOCKED` (locked, or locked by this attempt), `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (not counted) | `AccountLocked` #43 (on threshold) | authenticated |
| `ConfirmMfaEnrollment` | `ConfirmMfaEnrollmentCommand(Actor, String code)` | `Result<Void>` | `IDENTITY_ACCESS_MFA_CODE_INVALID` | – | authenticated |
| `ChangePassword` | `ChangePasswordCommand(Actor, char[] current, char[] next)` | `Result<Void>` | `IDENTITY_ACCESS_INVALID_CREDENTIALS`, `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` | – | authenticated |
| `RequestPasswordReset` | `RequestPasswordResetCommand(String loginName)` | `Result<Void>` (always ok) | – | – | GUEST |
| `ResetPassword` | `ResetPasswordCommand(String loginName, String code, char[] newPassword)` | `Result<Void>` | `IDENTITY_ACCESS_RESET_CODE_INVALID`, `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` | – | GUEST |
| `AdminTriggerPasswordReset` | `(UserAccountId target, UserAccountId admin)` | `Result<Void>` | `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND` | – | internal (BC-14, ADMIN) |
| `UnlockAccount` | `(UserAccountId target, UserAccountId admin)` | `Result<Void>` | `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`, `IDENTITY_ACCESS_INVALID_TRANSITION` | – | internal (BC-14, ADMIN) |
| `DisableUserAccount` / `EnableUserAccount` | `(UserAccountId target, UserAccountId admin, String reasonCode)` / `(UserAccountId target, UserAccountId admin)` | `Result<Void>` | `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`, `IDENTITY_ACCESS_INVALID_TRANSITION` (PENDING_ACTIVATION / PURGE_PENDING / PURGED) | – | internal (BC-14: ADMIN, on ban/deactivate/reinstate, G-XQ-11) |
| `AssignRole` / `RevokeRole` | `RoleChangeCommand(UserAccountId target, Role role, UserAccountId admin)` | `Result<Void>` | `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE`, `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND` | – | ADMIN |
| `GrantEmployerRole` / `RevokeEmployerRole` | `EmployerRoleCommand(UserAccountId target, Role role)` | `Result<Void>` | `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`, `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE`, `IDENTITY_ACCESS_INVALID_TRANSITION` | – | internal (BC-05) |
| `RecordPermissionDenied` | `(UserAccountId?, String path, String sourceIp)` | `void` | – | – | internal (security filter) |
| `StartIdentityPurge` | `StartIdentityPurgeCommand(JobSeekerId jobSeekerId, UUID causationEventId)` | `Result<Void>` | `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (retry) | – (or #46 re-publish if already PURGED / unknown) | internal (subscriber #8) |
| `CompleteIdentityPurge` | `CompleteIdentityPurgeCommand(UserAccountId id)` | `Result<Void>` | `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (retry at next run) | `SeekerDataPurged(IAM)` #46 | internal (scheduler) |
| `ApplySecuritySetting` | `(String key, String value, UUID sourceEventId)` | `Result<Void>` | `IDENTITY_ACCESS_SETTING_INVALID` (logged; previous value kept; inbox row marked processed) | – | internal (subscriber #39) |
| Query `GetCurrentSession` | `SessionId` | `Result<SessionView(UserAccountId, Set<Role>, Instant idleExpiresAt, Instant warnAt)>` | `IDENTITY_ACCESS_SESSION_EXPIRED` | – | authenticated |
| Query `GetPasswordPolicy` | – | `PasswordPolicyView(int minLength, boolean requireUpper, requireLower, requireDigit, requireSymbol)` | – | – | GUEST |
| Query `SearchAccessLog` | `AccessLogQuery(UserAccountId?, AccessEventType?, Instant from, Instant to, String sourceIp?, int page, int size)` | kernel `Page<AccessLogEntryView>` | `IDENTITY_ACCESS_INVALID_QUERY` | – | ADMIN |
| Query `FindContact` | `UserAccountId` | `Optional<ContactDetails>` | – | – | internal (BC-15) |
| Query `ListRoles` | – | `List<RoleView(Role role, boolean requiresMfa, Set<AccountType> assignableTo)>` | – | – | ADMIN |

---

## §11 Persistence

Schema `identity_access`. No foreign keys to other schemas.

| Table | Columns (SQL types) | PK | Unique / indexes |
|---|---|---|---|
| `user_account` | `user_account_id uuid`, `account_type varchar(16) not null`, `email varchar(254) null`, `mobile varchar(20) null`, `preferred_language char(2) not null`, `status varchar(24) not null`, `email_verified boolean not null default false`, `mobile_verified boolean not null default false`, `mfa_enabled boolean not null default false`, `failed_login_count int not null default 0`, `locked_until timestamptz null`, `purge_requested_at timestamptz null`, `purge_due_at timestamptz null`, `purge_causation_event_id uuid null`, `created_at timestamptz not null`, `activated_at timestamptz null`, `purged_at timestamptz null`, `version bigint not null` | `user_account_id` | `ux_user_account_email (email) where email is not null`; `ux_user_account_mobile (mobile) where mobile is not null`; `ix_user_account_status (status)`; `ix_user_account_purge_due (purge_due_at) where status = 'PURGE_PENDING'` |
| `role_assignment` | `user_account_id uuid not null references user_account on delete cascade`, `role varchar(32) not null`, `assigned_by uuid null`, `assigned_at timestamptz not null` | (`user_account_id`, `role`) | `ix_role_assignment_role (role)` |
| `otp_challenge` | `challenge_id uuid`, `user_account_id uuid not null references user_account on delete cascade`, `purpose varchar(24) not null`, `secret_hash varchar(100) not null`, `issued_at timestamptz not null`, `expires_at timestamptz not null`, `attempt_count int not null default 0`, `max_attempts int not null`, `consumed_at timestamptz null`, `invalidated_at timestamptz null` | `challenge_id` | `ux_otp_open (user_account_id, purpose) where consumed_at is null and invalidated_at is null`; `ix_otp_issued (user_account_id, purpose, issued_at desc)` |
| `user_session` | `session_id uuid`, `user_account_id uuid not null references user_account`, `created_at timestamptz not null`, `last_seen_at timestamptz not null`, `idle_expires_at timestamptz not null`, `mfa_verified boolean not null`, `ended_at timestamptz null`, `end_reason varchar(16) null` | `session_id` | `ix_session_user (user_account_id) where ended_at is null` |
| `mfa_enrollment_ticket` | `ticket_id uuid`, `user_account_id uuid not null references user_account`, `token_hash varchar(100) not null`, `issued_at timestamptz not null`, `expires_at timestamptz not null`, `consumed_at timestamptz null` | `ticket_id` | `ix_mfa_ticket_user (user_account_id)` |
| `access_log_entry` | `entry_id uuid`, `occurred_at timestamptz not null`, `event_type varchar(40) not null`, `user_account_id uuid null`, `actor_id uuid null`, `source_ip inet null`, `user_agent varchar(256) null`, `outcome varchar(8) not null`, `detail_code varchar(64) null` — range-partitioned by month on `occurred_at` | (`entry_id`, `occurred_at`) | `ix_access_user_time (user_account_id, occurred_at desc)`; `ix_access_type_time (event_type, occurred_at desc)`; `ix_access_time (occurred_at desc)` |
| `security_setting` | `setting_key varchar(96)`, `setting_value varchar(256) not null`, `updated_at timestamptz not null`, `source_event_id uuid null` | `setting_key` | – |
| `local_credential` *(LocalExternalIdentityProvider only)* | `user_account_id uuid references user_account on delete cascade`, `password_hash varchar(100) null`, `totp_secret_enc varchar(256) null`, `totp_confirmed boolean not null default false`, `updated_at timestamptz not null` | `user_account_id` | – |
| `outbox`, `inbox` | created by `db/kernel/V0_1__outbox_inbox.sql` (Foundations §7.4) | | |

**Security setting keys** (G-XQ-15; seeded by IAM V3 as local defaults and by BC-14 as the admin-editable source; BC-14 must seed exactly this list, Appendix C-2):

| Key | Type | Range | Default | Used by |
|---|---|---|---|---|
| `identity-access.password-min-length` | INTEGER | 8–64 | 8 | `PasswordPolicy` |
| `identity-access.password-require-upper` | BOOLEAN | – | true | `PasswordPolicy` |
| `identity-access.password-require-lower` | BOOLEAN | – | true | `PasswordPolicy` |
| `identity-access.password-require-digit` | BOOLEAN | – | true | `PasswordPolicy` |
| `identity-access.password-require-symbol` | BOOLEAN | – | false | `PasswordPolicy` |
| `identity-access.lockout-max-failed-attempts` | INTEGER | 3–20 | 5 | `LockoutPolicy` |
| `identity-access.lockout-duration-minutes` | INTEGER | 1–1440 | 15 | `LockoutPolicy` |
| `identity-access.otp-expiry-minutes` | INTEGER | 1–30 | 5 | `OtpPolicy.ttl` (same key as BC-14 seed) |
| `identity-access.otp-max-attempts` | INTEGER | 1–10 | 5 | `OtpPolicy` |
| `identity-access.otp-resend-min-interval-seconds` | INTEGER | 30–600 | 60 | `OtpResendPolicy` |
| `identity-access.otp-max-resends-per-hour` | INTEGER | 1–20 | 5 | `OtpResendPolicy` |
| `identity-access.reset-code-expiry-minutes` | INTEGER | 5–60 | 10 | `OtpPolicy.resetCodeTtl` |
| `identity-access.email-link-expiry-hours` | INTEGER | 1–168 | 24 | `OtpPolicy.emailLinkTtl` |
| `identity-access.session-timeout-minutes` | INTEGER | 5–240 | 30 | `SessionPolicy.idleTimeout` (same key as BC-14 seed) |
| `identity-access.session-warning-seconds` | INTEGER | 30–600 | 120 | `SessionPolicy.warningBefore` |
| `identity-access.deletion-contact-grace-minutes` | INTEGER | 0–1440 | 60 | `PurgePolicy` (G-EV-06) |
| `identity-access.access-log-retention-days` | INTEGER | 30–3650 | 365 | retention job (G-XQ-16) |

Application properties (not system settings): `jobsite.identity-access.bootstrap-admin.email`, `jobsite.identity-access.bootstrap-admin.mobile`, `jobsite.identity-access.public-base-url` (email verification link).

**Flyway outline**
- `V1__identity_access_init.sql` — tables above, indexes (outbox/inbox come from `db/kernel`).
- `V2__access_log_immutable.sql` — `create function identity_access.reject_change() ... raise exception 'access_log_entry is append-only'`; `before update or delete on access_log_entry for each row execute function ...` (partition drop by the retention job is DDL, not row delete).
- `V3__seed_security_settings.sql` — the 17 keys above with their defaults.
- No bootstrap-admin migration: `BootstrapAdminInitializer` creates it at startup in every environment (G-XQ-13).

---

## §12 REST endpoints

All under `/api/v1`, JSON camelCase, errors RFC 7807 with `code`. Missing/invalid credentials → 401 `COMMON_UNAUTHENTICATED`; wrong role → 403 `COMMON_FORBIDDEN`; administrative role without MFA → 403 `COMMON_MFA_REQUIRED` (Foundations §8.2, §8.4; XR-39).

| Method | Path | Role | Request DTO | Response DTO | Success | Errors (status → code) |
|---|---|---|---|---|---|---|
| POST | `/sessions` | GUEST | `LogInRequest(loginName, password)` | `LogInResponse(accessToken, idToken, expiresAt, mfaRequired, mfaChallengeToken, mfaEnrollmentRequired, mfaEnrollmentToken)` | 201 | 401 `IDENTITY_ACCESS_INVALID_CREDENTIALS`; 403 `IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED`; 403 `IDENTITY_ACCESS_ACCOUNT_DISABLED`; 423 `IDENTITY_ACCESS_ACCOUNT_LOCKED`; 503 `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (P3-BC01-MUT-T2b) |
| POST | `/sessions/mfa-verifications` | GUEST | `MfaVerificationRequest(mfaChallengeToken, code)` | `LogInResponse` | 201 | 401 `IDENTITY_ACCESS_MFA_CODE_INVALID`; 423 `IDENTITY_ACCESS_ACCOUNT_LOCKED`; 503 `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (P3-BC01-MUT-T2b) |
| POST | `/sessions/mfa-enrollments` | GUEST (enrollment token) | `FirstLoginEnrollmentRequest(mfaEnrollmentToken)` | `MfaEnrollmentResponse(otpauthUri, secretForManualEntry)` | 201 | 401 `IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID` |
| POST | `/sessions/mfa-enrollments/confirmations` | GUEST (enrollment token) | `FirstLoginEnrollmentConfirmation(mfaEnrollmentToken, code)` | `LogInResponse` | 201 | 401 `IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID`; 400 `IDENTITY_ACCESS_MFA_CODE_INVALID` |
| GET | `/sessions/current` | authenticated | – | `SessionResponse(userAccountId, roles, idleExpiresAt, warnAt)` | 200 | 401 `IDENTITY_ACCESS_SESSION_EXPIRED` |
| POST | `/sessions/current/extensions` | authenticated | – | `SessionResponse` | 200 | 401 `IDENTITY_ACCESS_SESSION_EXPIRED` |
| DELETE | `/sessions/current` | authenticated | – | – | 204 | 401 `COMMON_UNAUTHENTICATED` |
| POST | `/account-activations` | GUEST | `ActivationRequest(mobile, code)` | – | 204 | 400 `IDENTITY_ACCESS_OTP_INVALID`; 410 `IDENTITY_ACCESS_OTP_EXPIRED`; 429 `IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED` |
| POST | `/account-activations/resends` | GUEST | `ResendRequest(mobile)` | – | 202 | 429 `IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED` |
| POST | `/email-verifications/requests` | authenticated | – | – | 202 | 429 `IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED` |
| POST | `/email-verifications` | GUEST | `EmailVerificationRequest(token)` | – | 204 | 400 `IDENTITY_ACCESS_EMAIL_TOKEN_INVALID` |
| POST | `/password-reset-requests` | GUEST | `PasswordResetRequest(loginName)` | – | 202 (always) | – |
| POST | `/password-resets` | GUEST | `PasswordResetConfirmation(loginName, code, newPassword)` | – | 204 | 400 `IDENTITY_ACCESS_RESET_CODE_INVALID`; 422 `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` |
| PUT | `/users/me/password` | authenticated | `ChangePasswordRequest(currentPassword, newPassword)` | – | 204 | 401 `IDENTITY_ACCESS_INVALID_CREDENTIALS`; 422 `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` |
| POST | `/users/me/mfa-enrollments` | authenticated | `MfaEnrollmentStartRequest(currentCode)`. `currentCode` is required when MFA is already enabled (re-enrollment, G-W1-BC01-REENROLL). For a first enrollment the body may be empty or omitted; `currentCode` is ignored. | `MfaEnrollmentResponse(otpauthUri, secretForManualEntry)` | 201 | 400 `IDENTITY_ACCESS_MFA_CODE_INVALID` (missing, wrong or replayed current code; mapped locally to 400 as on the confirmation endpoint); 423 `IDENTITY_ACCESS_ACCOUNT_LOCKED`; 503 `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` |
| POST | `/users/me/mfa-enrollments/confirmations` | authenticated | `MfaConfirmationRequest(code)` | – | 204 | 400 `IDENTITY_ACCESS_MFA_CODE_INVALID` |
| GET | `/password-policy` | GUEST | – | `PasswordPolicyResponse(minLength, requireUpper, requireLower, requireDigit, requireSymbol)` | 200 | – |
| GET | `/admin/access-log-entries` | ADMIN | query `userAccountId, eventType, from, to, sourceIp, page, size` | `Page<AccessLogEntryResponse>` | 200 | 400 `IDENTITY_ACCESS_INVALID_QUERY`; 403 `COMMON_FORBIDDEN` / `COMMON_MFA_REQUIRED` |
| GET | `/admin/roles` | ADMIN | – | `List<RoleResponse>` | 200 | 403 |
| PUT | `/admin/user-accounts/{userAccountId}/roles/{role}` | ADMIN | – | – | 204 | 404 `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`; 422 `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE` |
| DELETE | `/admin/user-accounts/{userAccountId}/roles/{role}` | ADMIN | – | – | 204 | 404; 422 |
| POST | `/admin/staff-accounts` | ADMIN | `CreateStaffAccountRequest(email, mobile, roles, preferredLanguage)` | `{userAccountId}` | 201 | 400 `IDENTITY_ACCESS_INVALID_EMAIL` / `IDENTITY_ACCESS_INVALID_MOBILE`; 409 `IDENTITY_ACCESS_EMAIL_TAKEN` / `IDENTITY_ACCESS_MOBILE_TAKEN`; 422 `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE` |

Admin endpoints moved under `/api/v1/admin/…` (Foundations §3.6) so the kernel `AdminMfaFilter` covers them. Unlock, admin-triggered reset, disable/enable and employer-role grant/revoke have **no IAM REST endpoint**: BC-14 / BC-05 expose the user-facing actions and call `IdentityProvider` (TD §13.1). Any 403 from any module is logged as `PERMISSION_DENIED` by `AccessDeniedLogger`.

---

## §13 Test cases

### §13.1 Unit (domain / policies)

| ID | Given | When | Then | Trace |
|---|---|---|---|---|
| T-BC01-U01 | `PasswordPolicy(min 8, upper, lower, digit)` | check `"abc"` | violation lists MIN_LENGTH, UPPER, DIGIT | INV-02 |
| T-BC01-U02 | same policy | check `"Abcdefg1"` | ok | INV-02 |
| T-BC01-U03 | open activation challenge, expiresAt = now+5m | verify correct code at now+1m | CONSUMED | INV-05 |
| T-BC01-U04 | open challenge | verify correct code at now+6m | `OTP_EXPIRED`, not consumed | INV-05 |
| T-BC01-U05 | open challenge, maxAttempts 5, 4 wrong attempts | 5th wrong code | `OTP_ATTEMPTS_EXCEEDED`, INVALIDATED | INV-05 |
| T-BC01-U06 | consumed challenge | verify same code again | `OTP_INVALID` | INV-05 |
| T-BC01-U07 | resend issued 30 s ago, minInterval 60 s | mayResend | `OTP_RESEND_RATE_LIMITED` | INV-06 |
| T-BC01-U08 | 5 issues in last hour, max 5 | mayResend | `OTP_RESEND_RATE_LIMITED` | INV-06 |
| T-BC01-U09 | account ACTIVE, failed 4, threshold 5 | recordFailedLogin | LOCKED, lockedUntil = now+15m, one `AccountLocked` raised | INV-07 |
| T-BC01-U10 | LOCKED until now+10m | canLogIn at now | false | INV-07 |
| T-BC01-U11 | LOCKED until now−1s | canLogIn | true, failed count reset on success | INV-07 |
| T-BC01-U12 | PENDING_ACTIVATION | canLogIn | false (`ACCOUNT_NOT_ACTIVATED`) | INV-03 |
| T-BC01-U13 | PENDING_ACTIVATION | activate | ACTIVE, `UserAccountActivated(userAccountId, accountType, now)` raised | INV-04 |
| T-BC01-U14 | ACTIVE | activate | `INVALID_TRANSITION` | INV-04 |
| T-BC01-U15 | roles {CONTENT_EDITOR} | `MfaPolicy.requiresMfa` | true; roles {JOB_SEEKER} → false; {EMPLOYER_OWNER} → false | INV-09 |
| T-BC01-U16 | session idleExpiresAt = now−1s | check | expired | INV-10 |
| T-BC01-U17 | SEEKER account | `canAssign(ADMIN)` | `ROLE_NOT_ASSIGNABLE` | INV-12 |
| T-BC01-U18 | `RawPassword`, `OtpCode` | `toString()` | `"***"` | INV-14 |
| T-BC01-U19 | DISABLED / PURGE_PENDING / PURGED | canLogIn | false | INV-16 |
| T-BC01-U20 | ACTIVE, grace 60 min | `startPurge(now)` | PURGE_PENDING, `purgeDueAt = now+60m`, email/mobile still present | INV-17 |
| T-BC01-U21 | PURGE_PENDING | `completePurge(now)` | PURGED, email/mobile null, `purgedAt = now` | INV-17 |
| T-BC01-U22 | PURGE_PENDING, due at T | `startPurge(T−10m)` again | no change (due stays T) | INV-17 |
| T-BC01-U23 | `MobileNumber.of` | `"+970599123456"`, `"+972569123456"` / `"+970499123456"`, `"0599123456"`, `"+97059912345"` | ok / `INVALID_MOBILE` ×3 | AC-38, G-XQ-25 |
| T-BC01-U24 | EMPLOYER account with no role | `canAssign(EMPLOYER_RECRUITER, SYSTEM)`; `canAssign(ADMIN, SYSTEM)`; EMPLOYER with OWNER → `canAssign(RECRUITER)` | ok; `ROLE_NOT_ASSIGNABLE`; `ROLE_NOT_ASSIGNABLE` (one employer role at a time) | INV-12, INV-20 |
| T-BC01-U25 | ACTIVE account | `deleteUnactivated` | `INVALID_TRANSITION` | INV-19 |

### §13.2 Application (handlers with port test doubles)

Test doubles: `FakeExternalIdentityProvider`, `RecordingMessageSender`, `FixedOtpCodeGenerator("123456")`, fixed `Clock`, in-memory repositories, `RecordingOutbox`, `FakeMessageContextHolder`.

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC01-A01 | `createUserAccount(SEEKER, JOB_SEEKER, valid)` | account PENDING_ACTIVATION; IdP `createUser` called; `sendActivationCode(mobile, "123456", lang)` (SMS) once; no email; no event | AC-01, AC-42 |
| T-BC01-A02 | email already used | `EMAIL_TAKEN`, IdP not called, no SMS | AC-02 |
| T-BC01-A03 | mobile already used | `MOBILE_TAKEN` | AC-02 |
| T-BC01-A04 | weak password | `PASSWORD_POLICY_VIOLATION` with failed rules | AC-03 |
| T-BC01-A05 | `VerifyActivationCode` correct | ACTIVE, mobileVerified; outbox has `UserAccountActivated(UserAccountId, SEEKER, now)` with `aggregateId = userAccountId` | AC-04 |
| T-BC01-A06 | wrong code | `OTP_INVALID`; attemptCount+1; no event | AC-05 |
| T-BC01-A07 | unknown mobile | `OTP_INVALID` (same as wrong code) | AC-05, INV-08 |
| T-BC01-A08 | resend after expiry | old challenge INVALIDATED, new SMS | AC-06 |
| T-BC01-A09 | resend within interval | `OTP_RESEND_RATE_LIMITED` | AC-07 |
| T-BC01-A10 | `LogIn` pending account, correct password | `ACCOUNT_NOT_ACTIVATED`; access log LOGIN_FAILED | AC-08 |
| T-BC01-A11 | `LogIn` by email, then by mobile | tokens issued both times; session row; LOGIN_SUCCEEDED logged | AC-09 |
| T-BC01-A12 | 5 wrong passwords | 5th → LOCKED; outbox `AccountLocked(userAccountId, lockedAt)` exactly once; 6th with correct password → `ACCOUNT_LOCKED` | AC-19 |
| T-BC01-A13 | `LogIn` unknown login name vs wrong password | identical `Result` error code and message | AC-20 |
| T-BC01-A14 | `LogIn` STAFF user with ADMIN role, MFA not enrolled | outcome `MfaEnrollmentRequired(token)`, no tokens; `BeginFirstLoginMfaEnrollment(token)` → otpauth URI; `CompleteFirstLoginMfaEnrollment(token, valid code)` → tokens `mfaVerified=true`; reused token → `MFA_ENROLLMENT_TOKEN_INVALID` | AC-12, AC-37 |
| T-BC01-A15 | ADMIN with MFA, correct password | `MfaRequired(challengeToken)`; `VerifyMfaCode` ok → tokens with `mfaVerified=true` | AC-11, AC-12 |
| T-BC01-A16 | `ApplySecuritySetting(identity-access.password-min-length, 12)` then create with 10-char password | `PASSWORD_POLICY_VIOLATION`; existing account still logs in with old 8-char password | AC-13, AC-40 |
| T-BC01-A17 | `RequestPasswordReset` known vs unknown login name | both ok; SMS only for known | AC-17 |
| T-BC01-A18 | `ResetPassword` with consumed or expired code | `RESET_CODE_INVALID` | AC-18 |
| T-BC01-A19 | `ExtendSession` | idleExpiresAt = now + idleTimeout; `GetCurrentSession.warnAt = idleExpiresAt − warningBefore` | AC-16 |
| T-BC01-A20 | `unlockAccount(target, admin)` | ACTIVE; access log ACCOUNT_UNLOCKED with actorId | AC-25 |
| T-BC01-A21 | `triggerPasswordReset(target, admin)` | reset SMS sent; log PASSWORD_RESET_TRIGGERED_BY_ADMIN with actorId | AC-25 |
| T-BC01-A22 | `assignRole(staff, VERIFICATION_OFFICER, admin)` then `GetCurrentSession` | role present; log ROLE_ASSIGNED | AC-27, AC-28, AC-29 |
| T-BC01-A23 | `StartIdentityPurge(seeker, e1)` at T, grace 60 | PURGE_PENDING; IdP `disableUser` + `revokeSessions`; OTPs invalidated; `findContact` still returns data; **no** outbox row | AC-30 |
| T-BC01-A24 | `CompleteIdentityPurge` at T+60m | IdP `deleteUser`; email/mobile null; outbox one `SeekerDataPurged(JobSeekerId(seeker), IAM, now)` with `causationId = e1`, `aggregateType = JobSeeker`; `findContact` empty | AC-30 |
| T-BC01-A25 | `CompleteIdentityPurge` when IdP unavailable | `PROVIDER_UNAVAILABLE`; still PURGE_PENDING; no ack; next scheduler run retries | AC-30 |
| T-BC01-A26 | Capture all log appenders (with `RecordingMessageSender`) during A01–A24 | no occurrence of the raw password or "123456" | AC-24 |
| T-BC01-A27 | `ChangePassword` new password violates current policy | `PASSWORD_POLICY_VIOLATION` | AC-33 |
| T-BC01-A28 | `RequestEmailVerification` then `VerifyEmail(token)` | `sendEmailVerificationLink` (email, no SMS); emailVerified true; reused token → `EMAIL_TOKEN_INVALID` | AC-10, AC-42 |
| T-BC01-A29 | `FindContact` ACTIVE / PURGE_PENDING / PURGED | details / details / empty | AC-31 |
| T-BC01-A30 | `deleteUnactivatedAccount(U)` on PENDING_ACTIVATION; then again; on ACTIVE account V | U row, roles, OTPs gone, IdP `deleteUser(U)`; second call ok (no-op); V → `INVALID_TRANSITION`, nothing deleted | AC-34 |
| T-BC01-A31 | `grantEmployerRole(E, EMPLOYER_RECRUITER)` with context actor OWNER O; then `revokeEmployerRole(E, EMPLOYER_RECRUITER)` | role added then removed; two log rows ROLE_ASSIGNED/ROLE_REVOKED with `actorId = O`; `grantEmployerRole(E, ADMIN)` → `ROLE_NOT_ASSIGNABLE`; target SEEKER → `ROLE_NOT_ASSIGNABLE` | AC-35 |
| T-BC01-A32 | `disableUserAccount(T, admin, "BANNED")` with an open session; login; `enableUserAccount(T, admin)`; login | sessions revoked, IdP disabled, log ACCOUNT_DISABLED; login → `ACCOUNT_DISABLED`; after enable ACTIVE, login ok, log ACCOUNT_ENABLED; second disable/enable → ok, no extra state change | AC-36 |
| T-BC01-A33 | `CreateStaffAccount(email, mobile, {CONTENT_EDITOR}, actor=ADMIN)` | STAFF ACTIVE, no password; `sendPasswordResetCode` SMS once; log STAFF_ACCOUNT_CREATED with actorId; roles {JOB_SEEKER} → `ROLE_NOT_ASSIGNABLE` | AC-37 |
| T-BC01-A34 | `createUserAccount` with mobile `"0599123456"` | `INVALID_MOBILE`; nothing created | AC-38 |
| T-BC01-A35 | `StartIdentityPurge(seeker, e2)` when already PURGE_PENDING (e1); then when PURGED; then for unknown id | no-op; re-publish one `SeekerDataPurged(IAM)`; publish one ack | AC-39 |
| T-BC01-A36 | `ApplySecuritySetting(identity-access.deletion-contact-grace-minutes, 5)` then `StartIdentityPurge` | `purgeDueAt = now + 5m`; earlier PURGE_PENDING accounts keep their due time | AC-40 |
| T-BC01-A37 | `ApplySecuritySetting("cv-job-analysis.low-confidence-threshold", 60)`; `("identity-access.password-min-length", "abc")` | ignored; `SETTING_INVALID` logged, value stays 8 | AC-40 |
| T-BC01-A38 | `BootstrapAdminInitializer` with no ADMIN; run again | one STAFF ADMIN created + set-password SMS; second run no-op | AC-41 |
| T-BC01-A39 | User with MFA enabled (confirmed secret S1), lockout threshold 5 (G-W1-BC01-REENROLL): `EnrollMfa(actor, null)`; `EnrollMfa(actor, wrong)`; `EnrollMfa(actor, valid code of S1)`; the same code again (replay); then 4 more wrong codes. Separately, a user with MFA not enabled: `EnrollMfa(actor, null)` | null → `MFA_CODE_INVALID`, failure count unchanged, no pending secret. Wrong → `MFA_CODE_INVALID`, failure count +1, `MFA_FAILED` logged, `verifyTotp` with S1 still ok. Valid → `MfaEnrollmentView`; pending secret created, S1 still active until `ConfirmMfaEnrollment`. Replay → `MFA_CODE_INVALID`. The 5th counted failure → `ACCOUNT_LOCKED`, one `AccountLocked` #43. First enrollment → `MfaEnrollmentView` with no code needed | AC-43, INV-22, INV-07 |
| T-BC01-A40 | `FakeExternalIdentityProvider` returns UNAVAILABLE on `verifyPassword` / `verifyTotp` (P3-BC01-MUT-T2b): `LogIn` ×6 with threshold 5; `VerifyMfaCode` ×6 with a valid challenge token | every call → `PROVIDER_UNAVAILABLE`; `failedLoginCount` unchanged; account not LOCKED; no `AccountLocked` #43; no `MFA_CODE_INVALID`; after the IdP recovers, a correct login succeeds | AC-44, INV-07 |

Saga Catalog tags (G2): T-BC01-A23, A24 and A35 together carry `T-SAGA-AccountDeletion-19` in `@DisplayName` (one combined test: #8 at `t0`, repeated #8 at `t0 + 30 min`, scheduler at `t0 + 59 min` → still `PURGE_PENDING`, no ack; at `t0 + 60 min` → `PURGED`, exactly one #46(IAM); the repeated #8 does not restart the grace period).

### §13.3 Integration (Testcontainers PostgreSQL + Flyway)

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC01-I01 | Flyway V1–V3 on empty DB (with `db/kernel`) | schema `identity_access` with all tables incl. `outbox`, `inbox`; 17 settings seeded with `identity-access.` prefix; no FK to other schemas | §11, AC-40 |
| T-BC01-I02 | Insert two accounts with same email | unique violation mapped to `EMAIL_TAKEN` | AC-02 |
| T-BC01-I03 | `VerifyActivationCode` via repository + outbox | account update and outbox row committed in one transaction; forced failure after outbox insert rolls back both | AC-04 |
| T-BC01-I04 | `UPDATE` / `DELETE` on `access_log_entry` | exception from trigger | AC-23 |
| T-BC01-I05 | Deliver `AccountDeletionRequested` twice with same eventId, then advance clock 60 min and run `IdentityPurgeScheduler` | one PURGE_PENDING transition; after the run one `SeekerDataPurged` outbox row | AC-30, AC-39 |
| T-BC01-I06 | Second OPEN challenge for same account+purpose without invalidating first | `ux_otp_open` violation | INV-05 |
| T-BC01-I07 | `SearchAccessLog` by userAccountId + time range on 1,000 rows | correct page, uses `ix_access_user_time` | AC-22 |
| T-BC01-I08 | MockMvc: non-ADMIN calls `GET /admin/access-log-entries`; ADMIN with `mfa=false` stub header | 403 `COMMON_FORBIDDEN`, `PERMISSION_DENIED` row written; 403 `COMMON_MFA_REQUIRED` | AC-21, AC-22 |
| T-BC01-I09 | MockMvc: login with `LocalExternalIdentityProvider` | JWT contains `iss, sub, aud, exp, iat, sid`; `sub` = `UserAccountId` | AC-09 |
| T-BC01-I10 | OIDC mode: set clock past idleExpiresAt, call `GET /sessions/current` | 401 `SESSION_EXPIRED`; `end_reason = IDLE_TIMEOUT`; SESSION_EXPIRED logged | AC-15 |
| T-BC01-I11 | Keycloak adapter contract test (Testcontainers Keycloak, optional profile) | `createUser`, `verifyPassword`, `disableUser`, `deleteUser`, TOTP enrollment behave as port contract | BC01-Q02 |
| T-BC01-I12 | OIDC mode: user token issued with {EMPLOYER_RECRUITER}; `revokeEmployerRole`; next request to a probe controller reading `CurrentUser.actor()` | actor roles = {} on the next request without re-login | AC-28, AC-32 |
| T-BC01-I13 | Two scheduler instances run concurrently over 3 due accounts | each account purged once (`for update skip locked`); 3 ack rows | AC-30 |
| T-BC01-I14 | MockMvc, user with MFA enabled (G-W1-BC01-REENROLL; P3-BC01-MUT-T2b): `POST /users/me/mfa-enrollments` with no body; with `{currentCode: wrong}`; with a valid current code. `POST /sessions` and `POST /sessions/mfa-verifications` while the IdP stub is down | 400 `IDENTITY_ACCESS_MFA_CODE_INVALID` ×2 (problem+json with `code`); 201 `MfaEnrollmentResponse`; 503 `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` ×2, no `LOGIN_FAILED` counted toward lockout | AC-43, AC-44 |

---

## §14 Acceptance

### §14.1 Worked slice — `VerifyActivationCode` → `UserAccountActivated` (#45)

1. **Endpoint.** `POST /api/v1/account-activations` `{ "mobile": "+970599000111", "code": "123456" }` → `AccountActivationController.activate(ActivationRequest)` maps to `VerifyActivationCodeCommand`.
2. **Handler.** `VerifyActivationCodeHandler.handle(cmd)` (one transaction per `CommandBus.send`, K-41):
   - `MobileNumber.of(cmd.mobile())`; invalid format → `OTP_INVALID` (INV-08, no format oracle on this endpoint).
   - `userAccountRepository.findByMobile(mobile)`; if absent → `Result.failure(IDENTITY_ACCESS_OTP_INVALID)` (INV-08).
   - `otpChallengeRepository.findOpen(accountId, ACCOUNT_ACTIVATION)`; if absent → `OTP_INVALID`.
   - `challenge.verify(code, secretHasher, clock)` → `OTP_INVALID` / `OTP_EXPIRED` / `OTP_ATTEMPTS_EXCEEDED`; on failure the attempt count is saved in a separate `REQUIRES_NEW` step and `OTP_FAILED` is logged (the main transaction rolls back per K-41).
3. **Aggregate.** `account.activate(clock)` → status `ACTIVE`, `mobileVerified = true`, `activatedAt = now`; registers `UserAccountActivated(accountId, accountType, now)` (kernel `UserAccountId`).
4. **Repository.** `userAccountRepository.save(account)`, `otpChallengeRepository.save(challenge)` (CONSUMED), `accessLog.append(OTP_VERIFIED)`.
5. **Outbox.** `EventPublisher.publish(UserAccountActivated)` → envelope `eventType="UserAccountActivated", version=1, aggregateType="UserAccount", aggregateId=userAccountId`, correlation from `MessageContext`, same transaction.
6. **Response.** 204. Relay publishes; BC-04 `ActivateJobSeeker` / BC-05 `ActivateEmployerAccount` / BC-10 log react.
Tests: T-BC01-U03, U13, A05, A06, A07, I03.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC01-01 | `createUserAccount` with valid data creates a `PENDING_ACTIVATION` account and sends exactly one activation SMS (welcome text + code) to the given mobile in the account's language. | US-05 AC4, US-06 AC1, US-29 AC1 |
| AC-BC01-02 | `createUserAccount` with an email or mobile already used by a non-purged account returns `IDENTITY_ACCESS_EMAIL_TAKEN` / `IDENTITY_ACCESS_MOBILE_TAKEN` and creates nothing. | US-05 AC2 |
| AC-BC01-03 | A password that violates the current policy is rejected with `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` listing every failed rule. | US-05 AC3, US-63 AC1 |
| AC-BC01-04 | A correct activation code entered before expiry activates the account and writes `UserAccountActivated` (#45) with `userAccountId` and the correct `accountType` to the outbox in the same transaction. | US-06 AC2, US-29 AC2 |
| AC-BC01-05 | A wrong code returns `IDENTITY_ACCESS_OTP_INVALID` and counts an attempt; after `maxAttempts` the challenge is invalidated and a new code must be requested. | US-06 AC3, US-29 AC2 |
| AC-BC01-06 | An expired code returns `IDENTITY_ACCESS_OTP_EXPIRED`; requesting a new code invalidates the old one and sends a new SMS. | US-06 AC3, US-29 AC2 |
| AC-BC01-07 | Resend requests beyond `resendMinInterval` or `maxResendsPerHour` return 429 `IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED`. | US-06 AC3, US-29 AC2 |
| AC-BC01-08 | A `PENDING_ACTIVATION` account cannot log in (`IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED`), so it cannot reach any authenticated dashboard. | US-06 AC4 |
| AC-BC01-09 | An active user logs in with email or mobile plus password and receives OIDC-compliant tokens (`iss, sub, aud, exp, iat, sid`). | US-62 AC1, AC4 |
| AC-BC01-10 | `ContactLookup` reports `emailVerified=false` until the user opens the verification link; after `VerifyEmail` it reports `true`; a used or expired token is rejected. | US-62 AC2 |
| AC-BC01-11 | A user can enroll TOTP MFA; afterwards every login requires a valid TOTP code before tokens are issued. | US-62 AC3, G-XQ-14 |
| AC-BC01-12 | A user with an administrative role cannot obtain tokens without enrolled and verified TOTP; without enrollment the login yields only an enrollment token. | US-62 AC3, NFR-22, G-XQ-14 |
| AC-BC01-13 | Password rules come from security settings; a changed rule applies to the next account creation, password change and reset, and does not lock out users with older passwords. | US-63 AC1, AC3 |
| AC-BC01-14 | `GET /api/v1/password-policy` returns the current rules so the client can display them. | US-63 AC2 |
| AC-BC01-15 | A request on a session idle longer than `idleTimeout` returns 401 `IDENTITY_ACCESS_SESSION_EXPIRED` and the session is ended with `IDLE_TIMEOUT`. | US-64 AC1 |
| AC-BC01-16 | `GET /sessions/current` returns `idleExpiresAt` and `warnAt`; `POST /sessions/current/extensions` moves `idleExpiresAt` forward by `idleTimeout`. | US-64 AC2 |
| AC-BC01-17 | `POST /password-reset-requests` always returns 202 with the same body; a reset SMS code is sent only when the login name belongs to an account. | US-65 AC1, AC4 |
| AC-BC01-18 | A reset code is rejected after its TTL or after one successful use (`IDENTITY_ACCESS_RESET_CODE_INVALID`). | US-65 AC2 |
| AC-BC01-19 | After the configured number of consecutive failed logins the account is locked until `lockedUntil`, `AccountLocked` (#43, `userAccountId`) is published once, and login with the correct password is refused while locked. | US-65 AC3 |
| AC-BC01-20 | Login with an unknown login name and login with a wrong password return the same status, code and message. | US-65 AC4 |
| AC-BC01-21 | Every login success, failed login, logout, session expiry, lockout and permission denial creates an access log entry with time, user (when known) and source IP. | US-66 AC1 |
| AC-BC01-22 | ADMIN (with MFA) can search the access log by user, event type, time range and source IP; other roles get 403. | US-66 AC2 |
| AC-BC01-23 | Access log rows cannot be updated or deleted (DB trigger rejects). | US-66 AC2 |
| AC-BC01-24 | No password, OTP code, reset code or email token appears in access log rows, events or application log output (outside the local-only logging stub). | US-66 AC3 |
| AC-BC01-25 | `IdentityProvider.unlockAccount` and `triggerPasswordReset` take effect immediately and each writes an access log entry with the acting admin's ID. | US-53 AC1, AC3 |
| AC-BC01-26 | `IdentityProvider.recentAccessHistory(user, n)` returns the user's last n login and lockout entries, newest first. | US-53 AC2 |
| AC-BC01-27 | ADMIN can assign and revoke roles from the fixed role set to staff users; invalid combinations return `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE`. | US-60 AC1 (partial), AC2 |
| AC-BC01-28 | A role assignment or revocation is effective on the user's next request without a new login. | US-60 AC3 |
| AC-BC01-29 | Every role assignment and revocation writes an access log entry with the acting admin's (or owner's) ID. | US-60 AC4 |
| AC-BC01-30 | On `AccountDeletionRequested` (#8) login is refused and sessions end immediately; after `identity-access.deletion-contact-grace-minutes` the contact data is erased, the IdP user deleted, and exactly one `SeekerDataPurged(context=IAM)` (#46, BC-04 record) is published for the seeker. | US-16 AC3, TD §16.1, G-EV-06 |
| AC-BC01-31 | `ContactLookup.findContact` returns email, mobile and verified flags for an existing account (also while `PURGE_PENDING`) and empty for a purged one. | Q-GAP-05, G-EV-06 |
| AC-BC01-32 | In OIDC mode the kernel `CurrentUser.actor()` carries the `UserAccountId` from `sub`, the roles currently held in `role_assignment`, and `mfaVerified`; guests get `Actor.guest()`. | DoD-5, FR-51, XR-03 |
| AC-BC01-33 | A self-service password change is validated against the current password policy. | US-63 AC3 |
| AC-BC01-34 | `deleteUnactivatedAccount` removes a `PENDING_ACTIVATION` account completely, succeeds for an unknown ID, and fails with `IDENTITY_ACCESS_INVALID_TRANSITION` for any activated account. | XR-13a, G-XQ-13 |
| AC-BC01-35 | `grantEmployerRole` / `revokeEmployerRole` add or remove only `EMPLOYER_OWNER` / `EMPLOYER_RECRUITER` on an active `EMPLOYER` account, log the change with the acting owner's ID, and reject any other role or account type with `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE`. | XR-13b, G-XQ-13 |
| AC-BC01-36 | `disableUserAccount` ends all sessions and blocks login (`IDENTITY_ACCESS_ACCOUNT_DISABLED`) at once; `enableUserAccount` restores login; both are idempotent and logged with the acting admin's ID. | US-52 AC4 (BC-14), G-XQ-11 |
| AC-BC01-37 | ADMIN can create a STAFF account with administrative roles; the new user receives a set-password code by SMS and must enroll TOTP at first login before receiving tokens. | G-XQ-13, G-XQ-14 |
| AC-BC01-38 | A mobile number that does not match `^\+97[02]5[69]\d{7}$` is rejected with `IDENTITY_ACCESS_INVALID_MOBILE` at account creation. | G-XQ-25 |
| AC-BC01-39 | A repeated #8 for the same seeker (same or new event ID) never restarts the grace period or produces a second ack while pending; after purge (or for an unknown seeker) it re-publishes exactly one ack. | G-XQ-18, TD §16.1 |
| AC-BC01-40 | A `SystemSettingChanged` (#39) for an `identity-access.*` key updates the matching policy for subsequent operations; keys of other modules are ignored; an invalid value is rejected and the previous value kept. | US-55 AC1, US-63, G-XQ-15 |
| AC-BC01-41 | At startup, if no account holds `ADMIN`, exactly one bootstrap ADMIN STAFF account is created from configuration; otherwise nothing happens. | G-XQ-13 |
| AC-BC01-42 | Activation and reset codes are sent by SMS only; email verification is sent by email only; no code is ever carried in an event. | Q-DOM-04, G-XQ-43 |
| AC-BC01-43 | A user whose MFA is enabled can start TOTP re-enrollment only by giving a valid current TOTP code. A missing, wrong or replayed code returns 400 `IDENTITY_ACCESS_MFA_CODE_INVALID` and leaves the confirmed factor unchanged. Wrong and replayed codes count toward lockout. A first enrollment needs no code. The admin recovery path is unchanged. | G-W1-BC01-REENROLL, US-62 AC3, NFR-22 |
| AC-BC01-44 | When the identity provider is unavailable, `LogIn` and `VerifyMfaCode` return 503 `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE`, and the attempt never counts toward lockout. | P3-BC01-MUT-T2b, US-65 AC3 |

---

## Appendix A — Open questions

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC01-Q01 | Who sends the activation SMS, reset SMS and email verification link? Codes must not travel in events (NFR-39), so BC-15 cannot send them from `JobSeekerRegistered` (#1). | DEFAULTABLE | IAM owns `IdentityMessageSender` (SMS gateway + SMTP adapters; logging stub in dev). The activation SMS carries the welcome text and the code (US-06 AC1). BC-15 may still send a separate welcome email on #1. | US-06, US-29, US-62, US-65; BC-15 | **Resolution: G-XQ-43 + Q-DOM-04** — IAM sends codes by SMS (activation, reset, employer registration), email link by email. Closed. |
| BC01-Q02 | Runtime identity provider and login path. | DEFAULTABLE | Keycloak adapter at runtime; IAM REST (`POST /sessions`) is the only login path, so lockout, MFA policy and access logging are uniform; Keycloak brute-force detection off. `LocalExternalIdentityProvider` (bcrypt + module-signed JWT) for dev/test and CI. | all BC-01 slices | **Resolution: G.4 (accepted en bloc)** — default as written. Closed. |
| BC01-Q03 | The Event Map does not list `SystemSettingChanged` (#39) as consumed by IAM, but session timeout and OTP expiry are system settings (US-55 AC1) and the password policy must be configurable (US-63). | DEFAULTABLE | IAM subscribes to #39 for keys `iam.*` and stores them in `security_setting`; until BC-14 exists (wave 7) the V3 seed values apply. Event Map §3 IAM row to be updated. | US-63, US-64, US-65, US-06; BC-14 | **Resolution: G-XQ-15, XR-26** — keys `identity-access.*`; IAM consumes #39 (Event Map re-synced). Closed. |
| BC01-Q04 | Default security values (none in the SRS stories). | DEFAULTABLE | Password min 8 with upper, lower, digit (symbol optional); lockout after 5 failures for 15 min; OTP 6 digits, TTL 5 min, 5 attempts, resend after 60 s, max 5/hour; reset code TTL 10 min; email link TTL 24 h; session idle 30 min, warning 2 min before. | US-06, US-63–65 | **Resolution: G.4 (accepted en bloc)** — values in the §11 key table. Closed. |
| BC01-Q05 | US-60 AC1 asks to "create and edit roles and assign permissions", but the conventions fix 9 roles and modules check roles. | DEFAULTABLE | Phase 1: fixed role set; ADMIN assigns/revokes roles. Creating custom roles and a permission catalog is deferred (gap on US-60 AC1). Changing this later affects every module's authorization. | US-60 AC1; all modules | **Resolution: G-HQ-01** — fixed 9 roles; custom roles = gap. Closed. |
| BC01-Q06 | Which MFA method, and which roles must use it? | DEFAULTABLE | TOTP (authenticator app) through the adapter; mandatory for ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER; optional for others. | US-62 AC3 | **Resolution: G-XQ-14** — TOTP, mandatory for the 4 administrative roles; stub header `mfa=true` until Keycloak. Closed. |
| BC01-Q07 | US-52 AC4: a banned or deactivated account cannot log in, but IAM subscribes only to #8. | DEFAULTABLE | BC-14 calls `IdentityProvider.disableUserAccount` synchronously when routing Ban/Deactivate (and `enableUserAccount` on reversal). A seeker's own deactivation does **not** disable login (US-16 AC2: reactivate by logging in). | BC-14, BC-04, BC-05 | **Resolution: G-XQ-11** — BC-14 calls disable/enable (per member for employers). Closed. |
| BC01-Q08 | Access log is immutable (US-66 AC2) but deletion must remove personal data (US-16 AC3). | DEFAULTABLE | Keep access log rows after purge (they hold only the opaque `userAccountId`, IP and user agent) for a security retention period `iam.accessLog.retentionDays` (default 365), then drop by partition. Email and mobile are erased from `user_account`. | US-66, US-16, NFR-33 | **Resolution: G-XQ-16** — key `identity-access.access-log-retention-days` = 365. Closed. |
| BC01-Q09 | How are STAFF (admin) accounts and EMPLOYER_RECRUITER accounts created? No story covers it. PARTNER accounts? | DEFAULTABLE | `AccountType.STAFF` created by ADMIN via `POST /staff-accounts` (no OTP; MFA enrollment forced at first login); one bootstrap ADMIN seeded per environment. Recruiters: BC-05 calls `createUserAccount(EMPLOYER, EMPLOYER_RECRUITER, …)`; the invitation flow is undefined (BC-05 question). PARTNER accounts out of scope until partner API (Phase 2). | US-60 AC2; BC-05, BC-14 | **Resolution: G-XQ-13** — STAFF by ADMIN (`/admin/staff-accounts`), bootstrap ADMIN; recruiters: existing IAM user + `grantEmployerRole`, invitation deferred (see Appendix C-3); PARTNER role exists, no Phase 1 endpoint. Closed. |
| BC01-Q10 | Who generates the user account ID used as `jobSeekerId` (TD §6.1)? | DEFAULTABLE | IAM generates `UserAccountId`; BC-04 uses the same UUID as `JobSeekerId`. Employers keep a separate `EmployerId` linked by `EmployerMembership`. | BC-04, BC-05 | **Resolution: G-XQ-12** — as proposed; also `AdminId.value = UserAccountId.value`. Closed. |
| BC01-Q11 | Front-end-only ACs (US-02 AC1–3, US-63 AC2 strength indicator, US-64 AC2 warning dialog, US-64 AC3 unsaved form data) have no module in the build plan. | DEFAULTABLE | Backend provides supporting APIs (`/password-policy`, `/sessions/current`, extension); UI behavior is traced as "gap: front-end" until a front-end workstream is planned. | traceability, G0 | **Resolution: G-XQ-36** — "gap: front-end". Closed. |
| BC01-Q12 | Event Map field names differ: #43 uses `userId`, #45 uses `userAccountId`. | DEFAULTABLE | Keep Event Map names literally in Phase 1; harmonize under the Q-PROC-01 versioning policy. | BC-15, BC-10 | **Resolution: G-XQ-44, XR-49** — both use `UserAccountId userAccountId` (Event Map #43 re-synced). Closed. |

No question remains open for BC-01.

---

## Appendix B — Traceability

| Story AC | Covered by | Note |
|---|---|---|
| US-02 AC1 | gap: front-end + BC-12 | register/login prompt is UI (G-XQ-36) |
| US-02 AC2 | gap: front-end | return-to-job after login is client navigation; login API (AC-BC01-09) used |
| US-02 AC3 | gap: front-end | |
| US-05 AC1 | gap: BC-04 | form fields owned by JSP; email, mobile, password passed to `createUserAccount` |
| US-05 AC2 | AC-BC01-02 | JSP also checks (`RegistrationUniquenessChecker`, TD §6.2) |
| US-05 AC3 | AC-BC01-03 | |
| US-05 AC4 | AC-BC01-01, AC-BC01-42 | JSP aggregate status is BC-04; mobile format AC-BC01-38 |
| US-05 AC5 | gap: BC-04 | gender wording |
| US-06 AC1 | AC-BC01-01, AC-BC01-42 | sender decision G-XQ-43 |
| US-06 AC2 | AC-BC01-04 | "continue to onboarding" = BC-04 reacts to #45 |
| US-06 AC3 | AC-BC01-05, AC-BC01-06, AC-BC01-07 | |
| US-06 AC4 | AC-BC01-08 | |
| US-29 AC1 | AC-BC01-01, AC-BC01-42 | |
| US-29 AC2 | AC-BC01-04, AC-BC01-05, AC-BC01-06, AC-BC01-07 | |
| US-29 AC3 | gap: BC-05 | EMP reacts to #45 → `EmployerActivated` → verification |
| US-53 AC1 | AC-BC01-25 | admin UI/route in BC-14; "verified user" check is the admin's procedure |
| US-53 AC2 | AC-BC01-26, AC-BC01-22 | |
| US-53 AC3 | AC-BC01-25 | IAM access log entry; `AdminAuditEntry` in BC-14 |
| US-60 AC1 | AC-BC01-27 (partial) | creating roles / editing permissions: **gap (G-HQ-01)** |
| US-60 AC2 | AC-BC01-27, AC-BC01-37 | |
| US-60 AC3 | AC-BC01-28, AC-BC01-32 | depends on kernel extension point (Appendix C-1) |
| US-60 AC4 | AC-BC01-29 | |
| US-61 AC1 | **deferred (G-EV-07)** | out of Phase 1 until MoL confirms; `SessionReader` later |
| US-61 AC2 | **deferred (G-EV-07)** | |
| US-61 AC3 | **deferred (G-EV-07)** | |
| US-62 AC1 | AC-BC01-09 | |
| US-62 AC2 | AC-BC01-10, AC-BC01-42 | blocking email features for unverified addresses is BC-15's use of `emailVerified` |
| US-62 AC3 | AC-BC01-11, AC-BC01-12, AC-BC01-37, AC-BC01-43 | AC-43: re-enrollment proof (G-W1) |
| US-62 AC4 | AC-BC01-09 | |
| US-63 AC1 | AC-BC01-03, AC-BC01-13 | |
| US-63 AC2 | AC-BC01-14 (rules) | strength indicator: gap: front-end (G-XQ-36) |
| US-63 AC3 | AC-BC01-13, AC-BC01-33, AC-BC01-40 | |
| US-64 AC1 | AC-BC01-15 | |
| US-64 AC2 | AC-BC01-16 | warning dialog: front-end |
| US-64 AC3 | gap: front-end | unsaved form data (G-XQ-36) |
| US-65 AC1 | AC-BC01-17 | |
| US-65 AC2 | AC-BC01-18 | |
| US-65 AC3 | AC-BC01-19 | user notification sent by BC-15 on #43 (SMS + email, Q-DOM-04) |
| US-65 AC4 | AC-BC01-17, AC-BC01-20 | |
| US-66 AC1 | AC-BC01-21 | |
| US-66 AC2 | AC-BC01-22, AC-BC01-23 | |
| US-66 AC3 | AC-BC01-24 | |

Additional (non-story) ACs: AC-BC01-30, AC-BC01-39 (TD §16.1 / US-16 AC3 / G-EV-06), AC-BC01-31 (Q-GAP-05), AC-BC01-32 (DoD-5), AC-BC01-34, AC-BC01-35 (XR-13), AC-BC01-36 (US-52 AC4 via BC-14, G-XQ-11), AC-BC01-37, AC-BC01-41 (G-XQ-13), AC-BC01-38 (G-XQ-25), AC-BC01-40 (US-55 AC1, G-XQ-15), AC-BC01-42 (Q-DOM-04), AC-BC01-44 (P3-BC01-MUT-T2b).

---

## Appendix C — Revision notes for the orchestrator

| ID | Note | Owner to act |
|---|---|---|
| C-1 | **Kernel extension point needed.** With roles in the kernel `Actor` built from the JWT, US-60 AC3 ("effective on the next request") and US-64 AC1 (idle timeout on any module's endpoint) need a per-request hook. Proposal: Foundations §8.2 adds an SPI in `building-blocks-infrastructure`, e.g. `interface AuthenticatedRequestRefiner { Result<Actor> refine(Actor fromToken, String sessionId); }` (at most one bean; called after JWT authentication in OIDC mode), which BC-01 implements as `IdentitySessionFilter`. No contracts change. Fallback if rejected: roles refresh at token refresh (access-token TTL ≤ 5 min) and AC-BC01-28 is weakened accordingly. | Architect (Foundations §8.2) |
| C-2 | **Settings seed alignment.** BC-14 currently seeds only `identity-access.session-timeout-minutes` and `identity-access.otp-expiry-minutes` (same names kept here). It must seed the full 17-key list of BC-01 §11, including `identity-access.deletion-contact-grace-minutes` and five BOOLEAN keys; BC-14's `valueType` must support BOOLEAN or the five keys become INTEGER 0/1. | BC-14 reviser |
| C-3 | **Recruiter accounts have no creation path.** G-XQ-13 says the OWNER adds an *existing* IAM user, but every `EMPLOYER` account is created as the OWNER of its own employer, and `SEEKER`/`STAFF` accounts cannot hold employer roles (INV-BC01-12). In Phase 1 `grantEmployerRole(RECRUITER)` therefore only succeeds for an `EMPLOYER` account that holds no employer role (e.g. after `RemoveMember`). A usable path needs either the deferred invitation flow (BC-05 → `createUserAccount(EMPLOYER, EMPLOYER_RECRUITER, …)` + activation by SMS + set-password) or a decision to allow recruiter self-registration. | Human / BC-05 reviser |
| C-4 | IAM now publishes BC-04's `SeekerDataPurged` record from its own outbox with `aggregateType = "JobSeeker"`; BC-04's `@IntegrationEventType` must allow multiple publishing modules (R16 uniqueness is per definition, not per publisher). | Architect (Foundations R16 wording) |
| C-5 | Admin endpoints of BC-01 moved under `/api/v1/admin/…` (Foundations §3.6) so `AdminMfaFilter` applies uniformly; front-end route tables must follow. | FYI |
