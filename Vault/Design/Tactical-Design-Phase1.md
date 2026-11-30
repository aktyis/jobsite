# Tactical Design: Phase 1 Bounded Contexts

> **Platform:** AI-Driven Job Matching Platform (MoL / PEF / Enabel)
> **Scope:** Phase 1 (SHALL requirements). Phase 2 items are only mentioned where a Phase 1 design choice must leave room for them.
> **Builds on:**
> - `DDD-Domain-Analysis.md`: subdomains, bounded contexts, ubiquitous language (§11–16)
> - `Event-Map-Phase1.md`: event catalog, publishers and subscribers, design rules
> - `User-Stories-Phase1.md` and `user-stories/US-*.md`: acceptance criteria, used here as the source of **invariants**
>
> **Language:** Every name follows the ubiquitous language. There is no "vector" wording (§15). *Candidate* and *Employer* are role terms (§16). Event numbers like `#22` refer to the Master Event Catalog in `Event-Map-Phase1.md` §2.

---

## 1. Purpose and how to read this document

The strategic design (the domain analysis) answers *"which bounded contexts exist and how do they relate?"*. This document answers the next question: **"what is inside each bounded context?"** For each context it defines:

| Building block | What this document specifies |
|---|---|
| **Aggregate** | The root, the entities and value objects inside it, and its consistency boundary |
| **Invariant** | A rule the aggregate must keep true after every command. Each one is traced to a user story (US-xx) or FR. |
| **Entity** | Objects with a local or global identity that live inside an aggregate |
| **Value Object** | Immutable, compared by value, self-validating |
| **Command** | An intention sent to exactly one aggregate |
| **Domain Event** | A past-tense fact the aggregate publishes (matches the Event Map) |
| **Domain Service** | Domain logic that spans aggregates or needs an outside capability |
| **Policy / Specification** | A business rule expressed as an object so it can be tested and changed on its own |
| **Repository** | One per aggregate root. It loads and saves the whole aggregate. |
| **Factory** | Used when creating an aggregate is non-trivial (e.g. from a partner import) |
| **Port (ACL)** | An interface the domain owns, implemented by an adapter to an external system or a generic subdomain |

**Investment follows the strategic classification:** the two Core contexts (§4, §5) get the richest model. The Supporting contexts (§6–§14) get a solid but simple model. The Generic contexts (§15) are reduced to ports.

---

## 2. Global modeling rules

These rules apply to every context. They come from the domain analysis and the Event Map design rules (§7 there).

1. **Reference other aggregates by ID only.** No object references across aggregate or context boundaries. `JobPosting` holds an `EmployerId`, never an `Employer` object.
2. **One transaction = one aggregate.** A command changes exactly one aggregate. Anything that must change in another aggregate happens through a domain event (eventual consistency).
3. **Small aggregates.** An aggregate holds only what is needed to enforce its invariants. Large collections that grow without limit (activity, matches, applications) are separate aggregates, not lists inside a root.
4. **Transactional outbox.** The aggregate change and its events are saved in the same transaction and published afterwards.
5. **Idempotent handlers.** Every event carries an `eventId`. Handlers ignore duplicates.
6. **Ordering per aggregate.** Events are partitioned by aggregate ID, so `JobPublished` is never processed after `JobExpired` for the same job.
7. **IDs, not personal data, in events.** No names, phone numbers, emails or CV text in payloads (NFR-39). Subscribers ask the owner if they need details.
8. **Admin actions are commands to the owner.** Back-Office never changes another context's data directly. The owning aggregate enforces its own rules and publishes the event.
9. **Bilingual by type.** User-facing text in the model uses `LocalizedText { ar, en }` where both languages are required (taxonomy labels, reference data). Free text written by a user is stored with its `Language`.
10. **No guessing of optional data.** An empty optional field stays empty. Nothing is inferred or defaulted (US-27 AC2).

### 2.1 Standard event envelope

```text
DomainEvent {
  eventId        : UUID
  eventType      : string        // e.g. "JobPublished"
  version        : int           // schema version of this event type
  occurredAt     : Instant (UTC)
  aggregateType  : string        // e.g. "JobPosting"
  aggregateId    : string
  correlationId  : UUID          // ties together one user journey
  causationId    : UUID?         // the event or command that caused this one
  payload        : object        // IDs + minimum fields only
}
```

---

## 3. Shared Kernel (cross-context types)

Only small, stable value types are shared. They are versioned as one library, and any change needs agreement from every team that uses them. Everything else stays inside its own context.

| Type | Kind | Shape / rules | Used by |
|---|---|---|---|
| `JobSeekerId`, `EmployerId`, `JobPostingId`, `PartnerId`, `AdminId`, `DocumentId` | Identity VO | Opaque UUID. Never parsed for meaning. | All |
| `SkillCode`, `OccupationCode`, `TrainingProgramCode` | Identity VO | Code from the Taxonomy (e.g. ESCO/ISCO-based). Format-validated. | TAX, JSP, JP, CVA, MR, JD |
| `TaxonomyVersion` | VO | Monotonic integer | TAX, CVA, MR |
| `LocalizedText` | VO | `{ ar: string, en: string }`. Both required for reference data. | TAX, BO, CMS |
| `Language` | VO (enum) | `AR`, `EN` (extensible, §6.2 of the SRS) | All |
| `Location` | VO | `governorate` + optional `locality`, from reference data. Supports the West Bank / Gaza split (NFR-162). | JSP, JP, MR, JD |
| `SalaryRange` | VO | `min`, `max`, `currency` (ILS default). `min ≤ max`, both ≥ 0. Either bound may be empty. | JSP, JP, MR |
| `ExperienceRange` | VO | Years, `min ≤ max` | JP, MR |
| `EducationLevel` | VO (enum from reference data) | Ordered, so "at least Bachelor" can be compared | JSP, JP, MR |
| `WorkArrangement` | VO (enum) | `PHYSICAL`, `ONLINE`, `HYBRID` | JSP, JP, MR, JD |
| `ContractType` | VO (enum) | `FULL_TIME`, `PART_TIME`, `TRAINING`, `PROJECT_BASED` | JP, JSP, JD |

> **Not shared on purpose:** `JobSeeker`, `Employer` and `JobPosting` models. Each context keeps its own model or a local projection, following §16 of the domain analysis (same thing, different model per context).

---

## 4. 🟥 CV & Job Posting Analysis (Core)

**Responsibility:** Turn CVs and job descriptions into matching-ready profiles: extract fields, normalize skills against the taxonomy, attach confidence, and learn from corrections.
**SRS:** FR-05, FR-61, FR-73–74, FR-79–84 · **Stories:** US-10, US-11, US-21, US-38

### 4.1 Aggregates

#### `ParsedResume` (aggregate root)

One parse attempt of one CV file. A new upload creates a new `ParsedResume`. The old one is kept for audit until deletion.

