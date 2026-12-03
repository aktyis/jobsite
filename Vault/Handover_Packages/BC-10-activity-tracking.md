# BC-10 Activity & Behavior Tracking — Handover Package

| Field | Value |
|---|---|
| BC | BC-10 |
| Folder | `activity-tracking` |
| Java package | `org.jobsite.activitytracking.{domain,application,infrastructure,api,contracts}` |
| Type | Supporting |
| Wave | 4 |
| Tactical Design § | §12 (plus §2, §3, §16.1, §17, §18, §20 Q9) |
| Stories | US-80, US-81; US-61 **deferred** (G-EV-07) |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |

**Revision log (2026-12-03, G2 errata)**
- CX-11: the module-local actor enum is renamed **`ActivityActorType`** (`SEEKER, EMPLOYER, GUEST, SYSTEM`), because `ActorType` is a simple name reserved by R25 for the kernel type (§2, §5.1, Appendix C-5).
- CX-09: on #41 `ApplicationStatusChanged` with `jobSeekerId == null` (application purged, BC-13 INV-BC13-15) BC-10 records **no seeker activity and no signal**; the employer activity is recorded without a subject seeker (§5.4, §8.2, new AC-BC10-16, test T-BC10-A16).
- CX-08: #29 `JobSearched.criteria` is now BC-12's flat `SearchCriteriaPayload` (codes as strings, `locations[]{governorate, locality}`, `salaryMin/Max/Currency`, `experienceMin/MaxYears`); BC-10 stores only the normalised keywords and the filter codes, as before (§5.4, §8.2).
- CX-01: #45 `accountType` is read with `AccountType` from `org.jobsite.identityaccess.contracts.events` (§8.2).
- Saga Catalog (G2): no new slice; T-SAGA-AccountDeletion-16 is carried by T-BC10-A07 (§13.2). The `purged_seeker` tombstone pattern here (INV-BC10-03, BC10-Q08) is the model for the CVA/MR/JD/APP purge guard (Saga §2.5).


**Revision log (2026-11-30)**
- The events package is renamed `contracts.event` → `contracts.events` (XR-22). #37 uses kernel typed IDs (XR-23, G-XQ-44).
- The local `SeekerDataPurged` record is **deleted**. BC-10 publishes the BC-04 record `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged` with `PurgeContext.ACT` (XR-01, G-XQ-01).
- #37 `aggregateId()` = `jobSeekerId`, so ordering is per seeker (XR-40). `weight` stays `double`; `occurredAt` is a version 1 field (G-XQ-08).
- New consumed events: #52 `CandidateSearchPerformed` → employer activity `CANDIDATE_SEARCHED`, no signal, outside the purge scope (G-EV-05, XR-10). #48 `JobSeekerReactivated` → `SEEKER_REACTIVATED` (G-EV-01).
- #37 triggers corrected: #17, #29–#31, #40, #41 (`SHORTLISTED`), #42. #14 is logged only (G-XQ-07, BC10-Q02).
- #41 now carries `jobSeekerId`, `jobPostingId`, `employerId` (G-XQ-08), so the `ApplicationRef` projection and table are **dropped**.
- Adapted to #34 `organizationName` (not stored) and #43 `userAccountId` (XR-25, XR-49).
- `ActorType.SYSTEM` added in ACT. `searcherId`/`viewerId` are treated as SEEKER. Guests are identified by the `guestSessionId` that JD takes from the `X-Guest-Session-Id` header. JD always emits; ACT applies consent (G-XQ-32).
- Retention: 365 days for all non-business activity (`jobsite.retention.activity-days`); search keywords are normalised to ≤ 100 chars (G-XQ-16). Configuration stays in application properties, with no #39 (G-XQ-15).
- Seeker purge: delete non-business records, anonymise business records (G-XQ-17; MoL/PEF to confirm).
- US-61 is deferred until MoL confirms (G-EV-07). The unfinished #14 cell in §5.4 is fixed.
- `PurgeRunReader` is kept; BC-14 adds it to `ActivityReportPort` (XR-44).
- Appendix A: resolutions added. Appendix B: new ACs traced. Appendix C added.

