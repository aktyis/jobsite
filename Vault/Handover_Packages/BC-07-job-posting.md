# BC-07 Job Posting & Management — Handover Package

| Field | Value |
|---|---|
| BC | BC-07 |
| Folder | `job-posting` |
| Java package | `org.jobsite.jobposting.{domain,application,infrastructure,api,contracts}` |
| DB schema | `job_posting` |
| Type | Supporting |
| Wave | 3 (with BC-08) |
| Tactical Design § | §8 (plus §2, §3, §16.3, §19 D6, §20 Q3/Q5/Q8) |
| Stories | US-35 (AC1 only, shared), US-36, US-37, US-39, US-40, US-41, US-42, US-51 (AC3; AC1–2 shared with BC-08), US-57 (JP side) |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |

**Revision log (2026-12-03, G2 errata)**

- `#21d` pause per the Saga Catalog §8 (slice SAGA-DC-1): the #21d handler only schedules one `employer_pause_task` per `ACTIVE` posting (`SchedulePostingPauses`, one transaction); `EmployerPostingPauseWorker` then sends `PauseForEmployerDeactivation(jobPostingId)` as a top-level command, **one posting per transaction** (#25 each). The old "one transaction per posting inside the handler" cannot run on the kernel (one transaction per handler, no own-module send, Saga KF-1/KF-5) and no multi-aggregate exception is needed (§8.2, §9.1, §10, §11, INV-BC07-10, AC-BC07-27, new AC-BC07-35; tests T-BC07-A12 revised, new A27, A28, I13).
- CX-04: BC-02 now provides `ReferenceListKey.LANGUAGE_LEVEL` (`BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE`, order = rank). `TaxonomyCodeChecker` validates every `languageRequirements[].levelCode` against it; an unknown code → `JOB_POSTING_INVALID_REFERENCE_CODE` (§5, §9.2, new AC-BC07-36, test T-BC07-A29).
- CX-06: `JobPostingView` and `JobPostingAdminSummary` use kernel `JobPostingId`, `EmployerId`, `PartnerId` (nullable ones stay nullable); `JobPostingStatusChangeView.actorId` stays `UUID` (polymorphic actor) (§9.3).
- CX-05: `JobPostingAdminReader.list` requires `page ≥ 0`, `1 ≤ size ≤ 100`, else `IllegalArgumentException` (§9.3).
- CX-07: `PostingSourceType` (#22 payload) is a closed set; a new constant needs `JobPublishedV2` (§8.1, Foundations §6.5 item 7).


**Revision log (2026-11-30)**

- Event payload package renamed `contracts.event` → `contracts.events`; all §8.1 payloads use kernel typed IDs (`JobPostingId`, `EmployerId`, `AdminId`) (XR-22, XR-23, G-XQ-44).
- `contracts.schema` dropped. `CanonicalJobPosting` / `CanonicalLocation` now come from `org.jobsite.buildingblocks.sharedkernel.schemaorg`. Compliance logic stays in the domain and is exposed as `JobPostingSchemaCompliance` in `contracts.api` (XR-04, G-XQ-04).
- `contracts.api` may return `Result` / `Error` / `ErrorKind` (G-XQ-02). `JobPostingModerationApi` and the new `JobPostingAdminReader.countPublished` use it.
- New `JobPostingAdminReader` (list, statusHistory, countPublished) for BC-14 (XR-17, G-XQ-10).
- Required Schema.org fields and the `ContractType` → `employmentType` mapping fixed (G-XQ-38). Partner postings: structured fields optional, codes active if present; CVA may infer only empty fields, in its own model (G-XQ-39).
- Partner re-import rules fixed (G-XQ-40); JP import failures → inbox `REJECTED` + ops metric, no feedback event (G-XQ-41).
- Admin remove = BO sends suspend, then remove; `Remove` stays SUSPENDED-only; #28 closes applications in BC-13, so BC-13 does not consume #27 (XR-27, G-XQ-42).
- `changedFields` vocabulary adds `location` (XR-43).
- `CurrentUser` row removed from §9.2; caller identity is the kernel `CurrentUser.actor()` → `Actor`, carried in commands. The domain's own actor record is renamed `StatusActor` to avoid a name clash with the kernel `Actor` (XR-03, G-XQ-03). `EmployerMembershipPort` adapter targets the renamed BC-05 `EmployerMembershipReader.findByUserAccountId(UserAccountId)` (XR-19).
- #22 subscribers now include MR (Event Map re-sync, G-XQ-07); no new events #48–#53 are published or consumed by JP (#51: postings are not auto-resumed, G-EV-04).
- `TaxonomyUpdated` (#36) consumed in the BC-02 shape (`TaxonomyVersion`, `TaxonomyChange`) (XR-24); `TaxonomyCodeChecker` adapter maps to BC-02 `findSkills` / `findOccupation` / `referenceList(ReferenceListKey…)` (XR-47).
- Sync calls PI → JP `JobPostingSchemaCompliance` (both wave 3) use host stubs until Phase 4 (XR-46).
- Appendix A: resolution line on every question. Appendix B updated. Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Own the `JobPosting` aggregate: structured, Schema.org-compliant job data, the status lifecycle (incl. admin-only `Suspended`), ownership, visibility, deadlines, expiry and renewal, status history, and the outcome of moderation. Every posting, whether written by an Employer or imported from a Partner Job Site, is the same aggregate with a `PostingSource`.

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| Create / edit / publish job postings through the structured form (FR-54–55) | Rendering the public job page and Schema.org JSON-LD markup in HTML (BC-12 Job Discovery renders; BC-07 supplies the data, US-37 AC3) |
| Schema.org JobPosting compliance as the publish gate (FR-56), exposed to BC-08 as `JobPostingSchemaCompliance` | Taxonomy search UI / API (BC-02 `TaxonomyReader`, US-37 AC1) |
| Lifecycle `Draft, Active, Paused, Expired, Archived, Suspended` (FR-67–68, Q-DOM-03) | Job requirement analysis / skill inference from the description (BC-09; inferred values live in CVA, G-XQ-39) |
| Deadline extension, visibility, renewal, auto-close scheduler (FR-55, FR-57–58) | Matched-candidate counts, shortlists and dashboard metrics (BC-11, BC-10; the front-end composes them, G-XQ-35) |
| Status history, read-only (FR-69) | Admin audit log (`AdminAuditEntry`, BC-14, US-57 AC4) |
| Moderation commands Suspend / Reinstate / Remove received from BC-14 (FR-45) | Notifications to employers (BC-15 consumes #26, #28) |
| Partner import reaction (#35) → posting with `PartnerSource` + attribution (FR-30, US-51 AC3) | Partner onboarding, data mapping, CSV parsing, import reports (BC-08) |
| Reaction to `EmployerDeactivated` (#21d) and `TaxonomyUpdated` (#36) | Applications to jobs (BC-13; closure on #26/#28) |
| `JobPostingReader` public query API (for BC-09 CVA, BC-12 JD, BC-13 APP, BC-15 NTF) | Employer verification as a publish guard (Q-DOM-05 answered: **not** required) |
| `JobPostingModerationApi` and `JobPostingAdminReader` (for BC-14) | Push/pull partner APIs (Phase 2) |
| `JobPostingSchemaCompliance` public API (for BC-08) | Auto-resume of postings when an employer is reinstated (#51, G-EV-04) |

---

## §2 Ubiquitous language

| Term | Meaning in this module | Code name |
|---|---|---|
| Job Posting | A job opportunity published by an Employer or imported from a Partner Job Site. Aggregate root. | `JobPosting` |
| Employer | The company that owns a posting (role term, Domain Analysis §16). Referenced by `EmployerId` only. | `EmployerId` |
| Employer member | An IAM user acting for an Employer (OWNER / RECRUITER), resolved through BC-05 `EmployerMembershipReader`. | `EmployerMembershipPort` |
| Posting Source | Where a posting came from: `EmployerSource(employerId)` or `PartnerSource(partnerId, externalJobRef, attribution)`. | `PostingSource` |
| Source Attribution | Partner site name + backlink to the original advert (FR-30). | `SourceAttribution` |
| Create Job Posting | Fill in the structured form; creates the posting in `Draft`. | `CreateJobPosting` |
| Publish Job Posting | `Draft → Active`, guarded by Schema.org compliance and a future deadline. | `PublishJobPosting` |
| Pause / Resume | `Active ⇄ Paused` by the owner. | `PauseJobPosting`, `ResumeJobPosting` |
| Expire | `Active → Expired` by the system when the deadline passes and auto-close is on. | `ExpireJobPosting` |
| Renew Job Posting | `Expired → Active` with a new deadline. | `RenewJobPosting` |
| Archive | Owner ends the posting (terminal). | `ArchiveJobPosting` |
| Suspend / Reinstate / Remove | Moderation transitions, admin only. `Suspended` can be left only by an admin. An admin "remove" from any other state is two calls from BC-14: suspend, then remove (G-XQ-42). | `SuspendJobPosting`, `ReinstateJobPosting`, `RemoveJobPosting` |
| Job Posting Status | `DRAFT, ACTIVE, PAUSED, EXPIRED, ARCHIVED, SUSPENDED`. | `JobPostingStatus` |
| Application Deadline | Last date to apply, with optional auto-close. | `ApplicationDeadline` |
| Extend Deadline | Move the deadline later. | `ExtendDeadline` |
| Posting Visibility | `PUBLIC`, `PRIVATE`, `TARGETED(audience)`. | `PostingVisibility` |
| Contract Type / Work Format | `FULL_TIME, PART_TIME, TRAINING, PROJECT_BASED` / `PHYSICAL, ONLINE, HYBRID` + location. | `ContractType`, `WorkFormat` |
| Status History | Append-only audit trail of status changes. | `StatusHistoryEntry` |
| Status actor | Who caused a status change: EMPLOYER, SYSTEM, ADMIN, PARTNER_IMPORT + id. (Not the kernel `Actor`, which is the caller of a request.) | `StatusActor` |
| Standard job schema / Canonical job | The Schema.org JobPosting-based Published Language shared with BC-08. Records live in the shared kernel. | `CanonicalJobPosting` (`sharedkernel.schemaorg`) |
| Schema.org compliance | Specification: all required Schema.org JobPosting fields present and valid. Domain spec; exposed as an API. | `SchemaOrgCompliance` (domain), `JobPostingSchemaCompliance` (contracts.api) |
| Candidate | Not used in this module (Matching term). | – |

No "vector" wording is used anywhere in this module.

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| BC-05 Employer | upstream | Customer/Supplier (sync query) + events | `EmployerMembershipReader.findByUserAccountId` (owner check, Event Map §6); `EmployerPublicProfileReader` (company name for JSON-LD); `EmployerDeactivated` (#21d). #51 `EmployerReactivated` is **not** consumed (no auto-resume, G-EV-04). |
| BC-02 Taxonomy | upstream | Shared Kernel (codes) + OHS `TaxonomyReader` | Active-code check at publish; `TaxonomyUpdated` (#36) |
| BC-08 Partner Integration | upstream (events) + downstream (sync API) | **Published Language**: `CanonicalJobPosting` / `CanonicalLocation` in `buildingblocks.sharedkernel.schemaorg` (G-XQ-04); BC-08 calls `JobPostingSchemaCompliance` (OHS) through its own port | `JobImportedFromPartner` (#35) in; compliance check + standard schema out |
| BC-14 Back-Office | upstream (commands) + downstream (reads) | Customer/Supplier: BO sends commands to the owner (TD §2 rule 8) | `JobPostingModerationApi` (suspend, reinstate, remove); `JobPostingAdminReader` (list, history, counts) |
| Kernel security | – | Shared kernel | `CurrentUser.actor()` → `Actor` (no BC-01 dependency, R10) |
| BC-09 CVA | downstream | OHS (`JobPostingReader`) + events | #22, #23; CVA reads posting details |
| BC-12 Job Discovery | downstream | Conformist read model | #22–#28; JD reads listing fields via `JobPostingReader` (Event Map §6) |
| BC-11 Matching | downstream | events | #22 (upsert job matching view, Event Map re-sync), #25–#28 |
| BC-13 Application Tracking | downstream | OHS (`JobPostingReader`) + events | status/source check; #26, #28 (#28 also closes applications of removed jobs, G-XQ-42) |
| BC-10 Activity, BC-15 Notification | downstream | events + OHS | #22 (ACT), #24, #26, #28 (NTF; NTF resolves the owner via `JobPostingReader.employerId`, G-XQ-09) |

---

## §4 Stories covered

| Story | Summary | Coverage in BC-07 |
|---|---|---|
| US-35 | Employer dashboard | AC1: list my postings with status (match count from BC-11, composed by the front-end, G-XQ-35) |
| US-36 | Create a job posting with a structured form | full |
| US-37 | Standardized job data (taxonomy + Schema.org) | AC1 code validation; AC2 publish gate; AC3 JSON-LD data supplied to BC-12 |
| US-39 | Edit a job, extend the deadline, set visibility | full |
| US-40 | Job expiration and renewal | full (AC2 notification by BC-15) |
| US-41 | Manage job status | full (hiding done by BC-11/BC-12 on events) |
| US-42 | Job status history | full |
| US-51 | Partner source attribution on imported jobs | AC3 full; AC1–2 store and expose attribution (tagging in BC-08) |
| US-57 | Moderate job postings | AC1–3 JP side (AC1 via `JobPostingAdminReader`); AC4 audit in BC-14 |

---

## §5 Aggregates

### §5.1 `JobPosting` (aggregate root)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `JobPostingId(UUID value)` (shared kernel) | generated on create / import |
| `source` | VO | `sealed interface PostingSource permits EmployerSource, PartnerSource` | immutable after creation |
| `title` | VO | `JobTitle(String value, Language language)` | non-blank; ≤ 200 |
| `summary` | VO | `JobSummary(String text, Language language)` | non-blank; ≤ 10 000 |
| `occupation` | VO | `OccupationCode` (shared kernel), nullable only for `PartnerSource` (G-XQ-39) | active taxonomy code at publish/import if present |
| `requiredSkills` | VO | `Set<RequiredSkill>` | `RequiredSkill(SkillCode code, SkillImportance importance)`; no duplicate code; ≥ 1 for `EmployerSource`; may be empty for `PartnerSource` |
| `contractType` | VO | `ContractType` (shared kernel) | required for `EmployerSource`; nullable for `PartnerSource` |
| `educationLevel` | VO | `EducationLevel` (shared kernel) | required for `EmployerSource`; nullable for `PartnerSource` |
| `experienceRange` | VO | `ExperienceRange` (shared kernel), nullable | `min ≤ max` |
| `workFormat` | VO | `WorkFormat(WorkArrangement arrangement, Location location)` | `location` required if `PHYSICAL` or `HYBRID`; null if `ONLINE` |
| `genderRequirement` | VO | `GenderRequirement(GenderRequirementType type, String legalJustification)` | default `ANY`; `MALE`/`FEMALE` require non-blank justification (Q-DOM-08) |
| `headcount` | VO | `Headcount(int value)` | ≥ 1 (partner default 1 when `totalJobOpenings` is absent) |
| `languageRequirements` | VO | `Set<LanguageProficiency>`; `LanguageProficiency(Language language, String levelCode)` | one entry per language; `levelCode` must be an active item of BC-02 `LANGUAGE_LEVEL` (`BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE`, CX-04) |
| `salaryRange` | VO | `SalaryRange` (shared kernel), nullable | `min ≤ max`, ≥ 0 |
| `deadline` | VO | `ApplicationDeadline(LocalDate date, boolean autoClose)` | see INV-BC07-04/05; partner postings: `validThrough`, `autoClose = true` |
| `visibility` | VO | `PostingVisibility(VisibilityType type, String audience)` | `audience` non-blank only for `TARGETED`; partner postings are `PUBLIC` |
| `externalLink` | VO | `java.net.URI`, nullable | absolute http(s) |
| `status` | VO | `enum JobPostingStatus { DRAFT, ACTIVE, PAUSED, EXPIRED, ARCHIVED, SUSPENDED }` | state machine §5.2 |
| `publishedAt` | attr | `Instant`, nullable | set on first `Draft → Active` (or on import) |
| `statusHistory` | Entity list | `List<StatusHistoryEntry>` | append-only, ordered by `sequence` |
| `flaggedCodes` | VO set | `Set<RetiredCodeFlag>` | TD §8.1 INV 7 "flagged" |
| `version` | attr | `long` | optimistic locking |

**Supporting types**

| Type | Java |
|---|---|
| `EmployerSource` | `record EmployerSource(EmployerId employerId) implements PostingSource` |
| `PartnerSource` | `record PartnerSource(PartnerId partnerId, ExternalJobRef externalJobRef, SourceAttribution attribution) implements PostingSource` |
| `ExternalJobRef` | `record ExternalJobRef(String value)` (non-blank, ≤ 255) — BC-07 domain type; BC-08 has its own |
| `SourceAttribution` | `record SourceAttribution(String sourceName, URI backlinkUrl)` (both required, FR-30) — BC-07 domain type |
| `SkillImportance` | `enum { REQUIRED, PREFERRED }` |
| `GenderRequirementType` | `enum { ANY, MALE, FEMALE }` |
| `VisibilityType` | `enum { PUBLIC, PRIVATE, TARGETED }` |
| `StatusActorType` | `enum { EMPLOYER, SYSTEM, ADMIN, PARTNER_IMPORT }` |
| `StatusActor` | `record StatusActor(StatusActorType type, UUID actorId)` (`actorId` = userAccountId / AdminId / PartnerId value; null for SYSTEM). Built by the application layer from the kernel `Actor` (EMPLOYER), `AdminId` (ADMIN), `PartnerId` (PARTNER_IMPORT) or `Actor.system()` (SYSTEM). |
| `StatusHistoryEntry` (entity, immutable) | `int sequence, JobPostingStatus from /*null on create*/, JobPostingStatus to, Instant at, StatusActorType actor, UUID actorId, String reason` |
| `RetiredCodeFlag` | `record RetiredCodeFlag(CodeType type, String code, TaxonomyVersion retiredIn)`; `enum CodeType { SKILL, OCCUPATION }` |
| `JobPostingDetails` | `record` bundling all form fields (title … externalLink) used by create/edit |

### §5.2 Status state machine

```mermaid
stateDiagram-v2
    [*] --> Draft: CreateJobPosting (employer)
    [*] --> Active: ImportFromPartner (new externalJobRef)
    Draft --> Active: Publish
    Active --> Paused: Pause / employer deactivated (SYSTEM)
    Paused --> Active: Resume
    Active --> Expired: deadline passed + autoClose (SYSTEM)
    Expired --> Active: Renew (new deadline) / partner re-import with future validThrough
    Active --> Suspended: Suspend (ADMIN, reason)
    Paused --> Suspended: Suspend (ADMIN, reason)
    Suspended --> Active: Reinstate (ADMIN)
    Draft --> Archived: Archive
    Active --> Archived: Archive
    Paused --> Archived: Archive
    Expired --> Archived: Archive
    Suspended --> Archived: Remove (ADMIN, reason)
    Archived --> [*]
```

Allowed transitions table (used by `JobPostingStatusTransitions`, unit-tested exhaustively, 6 × 6 matrix):

| From \ To | ACTIVE | PAUSED | EXPIRED | ARCHIVED | SUSPENDED |
|---|---|---|---|---|---|
| DRAFT | Publish (EMPLOYER) | – | – | Archive (EMPLOYER) | – |
| ACTIVE | – | Pause (EMPLOYER / SYSTEM) | Expire (SYSTEM) | Archive (EMPLOYER) | Suspend (ADMIN) |
| PAUSED | Resume (EMPLOYER) | – | – | Archive (EMPLOYER) | Suspend (ADMIN) |
| EXPIRED | Renew (EMPLOYER / PARTNER_IMPORT, G-XQ-40) | – | – | Archive (EMPLOYER) | – |
| SUSPENDED | Reinstate (ADMIN) | – | – | Remove (ADMIN) | – |
| ARCHIVED | – | – | – | – | – |

For `PartnerSource`, every action listed as EMPLOYER is performed only by `PARTNER_IMPORT` (INV-BC07-02); the transitions themselves are identical (US-51 AC3). In Phase 1 a partner can only create, update and renew (by re-import); partner postings end by deadline (G-XQ-40).

**Admin remove (G-XQ-42).** `Remove` is allowed only from `SUSPENDED`. When an admin removes an `ACTIVE` or `PAUSED` posting, BC-14 calls `suspend` (→ #28, which makes BC-13 close open applications) and then `remove` (→ #27): two owner calls, two history entries. BC-07 does not offer a direct ACTIVE → ARCHIVED admin transition.

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC07-01 | Only transitions in §5.2 are allowed; any other is rejected with `JOB_POSTING_INVALID_TRANSITION`. | `JobPosting` | US-41 AC2, TD §8.1 INV 1 |
| INV-BC07-02 | Ownership: for `EmployerSource`, only members of that employer may edit, extend, change visibility, publish, pause, resume, renew or archive. Admins act only through Suspend / Reinstate / Remove. For `PartnerSource`, changes come only from partner imports (`PARTNER_IMPORT`). | `JobPosting` (actor check) + application (`EmployerMembershipPort`) | US-39 AC1, TD §8.1 INV 2, FR-57, FR-67 |
| INV-BC07-03 | Publish, Resume*, Renew, Reinstate*, partner import and any edit of a posting in `ACTIVE`/`PAUSED` require `SchemaOrgCompliance` to pass. (*Resume/Reinstate re-check only if data changed since last check; implementation may always re-check.) | `JobPosting` + `SchemaOrgCompliance` | US-37 AC2, FR-56, TD §8.1 INV 3 |
| INV-BC07-04 | Publish and Renew require `deadline.date` strictly after "today" (platform zone `Asia/Hebron`). | `JobPosting` | US-36 AC2, TD §8.1 INV 3 |
| INV-BC07-05 | `ExtendDeadline` requires the new date to be later than the current deadline. | `JobPosting` | US-39 AC2, TD §8.1 INV 4 |
| INV-BC07-06 | Suspend and Remove require a non-blank reason. Only an admin can leave `SUSPENDED`; an employer can neither resume nor edit a suspended posting. Remove is allowed only from `SUSPENDED` (G-XQ-42). | `JobPosting` | US-57 AC2–3, US-41 AC4, TD §8.1 INV 5, D6 |
| INV-BC07-07 | Every status change appends exactly one `StatusHistoryEntry` (from, to, at, actor, actorId, reason). History is never modified or removed. | `JobPosting` | US-42 AC1–2, TD §8.1 INV 6 |
| INV-BC07-08 | At publish/renew/import, the occupation and every required skill, **if present**, are **active** taxonomy codes. A code retired later is recorded in `flaggedCodes`, never removed from the posting. | `JobPosting` + `TaxonomyCodeChecker` port | US-37 AC1, US-56 AC2, TD §8.1 INV 7, G-XQ-39 |
| INV-BC07-09 | Partner postings follow the same lifecycle and always carry `SourceAttribution` with a backlink and an `ExternalJobRef` (G-XQ-38: URL and IDENTIFIER are required for partners). | `JobPosting` / `JobPostingFactory` | US-51 AC1–3, FR-30, TD §8.1 INV 8 |
| INV-BC07-10 | On `EmployerDeactivated` (#21d), every `ACTIVE` posting of that employer moves to `PAUSED` with actor `SYSTEM`, one posting per transaction through `employer_pause_task` (Saga §8, SAGA-DC-1). Reinstatement of the employer (#51) resumes nothing; the employer resumes postings (→ #22) (G-EV-04). | #21d subscriber → `SchedulePostingPauses`; `EmployerPostingPauseWorker` → `JobPosting.pauseBySystem` | TD §8.1 INV 9 |
| INV-BC07-11 | A specific gender requirement (`MALE`/`FEMALE`) needs a non-blank `legalJustification`. | `GenderRequirement` VO | Q-DOM-08, TD §8.1 |
| INV-BC07-12 | `workFormat.location` is required for `PHYSICAL`/`HYBRID` and must be empty for `ONLINE`. `headcount ≥ 1`. Salary and experience ranges are valid (`min ≤ max`, ≥ 0). | VOs | US-36 AC1–2 |
| INV-BC07-13 | Required form fields (§7 "Required fields") are validated on every save, including Draft. | `JobPosting.create` / `edit` | US-36 AC2 |
| INV-BC07-14 | `(partnerId, externalJobRef)` identifies at most one posting. | DB unique key + `JobPostingRepository` | TD §8.2 |
| INV-BC07-15 | `ARCHIVED` is terminal: no edits, no transitions, partner re-import rejected (G-XQ-40). | `JobPosting` | TD §8.1 diagram |
| INV-BC07-16 | BC-07 never writes values inferred by CVA into a posting; CVA keeps them in its own `inferredFields` (G-XQ-39). | design (no inbound path) | G-XQ-39 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `SchemaOrgCompliance` | Specification (domain, `org.jobsite.jobposting.domain.spec`) | `ComplianceResult check(CanonicalJobPosting job, ComplianceContext ctx)`; `enum ComplianceContext { EMPLOYER_SOURCE, PARTNER_SOURCE }`; `record ComplianceResult(boolean compliant, List<ComplianceViolation> violations)`; `record ComplianceViolation(String field, String rule, String message)` | Required set and rules below (G-XQ-38). Pure, no I/O. |
| `StandardJobSchema` | Domain value (static definition) | `List<StandardFieldDefinition> fields()`; `record StandardFieldDefinition(String property, String schemaOrgProperty, String descriptionEn, String descriptionAr, boolean requiredForEmployer, boolean requiredForPartner, String validationRule)` | One entry per `CanonicalJobPosting` component; source of the required set for both sides (US-50 AC1 via BC-08). |
| `EmploymentTypeMapping` | Policy | `String toSchemaOrg(ContractType t)`; `Optional<ContractType> fromSchemaOrg(String v)` | FULL_TIME→`FULL_TIME`, PART_TIME→`PART_TIME`, TRAINING→`INTERN`, PROJECT_BASED→`CONTRACTOR` (G-XQ-38). Reverse: the same four; other Schema.org values (`TEMPORARY`, `VOLUNTEER`, `PER_DIEM`, `OTHER`) → empty (contractType stays null for partner postings). |
| `CanonicalJobPostingMapper` | Domain service | `CanonicalJobPosting toCanonical(JobPosting posting)` | Maps the aggregate to the Published Language (uses `EmploymentTypeMapping`) so the same spec checks both sources. `hiringOrganizationName` is null for employer source (resolved at render time). |
| `JobPostingStatusTransitions` | Policy | `boolean isAllowed(JobPostingStatus from, JobPostingStatus to, StatusActorType actor)` | Table in §5.2. |
| `PartnerReimportPolicy` | Policy | `ReimportDecision decide(JobPostingStatus current, LocalDate validThrough, LocalDate today)`; `enum ReimportDecision { UPDATE_WITH_EVENT, UPDATE_SILENT, RENEW, REJECT }` | G-XQ-40: ACTIVE → `UPDATE_WITH_EVENT` (#23 if any field changed); EXPIRED + `validThrough > today` → `RENEW` (#22); EXPIRED + past `validThrough` → `UPDATE_SILENT`; PAUSED / SUSPENDED → `UPDATE_SILENT` (no status change, no event); ARCHIVED → `REJECT`. |
| `TaxonomyCodeChecker` | Domain port | `Set<String> inactiveSkillCodes(Set<SkillCode> codes)`; `boolean isActiveOccupation(OccupationCode code)`; `boolean isValidReferenceCode(ReferenceKind kind, String code)` (`EDUCATION_LEVEL`, `GOVERNORATE`, `LOCALITY`, `LANGUAGE_LEVEL`) | Adapter over BC-02 `TaxonomyReader.findSkills` / `findOccupation` / `referenceList(ReferenceListKey…)` (XR-47). |
| `OwnershipCheck` | Application service | `Result<EmployerId> resolveEmployer(Actor actor)` | Calls `EmployerMembershipPort.findByUserAccountId(actor.userAccountId())`; returns `JOB_POSTING_NOT_EMPLOYER_MEMBER` if none. |
| `JobPostingFactory` | Factory | `JobPosting createDraft(JobPostingId id, EmployerId employerId, JobPostingDetails d, StatusActor actor, Instant now)`; `Result<JobPosting> fromPartnerImport(CanonicalJobPosting job, PartnerId partnerId, ExternalJobRef ref, SourceAttribution attribution, Instant now, LocalDate today, SchemaOrgCompliance spec, TaxonomyCodeChecker checker)` | Partner import builds an `ACTIVE` posting directly, history entry `null → ACTIVE` actor `PARTNER_IMPORT`. Optional structured fields map only when present (G-XQ-39). |
| `JobExpiryScheduler` | Application service (scheduled) | `void run()` (cron, hourly) | Finds `ACTIVE`, `autoClose = true`, `deadline.date < today` → sends `ExpireJobPosting` one posting per transaction. |
| `JsonLdRenderer` | Application service | `String render(CanonicalJobPosting job, String hiringOrganizationName)` | Produces Schema.org JSON-LD for `JobPostingReader.findSchemaOrgJsonLd` (US-37 AC3). Employer source: name from `EmployerNamePort`; partner: mapped name, else `sourceName`. |
| `JobPostingSchemaComplianceFacade` | Infrastructure adapter implementing `contracts.api.JobPostingSchemaCompliance` | see §9.3 | Delegates to `SchemaOrgCompliance` with `PARTNER_SOURCE` and maps to views. Pure, no DB access. |
| `Clock` | injected | `java.time.Clock` | UTC; "today" derived with the platform zone `Asia/Hebron`. |

**Required fields (G-XQ-38, US-36 AC2).**

| Property (`CanonicalJobPosting`) | Employer source | Partner source | Rule |
|---|---|---|---|
| `title` | required | required | non-blank, ≤ 200 |
| `description` | required | required | non-blank, ≤ 10 000 |
| `datePosted` | required (set at publish) | required | ≤ today |
| `validThrough` | required | required | > `datePosted` |
| `employmentType` | required (from `contractType`) | required | ≥ 1 value from the Schema.org set |
| `jobLocation` or `jobLocationType = TELECOMMUTE` | required | required | governorate code valid if present (G-XQ-24) |
| `hiringOrganizationName` | resolved at render time (exempt from `check`) | required (mapped, else `sourceName`, filled by BC-08) | non-blank |
| `url` | – | required | absolute http(s) |
| `identifier` | – | required | non-blank, ≤ 255 |
| `occupationalCategory`, `skills`, `educationRequirements` | required (form) | optional; active codes if present (G-XQ-39) | taxonomy codes |
| others (experience, salary, openings, `inLanguage`) | optional | optional | ranges valid |

Employer-form-only required fields (not Schema.org): ≥ 1 skill, occupation, contractType, educationLevel, workFormat (+ location if physical/hybrid), genderRequirement (default ANY), headcount, visibility (G.4: BC07-Q04).

**Aggregate methods** (all return `Result<Void>` unless noted, record domain events internally, `List<DomainEvent> pullEvents()`):
`static Result<JobPosting> create(...)`, `edit(JobPostingDetails d, StatusActor a, Instant now, SchemaOrgCompliance spec)`, `publish(StatusActor a, Instant now, LocalDate today, SchemaOrgCompliance spec, TaxonomyCodeChecker checker)`, `extendDeadline(LocalDate newDate, StatusActor a, Instant now)`, `changeVisibility(PostingVisibility v, StatusActor a, Instant now)`, `pause(StatusActor a, Instant now)`, `resume(StatusActor a, Instant now, SchemaOrgCompliance spec)`, `expire(Instant now, LocalDate today)`, `renew(ApplicationDeadline newDeadline, StatusActor a, Instant now, LocalDate today, SchemaOrgCompliance spec, TaxonomyCodeChecker checker)`, `archive(StatusActor a, Instant now)`, `suspend(AdminId admin, String reason, Instant now)`, `reinstate(AdminId admin, Instant now)`, `remove(AdminId admin, String reason, Instant now)`, `pauseBySystem(String reason, Instant now)`, `applyPartnerUpdate(CanonicalJobPosting job, SourceAttribution a, Instant now, LocalDate today, SchemaOrgCompliance spec, TaxonomyCodeChecker checker, PartnerReimportPolicy policy)`, `flagRetiredCodes(Set<RetiredCodeFlag> flags)`.

---

## §8 Events

Envelope: TD §2.1 (`eventId, eventType, version, occurredAt, aggregateType="JobPosting", aggregateId, correlationId, causationId, payload`). Versioning: **additive-only** (Q-PROC-01); all events are `version = 1`. Payload records live in `org.jobsite.jobposting.contracts.events` and use kernel typed IDs (XR-22, XR-23).

### §8.1 Published

| Event | # | Trigger command(s) | Payload record (Java types) | Partition key (`aggregateId`) |
|---|---|---|---|---|
| `JobPublished` | 22 | `PublishJobPosting`, `ResumeJobPosting`, `RenewJobPosting`, `ReinstateJobPosting`, `ImportFromPartner` (new, or EXPIRED renewed by import) | `JobPublished(JobPostingId jobPostingId, EmployerId employerId /*nullable*/, PostingSourceType postingSource, Instant publishedAt, LocalDate deadline)`; `enum PostingSourceType { EMPLOYER, PARTNER }` (in `contracts.events`; closed set: a new constant needs `JobPublishedV2`, CX-07) | `jobPostingId` |
| `JobUpdated` | 23 | `EditJobPosting` (if ACTIVE), `ChangeVisibility` (if ACTIVE), `ImportFromPartner` (known ref, ACTIVE, fields changed) | `JobUpdated(JobPostingId jobPostingId, List<String> changedFields)` | `jobPostingId` |
| `JobDeadlineExtended` | 24 | `ExtendDeadline` (ACTIVE or PAUSED) | `JobDeadlineExtended(JobPostingId jobPostingId, LocalDate newDeadline)` | `jobPostingId` |
| `JobPaused` | 25 | `PauseJobPosting`, `PauseForEmployerDeactivation` (one per posting, from `EmployerPostingPauseWorker`) | `JobPaused(JobPostingId jobPostingId)` | `jobPostingId` |
| `JobExpired` | 26 | `ExpireJobPosting` (scheduler) | `JobExpired(JobPostingId jobPostingId, Instant expiredAt)` | `jobPostingId` |
| `JobArchived` | 27 | `ArchiveJobPosting`, `RemoveJobPosting` | `JobArchived(JobPostingId jobPostingId)` | `jobPostingId` |
| `JobSuspended` | 28 | `SuspendJobPosting` | `JobSuspended(JobPostingId jobPostingId, String reason, AdminId moderatorId)` | `jobPostingId` |

Notes:
- Subscribers per the re-synced Event Map: #22 → CVA, JD, **MR** (upsert job matching view), ACT; #23 → CVA, JD; #24 → JD (NTF ack only, not notified in Phase 1, G-XQ-09); #25 → JD, MR; #26 → JD, MR, APP, NTF; #27 → JD, MR; #28 → JD, MR, APP, NTF.
- `JobPublished` is reused for publish / resume / renew / reinstate / import (Q-GAP-04, decided): consumers must upsert idempotently.
- `changedFields` vocabulary (form field names of `JobPostingDetails`): `title`, `summary`, `occupation`, `requiredSkills`, `contractType`, `educationLevel`, `experienceRange`, `workFormat` (arrangement changed), **`location`** (governorate/locality changed, XR-43), `genderRequirement`, `headcount`, `languageRequirements`, `salaryRange`, `deadline`, `visibility`, `externalLink`. A partner update may also list `sourceAttribution`.
- No event for `CreateJobPosting`, edits in `DRAFT`/`PAUSED`/`EXPIRED`, silent partner updates (G-XQ-40), or `flaggedCodes` changes (none exists in the Event Map).
- Payloads carry IDs only (NFR-39). Consumers that need details call `JobPostingReader` (§9.3). #26/#28 stay without `employerId`; NTF resolves the owner via `JobPostingReader` → BC-05 `memberUserAccountIds` (G-XQ-09).
- An admin removal is #28 followed by #27 for the same posting (G-XQ-42); BC-13 closes applications on #28 and does not consume #27.

### §8.2 Consumed

| Event | # | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|---|
| `JobImportedFromPartner` | 35 | BC-08 | `ImportFromPartner(partnerId, externalJobRef, canonicalJob, sourceUrl, sourceName)` (`canonicalJob` is the kernel `CanonicalJobPosting`; `sourceName` is a v1 field, G-XQ-08): unknown `(partnerId, externalJobRef)` → factory creates ACTIVE posting → `JobPublished`; known → `PartnerReimportPolicy` (G-XQ-40). A failure (non-compliant, inactive code, ARCHIVED) marks the inbox row `REJECTED` with the error code; no feedback event (G-XQ-41). | `eventId` (inbox) + unique `(partner_id, external_job_ref)` |
| `EmployerDeactivated` | 21d | BC-05 | `SchedulePostingPauses(employerId)`: in the inbox transaction, insert one `employer_pause_task (employer_id, job_posting_id)` per ACTIVE posting of the employer (no posting is changed here). `EmployerPostingPauseWorker` then sends `PauseForEmployerDeactivation(jobPostingId)` per task, one posting per top-level transaction → `pauseBySystem` → `JobPaused` (#25) (Saga §8.2 C2) | `eventId` (inbox); task PK `(employer_id, job_posting_id)` (a redelivered #21d creates no new task); `pauseBySystem` on a non-ACTIVE posting is a no-op |
| `TaxonomyUpdated` | 36 | BC-02 | `FlagRetiredTaxonomyCodes(taxonomyVersion, changes)`: payload `TaxonomyUpdated(TaxonomyVersion taxonomyVersion, List<TaxonomyChange> changes)`; for every change with `changeType = RETIRED` and `itemType ∈ {SKILL, OCCUPATION}`, find postings using it (any status except ARCHIVED) → `flagRetiredCodes` (no event). Other item types (`TRAINING_PROGRAM`, `REFERENCE_ITEM`) and change types are ignored. | `eventId` (inbox); flag set is idempotent |

Not consumed (deliberately): #51 `EmployerReactivated` (no auto-resume, G-EV-04); #49, #50 (verification does not gate publishing, Q-DOM-05).

---

## §9 Integration

### §9.1 Events consumed → handler

| Event | Handler class (`org.jobsite.jobposting.application.subscriber`) | Command handler called |
|---|---|---|
| `JobImportedFromPartner` (#35) | `JobImportedFromPartnerSubscriber` | `ImportFromPartnerHandler` |
| `EmployerDeactivated` (#21d) | `EmployerDeactivatedSubscriber` | `SchedulePostingPausesHandler` (SAGA-DC-1) |
| (scheduled, `fixedDelay` 1 s) | `org.jobsite.jobposting.infrastructure.scheduling.EmployerPostingPauseScheduler` → `application.process.EmployerPostingPauseWorker` | `PauseForEmployerDeactivationHandler`, one task per top-level transaction; tasks claimed with `FOR UPDATE SKIP LOCKED`; a task that fails increments `attempts` and is retried on the next run; WARN when a task reaches 3 failed attempts |
| `TaxonomyUpdated` (#36) | `TaxonomyUpdatedSubscriber` | `FlagRetiredTaxonomyCodesHandler` |

All subscribers write to `job_posting.inbox` first (dedupe by `eventId`) in the same transaction as the state change (00-Shared-Foundations §6). When the command returns a `Failure`, the state change rolls back (K-41) and the subscriber records the inbox row with `status = REJECTED`, `reject_code`, `reject_message` in a separate short transaction, increments the metric `jobposting_partner_import_rejected_total{code}`, and logs at WARN with `eventId`, `partnerId`, `externalJobRef` (G-XQ-41). The event is not retried.

### §9.2 APIs called (ports owned by this module)

| Port (in `domain.port`) | Provider module / interface | Methods | Used for |
|---|---|---|---|
| `EmployerMembershipPort` | BC-05 `org.jobsite.employer.contracts.api.EmployerMembershipReader` | port: `Optional<EmployerMembership> findByUserAccountId(UserAccountId id)`; `record EmployerMembership(EmployerId employerId, String role /*OWNER, RECRUITER*/)`. Adapter maps from provider `Optional<EmployerMembershipView> findByUserAccountId(UserAccountId)` (XR-19). | Owner check (Event Map §6). OWNER and RECRUITER have full posting rights (G-XQ-34). |
| `EmployerNamePort` | BC-05 `EmployerPublicProfileReader.findPublicProfile` | `Optional<String> findCompanyName(EmployerId id)` | `hiringOrganization.name` in JSON-LD only |
| `TaxonomyCodeChecker` | BC-02 `org.jobsite.taxonomy.contracts.api.TaxonomyReader` | adapter maps to `findSkills`, `findOccupation`, `referenceList(ReferenceListKey.EDUCATION_LEVEL / GOVERNORATE / LOCALITY / LANGUAGE_LEVEL)` (XR-47; `LANGUAGE_LEVEL` provided by BC-02 since CX-04, values `BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE`) | INV-BC07-08; validate `EducationLevel`, `Location`, language level codes (`languageRequirements[].levelCode` must be an active `LANGUAGE_LEVEL` code, else `JOB_POSTING_INVALID_REFERENCE_CODE`); REGION grouping for `countPublished` (governorate item attribute `region`, G-XQ-24) |

Caller identity: kernel `CurrentUser.actor()` → `Actor` in the controller (Foundations §8.2). No BC-01 port.

Nested calls follow Foundations K-47: the port calls above are `ask`-style reads and join the caller's transaction read-only.

### §9.3 Public API exposed (`org.jobsite.jobposting.contracts.api`)

Allowed imports: `buildingblocks.contracts`, `buildingblocks.sharedkernel` (incl. `schemaorg`), and `buildingblocks.domain.{Result, Error, ErrorKind}` (R3 amended, G-XQ-02).

```java
public interface JobPostingReader {                       // used by BC-09, BC-12, BC-13, BC-15
    Optional<JobPostingView> findById(JobPostingId id);
    Optional<String> findSchemaOrgJsonLd(JobPostingId id);  // only ACTIVE + PUBLIC, else empty (US-37 AC3)
}

public interface JobPostingModerationApi {                // used by BC-14 only
    Result<Void> suspend(JobPostingId id, AdminId adminId, String reason);
    Result<Void> reinstate(JobPostingId id, AdminId adminId);
    Result<Void> remove(JobPostingId id, AdminId adminId, String reason);   // SUSPENDED only (G-XQ-42)
}

public interface JobPostingAdminReader {                  // used by BC-14 only (XR-17, G-XQ-10); BC-14 enforces roles
    /** page ≥ 0, 1 ≤ size ≤ 100; otherwise IllegalArgumentException (precondition, CX-05). */
    Page<JobPostingAdminSummary> list(Set<String> statuses /*empty = all*/, int page, int size);
    List<JobPostingStatusChangeView> statusHistory(JobPostingId id);                               // empty if unknown id
    Result<List<GroupCountView>> countPublished(String grouping, Instant from, Instant to);        // JOB_POSTING_UNSUPPORTED_GROUPING, JOB_POSTING_VALIDATION_FAILED (from >= to)
}

public interface JobPostingSchemaCompliance {             // used by BC-08 only (XR-04, G-XQ-04)
    ComplianceResultView check(CanonicalJobPosting job);  // applies the PARTNER_SOURCE rules (§7 table)
    StandardJobSchemaView standardSchema();
}
```

```java
public record JobPostingView(
    JobPostingId jobPostingId, String status, String sourceType /*EMPLOYER, PARTNER*/,
    EmployerId employerId /*nullable*/, PartnerId partnerId /*nullable*/, String externalJobRef, String sourceName, URI backlinkUrl,   // typed IDs, CX-06
    String title, String titleLanguage, String summary, String summaryLanguage,
    String occupationCode, List<RequiredSkillView> requiredSkills,
    String contractType, String educationLevel, Integer experienceMin, Integer experienceMax,
    String workArrangement, String governorate, String locality,
    String genderRequirement, int headcount, List<LanguageRequirementView> languageRequirements,
    BigDecimal salaryMin, BigDecimal salaryMax, String salaryCurrency,
    LocalDate deadline, boolean autoClose, String visibility, String visibilityAudience,
    URI externalLink, Instant publishedAt, boolean searchable /* status ACTIVE && visibility PUBLIC */) {}
public record RequiredSkillView(String skillCode, String importance) {}
public record LanguageRequirementView(String language, String levelCode) {}

public record JobPostingAdminSummary(JobPostingId jobPostingId, String title, String status, String sourceType,   // typed IDs, CX-06
    EmployerId employerId /*nullable*/, PartnerId partnerId /*nullable*/, String sourceName /*nullable*/,
    LocalDate deadline, Instant publishedAt, boolean hasFlaggedCodes) {}
public record JobPostingStatusChangeView(int sequence, String fromStatus /*nullable*/, String toStatus,
    Instant at, String actorType /*EMPLOYER, SYSTEM, ADMIN, PARTNER_IMPORT*/, UUID actorId /*nullable; polymorphic, stays UUID (CX-06)*/, String reason) {}
public record GroupCountView(String groupKey, long count) {}
// grouping values: "GOVERNORATE", "REGION" (WEST_BANK/GAZA, from the governorate reference item), "OCCUPATION",
// "CONTRACT_TYPE", "POSTING_SOURCE". Counts postings with publishedAt in [from, to). "SECTOR" is not supported (Appendix C).

public record ComplianceResultView(boolean compliant, List<ComplianceViolationView> violations) {}
public record ComplianceViolationView(String field /* CanonicalJobPosting component name */, String rule, String message) {}
public record StandardJobSchemaView(List<StandardFieldView> fields) {}
public record StandardFieldView(String property, String schemaOrgProperty, String descriptionEn, String descriptionAr,
    boolean requiredForEmployer, boolean requiredForPartner, String validationRule) {}
```

`genderRequirement` is exposed (needed by CVA `JobRequirementProfile`, TD §4.1); `legalJustification` is **not** exposed outside the module.

**Published Language records (owned by the shared kernel, not by BC-07).** `org.jobsite.buildingblocks.sharedkernel.schemaorg` (Foundations §5.2, G-XQ-04). BC-07 uses the following shape; Foundations is the source of truth for the exact record:

```java
public record CanonicalJobPosting(
    String title, String description, Language inLanguage,
    LocalDate datePosted, LocalDate validThrough,
    List<String> employmentType,          // Schema.org values; mapping from ContractType: §7 EmploymentTypeMapping
    String hiringOrganizationName,        // null for employer source (resolved at render time)
    CanonicalLocation jobLocation,        // null when jobLocationType = "TELECOMMUTE"
    String jobLocationType,               // null or "TELECOMMUTE"
    String occupationalCategory,          // OccupationCode value, nullable for partner (G-XQ-39)
    List<String> skills,                  // SkillCode values, may be empty for partner
    String educationRequirements,         // EducationLevel code, nullable
    Integer experienceMinYears, Integer experienceMaxYears,
    BigDecimal baseSalaryMin, BigDecimal baseSalaryMax, String salaryCurrency,
    Integer totalJobOpenings,
    URI url,                              // backlink, required for partner jobs
    String identifier) {}                 // externalJobRef, required for partner jobs
public record CanonicalLocation(String governorate, String locality) {}
```

---

## §10 Commands and queries

Roles: `EMP` = `EMPLOYER_OWNER` or `EMPLOYER_RECRUITER` who is a member of the owning employer (G-XQ-34: both have full posting rights). Commands from users carry the kernel `Actor actor` (Foundations §8 rule 3); system commands use `Actor.system()`. Unauthenticated calls are rejected by the security filter with `COMMON_UNAUTHENTICATED`.

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `CreateJobPosting` | `CreateJobPostingCommand(Actor actor, JobPostingDetails details)` | `Result<JobPostingId>` | `JOB_POSTING_NOT_EMPLOYER_MEMBER`, `JOB_POSTING_VALIDATION_FAILED`, `JOB_POSTING_LOCATION_REQUIRED`, `JOB_POSTING_GENDER_JUSTIFICATION_REQUIRED`, `JOB_POSTING_INVALID_REFERENCE_CODE` | – | EMP |
| `EditJobPosting` | `EditJobPostingCommand(Actor actor, JobPostingId id, JobPostingDetails details, long expectedVersion)` | `Result<Void>` | `JOB_POSTING_NOT_FOUND`, `JOB_POSTING_NOT_OWNER`, `JOB_POSTING_SUSPENDED_LOCKED`, `JOB_POSTING_INVALID_TRANSITION` (ARCHIVED), `JOB_POSTING_VALIDATION_FAILED`, `JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT`, `JOB_POSTING_CONCURRENT_MODIFICATION` | `JobUpdated` if ACTIVE | EMP |
| `PublishJobPosting` | `PublishJobPostingCommand(Actor actor, JobPostingId id)` | `Result<Void>` | `JOB_POSTING_NOT_FOUND`, `JOB_POSTING_NOT_OWNER`, `JOB_POSTING_INVALID_TRANSITION`, `JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT`, `JOB_POSTING_DEADLINE_NOT_IN_FUTURE`, `JOB_POSTING_INACTIVE_TAXONOMY_CODE` | `JobPublished` | EMP |
| `ExtendDeadline` | `ExtendDeadlineCommand(Actor actor, JobPostingId id, LocalDate newDeadline)` | `Result<Void>` | `…NOT_FOUND`, `…NOT_OWNER`, `…SUSPENDED_LOCKED`, `…INVALID_TRANSITION` (EXPIRED → use Renew; ARCHIVED), `JOB_POSTING_DEADLINE_NOT_LATER` | `JobDeadlineExtended` if ACTIVE/PAUSED | EMP |
| `ChangeVisibility` | `ChangeVisibilityCommand(Actor actor, JobPostingId id, VisibilityType type, String audience)` | `Result<Void>` | `…NOT_FOUND`, `…NOT_OWNER`, `…SUSPENDED_LOCKED`, `…INVALID_TRANSITION` (ARCHIVED), `JOB_POSTING_VALIDATION_FAILED` | `JobUpdated(["visibility"])` if ACTIVE | EMP |
| `PauseJobPosting` | `PauseJobPostingCommand(Actor actor, JobPostingId id)` | `Result<Void>` | `…NOT_FOUND`, `…NOT_OWNER`, `…INVALID_TRANSITION` | `JobPaused` | EMP |
| `ResumeJobPosting` | `ResumeJobPostingCommand(Actor actor, JobPostingId id)` | `Result<Void>` | `…NOT_FOUND`, `…NOT_OWNER`, `…SUSPENDED_LOCKED`, `…INVALID_TRANSITION`, `…SCHEMA_ORG_NONCOMPLIANT` | `JobPublished` | EMP |
| `ExpireJobPosting` | `ExpireJobPostingCommand(JobPostingId id)` | `Result<Void>` | `…INVALID_TRANSITION` (ignored by scheduler), `JOB_POSTING_DEADLINE_NOT_PASSED` | `JobExpired` | system (scheduler) |
| `RenewJobPosting` | `RenewJobPostingCommand(Actor actor, JobPostingId id, LocalDate newDeadline, boolean autoClose)` | `Result<Void>` | `…NOT_FOUND`, `…NOT_OWNER`, `…INVALID_TRANSITION`, `…DEADLINE_NOT_IN_FUTURE`, `…SCHEMA_ORG_NONCOMPLIANT`, `…INACTIVE_TAXONOMY_CODE` | `JobPublished` | EMP |
| `ArchiveJobPosting` | `ArchiveJobPostingCommand(Actor actor, JobPostingId id)` | `Result<Void>` | `…NOT_FOUND`, `…NOT_OWNER`, `…SUSPENDED_LOCKED`, `…INVALID_TRANSITION` | `JobArchived` | EMP |
| `SuspendJobPosting` | `SuspendJobPostingCommand(AdminId adminId, JobPostingId id, String reason)` | `Result<Void>` | `…NOT_FOUND`, `JOB_POSTING_REASON_REQUIRED`, `…INVALID_TRANSITION` | `JobSuspended` | ADMIN via BC-14 |
| `ReinstateJobPosting` | `ReinstateJobPostingCommand(AdminId adminId, JobPostingId id)` | `Result<Void>` | `…NOT_FOUND`, `…INVALID_TRANSITION` | `JobPublished` | ADMIN via BC-14 |
| `RemoveJobPosting` | `RemoveJobPostingCommand(AdminId adminId, JobPostingId id, String reason)` | `Result<Void>` | `…NOT_FOUND`, `…REASON_REQUIRED`, `…INVALID_TRANSITION` (only from SUSPENDED; BC-14 suspends first, G-XQ-42) | `JobArchived` | ADMIN via BC-14 |
| `ImportFromPartner` | `ImportFromPartnerCommand(PartnerId partnerId, ExternalJobRef ref, CanonicalJobPosting job, SourceAttribution attribution)` | `Result<ImportOutcome>`; `record ImportOutcome(JobPostingId id, ReimportDecision decision /*null when created*/)` | `…SCHEMA_ORG_NONCOMPLIANT`, `…INACTIVE_TAXONOMY_CODE`, `…INVALID_REFERENCE_CODE`, `JOB_POSTING_PARTNER_POSTING_ARCHIVED` (re-import of ARCHIVED, G-XQ-40) | `JobPublished` / `JobUpdated` / none (silent update) | system (subscriber) |
| `SchedulePostingPauses` | `SchedulePostingPausesCommand(EmployerId employerId)` | `Result<Integer>` (tasks created) | – | – (inserts `employer_pause_task` rows only) | system (#21d subscriber, SAGA-DC-1) |
| `PauseForEmployerDeactivation` | `PauseForEmployerDeactivationCommand(JobPostingId jobPostingId)` | `Result<Void>` | – (`JOB_POSTING_NOT_FOUND` marks the task DONE) | `JobPaused` if the posting was ACTIVE (reason code `EMPLOYER_DEACTIVATED`, actor `SYSTEM`); none otherwise; task → DONE in the same transaction | system (`EmployerPostingPauseWorker`, one posting per transaction) |
| `FlagRetiredTaxonomyCodes` | `FlagRetiredTaxonomyCodesCommand(TaxonomyVersion version, Set<RetiredCodeFlag> retired)` | `Result<Integer>` | – | – | system (subscriber) |
| Query `GetJobPosting` | `GetJobPostingQuery(Actor actor, JobPostingId id)` | `Result<JobPostingDetailsView>` | `…NOT_FOUND`, `…NOT_OWNER` | – | EMP (own), ADMIN |
| Query `ListJobPostings` | `ListJobPostingsQuery(Actor actor, Set<JobPostingStatus> statuses, PostingSourceType source, int page, int size)` | `Result<Page<JobPostingSummaryView>>` | `…NOT_EMPLOYER_MEMBER` | – | EMP (own employer only, US-35 AC1), ADMIN (all, US-57 AC1) |
| Query `GetStatusHistory` | `GetStatusHistoryQuery(Actor actor, JobPostingId id)` | `Result<List<StatusHistoryEntryView>>` | `…NOT_FOUND`, `…NOT_OWNER` | – | EMP (own), ADMIN (US-42 AC2) |
| Query `ListPostingsForAdmin` | `ListPostingsForAdminQuery(Set<JobPostingStatus> statuses, int page, int size)` | `Result<Page<JobPostingAdminSummary>>` | `JOB_POSTING_VALIDATION_FAILED` (size) | – | system (used by `JobPostingAdminReader`) |
| Query `CountPublishedPostings` | `CountPublishedPostingsQuery(String grouping, Instant from, Instant to)` | `Result<List<GroupCountView>>` | `JOB_POSTING_UNSUPPORTED_GROUPING`, `JOB_POSTING_VALIDATION_FAILED` | – | system (used by `JobPostingAdminReader`) |

`Page<T>` is the kernel `org.jobsite.buildingblocks.contracts.Page` (XR-30). `JobPostingSummaryView(UUID id, String title, String status, String sourceType, LocalDate deadline, Instant publishedAt, boolean hasFlaggedCodes)`; `StatusHistoryEntryView(int sequence, String from, String to, Instant at, String actor, UUID actorId, String reason)`.

---

## §11 Persistence

Schema `job_posting`. No foreign keys to other schemas (employer, partner, taxonomy referenced by ID/code only).

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `job_posting` | `id uuid`, `source_type varchar(16) not null`, `employer_id uuid null`, `partner_id uuid null`, `external_job_ref varchar(255) null`, `source_name varchar(255) null`, `backlink_url varchar(2048) null`, `hiring_organization_name varchar(255) null` (partner only), `title varchar(200) not null`, `title_language varchar(8) not null`, `summary text not null`, `summary_language varchar(8) not null`, `occupation_code varchar(64) null`, `contract_type varchar(32) null`, `education_level varchar(64) null`, `experience_min int null`, `experience_max int null`, `work_arrangement varchar(16) not null`, `location_governorate varchar(64) null`, `location_locality varchar(128) null`, `gender_requirement varchar(16) not null default 'ANY'`, `gender_justification text null`, `headcount int not null`, `salary_min numeric(12,2) null`, `salary_max numeric(12,2) null`, `salary_currency char(3) null`, `deadline_date date not null`, `auto_close boolean not null`, `visibility varchar(16) not null`, `visibility_audience varchar(255) null`, `external_link varchar(2048) null`, `status varchar(16) not null`, `published_at timestamptz null`, `created_at timestamptz not null`, `updated_at timestamptz not null`, `version bigint not null` | `id` | `uq_job_posting_partner_ref (partner_id, external_job_ref) where source_type='PARTNER'`; `ix_job_posting_employer_status (employer_id, status)`; `ix_job_posting_expiry (status, auto_close, deadline_date)`; `ix_job_posting_status_published (status, published_at)` (admin list/counts); check `source_type in ('EMPLOYER','PARTNER')`; check `(source_type='EMPLOYER') = (employer_id is not null)` |
| `job_posting_skill` | `job_posting_id uuid not null` (FK → `job_posting.id` on delete cascade), `skill_code varchar(64) not null`, `importance varchar(16) not null` | `(job_posting_id, skill_code)` | `ix_job_posting_skill_code (skill_code)` (taxonomy flagging) |
| `job_posting_language` | `job_posting_id uuid not null` (FK), `language varchar(8) not null`, `level_code varchar(32) not null` | `(job_posting_id, language)` | – |
| `job_posting_status_history` | `job_posting_id uuid not null` (FK), `sequence int not null`, `from_status varchar(16) null`, `to_status varchar(16) not null`, `at timestamptz not null`, `actor varchar(16) not null`, `actor_id uuid null`, `reason text null` | `(job_posting_id, sequence)` | insert-only (no UPDATE/DELETE grants for the app role) |
| `job_posting_flagged_code` | `job_posting_id uuid not null` (FK), `code_type varchar(16) not null`, `code varchar(64) not null`, `retired_in_version bigint not null` (kernel `TaxonomyVersion` is `long`, XR-24), `flagged_at timestamptz not null` | `(job_posting_id, code_type, code)` | – |
| `outbox` | per 00-Shared-Foundations §6: `id uuid`, `aggregate_type varchar(64)`, `aggregate_id varchar(64)`, `event_type varchar(128)`, `event_version int`, `payload jsonb`, `occurred_at timestamptz`, `correlation_id uuid`, `causation_id uuid null`, `partition_key varchar(128)`, `published_at timestamptz null` | `id` | `ix_outbox_unpublished (published_at) where published_at is null` |
| `inbox` | `event_id uuid`, `event_type varchar(128)`, `received_at timestamptz`, `processed_at timestamptz null`, `status varchar(16) not null default 'PROCESSED'` (`PROCESSED`, `REJECTED`), `reject_code varchar(64) null`, `reject_message text null` (G-XQ-41; error code + message only, no payload copy) | `event_id` | `ix_inbox_rejected (status) where status='REJECTED'` (ops dashboard) |
| `employer_pause_task` (SAGA-DC-1) | `employer_id uuid not null`, `job_posting_id uuid not null`, `status varchar(8) not null` (`PENDING`, `DONE`), `attempts int not null default 0`, `created_at timestamptz not null`, `done_at timestamptz null` | `(employer_id, job_posting_id)` | `ix_pause_task_pending (created_at) where status = 'PENDING'` |


**Flyway** `V1__job_posting_init.sql`: create schema → `job_posting` → child tables with FKs → history → flagged codes → outbox → inbox → indexes/checks. `V2__employer_pause_task.sql` (SAGA-DC-1). Further changes are additive `V3__…`. Application property `jobsite.jobposting.employer-pause.delay=PT1S`.

**Repository:** `JobPostingRepository` (domain): `Optional<JobPosting> findById(JobPostingId)`, `Optional<JobPosting> findByPartnerRef(PartnerId, ExternalJobRef)`, `List<JobPostingId> findActiveIdsByEmployer(EmployerId)`, `List<JobPostingId> findExpiryDue(LocalDate today, int limit)`, `List<JobPostingId> findUsingCodes(CodeType, Set<String> codes)`, `void save(JobPosting)` (writes aggregate + pulled events to `outbox` in the same transaction). Read side (`infrastructure.persistence.JobPostingAdminQueries`, JDBC): `page(statuses, page, size)`, `countPublishedBy(grouping, from, to)`.

---

## §12 REST endpoints

Base: `/api/v1/job-postings`. JSON camelCase. Errors: RFC 7807 `application/problem+json` with `code`. Moderation commands and admin reports are **not** exposed here; BC-14 calls `JobPostingModerationApi` / `JobPostingAdminReader`. `JobPostingSchemaCompliance` is in-process only (BC-08); BC-08 exposes the schema to partners.

| Method | Path | Role | Request DTO | Response DTO | Success | Errors (status → code) |
|---|---|---|---|---|---|---|
| POST | `/api/v1/job-postings` | EMP | `JobPostingRequest` | `JobPostingResponse` | 201 + `Location` | 400 `JOB_POSTING_VALIDATION_FAILED` / `…LOCATION_REQUIRED` / `…GENDER_JUSTIFICATION_REQUIRED` / `…INVALID_REFERENCE_CODE`; 401 `COMMON_UNAUTHENTICATED`; 403 `JOB_POSTING_NOT_EMPLOYER_MEMBER` |
| GET | `/api/v1/job-postings` | EMP, ADMIN | query `status`, `source`, `page`, `size` | `Page<JobPostingSummaryResponse>` | 200 | 403 `…NOT_EMPLOYER_MEMBER` |
| GET | `/api/v1/job-postings/{id}` | EMP (own), ADMIN | – | `JobPostingResponse` | 200 | 404 `…NOT_FOUND`; 403 `…NOT_OWNER` |
| PUT | `/api/v1/job-postings/{id}` | EMP (own) | `JobPostingRequest` + `If-Match: <version>` | `JobPostingResponse` | 200 | 400 validation codes; 403 `…NOT_OWNER`; 404; 409 `…SUSPENDED_LOCKED` / `…INVALID_TRANSITION` / `…CONCURRENT_MODIFICATION`; 422 `…SCHEMA_ORG_NONCOMPLIANT` |
| POST | `/api/v1/job-postings/{id}/publish` | EMP (own) | – | `JobPostingResponse` | 200 | 403; 404; 409 `…INVALID_TRANSITION`; 422 `…SCHEMA_ORG_NONCOMPLIANT` (with `violations[]`) / `…DEADLINE_NOT_IN_FUTURE` / `…INACTIVE_TAXONOMY_CODE` |
| POST | `/api/v1/job-postings/{id}/pause` | EMP (own) | – | `JobPostingResponse` | 200 | 403; 404; 409 `…INVALID_TRANSITION` |
| POST | `/api/v1/job-postings/{id}/resume` | EMP (own) | – | `JobPostingResponse` | 200 | 403; 404; 409 `…SUSPENDED_LOCKED` / `…INVALID_TRANSITION`; 422 `…SCHEMA_ORG_NONCOMPLIANT` |
| POST | `/api/v1/job-postings/{id}/renew` | EMP (own) | `RenewRequest(LocalDate newDeadline, boolean autoClose)` | `JobPostingResponse` | 200 | 403; 404; 409 `…INVALID_TRANSITION`; 422 `…DEADLINE_NOT_IN_FUTURE` / `…SCHEMA_ORG_NONCOMPLIANT` |
| POST | `/api/v1/job-postings/{id}/archive` | EMP (own) | – | `JobPostingResponse` | 200 | 403; 404; 409 `…SUSPENDED_LOCKED` / `…INVALID_TRANSITION` |
| PUT | `/api/v1/job-postings/{id}/deadline` | EMP (own) | `ExtendDeadlineRequest(LocalDate newDeadline)` | `JobPostingResponse` | 200 | 403; 404; 409 `…SUSPENDED_LOCKED` / `…INVALID_TRANSITION`; 422 `…DEADLINE_NOT_LATER` |
| PUT | `/api/v1/job-postings/{id}/visibility` | EMP (own) | `VisibilityRequest(String type, String audience)` | `JobPostingResponse` | 200 | 400 `…VALIDATION_FAILED`; 403; 404; 409 |
| GET | `/api/v1/job-postings/{id}/status-history` | EMP (own), ADMIN | – | `List<StatusHistoryEntryResponse>` | 200 | 403; 404 |

`JobPostingRequest` mirrors `JobPostingDetails`: `title, titleLanguage, summary, summaryLanguage, occupationCode, requiredSkills[{skillCode, importance}], contractType, educationLevel, experienceMin, experienceMax, workArrangement, governorate, locality, genderRequirement, genderJustification, headcount, languageRequirements[{language, levelCode}], salaryMin, salaryMax, salaryCurrency, deadline, autoClose, visibility, visibilityAudience, externalLink`. `JobPostingResponse` = request fields + `id, status, sourceType, sourceName, backlinkUrl, publishedAt, version, flaggedCodes[]`.

---

## §13 Test cases

### §13.1 Unit (domain; pure, no I/O)

| ID | Given | When | Then |
|---|---|---|---|
| T-BC07-U01 | all 36 (from,to) status pairs × actor types | `JobPostingStatusTransitions.isAllowed` | true exactly for the §5.2 table |
| T-BC07-U02 | DRAFT posting, compliant, deadline tomorrow, codes active | `publish` by owner | status ACTIVE, `publishedAt` set, history +1 (DRAFT→ACTIVE, EMPLOYER), `JobPublished` recorded |
| T-BC07-U03 | DRAFT posting missing a Schema.org required field | `publish` | `JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT` with violation list; status DRAFT; no event |
| T-BC07-U04 | DRAFT posting with deadline = today | `publish` | `JOB_POSTING_DEADLINE_NOT_IN_FUTURE` |
| T-BC07-U05 | DRAFT posting with a retired skill code | `publish` | `JOB_POSTING_INACTIVE_TAXONOMY_CODE` |
| T-BC07-U06 | ACTIVE posting of employer A | `edit` with actor employer B | `JOB_POSTING_NOT_OWNER` |
| T-BC07-U07 | ACTIVE posting, deadline 2026-12-31 | `extendDeadline(2026-12-15)` | `JOB_POSTING_DEADLINE_NOT_LATER`; same date → same error |
| T-BC07-U08 | ACTIVE posting | `extendDeadline(later)` | deadline updated, `JobDeadlineExtended(newDeadline)` |
| T-BC07-U09 | ACTIVE posting | `changeVisibility(TARGETED, "")` | `JOB_POSTING_VALIDATION_FAILED`; `(PRIVATE, null)` → ok, `JobUpdated(["visibility"])` |
| T-BC07-U10 | ACTIVE, autoClose, deadline yesterday | `expire` | EXPIRED, history actor SYSTEM, `JobExpired(expiredAt)` |
| T-BC07-U11 | ACTIVE, deadline tomorrow | `expire` | `JOB_POSTING_DEADLINE_NOT_PASSED` |
| T-BC07-U12 | EXPIRED posting | `renew(newDeadline future)` | ACTIVE, `JobPublished`; renew with past date → `…DEADLINE_NOT_IN_FUTURE` |
| T-BC07-U13 | ACTIVE posting | `suspend(admin, " ")` | `JOB_POSTING_REASON_REQUIRED` |
| T-BC07-U14 | ACTIVE posting | `suspend(admin, "policy")` | SUSPENDED, history (ADMIN, adminId, reason), `JobSuspended(reason, moderatorId)` |
| T-BC07-U15 | SUSPENDED posting | `resume` / `edit` / `extendDeadline` / `archive` by owner | `JOB_POSTING_SUSPENDED_LOCKED`; state unchanged |
| T-BC07-U16 | SUSPENDED posting | `reinstate(admin)` | ACTIVE, `JobPublished` |
| T-BC07-U17 | SUSPENDED posting | `remove(admin, reason)` | ARCHIVED, `JobArchived`; `remove` from ACTIVE → `…INVALID_TRANSITION` |
| T-BC07-U18 | ARCHIVED posting | any command | `…INVALID_TRANSITION` |
| T-BC07-U19 | any sequence of 5 transitions | after each | history length = transitions + 1, sequences contiguous, earlier entries unchanged |
| T-BC07-U20 | `WorkFormat(PHYSICAL, null)` / `(ONLINE, location)` | construct | invalid / invalid; `(HYBRID, location)` valid |
| T-BC07-U21 | `GenderRequirement(FEMALE, null)` | construct | invalid; `(ANY, null)` valid |
| T-BC07-U22 | `Headcount(0)`, `SalaryRange(min 5000, max 3000)` | construct | invalid |
| T-BC07-U23 | create with missing required field (e.g. contractType) | `JobPosting.create` | `JOB_POSTING_VALIDATION_FAILED` naming the field (Draft too) |
| T-BC07-U24 | compliant canonical job, partner source, attribution | `JobPostingFactory.fromPartnerImport` | ACTIVE, source PARTNER with attribution, history null→ACTIVE (PARTNER_IMPORT), `JobPublished(employerId=null, postingSource=PARTNER)` |
| T-BC07-U25 | partner import without backlink / without identifier | factory | invalid (INV-BC07-09) |
| T-BC07-U26 | PARTNER posting | `edit` with actor EMPLOYER | `JOB_POSTING_NOT_OWNER` |
| T-BC07-U27 | ACTIVE posting | `pauseBySystem` | PAUSED, actor SYSTEM, `JobPaused`; on PAUSED → no-op, no event |
| T-BC07-U28 | posting using skill S | `flagRetiredCodes({S})` twice | `flaggedCodes` contains S once; `requiredSkills` still contains S |
| T-BC07-U29 | `SchemaOrgCompliance` (PARTNER_SOURCE) with each required field of the §7 table removed in turn | `check` | one violation naming that field; with EMPLOYER_SOURCE, missing `hiringOrganizationName`, `url`, `identifier` → no violation |
| T-BC07-U30 | ACTIVE posting | `edit` making it non-compliant | `…SCHEMA_ORG_NONCOMPLIANT`; edit in DRAFT making a field invalid but present → allowed only if required fields valid |
| T-BC07-U31 | each `ContractType` value; Schema.org values `INTERN`, `CONTRACTOR`, `TEMPORARY` | `EmploymentTypeMapping.toSchemaOrg` / `fromSchemaOrg` | FULL_TIME→FULL_TIME, PART_TIME→PART_TIME, TRAINING→INTERN, PROJECT_BASED→CONTRACTOR; INTERN→TRAINING, CONTRACTOR→PROJECT_BASED, TEMPORARY→empty (G-XQ-38) |
| T-BC07-U32 | partner canonical job without occupation, skills, education; and one with an inactive skill code | `fromPartnerImport` | first: ACTIVE with empty structured fields; second: `…INACTIVE_TAXONOMY_CODE` (G-XQ-39) |
| T-BC07-U33 | `PartnerReimportPolicy` for every status × (validThrough future / past) | `decide` | ACTIVE→UPDATE_WITH_EVENT; EXPIRED+future→RENEW; EXPIRED+past→UPDATE_SILENT; PAUSED/SUSPENDED→UPDATE_SILENT; ARCHIVED→REJECT (G-XQ-40) |
| T-BC07-U34 | ACTIVE posting, edit changing only `locality` | `edit` | `JobUpdated(changedFields=["location"])` (XR-43) |

### §13.2 Application (handlers with port test doubles; in-memory repository; event capture)

| ID | Scenario | Expected |
|---|---|---|
| T-BC07-A01 | `CreateJobPostingHandler`, membership stub returns employer E | posting saved in DRAFT with `EmployerSource(E)`; no outbox event |
| T-BC07-A02 | `CreateJobPostingHandler`, membership stub empty | `JOB_POSTING_NOT_EMPLOYER_MEMBER`; nothing saved |
| T-BC07-A03 | `PublishJobPostingHandler`, taxonomy stub all active, clock 2026-11-28 | `JobPublished` in captured events with typed `employerId=E`, `postingSource=EMPLOYER`, `deadline` |
| T-BC07-A04 | `PublishJobPostingHandler`, taxonomy stub marks skill inactive | `JOB_POSTING_INACTIVE_TAXONOMY_CODE`; no event |
| T-BC07-A05 | `EditJobPostingHandler` on ACTIVE posting changing title and salary | `JobUpdated(changedFields=[title, salaryRange])` |
| T-BC07-A06 | `EditJobPostingHandler` on PAUSED posting | saved; no event |
| T-BC07-A07 | `EditJobPostingHandler` with stale `expectedVersion` | `JOB_POSTING_CONCURRENT_MODIFICATION` |
| T-BC07-A08 | `JobExpiryScheduler` with 3 due ACTIVE postings, 1 not autoClose, 1 PAUSED past deadline | exactly 3 `JobExpired`; the others untouched |
| T-BC07-A09 | `ImportFromPartnerHandler`, unknown ref | new ACTIVE posting, `JobPublished` |
| T-BC07-A10 | `ImportFromPartnerHandler`, known ref, ACTIVE, title changed | same `jobPostingId`, fields updated, `JobUpdated(["title"])`; identical content → no event |
| T-BC07-A11 | `JobImportedFromPartnerSubscriber`, non-compliant canonical job | `…SCHEMA_ORG_NONCOMPLIANT`, nothing saved, inbox row `REJECTED` with `reject_code`, metric incremented (G-XQ-41) |
| T-BC07-A12 | #21d for an employer with 3 ACTIVE, 1 DRAFT, 1 SUSPENDED; then the worker; then #21d redelivered (new `eventId`) | 3 tasks, no posting changed by the handler; each worker run pauses exactly one posting per transaction (repository spy) with actor `SYSTEM`; 3 `JobPaused` in total, others unchanged; redelivery creates no task and no event (T-SAGA-AccountDeactivationCascade-05) |
| T-BC07-A13 | `FlagRetiredTaxonomyCodesHandler` with changes `{SKILL S RETIRED, SKILL T RENAMED, REFERENCE_ITEM X RETIRED}` | postings using S flagged; T and X ignored; no events |
| T-BC07-A14 | `JobPostingModerationApi.suspend` → `reinstate` | `JobSuspended` then `JobPublished`; history entries ADMIN |
| T-BC07-A15 | `GetStatusHistory` as other employer's member | `JOB_POSTING_NOT_OWNER`; as ADMIN → list |
| T-BC07-A16 | `ListJobPostings` as EMP | only own employer's postings, with status |
| T-BC07-A17 | `JobPostingReader.findSchemaOrgJsonLd` on ACTIVE+PUBLIC / PRIVATE / PAUSED | JSON-LD with `@type: JobPosting` and `employmentType` per mapping / empty / empty |
| T-BC07-A18 | `JobPostingSchemaCompliance.check` with a partner canonical job missing `url` and `validThrough` | `compliant=false`, 2 violations (`url`, `validThrough`); `standardSchema()` lists every `CanonicalJobPosting` component with `requiredForPartner` true for exactly the §7 partner set |
| T-BC07-A19 | `ImportFromPartnerHandler`, known ref, EXPIRED, `validThrough` in the future | ACTIVE, history EXPIRED→ACTIVE (PARTNER_IMPORT), `JobPublished` (G-XQ-40) |
| T-BC07-A20 | `ImportFromPartnerHandler`, known ref, SUSPENDED (and PAUSED) | fields updated, status unchanged, no event |
| T-BC07-A21 | `ImportFromPartnerHandler`, known ref, ARCHIVED | `JOB_POSTING_PARTNER_POSTING_ARCHIVED`; inbox `REJECTED` |
| T-BC07-A22 | BC-14 remove flow: `suspend` then `remove` on an ACTIVE posting | events in order `JobSuspended`, `JobArchived`; 2 ADMIN history entries (G-XQ-42) |
| T-BC07-A23 | `JobPostingAdminReader.list({SUSPENDED}, 0, 20)` with 3 SUSPENDED of 10 | `Page(items=3, page=0, size=20, totalItems=3)`, employer and partner postings included |
| T-BC07-A24 | `JobPostingAdminReader.statusHistory(id)` / unknown id | ordered entries / empty list |
| T-BC07-A25 | `countPublished("GOVERNORATE", from, to)` with 4 postings in range (2 Ramallah, 2 Gaza) and 1 outside; `"REGION"` (taxonomy stub: Ramallah→WEST_BANK, Gaza→GAZA); `"SECTOR"`; `from >= to` | `[Ramallah 2, Gaza 2]`; `[WEST_BANK 2, GAZA 2]`; `JOB_POSTING_UNSUPPORTED_GROUPING`; `JOB_POSTING_VALIDATION_FAILED` |
| T-BC07-A26 | `CreateJobPostingHandler` with kernel `Actor` (role EMPLOYER_RECRUITER) | membership looked up by `actor.userAccountId()`; posting created (G-XQ-34) |
| T-BC07-A27 | 3 pause tasks; the worker fails after the first (repository double throws once) | worker restarted | remaining 2 postings paused; 3 `JobPaused` in total; the failing task has `attempts = 1` (T-SAGA-AccountDeactivationCascade-06) |
| T-BC07-A28 | a pause task whose posting is already PAUSED by the employer | worker run | task DONE; no `JobPaused`; a task failing 3 times logs one WARN |
| T-BC07-A29 | `TaxonomyCodeChecker` stub with the BC-02 `LANGUAGE_LEVEL` seed | `CreateJobPosting` with `languageRequirements=[{AR, NATIVE}, {EN, FLUENT}]`; with `{EN, C1}` | created; `JOB_POSTING_INVALID_REFERENCE_CODE` naming `languageRequirements[0].levelCode` (CX-04) |
| T-BC07-A30 | `JobPostingAdminReader.list(Set.of(), -1, 20)`, `(…, 0, 0)`, `(…, 0, 101)`; `findById` result | call | `IllegalArgumentException` ×3 (CX-05); `JobPostingView.jobPostingId()` is a `JobPostingId`, `employerId()` an `EmployerId`, `partnerId()` null for an employer posting (CX-06) |

### §13.3 Integration (Testcontainers PostgreSQL + Flyway)

| ID | Scenario | Expected |
|---|---|---|
| T-BC07-I01 | Flyway V1 on empty DB | schema `job_posting` with all tables, `outbox`, `inbox` (incl. `status`, `reject_code`); no FK to other schemas (query `information_schema`) |
| T-BC07-I02 | save + load posting with skills, languages, history, flags | round-trip equal (all VOs) |
| T-BC07-I03 | publish in one transaction | `job_posting.status=ACTIVE` and one `outbox` row `JobPublished` committed together; forced rollback → neither |
| T-BC07-I04 | two postings with same `(partner_id, external_job_ref)` | second insert fails on `uq_job_posting_partner_ref` |
| T-BC07-I05 | same `JobImportedFromPartner` `eventId` delivered twice | one posting, one `JobPublished` row, inbox has one row |
| T-BC07-I06 | concurrent edits with same version | one succeeds, one gets `JOB_POSTING_CONCURRENT_MODIFICATION` |
| T-BC07-I07 | `findExpiryDue` | uses `ix_job_posting_expiry`; returns only ACTIVE + autoClose + past deadline |
| T-BC07-I08 | REST `POST /publish` with MockMvc + security | 200 for owner, 403 for other employer, 401 `COMMON_UNAUTHENTICATED` without auth, 422 problem+json with `code` and `violations` for non-compliant |
| T-BC07-I09 | rejected #35 (non-compliant) | no `job_posting` row, no outbox row; inbox row committed with `status=REJECTED` |
| T-BC07-I10 | `JobPostingAdminQueries.countPublishedBy` on 1 000 rows | correct counts; plan uses `ix_job_posting_status_published` |
| T-BC07-I11 | ArchUnit | `org.jobsite.jobposting.contracts..` depends only on `buildingblocks.contracts`, `buildingblocks.sharedkernel..` and `buildingblocks.domain.{Result, Error, ErrorKind}`; no `contracts.schema` package exists; event records are in `contracts.events` and use typed IDs |
| T-BC07-I12 | outbox payload JSON of `JobPublished` | IDs serialized as plain UUID strings (typed IDs on the wire, Foundations §3.8) |
| T-BC07-I13 | #21d inbox transaction with a forced failure after the task insert; then a successful run; two worker instances concurrently | no task rows after the rollback; after success 3 tasks; with two instances each posting paused exactly once (`SKIP LOCKED`) and one outbox `JobPaused` per posting |

---

## §14 Acceptance

### §14.1 Worked slice: Publish a job posting

1. `POST /api/v1/job-postings/{id}/publish` → `JobPostingController.publish(id)`; `CurrentUser.actor()` gives `Actor(userAccountId, {EMPLOYER_OWNER}, …, USER)`.
2. Controller builds `PublishJobPostingCommand(actor, JobPostingId(id))` and calls `CommandBus.send`.
3. `PublishJobPostingHandler` (one transaction, K-41): `OwnershipCheck.resolveEmployer(actor)` → `EmployerMembershipPort.findByUserAccountId(actor.userAccountId())` → `EmployerId E` (else `JOB_POSTING_NOT_EMPLOYER_MEMBER`).
4. `JobPostingRepository.findById(id)` (else `JOB_POSTING_NOT_FOUND`).
5. `posting.publish(new StatusActor(EMPLOYER, actor.userAccountId().value()), clock.instant(), today, schemaOrgCompliance, taxonomyCodeChecker)`:
   - ownership: `source` is `EmployerSource(E)` (else `JOB_POSTING_NOT_OWNER`);
   - transition DRAFT→ACTIVE allowed (else `JOB_POSTING_INVALID_TRANSITION`);
   - `schemaOrgCompliance.check(mapper.toCanonical(this), EMPLOYER_SOURCE)` compliant (else 422 with violations); `employmentType` from `EmploymentTypeMapping`;
   - `deadline.date > today`; occupation + skills active;
   - sets `status=ACTIVE`, `publishedAt`, appends `StatusHistoryEntry(n, DRAFT, ACTIVE, now, EMPLOYER, userAccountId, null)`, records `JobPublished(JobPostingId, EmployerId E, EMPLOYER, now, deadline)`.
6. `repository.save(posting)` updates `job_posting`, inserts history row, and inserts the `outbox` row (`eventType=JobPublished`, `partition_key=id`, envelope per TD §2.1) in the same transaction.
7. Commit → outbox relay publishes; BC-09, BC-12, BC-11, BC-10 consume (TD §16.3, Event Map #22). Response 200 `JobPostingResponse(status=ACTIVE)`.
Tests: T-BC07-U02–U05, A03–A04, I03, I08.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC07-01 | `POST /job-postings` accepts every structured-form field (title, summary, skills, contract type, education, deadline + autoClose, work format + location, gender, headcount, languages with proficiency, optional external link) and returns them on GET. | US-36 AC1 |
| AC-BC07-02 | Missing or invalid required fields are rejected with 400 and field-level errors, also for Draft; a valid posting is saved with status DRAFT. | US-36 AC2 |
| AC-BC07-03 | Publishing a valid DRAFT sets status ACTIVE and writes exactly one `JobPublished` (#22) to the outbox. | US-36 AC3 |
| AC-BC07-04 | Occupation, skills and education must be taxonomy / reference codes; an inactive code blocks publish with `JOB_POSTING_INACTIVE_TAXONOMY_CODE`. | US-37 AC1 (selection UI: BC-02) |
| AC-BC07-05 | A posting that fails `SchemaOrgCompliance` (required set of §7, G-XQ-38) cannot be published, resumed, renewed or kept non-compliant by edit; the response is 422 with a readable `violations[]` list. | US-37 AC2 |
| AC-BC07-06 | `JobPostingReader.findSchemaOrgJsonLd` returns valid Schema.org JobPosting JSON-LD for ACTIVE + PUBLIC postings, with `employmentType` mapped per G-XQ-38 (rendered on public pages by BC-12). | US-37 AC3 |
| AC-BC07-07 | Only members of the owning employer can edit; other employers get 403 `JOB_POSTING_NOT_OWNER`. | US-39 AC1 |
| AC-BC07-08 | Extending the deadline to a later date succeeds and emits `JobDeadlineExtended` (#24) in the same transaction (so BC-12 updates the listing); an earlier/equal date is rejected. | US-39 AC2 |
| AC-BC07-09 | Visibility can be set to PUBLIC, PRIVATE or TARGETED (with audience). | US-39 AC3 |
| AC-BC07-10 | Editing an ACTIVE posting emits `JobUpdated` (#23) with `changedFields` from the §8.1 vocabulary (incl. `location`). | US-39 AC4 |
| AC-BC07-11 | With autoClose on, the scheduler moves an ACTIVE posting whose deadline passed to EXPIRED and emits `JobExpired` (#26). | US-40 AC1 |
| AC-BC07-12 | `JobExpired` (#26) is published for every expiry so BC-15 can notify the employer with a Renew option. | US-40 AC2 (message: BC-15) |
| AC-BC07-13 | Renewing an EXPIRED posting with a future deadline makes it ACTIVE and emits `JobPublished` (#22). | US-40 AC3 |
| AC-BC07-14 | The status set is exactly DRAFT, ACTIVE, PAUSED, EXPIRED, ARCHIVED, SUSPENDED; SUSPENDED is set and lifted only through `JobPostingModerationApi`. | US-41 AC1 |
| AC-BC07-15 | Any transition not in §5.2 is rejected with 409 `JOB_POSTING_INVALID_TRANSITION` and a message. | US-41 AC2 |
| AC-BC07-16 | Leaving ACTIVE to PAUSED/EXPIRED/ARCHIVED/SUSPENDED always emits #25/#26/#27/#28, and `JobPostingView.searchable` is false for those statuses (consumers hide them). | US-41 AC3 |
| AC-BC07-17 | An employer cannot resume, edit, extend, or archive a SUSPENDED posting (409 `JOB_POSTING_SUSPENDED_LOCKED`); only `reinstate` returns it to ACTIVE. | US-41 AC4 |
| AC-BC07-18 | Every status change stores old status, new status, timestamp and actor (EMPLOYER/SYSTEM/ADMIN/PARTNER_IMPORT + id). | US-42 AC1 |
| AC-BC07-19 | `GET …/status-history` is read-only (no write endpoint exists) and is available to the owning employer and ADMIN. | US-42 AC2 |
| AC-BC07-20 | Partner postings use the same state machine, compliance check and events as employer postings. | US-51 AC3 |
| AC-BC07-21 | Every partner posting stores `SourceAttribution(sourceName, backlinkUrl)` and exposes both via `JobPostingView`. | US-51 AC1–2 (tagging: BC-08; display: BC-12) |
| AC-BC07-22 | ADMIN can list postings of any status and read each posting's status history (`GET /job-postings` as ADMIN and `JobPostingAdminReader.list` / `statusHistory` for BC-14). | US-57 AC1 |
| AC-BC07-23 | `suspend` and `remove` require a non-blank reason (`JOB_POSTING_REASON_REQUIRED`); `remove` is accepted only from SUSPENDED, so an admin removal of an active job is suspend (#28) then remove (#27). | US-57 AC2, G-XQ-42 |
| AC-BC07-24 | `suspend` sets SUSPENDED and emits `JobSuspended(reason, moderatorId)` (#28) in the same transaction; the employer cannot resume it. | US-57 AC3 |
| AC-BC07-25 | Every moderation transition is recorded in status history with actor ADMIN, adminId and reason. | US-57 AC4 (audit log itself: BC-14) |
| AC-BC07-26 | `GET /job-postings` for an employer member lists only that employer's postings with their status. | US-35 AC1 (match count: BC-11, composed by the front-end) |
| AC-BC07-27 | On `EmployerDeactivated` (#21d) all ACTIVE postings of the employer become PAUSED (actor SYSTEM), each emitting `JobPaused`. `EmployerReactivated` (#51) resumes nothing. | TD §8.1 INV 9, Event Map #21d, G-EV-04 |
| AC-BC07-28 | On `TaxonomyUpdated` (#36), postings using a retired SKILL/OCCUPATION code are flagged and keep the code. | US-56 AC2, TD §8.1 INV 7 |
| AC-BC07-29 | Duplicate delivery of #35, #21d or #36 has no additional effect (inbox). | TD §2 rule 5 |
| AC-BC07-30 | `JobPostingSchemaCompliance.check` returns the same verdict for a partner canonical job as the import path in BC-07, and `standardSchema()` lists every standard field with Schema.org property, AR/EN description, required flags and validation rule. | US-50 AC1 (data for BC-08), FR-56, G-XQ-04 |
| AC-BC07-31 | `JobPostingAdminReader.countPublished` returns counts of postings published in `[from, to)` grouped by GOVERNORATE, REGION, OCCUPATION, CONTRACT_TYPE or POSTING_SOURCE; any other grouping fails with `JOB_POSTING_UNSUPPORTED_GROUPING`. | XR-17, G-XQ-10 (BC-14 reports) |
| AC-BC07-32 | Re-import of a known partner ref follows G-XQ-40: ACTIVE → update (+#23 if changed); EXPIRED with future `validThrough` → renew (#22); PAUSED/SUSPENDED → silent update; ARCHIVED → rejected. | G-XQ-40, US-51 AC3 |
| AC-BC07-33 | A #35 that JP cannot apply leaves no posting change and is recorded as an inbox row with `status=REJECTED` and an error code, visible to operations; no event is sent back to BC-08. | G-XQ-41 |
| AC-BC07-35 | The #21d handler only records one pause task per ACTIVE posting; each posting is paused in its own transaction by `EmployerPostingPauseWorker`. A crash leaves the remaining tasks for the next run, and a redelivered #21d adds no task. | Saga §8 (SAGA-DC-1), TD §8.1 INV 9 |
| AC-BC07-36 | Every language requirement's `levelCode` must be an active BC-02 `LANGUAGE_LEVEL` code (`BASIC`, `INTERMEDIATE`, `ADVANCED`, `FLUENT`, `NATIVE`); otherwise create/edit/publish/import fails with `JOB_POSTING_INVALID_REFERENCE_CODE`. | US-37 AC1, CX-04 |
| AC-BC07-34 | Partner postings may omit occupation, skills, contract type and education; codes that are present must be active. `ContractType` maps to Schema.org `employmentType` as FULL_TIME→FULL_TIME, PART_TIME→PART_TIME, TRAINING→INTERN, PROJECT_BASED→CONTRACTOR. | G-XQ-38, G-XQ-39 |

---

## Appendix A — Open questions

All G0 decisions are applied. No question remains open.

| ID | Question | Type | Proposed default | Affects |
|---|---|---|---|---|
| BC07-Q01 | Where does the Published Language (`CanonicalJobPosting`, `StandardJobSchema`, `SchemaOrgCompliance`) live? TD §8.2/§10.2 says the spec is "shared" but names no owner. | CLOSED | (original) In `org.jobsite.jobposting.contracts.schema`. | BC-07, BC-08, 00-Shared-Foundations |
| | **Resolution: G-XQ-04** — records in `buildingblocks.sharedkernel.schemaorg`; compliance in BC-07 domain, exposed as `JobPostingSchemaCompliance` in `contracts.api`; `contracts.schema` dropped. | | | |
| BC07-Q02 | `JobPublished`/`JobUpdated` carry IDs only, but BC-12 needs title, location, salary, skills… to index. Event Map §6 lists no JD → JP call. | CLOSED | BC-12's subscriber calls `JobPostingReader.findById`. | BC-07, BC-12, Event Map |
| | **Resolution: G-XQ-06** — read-through call accepted; JD → JP `JobPostingReader` is in Event Map §6. | | | |
| BC07-Q03 | Which Schema.org JobPosting properties are *required* for compliance, and how do `ContractType` values map to Schema.org `employmentType`? | CLOSED | Required set + mapping as in §7. | BC-07, BC-08, BC-05 |
| | **Resolution: G-XQ-38** — default accepted (§7 table; `EmploymentTypeMapping`). | | | |
| BC07-Q04 | Which structured-form fields are *required* (US-36 AC2), and length limits? | CLOSED | As in §7 "Required fields"; title ≤ 200, summary ≤ 10 000. | BC-07 |
| | **Resolution: §G.4 (accepted en bloc)** — default accepted. | | | |
| BC07-Q05 | For partner postings, are occupation / skills / contract type / education required? | CLOSED | Optional for `PartnerSource`; active codes if present. | BC-07, BC-08, BC-09 |
| | **Resolution: G-XQ-39** — optional; CVA may fill only empty fields (occupation, experienceRange) in its own `inferredFields`, never in the posting. | | | |
| BC07-Q06 | What is the "audience" of `TARGETED` visibility (FR-57)? | CLOSED | Free label; PRIVATE and TARGETED not searchable in Phase 1. | BC-07, BC-12, BC-11 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC07-Q07 | TD §8.1 INV 7 says retired codes are "flagged" but names no field/event. | CLOSED | `flaggedCodes`; no event. | BC-07 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC07-Q08 | In which time zone does a deadline date "pass", and how often does the scheduler run? | CLOSED | `Asia/Hebron`; hourly. | BC-07 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC07-Q09 | Partner re-import of a known ref when the posting is EXPIRED, PAUSED, SUSPENDED or ARCHIVED? | CLOSED | As in `PartnerReimportPolicy`. | BC-07, BC-08 |
| | **Resolution: G-XQ-40** — JP decides new vs update; EXPIRED + future validThrough → renew; PAUSED/SUSPENDED → silent update; ARCHIVED → reject. | | | |
| BC07-Q10 | NTF must notify the employer on #26/#28 but the payloads have no `employerId`. | CLOSED | Keep payloads; BC-15 resolves the owner via `JobPostingReader`. | BC-07, BC-15 |
| | **Resolution: G-XQ-09** — default accepted (owner via `JobPostingReader` → BC-05 `memberUserAccountIds`). | | | |
| BC07-Q11 | May an `EMPLOYER_RECRUITER` do everything an `EMPLOYER_OWNER` can on postings? | CLOSED | Yes. | BC-07, BC-05 |
| | **Resolution: G-XQ-34** — both have full posting rights. | | | |
| BC07-Q12 | US-57 AC2 admin "remove" vs TD `Suspended → Archived` only. | CLOSED | Remove only from SUSPENDED; BC-14 sends suspend then remove. | BC-07, BC-14 |
| | **Resolution: G-XQ-42** — default accepted; #28 closes applications, BC-13 does not consume #27. | | | |
| BC07-Q13 | What happens when a partner import fails in JP? | CLOSED | Inbox row marked with reason; ops dashboard; no event. | BC-07, BC-08 |
| | **Resolution: G-XQ-41** — inbox `REJECTED` + ops dashboard; no feedback event in Phase 1. | | | |
| BC07-Q14 | US-36 AC1: skills "typed, pasted or from an uploaded file". | CLOSED | Backend accepts skill codes only; file upload deferred. | BC-07, BC-03, BC-09 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC07-Q15 | US-35 AC1/AC3 need per-posting counts no module exposes. | CLOSED | Front-end composes. | BC-10, BC-11, front-end |
| | **Resolution: G-XQ-35** — front-end composes BC-05 header + BC-07 list + BC-11 counts + BC-10 view/save counts. | | | |
| BC07-Q16 | Bounded-Contexts CSV lists `JobPosted`; the Event Map has no such event. | CLOSED | Event Map wins. | BC-07 |
| | **Resolution: G-XQ-37** — not implemented. | | | |
| BC07-Q17 | May an employer resume a PAUSED posting whose deadline already passed? | CLOSED | Allowed; next scheduler run expires it if autoClose. | BC-07 |
| | **Resolution: §G.4** — default accepted. | | | |

Global: Q-PROC-01 answered (additive-only); all §8.1 payloads are version 1.

---

## Appendix B — Traceability

| Story AC | Covered by |
|---|---|
| US-35 AC1 | AC-BC07-26 (postings + status); match count from BC-11, composed by the front-end (G-XQ-35) |
| US-35 AC2 | BC-11 (matched candidates, shortlists); front-end composes (G-XQ-35) |
| US-35 AC3 | BC-10 / BC-11 read APIs; front-end composes (G-XQ-35) |
| US-36 AC1 | AC-BC07-01 (file-upload of skills: deferred, BC07-Q14) |
| US-36 AC2 | AC-BC07-02 |
| US-36 AC3 | AC-BC07-03 (appearing in search: BC-12) |
| US-37 AC1 | AC-BC07-04, AC-BC07-36 (bilingual search: BC-02; language levels from BC-02 `LANGUAGE_LEVEL`, CX-04) |
| US-37 AC2 | AC-BC07-05, AC-BC07-34 |
| US-37 AC3 | AC-BC07-06 (HTML rendering: BC-12) |
| US-39 AC1 | AC-BC07-07 |
| US-39 AC2 | AC-BC07-08 |
| US-39 AC3 | AC-BC07-09 |
| US-39 AC4 | AC-BC07-10 (re-analysis: BC-09, recalculation: BC-11) |
| US-40 AC1 | AC-BC07-11 (removal from search/recommendations: BC-12/BC-11) |
| US-40 AC2 | AC-BC07-12 (notification: BC-15) |
| US-40 AC3 | AC-BC07-13 |
| US-41 AC1 | AC-BC07-14 |
| US-41 AC2 | AC-BC07-15 |
| US-41 AC3 | AC-BC07-16 (hiding: BC-12, BC-11) |
| US-41 AC4 | AC-BC07-17 |
| US-42 AC1 | AC-BC07-18 |
| US-42 AC2 | AC-BC07-19, AC-BC07-22 |
| US-50 AC1 (data) | AC-BC07-30 (display: BC-08 AC-BC08-04) |
| US-51 AC1 | AC-BC07-21 (tagging: BC-08) |
| US-51 AC2 | AC-BC07-21 (display: BC-12) |
| US-51 AC3 | AC-BC07-20, AC-BC07-32, AC-BC07-33 |
| US-57 AC1 | AC-BC07-22 |
| US-57 AC2 | AC-BC07-23 (two-call remove flow: BC-14) |
| US-57 AC3 | AC-BC07-24, AC-BC07-17 (employer notification: BC-15; hiding: BC-12/BC-11; application closure on #28: BC-13) |
| US-57 AC4 | AC-BC07-25 (audit log `AdminAuditEntry`: BC-14) |
| BC-14 reports (FR-46 / XR-17) | AC-BC07-22, AC-BC07-31 |
| US-52 AC2 (BC-14 story; Saga Catalog §8, employer ban/deactivation) | AC-BC07-27, AC-BC07-35 |

---

## Appendix C — Revision notes for the orchestrator

| # | Note | Affects |
|---|---|---|
| C-1 | `countPublished` cannot group by **sector** (employer industry), because JP holds only `employerId`. BC-07 supports GOVERNORATE, REGION, OCCUPATION, CONTRACT_TYPE, POSTING_SOURCE. If BC-14 needs "published per sector" (BC14-Q07), BC-14 must compose it from BC-07 lists and BC-05 industry, or the report returns `BACK_OFFICE_REPORT_NOT_AVAILABLE` (G-XQ-10). | BC-14 |
| C-2 | The `CanonicalJobPosting` / `CanonicalLocation` shape in §9.3 must match the Foundations §5.2 `schemaorg` records exactly (Foundations is being revised in parallel). If Foundations differs, Foundations wins and §9.3 here is updated. | FND, BC-08 |
| C-3 | G-XQ-41 needs an inbox row with `status = REJECTED` plus a reason. The Foundations §6 inbox shape has only `event_id, event_type, received_at, processed_at`. BC-07 adds `status`, `reject_code`, `reject_message` locally. Foundations may want to standardise these columns for every module. | FND |
| C-5 | (G2) `JobPostingView` / `JobPostingAdminSummary` now return typed IDs (CX-06). Consumer adapters that mapped `UUID → EmployerId` (BC-13 §9.2, BC-14, BC-12, BC-09, BC-15) map 1:1. | FYI 09, 12, 13, 14, 15 |
| C-4 | The Event Map #22 row lists ACT as a subscriber, but the cross-read §1.1 matrix shows only 09, 10, 11, 12 consumers. No conflict for BC-07; noted for completeness. | – |
