# BC-11 Matching & Recommendation — Handover Package

| Field | Value |
|---|---|
| BC | BC-11 |
| Folder | `matching` |
| Java package | `org.jobsite.matching` |
| DB schema | `matching` |
| Type | **Core** (PIT mutation threshold ≥ 80 %, Foundations §10.6) |
| Wave | 5 |
| Tactical Design § | §5 (incl. §5.1 projections, §5.5 policies, §5.7 recalculation flow), plus §2, §3, §16.3, §16.4, §17, §19 D1/D2/D4/D8, §20 Q1/Q6/Q8/Q9 |
| Stories | US-12 (AC2), US-22 (shared with BC-12), US-25, US-26 (shared with BC-15), US-27, US-35 (shared with BC-05/BC-07/BC-10), US-43, US-44, US-45, US-46, US-47, US-48, US-59 |
| SRS | FR-63, FR-70–78, FR-85–96, FR-117 (candidate search activity, via #52), FR-151; NFR-03, NFR-39, NFR-158 |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |
| Author | `planner` (Phase 0b step 2; revision Phase 0b batch 4) |

### Revision log (2026-12-03, G2 errata)

- **Purge guard (Saga Catalog §2.5, slice SAGA-AD-6):** the #8 purge transaction writes `purged_seeker(job_seeker_id)`; every seeker-keyed handler (#6, #7, #9, #12, #37, #40, #42, #47, #48) and every `SEEKER` / `SEEKER_CLEANUP` task checks it first and returns `Success` without effect for a tombstoned seeker, so a late event (e.g. CVA's #12 after MR's purge) cannot re-create matches (new INV-BC11-36, §8.2, §11, AC-BC11-47, tests T-BC11-A51, A52, I18; T-SAGA-AccountDeletion-14, -21). The purge handler never returns a business `Failure` (Saga R-SAGA-2).
- **CX-03:** BC-09 `SeekerMatchingProfileView` / `JobRequirementProfileView` now carry kernel `TaxonomyVersion` instead of `long`; the `MatchingProfileSource` adapter maps 1:1 (§9.2 unchanged in shape).
- **CX-12 (FYI):** no change in BC-11.

### Revision log (2026-11-30, G0 decisions)

- **`MatchingPolicyAdminApi`** returns `Result<Integer>` (new version) for `adjust` and `rollBack`; `PolicyChangeOutcome` removed (XR-02, XR-20, G-XQ-02). R3 amended allows `Result`/`Error`/`ErrorKind` in contracts.
- **Publishes #52 `CandidateSearchPerformed`** on every accepted `SearchCandidates` (G-EV-05, XR-10); AC-BC11-31 and US-47 AC4 **unblocked**.
- **Consumes #48 `JobSeekerReactivated`** (→ `active = true` + recalculation, G-EV-01, XR-06) and **#51 `EmployerReactivated`** (→ `employerActive = true` for the employer's jobs, G-EV-04, XR-09). **#22** confirmed as an EM subscription (G-XQ-07, XR-31).
- **Seed policy v1** fixed: SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05; threshold 60; shortlist size 100 (G-HQ-04).
- **Gender requirement is carried, never filters, never scores** (G-HQ-05; MoL/PEF to confirm): `FairnessPolicy.admits` removed; INV-BC11-20 rewritten.
- **Preference overlay from #6** (G-XQ-30) made precise; the computation stamp now includes `preferenceRevision` so a #6 actually triggers rescoring; INV-BC11-21 clarified.
- **Default visibility `PUBLIC`** (`jobsite.matching.default-visibility`, G-XQ-26).
- **Below-threshold match % for display only**; `RankedResultsReader` budget 800 ms at the caller, ≤ 200 ids (G-XQ-31, XR-21).
- **Named multi-aggregate exceptions** only: recalculation chunks ≤ 200 `Match` rows of one seeker or one job, and the seeker purge (G-XQ-19, Foundations §6.2). Shortlist/talent-pool cleanup after #7/#9 now runs **one aggregate per transaction** through the new `SEEKER_CLEANUP` task (change from draft BC11-Q12). Recommendation writes that touch several aggregates are raised in Appendix C, C-1.
- **#18** extra fields `weights`, `reason`, `rolledBackFromVersion` are **version 1** fields (G-XQ-08); the Event Map now lists them in the #18 payload column (orchestrator note). Versioning additive-only (Q-PROC-01).
- **#37 `weight` is `double`** (XR-40); **#40 `appliedAt` = envelope `occurredAt`** (XR-41); membership adapter maps BC-05 `findByUserAccountId(UserAccountId)` → `EmployerMembershipView` (XR-19).
- **Candidate display data** (name, photo) comes from the BC-04 employer-facing profile read, joined by the front-end (G-XQ-33; MoL/PEF to confirm contact disclosure). **Dashboard counts** composed by the front-end (G-XQ-35).
- **`SeekerDataPurged` #46** imported from BC-04 and published with `PurgeContext.MR` (G-XQ-01, R25). It is **built in the subscriber `OnAccountDeletionRequested`, never in the `PurgeSeekerData` command handler** (R10, orchestrator note). Kernel `Actor`/`CurrentUser`/`Role` from `buildingblocks.sharedkernel` (Foundations C-1); seeker id via `JobSeekerId.forUserAccount` (C-4).
- BC-11 does not call BC-04 `findParseDecisions`, so the "empty = stale" note applies only to BC-09.
- **New tests** T-BC11-U51…U55, A38…A50, I15…I17; **new ACs** AC-BC11-42…46. Appendix A has a Resolution line per question; Appendix C added.

Normative words follow 00-Shared-Foundations: **MUST** is checked by a test or reviewer; **SHOULD** is a default.

---

## §1 Purpose and scope

**Purpose.** Two-way matching: score each Job Seeker–Job Posting pair, rank jobs for seekers and Candidates for employers, keep shortlists, talent pools and per-job qualification minimums, apply the platform Matching Policy (weights, threshold, shortlist size), explain fit, issue weekly recommendations, record employer candidate searches, and respect privacy, consent and fairness. Matching never calls another module inside the scoring loop (NFR-03, ≤ 5 s, TD D8): it keeps **local projections** fed by events.

| In scope (Phase 1) | Out of scope (owner) |
|---|---|
| Local projections `SeekerMatchingView`, `JobMatchingView`, `BehaviorProfile` (TD §5.1) and a `MatchOutcome` read model from #40/#42 | Building the Seeker Matching Profile / Job Requirement Profile (BC-09) |
| `MatchingPolicy`: weights for the six criteria, threshold, shortlist size; versioned, audited (via #18), rollback (US-59); seed v1 per G-HQ-04 | The admin UI/endpoint and audit log (BC-14 sends the command and records #18) |
| `Match` per seeker–job pair, computed by the pure `MatchScoringService`; `FitInsight` (strengths, gaps, overall fit); `MatchGenerated` (#14) only on threshold crossing | Notifications of any kind (BC-15); employer gets **shortlist summaries only**, not per-match notifications (Q-DOM-06) |
| Rank Jobs for a seeker (US-25), Rank Candidates for a job (US-43), ranked-results API for BC-12 incl. below-threshold match % for display (FR-63, US-22, G-XQ-31) | Search, sorting by date/deadline, guest results (BC-12) |
| `Shortlist` per job: top N (default 100) generated, manual add/remove, manual entries survive regeneration (US-44) | Job posting list/status and posting-level views/saves metrics (BC-07, BC-10); dashboard composition (front-end, G-XQ-35) |
| `TalentPool` per employer (US-48), `JobQualificationRequirement` per job (US-46), Candidate search (US-47) and its activity event #52 (FR-117, G-EV-05) | Candidate names, photos, contact details (BC-04 employer-facing profile read, joined by the front-end, G-XQ-33; MR holds none) |
| `Recommendation`: weekly batch (#16, US-26) and in-app feedback (viewed/dismissed/applied) | Digest delivery, channels (email + in-app, Q-DOM-04), opt-out of the digest (BC-15, US-26 AC2/AC3) |
| Behavior-based (collaborative) recommendation **only with consent** (#47, default off, US-27 AC4) | Producing behavior signals (BC-10) and consent storage (BC-04) |
| Seeker deactivation/reactivation (#9/#48) and employer deactivation/reactivation (#21d/#51) in the projections | Logging candidate searches as employer activity (BC-10, consumer of #52) |
| Purge on #8 and `SeekerDataPurged(context = PurgeContext.MR)` (#46) | Profile completeness and nudges (BC-04, US-12 AC1/AC3) |

---

## §2 Ubiquitous language

From `Vault/Stories/Ubiquitous-Language-Matching-and-JobPosting.csv`, Tactical §5 and Domain Analysis §14–16. **No "vector" wording**: the model speaks of Seeker Matching Profile, Job Requirement Profile, Match Score and Fit Insight. Any similarity representation an adapter may use is an implementation detail (§11 note). *Candidate* and *Employer* are role terms.

| Term | Meaning in this module | Model element |
|---|---|---|
| **Job Seeker** | The person who receives ranked job recommendations; referenced by `JobSeekerId`, owned by BC-04 | ID + `SeekerMatchingView` |
| **Candidate** | A Job Seeker considered for a specific Job Posting; identified by `jobSeekerId + jobPostingId`; only visible, active seekers can be Candidates | `Match`, `CandidateVisibilityPolicy` |
| **Employer** | The company that owns Shortlists and the Talent Pool and sets qualification minimums; referenced by `EmployerId`; its users are found through BC-05 `EmployerMembershipReader` | ID |
| **Seeker Matching Profile** / **Job Requirement Profile** | Matching-ready summaries built by BC-09, copied into local projections | VOs `SeekerMatchingProfile`, `JobRequirementProfile` (MR's own copies) |
| **Preference overlay** | The latest #6 job preferences laid over the profile's salary expectation, locations and work arrangements before scoring (G-XQ-30) | `SeekerMatchingView.seekerInput()` |
| **Matching Criteria** | The six scored factors: `SKILLS`, `EDUCATION`, `TRAINING`, `LOCATION`, `EXPERIENCE`, `SALARY` (FR-71) | enum `MatchingCriterion` |
| **Matching Weights** | Relative importance of each criterion; complete, ≥ 0, sum to 1 | VO `MatchingWeights` |
| **Match Threshold** | Minimum overall score (0–100, seed 60) for a match to be recommended or ranked | VO `MatchThreshold` |
| **Matching Policy** | Weights + threshold + shortlist size, versioned; owned by the Matching Policy Owner | aggregate `MatchingPolicy` |
| **Calculate Match Score** | Compute the score between a Seeker Matching Profile and a Job Requirement Profile under a policy | `MatchScoringService` |
| **Match Score** | Overall percentage 0–100 plus a breakdown per criterion | VO `MatchScore` |
| **Match percentage (display)** | The overall score shown next to a search result; may be below threshold (display only, G-XQ-31) | `RankedResultsReader.matchPercentages` |
| **Unknown / Not applicable** | A criterion with missing seeker data is *unknown* (neutral, never 0, G-XQ-29); a criterion the job does not require is *not applicable* | `CriterionStatus` |
| **Fit Insight** | Strengths (requirements met), gaps (requirements missing), overall fit `STRONG`/`GOOD`/`PARTIAL` | VO `FitInsight` |
| **Rank Jobs** / **Rank Candidates** | Order jobs for a seeker / Candidates for a job | `JobRanker`, `CandidateRanker` |
| **Recommend Jobs** / **Recommend Candidates** | Suggest jobs (content-based + collaborative) / suggest Candidates respecting privacy | `JobRecommender`, `CandidateRecommender` |
| **Recommendable** (job) | Job is live for matching: published and not paused/expired/archived/suspended, employer active | `JobMatchingView.recommendable` |
| **Withdrawn** (match) | A match that must not be shown to anyone (seeker inactive/deleted or job not recommendable) | `MatchState.WITHDRAWN` |
| **Shortlist** / **Generate Shortlist** | The employer's top-N Candidate list for one job / produce it | aggregate `Shortlist` |
| **Generated** / **Manual** entry | Shortlist entry added by the generator / by the employer | `EntryOrigin` |
| **Talent Pool** / **Add Candidate to Talent Pool** | Employer's saved Candidates for future openings | aggregate `TalentPool` |
| **Job Qualification Requirement** | Employer-set minimums for one job (education, years, mandatory skills) | aggregate `JobQualificationRequirement` |
| **Candidate Search** | An employer user's filtered search of the candidate database; each accepted search is recorded via #52 | domain service `CandidateSearch`, event `CandidateSearchPerformed` |
| **Recommendation** | A job suggested to a seeker, tracked `ISSUED → VIEWED → APPLIED` / `DISMISSED` | aggregate `Recommendation` |
| **Weekly Digest** | The weekly batch of Recommendations | `WeeklyRecommendationsIssued` (#16) |
| **Behavior Profile** / **Behavior Consent** | Aggregated, weighted behavior signals per seeker; used only if the seeker opted in | projection `BehaviorProfile`, `BehaviorConsentPolicy` |
| **Adjust Matching Weights** | Admin command that changes weights/threshold (new policy version) | `AdjustMatchingPolicy` |

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| BC-09 CV & Job Analysis | upstream | **Customer/Supplier** (MR is the customer) + OHS `MatchingProfileReader` | #12, #13; profile contents loaded by ID in the subscriber (G-XQ-06, EM §6) |
| BC-04 Job Seeker Profile | upstream | Conformist (events, by ID) | #6, #7, #8, #9, #47, **#48** |
| BC-07 Job Posting | upstream | Conformist (events, by ID) | #22 (EM subscriber since G-XQ-07), #25, #26, #27, #28 |
| BC-05 Employer | upstream | Conformist (events) + OHS `EmployerMembershipReader` (sync, ownership checks) | #21d, **#51**; membership lookup per employer request (Foundations §8.3, XR-19) |
| BC-10 Activity Tracking | upstream | Conformist (events) | #37 |
| BC-13 Application Tracking | upstream | Conformist (events) | #40 (learning feedback), #42 (outcome feedback) |
| BC-02 Taxonomy | upstream | Shared Kernel (codes) + OHS `TaxonomyReader` (sync, only to validate codes on `SetJobQualificationRequirement` / `SearchCandidates`) | – |
| BC-14 Back-Office | upstream for commands, downstream for #18 | **Customer/Supplier**: BC-14 calls `MatchingPolicyAdminApi` (EM §6 "adjust weights", XR-20); MR publishes #18 for the audit log | sync command in, #18 out |
| BC-12 Job Discovery | downstream | **OHS** `RankedResultsReader` (sync, FR-63, EM §6; 800 ms budget, G-XQ-31) | match percentages and "Recommended for you" |
| BC-15 Notification | downstream | Conformist | #14 (seeker), #15 (employer summary), #16 (weekly digest) |
| BC-10 Activity Tracking | downstream | Conformist | #14, #15, #17, **#52** (`CANDIDATE_SEARCHED` employer activity) |
| BC-04 AccountDeletion process manager | downstream | Published Language (#46, BC-04-owned record) | `SeekerDataPurged(jobSeekerId, PurgeContext.MR, purgedAt)` |
| Front-end | downstream | REST (§12) | Joins candidate cards with BC-04 employer-facing profile data (G-XQ-33) and composes the employer dashboard (G-XQ-35) |

---

## §4 Stories covered

| Story | Summary | BC-11 part |
|---|---|---|
| US-12 | Encouragement to complete profile / explore wider opportunities | AC2 (suggestions not limited to the degree). AC1, AC3 are BC-04 |
| US-22 | Ranked results with AI-recommended jobs | Match percentage + "Recommended for you" via `RankedResultsReader` (AC2); AC1 sorting and AC3 guest ranking are BC-12 |
| US-25 | Personalized, ranked job recommendations | All ACs |
| US-26 | Weekly job recommendations | AC1 (weekly batch #16). AC2 channel and AC3 opt-out are BC-15 |
| US-27 | Recommendations respect privacy and status | All ACs |
| US-35 | Employer dashboard | Matched/shortlisted counts per posting, navigation to candidates and shortlists (AC1 partly, AC2, AC3 partly); the front-end composes the dashboard (G-XQ-35) |
| US-43 | Ranked candidate recommendations per job | All ACs |
| US-44 | Shortlist of top-matching candidates | All ACs |
| US-45 | Strengths, gaps and fit per candidate | All ACs (availability: BC11-Q10, not in Phase 1) |
| US-46 | Minimum qualification thresholds | All ACs |
| US-47 | Search the candidate database | All ACs (AC4 via #52, G-EV-05; availability not in Phase 1) |
| US-48 | Talent pool | All ACs |
| US-59 | Configure the matching threshold and weights | All ACs (command arrives from BC-14) |

Related: US-14 AC2/AC3 (preferences re-rank, never block), US-15 AC2/AC3 (private seekers hidden from employers but still get job recommendations), US-16 AC2/AC3 (deactivation hides, reactivation re-includes; deletion purges matches, shortlists, talent pools), US-82–84 (BC-13 events).

---

## §5 Aggregates

Package `org.jobsite.matching.domain.model`. Aggregate roots extend `AggregateRoot<ID>`; VOs are records implementing `ValueObject`.

### §5.0 Local projections (read models, not aggregates)

They have no invariants of their own and can be rebuilt from the event stream (TD §5.1). Stores are application ports (interfaces in `domain.port`, implemented in `infrastructure.persistence`). Their domain records live in `domain.model.projection`. Updating several projection rows in one transaction is allowed (they are not aggregates).

**`SeekerMatchingView`**

| Field | Java type | Updated by | Rule |
|---|---|---|---|
| `jobSeekerId` | `JobSeekerId` | first #12 / #6 / #7 / #47 / #48 | PK |
| `profile` | `SeekerMatchingProfile`, nullable until first #12 | #12 (contents from `MatchingProfileSource`) | replaced only by a higher `profileVersion` |
| `profileVersion` | `int` (0 = none) | #12 | monotonic |
| `preference` | `JobPreference(Set<ContractType> jobTypes, Set<String> industryCodes, Set<Location> locations, SalaryRange salaryRange /*nullable*/, Set<WorkArrangement> workArrangements)`, nullable until the first #6 | #6 | all parts optional (US-14 AC3); empty part = no preference |
| `preferenceRevision` | `int` (0 = no #6 received) | #6 | +1 per applied #6 (newer `occurredAt` only); part of the computation stamp |
| `preferenceChangedAt` | `Instant`, nullable | #6 envelope `occurredAt` | last-writer-wins guard |
| `visibleToEmployers` | `boolean` | #7 (`PUBLIC` → true, `PRIVATE` → false) | initial value = `jobsite.matching.default-visibility` = **`PUBLIC`** (G-XQ-26, same as the BC-04 registration default) |
| `active` | `boolean` | #9 → false; #48 → true; #12 → true (BC-09 builds only for eligible = `ACTIVE` seekers, G-XQ-27) | initial true |
| `behaviorConsent` | `boolean` | #47 | initial **false** (opt-in, Q-DOM-09) |
| `updatedAt` | `Instant` | every change | |

`ScoringInput seekerInput()` returns the profile with the **preference overlay** (G-XQ-30): if `preferenceRevision > 0`, then `salaryExpectation = preference.salaryRange` (null = unknown), `workArrangements = preference.workArrangements`, `locations = profile.locations ∪ preference.locations`; all other components come from the profile. If no #6 was received, the profile is used unchanged. `ScoringInput.preferenceRevision` = `preferenceRevision`. Rationale: every #6 carries the seeker's complete current preferences, so it is at least as fresh as the preference part of the last BC-09 build.

**`JobMatchingView`**

| Field | Java type | Updated by | Rule |
|---|---|---|---|
| `jobPostingId` | `JobPostingId` | first #22 / #13 | PK |
| `employerId` | `EmployerId`, nullable (partner job) | #22, #13 view | |
| `profile` | `JobRequirementProfile`, nullable until first #13 | #13 | higher `profileVersion` only |
| `profileVersion` | `int` | #13 | |
| `statusRecommendable` | `boolean` | #22 → true; #25, #26, #27, #28 → false | `JobPublished` is an idempotent upsert (Q-GAP-04) |
| `employerActive` | `boolean` | #21d → false for every job of that employer; #51 → true for every job of that employer; #22 → true (a new publish is BC-07's decision) | |
| `archived` | `boolean` | #27 → true; #22 → false | drives `Shortlist` active view |
| `recommendable()` | derived | – | `statusRecommendable && employerActive && profile != null` |

Note on #51: BC-07 pauses all postings of a deactivated employer (#21d → #25) and does not resume them automatically (G-EV-04). After #51 such jobs stay not recommendable (`statusRecommendable = false`) until BC-07 publishes #22 for them.

**`BehaviorProfile`** (per seeker; collaborative filtering, FR-87)

| Field | Java type | Rule |
|---|---|---|
| `jobSeekerId` | `JobSeekerId` | |
| `signals` | `Map<JobPostingId, BehaviorWeight>`; `BehaviorWeight(BigDecimal totalWeight /* scale 3 */, int count, Instant lastSignalAt)` | from #37 (`double weight` converted with `BigDecimal.valueOf(weight).setScale(3, HALF_UP)`, XR-40); kept **only while consent is given** (#47 false → rows deleted, INV-BC11-27) |

**`MatchOutcome`** (read model for match-quality measurement, TD §5 "outcome feedback")

| Field | Java type | Source |
|---|---|---|
| `jobSeekerId`, `jobPostingId` | IDs | #40 / #42 |
| `applicationId` | `UUID` | #40 / #42 |
| `appliedAt` | `Instant`, nullable | #40 **envelope `occurredAt`** (the payload has no timestamp, XR-41) |
| `hiredAt` | `Instant`, nullable | #42 |
| `scoreAtHire`, `policyVersionAtHire` | `Integer`, nullable | current `Match` when #42 arrives (null if no match) |

**MR's copies of the profile VOs** (`domain.model.profile`): `SeekerMatchingProfile(Set<WeightedSkill> skills, EducationLevel educationLevel, Set<TrainingProgramCode> trainingPrograms, ExperienceSummary experience, Set<Location> locations, SalaryRange salaryExpectation, Set<WorkArrangement> workArrangements)` — **no gender component** (D4, INV-BC11-19); `JobRequirementProfile(OccupationCode occupation, Set<WeightedSkill> requiredSkills, EducationLevel educationLevel, Set<TrainingProgramCode> trainingPrograms, ExperienceRange experienceRange, Location location, WorkArrangement workArrangement, SalaryRange salaryRange, GenderRequirement genderRequirement)`; `WeightedSkill(SkillCode code, SkillImportance importance, SkillType type)`; `ExperienceSummary(int totalYears, Map<OccupationCode,Integer> yearsByOccupation)`. Nullable components as in BC-09 §5.2/§5.3; `experience == null` means unknown, never 0 (G-XQ-29). Job `trainingPrograms` and seeker languages are empty in Phase 1 (G-XQ-28). They are mapped from BC-09's `contracts.api` views in `infrastructure.adapter` (MR's domain never sees BC-09 types, Foundations §2.2).

### §5.1 `MatchingPolicy` (aggregate root, singleton per platform, versioned)

Modelled as **one** aggregate (id `MatchingPolicyId.PLATFORM`) holding the version history, so a change and the supersession of the previous version happen in one aggregate and one transaction (TD §2 rule 2).

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `enum MatchingPolicyId implements Identifier { PLATFORM }` | singleton |
| `versions` | Entity list | `List<PolicyVersion>` ordered by `number` | append-only (INV-BC11-04) |
| `activeVersion` | derived | `PolicyVersion` | the single `ACTIVE` entry (INV-BC11-03) |

**Entity `PolicyVersion`**

| Element | Java type | Rules |
|---|---|---|
| `number` | `PolicyVersionNumber(int value)` implements `Identifier` | ≥ 1, +1 per change |
| `weights` | `MatchingWeights` | INV-BC11-01 |
| `threshold` | `MatchThreshold` | INV-BC11-02 |
| `shortlistSize` | `ShortlistSize(int value)` | 1–1 000; default 100 (FR-72); unchanged by `adjust` (copied from the active version) |
| `status` | `enum PolicyStatus { ACTIVE, SUPERSEDED }` | |
| `changedBy` | `AdminId`, nullable only for the seed version 1 | `AdminId.value = UserAccountId.value` (G-XQ-12) |
| `changedAt` | `Instant` | |
| `reason` | `String` | non-blank, ≤ 500 chars (seed: "initial policy") |
| `rolledBackFrom` | `PolicyVersionNumber`, nullable | set when created by `rollBack` (points to the restored version) |

**Seed version 1 (G-HQ-04):** SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05 (Σ = 1.00); threshold 60; shortlist size 100.

| Method | Effect | Errors |
|---|---|---|
| `static MatchingPolicy seed(MatchingWeights, MatchThreshold, ShortlistSize, Instant)` | version 1 ACTIVE (seed values above) | – |
| `Result<PolicyVersionNumber> adjust(MatchingWeights w, MatchThreshold t, String reason, AdminId by, Instant now)` | new version n+1 ACTIVE with `w`, `t`, active `shortlistSize`; previous ACTIVE → SUPERSEDED; raises `MatchingPolicyChanged(n+1)` | `MATCHING_REASON_REQUIRED` |
| `Result<PolicyVersionNumber> rollBack(PolicyVersionNumber to, String reason, AdminId by, Instant now)` | new version n+1 with the **values of `to`**, `rolledBackFrom = to`; previous ACTIVE → SUPERSEDED; history unchanged (INV-BC11-04); raises `MatchingPolicyChanged` | `MATCHING_POLICY_VERSION_NOT_FOUND`, `MATCHING_ROLLBACK_TARGET_ACTIVE`, `MATCHING_REASON_REQUIRED` |

### §5.2 `Match` (aggregate root, ID = `jobSeekerId + jobPostingId`)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `record MatchId(JobSeekerId jobSeekerId, JobPostingId jobPostingId) implements Identifier`; `String asKey()` = `"<seekerUuid>:<jobUuid>"` | derived from the pair → recalculation is idempotent (TD D1) |
| `employerId` | Reference | `EmployerId`, nullable | |
| `score` | VO | `MatchScore` | constructed only by `MatchScoringService` |
| `fitInsight` | VO | `FitInsight` | INV-BC11-11 |
| `computedWith` | VO | `ComputationStamp(PolicyVersionNumber policyVersion, int seekerProfileVersion, int preferenceRevision, int jobProfileVersion)` | `preferenceRevision` added so a #6 overlay change is not skipped (G-XQ-30) |
| `state` | VO | `enum MatchState { ABOVE_THRESHOLD, BELOW_THRESHOLD, WITHDRAWN }` | §5.2.a |
| `computedAt` | attr | `Instant` | |

| Method | Effect |
|---|---|
| `static Match compute(MatchId, EmployerId, ScoringResult r, MatchThreshold t, Instant now)` | new match; state from score vs threshold; raises `MatchCrossedThreshold` if ABOVE (new → ABOVE is a crossing) |
| `void recalculate(ScoringResult r, MatchThreshold t, Instant now)` | if `r.stamp().equals(computedWith)` **and** state ≠ WITHDRAWN → no change (INV-BC11-12); else replaces score/insight/stamp and sets state; raises `MatchCrossedThreshold` iff `NotificationWorthinessPolicy.shouldPublish(old, new)` |
| `void withdraw(Instant now)` | state → WITHDRAWN (score kept for audit, never shown); no event |

**§5.2.a `MatchState`**

```mermaid
stateDiagram-v2
    [*] --> ABOVE_THRESHOLD: compute [overall >= threshold] / MatchGenerated
    [*] --> BELOW_THRESHOLD: compute [overall < threshold]
    BELOW_THRESHOLD --> ABOVE_THRESHOLD: recalculate [>= threshold] / MatchGenerated
    ABOVE_THRESHOLD --> BELOW_THRESHOLD: recalculate [< threshold]
    ABOVE_THRESHOLD --> WITHDRAWN: withdraw
    BELOW_THRESHOLD --> WITHDRAWN: withdraw
    WITHDRAWN --> ABOVE_THRESHOLD: recalculate [eligible, >= threshold] / MatchGenerated
    WITHDRAWN --> BELOW_THRESHOLD: recalculate [eligible, < threshold]
```

### §5.3 `Shortlist` (aggregate root, ID = `jobPostingId`)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `JobPostingId` | `shortlistId` in #15 = this UUID |
| `employerId` | Owner | `EmployerId` (non-null; partner jobs have no shortlist) | |
| `entries` | Entity list | `List<ShortlistEntry>`; `ShortlistEntry(JobSeekerId jobSeekerId, EntryOrigin origin, Integer rankAtGeneration /*null for MANUAL*/, Instant addedAt, UserAccountId addedBy /*null for GENERATED*/)`; `enum EntryOrigin { GENERATED, MANUAL }` | INV-BC11-13…16 |
| `manuallyRemoved` | VO set | `Set<JobSeekerId>` | never re-added by the generator (INV-BC11-15) |
| `generatedWith` | VO | `GenerationStamp(PolicyVersionNumber policyVersion, Instant generatedAt)`, nullable | |
| `activeView` | attr | `boolean` | false after #27 (archived), true after #22 (EM #27 "drop shortlists from the active view") |

| Method | Effect | Errors |
|---|---|---|
| `static Shortlist open(JobPostingId, EmployerId)` | empty | – |
| `ShortlistRefresh regenerate(List<JobSeekerId> rankedEligible, ShortlistSize size, PolicyVersionNumber pv, Instant now)` | drops all GENERATED entries, then appends up to `size` seekers from `rankedEligible` skipping MANUAL entries and `manuallyRemoved`, with `rankAtGeneration` = position (1-based) in `rankedEligible`; returns `ShortlistRefresh(int generatedCount, Set<JobSeekerId> newlyAdded)`; raises `ShortlistRegenerated(candidateCount, newlyAdded)` if first generation or `newlyAdded` non-empty (BC11-Q13) | – |
| `Result<Void> addManual(JobSeekerId s, UserAccountId by, Instant now)` | adds MANUAL entry; if s is GENERATED → converted to MANUAL (keeps `addedAt`); removes s from `manuallyRemoved` | `MATCHING_ALREADY_ON_SHORTLIST` (already MANUAL) |
| `Result<Void> removeManual(JobSeekerId s)` | removes the entry (any origin) and adds s to `manuallyRemoved` | `MATCHING_NOT_ON_SHORTLIST` |
| `boolean dropSeeker(JobSeekerId s)` | system removal (private, deactivated, INV-BC11-17); not added to `manuallyRemoved` | – |
| `void forgetSeeker(JobSeekerId s)` | purge: removes from `entries` **and** `manuallyRemoved` | – |
| `void setActiveView(boolean)` | | – |

### §5.4 `TalentPool` (aggregate root, ID = `employerId`)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `EmployerId` | `talentPoolId` in #17 = this UUID |
| `members` | Entity list | `List<TalentPoolMember>`; `TalentPoolMember(JobSeekerId jobSeekerId, Instant addedAt, UserAccountId addedBy)` | at most once per seeker |

| Method | Effect | Errors |
|---|---|---|
| `Result<Void> add(JobSeekerId s, UserAccountId by, Instant now)` | adds; raises `CandidateSaved(employerId, s)` → #17 | `MATCHING_ALREADY_IN_TALENT_POOL` |
| `Result<Void> remove(JobSeekerId s)` | removes (no published event) | `MATCHING_NOT_IN_TALENT_POOL` |
| `boolean dropSeeker(JobSeekerId s)` | system removal on private (#7) or deletion (#8) (US-48 AC3) | – |

Deactivated seekers (#9) stay in the pool but are hidden at read time by `CandidateVisibilityPolicy` (US-16 AC2, US-27 AC1), so they reappear after `JobSeekerReactivated` (#48, G-EV-01). Size note TD §5.2: split per membership later if pools grow large.

### §5.5 `JobQualificationRequirement` (aggregate root, ID = `jobPostingId`)

| Element | Java type | Rules |
|---|---|---|
| `id` | `JobPostingId` | |
| `employerId` | `EmployerId` | owner (INV-BC11-24) |
| `minEducationLevel` | `EducationLevel`, nullable | |
| `minYearsExperience` | `Integer`, nullable | 0–60 else `MATCHING_INVALID_QUALIFICATION` |
| `mandatorySkills` | `Set<SkillCode>` | ≤ 30; each **active** taxonomy code at set time (INV-BC11-25) |
| `updatedAt`, `updatedBy` | `Instant`, `UserAccountId` | |

`Result<Void> replace(EducationLevel, Integer, Set<SkillCode>, Set<SkillCode> activeCodes, UserAccountId by, Instant now)`; `boolean isSatisfiedBy(SeekerMatchingProfile p)` (spec `QualificationRequirementSpec`, §7). All-empty requirement = no filter. Raises internal `QualificationRequirementChanged(jobPostingId)` → shortlist refresh task.

### §5.6 `Recommendation` (aggregate root)

| Element | Java type | Rules |
|---|---|---|
| `id` | `RecommendationId(UUID value)` | |
| `jobSeekerId`, `jobPostingId` | IDs | |
| `reason` | `RecommendationReason(ReasonType type, List<MatchingCriterion> topCriteria)`; `enum ReasonType { CONTENT_BASED, COLLABORATIVE, SAVED_SEARCH }` | `topCriteria` = up to 3 criteria with the highest weighted contribution, ties by enum order; `SAVED_SEARCH` unused in Phase 1 (BC11-Q16) |
| `channel` | `enum RecommendationChannel { IN_APP, WEEKLY_DIGEST }` | |
| `state` | `enum RecommendationState { ISSUED, VIEWED, APPLIED, DISMISSED }` | forward only (§5.6.a) |
| `matchScoreAtIssue` | `int` | 0–100 |
| `batchWeek` | `LocalDate`, nullable | Monday of the ISO week; non-null iff `WEEKLY_DIGEST` |
| `issuedAt`, `stateChangedAt` | `Instant` | |

**§5.6.a `RecommendationState`**

```mermaid
stateDiagram-v2
    [*] --> ISSUED
    ISSUED --> VIEWED: markViewed
    ISSUED --> APPLIED: markApplied (#40)
    VIEWED --> APPLIED: markApplied (#40)
    ISSUED --> DISMISSED: dismiss
    VIEWED --> DISMISSED: dismiss
    APPLIED --> [*]
    DISMISSED --> [*]
```

Any backward or terminal-leaving transition → `MATCHING_RECOMMENDATION_INVALID_TRANSITION`; repeating the current state (e.g. `markViewed` on VIEWED) is a no-op success.

### §5.7 Value objects (summary)

| VO | Java declaration | Rules |
|---|---|---|
| `MatchingCriterion` | `enum { SKILLS, EDUCATION, TRAINING, LOCATION, EXPERIENCE, SALARY }` | exactly six (FR-71) |
| `MatchingWeights` | `record MatchingWeights(Map<MatchingCriterion, BigDecimal> values)`; `static Result<MatchingWeights> of(Map<…>)`; `BigDecimal weightOf(MatchingCriterion)` | all 6 keys present; each 0 ≤ w ≤ 1, scale ≤ 4; Σ = 1.0000 exactly (`compareTo`); else `MATCHING_INVALID_WEIGHTS` (INV-BC11-01) |
| `MatchThreshold` | `record MatchThreshold(int value)`; `of(int)` | 0–100 else `MATCHING_INVALID_THRESHOLD` |
| `ShortlistSize` | `record ShortlistSize(int value)` | 1–1 000 else `MATCHING_INVALID_SHORTLIST_SIZE` |
| `CriterionResult` | `record CriterionResult(MatchingCriterion criterion, CriterionStatus status, Integer score /* 0–100, null unless SCORED */)`; `enum CriterionStatus { SCORED, UNKNOWN, NOT_APPLICABLE }` | `score != null` ⇔ `SCORED` |
| `MatchScore` | `record MatchScore(int overall, Map<MatchingCriterion, CriterionResult> breakdown)` | `overall` 0–100; breakdown has all 6 criteria; package-private factory used only by `MatchScoringService` |
| `FitInsight` | `record FitInsight(List<InsightItem> strengths, List<InsightItem> gaps, OverallFit overallFit)`; `record InsightItem(MatchingCriterion criterion, SkillCode skillCode /*nullable; skills only*/, TrainingProgramCode trainingProgram /*nullable*/)`; `enum OverallFit { STRONG, GOOD, PARTIAL }` | items reference criteria/codes only, never personal values (INV-BC11-11) |
| `ScoringResult` | `record ScoringResult(MatchScore score, FitInsight insight, ComputationStamp stamp)` | output of `MatchScoringService` |
| `CandidateSearchCriteria` | `record CandidateSearchCriteria(Set<SkillCode> skills, EducationLevel minEducation, Set<TrainingProgramCode> trainingPrograms, Integer minYearsExperience, Set<String> governorateCodes, String availability, JobPostingId forJob /*nullable*/)` | at least one filter; `skills` ≤ 20; `availability` non-null → `MATCHING_AVAILABILITY_NOT_SUPPORTED` (not in Phase 1, BC11-Q10) (FR-93, US-47) |
| `GenderRequirement` | `enum { MALE, FEMALE }` | carried from BC-09 for display only; never a scoring input and never a filter (G-HQ-05) |

---

## §6 Invariants

| ID | Rule | Enforced by | Trace |
|---|---|---|---|
| INV-BC11-01 | Every criterion has a weight; weights are ≥ 0 and sum to exactly 1.0. | `MatchingWeights.of` | TD §5.2 MP inv 1, FR-71, FR-78, US-59 AC2 |
| INV-BC11-02 | `0 ≤ threshold ≤ 100`. | `MatchThreshold.of` | TD MP inv 2, FR-75, US-59 AC1 |
| INV-BC11-03 | Exactly one policy version is `ACTIVE` at any time. | `MatchingPolicy` + partial unique index | TD MP inv 3 |
| INV-BC11-04 | Every change creates a new version; rollback creates a **new** version with the old values; history is never rewritten or deleted. | `MatchingPolicy.adjust/rollBack` | TD MP inv 4, US-59 AC4 |
| INV-BC11-05 | A match is `ABOVE_THRESHOLD` iff `score.overall ≥ threshold` of the policy version it was computed with (and it is not withdrawn). | `Match.compute/recalculate` | TD Match inv 1, FR-75 |
| INV-BC11-06 | A match is `WITHDRAWN` whenever the seeker is not active (deactivated, #9) or deleted, or the job is not recommendable. A withdrawn match is never shown to anyone. Reactivation (#48) or a renewed recommendable job recalculates it. | `MatchRecalculator`, read queries | TD Match inv 2, US-27 AC1, US-43 AC4, G-EV-01 |
| INV-BC11-07 | A **private** seeker's matches are not withdrawn (job recommendations continue, US-15 AC3) but the seeker is excluded from every employer-facing ranking, search, shortlist and talent pool view (`CandidateVisibilityPolicy`, checked at ranking **and** at read time). | `CandidateVisibilityPolicy` | FR-94, US-15 AC2/AC3, US-43 AC4, US-47 AC2, TD §5.5 (BC11-Q04) |
| INV-BC11-08 | Only jobs at or above the threshold are recommended to a seeker; only Candidates at or above the threshold are ranked for an employer. Below-threshold scores are exposed **only** as display percentages in `RankedResultsReader.matchPercentages` (G-XQ-31). | `JobRanker`, `CandidateRanker`, `RankedResultsReader` | US-25 AC3, US-43 AC3, FR-75, G-XQ-31 |
| INV-BC11-09 | Jobs are ordered from highest to lowest ranking key; Candidates from highest to lowest overall score; ties broken by ID ascending (deterministic). | `JobRanker`, `CandidateRanker` | US-25 AC2, US-43 AC1, FR-76, FR-77 |
| INV-BC11-10 | `MatchScore.overall` is the weighted mean of the **known** criterion scores under the policy weights, rounded half-up; `UNKNOWN` and `NOT_APPLICABLE` criteria are excluded (neutral), never scored as 0 or guessed (G-XQ-29). | `MatchScoringService`, `NoInferencePolicy` | TD §5.3, §5.5, US-27 AC2, US-25 AC1, G-XQ-29 |
| INV-BC11-11 | `FitInsight` contains only criteria and taxonomy codes; it never contains data the seeker has not provided; `SALARY` appears only if the seeker provided a salary expectation. | `MatchScoringService` | TD Match inv 3, US-45 AC2/AC3 |
| INV-BC11-12 | Recalculation with the same (policy, seeker profile, preference revision, job profile) versions gives the same result and no event (deterministic scoring; duplicate events harmless). | `MatchScoringService` (pure), `Match.recalculate` | TD Match inv 4, TD §2 rule 5 |
| INV-BC11-13 | Generated shortlist entries ≤ `shortlistSize` of the active policy. | `Shortlist.regenerate` | TD SL inv 1, US-44 AC1, FR-72 |
| INV-BC11-14 | A seeker appears at most once in a shortlist. | `Shortlist` | TD SL inv 2 |
| INV-BC11-15 | Manual entries survive regeneration; a refresh replaces only `GENERATED` entries; manually removed seekers are not re-added by the generator. | `Shortlist.regenerate` | TD SL inv 3, US-44 AC3, D2 |
| INV-BC11-16 | Only users of the owning employer (`EMPLOYER_OWNER`/`EMPLOYER_RECRUITER` with membership `employerId` = shortlist `employerId`) can change or read a shortlist. | command/query handlers + `EmployerMembershipPort` | TD SL inv 4, Foundations §8.3 |
| INV-BC11-17 | Entries for seekers who become private or deactivated are removed from shortlists (event-driven, one shortlist per transaction via `SEEKER_CLEANUP`); deleted seekers are removed by the purge. Until the cleanup task has run, read-time filtering by `CandidateVisibilityPolicy` hides them. | `OnProfileVisibilityChanged`, `OnJobSeekerDeactivated`, `SeekerCleanupHandler`, purge | TD SL inv 5, US-16 AC2/AC3, G-XQ-19 |
| INV-BC11-18 | A seeker appears at most once in a talent pool; the pool is visible only to users of the owning employer; a seeker who becomes private or is deleted is removed automatically. | `TalentPool` + handlers | TD TP inv 1–3, US-48 AC2/AC3 |
| INV-BC11-19 | Gender is never a scoring input: neither `SeekerMatchingProfile` nor `ScoringInput` has a gender component, and `MatchScoringService` ignores `JobRequirementProfile.genderRequirement`. | `FairnessPolicy` (structural) | TD §5.5, D4, NFR-158, US-27 AC3 |
| INV-BC11-20 | A job's `GenderRequirement` is **carried for display only**: it never filters a Candidate, never lowers a score and never affects ranking, recommendation, search or shortlist generation (G-HQ-05; legal reading to be confirmed by MoL/PEF). | `CandidateRanker`, `CandidateSearch`, `ShortlistGenerator` (no gender input) | TD §5.5, US-27 AC3, Q-DOM-08, G-HQ-05 |
| INV-BC11-21 | The preference **boost** (`PreferenceConstraintPolicy`) only re-ranks and never changes the displayed match percentage; empty preferences never block or lower a recommendation. Preference values that are also profile data (salary expectation, locations, work arrangements) feed the scoring criteria through the overlay (G-XQ-30), so a #6 may change the percentage via those criteria. | `PreferenceConstraintPolicy`, `SeekerMatchingView.seekerInput()` | FR-89, US-14 AC2/AC3, US-25 AC4, G-XQ-30 |
| INV-BC11-22 | `MatchGenerated` (#14) is published only when a match crosses into `ABOVE_THRESHOLD` (new, from BELOW or from WITHDRAWN), never on a recalculation that stays above. | `NotificationWorthinessPolicy` | TD §5.5, EM §5 |
| INV-BC11-23 | A per-job qualification requirement applies only to that job and never changes the platform policy; Candidates who do not satisfy it are excluded from that job's ranked Candidates and generated shortlist. | `JobQualificationRequirement`, `CandidateRanker`, `ShortlistGenerator` | TD JQR inv 1, US-46 AC2/AC3 |
| INV-BC11-24 | Only the owning employer can set a job's qualification requirement. | `SetJobQualificationRequirementHandler` | TD JQR inv 2 |
| INV-BC11-25 | Mandatory skills must be active taxonomy codes when set. | handler + `TaxonomyCodeChecker` | TD JQR inv 3 |
| INV-BC11-26 | Recommendation state only moves forward. | `Recommendation` | TD §5.2 Rec inv |
| INV-BC11-27 | Behavior signals are stored and used only while the seeker's behavior consent is given (default off); withdrawing consent deletes the seeker's `BehaviorProfile` and stops collaborative scoring immediately. | `BehaviorConsentPolicy`, `OnBehaviorConsentChanged`, `OnBehaviorSignalRecorded` | US-27 AC4, Q-GAP-08, EM #47, NFR-39–40 |
| INV-BC11-28 | Deactivated or deleted seekers receive no recommendations (in-app, ranked results, weekly). | `JobRecommender`, `RankedResultsReader`, weekly batch | US-27 AC1 |
| INV-BC11-29 | The scoring loop reads only local data (projections + active policy); no call to another module happens during `MatchScoringService` or ranking. | design + ArchUnit (no port call inside `domain.service`) | NFR-03, TD D8 |
| INV-BC11-30 | After `PurgeSeekerData`, no `Match`, `Recommendation`, `SeekerMatchingView`, `BehaviorProfile`, `MatchOutcome`, shortlist entry/removed mark, talent pool member or pending task of the seeker remains, and one `SeekerDataPurged(context = PurgeContext.MR)` is published per processed #8. All of it happens in **one** transaction (named exception, G-XQ-19). The ack record is built by the subscriber, never by the command handler (R10). | `PurgeSeekerDataHandler` (deletes) + `OnAccountDeletionRequested` (publishes #46) | US-16 AC3, NFR-33, NFR-37, TD §16.1, G-XQ-19 |
| INV-BC11-31 | Employer-facing results contain no contact details or names; MR stores none. Display data is joined by the front-end from the BC-04 employer-facing profile read (G-XQ-33). | projections + DTOs | US-47 AC3, NFR-39, G-XQ-33 |
| INV-BC11-32 | Only `MATCHING_POLICY_OWNER` (with MFA, enforced by BC-14 and re-checked through kernel `CurrentUser.actor()`) can adjust or roll back the policy; `changedBy` must equal `AdminId.forUserAccount(actor.userAccountId())`. | `MatchingPolicyAdminApi` adapter + handler | US-59, NFR-22, G-XQ-14 |
| INV-BC11-33 | Education is one weighted criterion, never a hard filter in seeker-side ranking: a job whose education requirement the seeker does not meet can still be recommended if the overall score reaches the threshold (education shown as a gap). | `JobRanker`, `MatchScoringService` | US-12 AC2, FR-08 |
| INV-BC11-34 | Every accepted `SearchCandidates` publishes exactly one `CandidateSearchPerformed` (#52) in the same transaction, also when the result is empty; a rejected search (validation, authorization) publishes nothing. #52 carries no seeker data (no seeker IDs, no profile values). | `SearchCandidatesHandler` | US-47 AC4, FR-117, G-EV-05 |
| INV-BC11-35 | Multi-aggregate writes happen only in the named exceptions: one recalculation chunk (≤ 200 `Match` aggregates of one seeker or one job) and the seeker purge. Every other command writes one aggregate per transaction (projections are not aggregates). | handlers, `RecalculationWorker`, reviewer | G-XQ-19, Foundations §6.2 |
| INV-BC11-36 | **Purge guard.** The #8 purge transaction inserts `purged_seeker(job_seeker_id, purged_at)` (ID only). Afterwards every seeker-keyed event handler (#6, #7, #9, #12, #37, #40, #42, #47, #48) and every `SEEKER` / `SEEKER_CLEANUP` task for that seeker returns `Success` without creating a `SeekerMatchingView`, `Match`, `Recommendation`, `BehaviorProfile`, `MatchOutcome` or task row (DEBUG log with IDs). A job-keyed task skips tombstoned seekers. A repeated #8 still re-acks (INV-30). | `PurgedSeekerGuard` in each subscriber, `RecalculationWorker` | NFR-37, US-16 AC3, Saga Catalog §2.5 |

---

## §7 Domain services, policies, specifications, factories

Package `org.jobsite.matching.domain.service` / `.policy`. All are **pure** (no I/O); data is passed in by the application layer. Slice 0 MUST contain every row below plus all aggregates (BUILD_ORCHESTRATOR §4).

### §7.1 `MatchScoringService` — **Calculate Match Score**

```java
public interface MatchScoringService {
    ScoringResult calculate(ScoringInput seeker, JobRequirementProfile job, int jobProfileVersion, PolicyVersion policy);
}
public record ScoringInput(SeekerMatchingProfile profile, int profileVersion, int preferenceRevision) {}   // overlay applied; no gender component
public final class RuleBasedMatchScoringService implements MatchScoringService { ... }  // Phase 1 implementation
```

Pure function, no I/O (TD §5.4). The algorithm is TBD in SRS App. B, so the interface is stable and the implementation pluggable; Phase 1 uses the rules below (**accepted at G0, G-HQ-03; MPO may tune**). For each criterion: if the job states no requirement → `NOT_APPLICABLE`; else if the seeker has no data → `UNKNOWN` (`NoInferencePolicy`, G-XQ-29); else `SCORED`.

| Criterion | NOT_APPLICABLE when | UNKNOWN when | Score (0–100, integers, half-up) | Strength / gap items |
|---|---|---|---|---|
| `SKILLS` | job `requiredSkills` empty | seeker `skills` empty | `100 × Σ w(k matched) / Σ w(k)` over job skills; `w(REQUIRED)=2`, `w(PREFERRED)=1`; matched = same `SkillCode` (active or retired) | strength per matched job skill (with `skillCode`); gap per unmatched `REQUIRED` skill |
| `EDUCATION` | job `educationLevel` null | seeker `educationLevel` null | seeker rank ≥ job rank → 100; else `max(0, 100 − 50 × (jobRank − seekerRank))` | strength if 100, else gap |
| `TRAINING` | job `trainingPrograms` empty (**always** in Phase 1, G-XQ-28) | seeker `trainingPrograms` empty | `100 × |∩| / |job set|` | strength per matched program; gap per missing |
| `LOCATION` | job `ONLINE` or job `location` null | seeker `locations` (after overlay) empty | best over seeker locations: same governorate and (either locality null or equal) → 100; same governorate, different locality → 75; else 0 | strength if ≥ 75; gap if 0 |
| `EXPERIENCE` | job `experienceRange` null or its `minYears` null | seeker `experience` null (unknown, never 0) | `years` = seeker `yearsByOccupation[job.occupation]` if present, else `totalYears`; `years ≥ min` → 100, else `round(100 × years / min)` | strength if 100, else gap |
| `SALARY` | job `salaryRange` null or both bounds null | seeker `salaryExpectation` (after overlay) null/both bounds null, **or** currencies differ | `sMin` = seeker min (else max); `jMax` = job max (else min); `sMin ≤ jMax` → 100; else `max(0, round(100 − 100 × (sMin − jMax) / jMax))` | strength if 100; gap if < 100; **never** an item when UNKNOWN (US-45 AC2) |

`overall = round_half_up( Σ_{c ∈ SCORED} w_c × s_c / Σ_{c ∈ SCORED} w_c )`; if no criterion is `SCORED` or the sum of their weights is 0 → `overall = 0`. `OverallFit`: `STRONG` if `overall ≥ max(80, threshold)`, `GOOD` if `overall ≥ threshold`, else `PARTIAL`. Languages and `genderRequirement` are not inputs (six criteria only; `FairnessPolicy`). Output stamp = `(policy.number, seeker.profileVersion, seeker.preferenceRevision, jobProfileVersion)`.

### §7.2 Other services, policies and specifications

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `CandidateVisibilityPolicy` | Policy | `boolean isPossibleCandidate(SeekerMatchingView v)` | `v.active() && v.visibleToEmployers()`. Applied at ranking **and** at read time in every employer-facing query (defense in depth) (TD §5.5, FR-94) |
| `FairnessPolicy` | Policy | `static void assertNoProtectedAttributes(Class<?> scoringInputType)` | Gender is never a scoring input (structural, INV-19) and never a filter (INV-20, G-HQ-05). There is no `admits` method: no ranking, search or shortlist step receives `genderRequirement`. The same rule applies to any protected attribute added later (TD §5.5) |
| `NoInferencePolicy` | Policy | `CriterionStatus statusFor(boolean jobRequires, boolean seekerHasData)` | `!jobRequires` → `NOT_APPLICABLE`; `!seekerHasData` → `UNKNOWN`; else `SCORED` (US-27 AC2, G-XQ-29) |
| `NotificationWorthinessPolicy` | Policy | `boolean shouldPublish(MatchState before /*null = new*/, MatchState after)` | `after == ABOVE_THRESHOLD && before != ABOVE_THRESHOLD` (TD §5.5) |
| `PreferenceConstraintPolicy` | Policy | `int preferenceBoost(JobPreference p, JobRequirementProfile j)` | +5 per satisfied non-empty preference: location (job governorate ∈ preferred governorates, or job `ONLINE` and `ONLINE` preferred), salary (ranges overlap, same currency), work arrangement (job arrangement ∈ preferred). Empty preference part or no #6 → 0. Never negative, never a filter, never part of the percentage (FR-89, US-14 AC3). Accepted at G0 (BC11-Q16) |
| `BehaviorConsentPolicy` | Policy | `boolean mayUseBehavior(SeekerMatchingView v)` | `v.behaviorConsent()` (default false) |
| `QualificationRequirementSpec` | Specification | `boolean isSatisfiedBy(JobQualificationRequirement r, SeekerMatchingProfile p)` | all set minimums hold: education `isAtLeast`; years (`totalYears`) ≥ min; seeker skills ⊇ mandatory. **Unknown seeker data does not satisfy a set minimum** (G-XQ-29, BC11-Q15). Empty requirement → true |
| `JobRanker` | Domain service | `List<RankedJob> rankJobs(List<Match> seekerMatches, Map<JobPostingId, JobMatchingView> jobs, JobPreference pref, Set<JobPostingId> dismissed)`; `RankedJob(JobPostingId id, int matchPercentage, int rankingKey, OverallFit fit)` | keep `ABOVE_THRESHOLD` matches whose job is `recommendable()` and not dismissed; `rankingKey = overall + preferenceBoost`; sort by `rankingKey` desc, `overall` desc, `jobPostingId` asc. No education filter (INV-33) (FR-76) |
| `CandidateRanker` | Domain service | `List<RankedCandidate> rankCandidates(List<Match> jobMatches, Map<JobSeekerId, SeekerMatchingView> seekers, Optional<JobQualificationRequirement> req)`; `RankedCandidate(JobSeekerId id, MatchScore score, FitInsight insight)` | keep `ABOVE_THRESHOLD`, `CandidateVisibilityPolicy`, `QualificationRequirementSpec`; no gender input (INV-20); sort `overall` desc, `jobSeekerId` asc (FR-77, FR-91) |
| `JobRecommender` | Domain service | `List<RecommendedJob> recommend(List<RankedJob> ranked, Map<JobPostingId, Integer> collaborativeScores, boolean consent, int limit)`; `RecommendedJob(JobPostingId id, int matchPercentage, int combinedScore, RecommendationReason reason)` | `combined = consent ? round(0.8 × match + 0.2 × collab) : match` (collab 0–100, missing = 0); only jobs already in `ranked` (threshold holds, INV-08); reason `COLLABORATIVE` if `consent && collab ≥ 50` and `0.2 × collab > 0.8 × (match − threshold)`, else `CONTENT_BASED`; `topCriteria` from the match breakdown. Sorted by `combined` desc, then `RankedJob` order (FR-85, FR-87, FR-88). Accepted at G0 (BC11-Q16) |
| `CollaborativeScorer` | Domain service | `Map<JobPostingId, Integer> score(BehaviorProfile self, List<BehaviorProfile> neighbours)` | neighbours = consenting seekers sharing ≥ 1 engaged job with `self`; raw(job) = Σ neighbour weight on jobs `self` has not engaged; normalized to 0–100 by the max raw; empty when `self` has no signals |
| `CandidateRecommender` | Domain service | `List<RankedCandidate> recommend(JobPostingId job, …)` | = `CandidateRanker` output, first page (FR-86, FR-90) |
| `CandidateSearch` | Domain service | `CandidateSearchResult search(CandidateSearchCriteria c, List<SeekerMatchingView> pool, Map<JobSeekerId, Match> matchesForJob /*empty if no forJob*/, int page, int size)`; `CandidateSearchResult(List<CandidateHit> hits, long totalHits)`; `CandidateHit(JobSeekerId id, int matchedSkillCount, Integer matchPercentage)` | only `CandidateVisibilityPolicy` seekers; all given filters must hold (skills: all; training: all; education `isAtLeast`; years ≥ min, unknown fails; any location in the governorates); order: with `forJob` by match % desc (no match → last), else `matchedSkillCount` desc; then `jobSeekerId` asc (FR-93, US-47). `totalHits` feeds #52 `resultCount` |
| `ShortlistGenerator` | Domain service | `List<JobSeekerId> eligibleRanking(List<RankedCandidate> ranked)` | ranked Candidates (already filtered by `CandidateRanker`, incl. qualification requirement) in order; `Shortlist.regenerate` applies size, manual and removed rules |
| `MatchingPolicyFactory` | Factory | `MatchingPolicy seedDefault(Instant now)` | seed values G-HQ-04 (§5.1) |

---

## §8 Events

Envelope: Tactical §2.1 / Foundations §6.1. Records in `org.jobsite.matching.contracts.events`, `@IntegrationEventType(name, version = 1, aggregateType)`. **Versioning: additive-only** (Q-PROC-01, decided at G0; Foundations §6.5). ID components use kernel typed IDs (Foundations §3.8, G-XQ-44).

### §8.1 Published

| Event (#) | `aggregateType` | Trigger | Payload record (Java types) | `aggregateId()` |
|---|---|---|---|---|
| `MatchGenerated` (#14) | `Match` | `RecalculateMatchesForSeeker` / `RecalculateCandidatesForJob` / re-rank, on a threshold **crossing** only | `MatchGenerated(String matchId /* "seekerUuid:jobUuid" */, JobSeekerId jobSeekerId, JobPostingId jobPostingId, int matchScore)` | `matchId` (composite, Foundations §5.4) |
| `ShortlistGenerated` (#15) | `Shortlist` | `GenerateShortlist`, first generation or new seekers added (BC11-Q13) | `ShortlistGenerated(UUID shortlistId /* = jobPostingId */, JobPostingId jobPostingId, EmployerId employerId, int candidateCount)` | `jobPostingId` |
| `WeeklyRecommendationsIssued` (#16) | `Recommendation` | `IssueWeeklyRecommendationsForSeeker` (≥ 1 recommendation) | `WeeklyRecommendationsIssued(JobSeekerId jobSeekerId, List<UUID> recommendationIds)` | `jobSeekerId` |
| `CandidateAddedToTalentPool` (#17) | `TalentPool` | `AddCandidateToTalentPool` | `CandidateAddedToTalentPool(UUID talentPoolId /* = employerId */, EmployerId employerId, JobSeekerId jobSeekerId)` | `employerId` |
| `MatchingWeightsChanged` (#18) | `MatchingPolicy` | `AdjustMatchingPolicy`, `RollBackMatchingPolicy` | `MatchingWeightsChanged(int weightsVersion, int threshold, AdminId changedBy, Map<String, BigDecimal> weights, String reason, Integer rolledBackFromVersion /* nullable */)` — all six fields are **version 1** fields (G-XQ-08) and match the re-synced EM #18 payload column (`weightsVersion, threshold, changedBy` + `weights, reason, rolledBackFromVersion`) | `"PLATFORM"` |
| `CandidateSearchPerformed` (#52) | `CandidateSearch` (label; no MR aggregate) | `SearchCandidates` accepted (INV-BC11-34) | `CandidateSearchPerformed(EmployerId employerId, UserAccountId searchedBy, JobPostingId jobPostingId /* nullable = forJob */, List<String> skillCodes /* the search's skill filter, may be empty */, int resultCount /* totalHits */)` — no seeker data; outside the purge scope (G-EV-05) | `employerId` |
| `SeekerDataPurged` (#46) | `JobSeeker` | subscriber `OnAccountDeletionRequested` after `PurgeSeekerData` succeeded, in the same transaction | **imported** record `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)`; published with `PurgeContext.MR`, `purgedAt` from `Clock`. Built in `application.subscriber` only; the command handler never references BC-04 contract types (R10, orchestrator note). No copy in BC-11 (G-XQ-01, R25) | `jobSeekerId` |

Internal domain events (not published): `MatchCrossedThreshold`, `ShortlistRegenerated`, `CandidateSaved`, `MatchingPolicyChanged`, `QualificationRequirementChanged`, `ShortlistEntryAdded/Removed` (TD: "internal events, logged by ACT" — no Event Map entry, so not published; employer search activity is covered by #52).

### §8.2 Consumed

| Event (#) | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|
| `SeekerMatchingProfileUpdated` (#12) | BC-09 | `RefreshSeekerProjection(jobSeekerId, profileVersion)`: load view via `MatchingProfileSource`; upsert if newer; set `active=true`; enqueue `SEEKER` recalculation task | inbox `eventId` + `profileVersion` monotonic |
| `JobRequirementProfileUpdated` (#13) | BC-09 | `RefreshJobProjection(jobPostingId, profileVersion)`; enqueue `JOB` recalculation task | inbox + `profileVersion` |
| `JobPreferencesChanged` (#6) | BC-04 | `ApplyJobPreferences(jobSeekerId, preference, occurredAt)`: store, `preferenceRevision + 1`; enqueue `SEEKER` task (overlay, G-XQ-30); the in-app ranking boost reflects it immediately (US-14 AC2) | inbox; ignored if `occurredAt` ≤ `preferenceChangedAt` |
| `ProfileVisibilityChanged` (#7) | BC-04 | `ChangeSeekerVisibility(jobSeekerId, visible)`; `PRIVATE` → enqueue `SEEKER_CLEANUP` (drop from all shortlists and talent pools, one aggregate per transaction; INV-17, 18); `PUBLIC` → enqueue `SHORTLIST` tasks for the jobs of the seeker's `ABOVE_THRESHOLD` matches | inbox; state-based (set, not toggle) |
| `AccountDeletionRequested` (#8) | BC-04 | `OnAccountDeletionRequested` sends `PurgeSeekerData(jobSeekerId)` (deletes and writes the `purged_seeker` tombstone) and, on success, publishes #46 (`PurgeContext.MR`) in the same transaction. Unknown or already purged seeker → `Success` + ack (Saga R-SAGA-2) | inbox; purge idempotent; ack per processed #8 |
| `JobSeekerDeactivated` (#9) | BC-04 | `DeactivateSeeker(jobSeekerId)`: `active=false`; enqueue `SEEKER` task (recalculation of an inactive seeker withdraws all its matches, chunked) and `SEEKER_CLEANUP` (drop from shortlists) | inbox; state-based |
| `JobSeekerReactivated` (#48) | BC-04 | `ReactivateSeeker(jobSeekerId)`: `active=true`; enqueue `SEEKER` task (withdrawn matches are recalculated, crossings publish #14, changed jobs get `SHORTLIST` tasks); talent pool membership becomes visible again at read time (G-EV-01) | inbox; state-based |
| `BehaviorConsentChanged` (#47) | BC-04 | `ChangeBehaviorConsent(jobSeekerId, consentGiven, changedAt)`; false → delete `BehaviorProfile` rows | inbox; last write by `changedAt` |
| `JobPublished` (#22) | BC-07 | `MarkJobRecommendable(jobPostingId, employerId)`: `statusRecommendable=true`, `employerActive=true`, `archived=false`; shortlist active view on; enqueue `JOB` task (upsert, Q-GAP-04; EM subscriber, G-XQ-07) | inbox; state-based |
| `JobPaused` (#25), `JobExpired` (#26), `JobSuspended` (#28) | BC-07 | `MarkJobNotRecommendable(jobPostingId, cause)`: `statusRecommendable=false`; enqueue `JOB_WITHDRAW` task | inbox; state-based |
| `JobArchived` (#27) | BC-07 | as above + `archived=true` + enqueue `SHORTLIST_VIEW` task (`activeView=false`) | inbox |
| `EmployerDeactivated` (#21d) | BC-05 | `DeactivateEmployerJobs(employerId)`: `employerActive=false` for all its jobs; `JOB_WITHDRAW` tasks ("stop candidate recommendations") | inbox |
| `EmployerReactivated` (#51) | BC-05 | `ReactivateEmployerJobs(employerId)`: `employerActive=true` for all its jobs; enqueue `JOB` tasks for jobs that are now `recommendable()` (usually none, because BC-07 paused them; they return with #22) (G-EV-04) | inbox; state-based |
| `BehaviorSignalRecorded` (#37) | BC-10 | `RecordBehaviorSignal(jobSeekerId, jobPostingId, signalType, weight, occurredAt)` — `double weight` (XR-40); ignored unless consent (INV-27); `jobPostingId` null → ignored | inbox; additive aggregate guarded by inbox dedupe |
| `JobApplied` (#40) | BC-13 | `RecordApplication(applicationId, jobSeekerId, jobPostingId, appliedAt = envelope occurredAt)` (XR-41): open `Recommendation`s of the pair → `APPLIED`; `MatchOutcome.appliedAt` (learning feedback) | inbox + `MatchOutcome` PK |
| `CandidateHired` (#42) | BC-13 | `RecordHire(applicationId, jobSeekerId, jobPostingId, hiredAt)`: `MatchOutcome.hiredAt`, score/policy snapshot (outcome feedback) | inbox + PK |

Consumed payload records are the publishers' (source of truth, BUILD_ORCHESTRATOR §7.3), with kernel typed IDs after XR-23: BC-04 (`JobPreferencesChanged(JobSeekerId, PreferencesPayload)`, `ProfileVisibilityChanged(JobSeekerId, String visibility)`, `AccountDeletionRequested(JobSeekerId, Instant requestedAt)`, `JobSeekerDeactivated(JobSeekerId, String reason, boolean byAdmin)`, `BehaviorConsentChanged(JobSeekerId, boolean consentGiven, Instant changedAt)`, `JobSeekerReactivated(JobSeekerId jobSeekerId, boolean byAdmin, Instant reactivatedAt)`), BC-07 (`JobPublished(JobPostingId, EmployerId /*nullable*/, PostingSourceType, Instant publishedAt, LocalDate deadline)`, #25–#28 by `jobPostingId`), BC-09 §8.1 (#12, #13), BC-05 (`EmployerDeactivated(EmployerId employerId, String reason)`, `EmployerReactivated(EmployerId employerId, Instant reactivatedAt)`), BC-10 (`BehaviorSignalRecorded(JobSeekerId jobSeekerId, String signalType, JobPostingId jobPostingId /*nullable*/, double weight, Instant occurredAt)`), BC-13 (`JobApplied(UUID applicationId, JobSeekerId jobSeekerId, JobPostingId jobPostingId, EmployerId employerId)`, `CandidateHired(UUID applicationId, JobSeekerId jobSeekerId, JobPostingId jobPostingId, Instant hiredAt)`). If a publisher still ships raw `UUID`s, the subscriber wraps them (wire format identical).

**Purge guard (INV-BC11-36, Saga §2.5).** Every seeker-keyed row above (#6, #7, #9, #12, #37, #40, #42, #47, #48) first checks `purged_seeker`; a tombstoned seeker → `Success`, no state change, no task, no event.

---

## §9 Integration

### §9.1 Events consumed → handler

`org.jobsite.matching.application.subscriber`, `name()` = `"matching.<Class>"`.

| Event | Handler | Event | Handler |
|---|---|---|---|
| #12 | `OnSeekerMatchingProfileUpdated` | #22 | `OnJobPublished` |
| #13 | `OnJobRequirementProfileUpdated` | #25 | `OnJobPaused` |
| #6 | `OnJobPreferencesChanged` | #26 | `OnJobExpired` |
| #7 | `OnProfileVisibilityChanged` | #27 | `OnJobArchived` |
| #8 | `OnAccountDeletionRequested` (sends `PurgeSeekerData`, then `events.publish(new SeekerDataPurged(jobSeekerId, PurgeContext.MR, clock.instant()))`) | #28 | `OnJobSuspended` |
| #9 | `OnJobSeekerDeactivated` | #21d | `OnEmployerDeactivated` |
| #48 | `OnJobSeekerReactivated` | #51 | `OnEmployerReactivated` |
| #47 | `OnBehaviorConsentChanged` | #37 | `OnBehaviorSignalRecorded` |
| #40 | `OnJobApplied` | #42 | `OnCandidateHired` |
| #18 (own) | `OnMatchingWeightsChanged` → enqueue `ALL` re-rank task (background, US-59 AC3) | | |

**Processes** (`org.jobsite.matching.application.process`):

| Class | Trigger | Work |
|---|---|---|
| `RecalculationWorker` | scheduled `fixedDelay` 200 ms; tasks from `recalculation_task` (`for update skip locked`, de-duplicated per `(type, target)`) | `SEEKER` → `RecalculateMatchesForSeeker`; `JOB` → `RecalculateCandidatesForJob`; `JOB_WITHDRAW` → `WithdrawMatchesForJob`; `ALL` → enqueue `SEEKER` tasks for all seekers in batches of 500; `SHORTLIST` → `GenerateShortlist`; `SHORTLIST_VIEW` → `SetShortlistActiveView`; `SEEKER_CLEANUP` → `CleanUpSeekerMemberships` |
| `WeeklyRecommendationScheduler` (infrastructure trigger, cron `jobsite.matching.weekly.cron=0 0 6 * * MON`, zone `Asia/Hebron`) | weekly | `IssueWeeklyRecommendations(weekOf)` → one `IssueWeeklyRecommendationsForSeeker` per active seeker with a profile (batched, resumable via `weekly_batch_run`) |

**Named multi-aggregate exception (G-XQ-19, Foundations §6.2):** recalculation and withdrawal commands save **chunks of independent `Match` aggregates of one seeker or one job, ≤ 200 per transaction** (`jobsite.matching.recalculation-chunk-size=200`, values > 200 are rejected at startup) to meet NFR-03; no invariant spans two matches (TD D1). A seeker/job with more pairs is processed in several transactions; the task is marked done after the last chunk, and a crash resumes idempotently (INV-12). Each changed job's shortlist is refreshed by a de-duplicated `SHORTLIST` task. `CleanUpSeekerMemberships` processes **one** `Shortlist` or `TalentPool` per transaction (it re-enqueues itself until no aggregate containing the seeker needs a change).

### §9.2 APIs called (ports in `org.jobsite.matching.domain.port`, adapters in `infrastructure.adapter`)

None of these is called in the scoring loop (INV-29). All are listed in EM §6 (G-XQ-06).

| Port (this module) | Provider / contract | Methods | Used by |
|---|---|---|---|
| `MatchingProfileSource` | BC-09 `org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader` | `Result<Optional<SeekerProfileSnapshot>> seekerProfile(JobSeekerId id)`; `Result<Optional<JobProfileSnapshot>> jobProfile(JobPostingId id)`; snapshots = MR profile VO + version (+ `employerId` for jobs) | #12 / #13 subscribers only; `UNAVAILABLE` → inbox retry. BC-09's `languages` (always empty) and `inferredFields` are ignored |
| `EmployerMembershipPort` | BC-05 `org.jobsite.employer.contracts.api.EmployerMembershipReader` (Foundations §8.3, XR-19) | `Optional<EmployerMembership> findByUserAccountId(UserAccountId id)`; `EmployerMembership(EmployerId employerId, MembershipRole role /* OWNER, RECRUITER */)` | every employer-facing command/query. Adapter maps provider `Optional<EmployerMembershipView(EmployerId employerId, UserAccountId userAccountId, String role, String employerStatus)> findByUserAccountId(UserAccountId)`; unknown `role` → empty (treated as not a member) |
| `TaxonomyCodeChecker` | BC-02 `org.jobsite.taxonomy.contracts.api.TaxonomyReader` (BC-02 names authoritative, XR-47) | `Set<SkillCode> activeSkillCodes(Set<SkillCode> codes)` (→ `findSkills`, keep `ACTIVE`); `Optional<EducationLevel> educationLevel(String code)` (→ `referenceList(ReferenceListKey.EDUCATION_LEVEL, true)`, rank = `order`) | `SetJobQualificationRequirement`, `SearchCandidates` (education code → rank) |

### §9.3 Public API exposed (`org.jobsite.matching.contracts.api`)

Contracts use only JDK + `buildingblocks.contracts` + `buildingblocks.sharedkernel` types plus `buildingblocks.domain.{Result, Error, ErrorKind}` (R3 amended, G-XQ-02). Commands with expected failures return `Result`; reads return plain DTOs.

```java
package org.jobsite.matching.contracts.api;

/** Synchronous, used by BC-12 Job Discovery for logged-in seekers (FR-63, US-22, EM §6). Local reads only.
    Budget: BC-12 calls with an 800 ms timeout and degrades to relevance order (G-XQ-31). */
public interface RankedResultsReader {
    /** "Recommended for you": ranked, threshold-filtered, recommendable jobs; empty for unknown, deactivated or deleted seekers. limit 1..50 */
    List<RecommendedJobView> recommendedJobs(JobSeekerId jobSeekerId, int limit);
    /** Match percentage per job for a results page (1..200 ids; more -> IllegalArgumentException, caller bug).
        Jobs without a non-withdrawn match are absent from the map. Includes below-threshold scores
        (display only, G-XQ-31). Empty for deactivated/deleted seekers. */
    Map<JobPostingId, Integer> matchPercentages(JobSeekerId jobSeekerId, Collection<JobPostingId> jobPostingIds);
}
public record RecommendedJobView(JobPostingId jobPostingId, int matchPercentage, String overallFit /* STRONG|GOOD|PARTIAL */,
                                 String reasonType /* CONTENT_BASED|COLLABORATIVE */, List<String> topCriteria) {}

/** Synchronous, used only by BC-14 Back-Office (US-59; EM §6 "adjust weights", XR-20).
    BC-14 enforces role MATCHING_POLICY_OWNER + MFA; MR re-checks via CurrentUser (INV-BC11-32). */
public interface MatchingPolicyAdminApi {
    /** Returns the new version number. Failures: MATCHING_INVALID_WEIGHTS, MATCHING_INVALID_THRESHOLD,
        MATCHING_REASON_REQUIRED (VALIDATION); COMMON_FORBIDDEN. */
    Result<Integer> adjust(Map<String, BigDecimal> weights /* keys = criterion names */, int threshold, String reason, AdminId changedBy);
    /** Returns the new version number. Failures: MATCHING_POLICY_VERSION_NOT_FOUND (NOT_FOUND),
        MATCHING_ROLLBACK_TARGET_ACTIVE (CONFLICT), MATCHING_REASON_REQUIRED; COMMON_FORBIDDEN. */
    Result<Integer> rollBack(int toVersion, String reason, AdminId changedBy);
    MatchingPolicyView activePolicy();
    List<MatchingPolicyView> history();     // newest first
}
public record MatchingPolicyView(int version, String status, Map<String, BigDecimal> weights, int threshold, int shortlistSize,
                                 AdminId changedBy /* null for seed v1 */, Instant changedAt, String reason, Integer rolledBackFromVersion) {}
```

`PolicyChangeOutcome` is removed (G-XQ-02). An unknown criterion key in `weights` → `MATCHING_INVALID_WEIGHTS`. Both methods run through `CommandBus.send`; when BC-14 calls them inside its own transaction, the send runs in a new transaction (K-47, G-XQ-20).

Performance: `RankedResultsReader` SHOULD answer in ≤ 300 ms p95 (800 ms hard budget at the caller, G-XQ-31; inside the 2 s search budget, NFR-01/02): single indexed query on `match (job_seeker_id, state, overall_score)`.

---

## §10 Commands and queries

`MatchingDependencies` components, in order: `MatchingPolicyRepository policies`, `MatchRepository matches`, `ShortlistRepository shortlists`, `TalentPoolRepository talentPools`, `JobQualificationRequirementRepository qualificationRequirements`, `RecommendationRepository recommendations`, `SeekerMatchingViewStore seekerViews`, `JobMatchingViewStore jobViews`, `BehaviorProfileStore behaviorProfiles`, `MatchOutcomeStore outcomes`, `RecalculationTaskStore tasks`, `MatchingProfileSource profileSource`, `EmployerMembershipPort memberships`, `TaxonomyCodeChecker taxonomy`, `MatchScoringService scoring`, `Clock clock`, `IdGenerator ids`, `EventPublisher events`.

Roles: **EMP** = `EMPLOYER_OWNER` or `EMPLOYER_RECRUITER` whose `EmployerMembership.employerId` equals the resource's employer (Foundations §8.3); **SEEKER** = `JOB_SEEKER` acting on own `jobSeekerId` = `JobSeekerId.forUserAccount(actor.userAccountId())` (G-XQ-12, Foundations C-4); **MPO** = `MATCHING_POLICY_OWNER` via BC-14; **system** = `Actor.system()`. `Actor`, `Role` and `CurrentUser` come from `org.jobsite.buildingblocks.sharedkernel` (Foundations C-1).

### §10.1 Commands

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `AdjustMatchingPolicy` | `AdjustMatchingPolicy(Map<MatchingCriterion, BigDecimal> weights, int threshold, String reason, AdminId changedBy)` | `Result<PolicyVersionNumber>` | `MATCHING_INVALID_WEIGHTS`, `MATCHING_INVALID_THRESHOLD`, `MATCHING_REASON_REQUIRED` | #18 | MPO |
| `RollBackMatchingPolicy` | `RollBackMatchingPolicy(int toVersion, String reason, AdminId changedBy)` | `Result<PolicyVersionNumber>` | `MATCHING_POLICY_VERSION_NOT_FOUND`, `MATCHING_ROLLBACK_TARGET_ACTIVE`, `MATCHING_REASON_REQUIRED` | #18 | MPO |
| `RefreshSeekerProjection` | `(JobSeekerId id, int profileVersion)` | `Result<Void>` | `MATCHING_UPSTREAM_UNAVAILABLE` | – | system |
| `RefreshJobProjection` | `(JobPostingId id, int profileVersion)` | `Result<Void>` | `MATCHING_UPSTREAM_UNAVAILABLE` | – | system |
| `ApplyJobPreferences` | `(JobSeekerId id, JobPreference preference, Instant changedAt)` | `Result<Void>` | – | – | system |
| `ChangeSeekerVisibility` | `(JobSeekerId id, boolean visible)` | `Result<Void>` (tasks enqueued) | – | – | system |
| `DeactivateSeeker` | `(JobSeekerId id)` | `Result<Void>` | – | – | system |
| `ReactivateSeeker` | `(JobSeekerId id)` | `Result<Void>` (no-op if unknown or already active) | – | – | system |
| `CleanUpSeekerMemberships` | `(JobSeekerId id)` | `Result<Boolean>` (true = more aggregates remain; one `Shortlist`/`TalentPool` changed per call) | – | – | system |
| `ChangeBehaviorConsent` | `(JobSeekerId id, boolean consentGiven, Instant changedAt)` | `Result<Void>` | – | – | system |
| `MarkJobRecommendable` | `(JobPostingId id, EmployerId employerId)` | `Result<Void>` | – | – | system |
| `MarkJobNotRecommendable` | `(JobPostingId id, NotRecommendableCause cause /* PAUSED, EXPIRED, ARCHIVED, SUSPENDED */)` | `Result<Void>` | – | – | system |
| `SetShortlistActiveView` | `(JobPostingId id, boolean active)` | `Result<Void>` | – | – | system |
| `DeactivateEmployerJobs` | `(EmployerId id)` | `Result<Integer>` (jobs changed) | – | – | system |
| `ReactivateEmployerJobs` | `(EmployerId id)` | `Result<Integer>` (jobs changed) | – | – | system |
| `RecordBehaviorSignal` | `(JobSeekerId s, JobPostingId j, String signalType, double weight, Instant at)` | `Result<Boolean>` (stored?) | `MATCHING_INVALID_SIGNAL` (VALIDATION: weight NaN, infinite or < 0 → inbox `REJECTED`) | – | system |
| `RecordApplication` | `(UUID applicationId, JobSeekerId s, JobPostingId j, Instant appliedAt /* envelope occurredAt */)` | `Result<Void>` | – | – | system |
| `RecordHire` | `(UUID applicationId, JobSeekerId s, JobPostingId j, Instant hiredAt)` | `Result<Void>` | – | – | system |
| `RecalculateMatchesForSeeker` | `(JobSeekerId id)` | `Result<RecalculationSummary>` (`computed, crossed, withdrawn, chunks`) | – | #14 × crossings | system |
| `RecalculateCandidatesForJob` | `(JobPostingId id)` | `Result<RecalculationSummary>` | – | #14 × crossings | system |
| `WithdrawMatchesForJob` | `(JobPostingId id)` | `Result<Integer>` | – | – | system |
| `GenerateShortlist` | `(JobPostingId id)` | `Result<Optional<Integer>>` (candidateCount; empty for partner jobs / no profile) | – | #15 (BC11-Q13) | system |
| `AddToShortlist` | `AddToShortlist(Actor actor, JobPostingId job, JobSeekerId seeker)` | `Result<Void>` | `MATCHING_NOT_EMPLOYER_MEMBER`, `MATCHING_JOB_NOT_FOUND`, `MATCHING_NOT_JOB_OWNER`, `MATCHING_JOB_HAS_NO_EMPLOYER`, `MATCHING_CANDIDATE_NOT_FOUND` (unknown or not a possible Candidate), `MATCHING_ALREADY_ON_SHORTLIST` | – (internal) | EMP |
| `RemoveFromShortlist` | `RemoveFromShortlist(Actor actor, JobPostingId job, JobSeekerId seeker)` | `Result<Void>` | `…NOT_EMPLOYER_MEMBER`, `…JOB_NOT_FOUND`, `…NOT_JOB_OWNER`, `MATCHING_NOT_ON_SHORTLIST` | – | EMP |
| `AddCandidateToTalentPool` | `(Actor actor, JobSeekerId seeker)` | `Result<Void>` | `…NOT_EMPLOYER_MEMBER`, `…CANDIDATE_NOT_FOUND`, `MATCHING_ALREADY_IN_TALENT_POOL` | #17 | EMP |
| `RemoveCandidateFromTalentPool` | `(Actor actor, JobSeekerId seeker)` | `Result<Void>` | `…NOT_EMPLOYER_MEMBER`, `MATCHING_NOT_IN_TALENT_POOL` | – | EMP |
| `SetJobQualificationRequirement` | `(Actor actor, JobPostingId job, String minEducationLevelCode, Integer minYearsExperience, Set<String> mandatorySkillCodes)` | `Result<Void>` | `…NOT_EMPLOYER_MEMBER`, `…JOB_NOT_FOUND`, `…NOT_JOB_OWNER`, `MATCHING_INVALID_QUALIFICATION`, `MATCHING_INACTIVE_SKILL_CODE`, `MATCHING_UPSTREAM_UNAVAILABLE` | – (shortlist task) | EMP |
| `SearchCandidates` | `(Actor actor, CandidateSearchCriteria criteria, int page, int size)` (command because it records employer activity) | `Result<Page<CandidateCardView>>` (`Page` from `buildingblocks.contracts`, K-32) | `…NOT_EMPLOYER_MEMBER`, `MATCHING_INVALID_SEARCH_CRITERIA`, `MATCHING_AVAILABILITY_NOT_SUPPORTED`, `…NOT_JOB_OWNER` (if `forJob` of another employer), `MATCHING_JOB_NOT_FOUND` (unknown `forJob`) | **#52** (exactly one per accepted search, INV-34) | EMP |
| `MarkRecommendationViewed` | `(Actor actor, JobPostingId job)` | `Result<Void>` (creates an `IN_APP` Recommendation in ISSUED if none, then VIEWED) | `MATCHING_RECOMMENDATION_INVALID_TRANSITION`, `MATCHING_JOB_NOT_FOUND` | – | SEEKER |
| `DismissRecommendation` | `(Actor actor, JobPostingId job)` | `Result<Void>` (open recommendations of the pair → DISMISSED; see Appendix C, C-1) | as above | – | SEEKER |
| `IssueWeeklyRecommendationsForSeeker` | `(JobSeekerId id, LocalDate weekOf)` | `Result<List<RecommendationId>>` (top 10, excluding jobs already recommended in the previous 4 weeks, applied or dismissed; see Appendix C, C-1) | – | #16 if ≥ 1 | system |
| `PurgeSeekerData` | `(JobSeekerId id)` | `Result<Integer>` (also inserts `purged_seeker`, on conflict do nothing) | – (never a business `Failure`, Saga R-SAGA-2) | none itself; the calling subscriber publishes #46 (`PurgeContext.MR`) on success (R10) | system |

**Named exception — purge (G-XQ-19):** the #8 subscriber transaction runs `PurgeSeekerData` (deletes all `Match`, `Recommendation`, projection, behavior, outcome and task rows of the seeker, calls `forgetSeeker`/`dropSeeker` on every `Shortlist`/`TalentPool` containing the seeker) and then appends the #46 outbox row. Bound: one seeker.

**Layering of the #46 ack (R10, orchestrator note):** `PurgeSeekerDataHandler` (in `application.command`) does not import `org.jobsite.jobseekerprofile.contracts.*`; only `OnAccountDeletionRequested` (in `application.subscriber`) builds `SeekerDataPurged`. Checked by T-BC11-A50.

`SearchCandidates` handler order: membership check → `forJob` ownership check (if set) → `CandidateSearchCriteria` validation → `CandidateSearch.search` → `events.publish(new CandidateSearchPerformed(membership.employerId(), actor.userAccountId(), forJob, skillCodes as strings in ascending order, (int) min(totalHits, Integer.MAX_VALUE)))` → return the page. No #52 when any step before the search fails. (#52 is BC-11's own contract event, so the command handler may build it.)

### §10.2 Queries

| Name | Input | Output | Error codes | Roles |
|---|---|---|---|---|
| `GetJobRecommendations` | `(Actor actor, int page, int size)` | `Result<Page<RecommendedJobItem>>`; `RecommendedJobItem(JobPostingId id, int matchPercentage, OverallFit fit, RecommendationReason reason, List<InsightItem> strengths, List<InsightItem> gaps)` | – (empty for inactive) | SEEKER |
| `GetRankedCandidates` | `(Actor actor, JobPostingId job, int page, int size)` | `Result<Page<CandidateCardView>>` | `…NOT_EMPLOYER_MEMBER`, `…JOB_NOT_FOUND`, `…NOT_JOB_OWNER` | EMP |
| `GetCandidateFit` | `(Actor actor, JobPostingId job, JobSeekerId seeker)` | `Result<CandidateCardView>` | as above + `MATCHING_CANDIDATE_NOT_FOUND` (also for private/inactive, 404 not 403) | EMP |
| `GetShortlist` | `(Actor actor, JobPostingId job)` | `Result<ShortlistView>` (entries filtered by visibility at read time) | as above | EMP |
| `GetTalentPool` | `(Actor actor, int page, int size)` | `Result<Page<CandidateCardView>>` (visible members only) | `…NOT_EMPLOYER_MEMBER` | EMP |
| `GetJobQualificationRequirement` | `(Actor actor, JobPostingId job)` | `Result<QualificationRequirementView>` | as above | EMP |
| `GetJobMatchSummaries` | `(Actor actor)` | `Result<List<JobMatchSummary>>`; `JobMatchSummary(JobPostingId id, int matchedCandidates, int shortlisted, boolean recommendable, boolean activeView)` | `…NOT_EMPLOYER_MEMBER` | EMP |
| `GetMatchPercentages` / `GetRecommendedJobs` | used by `RankedResultsReader` | `Result<Map<JobPostingId,Integer>>` / `Result<List<RecommendedJob>>` | – | system (in-process) |
| `GetMatchingPolicy` / `GetMatchingPolicyHistory` | – | `Result<MatchingPolicyView>` / `Result<List<…>>` | – | MPO via BC-14 |

`CandidateCardView(JobSeekerId jobSeekerId, Integer matchPercentage, OverallFit fit, List<InsightItem> strengths, List<InsightItem> gaps, List<String> skillCodes, String educationLevelCode, Integer totalExperienceYears /* null = unknown */, List<Location> locations, SalaryRange salaryExpectation /* null if not provided */, String availability /* always null in Phase 1, BC11-Q10 */)` — no name, no contact (INV-31). The front-end joins name/photo from the BC-04 employer-facing profile read (PUBLIC + ACTIVE seekers only, `fieldVisibility` applied; G-XQ-33, contact disclosure pending MoL/PEF).

### §10.3 Error codes (kind → HTTP)

`MATCHING_INVALID_WEIGHTS` (VALIDATION 400), `MATCHING_INVALID_THRESHOLD` (400), `MATCHING_INVALID_SHORTLIST_SIZE` (400), `MATCHING_REASON_REQUIRED` (400), `MATCHING_INVALID_QUALIFICATION` (400), `MATCHING_INACTIVE_SKILL_CODE` (400), `MATCHING_INVALID_SEARCH_CRITERIA` (400), `MATCHING_AVAILABILITY_NOT_SUPPORTED` (400), `MATCHING_INVALID_SIGNAL` (VALIDATION; event path only, no HTTP), `MATCHING_NOT_EMPLOYER_MEMBER` (FORBIDDEN 403), `MATCHING_NOT_JOB_OWNER` (403), `MATCHING_JOB_NOT_FOUND` (NOT_FOUND 404), `MATCHING_CANDIDATE_NOT_FOUND` (404), `MATCHING_NOT_ON_SHORTLIST` (404), `MATCHING_NOT_IN_TALENT_POOL` (404), `MATCHING_POLICY_VERSION_NOT_FOUND` (404), `MATCHING_RECOMMENDATION_NOT_FOUND` (404), `MATCHING_ALREADY_ON_SHORTLIST` (CONFLICT 409), `MATCHING_ALREADY_IN_TALENT_POOL` (409), `MATCHING_ROLLBACK_TARGET_ACTIVE` (409), `MATCHING_JOB_HAS_NO_EMPLOYER` (INVALID_STATE 409), `MATCHING_RECOMMENDATION_INVALID_TRANSITION` (409), `MATCHING_UPSTREAM_UNAVAILABLE` (UNAVAILABLE 503). Kernel codes used: `COMMON_UNAUTHENTICATED` (401), `COMMON_FORBIDDEN` (403), `COMMON_VALIDATION_FAILED` (400).

---

## §11 Persistence

Schema `matching`. No foreign keys to other schemas (seeker, job, employer, admin referenced by ID only). FKs within the schema only for child tables.

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `seeker_matching_view` | `job_seeker_id uuid`, `profile jsonb null`, `profile_version int not null default 0`, `preference jsonb null`, `preference_revision int not null default 0`, `preference_changed_at timestamptz null`, `visible_to_employers boolean not null`, `active boolean not null`, `behavior_consent boolean not null default false`, `education_rank int null`, `total_experience_years int null`, `updated_at timestamptz not null` | `job_seeker_id` | `ix_smv_candidate (active, visible_to_employers)` |
| `seeker_matching_skill` | `job_seeker_id uuid not null` (FK cascade), `skill_code varchar(64) not null` | `(job_seeker_id, skill_code)` | `ix_sms_skill (skill_code)` (candidate search) |
| `seeker_matching_location` | `job_seeker_id uuid not null` (FK cascade), `governorate_code varchar(64) not null`, `locality_code varchar(128) null` | `(job_seeker_id, governorate_code, coalesce(locality_code,''))` via unique index | `ix_sml_gov (governorate_code)` (rows hold the overlaid locations) |
| `job_matching_view` | `job_posting_id uuid`, `employer_id uuid null`, `profile jsonb null`, `profile_version int not null default 0`, `status_recommendable boolean not null`, `employer_active boolean not null default true`, `archived boolean not null default false`, `updated_at timestamptz not null` | `job_posting_id` | `ix_jmv_employer (employer_id)`; `ix_jmv_recommendable (status_recommendable, employer_active)` |
| `behavior_signal` | `job_seeker_id uuid not null`, `job_posting_id uuid not null`, `total_weight numeric(12,3) not null`, `signal_count int not null`, `last_signal_at timestamptz not null` | `(job_seeker_id, job_posting_id)` | `ix_bs_job (job_posting_id)` |
| `match_outcome` | `job_seeker_id uuid`, `job_posting_id uuid`, `application_id uuid not null`, `applied_at timestamptz null`, `hired_at timestamptz null`, `score_at_hire smallint null`, `policy_version_at_hire int null` | `(job_seeker_id, job_posting_id)` | – |
| `matching_policy` | `id varchar(16)` (`'PLATFORM'`), `version bigint not null` | `id` | – |
| `matching_policy_version` | `policy_id varchar(16) not null` (FK), `number int not null`, `weights jsonb not null`, `threshold smallint not null`, `shortlist_size int not null`, `status varchar(16) not null`, `changed_by uuid null`, `changed_at timestamptz not null`, `reason text not null`, `rolled_back_from int null` | `(policy_id, number)` | `uq_mpv_active (policy_id) where status = 'ACTIVE'`; check `threshold between 0 and 100` |
| `match` | `job_seeker_id uuid`, `job_posting_id uuid`, `employer_id uuid null`, `overall_score smallint not null`, `breakdown jsonb not null`, `fit_insight jsonb not null`, `policy_version int not null`, `seeker_profile_version int not null`, `preference_revision int not null default 0`, `job_profile_version int not null`, `state varchar(20) not null`, `computed_at timestamptz not null`, `version bigint not null` | `(job_seeker_id, job_posting_id)` | `ix_match_seeker (job_seeker_id, state, overall_score desc)`; `ix_match_job (job_posting_id, state, overall_score desc)`; check `overall_score between 0 and 100` |
| `shortlist` | `job_posting_id uuid`, `employer_id uuid not null`, `active_view boolean not null default true`, `generated_policy_version int null`, `generated_at timestamptz null`, `version bigint not null` | `job_posting_id` | `ix_shortlist_employer (employer_id)` |
| `shortlist_entry` | `job_posting_id uuid not null` (FK cascade), `job_seeker_id uuid not null`, `origin varchar(12) not null`, `rank_at_generation int null`, `added_at timestamptz not null`, `added_by uuid null` | `(job_posting_id, job_seeker_id)` | `ix_se_seeker (job_seeker_id)`; check `(origin = 'MANUAL') = (rank_at_generation is null)` |
| `shortlist_removed_seeker` | `job_posting_id uuid not null` (FK cascade), `job_seeker_id uuid not null`, `removed_at timestamptz not null` | `(job_posting_id, job_seeker_id)` | `ix_srs_seeker (job_seeker_id)` |
| `talent_pool` | `employer_id uuid`, `created_at timestamptz not null`, `version bigint not null` | `employer_id` | – |
| `talent_pool_member` | `employer_id uuid not null` (FK cascade), `job_seeker_id uuid not null`, `added_at timestamptz not null`, `added_by uuid not null` | `(employer_id, job_seeker_id)` | `ix_tpm_seeker (job_seeker_id)` |
| `job_qualification_requirement` | `job_posting_id uuid`, `employer_id uuid not null`, `min_education_code varchar(64) null`, `min_education_rank int null`, `min_years_experience int null`, `updated_at timestamptz not null`, `updated_by uuid not null`, `version bigint not null` | `job_posting_id` | check `min_years_experience between 0 and 60` |
| `jqr_mandatory_skill` | `job_posting_id uuid not null` (FK cascade), `skill_code varchar(64) not null` | `(job_posting_id, skill_code)` | – |
| `recommendation` | `id uuid`, `job_seeker_id uuid not null`, `job_posting_id uuid not null`, `reason_type varchar(16) not null`, `top_criteria jsonb not null`, `channel varchar(16) not null`, `state varchar(12) not null`, `match_score_at_issue smallint not null`, `batch_week date null`, `issued_at timestamptz not null`, `state_changed_at timestamptz not null`, `version bigint not null` | `id` | `uq_rec_inapp (job_seeker_id, job_posting_id) where channel = 'IN_APP'`; `uq_rec_weekly (job_seeker_id, job_posting_id, batch_week) where channel = 'WEEKLY_DIGEST'`; `ix_rec_seeker (job_seeker_id, issued_at desc)`; check `(channel = 'WEEKLY_DIGEST') = (batch_week is not null)` |
| `recalculation_task` | `id bigint generated always as identity`, `task_type varchar(16) not null` (`SEEKER`,`JOB`,`JOB_WITHDRAW`,`ALL`,`SHORTLIST`,`SHORTLIST_VIEW`,`SEEKER_CLEANUP`), `target_id uuid null`, `status varchar(12) not null`, `attempts int not null default 0`, `available_at timestamptz not null`, `created_at timestamptz not null`, `last_error text null` | `id` | `uq_task_pending (task_type, coalesce(target_id, '00000000-0000-0000-0000-000000000000')) where status = 'PENDING'` (debounce); `ix_task_ready (status, available_at)` |
| `weekly_batch_run` | `batch_week date`, `started_at timestamptz not null`, `last_seeker_id uuid null`, `completed_at timestamptz null` | `batch_week` | – |
| `outbox`, `inbox` | kernel (Foundations §6.2, §6.3) | | |

**Implementation note.** Profile and breakdown jsonb use a hand-written, versioned shape. A future similarity-search implementation of `MatchScoringService` MAY add an internal embedding column to the projections; it stays an implementation detail (never in contracts, events or the domain language). Not part of V1.

**Repositories / stores** (`domain.repository`, `domain.port`):
- `MatchingPolicyRepository`: `MatchingPolicy load()` (seeded), `void save(MatchingPolicy)`.
- `MatchRepository`: `Optional<Match> findById(MatchId)`, `List<Match> findBySeeker(JobSeekerId)`, `List<Match> findByJob(JobPostingId)`, `List<Match> findAboveThresholdBySeeker(JobSeekerId, int limit)`, `List<Match> findAboveThresholdByJob(JobPostingId, int offset, int limit)`, `Map<JobPostingId,Integer> findScores(JobSeekerId, Collection<JobPostingId>)`, `void saveAll(Collection<Match>)` (one chunk, ≤ 200, asserts the bound), `int deleteBySeeker(JobSeekerId)`.
- `ShortlistRepository`: `findById`, `save`, `List<Shortlist> findContaining(JobSeekerId)`, `Optional<Shortlist> findFirstContaining(JobSeekerId)`, `List<Shortlist> findByEmployer(EmployerId)`.
- `TalentPoolRepository`: `findById(EmployerId)` (empty pool created lazily), `save`, `List<TalentPool> findContaining(JobSeekerId)`, `Optional<TalentPool> findFirstContaining(JobSeekerId)`.
- `JobQualificationRequirementRepository`: `findById`, `save`.
- `RecommendationRepository`: `findOpenInApp(JobSeekerId, JobPostingId)`, `findOpenByPair(JobSeekerId, JobPostingId)`, `Set<JobPostingId> findRecentlyRecommended(JobSeekerId, LocalDate sinceWeek)`, `Set<JobPostingId> findDismissed(JobSeekerId)`, `save`, `saveAll`, `int deleteBySeeker`.
- `SeekerMatchingViewStore`, `JobMatchingViewStore`, `BehaviorProfileStore`, `MatchOutcomeStore`, `RecalculationTaskStore`: upsert/find/delete per key; `JobMatchingViewStore.findRecommendableWithProfile()` streams in pages of 1 000; `JobMatchingViewStore.setEmployerActive(EmployerId, boolean)` returns changed job ids; `SeekerMatchingViewStore.findActiveWithProfile()` likewise; `RecalculationTaskStore.deleteForTarget(UUID)` (purge).

**Flyway** `src/modules/matching/infrastructure/src/main/resources/db/migration/matching/V1__matching_init.sql`: projection tables → policy tables + **seed** (`matching_policy` 'PLATFORM', version 1 ACTIVE with the G-HQ-04 values, reason "initial policy") → `match` → shortlist tables → talent pool tables → JQR tables → `recommendation` → `match_outcome` → `recalculation_task` → `weekly_batch_run` → indexes/checks. Unqualified names only (R22, R23). `V2__purged_seeker.sql`: `purged_seeker (job_seeker_id uuid primary key, purged_at timestamptz not null)`, ID only, kept as the purge guard (SAGA-AD-6, INV-36).

---

## §12 REST endpoints

Controllers in `org.jobsite.matching.api`; JSON camelCase; errors RFC 7807 with `code` (Foundations §9). Controllers obtain the caller from kernel `CurrentUser.actor()` (`buildingblocks.sharedkernel`) and never call another module (R10). Paths under `/api/v1/job-postings/{jobPostingId}/…` are sub-resources owned by BC-11 and do not overlap BC-07's paths (BC-07 §12). Policy administration has no REST endpoint here: BC-14 calls `MatchingPolicyAdminApi` (TD §5.2 "sent by Back-Office").

| Method | Path | Role | Request DTO | Response DTO | Success | Errors (status → code) |
|---|---|---|---|---|---|---|
| GET | `/api/v1/job-seekers/me/job-recommendations?page&size` | JOB_SEEKER | – | `Page<RecommendedJobResponse>` | 200 | 401 `COMMON_UNAUTHENTICATED` |
| POST | `/api/v1/job-seekers/me/job-recommendations/{jobPostingId}/view` | JOB_SEEKER | – | – | 204 | 404 `MATCHING_JOB_NOT_FOUND`; 409 `MATCHING_RECOMMENDATION_INVALID_TRANSITION` |
| POST | `/api/v1/job-seekers/me/job-recommendations/{jobPostingId}/dismissal` | JOB_SEEKER | – | – | 204 | 404; 409 |
| GET | `/api/v1/job-postings/{jobPostingId}/candidates?page&size` | EMPLOYER_OWNER, EMPLOYER_RECRUITER | – | `Page<CandidateCardResponse>` | 200 | 403 `MATCHING_NOT_EMPLOYER_MEMBER` / `MATCHING_NOT_JOB_OWNER`; 404 `MATCHING_JOB_NOT_FOUND` |
| GET | `/api/v1/job-postings/{jobPostingId}/candidates/{jobSeekerId}` | EMP | – | `CandidateCardResponse` | 200 | 403; 404 `MATCHING_JOB_NOT_FOUND` / `MATCHING_CANDIDATE_NOT_FOUND` |
| GET | `/api/v1/job-postings/{jobPostingId}/shortlist` | EMP | – | `ShortlistResponse(jobPostingId, generatedAt, policyVersion, activeView, entries[{jobSeekerId, origin, rankAtGeneration, addedAt, card}])` | 200 | 403; 404 |
| POST | `/api/v1/job-postings/{jobPostingId}/shortlist/entries` | EMP | `ShortlistEntryRequest(UUID jobSeekerId)` | `ShortlistResponse` | 201 + `Location: …/entries/{jobSeekerId}` | 400 `COMMON_VALIDATION_FAILED`; 403; 404 `…JOB_NOT_FOUND` / `…CANDIDATE_NOT_FOUND`; 409 `MATCHING_ALREADY_ON_SHORTLIST` / `MATCHING_JOB_HAS_NO_EMPLOYER` |
| DELETE | `/api/v1/job-postings/{jobPostingId}/shortlist/entries/{jobSeekerId}` | EMP | – | – | 204 | 403; 404 `MATCHING_NOT_ON_SHORTLIST` |
| GET | `/api/v1/job-postings/{jobPostingId}/qualification-requirement` | EMP | – | `QualificationRequirementResponse(minEducationLevel, minYearsExperience, mandatorySkillCodes[], updatedAt)` | 200 (empty requirement if never set) | 403; 404 |
| PUT | `/api/v1/job-postings/{jobPostingId}/qualification-requirement` | EMP | `QualificationRequirementRequest(String minEducationLevel, Integer minYearsExperience, List<String> mandatorySkillCodes)` | `QualificationRequirementResponse` | 200 | 400 `MATCHING_INVALID_QUALIFICATION` / `MATCHING_INACTIVE_SKILL_CODE`; 403; 404; 503 `MATCHING_UPSTREAM_UNAVAILABLE` |
| GET | `/api/v1/employers/me/talent-pool?page&size` | EMP | – | `Page<CandidateCardResponse>` | 200 | 403 `MATCHING_NOT_EMPLOYER_MEMBER` |
| POST | `/api/v1/employers/me/talent-pool/members` | EMP | `TalentPoolMemberRequest(UUID jobSeekerId)` | – | 201 + `Location` | 400; 403; 404 `MATCHING_CANDIDATE_NOT_FOUND`; 409 `MATCHING_ALREADY_IN_TALENT_POOL` |
| DELETE | `/api/v1/employers/me/talent-pool/members/{jobSeekerId}` | EMP | – | – | 204 | 403; 404 `MATCHING_NOT_IN_TALENT_POOL` |
| POST | `/api/v1/candidate-searches?page&size` | EMP | `CandidateSearchRequest(List<String> skillCodes, String minEducationLevel, List<String> trainingProgramCodes, Integer minYearsExperience, List<String> governorateCodes, String availability, UUID forJobPostingId)` | `Page<CandidateCardResponse>` | 200 (publishes #52) | 400 `MATCHING_INVALID_SEARCH_CRITERIA` / `MATCHING_AVAILABILITY_NOT_SUPPORTED`; 403; 404 `MATCHING_JOB_NOT_FOUND` |
| GET | `/api/v1/employers/me/job-match-summaries` | EMP | – | `List<JobMatchSummaryResponse(jobPostingId, matchedCandidates, shortlisted, recommendable, activeView)>` | 200 | 403 |

`RecommendedJobResponse(jobPostingId, matchPercentage, overallFit, reasonType, topCriteria[], strengths[{criterion, skillCode}], gaps[...])`. `CandidateCardResponse` mirrors `CandidateCardView` (no name/contact). Job titles and posting status are joined by the client from BC-07/BC-12; candidate display data from the BC-04 employer-facing profile read (G-XQ-33). The US-35 dashboard is composed by the front-end from BC-05 (header), BC-07 (posting list), this module's `job-match-summaries` and BC-10 view/save counts (G-XQ-35).

---

## §13 Test cases

Each test has `@Tag("BC-11")` and IDs in `@DisplayName`. Mutation threshold 80 %: every boundary (threshold − 1 / threshold, weight sums 0.9999 / 1.0000 / 1.0001, rank ± 1, shortlist size N / N+1, chunk 200 / 201, ids 200 / 201) MUST be asserted on both sides.

### §13.1 Unit (domain; pure) — `T-BC11-U##`

| ID | Given | When | Then |
|---|---|---|---|
| T-BC11-U01 | weights with 5 criteria | `MatchingWeights.of` | `MATCHING_INVALID_WEIGHTS` |
| T-BC11-U02 | 6 weights summing 0.9999 / 1.0000 / 1.0001; one weight −0.1; one weight 1.0 others 0 | `of` | only 1.0000 sets and the "1.0 + zeros" set succeed (INV-01) |
| T-BC11-U03 | threshold −1, 0, 100, 101 | `MatchThreshold.of` | −1, 101 fail `MATCHING_INVALID_THRESHOLD` |
| T-BC11-U04 | seeded policy v1 | `adjust(w2, 70, "tune", admin)` | v2 ACTIVE with w2/70 and v1 shortlist size; v1 SUPERSEDED; exactly one ACTIVE; `MatchingPolicyChanged(2)` (INV-03) |
| T-BC11-U05 | v1, v2 (active) | `rollBack(1, "revert")` | v3 ACTIVE with v1 values, `rolledBackFrom=1`; v1, v2 unchanged and SUPERSEDED (INV-04, US-59 AC4) |
| T-BC11-U06 | active v2 | `rollBack(2)` / `rollBack(9)` / blank reason | `MATCHING_ROLLBACK_TARGET_ACTIVE` / `MATCHING_POLICY_VERSION_NOT_FOUND` / `MATCHING_REASON_REQUIRED` |
| T-BC11-U07 | job skills {S1 REQ, S2 REQ, S3 PREF}; seeker {S1, S3} | SKILLS rule | score round(100 × 3/5) = 60; strengths S1, S3; gap S2 |
| T-BC11-U08 | job skills empty / seeker skills empty | SKILLS | NOT_APPLICABLE / UNKNOWN |
| T-BC11-U09 | education job rank 3; seeker 3, 4, 2, 1, null | EDUCATION | 100, 100, 50, 0, UNKNOWN |
| T-BC11-U10 | job ONLINE / job (G1,L1) with seeker (G1,L1), (G1,L2), (G1,null), (G2,–), none | LOCATION | N/A / 100, 75, 100, 0, UNKNOWN |
| T-BC11-U11 | job experience min 4; seeker total 5 / 2 / null; seeker byOccupation[job occ]=1 total 10 | EXPERIENCE | 100 / 50 / UNKNOWN (not 0) / 25 |
| T-BC11-U12 | job salary 3 000–4 000 ILS; seeker 3 500–5 000 / 5 000–6 000 / 2 000–2 500 / null / USD range | SALARY | 100 / 75 / 100 / UNKNOWN (no SALARY item in insight) / UNKNOWN |
| T-BC11-U13 | training job {T1, T2}, seeker {T1} / job empty | TRAINING | 50 / NOT_APPLICABLE |
| T-BC11-U14 | weights SKILLS .4 EDU .2 EXP .2 LOC .1 SAL .1 TRAIN 0; scores 60, 100, 50, UNKNOWN, NOT_APPLICABLE, N/A | `calculate` | overall = round((.4×60+.2×100+.2×50)/.8) = round(67.5) = 68 (half-up; unknown/N/A excluded, INV-10) |
| T-BC11-U15 | all criteria UNKNOWN/N/A | `calculate` | overall 0, fit PARTIAL |
| T-BC11-U16 | threshold 60: overall 80, 79, 60, 59; threshold 85: overall 85 | `OverallFit` | STRONG, GOOD, GOOD, PARTIAL; STRONG (≥ max(80, 85)) |
| T-BC11-U17 | same inputs twice | `calculate` | equal `ScoringResult` (deterministic, INV-12) |
| T-BC11-U18 | identical seeker; job A without gender requirement, job B = A + `FEMALE` | `calculate` | identical score and insight (INV-19, US-27 AC3) |
| T-BC11-U19 | reflection over `ScoringInput` and `SeekerMatchingProfile` (recursive) | `FairnessPolicy.assertNoProtectedAttributes` | passes; a fixture record with `gender` fails |
| T-BC11-U20 | job with `MALE` requirement; seekers A, B visible, active, ABOVE | `CandidateRanker.rankCandidates` and `CandidateSearch.search` | both A and B returned, in score order (no gender filter, INV-20, G-HQ-05); `CandidateRanker`/`CandidateSearch`/`ShortlistGenerator` signatures have no `GenderRequirement` parameter (reflection) |
| T-BC11-U21 | threshold 60 | `Match.compute` with overall 60 / 59 | ABOVE + `MatchCrossedThreshold` / BELOW, no event (INV-05) |
| T-BC11-U22 | ABOVE match | `recalculate` with new stamp and overall 75 | stays ABOVE, **no** event (INV-22) |
| T-BC11-U23 | BELOW → recalc 61; WITHDRAWN → recalc 61; ABOVE → recalc 40 | `recalculate` | event; event; no event, BELOW |
| T-BC11-U24 | match with stamp X | `recalculate` with same stamp X | unchanged, no event (INV-12) |
| T-BC11-U25 | ABOVE | `withdraw` | WITHDRAWN, no event |
| T-BC11-U26 | before/after state pairs (null, A, B, W × A, B, W) | `NotificationWorthinessPolicy` | true exactly for after = A and before ≠ A |
| T-BC11-U27 | views (active, visible) × {T,F}² | `CandidateVisibilityPolicy` | true only (T, T) |
| T-BC11-U28 | `NoInferencePolicy.statusFor` all 4 combinations | | N/A, N/A, UNKNOWN, SCORED |
| T-BC11-U29 | preference empty / location only satisfied / all three satisfied / salary different currency / no #6 (null preference) | `preferenceBoost` | 0 / 5 / 15 / 0 for salary / 0 |
| T-BC11-U30 | matches: J1 70 (pref boost 0), J2 66 (boost 5), J3 59 (threshold 60), J4 80 job not recommendable, J5 75 dismissed | `JobRanker.rankJobs` | [J2 (71), J1 (70)]; J3, J4, J5 excluded (INV-08, 09, 21) |
| T-BC11-U31 | job requires MASTER (rank 4), seeker BACHELOR, skills perfect, overall 72 ≥ 60 | `JobRanker` | job included, EDUCATION in gaps (INV-33, US-12 AC2) |
| T-BC11-U32 | job matches: A 90 private, B 85 deactivated, C 80, D 80, E 55 | `CandidateRanker` | [C, D] (D after C by id if C<D), A/B/E excluded (INV-07, 08) |
| T-BC11-U33 | JQR min BACHELOR, min 3 years, mandatory {S1}; seekers: meets all / no S1 / education null / years null / empty JQR | `QualificationRequirementSpec` | true / false / false / false / true (G-XQ-29) |
| T-BC11-U34 | ranked [A..E], size 3, manual {C}, removed {B} | `Shortlist.regenerate` | entries C (MANUAL), A (GEN rank 1), D (GEN rank 4), E (GEN rank 5); generated count 3 ≤ size (INV-13, 15) |
| T-BC11-U35 | shortlist with GEN {A, B}, MANUAL {C}; new ranking [D, A] size 2 | `regenerate` | GEN {D, A}, C kept; `newlyAdded = {D}`; `ShortlistRegenerated` raised |
| T-BC11-U36 | same ranking again | `regenerate` | no `ShortlistRegenerated` (no new seekers, BC11-Q13); first generation always raises |
| T-BC11-U37 | GEN entry A | `addManual(A)` | A becomes MANUAL; next `regenerate` without A in ranking keeps A |
| T-BC11-U38 | MANUAL A | `addManual(A)` / `removeManual(Z)` | `MATCHING_ALREADY_ON_SHORTLIST` / `MATCHING_NOT_ON_SHORTLIST` |
| T-BC11-U39 | entry A | `removeManual(A)` then `regenerate([A, B], size 2)` | A not re-added (INV-15) |
| T-BC11-U40 | entries A, removed {A} | `forgetSeeker(A)` | neither entries nor removed contain A (purge) |
| T-BC11-U41 | empty pool | `add(A)`, `add(A)` | first ok + `CandidateSaved`; second `MATCHING_ALREADY_IN_TALENT_POOL` (INV-18) |
| T-BC11-U42 | JQR | `replace` with years −1 / 61 / inactive code | `MATCHING_INVALID_QUALIFICATION` ×2 / `MATCHING_INACTIVE_SKILL_CODE` |
| T-BC11-U43 | Recommendation all states × transitions | | allowed exactly per §5.6.a; repeat current = no-op; others `MATCHING_RECOMMENDATION_INVALID_TRANSITION` (INV-26) |
| T-BC11-U44 | ranked J1 match 70, J2 match 65; collab J2 = 100, J1 = 0; consent true / false | `JobRecommender.recommend` | consent: J2 (72) before J1 (56) and J2 reason COLLABORATIVE; no consent: J1 (70), J2 (65), both CONTENT_BASED (INV-27, US-25 AC5) |
| T-BC11-U45 | a job not in `ranked` with collab 100 | `recommend` | not returned (threshold holds) |
| T-BC11-U46 | self engaged {J1}; neighbour N1 engaged {J1, J2 (w 3)}, N2 {J1, J3 (w 1)} | `CollaborativeScorer.score` | J2 100, J3 33; J1 excluded (already engaged) |
| T-BC11-U47 | pool: A public active (S1,S2, BACHELOR, 5y, G1), B private, C deactivated, D public (S1), E public (S1,S2, experience null) | `CandidateSearch` with skills {S1,S2}, min 3y | hits [A] only, `totalHits = 1` (US-47 AC1, AC2; unknown years fails, G-XQ-29) |
| T-BC11-U48 | search with `availability = "IMMEDIATE"` | `CandidateSearchCriteria` | `MATCHING_AVAILABILITY_NOT_SUPPORTED`; all filters empty → `MATCHING_INVALID_SEARCH_CRITERIA` |
| T-BC11-U49 | `MatchScore` breakdown missing a criterion / overall 101 | ctor | rejected |
| T-BC11-U50 | `FitInsight` produced for any scoring | inspect | items carry only criterion + codes (INV-11) |
| T-BC11-U51 | `MatchingPolicyFactory.seedDefault` | inspect | v1 ACTIVE: SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05; threshold 60; shortlist 100; `changedBy` null (G-HQ-04) |
| T-BC11-U52 | view with profile (salary 3 000–4 000, locations {G1}, arrangements {ONSITE}) and no #6 / with #6 (salary 5 000–6 000, locations {G2}, arrangements {ONLINE}, revision 1) / with #6 salary null | `seekerInput()` | profile unchanged, revision 0 / salary 5 000–6 000, locations {G1, G2}, arrangements {ONLINE}, revision 1 / salary null (UNKNOWN) (G-XQ-30) |
| T-BC11-U53 | same profile version, policy and job version; preference revision 1 → 2 | `Match.recalculate` | stamps differ → score recomputed (not skipped) (INV-12, G-XQ-30) |
| T-BC11-U54 | 450 match ids | `MatchChunker.chunks(ids, 200)` | 3 chunks of 200, 200, 50; chunk size 201 rejected (G-XQ-19) |
| T-BC11-U55 | every record in `contracts.events` (recursive reflection) | inspect | `CandidateSearchPerformed` has no `JobSeekerId` component and no component named after a seeker attribute; `MatchingWeightsChanged` components are exactly (weightsVersion, threshold, changedBy, weights, reason, rolledBackFromVersion); no record named `SeekerDataPurged` or `PurgeContext` exists in `org.jobsite.matching` (R25, INV-34, G-XQ-08) |

### §13.2 Application (handlers with fakes, `InMemoryBus`, `RecordingEventPublisher`) — `T-BC11-A##`

| ID | Scenario | Expected |
|---|---|---|
| T-BC11-A01 | `OnSeekerMatchingProfileUpdated(v1)`; profile source fake returns profile; 3 recommendable jobs (scores 80, 61, 40) | projection stored; `SEEKER` task; worker → 3 matches; 2 × `MatchGenerated` with `matchScore` 80/61 |
| T-BC11-A02 | same #12 (v1) redelivered with new eventId | projection unchanged; recalculation produces no new events |
| T-BC11-A03 | #12 v1 arrives after v2 is stored | ignored (monotonic) |
| T-BC11-A04 | profile source UNAVAILABLE | handler `Failure(UNAVAILABLE)` (inbox retry), nothing stored |
| T-BC11-A05 | `OnJobRequirementProfileUpdated` for job with employer E; 4 active seekers (one private, one deactivated) | matches computed for active seekers incl. private (job recs continue); deactivated seeker gets none; `SHORTLIST` task; `GenerateShortlist` → `ShortlistGenerated(candidateCount = visible eligible count, employerId=E)`; no per-match employer notification event exists (Q-DOM-06) |
| T-BC11-A06 | `OnJobPaused` for job with 3 ABOVE matches | all WITHDRAWN; `GetJobRecommendations` of those seekers excludes it; `RankedResultsReader.matchPercentages` omits it |
| T-BC11-A07 | `OnJobPublished` after pause (resume) | recommendable again; recalculation restores states; crossing events for restored ABOVE matches |
| T-BC11-A08 | `OnJobArchived` | after `SHORTLIST_VIEW` task: shortlist `activeView=false`; dashboard summary `activeView=false` |
| T-BC11-A09 | `OnEmployerDeactivated(E)` with 2 jobs | both not recommendable, matches withdrawn; `GetRankedCandidates` returns empty |
| T-BC11-A10 | `OnJobSeekerDeactivated(S)`; S on 2 shortlists and 1 talent pool | S's matches WITHDRAWN; after `SEEKER_CLEANUP` runs: removed from both shortlists; talent pool keeps S but `GetTalentPool` hides S; `GetJobRecommendations` for S empty (US-27 AC1, US-16 AC2) |
| T-BC11-A11 | `OnProfileVisibilityChanged(S, PRIVATE)` | after cleanup: removed from shortlists and talent pools (US-48 AC3); S's job recommendations still returned (US-15 AC3); S absent from `GetRankedCandidates` and `SearchCandidates` (US-43 AC4) — also before the cleanup task runs (read-time filter) |
| T-BC11-A12 | `OnAccountDeletionRequested(S)` | all S rows gone (matches, recs, views, behavior, outcome, shortlist entries + removed marks, pool members, pending tasks); one `SeekerDataPurged(S, PurgeContext.MR, now)` (BC-04 record type) published by the subscriber; `PurgeSeekerData` itself records no event; repeated #8 → another ack (INV-30) |
| T-BC11-A13 | consent false (default); `OnBehaviorSignalRecorded(S, J, saved, 3.0)` | not stored |
| T-BC11-A14 | `OnBehaviorConsentChanged(S, true)`, then signals → stored; then consent false | signals deleted; `GetJobRecommendations` ordering = content-based only (US-27 AC4) |
| T-BC11-A15 | profile locations {G1}; `OnJobPreferencesChanged(S, location G2)`; jobs J1 (G1) and J2 (G2), both ABOVE | `GetJobRecommendations` → J2 boosted immediately (+5 ranking key, percentage unchanged by the boost); after the `SEEKER` task, J2's LOCATION is scored with overlay {G1, G2} (G-XQ-30, INV-21) |
| T-BC11-A16 | seeker with empty preferences | recommendations still returned (US-14 AC3, US-25 AC4) |
| T-BC11-A17 | `AdjustMatchingPolicy` valid | v2; `MatchingWeightsChanged(2, threshold, changedBy, weights, reason, null)`; `ALL` task enqueued by own #18 handler; after worker, matches carry policy v2 (US-59 AC1–3) |
| T-BC11-A18 | `AdjustMatchingPolicy` weights sum 0.95 | `MATCHING_INVALID_WEIGHTS`; no event, policy unchanged |
| T-BC11-A19 | threshold raised 60 → 70; match at 65 | after re-rank BELOW; disappears from recommendations and candidate lists; still in `matchPercentages` as 65 (display only, G-XQ-31) |
| T-BC11-A20 | `RollBackMatchingPolicy(1)` | v3 with v1 values; #18 with `rolledBackFromVersion=1` |
| T-BC11-A21 | `AddToShortlist` by recruiter of E for job of E, visible seeker | entry MANUAL; survives next `GenerateShortlist` (US-44 AC3) |
| T-BC11-A22 | `AddToShortlist` by member of other employer F / no membership / private seeker / partner job | `MATCHING_NOT_JOB_OWNER` / `MATCHING_NOT_EMPLOYER_MEMBER` / `MATCHING_CANDIDATE_NOT_FOUND` / `MATCHING_JOB_HAS_NO_EMPLOYER` |
| T-BC11-A23 | shortlist size 100, 150 eligible candidates | 100 GENERATED entries in rank order (US-44 AC1) |
| T-BC11-A24 | new seeker profile crosses threshold for job J | `SHORTLIST` task for J; new seeker enters J's shortlist; `ShortlistGenerated` re-published (US-44 AC2) |
| T-BC11-A25 | `SetJobQualificationRequirement(min 5 years)`; candidates with 3 and 6 years, both ≥ threshold | `GetRankedCandidates` → only 6-year candidate; shortlist regenerated without 3-year one; platform policy unchanged (US-46 AC1–3) |
| T-BC11-A26 | `SetJobQualificationRequirement` with inactive skill (taxonomy fake) | `MATCHING_INACTIVE_SKILL_CODE` |
| T-BC11-A27 | `AddCandidateToTalentPool` | `CandidateAddedToTalentPool(talentPoolId=E, E, S)`; `GetTalentPool` by a user of employer F sees only F's pool (US-48 AC1, AC2) |
| T-BC11-A28 | `SearchCandidates` by EMP | only public active seekers; cards without name/contact (US-47 AC2, AC3) |
| T-BC11-A29 | `GetCandidateFit` | strengths/gaps; salary present only if seeker gave one; `availability` null (US-45) |
| T-BC11-A30 | `GetJobMatchSummaries` for E with 2 jobs | per job: matchedCandidates (ABOVE + visible), shortlisted count (US-35 AC1, AC3 partial) |
| T-BC11-A31 | weekly batch, week W: seeker S with 12 ABOVE recommendable jobs, 2 recommended in W−1, 1 dismissed | 9 `WEEKLY_DIGEST` recommendations (top 10 limited to 9 available); `WeeklyRecommendationsIssued(S, ids)`; rerun for W → no duplicates (US-26 AC1) |
| T-BC11-A32 | weekly batch: deactivated seeker / seeker with no ABOVE jobs | no recommendation, no event (INV-28) |
| T-BC11-A33 | `MarkRecommendationViewed` then `OnJobApplied` (envelope `occurredAt` = T) | IN_APP rec VIEWED → APPLIED; `MatchOutcome.appliedAt = T` (XR-41) |
| T-BC11-A34 | `DismissRecommendation` | job excluded from `GetJobRecommendations` and `recommendedJobs` |
| T-BC11-A35 | `OnCandidateHired` with existing match 77 under policy v2 | `MatchOutcome` hiredAt, scoreAtHire 77, policyVersionAtHire 2 |
| T-BC11-A36 | `RankedResultsReader.recommendedJobs` / `matchPercentages` for seeker with matches 80, 55 (threshold 60) | recommended = [80-job]; percentages contain both (G-XQ-31) |
| T-BC11-A37 | `MatchingPolicyAdminApi.adjust` invalid weights / valid / unknown key "AGE" | `Result.failure` with `Error(code="MATCHING_INVALID_WEIGHTS", kind=VALIDATION)` / `Result.success(2)` / `MATCHING_INVALID_WEIGHTS` (G-XQ-02, XR-20) |
| T-BC11-A38 | `OnJobSeekerReactivated(S)` after #9: S had 2 WITHDRAWN matches (80, 50) and 1 talent pool membership | `active=true`; `SEEKER` task recalculates: one ABOVE (+ `MatchGenerated`), one BELOW; `SHORTLIST` task for the ABOVE job; `GetTalentPool` shows S again; `GetJobRecommendations` non-empty (G-EV-01, AC-BC11-42) |
| T-BC11-A39 | `OnJobSeekerReactivated` for unknown seeker / already active seeker | success no-op, no task |
| T-BC11-A40 | `OnEmployerDeactivated(E)` then `OnEmployerReactivated(E)`; job J1 still `statusRecommendable=true`, job J2 paused | J1 `employerActive=true`, `JOB` task, recommendable again; J2 `employerActive=true` but not recommendable until #22 (G-EV-04, AC-BC11-43) |
| T-BC11-A41 | `SearchCandidates` by recruiter U of E with skills {S2, S1}, `forJob` J of E, 3 total hits, page size 2 | page of 2 cards; exactly one `CandidateSearchPerformed(E, U, J, ["S1","S2"], 3)`; `aggregateId` = E (G-EV-05, AC-BC11-31) |
| T-BC11-A42 | `SearchCandidates` with 0 hits / with `availability` set / by non-member / with `forJob` of another employer | one #52 with `resultCount=0` / no #52 (`MATCHING_AVAILABILITY_NOT_SUPPORTED`) / no #52 / no #52 (INV-34) |
| T-BC11-A43 | `OnBehaviorSignalRecorded(S, J, "saved", 2.5)` with consent / weight `NaN` / weight −1 / `jobPostingId` null | stored `total_weight` 2.500 / `REJECTED` `MATCHING_INVALID_SIGNAL` / `REJECTED` / ignored (XR-40) |
| T-BC11-A44 | membership fake returns `EmployerMembershipView(E, U, "RECRUITER", "ACTIVE")` / role "VIEWER" / empty | port gives `EmployerMembership(E, RECRUITER)` / empty / empty → `MATCHING_NOT_EMPLOYER_MEMBER` (XR-19) |
| T-BC11-A45 | S on shortlists L1, L2 and talent pool P; `OnProfileVisibilityChanged(S, PRIVATE)`; worker runs | 3 `CleanUpSeekerMemberships` executions, each saving exactly one aggregate (repository spy counts 1 save per transaction); after the third, the task reports no more work (INV-35, G-XQ-19) |
| T-BC11-A46 | `OnProfileVisibilityChanged(S, PUBLIC)` after PRIVATE; S has ABOVE matches for J1, J2 | `SHORTLIST` tasks for J1 and J2; S re-enters generated parts unless manually removed |
| T-BC11-A47 | `RankedResultsReader.matchPercentages` with 200 ids / 201 ids | map returned / `IllegalArgumentException` (G-XQ-31) |
| T-BC11-A48 | `MatchingPolicyAdminApi.adjust` called with an actor without `MATCHING_POLICY_OWNER` / with `changedBy` ≠ caller's `AdminId` | `COMMON_FORBIDDEN`, policy unchanged, no #18 (INV-32) |
| T-BC11-A49 | default configuration; #12 for a seeker never seen by #7 | `visibleToEmployers = true` (default `PUBLIC`, G-XQ-26); seeker appears in `GetRankedCandidates` |
| T-BC11-A50 | ArchUnit-style check on module classes | no class in `org.jobsite.matching.application.command` depends on `org.jobsite.jobseekerprofile.contracts..`; `SeekerDataPurged` is referenced only from `application.subscriber`; a publisher fake throwing in the subscriber rolls back the purge (no rows deleted, no ack) (R10, orchestrator note, INV-30) |
| T-BC11-A51 | tombstone for S (purged) | late #12, #40, #37 and #48 for S; a pending `SEEKER` task for S | `Success` each; no `SeekerMatchingView`, `Match`, `MatchOutcome`, `BehaviorProfile` or task row for S; no #14/#16; the task completes without effect (INV-36; T-SAGA-AccountDeletion-21) |
| T-BC11-A52 | S already purged (tombstone) or never known | #8 for S with a new `eventId` | `Success`; exactly one #46(MR); no other change (R-SAGA-2; T-SAGA-AccountDeletion-14) |

### §13.3 Integration (Testcontainers PostgreSQL, `it` profile) — `T-BC11-I##`

| ID | Scenario | Expected |
|---|---|---|
| T-BC11-I01 | empty DB | Flyway migrates `matching`; seed policy v1 ACTIVE present with the G-HQ-04 values |
| T-BC11-I02 | round trips: `MatchingPolicy` (3 versions), `Match` (stamp incl. preference revision), `Shortlist` (manual + generated + removed), `TalentPool`, `JobQualificationRequirement`, `Recommendation` | equal after reload |
| T-BC11-I03 | insert a second ACTIVE version directly | unique violation `uq_mpv_active` (INV-03) |
| T-BC11-I04 | `AdjustMatchingPolicy` | policy rows and `MatchingWeightsChanged` outbox row in one transaction; payload has the six v1 fields; failed adjust → neither |
| T-BC11-I05 | `AddCandidateToTalentPool` | member row + `CandidateAddedToTalentPool` outbox row together |
| T-BC11-I06 | same `JobPaused` envelope twice to inbox | one handler run (K-60) |
| T-BC11-I07 | `MatchRepository.findAboveThresholdByJob` with 500 matches | uses `ix_match_job` ordering; returns ABOVE only, score desc |
| T-BC11-I08 | purge via the #8 inbox row | no row with the seeker id in any `matching` table; outbox `SeekerDataPurged` `context="MR"` in the same transaction |
| T-BC11-I09 | **NFR-03 latency**: 1 000 recommendable jobs with profiles; deliver #12 for one seeker | `match` rows for that seeker committed and `GetJobRecommendations` reflects them within **5 s** of inbox receipt (FND-Q11) |
| T-BC11-I10 | duplicate `SEEKER` tasks enqueued 5× while pending | one pending row (debounce index) |
| T-BC11-I11 | controllers: candidates list as owner (200), as other employer (403 `MATCHING_NOT_JOB_OWNER`), unauthenticated (401), unknown job (404), duplicate shortlist add (409); problem+json `code` present | as stated |
| T-BC11-I12 | `POST /candidate-searches` with `availability` | 400 `MATCHING_AVAILABILITY_NOT_SUPPORTED`; no outbox row |
| T-BC11-I13 | `GET /job-seekers/me/job-recommendations` as JOB_SEEKER / as EMPLOYER_OWNER | 200 / 403 `COMMON_FORBIDDEN` |
| T-BC11-I14 | R24 on migrated DB | no cross-schema FK |
| T-BC11-I15 | seeker with 450 recommendable jobs; `SEEKER` task | 3 committed transactions (transaction listener) with ≤ 200 `match` writes each; final state identical to a single-pass computation (G-XQ-19) |
| T-BC11-I16 | `POST /candidate-searches` valid | 200; one `CandidateSearchPerformed` outbox row (`aggregate_type="CandidateSearch"`, `aggregate_id`=employerId) committed with the request transaction; payload has no seeker id (INV-34) |
| T-BC11-I17 | `RankedResultsReader.matchPercentages` with 200 ids on 10 000 `match` rows | p95 ≤ 300 ms over 50 runs (SHOULD; reported, not gating) |
| T-BC11-I18 | purge via the #8 inbox row, then a #12 for the same seeker from CVA's outbox (different source module) | `purged_seeker` row committed with the purge and the #46 outbox row; the later #12 inbox row is `PROCESSED` and creates no `seeker_matching_view` row (INV-36) |

---

## §14 Acceptance

### §14.1 Worked slice — `AddToShortlist` (endpoint → handler → aggregate → repository)

1. **Endpoint.** `POST /api/v1/job-postings/{jobPostingId}/shortlist/entries` body `{"jobSeekerId": "…"}` on `ShortlistController` (`@PreAuthorize("hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER')")`). Bean Validation: `jobSeekerId` not null. Controller builds `AddToShortlist(currentUser.actor(), new JobPostingId(path), new JobSeekerId(body))` (kernel `sharedkernel.CurrentUser`) and calls `commandBus.send`.
2. **Handler** `AddToShortlistHandler` (one transaction via `TransactionalCommandBus`):
   1. `memberships.findByUserAccountId(actor.userAccountId())` empty → `Error.forbidden("MATCHING_NOT_EMPLOYER_MEMBER", …)`.
   2. `jobViews.find(jobPostingId)` empty → `Error.notFound("MATCHING_JOB_NOT_FOUND", …)`; `employerId == null` → `Error.invalidState("MATCHING_JOB_HAS_NO_EMPLOYER", …)`; `employerId ≠ membership.employerId` → `Error.forbidden("MATCHING_NOT_JOB_OWNER", …)`.
   3. `seekerViews.find(jobSeekerId)` absent or `!CandidateVisibilityPolicy.isPossibleCandidate(view)` → `Error.notFound("MATCHING_CANDIDATE_NOT_FOUND", …)` (404 hides private seekers).
   4. `shortlist = shortlists.findById(jobPostingId).orElseGet(() -> Shortlist.open(jobPostingId, employerId))`.
   5. `shortlist.addManual(jobSeekerId, actor.userAccountId(), clock.instant())` → on failure return it (`MATCHING_ALREADY_ON_SHORTLIST`, 409).
3. **Aggregate** enforces INV-14 (once), INV-15 (MANUAL survives; removes from `manuallyRemoved`).
4. **Repository** `shortlists.save(shortlist)` writes `shortlist` + `shortlist_entry` (optimistic lock on `version`). No integration event (internal `ShortlistEntryAdded`; Event Map has none). Response `201 Created`, `Location: /api/v1/job-postings/{id}/shortlist/entries/{jobSeekerId}`, body `ShortlistResponse`.
5. **Regeneration later** (`GenerateShortlist`) keeps the entry (T-BC11-A21).

Event-producing counterparts for the outbox path: `AddCandidateToTalentPool` → `talent_pool_member` row + `CandidateAddedToTalentPool` (#17) outbox row in the same transaction (T-BC11-I05); `SearchCandidates` → `CandidateSearchPerformed` (#52) outbox row in the request transaction (T-BC11-I16). Tests: T-BC11-U34–U40, A21–A24, A41–A42, I02, I11, I16. ACs: AC-BC11-17…20, AC-BC11-31.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC11-01 | A seeker's recommended jobs include jobs whose education requirement the seeker does not meet when the overall match reaches the threshold through skills, experience or training; education is then listed as a gap. | US-12 AC2, FR-08 |
| AC-BC11-02 | For a logged-in seeker, `RankedResultsReader.matchPercentages` returns the match percentage for each requested job (≤ 200) that has a non-withdrawn match, including below-threshold scores for display only, and `recommendedJobs` returns threshold-filtered, ranked "Recommended for you" jobs. | US-22 AC2, FR-63, G-XQ-31 |
| AC-BC11-03 | `RankedResultsReader` provides the match score that BC-12 needs to sort by match; it is never called for guests (it requires a `JobSeekerId`) and returns nothing for deactivated/deleted seekers. | US-22 AC1 (match sort), US-22 AC3 (supporting) |
| AC-BC11-04 | Every recommended job shows a match percentage computed by `MatchScoringService` from the six criteria skills, education, training, location, experience and salary, with a per-criterion breakdown. | US-25 AC1, FR-71 |
| AC-BC11-05 | Recommended jobs are ordered from highest to lowest (match + preference boost), ties by job ID. | US-25 AC2, FR-76 |
| AC-BC11-06 | Only jobs whose match is at or above the active policy threshold are recommended (e.g. 59 excluded, 60 included at threshold 60). | US-25 AC3, FR-75 |
| AC-BC11-07 | Recommendations use the seeker's matching profile with the latest preferences overlaid (salary, locations, work arrangements), re-rank by a preference boost that never changes the percentage, never block on empty preferences, and include behavior signals only with consent. | US-25 AC4, FR-85, FR-89, US-14 AC2/AC3, G-XQ-30 |
| AC-BC11-08 | With behavior consent, the recommendation order combines the content-based match score with a collaborative score from similar seekers' engagement (reason `COLLABORATIVE` when it dominates); without consent it is content-based only. | US-25 AC5, FR-87, FR-88 |
| AC-BC11-09 | Scoring uses taxonomy codes from BC-09's normalized profiles (meaning beyond keywords), and a `SeekerMatchingProfileUpdated` event leads to refreshed matches and recommendations within 5 s (measured in T-BC11-I09). | US-25 AC6, FR-73, NFR-03 |
| AC-BC11-10 | Once a week each active seeker with eligible jobs gets up to 10 `WEEKLY_DIGEST` recommendations based on profile match and (with consent) behavior, and `WeeklyRecommendationsIssued` (#16) is published once per seeker per week. | US-26 AC1, FR-151 |
| AC-BC11-11 | A deactivated or deleted seeker receives no recommendations (in-app, ranked results, weekly) and appears in no employer list (candidates, search, shortlist, talent pool view). | US-27 AC1, US-16 AC2 |
| AC-BC11-12 | A criterion for which the seeker left data empty is scored as unknown and excluded from the overall score; it is never guessed or scored as 0 and no insight item is produced for it (e.g. no salary strength/gap without a salary expectation). | US-27 AC2, US-45 AC2, G-XQ-29 |
| AC-BC11-13 | Gender is not a scoring input: two otherwise identical jobs, one with a gender requirement, give identical scores; the scoring input types contain no gender. | US-27 AC3, NFR-158, TD D4 |
| AC-BC11-14 | Behavior signals are ignored and not stored while consent is off (the default); withdrawing consent deletes stored signals and recommendations revert to content-based. | US-27 AC4, Q-GAP-08 |
| AC-BC11-15 | For each of the employer's postings, `GetJobMatchSummaries` returns the number of matched candidates (above threshold and visible) and the number shortlisted. | US-35 AC1 (matched count), US-35 AC3 (matched, shortlisted metrics) |
| AC-BC11-16 | From a posting the employer can open its ranked Candidates and its shortlist (`GET …/candidates`, `GET …/shortlist`), owner-only. | US-35 AC2 |
| AC-BC11-17 | For an employer's recommendable job, `GetRankedCandidates` lists Candidates with their match percentage, ranked by overall score using the same six criteria as seeker matching. | US-43 AC1, AC2, FR-77, FR-91 |
| AC-BC11-18 | Only Candidates at or above the platform threshold are listed. | US-43 AC3, FR-75 |
| AC-BC11-19 | Seekers with a private profile never appear in ranked Candidates, candidate search, shortlists or talent pool views (checked at ranking and read time). | US-43 AC4, US-47 AC2, FR-94 |
| AC-BC11-20 | The system generates a shortlist of at most `shortlistSize` (default 100) top Candidates per employer job, excluding manually removed seekers. | US-44 AC1, FR-72 |
| AC-BC11-21 | The shortlist is regenerated when Candidates newly cross the threshold for the job, when the job profile or a seeker profile changes, or when the qualification requirement changes; `ShortlistGenerated` (#15) is published on first generation and when new Candidates enter. | US-44 AC2 |
| AC-BC11-22 | The owning employer can add and remove Candidates on its own shortlist; manual entries survive regeneration and manually removed Candidates are not re-added; other employers get 403. | US-44 AC3, FR-20, TD D2 |
| AC-BC11-23 | Each Candidate card shows strengths (met requirements, incl. matched skill codes) and gaps (missing required skills / unmet criteria). | US-45 AC1, FR-91 |
| AC-BC11-24 | Each Candidate card shows an overall fit (`STRONG`/`GOOD`/`PARTIAL`) and the salary expectation only if the seeker provided one; availability is absent in Phase 1 (BC11-Q10). | US-45 AC2, FR-95 |
| AC-BC11-25 | Candidate cards contain no data hidden by privacy settings: no name, no contact, nothing for private or inactive seekers (404). | US-45 AC3 |
| AC-BC11-26 | The owner can set per-job minimums (education level, years of experience, mandatory skills — active codes only). | US-46 AC1, FR-92 |
| AC-BC11-27 | Candidates not meeting the job's minimums (including candidates whose data for a set minimum is unknown) are excluded from that job's ranked Candidates and generated shortlist. | US-46 AC2, G-XQ-29 |
| AC-BC11-28 | Setting a job's minimums changes neither the platform policy nor other jobs' rankings. | US-46 AC3 |
| AC-BC11-29 | Employers can search Candidates by skills, education, training, experience and location; an availability filter is rejected with `MATCHING_AVAILABILITY_NOT_SUPPORTED` (not in Phase 1). | US-47 AC1, FR-93 |
| AC-BC11-30 | Candidate search results contain no contact details or names. | US-47 AC3 |
| AC-BC11-31 | Each accepted candidate search is recorded as employer activity by publishing exactly one `CandidateSearchPerformed` (#52) with `employerId`, `searchedBy`, optional `jobPostingId`, the searched `skillCodes` and the total `resultCount`, in the same transaction; rejected searches publish nothing. | US-47 AC4, FR-117, G-EV-05 |
| AC-BC11-32 | Employer users can add and remove a visible Candidate to/from their employer's talent pool; adding publishes `CandidateAddedToTalentPool` (#17). | US-48 AC1, FR-96 |
| AC-BC11-33 | A talent pool is readable and changeable only by users of the owning employer. | US-48 AC2 |
| AC-BC11-34 | When a seeker becomes private (#7) or requests deletion (#8), they are removed from every talent pool (and shortlist) automatically. | US-48 AC3, US-16 AC3 |
| AC-BC11-35 | `AdjustMatchingPolicy` sets the platform threshold (0–100) and creates a new active policy version. | US-59 AC1, FR-75 |
| AC-BC11-36 | `AdjustMatchingPolicy` sets one weight per criterion (skills, education, training, location, experience, salary); weights must be ≥ 0 and sum to 1. | US-59 AC2, FR-78 |
| AC-BC11-37 | After a policy change, new computations use the new version immediately and all existing matches are recalculated in the background (`ALL` task); `MatchingWeightsChanged` (#18) is published. | US-59 AC3 |
| AC-BC11-38 | Every policy change is a new version with who/when/why, published in #18 (with the v1 fields `weights`, `reason`, `rolledBackFromVersion`) for the BC-14 audit log; rollback creates a new version with the old values and never rewrites history. | US-59 AC4, FR-41, G-XQ-08 |
| AC-BC11-39 | `MatchGenerated` (#14) is published only when a match crosses into above-threshold; the employer receives shortlist summaries (#15), not per-match events. | TD §5.5, Q-DOM-06 |
| AC-BC11-40 | On `AccountDeletionRequested` (#8) all MR data of the seeker is deleted and `SeekerDataPurged(context = MR)` (#46) is published in the same transaction (again on a repeated #8). | US-16 AC3, NFR-33, NFR-37, G-XQ-19 |
| AC-BC11-41 | When a job is paused, expired, archived or suspended, or its employer is deactivated, its matches are withdrawn and it is neither recommended nor ranked; a later `JobPublished` makes it recommendable again. | EM #21d, #22, #25–#28, Q-GAP-04 |
| AC-BC11-42 | After `JobSeekerReactivated` (#48) the seeker is active again: withdrawn matches are recalculated (crossings publish #14), the seeker receives recommendations again and reappears in employer lists and talent pool views if visible. | US-16 AC2 (reversal), FR-39, G-EV-01 |
| AC-BC11-43 | After `EmployerReactivated` (#51) the employer's jobs are no longer blocked by the employer flag; jobs that are otherwise recommendable are recalculated and recommended again; paused jobs return only after `JobPublished` (#22). | FR-39, G-EV-04 |
| AC-BC11-44 | The seed policy (version 1) has weights SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05, threshold 60 and shortlist size 100. | US-59 (baseline), G-HQ-04 |
| AC-BC11-45 | A job's gender requirement never filters or ranks Candidates: Candidates for a job with a gender requirement are the same as for the same job without it. | US-27 AC3, G-HQ-05 (MoL/PEF to confirm) |
| AC-BC11-46 | `MatchingPolicyAdminApi.adjust` and `rollBack` return `Result<Integer>` (new version) on success and a `Result` failure with the module error code and kind otherwise. | US-59, G-XQ-02, XR-20 |
| AC-BC11-47 | After a seeker's purge, no late event or task re-creates a projection, match, recommendation, behavior or outcome row for that seeker; a repeated #8 is still acknowledged. | US-16 AC3, NFR-37, Saga Catalog §2.5 |

---

## Appendix A — Open questions

All questions are resolved by the G0 decisions of 2026-11-30 (`build/questions.md` §G, §H). Two stay "accepted default; MoL/PEF to confirm" (non-blocking). New cross-module points are in Appendix C.

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC11-Q01 | Projections need profile contents, but #12/#13 carry ID + version only (= BC09-Q03). | DEFAULTABLE (G2) | MR subscribers call BC-09 `MatchingProfileReader` (outside the scoring loop); add to EM §6. | BC-09, BC-11, EM §6 | **Resolution: G-XQ-06** — accepted; in EM §6 (re-synced 2026-11-30). |
| BC11-Q02 | Phase 1 scoring rules per criterion, unknown / not-applicable handling and `OverallFit` bands. | DEFAULTABLE (G1; MPO may tune later) | As in §7.1. | BC-11, BC-14 | **Resolution: G-HQ-03** — accepted as §7.1. |
| BC11-Q03 | Seed policy values (version 1). | DEFAULTABLE (G0) | SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05; threshold 60; shortlist size 100. | BC-11, BC-14 | **Resolution: G-HQ-04** — accepted (§5.1, AC-BC11-44). |
| BC11-Q04 | TD withdraws matches when the seeker is "not visible", but US-15 AC3 says private seekers still receive job recommendations. | DEFAULTABLE (G0) | WITHDRAWN only for inactive/deleted seekers and non-recommendable jobs; visibility via `CandidateVisibilityPolicy` (INV-07). | BC-11 | **Resolution: §G.4 (accepted at G0)** — as proposed. |
| BC11-Q05 | Initial `visibleToEmployers` in the projection. | DEFAULTABLE (G0) | Config `jobsite.matching.default-visibility`, same as BC-04 (default `PUBLIC`). | BC-04, BC-11 | **Resolution: G-XQ-26** — `PUBLIC` (T-BC11-A49). |
| BC11-Q06 | Reactivated seekers cannot be re-included: no reactivation event. | BLOCKING (reactivation only) | Consume the proposed `JobSeekerReactivated`. | BC-04, BC-11, EM | **Resolution: G-EV-01** — #48 consumed (`OnJobSeekerReactivated`, AC-BC11-42). |
| BC11-Q07 | A "legally valid" gender requirement may filter, but MR has no seeker gender (D4). | DEFAULTABLE (G0) — legal reading | Carried but never filters or scores. | BC-04, BC-07, BC-09, BC-11 | **Resolution: G-HQ-05** — accepted default; MoL/PEF to confirm (INV-20, AC-BC11-45). |
| BC11-Q08 | Candidate searches must be recorded as employer activity, but no event exists. | BLOCKING (AC-BC11-31 only) | Add `CandidateSearchPerformed` (MR → ACT). | BC-10, BC-11, EM | **Resolution: G-EV-05** — #52 published (§8.1, AC-BC11-31 unblocked). |
| BC11-Q09 | Employers need candidate display data (name, photo) but MR holds none. | DEFAULTABLE (G0) | UI joins cards with a new BC-04 employer-facing read (PUBLIC + ACTIVE only, `fieldVisibility` applied). | BC-04, BC-11 | **Resolution: G-XQ-33** — accepted default; MoL/PEF to confirm (contact disclosure). |
| BC11-Q10 | "Availability" is not modelled in BC-04 or TD. | DEFAULTABLE (G0) | Not in Phase 1: card `availability = null`; availability filter rejected (400). | BC-04, BC-11 | **Resolution: §G.4 (accepted at G0)** — as proposed. |
| BC11-Q11 | Should `matchPercentages` include below-threshold scores? | DEFAULTABLE (G1) | Yes (display only). | BC-11, BC-12 | **Resolution: G-XQ-31** — yes, display only; 800 ms caller budget; ≤ 200 ids. |
| BC11-Q12 | Recalculation writes many `Match` aggregates; cleanup and purge touch several aggregates. | DEFAULTABLE (G0) | Chunks ≤ 200 per transaction; cleanup/purge of one seeker in one transaction. | BC-11 | **Resolution: G-XQ-19** — chunks ≤ 200 and purge are named exceptions (Foundations §6.2); shortlist/pool **cleanup is not**, so it now runs one aggregate per transaction (`SEEKER_CLEANUP`). |
| BC11-Q13 | When is `ShortlistGenerated` (#15) published? | DEFAULTABLE (G0) | First generation and whenever ≥ 1 new seeker enters. | BC-11, BC-15 | **Resolution: §G.4 (accepted at G0)** — as proposed. |
| BC11-Q14 | May an employer manually add a Candidate who fails the job's minimums? | DEFAULTABLE (G0) | Yes; must be visible and active. | BC-11 | **Resolution: §G.4 (accepted at G0)** — as proposed. |
| BC11-Q15 | Unknown seeker data vs a set qualification minimum. | DEFAULTABLE (G0) | Unknown does not satisfy a set minimum. | BC-11 | **Resolution: G-XQ-29** — unknown is null, neutral for scoring, does not satisfy a set minimum. |
| BC11-Q16 | Recommender details (collaborative weight, boost, weekly count, repetition window, `SAVED_SEARCH`). | DEFAULTABLE (G1) | 0.8/0.2; +5 per preference; weekly top 10, no repeat within 4 weeks; `SAVED_SEARCH` unused. | BC-11, BC-12 | **Resolution: §G.4 (accepted at G0)** — as proposed. |
| BC11-Q17 | #18 payload also needs weights, reason and rollback source. | DEFAULTABLE (G2) | Add additively. | BC-11, BC-14 | **Resolution: G-XQ-08** — accepted as version 1 fields; the EM #18 payload column now lists them. |
| BC11-Q18 | R3 forbids `Result` in contracts. | DEFAULTABLE (G0) | DTO outcomes (`PolicyChangeOutcome`) or allow `Result`. | Foundations R3, all `contracts.api` | **Resolution: G-XQ-02 (XR-02, XR-20)** — R3 amended; `MatchingPolicyAdminApi` returns `Result<Integer>`; `PolicyChangeOutcome` removed. |
| BC11-Q19 | EM does not list MR as #22 subscriber; no employer reactivation event. | DEFAULTABLE (G0) | MR consumes #22; add to EM. | BC-07, BC-11, EM | **Resolution: G-XQ-07** — MR is a #22 subscriber in EM; employer reactivation via #51 (G-EV-04). |
| BC11-Q20 | #6 is not consumed by BC-09, so profile preference parts go stale. | DEFAULTABLE (G0) | MR overlays the latest #6 values and recalculates. | BC-04, BC-09, BC-11 | **Resolution: G-XQ-30** — accepted; overlay rule and stamp in §5.0, §5.2. |
| BC11-Q21 | US-35 AC3 "views" and "saved" per posting are not in MR. | DEFAULTABLE (G0) | BC-10 exposes per-posting counts; MR provides matched/shortlisted only. | BC-10, BC-11, UI | **Resolution: G-XQ-35** — the front-end composes the dashboard from BC-05, BC-07, BC-11 and BC-10 read APIs. |
| (ref) Q-PROC-01 | Event versioning. | BLOCKING (G2) | Foundations §6.5 default. | §8.1 events | **Resolution: §H (G0)** — additive-only. |

---

## Appendix B — Traceability

| Story AC | Covered by | Notes |
|---|---|---|
| US-12 AC1 | gap: BC-04 (profile completeness, `ProfileCompletenessCalculator`) | not MR |
| US-12 AC2 | AC-BC11-01 | |
| US-12 AC3 | gap: BC-04 (nudges, BC04-Q09) | not MR |
| US-16 AC2 | AC-BC11-11, AC-BC11-42 | hide on #9, re-include on #48 |
| US-16 AC3 | AC-BC11-34, AC-BC11-40, AC-BC11-47 | owner of the story: BC-04; purge guard (Saga §2.5) |
| US-22 AC1 | AC-BC11-03 | sorting by date/deadline and the sort UI are BC-12 |
| US-22 AC2 | AC-BC11-02 | |
| US-22 AC3 | AC-BC11-03 | guest ranking by relevance is BC-12; MR is not called for guests |
| US-25 AC1 | AC-BC11-04 | |
| US-25 AC2 | AC-BC11-05 | |
| US-25 AC3 | AC-BC11-06 | |
| US-25 AC4 | AC-BC11-07 | |
| US-25 AC5 | AC-BC11-08 | |
| US-25 AC6 | AC-BC11-09 | semantic normalization itself is BC-09 (AC-BC09-03) |
| US-26 AC1 | AC-BC11-10 | "search history" enters only via consented behavior signals (#37) |
| US-26 AC2 | gap: BC-15 delivers the digest (email + in-app, Q-DOM-04 decided) | MR publishes #16 |
| US-26 AC3 | gap: BC-15 notification preferences | MR still issues; BC-15 suppresses |
| US-27 AC1 | AC-BC11-11 | |
| US-27 AC2 | AC-BC11-12 | profile side: AC-BC09-11 |
| US-27 AC3 | AC-BC11-13, AC-BC11-45 | gender requirement never filters (G-HQ-05, MoL/PEF to confirm) |
| US-27 AC4 | AC-BC11-14, AC-BC11-08 | consent setting in BC-04 (AC-BC04-43) |
| US-35 AC1 | AC-BC11-15 | posting list and status are BC-07; composition by the front-end (G-XQ-35) |
| US-35 AC2 | AC-BC11-16 | |
| US-35 AC3 | AC-BC11-15 | views/saved counts: BC-10 read API, composed by the front-end (G-XQ-35) |
| US-43 AC1 | AC-BC11-17 | |
| US-43 AC2 | AC-BC11-17 | |
| US-43 AC3 | AC-BC11-18 | |
| US-43 AC4 | AC-BC11-19 | |
| US-44 AC1 | AC-BC11-20 | |
| US-44 AC2 | AC-BC11-21 | |
| US-44 AC3 | AC-BC11-22 | |
| US-45 AC1 | AC-BC11-23 | |
| US-45 AC2 | AC-BC11-24, AC-BC11-12 | availability: not in Phase 1 (BC11-Q10) |
| US-45 AC3 | AC-BC11-25 | display data from BC-04 employer-facing read (G-XQ-33, MoL/PEF to confirm) |
| US-46 AC1 | AC-BC11-26 | |
| US-46 AC2 | AC-BC11-27 | |
| US-46 AC3 | AC-BC11-28 | |
| US-47 AC1 | AC-BC11-29 | availability: not in Phase 1 (BC11-Q10) |
| US-47 AC2 | AC-BC11-19 | |
| US-47 AC3 | AC-BC11-30 | |
| US-47 AC4 | AC-BC11-31 | **covered** by #52 (G-EV-05); BC-10 logs `CANDIDATE_SEARCHED` |
| US-48 AC1 | AC-BC11-32 | |
| US-48 AC2 | AC-BC11-33 | |
| US-48 AC3 | AC-BC11-34 | |
| US-59 AC1 | AC-BC11-35, AC-BC11-46 | admin UI/endpoint is BC-14 |
| US-59 AC2 | AC-BC11-36 | |
| US-59 AC3 | AC-BC11-37 | |
| US-59 AC4 | AC-BC11-38 | audit entry stored by BC-14 from #18 |

---

## Appendix C — Revision notes for the orchestrator

New cross-module points found during this revision. BC-11 does not fix other packages.

| # | Note | Affects |
|---|---|---|
| C-1 | **Recommendation writes touch several aggregates** but are not in the Foundations §6.2 exception list: `IssueWeeklyRecommendationsForSeeker` creates up to 10 `Recommendation`s of one seeker; `RecordApplication` (#40) and `DismissRecommendation` update all open recommendations of one seeker–job pair. No invariant spans them. **Proposed new named exception:** "recommendations of one seeker (weekly issue ≤ 10, or the open recommendations of one pair)". A new exception needs a question in `build/questions.md` (Foundations §6.2), which this revision may not write. Until decided, the package keeps the single-transaction design and the reviewer will flag it. Alternative without an exception: split into one transaction per recommendation and publish #16 from a final step. | orchestrator, architect (Foundations §6.2) |
| C-2 | Shortlist/talent-pool cleanup after #7 PRIVATE / #9 now runs one aggregate per transaction (`SEEKER_CLEANUP`), because BC11-Q12's "cleanup in one transaction" is not a named exception. Read-time filtering hides the seeker in between. No other package is affected. | test-designer (Phase 1.3) |
| C-3 | **BC-14 `MatchingPolicyPort`**: both `adjust` and `rollBack` return `Result<Integer>` (no `Result<Void>` method). MR re-checks the role through kernel `CurrentUser.actor()`, so BC-14 must call the API synchronously inside the admin request (not from an async job), and `changedBy` must be `AdminId.forUserAccount(actor.userAccountId())`. | BC-14 |
| C-4 | **#52 `aggregateType = "CandidateSearch"`** is a label only; MR has no `CandidateSearch` aggregate and stores nothing about the search. `skillCodes` are sorted ascending; `resultCount` is the total hit count (not the page size). BC-10 must not expect a seeker id. | BC-10 |
| C-5 | **BC-04 employer-facing profile read** (G-XQ-33) is used only by the front-end to join names/photos onto `CandidateCardView` by `jobSeekerId`; BC-11 does not call it. If the human later wants the backend to join (one REST call per card list), BC-11 would need a new port; not planned. | BC-04, front-end workstream |
| C-6 | **Gender requirement display** (G-HQ-05): BC-11 exposes no gender data in candidate cards; display to seekers belongs to BC-07/BC-12 posting views. | BC-07, BC-12 |
| C-7 | **#51 has limited effect** because BC-07 pauses all postings on #21d and does not auto-resume (G-EV-04); MR becomes recommendable again only with #22. Behaviour is consistent with the EM, recorded here so BC-07/BC-15 tests do not expect re-matching on #51 alone. | BC-07, BC-15 |
| C-8 | **#6 overlay uses `locations = profile ∪ preference`**: a preferred location removed by the seeker stays in the profile part until BC-09's next build (#12). Accepted as a Phase 1 limitation; the clean fix is G-XQ-30's alternative (BC-04 also publishes #4 `["PREFERENCES"]`). | BC-04, BC-09 (optional) |
| C-9 | (G2) Saga Catalog §2.5 purge guard applied (INV-36). No other package changes because of it; BC-09/12/13 carry their own guard. | FYI |