Sources: `Vault/Design/Tactical-Design-Phase1.md` §12, §16.1; `Vault/Stories/Event-Map-Phase1.md` (re-synced 2026-11-30) §2 (#37, #46, #47, #48, #52 and all subscribed events), §3 (Activity Tracking row), §4.5, §5, §7.6–7.7; `Vault/Stories/Bounded-Contexts-Phase1.csv` row "Activity Tracking"; `build/questions.md` §F (Q-GAP-02, Q-GAP-08, Q-DOM-09), §G, §H; `build/reviews/P0b.cross-read.arch.md`.

---

## §1 Purpose and scope

**Purpose.** This module records seeker, employer, guest and system activity from other modules' integration events (append-only). It turns qualifying activity into behavior signals for Matching (`BehaviorSignalRecorded` #37), **only for seekers who opted in**. It enforces the retention policy (FR-118). On account deletion it purges a seeker's activity and acknowledges with `SeekerDataPurged(context=ACT)` (#46). It only **consumes** events and calls no other module synchronously (wave 4 rationale).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `TrackActivity` for every event in the Event Map §3 Activity Tracking row, incl. #48 and #52 | Behavior-based ranking / collaborative filtering (BC-11) |
| `SignalWeightingPolicy`, `ConsentPolicy` (projection from #47, default off), `RetentionPolicy` | Phase 2 Employment Statistics (FR-120–127); this module only keeps business events for it |
| Publish `BehaviorSignalRecorded` (#37) | Admin report UI (BC-14, FR-46) |
| Scheduled `PurgeExpiredActivity` + purge-run log (US-81 AC3) | Recording employer **profile views** (no source event in Phase 1, G-EV-05) |
| Purge on `AccountDeletionRequested` (#8) → `SeekerDataPurged(ACT)` (#46) | **FR-119 live login dashboard (US-61): deferred** until MoL confirms (G-EV-07); ACT is not involved even then |
| Employer candidate-search activity from `CandidateSearchPerformed` (#52) | Reading settings from `SystemSettingChanged` (#39); Phase 1 uses application properties (G-XQ-15) |
| Read API for BC-14 reports (counts, top searches, purge runs) | |

---

## §2 Ubiquitous language

| Term | Meaning in this module |
|---|---|
| **Activity Record** | Immutable entry: who (actor), did what (activity type), to what (target), about which seeker (subject), when, from which source event. |
| **Actor** | Module-local `ActivityActorType` (in `activitytracking.domain.model`; renamed from `ActorType` because R25 reserves the kernel name, CX-11): `SEEKER` (jobSeekerId), `EMPLOYER` (employerId), `GUEST` (guestSessionId), `SYSTEM` (platform, partner import or admin-triggered facts; no actor ID) (G-XQ-32). |
| **Guest Session** | A random UUID that the front-end sends as `X-Guest-Session-Id`; JD copies it into #29/#30 as `guestSessionId` (G-XQ-32). Not personal data. |
| **Subject Seeker** | The job seeker a record is **about** when the actor is someone else (e.g. an employer's talent pool action). Used for purge. |
| **Activity Type** | One value per consumed event (e.g. `JOB_VIEWED`). |
| **Behavior Signal** | A weighted fact about one Job Seeker's interest, sent to Matching: `VIEWED`, `SAVED`, `SEARCHED`, `APPLIED`, `DISMISSED`, `SHORTLISTED`, `ADDED_TO_POOL`, `HIRED`. |
| **Signal Weight** | Number from `SignalWeightingPolicy` (viewed < saved < applied < hired). |
| **Behavior Consent** | The seeker's opt-in for behavior-based matching. Owned by BC-04 and mirrored here from #47. Absent = not given. |
| **Retention Period** | How long records of one activity type are kept (FR-118). Default 365 days (G-XQ-16). |
| **Business Event** | `JobPublished`, `MatchGenerated`, `JobApplied`, `CandidateHired`: kept for Phase 2 statistics and excluded from the retention purge (Event Map §7.7). |
| **Purge Run** | One execution of the retention purge, logged with date and counts (US-81 AC3). |
| **Seeker Purge** | Removal (non-business records) or anonymisation (business records) of one seeker's records after `AccountDeletionRequested` (G-XQ-17). |

*Candidate* appears only as a role inside source events (`CandidateAddedToTalentPool`, `CandidateHired`, `CandidateSearchPerformed`). Here the person is always referenced by `jobSeekerId`. No "vector" wording.

---

## §3 Context relationships

| Other context | Direction | Pattern | What flows |
|---|---|---|---|
| BC-04 JSP | ACT downstream; also uses BC-04's published contract for its ack | **Conformist** to published events and to the shared `SeekerDataPurged` record | #1, #2, #8, #47, #48 in; #46 (BC-04 record, `PurgeContext.ACT`) out to the JSP AccountDeletion process manager |
| BC-05 EMP | ACT downstream | Conformist | #19 in |
| BC-07 JP | ACT downstream | Conformist | #22 in |
| BC-12 JD | ACT downstream | Conformist | #29, #30, #31, #32 in |
| BC-11 MR | ACT downstream (events in) **and upstream** (signals out) | Conformist in; **OHS / Published Language** out (#37) | #14, #15, #17, #52 in; #37 out |
| BC-08 PI | ACT downstream | Conformist | #34 in |
| BC-13 APP | ACT downstream | Conformist | #40, #41, #42 in |
| BC-01 IAM | ACT downstream | Conformist | #43, #45 in |
| BC-14 BO | ACT upstream | **OHS** (`ActivityReportReader`, `PurgeRunReader`) | Sync reads for FR-46 reports and compliance evidence (BC-14 `ActivityReportPort`, XR-44) |

---

## §4 Stories covered

| Story | Summary | Notes |
|---|---|---|
| US-80 | Track job seeker and employer activity | AC2 candidate searches now come from #52 (G-EV-05). AC1 "profile views": no source event in Phase 1 (G-EV-05) |
| US-81 | Apply data retention to activity logs | 365 days (G-XQ-16); purge-run log (BC10-Q05) |
| US-61 | Live login dashboard | **Deferred (G-EV-07)**: out of Phase 1 until MoL confirms. If confirmed, BC-01 exposes `SessionReader` to BC-14; ACT is not involved. Not designed here. |

---

## §5 Aggregates

TD §12 models activity as an append-only entity store, not a rich aggregate. "Aggregate" here means the unit saved per transaction.

### 5.1 `ActivityRecord` (append-only entity, root of its own write) — `domain/model`

| Element | Java type | Notes |
|---|---|---|
| `id` | `ActivityId(UUID value)` | |
| `actorType` | `ActivityActorType` enum `SEEKER, EMPLOYER, GUEST, SYSTEM` (module-local; CX-11) | `SYSTEM` added (G-XQ-32) |
| `actorId` | `UUID` nullable | jobSeekerId / employerId / userAccountId (for #43, #45); null for `GUEST`/`SYSTEM`, for an unknown employer, or after anonymisation |
| `guestSessionId` | `String` nullable | only for `GUEST` (from `X-Guest-Session-Id` via JD) |
| `subjectSeekerId` | `UUID` nullable | the job seeker the record is about when the actor is not the seeker (#14, #17, #41, #42, admin-triggered #48) |
| `activityType` | `ActivityType` enum (see 5.4) | |
| `target` | `TargetRef(TargetType type, String id)` nullable | `TargetType {JOB_POSTING, JOB_SEEKER, EMPLOYER, SAVED_SEARCH, APPLICATION, SHORTLIST, PARTNER, ONBOARDING_LEVEL, USER_ACCOUNT}` |
| `details` | `Map<String, String>` (immutable) | Only minimal non-personal attributes: `level` (#2), `newStatus` (#41), `resultCount` + normalised keywords ≤ 100 chars + filter codes (#29), `byAdmin` (#48), `resultCount` + `skillCodes` (#52) (G-XQ-16) |
| `occurredAt` | `Instant` | from the source envelope `occurredAt` |
| `sourceEventId` | `UUID` | the source envelope `eventId` |
| `recordedAt` | `Instant` | |
| `anonymized` | `boolean` | true after the seeker purge of a business record |

Factory: `ActivityRecord.from(SourceActivity src, Clock clock)`. There are no setters. Only `anonymize()` returns a new instance with `actorId=null` (if the actor was the seeker), `subjectSeekerId=null`, seeker target removed and `anonymized=true`. Only the seeker purge uses it (the documented INV-BC10-01 exception).

### 5.2 `BehaviorSignal` (VO) — `domain/model`

`BehaviorSignal(JobSeekerId jobSeekerId, SignalType signalType, JobPostingId jobPostingId /*nullable*/, double weight, Instant occurredAt, UUID sourceEventId)`; `SignalType {VIEWED, SAVED, SEARCHED, APPLIED, DISMISSED, SHORTLISTED, ADDED_TO_POOL, HIRED}`. Validation: `weight` finite; `jobSeekerId` non-null.

### 5.3 Local projections (read models owned here) — `application/query` + `infrastructure/persistence`

| Projection | Java record | Source | Purpose |
|---|---|---|---|
| `SeekerConsent` | `SeekerConsent(JobSeekerId jobSeekerId, boolean consentGiven, Instant changedAt)` | #47 | `ConsentPolicy`; absent row = no consent |
| `PurgedSeeker` | `PurgedSeeker(JobSeekerId jobSeekerId, Instant purgedAt)` | #8 | drop late-arriving seeker activity after the purge (BC10-Q08) |

The former `ApplicationRef` projection is removed: #41 now carries `jobSeekerId`, `jobPostingId` and `employerId` (G-XQ-08).

### 5.4 Event → activity mapping (the `ActivityMapping` table, `domain/policy`)

| Source event (#) | `activityType` | actor | target | `subjectSeekerId` | Signal candidate (`SignalType`, seeker, job) |
|---|---|---|---|---|---|
| `JobSeekerRegistered` (#1) | `SEEKER_REGISTERED` | SEEKER `jobSeekerId` | — | — | — |
| `OnboardingLevelCompleted` (#2) | `ONBOARDING_LEVEL_COMPLETED` | SEEKER `jobSeekerId` | `ONBOARDING_LEVEL` `level` | — | — |
| `JobSeekerReactivated` (#48) | `SEEKER_REACTIVATED` | SEEKER `jobSeekerId` if `byAdmin=false`; SYSTEM if `byAdmin=true` | — | `jobSeekerId` if `byAdmin=true` | — |
| `EmployerRegistered` (#19) | `EMPLOYER_REGISTERED` | EMPLOYER `employerId` | — | — | — |
| `JobPublished` (#22) | `JOB_PUBLISHED` (business) | EMPLOYER `employerId`, or SYSTEM if partner (`employerId` null) | `JOB_POSTING` `jobPostingId` | — | — |
| `JobSearched` (#29) | `JOB_SEARCHED` | SEEKER `searcherId` (G-XQ-32), else GUEST `guestSessionId` | — | — | `SEARCHED`, `searcherId`, null (seekers only). From the flat `SearchCriteriaPayload` (CX-08) only `keywords` (normalised) and the filter codes are kept in `details` |
| `JobViewed` (#30) | `JOB_VIEWED` | SEEKER `viewerId` (G-XQ-32), else GUEST | `JOB_POSTING` | — | `VIEWED`, `viewerId`, `jobPostingId` (seekers only) |
| `JobSaved` (#31) | `JOB_SAVED` | SEEKER `jobSeekerId` | `JOB_POSTING` | — | `SAVED`, `jobSeekerId`, `jobPostingId` |
| `SearchSaved` (#32) | `SEARCH_SAVED` | SEEKER `jobSeekerId` | `SAVED_SEARCH` `savedSearchId` | — | — |
| `MatchGenerated` (#14) | `MATCH_GENERATED` (business) | SYSTEM (`actorId` null) | `JOB_POSTING` `jobPostingId` | `jobSeekerId` | — (logged only, G-XQ-07) |
| `ShortlistGenerated` (#15) | `SHORTLIST_GENERATED` | EMPLOYER `employerId` | `JOB_POSTING` `jobPostingId` | — | — |
| `CandidateAddedToTalentPool` (#17) | `CANDIDATE_ADDED_TO_TALENT_POOL` | EMPLOYER `employerId` | `JOB_SEEKER` `jobSeekerId` | `jobSeekerId` | `ADDED_TO_POOL`, `jobSeekerId`, null |
| `CandidateSearchPerformed` (#52) | `CANDIDATE_SEARCHED` | EMPLOYER `employerId` | `JOB_POSTING` `jobPostingId` if present, else — | — | — (no signal; no seeker data, outside the purge scope, G-EV-05) |
| `PartnerOnboarded` (#34) | `PARTNER_ONBOARDED` | SYSTEM | `PARTNER` `partnerId` | — | — (`organizationName` is not stored, XR-25) |
| `JobApplied` (#40) | `JOB_APPLIED` (business) | SEEKER `jobSeekerId` | `JOB_POSTING` `jobPostingId` | — | `APPLIED`, `jobSeekerId`, `jobPostingId` |
| `ApplicationStatusChanged` (#41) | `APPLICATION_STATUS_CHANGED` | EMPLOYER `employerId` | `APPLICATION` `applicationId` | `jobSeekerId`; **null** when the payload's `jobSeekerId` is null (purged application, CX-09) | `SHORTLISTED`, `jobSeekerId`, `jobPostingId`, only if `newStatus = SHORTLISTED` **and** `jobSeekerId != null` |
| `CandidateHired` (#42) | `CANDIDATE_HIRED` (business) | EMPLOYER (not in payload; `actorId` null) | `JOB_POSTING` `jobPostingId` | `jobSeekerId` | `HIRED`, `jobSeekerId`, `jobPostingId` |
| `AccountLocked` (#43) | `ACCOUNT_LOCKED` | `actorId = userAccountId`; `actorType` from the local `USER_ACCOUNT_ACTIVATED` record's `accountType`, else SEEKER | `USER_ACCOUNT` `userAccountId` | — | — |
| `UserAccountActivated` (#45) | `USER_ACCOUNT_ACTIVATED` | SEEKER or EMPLOYER from `accountType`, `actorId = userAccountId` | `USER_ACCOUNT` `userAccountId` | — | — |

**Purge matching.** A seeker purge matches on `actorId = jobSeekerId` **or** `subjectSeekerId = jobSeekerId`. Because `JobSeekerId.value = UserAccountId.value` (G-XQ-12), the seeker's #43/#45 records are matched through `actorId` too.

**Signals.** Signals come only from #17, #29, #30, #31, #40, #41 (`SHORTLISTED`) and #42, and only for a seeker actor or subject with consent (INV-02). `DISMISSED` has no source event in Phase 1 and is never produced. #14, #48 and #52 never produce signals.

---

## §6 Invariants

| ID | Rule | Enforced by | Trace |
|---|---|---|---|
| INV-BC10-01 | Activity records are immutable. Only exception: the seeker-purge anonymisation of business records (`anonymize()`), never an edit of type, target or time. | `ActivityRecord` (no setters); the repository has no update except `anonymizeForSeeker` | TD §12 inv 1 |
| INV-BC10-02 | A behavior signal is emitted only if `ConsentPolicy.allows(jobSeekerId)` is true; an absent consent row = false. JD always emits; consent is applied here (G-XQ-32). | `TrackActivityHandler` via `ConsentPolicy` | TD §12 inv 2, NFR-39–40, Q-GAP-08 |
| INV-BC10-03 | On `AccountDeletionRequested` (#8), all non-business records of the seeker (as actor or subject) are deleted, and business records are anonymised. The consent row is deleted. A `PurgedSeeker` tombstone is written. Then BC-04's `SeekerDataPurged(jobSeekerId, PurgeContext.ACT, purgedAt)` (#46) is appended in the same transaction. | `AccountDeletionRequestedSubscriber` + `PurgeSeekerActivityHandler` | TD §12 inv 3, US-16 AC3, TD §16.1, G-XQ-01, G-XQ-17 |
| INV-BC10-04 | Records hold IDs, activity type, target and minimal details only: no names (incl. #34 `organizationName`), emails, phones or CV text. Search keywords are normalised (lower-cased, ≤ 100 chars). | `ActivityRecord` factory + `ActivityMapping` | US-80 AC3, NFR-39, G-XQ-16 |
| INV-BC10-05 | One record per source event (idempotent): the same `sourceEventId` never creates two records. | inbox + unique `(source_event_id, occurred_at)` | Event Map §7.2 |
| INV-BC10-06 | Every activity type has a retention period, except business types, which retention never purges. | `RetentionPolicy` (constructor validates completeness) | US-81 AC1, Event Map §7.7 |
| INV-BC10-07 | The retention purge removes only records with `occurredAt < now − retention(type)`. | `PurgeExpiredActivityHandler` | US-81 AC2 |
| INV-BC10-08 | Each purge run is recorded with start/end time and deleted counts per type. | `PurgeRun` | US-81 AC3 |
| INV-BC10-09 | The consent projection applies a #47 only if its `changedAt` is newer than the stored one (out-of-order safe). | `SeekerConsent` projector | NFR-40 |
| INV-BC10-10 | Activity for a purged seeker that arrives after the purge is dropped (no record, no signal). | `PurgedSeeker` check | NFR-37 (BC10-Q08) |
| INV-BC10-11 | **#37 ordering per seeker**: `BehaviorSignalRecorded.aggregateId()` = `jobSeekerId`. | event record | XR-40, Event Map §7.3 |
| INV-BC10-12 | **Employer candidate searches carry no seeker data** and are never touched by a seeker purge; they follow the normal 365-day retention. | `ActivityMapping` (#52), `RetentionPolicy` | G-EV-05 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `ActivityMapping` | Policy (pure) | `Optional<MappedActivity> map(SourceEvent e)`; `MappedActivity(ActivityRecord record, Optional<SignalCandidate> signal)`; `SignalCandidate(JobSeekerId seeker, SignalType type, JobPostingId jobPostingId)` | Table §5.4 |
| `SignalWeightingPolicy` | Policy (VO, config) | `double weightOf(SignalType t)` | Configurable map; defaults `VIEWED 1.0, SEARCHED 0.5, SAVED 3.0, ADDED_TO_POOL 4.0, SHORTLISTED 4.0, APPLIED 5.0, HIRED 8.0, DISMISSED -2.0` (BC10-Q01, accepted). Must satisfy `VIEWED < SAVED < APPLIED < HIRED` (validated at load). Config `jobsite.activity.signal-weights.*` (application properties, G-XQ-15). |
| `ConsentPolicy` | Policy | `boolean allows(JobSeekerId id)` | `SeekerConsentRepository.find(id).map(SeekerConsent::consentGiven).orElse(false)` |
| `RetentionPolicy` | Policy (VO, config) | `Optional<Duration> retentionOf(ActivityType t)`; `boolean isBusiness(ActivityType t)` | Business types → `Optional.empty()`. Other types: `jobsite.retention.activity-days` (default **365**, G-XQ-16, Foundations FND-Q06), with optional per-type overrides `jobsite.activity.retention.<TYPE>` (ISO-8601). |
| `BehaviorSignalFactory` | Factory | `BehaviorSignal create(SignalCandidate c, SignalWeightingPolicy p, Instant occurredAt, UUID sourceEventId)` | |
| `KeywordNormalizer` | Policy (pure) | `String normalize(String raw)` | Trim, lower-case, collapse whitespace, cut at 100 chars (G-XQ-16). Used for #29 keywords. |
| `PurgeRun` | Entity | `PurgeRun(UUID runId, Instant startedAt, Instant finishedAt, Map<ActivityType, Long> deletedCounts, PurgeRunStatus status)` | `PurgeRunStatus {COMPLETED, FAILED}` (BC10-Q05, accepted) |

---

## §8 Events

Envelope TD §2.1, `version = 1`; evolution is additive-only (Q-PROC-01). Own records live in **`org.jobsite.activitytracking.contracts.events`** (XR-22) and use kernel typed IDs (XR-23).

### §8.1 Published

| Event (#) | Trigger command | Payload (Java types) | aggregateType / aggregateId | Partition key |
|---|---|---|---|---|
| `BehaviorSignalRecorded` (#37) | `TrackActivity` when a signal qualifies and consent allows | `BehaviorSignalRecorded(JobSeekerId jobSeekerId, String signalType, JobPostingId jobPostingId /*nullable*/, double weight, Instant occurredAt)` (`occurredAt` of the source: version 1 field, G-XQ-08) | `BehaviorSignal` / **`jobSeekerId`** (XR-40) | `jobSeekerId` |
| `SeekerDataPurged` (#46) | `PurgeSeekerActivity` | **BC-04 record** `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context = PurgeContext.ACT, Instant purgedAt)`. No local copy (G-XQ-01, R16). | `JobSeeker` / `jobSeekerId` (defined by BC-04) | `jobSeekerId` |

`causationId` = source event id. Because of R10, BC-10 constructs `SeekerDataPurged` in `application.subscriber.AccountDeletionRequestedSubscriber`, the only BC-10 package besides `infrastructure` allowed to import BC-04 `contracts.events`.

### §8.2 Consumed

| Event (#) | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|
| #1 `JobSeekerRegistered` | BC-04 | `TrackActivity` | `eventId` (inbox) + unique `source_event_id` |
| #2 `OnboardingLevelCompleted` | BC-04 | `TrackActivity` | same |
| #48 `JobSeekerReactivated` | BC-04 | `TrackActivity` (`SEEKER_REACTIVATED`, `details.byAdmin`) | same |
| #19 `EmployerRegistered` | BC-05 | `TrackActivity` | same |
| #22 `JobPublished` | BC-07 | `TrackActivity` (republish/renew → a new record per event, Q-GAP-04) | same |
| #29 `JobSearched` | BC-12 | `TrackActivity` (+ `SEARCHED` signal for seekers). `criteria` is BC-12's flat `SearchCriteriaPayload` (CX-08); BC-10 reads only `keywords` and the code fields | same |
| #30 `JobViewed` | BC-12 | `TrackActivity` (+ `VIEWED` for seekers) | same |
| #31 `JobSaved` | BC-12 | `TrackActivity` (+ `SAVED`) | same |
| #32 `SearchSaved` | BC-12 | `TrackActivity` | same |
| #14 `MatchGenerated` | BC-11 | `TrackActivity` (logged only) | same |
| #15 `ShortlistGenerated` | BC-11 | `TrackActivity` | same |
| #17 `CandidateAddedToTalentPool` | BC-11 | `TrackActivity` (+ `ADDED_TO_POOL`) | same |
| #52 `CandidateSearchPerformed` | BC-11 | `TrackActivity` (`CANDIDATE_SEARCHED`; payload `EmployerId employerId, UserAccountId searchedBy, JobPostingId jobPostingId /*nullable*/, List<String> skillCodes, int resultCount`; `searchedBy` is not stored, data minimisation) | same |
| #34 `PartnerOnboarded` | BC-08 | `TrackActivity` (payload `PartnerId partnerId, String organizationName`; name not stored) | same |
| #40 `JobApplied` | BC-13 | `TrackActivity` (+ `APPLIED`) | same |
| #41 `ApplicationStatusChanged` | BC-13 | `TrackActivity` (+ `SHORTLISTED` if `newStatus = SHORTLISTED`; seeker and job taken from the payload). **`jobSeekerId == null`** (only after a purge, BC-13 INV-BC13-15): record the employer activity without `subjectSeekerId`, create **no** seeker activity and **no** signal (CX-09) | same |
| #42 `CandidateHired` | BC-13 | `TrackActivity` (+ `HIRED`) | same |
| #43 `AccountLocked` | BC-01 | `TrackActivity` (payload field `userAccountId`, XR-49) | same |
| #45 `UserAccountActivated` | BC-01 | `TrackActivity`; `accountType` is the BC-01 `AccountType` from `identityaccess.contracts.events` (CX-01) | same |
| #8 `AccountDeletionRequested` | BC-04 | `PurgeSeekerActivity` → #46. Always re-acks, also on a JSP STALLED re-publish with a new `eventId` | `eventId` (inbox); the purge itself is idempotent per `jobSeekerId` |
| #47 `BehaviorConsentChanged` | BC-04 | `RecordConsent` | `eventId` + `changedAt` ordering (INV-09) |

---

## §9 Integration

### §9.1 Events consumed → handler (`application/subscriber`)

| Event(s) | Handler class |
|---|---|
| #1, #2, #48, #19, #22, #29, #30, #31, #32, #14, #15, #17, #52, #34, #40, #41, #42, #43, #45 | `ActivityEventSubscriber` (one method per event type; each delegates to `TrackActivityHandler`) |
| #47 | `BehaviorConsentChangedSubscriber` → `RecordConsentHandler` |
| #8 | `AccountDeletionRequestedSubscriber` → `PurgeSeekerActivityHandler`, then appends BC-04 `SeekerDataPurged(…, PurgeContext.ACT, …)` in the same transaction |
| (scheduled daily 02:00 UTC, config cron) | `RetentionPurgeScheduler` → `PurgeExpiredActivityHandler` |
| (scheduled monthly) | `ActivityPartitionMaintainer` (creates next month's partition) |

Volume: #29/#30 are very high (Event Map §5). Handlers must not block publishers; batch inserts are allowed (`jobsite.activity.batch-size`, default 500).

### §9.2 APIs called

None. BC-10 makes no synchronous calls to other modules (BUILD_ORCHESTRATOR §7.2 wave 4: "activity only consumes"). Configuration (weights, retention) is read from application properties in Phase 1 (G-XQ-15). The only compile-time dependency on another module is BC-04 `contracts.events` (consumed records and the shared `SeekerDataPurged`), plus the `contracts.events` of the other publishers it consumes.

### §9.3 Public API exposed (`contracts/api`)

```java
package org.jobsite.activitytracking.contracts.api;

/** For BC-14 FR-46 reports, and per-posting view/save counts for the front-end-composed employer dashboard (G-XQ-35). */
public interface ActivityReportReader {
    long countByType(String activityType, Instant from, Instant to);
    long countByTypeAndTarget(String activityType, String targetType, String targetId, Instant from, Instant to);
    List<TopSearch> topSearches(Instant from, Instant to, int limit);
}
public record TopSearch(String normalizedQuery, long count) {}

/** For BC-14 compliance evidence (US-81 AC3); BC-14 adds it to ActivityReportPort (XR-44). */
public interface PurgeRunReader {
    List<PurgeRunView> recentRuns(int limit);
}
public record PurgeRunView(UUID runId, Instant startedAt, Instant finishedAt, String status,
                           Map<String, Long> deletedCounts, long totalDeleted) {}
```

---

## §10 Commands and queries

Error-code prefix `ACTIVITY_TRACKING_`. All commands are system-triggered (`Actor.system()`), except the admin queries.

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `TrackActivity` | `TrackActivityCommand(SourceEvent source)`; `SourceEvent(UUID eventId, String eventType, Instant occurredAt, JsonNode payload)` | `Result<Optional<ActivityId>>` (empty if dropped: unknown type, purged seeker, duplicate) | `ACTIVITY_TRACKING_UNMAPPED_EVENT` (logged, acked), `ACTIVITY_TRACKING_INVALID_PAYLOAD` | #37 when a signal qualifies and consent allows | system |
| `RecordConsent` | `RecordConsentCommand(JobSeekerId id, boolean consentGiven, Instant changedAt)` | `Result<Void>` | — (stale → ignored) | — | system (#47) |
| `PurgeSeekerActivity` | `PurgeSeekerActivityCommand(JobSeekerId id, Instant requestedAt)` | `Result<SeekerPurgeResult>` (`deleted`, `anonymized`, `purgedAt`) | — | #46 (BC-04 record, `PurgeContext.ACT`) appended by the subscriber | system (#8) |
| `PurgeExpiredActivity` | `PurgeExpiredActivityCommand(Instant asOf)` | `Result<PurgeRunView>` | `ACTIVITY_TRACKING_PURGE_FAILED` (run stored as `FAILED`) | — | system (scheduler) |
| Query `GetPurgeRuns` | `GetPurgeRunsQuery(int limit)` | `Result<List<PurgeRunView>>` | `ACTIVITY_TRACKING_INVALID_LIMIT` | — | `ADMIN` |
| Query `GetRetentionPolicy` | `GetRetentionPolicyQuery()` | `Result<List<RetentionRuleView>>` (`activityType`, `retention` or `"BUSINESS_KEPT"`) | — | — | `ADMIN` |
| Query `ActivityReport` (via `ActivityReportReader`) | as §9.3 | as §9.3 | `ACTIVITY_TRACKING_INVALID_PERIOD` (`from > to`) | — | BC-14 (Java), `ADMIN` |

---

## §11 Persistence

Schema `activity_tracking`. No cross-schema FKs.

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `activity_record` (**partitioned by RANGE (`occurred_at`)**, monthly) | `id uuid not null`, `actor_type varchar(16) not null`, `actor_id uuid null`, `guest_session_id varchar(64) null`, `subject_seeker_id uuid null`, `activity_type varchar(48) not null`, `target_type varchar(24) null`, `target_id varchar(64) null`, `details jsonb not null default '{}'`, `occurred_at timestamptz not null`, `source_event_id uuid not null`, `recorded_at timestamptz not null`, `anonymized boolean not null default false` | `(id, occurred_at)` | `uq_activity_source (source_event_id, occurred_at)`; `ix_activity_actor (actor_id) WHERE actor_id IS NOT NULL`; `ix_activity_subject (subject_seeker_id) WHERE NOT NULL`; `ix_activity_type_time (activity_type, occurred_at)`; `ix_activity_target (target_type, target_id, activity_type)` |
| `seeker_consent` | `job_seeker_id uuid`, `consent_given boolean not null`, `changed_at timestamptz not null`, `source_event_id uuid not null` | `job_seeker_id` | — |
| `purged_seeker` | `job_seeker_id uuid`, `purged_at timestamptz not null` | `job_seeker_id` | — |
| `purge_run` | `id uuid`, `started_at timestamptz not null`, `finished_at timestamptz null`, `status varchar(12) not null`, `deleted_counts jsonb not null default '{}'`, `total_deleted bigint not null default 0`, `error varchar(1000) null` | `id` | `ix_purge_run_started (started_at desc)` (never purged) |
| `outbox` | as 00-Shared-Foundations (see BC-04 §11) | `id` | `ix_outbox_unpublished` |
| `inbox` | `event_id uuid`, `handler varchar(100)`, `event_type varchar(100)`, `processed_at timestamptz` | `(event_id, handler)` | — (inbox rows older than 30 days may be pruned) |

`actor_type` values: `SEEKER`, `EMPLOYER`, `GUEST`, `SYSTEM`. The `application_ref` table of the draft is removed (G-XQ-08).

**Flyway outline**
- `V1__activity_baseline.sql`: schema; partitioned `activity_record` + `activity_record_default` partition + partitions for the current and next 2 months; indexes.
- `V2__projections.sql`: `seeker_consent`, `purged_seeker`.
- `V3__purge_run.sql`: `purge_run`.
- `V4__outbox_inbox.sql`.

---

## §12 REST endpoints

Base `/api/v1`. Admin only. There is no endpoint for US-61 (deferred, G-EV-07).

| Method | Path | Role | Request | Response DTO | Success | Errors |
|---|---|---|---|---|---|---|
| GET | `/activity-purge-runs?limit=50` | `ADMIN` | — | `PurgeRunView[]` | 200 | 400 `ACTIVITY_TRACKING_INVALID_LIMIT` (limit 1–500) |
| GET | `/activity-retention-rules` | `ADMIN` | — | `RetentionRuleView[]{activityType, retention, businessKept}` | 200 | — |
| GET | `/activity-reports/counts?activityType=&from=&to=` | `ADMIN` | — | `ActivityCountResponse{activityType,from,to,count}` | 200 | 400 `ACTIVITY_TRACKING_INVALID_PERIOD`, `ACTIVITY_TRACKING_UNKNOWN_ACTIVITY_TYPE` |
| GET | `/activity-reports/top-searches?from=&to=&limit=10` | `ADMIN` | — | `TopSearch[]` | 200 | 400 `ACTIVITY_TRACKING_INVALID_PERIOD` |

---

## §13 Test cases

### §13.1 Unit

| ID | Given | When | Then |
|---|---|---|---|
| T-BC10-U01 | `JobViewed` with `viewerId=S`, `jobPostingId=J` | `ActivityMapping.map` | record `JOB_VIEWED`, actor SEEKER S, target JOB_POSTING J; signal candidate `VIEWED(S,J)` |
| T-BC10-U02 | `JobViewed` with `guestSessionId` only | map | actor GUEST with `guestSessionId`; no signal candidate |
| T-BC10-U03 | `JobSearched` by a seeker with keywords `"  Senior   NURSE …"` (150 chars) | map | `JOB_SEARCHED`; candidate `SEARCHED(S, null)`; `details` holds `resultCount` and keywords lower-cased, whitespace collapsed, cut to 100 chars |
| T-BC10-U04 | `CandidateAddedToTalentPool(E,S)` | map | actor EMPLOYER E, target JOB_SEEKER S, `subjectSeekerId=S`; candidate `ADDED_TO_POOL(S,null)` |
| T-BC10-U05 | `ApplicationStatusChanged(A, SUBMITTED→SHORTLISTED, S, J, E)` | map | actor EMPLOYER E, target APPLICATION A, `subjectSeekerId=S`; candidate `SHORTLISTED(S,J)`; `newStatus=REJECTED` → no candidate |
| T-BC10-U06 | `CandidateHired(A,S,J)` | map | `CANDIDATE_HIRED` business, `subjectSeekerId=S`; candidate `HIRED(S,J)` |
| T-BC10-U07 | `MatchGenerated(M,S,J,score)` | map | `MATCH_GENERATED` business, actor SYSTEM with `actorId` null, target JOB_POSTING J, `subjectSeekerId=S`; **no** candidate |
| T-BC10-U08 | `SignalWeightingPolicy` defaults | `weightOf` | `VIEWED < SAVED < APPLIED < HIRED` |
| T-BC10-U09 | config with `SAVED=0.5, VIEWED=1.0` | load policy | fails validation (ordering) |
| T-BC10-U10 | no consent row | `ConsentPolicy.allows(S)` | false (INV-02) |
| T-BC10-U11 | consent row true, then #47 false with an older `changedAt` | apply | stays true (INV-09) |
| T-BC10-U12 | `RetentionPolicy` with `jobsite.retention.activity-days=365` | `retentionOf(JOB_APPLIED)` / `retentionOf(JOB_VIEWED)` / `retentionOf(CANDIDATE_SEARCHED)` | empty (business) / `P365D` / `P365D` |
| T-BC10-U13 | `RetentionPolicy` override `jobsite.activity.retention.JOB_VIEWED=P90D` | `retentionOf(JOB_VIEWED)` | `P90D`; a missing type with no default fails construction (INV-06) |
| T-BC10-U14 | `ActivityRecord` with subject S | `anonymize()` | new instance: `actorId` null (seeker actor), `subjectSeekerId` null, seeker target cleared, type/time unchanged, `anonymized=true` |
| T-BC10-U15 | `ActivityRecord` | reflection / API | no mutators (INV-01) |
| T-BC10-U16 | unknown event type | map | empty → `UNMAPPED_EVENT` |
| T-BC10-U17 | `CandidateSearchPerformed(E, U, J, ["S1","S2"], 12)` / with `jobPostingId=null` | map | `CANDIDATE_SEARCHED`, actor EMPLOYER E, target JOB_POSTING J / no target; `details={resultCount:12, skillCodes:"S1,S2"}`; no `searchedBy`; no candidate; `subjectSeekerId` null (INV-12) |
| T-BC10-U18 | `JobSeekerReactivated(S, byAdmin=false)` / `(S, byAdmin=true)` | map | actor SEEKER S / actor SYSTEM with `subjectSeekerId=S`; `details.byAdmin`; no candidate |
| T-BC10-U19 | `PartnerOnboarded(P, "Acme Org")` | map | actor SYSTEM, target PARTNER P; "Acme Org" appears nowhere in the record (INV-04) |
| T-BC10-U20 | `JobPublished` with `employerId=null`, `postingSource=PARTNER` | map | actor SYSTEM, target JOB_POSTING |
| T-BC10-U21 | `BehaviorSignalRecorded(S, "SAVED", J, 3.0, t)` | `aggregateId()` | `S` (INV-11) |

### §13.2 Application

| ID | Given | When | Then |
|---|---|---|---|
| T-BC10-A01 | consent S = true | `TrackActivityHandler(JobSaved S,J)` | record stored; outbox #37 `{S, SAVED, J, 3.0, occurredAt}` with `aggregateId=S` |
| T-BC10-A02 | no consent for S | `JobSaved S,J` | record stored; **no** #37 (INV-02) |
| T-BC10-A03 | same `eventId` twice | handler | one record, at most one #37 (INV-05) |
| T-BC10-A04 | consent true; `JobApplied(A,S,J,E)` then `ApplicationStatusChanged(A, SHORTLISTED, S, J, E)` | subscribers | #37 `APPLIED` then #37 `SHORTLISTED`; no projection table used |
| T-BC10-A05 | consent true; `BehaviorConsentChanged(S,false)` | then `JobViewed S` | no #37 |
| T-BC10-A06 | records for S: 3 `JOB_VIEWED` (actor), 1 `JOB_APPLIED` (actor), 1 `CANDIDATE_ADDED_TO_TALENT_POOL` (subject), 1 `MATCH_GENERATED` (subject); consent row | `AccountDeletionRequestedSubscriber(#8 S)` | 4 deleted (views + pool), 2 anonymised (applied, match); consent deleted; `purged_seeker` row; outbox has BC-04 `SeekerDataPurged{S, ACT, purgedAt}` with `aggregateType=JobSeeker` (INV-03) |
| T-BC10-A07 | S already purged | #8 again (new `eventId`, JSP STALLED re-publish) | no records changed; #46 published again |
| T-BC10-A08 | S purged | late `JobViewed S` | dropped; no record, no #37 (INV-10) |
| T-BC10-A09 | fixed `Clock` 2027-12-01; records `JOB_VIEWED` 400 d old and 10 d old; `JOB_APPLIED` 400 d old; `CANDIDATE_SEARCHED` 400 d old | `PurgeExpiredActivityHandler` | old view and old search deleted; recent view and applied kept; `purge_run` COMPLETED with `{JOB_VIEWED:1, CANDIDATE_SEARCHED:1}` (INV-07, INV-08) |
| T-BC10-A10 | DB error mid-purge | run | `purge_run` row `FAILED` with error; previous batches committed |
| T-BC10-A11 | `ActivityReportReader.topSearches` over 3 searches of "nurse" and 1 of "driver" | query | `[("nurse",3),("driver",1)]` |
| T-BC10-A12 | `CandidateSearchPerformed(E, U, null, ["S1"], 5)`, then #8 for any seeker | subscribers | one `CANDIDATE_SEARCHED` record; no #37; the purge leaves it untouched (INV-12) |
| T-BC10-A13 | consent true for S | `MatchGenerated(S,J)` | record stored; no #37 (logged only) |
| T-BC10-A14 | `JobSeekerReactivated(S, true)`, consent true | subscriber | `SEEKER_REACTIVATED` record; no #37 |
| T-BC10-A15 | `AccountLocked(userAccountId=U)` after `UserAccountActivated(U, EMPLOYER)` | subscribers | `ACCOUNT_LOCKED` record with actor EMPLOYER, `actorId=U` |
| T-BC10-A16 | `ApplicationStatusChanged(A, SUBMITTED→SHORTLISTED, jobSeekerId=null, J, E)` | subscriber | one `APPLICATION_STATUS_CHANGED` record with actor EMPLOYER E and `subjectSeekerId = null`; no #37; no exception (CX-09) |

Saga Catalog tag (G2): T-BC10-A07 carries `T-SAGA-AccountDeletion-16` (#8 for an already purged or unknown seeker → `Success`, exactly one #46(ACT)).

### §13.3 Integration (Testcontainers PostgreSQL)

| ID | Scenario | Expected |
|---|---|---|
| T-BC10-I01 | Flyway V1–V4 | schema `activity_tracking`; `activity_record` partitioned, default + monthly partitions exist; no `application_ref` table |
| T-BC10-I02 | insert records in 2 different months | land in the right partitions; a query by `activity_type, occurred_at` uses the index |
| T-BC10-I03 | duplicate `(source_event_id, occurred_at)` | unique violation → treated as a duplicate, no error to the caller |
| T-BC10-I04 | `TrackActivity` with a signal | record + outbox row in one transaction; forced rollback → neither |
| T-BC10-I05 | `PurgeSeekerActivity` via the subscriber | deletes/anonymises across partitions and writes the #46 outbox row atomically; the outbox `event_type` is `SeekerDataPurged` and the payload `context` is `"ACT"` |
| T-BC10-I06 | inbox dedupe for #47 delivered twice | one consent change applied, one inbox row |
| T-BC10-I07 | `ActivityPartitionMaintainer` | creates next month's partition idempotently |
| T-BC10-I08 | ArchUnit: classes in `org.jobsite.activitytracking..` | no class named `SeekerDataPurged` or `PurgeContext`; BC-04 `contracts.events` is used only from `application.subscriber` / `infrastructure` (R10, R16) |

---

## §14 Acceptance

### §14.1 Worked slice: `JobSaved` → behavior signal

1. **Inbound.** The outbox relay delivers `JobSaved` (#31, `eventId=E`, payload `{jobSeekerId:S, jobPostingId:J}`) to `ActivityEventSubscriber.onJobSaved`.
2. **Inbox.** `InboxGuard.firstTime(E, "ActivityEventSubscriber.onJobSaved")`: false → return (duplicate).
3. **Handler.** `TrackActivityHandler` (`@Transactional`): `purgedSeekerRepository.exists(S)` → drop if true. `ActivityMapping.map(source)` → record `JOB_SAVED` + candidate `SAVED(S,J)`.
4. **Policy.** `ConsentPolicy.allows(S)` reads `seeker_consent`. If true → `BehaviorSignalFactory.create(candidate, weights)` → weight 3.0.
5. **Repository.** `ActivityLog.append(record)` and `OutboxWriter.append(BehaviorSignalRecorded{S, "SAVED", J, 3.0, occurredAt})` with `aggregateId` = partition key = S and causation E, in the same transaction.
6. **Downstream.** BC-11 updates behavior-based recommendations (ordering per seeker).

Tests: T-BC10-U01, U08, U10, U21, A01–A03, I04; AC-BC10-04, 05, 13.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC10-01 | `JobSearched`, `JobViewed`, `JobSaved`, `SearchSaved`, `JobApplied`, `ApplicationStatusChanged`, `CandidateHired`, `JobSeekerRegistered`, `OnboardingLevelCompleted` and `JobSeekerReactivated` each create exactly one activity record with the correct type, actor and target. | US-80 AC1, FR-116 |
| AC-BC10-02 | `EmployerRegistered`, `JobPublished`, `ShortlistGenerated`, `CandidateAddedToTalentPool`, `ApplicationStatusChanged` and `CandidateSearchPerformed` create employer activity records. | US-80 AC2, FR-117 |
| AC-BC10-03 | No activity record or published signal contains a name (incl. partner `organizationName`), email, phone number or CV text; only IDs, type, target, time and minimal details; search keywords are normalised to ≤ 100 chars. | US-80 AC3, NFR-39, G-XQ-16 |
| AC-BC10-04 | For a consenting seeker, view/save/search/apply/shortlist/talent-pool/hire activity publishes `BehaviorSignalRecorded` (#37) with the configured weight. #14, #48 and #52 never publish #37. | US-80 AC4, FR-87, G-XQ-07 |
| AC-BC10-05 | Without consent (no #47, or the last #47 is `false`) no #37 is published; activity is still recorded. | TD §12 inv 2, Q-GAP-08 |
| AC-BC10-06 | Every non-business activity type has a retention period (default 365 days, `jobsite.retention.activity-days`) visible at `GET /activity-retention-rules`; business types show `businessKept=true`. | US-81 AC1, G-XQ-16 |
| AC-BC10-07 | The daily purge deletes records older than their type's retention and never deletes business records. | US-81 AC2 |
| AC-BC10-08 | Each purge run is stored with start, end, status and counts per type, and listed at `GET /activity-purge-runs` and via `PurgeRunReader`. | US-81 AC3 |
| AC-BC10-09 | On `AccountDeletionRequested`, all the seeker's non-business records (as actor or subject) are deleted, business records are anonymised (seeker IDs removed, type/target job/time kept), and BC-04's `SeekerDataPurged` with `PurgeContext.ACT` (#46) is published; a repeated #8 re-publishes #46. | US-16 AC3 (BC-04 story), TD §12 inv 3, §16.1, G-XQ-01, G-XQ-17 |
| AC-BC10-10 | Duplicate delivery of any consumed event creates no second record and no second signal. | Event Map §7.2 |
| AC-BC10-11 | `CandidateSearchPerformed` (#52) creates one `CANDIDATE_SEARCHED` record with actor EMPLOYER `employerId`, the job as target if present, and `resultCount` + `skillCodes` in details; it does not store `searchedBy`, produces no signal, and is never touched by a seeker purge. | US-80 AC2, FR-117, US-47 AC4 (BC-11 story), G-EV-05 |
| AC-BC10-12 | `JobSeekerReactivated` (#48) creates one `SEEKER_REACTIVATED` record (actor SEEKER if self, SYSTEM with subject seeker if by admin). | FR-39, G-EV-01 |
| AC-BC10-13 | `BehaviorSignalRecorded` (#37) is in `contracts.events`, uses `JobSeekerId`/`JobPostingId`, `weight` as `double`, includes `occurredAt`, and has `aggregateId()` = jobSeekerId. | XR-22, XR-23, XR-40, G-XQ-08 |
| AC-BC10-14 | BC-10 defines no `SeekerDataPurged` or `PurgeContext` of its own (ArchUnit). | R16, G-XQ-01 |
| AC-BC10-16 | A #41 without `jobSeekerId` (purged application) creates no seeker activity and no `SHORTLISTED` signal; only the employer's activity is recorded. | CX-09, BC-13 INV-BC13-15 |
| AC-BC10-15 | Partner and platform facts (#14, #22 without employer, #34, admin-triggered #48) are recorded with actor `SYSTEM`; guest searches and views are recorded with actor `GUEST` and the `guestSessionId`. | G-XQ-32 |

---

## Appendix A — Open questions

All questions are kept. Each one has a resolution line from gate G0 (`build/questions.md` §G, §H, 2026-11-30). None remains BLOCKING.

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC10-Q01 | Retention periods per activity type (FR-118 "as regulations allow") and signal weights are not specified. And how are they configured, given that BO `SystemSettingChanged` (#39) is not in ACT's subscriptions? | DEFAULTABLE | Application properties in Phase 1: retention `P365D` for every non-business type; weights as in §7. Later: subscribe to #39 (Event Map change). | BC-10, BC-14, BC-11 | **Resolved: G-XQ-15, G-XQ-16** — application properties in Phase 1 (no #39); `jobsite.retention.activity-days=365`; weights as §7. |
| BC10-Q02 | Event Map #37 lists triggers "#14, #17, #29–31, #38". #38 is `ModerationActionRecorded` (not subscribed by ACT, §3), probably a typo for #40. #14 `MatchGenerated` has no matching `SignalType`. `DISMISSED` has no source event. `SHORTLISTED`/`HIRED` come from #41/#42 (not in the #37 trigger list). | DEFAULTABLE | Treat #38 as #40; #14 is logged only; `DISMISSED` is not produced in Phase 1; signals from #29–31, #17, #40, #41 (SHORTLISTED), #42. Fix the Event Map #37 row. | BC-10, BC-11, Event Map | **Resolved: G-XQ-07** — Event Map #37 row corrected (re-synced 2026-11-30) exactly as proposed (§5.4). |
| BC10-Q03 | US-80 AC1 "profile views" and AC2 / FR-117 "candidate searches" by employers have **no source event** in the Event Map. | DEFAULTABLE | Not recorded in Phase 1 (gap in Appendix B). If required: BC-04 (public profile view) and BC-11 (candidate search) publish new events. | BC-10, BC-04, BC-11, Event Map | **Resolved: G-EV-05** — candidate searches: new #52 `CandidateSearchPerformed` (BC-11) consumed here (AC-BC10-11). Profile views: not in Phase 1. |
| BC10-Q04 | TD §12 `actorType` has only `SEEKER/EMPLOYER/GUEST`, but #14, #22 (partner) and #34 are system-originated. #30 `viewerId` / #43 `userId` do not say whether the user is a seeker or an employer. #41/#42 omit the acting employer. | DEFAULTABLE | Add `ActorType.SYSTEM`; treat `viewerId`/`searcherId` as SEEKER; resolve the #43 `actorType` from a local `USER_ACCOUNT_ACTIVATED` record (accountType), else SEEKER; employer id null for #41/#42. Add `subjectSeekerId` to `ActivityRecord` so that non-actor seeker references are purgeable. | BC-10, BC-12 | **Resolved: G-XQ-32** — `ActorType.SYSTEM`; viewer/searcher = SEEKER; front-end sends `X-Guest-Session-Id`; JD always emits, ACT applies consent. #41 now has `employerId` (G-XQ-08); #42 still none. #43 field is `userAccountId` (XR-49). |
| BC10-Q05 | US-81 AC3 requires a log of purge runs; TD §12 has no such model. | DEFAULTABLE | Add `PurgeRun` (table `purge_run`, kept permanently, no personal data). | BC-10 | **Resolved: G.4 en bloc** — default accepted; BC-14 reads it via `PurgeRunReader` (XR-44). |
| BC10-Q06 | Top searches (FR-46) need search criteria, but US-80 AC3 says no unnecessary personal data. What may be stored from `JobSearched.criteria`? | DEFAULTABLE | Store normalised keywords (lower-cased, max 100 chars) and filter codes in `details`; subject to retention. | BC-10, BC-12, BC-14 | **Resolved: G-XQ-16** — default accepted (`KeywordNormalizer`, §7). |
| BC10-Q07 | **US-61 / FR-119 live login dashboard.** The phase is unconfirmed (FR-119 has no SHALL), and no login/session events exist (the CSV lists IAM `UserAuthenticated`, but the Event Map does not). | ~~BLOCKING~~ (US-61 only) | Not built in Phase 1 until MoL confirms. If confirmed: IAM publishes `UserAuthenticated` / `UserLoggedOut`, or BC-14 queries Keycloak sessions directly via BC-01 (preferred: no ACT involvement). | BC-10, BC-01, BC-14 | **Resolved: G-EV-07** — US-61 deferred; no event; if confirmed later, BC-01 `SessionReader` read by BC-14; ACT not involved. |
| BC10-Q08 | Activity events for a seeker can arrive after the purge (in-flight events). | DEFAULTABLE | Keep a `purged_seeker` tombstone (ID only) and drop later seeker activity. | BC-10 | **Resolved: G.4 en bloc** — default accepted. |
| BC10-Q09 | Seeker purge: delete or anonymise? Event Map §7.7 keeps business events for Phase 2 statistics. | DEFAULTABLE | Delete non-business records; anonymise business records (remove seeker IDs, keep type/time/job). | BC-10, Phase 2 | **Resolved: G-XQ-17** — accepted default; **MoL/PEF to confirm** (legal). Implemented in INV-03, AC-BC10-09. |

---

## Appendix B — Traceability

| Story AC | Covered by | Notes |
|---|---|---|
| US-80 AC1 | AC-BC10-01, AC-BC10-12 | "profile views": not in Phase 1 (G-EV-05) |
| US-80 AC2 | AC-BC10-02, AC-BC10-11 | candidate searches via #52 (G-EV-05) |
| US-80 AC3 | AC-BC10-03 | |
| US-80 AC4 | AC-BC10-04, AC-BC10-05 | consent rule Q-GAP-08 |
| US-81 AC1 | AC-BC10-06 | 365 days (G-XQ-16) |
| US-81 AC2 | AC-BC10-07 | |
| US-81 AC3 | AC-BC10-08 | `PurgeRun` (BC10-Q05) |
| US-61 AC1 | **deferred (G-EV-07)** | out of Phase 1 until MoL confirms |
| US-61 AC2 | **deferred (G-EV-07)** | same |
| US-61 AC3 | **deferred (G-EV-07)** | same |
| (US-16 AC3, BC-04 story) | AC-BC10-09, AC-BC10-14 | ACT part of account deletion; shared #46 record |
| (US-47 AC4, BC-11 story) | AC-BC10-11 | employer candidate searches logged |
| (Event Map §7.2) | AC-BC10-10 | |
| (XR-22/23/40, G-XQ-08) | AC-BC10-13 | #37 contract |
| (G-XQ-32) | AC-BC10-15 | actor types (`ActivityActorType`, CX-11) |
| (CX-09, BC-13 purge) | AC-BC10-16 | null-safe #41 |

---

## Appendix C: Revision notes for the orchestrator

1. **`ApplicationRef` is dropped** because BC-13 #41 carries `jobSeekerId`, `jobPostingId` and `employerId` as version 1 fields (G-XQ-08, BC-13 §8.1). If BC-13 ever removes them, the projection must come back. Please keep these fields in the BC-13 revision.
2. **#37 aggregateType** is now `BehaviorSignal` (it was `ActivityRecord`) because `aggregateId` = jobSeekerId (XR-40). BC-11 reads only the payload, so nothing changes there; the rename is noted for the Phase 2 contract lock.
3. **#52 `searchedBy` is not stored** (data minimisation; FR-117 needs employer activity, not the recruiter's identity). If MoL wants per-recruiter audit, add it to `details` (additive, no contract change).
4. **#42 still has no employer ID**, so `CANDIDATE_HIRED` has an unknown employer actor. That is acceptable for Phase 1; BC-13 may add `employerId` to #42 as an additive field later.
5. **Module-local `ActorType`** in `activitytracking.domain.model` has the same simple name as the kernel `org.jobsite.buildingblocks.sharedkernel` `ActorType` (`USER, GUEST, SYSTEM`). Builders must import the module one explicitly. Renaming it to `ActivityActorType` is an option if the kernel name clashes in practice. **Done (CX-11, G2):** renamed to `ActivityActorType`.
6. **(G2) EM #41 nullability.** The EM #41 payload column should note that `jobSeekerId` is nullable after a purge (CX-09), at the post-G2 EM sync.
