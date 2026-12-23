# BC-04 Job Seeker Profile — Handover Package

| Field | Value |
|---|---|
| BC | BC-04 |
| Folder | `job-seeker-profile` |
| Java package | `org.jobsite.jobseekerprofile.{domain,application,infrastructure,api,contracts}` |
| Type | Supporting |
| Wave | 2 |
| Tactical Design § | §6 (plus §2, §3, §16.1, §16.4, §17, §18, §19, §20) |
| Stories | US-05, US-07, US-08, US-09, US-11, US-12, US-13, US-14, US-15, US-16, US-17, US-18 |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |

**Revision log (2026-12-03, G2 errata)**
- AccountDeletion per the Saga Catalog §2 (G2): the process manager is driven by **two handler classes**, `AccountDeletionStartHandler` (own #8) and `AccountDeletionAckHandler` (#46), because one `IntegrationEventHandler` handles one event type (Saga F-3, slice SAGA-AD-1; §5.2, §9.1).
- A late ack (process row not yet created) returns `JOB_SEEKER_PROFILE_DELETION_NOT_FOUND` with error **kind `UNAVAILABLE`**, so the inbox retries it instead of rejecting it (Saga F-1, KF-2; §10, AC-BC04-52).
- BC-04 **reacts to its own #53**: new handler `OnAccountDeletionCompletedMarkDeleted` sends `MarkJobSeekerDeleted` in its own inbox transaction. This replaces "the application sends `MarkJobSeekerDeleted` afterwards", which K-47 forbids inside the #46 handler. `MarkJobSeekerDeleted` on a `DELETED` seeker = `Success` no-op (Saga F-2, SAGA-AD-2; §5.2, §8.2, §9.1, AC-BC04-53).
- Escalation **7 days** after `requestedAt` (`jobsite.jobseeker.deletion.escalate-after = P7D`): `escalated_at` set once, ERROR log, counter `jobseeker.account_deletion.escalated`. Legal completion deadline **30 days** (`jobsite.jobseeker.deletion.legal-deadline = P30D`, MoL/PEF to confirm; shown to admins, handled by runbook). The 72 h STALLED timeout and 24 h re-publish stay. The STALLED WARN lists the missing contexts (Q-SAGA-01, SAGA-AD-3; §5.2, §11, AC-BC04-54).
- New admin query `ListAccountDeletions` + `GET /api/v1/admin/account-deletions` (ADMIN, MFA) with missing contexts, retries and escalation (SAGA-AD-4; §10, §12, AC-BC04-55). Path under `/api/v1/admin/` per Foundations §3.6 (the Saga Catalog wrote `/api/v1/account-deletions`).
- Purge guard (Saga §2.5 item 4): `SeekerProfileReader.findConfirmedProfile`, `findParseDecisions` and `currentResumeDocumentId` return empty for `DELETION_REQUESTED` and `DELETED` seekers (§9.3, AC-BC04-56).
- Saga tests: T-SAGA-AccountDeletion-01…12 mapped onto §13 (T-BC04-A12…A15 revised, new A28…A34, I12).
- CX-01: `AccountType` is imported from `org.jobsite.identityaccess.contracts.events` (adapter and #45 handler) (§8.2, §9.2). CX-03: the #10 quote uses `TaxonomyVersion taxonomyVersion` (§8.2). CX-05: `JobSeekerAdminReader.search` requires `page ≥ 0`, `1 ≤ size ≤ 100`, else `IllegalArgumentException` (§9.3). CX-07: `PurgeContext` is a closed payload enum; a new constant needs `SeekerDataPurgedV2` (§8.1).


**Revision log (2026-11-30)**
- `SeekerDataPurged` (#46) and `enum PurgeContext` are now defined **once**, here, in `org.jobsite.jobseekerprofile.contracts.events`. The 7 purging modules publish this record and keep no copies (XR-01, G-XQ-01).
- The events package is renamed `contracts.event` → `contracts.events` (XR-22). All §8.1 records use kernel typed IDs (XR-23, G-XQ-44).
- New published events: #48 `JobSeekerReactivated` on `ReactivateJobSeeker`, and #53 `AccountDeletionCompleted` when the AccountDeletion process reaches `COMPLETED`, before `MarkJobSeekerDeleted` (G-EV-01, G-EV-06, XR-06, XR-11).
- AccountDeletion process manager: 72 h timeout, reconciler every 15 min, STALLED → alert + metric + re-publish #8 **every 24 h** (new column `last_retry_at`). IAM acks only after its contact grace period (G-XQ-18, G-EV-06, XR-36).
- `SeekerProfileReader`: new `findParseDecisions(JobSeekerId, UUID resumeId)` and new field `ConfirmedSeekerProfile.currentResumeDocumentId`. Parse decisions are now stored (`parse_decision` table) (XR-15, G-XQ-10).
- The #10 handler no longer gets CV values from the event. #10 carries IDs and counts only, and the handler reads the fields through BC-09 `ParsedResumeReader` (new port `ParsedResumeSource`; host stub until wave 4). `ProfileSuggestion.fieldId` is now a `UUID` (XR-05, XR-42, XR-46, G-XQ-05).
- `IdentityProvisioning` adapter maps to BC-01 `createUserAccount` / `deleteUnactivatedAccount` (XR-13, G.5 BC04-Q07). The `DocumentStore` port gains `DocumentPurpose`, and upload limits come from BC-03 `uploadPolicy` (XR-38, XR-33, G-XQ-21).
- `JobSeekerAdminReader` uses kernel `Page<T>` (XR-30). The admin API uses `JobSeekerId` / `AdminId` (G-XQ-12).
- Default visibility at registration is `PUBLIC` (G-XQ-26).
- New employer-facing candidate profile read (REST, PUBLIC + ACTIVE only, `fieldVisibility` applied) (G-XQ-33; MoL/PEF to confirm).
- Data export: JSP-owned data only, JSON, available until `DELETED` (G-HQ-02).
- Identity: `JobSeekerId.value = UserAccountId.value`. The caller comes from kernel `CurrentUser.actor()`. Controllers do not call IAM (G-XQ-03, G-XQ-12, R10).
- Preference changes do not publish #4. MR overlays #6 (G-XQ-30 default). Languages stay empty (G-XQ-28). A seeker's own deactivation does not disable login; BO disables IAM on admin ban (G-XQ-11).
- `contracts.api` returns `Result` from `buildingblocks.domain` (R3 amended, G-XQ-02). Event `version = 1`; additive-only evolution (Q-PROC-01).
- Appendix A: resolutions added. Appendix B: new ACs traced. Appendix C added.

Sources: `Vault/Design/Tactical-Design-Phase1.md` §6, §16.1; `Vault/Stories/Event-Map-Phase1.md` (re-synced 2026-11-30) §2 (#1–#9, #10, #11, #36, #45, #46, #47, #48, #53), §3 (Job Seeker Profile row), §6; `Vault/Stories/Bounded-Contexts-Phase1.csv` row "Job Seeker Profile"; `build/questions.md` §F, §G, §H; `build/reviews/P0b.cross-read.arch.md`.

---

## §1 Purpose and scope

**Purpose.** This module owns the `JobSeeker` aggregate. That covers registration (Level 1), multi-level onboarding (Levels 1–3), profile data, job preferences, profile visibility, the public profile link, the CV and supplementary documents, behavior-matching consent, deactivation and reactivation, and the account deletion process (AccountDeletion process manager, Tactical §16.1). It is the single source of truth for the seeker's privacy settings (CSV row, FR-94). It also owns the shared deletion-acknowledgment contract `SeekerDataPurged` (#46).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `RegisterJobSeeker` (Level 1), including synchronous IAM account provisioning | Password policy, OTP sending and verification (BC-01, US-06, US-63) |
| Activation on `UserAccountActivated` (#45) | CV parsing and confidence scoring (BC-09, US-10) |
| Onboarding Levels 2 and 3, editing any section, saving progress | Ranking, re-ranking, and opportunity suggestions beyond the degree (BC-11, US-12 AC2, US-14 AC2) |
| CV upload (PDF/DOCX/TXT) through `DocumentStore` (BC-03), then `ResumeUploaded` (#3) | Building the `SeekerMatchingProfile` (BC-09) |
| Parse-suggestion review (accept / correct / reject) after `ResumeParsed` (#10), with field values read from BC-09 `ParsedResumeReader`; fallback on `ResumeParsingFailed` (#11) | Notification delivery (BC-15) |
| Job preferences, visibility, public link + QR payload, field visibility | Employer-side candidate search (BC-11) |
| Employer-facing candidate profile read (G-XQ-33) | Contact disclosure to employers beyond the seeker's own `fieldVisibility` opt-in (MoL/PEF to confirm, G-XQ-33) |
| Supplementary documents (upload, rename, delete) | Phase 2 statistics |
| Behavior consent (opt-in, default off) → `BehaviorConsentChanged` (#47) | Changing email or mobile after registration (BC04-Q11) |
| Deactivation and reactivation (self or admin via BO) → #9 / #48 | IAM login disable or enable on admin actions (BC-14 → BC-01, G-XQ-11) |
| Account deletion request, data export (JSON), AccountDeletion process manager (acks #46 from 7 contexts) → #53 | Language proficiency entries (G-XQ-28) |
| `SeekerProfileReader` (confirmed data, parse decisions, current CV document) for BC-09 and BC-13 | |
| Flagging skill entries whose code was retired (`TaxonomyUpdated` #36) | |
| Profile completeness (derived) for nudges (US-12 AC1, AC3) | |

---

## §2 Ubiquitous language

| Term | Meaning in this module |
|---|---|
| **Job Seeker** | The person who owns a profile. A Job Seeker exists independently (Domain Analysis §16). This module never says "Candidate"; *Candidate* exists only relative to a job, in BC-11. |
| **Onboarding Level** | `LEVEL_1` (registration data), `LEVEL_2` (professional profile: education, experience, skills, training, salary, addresses), `LEVEL_3` (optional social links, bio, personal statement). FR-03. |
| **Eligible for matching** | Level 2 completed **and** account `ACTIVE` (INV-BC04-02). |
| **Confirmed data** | Profile data that the seeker entered, or accepted/corrected from a parse suggestion. Only confirmed data leaves the module (`SeekerProfileReader`). |
| **Profile Suggestion** | A field that BC-09 extracted from a CV and that waits for accept / correct / reject. BC-04 reads it from `ParsedResumeReader` after `ResumeParsed` (#10). It is never confirmed data until accepted. |
| **Parse Decision** | The seeker's recorded decision on one suggestion (`ACCEPTED`, `CORRECTED` + value, `REJECTED`). BC-09 reads it for parser feedback (`findParseDecisions`). |
| **Resume (CV)** | The seeker's current CV file. There is one at a time; a new upload replaces it. |
| **Supplementary Document** | Certificates and other supporting files (FR-12). |
| **Job Preference** | Job type, industry, locations, `SalaryRange`, `WorkArrangement`. Always replaced as a whole. |
| **Profile Visibility** | `PUBLIC` / `PRIVATE`; default `PUBLIC` (G-XQ-26). `PRIVATE` hides the seeker from employer candidate searches, recommendations and the employer-facing profile read (FR-94). |
| **Public Profile Link** | Token-based URL (and QR payload) to a public page that shows only the fields marked public. |
| **Employer-facing Profile** | The view of a seeker that an employer user may read by `jobSeekerId`: PUBLIC + ACTIVE seekers only, `fieldVisibility` applied (G-XQ-33). |
| **Behavior Consent** | Opt-in for behavior-based matching. Default: not given. |
| **Profile Completeness** | Derived percentage + next missing section. Never stored as truth. |
| **Account Deletion** | Legal process: request → every data-holding context purges and acknowledges (`SeekerDataPurged`, #46) → `AccountDeletionCompleted` (#53) → seeker `DELETED`. |
| **Purge Acknowledgment** | One `SeekerDataPurged(context)` event from CVA, MR, JD, ACT, APP, IAM or DLS. |
| **Purge Context** | `enum PurgeContext {CVA, MR, JD, ACT, APP, IAM, DLS}`: the 7 contexts that must acknowledge. |

No "vector" wording is used anywhere in this module.

---

## §3 Context relationships

| Other context | Direction | Pattern | What flows |
|---|---|---|---|
| BC-01 Identity & Access | JSP downstream | **Conformist** (OIDC identity, roles) | Sync: `IdentityProvisioning` → `IdentityProvider.createUserAccount` / `deleteUnactivatedAccount` at registration. Async: `UserAccountActivated` (#45) in; `SeekerDataPurged(IAM)` (#46) in, after the IAM contact grace period. `JobSeekerId.value` = `UserAccountId.value` (G-XQ-12). |
| BC-02 Taxonomy | JSP downstream | **Shared Kernel** (`SkillCode`, `OccupationCode`, `TrainingProgramCode`) + **OHS** (`TaxonomyReader`) | Sync code validation (adapter maps to `findSkill` / `findOccupation` / `findTrainingProgram` / `referenceList(ReferenceListKey)`, XR-47); `TaxonomyUpdated` (#36) in. |
| BC-03 Document & Language | JSP downstream | **ACL / port** (`DocumentStore`) | Sync store (with `DocumentPurpose`), signed URL, delete, `uploadPolicy(purpose)`. `SeekerDataPurged(DLS)` in. |
| BC-09 CV & Job Analysis | JSP **upstream** for profile data (Customer/Supplier, CVA is the customer); JSP downstream for parse results | Customer/Supplier | JSP → CVA: #3, #4, #5, #8, and sync `SeekerProfileReader` (incl. `findParseDecisions`). CVA → JSP: #10, #11, #46, and sync `ParsedResumeReader.findExtractedFields` (G-XQ-05). The cycle is resolved by events plus a host stub until wave 4 (XR-46). |
| BC-11 Matching | JSP upstream | Published events (OHS) | #6, #7, #8, #9, #47, #48 out; #46 in. The UI joins MR candidate cards with the employer-facing profile read (G-XQ-33). |
| BC-12 Job Discovery | JSP upstream | Published events | #7 (no-op in JD), #8, #9, #48 out; #46 in. |
| BC-10 Activity Tracking | JSP upstream | Published events | #1, #2, #8, #47, #48 out; #46 in. |
| BC-13 Application Tracking | JSP upstream | Published events + sync `SeekerProfileReader` | #8 out; #46 in; profile snapshot incl. `currentResumeDocumentId` (XR-15). |
| BC-14 Back-Office | JSP upstream (BO sends commands) | Customer/Supplier (commands to owner) | Sync: `JobSeekerAdminCommands`, `JobSeekerAdminReader`. |
| BC-15 Notification | JSP upstream | Published events | #1, #2, #8, #9, #48, #53 out (and #10/#11 from CVA). |

---

## §4 Stories covered

| Story | Summary | Notes |
|---|---|---|
| US-05 | Self-register as a job seeker (Level 1) | Password policy is BC-01 (US-63) |
| US-07 | Complete professional profile (Level 2) | |
| US-08 | Optional social links, bio, personal statement (Level 3) | |
| US-09 | Upload CV | Storage via BC-03; limits from BC-03 `uploadPolicy` (G-XQ-21) |
| US-11 | Review and correct AI-extracted information | Confidence + low-confidence flag come from BC-09 via `ParsedResumeReader` |
| US-12 | Profile completeness nudges, wider opportunities | AC2 is BC-11 |
| US-13 | Edit profile at any time | |
| US-14 | Set job preferences | Re-ranking is BC-11 |
| US-15 | Control profile visibility | BC-11 enforces exclusion from candidate search, based on #7 |
| US-16 | Deactivate or delete account | #48 on reactivation; AccountDeletion process manager §16.1 → #53 |
| US-17 | Public profile link / QR code | |
| US-18 | Supplementary documents | |

Related stories owned by other modules, whose invariants are referenced here: US-06 AC4 (activation gate), US-10 AC4 (suggestions never overwrite), US-56 AC2 (retired skills flagged), US-52 AC2/AC4 (admin deactivation and reactivation), US-45/US-47 (employer views candidate details, G-XQ-33), US-82 AC1 (application snapshot, CV document).

---

## §5 Aggregates

### 5.1 Aggregate `JobSeeker` (root) — `domain/model`

| Element | Kind | Java type | Notes |
|---|---|---|---|
| `id` | Identity | `JobSeekerId(UUID value)` (shared kernel) | `value` = IAM `UserAccountId.value` (G-XQ-12) |
| `name` | VO | `PersonName(String firstName, String lastName)` | Both non-blank, ≤ 100 chars each |
| `contact` | VO | `ContactInfo(EmailAddress email, MobileNumber mobile)` | |
| ↳ | VO | `EmailAddress(String value)` | RFC 5322 simplified, lower-cased, ≤ 254 |
| ↳ | VO | `MobileNumber(String e164)` | E.164 `^\+97[02]5[69]\d{7}$` (G-XQ-25). BC-01 is the authoritative validator; this VO only checks early, with the same regex |
| `gender` | VO | `Gender` enum `FEMALE`, `MALE` | Respectful labels in the UI (NFR-158). **Never exported**: not in `SeekerProfileReader`, events or the employer-facing read. |
| `preferredLanguage` | VO | `Language` (shared kernel) | Needed for the #1 payload |
| `accountStatus` | VO | `AccountStatus` enum | See state machine 5.1.a |
| `onboardingLevel` | VO | `OnboardingLevel` enum `LEVEL_1, LEVEL_2, LEVEL_3` | Highest level completed |
| `educationEntries` | Entity list | `EducationEntry(EducationEntryId id, EducationLevel level, String fieldOfStudy, String institution, LocalDate startDate, LocalDate endDate /*nullable*/)` | |
| `experienceEntries` | Entity list | `WorkExperienceEntry(ExperienceEntryId id, String company, OccupationCode occupation /*nullable*/, String roleTitle, YearMonth from, YearMonth to /*nullable = current*/)` | |
| `skillEntries` | Entity list | `SkillEntry(SkillEntryId id, SkillCode skillCode, SkillImportance importance, SkillType skillType, SkillSource source, boolean retiredFlag)` | `SkillImportance {PRIMARY, SECONDARY}`, `SkillType {HARD, SOFT}`, `SkillSource {MANUAL, FROM_CV}` |
| `trainingEntries` | Entity list | `TrainingEntry(TrainingEntryId id, TrainingProgramCode program /*nullable*/, String title, String issuer, LocalDate date /*nullable*/)` | |
| `recentSalary` | VO | `Money(BigDecimal amount, Currency currency)` nullable | Optional, clearly marked (US-07 AC1) |
| `currentAddress`, `permanentAddress` | VO | `Address(Location location, String line /*nullable*/)` | `Location` from the shared kernel (governorate list per G-XQ-24) |
| `socialLinks` | VO list | `SocialLink(String label, URI url)` | URL must be absolute `http`/`https` (US-08 AC3) |
| `bio`, `personalStatement` | VO | `UserText(String text, Language language)` nullable | ≤ 2000 chars each |
| `preferences` | VO | `JobPreference(Set<ContractType> jobTypes, Set<String> industryCodes, Set<Location> locations, SalaryRange salaryRange /*nullable*/, Set<WorkArrangement> workArrangements)` | Replaced as a whole; all parts optional (US-14 AC3) |
| `visibility` | VO | `ProfileVisibility` enum `PUBLIC, PRIVATE` | Default **`PUBLIC`** (G-XQ-26; MR config `jobsite.matching.default-visibility` has the same value) |
| `behaviorConsent` | VO | `BehaviorConsent(boolean given, Instant changedAt /*nullable*/)` | Default `given=false` |
| `publicProfileLink` | VO | `PublicProfileLink(String token, Instant createdAt)` nullable | Token: 32-byte URL-safe random |
| `fieldVisibility` | VO | `PublicFieldVisibility(Set<PublicField> fields)` | `PublicField {NAME, EDUCATION, EXPERIENCE, SKILLS, TRAINING, BIO, PERSONAL_STATEMENT, SOCIAL_LINKS, LOCATION, EMAIL, MOBILE}`. The default excludes `EMAIL` and `MOBILE`. Applies to the public page **and** to the employer-facing read. |
| `currentResume` | Entity | `Resume(ResumeId id, DocumentId documentId, ResumeFileType fileType, Instant uploadedAt)` nullable | `ResumeFileType {PDF, DOCX, TXT}` |
| `pendingSuggestions` | VO list | `ProfileSuggestion(UUID fieldId, ResumeId resumeId, UUID parsedResumeId, SuggestionSection section, String rawValue, String normalizedValue /*nullable*/, int confidence, boolean needsReview)` | Mapped from BC-09 `ExtractedFieldView` (XR-05, XR-42). `SuggestionSection {PERSONAL, CONTACT, EDUCATION, EXPERIENCE, SKILL, CERTIFICATION, ACHIEVEMENT}` (BC-09 §4.1) |
| `parseDecisions` | VO list | `ParseDecision(UUID fieldId, ResumeId resumeId, ParseDecisionType decision, String correctedValue /*nullable*/, Instant decidedAt)` | `ParseDecisionType {ACCEPTED, CORRECTED, REJECTED}`. Kept for the **current** resume only; a new upload clears them (XR-15) |
| `parseFailed` | VO | `boolean` | Set on #11, so that the UI falls back to the manual form |
| `supplementaryDocuments` | Entity list | `SupplementaryDocument(DocumentId documentId, String displayName, Instant uploadedAt)` | |
| `deactivation` | VO | `DeactivationInfo(String reason, boolean byAdmin, Instant at)` nullable | |
| `nudgesDismissedAt` | VO | `Instant` nullable | US-12 AC3 (BC04-Q09) |
| `version` | — | `long` | Optimistic locking |

Typed local IDs are records that wrap a `UUID`: `EducationEntryId`, `ExperienceEntryId`, `SkillEntryId`, `TrainingEntryId`, `ResumeId`.

**5.1.a `AccountStatus` state machine**

```mermaid
stateDiagram-v2
    [*] --> PENDING_ACTIVATION: RegisterJobSeeker
    PENDING_ACTIVATION --> ACTIVE: ActivateJobSeeker (on #45)
    ACTIVE --> DEACTIVATED: DeactivateJobSeeker (seeker or admin) / #9
    DEACTIVATED --> ACTIVE: ReactivateJobSeeker (seeker or admin) / #48
    ACTIVE --> DELETION_REQUESTED: RequestAccountDeletion / #8
    DEACTIVATED --> DELETION_REQUESTED: RequestAccountDeletion / #8
    DELETION_REQUESTED --> DELETED: MarkJobSeekerDeleted (after AccountDeletion COMPLETED and #53)
    DELETED --> [*]
```

Any transition not in the diagram returns `JOB_SEEKER_PROFILE_INVALID_TRANSITION`. `ActivateJobSeeker` on an `ACTIVE` seeker is a no-op success (idempotent). A seeker cannot self-reactivate an admin deactivation (`_ADMIN_DEACTIVATED`). A self-deactivated seeker can still log in, because IAM is not disabled (G-XQ-11, BC01-Q07).

**5.1.b `OnboardingLevel` progression**

```mermaid
stateDiagram-v2
    [*] --> LEVEL_1: RegisterJobSeeker
    LEVEL_1 --> LEVEL_2: CompleteOnboardingLevel(2) [ACTIVE, ≥1 education, ≥1 skill, currentAddress]
    LEVEL_2 --> LEVEL_3: CompleteOnboardingLevel(3) [all fields optional]
```

### 5.2 Process manager `AccountDeletion` — `application/process` (state persisted, Tactical §16.1)

This is not a domain aggregate of the seeker. It has its own persisted state, keyed by `JobSeekerId`, and is orchestrated with a timeout. Saga ownership: cross-read §5 "AccountDeletion".

| Element | Java type | Notes |
|---|---|---|
| `jobSeekerId` | `JobSeekerId` | PK |
| `state` | `AccountDeletionState` enum `STARTED, IN_PROGRESS, COMPLETED, STALLED` | |
| `requestedAt` | `Instant` | From #8 |
| `deadlineAt` | `Instant` | `requestedAt + ackTimeout` (72 h, G-XQ-18) |
| `acknowledgments` | `Map<PurgeContext, Instant>` | `PurgeContext` from this module's `contracts.events`. The required set is exactly the 7 values. |
| `retryCount` | `int` | Incremented on each STALLED re-publish |
| `lastRetryAt` | `Instant` nullable | Last STALLED re-publish of #8 (24 h spacing, G-XQ-18) |
| `completedAt` | `Instant` nullable | |
| `escalatedAt` | `Instant` nullable | Set once when the process is still not `COMPLETED` at `requestedAt + escalateAfter` (7 days, Q-SAGA-01) |

Computed (not stored): `missingContexts` = the 7 values minus `acknowledgments.keySet()`; `legalDeadlineAt` = `requestedAt + legalDeadline` (30 days, Q-SAGA-01, MoL/PEF to confirm).

**Handlers (Saga F-3).** The process manager `AccountDeletionProcessManager` (`application.process`) holds the logic. It is driven by two inbox handler beans, one per event type: `AccountDeletionStartHandler` (name `job-seeker-profile.AccountDeletionStartHandler`, own #8 → `StartAccountDeletion`) and `AccountDeletionAckHandler` (name `job-seeker-profile.AccountDeletionAckHandler`, #46 → `RecordPurgeAcknowledgment`). A third handler, `OnAccountDeletionCompletedMarkDeleted` (own #53), finishes the seeker side (see Completion).

```mermaid
stateDiagram-v2
    [*] --> STARTED: AccountDeletionRequested (#8) consumed
    STARTED --> IN_PROGRESS: first SeekerDataPurged (#46)
    IN_PROGRESS --> IN_PROGRESS: further #46 (not yet all 7)
    STARTED --> COMPLETED: 7th distinct ack (theoretical) / #53
    IN_PROGRESS --> COMPLETED: 7th distinct ack / #53
    STARTED --> STALLED: now > deadlineAt
    IN_PROGRESS --> STALLED: now > deadlineAt
    STALLED --> STALLED: #46 (not yet all 7) / every 24 h re-publish #8
    STALLED --> COMPLETED: 7th distinct ack / #53
    COMPLETED --> [*]
```

**Completion.** The 7th distinct acknowledgment moves the process to `COMPLETED`. In the **same transaction** it appends `AccountDeletionCompleted` (#53, `requestedAt`, `completedAt`) to the outbox. The process state and the outbox are in the same schema, so no other aggregate is written. BC-04 then **reacts to its own #53** (Saga F-2): `OnAccountDeletionCompletedMarkDeleted` sends `MarkJobSeekerDeleted` to the `JobSeeker` aggregate in its own inbox transaction (one aggregate per transaction). A send from the #46 handler to its own module is impossible (K-47 throws, Saga KF-5). `MarkJobSeekerDeleted` on a seeker that is already `DELETED` returns `Success` (no-op), so a redelivered #53 is `PROCESSED`, not `REJECTED`. If the step keeps failing, the inbox retries it and `AccountDeletionReconciler` re-sends it every 15 min until the seeker is `DELETED`; #53 is never repeated.

**Late ack (Saga F-1).** A #46 can arrive before BC-04 has processed its own #8 (different source modules, no ordering). `RecordPurgeAcknowledgment` then returns `JOB_SEEKER_PROFILE_DELETION_NOT_FOUND` with error **kind `UNAVAILABLE`**, so the inbox marks the row `FAILED` and retries it (1 s, 5 s, …). Any other kind would make the row `REJECTED` and lose the ack (Foundations §6.3 item 6). Duplicate acks and acks after `COMPLETED` return `Success` without change. #53 is published before personal data is cleared, so NTF can send the final confirmation to the contact snapshot it captured on #8 (G-EV-06).

**Timing.** IAM disables login when it receives #8, but it erases contact data and acks #46 only after `identity-access.deletion-contact-grace-minutes` (default 60). A normal deletion therefore completes no earlier than about 60 min after the request.

**Reconciler** (`AccountDeletionReconciler`, every 15 min, G-XQ-18; triggered by an `infrastructure` scheduler, one process per top-level transaction, `FOR UPDATE SKIP LOCKED`):
1. Open processes with `now > deadlineAt` move to `STALLED`. The reconciler logs an operations alert (`WARN account deletion stalled jobSeekerId=… missing=[APP, IAM]`, IDs and enum names only) and updates the gauge `jobseeker.account_deletion.stalled`.
2. For `STALLED` processes where `lastRetryAt` is null or `now − lastRetryAt ≥ 24 h`, it re-publishes `AccountDeletionRequested` (#8) for the same `jobSeekerId` and the original `requestedAt`. The re-published event has a new `eventId` and `causationId` = the original #8 event id. It also sets `lastRetryAt` and does `retryCount + 1`. Subscribers purge and ack idempotently. NTF dedupes its confirmation per seeker (XR-36).
3. For `COMPLETED` processes whose seeker is not yet `DELETED`, it re-sends `MarkJobSeekerDeleted` (backstop for step 5 of the saga).
4. **Escalation (Q-SAGA-01).** For processes not `COMPLETED` with `escalatedAt = null` and `now ≥ requestedAt + escalateAfter` (`jobsite.jobseeker.deletion.escalate-after`, default `P7D`): set `escalatedAt = now` **once**, log **ERROR** (`account deletion escalated jobSeekerId=… missing=[…] legalDeadlineAt=…`) and increment the counter `jobseeker.account_deletion.escalated`. The process stays visible in `ListAccountDeletions` with `escalatedAt`.

**Legal deadline (Q-SAGA-01).** Completion is due within **30 days** of the request (`jobsite.jobseeker.deletion.legal-deadline`, default `P30D`; MoL/PEF to confirm). Between escalation and the legal deadline, operations follow the runbook: find the DEAD inbox row of the missing context, fix the cause and replay it (dead-letter tool enabled in all profiles, Q-SAGA-02), or apply a manual fix recorded in the ops ticket. A re-published #8 does not pass a DEAD row of the same subscriber (Foundations §6.3 item 5, K-63; Saga F-4).

---

## §6 Invariants

| ID | Rule | Enforced by | Trace |
|---|---|---|---|
| INV-BC04-01 | **Level order.** Level 2 can be completed only after Level 1, and Level 3 only after Level 2. Level 3 never blocks any feature. | `JobSeeker.completeOnboardingLevel` | US-08 AC2, TD §6.1 inv 1 |
| INV-BC04-02 | **Level 2 completeness.** Completing Level 2 requires ≥ 1 education entry, ≥ 1 skill entry and a current address. Only then, and only if `ACTIVE`, is the seeker eligible for matching. | `JobSeeker` | US-07 AC4, TD inv 2 |
| INV-BC04-03 | **Skills reference the taxonomy.** When a `SkillEntry` is added, `TaxonomyReader` must report its `SkillCode` as existing and active. A code that is retired later is kept, with `retiredFlag = true`. | `JobSeeker` + application handler (taxonomy check) | US-07 AC2, US-56 AC2, TD inv 3 |
| INV-BC04-04 | **Suggestions never overwrite confirmed data.** A `ProfileSuggestion` changes confirmed data only via `ApplyParseSuggestions`, with the seeker's explicit accept/correct decision. Receiving #10 (and reading `ParsedResumeReader`) only replaces `pendingSuggestions`. Each decision is recorded as a `ParseDecision` for the current resume. | `JobSeeker` | US-10 AC4, US-11 AC2, TD inv 4, XR-15 |
| INV-BC04-05 | **Public link rule.** `publicProfileLink` exists only if the feature is on **and** `visibility = PUBLIC`. Switching to `PRIVATE` or turning the feature off removes the token. A new enable creates a new token. | `JobSeeker` | US-17 AC1, AC3, US-15 AC2, TD inv 5 |
| INV-BC04-06 | **Email and mobile stay hidden** on the public page and in the employer-facing read unless `fieldVisibility` contains `EMAIL` / `MOBILE` (explicit opt-in). | `PublicProfileView`, `EmployerFacingProfileView` in `JobSeeker` | US-17 AC2, TD inv 6, G-XQ-33 |
| INV-BC04-07 | **Deactivated or deletion-requested seekers are not visible** to others, whatever `visibility` says. The public link resolves to not-found, the employer-facing read returns not-found, and supplementary documents are not served to employers. | `JobSeeker.isVisibleToOthers()` | US-16 AC2, TD inv 7 |
| INV-BC04-08 | **Email and mobile are unique** across all seekers. | `RegistrationUniquenessChecker` + unique indexes | US-05 AC2, TD inv 8 |
| INV-BC04-09 | **Activation gate.** A `PENDING_ACTIVATION` seeker cannot complete onboarding levels or edit Level 2/3 sections. | `JobSeeker` | US-06 AC4, TD inv 9 |
| INV-BC04-10 | **Gender is never exported**: not in any event payload, `SeekerProfileReader` DTO or employer-facing read. | contracts DTOs (ArchUnit/test) | NFR-158, TD D4 |
| INV-BC04-11 | **No personal data in events.** Payloads carry IDs and minimum fields only. #10 is consumed without CV text (G-XQ-05). | event records | NFR-39, TD §2 rule 7 |
| INV-BC04-12 | **Only one current resume.** A new upload replaces it and clears the pending suggestions and parse decisions of the previous resume. | `JobSeeker.uploadResume` | US-09 AC4, TD §6.1 |
| INV-BC04-13 | **Deletion completes only when all 7 contexts have acknowledged.** Duplicate acks for the same context are ignored. `AccountDeletionCompleted` (#53) is published exactly once per deletion, in the transaction that reaches `COMPLETED`. | `AccountDeletion` process manager | US-16 AC3, NFR-33, NFR-37, TD §16.1, G-EV-06 |
| INV-BC04-14 | **Deletion needs explicit confirmation.** Deactivation and deletion requests require `confirmed = true`. | `RequestAccountDeletion` / `DeactivateJobSeeker` handlers | US-16 AC1 |
| INV-BC04-15 | **A `DELETED` seeker holds no personal data.** Name, contact, gender, entries, addresses, links, bio, documents, suggestions and parse decisions are cleared. Only `id`, `accountStatus` and timestamps remain. Email/mobile uniqueness is released. | `JobSeeker.markDeleted` | US-16 AC3, NFR-37, G-XQ-17 |
| INV-BC04-16 | **Behavior consent defaults to not given.** Only the seeker changes it. | `JobSeekerFactory`, `JobSeeker.changeBehaviorConsent` | Q-GAP-08, TD §6.1 |
| INV-BC04-17 | A resume or supplementary document must pass the BC-03 upload policy for its `DocumentPurpose` (types and size) before storage. BC-03 is the single source of the limits. | application handler + `UploadRules` (from `DocumentStore.uploadPolicy`) | US-09 AC1–2, US-18 AC2, G-XQ-21 |
| INV-BC04-18 | **Reactivation is announced.** Every `DEACTIVATED → ACTIVE` transition publishes `JobSeekerReactivated` (#48) with `byAdmin`. | `JobSeeker.reactivate` | US-16 AC2, FR-39, G-EV-01 |
| INV-BC04-19 | **Employer-facing read** returns data only for `PUBLIC` + `ACTIVE` seekers, only the fields in `fieldVisibility`, never gender, never suggestions or documents. | `EmployerFacingProfileView` | G-XQ-33, FR-94 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `JobSeekerFactory` | Factory | `Result<JobSeeker> register(JobSeekerId id, Level1Data data, Clock clock)` | Validates the VOs. Sets `PENDING_ACTIVATION`, `LEVEL_1`, `visibility = PUBLIC` (G-XQ-26), `behaviorConsent.given=false`. `Level1Data(PersonName name, EmailAddress email, MobileNumber mobile, Gender gender, Language preferredLanguage)`. |
| `RegistrationUniquenessChecker` | Domain service (port-backed) | `Result<Void> check(EmailAddress email, MobileNumber mobile)` | Fails with `JOB_SEEKER_PROFILE_EMAIL_TAKEN` / `JOB_SEEKER_PROFILE_MOBILE_TAKEN`. Backed by `JobSeekerRepository.existsByEmail` / `existsByMobile`; the DB unique index is the final guard. |
| `ProfileCompletenessCalculator` | Domain service (pure) | `ProfileCompleteness calculate(JobSeeker s)` | `ProfileCompleteness(int percent, Optional<ProfileSection> nextMissing)`. Sections and weights: `EDUCATION` 20, `EXPERIENCE` 15, `SKILLS` 20, `TRAINING` 10, `ADDRESSES` 15, `PREFERENCES` 10, `LEVEL_3` 10 (BC04-Q09, accepted). Derived, never stored. |
| `DataExportService` | Domain service | `SeekerDataExport export(JobSeeker s, Clock clock)` | Builds a JSON-serialisable record of all JSP-owned data of the seeker: profile, gender, contact, preferences, visibility, consent, document list with names, parse decisions. Allowed in `ACTIVE`, `DEACTIVATED`, `DELETION_REQUESTED`, that is, until `DELETED` (G-HQ-02). Other modules' data is not included. |
| `UploadRules` | Policy (VO) | `static UploadRules from(UploadPolicyView v)`; `Result<Void> check(String contentType, long sizeBytes)` | Built from BC-03 `DocumentStore.uploadPolicy(purpose)` through the port: `CV` → PDF/DOCX/TXT ≤ 5 MB; `SUPPLEMENTARY_DOCUMENT` → PDF/JPEG/PNG ≤ 5 MB (G-XQ-21). Errors `JOB_SEEKER_PROFILE_UNSUPPORTED_FILE_TYPE`, `JOB_SEEKER_PROFILE_FILE_TOO_LARGE`. No local size or type configuration. |
| `PublicProfileView` (spec + projection) | Specification | `Optional<PublicProfile> JobSeeker.publicView(String token)` | Returns empty unless the token matches, `visibility = PUBLIC` and status `ACTIVE`. Includes only `fieldVisibility` fields (INV-05, 06, 07). |
| `EmployerFacingProfileView` (spec + projection) | Specification | `Optional<EmployerFacingProfile> JobSeeker.employerView()` | Returns empty unless `visibility = PUBLIC` and status `ACTIVE`. Includes only `fieldVisibility` fields; never gender (INV-06, 07, 19; G-XQ-33). |
| `MatchingEligibility` | Specification | `boolean isSatisfiedBy(JobSeeker s)` | `s.onboardingLevel ≥ LEVEL_2 && s.accountStatus == ACTIVE` |
| `ProfileSuggestionMapper` | Mapper (application) | `List<ProfileSuggestion> map(ResumeId resumeId, UUID parsedResumeId, List<ExtractedField> fields)` | Maps the port records (from BC-09 `ExtractedFieldView`) to `ProfileSuggestion`. An unknown `section` string is skipped with a `WARN` log (XR-42). |
| `PurgeCompletionPolicy` | Policy | `boolean isComplete(Set<PurgeContext> acked)` | `acked.containsAll(EnumSet.allOf(PurgeContext.class))` |
| `AccountDeletionTimeoutPolicy` | Policy (VO) | `Instant deadline(Instant requestedAt)`; `boolean isOverdue(Instant now, Instant deadline)`; `boolean retryDue(Instant now, Instant lastRetryAt)`; `boolean escalationDue(Instant now, Instant requestedAt, Instant escalatedAt)`; `Instant legalDeadline(Instant requestedAt)` | Timeout from config `jobsite.jobseeker.deletion.ack-timeout` (default `PT72H`); re-publish interval `jobsite.jobseeker.deletion.retry-interval` (default `PT24H`) (G-XQ-18); escalation `jobsite.jobseeker.deletion.escalate-after` (default `P7D`) and legal deadline `jobsite.jobseeker.deletion.legal-deadline` (default `P30D`) (Q-SAGA-01). These are application properties, not system settings. `escalationDue` is false once `escalatedAt` is set. |

---

## §8 Events

Envelope: Tactical §2.1 (`eventId, eventType, version, occurredAt, aggregateType="JobSeeker", aggregateId, correlationId, causationId, payload`). `version = 1` for all; evolution is additive-only (Q-PROC-01). Records live in **`org.jobsite.jobseekerprofile.contracts.events`** (XR-22), implement `IntegrationEvent`, carry `@IntegrationEventType`, and use kernel typed IDs (XR-23). `aggregateId()` = `jobSeekerId` for every record below.

### §8.1 Published

| Event (#) | Trigger command | Payload record (Java types) | Partition key |
|---|---|---|---|
| `JobSeekerRegistered` (#1) | `RegisterJobSeeker` | `JobSeekerRegistered(JobSeekerId jobSeekerId, Language preferredLanguage, Instant registeredAt)` | `jobSeekerId` |
| `OnboardingLevelCompleted` (#2) | `CompleteOnboardingLevel` | `OnboardingLevelCompleted(JobSeekerId jobSeekerId, int level)` | `jobSeekerId` |
| `ResumeUploaded` (#3) | `UploadResume` | `ResumeUploaded(JobSeekerId jobSeekerId, UUID resumeId, DocumentId documentId, String fileType)` | `jobSeekerId` |
| `ProfileUpdated` (#4) | `CompleteOnboardingLevel`, `EditProfileSection`, `ApplyParseSuggestions` (not `SetJobPreferences`, G-XQ-30) | `ProfileUpdated(JobSeekerId jobSeekerId, List<String> changedSections)` | `jobSeekerId` |
| `ParsedInformationCorrected` (#5) | `ApplyParseSuggestions` (only if ≥ 1 corrected) | `ParsedInformationCorrected(JobSeekerId jobSeekerId, UUID resumeId, List<UUID> correctedFields)`: field IDs only. BC-09 reads the values via `findParseDecisions` (G-XQ-05, XR-15). | `jobSeekerId` |
| `JobPreferencesChanged` (#6) | `SetJobPreferences` | `JobPreferencesChanged(JobSeekerId jobSeekerId, PreferencesPayload preferences)`; `PreferencesPayload(List<String> jobTypes, List<String> industryCodes, List<LocationPayload> locations, SalaryRangePayload salaryRange, List<String> workArrangements)`; `LocationPayload(String governorate, String locality)`; `SalaryRangePayload(BigDecimal min, BigDecimal max, String currency)` | `jobSeekerId` |
| `ProfileVisibilityChanged` (#7) | `ChangeProfileVisibility` | `ProfileVisibilityChanged(JobSeekerId jobSeekerId, String visibility)` (`PUBLIC`/`PRIVATE`) | `jobSeekerId` |
| `AccountDeletionRequested` (#8) | `RequestAccountDeletion` (and STALLED re-publish) | `AccountDeletionRequested(JobSeekerId jobSeekerId, Instant requestedAt)` | `jobSeekerId` |
| `JobSeekerDeactivated` (#9) | `DeactivateJobSeeker` | `JobSeekerDeactivated(JobSeekerId jobSeekerId, String reason, boolean byAdmin)` | `jobSeekerId` |
| `BehaviorConsentChanged` (#47) | `ChangeBehaviorConsent` | `BehaviorConsentChanged(JobSeekerId jobSeekerId, boolean consentGiven, Instant changedAt)` | `jobSeekerId` |
| **`JobSeekerReactivated` (#48)** | `ReactivateJobSeeker` (self or admin) | `JobSeekerReactivated(JobSeekerId jobSeekerId, boolean byAdmin, Instant reactivatedAt)` | `jobSeekerId` |
| **`AccountDeletionCompleted` (#53)** | `RecordPurgeAcknowledgment` when the process reaches `COMPLETED` (before `MarkJobSeekerDeleted`) | `AccountDeletionCompleted(JobSeekerId jobSeekerId, Instant requestedAt, Instant completedAt)` | `jobSeekerId` |

**Shared contract defined here, published by others (G-XQ-01, XR-01):**

```java
package org.jobsite.jobseekerprofile.contracts.events;

@IntegrationEventType(name = "SeekerDataPurged", aggregateType = "JobSeeker")
public record SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)
        implements IntegrationEvent {
    @Override public String aggregateId() { return jobSeekerId.value().toString(); }
}

public enum PurgeContext { CVA, MR, JD, ACT, APP, IAM, DLS }
```

`PurgeContext` is a closed set (CX-07, Foundations §6.5 item 7): adding a constant is a **breaking** change and needs `SeekerDataPurgedV2`, because an older consumer cannot deserialise or count an unknown context. The same rule covers every enum in a §8.1 payload (e.g. `Language`).

BC-04 itself **never publishes** #46. BC-09 (CVA), BC-11 (MR), BC-12 (JD), BC-10 (ACT), BC-13 (APP), BC-01 (IAM) and BC-03 (DLS) publish it, each with its own `PurgeContext` value, from their `application.subscriber` / `application.process` or `infrastructure` packages (R10). None of them defines a copy (R16). NTF purges without an ack, so the list stays at 7 (G-EV-06).

Not published: activation (a logged state change) and public link enable/disable (local).

### §8.2 Consumed

| Event (#) | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|
| `UserAccountActivated` (#45) | BC-01 IAM | `AccountType` is imported from `org.jobsite.identityaccess.contracts.events` (CX-01, R10). If `accountType == SEEKER`: `ActivateJobSeeker(new JobSeekerId(userAccountId.value()))`. `EMPLOYER` is ignored. If the seeker is unknown, the handler retries 3× with backoff (IAM may activate before the JSP commit is visible), then logs and acks. | `eventId` (inbox, handler `UserAccountActivatedHandler`) |
| `ResumeParsed` (#10) | BC-09 CVA | Payload `ResumeParsed(JobSeekerId jobSeekerId, UUID resumeId, UUID parsedResumeId, Language detectedLanguage, TaxonomyVersion taxonomyVersion, int fieldCount, int needsReviewCount)` (kernel `TaxonomyVersion`, JSON number, CX-02/CX-03), IDs and counts only (G-XQ-05). Ignored if `resumeId` ≠ current resume (stale). Otherwise the handler calls `ParsedResumeSource.findExtractedFields(parsedResumeId)` **before** it opens the write transaction, then sends `ReceiveParseSuggestions(jobSeekerId, resumeId, parsedResumeId, fields)`. If the source is unavailable, the handler throws and the inbox redelivers. | `eventId` |
| `ResumeParsingFailed` (#11) | BC-09 CVA | `RecordParseFailure(jobSeekerId, resumeId)` → `parseFailed = true` | `eventId` |
| `TaxonomyUpdated` (#36) | BC-02 TAX | Payload `TaxonomyUpdated(TaxonomyVersion, List<TaxonomyChange>)` (XR-24). For changes with `itemType = SKILL` and `changeType = RETIRED`: `FlagRetiredSkills(retiredCodes)` on every seeker who holds a retired `SkillCode` (batched, one seeker per transaction). Other change types are ignored. | `eventId` |
| `SeekerDataPurged` (#46) | CVA, MR, JD, ACT, APP, IAM, DLS | `RecordPurgeAcknowledgment(jobSeekerId, context, purgedAt)` on `AccountDeletion`; can complete the process and publish #53. No process row yet → `_DELETION_NOT_FOUND` kind `UNAVAILABLE` (retried, Saga F-1). | `eventId` (inbox) **and** natural key `(jobSeekerId, context)` (duplicate ack ignored) |
| `AccountDeletionRequested` (#8) | BC-04 itself | `StartAccountDeletion(jobSeekerId, requestedAt)` creates the process (STARTED). Re-publishes of #8 do not reset it. | `eventId` + PK `jobSeekerId` |
| `AccountDeletionCompleted` (#53) | BC-04 itself (self-subscription, Saga F-2) | `MarkJobSeekerDeleted(jobSeekerId)` → seeker `DELETED`, personal data cleared. Already `DELETED` → `Success` no-op. | `eventId` (inbox, handler `OnAccountDeletionCompletedMarkDeleted`); state-based |

---

## §9 Integration

### §9.1 Events consumed → handler (`application/subscriber`, `application/process`)

| Event | Handler class |
|---|---|
| #45 `UserAccountActivated` | `application.subscriber.UserAccountActivatedHandler` |
| #10 `ResumeParsed` | `application.subscriber.ResumeParsedHandler` (calls `ParsedResumeSource`, then `ReceiveParseSuggestions`) |
| #11 `ResumeParsingFailed` | `application.subscriber.ResumeParsingFailedHandler` |
| #36 `TaxonomyUpdated` | `application.subscriber.TaxonomyUpdatedHandler` |
| #8 `AccountDeletionRequested` (own) | `application.process.AccountDeletionStartHandler` (name `job-seeker-profile.AccountDeletionStartHandler`) → `AccountDeletionProcessManager` (Saga F-3) |
| #46 `SeekerDataPurged` | `application.process.AccountDeletionAckHandler` (name `job-seeker-profile.AccountDeletionAckHandler`) → `AccountDeletionProcessManager` (Saga F-3) |
| #53 `AccountDeletionCompleted` (own) | `application.process.OnAccountDeletionCompletedMarkDeleted` (name `job-seeker-profile.OnAccountDeletionCompletedMarkDeleted`) → `MarkJobSeekerDeleted` (Saga F-2) |
| (scheduled, every 15 min) | `infrastructure.scheduling.AccountDeletionReconcilerScheduler` → `application.process.AccountDeletionReconciler` (STALLED detection with missing contexts, 24 h re-publish, `MarkJobSeekerDeleted` backstop, 7-day escalation) |

### §9.2 APIs called (ports in `domain/port`)

| Port (this module) | Provider | Methods |
|---|---|---|
| `IdentityProvisioning` | BC-01 identity-access `IdentityProvider` | `Result<UserAccountId> createSeekerAccount(String email, String mobileE164, char[] password, Language preferredLanguage)`. The adapter maps it to `createUserAccount(new CreateUserAccountRequest(AccountType.SEEKER, Role.JOB_SEEKER, email, mobile, password, lang))`; `AccountType` is imported from `org.jobsite.identityaccess.contracts.events` (CX-01). `Result<Void> deleteUnactivatedAccount(UserAccountId id)` is the compensation when the JSP save fails (XR-13). Error mapping: `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` → `_PASSWORD_POLICY`; `IDENTITY_ACCESS_EMAIL_TAKEN` → `_EMAIL_TAKEN`; `IDENTITY_ACCESS_MOBILE_TAKEN` → `_MOBILE_TAKEN`; `IDENTITY_ACCESS_INVALID_MOBILE` → `_INVALID_MOBILE`; `IDENTITY_ACCESS_INVALID_EMAIL` → `_INVALID_EMAIL`; `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` → `_IDENTITY_UNAVAILABLE`. |
| `TaxonomyReader` | BC-02 taxonomy `TaxonomyReader` | `Optional<SkillStatus> skillStatus(SkillCode code)` (`SkillStatus {ACTIVE, RETIRED}`); `boolean occupationExists(OccupationCode code)`; `boolean trainingProgramExists(TrainingProgramCode code)`; `boolean referenceValueExists(ReferenceList list, String code)` with local enum `ReferenceList {INDUSTRY, EDUCATION_LEVEL}`. The adapter maps these to `findSkill` / `findOccupation` / `findTrainingProgram` / `referenceList(ReferenceListKey.INDUSTRY | EDUCATION_LEVEL)` (XR-47). |
| `DocumentStore` | BC-03 document-language `DocumentStore` | `Result<DocumentId> store(JobSeekerId owner, SeekerDocumentPurpose purpose, String fileName, String contentType, InputStream content, long sizeBytes)`; `Result<SignedUrl> signedUrl(DocumentId id, Duration ttl)`; `Result<Void> delete(DocumentId id)`; `UploadRules uploadRules(SeekerDocumentPurpose purpose)`. Local `SeekerDocumentPurpose {CV, SUPPLEMENTARY}` maps to BC-03 `DocumentPurpose.CV` / `SUPPLEMENTARY_DOCUMENT`, with `OwnerType.JOB_SEEKER` (XR-38). Error mapping: `DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT` → `_UNSUPPORTED_FILE_TYPE`; `DOCUMENT_LANGUAGE_FILE_TOO_LARGE` → `_FILE_TOO_LARGE`; `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE` → `_DOCUMENT_STORE_UNAVAILABLE`. |
| `ParsedResumeSource` | BC-09 cv-job-analysis `ParsedResumeReader` (G-XQ-05) | `Result<List<ExtractedField>> findExtractedFields(UUID parsedResumeId)`; `ExtractedField(UUID fieldId, String section, String rawValue, String normalizedValue, int confidence, boolean needsReview)`, mapped 1:1 from `ExtractedFieldView`. BC-09 is wave 4, so wave 2 uses a host stub (Foundations §2.2 rule 4), retested in Phase 4 (XR-46). Runs outside the write transaction (K-47 allows a nested read-only ask, but none is needed). |

### §9.3 Public API exposed (`contracts/api`)

```java
package org.jobsite.jobseekerprofile.contracts.api;

import org.jobsite.buildingblocks.contracts.Page;            // XR-30
import org.jobsite.buildingblocks.domain.Result;             // R3 amended, G-XQ-02

/** For BC-09 CVA and BC-13 APP. Confirmed data only; never suggestions, gender, name or contact.
 *  Purge guard (Saga §2.5): every method returns empty for a seeker in DELETION_REQUESTED or DELETED. */
public interface SeekerProfileReader {
    Optional<ConfirmedSeekerProfile> findConfirmedProfile(JobSeekerId jobSeekerId);
    /** Parse decisions for the given resume. Empty if unknown seeker, or resumeId is not the current resume. (XR-15) */
    List<ParseDecisionDto> findParseDecisions(JobSeekerId jobSeekerId, UUID resumeId);
}
public record ConfirmedSeekerProfile(
    JobSeekerId jobSeekerId, String accountStatus, int onboardingLevel, boolean eligibleForMatching,
    String visibility, List<EducationDto> education, List<ExperienceDto> experience,
    List<SkillDto> skills, List<TrainingDto> training,
    LocationDto currentLocation, LocationDto permanentLocation,
    PreferencesDto preferences, long profileRevision,
    DocumentId currentResumeDocumentId /* nullable, XR-15 */) {}
public record ParseDecisionDto(UUID fieldId, String decision /* ACCEPTED|CORRECTED|REJECTED */,
                               String correctedValue /* null unless CORRECTED */) {}
public record EducationDto(UUID entryId, String educationLevel, String fieldOfStudy, String institution, LocalDate startDate, LocalDate endDate) {}
public record ExperienceDto(UUID entryId, String company, String occupationCode, String roleTitle, YearMonth from, YearMonth to) {}
public record SkillDto(String skillCode, String importance, String skillType, String source, boolean retired) {}
public record TrainingDto(UUID entryId, String trainingProgramCode, String title, String issuer, LocalDate date) {}
public record LocationDto(String governorate, String locality) {}
public record PreferencesDto(List<String> jobTypes, List<String> industryCodes, List<LocationDto> locations,
                             BigDecimal salaryMin, BigDecimal salaryMax, String currency, List<String> workArrangements) {}

/** For BC-14 Back-Office (commands to the owner). AdminId.value = UserAccountId.value (G-XQ-12). */
public interface JobSeekerAdminCommands {
    Result<Void> deactivate(JobSeekerId jobSeekerId, String reason, AdminId adminId);   // → #9 byAdmin=true
    Result<Void> reactivate(JobSeekerId jobSeekerId, AdminId adminId);                  // → #48 byAdmin=true
}
public interface JobSeekerAdminReader {
    Optional<JobSeekerAccountSummary> findAccount(JobSeekerId jobSeekerId);
    /** page ≥ 0, 1 ≤ size ≤ 100; otherwise IllegalArgumentException (precondition, CX-05, Foundations §3.6). */
    Page<JobSeekerAccountSummary> search(String accountStatus, int page, int size);
}
public record JobSeekerAccountSummary(JobSeekerId jobSeekerId, String firstName, String lastName,
    String accountStatus, int onboardingLevel, Instant registeredAt) {}
```

`profileRevision` = aggregate `version`; CVA uses it to detect stale reads. For a seeker in `DELETION_REQUESTED` or `DELETED`, `findConfirmedProfile` returns `Optional.empty()` and `findParseDecisions` returns an empty list, so `currentResumeDocumentId` is never exposed after a deletion request (Saga §2.5 item 4). Languages are not part of the JSP model and stay empty (G-XQ-28). The employer-facing profile is exposed only through REST (§12), because no module calls it in Java; the UI joins it with BC-11 candidate cards (G-XQ-33). The IAM login disable/enable that goes with admin deactivation/reactivation is BC-14's call to BC-01 (G-XQ-11), not part of this API.

---

## §10 Commands and queries

All handlers live in `application/command` or `application/query`; input records are in the same package. The controller gets the caller from kernel `CurrentUser.actor()` and derives `JobSeekerId me = new JobSeekerId(actor.userAccountId().value())` (G-XQ-12). Event- and schedule-triggered commands use `Actor.system()`. Roles: `JOB_SEEKER` acts only on its own `jobSeekerId`.

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `RegisterJobSeeker` | `RegisterJobSeekerCommand(String firstName, String lastName, String email, String mobile, char[] password, Gender gender, Language preferredLanguage)` | `Result<JobSeekerId>` | `_INVALID_NAME`, `_INVALID_EMAIL`, `_INVALID_MOBILE`, `_EMAIL_TAKEN`, `_MOBILE_TAKEN`, `_PASSWORD_POLICY`, `_IDENTITY_UNAVAILABLE` | #1 | `GUEST` |
| `ActivateJobSeeker` | `ActivateJobSeekerCommand(JobSeekerId id)` | `Result<Void>` | `_NOT_FOUND`, `_INVALID_TRANSITION` | — | system (#45) |
| `CompleteOnboardingLevel` | `CompleteOnboardingLevelCommand(JobSeekerId id, OnboardingLevel level)` | `Result<Void>` | `_NOT_ACTIVATED`, `_LEVEL_ORDER`, `_LEVEL2_INCOMPLETE` | #2 + #4 | `JOB_SEEKER` |
| `EditProfileSection` | `EditProfileSectionCommand(JobSeekerId id, ProfileSection section, SectionData data)`; `ProfileSection {PERSONAL, EDUCATION, EXPERIENCE, SKILLS, TRAINING, RECENT_SALARY, ADDRESSES, SOCIAL_AND_BIO}`; `SectionData` is a sealed interface with one record per section (the whole section is replaced) | `Result<Void>` | `_NOT_ACTIVATED`, `_INVALID_URL`, `_UNKNOWN_SKILL`, `_RETIRED_SKILL`, `_UNKNOWN_OCCUPATION`, `_UNKNOWN_TRAINING_PROGRAM`, `_INVALID_DATE_RANGE`, `_INVALID_SALARY`, `_FIELD_INVALID` | #4 (`changedSections=[section]`) | `JOB_SEEKER` |
| `UploadResume` | `UploadResumeCommand(JobSeekerId id, String fileName, String contentType, long sizeBytes, InputStream content)` | `Result<ResumeId>` | `_UNSUPPORTED_FILE_TYPE`, `_FILE_TOO_LARGE`, `_DOCUMENT_STORE_UNAVAILABLE`, `_INVALID_TRANSITION` (DELETION_REQUESTED/DELETED) | #3 | `JOB_SEEKER` |
| `ReceiveParseSuggestions` | `ReceiveParseSuggestionsCommand(JobSeekerId id, ResumeId resumeId, UUID parsedResumeId, List<ProfileSuggestion> fields)` | `Result<Void>` | `_NOT_FOUND` | — | system (#10) |
| `RecordParseFailure` | `RecordParseFailureCommand(JobSeekerId id, ResumeId resumeId)` | `Result<Void>` | `_NOT_FOUND` | — | system (#11) |
| `ApplyParseSuggestions` | `ApplyParseSuggestionsCommand(JobSeekerId id, List<UUID> acceptedFieldIds, List<CorrectedField> corrected, List<UUID> rejectedFieldIds)`; `CorrectedField(UUID fieldId, String correctedValue)` | `Result<Void>` | `_SUGGESTION_NOT_FOUND`, `_UNKNOWN_SKILL`, `_FIELD_INVALID` | #4 (+ #5 if `corrected` is non-empty); records `ParseDecision`s | `JOB_SEEKER` |
| `SetJobPreferences` | `SetJobPreferencesCommand(JobSeekerId id, JobPreference preferences)` | `Result<Void>` | `_INVALID_SALARY`, `_FIELD_INVALID` | #6 (no #4, G-XQ-30) | `JOB_SEEKER` |
| `ChangeProfileVisibility` | `ChangeProfileVisibilityCommand(JobSeekerId id, ProfileVisibility visibility)` | `Result<Void>` | `_INVALID_TRANSITION` | #7 (only if changed); removes the public link when `PRIVATE` | `JOB_SEEKER` |
| `EnablePublicProfileLink` | `EnablePublicProfileLinkCommand(JobSeekerId id, Set<PublicField> fields)` | `Result<PublicProfileLinkDto>` (`token`, `url`, `qrPayload`) | `_PUBLIC_LINK_REQUIRES_PUBLIC`, `_NOT_ACTIVATED` | — | `JOB_SEEKER` |
| `DisablePublicProfileLink` | `DisablePublicProfileLinkCommand(JobSeekerId id)` | `Result<Void>` | — | — | `JOB_SEEKER` |
| `AddSupplementaryDocument` | `AddSupplementaryDocumentCommand(JobSeekerId id, String displayName, String contentType, long sizeBytes, InputStream content)` | `Result<DocumentId>` | `_UNSUPPORTED_FILE_TYPE`, `_FILE_TOO_LARGE`, `_DOCUMENT_STORE_UNAVAILABLE` | — | `JOB_SEEKER` |
| `RenameSupplementaryDocument` | `RenameSupplementaryDocumentCommand(JobSeekerId id, DocumentId documentId, String displayName)` | `Result<Void>` | `_DOCUMENT_NOT_FOUND`, `_FIELD_INVALID` | — | `JOB_SEEKER` |
| `DeleteSupplementaryDocument` | `DeleteSupplementaryDocumentCommand(JobSeekerId id, DocumentId documentId)` | `Result<Void>` | `_DOCUMENT_NOT_FOUND` | — (calls `DocumentStore.delete`) | `JOB_SEEKER` |
| `ChangeBehaviorConsent` | `ChangeBehaviorConsentCommand(JobSeekerId id, boolean consentGiven)` | `Result<Void>` | `_INVALID_TRANSITION` | #47 (only if changed) | `JOB_SEEKER` |
| `DeactivateJobSeeker` | `DeactivateJobSeekerCommand(JobSeekerId id, String reason, boolean byAdmin, boolean confirmed)` | `Result<Void>` | `_NOT_CONFIRMED`, `_INVALID_TRANSITION`, `_REASON_REQUIRED` (admin) | #9 | `JOB_SEEKER` (self), `ADMIN` via BO |
| `ReactivateJobSeeker` | `ReactivateJobSeekerCommand(JobSeekerId id, boolean byAdmin)` | `Result<Void>` | `_INVALID_TRANSITION`, `_ADMIN_DEACTIVATED` (a seeker cannot self-reactivate an admin deactivation) | **#48** (`byAdmin`) | `JOB_SEEKER` (self), `ADMIN` via BO |
| `RequestAccountDeletion` | `RequestAccountDeletionCommand(JobSeekerId id, boolean confirmed)` | `Result<Void>` | `_NOT_CONFIRMED`, `_INVALID_TRANSITION` | #8 | `JOB_SEEKER` |
| `StartAccountDeletion` | `StartAccountDeletionCommand(JobSeekerId id, Instant requestedAt)` | `Result<Void>` | — (idempotent) | — | system (#8) |
| `RecordPurgeAcknowledgment` | `RecordPurgeAcknowledgmentCommand(JobSeekerId id, PurgeContext context, Instant purgedAt)` | `Result<AccountDeletionState>` | `_DELETION_NOT_FOUND` with **kind `UNAVAILABLE`** (ack arrives before #8 is consumed → inbox retries it; Saga F-1). HTTP mapping irrelevant (system-only). Duplicate ack / ack after `COMPLETED` → `Success`, unchanged. | **#53** when this ack completes the process | system (#46) |
| `MarkJobSeekerDeleted` | `MarkJobSeekerDeletedCommand(JobSeekerId id)` | `Result<Void>` | `_INVALID_TRANSITION` (seeker not `DELETION_REQUESTED` and not `DELETED`); already `DELETED` → `Success` no-op | — | system (own #53 handler / reconciler) |
| `FlagRetiredSkills` | `FlagRetiredSkillsCommand(JobSeekerId id, Set<SkillCode> retired)` | `Result<Void>` | — | — | system (#36) |
| `DismissNudges` | `DismissNudgesCommand(JobSeekerId id)` | `Result<Void>` | — | — | `JOB_SEEKER` |
| Query `GetMyProfile` | `GetMyProfileQuery(JobSeekerId id)` | `Result<MyProfileDto>` (all own data, incl. pending suggestions and parseFailed) | `_NOT_FOUND` | — | `JOB_SEEKER` |
| Query `GetProfileCompleteness` | `GetProfileCompletenessQuery(JobSeekerId id)` | `Result<ProfileCompletenessDto>` (`percent`, `nextMissingSection`, `nudgesDismissed`) | `_NOT_FOUND` | — | `JOB_SEEKER` |
| Query `GetPublicProfile` | `GetPublicProfileQuery(String token)` | `Result<PublicProfileDto>` | `_PUBLIC_LINK_NOT_FOUND` | — | `GUEST` (any) |
| Query `GetCandidateProfile` | `GetCandidateProfileQuery(JobSeekerId id, Actor actor)` | `Result<EmployerFacingProfileDto>` (only `fieldVisibility` fields; no gender, documents or suggestions) | `_PROFILE_NOT_VISIBLE` (unknown, PRIVATE, not ACTIVE: all give the same answer) | — | `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER` (G-XQ-33) |
| Query `ExportMyData` | `ExportMyDataQuery(JobSeekerId id)` | `Result<SeekerDataExport>` (JSON) | `_INVALID_TRANSITION` (DELETED / PENDING_ACTIVATION) | — | `JOB_SEEKER` |
| Query `GetUploadRules` | `GetUploadRulesQuery()` | `Result<UploadRulesDto>` (per purpose, from BC-03) | `_DOCUMENT_STORE_UNAVAILABLE` | — | `JOB_SEEKER` |
| Query `GetSupplementaryDocumentUrl` | `GetSupplementaryDocumentUrlQuery(JobSeekerId owner, DocumentId documentId, Actor requester)` | `Result<URI>` (signed, TTL 5 min) | `_DOCUMENT_NOT_FOUND`, `_NOT_VISIBLE` | — | `JOB_SEEKER` (own), `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER` (only if PUBLIC and ACTIVE), `ADMIN` |
| Query `GetAccountDeletionStatus` | `GetAccountDeletionStatusQuery(JobSeekerId id)` | `Result<AccountDeletionStatusDto>` (`state`, `acknowledgedContexts`, `requestedAt`, `completedAt`) | `_DELETION_NOT_FOUND` | — | `JOB_SEEKER`, `ADMIN` |
| Query `ListAccountDeletions` | `ListAccountDeletionsQuery(AccountDeletionState state /* nullable = all not COMPLETED */, int page, int size)` | `Result<Page<AccountDeletionAdminDto>>`; `AccountDeletionAdminDto(JobSeekerId jobSeekerId, AccountDeletionState state, Instant requestedAt, Instant deadlineAt, Instant legalDeadlineAt, Set<PurgeContext> acknowledgedContexts, Set<PurgeContext> missingContexts, int retryCount, Instant lastRetryAt, Instant escalatedAt)`; IDs, enums and timestamps only | `COMMON_FORBIDDEN` (not ADMIN), `COMMON_MFA_REQUIRED` | — | `ADMIN` (SAGA-AD-4) |

All error codes carry the prefix `JOB_SEEKER_PROFILE_` (e.g. `JOB_SEEKER_PROFILE_LEVEL2_INCOMPLETE`). Unauthenticated calls get the kernel code `COMMON_UNAUTHENTICATED`.

---

## §11 Persistence

Schema `job_seeker_profile`. No cross-schema FKs. All timestamps are `timestamptz` (UTC).

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `job_seeker` | `id uuid`, `first_name varchar(100) null`, `last_name varchar(100) null`, `email varchar(254) null`, `mobile varchar(16) null`, `gender varchar(16) null`, `preferred_language varchar(2) not null`, `account_status varchar(24) not null`, `onboarding_level smallint not null`, `recent_salary_amount numeric(12,2) null`, `recent_salary_currency char(3) null`, `current_governorate varchar(64) null`, `current_locality varchar(128) null`, `current_line varchar(256) null`, `permanent_governorate varchar(64) null`, `permanent_locality varchar(128) null`, `permanent_line varchar(256) null`, `bio text null`, `bio_language varchar(2) null`, `personal_statement text null`, `personal_statement_language varchar(2) null`, `preferences jsonb not null default '{}'`, `visibility varchar(8) not null default 'PUBLIC'`, `behavior_consent_given boolean not null default false`, `behavior_consent_changed_at timestamptz null`, `public_link_token varchar(64) null`, `public_link_created_at timestamptz null`, `public_fields jsonb not null default '[]'`, `parse_failed boolean not null default false`, `deactivation_reason varchar(500) null`, `deactivated_by_admin boolean null`, `deactivated_at timestamptz null`, `nudges_dismissed_at timestamptz null`, `registered_at timestamptz not null`, `deleted_at timestamptz null`, `version bigint not null` | `id` | `uq_job_seeker_email (email) WHERE email IS NOT NULL`; `uq_job_seeker_mobile (mobile) WHERE mobile IS NOT NULL`; `uq_job_seeker_public_link_token (public_link_token) WHERE NOT NULL`; `ix_job_seeker_status (account_status)` |
| `education_entry` | `id uuid`, `job_seeker_id uuid not null` (FK → `job_seeker.id` ON DELETE CASCADE), `education_level varchar(32) not null`, `field_of_study varchar(200)`, `institution varchar(200) not null`, `start_date date null`, `end_date date null`, `position smallint not null` | `id` | `ix_education_seeker (job_seeker_id)` |
| `experience_entry` | `id uuid`, `job_seeker_id uuid not null` FK, `company varchar(200) not null`, `occupation_code varchar(64) null`, `role_title varchar(200) not null`, `from_month date not null`, `to_month date null`, `position smallint not null` | `id` | `ix_experience_seeker` |
| `skill_entry` | `id uuid`, `job_seeker_id uuid not null` FK, `skill_code varchar(64) not null`, `importance varchar(16) not null`, `skill_type varchar(8) not null`, `source varchar(8) not null`, `retired_flag boolean not null default false` | `id` | `uq_skill_entry (job_seeker_id, skill_code)`; `ix_skill_entry_code (skill_code)` (for #36) |
| `training_entry` | `id uuid`, `job_seeker_id uuid not null` FK, `training_program_code varchar(64) null`, `title varchar(200) not null`, `issuer varchar(200) null`, `training_date date null` | `id` | `ix_training_seeker` |
| `social_link` | `job_seeker_id uuid not null` FK, `position smallint not null`, `label varchar(50) not null`, `url varchar(2048) not null` | `(job_seeker_id, position)` | — |
| `resume` | `id uuid`, `job_seeker_id uuid not null` FK, `document_id uuid not null`, `file_type varchar(8) not null`, `uploaded_at timestamptz not null`, `is_current boolean not null` | `id` | `uq_resume_current (job_seeker_id) WHERE is_current` |
| `profile_suggestion` | `job_seeker_id uuid not null` FK, `field_id uuid not null`, `resume_id uuid not null`, `parsed_resume_id uuid not null`, `section varchar(16) not null`, `raw_value text not null`, `normalized_value varchar(256) null`, `confidence smallint not null CHECK (confidence BETWEEN 0 AND 100)`, `needs_review boolean not null` | `(job_seeker_id, field_id)` | — |
| `parse_decision` | `job_seeker_id uuid not null` FK, `resume_id uuid not null`, `field_id uuid not null`, `decision varchar(12) not null`, `corrected_value text null`, `decided_at timestamptz not null` | `(job_seeker_id, field_id)` | `ix_parse_decision_resume (job_seeker_id, resume_id)` |
| `supplementary_document` | `document_id uuid`, `job_seeker_id uuid not null` FK, `display_name varchar(200) not null`, `uploaded_at timestamptz not null` | `document_id` | `ix_supp_doc_seeker` |
| `account_deletion` | `job_seeker_id uuid`, `state varchar(16) not null`, `requested_at timestamptz not null`, `deadline_at timestamptz not null`, `retry_count int not null default 0`, `last_retry_at timestamptz null`, `completed_at timestamptz null`, `escalated_at timestamptz null` (Q-SAGA-01), `version bigint not null` | `job_seeker_id` | `ix_account_deletion_open (state, deadline_at) WHERE state <> 'COMPLETED'`; `ix_account_deletion_requested (requested_at) WHERE state <> 'COMPLETED' AND escalated_at IS NULL` |
| `account_deletion_ack` | `job_seeker_id uuid not null` (FK → `account_deletion`), `context varchar(8) not null`, `purged_at timestamptz not null`, `source_event_id uuid not null`, `recorded_at timestamptz not null` | `(job_seeker_id, context)` | — |
| `outbox` | `id uuid`, `event_type varchar(100) not null`, `event_version int not null`, `aggregate_type varchar(50) not null`, `aggregate_id varchar(64) not null`, `partition_key varchar(64) not null`, `correlation_id uuid not null`, `causation_id uuid null`, `occurred_at timestamptz not null`, `payload jsonb not null`, `published_at timestamptz null` | `id` | `ix_outbox_unpublished (occurred_at) WHERE published_at IS NULL` |
| `inbox` | `event_id uuid not null`, `handler varchar(100) not null`, `event_type varchar(100) not null`, `processed_at timestamptz not null` | `(event_id, handler)` | — |

(The outbox/inbox shape follows 00-Shared-Foundations and is repeated here for completeness. FKs are intra-schema only.) `account_deletion` and `account_deletion_ack` hold no personal data (IDs and timestamps only), so they are kept after `DELETED` as compliance evidence.

**Flyway outline**
- `V1__job_seeker_profile_baseline.sql`: create the schema; `job_seeker`, entry tables, `social_link`, `resume`, `profile_suggestion`, `parse_decision`, `supplementary_document`, indexes.
- `V2__account_deletion.sql`: `account_deletion` (incl. `last_retry_at`, `escalated_at`), `account_deletion_ack`.

Application properties (not system settings): `jobsite.jobseeker.deletion.ack-timeout=PT72H`, `…retry-interval=PT24H`, `…escalate-after=P7D`, `…legal-deadline=P30D`, `…reconcile-interval=PT15M`.
- `V3__outbox_inbox.sql`: `outbox`, `inbox` (can be folded into V1 if Shared Foundations provides a template).

---

## §12 REST endpoints

Base `/api/v1`. JSON camelCase. Errors: RFC 7807 `application/problem+json` with `code`. `me` = the `jobSeekerId` of the authenticated `JOB_SEEKER` (`= actor.userAccountId().value()`).

| Method | Path | Role | Request DTO | Response DTO | Success | Errors (status → code) |
|---|---|---|---|---|---|---|
| POST | `/job-seekers` | `GUEST` | `RegisterJobSeekerRequest{firstName,lastName,email,mobile,password,gender,preferredLanguage}` | `RegisteredJobSeekerResponse{jobSeekerId,accountStatus}` | 201 | 400 `_INVALID_*`, `_PASSWORD_POLICY`; 409 `_EMAIL_TAKEN`, `_MOBILE_TAKEN` (problem body includes `loginUrl`, `recoveryUrl`); 503 `_IDENTITY_UNAVAILABLE` |
| GET | `/job-seekers/me` | `JOB_SEEKER` | — | `MyProfileResponse` | 200 | 404 `_NOT_FOUND` |
| PUT | `/job-seekers/me/sections/{section}` | `JOB_SEEKER` | section-specific body (`EducationSectionRequest{entries[]}` …) | `MyProfileResponse` | 200 | 400 field errors (problem `errors[]{field,code,message}` in the user's language); 409 `_NOT_ACTIVATED` |
| POST | `/job-seekers/me/onboarding-levels/{level}/completion` | `JOB_SEEKER` | — | `OnboardingStatusResponse{level,eligibleForMatching}` | 200 | 409 `_LEVEL_ORDER`, `_NOT_ACTIVATED`; 422 `_LEVEL2_INCOMPLETE` (with `missing[]`) |
| PUT | `/job-seekers/me/preferences` | `JOB_SEEKER` | `JobPreferenceRequest` | `JobPreferenceResponse` | 200 | 400 `_INVALID_SALARY`, `_FIELD_INVALID` |
| PUT | `/job-seekers/me/visibility` | `JOB_SEEKER` | `VisibilityRequest{visibility}` | `VisibilityResponse{visibility,publicLinkActive}` | 200 | 409 `_INVALID_TRANSITION` |
| PUT | `/job-seekers/me/public-link` | `JOB_SEEKER` | `PublicLinkRequest{enabled, publicFields[]}` | `PublicLinkResponse{enabled,url,qrPayload,publicFields[]}` | 200 | 409 `_PUBLIC_LINK_REQUIRES_PUBLIC` |
| GET | `/public-profiles/{token}` | any (`GUEST`) | — | `PublicProfileResponse` | 200 | 404 `_PUBLIC_LINK_NOT_FOUND` |
| GET | `/candidate-profiles/{jobSeekerId}` | `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER` | — | `CandidateProfileResponse{jobSeekerId, name?, location?, education[]?, experience[]?, skills[]?, training[]?, bio?, personalStatement?, socialLinks[]?, email?, mobile?}` (absent = not in `fieldVisibility`) | 200 | 404 `_PROFILE_NOT_VISIBLE` (G-XQ-33) |
| POST | `/job-seekers/me/resume` | `JOB_SEEKER` | `multipart/form-data` `file` | `ResumeResponse{resumeId,fileType,uploadedAt}` | 201 | 415 `_UNSUPPORTED_FILE_TYPE`; 413 `_FILE_TOO_LARGE` (both include `allowedTypes`, `maxBytes`); 503 `_DOCUMENT_STORE_UNAVAILABLE` |
| GET | `/job-seekers/me/upload-rules` | `JOB_SEEKER` | — | `UploadRulesResponse{resume{allowedTypes,maxBytes}, supplementary{allowedTypes,maxBytes}}` (from BC-03) | 200 | 503 `_DOCUMENT_STORE_UNAVAILABLE` |
| GET | `/job-seekers/me/parse-suggestions` | `JOB_SEEKER` | — | `ParseSuggestionsResponse{resumeId, parseFailed, fields[]{fieldId,section,rawValue,normalizedValue,confidence,needsReview}}` | 200 | — |
| POST | `/job-seekers/me/parse-suggestions/decisions` | `JOB_SEEKER` | `SuggestionDecisionsRequest{accepted[], corrected[]{fieldId,value}, rejected[]}` (field IDs are UUIDs) | `MyProfileResponse` | 200 | 404 `_SUGGESTION_NOT_FOUND`; 400 `_FIELD_INVALID`, `_UNKNOWN_SKILL` |
| POST | `/job-seekers/me/supplementary-documents` | `JOB_SEEKER` | multipart `file`, `displayName` | `SupplementaryDocumentResponse{documentId,displayName,uploadedAt}` | 201 | 415, 413 as above |
| PATCH | `/job-seekers/me/supplementary-documents/{documentId}` | `JOB_SEEKER` | `RenameDocumentRequest{displayName}` | `SupplementaryDocumentResponse` | 200 | 404 `_DOCUMENT_NOT_FOUND` |
| DELETE | `/job-seekers/me/supplementary-documents/{documentId}` | `JOB_SEEKER` | — | — | 204 | 404 `_DOCUMENT_NOT_FOUND` |
| GET | `/job-seekers/{jobSeekerId}/supplementary-documents/{documentId}/url` | `JOB_SEEKER` (own), `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER`, `ADMIN` | — | `SignedUrlResponse{url,expiresAt}` | 200 | 403/404 `_NOT_VISIBLE`, `_DOCUMENT_NOT_FOUND` |
| PUT | `/job-seekers/me/behavior-consent` | `JOB_SEEKER` | `BehaviorConsentRequest{consentGiven}` | `BehaviorConsentResponse{consentGiven,changedAt}` | 200 | — |
| POST | `/job-seekers/me/deactivation` | `JOB_SEEKER` | `DeactivationRequest{confirmed, reason?}` | — | 204 | 400 `_NOT_CONFIRMED`; 409 `_INVALID_TRANSITION` |
| POST | `/job-seekers/me/reactivation` | `JOB_SEEKER` | — | — | 204 | 409 `_INVALID_TRANSITION`, `_ADMIN_DEACTIVATED` |
| POST | `/job-seekers/me/deletion-request` | `JOB_SEEKER` | `DeletionRequest{confirmed}` | `AccountDeletionStatusResponse` | 202 | 400 `_NOT_CONFIRMED`; 409 `_INVALID_TRANSITION` |
| GET | `/job-seekers/me/deletion-request` | `JOB_SEEKER` | — | `AccountDeletionStatusResponse{state,acknowledgedContexts[],requestedAt,completedAt}` | 200 | 404 `_DELETION_NOT_FOUND` |
| GET | `/admin/account-deletions?state=STALLED&page=0&size=20` | `ADMIN` (MFA, Foundations §8.4) | — | page of `AccountDeletionAdminResponse{jobSeekerId,state,requestedAt,deadlineAt,legalDeadlineAt,acknowledgedContexts[],missingContexts[],retryCount,lastRetryAt,escalatedAt}` | 200 | 400 `COMMON_VALIDATION_FAILED` (size > 100); 403 `COMMON_FORBIDDEN`, `COMMON_MFA_REQUIRED` (SAGA-AD-4) |
| GET | `/job-seekers/me/data-export` | `JOB_SEEKER` | — | `application/json` attachment `SeekerDataExport` | 200 | 409 `_INVALID_TRANSITION` |
| GET | `/job-seekers/me/completeness` | `JOB_SEEKER` | — | `ProfileCompletenessResponse{percent,nextMissingSection,nudgesDismissed}` | 200 | — |
| POST | `/job-seekers/me/nudges/dismissal` | `JOB_SEEKER` | — | — | 204 | — |

`ReactivateJobSeeker` after login: when a `DEACTIVATED` seeker logs in, the front-end calls `POST /job-seekers/me/reactivation` (US-16 AC2). IAM allows the login because a self-deactivation does not disable the account (G-XQ-11). Admin reactivation goes through BC-14 → `JobSeekerAdminCommands.reactivate`, and BC-14 re-enables IAM if it disabled it.

---

## §13 Test cases

### §13.1 Unit (domain, no I/O)

| ID | Given | When | Then |
|---|---|---|---|
| T-BC04-U01 | valid Level 1 data | `JobSeekerFactory.register` | status `PENDING_ACTIVATION`, level `LEVEL_1`, `visibility=PUBLIC`, `behaviorConsent.given=false`, event `JobSeekerRegistered` recorded |
| T-BC04-U02 | mobile `0599123456` (not E.164) / `+970599123456` | `MobileNumber.of` | first fails `_INVALID_MOBILE`, second succeeds |
| T-BC04-U03 | email `"A@B"` | `EmailAddress.of` | fails `_INVALID_EMAIL` |
| T-BC04-U04 | seeker `PENDING_ACTIVATION` | `completeOnboardingLevel(LEVEL_2)` | fails `_NOT_ACTIVATED` (INV-09) |
| T-BC04-U05 | `ACTIVE`, `LEVEL_1`, no education | `completeOnboardingLevel(LEVEL_2)` | fails `_LEVEL2_INCOMPLETE` with missing `[EDUCATION]` (INV-02) |
| T-BC04-U06 | `ACTIVE`, `LEVEL_1`, 1 education, 1 skill, current address | `completeOnboardingLevel(LEVEL_2)` | level `LEVEL_2`; events #2 (level 2) + #4; `MatchingEligibility` true |
| T-BC04-U07 | `ACTIVE`, `LEVEL_1` | `completeOnboardingLevel(LEVEL_3)` | fails `_LEVEL_ORDER` (INV-01) |
| T-BC04-U08 | `ACTIVE`, `LEVEL_2`, all Level 3 fields empty | `completeOnboardingLevel(LEVEL_3)` | succeeds (Level 3 optional) |
| T-BC04-U09 | social link `"linkedin.com/in/x"` (no scheme) | `SocialLink.of` | fails `_INVALID_URL` (US-08 AC3) |
| T-BC04-U10 | pending suggestion for `EDUCATION` and an existing confirmed education entry | `receiveParseSuggestions(...)` | confirmed entries unchanged; only `pendingSuggestions` replaced (INV-04) |
| T-BC04-U11 | suggestions f1, f2, f3 (UUIDs) | `applyParseSuggestions(accepted=[f1], corrected=[f2→"X"], rejected=[f3])` | f1 and corrected f2 in confirmed data with `source=FROM_CV`; f3 dropped; no pending left; parse decisions f1 ACCEPTED, f2 CORRECTED("X"), f3 REJECTED; events #4 and #5 (`correctedFields=[f2]`) |
| T-BC04-U12 | suggestions accepted only | `applyParseSuggestions` | #4 emitted, #5 not emitted |
| T-BC04-U13 | `visibility=PRIVATE` | `enablePublicLink` | fails `_PUBLIC_LINK_REQUIRES_PUBLIC` (INV-05) |
| T-BC04-U14 | `PUBLIC` with active link | `changeVisibility(PRIVATE)` | link removed; #7 emitted; old token no longer resolves |
| T-BC04-U15 | active link, `fieldVisibility` without `EMAIL`/`MOBILE` | `publicView(token)` | view has no email/mobile (INV-06) |
| T-BC04-U16 | `PUBLIC` with link, status `DEACTIVATED` | `publicView(token)` | empty (INV-07) |
| T-BC04-U17 | full state machine table: every (status, command) pair | apply command | allowed transitions succeed, all others `_INVALID_TRANSITION` |
| T-BC04-U18 | `ACTIVE` | `requestAccountDeletion(confirmed=false)` | fails `_NOT_CONFIRMED` (INV-14) |
| T-BC04-U19 | `DELETION_REQUESTED` with data | `markDeleted` | status `DELETED`; name, contact, gender, entries, documents, suggestions, parse decisions cleared (INV-15) |
| T-BC04-U20 | admin-deactivated seeker | `reactivate(byAdmin=false)` | fails `_ADMIN_DEACTIVATED`; `reactivate(byAdmin=true)` succeeds |
| T-BC04-U21 | resume R1 current with pending suggestions and decisions | `uploadResume(R2)` | current = R2; R1 suggestions and decisions cleared; event #3 with R2 (INV-12) |
| T-BC04-U22 | consent false | `changeBehaviorConsent(false)` | no event; `changeBehaviorConsent(true)` → #47 `consentGiven=true` |
| T-BC04-U23 | `ProfileCompletenessCalculator`, seeker with education + skills only | calculate | percent 40, nextMissing `EXPERIENCE` |
| T-BC04-U24 | `AccountDeletion` STARTED, acks from 6 contexts | ack from 7th distinct | state `COMPLETED`; `PurgeCompletionPolicy` true; `AccountDeletionCompleted` recorded with `requestedAt` and `completedAt` (INV-13) |
| T-BC04-U25 | `AccountDeletion` IN_PROGRESS with CVA acked | duplicate CVA ack | state unchanged, 6 contexts still missing, no #53 (INV-13) |
| T-BC04-U26 | `AccountDeletion` IN_PROGRESS, `now > deadlineAt` | `checkTimeout(now)` | state `STALLED` |
| T-BC04-U27 | `AccountDeletion` STALLED with 6 acks | 7th ack | `COMPLETED`, #53 recorded once |
| T-BC04-U28 | `UploadRules` from a CV policy view (PDF/DOCX/TXT, 5 MB) | `check("image/png", 1 MB)` / `check("application/pdf", 6 MB)` | `_UNSUPPORTED_FILE_TYPE` / `_FILE_TOO_LARGE` |
| T-BC04-U29 | seeker with skill S retired | `flagRetiredSkills({S})` | entry kept with `retiredFlag=true` |
| T-BC04-U30 | `SalaryRange(min=5000,max=3000)` in preferences | `setJobPreferences` | fails `_INVALID_SALARY`; empty preferences succeed (US-14 AC3) |
| T-BC04-U31 | self-deactivated seeker | `reactivate(byAdmin=false)` | `ACTIVE`; event `JobSeekerReactivated(byAdmin=false)` (INV-18) |
| T-BC04-U32 | `AccountDeletionTimeoutPolicy` (retry 24 h) | `retryDue(now, lastRetryAt=null)` / `lastRetryAt = now−23h` / `now−24h` | true / false / true |
| T-BC04-U33 | `PUBLIC`, `ACTIVE`, `fieldVisibility={NAME, SKILLS}` | `employerView()` | view has name and skills only; no gender, email, mobile (INV-19) |
| T-BC04-U34 | `PRIVATE` or `DEACTIVATED` seeker | `employerView()` | empty (INV-07, INV-19) |
| T-BC04-U35 | `ProfileSuggestionMapper` with sections `SKILL` and `UNKNOWN_X` | map | one `ProfileSuggestion` (SKILL); unknown section skipped |

### §13.2 Application (handlers with port test doubles)

| ID | Given | When | Then |
|---|---|---|---|
| T-BC04-A01 | `IdentityProvisioning` fake returns `UserAccountId U`; email free | `RegisterJobSeekerHandler` | seeker saved with `JobSeekerId(U.value)`; outbox has #1 (`jobSeekerId=U`, no name/email in payload) |
| T-BC04-A02 | repository already has the email | `RegisterJobSeekerHandler` | `_EMAIL_TAKEN`; `IdentityProvisioning` not called |
| T-BC04-A03 | `IdentityProvisioning` returns `IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION` | register | `_PASSWORD_POLICY`; nothing saved |
| T-BC04-A04 | provisioning succeeds, repository save throws a unique violation | register | `deleteUnactivatedAccount(U)` called; `_EMAIL_TAKEN` returned |
| T-BC04-A05 | seeker U `PENDING_ACTIVATION` | `UserAccountActivatedHandler` with `accountType=SEEKER`, same event twice | status `ACTIVE`; second delivery skipped by the inbox |
| T-BC04-A06 | #45 with `accountType=EMPLOYER` | handler | no repository call |
| T-BC04-A07 | `TaxonomyReader` fake says skill `S9` is unknown | `EditProfileSection(SKILLS)` with `S9` | `_UNKNOWN_SKILL`; no event |
| T-BC04-A08 | `DocumentStore` fake | `UploadResumeHandler` with a 1 MB PDF | `store` called once with purpose `CV`; outbox #3 with the returned `documentId` and `fileType=PDF` |
| T-BC04-A09 | `DocumentStore` unavailable | upload | `_DOCUMENT_STORE_UNAVAILABLE`; no state change |
| T-BC04-A10 | current resume R2; #10 for stale R1 | `ResumeParsedHandler` | ignored; `ParsedResumeSource` not called; pending suggestions unchanged |
| T-BC04-A11 | `ACTIVE` seeker | `RequestAccountDeletionHandler(confirmed=true)` | status `DELETION_REQUESTED`; outbox #8 |
| T-BC04-A12 | own #8 consumed; then a second #8 delivery with a new `eventId` | `AccountDeletionStartHandler` | `account_deletion` row STARTED with `deadlineAt = requestedAt + 72h`; the second delivery changes neither `requestedAt` nor `deadlineAt` (T-SAGA-AccountDeletion-01) |
| T-BC04-A13 | process with 6 acks | `AccountDeletionAckHandler` with #46(DLS) | COMPLETED; outbox #53 in the same transaction; **no** `MarkJobSeekerDeleted` sent from this handler; seeker still `DELETION_REQUESTED` (T-SAGA-AccountDeletion-10) |
| T-BC04-A14 | `IN_PROGRESS`, 5 acks (APP, IAM missing), `now = deadlineAt + 1 min` (fixed `Clock`) | `AccountDeletionReconciler.run()` | STALLED; WARN contains `missing=[APP, IAM]` and no personal data; stalled gauge 1; outbox has a new #8 with the original `requestedAt`, a new `eventId`, `causationId` = original #8 id, original `correlationId`; `retryCount = 1`, `lastRetryAt = now` (T-SAGA-AccountDeletion-07) |
| T-BC04-A15 | process COMPLETED but seeker still `DELETION_REQUESTED` (previous failure) | reconciler run | `MarkJobSeekerDeleted` sent; seeker `DELETED`; no second #53 (T-SAGA-AccountDeletion-11) |
| T-BC04-A16 | seeker `PRIVATE` | `GetSupplementaryDocumentUrl` as `EMPLOYER_RECRUITER` | `_NOT_VISIBLE`; as owner → signed URL |
| T-BC04-A17 | seeker `ACTIVE` | `ChangeProfileVisibility(PUBLIC→PRIVATE)` | outbox #7; public link cleared |
| T-BC04-A18 | `JobSeekerAdminCommands.deactivate(id, reason="spam", adminId)` | handler | #9 `byAdmin=true`, `reason="spam"` |
| T-BC04-A19 | seeker with confirmed + pending data and current resume D | `SeekerProfileReader.findConfirmedProfile` | DTO has no suggestions, gender, name or contact (INV-10); `currentResumeDocumentId = D` |
| T-BC04-A20 | #36 with change `(SKILL, S1, RETIRED)` and S1 held by 2 seekers | `TaxonomyUpdatedHandler` | both flagged, 2 transactions; a `RENAMED` change is ignored |
| T-BC04-A21 | current resume R; `ParsedResumeSource` fake returns 3 fields for `parsedResumeId P` | `ResumeParsedHandler(#10 R, P, fieldCount=3)` | source called once with P, **before** the transaction; 3 pending suggestions with `parsedResumeId=P` |
| T-BC04-A22 | `ParsedResumeSource` unavailable | `ResumeParsedHandler` | handler fails; no inbox row written (redelivery retries); seeker unchanged |
| T-BC04-A23 | decisions recorded for resume R | `SeekerProfileReader.findParseDecisions(id, R)` / `(id, otherResume)` | 3 `ParseDecisionDto` with decision and corrected value / empty list |
| T-BC04-A24 | `JobSeekerAdminCommands.reactivate(id, adminId)` on an admin-deactivated seeker | handler | `ACTIVE`; outbox #48 `byAdmin=true` |
| T-BC04-A25 | process STALLED, `lastRetryAt = now − 2h`; then `lastRetryAt = now − 24h` | reconciler run each time | first: no new #8 (24 h spacing); second: one #8, `retryCount + 1` (T-SAGA-AccountDeletion-08) |
| T-BC04-A26 | `GetCandidateProfile` as `EMPLOYER_RECRUITER` for a PUBLIC+ACTIVE seeker / a PRIVATE seeker / an unknown id | query | DTO with `fieldVisibility` fields only / `_PROFILE_NOT_VISIBLE` / `_PROFILE_NOT_VISIBLE` |
| T-BC04-A27 | `DocumentStore.uploadRules(CV)` fake returns PDF/DOCX/TXT 5 MB | `GetUploadRules` | response equals the BC-03 values; no local constants |
| T-BC04-A28 | process `STARTED` | `AccountDeletionAckHandler` with #46 for CVA, MR, JD, ACT, APP, DLS | `IN_PROGRESS`; 6 ack rows; no #53; `GetAccountDeletionStatus` lists the 6 contexts (T-SAGA-AccountDeletion-02) |
| T-BC04-A29 | `IN_PROGRESS` with CVA acked | #46(CVA) again with a different `eventId` | `Success`; one ack row for CVA; state unchanged; no #53 (T-SAGA-AccountDeletion-05) |
| T-BC04-A30 | no `account_deletion(S)` row yet | `AccountDeletionAckHandler` with #46(MR) for S; then the start handler runs; then the ack is retried | first: `Failure` code `JOB_SEEKER_PROFILE_DELETION_NOT_FOUND`, kind `UNAVAILABLE` (inbox → FAILED, not REJECTED); after the start: the retried ack is recorded (T-SAGA-AccountDeletion-06) |
| T-BC04-A31 | process `COMPLETED`, S `DELETION_REQUESTED` | own #53 → `OnAccountDeletionCompletedMarkDeleted`; then the same #53 again (new delivery) | S `DELETED`, personal data cleared (INV-15); second delivery → `Success`, no change (T-SAGA-AccountDeletion-04) |
| T-BC04-A32 | `STALLED`, `requestedAt = now − 7d − 1 min`, `escalatedAt = null` | reconciler run twice | `escalatedAt` set once; exactly one ERROR log (IDs, missing contexts, `legalDeadlineAt`); counter `jobseeker.account_deletion.escalated` +1 only once; process still `STALLED` (T-SAGA-AccountDeletion-09) |
| T-BC04-A33 | 2 `STALLED` processes (one escalated), 1 `IN_PROGRESS` | `ListAccountDeletions(state=STALLED)` as ADMIN; as `JOB_SEEKER` | ADMIN: 2 rows with `missingContexts`, `retryCount`, `escalatedAt`, `legalDeadlineAt = requestedAt + 30d`; JOB_SEEKER: `COMMON_FORBIDDEN` (T-SAGA-AccountDeletion-12) |
| T-BC04-A34 | seeker S with confirmed data and a current resume; S requests deletion | `SeekerProfileReader.findConfirmedProfile(S)`, `findParseDecisions(S, R)` before and after; then after `DELETED` | before: profile and decisions; after the request and after `DELETED`: empty / empty list (Saga §2.5 item 4) |

### §13.3 Integration (Testcontainers PostgreSQL + Flyway)

| ID | Scenario | Expected |
|---|---|---|
| T-BC04-I01 | Flyway V1–V3 on an empty DB | schema `job_seeker_profile` with all tables and indexes of §11 (incl. `parse_decision`, `last_retry_at`) |
| T-BC04-I02 | save + load `JobSeeker` with all entries and parse decisions | round-trip equal (incl. jsonb preferences, public fields) |
| T-BC04-I03 | two seekers with the same email (concurrent inserts) | second fails on `uq_job_seeker_email`, mapped to `_EMAIL_TAKEN` |
| T-BC04-I04 | `CompleteOnboardingLevel` committed | `job_seeker` row and 2 outbox rows (#2, #4) in the same transaction; on forced rollback neither exists |
| T-BC04-I05 | same #46 `eventId` delivered twice | one `account_deletion_ack` row; one `inbox` row |
| T-BC04-I06 | two different `eventId`s for the same `(jobSeekerId, CVA)` | still one ack row (PK) |
| T-BC04-I07 | `markDeleted` persisted | email/mobile NULL; `parse_decision` and `profile_suggestion` rows gone; a new registration with the same email succeeds |
| T-BC04-I08 | optimistic lock: two concurrent edits of the same seeker | one succeeds; the other gets a concurrency error and the handler retries |
| T-BC04-I09 | `SeekerProfileReader` against the DB | returns confirmed data, `profileRevision` = version, `currentResumeDocumentId` from `resume WHERE is_current` |
| T-BC04-I10 | 7th ack committed | `account_deletion.state = COMPLETED` and the #53 outbox row in one transaction; forced rollback leaves neither |
| T-BC04-I12 | 6 acks recorded; 7th ack committed; variant with a forced rollback after the outbox insert | `account_deletion.state = COMPLETED`, `completed_at` set, exactly one #53 outbox row with `requestedAt` and `completedAt`; with rollback neither the state change nor the #53 row exists; `escalated_at` column present and nullable (T-SAGA-AccountDeletion-03) |
| T-BC04-I11 | serialise each §8.1 record and `SeekerDataPurged` | JSON uses UUID strings for typed IDs; `SeekerDataPurged.aggregateId()` = jobSeekerId; `@IntegrationEventType(aggregateType="JobSeeker")` |

---

## §14 Acceptance

### §14.1 Worked slice: `CompleteOnboardingLevel(LEVEL_2)` end to end

1. **Endpoint** `POST /api/v1/job-seekers/me/onboarding-levels/2/completion` (`JobSeekerOnboardingController`, role `JOB_SEEKER`). The controller gets `Actor` from kernel `CurrentUser.actor()`, derives `JobSeekerId id = new JobSeekerId(actor.userAccountId().value())`, and builds `CompleteOnboardingLevelCommand(id, LEVEL_2)`.
2. **Handler** `CompleteOnboardingLevelHandler` (`@Transactional`): `repository.findById(id)` → `_NOT_FOUND` if absent.
3. **Aggregate** `JobSeeker.completeOnboardingLevel(LEVEL_2, clock)` checks INV-09 (`ACTIVE`), INV-01 (current `LEVEL_1`) and INV-02 (≥ 1 education, ≥ 1 skill, current address). On success it sets `onboardingLevel = LEVEL_2` and records `OnboardingLevelCompleted(id, 2)` and `ProfileUpdated(id, ["ONBOARDING_LEVEL"])`.
4. **Repository** `JobSeekerJpaRepository.save(seeker)` (version check) and `OutboxWriter.append(envelopes)` run in the same transaction; partition key = `jobSeekerId`.
5. **Outbox relay** publishes #2 (consumed by ACT, NTF) and #4 (consumed by CVA → `SeekerMatchingProfileUpdated` → MR; #12 only when eligible, G-XQ-27).
6. **Response** `200 {"level":2,"eligibleForMatching":true}`. Failure: `422` problem+json `code=JOB_SEEKER_PROFILE_LEVEL2_INCOMPLETE`, `missing=["SKILLS"]`.

Tests covering the slice: T-BC04-U04–U06, T-BC04-I04, AC-BC04-07.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC04-01 | `POST /job-seekers` requires firstName, lastName, email, mobile, password and gender; if any is missing → 400 with field errors. | US-05 AC1 |
| AC-BC04-02 | Registering with an email or mobile already used by a seeker → 409 `_EMAIL_TAKEN` / `_MOBILE_TAKEN`, with `loginUrl` and `recoveryUrl` in the problem body. | US-05 AC2 |
| AC-BC04-03 | A password rejected by IAM's policy → 400 `_PASSWORD_POLICY`; no seeker is created. | US-05 AC3 (the policy itself: BC-01, US-63) |
| AC-BC04-04 | Valid registration → seeker stored as `PENDING_ACTIVATION` with `visibility=PUBLIC`, IAM account created via `createUserAccount`, `JobSeekerRegistered` (#1) published (IAM sends the activation code, G-XQ-43). | US-05 AC4, G-XQ-26 |
| AC-BC04-05 | `gender` accepts only the configured enum values. The API exposes them as labelled codes for respectful UI text. Gender never appears in events, `SeekerProfileReader` or the employer-facing read. | US-05 AC5, NFR-158 |
| AC-BC04-06 | `UserAccountActivated` (#45, SEEKER) moves the seeker to `ACTIVE` exactly once, even when delivered twice. A `PENDING_ACTIVATION` seeker cannot complete Level 2. | US-06 AC2/AC4 (BC-01 story), INV-09 |
| AC-BC04-07 | Each Level 2 section can be saved via `PUT /sections/{section}`: education, experience, skills (primary/secondary, hard/soft), training, recent salary (optional), current and permanent address. | US-07 AC1 |
| AC-BC04-08 | A skill code that `TaxonomyReader` reports as unknown or retired is rejected with `_UNKNOWN_SKILL` / `_RETIRED_SKILL`. BC-02 serves the type-ahead itself. | US-07 AC2 |
| AC-BC04-09 | Saving a section without completing the level persists the data; a later `GET /me` returns it unchanged. | US-07 AC3 |
| AC-BC04-10 | Completing Level 2 with ≥ 1 education, ≥ 1 skill and a current address publishes #2 (level 2) and #4 and returns `eligibleForMatching=true`; otherwise 422 `_LEVEL2_INCOMPLETE`. | US-07 AC4 |
| AC-BC04-11 | Social links, personal statement and bio can be saved via the `SOCIAL_AND_BIO` section. | US-08 AC1 |
| AC-BC04-12 | All Level 3 fields are optional. A seeker at Level 2 with no Level 3 data is eligible for matching, and every endpoint works. | US-08 AC2 |
| AC-BC04-13 | A social link that is not an absolute http(s) URL → 400 `_INVALID_URL`. | US-08 AC3 |
| AC-BC04-14 | Uploading a PDF, DOCX or TXT CV within the BC-03 `CV` limit (5 MB) → 201. | US-09 AC1, G-XQ-21 |
| AC-BC04-15 | Uploading another type → 415 `_UNSUPPORTED_FILE_TYPE`; over the limit → 413 `_FILE_TOO_LARGE`. Both list `allowedTypes` and `maxBytes`, taken from BC-03. | US-09 AC2, G-XQ-21 |
| AC-BC04-16 | A successful upload stores the file via `DocumentStore` (purpose `CV`), links it as the current resume and publishes `ResumeUploaded` (#3). | US-09 AC3 |
| AC-BC04-17 | A second upload replaces the current resume, clears the previous resume's suggestions and decisions, and publishes a new #3. | US-09 AC4 |
| AC-BC04-18 | After #10, `GET /me/parse-suggestions` returns every field read from BC-09 `ParsedResumeReader` for that `parsedResumeId`, with `confidence` and `needsReview`. No CV value is taken from the event. | US-11 AC1, G-XQ-05 |
| AC-BC04-19 | The seeker can accept, correct or reject any suggestion. None reaches confirmed data before the decision, and #10 alone never changes existing confirmed data. | US-11 AC2, US-10 AC4 |
| AC-BC04-20 | A decision with ≥ 1 correction publishes `ParsedInformationCorrected` (#5) with the corrected field IDs (UUIDs), plus #4. | US-11 AC3 |
| AC-BC04-21 | After decisions, `ProfileUpdated` (#4) is published so that BC-09 rebuilds the matching profile. | US-11 AC4 |
| AC-BC04-22 | `GET /me/completeness` returns the percent and the next missing section. | US-12 AC1 |
| AC-BC04-23 | When completeness is 100 %, `nextMissingSection` is null and `nudgesDismissed` is irrelevant. `POST /me/nudges/dismissal` sets `nudgesDismissed=true`. | US-12 AC3 |
| AC-BC04-24 | Every section of the profile is editable via `PUT /sections/{section}` and the preferences and visibility endpoints. | US-13 AC1 |
| AC-BC04-25 | Saving a section returns the updated profile immediately and publishes #4 with `changedSections=[section]`. | US-13 AC2 |
| AC-BC04-26 | Validation errors are returned per field (`errors[]{field,code,message}`), with `message` in the `Accept-Language` / the seeker's preferred language. | US-13 AC3 |
| AC-BC04-27 | Job type, industry, locations, salary range and work arrangement (PHYSICAL/ONLINE/HYBRID) can be set via `PUT /me/preferences`. | US-14 AC1 |
| AC-BC04-28 | Changing preferences publishes `JobPreferencesChanged` (#6) with the full preference set (and no #4, G-XQ-30). | US-14 AC2 (re-ranking: BC-11) |
| AC-BC04-29 | Empty preferences are accepted and do not affect eligibility for matching. | US-14 AC3 |
| AC-BC04-30 | An `ACTIVE` seeker can switch visibility PUBLIC ⇄ PRIVATE at any time; each change publishes #7. | US-15 AC1 |
| AC-BC04-31 | Switching to PRIVATE publishes #7 (`visibility=PRIVATE`). Afterwards the public link returns 404 and the employer-facing read returns `_PROFILE_NOT_VISIBLE`. | US-15 AC2 (exclusion from candidates: BC-11) |
| AC-BC04-32 | A PRIVATE seeker keeps `eligibleForMatching` unchanged in `SeekerProfileReader`, so job recommendations continue. | US-15 AC3 |
| AC-BC04-33 | Deactivation and deletion require `confirmed=true`; otherwise 400 `_NOT_CONFIRMED`. | US-16 AC1 |
| AC-BC04-34 | Deactivation publishes #9; the public link, the employer-facing read and documents become invisible to others. `POST /me/reactivation` returns a self-deactivated seeker to `ACTIVE`. | US-16 AC2 |
| AC-BC04-35 | Deletion publishes #8. The seeker becomes `DELETED` (personal data cleared) only after `SeekerDataPurged` from all 7 contexts. An overdue process (72 h) becomes `STALLED` and re-publishes #8. | US-16 AC3 |
| AC-BC04-36 | `GET /me/data-export` returns all JSP-held data as JSON while `ACTIVE`, `DEACTIVATED` or `DELETION_REQUESTED`, and 409 after `DELETED`. | US-16 AC4, G-HQ-02 |
| AC-BC04-37 | The public link and QR payload exist only after `PUT /me/public-link {enabled:true}` while PUBLIC. | US-17 AC1 |
| AC-BC04-38 | The public page shows only `publicFields`; email and mobile appear only if explicitly listed. | US-17 AC2 |
| AC-BC04-39 | Turning the feature off or switching to PRIVATE makes the old token return 404. | US-17 AC3 |
| AC-BC04-40 | The owner can upload, rename and delete supplementary documents (purpose `SUPPLEMENTARY_DOCUMENT`). | US-18 AC1 |
| AC-BC04-41 | `GET /me/upload-rules` returns the allowed types and size limit per purpose from BC-03, before upload. | US-18 AC2, G-XQ-21 |
| AC-BC04-42 | Employer roles get a signed document URL only when the seeker is PUBLIC and ACTIVE; otherwise `_NOT_VISIBLE`. | US-18 AC3 |
| AC-BC04-43 | Behavior consent defaults to false, and each change publishes `BehaviorConsentChanged` (#47). | Q-GAP-08, NFR-39–40 |
| AC-BC04-44 | Every reactivation (self via `POST /me/reactivation` or admin via `JobSeekerAdminCommands.reactivate`) publishes `JobSeekerReactivated` (#48) with `byAdmin` false/true and `reactivatedAt`. A seeker cannot self-reactivate an admin deactivation (409 `_ADMIN_DEACTIVATED`). | US-16 AC2, FR-39, G-EV-01 |
| AC-BC04-45 | When the 7th distinct context acknowledges, `AccountDeletionCompleted` (#53, `requestedAt`, `completedAt`) is published exactly once, in the same transaction as `COMPLETED` and before the seeker's personal data is cleared. | US-16 AC3, NFR-33, NFR-37, G-EV-06 |
| AC-BC04-46 | A `STALLED` process re-publishes #8 at most once per 24 h (same `jobSeekerId` and `requestedAt`, new `eventId`, `causationId` = original), and logs `WARN` + metric `jobseeker.account_deletion.stalled`. The reconciler runs every 15 min. | US-16 AC3, G-XQ-18 |
| AC-BC04-47 | `SeekerDataPurged` and `PurgeContext` exist once, in `org.jobsite.jobseekerprofile.contracts.events`, with `aggregateType="JobSeeker"` and `aggregateId()` = jobSeekerId. The process accepts acks from exactly the 7 contexts and dedupes on `(jobSeekerId, context)`. | NFR-37, R16, G-XQ-01 |
| AC-BC04-48 | `SeekerProfileReader.findParseDecisions(jobSeekerId, resumeId)` returns one `ParseDecisionDto(fieldId, decision, correctedValue)` per decided field of the current resume, and an empty list for any other resume. | US-11 AC3 (parser feedback in BC-09), XR-15, G-XQ-10 |
| AC-BC04-49 | `ConfirmedSeekerProfile.currentResumeDocumentId` is the `DocumentId` of the current resume, or null if none. | US-82 AC1 (BC-13 story), XR-15 |
| AC-BC04-50 | `GET /candidate-profiles/{jobSeekerId}` (employer roles) returns only the `fieldVisibility` fields of a PUBLIC + ACTIVE seeker, never gender; for any other seeker it returns 404 `_PROFILE_NOT_VISIBLE`. | US-45/US-47 (BC-11 stories), G-XQ-33 (MoL/PEF to confirm) |
| AC-BC04-51 | All §8.1 payloads use kernel typed IDs and live in `contracts.events`; no payload contains a name, email, mobile or CV text. | NFR-39, XR-22, XR-23 |
| AC-BC04-52 | An ack (#46) that arrives before the process exists is retried by the inbox (error kind `UNAVAILABLE`) and recorded once the process starts; it is never lost as `REJECTED`. Duplicate acks and acks after `COMPLETED` succeed without change. | US-16 AC3, NFR-37, Saga F-1 |
| AC-BC04-53 | The seeker becomes `DELETED` through BC-04's own handler of #53, in a separate transaction from the one that completed the process; a repeated #53 is a successful no-op, and the reconciler re-sends `MarkJobSeekerDeleted` until the seeker is `DELETED`. #53 is published exactly once. | US-16 AC3, Saga F-2 |
| AC-BC04-54 | A process that is not `COMPLETED` 7 days after the request is escalated once (`escalatedAt`, ERROR log, counter `jobseeker.account_deletion.escalated`). The legal completion deadline is 30 days after the request (MoL/PEF to confirm); it is shown to admins as `legalDeadlineAt`. The STALLED WARN names the missing contexts. | US-16 AC3, NFR-33, Q-SAGA-01 |
| AC-BC04-55 | `GET /api/v1/admin/account-deletions` (ADMIN with MFA) lists deletions by state with acknowledged and missing contexts, `retryCount`, `lastRetryAt`, `escalatedAt` and `legalDeadlineAt`, and no personal data. | NFR-33, NFR-147, Saga §2.2 step 8 |
| AC-BC04-56 | `SeekerProfileReader` returns nothing for a seeker in `DELETION_REQUESTED` or `DELETED`, so no other module can re-read the seeker's data after the request. | NFR-37, Saga §2.5 |

---

## Appendix A — Open questions

All questions are kept. Each one has a resolution line from gate G0 (`build/questions.md` §G, §H, 2026-11-30). None remains BLOCKING.

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC04-Q01 | `ResumeParsed` (#10) carries `extractedFields[]` (CV text), and `ParsedInformationCorrected` (#5) needs corrected values for parser feedback. Both conflict with "no CV text in payloads" (TD §2 rule 7, NFR-39). | DEFAULTABLE | Keep #10 as in the Event Map (documented exception; in-process relay only). #5 carries field IDs only; BC-09 reads corrected values via `SeekerProfileReader` (confirmed data). | BC-04, BC-09 | **Resolved: G-XQ-05** — #10 carries IDs and counts only; BC-04 reads fields via BC-09 `ParsedResumeReader`; #5 stays IDs-only and BC-09 reads values via `findParseDecisions` (§8.2, §9.2, §9.3). |
| BC04-Q02 | AccountDeletion ack timeout and STALLED retry behaviour are not specified (TD §16.1 says only "alert operations, retry"). | DEFAULTABLE | Timeout 72 h (config); reconciler every 15 min; STALLED → WARN alert + metric + re-publish #8 (same `jobSeekerId`, new `eventId`) every 24 h; subscribers purge/ack idempotently. | BC-04 and all 7 purging modules | **Resolved: G-XQ-18** — default accepted as proposed; `last_retry_at` added (§5.2, AC-BC04-46). |
| BC04-Q03 | Reactivation has no event. TD maps `ReactivateJobSeeker` to `JobSeekerDeactivated` (#9), but MR/JD/NTF cannot re-include a seeker without an event. Also, US-16 AC2 "reactivate by logging in" needs IAM to allow login for a self-deactivated seeker. | ~~BLOCKING~~ | Add `JobSeekerReactivated` (#48, payload `jobSeekerId, byAdmin, reactivatedAt`) to the Event Map; MR/JD re-include. The front-end calls `POST /me/reactivation` after login. | BC-04, BC-11, BC-12, BC-15, BC-01 | **Resolved: G-EV-01** — #48 `JobSeekerReactivated` published (§8.1, AC-BC04-44); self-deactivation keeps IAM login enabled (G-XQ-11). |
| BC04-Q04 | No event tells NTF that deletion **completed** (TD §16.1 "NTF sends the confirmation"; US-16 AC3 "I receive a confirmation"). After the IAM purge, NTF also has no contact data. | ~~BLOCKING~~ | Either (a) NTF confirms on #8 only ("request received, will complete"), or (b) add `JobSeekerDeleted` (#49) and have NTF capture the contact before IAM purges. Proposed: (a) for Phase 1. | BC-04, BC-15, BC-01 | **Resolved: G-EV-06** — #53 `AccountDeletionCompleted` published on COMPLETED; NTF takes a contact snapshot on #8; IAM erases contact after a 60 min grace period (§5.2, AC-BC04-45). |
| BC04-Q05 | Data export scope (NFR-37): JSP-owned data only, or aggregated from all contexts? Format? | DEFAULTABLE | JSP-owned data only, JSON; available until `DELETED`. | BC-04 | **Resolved: G-HQ-02** — default accepted (§7 `DataExportService`, AC-BC04-36). |
| BC04-Q06 | File size limit and supplementary file types are not specified (US-09 AC2, US-18 AC2). | DEFAULTABLE | Resume: PDF/DOCX/TXT ≤ 5 MB. Supplementary: PDF/JPG/PNG ≤ 5 MB. Config properties. | BC-04, BC-03 | **Resolved: G-XQ-21** — same values, but BC-03 `uploadPolicy(purpose)` is the single source; no local config (§7 `UploadRules`). |
| BC04-Q07 | The IAM provisioning port contract (`createSeekerAccount`, compensation `deleteUnactivatedAccount`) must match the BC-01 package that is drafted in parallel. | DEFAULTABLE | As in §9.2; the architect aligns names at the batch-3 cross-read. | BC-01, BC-04, BC-05 | **Resolved: G.5 (XR-13)** — the adapter maps to `createUserAccount(CreateUserAccountRequest)` and the new `deleteUnactivatedAccount(UserAccountId)` (§9.2). |
| BC04-Q08 | BC-09's `SeekerMatchingProfile` has `languages: Set<LanguageProficiency>`, but the JSP model (TD §6.1) has no language-proficiency entries. | DEFAULTABLE | Not in Phase 1 JSP; `SeekerProfileReader` returns no languages; BC-09 leaves the set empty. | BC-04, BC-09 | **Resolved: G-XQ-28** — default accepted. |
| BC04-Q09 | US-12 AC3 "I can dismiss nudges" needs stored state that TD §6.1 does not have; completeness section weights are not specified. | DEFAULTABLE | Add `nudgesDismissedAt: Instant?` to `JobSeeker`; weights as in §7. | BC-04 | **Resolved: G.4 en bloc** — default accepted. |
| BC04-Q10 | The exact "Palestinian mobile format" (TD §6.1). | DEFAULTABLE | E.164 `^\+97[02]5[69]\d{7}$`; the UI normalises local `05x…` input. | BC-04, BC-05, BC-01 | **Resolved: G-XQ-25** — same regex; BC-01 is the authoritative validator; BC-04 checks early and passes the value through. |
| BC04-Q11 | Changing email or mobile after registration is not designed (the contact also lives in IAM). | DEFAULTABLE | Not supported in Phase 1 via JSP (admin/support flow US-53). | BC-04, BC-01 | **Resolved: G.4 en bloc** — default accepted. |
| BC04-Q12 | The default `visibility` at registration is not specified. | DEFAULTABLE | `PUBLIC` (so that a Level-2 seeker can appear as a Candidate); the seeker can switch at any time. | BC-04, BC-11 | **Resolved: G-XQ-26** — `PUBLIC`; MR config has the same value (§5.1, §7). |
| BC04-Q13 | Admin "ban" / "approve" of a seeker (US-52 AC2) has no JSP state. | DEFAULTABLE | Ban = `DeactivateJobSeeker(byAdmin=true)` + IAM disables login; "approve" has no JSP effect in Phase 1. | BC-04, BC-14, BC-01 | **Resolved: G-XQ-11** — BC-14 calls IAM `disableUserAccount` / `enableUserAccount` after the owner accepts; a seeker's own deactivation does not disable login. |
| BC04-Q14 | `UserAccountId` is not in the Shared Kernel (TD §3), but JSP and EMP both use it. | DEFAULTABLE | Add `UserAccountId(UUID)` to the shared kernel; JSP uses `JobSeekerId` with the same UUID. | 00-Shared-Foundations | **Resolved: G-XQ-03, G-XQ-12** — `UserAccountId` is in `sharedkernel`; `JobSeekerId.value = UserAccountId.value`; caller via `CurrentUser.actor()`. |

**Cross-module decisions applied here that still need a legal confirmation (non-blocking):**

| Decision | Applied in | Status |
|---|---|---|
| G-XQ-33 (personal data that employers see) | §7 `EmployerFacingProfileView`, §12 `/candidate-profiles/{id}`, INV-19, AC-BC04-50 | Accepted default; MoL/PEF to confirm. If contact disclosure is restricted further, `EMAIL`/`MOBILE` are dropped from the employer view only. |
| G-XQ-17 (anonymise vs delete on purge) | INV-15 (`markDeleted` clears all personal data) | Accepted default; MoL/PEF to confirm. JSP deletes, so it is not affected either way. |

---

## Appendix B — Traceability

| Story AC | Covered by | Notes |
|---|---|---|
| US-05 AC1 | AC-BC04-01 | |
| US-05 AC2 | AC-BC04-02 | |
| US-05 AC3 | AC-BC04-03 | policy enforced by BC-01 (US-63) |
| US-05 AC4 | AC-BC04-04 | activation SMS sent by BC-01 (G-XQ-43) |
| US-05 AC5 | AC-BC04-05 | wording is front-end |
| US-07 AC1 | AC-BC04-07 | popup guidance is front-end (G-XQ-36) |
| US-07 AC2 | AC-BC04-08 | type-ahead by BC-02 |
| US-07 AC3 | AC-BC04-09 | |
| US-07 AC4 | AC-BC04-10 | |
| US-08 AC1 | AC-BC04-11 | |
| US-08 AC2 | AC-BC04-12 | |
| US-08 AC3 | AC-BC04-13 | |
| US-09 AC1 | AC-BC04-14 | limits from BC-03 (G-XQ-21) |
| US-09 AC2 | AC-BC04-15 | limits from BC-03 (G-XQ-21) |
| US-09 AC3 | AC-BC04-16 | parsing by BC-09 |
| US-09 AC4 | AC-BC04-17 | |
| US-11 AC1 | AC-BC04-18 | low-confidence flag computed by BC-09 `ConfidencePolicy`; values via `ParsedResumeReader` (G-XQ-05) |
| US-11 AC2 | AC-BC04-19 | |
| US-11 AC3 | AC-BC04-20, AC-BC04-48 | corrected values for BC-09 via `findParseDecisions` |
| US-11 AC4 | AC-BC04-21 | rebuild by BC-09 |
| US-12 AC1 | AC-BC04-22 | |
| US-12 AC2 | gap: owned by BC-11 (recommendations beyond formal education) | JSP supplies skills/experience via BC-09 |
| US-12 AC3 | AC-BC04-23 | dismissal state: BC04-Q09 (accepted) |
| US-13 AC1 | AC-BC04-24 | |
| US-13 AC2 | AC-BC04-25 | recalculation by BC-09/BC-11 |
| US-13 AC3 | AC-BC04-26 | |
| US-14 AC1 | AC-BC04-27 | |
| US-14 AC2 | AC-BC04-28 | re-ranking by BC-11 (overlay of #6, G-XQ-30) |
| US-14 AC3 | AC-BC04-29 | |
| US-15 AC1 | AC-BC04-30 | |
| US-15 AC2 | AC-BC04-31 | candidate exclusion by BC-11 |
| US-15 AC3 | AC-BC04-32 | |
| US-16 AC1 | AC-BC04-33 | |
| US-16 AC2 | AC-BC04-34, AC-BC04-44 | #48 (G-EV-01); re-inclusion by MR/JD/NTF |
| US-16 AC3 | AC-BC04-35, AC-BC04-45, AC-BC04-46, AC-BC04-47 | final confirmation sent by BC-15 on #53 (G-EV-06) |
| US-16 AC4 | AC-BC04-36 | JSON, JSP-owned data (G-HQ-02) |
| US-17 AC1 | AC-BC04-37 | |
| US-17 AC2 | AC-BC04-38 | |
| US-17 AC3 | AC-BC04-39 | |
| US-18 AC1 | AC-BC04-40 | |
| US-18 AC2 | AC-BC04-41 | |
| US-18 AC3 | AC-BC04-42 | |
| (US-06 AC4, BC-01 story) | AC-BC04-06 | activation gate invariant |
| (Q-GAP-08 decision) | AC-BC04-43 | |
| (US-82 AC1, BC-13 story) | AC-BC04-49 | CV document for the application snapshot |
| (US-45 / US-47, BC-11 stories) | AC-BC04-50 | employer-facing profile (G-XQ-33) |
| (G-XQ-01, R16) | AC-BC04-47 | shared #46 contract |
| (NFR-39, XR-22/23) | AC-BC04-51 | |
| US-16 AC3 (completion, Saga Catalog §2) | AC-BC04-52, AC-BC04-53, AC-BC04-54, AC-BC04-55 | late ack, self-subscription to #53, escalation and legal deadline (Q-SAGA-01), admin list |
| (NFR-37, Saga §2.5) | AC-BC04-56 | purge guard on BC-04 readers |

---

## Appendix C: Revision notes for the orchestrator

1. **Parse decisions are kept for the current resume only** (INV-12, `findParseDecisions` returns empty for any other `resumeId`). BC-09's `OnParsedInformationCorrectedRecordFeedback` must treat an empty result for a #5 of a replaced resume as "stale, skip feedback", not as an error. Please check this when BC-09 is revised. Nothing changes in BC-04.
2. **`ParsedResumeSource` → BC-09 `ParsedResumeReader`** is a wave 2 → wave 4 call (XR-46). The wave-2 build needs a host stub that returns fields for a fixed `parsedResumeId`. Retest in Phase 4. This is a plan note; no wave change.
3. **Publishers of #46 and R10.** The 6 other publishers (and BC-03) must construct `SeekerDataPurged` in `application.subscriber` / `application.process` or `infrastructure`, because R10 does not allow another module's `contracts.events` in `application.command`. Packages that build the event inside a command handler should move that line into the subscriber.
4. **Employer-facing read has no Java consumer.** It is REST-only (`/candidate-profiles/{id}`). If BC-11 or BC-13 later needs it server-side, add a `CandidateProfileReader` to `contracts.api` (additive).
5. **BC-14 admin reactivation** must call IAM `enableUserAccount` when it had disabled the account on ban (G-XQ-11). BC-04 publishes #48 either way.
6. **(G2) Event Map / Foundations.** BC-04 now subscribes to its own #53 (Saga F-2). The Event Map #53 subscriber column should list `JSP (self)` next to NTF at the post-G2 EM sync. Foundations §6.3 item 8 still says the dead-letter replay is enabled in `local`/`docker` only; Q-SAGA-02 enables it in all profiles (ADMIN + MFA, management port, replay logged with the admin ID). The AccountDeletion runbook (§5.2) depends on it.
