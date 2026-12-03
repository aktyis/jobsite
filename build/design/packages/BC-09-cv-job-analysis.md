# BC-09 CV & Job Posting Analysis — Handover Package

| Field | Value |
|---|---|
| BC | BC-09 |
| Folder | `cv-job-analysis` |
| Java package | `org.jobsite.cvjobanalysis` |
| DB schema | `cv_job_analysis` |
| Type | **Core** (PIT mutation threshold ≥ 80 %, Foundations §10.6) |
| Wave | 4 |
| Tactical Design § | §4 (plus §2, §3, §16.3, §16.4, §17, §19 D3/D4/D7, §20 Q7/Q10) |
| Stories | US-10, US-11 (shared with BC-04), US-21 (shared with BC-12), US-38 |
| SRS | FR-05, FR-61, FR-73–74, FR-79–84 |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |
| Author | `planner` (Phase 0b step 2; revision Phase 0b batch 4) |

### Revision log (2026-12-03, G2 errata)

- **CX-03:** `taxonomyVersion` is the kernel `TaxonomyVersion` (not `long`) in #10 `ResumeParsed`, `ExpandedQueryView`, `SeekerMatchingProfileView` and `JobRequirementProfileView`; the wire format stays a JSON number after the kernel fix CX-02 (§8.1, §9.3; tests T-BC09-U49, I12 unchanged in key names).
- **CX-10:** BC-09 subscribes to #48 `JobSeekerReactivated` (decided at G0, questions.md §I, BC-09 C-2 option b): new handler `OnJobSeekerReactivated` → `RebuildSeekerProfile(jobSeekerId, REACTIVATED)`, so edits made while deactivated reach matching (§8.2, §9.1, §10; new AC-BC09-27, test T-BC09-A38). Appendix C-2 closed.
- **CX-14:** the #5 quote now matches the publisher: `ParsedInformationCorrected(JobSeekerId, UUID resumeId, List<UUID> correctedFields)` (§8.2).
- **CX-04:** language `levelCode`s are BC-02 `LANGUAGE_LEVEL` codes (`BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE`, rank = item `order`); job languages arrive already validated by BC-07; seeker languages stay empty (G-XQ-28) (§5, §9.3).
- **Purge guard (Saga Catalog §2.5, slice SAGA-AD-5):** the purge transaction writes `purged_seeker(job_seeker_id)`; every seeker-keyed handler (#3, #4, #5, #48) and the SEEKER re-normalization task check it first and return `Success` without effect for a tombstoned seeker (new INV-BC09-27, §11, AC-BC09-28, tests T-BC09-A39, A40, I14; T-SAGA-AccountDeletion-13, -20).
- **CX-07:** payload enum `Language` (#10 `detectedLanguage`) is a closed set; a new constant needs `ResumeParsedV2` (Foundations §6.5 item 7).

### Revision log (2026-11-30, G0 decisions)

- **#10 `ResumeParsed` carries IDs and counts only** (XR-05, G-XQ-05): payload is now `(jobSeekerId, resumeId, parsedResumeId, detectedLanguage, taxonomyVersion, fieldCount, needsReviewCount)`. Field values move to the new `contracts.api.ParsedResumeReader.findExtractedFields(UUID parsedResumeId)` → `List<ExtractedFieldView>` (§9.3). INV-BC09-19 has no exception any more. XR-42 is moot.
- **Parser feedback values** come from the new BC-04 `SeekerProfileReader.findParseDecisions(JobSeekerId, UUID resumeId)` → `ParseDecisionDto(UUID fieldId, String decision, String correctedValue)` (XR-15, G-XQ-05, G-XQ-10). #5 stays IDs-only (§8.2, §9.2). BC-04 keeps decisions **only for the current CV**, so an empty result means "stale" and is a success no-op, not an error (orchestrator note after the BC-04 revision; INV-BC09-26).
- **#46 is built outside the command handler** (orchestrator note, R10): `PurgeSeekerData` only deletes; the subscriber `OnAccountDeletionRequested` publishes `SeekerDataPurged` in the same transaction (§8.1, §9.1, §10).
- **`MatchingProfileReader`** confirmed as the read-through API for BC-11 and listed in EM §6 (G-XQ-06, BC09-Q03).
- **#39** consumed for key `cv-job-analysis.low-confidence-threshold`; BC-14 seeds the key (G-XQ-15, EM re-sync, BC09-Q10).
- **#12 is published only when the seeker is `eligibleForMatching`** (G-XQ-27); new INV-BC09-23.
- **Seeker languages and job training programs stay empty** in Phase 1 (G-XQ-28); **unknown ≠ 0** (G-XQ-29) made explicit in INV-BC09-11 and the views.
- **Partner postings:** CVA fills only **empty** `occupation` / `experienceRange` when the text states the value explicitly, recorded in `inferredFields` (G-XQ-39).
- **Named multi-aggregate exception:** seeker purge on #8 (G-XQ-19, XR-37, Foundations §6.2) (INV-BC09-18, §10).
- **`QueryUnderstanding`:** term weights EXACT 1.0, SYNONYM/TRANSLATION 0.7 decided; sync budget 500 ms with graceful degradation (G-XQ-31, BC09-Q13) (§7, §9.3).
- **`SeekerDataPurged` #46** is imported from BC-04 `contracts.events` and published with `PurgeContext.CVA`; no copy (G-XQ-01, XR-01, R25).
- **#36** consumed in the BC-02 shape `TaxonomyUpdated(TaxonomyVersion, List<TaxonomyChange>)` with `SYNONYM_CHANGED` and `REFERENCE_ITEM` (ignored) (XR-24); the **#23 filter adds `location`** (XR-43).
- **Fuzzy skill confidence computed locally** on BC-02 `searchSkills` candidates (`TextSimilarity`), because BC-02 results carry no score (XR-48).
- **Kernel types:** `Actor`, `ActorType` now from `buildingblocks.sharedkernel` (Foundations C-1); contracts may return `Result` under amended R3 (XR-02, G-XQ-02) but BC-09 keeps `Optional`/views (revision list item 4). Consumed payloads use typed IDs (XR-23, G-XQ-44). Event versioning is additive-only (Q-PROC-01).
- **New tests** T-BC09-U45…U49, A29…A37, I12…I13; **new ACs** AC-BC09-22…26. Appendix A has a Resolution line per question; Appendix C added.

Normative words follow 00-Shared-Foundations: **MUST** is checked by a test or reviewer; **SHOULD** is a default.

---

## §1 Purpose and scope

**Purpose.** Turn CVs and job descriptions into matching-ready profiles: extract fields, normalize skills against the taxonomy, attach a confidence to every extracted field, learn from the seeker's corrections, and keep the current **Seeker Matching Profile** and **Job Requirement Profile** that Matching (BC-11) scores. It also offers **Query Understanding** (semantic query expansion) to Job Discovery (BC-12).

| In scope (Phase 1) | Out of scope (owner) |
|---|---|
| Parse a CV after `ResumeUploaded` (#3): text via `TextExtractor` (BC-03), interpretation via `ResumeParser` + `LanguageModel` port, Arabic and English (FR-79–81) | File upload/storage and OCR (BC-03; the Phase 1 `TextExtractor` returns "unsupported" for scanned images, Foundations §7.3) |
| Extracted fields in 7 sections with a `ConfidenceScore` 0–100 and a *needs review* flag below the low-confidence threshold (FR-80, FR-83) | Showing suggestions, accept/edit/delete UI, confirmed profile data (BC-04 `JobSeeker.pendingSuggestions`, `ApplyParseSuggestions`) |
| Publish `ResumeParsed` (#10) with **IDs and counts only**; serve the field values synchronously through `ParsedResumeReader` (G-XQ-05) | Storing suggestions in the seeker profile (BC-04) |
| Skill normalization to taxonomy `SkillCode`s in both languages (`SkillNormalizer`, FR-82) | Taxonomy content and releases (BC-02) |
| Parser feedback: keep (original, corrected) pairs; corrected values read from BC-04 `findParseDecisions` after `ParsedInformationCorrected` (#5) (FR-84) | Training/retraining an NLP model (feedback is stored only; Phase 1 parser is a deterministic rule-based adapter, Foundations §7.3) |
| `SeekerAnalysis`: build the Seeker Matching Profile from **confirmed** data only (`SeekerProfileReader`, BC-04), publish `SeekerMatchingProfileUpdated` (#12) **only for seekers eligible for matching** (G-XQ-27) | Match scoring, ranking, shortlists, recommendations (BC-11) |
| `JobAnalysis`: build the Job Requirement Profile from the structured form (`JobPostingReader`, BC-07) **plus** description analysis (`JobPostingAnalyzer`, FR-74), publish `JobRequirementProfileUpdated` (#13) | Job posting lifecycle and the search index (BC-07, BC-12) |
| Re-normalization on `TaxonomyUpdated` (#36) through `ReNormalizationPolicy` | Flagging retired codes on seeker/job records (BC-04, BC-07) |
| `QueryUnderstanding` public API for BC-12 (synonyms, cross-language, FR-61, US-21), 500 ms budget (G-XQ-31) | Search ranking and sorting (BC-12) |
| Low-confidence threshold as a system setting (`cv-job-analysis.low-confidence-threshold`, default **70**, Q-DOM-10), reloaded on `SystemSettingChanged` (#39) | Editing and seeding system settings (BC-14, G-XQ-15) |
| Purge on `AccountDeletionRequested` (#8) and acknowledgment `SeekerDataPurged(context = PurgeContext.CVA)` (#46, record owned by BC-04) | The AccountDeletion process manager (BC-04) |
| `MatchingProfileReader` public API so BC-11 can load profile contents by ID (G-XQ-06) | — |

BC-09 exposes **no REST endpoints** in Phase 1 (§12). All input arrives by integration events; all output leaves by integration events or the three `contracts.api` interfaces (`QueryUnderstanding`, `MatchingProfileReader`, `ParsedResumeReader`).

---

## §2 Ubiquitous language

Terms follow `Vault/Stories/Ubiquitous-Language-Matching-and-JobPosting.csv`, Tactical §4 and Domain Analysis §14–16. There is **no "vector" wording** in the model, the API or the events. An internal embedding (if an adapter uses one) is an implementation field of a profile VO and never appears in contracts (§11 note).

| Term | Meaning in this module | Model element |
|---|---|---|
| **Resume (CV)** | The file a Job Seeker uploaded in BC-04, referenced by `resumeId` + `documentId` | reference only |
| **Parsed Resume** | One parse attempt of one CV file. A new upload creates a new one; old ones are kept until deletion | aggregate `ParsedResume` |
| **Extracted Field** | One piece of information found in a CV, in one **Section** | entity `ExtractedField` |
| **Section** | `PERSONAL`, `CONTACT`, `EDUCATION`, `EXPERIENCE`, `SKILL`, `CERTIFICATION`, `ACHIEVEMENT` (FR-80) | enum `FieldSection` |
| **Confidence Score** | How sure the parser is about one field, integer 0–100 | VO `ConfidenceScore` |
| **Low confidence / needs review** | Confidence below the **low-confidence threshold** (system setting, default 70) | `ConfidencePolicy` |
| **Review State** | `SUGGESTED`, `ACCEPTED`, `CORRECTED`, `REJECTED` | enum `ReviewState` |
| **Parser Feedback** | The pair (original raw value + confidence, corrected value) kept when a seeker corrects a field | `FieldCorrection` + internal event `ParserFeedbackRecorded` |
| **Stale decisions** | BC-04 returns no parse decisions for a `resumeId` because a newer CV replaced it; BC-09 records nothing (INV-BC09-26) | handler outcome |
| **Skill Mention** | Raw skill text found in a CV or job description, with language and position | VO `SkillMention` |
| **Normalize** / **Normalized Skill** | Map a Skill Mention to a taxonomy `SkillCode` (labels + synonyms, AR and EN) | `SkillNormalizer`, VO `NormalizationResult` |
| **Weighted Skill** | Skill code + importance (`PRIMARY`/`SECONDARY` for seekers, `REQUIRED`/`PREFERRED` for jobs) + type (`HARD`/`SOFT`) | VO `WeightedSkill` |
| **Seeker Matching Profile** | The matching-ready summary of one Job Seeker built from **confirmed** data. Never contains gender | VO `SeekerMatchingProfile` owned by aggregate `SeekerAnalysis` |
| **Eligible for matching** | BC-04 says the seeker finished onboarding Level 2 and is `ACTIVE` (`ConfirmedSeekerData.eligibleForMatching`); only then is #12 published | flag on port DTO |
| **Job Requirement Profile** | The matching-ready summary of one Job Posting (structured form + description analysis) | VO `JobRequirementProfile` owned by aggregate `JobAnalysis` |
| **Inferred field** | An **empty** structured posting field (occupation, experience range) filled from an explicit statement in the description (G-XQ-39) | enum `InferredField` |
| **Unknown** | Seeker data that was not provided. Represented as `null`/absent, **never 0** (G-XQ-29) | nullable VO components |
| **Profile Version** | Counter that increases on every rebuild of a profile | `profileVersion` |
| **Taxonomy Version** | Monotonic version of a taxonomy release (shared kernel) | `TaxonomyVersion` |
| **Re-normalization** | Rebuilding only the profiles that use a changed or retired taxonomy code | `ReNormalizationPolicy` |
| **Query Understanding** | Expanding a search query with synonyms and cross-language equivalents | `QueryUnderstanding` |
| **Confirmed data** | Seeker data entered or accepted/corrected by the seeker in BC-04. Only confirmed data builds the profile | port DTO `ConfirmedSeekerData` |
| **Job Seeker**, **Employer** | Referenced by ID only (`JobSeekerId`, `EmployerId`). *Candidate* is a BC-11 role term and is not used here | shared-kernel IDs |

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| BC-04 Job Seeker Profile | upstream for seeker data; downstream consumer of parse results | **Customer/Supplier** both ways (CVA is customer of confirmed data and parse decisions; JSP is customer of parse results) | In: #3, #4, #5, #8 + sync `SeekerProfileReader.findConfirmedProfile` and `findParseDecisions` (OHS, XR-15). Out: #10 (IDs + counts), #11, #46 (BC-04's record) + sync `ParsedResumeReader` called by JSP (EM §6, G-XQ-05). Cycle resolved by events; the sync calls point in both directions but between different interfaces (BUILD_ORCHESTRATOR §7.2; wave note XR-46) |
| BC-07 Job Posting | upstream | **OHS** (`JobPostingReader`) + events, CVA conforms | In: #22, #23 + sync `JobPostingReader.findById` (EM §6) |
| BC-02 Taxonomy | upstream | **Shared Kernel** (`SkillCode`, `OccupationCode`, `TrainingProgramCode`, `TaxonomyVersion`) + **OHS** (`TaxonomyReader`) | In: #36 + sync label/synonym lookup |
| BC-03 Document & Language | upstream (generic) | **ACL / port** (`TextExtractor`, `Translator`) | Sync text extraction and translation |
| BC-14 Back-Office | upstream | **Conformist** (settings) | In: #39 `SystemSettingChanged`, key `cv-job-analysis.low-confidence-threshold` (BC-14 seeds it, G-XQ-15) |
| BC-11 Matching | downstream | **Customer/Supplier** (Matching is customer) + **OHS** (`MatchingProfileReader`) | Out: #12, #13; sync profile read by ID from MR subscribers (G-XQ-06, EM §6) |
| BC-12 Job Discovery | downstream | **OHS** (`QueryUnderstanding`), sync | Query expansion on each search request (EM §6, 500 ms budget, G-XQ-31) |
| BC-15 Notification | downstream | Conformist | Consumes #10, #11 ("please review your extracted CV" / "parsing failed"); IDs suffice |
| BC-04 AccountDeletion process manager | downstream | Published Language (#46, BC-04-owned record) | `SeekerDataPurged(jobSeekerId, PurgeContext.CVA, purgedAt)` |

---

## §4 Stories covered

| Story | Summary | BC-09 part |
|---|---|---|
| US-10 | AI fills in my profile from my CV | All ACs except the UI part of AC4/AC5 (BC-04 shows suggestions / manual form) |
| US-11 | Review and correct the AI-extracted information | AC1 confidence + low-confidence flag; AC3 parser feedback; AC4 profile rebuild. AC2 (edit/accept/delete UI) is BC-04 |
| US-21 | Search understands what I mean | `QueryUnderstanding` expansion (AC1, AC2) and term origins/weights for AC3; ranking itself is BC-12 |
| US-38 | AI extracts key requirements from my job description | All ACs |

Related (owned elsewhere, invariants honoured here): US-25 AC6 (FR-73 meaning beyond keywords, 5 s refresh — BC-09 publishes #12 promptly), US-27 AC2 (no inference of empty optional data), US-16 AC3 (parsed CV purged on deletion), US-56 (taxonomy retire → re-normalization), NFR-158 / D4 (gender never in the matching profile), NFR-39 (no CV text in events, G-XQ-05).

---

## §5 Aggregates

All aggregate roots extend `AggregateRoot<ID>`; all VOs are records implementing `ValueObject` (Foundations §3.2). Package `org.jobsite.cvjobanalysis.domain.model`.

### §5.1 `ParsedResume` (aggregate root)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `ParsedResumeId(UUID value)` (local typed ID) | from `IdGenerator`; sent as `parsedResumeId` in #10 / #11 and used as the key of `ParsedResumeReader` |
| `resumeId` | Reference | `ResumeId(UUID value)` (local typed ID, value = BC-04 `resumeId`) | from #3; **unique** per `ParsedResume` (INV-BC09-08) |
| `jobSeekerId` | Reference | `JobSeekerId` (shared kernel) | from #3 |
| `documentId` | Reference | `DocumentId` (shared kernel) | from #3 |
| `fileType` | VO | `enum ResumeFileType { PDF, DOCX, TXT }` | parsed from #3 `fileType` (case-insensitive); other → parse `FAILED(UNSUPPORTED_FILE)` |
| `status` | VO | `enum ParseStatus { REQUESTED, EXTRACTING, PARSED, FAILED }` | state machine §5.1.a |
| `detectedLanguage` | VO | `Language` (shared kernel), nullable until `PARSED` | dominant language of a mixed CV (FR-81) |
| `extractedFields` | Entity list | `List<ExtractedField>` (insertion order = `ordinal`) | only added while `EXTRACTING` (INV-BC09-01) |
| `taxonomyVersion` | VO | `TaxonomyVersion`, nullable until `PARSED` | version used for normalization (targeted re-normalization) |
| `failureReason` | VO | `enum ParseFailureReason { UNSUPPORTED_FILE, NO_TEXT, LANGUAGE_UNSUPPORTED, NO_FIELDS_EXTRACTED, PARSER_ERROR }`, nullable | set only when `FAILED` (INV-BC09-03); values accepted at G0 (BC09-Q14) |
| `requestedAt` | attr | `Instant` | |
| `completedAt` | attr | `Instant`, nullable | set on `PARSED` / `FAILED` |

Derived (no storage): `int fieldCount()` = `extractedFields.size()`; `int needsReviewCount()` = number of fields with `needsReview`. Both feed #10.

**Entity `ExtractedField`** (local identity so a correction can target one field)

| Element | Java type | Rules |
|---|---|---|
| `id` | `ExtractedFieldId(UUID value)` | from `IdGenerator`; exposed to BC-04 as `fieldId` in `ExtractedFieldView` (`ParsedResumeReader`) and returned by BC-04 in `ParseDecisionDto.fieldId` |
| `ordinal` | `int` | ≥ 0, unique within the resume |
| `section` | `FieldSection` enum (§2) | required |
| `rawValue` | `String` | non-blank, ≤ 2 000 chars, text as found in the CV; **immutable** (INV-BC09-04); never leaves the module in an event (INV-BC09-19) |
| `normalizedValue` | `NormalizedValue`, nullable | `sealed interface NormalizedValue permits NormalizedSkill`; `record NormalizedSkill(SkillCode code) implements NormalizedValue`. Only `SKILL` fields are normalized in Phase 1 (FR-82) |
| `confidence` | `ConfidenceScore` | immutable (INV-BC09-04) |
| `needsReview` | `boolean` | `ConfidencePolicy.isLow(confidence)` at parse time (INV-BC09-02); stored, not recomputed when the setting changes later |
| `reviewState` | `ReviewState` enum | starts `SUGGESTED`; changes only on `PARSED` resumes |
| `correction` | `FieldCorrection(String correctedValue, Instant correctedAt)`, nullable | present iff `reviewState == CORRECTED`; `correctedValue` non-blank, ≤ 2 000 chars (blank = `REJECTED`) |

**Methods (domain)**

| Method | Effect | Errors |
|---|---|---|
| `static ParsedResume request(ParsedResumeId, ResumeId, JobSeekerId, DocumentId, String fileType, Instant now)` (via `ParsedResumeFactory`) | status `REQUESTED`; if `fileType` unknown → immediately `FAILED(UNSUPPORTED_FILE)` and raises `ResumeParseFailed` | – |
| `Result<Void> startExtraction(Instant now)` | `REQUESTED → EXTRACTING` | `CV_JOB_ANALYSIS_INVALID_TRANSITION` |
| `Result<ExtractedFieldId> addField(ExtractedFieldId, FieldSection, String rawValue, NormalizedValue, ConfidenceScore, ConfidencePolicy)` | appends; computes `needsReview` | `CV_JOB_ANALYSIS_FIELDS_LOCKED` (not `EXTRACTING`), `CV_JOB_ANALYSIS_INVALID_FIELD` (blank/too long) |
| `Result<Void> complete(Language detected, TaxonomyVersion version, Instant now)` | `EXTRACTING → PARSED`; with 0 fields → `FAILED(NO_FIELDS_EXTRACTED)` instead; raises `ResumeParseCompleted(parsedResumeId, fieldCount, needsReviewCount)` or `ResumeParseFailed` | `CV_JOB_ANALYSIS_INVALID_TRANSITION` |
| `Result<Void> fail(ParseFailureReason reason, Instant now)` | `REQUESTED|EXTRACTING → FAILED`; clears fields; raises `ResumeParseFailed` | `CV_JOB_ANALYSIS_INVALID_TRANSITION`, `CV_JOB_ANALYSIS_FAILURE_REASON_REQUIRED` |
| `Result<Void> recordDecision(ExtractedFieldId, ReviewDecision decision, Instant now)` | `ReviewDecision` = `Accepted` / `Rejected` / `Corrected(String value)`; sets `reviewState` (and `correction`); raises `ParserFeedbackRecorded` for `Corrected` | `CV_JOB_ANALYSIS_INVALID_TRANSITION` (not `PARSED`), `CV_JOB_ANALYSIS_FIELD_NOT_FOUND`, `CV_JOB_ANALYSIS_INVALID_FIELD` (blank/too long corrected value) |

Repeating the same decision for the same field is a no-op success (idempotent).

**§5.1.a `ParseStatus` state machine**

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: ParseResume (on #3)
    REQUESTED --> EXTRACTING: startExtraction
    REQUESTED --> FAILED: fail(UNSUPPORTED_FILE)
    EXTRACTING --> PARSED: complete [>= 1 field]
    EXTRACTING --> FAILED: complete [0 fields] / fail(reason)
    PARSED --> PARSED: recordDecision (reviewState, correction only)
    FAILED --> [*]
    PARSED --> [*]
```

Any other transition returns `CV_JOB_ANALYSIS_INVALID_TRANSITION` (`ErrorKind.INVALID_STATE`).

### §5.2 `SeekerAnalysis` (aggregate root, ID = `jobSeekerId`)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `JobSeekerId` | one per seeker; created only for an eligible seeker (INV-BC09-23) |
| `profile` | VO | `SeekerMatchingProfile` | replaced as a whole |
| `profileVersion` | attr | `int` | starts at 1; +1 on every rebuild (INV-BC09-13) |
| `builtFromTaxonomyVersion` | VO | `TaxonomyVersion` | |
| `builtFromProfileRevision` | attr | `long` | BC-04 `ConfirmedSeekerProfile.profileRevision` used for the build; idempotency key with the taxonomy version |
| `excludedItems` | VO list | `List<ExcludedProfileItem>` | items kept out of the profile and reported (INV-BC09-10, BC09-Q12) |
| `rebuiltAt` | attr | `Instant` | |

**VO `SeekerMatchingProfile`** (Tactical §4.1)

| Component | Java type | Source (BC-04 `ConfirmedSeekerProfile`) | Rule |
|---|---|---|---|
| `normalizedSkills` | `Set<WeightedSkill>` | `skills[]` | importance only `PRIMARY`/`SECONDARY` (INV-BC09-16); code must resolve in the taxonomy version (INV-BC09-10) |
| `educationLevel` | `EducationLevel`, nullable | highest-rank `education[].educationLevel` | null (= unknown) if no entry (INV-BC09-11) |
| `trainingPrograms` | `Set<TrainingProgramCode>` | `training[].trainingProgramCode` (non-null only) | entries without a code → `ExcludedProfileItem(TRAINING, title, NOT_NORMALIZABLE)` |
| `experience` | `ExperienceSummary`, nullable | `experience[]` | **null = unknown** if no entry, never `totalYears = 0` (G-XQ-29, INV-BC09-11); overlapping periods counted once; open end = `now` |
| `locations` | `Set<Location>` | `currentLocation` + `preferences.locations[]` | empty if none |
| `salaryExpectation` | `SalaryRange`, nullable | `preferences.salaryMin/Max/currency` | null if both bounds null (US-27 AC2) |
| `workArrangements` | `Set<WorkArrangement>` | `preferences.workArrangements[]` | |
| `languages` | `Set<LanguageProficiency>` | — (no source in the JSP model) | **always empty in Phase 1** (G-XQ-28) |

There is **no gender component** and no name, contact, address line, salary history or free text (INV-BC09-12). The canonical constructor rejects nulls for collection components (use empty sets).

Note: preference values in the profile reflect the last BC-04 `profileRevision` seen. Fresher #6 preference values are overlaid by BC-11 itself (G-XQ-30); BC-09 does not consume #6.

**Method** `Result<Void> rebuild(SeekerMatchingProfile profile, List<ExcludedProfileItem> excluded, TaxonomyVersion tv, long profileRevision, Instant now)`: replaces profile, increments `profileVersion`, raises `SeekerMatchingProfileRebuilt(jobSeekerId, profileVersion)`. Factory `SeekerAnalysis.firstBuild(...)` creates version 1 and raises the same event.

### §5.3 `JobAnalysis` (aggregate root, ID = `jobPostingId`)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `JobPostingId` | one per posting |
| `employerId` | Reference | `EmployerId`, nullable (partner jobs) | from `JobPostingView` |
| `profile` | VO | `JobRequirementProfile` | replaced as a whole |
| `profileVersion` | attr | `int` | starts at 1; +1 on every rebuild |
| `builtFromTaxonomyVersion` | VO | `TaxonomyVersion` | |
| `sourceFingerprint` | attr | `String` (SHA-256 hex of the analysis-relevant posting fields, §8.2 #23) | idempotency: same fingerprint + same taxonomy version → no rebuild |
| `inferredSkillCodes` | VO set | `Set<SkillCode>` | codes that came only from description analysis (INV-BC09-14) |
| `inferredFields` | VO set | `Set<InferredField>`; `enum InferredField { OCCUPATION, EXPERIENCE_RANGE }` | which **empty** structured fields were filled from an explicit statement in the description (G-XQ-39, INV-BC09-24) |
| `excludedItems` | VO list | `List<ExcludedProfileItem>` | |
| `rebuiltAt` | attr | `Instant` | |

**VO `JobRequirementProfile`** (Tactical §4.1)

| Component | Java type | Source (BC-07 `JobPostingView`) | Rule |
|---|---|---|---|
| `occupation` | `OccupationCode`, nullable | `occupationCode`; if empty, inferred from an explicit statement (G-XQ-39) | structured value always wins |
| `requiredSkills` | `Set<WeightedSkill>` | `requiredSkills[]` (structured) ∪ inferred | importance only `REQUIRED`/`PREFERRED`; structured wins (INV-BC09-14); inferred skills get `PREFERRED` |
| `educationLevel` | `EducationLevel`, nullable | `educationLevel` | |
| `trainingPrograms` | `Set<TrainingProgramCode>` | — (not in `JobPostingView`) | **always empty in Phase 1** (G-XQ-28); BC-11 treats job TRAINING as not applicable |
| `experienceRange` | `ExperienceRange`, nullable | `experienceMin/Max`; if empty, inferred from an explicit statement (G-XQ-39) | structured value always wins |
| `location` | `Location`, nullable | `governorate`/`locality` | null for `ONLINE` |
| `workArrangement` | `WorkArrangement` | `workArrangement` | required |
| `salaryRange` | `SalaryRange`, nullable | `salaryMin/Max/Currency` | |
| `languages` | `Set<LanguageProficiency>` | `languageRequirements[]` | |
| `genderRequirement` | `GenderRequirement`, nullable; `enum GenderRequirement { MALE, FEMALE }` | `genderRequirement` | `ANY` → null; only a posting-stated requirement (justified in BC-07, Q-DOM-08) is carried (INV-BC09-17). Never a scoring input or filter (BC-11 `FairnessPolicy`, G-HQ-05) |

**Method** `Result<Void> rebuild(JobRequirementProfile profile, Set<SkillCode> inferred, Set<InferredField> inferredFields, List<ExcludedProfileItem> excluded, TaxonomyVersion tv, String fingerprint, Instant now)` → raises `JobRequirementProfileRebuilt(jobPostingId, profileVersion)`.

### §5.4 Value objects (summary)

| VO | Java declaration | Rules |
|---|---|---|
| `ConfidenceScore` | `record ConfidenceScore(int value)`; `static Result<ConfidenceScore> of(int)`; `boolean isLow(ConfidencePolicy p)` | 0 ≤ value ≤ 100 else `CV_JOB_ANALYSIS_INVALID_CONFIDENCE`; value equality |
| `SkillMention` | `record SkillMention(String rawText, Language language, int position)` | `rawText` non-blank ≤ 200; `position` ≥ 0 (character offset in source) |
| `NormalizationResult` | `record NormalizationResult(SkillCode code, ConfidenceScore confidence, MatchKind kind)`; `enum MatchKind { EXACT_LABEL, SYNONYM, CROSS_LANGUAGE, FUZZY }` | produced only by `SkillNormalizer` |
| `WeightedSkill` | `record WeightedSkill(SkillCode skillCode, SkillImportance importance, SkillType skillType)`; `enum SkillImportance { PRIMARY, SECONDARY, REQUIRED, PREFERRED }` with `boolean isSeekerSide()`; `enum SkillType { HARD, SOFT }` | all non-null; equality by all components; profiles hold at most one `WeightedSkill` per `SkillCode` |
| `LanguageProficiency` | `record LanguageProficiency(Language language, String levelCode)` | `levelCode` non-blank; a BC-02 `LANGUAGE_LEVEL` code (`BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE`; rank = reference item `order`, CX-04). Job values come validated from BC-07; BC-09 does not re-validate them |
| `ExperienceSummary` | `record ExperienceSummary(int totalYears, Map<OccupationCode, Integer> yearsByOccupation)` | exists only if ≥ 1 valid period (else the profile component is null = unknown); `totalYears ≥ 0`; each value ≥ 0 and ≤ `totalYears`; map copied unmodifiable; years = floor(months / 12) |
| `ExcludedProfileItem` | `record ExcludedProfileItem(ProfileItemType type, String value, ExclusionReason reason)`; `enum ProfileItemType { SKILL, OCCUPATION, TRAINING, EDUCATION_LEVEL, EXPERIENCE_PERIOD }`; `enum ExclusionReason { UNKNOWN_CODE, NOT_NORMALIZABLE, INVALID_PERIOD }` | `value` = code or (for free text) the text; stored in this module only, never in events or contract views |
| `ConfidencePolicy` | see §7 | |
| `ExpandedQuery` | `record ExpandedQuery(String originalText, Language language, List<QueryTerm> terms, Set<SkillCode> skillCodes, Set<OccupationCode> occupationCodes, TaxonomyVersion taxonomyVersion, boolean degraded)`; `record QueryTerm(String text, Language language, TermOrigin origin, double weight)`; `enum TermOrigin { EXACT, SYNONYM, TRANSLATION }` | first term is the `EXACT` original; terms de-duplicated by (lower-cased text, language); ≤ 20 terms; `degraded = true` when a dependency was skipped (INV-BC09-21) |
| `TaxonomyChangeSet` | `record TaxonomyChangeSet(TaxonomyVersion version, Set<TaxonomyChange> changes)`; `record TaxonomyChange(TaxonomyItemType itemType, String code, ChangeType changeType)`; `enum TaxonomyItemType { SKILL, OCCUPATION, TRAINING_PROGRAM }`; `enum ChangeType { ADDED, RENAMED, RETIRED, SYNONYM_CHANGED }` | module-local mirror of BC-02's #36 change list (names aligned, XR-24). `REFERENCE_ITEM` changes are dropped by the subscriber before mapping (they never affect a profile) |

---

## §6 Invariants

| ID | Rule | Enforced by | Trace |
|---|---|---|---|
| INV-BC09-01 | Extracted fields can only be added while `status == EXTRACTING`. A `PARSED` result is immutable except `reviewState` and `correction`. | `ParsedResume.addField`, `recordDecision` | TD §4.1 PR inv 1 |
| INV-BC09-02 | A field whose `confidence < ConfidencePolicy.lowConfidenceThreshold` is **always** flagged `needsReview = true`; a field at or above it is `false`. | `ParsedResume.addField` + `ConfidencePolicy` | US-11 AC1, FR-83, TD PR inv 2 |
| INV-BC09-03 | A `FAILED` parse has **no** extracted fields and **must** have a `failureReason`; a `PARSED` parse has ≥ 1 field and no `failureReason`. | `ParsedResume.fail`, `complete` | TD PR inv 3, US-10 AC5 |
| INV-BC09-04 | A correction keeps the original `rawValue` and `confidence`; it never overwrites them. The (original, corrected) pair is the parser feedback. | `ExtractedField` (no setters for `rawValue`, `confidence`) | US-11 AC3, FR-84, TD PR inv 4 |
| INV-BC09-05 | `ConfidenceScore` is an integer 0–100. | `ConfidenceScore.of` / ctor | TD §4.2 |
| INV-BC09-06 | `ParseStatus` changes only along §5.1.a. | `ParsedResume` | TD §4.1 |
| INV-BC09-07 | Every extracted field belongs to exactly one of the 7 sections. | `ExtractedField` ctor | US-10 AC1, FR-80 |
| INV-BC09-08 | At most one `ParsedResume` per `resumeId`; a duplicate `ResumeUploaded` does not parse twice. | repository unique key + `ParseResumeHandler` | TD §2 rule 5, EM §7.2 |
| INV-BC09-09 | The Seeker Matching Profile is built **only from confirmed data** (BC-04 `SeekerProfileReader`); unconfirmed parse suggestions are never part of it. | `ProfileBuilder` input type `ConfirmedSeekerData` (has no suggestion field) | US-10 AC4, US-11 AC4, TD SA inv 1 |
| INV-BC09-10 | Every skill (and occupation, training code) in a profile resolves to an **active or retired** code in `builtFromTaxonomyVersion`. Items that do not resolve are kept out of the profile and recorded in `excludedItems` — never silently dropped. | `ProfileBuilder` + `TaxonomySnapshot` | TD SA inv 2, JA inv 2, FR-82 |
| INV-BC09-11 | Empty optional data stays empty: no default education, no salary guess, no inferred location for seekers. **Unknown is never 0**: a seeker without experience entries has `experience = null` (view `totalExperienceYears = null`), never `totalYears = 0` (G-XQ-29). | `ProfileBuilder`, `ExperienceCalculator`, VO nullability | US-27 AC2, TD §2 rule 10, TD SA inv 3, G-XQ-29 |
| INV-BC09-12 | **Gender is not part of the Seeker Matching Profile** (no component, no field in any DTO, view or event of this module about a seeker). | `SeekerMatchingProfile` record shape (structural) | TD SA inv 4, D4, NFR-158 |
| INV-BC09-13 | `profileVersion` starts at 1 and increases by exactly 1 on every rebuild; a rebuild is skipped (no event) when the inputs are unchanged (same `builtFromProfileRevision` / `sourceFingerprint` **and** same taxonomy version). | `SeekerAnalysis.rebuild`, `JobAnalysis.rebuild`, handlers | TD §4.1, TD §2 rule 5 |
| INV-BC09-14 | In a Job Requirement Profile, skills chosen in the structured form always win: inferred skills are only **added**; an inferred skill never removes a structured one or changes its importance. | `JobRequirementMergePolicy` | TD JA inv 1, US-38 AC2 |
| INV-BC09-15 | Same taxonomy rule for jobs as INV-BC09-10. | `ProfileBuilder` | TD JA inv 2 |
| INV-BC09-16 | Seeker profiles hold only `PRIMARY`/`SECONDARY` skills; job profiles only `REQUIRED`/`PREFERRED`; at most one entry per `SkillCode`. | `SeekerMatchingProfile` / `JobRequirementProfile` ctors | TD §4.2 |
| INV-BC09-17 | `genderRequirement` is present only if the posting states `MALE` or `FEMALE`; `ANY` maps to absent. | `ProfileBuilder.buildJobProfile` | TD §4.1, §5.5 `FairnessPolicy`, Q-DOM-08, G-HQ-05 |
| INV-BC09-18 | After `PurgeSeekerData(jobSeekerId)` no `ParsedResume`, `ExtractedField` or `SeekerAnalysis` row of that seeker exists, and one `SeekerDataPurged(context = PurgeContext.CVA)` is published per processed #8 (also when nothing was left to delete, so a STALLED retry is acknowledged). Deletion of all the seeker's aggregates and the ack happen in **one** transaction — the named multi-aggregate exception of this module (G-XQ-19, Foundations §6.2); a failure rolls back everything and no ack is published. The ack record is built by the subscriber, never by the command handler (R10). | `PurgeSeekerDataHandler` (deletes) + `OnAccountDeletionRequested` (publishes #46) | US-16 AC3, NFR-33, NFR-37, TD §16.1, G-XQ-19 |
| INV-BC09-19 | Integration event payloads carry IDs and minimum fields only, with **no exception**: no CV text, no extracted or corrected field value in any event (#10 carries counts only). Values are served only through `ParsedResumeReader`. | event records + ArchUnit R18 + reviewer rule Foundations §6.2 item 7 + T-BC09-U49 | TD §2 rule 7, NFR-39, G-XQ-05 |
| INV-BC09-20 | Parsing accepts Arabic and English CVs; `detectedLanguage` is the dominant language; any other dominant language → `FAILED(LANGUAGE_UNSUPPORTED)`. | `ResumeParser` + `ParseResumeHandler` | US-10 AC2, FR-81 |
| INV-BC09-21 | `QueryUnderstanding` is read-only and never fails a search because of an unavailable or slow dependency: if `Translator` is down or exceeds its time slice, it returns the exact term + taxonomy terms with `degraded = true`. | `QueryUnderstanding` + facade time budget | US-21, NFR-02, G-XQ-31 |
| INV-BC09-22 | `SkillNormalizer` returns only codes that are **active** in the current taxonomy version, and is deterministic: same mention + same taxonomy version → same result (ties broken by `SkillCode` ascending). | `SkillNormalizer`, `TextSimilarity` | FR-82, TD §4.3 |
| INV-BC09-23 | `SeekerAnalysis` is created/rebuilt and #12 is published **only** when BC-04 reports `eligibleForMatching = true` (Level 2 done and `ACTIVE`). For an ineligible seeker the command succeeds with no build and no event; an existing profile is kept unchanged. | `RebuildSeekerProfileHandler` | G-XQ-27, BC09-Q04 |
| INV-BC09-24 | Description analysis may fill a structured job field only if (a) the field is **empty** in the posting, (b) the field is `occupation` or `experienceRange`, and (c) the description states the value explicitly; every such fill is recorded in `inferredFields`. A structured value is never overwritten. | `ProfileBuilder.buildJobProfile`, `JobPostingAnalyzer` | G-XQ-39, US-38 AC1, TD §2 rule 10 |
| INV-BC09-27 | **Purge guard.** The #8 purge transaction inserts `purged_seeker(job_seeker_id, purged_at)` (ID only). Afterwards every seeker-keyed handler (#3, #4, #5, #48) and every `SEEKER` re-normalization task for that seeker returns `Success` without creating `ParsedResume`, `SeekerAnalysis` or any event (DEBUG log with IDs). A repeated #8 still deletes nothing and re-acks (INV-18). | `PurgedSeekerGuard` in each subscriber, `ProcessReNormalizationTaskHandler` | NFR-37, US-16 AC3, Saga Catalog §2.5 |
| INV-BC09-25 | `ParsedResumeReader` is read-only and returns nothing (empty list) for an unknown or purged `parsedResumeId` and for a `FAILED` parse. | `GetExtractedFieldsHandler` | G-XQ-05, NFR-37 |
| INV-BC09-26 | BC-04 keeps parse decisions only for the seeker's **current** CV. An empty `findParseDecisions` result for a `resumeId` is treated as **stale** (the CV was replaced): `RecordParseDecisions` succeeds with 0, changes nothing and logs at INFO with IDs only; it is never an error and never retried. No re-parse is triggered (the new CV has its own #3). | `RecordParseDecisionsHandler` | XR-15, orchestrator note (BC-04 revision) |

---

## §7 Domain services, policies, specifications, factories

Package `org.jobsite.cvjobanalysis.domain.service` / `.policy`. All are **pure** (no I/O) except where a port parameter is passed in; ports are interfaces in `domain.port` (§9.2). Slice 0 MUST contain every row below (BUILD_ORCHESTRATOR §4).

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `ConfidencePolicy` | Policy (VO) | `record ConfidencePolicy(int lowConfidenceThreshold)`; `static Result<ConfidencePolicy> of(int)`; `static ConfidencePolicy defaultPolicy()` (= 70); `boolean isLow(ConfidenceScore s)` | threshold 0–100 else `CV_JOB_ANALYSIS_INVALID_THRESHOLD`; `isLow` ⇔ `s.value() < threshold` (70 → 69 is low, 70 is not). Current value loaded from the module setting store; changed by #39 key `cv-job-analysis.low-confidence-threshold` (TD §4.4, Q-DOM-10, G-XQ-15) |
| `ReNormalizationPolicy` | Policy | `boolean requiresRebuild(Set<String> usedCodes, TaxonomyChangeSet changes)` (types §5.4) | true ⇔ some used code (as `itemType:code`) appears in `changes` with `RENAMED`, `RETIRED` or `SYNONYM_CHANGED`. `ADDED` alone never triggers a rebuild. Only aggregates that use a changed or retired code are rebuilt (TD §4.4, D7) |
| `JobRequirementMergePolicy` | Policy | `Set<WeightedSkill> merge(Set<WeightedSkill> structured, Set<NormalizationResult> inferred, Function<SkillCode, SkillType> typeOf)` | result ⊇ structured unchanged; each inferred code not in structured is added as `PREFERRED`; inferred duplicates of structured codes are ignored (INV-BC09-14) |
| `TextSimilarity` | Domain service (pure) | `int similarity(String a, String b)` → 0–100; `static String canonical(String s)` | `canonical`: trim, lower-case, collapse whitespace, remove Arabic diacritics (tashkeel) and tatweel, unify alef forms (أ إ آ → ا). `similarity` = `round(100 × (1 − levenshtein(ca, cb) / max(len(ca), len(cb))))`; both empty → 0. Used for fuzzy skill and occupation candidates because BC-02 results carry no score (XR-48) |
| `SkillNormalizer` | Domain service (port-backed) | `SkillNormalizer(TaxonomyReader taxonomy, TextSimilarity similarity)`; `Optional<NormalizationResult> normalize(SkillMention mention)`; `List<NormalizationResult> normalizeAll(List<SkillMention> mentions)` | Lookup order: (1) exact label in the mention's language → `EXACT_LABEL`, confidence 100; (2) exact synonym in that language → `SYNONYM`, 90; (3) label/synonym in the other language → `CROSS_LANGUAGE`, 80; (4) fuzzy: `TaxonomyReader.searchSkillCandidates(text, language, 10)` returns unscored candidates; for each, the best `TextSimilarity` over its labels and synonyms in the mention's language; best candidate with similarity ≥ 50 → `FUZZY`, confidence `min(79, similarity)`; below 50 → empty. Comparison uses `TextSimilarity.canonical`. Only active codes; deterministic (INV-BC09-22). Bands accepted at G0 (BC09-Q05) |
| `ResumeParser` | Domain service (port-backed) | `ResumeParser(LanguageModel lm)`; `Result<ParseOutcome> parse(ExtractedText text)`; `ParseOutcome(Language dominantLanguage, List<CandidateField> fields)`; `CandidateField(FieldSection section, String rawValue, ConfidenceScore parserConfidence, SkillMention mention /*nullable, SKILL only*/)` | Uses `LanguageModel.analyze` to segment the text into the 7 sections and entity mentions (AR + EN, FR-81). A section with no content yields no field (never invented). `LanguageModel` failure of kind `UNAVAILABLE` propagates; any other failure → `PARSER_ERROR` |
| `FieldConfidenceCombiner` | Policy | `ConfidenceScore combine(ConfidenceScore parser, Optional<NormalizationResult> normalization)` | for `SKILL` fields: `min(parser, normalization.confidence)`; no normalization → parser confidence and `normalizedValue = null` (field still shown, likely below threshold). Accepted at G0 (BC09-Q05) |
| `JobPostingAnalyzer` | Domain service (port-backed) | `JobPostingAnalyzer(LanguageModel lm, SkillNormalizer normalizer, TaxonomyReader taxonomy, TextSimilarity similarity)`; `Result<JobDescriptionAnalysis> analyze(String title, String summary, Language language, ConfidencePolicy policy)`; `JobDescriptionAnalysis(Set<NormalizationResult> skills, Optional<OccupationCode> occupation, Optional<ExperienceRange> experience)` | Keyword + semantic analysis of the description (FR-74, US-38 AC1/AC3, AR + EN). Only normalized skills with confidence ≥ the low-confidence threshold are returned (low-confidence inferences are dropped). **Occupation** only when the title/description names it explicitly: best `TaxonomyReader.searchOccupationCandidates(title, language, 10)` candidate with `TextSimilarity ≥ 90` against a label/synonym. **Experience** only if explicitly stated (e.g. "3–5 years", "٣ سنوات خبرة"). Nothing is guessed (G-XQ-39) |
| `ProfileBuilder` | Domain service (pure) | `SeekerProfileBuild buildSeekerProfile(ConfirmedSeekerData data, TaxonomySnapshot taxonomy, Instant now)` → `SeekerProfileBuild(SeekerMatchingProfile profile, List<ExcludedProfileItem> excluded)`; `JobProfileBuild buildJobProfile(PostingData data, JobDescriptionAnalysis analysis, TaxonomySnapshot taxonomy, JobRequirementMergePolicy merge)` → `JobProfileBuild(JobRequirementProfile profile, Set<SkillCode> inferredCodes, Set<InferredField> inferredFields, List<ExcludedProfileItem> excluded)` | Mapping tables in §5.2/§5.3. Seeker `languages` and job `trainingPrograms` always empty (G-XQ-28). Inferred occupation/experience used only when the posting field is empty (INV-BC09-24). Port reads happen in the handler; the builder receives plain domain inputs (`ConfirmedSeekerData`, `PostingData`, `TaxonomySnapshot` records defined in `domain.port`), so it is pure and exhaustively unit-testable. Enforces INV-09, 10, 11, 12, 14–17, 24. It does **not** decide eligibility (handler, INV-23) |
| `QueryUnderstanding` | Domain service (port-backed) | `QueryUnderstanding(SkillNormalizer normalizer, TaxonomyReader taxonomy, Translator translator)`; `Result<ExpandedQuery> expand(String text, Language language)` | Validates 1–200 chars after trim (`CV_JOB_ANALYSIS_QUERY_INVALID`). Terms: (1) original text `EXACT`, weight **1.0**; (2) skills/occupations matched by `SkillNormalizer` / occupation candidates with confidence ≥ 80 → their labels and synonyms in the query language as `SYNONYM`, weight **0.7**, and in the other language as `TRANSLATION`, weight **0.7**; (3) `Translator.translate(text, language, other)` → `TRANSLATION`, 0.7 (skipped and `degraded = true` if unavailable or slower than its slice, INV-BC09-21). Weights decided (G-XQ-31, BC09-Q13); BC-12 applies them so exact matches outrank purely semantic ones at equal relevance (US-21 AC3) |
| `ParsedResumeFactory` | Factory | `ParsedResume request(ParsedResumeId id, ResumeId resumeId, JobSeekerId seeker, DocumentId doc, String fileType, Instant now)` | see §5.1 |
| `ExperienceCalculator` | Domain service (pure) | `Optional<ExperienceSummary> summarize(List<ExperiencePeriod> periods, Instant now)`; `ExperiencePeriod(YearMonth from, YearMonth to /*nullable = ongoing*/, OccupationCode occupation /*nullable*/)` | empty list or only invalid periods → **empty** (unknown, never 0; INV-BC09-11); merges overlapping periods for `totalYears`; per-occupation years merged per occupation; `to < from` periods ignored and reported as excluded (`EXPERIENCE_PERIOD`, `INVALID_PERIOD`) |

---

## §8 Events

Envelope: Tactical §2.1 / Foundations §6.1. All records are in `org.jobsite.cvjobanalysis.contracts.events`, annotated `@IntegrationEventType(name = <Event Map name>, version = 1, aggregateType = …)`. **Versioning: additive-only** (Q-PROC-01, decided at G0; Foundations §6.5): fields may only be added; a breaking change gets a new event type. ID components use shared-kernel typed IDs (Foundations §3.8, G-XQ-44).

### §8.1 Published

| Event (#) | `aggregateType` | Trigger | Payload record (Java types) | `aggregateId()` / partition key |
|---|---|---|---|---|
| `ResumeParsed` (#10) | `ParsedResume` | `ParseResume` → `PARSED` | `ResumeParsed(JobSeekerId jobSeekerId, UUID resumeId, UUID parsedResumeId, Language detectedLanguage, TaxonomyVersion taxonomyVersion, int fieldCount, int needsReviewCount)` — **IDs and counts only** (G-XQ-05, XR-05); `taxonomyVersion` is the kernel `TaxonomyVersion`, a JSON number on the wire (CX-02, CX-03); `Language` is a closed payload enum (CX-07) | `jobSeekerId` (ordering per seeker with #11 and #46) |
| `ResumeParsingFailed` (#11) | `ParsedResume` | `ParseResume` → `FAILED` | `ResumeParsingFailed(JobSeekerId jobSeekerId, UUID resumeId, UUID parsedResumeId, String reason /* ParseFailureReason name */)` | `jobSeekerId` |
| `SeekerMatchingProfileUpdated` (#12) | `SeekerAnalysis` | `RebuildSeekerProfile` (after #4, #5, #36) **when the seeker is eligible and the inputs changed** (INV-BC09-13, INV-BC09-23) | `SeekerMatchingProfileUpdated(JobSeekerId jobSeekerId, int profileVersion)` | `jobSeekerId` |
| `JobRequirementProfileUpdated` (#13) | `JobAnalysis` | `AnalyzeJobPosting` (after #22, #23, #36) | `JobRequirementProfileUpdated(JobPostingId jobPostingId, int profileVersion)` | `jobPostingId` |
| `SeekerDataPurged` (#46) | `JobSeeker` | subscriber `OnAccountDeletionRequested` after `PurgeSeekerData` succeeded, in the same transaction | **imported** record `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)`; published with `PurgeContext.CVA`, `purgedAt` from `Clock`. Built in `application.subscriber` only — the command handler never references BC-04 contract types (R10, orchestrator note). BC-09 defines no copy of the record or of `PurgeContext` (G-XQ-01, R25) | `jobSeekerId` |

Notes:
- #10 carries **no CV text and no field value** (INV-BC09-19). BC-04's #10 handler calls `ParsedResumeReader.findExtractedFields(parsedResumeId)` (§9.3) to build suggestions; BC-15 needs only the IDs. `fieldCount` ≥ 1 and `0 ≤ needsReviewCount ≤ fieldCount`.
- #12 and #13 carry ID + version only (Event Map). BC-11 loads the contents through `MatchingProfileReader` (§9.3, G-XQ-06).
- Internal domain events (not published): `ResumeParseCompleted`, `ResumeParseFailed`, `ParserFeedbackRecorded(parsedResumeId, fieldId)`, `SeekerMatchingProfileRebuilt`, `JobRequirementProfileRebuilt`. Handlers map them to the integration events above.

### §8.2 Consumed

| Event (#) | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|
| `ResumeUploaded` (#3) | BC-04 | `ParseResume(resumeId, jobSeekerId, documentId, fileType)`; tombstoned seeker → `Success` no-op (INV-27) | inbox `eventId` + unique `parsed_resume.resume_id` (existing `PARSED`/`FAILED` → no-op) |
| `ProfileUpdated` (#4) | BC-04 | `RebuildSeekerProfile(jobSeekerId, RebuildReason.PROFILE_UPDATED)` (all `changedSections`; filtering not needed because the rebuild is skipped when `profileRevision` is unchanged). The first #4 after Level 2 (`["ONBOARDING_LEVEL"]`) triggers the first build (G-XQ-27) | inbox `eventId` + (`profileRevision`, taxonomy version) |
| `ParsedInformationCorrected` (#5) | BC-04 | two handlers (K-61): (a) `RecordParseDecisions(jobSeekerId, resumeId)` — reads all decisions with values via BC-04 `findParseDecisions(jobSeekerId, resumeId)` (XR-15); the event's `correctedFields` IDs are only a trigger; an **empty** result = stale (the CV was replaced) → success no-op (INV-BC09-26); (b) `RebuildSeekerProfile(jobSeekerId, PARSE_CONFIRMED)` | (a) inbox `eventId` + same decision is a no-op; (b) as #4 |
| `AccountDeletionRequested` (#8) | BC-04 | `OnAccountDeletionRequested` sends `PurgeSeekerData(jobSeekerId)` (deletes and writes the `purged_seeker` tombstone) and, on success, publishes #46 (`PurgeContext.CVA`) in the same transaction. Unknown or already purged seeker → `Success` + ack (Saga R-SAGA-2) |
| `JobSeekerReactivated` (#48) | BC-04 | `RebuildSeekerProfile(jobSeekerId, RebuildReason.REACTIVATED)`: rebuilds from the current BC-04 profile, so edits made while deactivated are included; skipped when inputs are unchanged (INV-13); #12 only if eligible and changed (INV-23). Tombstoned seeker → no-op (CX-10, G0 §I) | inbox `eventId` + (`profileRevision`, taxonomy version) | inbox `eventId`; purge is naturally idempotent; ack re-published for each new #8 event (STALLED retry, G-XQ-18) |
| `JobPublished` (#22) | BC-07 | `AnalyzeJobPosting(jobPostingId, AnalysisReason.PUBLISHED)` — upsert (reused for publish/resume/renew/reinstate/import, Q-GAP-04) | inbox `eventId` + `sourceFingerprint` + taxonomy version |
| `JobUpdated` (#23) | BC-07 | `AnalyzeJobPosting(…, UPDATED)` only if `changedFields` ∩ {`title`, `summary`, `occupation`, `requiredSkills`, `educationLevel`, `experienceRange`, `workFormat`, `location`, `genderRequirement`, `languageRequirements`, `salaryRange`} ≠ ∅ (`location` added, XR-43; `workFormat` kept because it contains the location in BC-07); otherwise success no-op | inbox `eventId` + fingerprint |
| `TaxonomyUpdated` (#36) | BC-02 | Subscriber drops `REFERENCE_ITEM` changes, maps the rest to `TaxonomyChangeSet`; `ScheduleReNormalization(changeSet)` → one `renormalization_task` per affected aggregate (policy §7); worker runs `RebuildSeekerProfile(…, TAXONOMY)` / `AnalyzeJobPosting(…, TAXONOMY)` one aggregate per transaction. A change set with only `REFERENCE_ITEM` changes → success no-op | inbox `eventId` + unique task `(target_type, target_id, taxonomy_version)`; releases arrive in order (BC-02 `aggregateId() = "taxonomy"`, XR-24) |
| `SystemSettingChanged` (#39) | BC-14 | if `settingKey == "cv-job-analysis.low-confidence-threshold"`: `UpdateConfidenceThreshold(newValue, occurredAt)`; other keys ignored (G-XQ-15) | inbox `eventId`; last-writer by `occurredAt` |

Payload records consumed are the publishers' records (publisher package is the source of truth, BUILD_ORCHESTRATOR §7.3), with kernel typed IDs after XR-23: BC-04 §8.1 (`ResumeUploaded(JobSeekerId jobSeekerId, UUID resumeId, DocumentId documentId, String fileType)`, `ProfileUpdated(JobSeekerId jobSeekerId, List<String> changedSections)`, `ParsedInformationCorrected(JobSeekerId jobSeekerId, UUID resumeId, List<UUID> correctedFields)` (CX-14: the publisher's type; BC-09 uses the list only as a trigger), `AccountDeletionRequested(JobSeekerId jobSeekerId, Instant requestedAt)`), BC-07 §8.1 (`JobPublished(JobPostingId jobPostingId, EmployerId employerId /*nullable*/, …)`, `JobUpdated(JobPostingId jobPostingId, List<String> changedFields)`), BC-02 (`TaxonomyUpdated(TaxonomyVersion taxonomyVersion, List<TaxonomyChange> changes)`, `TaxonomyChange(TaxonomyItemType itemType, String code, ChangeType changeType)`, enums `{SKILL, OCCUPATION, TRAINING_PROGRAM, REFERENCE_ITEM}` / `{ADDED, RENAMED, RETIRED, SYNONYM_CHANGED}`, XR-24), BC-14 (`SystemSettingChanged(String settingKey, String newValue, AdminId changedBy)`). If a publisher still ships raw `UUID`s the subscriber wraps them (wire format identical).

BC-09 consumes #48 `JobSeekerReactivated` (CX-10; decided at G0, questions.md §I) and none of #49–#53. Seeker-keyed handlers (#3, #4, #5, #48) apply the purge guard (INV-27).

---

## §9 Integration

### §9.1 Events consumed → handler

All handlers implement `IntegrationEventHandler<E>` in `org.jobsite.cvjobanalysis.application.subscriber`; `name()` = `"cv-job-analysis.<Class>"`.

| Event | Handler class | Sends |
|---|---|---|
| #3 `ResumeUploaded` | `OnResumeUploaded` | `ParseResume` |
| #4 `ProfileUpdated` | `OnProfileUpdated` | `RebuildSeekerProfile` |
| #5 `ParsedInformationCorrected` | `OnParsedInformationCorrectedRecordFeedback` | `RecordParseDecisions` |
| #5 `ParsedInformationCorrected` | `OnParsedInformationCorrectedRebuild` | `RebuildSeekerProfile` |
| #8 `AccountDeletionRequested` | `OnAccountDeletionRequested` | `PurgeSeekerData`, then `events.publish(new SeekerDataPurged(jobSeekerId, PurgeContext.CVA, clock.instant()))` on success (same transaction) |
| #48 `JobSeekerReactivated` | `OnJobSeekerReactivated` (CX-10) | `RebuildSeekerProfile(REACTIVATED)` |
| #22 `JobPublished` | `OnJobPublished` | `AnalyzeJobPosting` |
| #23 `JobUpdated` | `OnJobUpdated` | `AnalyzeJobPosting` (filtered) |
| #36 `TaxonomyUpdated` | `OnTaxonomyUpdated` | `ScheduleReNormalization` |
| #39 `SystemSettingChanged` | `OnSystemSettingChanged` | `UpdateConfidenceThreshold` |
| (scheduled, `fixedDelay` 1 s, batch 50) | `application.process.ReNormalizationWorker` | `ProcessReNormalizationTask` per task |

Failure mapping (Foundations §6.3): upstream port `UNAVAILABLE` → handler returns `Failure(UNAVAILABLE)` → inbox retries; `NOT_FOUND` (seeker or posting unknown) → `REJECTED`, not retried. Cross-module reads inside a handler are nested `ask`s that join the handler's transaction read-only (K-47, G-XQ-20).

### §9.2 APIs called (ports in `org.jobsite.cvjobanalysis.domain.port`, adapters in `infrastructure.adapter`)

Port names follow Tactical §4.5. Where a port has the same simple name as the provider's contract interface, the adapter imports the provider type fully qualified. All calls are listed in EM §6 (G-XQ-06).

| Port (this module) | Provider module / contract | Methods (port) | Notes |
|---|---|---|---|
| `SeekerProfileReader` | BC-04 `org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader` | `Result<Optional<ConfirmedSeekerData>> findConfirmedProfile(JobSeekerId id)`; `Result<List<ParseDecision>> findParseDecisions(JobSeekerId id, ResumeId resumeId)` | First maps BC-04 `findConfirmedProfile` → `ConfirmedSeekerData(JobSeekerId id, boolean eligibleForMatching, long profileRevision, List<SeekerSkill> skills, List<EducationLevelCode> education, List<TrainingRef> training, List<ExperiencePeriod> experience, Location currentLocation, SeekerPreferences preferences)`. Second maps the **new** BC-04 method `List<ParseDecisionDto> findParseDecisions(JobSeekerId, UUID resumeId)` with `ParseDecisionDto(UUID fieldId, String decision /* ACCEPTED, CORRECTED, REJECTED */, String correctedValue /* non-null iff CORRECTED */)` (XR-15, G-XQ-10) → `ParseDecision(ExtractedFieldId fieldId, ReviewDecision decision)`; an unknown `decision` string → the entry is skipped and logged (WARN, IDs only). BC-04 keeps decisions only for the current CV: an **empty list is a valid "stale" answer**, not a failure (INV-BC09-26). Adapter failure → `UNAVAILABLE` (`CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE`) |
| `JobPostingReader` | BC-07 `org.jobsite.jobposting.contracts.api.JobPostingReader` | `Result<Optional<PostingData>> findById(JobPostingId id)` | maps `JobPostingView` → `PostingData(JobPostingId id, EmployerId employerId, PostingSource source, String title, Language titleLanguage, String summary, Language summaryLanguage, OccupationCode occupation /*nullable*/, List<StructuredSkill> requiredSkills, String educationLevelCode, ExperienceRange experience /*nullable*/, WorkArrangement arrangement, Location location, SalaryRange salary, List<LanguageProficiency> languages, String genderRequirement)`; partner postings may have empty optional fields (G-XQ-39); `legalJustification` is not needed |
| `TaxonomyReader` | BC-02 `org.jobsite.taxonomy.contracts.api.TaxonomyReader` (BC-02 names are authoritative; the adapter maps, XR-47, BC09-Q08) | `TaxonomyVersion currentVersion()`; `Optional<SkillInfo> skill(SkillCode code)` with `SkillInfo(SkillCode code, SkillStatus status /*ACTIVE, RETIRED*/, SkillType type, LocalizedText label, Map<Language, List<String>> synonyms)`; `List<SkillCode> findSkillsByExactTerm(String text, Language language)`; `List<SkillInfo> searchSkillCandidates(String text, Language language, int limit)`; `List<OccupationInfo> searchOccupationCandidates(String text, Language language, int limit)`; `Optional<CodeStatus> occupationStatus(OccupationCode)`; `Optional<CodeStatus> trainingProgramStatus(TrainingProgramCode)`; `Optional<EducationLevel> educationLevel(String code)`; `Optional<LocalizedText> occupationLabel(OccupationCode)` | Adapter mapping: `skill` → `findSkill`; `findSkillsByExactTerm` → `findSkillsByTerm` (label **or** synonym; the normalizer then decides `EXACT_LABEL` vs `SYNONYM` by comparing with `SkillInfo.label`); `searchSkillCandidates` → `searchSkills(text, language, new SkillSearchOptions(limit, false, null))`; `searchOccupationCandidates` → `searchOccupations`; statuses → `findOccupation` / `findTrainingProgram`; `educationLevel` → `referenceList(ReferenceListKey.EDUCATION_LEVEL, true)` (rank = item `order`). Candidates carry **no score**; BC-09 computes similarity locally (XR-48). `TaxonomySnapshot` for `ProfileBuilder` is assembled from these calls in the handler. Read-only; failure → `UNAVAILABLE` |
| `TextExtractor` | BC-03 `org.jobsite.documentlanguage.contracts.api.TextExtractor` | `Result<ExtractedText> extract(DocumentId documentId)`; `ExtractedText(String text, Language languageHint /*nullable*/)` | Failure kinds: `VALIDATION`/unsupported → parse `FAILED(UNSUPPORTED_FILE)`; empty text → `FAILED(NO_TEXT)`; `UNAVAILABLE` → retry. Phase 1 adapter: Tika; OCR "unsupported" (Foundations §7.3) |
| `Translator` | BC-03 `org.jobsite.documentlanguage.contracts.api.Translator` | `Result<String> translate(String text, Language from, Language to)` | Phase 1 stub returns the source text (Foundations §7.3, G-XQ-22); `QueryUnderstanding` skips a translation equal to the source. Called with a 200 ms time slice inside `expand` (§9.3) |
| `LanguageModel` | **this module's** infrastructure (NLP primitives, bought/OSS later) | `Result<LanguageAnalysis> analyze(String text, Language hint)`; `LanguageAnalysis(Language dominantLanguage, List<SectionSpan> sections, List<EntityMention> mentions)`; `SectionSpan(FieldSection section, int start, int end)`; `EntityMention(FieldSection section, String text, int position, int confidence)` | Phase 1 adapter `RuleBasedLanguageModel`: deterministic keyword/heading rules for AR and EN (Foundations §7.3) |
| `AnalysisSettingsStore` | this module (`infrastructure.persistence`) | `ConfidencePolicy currentConfidencePolicy()`; `void saveConfidenceThreshold(int value, Instant changedAt)` | default 70 if no row (`jobsite.cv-job-analysis.low-confidence-threshold-default=70`); BC-14 seeds the system setting with the same default (G-XQ-15) |

Sync calls happen **only inside event handlers / workers and the three contract queries**, never inside another module's request except BC-12 → `QueryUnderstanding`, BC-04 → `ParsedResumeReader` and BC-11 → `MatchingProfileReader` (all three in EM §6, G-XQ-06). BC-04 (wave 2) calls `ParsedResumeReader` through a host stub until wave 4 (XR-46).

### §9.3 Public API exposed (`org.jobsite.cvjobanalysis.contracts.api`)

R3 (amended, G-XQ-02) now allows `buildingblocks.domain.{Result, Error, ErrorKind}` in contracts. BC-09's read APIs have no expected failures for the caller, so they **keep** `Optional`, lists and degraded views (revision list item 4). Contracts use only the JDK, `buildingblocks.contracts` and `buildingblocks.sharedkernel` types.

```java
package org.jobsite.cvjobanalysis.contracts.api;

/** Used synchronously by BC-12 Job Discovery on every search (FR-61, US-21). Read-only, no DB writes.
    Budget: BC-12 calls with a 500 ms timeout and degrades to the plain query (G-XQ-31). */
public interface QueryUnderstanding {
    /** Never throws for unavailable dependencies; returns at least the EXACT term (INV-BC09-21).
        Invalid input (blank or > 200 chars after trim) -> IllegalArgumentException (caller bug; BC-12 validates first). */
    ExpandedQueryView expand(String queryText, Language language);
}
public record ExpandedQueryView(String originalText, Language language, List<QueryTermView> terms,
                                List<String> skillCodes, List<String> occupationCodes, TaxonomyVersion taxonomyVersion /* CX-03 */,
                                boolean degraded /* true if a dependency was skipped */) {}
public record QueryTermView(String text, Language language, String origin /* EXACT | SYNONYM | TRANSLATION */,
                            double weight /* EXACT 1.0, SYNONYM 0.7, TRANSLATION 0.7 (G-XQ-31) */) {}

/** Used by BC-11 Matching subscribers on #12 / #13 to refresh their local projections (G-XQ-06, EM §6).
    Never in the scoring loop. */
public interface MatchingProfileReader {
    Optional<SeekerMatchingProfileView> findSeekerMatchingProfile(JobSeekerId jobSeekerId);
    Optional<JobRequirementProfileView> findJobRequirementProfile(JobPostingId jobPostingId);
}
public record WeightedSkillView(String skillCode, String importance /* PRIMARY|SECONDARY|REQUIRED|PREFERRED */, String skillType /* HARD|SOFT */) {}
public record LanguageProficiencyView(Language language, String levelCode /* BC-02 LANGUAGE_LEVEL code, CX-04 */) {}
public record SeekerMatchingProfileView(
    JobSeekerId jobSeekerId, int profileVersion, TaxonomyVersion taxonomyVersion /* CX-03 */,
    List<WeightedSkillView> skills, EducationLevel educationLevel /* nullable = unknown */,
    List<String> trainingProgramCodes,
    Integer totalExperienceYears /* nullable = unknown, never 0 for "no data" (G-XQ-29) */,
    Map<String, Integer> experienceYearsByOccupation,
    List<Location> locations, SalaryRange salaryExpectation /* nullable */,
    List<WorkArrangement> workArrangements,
    List<LanguageProficiencyView> languages /* always empty in Phase 1 (G-XQ-28) */) {}   // no gender, no name/contact (INV-BC09-12)
public record JobRequirementProfileView(
    JobPostingId jobPostingId, EmployerId employerId /* nullable: partner job */, int profileVersion, TaxonomyVersion taxonomyVersion /* CX-03 */,
    String occupationCode /* nullable */, List<WeightedSkillView> requiredSkills,
    EducationLevel educationLevel /* nullable */,
    List<String> trainingProgramCodes /* always empty in Phase 1 (G-XQ-28) */,
    ExperienceRange experienceRange /* nullable */, Location location /* nullable */,
    WorkArrangement workArrangement, SalaryRange salaryRange /* nullable */,
    List<LanguageProficiencyView> languages, String genderRequirement /* nullable: MALE | FEMALE; display only (G-HQ-05) */,
    List<String> inferredFields /* OCCUPATION | EXPERIENCE_RANGE (G-XQ-39) */) {}

/** Used by BC-04 Job Seeker Profile in its #10 handler to build pending suggestions (G-XQ-05, EM §6).
    Read-only. Values never travel in events (INV-BC09-19). */
public interface ParsedResumeReader {
    /** Fields in ordinal order; empty list for an unknown, purged or FAILED parsedResumeId (INV-BC09-25). */
    List<ExtractedFieldView> findExtractedFields(UUID parsedResumeId);
}
public record ExtractedFieldView(UUID fieldId, String section /* FieldSection name */, String rawValue,
                                 String normalizedValue /* nullable; SkillCode value for SKILL fields */,
                                 int confidence, boolean needsReview) {}
```

Performance: `QueryUnderstanding.expand` has a **500 ms** budget at the caller (G-XQ-31); BC-09 SHOULD answer in ≤ 300 ms p95 and bounds the `Translator` call at 200 ms (skip + `degraded = true` on timeout). The infrastructure adapter caches taxonomy label/synonym lookups per `TaxonomyVersion` (invalidated on #36). `ParsedResumeReader` and `MatchingProfileReader` are single-key reads (≤ 50 ms p95, SHOULD).

---

## §10 Commands and queries

`CvJobAnalysisDependencies` components, in order: `ParsedResumeRepository parsedResumes`, `SeekerAnalysisRepository seekerAnalyses`, `JobAnalysisRepository jobAnalyses`, `ReNormalizationTaskStore reNormalizationTasks`, `AnalysisSettingsStore settings`, `TextExtractor textExtractor`, `Translator translator`, `LanguageModel languageModel`, `TaxonomyReader taxonomy`, `SeekerProfileReader seekerProfiles`, `JobPostingReader jobPostings`, `TextSimilarity similarity`, `Clock clock`, `IdGenerator ids`, `EventPublisher events`.

All commands below are **system** commands (actor `Actor.system()`, kernel type now in `buildingblocks.sharedkernel`, Foundations C-1; triggered by events or the worker). No user role can send them.

| Name | Input record | Output | Error codes (kind → HTTP n/a) | Events emitted |
|---|---|---|---|---|
| `ParseResume` | `ParseResume(ResumeId resumeId, JobSeekerId jobSeekerId, DocumentId documentId, String fileType)` | `Result<ParsedResumeId>` | `CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE` (UNAVAILABLE, retried) | #10 (counts only) or #11 (nothing if already parsed) |
| `RecordParseDecisions` | `RecordParseDecisions(JobSeekerId jobSeekerId, ResumeId resumeId)` | `Result<Integer>` (decisions recorded; **0 when BC-04 returns no decisions = stale**, INV-26) | `CV_JOB_ANALYSIS_PARSED_RESUME_NOT_FOUND` (NOT_FOUND, only when decisions exist but no `ParsedResume`), `CV_JOB_ANALYSIS_INVALID_TRANSITION` (INVALID_STATE), `CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE` | internal `ParserFeedbackRecorded` × n |
| `RebuildSeekerProfile` | `RebuildSeekerProfile(JobSeekerId jobSeekerId, RebuildReason reason)`; `enum RebuildReason { PROFILE_UPDATED, PARSE_CONFIRMED, TAXONOMY, REACTIVATED }` (`REACTIVATED`: CX-10) | `Result<Optional<Integer>>` (new profileVersion; empty if skipped or not eligible) | `CV_JOB_ANALYSIS_SEEKER_NOT_FOUND` (NOT_FOUND), `CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE` | #12 only if eligible and changed (INV-23, INV-13) |
| `AnalyzeJobPosting` | `AnalyzeJobPosting(JobPostingId jobPostingId, AnalysisReason reason)`; `enum AnalysisReason { PUBLISHED, UPDATED, TAXONOMY }` | `Result<Optional<Integer>>` | `CV_JOB_ANALYSIS_JOB_POSTING_NOT_FOUND` (NOT_FOUND), `CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE` | #13 (unless skipped) |
| `ScheduleReNormalization` | `ScheduleReNormalization(TaxonomyChangeSet changes)` | `Result<Integer>` (tasks created) | – | – |
| `ProcessReNormalizationTask` | `ProcessReNormalizationTask(UUID taskId)` | `Result<Void>` | as `RebuildSeekerProfile` / `AnalyzeJobPosting` | #12 / #13 |
| `PurgeSeekerData` | `PurgeSeekerData(JobSeekerId jobSeekerId)` | `Result<Integer>` (rows deleted; also inserts `purged_seeker` on conflict do nothing) | – (never a business `Failure`, Saga R-SAGA-2) | none itself; the calling subscriber publishes #46 (`PurgeContext.CVA`) on success (R10) |
| `UpdateConfidenceThreshold` | `UpdateConfidenceThreshold(String rawValue, Instant changedAt)` | `Result<Void>` | `CV_JOB_ANALYSIS_INVALID_THRESHOLD` (VALIDATION → inbox `REJECTED`, old value kept, WARN log) | – |
| Query `ExpandQuery` | `ExpandQuery(String text, Language language)` | `Result<ExpandedQuery>` | `CV_JOB_ANALYSIS_QUERY_INVALID` (VALIDATION) | – (read-only) |
| Query `GetSeekerMatchingProfile` | `GetSeekerMatchingProfile(JobSeekerId id)` | `Result<SeekerMatchingProfileView>` | `CV_JOB_ANALYSIS_PROFILE_NOT_FOUND` (NOT_FOUND) | – |
| Query `GetJobRequirementProfile` | `GetJobRequirementProfile(JobPostingId id)` | `Result<JobRequirementProfileView>` | `CV_JOB_ANALYSIS_PROFILE_NOT_FOUND` | – |
| Query `GetExtractedFields` | `GetExtractedFields(ParsedResumeId id)` | `Result<List<ExtractedFieldView>>` (empty for unknown/FAILED) | – | – |

**Named multi-aggregate exception (G-XQ-19, Foundations §6.2):** the #8 subscriber transaction runs `PurgeSeekerData` (deletes all `ParsedResume` aggregates and the `SeekerAnalysis` of **one** seeker) and appends the #46 outbox row. No invariant spans these aggregates; atomicity of deletion + ack is the reason. Every other command writes one aggregate per transaction (the re-normalization worker processes one task per transaction).

**Layering of the #46 ack (R10, orchestrator note):** `PurgeSeekerDataHandler` (in `application.command`) does not import `org.jobsite.jobseekerprofile.contracts.*`; only `OnAccountDeletionRequested` (in `application.subscriber`) builds `SeekerDataPurged`. Checked by T-BC09-A37.

The `contracts.api` implementations (`infrastructure.adapter.QueryUnderstandingFacade`, `MatchingProfileReaderFacade`, `ParsedResumeReaderFacade`) call the `QueryBus` with the queries above and map `Result` to `Optional` / list / degraded view. `ParsedResumeReader.findExtractedFields` with an id that is not a UUID of a parse returns an empty list.

**Full error-code list** (all module codes, Foundations §3.3): `CV_JOB_ANALYSIS_INVALID_TRANSITION` (INVALID_STATE), `CV_JOB_ANALYSIS_FIELDS_LOCKED` (INVALID_STATE), `CV_JOB_ANALYSIS_INVALID_FIELD` (VALIDATION), `CV_JOB_ANALYSIS_FAILURE_REASON_REQUIRED` (VALIDATION), `CV_JOB_ANALYSIS_INVALID_CONFIDENCE` (VALIDATION), `CV_JOB_ANALYSIS_INVALID_THRESHOLD` (VALIDATION), `CV_JOB_ANALYSIS_IMPORTANCE_NOT_ALLOWED` (VALIDATION), `CV_JOB_ANALYSIS_DUPLICATE_SKILL` (VALIDATION), `CV_JOB_ANALYSIS_PARSED_RESUME_NOT_FOUND` (NOT_FOUND), `CV_JOB_ANALYSIS_FIELD_NOT_FOUND` (NOT_FOUND), `CV_JOB_ANALYSIS_SEEKER_NOT_FOUND` (NOT_FOUND), `CV_JOB_ANALYSIS_JOB_POSTING_NOT_FOUND` (NOT_FOUND), `CV_JOB_ANALYSIS_PROFILE_NOT_FOUND` (NOT_FOUND), `CV_JOB_ANALYSIS_QUERY_INVALID` (VALIDATION), `CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE` (UNAVAILABLE). None reaches HTTP in Phase 1 (no REST, §12).

---

## §11 Persistence

Schema `cv_job_analysis`. No foreign keys to other schemas; `job_seeker_id`, `document_id`, `job_posting_id`, `employer_id` are plain ID columns. FKs inside the schema are allowed.

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `parsed_resume` | `id uuid`, `resume_id uuid not null`, `job_seeker_id uuid not null`, `document_id uuid not null`, `file_type varchar(8) null`, `status varchar(16) not null`, `detected_language varchar(2) null`, `taxonomy_version bigint null`, `failure_reason varchar(32) null`, `requested_at timestamptz not null`, `completed_at timestamptz null`, `version bigint not null` | `id` | `uq_parsed_resume_resume (resume_id)`; `ix_parsed_resume_seeker (job_seeker_id)`; check `status in ('REQUESTED','EXTRACTING','PARSED','FAILED')`; check `(status = 'FAILED') = (failure_reason is not null)` |
| `extracted_field` | `id uuid`, `parsed_resume_id uuid not null` (FK → `parsed_resume.id` on delete cascade), `ordinal int not null`, `section varchar(16) not null`, `raw_value text not null`, `normalized_skill_code varchar(64) null`, `confidence smallint not null`, `needs_review boolean not null`, `review_state varchar(16) not null`, `corrected_value text null`, `decided_at timestamptz null` | `id` | `uq_extracted_field_ordinal (parsed_resume_id, ordinal)`; check `confidence between 0 and 100`; check `(review_state = 'CORRECTED') = (corrected_value is not null)` |
| `seeker_analysis` | `job_seeker_id uuid`, `profile jsonb not null`, `profile_version int not null`, `built_from_taxonomy_version bigint not null`, `built_from_profile_revision bigint not null`, `excluded_items jsonb not null default '[]'`, `rebuilt_at timestamptz not null`, `version bigint not null` | `job_seeker_id` | – |
| `seeker_analysis_code` | `job_seeker_id uuid not null` (FK → `seeker_analysis` on delete cascade), `item_type varchar(16) not null`, `code varchar(64) not null` | `(job_seeker_id, item_type, code)` | `ix_seeker_analysis_code (item_type, code)` — used by `ReNormalizationPolicy` lookups |
| `job_analysis` | `job_posting_id uuid`, `employer_id uuid null`, `profile jsonb not null`, `profile_version int not null`, `built_from_taxonomy_version bigint not null`, `source_fingerprint char(64) not null`, `inferred_skill_codes jsonb not null default '[]'`, `inferred_fields jsonb not null default '[]'`, `excluded_items jsonb not null default '[]'`, `rebuilt_at timestamptz not null`, `version bigint not null` | `job_posting_id` | – |
| `job_analysis_code` | `job_posting_id uuid not null` (FK → `job_analysis` cascade), `item_type varchar(16) not null`, `code varchar(64) not null` | `(job_posting_id, item_type, code)` | `ix_job_analysis_code (item_type, code)` |
| `renormalization_task` | `id uuid`, `target_type varchar(8) not null` (`SEEKER`/`JOB`), `target_id uuid not null`, `taxonomy_version bigint not null`, `status varchar(12) not null` (`PENDING`/`DONE`/`FAILED`), `attempts int not null default 0`, `last_error text null`, `created_at timestamptz not null`, `processed_at timestamptz null` | `id` | `uq_renorm_task (target_type, target_id, taxonomy_version)`; `ix_renorm_pending (status, created_at) where status = 'PENDING'` |
| `analysis_setting` | `setting_key varchar(100)`, `setting_value varchar(200) not null`, `changed_at timestamptz not null` | `setting_key` | – |
| `purged_seeker` (SAGA-AD-5) | `job_seeker_id uuid`, `purged_at timestamptz not null` | `job_seeker_id` | – (ID only; kept as the purge guard, INV-27) |
| `outbox`, `inbox` | kernel tables, created by `db/kernel/V0_1__outbox_inbox.sql` (Foundations §6.2, §6.3) | | |

`profile` jsonb holds the VO in a stable, versioned JSON shape (`{"schema":1, ...}`) written by a hand-written mapper. **Implementation note:** an adapter MAY later store an internal similarity representation (embedding) of a profile in an extra column (e.g. `profile_embedding`); it is an implementation field only, never exposed in contracts or events and never named in the domain model. Not part of V1.

Because #10 no longer carries field values, PUBLISHED `outbox` rows of this module hold no CV text (G-XQ-05); `extracted_field.raw_value` is the only copy and is deleted by the purge. A renormalization task row of a purged seeker is deleted with the purge (`delete from renormalization_task where target_type = 'SEEKER' and target_id = ?`).

**Repositories** (`domain.repository`):
- `ParsedResumeRepository`: `Optional<ParsedResume> findById(ParsedResumeId)`, `Optional<ParsedResume> findByResumeId(ResumeId)`, `void save(ParsedResume)`, `int deleteAllForSeeker(JobSeekerId)`.
- `SeekerAnalysisRepository`: `Optional<SeekerAnalysis> findById(JobSeekerId)`, `void save(SeekerAnalysis)` (also rewrites `seeker_analysis_code`), `List<JobSeekerId> findUsingAnyCode(Set<TaxonomyCodeRef> codes)`, `int delete(JobSeekerId)`.
- `JobAnalysisRepository`: `Optional<JobAnalysis> findById(JobPostingId)`, `void save(JobAnalysis)`, `List<JobPostingId> findUsingAnyCode(Set<TaxonomyCodeRef> codes)`.
- `ReNormalizationTaskStore` (application port): `int enqueue(List<ReNormalizationTask>)` (insert … on conflict do nothing), `List<ReNormalizationTask> fetchPending(int limit)` (`for update skip locked`), `void markDone(UUID, Instant)`, `void markFailed(UUID, String, Instant)`, `int deleteForSeeker(JobSeekerId)`.

**Flyway** `src/modules/cv-job-analysis/infrastructure/src/main/resources/db/migration/cv_job_analysis/V1__cv_job_analysis_init.sql`: `parsed_resume` → `extracted_field` → `seeker_analysis` → `seeker_analysis_code` → `job_analysis` → `job_analysis_code` → `renormalization_task` → `analysis_setting` (seed row `cv-job-analysis.low-confidence-threshold` = `70`) → indexes/checks. `V2__purged_seeker.sql` adds `purged_seeker` (SAGA-AD-5). Outbox/inbox come from the kernel migration. Unqualified table names only (R22, R23).

---

## §12 REST endpoints

**None in Phase 1.** BC-09 has no user-facing use case of its own:
- Seekers see and decide on extracted fields through BC-04 (BC-04 reads the values via `ParsedResumeReader` after #10).
- Employers do not view the Job Requirement Profile in any Phase 1 story (US-38 only requires that analysis happens and is used in matching).
- The low-confidence threshold is edited in BC-14 and reaches BC-09 via #39.
- BC-04, BC-11 and BC-12 use the `contracts.api` interfaces in-process.

Consequently ArchUnit R17 has nothing to check here, and §13.3 has no controller tests. BC-09 does not use `CurrentUser`. Operations visibility comes from the kernel actuator (`/actuator/health`, inbox dead-letter metrics).

---

## §13 Test cases

IDs per Foundations §3.9; each test carries `@Tag("BC-09")` and its IDs in `@DisplayName`. Mutation threshold 80 %: every boundary below (69/70, 0/100, empty/non-empty, similarity 49/50, 89/90) MUST be asserted on both sides.

### §13.1 Unit (domain; pure, no I/O) — `T-BC09-U##`

| ID | Given | When | Then |
|---|---|---|---|
| T-BC09-U01 | values −1, 0, 100, 101 | `ConfidenceScore.of` | −1 and 101 → `CV_JOB_ANALYSIS_INVALID_CONFIDENCE`; 0 and 100 succeed; equal values are equal |
| T-BC09-U02 | `ConfidencePolicy(70)` | `isLow(69)`, `isLow(70)`, `isLow(0)`, `isLow(100)` | true, false, true, false |
| T-BC09-U03 | thresholds −1, 0, 100, 101 | `ConfidencePolicy.of` | −1, 101 fail `CV_JOB_ANALYSIS_INVALID_THRESHOLD`; `defaultPolicy()` = 70 |
| T-BC09-U04 | new `ParsedResume` (REQUESTED) | `addField` | `CV_JOB_ANALYSIS_FIELDS_LOCKED`; no field added |
| T-BC09-U05 | EXTRACTING, policy 70 | `addField` with confidence 69 and 70 | first `needsReview=true`, second `false`; both `SUGGESTED` |
| T-BC09-U06 | EXTRACTING with 2 fields (one needs review) | `complete(AR, v3, now)` | PARSED, `detectedLanguage=AR`, `taxonomyVersion=3`, `completedAt=now`, `ResumeParseCompleted(id, fieldCount=2, needsReviewCount=1)` raised once |
| T-BC09-U07 | EXTRACTING with 0 fields | `complete` | FAILED, reason `NO_FIELDS_EXTRACTED`, `ResumeParseFailed` raised |
| T-BC09-U08 | EXTRACTING with 3 fields | `fail(PARSER_ERROR)` | FAILED, fields empty, reason set (INV-03) |
| T-BC09-U09 | EXTRACTING | `fail(null)` | `CV_JOB_ANALYSIS_FAILURE_REASON_REQUIRED` |
| T-BC09-U10 | each status × each transition method | call | allowed exactly per §5.1.a; others `CV_JOB_ANALYSIS_INVALID_TRANSITION`, state unchanged |
| T-BC09-U11 | PARSED | `addField` | `CV_JOB_ANALYSIS_FIELDS_LOCKED` (INV-01) |
| T-BC09-U12 | PARSED, field raw "Excel", confidence 55 | `recordDecision(Corrected("Microsoft Excel"))` | `reviewState=CORRECTED`, correction value set, `rawValue` still "Excel", confidence still 55 (INV-04), `ParserFeedbackRecorded` raised |
| T-BC09-U13 | PARSED field already CORRECTED with same value | same decision again | success, no second event |
| T-BC09-U14 | PARSED | `recordDecision` on unknown field id | `CV_JOB_ANALYSIS_FIELD_NOT_FOUND` |
| T-BC09-U15 | FAILED | `recordDecision` | `CV_JOB_ANALYSIS_INVALID_TRANSITION` |
| T-BC09-U16 | factory with fileType "pdf", "DOCX", "exe" | `ParsedResumeFactory.request` | PDF/DOCX → REQUESTED; "exe" → FAILED(`UNSUPPORTED_FILE`) |
| T-BC09-U17 | blank raw value / 2 001 chars | `addField` | `CV_JOB_ANALYSIS_INVALID_FIELD` |
| T-BC09-U18 | taxonomy fake: label "Accounting" (EN, code S1), synonym "Bookkeeping" (EN, S1), AR label "محاسبة" (S1) | `normalize("accounting", EN)`, `("Bookkeeping", EN)`, `("محاسبة", EN)` | S1/EXACT_LABEL/100; S1/SYNONYM/90; S1/CROSS_LANGUAGE/80 |
| T-BC09-U19 | AR label "إدارة" | `normalize("ادارة", AR)` and with tashkeel/tatweel | resolves to the same code (alef + diacritics normalization) |
| T-BC09-U20 | two active codes with the same label | `normalize` twice | lowest code returned both times (deterministic, INV-22) |
| T-BC09-U21 | label matches a RETIRED code only | `normalize` | empty (only active codes) |
| T-BC09-U22 | no exact/synonym hit; `searchSkillCandidates` fake returns S5 "Excel" for mention "Excell" (similarity 80) / S6 "Welding" for mention "Excell" (similarity < 50) | `normalize` | FUZZY S5 with confidence 79 (capped at 79) / empty (XR-48) |
| T-BC09-U23 | parser 90, normalization 80 / parser 60, normalization 100 / no normalization | `FieldConfidenceCombiner.combine` | 80 / 60 / 90 with `normalizedValue` null |
| T-BC09-U24 | confirmed data: 2 skills (one unknown code), education BACHELOR(rank 3) + DIPLOMA(rank 2), no experience, no salary | `ProfileBuilder.buildSeekerProfile` | 1 skill, education BACHELOR, `experience` null (not 0), `salaryExpectation` null, excluded = [SKILL unknown code / UNKNOWN_CODE] (INV-10, 11) |
| T-BC09-U25 | confirmed data with a training entry without code | build | training set empty; excluded TRAINING / NOT_NORMALIZABLE |
| T-BC09-U26 | skill with RETIRED code in the snapshot | build | skill kept (active **or retired**, INV-10) |
| T-BC09-U27 | `SeekerMatchingProfile` record | reflection over components (recursively) | no component named `gender`, `name`, `email`, `mobile`, `address` (INV-12) |
| T-BC09-U28 | seeker profile built with a `REQUIRED` importance | ctor | `CV_JOB_ANALYSIS_IMPORTANCE_NOT_ALLOWED`; job profile with `PRIMARY` same; duplicate SkillCode → `CV_JOB_ANALYSIS_DUPLICATE_SKILL` (INV-16) |
| T-BC09-U29 | periods 2018-01..2020-12 and 2020-06..2021-12 (overlap), occupation O1 for both | `ExperienceCalculator.summarize` | totalYears 4 (48 months), O1 → 4; empty list → empty |
| T-BC09-U30 | open-ended period from 2024-01, `now` 2026-11-28 | summarize | totalYears 2 |
| T-BC09-U31 | structured {S1 REQUIRED, S2 PREFERRED}, inferred {S1 (90), S3 (85)} | `JobRequirementMergePolicy.merge` | {S1 REQUIRED, S2 PREFERRED, S3 PREFERRED}; S1 not downgraded (INV-14) |
| T-BC09-U32 | structured empty, inferred {S3} | merge | {S3 PREFERRED} |
| T-BC09-U33 | posting genderRequirement ANY / FEMALE | `buildJobProfile` | absent / FEMALE (INV-17) |
| T-BC09-U34 | posting with occupation null, analysis occupation O7; posting with experience 2–4, analysis 5–7 | `buildJobProfile` | occupation O7 + `inferredFields={OCCUPATION}`; experience stays 2–4, `EXPERIENCE_RANGE` not in `inferredFields` (structured wins, INV-24) |
| T-BC09-U35 | used codes {SKILL:S1}, changes {S1 RETIRED} / {S2 RETIRED} / {S1 ADDED} / {S1 SYNONYM_CHANGED} / {S1 RENAMED} | `ReNormalizationPolicy.requiresRebuild` | true / false / false / true / true |
| T-BC09-U36 | `SeekerAnalysis` v3 | `rebuild` | v4, `SeekerMatchingProfileRebuilt(id, 4)` raised; `firstBuild` → v1 |
| T-BC09-U37 | `JobAnalysis` v1 | `rebuild` | v2, event raised |
| T-BC09-U38 | query "  " / 201 chars | `QueryUnderstanding.expand` | `CV_JOB_ANALYSIS_QUERY_INVALID` |
| T-BC09-U39 | taxonomy: occupation "Accountant" with EN synonym "bookkeeper" and AR label "محاسب" | `expand("bookkeeper", EN)` | terms: EXACT "bookkeeper" 1.0; SYNONYM "Accountant" 0.7; TRANSLATION "محاسب" 0.7; occupationCodes contains it; `degraded=false` (US-21 AC1, AC2) |
| T-BC09-U40 | translator fake returns UNAVAILABLE | `expand("محاسب", AR)` | success with EXACT + taxonomy terms, `degraded=true`, no failure (INV-21) |
| T-BC09-U41 | `ResumeParser` with LM fake: sections for all 7 sections, AR dominant | `parse` | 7+ candidate fields covering each section; dominant AR |
| T-BC09-U42 | LM fake: no EDUCATION section | `parse` | no EDUCATION field (nothing invented) |
| T-BC09-U43 | `JobPostingAnalyzer` with summary "Requires 3-5 years experience in Excel" (EN) and AR equivalent | `analyze` | skills contains Excel code; experience 3–5; same for AR text (US-38 AC1, AC3) |
| T-BC09-U44 | analyzer: normalized skill with confidence 60, policy 70 | `analyze` | skill not returned |
| T-BC09-U45 | `TextSimilarity`: ("Excel","excel"), ("Excell","Excel"), ("","x"), ("إدارة","ادارة") | `similarity` | 100, 80, 0, 100 (canonicalization) |
| T-BC09-U46 | confirmed data of any shape | `buildSeekerProfile`; posting of any shape → `buildJobProfile` | seeker `languages` empty; job `trainingPrograms` empty (G-XQ-28) |
| T-BC09-U47 | partner posting, occupation null, summary without an explicit occupation (best candidate similarity 89) / with explicit title match (similarity 90); experience null and summary "experience preferred" (no number) | `analyze` + `buildJobProfile` | occupation stays null, `inferredFields` empty / occupation filled + `OCCUPATION`; experience stays null (nothing guessed, INV-24, G-XQ-39) |
| T-BC09-U48 | experience periods all with `to < from` | `ExperienceCalculator.summarize` | empty (unknown, never 0); periods reported as `EXPERIENCE_PERIOD`/`INVALID_PERIOD` (G-XQ-29) |
| T-BC09-U49 | every record in `contracts.events` (recursive reflection) | inspect | `ResumeParsed` components are exactly (jobSeekerId, resumeId, parsedResumeId, detectedLanguage, taxonomyVersion, fieldCount, needsReviewCount); no event has a `String` component named `rawValue`, `correctedValue`, `value` or a `List` of records with such a component (INV-19, G-XQ-05) |

### §13.2 Application (handlers with port fakes, `InMemoryBus`, `RecordingEventPublisher`) — `T-BC09-A##`

| ID | Scenario | Expected |
|---|---|---|
| T-BC09-A01 | `OnResumeUploaded` for PDF; extractor returns EN text; LM returns 5 fields incl. 2 skills (one confidence 65) | `ParsedResume` PARSED; one `ResumeParsed` with `fieldCount=5`, `needsReviewCount=1`, `parsedResumeId` set; `aggregateId` = jobSeekerId; payload holds no field value |
| T-BC09-A02 | same `ResumeUploaded` delivered twice (different eventId, same resumeId) | second is success no-op; exactly one `ResumeParsed` (INV-08) |
| T-BC09-A03 | extractor fake returns `UNAVAILABLE` | handler `Failure(UNAVAILABLE)`; no aggregate saved; no event (retry by inbox) |
| T-BC09-A04 | extractor returns unsupported (`VALIDATION`) | FAILED(`UNSUPPORTED_FILE`); `ResumeParsingFailed(reason="UNSUPPORTED_FILE")` (US-10 AC5) |
| T-BC09-A05 | extractor returns empty text | FAILED(`NO_TEXT`), #11 |
| T-BC09-A06 | LM detects French dominant | FAILED(`LANGUAGE_UNSUPPORTED`), #11 (INV-20) |
| T-BC09-A07 | AR CV | #10 with `detectedLanguage=AR`; `ParsedResumeReader` shows skills normalized via AR labels (US-10 AC2, AC3) |
| T-BC09-A08 | settings store threshold 80, field confidence 75 | `needsReview=true` in `ExtractedFieldView`; `needsReviewCount` counts it |
| T-BC09-A09 | `OnSystemSettingChanged("cv-job-analysis.low-confidence-threshold", "85")` then parse | policy 85 used; key `identity-access.x` → no-op; value "abc" / "101" → `REJECTED` (`CV_JOB_ANALYSIS_INVALID_THRESHOLD`), threshold unchanged |
| T-BC09-A10 | PARSED resume with fields F1, F2, F3; BC-04 fake `findParseDecisions` → `ParseDecisionDto(F1, "CORRECTED", "X")`, `(F2, "ACCEPTED", null)`, `(F3, "REJECTED", null)`; `OnParsedInformationCorrectedRecordFeedback` | F1 CORRECTED with original kept, F2 ACCEPTED, F3 REJECTED; result 3 |
| T-BC09-A11 | BC-04 fake returns decisions for a resumeId that has no `ParsedResume` | `REJECTED` with `CV_JOB_ANALYSIS_PARSED_RESUME_NOT_FOUND` |
| T-BC09-A12 | `OnProfileUpdated`; BC-04 fake confirmed profile (eligible, revision 7) | `SeekerAnalysis` v1 built; `SeekerMatchingProfileUpdated(id, 1)`; profile contains only confirmed skills (INV-09) |
| T-BC09-A13 | same revision 7 and taxonomy version again | skipped; no event (INV-13) |
| T-BC09-A14 | revision 8 | v2, event `profileVersion=2` |
| T-BC09-A15 | BC-04 fake returns `eligibleForMatching=false` (no existing analysis) / (existing analysis v2, revision 9) | success, no `SeekerAnalysis` created, no event / v2 kept unchanged, no event (INV-23, G-XQ-27) |
| T-BC09-A16 | BC-04 fake returns empty | `REJECTED` `CV_JOB_ANALYSIS_SEEKER_NOT_FOUND` |
| T-BC09-A17 | pending suggestions exist in BC-04 but are not confirmed (fake returns confirmed data without them) | profile has no suggested skill (US-10 AC4, US-11 AC4) |
| T-BC09-A18 | `OnJobPublished`; BC-07 fake posting EN with structured {S1 REQUIRED}, summary mentions S3 | `JobAnalysis` v1 with {S1 REQUIRED, S3 PREFERRED}; `JobRequirementProfileUpdated(jobPostingId, 1)` (US-38 AC1, AC2) |
| T-BC09-A19 | `JobPublished` again (resume) with unchanged posting | skipped, no event (fingerprint) |
| T-BC09-A20 | `OnJobUpdated(changedFields=[deadline, headcount])` | no-op, no reader call |
| T-BC09-A21 | `OnJobUpdated(changedFields=[summary])`, summary changed / `OnJobUpdated(changedFields=[location])`, governorate changed | v2, #13 / v3, #13 with new location (XR-43) |
| T-BC09-A22 | AR posting | analysis via AR text, skills normalized (US-38 AC3) |
| T-BC09-A23 | `OnTaxonomyUpdated` v5 with {SKILL:S1 RETIRED}; seekers A (uses S1), B (not); job J (uses S1) | tasks for A and J only; worker processes → #12 for A, #13 for J; B untouched |
| T-BC09-A24 | same `TaxonomyUpdated` delivered twice | tasks not duplicated |
| T-BC09-A25 | `OnAccountDeletionRequested` for seeker with 2 parsed resumes + analysis + pending renormalization task | all deleted; one `SeekerDataPurged(jobSeekerId, PurgeContext.CVA, now)` (BC-04 record type) published by the subscriber; `PurgeSeekerData` itself records no event |
| T-BC09-A26 | second #8 (new eventId, STALLED retry) after purge | nothing to delete; another `SeekerDataPurged` published (INV-18) |
| T-BC09-A27 | `MatchingProfileReader.findSeekerMatchingProfile` for built seeker without experience / unknown | view with version, `totalExperienceYears=null`, `languages` empty and no gender / empty |
| T-BC09-A28 | `QueryUnderstanding.expand` via facade with taxonomy fake | view terms match T-BC09-U39; `origin` strings `EXACT`/`SYNONYM`/`TRANSLATION`; weights 1.0/0.7/0.7 |
| T-BC09-A29 | after A01: `ParsedResumeReader.findExtractedFields(parsedResumeId)` | 5 `ExtractedFieldView`s in ordinal order with `fieldId`, section, rawValue, skill code as `normalizedValue` for normalized skills, confidence, needsReview (G-XQ-05, AC-BC09-22) |
| T-BC09-A30 | `findExtractedFields` for unknown id / FAILED parse / after purge of the seeker | empty list each time (INV-25) |
| T-BC09-A31 | `OnTaxonomyUpdated` with only `REFERENCE_ITEM` changes / mixed `REFERENCE_ITEM` + {SKILL:S1 SYNONYM_CHANGED} | no task / tasks only for S1 users (XR-24) |
| T-BC09-A32 | purge where `deleteAllForSeeker` succeeds and the publisher fake throws in the subscriber | whole transaction rolls back: rows still present, no ack (INV-18, single-transaction exception) |
| T-BC09-A33 | translator fake sleeps 300 ms | `expand` returns within budget with EXACT + taxonomy terms and `degraded=true` (G-XQ-31) |
| T-BC09-A34 | `findParseDecisions` fake returns an entry with decision "MAYBE" plus a valid CORRECTED entry | valid entry recorded; unknown entry skipped; result 1 |
| T-BC09-A35 | `OnJobPublished` for partner posting with occupation and experience empty, summary "Accountant, 3-5 years experience" | profile occupation = Accountant code, experienceRange 3–5, `inferredFields = {OCCUPATION, EXPERIENCE_RANGE}`; view `inferredFields` lists both (G-XQ-39) |
| T-BC09-A36 | PARSED resume R1 exists; BC-04 fake `findParseDecisions(seeker, R1)` returns an empty list (R1 replaced by a newer CV) | `RecordParseDecisions` → success 0; R1 fields unchanged; inbox row `PROCESSED` (not REJECTED, not retried); no `ParseResume` sent (INV-26) |
| T-BC09-A38 | eligible seeker S with profile v3 built from revision 7; BC-04 fake now returns revision 9 (edits while deactivated); then the same #48 redelivered | `OnJobSeekerReactivated` (#48) | `RebuildSeekerProfile(REACTIVATED)`: profile v4, one #12; redelivery → no new version, no #12 (CX-10) |
| T-BC09-A39 | tombstone for S (purged) | late #3 and #4 for S; a `SEEKER` re-normalization task for S | `Success` each; no `ParsedResume` or `SeekerAnalysis` row for S; no #10/#11/#12; task DONE (INV-27; T-SAGA-AccountDeletion-20) |
| T-BC09-A40 | S already purged (tombstone) or never known | #8 for S with a new `eventId` | `Success`; exactly one #46(CVA); no other change (R-SAGA-2; T-SAGA-AccountDeletion-13) |
| T-BC09-A37 | ArchUnit-style check on module classes | no class in `org.jobsite.cvjobanalysis.application.command` depends on `org.jobsite.jobseekerprofile.contracts..`; `SeekerDataPurged` is referenced only from `application.subscriber` (R10, orchestrator note) |

### §13.3 Integration (Testcontainers PostgreSQL, `it` profile) — `T-BC09-I##`

| ID | Scenario | Expected |
|---|---|---|
| T-BC09-I01 | empty DB | module Flyway (kernel + V1) migrates schema `cv_job_analysis`; tables of §11 exist; seed setting row = 70 |
| T-BC09-I02 | `ParsedResume` with 7 fields (one corrected) | save + load round trip equal (fields order, correction, needsReview) |
| T-BC09-I03 | `SeekerAnalysis` / `JobAnalysis` | round trip including jsonb profile, excluded items, inferred fields, code index rows rewritten on save |
| T-BC09-I04 | `ParseResume` succeeds | `parsed_resume` row and one `outbox` row (`ResumeParsed`, `aggregate_id` = jobSeekerId) committed together |
| T-BC09-I05 | `ParseResume` with extractor UNAVAILABLE | no `parsed_resume` row, no outbox row |
| T-BC09-I06 | same `ResumeUploaded` envelope delivered twice to the inbox | one handler run, one `parsed_resume`, one `ResumeParsed` (K-60) |
| T-BC09-I07 | two parsed resumes inserted for the same `resume_id` directly | unique violation (`uq_parsed_resume_resume`) |
| T-BC09-I08 | `findUsingAnyCode({SKILL:S1})` with 3 analyses (2 use S1) | returns the 2 |
| T-BC09-I09 | purge via the #8 inbox row | rows in `parsed_resume`, `extracted_field`, `seeker_analysis`, `seeker_analysis_code`, `renormalization_task` (SEEKER) for the seeker gone; outbox has `SeekerDataPurged` with `context="CVA"` in the same transaction |
| T-BC09-I10 | R24 check on migrated DB | no foreign key referencing another schema |
| T-BC09-I11 | end to end (in-process relay): publish `ResumeUploaded` envelope into BC-09 inbox | within 1 s (K-55) a `ResumeParsed` outbox row is `PUBLISHED` |
| T-BC09-I12 | after I11: inspect the `ResumeParsed` outbox `payload` jsonb | keys exactly `jobSeekerId, resumeId, parsedResumeId, detectedLanguage, taxonomyVersion, fieldCount, needsReviewCount`; no CV text substring of the fixture CV appears (G-XQ-05) |
| T-BC09-I13 | `ParsedResumeReaderFacade` against the DB after I11 | returns the persisted fields in ordinal order |
| T-BC09-I14 | purge via the #8 inbox row, then a `ResumeUploaded` for the same seeker | `purged_seeker` row committed with the purge and the #46 outbox row; the later #3 inbox row is `PROCESSED` with no `parsed_resume` row; `ResumeParsed` outbox `taxonomyVersion` is a JSON number (CX-03) |

---

## §14 Acceptance

### §14.1 Worked slice — `ParseResume` (event entry, no endpoint)

BC-09 has no REST endpoint, so the slice entry point is the inbox.

1. **Inbox → subscriber.** `InboxProcessor` picks the `ResumeUploaded` (#3) row for handler `cv-job-analysis.OnResumeUploaded`, opens one transaction in schema `cv_job_analysis`, sets `MessageContext` (correlation from the envelope, causation = its `eventId`, actor SYSTEM) and calls `OnResumeUploaded.handle(envelope)`.
2. **Subscriber → command.** Maps payload to `ParseResume(ResumeId.of(resumeId), jobSeekerId, documentId, fileType)` (typed IDs from the payload) and calls `ParseResumeHandler.handle` directly (same transaction).
3. **Handler.**
   1. `parsedResumes.findByResumeId(resumeId)` present and `PARSED`/`FAILED` → `Result.success(existingId)` (idempotent, INV-08).
   2. `ParsedResumeFactory.request(ParsedResumeId.newId(ids), …, clock.instant())`; if `FAILED(UNSUPPORTED_FILE)` go to step 3.8.
   3. `resume.startExtraction(now)`.
   4. `textExtractor.extract(documentId)`: `UNAVAILABLE` → `return Result.failure(Error.unavailable("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE", …))` (transaction rolls back; inbox retries, K-62/§6.3); unsupported → `resume.fail(UNSUPPORTED_FILE)`; blank → `fail(NO_TEXT)`.
   5. `resumeParser.parse(text)`; dominant language not AR/EN → `fail(LANGUAGE_UNSUPPORTED)`.
   6. `policy = settings.currentConfidencePolicy()`; for each candidate field: if `SKILL`, `skillNormalizer.normalize(mention)`; `confidence = FieldConfidenceCombiner.combine(...)`; `resume.addField(ExtractedFieldId.newId(ids), section, raw, normalized, confidence, policy)`.
   7. `resume.complete(language, taxonomy.currentVersion(), now)`.
   8. `parsedResumes.save(resume)`; map pulled domain events: `ResumeParseCompleted` → `events.publish(new ResumeParsed(jobSeekerId, resumeId.value(), id.value(), language, version.value(), fieldCount, needsReviewCount))` — **no field values**; `ResumeParseFailed` → `events.publish(new ResumeParsingFailed(...))`. (These are BC-09's own contract events, so building them in the command handler is allowed; only the foreign #46 record is built in the subscriber.)
4. **Repository.** `ParsedResumeJpaRepository` writes `parsed_resume` + `extracted_field`; `OutboxEventPublisher` appends the envelope (`eventType=ResumeParsed`, `aggregateType=ParsedResume`, `aggregateId=<jobSeekerId>`) to `cv_job_analysis.outbox` in the **same transaction** (K-50); the inbox row becomes `PROCESSED`.
5. **Relay.** `OutboxRelay` delivers #10 to BC-04 (`ResumeParsedHandler` → calls `ParsedResumeReader.findExtractedFields(parsedResumeId)` → pending suggestions) and BC-15 ("please review your extracted CV").

Tests: T-BC09-U04–U17, U49, A01–A08, A29, I04–I06, I11–I13. ACs: AC-BC09-01…05, AC-BC09-22.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC09-01 | When `ResumeUploaded` (#3) is consumed for a PDF/DOCX/TXT CV with extractable text, exactly one `ParsedResume` reaches `PARSED` and one `ResumeParsed` (#10) is published; `ParsedResumeReader` returns its fields, each with a section from {PERSONAL, CONTACT, EDUCATION, EXPERIENCE, SKILL, CERTIFICATION, ACHIEVEMENT}, for every section present in the CV. | US-10 AC1, FR-80 |
| AC-BC09-02 | Arabic and English CVs are both parsed; `detectedLanguage` is the dominant language; a CV in another dominant language fails with reason `LANGUAGE_UNSUPPORTED`. | US-10 AC2, FR-81 |
| AC-BC09-03 | Every extracted `SKILL` field that matches a taxonomy label or synonym (in either language) carries the active `SkillCode` as `normalizedValue` in `ExtractedFieldView`; the same input always yields the same code. | US-10 AC3, US-38 AC2, FR-82 |
| AC-BC09-04 | BC-09 never writes seeker profile data: its output is #10 plus `ParsedResumeReader` (suggestions only) and the Seeker Matching Profile is built only from data BC-04 returns as confirmed; unconfirmed suggestions never appear in the profile or in #12-backed views. | US-10 AC4, US-11 AC4 |
| AC-BC09-05 | If text extraction is unsupported, returns no text, the language is unsupported, or no field is found, the parse ends `FAILED` with a reason and `ResumeParsingFailed` (#11) is published (BC-04 then offers the manual form). An unavailable extractor is retried, not failed. | US-10 AC5, FR-05–06 |
| AC-BC09-06 | Every extracted field carries a confidence 0–100; a field with confidence below the low-confidence threshold (default 70) has `needsReview = true`, at or above it `false`; #10 `needsReviewCount` equals the number of such fields. | US-11 AC1, FR-83 |
| AC-BC09-07 | The low-confidence threshold is read from the system setting `cv-job-analysis.low-confidence-threshold`; a valid `SystemSettingChanged` (#39) changes it for subsequent parses; an invalid value is rejected and the old value kept. | US-11 AC1, Q-DOM-10, TD §4.4, G-XQ-15 |
| AC-BC09-08 | When `ParsedInformationCorrected` (#5) is consumed, BC-09 reads the decisions from BC-04 `findParseDecisions`; each corrected field becomes `CORRECTED` with the corrected value stored **next to** the unchanged original raw value and confidence (parser feedback); accepted/rejected decisions are recorded too. If BC-04 returns no decisions (the CV was replaced), nothing is recorded and the event is processed successfully. | US-11 AC3, FR-84, XR-15 |
| AC-BC09-09 | After the seeker confirms changes (#4 and/or #5), the Seeker Matching Profile of an eligible seeker is rebuilt and `SeekerMatchingProfileUpdated` (#12) is published with an incremented `profileVersion`; an unchanged input produces no new version. | US-11 AC4, TD §16.4 |
| AC-BC09-10 | Profile skills, occupations and training programs resolve to active or retired codes of the taxonomy version used; non-resolvable items are excluded and recorded, never silently dropped. | FR-82, TD §4.1 SA inv 2 |
| AC-BC09-11 | Empty optional seeker data (salary, experience, education, location) stays empty in the profile; nothing is inferred or defaulted; missing experience is unknown (`null`), never 0 years. | US-27 AC2 (supporting), G-XQ-29 |
| AC-BC09-12 | The Seeker Matching Profile, its view (`SeekerMatchingProfileView`) and every BC-09 event contain no gender, name or contact field. | TD D4, NFR-158, US-27 AC3 (supporting) |
| AC-BC09-13 | `QueryUnderstanding.expand` for a term with a taxonomy synonym (e.g. "bookkeeper") returns the equivalent term (e.g. "Accountant") and its code as `SYNONYM` terms. | US-21 AC1, FR-61 |
| AC-BC09-14 | `QueryUnderstanding.expand` for an Arabic query returns English equivalents (and vice versa) as `TRANSLATION` terms from the taxonomy's bilingual labels and the `Translator`; if the `Translator` is unavailable or slow the expansion still succeeds with taxonomy terms and `degraded = true`. | US-21 AC2, G-XQ-31 |
| AC-BC09-15 | In every `ExpandedQueryView` the original query is the first term with origin `EXACT` and weight 1.0, and semantic terms have weight 0.7, so BC-12 can rank exact matches above purely semantic ones at equal relevance. | US-21 AC3, G-XQ-31 |
| AC-BC09-16 | When `JobPublished` (#22) or a relevant `JobUpdated` (#23, including a `location` change) is consumed, the posting description is analyzed and the Job Requirement Profile records required skills, experience range and occupation (job category); `JobRequirementProfileUpdated` (#13) is published. | US-38 AC1, FR-74, XR-43 |
| AC-BC09-17 | Skills inferred from the description are normalized to taxonomy codes and **added** to the structured skills as `PREFERRED`; structured skills are never removed or downgraded. | US-38 AC2, TD §4.1 JA inv 1 |
| AC-BC09-18 | Job description analysis works for Arabic and English descriptions. | US-38 AC3 |
| AC-BC09-19 | On `TaxonomyUpdated` (#36), only seeker and job profiles that use a renamed, retired or synonym-changed code are rebuilt (each publishes #12/#13 once); others are untouched; `REFERENCE_ITEM` changes trigger nothing. | TD §4.4, US-56 (supporting), XR-24 |
| AC-BC09-20 | On `AccountDeletionRequested` (#8), all parsed CV data and the Seeker Matching Profile of the seeker are deleted and `SeekerDataPurged(context = CVA)` (#46, BC-04 record) is published in the same transaction; a repeated #8 is acknowledged again. | US-16 AC3, NFR-33, NFR-37, G-XQ-19 |
| AC-BC09-21 | A job posting's `genderRequirement` is carried in the Job Requirement Profile only when the posting states MALE or FEMALE. | TD §4.1, Q-DOM-08, G-HQ-05 |
| AC-BC09-22 | `ResumeParsed` (#10) carries only `jobSeekerId`, `resumeId`, `parsedResumeId`, `detectedLanguage`, `taxonomyVersion`, `fieldCount` and `needsReviewCount`; no CV text or field value is in any BC-09 event or outbox row; field values are available only through `ParsedResumeReader.findExtractedFields`, which returns nothing for unknown, failed or purged parses. | NFR-39, US-16 AC3, G-XQ-05 |
| AC-BC09-23 | For a seeker that BC-04 reports as not eligible for matching (Level 2 not completed or not `ACTIVE`), no Seeker Matching Profile is created and no #12 is published; the first #4 after eligibility triggers the first build. | G-XQ-27 |
| AC-BC09-24 | Seeker `languages` and job `trainingPrograms` are always empty in Phase 1 profiles and views. | G-XQ-28 |
| AC-BC09-25 | For a posting with an empty occupation or experience range, the description fills the field only when it states the value explicitly; the filled fields are listed in `inferredFields`; a non-empty structured field is never changed. | US-38 AC1, G-XQ-39 |
| AC-BC09-26 | Fuzzy skill normalization uses only BC-02 candidates scored locally by `TextSimilarity`: similarity ≥ 50 gives a `FUZZY` result with confidence ≤ 79; below 50 gives no code. | FR-82, XR-48, BC09-Q05 |
| AC-BC09-27 | On `JobSeekerReactivated` (#48) the Seeker Matching Profile is rebuilt from the current BC-04 profile; #12 is published only if the seeker is eligible and the profile changed. | US-16 AC2, CX-10, G0 §I |
| AC-BC09-28 | After a seeker's purge, no late event or re-normalization task re-creates parsed CV data, a Seeker Matching Profile or a #10/#11/#12 for that seeker; a repeated #8 is still acknowledged. | US-16 AC3, NFR-37, Saga Catalog §2.5 |

---

## Appendix A — Open questions

All questions are resolved by the G0 decisions of 2026-11-30 (`build/questions.md` §G, §H). None is open.

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC09-Q01 | `ResumeParsed` (#10) must carry `extractedFields[].rawValue` (CV text) so BC-04 can pre-fill suggestions, which conflicts with "no CV text in payloads" (TD §2 rule 7, NFR-39). Same issue as BC04-Q01. | DEFAULTABLE (G2) | Keep as in the Event Map, documented exception; in-process relay only (alternative: #10 carries field IDs + counts and BC-04 calls a BC-09 `ParsedResumeReader`). | BC-04, BC-09, BC-15, R18 | **Resolution: G-XQ-05 (XR-05)** — the alternative was chosen: #10 carries IDs and counts only; `ParsedResumeReader.findExtractedFields` serves the values (§8.1, §9.3, INV-19). |
| BC09-Q02 | Parser feedback needs the corrected **values**, but #5 carries field IDs only. `SeekerProfileReader` has no per-field decision data. | DEFAULTABLE (G2) | Add to BC-04 `SeekerProfileReader`: `findParseDecisions(jobSeekerId, resumeId)` with `ParseDecisionDto(UUID fieldId, String decision, String correctedValue)`. | BC-04 contracts, BC-09 | **Resolution: G-XQ-05, G-XQ-10 (XR-15)** — BC-04 adds `findParseDecisions(JobSeekerId, UUID resumeId)` (current CV only; empty = stale, INV-26); BC-09 port maps to it (§9.2). |
| BC09-Q03 | #12 / #13 carry ID + version only, but BC-11 projections need the profile contents and EM §6 lists no MR → CVA call. | DEFAULTABLE (G2) | BC-09 exposes `MatchingProfileReader`; BC-11's #12/#13 subscribers call it (outside the scoring loop); add to EM §6. | BC-09, BC-11, EM §6 | **Resolution: G-XQ-06** — accepted; "Matching → CVA `MatchingProfileReader`" is in EM §6 (re-synced 2026-11-30). |
| BC09-Q04 | Should a Seeker Matching Profile be built for a seeker who is not yet eligible for matching? | DEFAULTABLE (G0) | Build and publish #12 only when `eligibleForMatching = true`; later #4 after Level 2 triggers the first build. An existing profile is kept if the seeker becomes ineligible. | BC-04, BC-09, BC-11 | **Resolution: G-XQ-27** — accepted as proposed (INV-23, AC-BC09-23). |
| BC09-Q05 | Confidence of a normalized skill field and `SkillNormalizer` confidence bands are not specified. | DEFAULTABLE (G1) | Field confidence = min(parser, normalizer). Bands: exact label 100, synonym 90, other-language 80, fuzzy ≤ 79. | BC-09 | **Resolution: §G.4 (accepted at G0)** — as proposed; fuzzy score computed locally with `TextSimilarity` (XR-48). |
| BC09-Q06 | May the description fill an empty structured field (US-38 AC1 vs TD §2 rule 10)? | DEFAULTABLE (G0) | Yes, only when explicitly stated and only for **empty** fields (`occupation`, `experienceRange`); structured values win; recorded in `inferredFields`. | BC-09, BC-11 | **Resolution: G-XQ-39** — accepted as proposed (INV-24, AC-BC09-25). |
| BC09-Q07 | `JobRequirementProfile.trainingPrograms` and `SeekerMatchingProfile.languages` have no source. | DEFAULTABLE (G0) | Both stay empty in Phase 1; BC-11 treats job TRAINING as not applicable. | BC-04, BC-07, BC-09, BC-11 | **Resolution: G-XQ-28** — accepted (AC-BC09-24). |
| BC09-Q08 | `TaxonomyReader` methods needed here must match the BC-02 package. | DEFAULTABLE (G0, architect cross-read) | Signatures as in §9.2; BC-02 owns the final names. | BC-02, BC-04, BC-07, BC-09 | **Resolution: closed by cross-read (§G.5, XR-47)** — BC-02 names are authoritative; adapter mapping in §9.2. |
| BC09-Q09 | `TaxonomyUpdated` (#36) payload `changes[]` has no defined shape. | DEFAULTABLE (G2) | `TaxonomyUpdated(long, List<TaxonomyChangePayload>)` with `SYNONYMS_CHANGED`. | BC-02, BC-04, BC-07, BC-09, BC-12 | **Resolution: closed by cross-read (§G.5, XR-24)** — BC-02 owns the shape: `TaxonomyUpdated(TaxonomyVersion, List<TaxonomyChange>)`, `SYNONYM_CHANGED`, `REFERENCE_ITEM` (ignored here). |
| BC09-Q10 | Name and range of the system setting for the low-confidence threshold. | DEFAULTABLE (G0) | Key `cv-job-analysis.low-confidence-threshold`, integer 0–100, default 70; changing it does not re-flag already parsed fields. | BC-09, BC-14 | **Resolution: closed by cross-read (§G.5) + G-XQ-15** — key identical in BC-09 and BC-14; BC-14 seeds it; CVA consumes #39. |
| BC09-Q11 | Purging one seeker deletes several aggregates in **one** transaction, an exception to TD §2 rule 2. | DEFAULTABLE (G0) | Accept: deletion + ack must be atomic; no invariant spans these aggregates. | BC-09 (same in BC-11) | **Resolution: G-XQ-19 (XR-37)** — accepted; named in Foundations §6.2 and §10 here (INV-18). |
| BC09-Q12 | Unresolvable free text is "reported, never silently dropped" — reported to whom? | DEFAULTABLE (G0) | Stored in `excluded_items`, metric `cva.profile.excluded_items{type,reason}`, logged with IDs only. | BC-09 | **Resolution: §G.4 (accepted at G0)** — as proposed. |
| BC09-Q13 | Term weights that let BC-12 rank exact matches above semantic matches (US-21 AC3). | DEFAULTABLE (G1) | EXACT 1.0, SYNONYM 0.7, TRANSLATION 0.7. | BC-09, BC-12 | **Resolution: G-XQ-31** — accepted; plus sync budget BC-09 500 ms with graceful degradation (§9.3). |
| BC09-Q14 | `ParseFailureReason` values and handling of scanned CVs. | DEFAULTABLE (G0) | Values as in §5.1; image-only PDF → `NO_TEXT` → #11 → manual form. | BC-03, BC-04, BC-09, BC-15 | **Resolution: §G.4 (accepted at G0)** — as proposed. |
| BC09-Q15 | A seeker with no experience entries: 0 years or unknown? | DEFAULTABLE (G0) | Unknown (`experience = null`); BC-11 scores EXPERIENCE as unknown (neutral). | BC-09, BC-11 | **Resolution: G-XQ-29** — unknown, never 0; neutral for scoring; does not satisfy a set minimum (INV-11). |
| (ref) Q-PROC-01 | Event versioning. | BLOCKING (G2) | Foundations §6.5 default. | all events in §8.1 | **Resolution: §H (G0)** — additive-only (Foundations §6.5, EM §7 rule 4). |

---

## Appendix B — Traceability

| Story AC | Covered by | Notes |
|---|---|---|
| US-10 AC1 | AC-BC09-01, AC-BC09-22 | Display of extracted data is BC-04 (reads `ParsedResumeReader`) |
| US-10 AC2 | AC-BC09-02 | |
| US-10 AC3 | AC-BC09-03, AC-BC09-26 | |
| US-10 AC4 | AC-BC09-04 | "not overwritten silently" is enforced in BC-04 (INV-BC04-04); BC-09 guarantees suggestions only |
| US-10 AC5 | AC-BC09-05 | "I am told so and can continue with the manual form": BC-15 notification + BC-04 fallback on #11 |
| US-11 AC1 | AC-BC09-06, AC-BC09-07 | Highlighting in the UI is BC-04/front-end (G-XQ-36) |
| US-11 AC2 | gap: owned by BC-04 (`ApplyParseSuggestions`, AC-BC04-19/20) | BC-09 records the resulting decisions (AC-BC09-08) |
| US-11 AC3 | AC-BC09-08 | Publication of #5 and `findParseDecisions` are BC-04 (XR-15, now decided) |
| US-11 AC4 | AC-BC09-09, AC-BC09-04, AC-BC09-23 | |
| US-21 AC1 | AC-BC09-13 | Result inclusion/ranking in BC-12 |
| US-21 AC2 | AC-BC09-14 | |
| US-21 AC3 | AC-BC09-15 | Final ranking is BC-12 (term weights decided, G-XQ-31) |
| US-38 AC1 | AC-BC09-16, AC-BC09-25 | |
| US-38 AC2 | AC-BC09-17, AC-BC09-03 | "used in matching": BC-11 consumes #13 |
| US-38 AC3 | AC-BC09-18 | |
| US-16 AC3 (supporting) | AC-BC09-20, AC-BC09-22, AC-BC09-28 | owner of the story: BC-04; purge guard (Saga §2.5) |
| US-16 AC2 (supporting) | AC-BC09-27 | profile rebuilt on reactivation (CX-10) |
| US-27 AC2 (supporting) | AC-BC09-11 | owner: BC-11 |

---

## Appendix C — Revision notes for the orchestrator

New cross-module points found during this revision. BC-09 does not fix other packages.

| # | Note | Affects |
|---|---|---|
| C-1 | **BC-04 #10 handler** must call `ParsedResumeReader.findExtractedFields(parsedResumeId)` (host stub until wave 4, XR-46) and map `ExtractedFieldView(UUID fieldId, String section, String rawValue, String normalizedValue, int confidence, boolean needsReview)` to its suggestions. `ParseDecisionDto.fieldId` must echo `ExtractedFieldView.fieldId` (UUID). The reader is keyed by `parsedResumeId` only; BC-04 must call it only with the `parsedResumeId` received in #10 for that seeker. BC-09 relies on BC-04 returning an **empty list** (not an error) from `findParseDecisions` for a replaced CV (INV-26). | BC-04 |
| C-2 | **Profile edits while a seeker is DEACTIVATED** are not built (BC-04 reports `eligibleForMatching = false`, INV-23). After `JobSeekerReactivated` (#48) BC-11 recalculates with the last built profile, which may be stale until the seeker's next #4. Options: (a) accept; (b) CVA also subscribes to #48 → `RebuildSeekerProfile(REACTIVATED)` (needs an EM change); (c) BC-04 publishes #4 on reactivation. BC-09 assumes (a) until decided. **Closed (G0 §I, applied by CX-10 at G2):** option (b), `OnJobSeekerReactivated` → `RebuildSeekerProfile(REACTIVATED)`. | orchestrator, BC-04, EM |
| C-6 | (G2) EM §3: the #48 subscriber list should include CVA (CX-10); Foundations §2.3 BC-09 row updated in the same errata. | Event Map |
| C-3 | **BC-07 `changedFields`**: BC-09 filters on both `location` (XR-43) and `workFormat` (current BC-07 vocabulary, which embeds the location). If BC-07 renames or removes `workFormat`, BC-09's filter list must follow. | BC-07 |
| C-4 | **BC-02 adapter mapping** assumes `findSkillsByTerm` matches label **or** synonym and `referenceList(EDUCATION_LEVEL, …)` items carry the rank in `order`. If BC-02 differs, only the BC-09 adapter changes. | BC-02 (confirm) |
| C-5 | `JobRequirementProfileView` gained `inferredFields` (additive, G-XQ-39) so BC-11 can display "inferred" data if it wants; BC-11 may ignore it. | BC-11 |