| Element | Kind | Notes |
|---|---|---|
| `parsedResumeId` | Identity | |
| `resumeId`, `jobSeekerId`, `documentId` | References | From `ResumeUploaded` (#3) |
| `status` | VO `ParseStatus` | `REQUESTED → EXTRACTING → PARSED` or `→ FAILED` |
| `detectedLanguage` | VO `Language` | Mixed-language CVs record the dominant one |
| `extractedFields[]` | Entity `ExtractedField` | Local ID so a correction can target one field |
| ↳ `section` | VO | `PERSONAL`, `CONTACT`, `EDUCATION`, `EXPERIENCE`, `SKILL`, `CERTIFICATION`, `ACHIEVEMENT` (FR-80) |
| ↳ `rawValue` | string | The text as found in the CV |
| ↳ `normalizedValue` | VO, optional | e.g. a `SkillMention` resolved to a `SkillCode` |
| ↳ `confidence` | VO `ConfidenceScore` | 0–100. Immutable, compared by value. |
| ↳ `reviewState` | VO | `SUGGESTED`, `ACCEPTED`, `CORRECTED`, `REJECTED` |
| `taxonomyVersion` | VO | The version used for normalization, so re-normalization can be targeted |
| `failureReason` | VO, optional | Set only when `FAILED` |

**Invariants**
1. `extractedFields` can only be added while the status is `EXTRACTING`. A `PARSED` result is immutable except for `reviewState` and corrections.
2. A field with `confidence < ConfidencePolicy.lowConfidenceThreshold` is always flagged *needs review* (US-11 AC1, FR-83).
3. A `FAILED` parse has no extracted fields and must have a `failureReason`.
4. A correction keeps the original `rawValue` and `confidence`. It never overwrites them, because the pair (original, corrected) is the parser feedback (US-11 AC3).

**Commands → Events**

| Command | Event | Notes |
|---|---|---|
| `ParseResume(resumeId)` (reaction to #3) | `ResumeParsed` (#10) or `ResumeParsingFailed` (#11) | Async. Calls the `TextExtractor` port, then `ResumeParser`. |
| `RecordCorrection(fieldId, correctedValue)` (reaction to #5) | *(internal)* `ParserFeedbackRecorded` | Stored as training feedback. Not published outside the context. |
| `PurgeForSeeker(jobSeekerId)` (reaction to #8) | *(internal)* | Deletes every `ParsedResume` of the seeker |

#### `SeekerAnalysis` (aggregate root, ID = `jobSeekerId`)

Holds the **current** `SeekerMatchingProfile` for one seeker and its version. The glossary defines the profile itself as a value object. This aggregate is the thing with identity that owns the current value and replaces it as a whole.

| Element | Kind | Notes |
|---|---|---|
| `jobSeekerId` | Identity | |
| `profile` | VO `SeekerMatchingProfile` | See below. Replaced as a whole. |
| `profileVersion` | int | Increments on every rebuild |
| `builtFromTaxonomyVersion` | VO `TaxonomyVersion` | |

`SeekerMatchingProfile` (VO): `normalizedSkills: Set<WeightedSkill>`, `educationLevel`, `trainingPrograms: Set<TrainingProgramCode>`, `experience: ExperienceSummary` (total years, roles by occupation), `locations: Set<Location>` (current + preferred), `salaryExpectation: SalaryRange?`, `workArrangements`, `languages: Set<LanguageProficiency>`. The internal embedding is an **implementation field** of this VO and is never exposed in the language.

**Invariants**
1. Only **confirmed** profile data is used. Unconfirmed parse suggestions are never part of the profile (US-10 AC4, US-11 AC4).
2. Every skill in the profile resolves to an **active or retired** `SkillCode` in `builtFromTaxonomyVersion`. Free text that could not be normalized is kept out of the profile and reported, never silently dropped.
3. Empty optional fields stay empty. No inference (US-27 AC2).
4. **Gender is not part of the matching profile.** It is held only by Job Seeker Profile. This makes the fairness rule (§5.4) structural, not a filter someone could forget.

**Commands → Events:** `RebuildSeekerProfile(jobSeekerId)` (reaction to #4, #5, #36, or after the seeker confirms a parse) → `SeekerMatchingProfileUpdated` (#12).

#### `JobAnalysis` (aggregate root, ID = `jobPostingId`)

The mirror image on the demand side. Holds the current `JobRequirementProfile`.

`JobRequirementProfile` (VO): `occupation: OccupationCode`, `requiredSkills: Set<WeightedSkill>` (from the structured form **and** from description analysis), `educationLevel`, `trainingPrograms`, `experienceRange`, `location: Location?`, `workArrangement`, `salaryRange?`, `languages`, `genderRequirement: GenderRequirement?` (only if the posting states a legally valid requirement, see §5.4).

**Invariants**
1. Skills chosen by the employer in the structured form always win over skills inferred from the description. Inferred skills are added, never used to remove a chosen one.
2. Same taxonomy rule as `SeekerAnalysis`.

**Commands → Events:** `AnalyzeJobPosting(jobPostingId)` (reaction to #22, #23, #36) → `JobRequirementProfileUpdated` (#13).

### 4.2 Value objects (summary)

| VO | Rules |
|---|---|
| `ConfidenceScore` | Integer 0–100. `isLow(policy)` |
| `SkillMention` | `rawText`, `language`, `position` in source |
| `WeightedSkill` | `skillCode`, `importance` (`PRIMARY`/`SECONDARY` for seekers, `REQUIRED`/`PREFERRED` for jobs), `skillType` (`HARD`/`SOFT`) |
| `LanguageProficiency` | `language`, `level` (from reference data) |
| `ExperienceSummary` | `totalYears`, `rolesByOccupation: Map<OccupationCode, years>` |

### 4.3 Domain services

| Service | Responsibility | Depends on |
|---|---|---|
| `ResumeParser` | Interprets extracted text into `ExtractedField`s with confidence. Arabic + English (FR-81). | `TextExtractor` port (DLS), `LanguageModel` port (NLP primitives, bought/OSS) |
| `SkillNormalizer` | Maps a `SkillMention` to a `SkillCode` using labels and synonyms in both languages (FR-82). Returns the code plus a confidence. | `TaxonomyReader` port (TAX, OHS) |
| `JobPostingAnalyzer` | Keyword and semantic analysis of the description (FR-74) | `LanguageModel`, `SkillNormalizer` |
| `ProfileBuilder` | Builds `SeekerMatchingProfile` from the seeker's confirmed data, and `JobRequirementProfile` from the posting | `SeekerProfileReader`, `JobPostingReader` ports |
| `QueryUnderstanding` | Expands a search query semantically (synonyms, cross-language) for Job Discovery (FR-61, US-21) | `SkillNormalizer`, `Translator` port |

### 4.4 Policies

- **`ConfidencePolicy`**: `lowConfidenceThreshold` (configurable through Back-Office system settings, #39). Decides which fields are highlighted.
- **`ReNormalizationPolicy`**: on `TaxonomyUpdated` (#36), decides which `SeekerAnalysis` / `JobAnalysis` aggregates must be rebuilt (only those that use a changed or retired code).

### 4.5 Repositories and ports

`ParsedResumeRepository`, `SeekerAnalysisRepository`, `JobAnalysisRepository`.
Ports: `TextExtractor`, `Translator` (DLS), `LanguageModel` (NLP infrastructure), `TaxonomyReader` (TAX), `SeekerProfileReader` (JSP), `JobPostingReader` (JP).

---

## 5. 🟥 Matching & Recommendation (Core)

**Responsibility:** Two-way matching: score each seeker–job pair, rank jobs for seekers and candidates for employers, keep shortlists and talent pools, apply the matching policy, explain fit, and respect privacy and fairness.
**SRS:** FR-63, FR-70–78, FR-85–96, FR-151 · **Stories:** US-22, US-25–27, US-43–48, US-59

### 5.1 Local projections (read models owned by this context)

Matching must never call other contexts in the scoring loop (NFR-03, ≤ 5 s). It keeps local copies, updated from events:

| Projection | Built from | Holds |
|---|---|---|
| `SeekerMatchingView` | #12 (CVA), #6, #7, #8, #9 (JSP) | `jobSeekerId`, `SeekerMatchingProfile`, `JobPreference`, `isVisibleToEmployers`, `isActive` |
| `JobMatchingView` | #13 (CVA), #22, #25–28 (JP), #21d (EMP) | `jobPostingId`, `employerId?`, `JobRequirementProfile`, `isRecommendable` |
| `BehaviorProfile` | #37 (ACT) | Aggregated, weighted behavior signals per seeker, for collaborative filtering (FR-87) |

These are **not aggregates**. They have no invariants of their own and can be rebuilt from the event stream.

### 5.2 Aggregates

#### `MatchingPolicy` (aggregate root, singleton per platform, versioned)

What counts as a "good match". Owned by the Matching Policy Owner role (US-59).

| Element | Kind | Notes |
|---|---|---|
| `policyVersion` | Identity part | Each change creates a new version. Old versions are kept for rollback and audit. |
| `weights` | VO `MatchingWeights` | One weight per `MatchingCriterion`: `SKILLS`, `EDUCATION`, `TRAINING`, `LOCATION`, `EXPERIENCE`, `SALARY` (FR-71, FR-78) |
| `threshold` | VO `MatchThreshold` | 0–100, e.g. 60 (FR-75) |
| `shortlistSize` | VO | e.g. 100 (FR-72) |
| `status` | VO | `ACTIVE` or `SUPERSEDED` |
| `changedBy`, `changedAt`, `reason` | | For the audit log |

**Invariants**
1. Every criterion has a weight. Weights are ≥ 0 and sum to 1.0 (or 100%).
2. `0 ≤ threshold ≤ 100`.
3. Exactly one version is `ACTIVE` at any time.
4. Rollback (US-59 AC4) creates a **new** version with the old values. History is never rewritten.

**Commands → Events:** `AdjustMatchingPolicy(weights, threshold, reason)` and `RollBackMatchingPolicy(toVersion)` (both sent by Back-Office) → `MatchingWeightsChanged` (#18). The context then starts a background re-ranking.

#### `Match` (aggregate root, ID = `jobSeekerId` + `jobPostingId`)

The **Candidate** role made concrete: one seeker considered for one job. Kept as its own small aggregate because there are many per seeker and many per job.

| Element | Kind | Notes |
|---|---|---|
| `matchId` | Identity | Derived from the pair, so recalculation is idempotent |
| `jobSeekerId`, `jobPostingId`, `employerId?` | References | |
| `score` | VO `MatchScore` | `overall` 0–100 + `breakdown: Map<MatchingCriterion, 0–100>` |
| `fitInsight` | VO `FitInsight` | `strengths[]`, `gaps[]`, `overallFit` (`STRONG`/`GOOD`/`PARTIAL`) (FR-91, FR-95) |
| `computedWith` | VO | `policyVersion`, `seekerProfileVersion`, `jobProfileVersion` |
| `state` | VO | `ABOVE_THRESHOLD`, `BELOW_THRESHOLD`, `WITHDRAWN` (seeker hidden/deleted or job not recommendable) |

**Invariants**
1. A match is only `ABOVE_THRESHOLD` if `score.overall ≥ threshold` of the policy version it was computed with.
2. A match is `WITHDRAWN` whenever the seeker is not visible/active or the job is not recommendable. A withdrawn match is never shown to anyone (US-27 AC1, US-43 AC4).
3. `FitInsight` never contains data the seeker has hidden by privacy settings (US-45 AC3). Salary appears only if the seeker provided it (US-45 AC2).
4. A recalculation with the same three versions gives the same result (deterministic scoring), so duplicate events are harmless.

**Events:** `MatchGenerated` (#14), published only when a match **crosses** into `ABOVE_THRESHOLD` (not on every recalculation), so notifications are not flooded.

#### `Shortlist` (aggregate root, ID = `jobPostingId`)

The employer's working list of top candidates for one job (FR-72, FR-20, US-44).

| Element | Kind | Notes |
|---|---|---|
| `jobPostingId`, `employerId` | Identity / owner | |
| `entries[]` | Entity `ShortlistEntry` | `jobSeekerId`, `origin` (`GENERATED` / `MANUAL`), `rankAtGeneration`, `addedAt` |
| `generatedWith` | VO | Policy version and generation time |

**Invariants**
1. Generated entries ≤ `MatchingPolicy.shortlistSize`.
2. A seeker appears at most once.
3. **Manual entries survive regeneration.** A refresh replaces only `GENERATED` entries (US-44 AC3). Manually removed candidates are remembered and not re-added by the generator.
4. Only the owning employer can change it.
5. Entries for seekers who become private, deactivated or deleted are removed (event-driven).

**Commands → Events:** `GenerateShortlist` (system) → `ShortlistGenerated` (#15). `AddToShortlist`, `RemoveFromShortlist` (employer) → internal events, logged by ACT.

#### `TalentPool` (aggregate root, ID = `employerId`)

An employer's saved candidates for future openings (FR-96, US-48).

**Invariants**
1. A seeker appears at most once.
2. Visible only to users of the owning employer (US-48 AC2).
3. A seeker who becomes private or is deleted is removed automatically (US-48 AC3).

**Commands → Events:** `AddCandidateToTalentPool` → `CandidateAddedToTalentPool` (#17). `RemoveCandidateFromTalentPool`.

> **Size note:** if talent pools grow large, split into one aggregate per `(employerId, jobSeekerId)` membership. Phase 1 volumes don't require it.

#### `JobQualificationRequirement` (aggregate root, ID = `jobPostingId`)

Employer-set minimums for one job (FR-92, US-46): `minEducationLevel?`, `minYearsExperience?`, `mandatorySkills: Set<SkillCode>`.

**Invariants**
1. Applies to this job only and never changes the platform policy (US-46 AC3).
2. Only the owning employer can set it.
3. Mandatory skills must be active taxonomy codes.

#### `Recommendation` (aggregate root)

A job suggested to a seeker, tracked so the system can learn and measure (FR-85, FR-151).

| Element | Notes |
|---|---|
| `recommendationId`, `jobSeekerId`, `jobPostingId` | |
| `reason` | VO `RecommendationReason`: `CONTENT_BASED`, `COLLABORATIVE`, `SAVED_SEARCH`, with the top contributing criteria |
| `channel` | `IN_APP`, `WEEKLY_DIGEST` |
| `state` | `ISSUED → VIEWED → APPLIED` or `→ DISMISSED` |

**Invariant:** state only moves forward. **Events:** `WeeklyRecommendationsIssued` (#16) for the weekly batch.

### 5.3 Value objects (summary)

| VO | Rules |
|---|---|
| `MatchScore` | `overall` = weighted sum of `breakdown` under the given `MatchingWeights`, rounded. Constructed only by `MatchScoringService`. |
| `MatchingCriterion` | Enum of the six criteria (FR-71) |
| `MatchingWeights` | Invariant: complete and sums to 1.0 |
| `MatchThreshold` | 0–100 |
| `FitInsight` | `strengths`: requirements met; `gaps`: requirements missing; each item references a criterion and, for skills, a `SkillCode` |
| `CandidateSearchCriteria` | Skills, education, training, experience, location, availability (FR-93, US-47) |

### 5.4 Domain services

| Service | Operation (ubiquitous language) | Notes |
|---|---|---|
| `MatchScoringService` | **Calculate Match Score**(`SeekerMatchingProfile`, `JobRequirementProfile`, `MatchingPolicy`) → `MatchScore`, `FitInsight` | Pure function, no I/O. The core of the core. Algorithm is still TBD (SRS App. B), so the interface is stable and the implementation is pluggable (rules, similarity search, or hybrid). |
| `JobRanker` | **Rank Jobs** for a seeker (FR-76) | Filters by threshold, then orders by score. Applies `PreferenceConstraintPolicy` (FR-89). |
| `CandidateRanker` | **Rank Candidates** for a job (FR-77) | Applies `CandidateVisibilityPolicy` and the job's `JobQualificationRequirement` |
| `JobRecommender` | **Recommend Jobs** (FR-85, FR-87–88) | Combines content-based scores with the `BehaviorProfile` (collaborative). Produces `Recommendation`s. |
| `CandidateRecommender` | **Recommend Candidates** (FR-86, FR-90) | Uses `CandidateRanker` |
| `CandidateSearch` | Search the candidate database (FR-93) | Only visible seekers. Contact details masked (US-47 AC3). Emits an employer-activity signal (FR-117). |

### 5.5 Policies and specifications

| Policy | Rule | Source |
|---|---|---|
| `CandidateVisibilityPolicy` | A seeker is a possible Candidate only if `isActive && isVisibleToEmployers`. Checked at ranking **and** at read time (defense in depth). | FR-94, US-15, US-27, US-43 AC4 |
| `FairnessPolicy` | Gender is never a scoring input. A job's `GenderRequirement` can only *filter*, and only when it is marked as legally valid. The same rule applies to any other protected attribute added later. | NFR-158, US-27 AC3, Domain Analysis §8.3 |
| `PreferenceConstraintPolicy` | Seeker preferences (location, salary, work arrangement) re-rank results. Empty preferences never block recommendations. | FR-89, US-14 AC3 |
| `NoInferencePolicy` | A criterion with missing seeker data scores as *unknown* (neutral), not as zero or a guess. | US-27 AC2 |
| `NotificationWorthinessPolicy` | Publish `MatchGenerated` only on a threshold crossing, not on every recalculation. | Event Map §5 (fan-out volume) |

### 5.6 Repositories

`MatchingPolicyRepository`, `MatchRepository` (query by seeker and by job, both indexed), `ShortlistRepository`, `TalentPoolRepository`, `JobQualificationRequirementRepository`, `RecommendationRepository`. Projections have their own stores.

### 5.7 Recalculation flow

```mermaid
flowchart LR
    E12["SeekerMatchingProfileUpdated"] --> R1["Recalculate matches<br/>for one seeker"]
    E13["JobRequirementProfileUpdated"] --> R2["Recalculate candidates<br/>for one job"]
    E18["MatchingWeightsChanged"] --> R3["Background re-rank<br/>(all pairs, batched)"]
    R1 --> S["MatchScoringService<br/>(pure)"]
    R2 --> S
    R3 --> S
    S --> M["Match aggregates"]
    M -- "crossed threshold" --> E14["MatchGenerated"]
    R2 --> SL["Shortlist refresh"] --> E15["ShortlistGenerated"]
```

---

## 6. 🟨 Job Seeker Profile

**Responsibility:** Registration, multi-level onboarding, profile data, preferences, visibility, public link, documents, deactivation and deletion requests.
**SRS:** FR-01–12 · **Stories:** US-05, US-07–09, US-11–18

### 6.1 Aggregate: `JobSeeker` (root)

| Element | Kind | Notes |
|---|---|---|
| `jobSeekerId` | Identity | Same value as the IAM user ID link (`userAccountId`) |
| `name` | VO `PersonName` | First, last |
| `contact` | VO `ContactInfo` | `email: EmailAddress`, `mobile: MobileNumber` (Palestinian format validation) |
| `gender` | VO `Gender` | Respectful labels (NFR-158). **Not exported to Matching.** |
| `accountStatus` | VO | `PENDING_ACTIVATION → ACTIVE ⇄ DEACTIVATED`, `ACTIVE/DEACTIVATED → DELETION_REQUESTED → DELETED` |
| `onboardingLevel` | VO `OnboardingLevel` | `LEVEL_1`, `LEVEL_2`, `LEVEL_3` (FR-03) |
| `educationEntries[]` | Entity `EducationEntry` | Degree (`EducationLevel` + field), institution, dates |
| `experienceEntries[]` | Entity `WorkExperienceEntry` | Company, role (`OccupationCode?` + title text), period |
| `skillEntries[]` | Entity `SkillEntry` | `SkillCode`, `importance` (primary/secondary), `skillType` (hard/soft), `source` (`MANUAL`/`FROM_CV`) |
| `trainingEntries[]` | Entity `TrainingEntry` | `TrainingProgramCode?`, title, issuer, date |
| `recentSalary` | VO `Money?` | Optional, clearly marked |
| `currentAddress`, `permanentAddress` | VO `Address` (contains `Location`) | |
| `socialLinks[]`, `bio`, `personalStatement` | VO | Level 3, all optional. Links must be valid URLs (US-08 AC3). |
| `preferences` | VO `JobPreference` | Job type, industry, locations, `SalaryRange`, `WorkArrangement`. Replaced as a whole. |
| `visibility` | VO `ProfileVisibility` | `PUBLIC`, `PRIVATE` |
| `behaviorConsent` | VO `BehaviorConsent` | Opt-in for behavior-based matching. **Default: not given** (Q9 / Q-GAP-08, decided 2026-11-28). |
| `publicProfileLink` | VO `PublicProfileLink?` | Token-based URL and QR payload |
| `fieldVisibility` | VO | Which fields show on the public page (US-17 AC2) |
| `currentResume` | Entity `Resume` | `resumeId`, `documentId`, `fileType`, `uploadedAt`. Replaced on new upload. |
| `pendingSuggestions[]` | VO `ProfileSuggestion` | From `ResumeParsed` (#10). Awaiting accept/edit/reject. |
| `supplementaryDocuments[]` | Entity `SupplementaryDocument` | `documentId`, display name |

**Invariants**
1. **Level order.** Level 2 can be completed only after Level 1; Level 3 is optional and never blocks anything (US-08 AC2).
2. **Level 2 completeness.** Completing Level 2 requires at least one education entry, at least one skill and a current address. Only then is the seeker *eligible for matching* (US-07 AC4).
3. **Skills reference the taxonomy.** Every `SkillEntry` uses a `SkillCode`. A retired code is kept but flagged (US-56 AC2).
4. **Suggestions never overwrite confirmed data.** A `ProfileSuggestion` changes the profile only when the seeker accepts it (US-10 AC4, US-11 AC2).
5. **Public link rule.** `publicProfileLink` exists only if the seeker turned the feature on **and** `visibility = PUBLIC`. Switching to private or off invalidates the token (US-17 AC1, AC3).
6. **Public page never shows** mobile or email unless the seeker opts in (US-17 AC2).
7. **Deactivated or deletion-requested seekers are not visible**, whatever `visibility` says (US-16 AC2).
8. **Uniqueness of email and mobile** across all seekers (US-05 AC2). This is a cross-aggregate rule, enforced by a unique index plus the `RegistrationUniquenessChecker` domain service before creation.
9. **Activation gate.** A `PENDING_ACTIVATION` seeker cannot complete onboarding levels (US-06 AC4).

**Commands → Events**

| Command | Event |
|---|---|
| `RegisterJobSeeker` (Level 1 data) | `JobSeekerRegistered` (#1) |
| `ActivateJobSeeker` (reaction to IAM `UserAccountActivated`, #45) | *(state change; logged)* |
| `CompleteOnboardingLevel(level, data)` | `OnboardingLevelCompleted` (#2) + `ProfileUpdated` (#4) |
| `UploadResume(documentId)` | `ResumeUploaded` (#3) |
| `ApplyParseSuggestions(accepted[], corrected[], rejected[])` | `ProfileUpdated` (#4) + `ParsedInformationCorrected` (#5) if any were corrected |
| `EditProfileSection(...)` | `ProfileUpdated` (#4) |
| `SetJobPreferences(preferences)` | `JobPreferencesChanged` (#6) |
| `ChangeProfileVisibility(visibility)` | `ProfileVisibilityChanged` (#7) |
| `EnablePublicProfileLink` / `DisablePublicProfileLink` | *(local)* |
| `RequestAccountDeletion` | `AccountDeletionRequested` (#8) |
| `DeactivateJobSeeker(reason, byAdmin)` / `ReactivateJobSeeker` | `JobSeekerDeactivated` (#9) |
| `ChangeBehaviorConsent(consentGiven)` | `BehaviorConsentChanged` (#47) |
| `RecordPurgeAcknowledgment(context)` (reaction to `SeekerDataPurged`, #46) | *(process-manager state, §16.1)*; on the last acknowledgment → `DELETED` |

### 6.2 Domain services and policies

- `RegistrationUniquenessChecker`: checks email and mobile before `RegisterJobSeeker`.
- `ProfileCompletenessCalculator`: derives `ProfileCompleteness` (percentage + next missing section) for the nudges (US-12). A derived value, never stored as truth.
- `DataExportService`: builds the seeker's personal-data export before deletion (US-16 AC4, NFR-37).

### 6.3 Factory and repository

- `JobSeekerFactory.register(level1Data)`: validates VOs, sets `PENDING_ACTIVATION` and `LEVEL_1`.
- `JobSeekerRepository`: plus a query port `SeekerProfileReader` exposed to CVA (confirmed data only).

---

## 7. 🟨 Employer (incl. Employer Verification)

**Responsibility:** Company registration, activation, company profile, documents, and verification (automatic with manual fallback, Verified badge).
**SRS:** FR-13–21 · **Stories:** US-28–35
**Note:** The Event Map puts verification events in the Employer context. Verification is modeled as a **separate aggregate** in the same context, because its lifecycle and actors (MoL officer) differ from the company profile.

### 7.1 Aggregate: `Employer` (root)

| Element | Kind | Notes |
|---|---|---|
| `employerId` | Identity | |
| `companyIdentity` | VO `CompanyIdentity` | `companyId`, `registrationNumber?: RegistrationNumber`, `vatNumber?: VatNumber` (format rules) |
| `contact` | VO `ContactInfo` | Email, mobile |
| `registrationStep` | VO | `STEP_1_DONE`, `STEP_2_DONE` (US-28 AC4) |
| `status` | VO `EmployerStatus` | `PENDING_ACTIVATION → ACTIVE`, `ACTIVE → DEACTIVATED / BANNED`, reversible by admin |
| `verificationStatus` | VO `VerificationStatus` | `UNVERIFIED`, `PENDING`, `VERIFIED`, `REVOKED`. Updated from the `VerificationRequest` outcome. |
| `profile` | Entity `CompanyProfile` | Name, description, `Industry`, `CompanySize`, `Address`, website, `logo: DocumentId?`, `images[]` |
| `documents[]` | Entity `CompanyDocument` | `documentId`, `documentType` (e.g. registration certificate). Never visible to seekers (US-34 AC2). |
| `members[]` | Entity `EmployerMembership` | `userAccountId` (IAM), `role` (`OWNER` / `RECRUITER`), `addedAt`. Says which IAM users act for this employer (Q-GAP-09, decided 2026-11-28). |

**Invariants**
1. `companyId` and `registrationNumber` are unique across employers (US-28 AC3). Enforced like the seeker uniqueness rule.
2. The **Verified badge is derived**, never stored: `hasBadge = verificationStatus == VERIFIED && status == ACTIVE` (US-32).
3. Only `ACTIVE` employers can be verified.
4. Company documents are readable only by the owner and authorized admins.
5. **At least one `OWNER` membership** at all times. The registering user becomes the first `OWNER`.
6. **A user account belongs to at most one employer** (Phase 1 assumption). Ownership checks in JP and MR ("only my company", US-39 AC1, US-48 AC2) go through the `EmployerMembershipReader` query port.

**Commands → Events:** `RegisterEmployer` → `EmployerRegistered` (#19) · `ActivateEmployerAccount` (reaction to IAM `UserAccountActivated`, #45) → `EmployerActivated` (#20) · `AddMember(userAccountId, role)` / `RemoveMember(userAccountId)` *(local; audited)* · `UpdateCompanyProfile` → `EmployerProfileUpdated` (#21c) · `DeactivateEmployer` / `BanEmployer` (from BO) → `EmployerDeactivated` (#21d) · `MarkVerified(method)` (internal, from the verification outcome) → `EmployerVerified` (#21a) · `RevokeVerification(reason)` (from BO).

### 7.2 Aggregate: `VerificationRequest` (root)

```mermaid
stateDiagram-v2
    [*] --> AutoCheckPending: EmployerActivated
    AutoCheckPending --> Verified: registry confirms all checks
    AutoCheckPending --> ManualReview: a check fails / registry unavailable
    ManualReview --> Contacted: officer contacted company
    Contacted --> ManualReview
    ManualReview --> Verified: officer approves
    ManualReview --> Rejected: officer rejects (reason)
    Contacted --> Verified
    Contacted --> Rejected
    Verified --> [*]
    Rejected --> [*]
```

| Element | Notes |
|---|---|
| `verificationRequestId`, `employerId` | |
| `state` | As in the diagram |
| `autoCheckResult` | VO `RegistryCheckResult`: per check (registration number, VAT, mobile) `MATCH` / `MISMATCH` / `UNAVAILABLE` |
| `decisions[]` | Entity `VerificationDecision`: `officerId`, `decision`, `reason`, `at` |

**Invariants**
1. Only one **open** request per employer.
2. `Verified` by the automatic path requires **all three** checks to be `MATCH` (US-30 AC1–2).
3. `Rejected` requires a reason (US-31 AC2).
4. Terminal states are final. A new attempt is a new request.

**Events:** `EmployerVerificationFailed` (#21b) when moving to `ManualReview`. On `Verified`, the `Employer` aggregate is told to `MarkVerified`, which publishes `EmployerVerified` (#21a).

### 7.3 Domain service and port

- `AutomaticVerificationService`: calls the `GovernmentRegistry` port (ACL) synchronously and records the `RegistryCheckResult`.
- `GovernmentRegistry` port: Phase 1 adapter may be a **stub that always returns `UNAVAILABLE`**, which makes manual review the default path (Domain Analysis §13.3 item 1). The domain does not change when a real adapter arrives in Phase 2.

**Repositories:** `EmployerRepository`, `VerificationRequestRepository`. **Query port:** `EmployerMembershipReader` (userAccountId → employerId, role), exposed to JP and MR for ownership checks.

---

## 8. 🟨 Job Posting & Management

**Responsibility:** The job posting lifecycle, structured and standardized job data (Schema.org), ownership, visibility, deadlines, status history, and moderation outcomes.
**SRS:** FR-54–58, FR-67–69, FR-45 (outcome) · **Stories:** US-36–42, US-51 AC3, US-57

### 8.1 Aggregate: `JobPosting` (root)

| Element | Kind | Notes |
|---|---|---|
| `jobPostingId` | Identity | |
| `source` | VO `PostingSource` | `EmployerSource(employerId)` or `PartnerSource(partnerId, externalJobRef, attribution: SourceAttribution)` |
| `title`, `summary` | VO | With `Language` |
| `occupation` | VO `OccupationCode` | |
| `requiredSkills` | VO `Set<RequiredSkill>` | `SkillCode` + `REQUIRED`/`PREFERRED` |
| `contractType` | VO `ContractType` | |
| `educationLevel` | VO `EducationLevel` | |
| `experienceRange` | VO `ExperienceRange?` | |
| `workFormat` | VO `WorkFormat` | `WorkArrangement` + `Location` (required when physical/hybrid) |
| `genderRequirement` | VO `GenderRequirement` | `ANY` by default. A specific value requires `legalJustification` (see FairnessPolicy). |
| `headcount` | VO | ≥ 1 |
| `languageRequirements` | VO `Set<LanguageProficiency>` | |
| `salaryRange` | VO `SalaryRange?` | |
| `deadline` | VO `ApplicationDeadline` | `date` + `autoClose: boolean` |
| `visibility` | VO `PostingVisibility` | `PUBLIC`, `PRIVATE`, `TARGETED(audience)` |
| `externalLink` | VO `Url?` | |
| `status` | VO `JobPostingStatus` | See state machine |
| `statusHistory[]` | Entity `StatusHistoryEntry` | Append-only: `from`, `to`, `at`, `actor` (`EMPLOYER`/`SYSTEM`/`ADMIN`/`PARTNER_IMPORT`), `actorId`, `reason?` |

#### Status state machine

The SRS lists `Draft, Active, Paused, Expired, Archived` (FR-68). Moderation (FR-45, #28 `JobSuspended`) needs one more state, so `Suspended` is added here (see open question Q3).

```mermaid
stateDiagram-v2
    [*] --> Draft: CreateJobPosting
    Draft --> Active: Publish
    Active --> Paused: Pause
    Paused --> Active: Resume
    Active --> Expired: deadline passed (autoClose, system)
    Expired --> Active: Renew (new deadline)
    Active --> Suspended: Suspend (admin, reason)
    Paused --> Suspended: Suspend (admin, reason)
    Suspended --> Active: Reinstate (admin)
    Draft --> Archived: Archive
    Active --> Archived: Archive
    Paused --> Archived: Archive
    Expired --> Archived: Archive
    Suspended --> Archived: Remove (admin)
    Archived --> [*]
```

**Invariants**
1. **Only valid transitions** (diagram above). Anything else is rejected with a domain error (US-41 AC2).
2. **Ownership.** For `EmployerSource`, only that employer may edit, extend, pause, resume, renew or archive (US-39 AC1). Admins act only through `Suspend`, `Reinstate`, `Remove`. For `PartnerSource`, changes come only from partner imports.
3. **Publish rule.** `Publish` and `Renew` require the `SchemaOrgCompliance` specification to pass (all required JobPosting fields present and valid) and `deadline.date` in the future (US-36 AC2, US-37 AC2).
4. **Deadline extension** must be later than the current deadline (US-39 AC2).
5. **Suspend requires a reason** (US-57 AC2). Only an admin can leave `Suspended`.
6. **Every transition appends a `StatusHistoryEntry`.** History is read-only (US-42).
7. **Skills and occupation** must be active taxonomy codes at publish time. A code retired later is flagged, not removed (US-56 AC2).
8. **Partner postings follow the same lifecycle** as employer postings (US-51 AC3) and always carry `SourceAttribution` with a backlink (FR-30).
9. If the employer is deactivated (#21d), all of that employer's `Active` postings move to `Paused` with actor `SYSTEM`.

**Commands → Events**

| Command | Actor | Event |
|---|---|---|
| `CreateJobPosting` | Employer | *(Draft, no public event)* |
| `PublishJobPosting` | Employer | `JobPublished` (#22) |
| `EditJobPosting` | Employer | `JobUpdated` (#23) if Active |
| `ExtendDeadline` | Employer | `JobDeadlineExtended` (#24) |
| `ChangeVisibility` | Employer | `JobUpdated` (#23) |
| `PauseJobPosting` / `ResumeJobPosting` | Employer | `JobPaused` (#25) / `JobPublished` (#22) |
| `ExpireJobPosting` | System (scheduler) | `JobExpired` (#26) |
| `RenewJobPosting(newDeadline)` | Employer | `JobPublished` (#22) |
| `ArchiveJobPosting` | Employer | `JobArchived` (#27) |
| `SuspendJobPosting(reason)` / `RemoveJobPosting(reason)` / `ReinstateJobPosting` | Admin (via BO) | `JobSuspended` (#28) / `JobArchived` (#27) / `JobPublished` (#22) |
| `ImportFromPartner(canonicalJob)` (reaction to #35) | Partner import | `JobPublished` (#22), or `JobUpdated` (#23) for a known `externalJobRef` |

### 8.2 Specifications, services, factory

- `SchemaOrgCompliance` (specification): checks the posting against the Schema.org JobPosting required fields (FR-56). The same specification is used by Partner Integration before import, so both sides agree.
- `JobExpiryScheduler` (application service): daily/hourly, finds `Active` postings past their deadline with `autoClose = true` and sends `ExpireJobPosting`.
- `OwnershipCheck`: synchronous check of the caller's `EmployerId` against `source` (Event Map §6).
- `JobPostingFactory.fromPartnerImport(canonicalJob, partnerId, attribution)`: builds an `Active` posting with `PartnerSource`.

**Repository:** `JobPostingRepository` (lookup by `externalJobRef` for partner updates).

---

## 9. 🟨 Job Discovery

**Responsibility:** Search (basic, advanced, semantic), browse as a guest, the Interested List, saved searches and alerts.
**SRS:** FR-59–66, §4.1 · **Stories:** US-01–02, US-19–24

### 9.1 Read model: `JobListing` (projection, not an aggregate)

Built from Job Posting (#22–28) and Employer (#21a, #21c) events. Holds what the search page needs: title, company name, logo, `hasVerifiedBadge`, location, salary, contract type, deadline, `isSearchable`, `postingSource` label. Stored in the search engine (OpenSearch). Only `Active` + `PUBLIC` postings are searchable (US-41 AC3).

### 9.2 Aggregates

#### `InterestedList` (root, ID = `jobSeekerId`)
- `savedJobs[]`: Entity `SavedJob { jobPostingId, savedAt }`
- **Invariants:** no duplicates; *Save* on an already saved job removes it (toggle, US-23 AC1). Expired jobs stay but are marked through the projection (US-23 AC2).
- **Events:** `JobSaved` (#31).

#### `SavedSearch` (root)
- `savedSearchId`, `ownerId: JobSeekerId`, `name`, `criteria: SearchCriteria`, `alert: AlertSetting { enabled, delivery: IMMEDIATE | DIGEST }`
- **Invariants:** name unique per owner; criteria not empty; only the owner can edit or delete (US-24).
- **Events:** `SearchSaved` (#32), `SavedSearchMatched` (#33).

### 9.3 Value objects

`SearchCriteria`: `keywords?`, `locations`, `salaryRange?`, `contractTypes`, `postedWithin?`, `deadlineBefore?`, `skills: Set<SkillCode>`, `educationLevel?`, `minTraining?`, `experienceRange?`, `sectors` (FR-62). Filter values for skills and sectors must be taxonomy codes (US-20 AC3).
`SortOrder`: `RELEVANCE_OR_MATCH`, `DATE_POSTED`, `DEADLINE`.

### 9.4 Domain services

- `JobSearchService` (query): basic + advanced + semantic. Uses `QueryUnderstanding` (CVA) to expand the query (US-21). Exact keyword matches outrank purely semantic matches at equal relevance (US-21 AC3). For logged-in seekers, calls Matching synchronously for match percentages and "Recommended for you" (FR-63, US-22). Guests get relevance only. Emits `JobSearched` (#29).
- `SavedSearchMatcher`: on `JobPublished` (#22), finds saved searches with alerts on whose criteria fit the new job, and emits `SavedSearchMatched` (#33).

**Repositories:** `InterestedListRepository`, `SavedSearchRepository`.

---

## 10. 🟨 Partner Integration (External Job Source Onboarding)

**Responsibility:** Onboard partner job sites, configure data mapping to the standard schema, translate partner jobs into the Published Language, tag the source.
**SRS:** FR-22, FR-25, FR-30, FR-97 (Phase 1) · **Stories:** US-49–51
**Pattern:** Anti-Corruption Layer. Partner field names and formats never pass this boundary.

### 10.1 Aggregate: `PartnerJobSite` (root)

| Element | Kind | Notes |
|---|---|---|
| `partnerId` | Identity | |
| `organizationName`, `website`, `technicalContact` | VO | |
| `isMoLRecommended` | boolean | FR-97 |
| `status` | VO `PartnerStatus` | `REGISTERED → APPROVED (active)`, `APPROVED ⇄ SUSPENDED` |
| `mappings[]` | Entity `DataMappingVersion` | `version`, `fieldMappings: Set<FieldMapping>`, `state: DRAFT/ACTIVE/RETIRED` |
| `importedRefs` | Entity `ExternalJobReference` (optional collection or separate store) | `externalJobRef → jobPostingId`, used to tell a new job from an update |

`FieldMapping` (VO): `partnerField`, `standardField` (a Schema.org JobPosting property), `transform?` (e.g. date format, enum lookup).

**Invariants**
1. Only an admin can approve, and only MoL-recommended partners in Phase 1 (US-49 AC2).
2. A mapping version can become `ACTIVE` only when **every required standard field is mapped** (US-50 AC3).
3. Exactly one `ACTIVE` mapping per partner. Activating a new one retires the old one.
4. Imports are accepted only from `APPROVED` partners with an `ACTIVE` mapping.

**Commands → Events:** `RegisterPartner` → *(local)* · `ApprovePartner` (admin) → `PartnerOnboarded` (#34) · `SaveDataMapping` / `ActivateDataMapping` → *(local)* · `ImportPartnerJob(rawPartnerJob)` → `JobImportedFromPartner` (#35).

### 10.2 ACL components

- `PartnerJobTranslator`: applies the active `DataMappingVersion` to a raw partner record and returns a `CanonicalJobPosting` (Schema.org JobPosting).
- `SourceTagger`: adds `SourceAttribution { sourceName, backlinkUrl }` (FR-30).
- `SchemaOrgCompliance` (shared specification with Job Posting): rejects records that fail validation before any event is published.
- **Inbound channel port** `PartnerJobFeed`: Phase 1 adapter is a file/CSV import (open question Q2). Push API and pull adapters plug in later without domain changes.

**Repository:** `PartnerJobSiteRepository`.

---

## 11. 🟨 Skills & Occupation Taxonomy

**Responsibility:** The shared vocabulary: skills, occupations, training programs and reference values, bilingual and versioned.
**SRS:** FR-43–44, FR-56, FR-82 · **Stories:** US-56
**Pattern:** Open Host Service with versioning. Consumers read through `TaxonomyReader`; they never write.

### 11.1 Aggregates

| Aggregate | Key elements | Invariants |
|---|---|---|
| `Skill` (root) | `skillCode`, `label: LocalizedText`, `synonyms: Set<LocalizedTerm>`, `skillType` (hard/soft), `status` (`ACTIVE`/`RETIRED`), `replacedBy?: SkillCode`, `externalRef?` (ESCO URI) | Code unique and immutable. Both labels required. A synonym belongs to at most one active skill (otherwise normalization is ambiguous). Retire, never delete. |
| `Occupation` (root) | `occupationCode`, `label`, `parent?` (ISCO hierarchy), `status` | Same rules. Parent must exist and must not create a cycle. |
| `TrainingProgram` (root) | `code`, `label`, `provider?`, `status` | Same rules |
| `ReferenceList` (root) | `listKey` (e.g. `EDUCATION_LEVEL`, `INDUSTRY`, `COMPANY_SIZE`, `GOVERNORATE`), `items[] { code, label, order, status }` | Codes unique in the list. Ordered lists keep a total order (needed for "at least" comparisons). |
| `TaxonomyRelease` (root) | `version: TaxonomyVersion`, `changes[] { itemType, code, changeType: ADDED/RENAMED/RETIRED/SYNONYM_CHANGED }`, `publishedBy`, `publishedAt` | Versions are strictly increasing. A release is immutable once published. |

**Commands → Events:** admin edits are collected as a draft change set. `PublishTaxonomyRelease` creates a `TaxonomyRelease` and publishes `TaxonomyUpdated` (#36) with `taxonomyVersion` and `changes[]`. CSV import and export (FR-43) go through the same change-set path.

**Repositories:** one per aggregate, plus `TaxonomyReader` (versioned read API, cached by consumers).

---

## 12. 🟨 Activity & Behavior Tracking

**Responsibility:** Record seeker and employer activity, turn meaningful activity into behavior signals for Matching, enforce retention and consent.
**SRS:** FR-115–118 · **Stories:** US-80, US-81

### 12.1 Model

| Element | Kind | Notes |
|---|---|---|
| `ActivityRecord` | Entity (append-only, not a rich aggregate) | `activityId`, `actorType` (`SEEKER`/`EMPLOYER`/`GUEST`), `actorId` or `guestSessionId`, `activityType`, `targetRef`, `occurredAt`, `sourceEventId` |
| `BehaviorSignal` | VO | `jobSeekerId`, `signalType` (`VIEWED`, `SAVED`, `SEARCHED`, `APPLIED`, `DISMISSED`, `SHORTLISTED`, `ADDED_TO_POOL`, `HIRED`), `jobPostingId?`, `weight` |
| `SignalWeightingPolicy` | Policy | Maps activity type to a weight (e.g. viewed < saved < applied < hired). Configurable. |
| `RetentionPolicy` | Policy (VO) | Retention period per activity type (FR-118). Business events kept for Phase 2 statistics are excluded (Event Map §7.7). |
| `ConsentPolicy` | Policy | Behavior signals are produced only for seekers whose consent allows behavior-based matching (NFR-39–40, Domain Analysis §8.2). Consent comes from `BehaviorConsentChanged` (#47) into a local projection; **default is no consent** (opt-in). |

**Invariants**
1. Activity records are immutable.
2. A signal is emitted only if `ConsentPolicy` allows it.
3. On `AccountDeletionRequested` (#8), all records for the seeker are anonymized or purged, then `SeekerDataPurged(context=ACT)` (#46) is published.

**Commands → Events:** `TrackActivity` (reaction to the events listed in Event Map §3) → `BehaviorSignalRecorded` (#37) when it qualifies. `PurgeExpiredActivity` (scheduled) enforces `RetentionPolicy`.

**Repository:** `ActivityLog` (append-only store, partitioned by time).

---

## 13. 🟨 Back-Office & Moderation

**Responsibility:** MoL/PEF back-office: account administration, the manual verification queue, job moderation, system settings, the admin audit log, admin reports.
**SRS:** FR-37–46 · **Stories:** US-52–59
**Rule:** Back-Office owns only the audit log, settings and its queues. Every action on another context's data is a **command to the owner** (Event Map §1).

### 13.1 Aggregates and models

| Element | Kind | Invariants / notes |
|---|---|---|
| `AdminAuditEntry` | Aggregate (immutable) | `adminId`, `action`, `targetType`, `targetId`, `reason?`, `before?`, `after?`, `at`. **Cannot be edited or deleted, even by admins** (US-54 AC2). Written for every admin command, including commands that the owner later rejects. |
| `SystemSetting` | Aggregate root | `settingKey`, `valueType`, `value`, `constraints` (min/max/allowed values), `history[]`. A value must satisfy its constraints. Every change keeps old and new values (US-55 AC3). Publishes `SystemSettingChanged` (#39). |
| `VerificationQueue` | Read model | Built from `EmployerVerificationFailed` (#21b) and `EmployerVerified` (#21a). Officer decisions are sent as commands to `VerificationRequest` (§7.2). |
| `ModerationCase` | Aggregate root (optional, recommended) | Groups a moderation decision on a posting: `jobPostingId`, `reason` (required), `decision` (`SUSPEND`/`REMOVE`/`REINSTATE`), `moderatorId`. Sends the matching command to Job Posting. |
| `AdminReport` | Query | Fixed reports for FR-46 (postings by sector/region/industry, registrations, top searches, interactions). Read from projections. No aggregate. |

**Application services (command routing):** `ApproveAccount`, `BanAccount`, `DeactivateAccount` → JSP / EMP · `ApproveEmployer`, `RejectEmployer`, `MarkContacted` → EMP `VerificationRequest` · `SuspendJobPosting`, `RemoveJobPosting` → JP · `AdjustMatchingPolicy` → MR · `PublishTaxonomyRelease` → TAX · `ResetPassword`, `UnlockAccount` → IAM. Each one writes an `AdminAuditEntry` (`ModerationActionRecorded`, #38).

---

## 14. 🟨 Application Tracking *(confirmed for Phase 1, Q-SCOPE-01, 2026-11-28)*

**Responsibility:** Seekers apply to jobs; employers move applications through stages; hiring outcomes feed Matching.
**SRS:** §4.1, NFR-08 (no FR yet) · **Stories:** US-82–84
Confirmed in scope on 2026-11-28 (Q1). Built in wave 6.

### 14.1 Aggregate: `Application` (root)

| Element | Kind | Notes |
|---|---|---|
| `applicationId` | Identity | |
| `jobSeekerId`, `jobPostingId`, `employerId` | References | |
| `submittedProfile` | VO `ProfileSnapshotRef` | Reference to a snapshot of the profile and CV at submission time, so later edits don't change what the employer received |
| `status` | VO `ApplicationStatus` | See diagram |
| `statusHistory[]` | Entity | Append-only |

```mermaid
stateDiagram-v2
    [*] --> Submitted: Apply to Job
    Submitted --> Viewed: employer opens
    Viewed --> Shortlisted
    Shortlisted --> Hired
    Submitted --> Rejected
    Viewed --> Rejected
    Shortlisted --> Rejected
    Submitted --> Withdrawn: seeker withdraws
    Viewed --> Withdrawn
    Submitted --> Closed: job expired / suspended
    Viewed --> Closed
    Hired --> [*]
    Rejected --> [*]
    Withdrawn --> [*]
    Closed --> [*]
```

**Invariants**
1. **One application per seeker per job** (US-82 AC2). Enforced by a unique key `(jobSeekerId, jobPostingId)`.
2. Only an `Active` job with `EmployerSource` accepts applications. Partner jobs redirect to the backlink instead (US-82 AC4).
3. Only the owning employer moves the status. Only the seeker can withdraw.
4. Terminal states (`Hired`, `Rejected`, `Withdrawn`, `Closed`) are final.

**Events:** `JobApplied` (#40), `ApplicationStatusChanged` (#41), `CandidateHired` (#42). Reacts to `JobExpired` / `JobSuspended` by closing open applications. Must use the outbox (≥ 100/min, NFR-08).

---

## 15. 🟩 Generic contexts: ports only

The domain owns the **interface**; a bought or OSS product implements it. No domain model is built for these.

| Generic context | Port(s) owned by the domain | Used by | Suggested adapter |
|---|---|---|---|
| Identity & Access | `IdentityProvider` (create user, verify OTP, lock/unlock, reset password, assign role), `CurrentUser`. After a successful OTP check IAM publishes `UserAccountActivated` (#45). | JSP, EMP, BO, all APIs | Keycloak (OIDC) |
| Notifications | `NotificationGateway.send(recipientId, templateKey, params, channelHint)` | Notification policy handlers subscribed to events | SMTP/SES, local SMS gateway, Novu |
| Document & Language Services | `DocumentStore` (store, signed URL, delete), `TextExtractor` (PDF/DOCX/TXT/OCR), `Translator` | JSP, EMP, CVA, JD | MinIO/S3, Tika/OCR, MT service |
| Content Management | `ContentReader` (news, FAQ, help, tours) | Front-end, dashboards | Headless CMS |

> The **notification rules** (which event → which message, SMS only for essentials per FR-158) are a thin policy layer in the application, not in the gateway. See open question Q4.

---

## 16. Cross-context process managers (sagas)

Some business processes span several contexts. Each one is a small, explicit process manager with its own state, so progress is visible and failures can be retried.

### 16.1 Account deletion (legal, must complete)

Triggered by `AccountDeletionRequested` (#8). Tracks a confirmation from every context that stores seeker data: **CVA, MR, JD, ACT, APP, IAM, DLS** (US-16 AC3, NFR-33, NFR-37).

| State | Meaning |
|---|---|
| `STARTED` | Event published, export offered |
| `IN_PROGRESS` | Waiting for each context's `SeekerDataPurged(context)` acknowledgment (#46, added to the Event Map on 2026-11-28) |
| `COMPLETED` | All acknowledged → JSP moves the seeker to `DELETED` and NTF sends the confirmation |
| `STALLED` | An acknowledgment is overdue → alert operations, retry |

### 16.2 Employer onboarding

`EmployerRegistered` → OTP (IAM) → `EmployerActivated` → `VerificationRequest` opened → auto check → `EmployerVerified` **or** manual review → `EmployerVerified` / rejected. Owned inside the Employer context (§7.2), with Back-Office as the human step.

### 16.3 Job publication to matching

`JobPublished` → CVA `AnalyzeJobPosting` → `JobRequirementProfileUpdated` → MR rank candidates, refresh `Shortlist` → `ShortlistGenerated` / `MatchGenerated`. In parallel, JD indexes the listing and runs `SavedSearchMatcher`. No central coordinator is needed (choreography). Correlation IDs tie it together for monitoring.

### 16.4 Seeker profile to matching

`ResumeUploaded` → `ResumeParsed` → seeker reviews → `ProfileUpdated` / `ParsedInformationCorrected` → `SeekerMatchingProfileUpdated` → MR recalculates. Target: recommendations refresh within 5 s of the confirmed change (NFR-03, US-25 AC6).

---

## 17. Aggregate and repository catalog

| Context | Aggregate root | Identity | Repository | Publishes |
|---|---|---|---|---|
| CVA | `ParsedResume` | `parsedResumeId` | `ParsedResumeRepository` | #10, #11 |
| CVA | `SeekerAnalysis` | `jobSeekerId` | `SeekerAnalysisRepository` | #12 |
| CVA | `JobAnalysis` | `jobPostingId` | `JobAnalysisRepository` | #13 |
| MR | `MatchingPolicy` | `policyVersion` | `MatchingPolicyRepository` | #18 |
| MR | `Match` | `jobSeekerId + jobPostingId` | `MatchRepository` | #14 |
| MR | `Shortlist` | `jobPostingId` | `ShortlistRepository` | #15 |
| MR | `TalentPool` | `employerId` | `TalentPoolRepository` | #17 |
| MR | `JobQualificationRequirement` | `jobPostingId` | `JobQualificationRequirementRepository` | – |
| MR | `Recommendation` | `recommendationId` | `RecommendationRepository` | #16 |
| JSP | `JobSeeker` | `jobSeekerId` | `JobSeekerRepository` | #1–#9 |
| EMP | `Employer` | `employerId` | `EmployerRepository` | #19, #20, #21a, #21c, #21d |
| EMP | `VerificationRequest` | `verificationRequestId` | `VerificationRequestRepository` | #21b |
| JP | `JobPosting` | `jobPostingId` | `JobPostingRepository` | #22–#28 |
| JD | `InterestedList` | `jobSeekerId` | `InterestedListRepository` | #31 |
| JD | `SavedSearch` | `savedSearchId` | `SavedSearchRepository` | #32, #33 |
| PI | `PartnerJobSite` | `partnerId` | `PartnerJobSiteRepository` | #34, #35 |
| TAX | `Skill`, `Occupation`, `TrainingProgram`, `ReferenceList`, `TaxonomyRelease` | code / key / version | one each | #36 |
| ACT | `ActivityRecord` (append-only) | `activityId` | `ActivityLog` | #37 |
| BO | `AdminAuditEntry`, `SystemSetting`, `ModerationCase` | id / key | one each | #38, #39 |
| APP* | `Application` | `applicationId` | `ApplicationRepository` | #40–#42 |

\* conditional

---

## 18. Suggested code structure (per bounded context)

A modular monolith is enough for Phase 1 (NFR-99). Each context is a module with hexagonal layers. Modules talk only through events and published ports, which keeps the option to split them into services later.

```text
<context>/
  domain/
    model/          aggregates, entities, value objects
    event/          domain events (past tense)
    service/        domain services (e.g. MatchScoringService)
    policy/         policies and specifications
    repository/     repository interfaces
    port/           interfaces to other contexts / generic services (ACL side)
  application/
    command/        command handlers (one aggregate per transaction)
    query/          read-side queries and projections
    subscriber/     event handlers (idempotent)
    process/        process managers (sagas), if any
  infrastructure/
    persistence/    repository implementations, outbox
    messaging/      broker publisher/consumer
    adapter/        port implementations (Keycloak, MinIO, registry, OpenSearch…)
  api/              REST/GraphQL controllers, DTOs (no domain objects leak out)
```

**Testing focus:** `MatchScoringService`, all policies (`FairnessPolicy`, `CandidateVisibilityPolicy`, `ConfidencePolicy`) and the `JobPosting` and `VerificationRequest` state machines get exhaustive unit tests. These are pure domain code with no I/O, so they are cheap to test and are where the business rules live.

---

## 19. Design decisions and trade-offs

| # | Decision | Alternative considered | Why |
|---|---|---|---|
| D1 | `Match` is its own aggregate per seeker–job pair | Matches as a list inside `JobPosting` or `JobSeeker` | Thousands per job and per seeker. Keeping them inside a root would make that root huge and a contention hotspot. |
| D2 | `Shortlist` is separate from `Match` | Shortlist = query over matches | The employer edits it manually, and manual entries must survive regeneration (US-44 AC3). That is state with rules, so it needs an aggregate. |
| D3 | `SeekerAnalysis` / `JobAnalysis` wrap the profile VOs | Store the profiles as plain tables | They need identity, versioning and an owner that publishes events. The profile itself stays a VO, as in the glossary. |
| D4 | Gender is excluded from `SeekerMatchingProfile` | Include and rely on a filter | Fairness by construction: data that is not there cannot be misused (NFR-158). |
| D5 | Verification is a separate aggregate inside the Employer context | A separate bounded context; or a status field on `Employer` | Different lifecycle and actor (MoL officer), but too thin for its own context in Phase 1 (Domain Analysis §11.1 item 4). |
| D6 | `Suspended` is added to the job status set | Use `Paused` for moderation | An employer could "resume" a paused job and undo moderation. A separate state that only admins can leave protects the rule (US-57). |
| D7 | Taxonomy changes are published as releases | Publish per-item changes | Consumers re-normalize in batches against a known version, which avoids partial states. |
| D8 | Matching keeps local projections | Call JSP / JP / CVA during scoring | ≤ 5 s target (NFR-03) and no runtime coupling to upstream contexts. |
| D9 | `GovernmentRegistry` adapter may be a stub in Phase 1 | Block Phase 1 on registry integration | FR-15 is SHALL but FR-104 is SHOULD. The stub makes manual review the default without changing the domain. |

---

## 20. Open questions and assumptions

> **Status 2026-11-28** (decisions recorded in `jobsite/build/questions.md`): Q1 answered **yes**. Q2, Q3, Q5–Q10 **defaults accepted**. Q4 (notification channels) is **still open**. New decisions: `UserAccountActivated` (#45), `SeekerDataPurged` (#46), `BehaviorConsentChanged` (#47), `EmployerMembership` (§7.1).

> **Gate G0, 2026-11-30:** Q4 answered (SMS only for essentials; email + in-app for the rest). Event versioning = **additive-only** (Q-PROC-01). New events #48 `JobSeekerReactivated`, #49 `EmployerVerificationRejected`, #50 `EmployerVerificationRevoked`, #51 `EmployerReactivated`, #52 `CandidateSearchPerformed`, #53 `AccountDeletionCompleted` (Event Map §2). US-61 / FR-119 deferred. All consolidated defaults in `jobsite/build/questions.md` §G accepted; the handover packages (`jobsite/Vault/Handover_Packages/`) refine this design per module.

| # | Question | Assumption used in this document | Affects |
|---|---|---|---|
| Q1 | Is Application Tracking in Phase 1? | **Answered 2026-11-28: YES.** Designed (§14), built in wave 6. *(Was:* conditional. Without it, Matching gets no hired/not-hired feedback. | APP, MR, ACT |
| Q2 | How do partner jobs arrive in Phase 1? (push FR-24 and pull FR-100 are both SHOULD) | A file/CSV import adapter behind the `PartnerJobFeed` port | PI |
| Q3 | Is `Suspended` an accepted job status? | Yes (D6). The SRS lists only five statuses. | JP, BO, JD, MR |
| Q4 | Which events notify by SMS vs email vs in-app? | Channel rules are a policy table in the notification layer, to be filled with MoL/PEF | NTF |
| Q5 | Must an employer be verified before publishing jobs? | **No** (the SRS only shows a badge). If yes, add a `VerifiedEmployer` guard to `PublishJobPosting`, fed by `EmployerVerified`. | JP, EMP |
| Q6 | Does the employer get a notification per match, or only shortlist summaries? | Only shortlist summaries (`ShortlistGenerated`), to limit volume | MR, NTF |
| Q7 | What is the starting taxonomy? | Seed from ESCO/ISCO-08 with Arabic labels, then curate | TAX, CVA |
| Q8 | What is a "legally valid" gender requirement on a job? | A posting needs an explicit justification, reviewed by moderation | JP, MR, BO |
| Q9 | Consent for behavior-based matching: opt-in or opt-out? | Opt-in, recorded in Job Seeker Profile and read by Activity Tracking | JSP, ACT, MR |
| Q10 | Which low-confidence threshold flags CV fields for review? | Configurable system setting, default 70 | CVA, BO |
