# BC-13 Application Tracking — Handover Package

| Field | Value |
|---|---|
| BC | BC-13 |
| Folder | `application-tracking` |
| Java package | `org.jobsite.applicationtracking` |
| DB schema | `application_tracking` |
| Type | Supporting (confirmed in scope 2026-11-28, Q-SCOPE-01) |
| Wave | 6 |
| Tactical Design § | §14 (plus §2, §2.1, §3, §16.1, §17, §20 Q1) |
| Stories | US-82, US-83, US-84 |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |
| Sources | TD §14, §16.1, §17 · EM (re-synced 2026-11-30) §2 #8, #26, #28, #40–#42, #46, §3 "Application Tracking", §5, §6 · CSV row "Application Tracking" · `build/questions.md` §F, §G, §H · `build/reviews/P0b.cross-read.arch.md` · 00-Shared-Foundations (revised) · BC-03, BC-04, BC-05, BC-07 packages §9.3 (revised) |

### Revision log (2026-12-23, BC-13 erratum, architect review)
§3 (BC-03 row), §9.2 `ResumeLinkPort`, the §9.2 closing paragraph and the 2026-11-30 log line "Transactions" said all cross-module calls are `ask` reads and BC-13 makes no nested `send`. Wrong for `DocumentStore.signedUrl`: it is a command (`IssueSignedUrl`), so the `ResumeLinkPort` adapter issues one nested cross-module `send` (K-47, `REQUIRES_NEW`, side-effect free, no ownership check, no actor). Rule: the caller must authorize first. `OpenApplication` calls `ResumeLinkPort` last, after membership, employer match, purged/hidden checks and the save, with a `DocumentId` taken from the stored snapshot reference only; any failure yields `resumeUrl = null`. The CV-deleted code is `DOCUMENT_LANGUAGE_NOT_FOUND` (the `…_NOT_FOUND` in the §9.2 `ResumeLinkPort` row and in test T-BC13-A21 read as this code); the storage outage code is `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE`.

### Revision log (2026-12-03, G2 errata)

- **Q-SAGA-04: APP subscribes to #9 / #48** (Event Map subscriber change only, no contract change; Saga Catalog §8, slice SAGA-DC-2). On #9 `JobSeekerDeactivated` the seeker's applications are hidden from every employer view, and employer open/status changes return `APPLICATION_TRACKING_NOT_FOUND`; on #48 `JobSeekerReactivated` they are visible again. State is one row per seeker in `applicant_visibility` (state-based, `changed_at` guard), so each event writes one row; this replaces the Saga Catalog's hint `application.applicant_hidden`, which would update every application of the seeker in one transaction (not a named multi-aggregate exception, G-XQ-19). New INV-BC13-16, §8.2, §9.1, §10, §11, AC-BC13-16, tests T-BC13-A23…A25, I12 (T-SAGA-AccountDeactivationCascade-08).
- **Purge guard (Saga Catalog §2.5, slice SAGA-AD-8):** the purge transaction writes `purged_seeker(job_seeker_id)`; `ApplyToJob` by a tombstoned seeker → `APPLICATION_TRACKING_NOT_FOUND`; #9/#48 for a tombstoned seeker are `Success` no-ops; the purge never returns a business `Failure` and re-acks every new #8 (new INV-BC13-17, AC-BC13-17, tests T-BC13-A26, A27; T-SAGA-AccountDeletion-17, -23).
- **CX-06 (consumer side):** BC-07 `JobPostingView.employerId` is now a kernel `EmployerId`; the `JobPostingPort` adapter maps 1:1 (§9.2).
- **CX-09:** confirmed unchanged: #41 `jobSeekerId` is nullable only after a purge (INV-BC13-15); BC-10 now handles it (Appendix C-2 closed for BC-10).

### Revision log (2026-11-30, G0 decisions)

