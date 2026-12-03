# BC-05 Employer (incl. Employer Verification) — Handover Package

| Field | Value |
|---|---|
| BC | BC-05 |
| Folder | `employer` |
| Java package | `org.jobsite.employer.{domain,application,infrastructure,api,contracts}` |
| Type | Supporting |
| Wave | 2 |
| Tactical Design § | §7 (plus §2, §3, §16.2, §17, §18, §19 D5/D9, §20 Q5) |
| Stories | US-28, US-29, US-30, US-31, US-32, US-33, US-34, US-35 |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |

**Revision log (2026-12-03, G2 errata)**
- EmployerVerification per the Saga Catalog §3 (G2). The old "tx 1 / registry call / tx 2" inside the #20 handler and the module-internal outcome events cannot run on the kernel (one transaction per handler, no own-module send from a handler, no in-module event dispatcher; Saga KF-1, KF-5, KF-8). New design (§7, §8, §9.1, §10, §11, §14.1):
  - `OnEmployerActivated` (own #20) only opens the request `AUTO_CHECK_PENDING` (SAGA-EV-1).
  - `VerificationAutoCheckWorker` (every 5 s, batch 20, `SKIP LOCKED`) calls the registry **outside** any transaction, then sends `RecordAutoCheckResult` and `SyncEmployerVerificationStatus` as two top-level transactions (SAGA-EV-2).
  - New command `SyncEmployerVerificationStatus` (state-based, writes only `Employer`) replaces the internal `VerificationRequestApproved/Rejected` events and the `MarkVerified` / `MarkVerificationRejected` commands as the way the employer is aligned. The `VerificationOfficerCommands` implementation sends it as a second nested send after each decision. `ApproveVerification` refuses with `EMPLOYER_NOT_ACTIVE` when the employer is not `ACTIVE` (SAGA-EV-3).
  - `VerificationStatusReconciler` (every 5 min) re-aligns employers whose status disagrees with their latest request; WARN after 3 failed attempts (SAGA-EV-4).
- Manual review has **no automatic decision and no timeout** (Q-SAGA-05). The SLA warning (oldest open case older than 5 working days → WARN + metric) is computed in BC-14 `VerificationQueueAgeMonitor`, where the queue lives (Saga slice SAGA-EV-5); BC-05 supplies `openedAt` in `VerificationCaseView` (§9.3).
- New ACs AC-BC05-34…38; tests T-BC05-A06…A10 revised, new A29…A33 (T-SAGA-EmployerVerification-01…07).
- CX-01: `AccountType` is imported from `org.jobsite.identityaccess.contracts.events` (§8.2, §9.2). CX-05: `EmployerAdminReader.search` requires `page ≥ 0`, `1 ≤ size ≤ 100`, else `IllegalArgumentException`; the phantom code `EMPLOYER_INVALID_PAGE` is deleted (§9.3, §10). CX-07: no payload enum in §8.1 (`method` stays a `String`).


**Revision log (2026-11-30)**
- The events package is renamed `contracts.event` → `contracts.events` (XR-22). All payloads use kernel typed IDs (XR-23, G-XQ-44). The proposed `ownerUserAccountId` on #19 is dropped (XR-14, XR-32, G-XQ-08).
- New published events: #49 `EmployerVerificationRejected` (officer reject; the Employer returns to `UNVERIFIED`), #50 `EmployerVerificationRevoked` (`RevokeVerification`, routed by the new BC-14 command), #51 `EmployerReactivated` (`ReinstateEmployer`) (G-EV-02/03/04, XR-07/08/09). `RevokeVerification` is now allowed for `VERIFICATION_OFFICER` and `ADMIN` (G-EV-03, XR-28).
- `EmployerMembershipReader` adopts the Foundations §8.3 shape: `findByUserAccountId(UserAccountId)`, typed IDs, plus the new `memberUserAccountIds(EmployerId)` for NTF and BO (XR-19, XR-14, G-XQ-09).
- New `EmployerAdminReader.search` (kernel `Page<T>`) and `EmployerVerificationReader.documentUrl` (XR-16, XR-30, G-XQ-10).
- The IAM port adapter maps to `createUserAccount`, `deleteUnactivatedAccount`, and `grantEmployerRole` / `revokeEmployerRole`. `AddMember` / `RemoveMember` now change IAM roles, with compensation (XR-13, G-XQ-13).
- `CompanyUploadPolicy` no longer holds limits; it reads BC-03 `uploadPolicy(purpose)` (logo 2 MB, images 2 MB max 10, documents 5 MB). The `DocumentStore` port gains a purpose and `publicUrl` for logo/images. Taxonomy keys are `INDUSTRY`, `COMPANY_SIZE` (XR-33, XR-38, XR-18, XR-47, G-XQ-21).
- Role matrix applied: OWNER manages profile, media, documents, members; RECRUITER reads the company profile. Company documents are now OWNER + `ADMIN` / `VERIFICATION_OFFICER` only (G-XQ-34, US-34 AC2).
- The caller comes from kernel `CurrentUser.actor()`; `EmployerId` is separate from `UserAccountId` and linked by membership (G-XQ-03, G-XQ-12). `contracts.api` returns `Result` (R3 amended, G-XQ-02). Event `version = 1`, additive-only (Q-PROC-01).
- Appendix A: resolutions added. Appendix B: new ACs traced. Appendix C added.

Sources: `Vault/Design/Tactical-Design-Phase1.md` §7, §16.2; `Vault/Stories/Event-Map-Phase1.md` (re-synced 2026-11-30) §2 (#19–#21d, #45, #49, #50, #51), §3 (Employer row), §4.4, §6; `Vault/Stories/Bounded-Contexts-Phase1.csv` row "Employer"; `build/questions.md` §F (Q-GAP-01, Q-GAP-09, Q-DOM-05), §G, §H; `build/reviews/P0b.cross-read.arch.md`.

---

## §1 Purpose and scope

**Purpose.** This module owns company registration (2 steps), activation when IAM reports OTP success, the company profile and media, company documents, the users who act for the employer (`EmployerMembership`), and the verification workflow: automatic registry check → manual review by a Verification Officer → Verified Employer badge → optional revocation. It has two aggregates: `Employer` and `VerificationRequest` (TD D5).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `RegisterEmployer` (Step 1), including IAM account provisioning for the first OWNER; Step 2 completed later | OTP sending and verifying (BC-01, US-29 AC1–2, G-XQ-43) |
| `ActivateEmployerAccount` on `UserAccountActivated` (#45) → `EmployerActivated` (#20) | Real government registry integration (FR-104, Phase 2). Phase 1 uses a stub adapter that returns `UNAVAILABLE` (TD D9) |
| `VerificationRequest` state machine (TD §7.2); automatic check via the `GovernmentRegistry` port | Officer queue UI and admin audit log (BC-14, US-31 AC1, AC4) |
| Officer decisions (approve / reject with reason → #49 / mark contacted / return to manual review) as commands from BC-14 | Badge rendering on listings (BC-12, from #21a / #50) |
| Derived Verified badge; revoke verification (command from BC-14) → #50 | Employer dashboard metrics, postings, matched candidates (BC-07, BC-11, BC-10; US-35; composed by the front-end, G-XQ-35) |
| Company profile, logo, images; company documents (OWNER + officers/admins only) | Open jobs list on the company page (BC-07) |
| `EmployerMembership` (OWNER / RECRUITER) with IAM role grant/revoke; `EmployerMembershipReader` (owner checks for BC-07, BC-11, BC-13; recipients for BC-15; member logins for BC-14) | Requirement for an employer to be verified before publishing (Q-DOM-05: **not** required) |
| Deactivate / ban (commands from BC-14) → `EmployerDeactivated` (#21d); reinstate → `EmployerReactivated` (#51) | Disabling/enabling member logins in IAM (BC-14 → BC-01, G-XQ-11) |
| Admin employer search (`EmployerAdminReader`) and officer document URLs for BC-14 | Recruiter invitation flow (deferred, G-XQ-13) |

---

## §2 Ubiquitous language

| Term | Meaning in this module |
|---|---|
| **Employer** | The company (organisation) that registers, owns a profile and posts jobs. In other contexts it is a role term (Domain Analysis §16); here it is the aggregate. |
| **Company Identity** | `companyId` (mandatory), `registrationNumber` (if registered), `vatNumber` (optional). |
| **Registration Step** | `STEP_1_DONE` (identity + contact), `STEP_2_DONE` (profile details + attachments). |
| **Employer Status** | Account lifecycle: `PENDING_ACTIVATION`, `ACTIVE`, `DEACTIVATED`, `BANNED`. |
| **Verification Status** | `UNVERIFIED`, `PENDING`, `VERIFIED`, `REVOKED` on the Employer, updated from the verification outcome. An officer rejection returns it to `UNVERIFIED` (G-EV-02). |
| **Verification Request** | One verification attempt for one employer, with states `AutoCheckPending`, `ManualReview`, `Contacted`, `Verified`, `Rejected`. |
| **Registry Check Result** | Per check (registration number, VAT number, mobile): `MATCH`, `MISMATCH`, `UNAVAILABLE`. |
| **Verification Officer** | MoL officer (role `VERIFICATION_OFFICER`) who decides in manual review and may revoke. Acts through BC-14. |
| **Verified Employer Badge** | Derived: `verificationStatus == VERIFIED && status == ACTIVE`. Never stored. |
| **Revocation** | A staff decision that takes back a `VERIFIED` status (→ `REVOKED`), with a reason (US-32 AC3). |
| **Reinstatement** | Returning a `DEACTIVATED` or `BANNED` employer to `ACTIVE` (TD §7.1 "reversible by admin"). Postings are not resumed automatically. |
| **Company Profile** | Public page data: name, description, industry, size, address, website, logo, images. |
| **Company Document** | Supporting file (e.g. registration certificate). Never visible to job seekers or recruiters. |
| **Employer Membership** | Link from an IAM `UserAccountId` to this employer, with role `OWNER` or `RECRUITER`. |

---

## §3 Context relationships

| Other context | Direction | Pattern | What flows |
|---|---|---|---|
| BC-01 Identity & Access | EMP downstream | **Conformist** | Sync: `IdentityProvisioning` → `IdentityProvider.createUserAccount`, `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole` (XR-13). Async: `UserAccountActivated` (#45, `accountType=EMPLOYER`) in. |
| Government registry (external) | EMP downstream | **ACL** (`GovernmentRegistry` port, stub adapter in Phase 1) | Sync check per verification. |
| BC-03 Document & Language | EMP downstream | **ACL / port** (`DocumentStore`) | Logo, images, documents (with `DocumentPurpose`), `uploadPolicy`, `publicUrl` for logo/images. |
| BC-02 Taxonomy | EMP downstream | **OHS** (`TaxonomyReader` reference lists) | `INDUSTRY` and `COMPANY_SIZE` codes. |
| BC-07 Job Posting | EMP upstream | **OHS** (`EmployerMembershipReader`, `EmployerPublicProfileReader`) + published events | Sync owner check and employer name; #21d out. |
| BC-11 Matching | EMP upstream | **OHS** (`EmployerMembershipReader`) + events | Sync owner check (talent pool, shortlists); #21d, #51 out. |
| BC-12 Job Discovery | EMP upstream | Published events + `EmployerPublicProfileReader` | #21a, #21c, #50 out; JD fetches name/logo/badge by ID. |
| BC-13 Application Tracking | EMP upstream | **OHS** (`EmployerMembershipReader`, `EmployerPublicProfileReader`) | Membership checks, employer name. |
| BC-14 Back-Office | EMP upstream (BO sends commands) | Customer/Supplier (commands to owner) | Sync: `VerificationOfficerCommands`, `EmployerAdminCommands`, `EmployerVerificationReader` (incl. `documentUrl`), `EmployerAdminReader`, `EmployerMembershipReader.memberUserAccountIds`. Async: #21a, #21b out. |
| BC-10 Activity Tracking | EMP upstream | Published events | #19 out. |
| BC-15 Notification | EMP upstream | Published events + `EmployerMembershipReader.memberUserAccountIds` | #19, #21a, #21b, #21d, #49, #50, #51 out; NTF resolves recipients via the reader (G-XQ-09). |

---

## §4 Stories covered

| Story | Summary | Notes |
|---|---|---|
| US-28 | Register company in two steps | |
| US-29 | Activate employer account with OTP | The OTP itself is BC-01; EMP reacts to #45 and starts verification |
| US-30 | Automatic employer verification | Stub registry → manual review by default |
| US-31 | Manual verification by an MoL officer | Queue/audit in BC-14; decisions are commands here; rejection → #49 |
| US-32 | Verified Employer badge | Derivation here; display in BC-12/front-end; revocation → #50 |
| US-33 | Company profile page | Open jobs from BC-07 |
| US-34 | Manage company documents | OWNER + officers/admins only (G-XQ-34) |
| US-35 | Employer dashboard | Mostly BC-07/BC-11/BC-10; EMP supplies identity/badge only (G-XQ-35) |

---

## §5 Aggregates

### 5.1 Aggregate `Employer` (root) — `domain/model`

| Element | Kind | Java type | Notes |
|---|---|---|---|
| `id` | Identity | `EmployerId(UUID value)` (shared kernel) | Separate from any `UserAccountId` (G-XQ-12) |
| `companyIdentity` | VO | `CompanyIdentity(CompanyId companyId, RegistrationNumber registrationNumber /*nullable*/, VatNumber vatNumber /*nullable*/)` | |
| ↳ | VO | `CompanyId(String value)`, `RegistrationNumber(String value)`, `VatNumber(String value)` | Format: trimmed, upper-cased, `^[A-Za-z0-9-]{3,32}$` (BC05-Q07, accepted) |
| `contact` | VO | `ContactInfo(EmailAddress email, MobileNumber mobile)` | Same VO rules as BC-04 (module-local copy); mobile E.164 per G-XQ-25, BC-01 authoritative |
| `registrationStep` | VO | `RegistrationStep` enum `STEP_1_DONE, STEP_2_DONE` | |
| `status` | VO | `EmployerStatus` enum `PENDING_ACTIVATION, ACTIVE, DEACTIVATED, BANNED` | State machine 5.1.a |
| `verificationStatus` | VO | `VerificationStatus` enum `UNVERIFIED, PENDING, VERIFIED, REVOKED` | State machine 5.1.b |
| `verifiedAt`, `verificationMethod` | VO | `Instant` nullable, `VerificationMethod {AUTO, MANUAL}` nullable | |
| `profile` | Entity | `CompanyProfile(String name, UserText description /*nullable*/, IndustryCode industry /*nullable*/, CompanySize size /*nullable*/, Address address /*nullable*/, URI website /*nullable*/, DocumentId logo /*nullable*/, List<CompanyImage> images)` | `name` is set in Step 1, the rest in Step 2. `CompanyImage(DocumentId documentId, int position)`, at most **10** (G-XQ-21). `IndustryCode(String)`, `CompanySize(String code)` from reference lists. |
| `documents` | Entity list | `CompanyDocument(DocumentId documentId, CompanyDocumentType type, String displayName, Instant uploadedAt)` | `CompanyDocumentType {REGISTRATION_CERTIFICATE, VAT_CERTIFICATE, OTHER}` |
| `members` | Entity list | `EmployerMembership(UserAccountId userAccountId, MembershipRole role, Instant addedAt)` | `MembershipRole {OWNER, RECRUITER}` |
| `statusReason` | VO | `String` nullable | Reason of the last deactivate/ban/revoke |
| `lastAppliedVerificationRequestId` | VO | `VerificationRequestId` nullable | The request whose outcome `SyncEmployerVerificationStatus` last applied (state-based idempotency, Saga §3) |
| `registeredAt` | — | `Instant` | |
| `version` | — | `long` | Optimistic locking |

**5.1.a `EmployerStatus`**

```mermaid
stateDiagram-v2
    [*] --> PENDING_ACTIVATION: RegisterEmployer / #19
    PENDING_ACTIVATION --> ACTIVE: ActivateEmployerAccount (on #45) / #20
    ACTIVE --> DEACTIVATED: DeactivateEmployer (BO) / #21d
    ACTIVE --> BANNED: BanEmployer (BO) / #21d
    DEACTIVATED --> ACTIVE: ReinstateEmployer (BO) / #51
    BANNED --> ACTIVE: ReinstateEmployer (BO) / #51
```

**5.1.b `VerificationStatus` (on Employer)**

```mermaid
stateDiagram-v2
    [*] --> UNVERIFIED: RegisterEmployer
    UNVERIFIED --> PENDING: ActivateEmployerAccount / RequestReverification
    PENDING --> VERIFIED: SyncEmployerVerificationStatus (latest request VERIFIED) / #21a
    PENDING --> UNVERIFIED: SyncEmployerVerificationStatus (latest request REJECTED; #49 already published by the request)
    VERIFIED --> REVOKED: RevokeVerification (BO) / #50
    REVOKED --> PENDING: RequestReverification
```

### 5.2 Aggregate `VerificationRequest` (root) — `domain/model`

| Element | Kind | Java type | Notes |
|---|---|---|---|
| `id` | Identity | `VerificationRequestId(UUID value)` | |
| `employerId` | Reference | `EmployerId` | |
| `state` | VO | `VerificationState` enum `AUTO_CHECK_PENDING, MANUAL_REVIEW, CONTACTED, VERIFIED, REJECTED` | Diagram below |
| `autoCheckResult` | VO | `RegistryCheckResult(CheckOutcome registrationNumber, CheckOutcome vatNumber, CheckOutcome mobile, Instant checkedAt)`, null until checked | `CheckOutcome {MATCH, MISMATCH, UNAVAILABLE}`; `boolean allMatch()` |
| `decisions` | Entity list | `VerificationDecision(UserAccountId officerId, DecisionType decision, String reason /*nullable*/, Instant at)` | `DecisionType {APPROVED, REJECTED, CONTACTED, RETURNED_TO_REVIEW}` |
| `openedAt`, `closedAt` | — | `Instant`, `Instant` nullable | |
| `version` | — | `long` | |

```mermaid
stateDiagram-v2
    [*] --> AUTO_CHECK_PENDING: OpenVerificationRequest (on EmployerActivated #20 or RequestReverification)
    AUTO_CHECK_PENDING --> VERIFIED: RecordAutoCheckResult [all three MATCH]
    AUTO_CHECK_PENDING --> MANUAL_REVIEW: RecordAutoCheckResult [any MISMATCH or UNAVAILABLE] / #21b
    MANUAL_REVIEW --> CONTACTED: MarkContacted (officer)
    CONTACTED --> MANUAL_REVIEW: ReturnToManualReview (officer)
    MANUAL_REVIEW --> VERIFIED: ApproveVerification (officer)
    MANUAL_REVIEW --> REJECTED: RejectVerification (officer, reason) / #49
    CONTACTED --> VERIFIED: ApproveVerification
    CONTACTED --> REJECTED: RejectVerification (reason) / #49
    VERIFIED --> [*]
    REJECTED --> [*]
```

Open states: `AUTO_CHECK_PENDING`, `MANUAL_REVIEW`, `CONTACTED`. Terminal states: `VERIFIED`, `REJECTED`. #49 is recorded by the `VerificationRequest` in the transaction that moves it to `REJECTED` (`aggregateType = "VerificationRequest"`, `aggregateId = employerId`, so ordering is per employer).

---

## §6 Invariants

| ID | Rule | Enforced by | Trace |
|---|---|---|---|
| INV-BC05-01 | `companyId` and `registrationNumber` are unique across employers. | `EmployerUniquenessChecker` + unique indexes | US-28 AC3, TD §7.1 inv 1 |
| INV-BC05-02 | **The Verified badge is derived**: `hasBadge = verificationStatus == VERIFIED && status == ACTIVE`. Never stored. | `Employer.hasVerifiedBadge()` | US-32 AC1, AC3, TD inv 2 |
| INV-BC05-03 | Only `ACTIVE` employers can be verified. `Employer.markVerified` fails otherwise, and `ApproveVerification` checks the employer first (`EMPLOYER_NOT_ACTIVE`), so a request for a non-active employer is never approved (Saga §3.2 step 6). | `Employer.markVerified`, `ApproveVerificationHandler` | TD inv 3 |
| INV-BC05-04 | Company documents are readable only by the **OWNER** of the employer and by `ADMIN` / `VERIFICATION_OFFICER`. Never by `RECRUITER`, `JOB_SEEKER` or `GUEST`. | `CompanyDocumentAccessPolicy` | US-34 AC2, TD inv 4, G-XQ-34 |
| INV-BC05-05 | There is at least one `OWNER` membership at all times; the registering user is the first `OWNER`. | `Employer.removeMember`, factory | TD inv 5 |
| INV-BC05-06 | A user account belongs to at most one employer. | unique index on `employer_membership.user_account_id` + repository check before `AddMember` | TD inv 6 |
| INV-BC05-07 | Only one **open** `VerificationRequest` per employer. | partial unique index + `OpenVerificationRequest` handler | TD §7.2 inv 1 |
| INV-BC05-08 | Automatic `VERIFIED` requires all three checks `MATCH`. | `VerificationRequest.recordAutoCheckResult` | US-30 AC1–2, TD §7.2 inv 2 |
| INV-BC05-09 | `REJECTED` requires a non-blank reason, and the rejection publishes #49 with that reason. | `VerificationRequest.reject` | US-31 AC2, AC3, TD §7.2 inv 3, G-EV-02 |
| INV-BC05-10 | Terminal request states are final; a new attempt is a new request. | `VerificationRequest` | TD §7.2 inv 4 |
| INV-BC05-11 | Step 2 can be completed only after Step 1 (Step 1 data exists from registration). | `Employer.completeStep2` | US-28 AC4 |
| INV-BC05-12 | **Role matrix.** OWNER manages profile, media, documents and members. RECRUITER reads the company profile, own employer data and verification status. Both have full posting rights (enforced in BC-07). | application handlers + `EmployerRoleMatrix` | TD inv 6, US-34 AC2, G-XQ-34 |
| INV-BC05-13 | No personal data in events (IDs and minimum fields only). | event records | NFR-39 |
| INV-BC05-14 | Uploaded logo, images and documents must pass the BC-03 upload policy for their purpose; an employer has at most 10 images. | application handler + `UploadRules` (from BC-03) + `Employer.addImage` | US-33 AC2, G-XQ-21 |
| INV-BC05-15 | **Revocation** is allowed only from `VERIFIED`, requires a reason, and publishes #50. | `Employer.revokeVerification` | US-32 AC3, G-EV-03 |
| INV-BC05-16 | **Reinstatement** (`DEACTIVATED`/`BANNED` → `ACTIVE`) publishes #51. It does not change `verificationStatus` and does not resume postings. | `Employer.reinstate` | TD §7.1, G-EV-04 |
| INV-BC05-17 | **Membership and IAM role stay aligned.** `AddMember` succeeds only if IAM granted the matching `EMPLOYER_OWNER`/`EMPLOYER_RECRUITER` role. `RemoveMember` succeeds only if IAM revoked it. A failed local save after the IAM call is compensated. | `AddMemberHandler`, `RemoveMemberHandler` | Q-GAP-09, XR-13, G-XQ-13 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `EmployerFactory` | Factory | `Result<Employer> register(EmployerId id, Step1Data data, UserAccountId ownerUserAccountId, Clock clock)` | `Step1Data(String companyName, EmailAddress email, MobileNumber mobile, CompanyId companyId, RegistrationNumber registrationNumber /*nullable*/, VatNumber vatNumber /*nullable*/)`. Sets `PENDING_ACTIVATION`, `STEP_1_DONE`, `UNVERIFIED`, first member `OWNER`. Records #19. |
| `EmployerUniquenessChecker` | Domain service | `Result<Void> check(CompanyId companyId, RegistrationNumber regNo /*nullable*/)` | Errors `EMPLOYER_COMPANY_ID_TAKEN`, `EMPLOYER_REGISTRATION_NUMBER_TAKEN`. The DB unique index is the final guard. |
| `AutomaticVerificationService` | Domain service | `RegistryCheckResult check(CompanyIdentity identity, MobileNumber mobile)` | Calls `GovernmentRegistry` once per check. A missing input value (e.g. no VAT) yields `UNAVAILABLE` without a call; any exception or timeout (3 s) yields `UNAVAILABLE`. Called by `VerificationAutoCheckWorker` **outside** any DB transaction; the result is applied by a top-level `RecordAutoCheckResult` (Saga §3.2 step 3). The check has no side effect, so a worker crash before the result is recorded simply leads to a new check on the next run. |
| `EmployerVerificationAlignment` | Policy | `Optional<EmployerVerificationChange> align(Employer e, VerificationRequest latest)` | Open request → `PENDING`; `VERIFIED` → `markVerified(method, requestId)` (records #21a); `REJECTED` → `UNVERIFIED`. Empty when `lastAppliedVerificationRequestId` = `latest.id` and the status already matches (no event). `REVOKED` is set only by `RevokeVerification` and never changed by the alignment unless a newer request exists. Used by `SyncEmployerVerificationStatus` (Saga §3.2 step 4). |
| `GovernmentRegistry` | Port (ACL) | see §9.2 | Phase 1 adapter `StubGovernmentRegistry` always returns `UNAVAILABLE` → manual review by default (TD §7.3, D9). |
| `EmployerRoleMatrix` | Policy | `boolean canManageCompany(MembershipRole r)`; `boolean canReadCompany(MembershipRole r)` | OWNER: manage + read. RECRUITER: read only (G-XQ-34). |
| `CompanyDocumentAccessPolicy` | Policy | `boolean canRead(Actor a, EmployerId e, Optional<EmployerMembership> m)`; `boolean canManage(...)` | Read: OWNER of `e`, or role `ADMIN`/`VERIFICATION_OFFICER`. Manage (upload/replace/delete): OWNER of `e` (G-XQ-34). |
| `VerifiedBadgeSpecification` | Specification | `boolean isSatisfiedBy(Employer e)` | INV-02 |
| `UploadRules` | Policy (VO) | `static UploadRules from(UploadPolicyView v)`; `Result<Void> check(String contentType, long size)` | Replaces the local `CompanyUploadPolicy` limits (XR-33). Values come from BC-03 `uploadPolicy`: `COMPANY_LOGO` PNG/JPEG ≤ 2 MB; `COMPANY_IMAGE` PNG/JPEG ≤ 2 MB; `COMPANY_DOCUMENT` PDF/JPEG/PNG ≤ 5 MB (G-XQ-21). Errors `EMPLOYER_UNSUPPORTED_FILE_TYPE`, `EMPLOYER_FILE_TOO_LARGE`. The image count limit (10) stays an `Employer` rule (`EMPLOYER_IMAGE_LIMIT`). |
| `VerificationFailureReason` | VO | `static String from(RegistryCheckResult r)` | `REGISTRY_UNAVAILABLE` if any `UNAVAILABLE` and no `MISMATCH`; else `CHECK_MISMATCH:<comma list of failed checks>`. Used as the #21b `reason`. |

---

## §8 Events

Envelope: TD §2.1, `version = 1`; evolution is additive-only (Q-PROC-01). `aggregateType` = `Employer` or `VerificationRequest`; `aggregateId()` = `employerId` for every record (ordering per employer). Records live in **`org.jobsite.employer.contracts.events`** (XR-22), implement `IntegrationEvent`, carry `@IntegrationEventType`, and use kernel typed IDs (XR-23).

### §8.1 Published

| Event (#) | Trigger command | Payload (Java types) | aggregateType | Partition key |
|---|---|---|---|---|
| `EmployerRegistered` (#19) | `RegisterEmployer` | `EmployerRegistered(EmployerId employerId, Instant registeredAt)` (no `ownerUserAccountId`, XR-14) | `Employer` | `employerId` |
| `EmployerActivated` (#20) | `ActivateEmployerAccount` | `EmployerActivated(EmployerId employerId, Instant activatedAt)` | `Employer` | `employerId` |
| `EmployerVerified` (#21a) | `SyncEmployerVerificationStatus` (after `VerificationRequest` → `VERIFIED`; Saga §3.2 step 4) | `EmployerVerified(EmployerId employerId, String method /*AUTO|MANUAL*/, Instant verifiedAt)` | `Employer` | `employerId` |
| `EmployerVerificationFailed` (#21b) | `RecordAutoCheckResult` → `MANUAL_REVIEW` | `EmployerVerificationFailed(EmployerId employerId, String reason)` | `VerificationRequest` | `employerId` |
| `EmployerProfileUpdated` (#21c) | `CompleteRegistrationStep2`, `UpdateCompanyProfile`, `SetLogo`, `AddCompanyImage`, `RemoveCompanyImage` | `EmployerProfileUpdated(EmployerId employerId, List<String> changedFields)` | `Employer` | `employerId` |
| `EmployerDeactivated` (#21d) | `DeactivateEmployer`, `BanEmployer` | `EmployerDeactivated(EmployerId employerId, String reason)` | `Employer` | `employerId` |
| **`EmployerVerificationRejected` (#49)** | `RejectVerification` (officer) | `EmployerVerificationRejected(EmployerId employerId, String reason, Instant rejectedAt)` | `VerificationRequest` | `employerId` |
| **`EmployerVerificationRevoked` (#50)** | `RevokeVerification` (BC-14 `RevokeEmployerVerification`) | `EmployerVerificationRevoked(EmployerId employerId, String reason, Instant revokedAt)` | `Employer` | `employerId` |
| **`EmployerReactivated` (#51)** | `ReinstateEmployer` (BC-14) | `EmployerReactivated(EmployerId employerId, Instant reactivatedAt)` | `Employer` | `employerId` |

No module-internal domain events cross a transaction (the kernel has no in-module dispatcher, Saga KF-8). The `Employer` follows its `VerificationRequest` through the state-based command `SyncEmployerVerificationStatus` (§10), sent by the auto-check worker, by the `VerificationOfficerCommands` implementation and by the reconciler (Saga §3.2 steps 3, 4, 6, 10). Membership changes are not published; they are local and audited in `membership_change`.

Payload enums: none (`method` is a `String`). If a payload enum is introduced later, adding a constant to it is breaking and needs a `V2` event (CX-07, Foundations §6.5 item 7).

Consumers (Event Map): #49 → NTF; #50 → JD (badge off on all listings), NTF; #51 → MR (`employerActive=true`), NTF. JP does **not** auto-resume postings on #51. BO re-enables member logins synchronously through `memberUserAccountIds` (G-EV-04).

### §8.2 Consumed

| Event (#) | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|
| `UserAccountActivated` (#45) | BC-01 IAM | `AccountType` is imported from `org.jobsite.identityaccess.contracts.events` (CX-01, R10). If `accountType == EMPLOYER`: find the employer where `userAccountId` is `OWNER` → `ActivateEmployerAccount(employerId)`. If not found → retry (3× backoff), then log + ack. | `eventId` (inbox, `UserAccountActivatedHandler`) |
| `EmployerActivated` (#20) | BC-05 itself | `OpenVerificationRequest(employerId)` **only** → `AUTO_CHECK_PENDING` (`_VERIFICATION_OPEN_EXISTS` = `Success`). The automatic check is done by `VerificationAutoCheckWorker` (Saga §3.2 steps 2–3). | `eventId` + INV-07 (partial unique index) |

Removed (Saga §3.2 step 4): the internal `VerificationRequestApproved` / `VerificationRequestRejected` reactions. `SyncEmployerVerificationStatus` replaces them; idempotency is state-based (`lastAppliedVerificationRequestId`).

---

## §9 Integration

### §9.1 Events consumed → handler

| Event | Handler class |
|---|---|
| #45 `UserAccountActivated` | `application.subscriber.UserAccountActivatedHandler` |
| #20 `EmployerActivated` (own) | `application.process.OnEmployerActivated` (name `employer.OnEmployerActivated`) → `OpenVerificationRequest` (SAGA-EV-1; replaces `EmployerOnboardingProcess#onEmployerActivated`) |
| (scheduled, `fixedDelay` 5 s) | `infrastructure.scheduling.VerificationAutoCheckScheduler` → `application.process.VerificationAutoCheckWorker`: claims up to 20 `AUTO_CHECK_PENDING` requests (`FOR UPDATE SKIP LOCKED`, claim committed before the call); per request: `AutomaticVerificationService.check` outside any transaction → top-level `RecordAutoCheckResult` → top-level `SyncEmployerVerificationStatus` (SAGA-EV-2) |
| (scheduled, every 5 min) | `infrastructure.scheduling.VerificationStatusReconcilerScheduler` → `application.process.VerificationStatusReconciler`: employers whose `verificationStatus` disagrees with their latest request → `SyncEmployerVerificationStatus`, one employer per transaction; WARN after 3 failed attempts for the same employer (SAGA-EV-4) |

`application.process.EmployerVerificationProcess` holds the alignment logic used by `SyncEmployerVerificationStatusHandler`, the worker and the reconciler (SAGA-EV-3).

### §9.2 APIs called (ports in `domain/port`)

| Port | Provider | Methods |
|---|---|---|
| `IdentityProvisioning` | BC-01 identity-access `IdentityProvider` | `Result<UserAccountId> createEmployerOwnerAccount(String email, String mobileE164, char[] password, Language preferredLanguage)` → adapter calls `createUserAccount(new CreateUserAccountRequest(AccountType.EMPLOYER, Role.EMPLOYER_OWNER, …))`; `AccountType` is imported from `org.jobsite.identityaccess.contracts.events` (CX-01). `Result<Void> deleteUnactivatedAccount(UserAccountId id)` (compensation). `Result<Void> grantEmployerRole(UserAccountId target, MembershipRole role)` / `Result<Void> revokeEmployerRole(UserAccountId target, MembershipRole role)` → `grantEmployerRole` / `revokeEmployerRole(target, Role.EMPLOYER_OWNER | EMPLOYER_RECRUITER)`, system caller (XR-13). Error mapping: `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` → `_PASSWORD_POLICY`; `IDENTITY_ACCESS_EMAIL_TAKEN` / `_MOBILE_TAKEN` → `_EMAIL_TAKEN` / `_MOBILE_TAKEN`; `IDENTITY_ACCESS_INVALID_MOBILE` → `_INVALID_MOBILE`; `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND` → `_USER_ACCOUNT_NOT_FOUND`; `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE` → `_MEMBER_NOT_ELIGIBLE`; `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` → `_IDENTITY_UNAVAILABLE`. Nested IAM sends run in their own transaction (K-47). |
| `GovernmentRegistry` | external registry via ACL adapter (`infrastructure/adapter/StubGovernmentRegistry` in Phase 1) | `CheckOutcome checkRegistrationNumber(RegistrationNumber n)`; `CheckOutcome checkVatNumber(VatNumber n)`; `CheckOutcome checkMobile(CompanyId companyId, MobileNumber m)` |
| `DocumentStore` | BC-03 document-language `DocumentStore` | `Result<DocumentId> store(EmployerId owner, CompanyFilePurpose purpose, String fileName, String contentType, InputStream content, long sizeBytes)`; `Result<SignedUrl> signedUrl(DocumentId id, Duration ttl)`; `Result<URI> publicUrl(DocumentId id)` (logo/images only, XR-18); `Result<Void> delete(DocumentId id)`; `UploadRules uploadRules(CompanyFilePurpose purpose)`. Local `CompanyFilePurpose {LOGO, IMAGE, DOCUMENT}` maps to BC-03 `COMPANY_LOGO` / `COMPANY_IMAGE` / `COMPANY_DOCUMENT`, `OwnerType.EMPLOYER` (XR-38). Errors: `DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT` → `_UNSUPPORTED_FILE_TYPE`; `_FILE_TOO_LARGE` → `_FILE_TOO_LARGE`; `_STORAGE_UNAVAILABLE` → `_DOCUMENT_STORE_UNAVAILABLE`. |
| `TaxonomyReader` | BC-02 taxonomy `TaxonomyReader` | `boolean referenceValueExists(ReferenceList list, String code)` with local enum `ReferenceList {INDUSTRY, COMPANY_SIZE}`; the adapter maps to `referenceList(ReferenceListKey.INDUSTRY | COMPANY_SIZE)` (XR-47). |

### §9.3 Public API exposed (`contracts/api`)

```java
package org.jobsite.employer.contracts.api;

import org.jobsite.buildingblocks.contracts.Page;      // XR-30
import org.jobsite.buildingblocks.domain.Result;       // R3 amended, G-XQ-02

/** For BC-07, BC-11, BC-13 ownership checks; BC-15 recipients; BC-14 member logins. Shape per Foundations §8.3 (XR-19). */
public interface EmployerMembershipReader {
    Optional<EmployerMembershipView> findByUserAccountId(UserAccountId userAccountId);
    boolean isMember(UserAccountId userAccountId, EmployerId employerId);
    boolean isOwner(UserAccountId userAccountId, EmployerId employerId);
    /** All members of the employer, OWNERs first (then by addedAt). Returned whatever the employer status is. Empty if unknown. (XR-14, G-XQ-09) */
    List<UserAccountId> memberUserAccountIds(EmployerId employerId);
}
public record EmployerMembershipView(EmployerId employerId, UserAccountId userAccountId,
    String role /*OWNER|RECRUITER*/, String employerStatus) {}

/** For BC-07, BC-12, BC-13 (name/logo after #21c) and the public company page. No contact data. */
public interface EmployerPublicProfileReader {
    Optional<EmployerPublicProfile> findPublicProfile(EmployerId employerId);
}
public record EmployerPublicProfile(EmployerId employerId, String name, String description, String descriptionLanguage,
    String industryCode, String companySizeCode, String governorate, String locality, String website,
    DocumentId logoDocumentId, List<DocumentId> imageDocumentIds, boolean verifiedBadge, String status) {}

/** For BC-14: officer decisions (US-31). officerId = acting staff UserAccountId (G-XQ-12).
 *  Each implementation method sends two commands, each in its own REQUIRES_NEW transaction (K-47):
 *  the request transition, then SyncEmployerVerificationStatus (Saga §3.2 step 6). approve refuses with
 *  EMPLOYER_NOT_ACTIVE when the employer is not ACTIVE. */
public interface VerificationOfficerCommands {
    Result<Void> approve(EmployerId employerId, UserAccountId officerId);
    Result<Void> reject(EmployerId employerId, UserAccountId officerId, String reason);        // → #49
    Result<Void> markContacted(EmployerId employerId, UserAccountId officerId, String note);
    Result<Void> returnToManualReview(EmployerId employerId, UserAccountId officerId);         // BC-14 command, XR-28
}

/** For BC-14: queue details incl. documents (US-31 AC1, US-34 AC3). */
public interface EmployerVerificationReader {
    Optional<VerificationCaseView> findOpenCase(EmployerId employerId);
    /** Signed URL (TTL 5 min) for one company document of this employer. BC-14 has checked the officer role. (XR-16) */
    Result<URI> documentUrl(EmployerId employerId, DocumentId documentId, UserAccountId officerId);
}
public record VerificationCaseView(UUID verificationRequestId, EmployerId employerId, String state,
    String companyName, String companyId, String registrationNumber, String vatNumber,
    String email, String mobile, Map<String, String> autoCheckResult,
    List<CompanyDocumentView> documents, List<DecisionView> decisions, Instant openedAt) {}
public record CompanyDocumentView(DocumentId documentId, String type, String displayName, Instant uploadedAt) {}
public record DecisionView(UserAccountId officerId, String decision, String reason, Instant at) {}

/** For BC-14: account administration (US-52) and revocation (US-32). */
public interface EmployerAdminCommands {
    Result<Void> deactivate(EmployerId employerId, AdminId adminId, String reason);              // → #21d
    Result<Void> ban(EmployerId employerId, AdminId adminId, String reason);                     // → #21d
    Result<Void> reinstate(EmployerId employerId, AdminId adminId);                              // → #51
    Result<Void> revokeVerification(EmployerId employerId, UserAccountId actingStaff, String reason); // → #50; VERIFICATION_OFFICER or ADMIN
}

/** For BC-14: employer account search (US-52 AC1). (XR-16) */
public interface EmployerAdminReader {
    /** status = EmployerStatus name, or null for all. Sorted by registeredAt desc.
     *  page ≥ 0, 1 ≤ size ≤ 100; otherwise IllegalArgumentException (precondition, CX-05, Foundations §3.6). */
    Page<EmployerAccountSummary> search(String status, int page, int size);
}
public record EmployerAccountSummary(EmployerId employerId, String companyName, String companyId,
    String status, String verificationStatus, int memberCount, Instant registeredAt) {}
```

`search` preconditions: `page ≥ 0` and `1 ≤ size ≤ 100`, otherwise `IllegalArgumentException` (a caller bug; BC-14 validates `size ≤ 100` at its own REST boundary). There is no error code (CX-05; `EMPLOYER_INVALID_PAGE` deleted). `documentUrl` errors: `EMPLOYER_DOCUMENT_NOT_FOUND` (unknown, deleted or not this employer's document), `EMPLOYER_DOCUMENT_STORE_UNAVAILABLE`.

---

## §10 Commands and queries

Error-code prefix `EMPLOYER_`. The controller gets `Actor` from kernel `CurrentUser.actor()`. "Member" and "OWNER" checks use `actor.userAccountId()` + the membership of the target employer, applying `EmployerRoleMatrix` (G-XQ-34). Event- and schedule-triggered commands use `Actor.system()`.

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `RegisterEmployer` | `RegisterEmployerCommand(String companyName, String email, String mobile, String companyId, String registrationNumber, String vatNumber, char[] password, Language preferredLanguage)` | `Result<EmployerId>` | `_INVALID_EMAIL`, `_INVALID_MOBILE`, `_INVALID_COMPANY_ID`, `_INVALID_REGISTRATION_NUMBER`, `_INVALID_VAT_NUMBER`, `_COMPANY_ID_TAKEN`, `_REGISTRATION_NUMBER_TAKEN`, `_EMAIL_TAKEN`, `_MOBILE_TAKEN`, `_PASSWORD_POLICY`, `_IDENTITY_UNAVAILABLE` | #19 | `GUEST` |
| `CompleteRegistrationStep2` | `CompleteRegistrationStep2Command(EmployerId id, URI website, String industryCode, String companySizeCode, Address address, UserText description, Actor actor)` | `Result<Void>` | `_NOT_FOUND`, `_INVALID_URL`, `_UNKNOWN_INDUSTRY`, `_UNKNOWN_COMPANY_SIZE`, `_NOT_OWNER` | #21c | `EMPLOYER_OWNER` (also while `PENDING_ACTIVATION`) |
| `ActivateEmployerAccount` | `ActivateEmployerAccountCommand(EmployerId id)` | `Result<Void>` | `_INVALID_TRANSITION` (idempotent no-op if already `ACTIVE`) | #20 | system (#45) |
| `OpenVerificationRequest` | `OpenVerificationRequestCommand(EmployerId id)` | `Result<VerificationRequestId>` | `_VERIFICATION_OPEN_EXISTS` (treated as success by the #20 handler) | — | system (#20) |
| `RecordAutoCheckResult` | `RecordAutoCheckResultCommand(VerificationRequestId id, RegistryCheckResult result)` | `Result<VerificationState>` | `_VERIFICATION_INVALID_TRANSITION` (only from `AUTO_CHECK_PENDING`; the worker treats it as "already done") | #21b if `MANUAL_REVIEW`; none if `VERIFIED` (the employer follows via `SyncEmployerVerificationStatus`) | system (`VerificationAutoCheckWorker`) |
| `SyncEmployerVerificationStatus` | `SyncEmployerVerificationStatusCommand(EmployerId employerId)` | `Result<Void>` | `_NOT_FOUND` | #21a when the alignment marks the employer `VERIFIED`; nothing when nothing changes | system (worker, `VerificationOfficerCommands` implementation, reconciler). Reads the latest request read-only and writes **only** `Employer` (`EmployerVerificationAlignment`, Saga §3.2 step 4) |
| `ApproveVerification` | `ApproveVerificationCommand(EmployerId employerId, UserAccountId officerId)` | `Result<Void>` | `_VERIFICATION_NOT_FOUND`, `_VERIFICATION_INVALID_TRANSITION`, `_NOT_ACTIVE` (the handler reads `Employer` first; not `ACTIVE` → refused, request unchanged, INV-03) | none in this transaction; the following `SyncEmployerVerificationStatus` publishes #21a | `VERIFICATION_OFFICER`, `ADMIN` via BC-14 |
| `RejectVerification` | `RejectVerificationCommand(EmployerId employerId, UserAccountId officerId, String reason)` | `Result<Void>` | `_VERIFICATION_REASON_REQUIRED`, `_VERIFICATION_INVALID_TRANSITION`, `_VERIFICATION_NOT_FOUND` | **#49** (same transaction as `REJECTED`); the following `SyncEmployerVerificationStatus` sets the Employer `UNVERIFIED` | same |
| `MarkContacted` | `MarkContactedCommand(EmployerId employerId, UserAccountId officerId, String note)` | `Result<Void>` | `_VERIFICATION_INVALID_TRANSITION`, `_VERIFICATION_NOT_FOUND` | — | same |
| `ReturnToManualReview` | `ReturnToManualReviewCommand(EmployerId employerId, UserAccountId officerId)` | `Result<Void>` | `_VERIFICATION_INVALID_TRANSITION`, `_VERIFICATION_NOT_FOUND` | — | same (BC-14 command, XR-28) |
| ~~`MarkVerified`~~, ~~`MarkVerificationRejected`~~ | replaced by `SyncEmployerVerificationStatus` (Saga §3.2 step 4); `Employer.markVerified` / `markVerificationRejected` remain as aggregate methods called by the alignment | | | | |
| `RequestReverification` | `RequestReverificationCommand(EmployerId id, Actor actor)` | `Result<VerificationRequestId>` | `_VERIFICATION_OPEN_EXISTS`, `_NOT_ACTIVE`, `_ALREADY_VERIFIED`, `_NOT_OWNER` | — (opens a request `AUTO_CHECK_PENDING` and sets the Employer `PENDING`; the worker runs the check) | `EMPLOYER_OWNER`, when no open request and status `UNVERIFIED`/`REVOKED` (BC05-Q05) |
| `RevokeVerification` | `RevokeVerificationCommand(EmployerId id, UserAccountId actingStaff, String reason)` | `Result<Void>` | `_INVALID_TRANSITION` (not `VERIFIED`), `_REASON_REQUIRED` | **#50** | `VERIFICATION_OFFICER`, `ADMIN` via BC-14 (G-EV-03) |
| `UpdateCompanyProfile` | `UpdateCompanyProfileCommand(EmployerId id, String name, UserText description, String industryCode, String companySizeCode, Address address, URI website, Actor actor)` | `Result<Void>` | `_INVALID_URL`, `_UNKNOWN_INDUSTRY`, `_UNKNOWN_COMPANY_SIZE`, `_NOT_OWNER`, `_FIELD_INVALID` | #21c (`changedFields`) | `EMPLOYER_OWNER` |
| `SetLogo` | `SetLogoCommand(EmployerId id, String fileName, String contentType, long size, InputStream content, Actor actor)` | `Result<DocumentId>` | `_UNSUPPORTED_FILE_TYPE`, `_FILE_TOO_LARGE`, `_DOCUMENT_STORE_UNAVAILABLE`, `_NOT_OWNER` | #21c (`["logo"]`); old logo deleted via `DocumentStore` | `EMPLOYER_OWNER` |
| `AddCompanyImage` / `RemoveCompanyImage` | `AddCompanyImageCommand(EmployerId id, …file, Actor actor)` / `RemoveCompanyImageCommand(EmployerId id, DocumentId documentId, Actor actor)` | `Result<DocumentId>` / `Result<Void>` | as `SetLogo`, `_IMAGE_LIMIT` (> 10), `_DOCUMENT_NOT_FOUND` | #21c (`["images"]`) | `EMPLOYER_OWNER` |
| `UploadCompanyDocument` | `UploadCompanyDocumentCommand(EmployerId id, CompanyDocumentType type, String displayName, String contentType, long size, InputStream content, Actor actor)` | `Result<DocumentId>` | `_UNSUPPORTED_FILE_TYPE`, `_FILE_TOO_LARGE`, `_NOT_OWNER` | — | `EMPLOYER_OWNER` |
| `ReplaceCompanyDocument` | `ReplaceCompanyDocumentCommand(EmployerId id, DocumentId old, …file, Actor actor)` | `Result<DocumentId>` | + `_DOCUMENT_NOT_FOUND` | — | `EMPLOYER_OWNER` |
| `DeleteCompanyDocument` | `DeleteCompanyDocumentCommand(EmployerId id, DocumentId documentId, Actor actor)` | `Result<Void>` | `_DOCUMENT_NOT_FOUND`, `_NOT_OWNER` | — | `EMPLOYER_OWNER` |
| `AddMember` | `AddMemberCommand(EmployerId id, UserAccountId userAccountId, MembershipRole role, Actor actor)` | `Result<Void>` | `_USER_ALREADY_MEMBER`, `_NOT_OWNER`, `_USER_ACCOUNT_NOT_FOUND`, `_MEMBER_NOT_ELIGIBLE`, `_IDENTITY_UNAVAILABLE` | — (audited). Order: local checks → IAM `grantEmployerRole` → save; on save failure → `revokeEmployerRole` (compensation) | `EMPLOYER_OWNER` (adds an existing IAM user, G-XQ-13) |
| `RemoveMember` | `RemoveMemberCommand(EmployerId id, UserAccountId userAccountId, Actor actor)` | `Result<Void>` | `_LAST_OWNER`, `_NOT_MEMBER`, `_NOT_OWNER`, `_IDENTITY_UNAVAILABLE` | — (audited). Order: local checks → IAM `revokeEmployerRole` → save; on save failure → `grantEmployerRole` (compensation) | `EMPLOYER_OWNER` |
| `DeactivateEmployer` / `BanEmployer` | `DeactivateEmployerCommand(EmployerId id, AdminId adminId, String reason)` / `BanEmployerCommand(...)` | `Result<Void>` | `_INVALID_TRANSITION`, `_REASON_REQUIRED` | #21d | `ADMIN` via BC-14 |
| `ReinstateEmployer` | `ReinstateEmployerCommand(EmployerId id, AdminId adminId)` | `Result<Void>` | `_INVALID_TRANSITION` | **#51** | `ADMIN` via BC-14 |
| Query `GetMyEmployer` | `GetMyEmployerQuery(Actor actor)` | `Result<MyEmployerDto>` (incl. status, verificationStatus, badge, registrationStep, members; document metadata for OWNER only) | `_NOT_MEMBER` | — | `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER` |
| Query `GetCompanyProfile` | `GetCompanyProfileQuery(EmployerId id)` | `Result<EmployerPublicProfile>` (+ `logoUrl`, `imageUrls` via `DocumentStore.publicUrl`) | `_NOT_FOUND` (also when not `ACTIVE`) | — | any |
| Query `GetCompanyDocumentUrl` | `GetCompanyDocumentUrlQuery(EmployerId id, DocumentId documentId, Actor actor)` | `Result<URI>` (TTL 5 min) | `_DOCUMENT_NOT_FOUND`, `_FORBIDDEN` | — | OWNER of the employer, `ADMIN`, `VERIFICATION_OFFICER` |
| Query `GetVerificationStatus` | `GetVerificationStatusQuery(EmployerId id, Actor actor)` | `Result<VerificationStatusDto>` (`verificationStatus`, `requestState`, `nextStepMessageKey`) | `_NOT_MEMBER` | — | members |
| Query `GetUploadRules` | `GetUploadRulesQuery()` | `Result<UploadRulesDto>` (logo, image + `maxImages=10`, document; from BC-03) | `_DOCUMENT_STORE_UNAVAILABLE` | — | any |
| Query `SearchEmployers` (via `EmployerAdminReader`) | `SearchEmployersQuery(String status, int page, int size)` | `Page<EmployerAccountSummary>` | — (`IllegalArgumentException` when `page < 0` or `size ∉ 1…100`, CX-05) | — | BC-14 (Java) |
| Query `GetVerificationDocumentUrl` (via `EmployerVerificationReader.documentUrl`) | `GetVerificationDocumentUrlQuery(EmployerId id, DocumentId documentId, UserAccountId officerId)` | `Result<URI>` | `_DOCUMENT_NOT_FOUND`, `_DOCUMENT_STORE_UNAVAILABLE` | — | BC-14 (Java; officer role checked by BC-14) |
| Query `GetMemberUserAccountIds` (via `EmployerMembershipReader`) | `EmployerId` | `List<UserAccountId>` | — | — | BC-14, BC-15 (Java) |

---

## §11 Persistence

Schema `employer`. No cross-schema FKs.

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `employer` | `id uuid`, `company_id varchar(32) not null`, `registration_number varchar(32) null`, `vat_number varchar(32) null`, `email varchar(254) not null`, `mobile varchar(16) not null`, `registration_step varchar(16) not null`, `status varchar(24) not null`, `status_reason varchar(500) null`, `verification_status varchar(16) not null`, `verification_method varchar(8) null`, `verified_at timestamptz null`, `last_applied_verification_request_id uuid null`, `name varchar(200) not null`, `description text null`, `description_language varchar(2) null`, `industry_code varchar(64) null`, `company_size_code varchar(32) null`, `governorate varchar(64) null`, `locality varchar(128) null`, `address_line varchar(256) null`, `website varchar(2048) null`, `logo_document_id uuid null`, `preferred_language varchar(2) not null`, `registered_at timestamptz not null`, `version bigint not null` | `id` | `uq_employer_company_id (company_id)`; `uq_employer_registration_number (registration_number) WHERE NOT NULL`; `ix_employer_status (status, registered_at desc)` (for `EmployerAdminReader.search`) |
| `company_image` | `employer_id uuid not null` (FK → `employer`), `document_id uuid not null`, `position smallint not null CHECK (position BETWEEN 0 AND 9)` | `(employer_id, document_id)` | — |
| `company_document` | `document_id uuid`, `employer_id uuid not null` FK, `document_type varchar(32) not null`, `display_name varchar(200) not null`, `uploaded_at timestamptz not null` | `document_id` | `ix_company_document_employer` |
| `employer_membership` | `user_account_id uuid`, `employer_id uuid not null` FK, `role varchar(16) not null`, `added_at timestamptz not null` | `user_account_id` (INV-06) | `ix_membership_employer (employer_id, role, added_at)` (for `memberUserAccountIds` ordering) |
| `membership_change` | `id uuid`, `employer_id uuid not null`, `user_account_id uuid not null`, `change varchar(16) not null` (`ADDED`/`REMOVED`/`ROLE_CHANGED`), `role varchar(16) not null`, `acting_user_account_id uuid not null`, `at timestamptz not null` | `id` | `ix_membership_change_employer (employer_id, at)` (append-only) |
| `verification_request` | `id uuid`, `employer_id uuid not null`, `state varchar(24) not null`, `check_registration_number varchar(12) null`, `check_vat_number varchar(12) null`, `check_mobile varchar(12) null`, `checked_at timestamptz null`, `opened_at timestamptz not null`, `closed_at timestamptz null`, `version bigint not null` | `id` | `uq_verification_open (employer_id) WHERE state IN ('AUTO_CHECK_PENDING','MANUAL_REVIEW','CONTACTED')` (INV-07); `ix_verification_state (state)` |
| `verification_decision` | `id uuid`, `verification_request_id uuid not null` FK, `officer_id uuid not null`, `decision varchar(24) not null`, `reason varchar(1000) null`, `at timestamptz not null` | `id` | `ix_decision_request` |
| `outbox` | as BC-04 §11 / 00-Shared-Foundations | `id` | `ix_outbox_unpublished` |
| `inbox` | `event_id uuid`, `handler varchar(100)`, `event_type varchar(100)`, `processed_at timestamptz` | `(event_id, handler)` | — |

`employer_membership.employer_id` is an intra-schema FK. `user_account_id` references IAM by ID only.

**Flyway outline**
- `V1__employer_baseline.sql`: schema, `employer`, `company_image`, `company_document`, `employer_membership`, `membership_change`.
- `V2__verification.sql`: `verification_request`, `verification_decision`, partial unique index.
- `V3__outbox_inbox.sql`.

No new table for the saga: `verification_request` (`ix_verification_state`) is the worker queue, and the reconciler compares `employer` with the latest `verification_request` in the same schema. Application properties: `jobsite.employer.verification.auto-check-delay=PT5S`, `jobsite.employer.verification.auto-check-batch=20`, `jobsite.employer.verification.reconcile-interval=PT5M`. Manual review has no timeout property (Q-SAGA-05).

---

## §12 REST endpoints

Base `/api/v1`. Officer and admin actions go through BC-14 (Java API in §9.3), so there is no officer REST here.

| Method | Path | Role | Request DTO | Response DTO | Success | Errors |
|---|---|---|---|---|---|---|
| POST | `/employers` | `GUEST` | `RegisterEmployerRequest{companyName,email,mobile,companyId,registrationNumber?,vatNumber?,password,preferredLanguage}` | `RegisteredEmployerResponse{employerId,status,registrationStep}` | 201 | 400 `_INVALID_*`, `_PASSWORD_POLICY`; 409 `_COMPANY_ID_TAKEN`, `_REGISTRATION_NUMBER_TAKEN`, `_EMAIL_TAKEN`, `_MOBILE_TAKEN` (problem includes `contactUrl`, `recoveryUrl`); 503 `_IDENTITY_UNAVAILABLE` |
| PUT | `/employers/{employerId}/registration/step-2` | `EMPLOYER_OWNER` | `RegistrationStep2Request{website,industryCode,companySizeCode,address{governorate,locality,line},description{text,language}}` | `MyEmployerResponse` | 200 | 400 `_INVALID_URL`, `_UNKNOWN_INDUSTRY`, `_UNKNOWN_COMPANY_SIZE`; 403 `_NOT_OWNER` |
| GET | `/employers/me` | `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER` | — | `MyEmployerResponse` | 200 | 404 `_NOT_MEMBER` |
| GET | `/employers/{employerId}/verification` | members | — | `VerificationStatusResponse{verificationStatus,requestState,nextStepMessageKey}` | 200 | 403 `_NOT_MEMBER` |
| POST | `/employers/{employerId}/verification-requests` | `EMPLOYER_OWNER` | — | `VerificationStatusResponse` | 202 | 409 `_VERIFICATION_OPEN_EXISTS`, `_ALREADY_VERIFIED`, `_NOT_ACTIVE`; 403 `_NOT_OWNER` |
| GET | `/employers/{employerId}/profile` | any | — | `CompanyProfileResponse{…EmployerPublicProfile, logoUrl, imageUrls[], verifiedBadge}` | 200 | 404 `_NOT_FOUND` |
| PUT | `/employers/{employerId}/profile` | `EMPLOYER_OWNER` | `UpdateCompanyProfileRequest` | `CompanyProfileResponse` | 200 | 400, 403 `_NOT_OWNER` |
| PUT | `/employers/{employerId}/logo` | `EMPLOYER_OWNER` | multipart `file` | `MediaResponse{documentId,url}` | 200 | 415 `_UNSUPPORTED_FILE_TYPE`, 413 `_FILE_TOO_LARGE` (with `allowedTypes`, `maxBytes`), 403 |
| POST | `/employers/{employerId}/images` | `EMPLOYER_OWNER` | multipart `file` | `MediaResponse` | 201 | 415, 413, 409 `_IMAGE_LIMIT` |
| DELETE | `/employers/{employerId}/images/{documentId}` | `EMPLOYER_OWNER` | — | — | 204 | 404 |
| GET | `/employers/upload-rules` | any | — | `UploadRulesResponse{logo{allowedTypes,maxBytes}, image{allowedTypes,maxBytes,maxCount}, document{allowedTypes,maxBytes}}` (from BC-03) | 200 | 503 `_DOCUMENT_STORE_UNAVAILABLE` |
| GET | `/employers/{employerId}/documents` | OWNER of the employer, `ADMIN`, `VERIFICATION_OFFICER` | — | `CompanyDocumentView[]` | 200 | 403 `_FORBIDDEN` |
| POST | `/employers/{employerId}/documents` | `EMPLOYER_OWNER` | multipart `file`, `type`, `displayName` | `CompanyDocumentView` | 201 | 415, 413, 403 |
| PUT | `/employers/{employerId}/documents/{documentId}` | `EMPLOYER_OWNER` | multipart `file` | `CompanyDocumentView` | 200 | 404, 415, 413 |
| DELETE | `/employers/{employerId}/documents/{documentId}` | `EMPLOYER_OWNER` | — | — | 204 | 404, 403 |
| GET | `/employers/{employerId}/documents/{documentId}/url` | OWNER of the employer, `ADMIN`, `VERIFICATION_OFFICER` | — | `SignedUrlResponse{url,expiresAt}` | 200 | 403 `_FORBIDDEN`, 404 |
| POST | `/employers/{employerId}/members` | `EMPLOYER_OWNER` | `AddMemberRequest{userAccountId,role}` | `MemberResponse` | 201 | 409 `_USER_ALREADY_MEMBER`; 404 `_USER_ACCOUNT_NOT_FOUND`; 422 `_MEMBER_NOT_ELIGIBLE`; 403; 503 `_IDENTITY_UNAVAILABLE` |
| DELETE | `/employers/{employerId}/members/{userAccountId}` | `EMPLOYER_OWNER` | — | — | 204 | 409 `_LAST_OWNER`; 404 `_NOT_MEMBER`; 503 `_IDENTITY_UNAVAILABLE` |

`EMPLOYER_RECRUITER`, `JOB_SEEKER` and `GUEST` get 403 on every `/documents` path (INV-04, G-XQ-34).

---

## §13 Test cases

### §13.1 Unit

| ID | Given | When | Then |
|---|---|---|---|
| T-BC05-U01 | valid Step 1 data, owner U | `EmployerFactory.register` | `PENDING_ACTIVATION`, `STEP_1_DONE`, `UNVERIFIED`, one member U `OWNER`; #19 recorded with `employerId` and `registeredAt` only |
| T-BC05-U02 | `CompanyId("a")` / `"ABC-123"` | construct | first `_INVALID_COMPANY_ID`, second OK |
| T-BC05-U03 | `PENDING_ACTIVATION` | `activate` | `ACTIVE`, `verificationStatus=PENDING`, #20 recorded; second `activate` → no-op, no event |
| T-BC05-U04 | `ACTIVE` + `VERIFIED` | `hasVerifiedBadge()` | true; after `deactivate` → false (INV-02) |
| T-BC05-U05 | `DEACTIVATED`, `PENDING` | `markVerified(MANUAL)` | `_NOT_ACTIVE` (INV-03) |
| T-BC05-U06 | one OWNER | `removeMember(owner)` | `_LAST_OWNER` (INV-05); with 2 owners → success |
| T-BC05-U07 | full `EmployerStatus` transition table | each command | allowed transitions succeed; others `_INVALID_TRANSITION` |
| T-BC05-U08 | `VerificationRequest` `AUTO_CHECK_PENDING` | `recordAutoCheckResult(MATCH,MATCH,MATCH)` | `VERIFIED`, `closedAt` set; no event recorded by the request (INV-08) |
| T-BC05-U09 | `AUTO_CHECK_PENDING` | result `(MATCH, MISMATCH, MATCH)` | `MANUAL_REVIEW`, #21b reason `CHECK_MISMATCH:vatNumber` |
| T-BC05-U10 | `AUTO_CHECK_PENDING` | result all `UNAVAILABLE` (stub) | `MANUAL_REVIEW`, #21b reason `REGISTRY_UNAVAILABLE` |
| T-BC05-U11 | `MANUAL_REVIEW` | `reject(officer, "")` | `_VERIFICATION_REASON_REQUIRED` (INV-09) |
| T-BC05-U12 | `MANUAL_REVIEW` | `markContacted` → `approve` | `CONTACTED` then `VERIFIED`; 2 decisions recorded |
| T-BC05-U13 | `VERIFIED` / `REJECTED` | any command | `_VERIFICATION_INVALID_TRANSITION` (INV-10) |
| T-BC05-U14 | full `VerificationState` table (5 states × 6 commands) | each | matches the §5.2 diagram exactly |
| T-BC05-U15 | `AutomaticVerificationService` with a registry fake that throws a timeout | `check` | all `UNAVAILABLE` |
| T-BC05-U16 | identity without VAT | `check` | `vatNumber=UNAVAILABLE`, registry `checkVatNumber` not called |
| T-BC05-U17 | `CompanyDocumentAccessPolicy` | requester `JOB_SEEKER` / RECRUITER member / `VERIFICATION_OFFICER` / OWNER of this employer / OWNER of another employer | false / **false** / true / true / false (INV-04, G-XQ-34) |
| T-BC05-U18 | `STEP_1_DONE` | `completeStep2(valid)` | `STEP_2_DONE`, #21c with changed fields |
| T-BC05-U19 | `VERIFIED` | `revokeVerification("fraud")` | `REVOKED`, badge false; `EmployerVerificationRevoked(reason="fraud")` recorded (INV-15) |
| T-BC05-U20 | `UploadRules` from a `COMPANY_LOGO` view (PNG/JPEG, 2 MB) | `check("image/gif", 1 MB)` / `check("image/png", 3 MB)` | `_UNSUPPORTED_FILE_TYPE` / `_FILE_TOO_LARGE` |
| T-BC05-U21 | `MANUAL_REVIEW` | `reject(officer, "docs invalid")` | `REJECTED`; `EmployerVerificationRejected(employerId, "docs invalid", rejectedAt)` recorded (INV-09) |
| T-BC05-U22 | Employer `PENDING` | `markVerificationRejected` | `UNVERIFIED`; badge false; no integration event |
| T-BC05-U23 | `UNVERIFIED` / `PENDING` / `REVOKED` | `revokeVerification("x")` | `_INVALID_TRANSITION` (INV-15) |
| T-BC05-U24 | `BANNED` with `VERIFIED` | `reinstate` | `ACTIVE`, still `VERIFIED`, badge true; `EmployerReactivated` recorded (INV-16) |
| T-BC05-U25 | 10 images | `addImage` | `_IMAGE_LIMIT` (INV-14) |
| T-BC05-U26 | `EmployerRoleMatrix` | `canManageCompany(RECRUITER)` / `canReadCompany(RECRUITER)` | false / true (INV-12) |

### §13.2 Application

| ID | Given | When | Then |
|---|---|---|---|
| T-BC05-A01 | provisioning fake returns U; companyId free | `RegisterEmployerHandler` | employer saved, membership U OWNER, outbox #19; provisioning called with `AccountType.EMPLOYER`, `Role.EMPLOYER_OWNER` |
| T-BC05-A02 | companyId taken | register | `_COMPANY_ID_TAKEN`; provisioning not called |
| T-BC05-A03 | save fails after provisioning | register | `deleteUnactivatedAccount(U)` called |
| T-BC05-A04 | #45 `EMPLOYER` for owner U, delivered twice | `UserAccountActivatedHandler` | employer `ACTIVE`; one #20 in the outbox |
| T-BC05-A05 | #45 `SEEKER` | handler | ignored |
| T-BC05-A06 | request `AUTO_CHECK_PENDING`; `StubGovernmentRegistry` | `VerificationAutoCheckWorker.runOnce()` | `MANUAL_REVIEW`; outbox #21b reason `REGISTRY_UNAVAILABLE`; the registry fake asserts no transaction was active during the call; employer `PENDING` after the sync (T-SAGA-EmployerVerification-02) |
| T-BC05-A07 | request `AUTO_CHECK_PENDING`; registry fake returns `MATCH` ×3 | worker run | request `VERIFIED`; employer `VERIFIED` with method `AUTO`; exactly one #21a (T-SAGA-EmployerVerification-03) |
| T-BC05-A08 | `ACTIVE` employer E without a request | own #20 → `OnEmployerActivated`, then #20 again (new `eventId`) | exactly one request `AUTO_CHECK_PENDING`; no registry call inside the handler; second delivery `Success`, no second request (INV-07; T-SAGA-EmployerVerification-01) |
| T-BC05-A09 | `MANUAL_REVIEW`, employer `ACTIVE`; variant with employer `BANNED` | `VerificationOfficerCommands.approve(E, officer)` | `ACTIVE`: request `VERIFIED`, decision stored, employer `VERIFIED` `MANUAL` after the second send, one #21a; `BANNED`: `_NOT_ACTIVE`, request unchanged, no event (T-SAGA-EmployerVerification-06) |
| T-BC05-A10 | `MANUAL_REVIEW` | `VerificationOfficerCommands.reject(reason="docs invalid")`; `reject` with a blank reason | request `REJECTED` with reason stored; outbox **#49** `{employerId, "docs invalid", rejectedAt}` in the same transaction; employer `UNVERIFIED` after the sync; blank → `_VERIFICATION_REASON_REQUIRED` (T-SAGA-EmployerVerification-07) |
| T-BC05-A11 | `EmployerAdminCommands.deactivate` | handler | `DEACTIVATED`, #21d with reason; `EmployerMembershipReader` view shows the status |
| T-BC05-A12 | user U already member of employer E1 | `AddMember(E2, U)` | `_USER_ALREADY_MEMBER` (INV-06); IAM not called |
| T-BC05-A13 | `DocumentStore` fake | `SetLogo` (PNG 1 MB) on an employer with an old logo | new logo stored with purpose `LOGO`, old deleted, #21c `["logo"]` |
| T-BC05-A14 | `TaxonomyReader` says industry `X` is unknown in `INDUSTRY` | `UpdateCompanyProfile` | `_UNKNOWN_INDUSTRY`, no event |
| T-BC05-A15 | requester OWNER of E / RECRUITER of E / JOB_SEEKER | `GetCompanyDocumentUrl` | signed URL / `_FORBIDDEN` / `_FORBIDDEN` (G-XQ-34) |
| T-BC05-A16 | `EmployerMembershipReader.isOwner(U,E)` | U is RECRUITER of E | false; `isMember` true |
| T-BC05-A17 | `VERIFIED` employer | `EmployerAdminCommands.revokeVerification(E, officer, "fraud")` | `REVOKED`; outbox **#50** `{E, "fraud", revokedAt}` |
| T-BC05-A18 | `BANNED` employer | `EmployerAdminCommands.reinstate(E, admin)` | `ACTIVE`; outbox **#51** `{E, reactivatedAt}`; no other event |
| T-BC05-A19 | employer with OWNER O1 (added day 1), RECRUITER R1 (day 2), OWNER O2 (day 3) | `memberUserAccountIds(E)` | `[O1, O2, R1]`; for a `BANNED` employer, the same list; unknown employer → empty |
| T-BC05-A20 | 3 employers (2 ACTIVE, 1 BANNED) | `EmployerAdminReader.search("ACTIVE", 0, 10)` / `search(null, 0, 2)` | 2 items, `totalItems=2` / 2 items, `totalItems=3` |
| T-BC05-A21 | open case with document D of E | `EmployerVerificationReader.documentUrl(E, D, officer)` / `(E, D_of_other_employer, officer)` | signed URL (TTL 5 min) / `_DOCUMENT_NOT_FOUND` |
| T-BC05-A22 | OWNER adds user U as RECRUITER; IAM fake OK | `AddMemberHandler` | `grantEmployerRole(U, RECRUITER)` called; membership saved; `membership_change` ADDED |
| T-BC05-A23 | IAM grant OK, repository save throws | `AddMemberHandler` | `revokeEmployerRole(U, RECRUITER)` called (compensation); error returned; no membership |
| T-BC05-A24 | IAM returns `IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE` (U is a seeker account) | `AddMemberHandler` | `_MEMBER_NOT_ELIGIBLE`; nothing saved |
| T-BC05-A25 | member R1 | `RemoveMemberHandler` | `revokeEmployerRole(R1, RECRUITER)` then membership removed; save failure → `grantEmployerRole` compensation |
| T-BC05-A26 | `DocumentStore.uploadRules` fake returns BC-03 values | `GetUploadRules` | response equals BC-03 values + `maxCount=10`; no local constants |
| T-BC05-A27 | `CONTACTED` request | `VerificationOfficerCommands.returnToManualReview` | `MANUAL_REVIEW`; decision `RETURNED_TO_REVIEW` recorded |
| T-BC05-A28 | RECRUITER of E | `UpdateCompanyProfile` / `GetMyEmployer` | `_NOT_OWNER` / success without document metadata (G-XQ-34) |
| T-BC05-A29 | request `AUTO_CHECK_PENDING`; registry fake sleeps 4 s on VAT | worker run | VAT `UNAVAILABLE` (3 s timeout); `MANUAL_REVIEW`; #21b (T-SAGA-EmployerVerification-04) |
| T-BC05-A30 | request `VERIFIED`, employer still `PENDING` (simulated crash before the sync) | `VerificationStatusReconciler.run()` twice | employer `VERIFIED`; one #21a in total (T-SAGA-EmployerVerification-05) |
| T-BC05-A31 | `SyncEmployerVerificationStatus` fails 3 times for employer E (repository double throws) | reconciler runs 3 times | one WARN naming E after the 3rd failure; other employers still aligned |
| T-BC05-A32 | worker claimed a request and crashed before `RecordAutoCheckResult` | next worker run | request still `AUTO_CHECK_PENDING` before the run; checked again and moved on; no duplicate #21b |
| T-BC05-A33 | `REVOKED` employer; OWNER `RequestReverification` | handler; worker run with the stub registry | new request `AUTO_CHECK_PENDING`, employer `PENDING`; then `MANUAL_REVIEW` + #21b (Saga §3.2 step 9) |
| T-BC05-A34 | `EmployerAdminReader.search(null, -1, 10)`, `(null, 0, 0)`, `(null, 0, 101)` | call | `IllegalArgumentException` each time; `(null, 0, 100)` succeeds (CX-05) |

### §13.3 Integration (Testcontainers PostgreSQL)

| ID | Scenario | Expected |
|---|---|---|
| T-BC05-I01 | Flyway V1–V3 | schema `employer` with all §11 tables/indexes |
| T-BC05-I02 | save/load an Employer with members, images, documents | round-trip equal |
| T-BC05-I03 | two employers with the same `company_id`, concurrently | second fails on `uq_employer_company_id` → `_COMPANY_ID_TAKEN` |
| T-BC05-I04 | insert a second open `verification_request` for the same employer | fails on `uq_verification_open` |
| T-BC05-I05 | `ActivateEmployerAccount` commit | employer row + outbox #20 in one transaction; rollback leaves neither |
| T-BC05-I06 | same #45 `eventId` twice | one inbox row; one #20 |
| T-BC05-I07 | same `user_account_id` in two employers | PK violation → `_USER_ALREADY_MEMBER` |
| T-BC05-I08 | `EmployerMembershipReader` against the DB | returns `(employerId, role, status)` with typed IDs; `memberUserAccountIds` ordered OWNER first |
| T-BC05-I09 | `RejectVerification` commit | `verification_request.state = REJECTED` and the #49 outbox row in one transaction; forced rollback → neither |
| T-BC05-I10 | `EmployerAdminReader.search` against the DB with 250 rows | paging correct; uses `ix_employer_status` |
| T-BC05-I11 | serialise #19, #49, #50, #51 | typed IDs as UUID strings; #19 has no `ownerUserAccountId`; `aggregateId()` = employerId for all |

---

## §14 Acceptance

### §14.1 Worked slice: automatic verification after activation

1. **Trigger.** IAM publishes `UserAccountActivated` (#45, `accountType=EMPLOYER`, `userAccountId=U`). `UserAccountActivatedHandler` (inbox dedupe) looks up the employer with OWNER U and sends `ActivateEmployerAccountCommand(E)`.
2. **Aggregate.** `Employer.activate(clock)`: `PENDING_ACTIVATION → ACTIVE`, `verificationStatus → PENDING`, records `EmployerActivated(E, activatedAt)`. `EmployerRepository.save` + outbox run in one transaction.
3. **Open request.** `OnEmployerActivated` (own #20, inbox transaction) → `OpenVerificationRequestHandler` → `VerificationRequest` `AUTO_CHECK_PENDING` (the partial unique index guards INV-07). Nothing else happens in this transaction (Saga §3.2 step 2).
4. **Worker, no transaction.** `VerificationAutoCheckWorker` (every 5 s) claims the request with `FOR UPDATE SKIP LOCKED`, then calls `AutomaticVerificationService.check(identity, mobile)` → `StubGovernmentRegistry` → all `UNAVAILABLE`.
5. **Top-level tx A** `RecordAutoCheckResultHandler` → `VerificationRequest.recordAutoCheckResult(result)` → `MANUAL_REVIEW`; outbox `EmployerVerificationFailed(E, "REGISTRY_UNAVAILABLE")` (#21b, partition key E). **Top-level tx B** `SyncEmployerVerificationStatusHandler` → employer stays `PENDING` (no event). If tx B is lost, `VerificationStatusReconciler` repeats it within 5 min.
6. **Downstream.** BC-14 adds E to the manual queue; BC-15 resolves recipients via `memberUserAccountIds(E)` and tells the employer what happens next (US-30 AC3). The owner sees `GET /employers/E/verification` → `{verificationStatus:"PENDING", requestState:"MANUAL_REVIEW", nextStepMessageKey:"verification.manual-review"}`.
7. **Officer outcome** (continuation). BC-14 routes `reject(E, officer, reason)` → BC-05 `VerificationOfficerCommands.reject` sends `RejectVerification` (REQUIRES_NEW: `REJECTED` + #49) and then `SyncEmployerVerificationStatus` (REQUIRES_NEW: employer `UNVERIFIED`) → NTF sends `EMPLOYER_VERIFICATION_REJECTED` with the reason; the OWNER may request re-verification. There is no automatic decision while the case waits; BC-14 warns when the oldest open case is older than 5 working days (Q-SAGA-05).

Tests: T-BC05-A04, A06, A07, A08, A10, A30, U08–U10, U21, I05, I06, I09; AC-BC05-05, 06, 08, 26, 34, 35.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC05-01 | `POST /employers` accepts company name, email, mobile, company ID and an optional registration number; a missing mandatory field → 400. | US-28 AC1 |
| AC-BC05-02 | Step 2 (`PUT …/registration/step-2`) stores website, industry, company size, address and description; attachments go via `POST …/documents`; publishes #21c. | US-28 AC2 |
| AC-BC05-03 | A duplicate company ID or registration number → 409 `_COMPANY_ID_TAKEN` / `_REGISTRATION_NUMBER_TAKEN` with contact/recovery links. | US-28 AC3 |
| AC-BC05-04 | After Step 1 the employer exists with `STEP_1_DONE`; Step 2 can be submitted later (before or after activation). | US-28 AC4 |
| AC-BC05-05 | Registration publishes `EmployerRegistered` (#19, `employerId` + `registeredAt` only) and creates the IAM owner account via `createUserAccount` (OTP SMS sent by BC-01, G-XQ-43). | US-29 AC1 |
| AC-BC05-06 | `UserAccountActivated` (#45, EMPLOYER) activates the employer exactly once and publishes `EmployerActivated` (#20). | US-29 AC2 (OTP validation itself: BC-01) |
| AC-BC05-07 | `EmployerActivated` opens exactly one `VerificationRequest` and runs the automatic check. | US-29 AC3 |
| AC-BC05-08 | The automatic check queries registration number, VAT number and mobile through `GovernmentRegistry`; the result is stored per check. | US-30 AC1 |
| AC-BC05-09 | All three `MATCH` → request `VERIFIED`, employer `VERIFIED` (AUTO), `EmployerVerified` (#21a) published. | US-30 AC2 |
| AC-BC05-10 | Any `MISMATCH`/`UNAVAILABLE` → `MANUAL_REVIEW` and `EmployerVerificationFailed` (#21b) with reason; `GET …/verification` returns the next-step message key. | US-30 AC3 |
| AC-BC05-11 | With the Phase 1 stub adapter every request goes to `MANUAL_REVIEW`. | US-30 AC4, TD D9 |
| AC-BC05-12 | `EmployerVerificationReader.findOpenCase` returns the submitted details, auto-check results and document list of an open case. | US-31 AC1 (queue UI: BC-14) |
| AC-BC05-13 | An officer can approve, reject (reason mandatory), mark contacted or return to manual review via `VerificationOfficerCommands`; invalid transitions are rejected. | US-31 AC2 |
| AC-BC05-14 | Approve → employer `VERIFIED` (MANUAL) and #21a published; reject → request `REJECTED` with the reason stored. | US-31 AC3 |
| AC-BC05-15 | Every decision is stored as a `VerificationDecision` with officer ID, reason and timestamp. | US-31 AC4 (admin audit log: BC-14) |
| AC-BC05-16 | `verifiedBadge` is true in `GET …/profile` and `EmployerPublicProfileReader` iff `VERIFIED` and `ACTIVE`; #21a lets BC-12 show it on listings. | US-32 AC1 |
| AC-BC05-17 | `RevokeVerification` sets `REVOKED`, the derived badge becomes false in every EMP read API, and #50 lets BC-12 remove the badge from all listings. | US-32 AC3, G-EV-03 |
| AC-BC05-18 | `GET …/profile` returns name, logo URL, image URLs (via `DocumentStore.publicUrl`), description, industry, size and location. | US-33 AC1 (open jobs: BC-07) |
| AC-BC05-19 | The OWNER can upload/replace the logo and add/remove images (max 10). Type/size violations → 415/413 with `allowedTypes` and `maxBytes` from BC-03; `GET /employers/upload-rules` exposes them. | US-33 AC2, G-XQ-21 |
| AC-BC05-20 | Profile/logo/image changes are visible immediately in `GET …/profile` and publish `EmployerProfileUpdated` (#21c). | US-33 AC3 |
| AC-BC05-21 | The OWNER can upload, list, get a signed URL for, replace and delete company documents. | US-34 AC1 |
| AC-BC05-22 | `EMPLOYER_RECRUITER`, `JOB_SEEKER` and `GUEST` get 403 on all document endpoints; the employer's OWNER, `ADMIN` and `VERIFICATION_OFFICER` succeed. | US-34 AC2, G-XQ-34 |
| AC-BC05-23 | `EmployerVerificationReader` includes company documents, and `documentUrl` gives officers a signed URL for a document of that employer only. | US-34 AC3, XR-16 |
| AC-BC05-24 | `EmployerMembershipReader.isOwner/isMember/findByUserAccountId` answer ownership checks for BC-07/BC-11/BC-13 with typed IDs; a user belongs to at most one employer; the last OWNER cannot be removed. | Q-GAP-09, TD §7.1 inv 5–6, XR-19 |
| AC-BC05-25 | `EmployerAdminCommands.deactivate/ban` set the status and publish `EmployerDeactivated` (#21d) with the reason. | TD §7.1, US-52 AC2 (BC-14 story) |
| AC-BC05-26 | An officer rejection publishes `EmployerVerificationRejected` (#49) with `employerId`, the officer's `reason` and `rejectedAt` in the same transaction as `REJECTED`, and the Employer's `verificationStatus` returns to `UNVERIFIED`. | US-31 AC3, G-EV-02 |
| AC-BC05-27 | `revokeVerification` is accepted for `VERIFICATION_OFFICER` and `ADMIN` (via BC-14) only from `VERIFIED`, needs a reason, and publishes `EmployerVerificationRevoked` (#50); otherwise `_INVALID_TRANSITION` / `_REASON_REQUIRED`. | US-32 AC3, G-EV-03, XR-28 |
| AC-BC05-28 | `reinstate` moves a `DEACTIVATED` or `BANNED` employer to `ACTIVE` and publishes `EmployerReactivated` (#51); `verificationStatus` is unchanged and no posting is resumed by BC-05. | TD §7.1, US-52 AC2, G-EV-04 |
| AC-BC05-29 | `memberUserAccountIds(employerId)` returns all members' `UserAccountId`s, OWNERs first, whatever the employer status; empty for an unknown employer. | XR-14, G-XQ-09 (BC-15 recipients, BC-14 logins) |
| AC-BC05-30 | `EmployerAdminReader.search(status, page, size)` returns a kernel `Page<EmployerAccountSummary>` filtered by status (null = all), sorted by `registeredAt` desc. | US-52 AC1 (BC-14 story), XR-16 |
| AC-BC05-31 | `AddMember` grants the matching IAM role through `grantEmployerRole` before the membership is saved, and revokes it again if the save fails; `RemoveMember` revokes the IAM role and re-grants it if the save fails. | Q-GAP-09, XR-13, G-XQ-13 |
| AC-BC05-32 | A RECRUITER can read `GET /employers/me`, the company profile and the verification status, but cannot change profile, media, documents or members (403 `_NOT_OWNER`). | G-XQ-34 |
| AC-BC05-33 | All §8.1 payloads live in `contracts.events`, use kernel typed IDs, and contain no name, email or mobile. | NFR-39, XR-22, XR-23 |
| AC-BC05-34 | The #20 handler only opens the request; the registry is called by `VerificationAutoCheckWorker` with no open transaction, and the result and the employer alignment are committed in two separate top-level transactions. A crash between the call and the result leaves the request `AUTO_CHECK_PENDING` for the next run. | US-29 AC3, US-30 AC1–AC3, Saga §3 (SAGA-EV-1, -2) |
| AC-BC05-35 | `SyncEmployerVerificationStatus` writes only the `Employer`: open request → `PENDING`, `VERIFIED` → `VERIFIED` with method + #21a, `REJECTED` → `UNVERIFIED`; repeating it changes nothing and publishes nothing. Every officer decision is followed by this command in its own transaction. | US-30 AC2, US-31 AC3, Saga §3 (SAGA-EV-3) |
| AC-BC05-36 | `approve` refuses with `EMPLOYER_NOT_ACTIVE` when the employer is `DEACTIVATED` or `BANNED`; the request stays open and no event is published. | INV-03, Saga §3.2 step 6 |
| AC-BC05-37 | Every 5 min the reconciler aligns each employer whose `verificationStatus` disagrees with its latest request, one employer per transaction, and logs WARN after 3 failed attempts for the same employer. | Saga §3 (SAGA-EV-4) |
| AC-BC05-38 | Manual review has no automatic decision or timeout; a case stays open until an officer decides (the age warning is BC-14's, Q-SAGA-05). | US-31, Q-SAGA-05 |

---

## Appendix A — Open questions

All questions are kept. Each one has a resolution line from gate G0 (`build/questions.md` §G, §H, 2026-11-30). None remains BLOCKING.

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC05-Q01 | US-30 AC1 checks the VAT number, but US-28 Step 1/2 never collects it. Step 1 also has no password field, yet the registering user must get an IAM account (first OWNER). | DEFAULTABLE | Step 1 also collects an optional `vatNumber` and the owner's `password` (passed to IAM, never stored here). Missing VAT → check `UNAVAILABLE` → manual review. | BC-05, BC-01 | **Resolved: G.4 en bloc** — default accepted. |
| BC05-Q02 | Officer **rejection** has no integration event, but US-31 AC3 requires notifying the employer with the reason. The Employer `verificationStatus` after rejection is also undefined. | ~~BLOCKING~~ | Add `EmployerVerificationRejected` (#21e: `employerId, reason, rejectedAt`) consumed by BC-15 and BC-14; the Employer returns to `UNVERIFIED`. | BC-05, BC-14, BC-15, Event Map | **Resolved: G-EV-02** — #49 `EmployerVerificationRejected` (numbered #49, not #21e), consumer NTF; Employer → `UNVERIFIED`; BO removes the queue entry on its own command (§8.1, AC-BC05-26). |
| BC05-Q03 | **Revocation** has no event, but US-32 AC3 says the badge disappears everywhere (BC-12 listings). | ~~BLOCKING~~ | Add `EmployerVerificationRevoked` (#21f: `employerId, reason, revokedAt`); BC-12 removes the badge. | BC-05, BC-12, BC-14, Event Map | **Resolved: G-EV-03** — #50 `EmployerVerificationRevoked`, consumers JD + NTF; BC-14 adds `RevokeEmployerVerification` (VERIFICATION_OFFICER, ADMIN) (XR-28; AC-BC05-27). |
| BC05-Q04 | **Reinstating** a deactivated/banned employer (TD §7.1 "reversible by admin") has no event; BC-07 paused postings and BC-11 stopped recommendations on #21d. | ~~BLOCKING~~ | Add `EmployerReactivated` (#21g: `employerId, reactivatedAt`); BC-07 does **not** auto-resume postings (the employer resumes manually). | BC-05, BC-07, BC-11, BC-15, Event Map | **Resolved: G-EV-04** — #51 `EmployerReactivated`, consumers MR + NTF; no auto-resume; BO re-enables member logins (AC-BC05-28). |
| BC05-Q05 | Who starts a **new** verification attempt after `REJECTED` or `REVOKED` (TD §7.2 inv 4 says "a new request")? | DEFAULTABLE | `EMPLOYER_OWNER` via `POST …/verification-requests` when there is no open request and the status is `UNVERIFIED`/`REVOKED`. | BC-05, BC-14 | **Resolved: G.4 en bloc** — default accepted. |
| BC05-Q06 | The TD §7.2 diagram has `Contacted → ManualReview`, but no command names it (BO list: Approve, Reject, MarkContacted). | DEFAULTABLE | Command `ReturnToManualReview` (officer). | BC-05, BC-14 | **Resolved: G.4 en bloc + XR-28** — command kept; BC-14 adds the routed `ReturnToManualReview`. |
| BC05-Q07 | Format rules for `companyId`, `registrationNumber`, `vatNumber` (TD "format rules") are not given. | DEFAULTABLE | `^[A-Za-z0-9-]{3,32}$`, trimmed, upper-cased. | BC-05 | **Resolved: G.4 en bloc** — default accepted. |
| BC05-Q08 | Which member roles may manage documents/profile and which may only read? TD inv 4 says "owner". | DEFAULTABLE | OWNER manages profile, media, documents, members; RECRUITER reads. | BC-05, BC-07 | **Resolved: G-XQ-34** — OWNER: profile, media, documents, members; RECRUITER: reads the company profile; both have full posting rights. Documents are OWNER-only among members (INV-04, INV-12). |
| BC05-Q09 | Allowed formats and sizes for logo, images, documents (US-33 AC2), and the maximum number of images. | DEFAULTABLE | Images PNG/JPEG ≤ 2 MB, max 10; documents PDF/PNG/JPEG ≤ 5 MB. | BC-05, BC-03 | **Resolved: G-XQ-21** — same values; BC-03 `uploadPolicy` is the single source; the image count stays a BC-05 rule. |
| BC05-Q10 | NTF must reach the employer after #19/#21a/#21b/#21d, but payloads carry only `employerId`; `ContactLookup` (Q-GAP-05) is keyed by user. | DEFAULTABLE | Add `ownerUserAccountId` to #19 (additive); NTF resolves later events via `EmployerMembershipReader.findOwners`, or add `List<UUID> findOwnerUserAccounts(UUID employerId)` to the reader. | BC-05, BC-15 | **Resolved: G-XQ-09 (XR-14)** — `EmployerMembershipReader.memberUserAccountIds(EmployerId)`; no field on #19. |
| BC05-Q11 | How is a RECRUITER's IAM account created before `AddMember(userAccountId)`? No invite flow is designed. | DEFAULTABLE | Phase 1: the OWNER adds an existing IAM user by `userAccountId`; IAM `assignRole(EMPLOYER_RECRUITER)`. Invitation flow deferred. | BC-05, BC-01 | **Resolved: G-XQ-13** — OWNER adds an existing IAM user; BC-05 calls the new `grantEmployerRole` (not admin `assignRole`); invitation deferred. |
| BC05-Q12 | US-35 (employer dashboard) lists BC-05, but all its data (postings, matched candidates, shortlists, views/saves) live in BC-07/BC-11/BC-10. Who composes it? | DEFAULTABLE | The front-end composes it from BC-07, BC-11 and BC-10 read APIs; BC-05 provides only the company header + badge (`GET /employers/me`). | BC-05, BC-07, BC-10, BC-11 | **Resolved: G-XQ-35** — default accepted. |
| BC05-Q13 | `UserAccountId` is missing from the Shared Kernel (same as BC04-Q14). | DEFAULTABLE | Add `UserAccountId(UUID)` to the kernel. | 00-Shared-Foundations | **Resolved: G-XQ-03, G-XQ-12** — `UserAccountId` is in `sharedkernel`; `EmployerId` is separate and linked by membership. |

---

## Appendix B — Traceability

| Story AC | Covered by | Notes |
|---|---|---|
| US-28 AC1 | AC-BC05-01 | |
| US-28 AC2 | AC-BC05-02 | |
| US-28 AC3 | AC-BC05-03 | |
| US-28 AC4 | AC-BC05-04 | |
| US-29 AC1 | AC-BC05-05 | SMS by BC-01 (G-XQ-43) |
| US-29 AC2 | AC-BC05-06 | OTP validity/resend/rate limit: BC-01 |
| US-29 AC3 | AC-BC05-07 | |
| US-30 AC1 | AC-BC05-08 | VAT collected in Step 1 (BC05-Q01) |
| US-30 AC2 | AC-BC05-09 | notification: BC-15 on #21a |
| US-30 AC3 | AC-BC05-10 | notification: BC-15 on #21b |
| US-30 AC4 | AC-BC05-11 | stub adapter (TD D9) |
| US-31 AC1 | AC-BC05-12 | queue UI in BC-14 |
| US-31 AC2 | AC-BC05-13 | |
| US-31 AC3 | AC-BC05-14, AC-BC05-26 | rejection notification: BC-15 on #49 (G-EV-02) |
| US-31 AC4 | AC-BC05-15 | admin audit log entry written by BC-14 |
| US-32 AC1 | AC-BC05-16 | listing display: BC-12 |
| US-32 AC2 | gap: front-end tooltip text (no backend behaviour) | CMS/i18n string (G-XQ-36) |
| US-32 AC3 | AC-BC05-17, AC-BC05-27 | badge removal on listings: BC-12 on #50 (G-EV-03) |
| US-33 AC1 | AC-BC05-18 | open jobs: BC-07 |
| US-33 AC2 | AC-BC05-19 | limits from BC-03 (G-XQ-21) |
| US-33 AC3 | AC-BC05-20 | listings refresh: BC-12 on #21c |
| US-34 AC1 | AC-BC05-21 | |
| US-34 AC2 | AC-BC05-22 | role matrix G-XQ-34 |
| US-34 AC3 | AC-BC05-23 | |
| US-35 AC1 | gap: owned by BC-07 (postings, status) and BC-11 (matched count) | composed by the front-end (G-XQ-35) |
| US-35 AC2 | gap: owned by BC-11 (matched candidates, shortlists) | composed by the front-end (G-XQ-35) |
| US-35 AC3 | gap: owned by BC-07/BC-10/BC-11 (views, matched, shortlisted, saved) | composed by the front-end (G-XQ-35) |
| (Q-GAP-09 decision) | AC-BC05-24, AC-BC05-31 | |
| (US-52 AC1, BC-14 story) | AC-BC05-30 | employer search |
| (US-52 AC2, BC-14 story) | AC-BC05-25, AC-BC05-28 | deactivate/ban/reinstate |
| (G-XQ-09, XR-14) | AC-BC05-29 | recipients and member logins |
| (G-XQ-34) | AC-BC05-32 | role matrix |
| (NFR-39, XR-22/23) | AC-BC05-33 | |
| US-29 AC3, US-30 AC1–AC3 (Saga Catalog §3) | AC-BC05-34, AC-BC05-35, AC-BC05-37 | worker, sync command, reconciler |
| US-31 AC2–AC3 (Saga Catalog §3) | AC-BC05-35, AC-BC05-36, AC-BC05-38 | officer decision + alignment; no automatic decision (Q-SAGA-05) |

---

## Appendix C: Revision notes for the orchestrator

1. **Recruiters lose read access to company documents.** G-XQ-34 limits RECRUITER to reading the company profile, and US-34 AC2 says "owner and admins". The draft allowed every member to read documents. Front-end and BC-14 are not affected; please confirm nothing else assumed recruiter document access.
2. **`revokeVerification` signature.** It takes `UserAccountId actingStaff` (not `AdminId`) because a `VERIFICATION_OFFICER` may also revoke (G-EV-03). BC-14's new `RevokeEmployerVerification` port method must pass the acting staff `UserAccountId` (XR-28). The other `EmployerAdminCommands` methods keep `AdminId`.
3. **`documentUrl` authorization.** BC-05 checks only that the document belongs to the employer; BC-14 checks the officer role before calling. The `officerId` is logged (INFO) for traceability, not authorised again.
4. **`memberUserAccountIds` includes members of BANNED/DEACTIVATED employers** on purpose (BO must disable their logins; NTF must inform them of #21d/#51). Consumers that only want active employers must check `findByUserAccountId(...).employerStatus`.
5. **#49 uses `aggregateType = "VerificationRequest"` with `aggregateId = employerId`** (as #21b). Ordering per employer therefore holds across both aggregates. No change needed elsewhere.
6. **(G2) Q-SAGA-05 placement.** The orchestrator brief placed the 5-working-day WARN in BC-05; the approved Saga Catalog (slice SAGA-EV-5) places `VerificationQueueAgeMonitor` in BC-14, which owns the queue. This package follows the Saga Catalog: BC-05 only guarantees "no automatic decision" (AC-BC05-38) and exposes `openedAt`; BC-14 §7/§14 carries the monitor.
