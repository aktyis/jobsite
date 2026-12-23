# BC-12 Job Discovery — Handover Package

| Field | Value |
|---|---|
| BC | BC-12 |
| Folder | `job-discovery` |
| Java package | `org.jobsite.jobdiscovery.{domain,application,infrastructure,api,contracts}` |
| DB schema | `job_discovery` (PostgreSQL) + OpenSearch indices `job_listings`, `saved_search_queries` |
| Type | Supporting |
| Wave | 6 (with BC-13) |
| Tactical Design § | §9 (plus §2, §3, §4.3 `QueryUnderstanding`, §5.4, §16.1, §16.3) |
| Stories | US-01, US-02, US-04, US-19, US-20, US-21, US-22, US-23, US-24, US-32 (listing badge) |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |

**Revision log (2026-12-23, BC-12 erratum, architect review)**
- **App. C-4 closed:** the three multi-aggregate exceptions (alert state on #9/#48, seeker purge on #8, alert fan-out on #22) are now named in Foundations §6.2.
- **§8.1 `SearchCriteriaPayload`:** `contractTypes`, `skills`, `trainings`, `sectors` are `Set<String>` (as the frozen contract); `locations` stays `List<CriteriaLocationPayload>`.
- **§9.1:** handler names are `On<Event>` (one class per event type, `name() = "job-discovery.On<Event>"`); #25-#28 are four classes sharing a plain collaborator.
- **INV-BC12-12 / §10 `PurgeSeekerData`:** the percolator documents are deleted inside the purge transaction only when the seeker is not tombstoned and owns at least one saved search, and once more after commit (best effort). An index outage for a seeker with saved searches is `UNAVAILABLE` (inbox retry, not a business `Failure`); for any other seeker the purge never touches the index and always acknowledges (R-SAGA-2).
- **§11.2:** PostgreSQL is the source of truth, the percolator index is a pre-filter. A missing or stale document can lose or add one alert until the reconciler repairs it (`index-reconciler.interval`); alerts are never back-filled. No rebuild or backfill in Phase 1 (`JobPostingReader` has no enumeration, DEF-W6-JD-01); this supersedes "full rebuild = re-read via `JobPostingReader`". The OpenSearch adapter is a `java.net.http` REST client; auth/TLS settings are not supported yet.
- **#29 `JobSearched`:** carries the seeker's free-text keywords; named exception to P3-OUTBOX-PII (c) (human decision 2026-12-23, see `build/questions.md` P3-BC12-PII), covered by the 14-day outbox retention.

**Revision log (2026-12-03, G2 errata)**

- **Purge guard (Saga Catalog §2.5, slice SAGA-AD-7):** `PurgeSeekerData` writes `purged_seeker(job_seeker_id)`; seeker-keyed handlers (#7, #9, #48) return `Success` without effect for a tombstoned seeker; seeker commands (`ToggleSavedJob`, `SaveSearch`, `UpdateSavedSearch`) return `JOB_DISCOVERY_NOT_FOUND`; `MatchSavedSearches` skips saved searches of tombstoned owners (percolator docs are removed only after commit). The purge never returns a business `Failure` and re-acks every new #8 (new INV-BC12-15, §8.2, §10, §11, AC-BC12-40, tests T-BC12-A31…A33, I12; T-SAGA-AccountDeletion-15, -22).
- **CX-08:** `SearchCriteriaPayload` (#29) is flattened and stated explicitly: no kernel `Location` / `SalaryRange` / `ExperienceRange` in the payload (§8.1, AC-BC12-41, test T-BC12-A34).
- **CX-12:** `FeaturedJobsPort.featuredJobPostingIds()` returns `List<JobPostingId>` (kernel type; R1 allows it in the domain) (§9.2, test T-BC12-A35).
- **CX-06 / CX-03 (consumer side):** BC-07 `JobPostingView` now carries `JobPostingId` / `EmployerId` / `PartnerId`, and BC-09 `ExpandedQueryView.taxonomyVersion` is a `TaxonomyVersion`; the adapters map 1:1 (§9.2).
- **CX-07:** no payload enum in BC-12 events (`delivery` stays a `String`).


**Revision log (2026-11-30)**

- Event payload package renamed `contracts.event` → `contracts.events`; payloads use kernel typed IDs (`JobSeekerId`, `JobPostingId`) (XR-22, XR-23, G-XQ-44).
- Local `SeekerDataPurged` record deleted; JD publishes the BC-04 record `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged` with `PurgeContext.JD` (XR-01, G-XQ-01).
- New consumed events: #48 `JobSeekerReactivated` → resume saved-search alerts (G-EV-01); #50 `EmployerVerificationRevoked` → badge off on all listings (G-EV-03, replaces the BC12-Q03 #21c workaround). #7 = no-op, #9 = suspend alerts, as in the re-synced Event Map (G-XQ-07).
- `MatchingQueryPort` targets BC-11 `RankedResultsReader`; `matchPercentages` includes below-threshold scores, shown for display only; "Recommended for you" stays threshold-filtered (XR-21, G-XQ-31).
- Ranking and budgets fixed: top 200 hits re-ordered by match %, BC-09 term weights (EXACT 1.0, SYNONYM/TRANSLATION 0.7) as boosts, timeouts BC-11 800 ms and BC-09 500 ms (G-XQ-31).
- Sync calls per Event Map §6: `JobPostingReader`, `EmployerPublicProfileReader.findPublicProfile` (adapter-only rename, XR-50), `QueryUnderstanding` (G-XQ-06).
- `FeaturedJobsPort` → BC-06 `ContentQueries.featuredJobPostingIds()`; `LogoUrlPort` → BC-03 `DocumentStore.publicUrl(DocumentId)` (XR-18, G-XQ-10).
- Guest identity via `X-Guest-Session-Id`; JD always emits #29/#30, BC-10 applies consent (G-XQ-32). #33 `delivery` is a version 1 field (G-XQ-08).
- Training filter accepted but has no data in Phase 1 (G-XQ-28).
- `CurrentUser` row removed; viewer derived from kernel `CurrentUser.actor()`; `JobSeekerId.value = UserAccountId.value` (XR-03, G-XQ-03, G-XQ-12).
- `JobListingReader` dropped (no consumer) (XR-44). `TaxonomyPort` adapter maps to BC-02 names and enum list keys (XR-47); #36 consumed in the BC-02 shape (XR-24).
- Appendix A: resolution line on every question. Appendix B updated. Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Let guests and job seekers find jobs: basic, advanced and semantic search, filters and sorting, guest browsing, job detail pages, the homepage job sections, the Interested List and saved searches with new-job alerts. The `JobListing` read model (search index) is built from Job Posting and Employer events; this module never changes a posting.

| In scope (Phase 1) | Out of scope |
|---|---|
| `JobListing` read model in OpenSearch from #22–#28 (JP) and #21a, #21c, #50 (EMP) | Writing or changing postings (BC-07) |
| Keyword search in Arabic and English (FR-59–60) with "no results" suggestions | Computing match scores / recommendations (BC-11; called synchronously) |
| Advanced filters (FR-62) with taxonomy-coded skill/sector values | Query expansion logic (BC-09 `QueryUnderstanding`; called synchronously) |
| Semantic search via BC-09 `QueryUnderstanding` (FR-61, US-21) | Rendering HTML / SEO head tags (front-end; this module supplies SEO data + JSON-LD) |
| Ranked results; match percentage and "Recommended for you" for logged-in seekers via BC-11 (FR-63) | Register/login prompt UI and return-to-action (front-end + BC-01, US-02 AC2–3) |
| Guest browsing without login (§4.1) | News / career articles on the homepage (BC-06 Content, called by the front-end) |
| Job detail incl. partner source + backlink and Schema.org JSON-LD (US-01 AC4–5) | Applying to jobs (BC-13) |
| Interested List toggle (FR-64, FR-66) → `JobSaved` (#31) | Sending alert messages (BC-15 consumes #33) |
| Saved searches, alert on/off, IMMEDIATE/DIGEST, `SavedSearchMatcher` (FR-65) → #32, #33; alerts suspended on #9 and resumed on #48 | Verified-badge tooltip text (front-end, US-32 AC2) |
| `JobSearched` (#29), `JobViewed` (#30) behavior events | Seeker public profile pages (BC-04; JD reacts to #7 with a no-op) |
| Purge on `AccountDeletionRequested` (#8) → `SeekerDataPurged(context=JD)` (#46) | Training-requirement filtering (no job data in Phase 1, G-XQ-28) |

---

## §2 Ubiquitous language

| Term | Meaning | Code name |
|---|---|---|
| Job Listing | Search-optimized projection of a Job Posting, incl. company name, logo, verified badge, source label. Not an aggregate. | `JobListing` |
| Searchable | A listing is shown in search only if its posting is `ACTIVE` and `PUBLIC` (US-41 AC3). | `searchable` |
| Guest User | A visitor who is not logged in; identified only by a guest session ID sent in `X-Guest-Session-Id`. | `GuestSessionId` |
| Job Seeker | A logged-in person searching for work (role `JOB_SEEKER`). | `JobSeekerId` |
| Search Criteria | Keywords + filters (FR-62). | `SearchCriteria` |
| Sort Order | `RELEVANCE_OR_MATCH`, `DATE_POSTED`, `DEADLINE`. | `SortOrder` |
| Search Jobs | Run a basic / advanced / semantic search. | `SearchJobs` → `JobSearched` |
| Semantic search / query understanding | Expanding a query with synonyms and cross-language terms (BC-09). | `QueryUnderstandingPort` |
| Match percentage | The seeker's Match Score for a job, from BC-11. Shown only to logged-in seekers; may be below the recommendation threshold (display only). | `matchPercentage` |
| Recommended for you | Threshold-filtered AI-matched jobs from BC-11 shown beside results. | `recommendedForYou` |
| Interested List | A seeker's saved jobs (heart button). | `InterestedList` |
| Save Job | Toggle a job in the Interested List. | `ToggleSavedJob` → `JobSaved` |
| Saved Search | Named, stored criteria with an alert setting. | `SavedSearch` |
| Alert setting | `enabled` + `delivery IMMEDIATE / DIGEST`. | `AlertSetting` |
| Alerts suspended | A seeker-level switch: while the seeker is deactivated (#9) no alert is emitted; reactivation (#48) lifts it. | `SeekerAlertState` |
| Saved search matched | A newly published job fits a saved search with alerts on. | `SavedSearchMatched` |
| Verified Employer badge | Shown when the employer is verified (derived in BC-05: `VERIFIED && ACTIVE`); removed on revocation (#50). | `hasVerifiedBadge` |
| Posting Source label | "Source: samplejobsite.ps" for partner jobs, with backlink. | `sourceName`, `backlinkUrl` |
| Featured opportunities | Curated job IDs maintained by `CONTENT_EDITOR` in BC-06. | `FeaturedJobsPort` |

No "vector" wording (embeddings, if any, are internal to BC-09/BC-11). "Candidate" is not used here.

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| BC-07 Job Posting | upstream | **Conformist** read model + OHS `JobPostingReader` | #22–#28; listing details and JSON-LD by ID (Event Map §6) |
| BC-05 Employer | upstream | Conformist + OHS `EmployerPublicProfileReader` | #21a, #21c, #50; company name, logo, industry, badge by ID (Event Map §6) |
| BC-11 Matching | upstream (sync) | Customer/Supplier (JD is customer), OHS `RankedResultsReader` | match percentages + "Recommended for you" (Event Map §6, FR-63) |
| BC-09 CVA | upstream (sync) | Customer/Supplier, OHS `QueryUnderstanding` | query expansion (US-21, Event Map §6) |
| BC-02 Taxonomy | upstream | Shared Kernel + OHS `TaxonomyReader` | filter values and labels; #36 |
| BC-04 Job Seeker Profile | upstream | events | #8 (purge), #9 (suspend alerts), #48 (resume alerts), #7 (no-op) |
| BC-06 Content | upstream | OHS `ContentQueries` | featured job IDs (`featuredJobPostingIds`) |
| BC-03 Document & Language | upstream | OHS `DocumentStore` | public logo URL (`publicUrl`, COMPANY_LOGO only) |
| Kernel security | – | Shared kernel | `CurrentUser.actor()` (guest allowed) |
| BC-10 Activity | downstream | events | #29–#32 |
| BC-15 Notification | downstream | events | #33 |
| BC-04 (AccountDeletion process manager) | downstream | Published Language (BC-04 record) | #46 `SeekerDataPurged(context=JD)` |

---

## §4 Stories covered

| Story | Summary | Coverage |
|---|---|---|
| US-01 | Browse jobs as a guest | full |
| US-02 | Prompt to register when a guest takes action | AC1 backend (401 on protected actions); AC2–3 front-end/BC-01 |
| US-04 | Dynamic homepage | job sections (latest, featured from BC-06); articles from BC-06 |
| US-19 | Search jobs by keyword | full |
| US-20 | Advanced search with filters | full (training filter accepted, no data in Phase 1, G-XQ-28) |
| US-21 | Search understands what I mean | full (expansion by BC-09) |
| US-22 | Ranked results with AI-recommended jobs | full (scores from BC-11) |
| US-23 | Save jobs to my Interested List | full |
| US-24 | Save searches and get alerts for new jobs | full (message delivery BC-15) |
| US-32 | Verified Employer badge | AC1 listing badge; AC3 removal via #50; AC2 front-end |

---

## §5 Aggregates and read model

### §5.1 Read model `JobListing` (projection; OpenSearch index alias `job_listings`, physical `job_listings_v1`)

| Field | Java type (`JobListingDocument`) | OpenSearch type | Source |
|---|---|---|---|
| `jobPostingId` | `UUID` | keyword (doc `_id`) | #22 |
| `status` | `String` | keyword | #22–#28 |
| `visibility` | `String` | keyword | `JobPostingReader` |
| `searchable` | `boolean` | boolean | `status == ACTIVE && visibility == PUBLIC` |
| `title`, `titleLanguage` | `String`, `String` | text (`arabic` + `english` sub-fields), keyword | reader |
| `summary` | `String` | text (`arabic` + `english`) | reader |
| `employerId` | `UUID` (nullable) | keyword | reader |
| `companyName` | `String` | text + keyword | BC-05 `findPublicProfile.name` (employer) / `sourceName` (partner) |
| `logoUrl` | `URI` (nullable) | keyword (not indexed) | BC-05 `logoDocumentId` → BC-03 `publicUrl` |
| `hasVerifiedBadge` | `boolean` | boolean | BC-05 reader `verifiedBadge`; #21a (true), #50 (false) |
| `badgeEventAt` | `Instant` (nullable) | date | envelope `occurredAt` of the last #21a/#50 applied (out-of-order guard) |
| `sectorCode` | `String` (nullable; employer industry) | keyword | BC-05 reader `industryCode` |
| `governorate`, `locality` | `String`, `String` | keyword | reader |
| `workArrangement` | `String` | keyword | reader |
| `contractType` | `String` | keyword | reader |
| `salaryMin`, `salaryMax`, `salaryCurrency` | `BigDecimal`, `BigDecimal`, `String` | scaled_float ×2, keyword | reader |
| `occupationCode` | `String` | keyword | reader |
| `skillCodes` | `List<String>` | keyword | reader |
| `educationLevel`, `educationRank` | `String`, `Integer` | keyword, integer | reader + TAX order |
| `experienceMin`, `experienceMax` | `Integer` | integer | reader |
| `deadline` | `LocalDate` | date | reader / #24 |
| `publishedAt` | `Instant` | date | #22 |
| `postingSourceType` | `String` (`EMPLOYER`/`PARTNER`) | keyword | #22 |
| `sourceName`, `backlinkUrl` | `String`, `URI` (nullable) | keyword | reader |
| `schemaOrgJsonLd` | `String` | not indexed (stored) | `JobPostingReader.findSchemaOrgJsonLd` |
| `lastEventAt` | `Instant` | date | envelope `occurredAt` of the last JP event (out-of-order guard) |

Rules: documents of non-searchable postings are **kept** (needed to mark expired jobs in the Interested List, US-23 AC2) but every search filters `searchable = true`. Listing fields beyond TD §9.1 (skills, education, experience, sector) are required by US-20 AC1 / FR-62. There is no training field: postings carry no training requirement in Phase 1 (G-XQ-28).

### §5.2 Aggregate `InterestedList` (root, ID = `jobSeekerId`)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `jobSeekerId` | Identity | `JobSeekerId` (shared kernel) | created lazily on first save |
| `savedJobs` | Entity list | `List<SavedJob>`; `SavedJob(JobPostingId jobPostingId, Instant savedAt)` | no duplicates |
| `version` | attr | `long` | optimistic lock |

Method: `ToggleResult toggle(JobPostingId id, Instant now)` → `ADDED` (records `JobSaved`) or `REMOVED` (no event). `enum ToggleResult { ADDED, REMOVED }`.

### §5.3 Aggregate `SavedSearch` (root)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `SavedSearchId(UUID value)` (local, no kernel type) | |
| `ownerId` | ref | `JobSeekerId` | immutable |
| `name` | VO | `SavedSearchName(String value)` | non-blank, ≤ 100; unique per owner (case-insensitive, trimmed) |
| `criteria` | VO | `SearchCriteria` | not empty |
| `alert` | VO | `AlertSetting(boolean enabled, AlertDelivery delivery)`; `enum AlertDelivery { IMMEDIATE, DIGEST }` | |
| `alertsSuspended` | attr | `boolean` | copy of the seeker's `SeekerAlertState` at create time and on every #9/#48 |
| `createdAt`, `updatedAt` | attr | `Instant` | |
| `version` | attr | `long` | |

Methods: `static Result<SavedSearch> create(..., boolean alertsSuspended)` (records `SearchSaved`), `rename`, `changeCriteria`, `changeAlert`, `suspendAlerts()`, `resumeAlerts()`, `assertOwner(JobSeekerId)`.

### §5.4 Aggregate `SeekerAlertState` (root, ID = `jobSeekerId`)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `jobSeekerId` | Identity | `JobSeekerId` | created on the first #9 or #48 |
| `suspended` | attr | `boolean` | true after #9, false after #48 |
| `changedAt` | attr | `Instant` | envelope `occurredAt` of the last applied event; an older event is ignored |

Method: `boolean apply(boolean suspended, Instant eventAt)` → `true` if the state changed. This is the source of truth; `saved_search.alerts_suspended` and the percolator field are copies. Exception to one-aggregate-per-transaction (G-XQ-19, named here): `SuspendAlertsForSeeker` / `ResumeAlertsForSeeker` update `SeekerAlertState` and all of the seeker's `SavedSearch` rows in one transaction; no invariant spans them, the flag is a copy.

### §5.5 Value objects

| VO | Java | Rules |
|---|---|---|
| `SearchCriteria` | `record SearchCriteria(String keywords, Set<Location> locations, SalaryRange salaryRange, Set<ContractType> contractTypes, PostedWithin postedWithin, LocalDate deadlineBefore, Set<SkillCode> skills, EducationLevel educationLevel, Set<TrainingProgramCode> trainings, ExperienceRange experienceRange, Set<String> sectors)` | `isEmpty()` = every field null/empty; keywords ≤ 200 chars, non-blank after trim if present; skills and sectors must be taxonomy / reference codes (US-20 AC3); `trainings` validated as codes but **not applied** (no job data, G-XQ-28) |
| `PostedWithin` | `enum { LAST_24_HOURS, LAST_7_DAYS, LAST_30_DAYS }` | G.4 (BC12-Q10) |
| `SortOrder` | `enum { RELEVANCE_OR_MATCH, DATE_POSTED, DEADLINE }` | TD §9.3 |
| `PageRequest` | `record PageRequest(int page, int size)` | `size` 1..50 |
| `Viewer` | `sealed interface Viewer permits GuestViewer, SeekerViewer, OtherUserViewer`; `GuestViewer(UUID guestSessionId /*nullable*/)`, `SeekerViewer(JobSeekerId id)`, `OtherUserViewer(UserAccountId id)` | built from the kernel `Actor` (§7 `ViewerResolver`); only `SeekerViewer` gets match % |
| `ExpandedQuery` | `record ExpandedQuery(List<QueryTerm> terms, Set<SkillCode> relatedSkills, Set<OccupationCode> relatedOccupations)`; `record QueryTerm(String text, Language language, TermOrigin origin, double weight)`; `enum TermOrigin { EXACT, SYNONYM, TRANSLATION }` | mapped from BC-09 `ExpandedQueryView`; fallback = one EXACT term with weight 1.0 |
| `SearchSuggestion` | `record SearchSuggestion(SuggestionType type, String value)`; `enum SuggestionType { SIMILAR_TERM, REMOVE_FILTER }` | US-19 AC3 |

### §5.6 State

No status state machines in this module (listing status mirrors BC-07). `SeekerAlertState` is a two-value flag guarded by event time.

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC12-01 | Only listings with `searchable = true` (posting ACTIVE + PUBLIC) are returned by search, homepage and job detail; guests never see paused, expired, archived, suspended or non-public jobs. | `JobSearchService`, `JobDetailQuery` (filter on every query) | US-01 AC1, AC3; US-41 AC3; TD §9.1 |
| INV-BC12-02 | A listing never moves backwards: a JP event older than `lastEventAt` for the same posting is ignored; status-hiding events (#25–#28) apply immediately. A badge event older than `badgeEventAt` is ignored. | `JobListingProjector` | TD §2 rule 6, US-57 AC3 |
| INV-BC12-03 | Interested List has no duplicate job; saving an already saved job removes it (toggle). | `InterestedList` | US-23 AC1, TD §9.2 |
| INV-BC12-04 | Only searchable jobs can be **added** to the Interested List; removal is always allowed. | application (`ToggleSavedJobHandler`) | US-23 AC1 |
| INV-BC12-05 | Saved jobs whose listing is no longer searchable stay in the list and are marked (`available=false`, `status`). | `GetInterestedListQuery` | US-23 AC2, TD §9.2 |
| INV-BC12-06 | Saved search name is unique per owner; criteria not empty; only the owner can read, edit or delete it. | `SavedSearch` + DB unique key | US-24 AC1, AC4; TD §9.2 |
| INV-BC12-07 | Skill and sector filter values must be valid taxonomy / reference codes. | `SearchCriteriaValidator` (TaxonomyReader) | US-20 AC3 |
| INV-BC12-08 | Exact keyword matches outrank purely semantic matches at equal relevance: query boosts use BC-09 term weights (EXACT 1.0, SYNONYM/TRANSLATION 0.7). | `JobSearchQueryBuilder` | US-21 AC3, TD §9.4, G-XQ-31 |
| INV-BC12-09 | Match percentage and "Recommended for you" are shown only to logged-in job seekers; guests and other roles get relevance-only ranking. Match percentages below the recommendation threshold are displayed as returned (display only); "Recommended for you" contains only BC-11's threshold-filtered `recommendedJobs`. | `JobSearchService` | US-22 AC2–3, TD §9.4, G-XQ-31 |
| INV-BC12-10 | `SavedSearchMatched` is emitted at most once per (savedSearchId, jobPostingId), only for alerts enabled and not suspended, and only for searchable jobs. | `SavedSearchMatcher` + `saved_search_match` table | US-24 AC3, Q-GAP-04 (JobPublished reused) |
| INV-BC12-11 | Search never fails because BC-11 or BC-09 is slow or down: after 800 ms (BC-11) / 500 ms (BC-09) results are returned without match % / without expansion. | `JobSearchService` (timeouts, fallback) | US-19 AC1 (NFR-02), G-XQ-31 |
| INV-BC12-12 | On `AccountDeletionRequested` the seeker's Interested List, saved searches, saved-search matches, percolator documents and alert state are deleted before `SeekerDataPurged(JobSeekerId, PurgeContext.JD, purgedAt)` is published. | `PurgeSeekerDataHandler` | TD §16.1, NFR-33, NFR-37 |
| INV-BC12-15 | **Purge guard.** The purge transaction inserts `purged_seeker(job_seeker_id, purged_at)` (ID only). Afterwards seeker-keyed handlers (#7, #9, #48) are `Success` no-ops for that seeker, `ToggleSavedJob` / `SaveSearch` / `UpdateSavedSearch` by that seeker return `JOB_DISCOVERY_NOT_FOUND`, and `MatchSavedSearches` emits no `SavedSearchMatched` for that owner. An unknown or already purged seeker on #8 → `Success` + one ack (Saga R-SAGA-2). | `PurgedSeekerGuard` in subscribers and command handlers | NFR-37, US-16 AC3, Saga Catalog §2.5 |
| INV-BC12-13 | Events carry IDs only; `JobSearched` carries criteria but no personal data. | event mappers | NFR-39 |
| INV-BC12-14 | While a seeker's alerts are suspended (#9), no `SavedSearchMatched` is emitted for that seeker; after #48 alerts resume for new publications only (no back-fill of jobs published while suspended). | `SeekerAlertState`, `SavedSearchMatcher` | Event Map #9, #48, G-EV-01 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `JobSearchService` | Application/domain service (query) | `Result<JobSearchResult> search(SearchCriteria c, SortOrder sort, PageRequest p, Viewer viewer, Language uiLanguage)` | 1) validate criteria; 2) if keywords → `QueryUnderstandingPort.expand` (500 ms, fallback = EXACT term only); 3) `JobSearchQueryBuilder` → OpenSearch; 4) if `SeekerViewer` and sort `RELEVANCE_OR_MATCH`: fetch top 200 hits by relevance, call `MatchingQueryPort.matchPercentages` for those IDs (800 ms), order by match % desc, then relevance; hits without a % follow, by relevance; then page; for other sorts call `matchPercentages` only for the page IDs; plus `recommendedJobs(limit 5)`; 5) suggestions if 0 hits; 6) emit `JobSearched` after the response is computed (never blocks). |
| `JobSearchQueryBuilder` | Domain service | `SearchRequest build(SearchCriteria c, ExpandedQuery q, SortOrder sort, PageRequest p)` | `bool` query: `filter searchable=true` + one filter per criterion (AND); `should`: for each `QueryTerm` a multi-match on `title^3, summary` with `boost = term.weight` (EXACT 1.0, SYNONYM/TRANSLATION 0.7), plus `skillCodes`/`occupationCode` terms for related codes with boost 0.7 (INV-BC12-08). `trainings` adds no clause (G-XQ-28). |
| `NoResultSuggester` | Domain service | `List<SearchSuggestion> suggest(SearchCriteria c, ExpandedQuery q)` | `SIMILAR_TERM` from non-EXACT expansion terms; `REMOVE_FILTER` for each active filter. |
| `SearchCriteriaValidator` | Specification | `Result<Void> validate(SearchCriteria c)` | INV-BC12-07; ranges valid; keywords non-blank and ≤ 200 (BC-09 rejects invalid input, so JD validates first). |
| `ViewerResolver` | Application service | `Viewer resolve(Actor actor, String guestSessionHeader)` | `actor.type() == GUEST` → `GuestViewer(parsed UUID or null if missing/malformed)`; role `JOB_SEEKER` → `SeekerViewer(new JobSeekerId(actor.userAccountId().value()))` (G-XQ-12); any other user → `OtherUserViewer(actor.userAccountId())`. |
| `SavedSearchMatcher` | Domain service | `List<SavedSearchId> findMatching(JobListingDocument job)` | Percolates the listing against stored saved-search queries with `alertEnabled = true` and `alertsSuspended = false` (OpenSearch percolator index `saved_search_queries`). Keywords are matched literally (no semantic expansion at alert time). |
| `JobListingProjector` | Application service | `void upsertFromPosting(JobPostingId id, Instant eventAt)`, `void markStatus(JobPostingId id, String status, Instant eventAt)`, `void updateDeadline(JobPostingId id, LocalDate d, Instant eventAt)`, `void refreshEmployer(EmployerId id)`, `void setBadge(EmployerId id, boolean badge, Instant eventAt)` | INV-BC12-02; idempotent upserts (Q-GAP-04). `upsertFromPosting` reads BC-07 and BC-05 (badge from the reader is the current truth). |
| `SeoDataFactory` | Domain service | `SeoData of(JobListingDocument d, Language lang)`; `record SeoData(String title, String description, String canonicalPath)` | Title `"{title} – {companyName}"`, description = first 160 chars of summary, path `/jobs/{jobPostingId}` (US-01 AC5). |
| `Clock` | injected | `java.time.Clock` | UTC |

---

## §8 Events

Envelope TD §2.1. `aggregateType`: `InterestedList`, `SavedSearch`, or `JobSearch` / `JobView` for query-side events; `JobSeeker` for #46 (BC-04 record). Versioning: **additive-only** (Q-PROC-01); all events `version = 1`. Payload records in `org.jobsite.jobdiscovery.contracts.events` (XR-22), typed IDs (XR-23).

### §8.1 Published

| Event | # | Trigger | Payload record (Java types) | Partition key (`aggregateId`) |
|---|---|---|---|---|
| `JobSearched` | 29 | `SearchJobs` | `JobSearched(JobSeekerId searcherId /*nullable; set only for SeekerViewer*/, UUID guestSessionId /*nullable*/, SearchCriteriaPayload criteria, int resultCount)` | `searcherId`, else `guestSessionId`, else `"anonymous"` |
| `JobViewed` | 30 | `GetJobDetail` | `JobViewed(JobSeekerId viewerId /*nullable; SeekerViewer only*/, UUID guestSessionId /*nullable*/, JobPostingId jobPostingId)` | `viewerId`, else `guestSessionId`, else `jobPostingId` |
| `JobSaved` | 31 | `ToggleSavedJob` (ADDED only) | `JobSaved(JobSeekerId jobSeekerId, JobPostingId jobPostingId)` | `jobSeekerId` |
| `SearchSaved` | 32 | `SaveSearch` | `SearchSaved(JobSeekerId jobSeekerId, UUID savedSearchId)` | `jobSeekerId` |
| `SavedSearchMatched` | 33 | reaction to #22 via `SavedSearchMatcher` | `SavedSearchMatched(JobSeekerId jobSeekerId, UUID savedSearchId, JobPostingId jobPostingId, String delivery /*IMMEDIATE, DIGEST*/)` — `delivery` is a version 1 field (G-XQ-08) | `jobSeekerId` |
| `SeekerDataPurged` | 46 | reaction to #8 | **BC-04 record** `org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context /* = PurgeContext.JD */, Instant purgedAt)`; JD defines no copy (G-XQ-01) | `jobSeekerId` |

`SearchCriteriaPayload` mirrors `SearchCriteria` with codes as `String`s and **no kernel value objects** (CX-08), so a consumer's deserialisation never re-runs domain validation:

```java
// org.jobsite.jobdiscovery.contracts.events (local; does not reuse BC-04's payload records)
public record SearchCriteriaPayload(String keywords, List<CriteriaLocationPayload> locations,
    BigDecimal salaryMin, BigDecimal salaryMax, String salaryCurrency /* null = not given; never defaulted */,
    List<String> contractTypes, String postedWithin, LocalDate deadlineBefore, List<String> skills,
    String educationLevel, List<String> trainings, Integer experienceMinYears, Integer experienceMaxYears,
    List<String> sectors) {}
public record CriteriaLocationPayload(String governorate, String locality /* nullable */) {}
```

`keywords` is user-typed free text (allowed by R18; BC-10 stores only the normalised form under its retention). `JobSearched` / `JobViewed` are low-criticality (Event Map §5): written to the outbox in their own short transaction after the response is computed; a failure is logged, not surfaced. JD always emits them; BC-10 decides from consent whether a behavior signal is derived (G-XQ-32). Logged-in non-seekers (employers, staff) are emitted with `searcherId = null` and the guest header if sent. Removing a job from the Interested List publishes nothing (no event in the Event Map).

### §8.2 Consumed

| Event | # | Publisher | Reaction | Idempotency key |
|---|---|---|---|---|
| `JobPublished` | 22 | BC-07 | `upsertFromPosting` (read via `JobPostingReader` + `EmployerPublicProfileReader`), then `MatchSavedSearches` if searchable | `eventId` (inbox) + `saved_search_match` PK |
| `JobUpdated` | 23 | BC-07 | `upsertFromPosting` | `eventId`; `lastEventAt` guard |
| `JobDeadlineExtended` | 24 | BC-07 | `updateDeadline(newDeadline)` (immediately visible, US-39 AC2) | `eventId` |
| `JobPaused` | 25 | BC-07 | `markStatus(PAUSED)` → not searchable | `eventId` |
| `JobExpired` | 26 | BC-07 | `markStatus(EXPIRED)` | `eventId` |
| `JobArchived` | 27 | BC-07 | `markStatus(ARCHIVED)` | `eventId` |
| `JobSuspended` | 28 | BC-07 | `markStatus(SUSPENDED)` immediately (US-57 AC3) | `eventId` |
| `EmployerVerified` | 21a | BC-05 | `setBadge(employerId, true, occurredAt)` on all listings of the employer (update-by-query) | `eventId`; `badgeEventAt` guard |
| `EmployerVerificationRevoked` | 50 | BC-05 | `setBadge(employerId, false, occurredAt)` on all listings of the employer (US-32 AC3, G-EV-03). Payload `(EmployerId employerId, String reason, Instant revokedAt)`; `reason` is not stored. | `eventId`; `badgeEventAt` guard |
| `EmployerProfileUpdated` | 21c | BC-05 | `refreshEmployer(employerId)` (name, logo, sector, badge via reader) | `eventId` |
| `AccountDeletionRequested` | 8 | BC-04 | `PurgeSeekerData(jobSeekerId)` (deletes and writes the `purged_seeker` tombstone) → `SeekerDataPurged(JD)`; unknown or already purged seeker → `Success` + ack for every new `eventId` (Saga R-SAGA-2) | `eventId`; purge is idempotent |
| `JobSeekerDeactivated` | 9 | BC-04 | `SuspendAlertsForSeeker(jobSeekerId, occurredAt)` (Event Map: "suspend the seeker's saved-search alerts") | `eventId`; `SeekerAlertState.changedAt` guard |
| `JobSeekerReactivated` | 48 | BC-04 | `ResumeAlertsForSeeker(jobSeekerId, occurredAt)` (G-EV-01). Payload `(JobSeekerId jobSeekerId, boolean byAdmin, Instant reactivatedAt)`. | `eventId`; `SeekerAlertState.changedAt` guard |
| `ProfileVisibilityChanged` | 7 | BC-04 | no-op (JD holds no seeker profile, Event Map #7, G-XQ-07); handler records the inbox row only | `eventId` |
| `TaxonomyUpdated` | 36 | BC-02 | refresh cached filter values/labels (`FilterValueCache.evict`). Payload `TaxonomyUpdated(TaxonomyVersion, List<TaxonomyChange>)`; any change evicts the cache. | `eventId` |

Not consumed: #49 (no listing effect), #51 (postings return via #22 when resumed, G-EV-04), #21d (JP pauses postings → #25).

**Purge guard (INV-BC12-15).** #7, #9 and #48 first check `purged_seeker`; a tombstoned seeker → `Success`, no change. `MatchSavedSearches` (on #22) skips saved searches whose owner is tombstoned.

---

## §9 Integration

### §9.1 Events consumed → handler

| Event | Handler (`org.jobsite.jobdiscovery.application.subscriber`) | Calls |
|---|---|---|
| #22 | `JobPublishedSubscriber` | `JobListingProjector.upsertFromPosting`, `MatchSavedSearchesHandler` |
| #23 | `JobUpdatedSubscriber` | `JobListingProjector.upsertFromPosting` |
| #24 | `JobDeadlineExtendedSubscriber` | `JobListingProjector.updateDeadline` |
| #25–#28 | `JobStatusChangedSubscriber` (one class, four listeners) | `JobListingProjector.markStatus` |
| #21a | `EmployerVerifiedSubscriber` | `JobListingProjector.setBadge(true)` |
| #50 | `EmployerVerificationRevokedSubscriber` | `JobListingProjector.setBadge(false)` |
| #21c | `EmployerProfileUpdatedSubscriber` | `JobListingProjector.refreshEmployer` |
| #8 | `AccountDeletionRequestedSubscriber` | `PurgeSeekerDataHandler` |
| #9 | `JobSeekerDeactivatedSubscriber` | `SuspendAlertsForSeekerHandler` |
| #48 | `JobSeekerReactivatedSubscriber` | `ResumeAlertsForSeekerHandler` |
| #7 | `ProfileVisibilityChangedSubscriber` | – (inbox row only) |
| #36 | `TaxonomyUpdatedSubscriber` | `FilterValueCache.evict` |

All handlers record the `eventId` in `job_discovery.inbox`. OpenSearch writes are idempotent upserts keyed by `jobPostingId`, so a retry after a partial failure is safe. Cross-module reads inside a handler join the transaction read-only (Foundations K-47).

### §9.2 APIs called (ports owned by this module, `domain.port`)

| Port | Provider (contracts interface) | Methods | Notes |
|---|---|---|---|
| `MatchingQueryPort` | BC-11 `org.jobsite.matching.contracts.api.RankedResultsReader` | port: `Result<Map<JobPostingId, Integer>> matchPercentages(JobSeekerId seeker, Collection<JobPostingId> jobs /* ≤ 200 */)`; `Result<List<RecommendedJob>> recommendedJobs(JobSeekerId seeker, int limit)`; `record RecommendedJob(JobPostingId jobPostingId, int matchPercentage)`. Adapter maps from provider `Map<JobPostingId,Integer> matchPercentages(...)` and `List<RecommendedJobView> recommendedJobs(...)`. | Sync (Event Map §6, FR-63). The adapter enforces 800 ms (bounded executor); timeout/exception → `Failure(JOB_DISCOVERY_MATCHING_UNAVAILABLE)` and the service degrades (no match %, empty "Recommended"). `matchPercentages` **includes below-threshold scores** (display only); `recommendedJobs` is threshold-filtered; both empty for deactivated/deleted seekers (XR-21, G-XQ-31). |
| `QueryUnderstandingPort` | BC-09 `org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding` | port: `Result<ExpandedQuery> expand(String query, Language language)`; adapter calls `ExpandedQueryView expand(String, Language)` and maps `QueryTermView(text, language, origin, weight)` → `QueryTerm`, `skillCodes`/`occupationCodes` → codes | Sync (TD §4.3, §9.4). 500 ms; timeout/exception → `Failure(JOB_DISCOVERY_EXPANSION_UNAVAILABLE)`, fallback = EXACT term only. |
| `JobPostingReaderPort` | BC-07 `org.jobsite.jobposting.contracts.api.JobPostingReader` | `Optional<JobPostingView> findById(JobPostingId)`; `Optional<String> findSchemaOrgJsonLd(JobPostingId)`; `JobPostingView` IDs are typed (`JobPostingId`, `EmployerId`, `PartnerId`, CX-06) | Called from subscribers only (Event Map §6). |
| `EmployerPublicProfilePort` | BC-05 `org.jobsite.employer.contracts.api.EmployerPublicProfileReader` | port: `Optional<EmployerListingInfo> findById(EmployerId)`; `record EmployerListingInfo(EmployerId employerId, String companyName, DocumentId logoDocumentId /*nullable*/, String industryCode, boolean hasVerifiedBadge)`. Adapter calls provider `findPublicProfile(...)` and maps `name` → `companyName`, `verifiedBadge` → `hasVerifiedBadge` (XR-50). | Called from subscribers only. |
| `TaxonomyPort` | BC-02 `org.jobsite.taxonomy.contracts.api.TaxonomyReader` | port: `boolean isActive(SkillCode)`; `boolean isValidReferenceCode(ReferenceKind kind, String code)`; `int rankOf(EducationLevel)`; `List<FilterValue> filterValues(ReferenceKind kind, Language lang)`. Adapter maps to `findSkills`, `findTrainingProgram`, `referenceList(ReferenceListKey.INDUSTRY / GOVERNORATE / EDUCATION_LEVEL …)` (XR-47). | US-20 AC3; cached, evicted on #36. |
| `FeaturedJobsPort` | BC-06 `org.jobsite.content.contracts.api.ContentQueries` | `List<JobPostingId> featuredJobPostingIds()` (kernel `sharedkernel.JobPostingId`, same as the provider; no unwrapping, CX-12; XR-18) | Homepage; JD hydrates from the index and drops non-searchable jobs. |
| `LogoUrlPort` | BC-03 `org.jobsite.documentlanguage.contracts.api.DocumentStore` | port `Optional<URI> publicUrl(DocumentId id)`; adapter calls `Result<URI> publicUrl(DocumentId)` (COMPANY_LOGO / COMPANY_IMAGE only, XR-18) | Called at index time; failure → `logoUrl = null` (listing still indexed). |

Caller identity: kernel `CurrentUser.actor()` → `ViewerResolver` (§7); guests allowed. No BC-01 port (XR-03).

### §9.3 Public API exposed (`org.jobsite.jobdiscovery.contracts.api`)

None in Phase 1. The draft's `JobListingReader` had no consumer and is dropped (XR-44). `contracts` contains only `contracts.events`.

---

## §10 Commands and queries

Role checks use the kernel `Actor`; `JobSeekerId` is derived as in `ViewerResolver`. Unauthenticated calls to protected endpoints → 401 `COMMON_UNAUTHENTICATED`.

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| Query `SearchJobs` | `SearchJobsQuery(SearchCriteria criteria, SortOrder sort, PageRequest page, Viewer viewer, Language uiLanguage)` | `Result<JobSearchResult>`; `JobSearchResult(List<JobListingCard> items, long total, List<JobListingCard> recommendedForYou, List<SearchSuggestion> suggestions, boolean matchDegraded, boolean expansionDegraded)` | `JOB_DISCOVERY_INVALID_CRITERIA`, `JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE`, `JOB_DISCOVERY_SEARCH_UNAVAILABLE` | `JobSearched` | GUEST, all roles |
| Query `GetJobDetail` | `GetJobDetailQuery(JobPostingId id, Viewer viewer, Language uiLanguage)` | `Result<JobDetail>`; `JobDetail(JobListingCard card, String summary, … all listing fields, SeoData seo, String schemaOrgJsonLd, Integer matchPercentage)` | `JOB_DISCOVERY_JOB_NOT_FOUND` (also for non-searchable) | `JobViewed` | GUEST, all roles |
| Query `GetHomepageJobs` | `GetHomepageJobsQuery(Viewer viewer, int latestLimit /*default 10*/)` | `Result<HomepageJobs>`; `HomepageJobs(List<JobListingCard> latest, List<JobListingCard> featured)` | – | – | GUEST, all roles |
| Query `GetFilterValues` | `GetFilterValuesQuery(Language lang)` | `Result<FilterValues>` (governorates, sectors, skills, education levels, contract types; `trainings` empty in Phase 1, G-XQ-28) | – | – | GUEST, all roles |
| `ToggleSavedJob` | `ToggleSavedJobCommand(JobSeekerId seeker, JobPostingId job)` | `Result<ToggleResult>` | `JOB_DISCOVERY_NOT_FOUND` (seeker purged, INV-15), `JOB_DISCOVERY_JOB_NOT_AVAILABLE` (add only), `JOB_DISCOVERY_CONCURRENT_MODIFICATION` | `JobSaved` (ADDED) | JOB_SEEKER |
| Query `GetInterestedList` | `GetInterestedListQuery(JobSeekerId seeker)` | `Result<List<InterestedJobView>>`; `InterestedJobView(UUID jobPostingId, String title, String companyName, String status, boolean available, boolean expired, LocalDate deadline, Instant savedAt)` | – | – | JOB_SEEKER |
| `SaveSearch` | `SaveSearchCommand(JobSeekerId owner, String name, SearchCriteria criteria, boolean alertEnabled, AlertDelivery delivery)` | `Result<SavedSearchId>` | `JOB_DISCOVERY_NOT_FOUND` (seeker purged, INV-15), `JOB_DISCOVERY_EMPTY_CRITERIA`, `JOB_DISCOVERY_INVALID_CRITERIA`, `JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE`, `JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN` | `SearchSaved` | JOB_SEEKER |
| `UpdateSavedSearch` | `UpdateSavedSearchCommand(JobSeekerId owner, SavedSearchId id, String name, SearchCriteria criteria, boolean alertEnabled, AlertDelivery delivery, long expectedVersion)` | `Result<Void>` | `JOB_DISCOVERY_NOT_FOUND` (seeker purged, INV-15), `JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND`, `JOB_DISCOVERY_NOT_OWNER`, `…EMPTY_CRITERIA`, `…NAME_TAKEN`, `…CONCURRENT_MODIFICATION` | – | JOB_SEEKER |
| `DeleteSavedSearch` | `DeleteSavedSearchCommand(JobSeekerId owner, SavedSearchId id)` | `Result<Void>` | `…SAVED_SEARCH_NOT_FOUND`, `…NOT_OWNER` | – | JOB_SEEKER |
| Query `ListSavedSearches` | `ListSavedSearchesQuery(JobSeekerId owner)` | `Result<List<SavedSearchView>>` (incl. `alertsSuspended`) | – | – | JOB_SEEKER |
| `MatchSavedSearches` (internal) | `MatchSavedSearchesCommand(JobPostingId job)` | `Result<Integer>` (alerts emitted) | – | `SavedSearchMatched` × n | system |
| `PurgeSeekerData` (internal) | `PurgeSeekerDataCommand(JobSeekerId seeker)` | `Result<Void>` (also inserts `purged_seeker`, on conflict do nothing) | – (never a business `Failure`, R-SAGA-2) | `SeekerDataPurged(JD)` (published by the #8 subscriber, R10) | system |
| `SuspendAlertsForSeeker` (internal) | `SuspendAlertsForSeekerCommand(JobSeekerId seeker, Instant eventAt)` | `Result<Integer>` (saved searches updated) | – | – | system |
| `ResumeAlertsForSeeker` (internal) | `ResumeAlertsForSeekerCommand(JobSeekerId seeker, Instant eventAt)` | `Result<Integer>` (saved searches updated) | – | – | system |

`JobListingCard(UUID jobPostingId, String title, String companyName, URI logoUrl, boolean hasVerifiedBadge, String governorate, String locality, String workArrangement, String contractType, BigDecimal salaryMin, BigDecimal salaryMax, String salaryCurrency, LocalDate deadline, Instant publishedAt, String postingSourceType, String sourceName, URI backlinkUrl, Integer matchPercentage /*null for guests and non-seekers; may be below threshold*/, boolean saved /*seekers only*/)`.

---

## §11 Persistence

### §11.1 PostgreSQL schema `job_discovery` (no cross-schema FKs)

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `interested_list` | `job_seeker_id uuid`, `created_at timestamptz not null`, `version bigint not null` | `job_seeker_id` | – |
| `saved_job` | `job_seeker_id uuid not null` (FK → `interested_list` on delete cascade), `job_posting_id uuid not null`, `saved_at timestamptz not null` | `(job_seeker_id, job_posting_id)` | `ix_saved_job_posting (job_posting_id)` |
| `saved_search` | `id uuid`, `owner_id uuid not null`, `name varchar(100) not null`, `name_normalized varchar(100) not null`, `criteria jsonb not null`, `alert_enabled boolean not null`, `alert_delivery varchar(16) not null`, `alerts_suspended boolean not null default false`, `created_at timestamptz not null`, `updated_at timestamptz not null`, `version bigint not null` | `id` | `uq_saved_search_owner_name (owner_id, name_normalized)`; `ix_saved_search_owner (owner_id)` |
| `saved_search_match` | `saved_search_id uuid not null` (FK → `saved_search` on delete cascade), `job_posting_id uuid not null`, `job_seeker_id uuid not null`, `matched_at timestamptz not null` | `(saved_search_id, job_posting_id)` | `ix_ssm_seeker (job_seeker_id)` |
| `seeker_alert_state` | `job_seeker_id uuid`, `suspended boolean not null`, `changed_at timestamptz not null` | `job_seeker_id` | – |
| `purged_seeker` (SAGA-AD-7) | `job_seeker_id uuid`, `purged_at timestamptz not null` | `job_seeker_id` | – (ID only; purge guard, INV-15) |
| `outbox` | as 00-Shared-Foundations §6 | `id` | `ix_outbox_unpublished` |
| `inbox` | `event_id uuid, event_type, received_at, processed_at` | `event_id` | – |

**Flyway** `V1__job_discovery_init.sql`: schema → `interested_list` → `saved_job` → `saved_search` → `saved_search_match` → `seeker_alert_state` → `outbox` → `inbox` → indexes. `V2__purged_seeker.sql` (SAGA-AD-7).

### §11.2 OpenSearch

| Index (alias → physical) | Purpose | Mapping notes | Lifecycle |
|---|---|---|---|
| `job_listings` → `job_listings_v1` | `JobListing` read model | fields in §5.1; `title`/`summary` with `arabic` and `english` analyzers; `searchable` boolean filter | created by `OpenSearchIndexInitializer` at startup (versioned mapping JSON in `infrastructure/search/`); full rebuild = re-read via `JobPostingReader` into `_v2`, then swap alias |
| `saved_search_queries` → `saved_search_queries_v1` | percolator for `SavedSearchMatcher` | `query` (percolator), `savedSearchId`, `ownerId`, `alertEnabled`, `alertsSuspended`, plus the listing field mappings | written after commit of `SaveSearch`/`UpdateSavedSearch`/`DeleteSavedSearch`/`Suspend…`/`Resume…` (retry on failure; source of truth is PostgreSQL) |

**Repositories:** `InterestedListRepository`, `SavedSearchRepository`, `SeekerAlertStateRepository` (PostgreSQL, write outbox in same tx); `JobListingIndex` (OpenSearch adapter: `upsert`, `markStatus`, `updateByEmployer`, `search`, `findByIds`); `SavedSearchQueryIndex` (percolator adapter).

---

## §12 REST endpoints

Guests send `X-Guest-Session-Id: <uuid>` (front-end generated random UUID, stored in a first-party cookie; no personal data, G-XQ-32). A missing or malformed header does not fail the request; events then carry `guestSessionId = null`. Protected endpoints return **401** `COMMON_UNAUTHENTICATED` for guests (security filter) so the front-end shows the register/login prompt (US-02 AC1).

| Method | Path | Role | Request | Response | Success | Errors |
|---|---|---|---|---|---|---|
| GET | `/api/v1/job-listings` | GUEST, any | query: `keywords, governorates[], sectors[], salaryMin, salaryMax, contractTypes[], postedWithin, deadlineBefore, skills[], educationLevel, trainings[], experienceMin, experienceMax, sort, page, size, lang` | `JobSearchResponse(items[JobListingCardResponse], total, page, size, recommendedForYou[], suggestions[], activeFilters{}, matchDegraded, expansionDegraded)` | 200 | 400 `JOB_DISCOVERY_INVALID_CRITERIA` / `…UNKNOWN_TAXONOMY_CODE`; 503 `JOB_DISCOVERY_SEARCH_UNAVAILABLE` |
| GET | `/api/v1/job-listings/{jobPostingId}` | GUEST, any | query `lang` | `JobDetailResponse` (card + full fields + `seo{title, description, canonicalPath}` + `schemaOrgJsonLd` + `sourceName`, `backlinkUrl`) | 200 | 404 `JOB_DISCOVERY_JOB_NOT_FOUND` |
| GET | `/api/v1/homepage-jobs` | GUEST, any | query `lang` | `HomepageJobsResponse(latest[], featured[])` (`Cache-Control: public, max-age=60`) | 200 | – |
| GET | `/api/v1/job-filter-values` | GUEST, any | query `lang` | `FilterValuesResponse` | 200 | – |
| GET | `/api/v1/interested-list` | JOB_SEEKER | – | `List<InterestedJobResponse>` | 200 | 401 |
| POST | `/api/v1/interested-list/jobs/{jobPostingId}/toggle` | JOB_SEEKER | – | `ToggleSavedJobResponse(saved: boolean)` | 200 | 401; 409 `JOB_DISCOVERY_JOB_NOT_AVAILABLE` / `…CONCURRENT_MODIFICATION` |
| GET | `/api/v1/saved-searches` | JOB_SEEKER | – | `List<SavedSearchResponse>` | 200 | 401 |
| POST | `/api/v1/saved-searches` | JOB_SEEKER | `SavedSearchRequest(name, criteria{…same as query params…}, alertEnabled, alertDelivery)` | `SavedSearchResponse` | 201 | 400 `…EMPTY_CRITERIA` / `…INVALID_CRITERIA` / `…UNKNOWN_TAXONOMY_CODE`; 401; 409 `…SAVED_SEARCH_NAME_TAKEN` |
| PUT | `/api/v1/saved-searches/{id}` | JOB_SEEKER (owner) | `SavedSearchRequest` + `If-Match` | `SavedSearchResponse` | 200 | 400; 401; 403 `JOB_DISCOVERY_NOT_OWNER`; 404 `…SAVED_SEARCH_NOT_FOUND`; 409 `…NAME_TAKEN` / `…CONCURRENT_MODIFICATION` |
| DELETE | `/api/v1/saved-searches/{id}` | JOB_SEEKER (owner) | – | – | 204 | 401; 403; 404 |

---

## §13 Test cases

### §13.1 Unit

| ID | Given | When | Then |
|---|---|---|---|
| T-BC12-U01 | empty Interested List | `toggle(J)` | ADDED, contains J, `JobSaved(seeker, J)` recorded |
| T-BC12-U02 | list containing J | `toggle(J)` | REMOVED, J absent, no event |
| T-BC12-U03 | list containing J | `toggle(J)` ×3 | ends saved, exactly one entry |
| T-BC12-U04 | `SearchCriteria` with all fields empty | `isEmpty` / `SavedSearch.create` | true / `JOB_DISCOVERY_EMPTY_CRITERIA` |
| T-BC12-U05 | valid criteria, name "Accounting Ramallah" | `SavedSearch.create` | created, `SearchSaved` recorded |
| T-BC12-U06 | saved search of owner A | `assertOwner(B)` | `JOB_DISCOVERY_NOT_OWNER` |
| T-BC12-U07 | `SavedSearchName("  ")`, 101 chars | construct | invalid |
| T-BC12-U08 | expanded query terms EXACT "accountant" 1.0, SYNONYM "bookkeeper" 0.7, TRANSLATION "محاسب" 0.7 | `JobSearchQueryBuilder.build` | one `should` clause per term with `boost` 1.0 / 0.7 / 0.7; `filter searchable=true` always present (G-XQ-31) |
| T-BC12-U09 | criteria with salary, contractTypes, governorates, postedWithin=LAST_7_DAYS, skills, educationLevel, experience, sectors, trainings | `build` | one filter clause per field except `trainings` (no clause), combined with AND |
| T-BC12-U10 | 0 hits, filters governorate + contractType, expansion has "bookkeeper" | `NoResultSuggester.suggest` | SIMILAR_TERM "bookkeeper", REMOVE_FILTER governorate, REMOVE_FILTER contractType |
| T-BC12-U11 | listing with `lastEventAt` T2 | apply JP event at T1 < T2 | ignored (INV-BC12-02) |
| T-BC12-U12 | ACTIVE + PRIVATE posting view | projector mapping | `searchable=false` |
| T-BC12-U13 | `SeoDataFactory` with title "Accountant", company "ACME", long summary | `of` | title "Accountant – ACME", description ≤ 160 chars, path `/jobs/{id}` |
| T-BC12-U14 | `SortOrder` DEADLINE / DATE_POSTED | `build` | sort `deadline asc` / `publishedAt desc` |
| T-BC12-U15 | kernel `Actor.guest()` + header valid / malformed; Actor JOB_SEEKER U; Actor EMPLOYER_OWNER E | `ViewerResolver.resolve` | `GuestViewer(uuid)` / `GuestViewer(null)`; `SeekerViewer(JobSeekerId(U.value))`; `OtherUserViewer(E)` |
| T-BC12-U16 | `SeekerAlertState` suspended at T2 | `apply(false, T1 < T2)` / `apply(false, T3 > T2)` | ignored, returns false / state false, returns true |
| T-BC12-U17 | ranking: 5 relevance hits [A,B,C,D,E], match % {C:90, A:45, E:70} | `JobSearchService` ordering for `RELEVANCE_OR_MATCH` | order C, E, A, B, D (match desc, then hits without % by relevance) |

### §13.2 Application (port doubles: in-memory `JobListingIndex`, stub Matching/QueryUnderstanding/Taxonomy)

| ID | Scenario | Expected |
|---|---|---|
| T-BC12-A01 | guest search, index has ACTIVE+PUBLIC, PAUSED, EXPIRED, SUSPENDED, ACTIVE+PRIVATE | only the ACTIVE+PUBLIC job returned; no match %; `MatchingQueryPort` not called |
| T-BC12-A02 | seeker search; matching stub returns {J1: 82, J2: 64}; recommended [J3] | items carry match %, `recommendedForYou=[J3]` |
| T-BC12-A03 | seeker search; matching stub sleeps 1 s | results within budget without match %, `recommendedForYou=[]`, `matchDegraded=true`, no error |
| T-BC12-A04 | keyword "bookkeeper"; QU stub expands to "accountant" (SYNONYM 0.7) | job titled "Accountant" included; a job titled "Bookkeeper" ranks above it at equal relevance |
| T-BC12-A05 | Arabic keyword "محاسب"; QU stub adds "accountant" (TRANSLATION 0.7) | English-titled job found (US-21 AC2) |
| T-BC12-A06 | QU stub fails / sleeps 1 s | search falls back to the literal keyword, still 200, `expansionDegraded=true` |
| T-BC12-A07 | criteria skill code unknown to taxonomy stub | `JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE` |
| T-BC12-A08 | any search | exactly one `JobSearched` written with criteria + resultCount (`guestSessionId` for guest, typed `searcherId` for seeker) |
| T-BC12-A09 | `GetJobDetail` partner job | `sourceName`, `backlinkUrl`, `schemaOrgJsonLd`, SEO data present; `JobViewed` written |
| T-BC12-A10 | `GetJobDetail` on EXPIRED job as guest | `JOB_DISCOVERY_JOB_NOT_FOUND` |
| T-BC12-A11 | `ToggleSavedJob` on non-searchable job not in list | `JOB_DISCOVERY_JOB_NOT_AVAILABLE`; on non-searchable job already in list → REMOVED |
| T-BC12-A12 | `GetInterestedList` with one ACTIVE and one EXPIRED saved job | both returned; expired marked `expired=true, available=false` |
| T-BC12-A13 | `SaveSearch` with a name already used by the same owner (different case) | `JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN`; another owner may use it |
| T-BC12-A14 | `JobPublishedSubscriber`: reader stub returns ACTIVE+PUBLIC job; two saved searches match (one alert on, one off) | listing upserted; one `SavedSearchMatched(…, delivery)` |
| T-BC12-A15 | same `JobPublished` content again (resume) with new eventId | listing upserted; no second `SavedSearchMatched` for the same pair |
| T-BC12-A16 | `JobSuspendedSubscriber` | listing `searchable=false` immediately; next search excludes it |
| T-BC12-A17 | `EmployerVerifiedSubscriber` / `EmployerProfileUpdatedSubscriber` with reader `verifiedBadge=false` | all listings of employer get badge true / false |
| T-BC12-A18 | `JobDeadlineExtendedSubscriber` | listing deadline updated |
| T-BC12-A19 | `PurgeSeekerDataHandler` for seeker with list + 2 saved searches + matches + alert state | all rows deleted, percolator docs deleted, one outbox row `SeekerDataPurged` (BC-04 record, `context=JD`, `aggregateType=JobSeeker`); second delivery → no new event (inbox) |
| T-BC12-A20 | `JobSeekerDeactivatedSubscriber` then `JobPublished` matching the seeker's saved search | no `SavedSearchMatched` |
| T-BC12-A21 | `GetHomepageJobs`: 15 searchable jobs, `FeaturedJobsPort` stub returns [J5, Jx(expired)] | `latest` = 10 newest by `publishedAt`; `featured=[J5]` |
| T-BC12-A22 | `EmployerVerificationRevokedSubscriber` (#50) for employer with 3 listings, badge true | all 3 listings `hasVerifiedBadge=false`; an older #21a delivered afterwards is ignored (`badgeEventAt`) (G-EV-03) |
| T-BC12-A23 | #9 then #48 for seeker S, then `JobPublished` matching S's saved search | `SavedSearchMatched` emitted; a job published between #9 and #48 produced none and is not back-filled (G-EV-01) |
| T-BC12-A24 | seeker deactivated (#9), then `SaveSearch` | saved search stored with `alertsSuspended=true`; after #48 → false |
| T-BC12-A25 | seeker search; matching stub returns {J1: 45} (threshold 60), `recommendedJobs` = [] | J1 card shows `matchPercentage=45`; `recommendedForYou=[]` (G-XQ-31) |
| T-BC12-A26 | `ProfileVisibilityChangedSubscriber` (#7) | inbox row written; no index, DB or outbox change |
| T-BC12-A27 | `upsertFromPosting` with `LogoUrlPort` stub failing | listing indexed with `logoUrl=null` |
| T-BC12-A28 | guest search without `X-Guest-Session-Id` | 200; `JobSearched(searcherId=null, guestSessionId=null)` with aggregateId `"anonymous"` |
| T-BC12-A29 | search with `trainings=[T1]` (valid code) and `GetFilterValues` | results identical to the same search without `trainings`; filter values have empty `trainings` (G-XQ-28) |
| T-BC12-A30 | search by a logged-in EMPLOYER_OWNER | no match %; `MatchingQueryPort` not called; `JobSearched.searcherId=null` |
| T-BC12-A31 | tombstone for S (purged) | `ToggleSavedJob(S, J)`; `SaveSearch(S, …)`; then #22 for a job that matched S's former saved search (percolator doc not yet removed) | `JOB_DISCOVERY_NOT_FOUND` twice, nothing stored, no `JobSaved`/`SearchSaved`; the #22 emits no `SavedSearchMatched` for S (INV-15; T-SAGA-AccountDeletion-22) |
| T-BC12-A32 | S already purged (tombstone) or never known | #8 for S with a **new** `eventId` (STALLED re-publish) | `Success`; exactly one `SeekerDataPurged(JD)`; no other change (R-SAGA-2; T-SAGA-AccountDeletion-15) |
| T-BC12-A33 | tombstone for S | late #9 and #48 for S | `Success`; no `seeker_alert_state` row re-created (INV-15) |
| T-BC12-A34 | `SearchJobs` with locations {Ramallah}, salary 1000–2000 ILS, experience 2–5 | `JobSearched.criteria` is the flat `SearchCriteriaPayload`: `locations=[{governorate:"PS-RBH", locality:null}]`, `salaryMin=1000`, `salaryMax=2000`, `salaryCurrency="ILS"`, `experienceMinYears=2`, `experienceMaxYears=5`; no kernel VO in the payload JSON shape (CX-08) |
| T-BC12-A35 | `FeaturedJobsPort` stub returns `List<JobPostingId>` [J5] | `GetHomepageJobs` | `featured=[J5]`; the adapter does no UUID unwrapping (CX-12) |

### §13.3 Integration (Testcontainers PostgreSQL + Flyway; Testcontainers OpenSearch)

| ID | Scenario | Expected |
|---|---|---|
| T-BC12-I01 | Flyway V1 | schema `job_discovery` with all tables (incl. `seeker_alert_state`), `outbox`, `inbox`; no cross-schema FK |
| T-BC12-I02 | `ToggleSavedJob` ADDED in one tx | `saved_job` row + `JobSaved` outbox row committed together; rollback → neither |
| T-BC12-I03 | duplicate `saved_search` name (normalized) for same owner | unique violation mapped to `…NAME_TAKEN` |
| T-BC12-I04 | same `JobPublished` eventId twice | one inbox row; listing written once; one `SavedSearchMatched` |
| T-BC12-I05 | OpenSearch index init + Arabic/English documents | Arabic query "محاسب" hits Arabic title; English "accountant" hits English title; `searchable=false` docs never returned |
| T-BC12-I06 | percolator: saved search (governorate=Ramallah, contractType=FULL_TIME), once with `alertsSuspended=true` | matching listing percolates it only when not suspended; non-matching does not |
| T-BC12-I07 | search latency on 10 000 docs (local container) | p95 < 2 s for keyword + 3 filters (NFR-02 smoke) |
| T-BC12-I08 | REST `POST /interested-list/jobs/{id}/toggle` without auth | 401 problem+json `COMMON_UNAUTHENTICATED` |
| T-BC12-I09 | REST `GET /job-listings` as guest with `X-Guest-Session-Id` | 200; `JobSearched` outbox row has guestSessionId |
| T-BC12-I10 | ArchUnit | no class named `SeekerDataPurged` in `org.jobsite.jobdiscovery..`; events in `contracts.events` with typed IDs; no `contracts.api` package; no dependency on `org.jobsite.identityaccess..` |
| T-BC12-I11 | `SuspendAlertsForSeeker` for a seeker with 3 saved searches | `seeker_alert_state` + 3 `saved_search` rows updated in one transaction; percolator docs updated after commit |
| T-BC12-I12 | purge via the #8 inbox row; then `ToggleSavedJob` for the same seeker | `purged_seeker` row committed in the purge transaction with the #46 outbox row; the toggle returns `JOB_DISCOVERY_NOT_FOUND` and writes nothing (INV-15) |

---

## §14 Acceptance

### §14.1 Worked slice: Toggle a job in the Interested List

1. `POST /api/v1/interested-list/jobs/{jobPostingId}/toggle` → `InterestedListController.toggle`; `CurrentUser.actor()` has role `JOB_SEEKER` (guest → 401 before the controller); `JobSeekerId S = new JobSeekerId(actor.userAccountId().value())`.
2. `ToggleSavedJobCommand(S, JobPostingId(id))` → `CommandBus.send` → `ToggleSavedJobHandler` (one transaction, K-41).
3. `InterestedListRepository.findById(S)` or `InterestedList.createFor(S)`.
4. If `!list.contains(id)`: `JobListingIndex.findById(id)` must be `searchable` (else `JOB_DISCOVERY_JOB_NOT_AVAILABLE`).
5. `list.toggle(id, clock.instant())` → `ADDED` and records `JobSaved(S, id)`; or `REMOVED` (no event).
6. `repository.save(list)` writes `saved_job` changes and the `outbox` row (`eventType=JobSaved`, `partition_key=S`) in the same transaction.
7. Response 200 `{ "saved": true }`. Relay publishes #31 → BC-10 logs a strong behavior signal (US-23 AC3).
Tests: T-BC12-U01–U03, A11, I02, I08.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC12-01 | `GET /job-listings` and `GET /job-listings/{id}` work without authentication and return active jobs. | US-01 AC1 |
| AC-BC12-02 | Filtering by location, sector or date posted returns only matching searchable jobs. | US-01 AC2 |
| AC-BC12-03 | Paused, expired, archived, suspended and non-public jobs never appear in search, homepage or detail for guests (detail → 404). | US-01 AC3, US-41 AC3 |
| AC-BC12-04 | Job detail returns all listing details; partner jobs include `sourceName` and `backlinkUrl`. | US-01 AC4, US-51 AC1–2 |
| AC-BC12-05 | Job detail returns unique SEO title/description and the posting's Schema.org JobPosting JSON-LD. | US-01 AC5, US-37 AC3 |
| AC-BC12-06 | Save-job and saved-search endpoints return 401 to guests (front-end shows the register/login prompt). | US-02 AC1 |
| AC-BC12-07 | Toggle and save-search are idempotent per intent, so the front-end can safely complete or re-offer the action after login. | US-02 AC2 (redirect: front-end/BC-01) |
| AC-BC12-08 | Homepage endpoint returns the latest searchable jobs (newest first) and featured opportunities from BC-06 `featuredJobPostingIds` (non-searchable ones dropped). | US-04 AC1 (articles: BC-06) |
| AC-BC12-09 | A newly published job appears in `latest` without any manual edit (index updated from #22; cache ≤ 60 s). | US-04 AC2 |
| AC-BC12-10 | Homepage endpoint responds in < 300 ms p95 server-side (supports < 3 s page load). | US-04 AC3 (page weight: front-end) |
| AC-BC12-11 | Keyword search returns matching searchable jobs with p95 < 2 s. | US-19 AC1, NFR-02 |
| AC-BC12-12 | Arabic and English keywords both match (language-specific analyzers). | US-19 AC2 |
| AC-BC12-13 | Zero results return `suggestions` (similar terms, remove-filter hints). | US-19 AC3 |
| AC-BC12-14 | All filters of FR-62 are supported (keywords, location, salary, employment type, date posted, deadline, skills, education, experience, sector); the training filter is accepted but has no effect in Phase 1 (AC-BC12-39). | US-20 AC1 |
| AC-BC12-15 | Filters combine with AND, and the response echoes `activeFilters` so the UI can show and clear them. | US-20 AC2 |
| AC-BC12-16 | Skill and sector filter values come from BC-02 (`/job-filter-values`), and unknown codes are rejected. | US-20 AC3 |
| AC-BC12-17 | A synonym query (e.g. "bookkeeper") returns jobs with an equivalent title (e.g. "accountant"). | US-21 AC1 |
| AC-BC12-18 | An Arabic query finds relevant English-posted jobs and the reverse. | US-21 AC2 |
| AC-BC12-19 | At equal relevance, exact keyword matches rank above semantic-only matches (boost 1.0 vs 0.7). | US-21 AC3 |
| AC-BC12-20 | Results can be sorted by relevance/match, date posted and deadline; for logged-in seekers `RELEVANCE_OR_MATCH` re-orders the top 200 relevance hits by match %. | US-22 AC1, G-XQ-31 |
| AC-BC12-21 | Logged-in seekers see a match percentage per result and a "Recommended for you" list from BC-11 `RankedResultsReader`. | US-22 AC2 |
| AC-BC12-22 | Guests get relevance-only ranking with no match percentage. | US-22 AC3 |
| AC-BC12-23 | Clicking the heart adds the job to the Interested List; clicking again removes it. | US-23 AC1 |
| AC-BC12-24 | `GET /interested-list` returns saved jobs with expired ones marked. | US-23 AC2 |
| AC-BC12-25 | Adding a job publishes `JobSaved` (#31). | US-23 AC3 |
| AC-BC12-26 | A seeker can save the current search (keywords + filters) with a name unique for them; `SearchSaved` (#32) is published. | US-24 AC1 |
| AC-BC12-27 | Alerts can be turned on/off per saved search with IMMEDIATE or DIGEST delivery. | US-24 AC2 |
| AC-BC12-28 | When a newly published searchable job fits a saved search with alerts on (and not suspended), exactly one `SavedSearchMatched` (#33) is published for that pair (BC-15 sends the message). | US-24 AC3 |
| AC-BC12-29 | The owner can edit or delete saved searches; others get 403. | US-24 AC4 |
| AC-BC12-30 | Listings of verified employers carry `hasVerifiedBadge=true` (set from #21a). | US-32 AC1 |
| AC-BC12-31 | On `EmployerVerificationRevoked` (#50) the badge is removed from all listings of that employer; an older #21a delivered later does not restore it. | US-32 AC3, G-EV-03 |
| AC-BC12-32 | On #8, all JD data of the seeker is deleted and the BC-04 `SeekerDataPurged` record with `PurgeContext.JD` (#46) is published once. | TD §16.1, G-XQ-01 |
| AC-BC12-33 | Status events #25–#28 hide the listing immediately; #24 updates the deadline on the listing. | US-41 AC3, US-57 AC3, US-39 AC2 |
| AC-BC12-34 | After `JobSeekerReactivated` (#48), the seeker's saved-search alerts resume for jobs published afterwards. | G-EV-01, Event Map #48 |
| AC-BC12-35 | After `JobSeekerDeactivated` (#9), no `SavedSearchMatched` is published for the seeker; `ProfileVisibilityChanged` (#7) changes nothing in JD. | Event Map #7, #9, G-XQ-07 |
| AC-BC12-36 | A seeker sees match percentages below the recommendation threshold on result cards (display only); "Recommended for you" contains only threshold-filtered jobs. | US-22 AC2, G-XQ-31 |
| AC-BC12-37 | If BC-11 does not answer within 800 ms or BC-09 within 500 ms, search still answers 200, without match % / expansion, and flags `matchDegraded` / `expansionDegraded`. | US-19 AC1, NFR-02, G-XQ-31 |
| AC-BC12-38 | Guest #29/#30 events carry the `X-Guest-Session-Id` value (or null when absent); JD emits regardless of consent; `SavedSearchMatched` carries `delivery`. | G-XQ-32, G-XQ-08 |
| AC-BC12-39 | `trainings[]` is accepted and validated as taxonomy codes but does not change results, and `/job-filter-values` returns no training values in Phase 1. | US-20 AC1, G-XQ-28 |
| AC-BC12-40 | After a seeker's purge, the seeker's own commands (save job, save/update search) fail with `JOB_DISCOVERY_NOT_FOUND`, late seeker-keyed events change nothing, no saved-search alert (#33) is produced for the seeker, and a repeated #8 is still acknowledged. | US-16 AC3, NFR-37, Saga Catalog §2.5 |
| AC-BC12-41 | `JobSearched.criteria` is a flat payload record local to `jobdiscovery.contracts.events` (codes as strings, locations as governorate/locality strings, salary and experience as plain numbers) and embeds no kernel value object. | CX-08 |

---

## Appendix A — Open questions

All G0 decisions are applied. No question remains open.

| ID | Question | Type | Proposed default | Affects |
|---|---|---|---|---|
| BC12-Q01 | JP events carry IDs only; JD needs listing fields. Event Map §6 has no JD → JP call. | CLOSED | JD subscribers call `JobPostingReader`. | BC-12, BC-07 |
| | **Resolution: G-XQ-06** — read-through accepted; JD → JP is in Event Map §6. | | | |
| BC12-Q02 | JD needs company name, logo, industry and badge; no EMP read API for JD. | CLOSED | BC-05 `EmployerPublicProfileReader`. | BC-12, BC-05 |
| | **Resolution: §G.5 (closed by cross-read) + XR-50** — BC-05 already exposes `findPublicProfile` (superset); JD's adapter maps. | | | |
| BC12-Q03 | US-32 AC3: badge must disappear on revocation, but no event exists. | CLOSED | (original) reuse #21c. | BC-05, BC-12, Event Map |
| | **Resolution: G-EV-03** — new event #50 `EmployerVerificationRevoked`; JD sets the badge off (§8.2). | | | |
| BC12-Q04 | US-20 AC1 filters by "training", but `JobPosting` has no training field. | CLOSED | Accepted, not applied; UI hides it. | BC-12, BC-07 |
| | **Resolution: §G.4 + G-XQ-28** — job training programs stay empty in Phase 1; filter is inert (AC-BC12-39). | | | |
| BC12-Q05 | US-04 "featured opportunities": no concept or owner. | CLOSED | Curated list in BC-06. | BC-12, BC-06 |
| | **Resolution: G-XQ-10** — BC-06 `ContentQueries.featuredJobPostingIds()`. | | | |
| BC12-Q06 | How are relevance and match percentage combined for `RELEVANCE_OR_MATCH`? | CLOSED | Top 200 by relevance, re-ordered by match %. | BC-12, BC-11 |
| | **Resolution: G-XQ-31** — default accepted. | | | |
| BC12-Q07 | JD reactions to #7 / #9 vs TD §9 (no seeker profile in JD). | CLOSED | #7 no-op; #9 suspend alerts. | BC-12, BC-04, Event Map |
| | **Resolution: G-XQ-07** — Event Map corrected; #48 added to resume (G-EV-01). | | | |
| BC12-Q08 | Saved-search matching implementation; semantic expansion at alert time? | CLOSED | Percolator; literal keywords. | BC-12 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC12-Q09 | How are company logos served on public listings? | CLOSED | BC-03 public URL for logos. | BC-12, BC-03 |
| | **Resolution: G-XQ-10** — BC-03 `DocumentStore.publicUrl(DocumentId)` (logo/image only). | | | |
| BC12-Q10 | Allowed values for "date posted". | CLOSED | 24 h, 7 days, 30 days. | BC-12 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC12-Q11 | Can a seeker save a non-searchable job? | CLOSED | No (409); removal always allowed. | BC-12 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC12-Q12 | NTF needs the delivery mode for #33. | CLOSED | Add `delivery` to #33. | BC-12, BC-15, Event Map |
| | **Resolution: G-XQ-08** — `delivery` is a version 1 field. | | | |
| BC12-Q13 | Timeouts for sync calls to BC-11 / BC-09. | CLOSED | BC-11 800 ms, BC-09 500 ms. | BC-12, BC-11, BC-09 |
| | **Resolution: G-XQ-31** — default accepted. | | | |
| BC12-Q14 | Guest identity for #29/#30. | CLOSED | Front-end UUID in `X-Guest-Session-Id`. | BC-12, BC-10, front-end |
| | **Resolution: G-XQ-32** — default accepted. | | | |
| BC12-Q15 | Must #29/#30 honor behavior consent (#47)? | CLOSED | JD always emits; BC-10 applies consent. | BC-12, BC-10 |
| | **Resolution: G-XQ-32** — default accepted. | | | |
| BC12-Q16 | Bounded-Contexts CSV vs Event Map subscriptions. | CLOSED | Event Map wins. | BC-12 |
| | **Resolution: G-XQ-37** — default accepted. | | | |

Global: Q-PROC-01 answered (additive-only). Q-DOM-04 answered: saved-search alerts go by email + in-app (BC-15 concern).

---

## Appendix B — Traceability

| Story AC | Covered by |
|---|---|
| US-01 AC1 | AC-BC12-01 |
| US-01 AC2 | AC-BC12-02 |
| US-01 AC3 | AC-BC12-03 |
| US-01 AC4 | AC-BC12-04 |
| US-01 AC5 | AC-BC12-05 |
| US-02 AC1 | AC-BC12-06 (prompt UI: front-end) |
| US-02 AC2 | AC-BC12-07 (return-to-job redirect: front-end + BC-01) |
| US-02 AC3 | gap: front-end (UI-only behavior, G-XQ-36) |
| US-04 AC1 | AC-BC12-08 (news/career articles: BC-06) |
| US-04 AC2 | AC-BC12-09 |
| US-04 AC3 | AC-BC12-10 (full page < 3 s on slow mobile: front-end / Phase 5 performance test) |
| US-19 AC1 | AC-BC12-11, AC-BC12-37 |
| US-19 AC2 | AC-BC12-12 |
| US-19 AC3 | AC-BC12-13 |
| US-20 AC1 | AC-BC12-14, AC-BC12-39 (training: no data in Phase 1, G-XQ-28) |
| US-20 AC2 | AC-BC12-15 |
| US-20 AC3 | AC-BC12-16 |
| US-21 AC1 | AC-BC12-17 (expansion: BC-09) |
| US-21 AC2 | AC-BC12-18 |
| US-21 AC3 | AC-BC12-19 |
| US-22 AC1 | AC-BC12-20 |
| US-22 AC2 | AC-BC12-21, AC-BC12-36 (scores: BC-11) |
| US-22 AC3 | AC-BC12-22 |
| US-23 AC1 | AC-BC12-23 |
| US-23 AC2 | AC-BC12-24 |
| US-23 AC3 | AC-BC12-25 |
| US-24 AC1 | AC-BC12-26 |
| US-24 AC2 | AC-BC12-27 |
| US-24 AC3 | AC-BC12-28, AC-BC12-34, AC-BC12-35, AC-BC12-40 (message delivery: BC-15) |
| US-24 AC4 | AC-BC12-29 |
| US-32 AC1 | AC-BC12-30 (company profile page badge: BC-05) |
| US-32 AC2 | gap: front-end (tooltip text, G-XQ-36) |
| US-32 AC3 | AC-BC12-31 (#50, G-EV-03) |
| Event Map / privacy (no US) | AC-BC12-32, AC-BC12-38, AC-BC12-41 (flat #29 criteria, CX-08) |
| (US-16 AC3, BC-04 story; Saga Catalog §2.5) | AC-BC12-40 | purge guard |

---

## Appendix C — Revision notes for the orchestrator

| # | Note | Affects |
|---|---|---|
| C-1 | Event Map #33 "key payload" still lists `jobSeekerId, savedSearchId, jobPostingId` without `delivery`, although G-XQ-08 accepted it as a version 1 field. Orchestrator to update the EM payload column. | Event Map |
| C-2 | BC-11 `RankedResultsReader` is a plain synchronous interface (no timeout parameter, no `Result`). JD enforces the 800 ms budget in its adapter with a bounded executor. If BC-11 later adds its own timeout or `Result`, only the JD adapter changes. | BC-11 (info only) |
| C-3 | BC-05 `EmployerPublicProfileReader.findPublicProfile` currently takes `UUID employerId` and returns `UUID logoDocumentId`; JD's adapter converts to `EmployerId` / `DocumentId`. If BC-05 switches to typed IDs in its revision, only the adapter changes. | BC-05 (info only) |
| C-5 | (G2) `JOB_DISCOVERY_NOT_FOUND` is a new error code for commands of a purged seeker (Saga §2.5 item 3); REST maps it to 404. | FYI |
| C-6 | (G2) EM #29 payload column should show the flat `criteria` shape (CX-08, CX-13) at the post-G2 EM sync. | Event Map |
| C-4 | `SeekerAlertState` + `SavedSearch` updates in one transaction on #9/#48 are a named multi-aggregate exception under G-XQ-19 (§5.4). G-XQ-19 lists four exceptions (taxonomy publish, CVA purge, MR chunks, MR purge); Foundations §6.2 should also allow this one (and, by the same rule, the JD purge, which deletes several aggregates of one seeker). | FND |