- **CV link in the snapshot** (XR-15, G-XQ-10): `SeekerProfileSnapshotPort` maps BC-04 `SeekerProfileReader.findConfirmedProfile(JobSeekerId)` and its new field `ConfirmedSeekerProfile.currentResumeDocumentId`. BC13-Q01 closed.
- **Membership adapter** (XR-19): `EmployerMembershipPort` targets BC-05 `EmployerMembershipReader.findByUserAccountId(UserAccountId)` / `isMember(UserAccountId, EmployerId)` with typed IDs; `EmployerNamePort` → `findPublicProfile(EmployerId)`.
- **Event payloads** (XR-32, G-XQ-08): #40 `employerId` and #41 `jobSeekerId`, `jobPostingId`, `employerId` are **version 1** fields (no longer "additive"). They are mandatory: BC-15 resolves recipients from them and BC-10 dropped its own application projection and relies on them (orchestrator note 2026-11-30). Versioning is additive-only (Q-PROC-01).
- **No #27 subscription** (XR-27, G-XQ-42): BO "remove" = suspend + remove, so #28 already closes open applications. BC13-Q06 closed; new test T-BC13-I10.
- **Purge = anonymise** (G-XQ-17, MoL/PEF to confirm): seeker ID, snapshot, CV reference and the applicant's user ID in the status history are removed; type/status/time/job/employer are kept; purged applications are hidden from employers (INV-BC13-11, INV-BC13-13).
- **What employers see** (G-XQ-33, MoL/PEF to confirm): confirmed profile snapshot + CV link only; no name or contact (INV-BC13-14, AC-BC13-14).
- **`SeekerDataPurged` #46** (XR-01, G-XQ-01, R25): imported from BC-04 `contracts.events` with `PurgeContext.APP`; no local copy. The record is built and published by the subscriber `OnAccountDeletionRequested`, not by a command handler (R10, orchestrator note 2026-11-30).
- **Kernel identity** (G-XQ-03, G-XQ-12, Foundations C-1, C-4): `Actor`/`CurrentUser` from `buildingblocks.sharedkernel`; seeker id = `JobSeekerId.forUserAccount(actor.userAccountId())`.
- **Transactions** (K-47, G-XQ-20): all cross-module calls of this module are `ask`-style reads, which join the caller's transaction read-only; the single exception is `DocumentStore.signedUrl`, a command (see the 2026-12-23 erratum).
- Appendix A: every question has a Resolution line. Appendix B updated. Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Job seekers apply to employer-sourced jobs on the platform. The owning employer moves each application through stages. Hiring outcomes feed Matching (TD §14, CSV row).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `ApplyToJob` with a profile snapshot taken at submission: confirmed profile + current CV reference (US-82 AC1, XR-15) | Cover letters, screening questions, interview scheduling (no story) |
| One application per seeker per job (US-82 AC2) | Applying to partner jobs on the platform (redirect to the backlink instead, US-82 AC4) |
| Partner-job redirect outcome (US-82 AC4) | Sending notifications (BC-15 reacts to #40/#41) |
| Seeker dashboard: list + detail of own applications (US-83 AC1) | Employment outcome statistics (Phase 2, FR-126; events and anonymised rows are kept) |
| Employer review: list per job / all jobs, open (→ Viewed), shortlist, hire, reject (US-84) | Employer-side free-text notes or rejection reasons (no story) |
| Seeker withdraw (TD §14.1 inv. 3) | Re-opening terminal applications |
| System close of open applications on `JobExpired` / `JobSuspended` (TD §14; also covers admin removal, G-XQ-42) | Applicant name or contact for employers (G-XQ-33; MoL/PEF decide) |
| Purge (anonymise) on `AccountDeletionRequested` + `SeekerDataPurged(APP)` ack (TD §16.1, G-XQ-17) | Reacting to `JobArchived` (#27) (G-XQ-42) |
| Outbox for all events, ≥ 100 applications/min (NFR-08, EM §5) | |

---

## §2 Ubiquitous language

| Term | Meaning in this module |
|---|---|
| **Application** | A job seeker's submission to one job posting. Aggregate root. |
| **Applicant** | The job seeker who owns an application (role term for the seeker inside this module). |
| **Candidate** | Role term (Domain Analysis §16): the seeker as seen by the employer; `CandidateHired` uses it. |
| **Employer** | Role term: the company owning the job posting. It acts through its member users (BC-05 `EmployerMembership`). |
| **Application Status** | `SUBMITTED, VIEWED, SHORTLISTED, HIRED, REJECTED, WITHDRAWN, CLOSED`. |
| **Open application** | Status `SUBMITTED` or `VIEWED` (the states that can be withdrawn or closed). `SHORTLISTED` is also non-terminal. |
| **Terminal status** | `HIRED, REJECTED, WITHDRAWN, CLOSED`: final (TD §14.1 inv. 4). |
| **Status History** | Append-only list of transitions (from, to, actor, at). |
| **Profile Snapshot** (`ProfileSnapshotRef`) | Reference to a copy of the applicant's confirmed profile and the CV `DocumentId` (BC-04 `currentResumeDocumentId`) taken at submission, so later edits do not change what the employer received. |
| **Posting Source** | `EMPLOYER` or `PARTNER` (BC-07). Only `EMPLOYER` jobs accept applications. |
| **Backlink** | Original advert URL of a partner job (BC-07 `backlinkUrl`). |
| **Closure** | System transition to `CLOSED` because the job expired or was suspended (suspension also precedes admin removal, G-XQ-42). |
| **Purge (anonymisation)** | Removal of the applicant's personal data for account deletion (TD §16.1). The application row stays with type/status/time only (G-XQ-17). |

---

## §3 Context relationships

| Other context | Direction | Pattern | What flows |
|---|---|---|---|
| BC-04 Job Seeker Profile | APP downstream | Customer/Supplier (sync `SeekerProfileReader` via port) + published events | Profile snapshot incl. `currentResumeDocumentId` at submission (XR-15); #8 `AccountDeletionRequested` in; #46 `SeekerDataPurged(APP)` out (record owned by BC-04). `JobSeekerId.value` = `UserAccountId.value` (G-XQ-12). |
| BC-07 Job Posting | APP downstream | Customer/Supplier (sync `JobPostingReader`) + published events | Job status / source / backlink / title at apply time; #26 `JobExpired`, #28 `JobSuspended` in. #27 is not consumed (G-XQ-42). |
| BC-05 Employer | APP downstream | Customer/Supplier (sync `EmployerMembershipReader`, `EmployerPublicProfileReader`) | Ownership check (Q-GAP-09, Foundations §8.3); employer display name for the seeker dashboard. |
| BC-03 Document & Language | APP downstream | ACL / port (`DocumentStore.signedUrl`) | Signed URL to the CV referenced by the snapshot, for the owning employer (G-XQ-33). |
| BC-01 Identity & Access | APP downstream | Conformist | `Actor` via kernel `CurrentUser` (no BC-01 contracts used). |
| BC-10 Activity Tracking | APP upstream | Published events (OHS) | #40, #41, #42. BC-10 relies on the #41 ID fields (no projection of its own). |
| BC-11 Matching | APP upstream | Published events | #40 (learning feedback), #42 (outcome feedback). |
| BC-15 Notification | APP upstream | Published events + `ApplicationReader` (§9.3, fallback) | #40 (confirm seeker, alert employer), #41 (inform seeker). |

---

## §4 Stories covered

| Story | Summary |
|---|---|
| US-82 | Apply to a job: snapshot submitted, no duplicates, confirmation + employer alert, partner jobs redirect, ≥ 100/min. |
| US-83 | Track my applications: dashboard with job, employer, date, status; notified on change. |
| US-84 | Manage applications as an employer: list per job, move through stages, Hired records the outcome. |

---

## §5 Aggregates

### §5.1 `Application` (root) — `domain.model.Application extends AggregateRoot<ApplicationId>`

| Element | Kind | Java type | Notes |
|---|---|---|---|
| `id` | Identity | `ApplicationId(UUID value)` | typed ID (module-local, implements `TypedId`) |
| `jobSeekerId` | Reference | `JobSeekerId` (kernel) | nullable **only** after purge (INV-BC13-11) |
| `jobPostingId` | Reference | `JobPostingId` (kernel) | kept after purge |
| `employerId` | Reference | `EmployerId` (kernel) | copied from the job at submission; kept after purge |
| `submittedProfile` | VO | `ProfileSnapshotRef(UUID snapshotId, DocumentId resumeDocumentId /*nullable*/, Instant capturedAt)` | body stored in `profile_snapshot` (§11); `resumeDocumentId` = BC-04 `currentResumeDocumentId` at submission; null after purge |
| `jobSummary` | VO | `JobSummary(String title, Language titleLanguage, String employerName /*nullable*/)` | captured at submission for the dashboard (US-83 AC1); not authoritative; contains no seeker data, kept after purge |
| `status` | VO (enum) | `ApplicationStatus` | see state machine |
| `submittedAt` | VO | `Instant` | kept after purge |
| `statusHistory` | Entity list | `List<StatusChange>` | append-only |
| `purged` | flag | `boolean` | true after `PurgeApplicantData` |

**Entity `StatusChange`** (identity `(applicationId, sequence)`):

| Field | Java type |
|---|---|
| `sequence` | `int` (1 = submission) |
| `from` | `ApplicationStatus` (null for sequence 1) |
| `to` | `ApplicationStatus` |
| `actorType` | `StatusActorType { APPLICANT, EMPLOYER_MEMBER, SYSTEM }` |
| `actorUserAccountId` | `UserAccountId` (kernel; null for SYSTEM; for APPLICANT entries set to null on purge, G-XQ-17) |
| `closureReason` | `ClosureReason { JOB_EXPIRED, JOB_SUSPENDED }` (only for `CLOSED`) |
| `at` | `Instant` |

**Value objects**

| VO | Declaration | Rules |
|---|---|---|
| `ApplicationId` | `record ApplicationId(UUID value) implements TypedId` | non-null |
| `ApplicationStatus` | `enum { SUBMITTED, VIEWED, SHORTLISTED, HIRED, REJECTED, WITHDRAWN, CLOSED }` with `boolean isTerminal()`, `boolean canMoveTo(ApplicationStatus)` | transition table below |
| `ProfileSnapshotRef` | record (above) | `snapshotId`, `capturedAt` non-null until purge |
| `JobSummary` | record (above) | `title` non-blank |
| `ApplyOutcome` | `sealed interface ApplyOutcome permits Submitted, RedirectToPartner`; `record Submitted(ApplicationId applicationId)`; `record RedirectToPartner(URI backlinkUrl)` | returned by `ApplyToJob` |
| `ClosureReason` | enum (above) | |

**Methods** (each returns `Result<Void>` unless noted; raises domain events; receives `Instant now`):

| Method | Rule |
|---|---|
| `static Application submit(ApplicationId id, JobSeekerId seeker, JobPostingId job, EmployerId employer, ProfileSnapshotRef snapshot, JobSummary summary, UserAccountId by, Instant now)` | status `SUBMITTED`, history #1 (APPLICANT, `by`); raises `ApplicationSubmitted` |
| `open(EmployerId actingEmployer, UserAccountId by, Instant now)` | employer must equal `employerId`; purged → `_NOT_FOUND`; `SUBMITTED → VIEWED`; already beyond `SUBMITTED` → success, no change (idempotent open) |
| `moveTo(ApplicationStatus target, EmployerId actingEmployer, UserAccountId by, Instant now)` | `target ∈ {VIEWED, SHORTLISTED, HIRED, REJECTED}`; employer match; purged → `_NOT_FOUND`; transition allowed; `HIRED` also raises `CandidateHiredDomainEvent` |
| `withdraw(JobSeekerId actingSeeker, UserAccountId by, Instant now)` | seeker must equal `jobSeekerId`; from `SUBMITTED` / `VIEWED` only |
| `close(ClosureReason reason, Instant now)` | from `SUBMITTED` / `VIEWED` only; other states → success, no change (idempotent for redelivered job events). A purged application is still closed (status is kept for statistics), but #41 then carries `jobSeekerId = null` |
| `purgeApplicantData(Instant now)` | sets `jobSeekerId = null`, `purged = true`, `submittedProfile.resumeDocumentId = null`, `snapshotId = null`; sets `actorUserAccountId = null` on every APPLICANT history entry; keeps status, times, job, employer, history types (G-XQ-17); idempotent |

### §5.2 State machine (TD §14.1)

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED: ApplyToJob (applicant)
    SUBMITTED --> VIEWED: OpenApplication / ChangeApplicationStatus(VIEWED) (employer member)
    VIEWED --> SHORTLISTED: ChangeApplicationStatus (employer member)
    SHORTLISTED --> HIRED: ChangeApplicationStatus (employer member)
    SUBMITTED --> REJECTED: employer member
    VIEWED --> REJECTED: employer member
    SHORTLISTED --> REJECTED: employer member
    SUBMITTED --> WITHDRAWN: WithdrawApplication (applicant)
    VIEWED --> WITHDRAWN: WithdrawApplication (applicant)
    SUBMITTED --> CLOSED: system (JobExpired #26 / JobSuspended #28)
    VIEWED --> CLOSED: system
    HIRED --> [*]
    REJECTED --> [*]
    WITHDRAWN --> [*]
    CLOSED --> [*]
```

| From \ To | VIEWED | SHORTLISTED | HIRED | REJECTED | WITHDRAWN | CLOSED |
|---|---|---|---|---|---|---|
| SUBMITTED | employer | – | – | employer | applicant | system |
| VIEWED | – | employer | – | employer | applicant | system |
| SHORTLISTED | – | – | employer | employer | – | – (BC13-Q07) |
| HIRED / REJECTED / WITHDRAWN / CLOSED | – | – | – | – | – | – |

### §5.3 Local work item `PendingJobClosure` (not an aggregate)

`record PendingJobClosure(JobPostingId jobPostingId, ClosureReason reason, Instant requestedAt)`. Written by the #26/#28 subscriber, consumed by `ApplicationClosureWorker`, which closes each open application in **its own** transaction (TD §2 rule 2). PK `jobPostingId` makes redelivery idempotent.

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC13-01 | At most one application per `(jobSeekerId, jobPostingId)`; a second `ApplyToJob` fails with `APPLICATION_TRACKING_ALREADY_APPLIED`. | `ApplyToJobHandler` (pre-check) + DB unique key `uq_application_seeker_job` (race) | US-82 AC2; TD §14.1 inv. 1 |
| INV-BC13-02 | Only a job with status `ACTIVE` and source `EMPLOYER` accepts applications. Non-active → `APPLICATION_TRACKING_JOB_NOT_OPEN`. | `ApplicationEligibilityPolicy` (in handler, before factory) | US-82 AC1; TD §14.1 inv. 2 |
| INV-BC13-03 | A job with source `PARTNER` never creates an application; the outcome is `RedirectToPartner(backlinkUrl)` (only while the job is `ACTIVE`, BC13-Q05). | `ApplicationEligibilityPolicy` | US-82 AC4; TD §14.1 inv. 2 |
| INV-BC13-04 | The profile snapshot (confirmed profile data + `currentResumeDocumentId`) is captured at submission and never changed afterwards; later profile edits do not alter it. If the seeker later deletes the CV document, the CV link becomes unavailable (`resumeUrl = null`); the snapshot body stays. | `Application.submit` + `ProfileSnapshotRepository` (insert-only) | US-82 AC1; TD §14.1; XR-15; BC13-Q02 |
| INV-BC13-05 | Only a user who is a member (OWNER or RECRUITER) of the application's `employerId` can open the application or change its status. | `ChangeApplicationStatusHandler`, `OpenApplicationHandler` (membership via port) + `Application.moveTo/open` (employer equality) | US-84 AC2; TD §14.1 inv. 3; Foundations §8.3 |
| INV-BC13-06 | Only the applicant can withdraw, and only from `SUBMITTED` or `VIEWED`. | `Application.withdraw` | TD §14.1 inv. 3 + diagram |
| INV-BC13-07 | Status changes follow §5.2 exactly; terminal statuses are final. Disallowed → `APPLICATION_TRACKING_INVALID_TRANSITION`. | `ApplicationStatus.canMoveTo`, `Application` | US-84 AC2; TD §14.1 inv. 4 |
| INV-BC13-08 | Status history is append-only: every transition (and the submission) adds exactly one `StatusChange` with actor and time. Entries are never removed; the only edit is clearing the APPLICANT actor ID on purge (INV-BC13-11). | `Application` | US-83 AC1; TD §14.1 `statusHistory[]` |
| INV-BC13-09 | Moving to `HIRED` records the outcome: `CandidateHired` (#42) with `hiredAt` is published in the same transaction. | `Application.moveTo` + handler | US-84 AC3; EM #42 |
| INV-BC13-10 | Only the system closes applications, only from `SUBMITTED`/`VIEWED`, and only in reaction to `JobExpired` (#26) or `JobSuspended` (#28). Admin removal is preceded by a suspension (G-XQ-42), so no #27 reaction exists. | `Application.close`, `ApplicationClosureWorker` | TD §14; G-XQ-42 |
| INV-BC13-11 | After purge, the application holds no reference to the seeker (`jobSeekerId` null, snapshot body deleted, CV reference cleared, APPLICANT actor IDs cleared) and keeps only type/status/time/job/employer. `SeekerDataPurged(context=APP)` (#46) is published on every `AccountDeletionRequested` delivery. | `PurgeApplicantDataHandler` + `OnAccountDeletionRequested` | TD §16.1; NFR-33, NFR-37; G-XQ-17 |
| INV-BC13-12 | Every submission and status change publishes its integration event through the outbox in the same transaction as the aggregate change; nothing is lost at ≥ 100 applications/min. | handlers + `EventPublisher` (Foundations §6.2) | US-82 AC5; NFR-08; EM §5 |
| INV-BC13-13 | Purged applications are invisible to employers: excluded from employer lists, and open/status change returns `_NOT_FOUND`. | `ApplicationQueries`, `Application.open/moveTo` | G-XQ-17 |
| INV-BC13-14 | The employer view of an application contains the confirmed profile snapshot and a CV link only; no name, email or mobile (the BC-04 `ConfirmedSeekerProfile` contains none). | `EmployerApplicationDetail` mapping | G-XQ-33 (MoL/PEF to confirm); US-82 AC1 |
| INV-BC13-15 | #40 always carries `employerId`; #41 always carries `jobSeekerId` (null only for purged applications), `jobPostingId` and `employerId`. | event mapping in handlers | G-XQ-08; BC-10, BC-15 |
| INV-BC13-16 | **Deactivated applicants are hidden (Q-SAGA-04).** While `applicant_visibility.hidden = true` for a seeker (set on #9, cleared on #48), the seeker's applications are excluded from employer lists and `ApplicationReader` employer-facing reads, and employer `OpenApplication` / `ChangeApplicationStatus` return `_NOT_FOUND`. Applications are not changed; system closure (#26/#28) and the seeker's own reads and withdrawal still work. | `ApplicationVisibilityPolicy`, `ApplicationQueries`, `OpenApplicationHandler`, `ChangeApplicationStatusHandler` | US-16 AC2, Q-SAGA-04 |
| INV-BC13-17 | **Purge guard.** The purge transaction inserts `purged_seeker(job_seeker_id, purged_at)` (ID only) and deletes the seeker's `applicant_visibility` row. Afterwards `ApplyToJob` by that seeker returns `_NOT_FOUND` with nothing stored and no #40; #9/#48 for that seeker are `Success` no-ops. An unknown or already purged seeker on #8 → `Success` + one ack (Saga R-SAGA-2). | `ApplyToJobHandler`, subscribers | NFR-37, US-16 AC3, Saga Catalog §2.5 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `ApplicationEligibilityPolicy` | Policy | `Eligibility evaluate(JobSnapshot job)`; `sealed interface Eligibility permits Eligible, RedirectToPartner, NotOpen` | `job.status ≠ ACTIVE` → `NotOpen` (also for partner jobs, BC13-Q05); `ACTIVE + PARTNER` → `RedirectToPartner(job.backlinkUrl)`; `ACTIVE + EMPLOYER` → `Eligible`. |
| `ApplicationTransitions` | Specification (inside `ApplicationStatus`) | `boolean canMoveTo(ApplicationStatus from, ApplicationStatus to, StatusActorType actor)` | Table §5.2. |
| `ApplicationFactory` | Factory | `Application create(ApplicationId id, JobSeekerId seeker, UserAccountId by, JobSnapshot job, SeekerProfileSnapshot profile, UUID snapshotId, Instant now)` | Builds `ProfileSnapshotRef(snapshotId, profile.resumeDocumentId(), now)` and `JobSummary`; calls `Application.submit`. |
| `ApplicationClosureWorker` | Application service (scheduled, `fixedDelay` 1 s, config `jobsite.application-tracking.closure.delay`) | `void runOnce()` | For each `PendingJobClosure`: load open application IDs of the job (batch 100), send `CloseApplication` per application (one transaction each); delete the work item when none remain. |
| `Clock`, `IdGenerator` | injected | | Foundations §3.4 |

Ports (in `domain.port`, implemented in `infrastructure.adapter`) are listed in §9.2.

---

## §8 Events

Envelope TD §2.1 / Foundations §6.1. `version = 1`; evolution is **additive-only** (Q-PROC-01). Own records in `org.jobsite.applicationtracking.contracts.events`, annotated `@IntegrationEventType(name = "<EventMap name>", version = 1, aggregateType = "Application")`, using kernel typed IDs (Foundations §3.8).

### §8.1 Published

| Event | # | Trigger command | Payload (Java record) | Partition key (`aggregateId`) |
|---|---|---|---|---|
| `JobApplied` | 40 | `ApplyToJob` (outcome `Submitted`) | `record JobApplied(UUID applicationId, JobSeekerId jobSeekerId, JobPostingId jobPostingId, EmployerId employerId /* v1, G-XQ-08 */)` | `applicationId` |
| `ApplicationStatusChanged` | 41 | `OpenApplication` (if it changed), `ChangeApplicationStatus`, `WithdrawApplication`, `CloseApplication` | `record ApplicationStatusChanged(UUID applicationId, String oldStatus, String newStatus, JobSeekerId jobSeekerId /* v1; null only if purged */, JobPostingId jobPostingId /* v1 */, EmployerId employerId /* v1, G-XQ-08 */)`; status values = `ApplicationStatus` names | `applicationId` |
| `CandidateHired` | 42 | `ChangeApplicationStatus(HIRED)` (published together with #41, in this order, BC13-Q04) | `record CandidateHired(UUID applicationId, JobSeekerId jobSeekerId, JobPostingId jobPostingId, Instant hiredAt)` | `applicationId` |
| `SeekerDataPurged` | 46 | reaction to #8: subscriber `OnAccountDeletionRequested` publishes it after `PurgeApplicantData` succeeds (R10: built in `application.subscriber`, not in the command handler) | **imported** record `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)` with `PurgeContext.APP`; `aggregateType = "JobSeeker"` (BC-04 owns it, G-XQ-01; no local copy, R25) | `jobSeekerId` |

No personal data in any payload (R18). `ApplicationStatusChanged` is not published when the status does not change (idempotent `open` / `close`).

### §8.2 Consumed

| Event | # | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|---|
| `JobExpired` | 26 | BC-07 | `RegisterJobClosure(jobPostingId, JOB_EXPIRED)` → `PendingJobClosure` → worker sends `CloseApplication` per open application | `eventId` (inbox, handler `application-tracking.OnJobExpired`) + PK `pending_job_closure.job_posting_id`; `close` is a no-op on non-open applications |
| `JobSuspended` | 28 | BC-07 | `RegisterJobClosure(jobPostingId, JOB_SUSPENDED)` (as above); also covers admin "remove" (suspend first, G-XQ-42) | `eventId` (handler `application-tracking.OnJobSuspended`) + same PK |
| `AccountDeletionRequested` | 8 | BC-04 | `PurgeApplicantData(jobSeekerId, requestedAt)` (anonymises, writes the `purged_seeker` tombstone, deletes `applicant_visibility`); on success the subscriber publishes `SeekerDataPurged(jobSeekerId, APP, now)` | `eventId` (handler `application-tracking.OnAccountDeletionRequested`); purge idempotent per `jobSeekerId`; always re-acks (BC-04 re-publishes #8 with a new `eventId` when STALLED, G-XQ-18) |
| `JobSeekerDeactivated` | 9 | BC-04 | `HideApplicantApplications(jobSeekerId, occurredAt)` → `applicant_visibility(hidden = true)`; applications themselves are not changed (Q-SAGA-04). Tombstoned seeker → no-op (INV-17) | `eventId` (handler `application-tracking.OnJobSeekerDeactivated`); state-based, ignored if `occurredAt ≤ changed_at` |
| `JobSeekerReactivated` | 48 | BC-04 | `ShowApplicantApplications(jobSeekerId, occurredAt)` → `applicant_visibility(hidden = false)` (Q-SAGA-04). Tombstoned seeker → no-op | `eventId` (handler `application-tracking.OnJobSeekerReactivated`); same guard |

Not consumed (by decision): `JobArchived` (#27): G-XQ-42. (#9/#48 are consumed since G2, Q-SAGA-04; the application stays a historic business record, only its visibility to employers changes.)

---

## §9 Integration

### §9.1 Events consumed → handler

| Event | Handler class | Command handler called |
|---|---|---|
| `JobExpired` (#26) | `org.jobsite.applicationtracking.application.subscriber.OnJobExpired` | `RegisterJobClosureHandler` |
| `JobSuspended` (#28) | `org.jobsite.applicationtracking.application.subscriber.OnJobSuspended` | `RegisterJobClosureHandler` |
| `AccountDeletionRequested` (#8) | `org.jobsite.applicationtracking.application.subscriber.OnAccountDeletionRequested` | `PurgeApplicantDataHandler`, then publishes #46 itself |
| `JobSeekerDeactivated` (#9) | `org.jobsite.applicationtracking.application.subscriber.OnJobSeekerDeactivated` (SAGA-DC-2) | `HideApplicantApplicationsHandler` |
| `JobSeekerReactivated` (#48) | `org.jobsite.applicationtracking.application.subscriber.OnJobSeekerReactivated` (SAGA-DC-2) | `ShowApplicantApplicationsHandler` |
| (scheduled) | `org.jobsite.applicationtracking.application.process.ApplicationClosureWorker` | `CloseApplicationHandler` |

### §9.2 APIs called (ports in `domain.port`; adapters in `infrastructure.adapter`)

| Port (this module) | Provider module / interface | Port methods | Adapter mapping |
|---|---|---|---|
| `JobPostingPort` | BC-07 `org.jobsite.jobposting.contracts.api.JobPostingReader` | `Optional<JobSnapshot> findJob(JobPostingId id)`; `record JobSnapshot(JobPostingId id, String status, PostingSource source /*EMPLOYER, PARTNER*/, EmployerId employerId /*nullable for PARTNER*/, URI backlinkUrl /*nullable*/, String title, Language titleLanguage)` | `findById(JobPostingId)` → `JobPostingView.status`, `sourceType`, `employerId` (already `EmployerId` since CX-06; 1:1), `backlinkUrl`, `title`, `titleLanguage` |
| `SeekerProfileSnapshotPort` | BC-04 `org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader` | `Result<SeekerProfileSnapshot> snapshot(JobSeekerId id)`; `record SeekerProfileSnapshot(String accountStatus, String profileJson, long profileRevision, DocumentId resumeDocumentId /*nullable*/)`; errors `APPLICATION_TRACKING_PROFILE_NOT_FOUND`, `APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE` | `findConfirmedProfile(JobSeekerId)`: empty → `_PROFILE_NOT_FOUND`; `accountStatus` ← `ConfirmedSeekerProfile.accountStatus`; `profileJson` = JSON of education, experience, skills, training, locations, preferences (no name, contact or gender exist in the DTO); `profileRevision`; `resumeDocumentId` ← **`currentResumeDocumentId`** (XR-15) |
| `EmployerMembershipPort` | BC-05 `org.jobsite.employer.contracts.api.EmployerMembershipReader` | `boolean isMember(UserAccountId user, EmployerId employer)`; `Optional<EmployerId> employerOf(UserAccountId user)` | `isMember(UserAccountId, EmployerId)`; `findByUserAccountId(UserAccountId).map(EmployerMembershipView::employerId)` (XR-19) |
| `EmployerNamePort` | BC-05 `org.jobsite.employer.contracts.api.EmployerPublicProfileReader` | `Optional<String> findName(EmployerId id)` | `findPublicProfile(EmployerId).map(EmployerPublicProfile::name)`; empty on error (name is display-only) |
| `ResumeLinkPort` | BC-03 `org.jobsite.documentlanguage.contracts.api.DocumentStore` | `Optional<URI> signedUrl(DocumentId id, Duration ttl)` | `signedUrl(id, ttl)`: success → `SignedUrlView.url`; `…_NOT_FOUND` (CV deleted later) → empty (`resumeUrl = null`, BC13-Q02); `…_STORAGE_UNAVAILABLE` → empty + WARN; TTL `PT5M` |

All calls are synchronous reads from command/query handlers, never from inside the aggregate. Under K-47 a nested `ask` joins the caller's transaction read-only; BC-13 issues exactly one nested cross-module `send`: `DocumentStore.signedUrl` (see the 2026-12-23 erratum). A failing upstream returns `Error.unavailable("APPLICATION_TRACKING_UPSTREAM_UNAVAILABLE", …)` (503).

### §9.3 Public API exposed (`org.jobsite.applicationtracking.contracts.api`)

```java
/** For BC-15 Notification (recipient fallback) and other read-only consumers. No personal data. */
public interface ApplicationReader {
    Optional<ApplicationSummaryView> findById(UUID applicationId);
}
public record ApplicationSummaryView(UUID applicationId, JobSeekerId jobSeekerId /*null after purge*/,
                                     JobPostingId jobPostingId, EmployerId employerId,
                                     String status, Instant submittedAt, Instant lastStatusChangeAt) {}
```

---

## §10 Commands and queries

`ApplicationTrackingDependencies` components (order): `ApplicationRepository applications`, `ProfileSnapshotRepository snapshots`, `PendingJobClosureRepository closures`, `JobPostingPort jobs`, `SeekerProfileSnapshotPort profiles`, `EmployerMembershipPort memberships`, `EmployerNamePort employerNames`, `ResumeLinkPort resumeLinks`, `Clock clock`, `IdGenerator ids`, `EventPublisher events`.

Error prefix `APPLICATION_TRACKING_`. The controller gets `Actor` from kernel `CurrentUser.actor()`; seeker id = `JobSeekerId.forUserAccount(actor.userAccountId())` (G-XQ-12).

| Name | Input record | Output | Error codes (HTTP) | Events | Roles |
|---|---|---|---|---|---|
| `ApplyToJob` | `ApplyToJob(JobPostingId jobPostingId, Actor actor)` | `Result<ApplyOutcome>` | `_NOT_FOUND` (404, seeker purged, INV-17), `_JOB_NOT_FOUND` (404), `_JOB_NOT_OPEN` (409), `_ALREADY_APPLIED` (409), `_PROFILE_NOT_FOUND` (409), `_SEEKER_NOT_ACTIVE` (409, BC13-Q08), `_UPSTREAM_UNAVAILABLE` (503) | #40 (only for `Submitted`) | JOB_SEEKER |
| `WithdrawApplication` | `WithdrawApplication(ApplicationId applicationId, Actor actor)` | `Result<Void>` | `_NOT_FOUND` (404, also for other seekers' applications), `_INVALID_TRANSITION` (409) | #41 | JOB_SEEKER |
| `OpenApplication` | `OpenApplication(ApplicationId applicationId, Actor actor)` | `Result<EmployerApplicationDetail>` | `_NOT_FOUND` (404, also for non-members, purged and hidden applicants, INV-16), `_UPSTREAM_UNAVAILABLE` (503) | #41 if `SUBMITTED → VIEWED` | EMPLOYER_OWNER, EMPLOYER_RECRUITER |
| `ChangeApplicationStatus` | `ChangeApplicationStatus(ApplicationId applicationId, ApplicationStatus target, Actor actor)` | `Result<Void>` | `_NOT_FOUND` (404, also purged and hidden applicants, INV-16), `_INVALID_TARGET_STATUS` (400; target not in VIEWED/SHORTLISTED/HIRED/REJECTED), `_INVALID_TRANSITION` (409) | #41; + #42 if `HIRED` | EMPLOYER_OWNER, EMPLOYER_RECRUITER |
| `RegisterJobClosure` | `RegisterJobClosure(JobPostingId jobPostingId, ClosureReason reason, Instant requestedAt)` | `Result<Void>` | — (upsert) | — | system (#26, #28) |
| `CloseApplication` | `CloseApplication(ApplicationId applicationId, ClosureReason reason)` | `Result<Void>` | `_NOT_FOUND` (logged) | #41 if it changed | system (worker) |
| `PurgeApplicantData` | `PurgeApplicantData(JobSeekerId jobSeekerId, Instant requestedAt)` | `Result<Integer>` (applications anonymised; 0 is success; also writes `purged_seeker` and deletes `applicant_visibility`) | — (never a business `Failure`, R-SAGA-2) | none (the subscriber publishes #46) | system (#8) |
| `HideApplicantApplications` | `HideApplicantApplications(JobSeekerId jobSeekerId, Instant eventAt)` | `Result<Void>` | — | — | system (#9, Q-SAGA-04) |
| `ShowApplicantApplications` | `ShowApplicantApplications(JobSeekerId jobSeekerId, Instant eventAt)` | `Result<Void>` | — | — | system (#48, Q-SAGA-04) |
| Query `ListMyApplications` | `ListMyApplications(Actor actor, int page, int size)` | `Result<Page<SeekerApplicationView>>` (kernel `Page`); `SeekerApplicationView(UUID applicationId, UUID jobPostingId, String jobTitle, String jobTitleLanguage, String employerName, Instant submittedAt, String status, Instant lastStatusChangeAt)` | — | — | JOB_SEEKER |
| Query `GetMyApplication` | `GetMyApplication(ApplicationId applicationId, Actor actor)` | `Result<SeekerApplicationDetail>` (view + `List<StatusChangeView> history`) | `_NOT_FOUND` (404) | — | JOB_SEEKER |
| Query `ListEmployerApplications` | `ListEmployerApplications(Actor actor, JobPostingId jobPostingId /*nullable = all my jobs*/, ApplicationStatus status /*nullable*/, int page, int size)` | `Result<Page<EmployerApplicationView>>`; `EmployerApplicationView(UUID applicationId, UUID jobPostingId, String jobTitle, UUID jobSeekerId, Instant submittedAt, String status, Instant lastStatusChangeAt)`; purged and hidden applicants excluded (INV-13, INV-16) | `_NOT_EMPLOYER_MEMBER` (403, actor has no membership) | — | EMPLOYER_OWNER, EMPLOYER_RECRUITER |
| Query `FindApplicationSummary` | `FindApplicationSummary(UUID applicationId)` | `Result<Optional<ApplicationSummaryView>>` | — | — | internal (`ApplicationReader`) |

`EmployerApplicationDetail(UUID applicationId, UUID jobPostingId, String jobTitle, UUID jobSeekerId, String status, Instant submittedAt, String profileSnapshotJson, URI resumeUrl /*nullable, 5 min*/, List<StatusChangeView> history)`: confirmed profile + CV link only, no name or contact (G-XQ-33). `StatusChangeView(String from, String to, String actorType, Instant at, String closureReason)` (no user IDs exposed).

---

## §11 Persistence

Schema `application_tracking`. No cross-schema FKs; `job_seeker_id`, `job_posting_id`, `employer_id`, `resume_document_id`, `actor_user_account_id` are plain IDs.

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `application` | `id uuid not null`, `job_seeker_id uuid null`, `job_posting_id uuid not null`, `employer_id uuid not null`, `status varchar(16) not null`, `submitted_at timestamptz not null`, `last_status_change_at timestamptz not null`, `snapshot_id uuid null`, `resume_document_id uuid null`, `snapshot_captured_at timestamptz null`, `job_title varchar(300) not null`, `job_title_language varchar(2) not null`, `employer_name varchar(200) null`, `purged boolean not null default false`, `version bigint not null` | `id` | `uq_application_seeker_job (job_seeker_id, job_posting_id)` (NULLs after purge do not collide); `ix_application_job_status (job_posting_id, status)`; `ix_application_seeker (job_seeker_id, submitted_at desc)`; `ix_application_employer (employer_id, submitted_at desc) WHERE purged = false` |
| `application_status_change` | `application_id uuid not null` (FK → `application.id`), `sequence int not null`, `from_status varchar(16) null`, `to_status varchar(16) not null`, `actor_type varchar(16) not null`, `actor_user_account_id uuid null`, `closure_reason varchar(16) null`, `at timestamptz not null` | `(application_id, sequence)` | — (append-only; the only UPDATE in code nulls `actor_user_account_id` of APPLICANT rows on purge) |
| `profile_snapshot` | `id uuid not null`, `application_id uuid not null` (FK), `profile_json jsonb not null`, `profile_revision bigint not null`, `captured_at timestamptz not null` | `id` | `uq_profile_snapshot_application (application_id)` (insert-only; deleted on purge) |
| `pending_job_closure` | `job_posting_id uuid not null`, `reason varchar(16) not null`, `requested_at timestamptz not null` | `job_posting_id` | — |
| `applicant_visibility` (SAGA-DC-2) | `job_seeker_id uuid not null`, `hidden boolean not null`, `changed_at timestamptz not null` | `job_seeker_id` | `ix_applicant_hidden (job_seeker_id) WHERE hidden` (employer list filter: `NOT EXISTS` on this table) |
| `purged_seeker` (SAGA-AD-8) | `job_seeker_id uuid not null`, `purged_at timestamptz not null` | `job_seeker_id` | — (ID only; purge guard, INV-17) |
| `outbox`, `inbox` | kernel tables (Foundations §6.2, §6.3) | | |

**Flyway**
- `db/kernel/V0_1__outbox_inbox.sql` (kernel, automatic).
- `V1__application.sql`: `application`, `application_status_change`, unique + indexes.
- `V2__profile_snapshot.sql`: `profile_snapshot`.
- `V3__pending_job_closure.sql`: `pending_job_closure`.
- `V4__applicant_visibility_purged_seeker.sql`: `applicant_visibility`, `purged_seeker` (G2: SAGA-DC-2, SAGA-AD-8).

---

## §12 REST endpoints

Base `/api/v1`. All JSON camelCase; errors problem+json (Foundations §9).

| Method | Path | Role | Request DTO | Response DTO | Success | Errors |
|---|---|---|---|---|---|---|
| POST | `/job-seekers/me/applications` | JOB_SEEKER | `ApplyRequest{jobPostingId}` | `ApplyResponse{outcome: "SUBMITTED"|"REDIRECT_TO_PARTNER", applicationId?, redirectUrl?}` | 201 + `Location: /api/v1/job-seekers/me/applications/{id}` (submitted); 200 (redirect) | 400 `COMMON_VALIDATION_FAILED`; 404 `_JOB_NOT_FOUND`; 409 `_JOB_NOT_OPEN`, `_ALREADY_APPLIED`, `_PROFILE_NOT_FOUND`, `_SEEKER_NOT_ACTIVE`; 503 `_UPSTREAM_UNAVAILABLE` |
| GET | `/job-seekers/me/applications?page&size` | JOB_SEEKER | — | `Page<SeekerApplicationResponse>` | 200 | 401 |
| GET | `/job-seekers/me/applications/{applicationId}` | JOB_SEEKER | — | `SeekerApplicationDetailResponse` | 200 | 404 `_NOT_FOUND` |
| POST | `/job-seekers/me/applications/{applicationId}/withdrawal` | JOB_SEEKER | — | — | 204 | 404 `_NOT_FOUND`; 409 `_INVALID_TRANSITION` |
| GET | `/employer-applications?jobPostingId&status&page&size` | EMPLOYER_OWNER, EMPLOYER_RECRUITER | — | `Page<EmployerApplicationResponse>` | 200 | 400 (bad status value); 403 `_NOT_EMPLOYER_MEMBER` |
| POST | `/employer-applications/{applicationId}/open` | EMPLOYER_OWNER, EMPLOYER_RECRUITER | — | `EmployerApplicationDetailResponse` | 200 | 404 `_NOT_FOUND`; 503 `_UPSTREAM_UNAVAILABLE` |
| PUT | `/employer-applications/{applicationId}/status` | EMPLOYER_OWNER, EMPLOYER_RECRUITER | `ChangeStatusRequest{status}` | — | 204 | 400 `_INVALID_TARGET_STATUS`; 404 `_NOT_FOUND`; 409 `_INVALID_TRANSITION` |

Wrong role → 403 `COMMON_FORBIDDEN`; no credentials → 401 `COMMON_UNAUTHENTICATED`. Another employer's or seeker's application, or a purged one → 404 (not 403), per Foundations §9.1 note.

---

## §13 Test cases

### §13.1 Unit (domain) — `T-BC13-U##`

| ID | Given | When | Then |
|---|---|---|---|
| T-BC13-U01 | valid inputs | `Application.submit` | status SUBMITTED; history size 1 (APPLICANT, from=null, actor = `by`); `ApplicationSubmitted` raised |
| T-BC13-U02 | every (from, to, actor) pair | `ApplicationStatus.canMoveTo` | true exactly for the cells of §5.2 table |
| T-BC13-U03 | SUBMITTED, acting employer = owner | `open` | VIEWED; history +1 (EMPLOYER_MEMBER) |
| T-BC13-U04 | VIEWED | `open` again | success, no change, no event |
| T-BC13-U05 | SUBMITTED, acting employer ≠ owner | `moveTo(VIEWED)` | failure `_NOT_FOUND` (forbidden masked), no change |
| T-BC13-U06 | SHORTLISTED | `moveTo(HIRED)` | HIRED; `CandidateHiredDomainEvent` with `hiredAt = now` |
| T-BC13-U07 | VIEWED | `moveTo(HIRED)` | `_INVALID_TRANSITION` |
| T-BC13-U08 | each terminal status | any `moveTo` / `withdraw` | `_INVALID_TRANSITION`; history unchanged |
| T-BC13-U09 | VIEWED, acting seeker = applicant | `withdraw` | WITHDRAWN |
| T-BC13-U10 | SHORTLISTED | `withdraw` | `_INVALID_TRANSITION` |
| T-BC13-U11 | SUBMITTED, other seeker | `withdraw` | `_NOT_FOUND` |
| T-BC13-U12 | SUBMITTED / VIEWED / SHORTLISTED / HIRED | `close(JOB_EXPIRED)` | CLOSED for first two (closureReason stored); no change for others |
| T-BC13-U13 | any | `purgeApplicantData` twice | `jobSeekerId` null, `purged` true, snapshot ref and resume ref null; second call no change |
| T-BC13-U14 | job ACTIVE+EMPLOYER / ACTIVE+PARTNER / PAUSED+EMPLOYER / EXPIRED+PARTNER | `ApplicationEligibilityPolicy.evaluate` | Eligible / RedirectToPartner(backlink) / NotOpen / NotOpen |
| T-BC13-U15 | target CLOSED or WITHDRAWN via `moveTo` | `moveTo` | `_INVALID_TARGET_STATUS` |
| T-BC13-U16 | VIEWED application (history: APPLICANT U, EMPLOYER_MEMBER M) | `purgeApplicantData` | APPLICANT entry `actorUserAccountId` null; EMPLOYER_MEMBER entry keeps M; status, `submittedAt`, `jobPostingId`, `employerId`, history size unchanged (G-XQ-17) |
| T-BC13-U17 | purged SUBMITTED application, member of owning employer | `open` / `moveTo(REJECTED)` | `_NOT_FOUND`; no change (INV-BC13-13) |

### §13.2 Application (acceptance, `InMemoryBus` + fakes) — `T-BC13-A##`

| ID | Given | When | Then |
|---|---|---|---|
| T-BC13-A01 | job ACTIVE/EMPLOYER in fake `JobPostingPort`; fake BC-04 profile with `currentResumeDocumentId = D` | `ApplyToJob` | `Submitted(id)`; snapshot stored with `resumeDocumentId = D`; one `JobApplied(applicationId, jobSeekerId, jobPostingId, employerId)` recorded with all four fields non-null |
| T-BC13-A02 | A01 done | `ApplyToJob` same seeker, same job | `_ALREADY_APPLIED`; no new event |
| T-BC13-A03 | job ACTIVE/PARTNER with backlink B | `ApplyToJob` | `RedirectToPartner(B)`; no application; no event |
| T-BC13-A04 | job PAUSED | `ApplyToJob` | `_JOB_NOT_OPEN`; no event |
| T-BC13-A05 | job unknown | `ApplyToJob` | `_JOB_NOT_FOUND` |
| T-BC13-A06 | profile port returns UNAVAILABLE | `ApplyToJob` | `_UPSTREAM_UNAVAILABLE`; nothing stored (rollback) |
| T-BC13-A07 | A01 done; seeker edits profile (fake changes) | `OpenApplication` by member | detail shows original snapshot JSON (unchanged) |
| T-BC13-A08 | SUBMITTED; member of owning employer | `OpenApplication` | VIEWED; `ApplicationStatusChanged(SUBMITTED→VIEWED)` with `jobSeekerId`, `jobPostingId`, `employerId` all set |
| T-BC13-A09 | SUBMITTED; user of another employer | `OpenApplication` | `_NOT_FOUND`; no event |
| T-BC13-A10 | VIEWED → SHORTLISTED → HIRED by member | `ChangeApplicationStatus` ×2 | events in order: #41(VIEWED→SHORTLISTED), #41(SHORTLISTED→HIRED), #42 `CandidateHired` |
| T-BC13-A11 | SUBMITTED | `ChangeApplicationStatus(REJECTED)` | REJECTED; #41 |
| T-BC13-A12 | SUBMITTED | `WithdrawApplication` by applicant | WITHDRAWN; #41 |
| T-BC13-A13 | 3 applications for job J (SUBMITTED, VIEWED, SHORTLISTED) | #26 `JobExpired(J)` envelope → subscriber, then worker `runOnce` | first two CLOSED (reason JOB_EXPIRED), #41 × 2; SHORTLISTED unchanged |
| T-BC13-A14 | A13 | same #26 delivered again (new handler run) | no further changes or events |
| T-BC13-A15 | 2 applications of seeker S | #8 `AccountDeletionRequested(S)` | both anonymised; snapshots deleted; exactly one `SeekerDataPurged(S, APP, now)` (BC-04 record) published by the subscriber; second delivery (new `eventId`) → one more ack, no data change |
| T-BC13-A16 | seeker S with 3 applications in 2 statuses | `ListMyApplications` | 3 items with jobTitle, employerName, submittedAt, status |
| T-BC13-A17 | employer E with jobs J1, J2; one purged application on J1 | `ListEmployerApplications(jobPostingId=J1)` / `(null)` | only J1 / all E's applications; none of other employers; purged excluded |
| T-BC13-A18 | `ApplicationReader.findById` | query | summary with IDs and status; no personal data |
| T-BC13-A19 | A01 done | `OpenApplication` by member | detail has `profileSnapshotJson` and `resumeUrl` (signed, 5 min) for D; no name / email / mobile field anywhere in the DTO (G-XQ-33) |
| T-BC13-A20 | profile with `currentResumeDocumentId = null` | `ApplyToJob`, then `OpenApplication` | application created; `resumeUrl = null` |
| T-BC13-A21 | A01 done; fake `DocumentStore` returns `DOCUMENT_LANGUAGE_DOCUMENT_NOT_FOUND` for D (CV deleted later) | `OpenApplication` | 200 detail with snapshot JSON and `resumeUrl = null` (BC13-Q02) |
| T-BC13-A22 | purged VIEWED application on job J | #28 `JobSuspended(J)` + worker | application CLOSED; #41 carries `jobSeekerId = null`, `jobPostingId`, `employerId` |
| T-BC13-A23 | seeker S with 2 applications (SUBMITTED on J1, VIEWED on J2) | #9 for S; then `ListEmployerApplications`, `OpenApplication`, `ChangeApplicationStatus(SHORTLISTED)` by a member; then #48 for S; list again | while deactivated: lists exclude both, open and status change → `_NOT_FOUND`, no #41; after #48: both visible, status change allowed (Q-SAGA-04; T-SAGA-AccountDeactivationCascade-08) |
| T-BC13-A24 | S hidden (#9 at t2) | #48 with `occurredAt = t1 < t2` (late redelivery); #9 redelivered | still hidden (`changed_at` guard); redelivery → no change |
| T-BC13-A25 | S hidden; job J1 suspended (#28) | worker | S's SUBMITTED application on J1 is CLOSED (system closure unaffected); #41 published; S can still read it via `GetMyApplication` |
| T-BC13-A26 | tombstone for S | `ApplyToJob` by S | `_NOT_FOUND`; no application row, no snapshot, no #40 (INV-17; T-SAGA-AccountDeletion-23) |
| T-BC13-A27 | S already purged (tombstone) or never known; then late #9 for S | #8 with a **new** `eventId`; then #9 | `Success`; exactly one #46(APP); no other change; #9 → no `applicant_visibility` row (R-SAGA-2, INV-17; T-SAGA-AccountDeletion-17) |

### §13.3 Integration (Testcontainers PostgreSQL) — `T-BC13-I##`

| ID | Scenario | Expected |
|---|---|---|
| T-BC13-I01 | Flyway migrates `application_tracking` from empty | tables + `outbox`/`inbox` exist; R24 passes |
| T-BC13-I02 | Repository round trip of `Application` with 4 history entries + snapshot | equal after reload; `version` incremented |
| T-BC13-I03 | `ApplyToJob` success | `application` row + one `outbox` row `JobApplied` in the same transaction |
| T-BC13-I04 | `ApplyToJob` failing in handler after save (forced) | no `application` row, no `outbox` row |
| T-BC13-I05 | Two concurrent `ApplyToJob` (same seeker/job) | exactly one row; the other returns 409 `_ALREADY_APPLIED` (unique key mapped) |
| T-BC13-I06 | Same `JobExpired` envelope delivered twice to inbox | one `pending_job_closure`, one closure per application |
| T-BC13-I07 | REST: POST apply 201 + Location; duplicate 409; partner 200 redirect; no auth 401; employer role 403; problem+json `code` | as listed |
| T-BC13-I08 | REST: employer PUT status 204 / 409 / other employer 404 | as listed |
| T-BC13-I09 | Throughput: 120 `ApplyToJob` commands (distinct seekers) within 60 s on the `it` profile | all succeed; 120 outbox rows; all `PUBLISHED` within 60 s (NFR-08 smoke, FND-Q11) |
| T-BC13-I10 | Subscriber registry of the module | handlers exist for #8, #9, #26, #28, #48 only (#9/#48 since Q-SAGA-04); none for #27 (G-XQ-42); the outbox row for #46 has `event_type = SeekerDataPurged`, `aggregate_type = JobSeeker` and payload `context = "APP"` |
| T-BC13-I12 | `ListEmployerApplications` on 1,000 applications of 50 employers with 10 hidden applicants | hidden applicants excluded; query plan uses `ix_application_employer` and `ix_applicant_hidden`; one `applicant_visibility` row written per #9/#48 (no `application` row updated) |
| T-BC13-I11 | #8 for seeker S with 2 applications (one with history by an employer member) | `application.job_seeker_id`, `resume_document_id`, `snapshot_id` null; `profile_snapshot` rows gone; APPLICANT `actor_user_account_id` null; status, times, job, employer unchanged; one #46 outbox row, same transaction as the purge |

---

## §14 Acceptance

### §14.1 Worked slice — `ApplyToJob` end to end

1. **Endpoint.** `POST /api/v1/job-seekers/me/applications` `{ "jobPostingId": "…" }` → `ApplicationController.apply(ApplyRequest)` (`@PreAuthorize("hasRole('JOB_SEEKER')")`) → `commandBus.send(new ApplyToJob(JobPostingId.of(req.jobPostingId()), currentUser.actor()))` (kernel `CurrentUser`).
2. **Handler** `ApplyToJobHandler.handle(cmd)` (transaction opened by the bus):
   1. `seeker = JobSeekerId.forUserAccount(cmd.actor().userAccountId())`.
   2. `jobs.findJob(jobPostingId)` → empty → `notFound(_JOB_NOT_FOUND)`.
   3. `ApplicationEligibilityPolicy.evaluate(job)` → `RedirectToPartner(b)` → `Result.success(new RedirectToPartner(b))` (no write); `NotOpen` → `invalidState(_JOB_NOT_OPEN)`.
   4. `applications.existsBySeekerAndJob(seeker, job.id())` → `conflict(_ALREADY_APPLIED)`.
   5. `profiles.snapshot(seeker)` (BC-04 `findConfirmedProfile`, read-only join, K-47) → failure passes through; `accountStatus ≠ ACTIVE` → `_SEEKER_NOT_ACTIVE`; `resumeDocumentId` = `currentResumeDocumentId`.
   6. `employerNames.findName(job.employerId())` (optional).
   7. `ApplicationFactory.create(ApplicationId.newId(ids), seeker, cmd.actor().userAccountId(), job, profile, snapshotId, clock.instant())`.
3. **Aggregate.** `Application.submit(...)` → SUBMITTED, history #1, raises `ApplicationSubmitted`.
4. **Repository.** `snapshots.insert(snapshotId, applicationId, profileJson, revision, now)`; `applications.save(application)` (unique key violation → mapped to `_ALREADY_APPLIED`).
5. **Outbox.** Handler maps `ApplicationSubmitted` → `events.publish(new JobApplied(applicationId, seeker, jobPostingId, employerId))`; `OutboxEventPublisher` appends to `application_tracking.outbox` in the same transaction; returns `Result.success(new Submitted(applicationId))`.
6. **Response.** `201 Created`, `Location`, body `{ "outcome": "SUBMITTED", "applicationId": "…" }`. The relay later delivers #40 to the ACT, MR and NTF inboxes.

### §14.2 Acceptance criteria

| AC | Testable statement | Tests | Trace |
|---|---|---|---|
| AC-BC13-01 | Applying to an ACTIVE employer-sourced job creates a SUBMITTED application holding a snapshot of the confirmed profile and the current CV reference (`currentResumeDocumentId`); later profile edits do not change the snapshot. | T-BC13-A01, A07, A20, U01 | US-82 AC1; XR-15 |
| AC-BC13-02 | A second application by the same seeker to the same job is rejected with 409 `APPLICATION_TRACKING_ALREADY_APPLIED`, also under concurrency. | T-BC13-A02, I05 | US-82 AC2 |
| AC-BC13-03 | A successful application publishes exactly one `JobApplied` (#40) carrying applicationId, jobSeekerId, jobPostingId and employerId (v1), which BC-15 uses to confirm to the seeker and alert the employer. | T-BC13-A01, I03 | US-82 AC3; G-XQ-08 |
| AC-BC13-04 | Applying to a partner-sourced job returns `REDIRECT_TO_PARTNER` with the job's backlink and creates no application. | T-BC13-A03, U14, I07 | US-82 AC4 |
| AC-BC13-05 | Every application and status change is written to the outbox in the same transaction; 120 applications in 60 s all succeed and are published. | T-BC13-I03, I04, I09 | US-82 AC5; NFR-08 |
| AC-BC13-06 | A seeker can list their applications with job title, employer name, submission date and current status, and see the status history of one application. | T-BC13-A16 | US-83 AC1 |
| AC-BC13-07 | Every status change (employer move, withdrawal, system closure) publishes `ApplicationStatusChanged` (#41) with old/new status, jobSeekerId, jobPostingId and employerId, so BC-15 can notify the seeker and BC-10 can log it. | T-BC13-A08, A10, A11, A12, A13, A22 | US-83 AC2; G-XQ-08 |
| AC-BC13-08 | A member of the owning employer sees all applications for one job or all of the employer's jobs, and never another employer's applications or purged ones. | T-BC13-A17, A09 | US-84 AC1 |
| AC-BC13-09 | A member of the owning employer can move an application SUBMITTED→VIEWED→SHORTLISTED→HIRED and to REJECTED from any non-terminal employer stage; other transitions return 409 `APPLICATION_TRACKING_INVALID_TRANSITION`; terminal states are final. | T-BC13-U02, U07, U08, A10, A11, I08 | US-84 AC2 |
| AC-BC13-10 | Marking an application HIRED publishes `CandidateHired` (#42) with applicationId, jobSeekerId, jobPostingId and hiredAt. | T-BC13-U06, A10 | US-84 AC3 |
| AC-BC13-11 | Only the applicant can withdraw, from SUBMITTED or VIEWED only. | T-BC13-U09, U10, U11, A12 | TD §14.1 inv. 3 |
| AC-BC13-12 | On `JobExpired` or `JobSuspended` (which also precedes admin removal), SUBMITTED and VIEWED applications of the job become CLOSED (once, even on redelivery); `JobArchived` is not consumed. | T-BC13-A13, A14, A22, I06, I10 | TD §14; G-XQ-42 |
| AC-BC13-13 | On `AccountDeletionRequested`, all of the seeker's applications lose the seeker reference, snapshot, CV reference and applicant actor IDs, and `SeekerDataPurged(APP)` (BC-04 record) is published on every delivery. | T-BC13-A15, U13, U16, I10, I11 | TD §16.1; NFR-33, NFR-37; G-XQ-01 |
| AC-BC13-14 | The employer's application detail shows the confirmed profile snapshot and a 5-minute CV link only (no name, email or mobile); a deleted CV gives `resumeUrl = null`. | T-BC13-A19, A20, A21 | US-82 AC1; US-84 AC1; G-XQ-33 (MoL/PEF to confirm) |
| AC-BC13-15 | Purged applications keep status, times, job and employer for statistics but are hidden from employers (excluded from lists; open/status change → 404). | T-BC13-U16, U17, A17, I11 | G-XQ-17 (MoL/PEF to confirm) |
| AC-BC13-16 | After `JobSeekerDeactivated` (#9) the seeker's applications disappear from every employer list and employer open/status change returns 404; after `JobSeekerReactivated` (#48) they are visible and changeable again. The applications themselves, system closures and the seeker's own view are unaffected. | T-BC13-A23, A24, A25, I12 | US-16 AC2, Q-SAGA-04 |
| AC-BC13-17 | After a seeker's purge, `ApplyToJob` by that seeker returns 404 and stores nothing; late #9/#48 change nothing; a repeated #8 is still acknowledged. | T-BC13-A26, A27 | US-16 AC3, NFR-37, Saga Catalog §2.5 |

---

## Appendix A — Open questions

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC13-Q01 | The snapshot needs the seeker's current CV `DocumentId`; BC-04 `ConfirmedSeekerProfile` does not expose it. | DEFAULTABLE (G2) | BC-04 adds `currentResumeDocumentId` (nullable) to `ConfirmedSeekerProfile` (additive) | `SeekerProfileSnapshotPort`, BC-04 §9.3, US-82 AC1 | **Resolution: G-XQ-10 / XR-15** — BC-04 added `DocumentId currentResumeDocumentId`; §9.2 maps it. Closed. |
| BC13-Q02 | If the seeker replaces or deletes the CV, the snapshot's CV link may break. What happens to applications on purge (delete vs anonymise)? | DEFAULTABLE (G2) | CV link may become unavailable (`resumeUrl = null`); purge anonymises and hides purged applications from employers | INV-BC13-04, INV-BC13-11, BC-04, BC-03 | **Resolution: G-XQ-17** (purge part) — anonymise, keep type/status/time, hide from employers; accepted default, **MoL/PEF to confirm**. CV-link part accepted in §G.4. |
| BC13-Q03 | #40 has no `employerId`, #41 has neither `jobSeekerId` nor `employerId`, but NTF must alert the employer / inform the seeker. | DEFAULTABLE (G2) | Add the ID fields | §8.1, BC-15, BC-10 | **Resolution: G-XQ-08** — version 1 fields, now in the Event Map; BC-10 and BC-15 rely on them. Closed. |
| BC13-Q04 | On HIRED, publish #41 and #42 or only #42? | DEFAULTABLE (G2) | Both, #41 then #42 | §8.1 | **Resolution: §G.4 (accepted default).** Closed. |
| BC13-Q05 | Partner job that is not ACTIVE: redirect or "not open"? | DEFAULTABLE | `JOB_NOT_OPEN` | `ApplicationEligibilityPolicy` | **Resolution: §G.4 (accepted default).** Closed. |
| BC13-Q06 | Admin removal emits #27, which APP does not consume. Should removed jobs close open applications? | DEFAULTABLE (G2) | Follow the Event Map | §8.2, BC-07, BC-14 | **Resolution: G-XQ-42 / XR-27** — BO removes by suspend (#28) then remove, so #28 closes open applications; no #27 subscription. Closed. |
| BC13-Q07 | TD diagram does not allow `SHORTLISTED → CLOSED` or `SHORTLISTED → WITHDRAWN`. | DEFAULTABLE | Follow the diagram exactly | §5.2 | **Resolution: §G.4 (accepted default).** Closed. |
| BC13-Q08 | Must the seeker's account be ACTIVE to apply? | DEFAULTABLE | Yes: `_SEEKER_NOT_ACTIVE` | `ApplyToJob` | **Resolution: §G.4 (accepted default).** Closed. |
| BC13-Q09 | What profile data does the employer receive (name, contact)? | DEFAULTABLE (G2) | Snapshot = confirmed profile + CV link only | INV-BC13-04, INV-BC13-14, BC-04 | **Resolution: G-XQ-33** — confirmed profile + CV link only; contact disclosure decided with MoL/PEF; accepted default, **MoL/PEF to confirm**. |
| BC13-Q10 | US-82 AC4 "unless MoL/PEF decide otherwise": confirm redirect for partner jobs. | DEFAULTABLE | Redirect (FR-30) | INV-BC13-03 | **Resolution: §G.4 (accepted default).** Closed. |

No BLOCKING question remains. Still awaiting legal confirmation (non-blocking): G-XQ-17, G-XQ-33.

---

## Appendix B — Traceability

| Story AC | Package AC | Notes |
|---|---|---|
| US-82 AC1 | AC-BC13-01, AC-BC13-14 | CV link via `currentResumeDocumentId` (XR-15); employer view per G-XQ-33 (MoL/PEF to confirm) |
| US-82 AC2 | AC-BC13-02 | |
| US-82 AC3 | AC-BC13-03 | delivery of confirmation/alert is BC-15 (AC-BC15-01) |
| US-82 AC4 | AC-BC13-04 | BC13-Q10 resolved |
| US-82 AC5 | AC-BC13-05 | throughput smoke only (FND-Q11) |
| US-83 AC1 | AC-BC13-06 | |
| US-83 AC2 | AC-BC13-07 | delivery is BC-15 |
| US-84 AC1 | AC-BC13-08, AC-BC13-14 | |
| US-84 AC2 | AC-BC13-09 | |
| US-84 AC3 | AC-BC13-10 | |
| TD §14 / §16.1 (no story) | AC-BC13-11, AC-BC13-12, AC-BC13-13, AC-BC13-15, AC-BC13-17 | purge policy G-XQ-17; purge guard (Saga §2.5) |
| US-16 AC2 (BC-04 story: "hidden from all employer views") | AC-BC13-16 | Q-SAGA-04 |

---

## Appendix C: Revision notes for the orchestrator

| ID | Note | Owner to act |
|---|---|---|
| C-1 | BC-04 now exposes an employer-facing candidate profile over REST (`/candidate-profiles/{id}`, PUBLIC + ACTIVE, `fieldVisibility` may include `NAME`, `EMAIL`, `MOBILE`). If the front-end joins it into the employer's application view using `jobSeekerId`, employers would see more than G-XQ-33 allows for applications ("confirmed profile + CV link only"). BC-13 does not expose name/contact; the front-end must not combine the two, or MoL/PEF must widen G-XQ-33 for applicants. | Orchestrator / front-end workstream / MoL-PEF (with the G-XQ-33 confirmation) |
| C-2 | Closing a purged application publishes #41 with `jobSeekerId = null` (INV-BC13-15). BC-10 and BC-15 must accept a null `jobSeekerId` on #41 (BC-15: skip the seeker notification; BC-10: no seeker activity). | BC-10, BC-15 (this revision handles BC-15). **Closed for BC-10 by CX-09 (G2).** |
| C-3 | (G2) Event Map #9 and #48 subscriber lists must add APP (Q-SAGA-04) at the post-G2 EM sync; Foundations §2.3 BC-13 row updated in this errata. | Orchestrator (EM) |
| C-4 | (G2) The Saga Catalog §8.2/§11 suggested `application.applicant_hidden boolean`; this package uses one `applicant_visibility` row per seeker instead, so #9/#48 write one row and need no multi-aggregate exception. Behaviour and tests (DC-08) are unchanged. | FYI architect / planner |
