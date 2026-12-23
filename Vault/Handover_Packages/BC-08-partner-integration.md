# BC-08 Partner Integration — Handover Package

| Field | Value |
|---|---|
| BC | BC-08 |
| Folder | `partner-integration` |
| Java package | `org.jobsite.partnerintegration.{domain,application,infrastructure,api,contracts}` |
| DB schema | `partner_integration` |
| Type | Supporting (Anti-Corruption Layer) |
| Wave | 3 (with BC-07) |
| Tactical Design § | §10 (plus §2, §3, §8.2, §20 Q2) |
| Stories | US-49, US-50, US-51 (AC1–2; AC3 is BC-07) |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |

**Revision log (2026-12-03, G2 errata)**

- `ignoreUnchangedHash` (Q-SAGA-06): ADMIN may start an import run with `ignoreUnchangedHash = true`; every compliant row is then published as #35 even if its hash is unchanged, so a row that JP rejected for a platform-side reason (e.g. a taxonomy code fixed later) can be re-imported without editing the file. Partner users keep the normal behaviour; a partner user sending `true` gets 403 `COMMON_FORBIDDEN`. Local command option only; no contract change (§7, §10, §11, §12, new AC-BC08-17, tests T-BC08-A15, A16).
- Stuck-run reclaim (Saga Catalog §6, slice SAGA-PI-1): a run `RUNNING` with `started_at` older than `jobsite.partner.import.stuck-after` (default `PT30M`) is reclaimed by `ImportRunWorker` with a WARN and processed again from row 1; rows already published are skipped by the hash (§7, §11, new AC-BC08-18, test T-BC08-A17).
- CX-06: `PartnerSummaryView.partnerId` is the kernel `PartnerId` (§9.3). CX-05: `PartnerDirectoryReader.list` requires `page ≥ 0`, `1 ≤ size ≤ 100`, else `IllegalArgumentException` (§9.3). CX-13: Appendix C-2 is closed (the Event Map already lists `sourceName` on #35).
- CX-07: no payload enum is defined by BC-08; enums inside the kernel `CanonicalJobPosting` follow Foundations §6.5 item 7 (a new constant = `JobImportedFromPartnerV2`).


**Revision log (2026-11-30)**

- Event payload package renamed `contracts.event` → `contracts.events`; payloads use kernel typed IDs (`PartnerId`) (XR-22, XR-23, G-XQ-44).
- `PartnerOnboarded` (#34) field `name` renamed to `organizationName` (R18 denylist) (XR-25, Event Map re-sync).
- #35 `JobImportedFromPartner` carries the kernel `org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting`; `sourceName` is a **version 1** field (G-XQ-04, G-XQ-08).
- No BC-07 types anywhere in BC-08. Compliance and the standard schema come from BC-07 `JobPostingSchemaCompliance` through the BC-08 port `JobSchemaCompliancePort` + adapter (XR-04, G-XQ-04). `ExternalJobRef` and `SourceAttribution` are now BC-08 domain types. Host stub until BC-07 is built (same wave, XR-46).
- Required standard fields for partners and the `employmentType` values follow G-XQ-38 (`URL` and `IDENTIFIER` required; `HIRING_ORGANIZATION_NAME` falls back to `sourceName`).
- Partner accounts: PARTNER role, one user per partner (G-XQ-13). Caller identity from the kernel `CurrentUser.actor()`; the BC-01 `CurrentUser` row is removed (XR-03, G-XQ-03).
- Import reports: asynchronous run (202), PI reports only its own row errors; JP-side failures are not fed back (G-XQ-41). Re-import: PI keeps a hash only to skip unchanged rows; JP decides new vs update; suspended partner → existing postings untouched, new imports refused (G-XQ-40).
- `OnboardingGuideLink` → BC-06 `ContentQueries.findArticleUrl(slug, language)` (XR-18, G-XQ-10). `PartnerDirectoryReader.list` returns the kernel `Page` (XR-30, XR-50). `contracts.api` may return `Result` (G-XQ-02).
- No new events #48–#53 are published or consumed by PI.
- Appendix A: resolution line on every question. Appendix B updated. Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Onboard partner job sites, let them map their job fields to the platform's standard job schema (Schema.org JobPosting-based Published Language), and translate partner job records into canonical job postings tagged with their source and backlink. Partner field names and formats never cross this boundary (ACL).

| In scope (Phase 1) | Out of scope |
|---|---|
| Partner registration (organization name, website, technical contact) (FR-22, US-49 AC1) | **Push API** for partners (FR-24) — Phase 2 |
| Admin approval of MoL/PEF-recommended partners → `PartnerOnboarded` (#34) (FR-97, US-49 AC2) | **Pull / scheduled fetch** adapter (FR-100) — Phase 2 |
| Exposing the standard job schema (from BC-07) with field descriptions and validation rules (US-49 AC3, US-50 AC1) | Real-time sync, partner update/delete APIs, API keys, rate limits (FR-23, FR-26–29, FR-31–36, FR-98–103) — Phase 2 |
| Data mapping versions (DRAFT/ACTIVE/RETIRED), activation guard (FR-25, US-50 AC2–3) | Lifecycle of imported postings after import, new-vs-update decision (BC-07, US-51 AC3, G-XQ-40) |
| `PartnerJobFeed` inbound port with a **CSV/file import adapter** (Q-DOM-02 decided) | Displaying source and backlink on listings (BC-12) |
| `PartnerJobTranslator`, `SourceTagger`, compliance check via BC-07 before publishing (FR-30, FR-56) | Onboarding guide content (BC-06 Content; PI only links to it) |
| `JobImportedFromPartner` (#35) per accepted record; asynchronous import runs with row-level reports (G-XQ-41) | Reporting JP-side import failures back to the partner (G-XQ-41: ops dashboard only) |
| Admin suspend / reinstate of a partner (TD §10.1 `APPROVED ⇄ SUSPENDED`) | Notifications to partners (BC-15, none defined); partner analytics |

---

## §2 Ubiquitous language

| Term | Meaning | Code name |
|---|---|---|
| Partner Job Site | An external job portal that supplies jobs to the platform. Aggregate root. | `PartnerJobSite` |
| Partner user | The single IAM user (role `PARTNER`) who acts for a partner (G-XQ-13). | `contactUserAccountId` |
| Register Partner | A partner user submits organization name, website and technical contact. | `RegisterPartner` |
| Approve Partner / Onboard Partner | Admin activates a MoL/PEF-recommended partner. | `ApprovePartner` → `PartnerOnboarded` |
| MoL-recommended | The partner is on the MoL/PEF recommended list (FR-97). | `isMoLRecommended` |
| Partner Status | `REGISTERED`, `APPROVED` (active), `SUSPENDED`. | `PartnerStatus` |
| Standard job schema | The platform's job schema based on Schema.org JobPosting, with descriptions and validation rules. Owned by BC-07, read through a port. | `StandardSchema` (PI view) |
| Canonical job posting | A job record expressed in the standard schema (Published Language). Kernel record. | `CanonicalJobPosting` (`sharedkernel.schemaorg`) |
| Data Mapping (version) | A versioned set of field mappings from partner fields to standard fields. | `DataMappingVersion` |
| Field Mapping | One partner field → one standard field, with optional transform. | `FieldMapping` |
| Transform | Conversion applied during mapping (date format, enum lookup, list split). | `FieldTransform` |
| Raw partner job | A record in the partner's own format, as read by the feed. | `RawPartnerJob` |
| External job reference | The partner's own ID for a job; JP uses it to tell a new job from an update. | `ExternalJobRef` |
| Source Attribution / Tag Job Source | Source name + backlink to the original advert (FR-30). | `SourceAttribution`, `SourceTagger` |
| Partner job feed | The inbound channel port; Phase 1 adapter = CSV file upload. | `PartnerJobFeed` |
| Import run | One processed file: status, counts of accepted/rejected/unchanged rows and PI row errors. | `ImportRun` |

No "vector" wording. "Candidate" is not used in this module.

---

## §3 Context relationships

| Other module / system | Direction | Pattern | What flows |
|---|---|---|---|
| Partner job portals (external) | upstream | **Anti-Corruption Layer** (inbound) | CSV files in the partner's format, via `PartnerJobFeed` |
| BC-07 Job Posting | downstream (events) + upstream (sync API) | **Published Language**: kernel `CanonicalJobPosting` (G-XQ-04); BC-07 OHS `JobPostingSchemaCompliance`, called through PI's port `JobSchemaCompliancePort` (Event Map §6) | `JobImportedFromPartner` (#35) out; compliance check + standard schema in |
| BC-14 Back-Office | upstream (commands) + downstream (events, reads) | Customer/Supplier | `PartnerAdministrationApi` (approve, suspend, reinstate, set MoL flag); `PartnerDirectoryReader`; `PartnerOnboarded` (#34) → BO admin panel |
| BC-10 Activity | downstream | events | `PartnerOnboarded` (#34) → log |
| BC-06 Content | upstream | OHS `ContentQueries` | onboarding guide URL (`findArticleUrl`) |
| Kernel security | – | Shared kernel | `CurrentUser.actor()` → `Actor` (PARTNER, ADMIN) |

PI subscribes to **no** events in Phase 1 (Event Map §3).

---

## §4 Stories covered

| Story | Summary | Coverage |
|---|---|---|
| US-49 | Register a partner job site | full |
| US-50 | Configure data mapping to the standard schema | full (AC4 resolved by decision Q-DOM-02: CSV import) |
| US-51 | Partner source attribution on imported jobs | AC1 tagging, AC2 backlink captured; AC3 in BC-07 |

---

## §5 Aggregates

### §5.1 `PartnerJobSite` (aggregate root)

| Element | Kind | Java type | Rules |
|---|---|---|---|
| `id` | Identity | `PartnerId(UUID value)` (shared kernel) | |
| `organizationName` | VO | `OrganizationName(String value)` | non-blank, ≤ 200 |
| `website` | VO | `WebsiteUrl(URI value)` | absolute http(s) |
| `technicalContact` | VO | `TechnicalContact(String name, String email, String phone)` | name + email required; phone optional; never in events (NFR-39) |
| `contactUserAccountId` | attr | `UserAccountId` (kernel), not null | the registering PARTNER user; one user per partner (G-XQ-13) |
| `isMoLRecommended` | attr | `boolean` | set by ADMIN only; FR-97 |
| `status` | VO | `enum PartnerStatus { REGISTERED, APPROVED, SUSPENDED }` | §5.2 |
| `mappings` | Entity list | `List<DataMappingVersion>` | at most one DRAFT and one ACTIVE (INV-BC08-03/04) |
| `registeredAt`, `approvedAt` | attr | `Instant`, `Instant` nullable | |
| `version` | attr | `long` | optimistic locking |

**Entity `DataMappingVersion`**

| Field | Java type | Rules |
|---|---|---|
| `version` | `int` | 1, 2, 3 … per partner, never reused |
| `fieldMappings` | `Set<FieldMapping>` | each `standardField` at most once |
| `state` | `enum MappingState { DRAFT, ACTIVE, RETIRED }` | DRAFT → ACTIVE → RETIRED only |
| `savedAt`, `activatedAt`, `retiredAt` | `Instant` (nullable for the latter two) | |

**Value objects** (all BC-08 domain types; no BC-07 type is used, R10)

| VO | Java | Rules |
|---|---|---|
| `FieldMapping` | `record FieldMapping(String partnerField, StandardField standardField, FieldTransform transform)` | `partnerField` non-blank (a CSV column header); `transform` nullable |
| `StandardField` | `enum` of standard schema properties: `TITLE, DESCRIPTION, IN_LANGUAGE, DATE_POSTED, VALID_THROUGH, EMPLOYMENT_TYPE, HIRING_ORGANIZATION_NAME, JOB_LOCATION_GOVERNORATE, JOB_LOCATION_LOCALITY, JOB_LOCATION_TYPE, OCCUPATIONAL_CATEGORY, SKILLS, EDUCATION_REQUIREMENTS, EXPERIENCE_MIN_YEARS, EXPERIENCE_MAX_YEARS, BASE_SALARY_MIN, BASE_SALARY_MAX, SALARY_CURRENCY, TOTAL_JOB_OPENINGS, URL, IDENTIFIER` | 1:1 with the kernel `CanonicalJobPosting` components; the `JobSchemaCompliancePort` adapter maps each to the BC-07 `StandardFieldView.property` name. Which are required comes from the port (`requiredForPartner`). |
| `FieldTransform` | `sealed interface FieldTransform permits DateFormat, EnumLookup, SplitList` — `record DateFormat(String pattern)`, `record EnumLookup(Map<String,String> table)`, `record SplitList(String separator)` | TD §10.1 names "date format, enum lookup"; `SplitList` for multi-value skills |
| `RawPartnerJob` | `record RawPartnerJob(int rowNumber, Map<String,String> fields)` | partner field name → raw string |
| `ExternalJobRef` | `record ExternalJobRef(String value)` | non-blank, ≤ 255; from the field mapped to `IDENTIFIER` |
| `SourceAttribution` | `record SourceAttribution(String sourceName, URI backlinkUrl)` | both required |
| `ComplianceOutcome` | `record ComplianceOutcome(boolean compliant, List<ComplianceIssue> issues)`; `record ComplianceIssue(String field, String rule, String message)` | PI-side view of the BC-07 verdict (port result) |
| `StandardSchema` | `record StandardSchema(List<StandardFieldSpec> fields)`; `record StandardFieldSpec(StandardField field, String schemaOrgProperty, String descriptionEn, String descriptionAr, boolean requiredForPartner, String validationRule)` | PI-side view of the BC-07 standard schema |

### §5.2 Partner status state machine

```mermaid
stateDiagram-v2
    [*] --> REGISTERED: RegisterPartner
    REGISTERED --> APPROVED: ApprovePartner (ADMIN, isMoLRecommended = true)
    APPROVED --> SUSPENDED: SuspendPartner (ADMIN, reason)
    SUSPENDED --> APPROVED: ReinstatePartner (ADMIN)
```

Suspension does not touch postings already imported (they keep their BC-07 lifecycle); new imports are refused (G-XQ-40).

### §5.3 Data mapping version state machine

```mermaid
stateDiagram-v2
    [*] --> DRAFT: SaveDataMapping (new draft)
    DRAFT --> DRAFT: SaveDataMapping (replace field mappings)
    DRAFT --> ACTIVE: ActivateDataMapping (all required standard fields mapped)
    ACTIVE --> RETIRED: another version activated
    RETIRED --> [*]
```

### §5.4 Separate store: `ExternalJobReference` (not part of the aggregate)

Kept outside the aggregate (TD §2 rule 3, TD §10.1 "optional collection or separate store"). Record `ExternalJobReference(PartnerId partnerId, ExternalJobRef ref, Instant firstImportedAt, Instant lastImportedAt, String lastPayloadHash)`. Used **only** to skip rows whose canonical content did not change since the last accepted import. BC-07 is authoritative for new-vs-update (`findByPartnerRef`) and for status-dependent re-import rules (G-XQ-40).

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC08-01 | Registration requires organization name, website and technical contact (name + email). | `PartnerJobSite.register` | US-49 AC1 |
| INV-BC08-02 | Only an ADMIN can approve, and only when `isMoLRecommended = true` (Phase 1). | `PartnerJobSite.approve` | US-49 AC2, FR-97, TD §10.1 INV 1 |
| INV-BC08-03 | A mapping version can become ACTIVE only when every standard field with `requiredForPartner = true` (from `JobSchemaCompliancePort.standardSchema()`) is mapped; `HIRING_ORGANIZATION_NAME` is exempt (falls back to `sourceName`); `JOB_LOCATION_GOVERNORATE` **or** `JOB_LOCATION_TYPE` satisfies the location requirement. Unmapped required fields are returned as a list. | `PartnerJobSite.activateMapping` | US-50 AC3, TD §10.1 INV 2, G-XQ-38 |
| INV-BC08-04 | Exactly one ACTIVE mapping per partner after the first activation; activating a new version retires the previous ACTIVE one in the same transaction. | `PartnerJobSite` | TD §10.1 INV 3 |
| INV-BC08-05 | Imports are accepted only from APPROVED partners with an ACTIVE mapping. A SUSPENDED partner's existing postings are untouched. | `PartnerJobSite.importJob` | TD §10.1 INV 4, G-XQ-40 |
| INV-BC08-06 | A record that fails translation or the compliance check publishes **no** event; it is reported as a rejected row in the import run. | `PartnerJobSite.importJob` | TD §10.2, FR-56 |
| INV-BC08-07 | Every accepted record carries `SourceAttribution` (sourceName + backlink from the `URL` field) and an `IDENTIFIER`. If no hiring organization name is mapped, `hiringOrganizationName = sourceName`. | `SourceTagger` | US-51 AC1–2, FR-30, G-XQ-38 |
| INV-BC08-08 | In a mapping version, each standard field is mapped at most once; partner field names are non-blank. | `DataMappingVersion` | US-50 AC2 |
| INV-BC08-09 | At most one DRAFT mapping version at a time; RETIRED versions are immutable. | `PartnerJobSite` | TD §10.1 (states) |
| INV-BC08-10 | Partner field names and formats never appear in any published event; #35 carries only canonical data. | `PartnerJobTranslator` (ACL) | TD §10 pattern |
| INV-BC08-11 | Only the partner's own user (`contactUserAccountId`) or an ADMIN can manage mappings and imports of that partner. | application (`PartnerAccessCheck`) | US-50 (role), G-XQ-13 |
| INV-BC08-12 | One IAM user is the contact user of at most one partner. | DB unique key + `RegisterPartnerHandler` | G-XQ-13 |
| INV-BC08-13 | The BC-08 domain depends on no BC-07 type; it uses kernel `CanonicalJobPosting` and its own port views. | ArchUnit | R10, XR-04 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `PartnerJobTranslator` | Domain service (ACL) | `Result<CanonicalJobPosting> translate(RawPartnerJob raw, DataMappingVersion mapping)` | Applies each `FieldMapping` + transform; unknown partner fields are ignored; a transform failure returns `PARTNER_INTEGRATION_TRANSFORM_FAILED(row, field)`. `EMPLOYMENT_TYPE` values must end up in the Schema.org set (`FULL_TIME, PART_TIME, CONTRACTOR, TEMPORARY, INTERN, VOLUNTEER, PER_DIEM, OTHER`), normally via `EnumLookup`; BC-07 maps them to `ContractType` (G-XQ-38). |
| `SourceTagger` | Domain service | `Result<TaggedJob> tag(PartnerJobSite partner, CanonicalJobPosting job)`; `record TaggedJob(CanonicalJobPosting job, SourceAttribution attribution, ExternalJobRef ref)` | `sourceName` = host of `partner.website` without `www.` (e.g. `samplejobsite.ps`, US-51 AC1); `backlinkUrl` = `job.url()`; fills `hiringOrganizationName` with `sourceName` when blank (G-XQ-38). Missing URL → `PARTNER_INTEGRATION_BACKLINK_MISSING`; missing identifier → `PARTNER_INTEGRATION_IDENTIFIER_MISSING`. |
| `JobSchemaCompliancePort` | Domain port (`domain.port`) | `ComplianceOutcome check(CanonicalJobPosting job)`; `StandardSchema standardSchema()` | Adapter `JobSchemaComplianceAdapter` (infrastructure) calls BC-07 `org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance` and maps `ComplianceResultView` / `StandardJobSchemaView` to the PI views. Same rules BC-07 applies on import (TD §8.2). Phase 3 test double: `StubJobSchemaCompliance` (host stub, XR-46) implementing the G-XQ-38 partner required set; re-tested against the real BC-07 in Phase 4. |
| `PartnerJobFeed` | Inbound port (`domain.port`) | `Stream<RawPartnerJob> read(FeedSource source)`; `sealed interface FeedSource permits UploadedFile`; `record UploadedFile(String fileName, String contentType, byte[] content)` | Phase 1 adapter `CsvPartnerJobFeedAdapter` (UTF-8, header row = partner field names, RFC 4180). Push/pull adapters plug in later (Phase 2) without domain change. |
| `OnboardingGuideLink` | Domain port (`domain.port`) | `Optional<URI> findOnboardingGuide(Language lang)` | Adapter calls BC-06 `ContentQueries.findArticleUrl("partner-onboarding-guide", lang)` (XR-18). Slug configured as `partner-integration.onboarding-guide-slug`. |
| `PartnerJobSiteFactory` | Factory | `Result<PartnerJobSite> register(PartnerId id, OrganizationName name, WebsiteUrl site, TechnicalContact contact, UserAccountId contactUser, Instant now)` | creates REGISTERED with no mappings |
| `ImportPartnerFileService` | Application service | `Result<ImportRunSummary> startImport(PartnerId id, UploadedFile file, boolean ignoreUnchangedHash, Actor actor)` | Checks access, partner APPROVED + ACTIVE mapping, file size; `ignoreUnchangedHash = true` only for role `ADMIN`, else `COMMON_FORBIDDEN` (Q-SAGA-06); stores the file in `import_run.file_content` and the flag in `import_run.ignore_unchanged_hash`, and creates the run with status `QUEUED`; returns 202 data immediately (G-XQ-41). |
| `ImportRunWorker` | Application service (scheduled, every 10 s, one run at a time per partner) | `void processNext()` | **Reclaim first (SAGA-PI-1):** a run `RUNNING` with `started_at < now − stuck-after` (`jobsite.partner.import.stuck-after`, default `PT30M`) is claimed again (`FOR UPDATE SKIP LOCKED`), its row errors and counts are reset, `started_at = now`, and it is processed again from row 1; WARN `partner import run reclaimed runId=… partnerId=…`. Rows already published in the lost attempt are skipped by the hash (counted as unchanged); with `ignoreUnchangedHash` they are published again, which JP applies idempotently (G-XQ-40). Otherwise picks the oldest `QUEUED` run → `RUNNING`; reads rows through `PartnerJobFeed`; per row sends `ImportPartnerJob` (one transaction each, K-41) with the run's `ignoreUnchangedHash`; records row errors; at the end sets counts, status `COMPLETED` (or `FAILED` if the file is unreadable), clears `file_content`. |
| `Clock` | injected | `java.time.Clock` | UTC |

**Aggregate methods:** `approve(AdminId admin, Instant now)`, `setMoLRecommended(boolean value, AdminId admin)`, `suspend(AdminId admin, String reason, Instant now)`, `reinstate(AdminId admin, Instant now)`, `saveDraftMapping(Set<FieldMapping> mappings, Instant now) : Result<Integer /*version*/>`, `activateMapping(int version, StandardSchema schema, Instant now) : Result<Void>` (error lists missing fields), `importJob(RawPartnerJob raw, PartnerJobTranslator t, SourceTagger tagger, JobSchemaCompliancePort compliance, Instant now) : Result<TaggedJob>` (records `JobImportedFromPartner`), `pullEvents()`.

The compliance port call inside `importJob` is a synchronous in-process read; it joins the row transaction read-only (Foundations K-47) and does no I/O on PI tables.

---

## §8 Events

Envelope: TD §2.1, `aggregateType = "PartnerJobSite"`. Versioning: **additive-only** (Q-PROC-01); all events `version = 1`. Payload records in `org.jobsite.partnerintegration.contracts.events` (XR-22). Allowed imports: `buildingblocks.contracts`, `buildingblocks.sharedkernel` (incl. `schemaorg`).

### §8.1 Published

| Event | # | Trigger command | Payload record (Java types) | Partition key (`aggregateId`) |
|---|---|---|---|---|
| `PartnerOnboarded` | 34 | `ApprovePartner` | `PartnerOnboarded(PartnerId partnerId, String organizationName)` (organization name, not personal data; R18-safe, XR-25) | `partnerId` |
| `JobImportedFromPartner` | 35 | `ImportPartnerJob` (one per accepted CSV row) | `JobImportedFromPartner(PartnerId partnerId, String externalJobRef, CanonicalJobPosting canonicalJob, URI sourceUrl, String sourceName)` — `canonicalJob` is the kernel `org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting`; `sourceName` is a version 1 field (G-XQ-08) | `partnerId` (keeps per-partner, and therefore per-ref, order) |

Subscribers: #34 → BC-14 (admin panel), BC-10 (log); #35 → BC-07.

Local (not published) changes: `RegisterPartner`, `SaveDataMapping`, `ActivateDataMapping`, `SuspendPartner`, `ReinstatePartner`, `SetMoLRecommended`. The Bounded-Contexts CSV mentions `DataMappingConfigured`; the Event Map wins, so it is not published (G-XQ-37).

### §8.2 Consumed

None in Phase 1 (Event Map §3). Partner data arrives only through the ACL (`PartnerJobFeed`). No event from JP reports import failures back (G-XQ-41).

---

## §9 Integration

### §9.1 Events consumed → handler

None. (The module still has an `inbox` table for uniformity and for Phase 2.)

### §9.2 APIs called (ports owned by this module)

| Port | Provider | Methods (provider side) | Used for |
|---|---|---|---|
| `JobSchemaCompliancePort` | BC-07 `org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance` | `ComplianceResultView check(CanonicalJobPosting job)`; `StandardJobSchemaView standardSchema()` | Compliance before publishing #35; required set for mapping activation; schema display (US-50 AC1). Event Map §6 "PI → JP". Host stub until Phase 4 (XR-46). |
| `OnboardingGuideLink` | BC-06 `org.jobsite.content.contracts.api.ContentQueries` | `Optional<URI> findArticleUrl(String slug, Language language)` | US-49 AC3 (XR-18) |

Caller identity: kernel `CurrentUser.actor()` → `Actor` in controllers (Foundations §8.2). No BC-01 port. `Page<T>` is the kernel `org.jobsite.buildingblocks.contracts.Page`.

### §9.3 Public API exposed (`org.jobsite.partnerintegration.contracts.api`)

```java
public interface PartnerAdministrationApi {           // used by BC-14 only (admin commands go through BO, TD §2 rule 8)
    Result<Void> approve(PartnerId id, AdminId adminId);
    Result<Void> setMoLRecommended(PartnerId id, AdminId adminId, boolean recommended);
    Result<Void> suspend(PartnerId id, AdminId adminId, String reason);
    Result<Void> reinstate(PartnerId id, AdminId adminId);
}

public interface PartnerDirectoryReader {             // used by BC-14 admin panel
    Optional<PartnerSummaryView> findById(PartnerId id);
    /** page ≥ 0, 1 ≤ size ≤ 100; otherwise IllegalArgumentException (precondition, CX-05). */
    Page<PartnerSummaryView> list(Set<String> statuses /*empty = all*/, int page, int size);   // XR-30, XR-50
}

public record PartnerSummaryView(PartnerId partnerId /* kernel typed ID, CX-06 */, String organizationName, URI website,
                                 String status, boolean molRecommended, Integer activeMappingVersion,
                                 Instant registeredAt, Instant approvedAt) {}
```

`Result`, `Error`, `ErrorKind` are allowed in `contracts.api` (R3 amended, G-XQ-02).

---

## §10 Commands and queries

Commands from users carry the kernel `Actor actor`; admin commands carry `AdminId` (`AdminId.value = UserAccountId.value`, G-XQ-12). Unauthenticated calls → `COMMON_UNAUTHENTICATED`.

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `RegisterPartner` | `RegisterPartnerCommand(Actor actor, String organizationName, URI website, String contactName, String contactEmail, String contactPhone)` | `Result<PartnerId>` | `PARTNER_INTEGRATION_VALIDATION_FAILED`, `PARTNER_INTEGRATION_DUPLICATE_WEBSITE`, `PARTNER_INTEGRATION_USER_ALREADY_PARTNER` (G-XQ-13) | – | PARTNER |
| `SetMoLRecommended` | `SetMoLRecommendedCommand(AdminId adminId, PartnerId id, boolean recommended)` | `Result<Void>` | `PARTNER_INTEGRATION_NOT_FOUND` | – | ADMIN via BC-14 |
| `ApprovePartner` | `ApprovePartnerCommand(AdminId adminId, PartnerId id)` | `Result<Void>` | `…NOT_FOUND`, `PARTNER_INTEGRATION_NOT_MOL_RECOMMENDED`, `PARTNER_INTEGRATION_INVALID_TRANSITION` | `PartnerOnboarded` | ADMIN via BC-14 |
| `SuspendPartner` | `SuspendPartnerCommand(AdminId adminId, PartnerId id, String reason)` | `Result<Void>` | `…NOT_FOUND`, `PARTNER_INTEGRATION_REASON_REQUIRED`, `…INVALID_TRANSITION` | – | ADMIN via BC-14 |
| `ReinstatePartner` | `ReinstatePartnerCommand(AdminId adminId, PartnerId id)` | `Result<Void>` | `…NOT_FOUND`, `…INVALID_TRANSITION` | – | ADMIN via BC-14 |
| `SaveDataMapping` | `SaveDataMappingCommand(Actor actor, PartnerId id, Set<FieldMapping> mappings)` | `Result<Integer>` (draft version) | `…NOT_FOUND`, `PARTNER_INTEGRATION_NOT_PARTNER_USER`, `PARTNER_INTEGRATION_DUPLICATE_STANDARD_FIELD`, `…VALIDATION_FAILED` | – | PARTNER (own), ADMIN |
| `ActivateDataMapping` | `ActivateDataMappingCommand(Actor actor, PartnerId id, int version)` | `Result<Void>` | `…NOT_FOUND`, `…NOT_PARTNER_USER`, `PARTNER_INTEGRATION_MAPPING_NOT_FOUND`, `PARTNER_INTEGRATION_REQUIRED_FIELDS_UNMAPPED` (with `missingFields[]`), `PARTNER_INTEGRATION_INVALID_TRANSITION` | – | PARTNER (own), ADMIN |
| `ImportPartnerFile` | `ImportPartnerFileCommand(Actor actor, PartnerId id, UploadedFile file, boolean ignoreUnchangedHash /* ADMIN only, Q-SAGA-06 */)` | `Result<ImportRunSummary>` (status `QUEUED`) | `COMMON_FORBIDDEN` (`ignoreUnchangedHash = true` by a non-ADMIN), `…NOT_FOUND`, `…NOT_PARTNER_USER`, `PARTNER_INTEGRATION_PARTNER_NOT_APPROVED`, `PARTNER_INTEGRATION_NO_ACTIVE_MAPPING`, `PARTNER_INTEGRATION_FILE_UNREADABLE` (not UTF-8 / no header), `PARTNER_INTEGRATION_FILE_TOO_LARGE` | – (rows are processed by `ImportRunWorker`) | PARTNER (own), ADMIN |
| `ImportPartnerJob` (internal, per row) | `ImportPartnerJobCommand(PartnerId id, UUID importRunId, RawPartnerJob raw, boolean ignoreUnchangedHash)` (with `true` the hash comparison is skipped, the hash is still stored) | `Result<ExternalJobRef>` | `PARTNER_INTEGRATION_TRANSFORM_FAILED`, `PARTNER_INTEGRATION_SCHEMA_ORG_NONCOMPLIANT` (with BC-07 violations), `PARTNER_INTEGRATION_BACKLINK_MISSING`, `PARTNER_INTEGRATION_IDENTIFIER_MISSING`, `PARTNER_INTEGRATION_PARTNER_NOT_APPROVED` (suspended during the run), `PARTNER_INTEGRATION_UNCHANGED` (skip, not an error) | `JobImportedFromPartner` | system |
| Query `GetStandardJobSchema` | `GetStandardJobSchemaQuery(Language lang)` | `Result<StandardJobSchemaView>` (PI DTO: fields + `onboardingGuideUrl`) | – | – | PARTNER, ADMIN |
| Query `GetPartner` | `GetPartnerQuery(Actor actor, PartnerId id)` | `Result<PartnerDetailsView>` | `…NOT_FOUND`, `…NOT_PARTNER_USER` | – | PARTNER (own), ADMIN |
| Query `ListPartners` | `ListPartnersQuery(Set<PartnerStatus> statuses, int page, int size)` | `Result<Page<PartnerSummaryView>>` | – | – | ADMIN |
| Query `GetDataMappings` | `GetDataMappingsQuery(Actor actor, PartnerId id)` | `Result<List<DataMappingVersionView>>` | `…NOT_FOUND`, `…NOT_PARTNER_USER` | – | PARTNER (own), ADMIN |
| Query `GetImportRun` | `GetImportRunQuery(Actor actor, PartnerId id, UUID importRunId)` | `Result<ImportRunView>` (status, counts, PI row errors) | `…NOT_FOUND`, `PARTNER_INTEGRATION_IMPORT_RUN_NOT_FOUND` | – | PARTNER (own), ADMIN |

`ImportRunSummary(UUID importRunId, String status /*QUEUED, RUNNING, COMPLETED, FAILED*/, boolean ignoreUnchangedHash, int totalRows, int accepted, int rejected, int unchanged)`; `ImportRunView` adds `List<RowError(int rowNumber, String code, String field, String message)>`. "Accepted" means PI published #35; whether JP applied it is not reported here (G-XQ-41).

---

## §11 Persistence

Schema `partner_integration`. No foreign keys to other schemas.

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `partner_job_site` | `id uuid`, `organization_name varchar(200) not null`, `website varchar(2048) not null`, `contact_name varchar(200) not null`, `contact_email varchar(320) not null`, `contact_phone varchar(32) null`, `contact_user_account_id uuid not null`, `mol_recommended boolean not null default false`, `status varchar(16) not null`, `suspension_reason text null`, `registered_at timestamptz not null`, `approved_at timestamptz null`, `version bigint not null` | `id` | `uq_partner_website (lower(website))`; `ix_partner_status (status)`; `uq_partner_contact_user (contact_user_account_id)` (one user per partner, G-XQ-13) |
| `data_mapping_version` | `partner_id uuid not null` (FK → `partner_job_site.id`), `version int not null`, `state varchar(16) not null`, `saved_at timestamptz not null`, `activated_at timestamptz null`, `retired_at timestamptz null` | `(partner_id, version)` | partial unique `uq_mapping_one_active (partner_id) where state='ACTIVE'`; partial unique `uq_mapping_one_draft (partner_id) where state='DRAFT'` |
| `field_mapping` | `partner_id uuid not null`, `version int not null` (FK → `data_mapping_version`), `standard_field varchar(64) not null`, `partner_field varchar(255) not null`, `transform jsonb null` | `(partner_id, version, standard_field)` | – |
| `external_job_reference` | `partner_id uuid not null`, `external_job_ref varchar(255) not null`, `first_imported_at timestamptz not null`, `last_imported_at timestamptz not null`, `last_payload_hash char(64) not null` | `(partner_id, external_job_ref)` | – |
| `import_run` | `id uuid`, `partner_id uuid not null`, `started_by uuid not null`, `file_name varchar(255) not null`, `file_content bytea null` (cleared when the run ends), `status varchar(16) not null` (`QUEUED, RUNNING, COMPLETED, FAILED`), `ignore_unchanged_hash boolean not null default false` (Q-SAGA-06), `reclaim_count int not null default 0` (SAGA-PI-1), `queued_at timestamptz not null`, `started_at timestamptz null`, `finished_at timestamptz null`, `total_rows int`, `accepted int`, `rejected int`, `unchanged int` | `id` | `ix_import_run_partner (partner_id, queued_at desc)`; `ix_import_run_queue (status, queued_at) where status in ('QUEUED','RUNNING')` |
| `import_row_error` | `import_run_id uuid not null` (FK), `row_number int not null`, `code varchar(64) not null`, `field varchar(64) null`, `message text not null` | `(import_run_id, row_number, code)` | – |
| `outbox` | as 00-Shared-Foundations §6 (`id, aggregate_type, aggregate_id, event_type, event_version, payload jsonb, occurred_at, correlation_id, causation_id, partition_key, published_at`) | `id` | `ix_outbox_unpublished` |
| `inbox` | `event_id uuid, event_type, received_at, processed_at` | `event_id` | – |

**Flyway** `V1__partner_integration_init.sql`: schema → `partner_job_site` → `data_mapping_version` → `field_mapping` → `external_job_reference` → `import_run` (incl. `ignore_unchanged_hash`, `reclaim_count`) → `import_row_error` → `outbox` → `inbox` → indexes. Application property `jobsite.partner.import.stuck-after=PT30M`.

**Repositories:** `PartnerJobSiteRepository` (`findById`, `findByContactUserAccountId`, `save` with outbox), `ExternalJobReferenceStore` (`findHash`, `upsert`), `ImportRunStore` (application: `create`, `claimNextQueued`, `recordRowError`, `finish`).

---

## §12 REST endpoints

Base `/api/v1/partners`. Admin commands are routed through BC-14 (`PartnerAdministrationApi`), not exposed here.

| Method | Path | Role | Request DTO | Response DTO | Success | Errors |
|---|---|---|---|---|---|---|
| POST | `/api/v1/partners` | PARTNER | `RegisterPartnerRequest(organizationName, website, contactName, contactEmail, contactPhone)` | `PartnerResponse` | 201 | 400 `PARTNER_INTEGRATION_VALIDATION_FAILED`; 401 `COMMON_UNAUTHENTICATED`; 403 (role); 409 `…DUPLICATE_WEBSITE` / `…USER_ALREADY_PARTNER` |
| GET | `/api/v1/partners` | ADMIN | query `status`, `page`, `size` | `Page<PartnerSummaryResponse>` | 200 | – |
| GET | `/api/v1/partners/{id}` | PARTNER (own), ADMIN | – | `PartnerResponse` | 200 | 403 `…NOT_PARTNER_USER`; 404 `…NOT_FOUND` |
| GET | `/api/v1/partners/standard-job-schema` | PARTNER, ADMIN | query `lang` | `StandardJobSchemaResponse(fields[{field, schemaOrgProperty, description, required, validationRule}], onboardingGuideUrl)` | 200 | – |
| GET | `/api/v1/partners/{id}/data-mappings` | PARTNER (own), ADMIN | – | `List<DataMappingResponse>` | 200 | 403; 404 |
| PUT | `/api/v1/partners/{id}/data-mappings/draft` | PARTNER (own), ADMIN | `SaveDataMappingRequest(mappings[{partnerField, standardField, transform{type, pattern?, table?, separator?}}])` | `DataMappingResponse` (with `unmappedRequiredFields[]` as a warning) | 200 | 400 `…VALIDATION_FAILED` / `…DUPLICATE_STANDARD_FIELD`; 403; 404 |
| POST | `/api/v1/partners/{id}/data-mappings/{version}/activate` | PARTNER (own), ADMIN | – | `DataMappingResponse` | 200 | 403; 404 `…MAPPING_NOT_FOUND`; 409 `…INVALID_TRANSITION`; 422 `…REQUIRED_FIELDS_UNMAPPED` (`missingFields[]`) |
| POST | `/api/v1/partners/{id}/imports` | PARTNER (own), ADMIN | `multipart/form-data` field `file` (CSV); optional field `ignoreUnchangedHash` (boolean, default `false`; `true` only for ADMIN, Q-SAGA-06) | `ImportRunSummaryResponse` (status `QUEUED`) + `Location: …/imports/{runId}` | **202** (always asynchronous, G-XQ-41) | 400 `…FILE_UNREADABLE`; 403 (incl. `COMMON_FORBIDDEN` for `ignoreUnchangedHash=true` by a partner user); 404; 409 `…PARTNER_NOT_APPROVED` / `…NO_ACTIVE_MAPPING`; 413 `…FILE_TOO_LARGE` |
| GET | `/api/v1/partners/{id}/imports/{runId}` | PARTNER (own), ADMIN | – | `ImportRunResponse` (status + counts + row errors) | 200 | 403; 404 `…IMPORT_RUN_NOT_FOUND` |

---

## §13 Test cases

### §13.1 Unit

| ID | Given | When | Then |
|---|---|---|---|
| T-BC08-U01 | valid name, website, contact, contact user U | `register` | REGISTERED, `isMoLRecommended=false`, no mappings, `contactUserAccountId=U` |
| T-BC08-U02 | blank org name / invalid URL / missing contact email | `register` | `PARTNER_INTEGRATION_VALIDATION_FAILED` naming field |
| T-BC08-U03 | REGISTERED, not MoL-recommended | `approve` | `PARTNER_INTEGRATION_NOT_MOL_RECOMMENDED` |
| T-BC08-U04 | REGISTERED, MoL-recommended | `approve` | APPROVED, `approvedAt`, `PartnerOnboarded(PartnerId, organizationName)` recorded |
| T-BC08-U05 | APPROVED | `approve` again | `…INVALID_TRANSITION` |
| T-BC08-U06 | APPROVED | `suspend("")` / `suspend("abuse")` | `…REASON_REQUIRED` / SUSPENDED; `reinstate` → APPROVED |
| T-BC08-U07 | no draft | `saveDraftMapping` | version 1 DRAFT; second save replaces mappings, still version 1 |
| T-BC08-U08 | mappings with `TITLE` twice | `saveDraftMapping` | `…DUPLICATE_STANDARD_FIELD` |
| T-BC08-U09 | schema stub (G-XQ-38 partner set); draft missing `VALID_THROUGH` and `URL` | `activateMapping` | `…REQUIRED_FIELDS_UNMAPPED` with exactly those two |
| T-BC08-U10 | ACTIVE v1, complete draft v2 | `activateMapping(2)` | v2 ACTIVE, v1 RETIRED, exactly one ACTIVE |
| T-BC08-U11 | RETIRED version | `activateMapping` | `…INVALID_TRANSITION` |
| T-BC08-U12 | REGISTERED partner, SUSPENDED partner, or APPROVED without ACTIVE mapping | `importJob` | `…PARTNER_NOT_APPROVED` / `…PARTNER_NOT_APPROVED` / `…NO_ACTIVE_MAPPING`; no event |
| T-BC08-U13 | `DateFormat("dd/MM/yyyy")`, raw "31/12/2026" | `translate` | `validThrough = 2026-12-31`; raw "2026-31-12" → `…TRANSFORM_FAILED(field=VALID_THROUGH)` |
| T-BC08-U14 | `EnumLookup({"دوام كامل":"FULL_TIME","Full time":"FULL_TIME","تدريب":"INTERN"})` | `translate` | `employmentType=[FULL_TIME]` / `[INTERN]`; unknown value → `…TRANSFORM_FAILED` |
| T-BC08-U15 | raw row with extra unmapped partner columns | `translate` | canonical job has no trace of the extra columns (INV-BC08-10) |
| T-BC08-U16 | partner website `https://www.samplejobsite.ps/jobs`, job url `https://samplejobsite.ps/j/42`, no hiring org mapped | `SourceTagger.tag` | `sourceName="samplejobsite.ps"`, `backlinkUrl` = job url, `hiringOrganizationName="samplejobsite.ps"`; missing url → `…BACKLINK_MISSING` |
| T-BC08-U17 | compliance stub returns `compliant=false` with 1 issue | `importJob` | `…SCHEMA_ORG_NONCOMPLIANT` with the issue; no event |
| T-BC08-U18 | compliant row | `importJob` | `JobImportedFromPartner(PartnerId, externalJobRef, canonicalJob, sourceUrl, sourceName)` recorded; `canonicalJob` is the kernel type |
| T-BC08-U19 | row without `IDENTIFIER` value | `importJob` | `…IDENTIFIER_MISSING` |
| T-BC08-U20 | draft maps `JOB_LOCATION_TYPE` but not `JOB_LOCATION_GOVERNORATE`, and no `HIRING_ORGANIZATION_NAME` | `activateMapping` | succeeds (location alternative; hiring org falls back to sourceName) |

### §13.2 Application

| ID | Scenario | Expected |
|---|---|---|
| T-BC08-A01 | `RegisterPartnerHandler` with actor U (role PARTNER) | saved REGISTERED with `contactUserAccountId=U`; no outbox event |
| T-BC08-A02 | `PartnerAdministrationApi.approve` for MoL-recommended partner | `Result.success`; one `PartnerOnboarded` in outbox with `organizationName` |
| T-BC08-A03 | `SaveDataMappingHandler` called by another partner's user | `PARTNER_INTEGRATION_NOT_PARTNER_USER` |
| T-BC08-A04 | `ImportRunWorker` with CSV of 5 rows: 3 valid, 1 non-compliant, 1 bad date | 3 `JobImportedFromPartner` events, run `COMPLETED (total 5, accepted 3, rejected 2)`, 2 row errors with row numbers |
| T-BC08-A05 | same file imported twice | second run: `unchanged=3`, no new events |
| T-BC08-A06 | same file with one row changed | exactly 1 new event for that `externalJobRef` |
| T-BC08-A07 | file with missing header for a mapped required field | all rows rejected with `…TRANSFORM_FAILED`/field missing; 0 events |
| T-BC08-A08 | `ImportPartnerFile` for SUSPENDED partner | `…PARTNER_NOT_APPROVED`; no run created |
| T-BC08-A09 | `GetStandardJobSchema(AR)` with `JobSchemaCompliancePort` stub | every `StandardField` listed with Arabic description, required flag and validation rule; `onboardingGuideUrl` from `OnboardingGuideLink` stub (or null when empty) |
| T-BC08-A10 | `RegisterPartnerHandler` with a user who is already a partner contact | `PARTNER_INTEGRATION_USER_ALREADY_PARTNER` (G-XQ-13) |
| T-BC08-A11 | `ImportPartnerFile` with a valid CSV | returns `status=QUEUED` immediately; no event before the worker runs; worker then processes it (G-XQ-41) |
| T-BC08-A12 | partner suspended while its run is `RUNNING` | remaining rows rejected with `…PARTNER_NOT_APPROVED`; rows already accepted keep their events; no change to existing postings (G-XQ-40) |
| T-BC08-A13 | `PartnerDirectoryReader.list({APPROVED}, 0, 10)` with 3 approved of 5 | kernel `Page(items=3, page=0, size=10, totalItems=3)` |
| T-BC08-A14 | `JobSchemaComplianceAdapter` with a BC-07 fake returning 2 `ComplianceViolationView`s | `ComplianceOutcome(false, 2 issues)` with field names unchanged; `standardSchema()` maps every BC-07 property to a `StandardField` (unknown property → startup failure) |
| T-BC08-A15 | a file already imported once (3 rows, hashes stored) | `ImportPartnerFile(…, ignoreUnchangedHash=true)` as ADMIN; worker run | run `ignoreUnchangedHash=true`; 3 `JobImportedFromPartner` events, `unchanged=0`; hashes still stored (Q-SAGA-06) |
| T-BC08-A16 | partner user (owner) | `ImportPartnerFile(…, ignoreUnchangedHash=true)`; then with `false` | `COMMON_FORBIDDEN`, no run created; with `false` → `QUEUED` and the normal hash skip applies |
| T-BC08-A17 | run `RUNNING` since `now − 31 min`, 2 of 4 rows already published (hashes stored); a second run of the same partner `RUNNING` since `now − 5 min` (other partner) | `ImportRunWorker.processNext()` | stale run reclaimed, one WARN, `reclaim_count = 1`; rows 1–2 counted unchanged, rows 3–4 published; run `COMPLETED`; the 5-minute run is not touched (T-SAGA-PartnerJobIngest-06) |

### §13.3 Integration (Testcontainers PostgreSQL + Flyway)

| ID | Scenario | Expected |
|---|---|---|
| T-BC08-I01 | Flyway V1 | schema with all tables, `outbox`, `inbox`; no cross-schema FK |
| T-BC08-I02 | save/load partner with 3 mapping versions incl. transforms (jsonb) | round-trip equal |
| T-BC08-I03 | two ACTIVE versions for one partner via direct insert | rejected by `uq_mapping_one_active` |
| T-BC08-I04 | approve in one transaction | status APPROVED + `PartnerOnboarded` outbox row committed together; rollback → neither |
| T-BC08-I05 | per-row import transaction failure on row 2 | rows 1 and 3 committed with their outbox rows; row 2 recorded as error |
| T-BC08-I06 | `CsvPartnerJobFeedAdapter` with UTF-8 Arabic content, quoted commas, CRLF | rows parsed exactly; row numbers correct |
| T-BC08-I07 | REST multipart import as PARTNER owner / other partner / ADMIN | 202 / 403 / 202 |
| T-BC08-I08 | ArchUnit | `org.jobsite.partnerintegration..` has no dependency on `org.jobsite.jobposting..` except `infrastructure.adapter.JobSchemaComplianceAdapter`; `contracts..` depends only on `buildingblocks.contracts`, `buildingblocks.sharedkernel..`, `buildingblocks.domain.{Result, Error, ErrorKind}`; event records in `contracts.events` (XR-04, XR-22) |
| T-BC08-I09 | R18 ArchUnit on `contracts.events` | no record component named `name`, `email`, `phone`, … (`PartnerOnboarded.organizationName` passes) |
| T-BC08-I10 | `#35` outbox payload JSON | `partnerId` as UUID string; `canonicalJob` serialized from the kernel record; `sourceName` present |
| T-BC08-I11 | second `contact_user_account_id` insert for the same user | rejected by `uq_partner_contact_user` |
| T-BC08-I12 | `ImportRunWorker` end-to-end with real DB | run `QUEUED → RUNNING → COMPLETED`, `file_content` cleared |

---

## §14 Acceptance

### §14.1 Worked slice: Import one partner CSV row

1. `POST /api/v1/partners/{id}/imports` (multipart CSV) → `PartnerImportController`; `CurrentUser.actor()` = PARTNER user U.
2. `ImportPartnerFileService.startImport(PartnerId(id), file, actor)`: `PartnerAccessCheck` (U is the partner's contact user, else `…NOT_PARTNER_USER`); partner APPROVED + ACTIVE mapping; size ≤ 10 MB; create `import_run` (status `QUEUED`, `file_content`). Response 202 with `Location`.
3. `ImportRunWorker.processNext()` claims the run (`RUNNING`); `PartnerJobFeed.read(UploadedFile)` (adapter `CsvPartnerJobFeedAdapter`) streams `RawPartnerJob(rowNumber, fields)`.
4. Per row, `ImportPartnerJobHandler` (one transaction): `PartnerJobSiteRepository.findById` → `partner.importJob(raw, translator, sourceTagger, jobSchemaCompliancePort, clock.instant())`:
   - status APPROVED and an ACTIVE mapping exist (INV-BC08-05);
   - `PartnerJobTranslator.translate(raw, activeMapping)` → kernel `CanonicalJobPosting`;
   - `SourceTagger.tag` → `SourceAttribution("samplejobsite.ps", url)`, `ExternalJobRef`, hiring org fallback;
   - `jobSchemaCompliancePort.check(job)` → adapter → BC-07 `JobPostingSchemaCompliance.check` → compliant;
   - records `JobImportedFromPartner(partnerId, identifier, job, url, sourceName)`.
5. Hash of the canonical job compared with `external_job_reference.last_payload_hash`; equal → skip (unchanged), else `repository.save(partner)` writes the `outbox` row (`partition_key=partnerId`) and `ExternalJobReferenceStore.upsert` in the same transaction.
6. Rejected row → `import_row_error` (own small transaction); no event.
7. At the end the worker sets counts and `COMPLETED`; `GET …/imports/{runId}` returns the report. Relay publishes #35 → BC-07 `ImportFromPartner` creates/updates the posting (BC-07 §14, G-XQ-40); JP-side failures go to BC-07's inbox `REJECTED`, not to this report (G-XQ-41).
Tests: T-BC08-U12–U19, A04–A06, A11, I05–I07, I12.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC08-01 | A partner user can submit a registration with organization name, website and technical contact; the partner is stored as REGISTERED. Missing fields → 400. | US-49 AC1 |
| AC-BC08-02 | An admin (via BC-14) can approve a partner only if it is MoL/PEF-recommended; approval sets APPROVED (active) and publishes `PartnerOnboarded` (#34) with `organizationName`. | US-49 AC2 |
| AC-BC08-03 | An approved partner can fetch the standard job schema (with descriptions, required flags, validation rules) and the onboarding guide link (BC-06 article URL). | US-49 AC3 |
| AC-BC08-04 | `GET /partners/standard-job-schema` lists every standard field (Schema.org JobPosting-based, from BC-07) with description and validation rule in Arabic and English. | US-50 AC1 |
| AC-BC08-05 | A partner can map each of its fields to a standard field (with optional transform) and save the mapping as a DRAFT version. | US-50 AC2 |
| AC-BC08-06 | Activating a mapping with unmapped required standard fields (G-XQ-38 partner set) fails with 422 `PARTNER_INTEGRATION_REQUIRED_FIELDS_UNMAPPED` listing them; saving the draft returns them as warnings. | US-50 AC3 |
| AC-BC08-07 | Partner jobs are delivered in Phase 1 by CSV upload through `PartnerJobFeed`; each accepted row produces exactly one `JobImportedFromPartner` (#35), rejected rows produce none and are reported with row number and reason. | US-50 AC4 (decision Q-DOM-02) |
| AC-BC08-08 | Every `JobImportedFromPartner` carries `sourceName` derived from the partner site (e.g. `samplejobsite.ps`). | US-51 AC1 |
| AC-BC08-09 | Every `JobImportedFromPartner` carries the backlink `sourceUrl` to the original advert; a row without a URL is rejected. | US-51 AC2 |
| AC-BC08-10 | Imported jobs are emitted only after BC-07 `JobPostingSchemaCompliance` reports them compliant, so BC-07 can apply its normal lifecycle. | US-51 AC3 (lifecycle: BC-07 AC-BC07-20) |
| AC-BC08-11 | Imports are refused for partners that are not APPROVED or have no ACTIVE mapping; suspending a partner leaves its existing postings untouched. | TD §10.1 INV 4, G-XQ-40 |
| AC-BC08-12 | Activating a new mapping retires the previous ACTIVE one; exactly one ACTIVE exists. | TD §10.1 INV 3 |
| AC-BC08-13 | Re-importing an unchanged row publishes no event. | G-XQ-40 |
| AC-BC08-14 | `POST /partners/{id}/imports` always answers 202 with a run ID; `GET …/imports/{runId}` shows status, counts and PI row errors only. | G-XQ-41 |
| AC-BC08-15 | One IAM user can be the contact of only one partner; a second registration by the same user fails with 409 `PARTNER_INTEGRATION_USER_ALREADY_PARTNER`. | G-XQ-13 |
| AC-BC08-17 | An ADMIN can start an import with `ignoreUnchangedHash = true`; every compliant row of that run is published as #35 even when its hash is unchanged. Partner users cannot set the option (403 `COMMON_FORBIDDEN`). | Q-SAGA-06, G-XQ-40, US-51 AC3 |
| AC-BC08-18 | A run left `RUNNING` for longer than `stuck-after` (default 30 min) is reclaimed with a WARN and completed; rows already published are not published again (hash), so a worker crash never leaves a run stuck. | Saga §6 (SAGA-PI-1) |
| AC-BC08-16 | No BC-08 domain or contracts class depends on BC-07 types; #35 carries the kernel `CanonicalJobPosting`; `PartnerOnboarded` passes the R18 personal-data name check. | XR-04, XR-25 (ArchUnit) |

---

## Appendix A — Open questions

All G0 decisions are applied. No question remains open.

| ID | Question | Type | Proposed default | Affects |
|---|---|---|---|---|
| BC08-Q01 | Event Map #35 payload has `sourceUrl` but no source name, yet BC-07 needs `SourceAttribution(sourceName, backlinkUrl)`. | CLOSED | Add `sourceName` to #35. | BC-08, BC-07, Event Map |
| | **Resolution: G-XQ-08** — `sourceName` is a version 1 field. | | | |
| BC08-Q02 | How are IAM users linked to a partner? Who submits the registration (US-49 AC1)? | CLOSED | Registering user has role `PARTNER`; `contactUserAccountId`; one user per partner. | BC-08, BC-01 |
| | **Resolution: G-XQ-13** — default accepted (see Appendix C-1 for the role grant). | | | |
| BC08-Q03 | How is `isMoLRecommended` set? | CLOSED | ADMIN via `SetMoLRecommended` (through BC-14). | BC-08, BC-14 |
| | **Resolution: §G.4 (accepted en bloc)** — default accepted. | | | |
| BC08-Q04 | `ExternalJobReference` ownership: PI never learns the `jobPostingId`. | CLOSED | BC-07 decides new vs update; PI keeps a hash only. | BC-08, BC-07 |
| | **Resolution: G-XQ-40** — default accepted. | | | |
| BC08-Q05 | Import reporting and sync vs async processing. | CLOSED | `import_run` + `import_row_error`; async 202. | BC-08 |
| | **Resolution: G-XQ-41** — PI reports its own row errors, async 202; JP failures go to JP inbox `REJECTED` + ops dashboard. | | | |
| BC08-Q06 | Which transforms are supported? | CLOSED | `DateFormat`, `EnumLookup`, `SplitList`. | BC-08 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC08-Q07 | Where does the onboarding guide (US-49 AC3) live? | CLOSED | BC-06 article; PI returns its URL. | BC-08, BC-06 |
| | **Resolution: G-XQ-10** — BC-06 `ContentQueries.findArticleUrl(slug, language)`. | | | |
| BC08-Q08 | Source label shown to seekers. | CLOSED | Host of the registered website without `www.`. | BC-08, BC-12 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC08-Q09 | Bounded-Contexts CSV lists `DataMappingConfigured`. | CLOSED | Not published. | BC-08 |
| | **Resolution: G-XQ-37** — Event Map wins. | | | |
| BC08-Q10 | Unique websites? Rejection state? | CLOSED | Unique (case-insensitive); no rejection state. | BC-08 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC08-Q11 | Imported postings when a partner is SUSPENDED. | CLOSED | Untouched; new imports refused. | BC-08, BC-07 |
| | **Resolution: G-XQ-40** — default accepted. | | | |
| BC08-Q12 | CSV limits. | CLOSED | 10 MB, 5 000 rows; larger → 413. | BC-08 |
| | **Resolution: §G.4** — default accepted. | | | |
| BC08-Q13 | Which standard fields are required? | CLOSED | `TITLE, DESCRIPTION, DATE_POSTED, VALID_THROUGH, EMPLOYMENT_TYPE, JOB_LOCATION_GOVERNORATE or JOB_LOCATION_TYPE, HIRING_ORGANIZATION_NAME (else sourceName), URL, IDENTIFIER`. | BC-08, BC-07 |
| | **Resolution: G-XQ-38** — default accepted; the required flags come from BC-07 `standardSchema()`. | | | |

Global: Q-PROC-01 answered (additive-only).

---

## Appendix B — Traceability

| Story AC | Covered by |
|---|---|
| US-49 AC1 | AC-BC08-01, AC-BC08-15 |
| US-49 AC2 | AC-BC08-02 |
| US-49 AC3 | AC-BC08-03 (guide content: BC-06) |
| US-50 AC1 | AC-BC08-04 (schema data: BC-07 AC-BC07-30) |
| US-50 AC2 | AC-BC08-05 |
| US-50 AC3 | AC-BC08-06 |
| US-50 AC4 | AC-BC08-07, AC-BC08-14 (CSV import per Q-DOM-02; push FR-24 / pull FR-100 out of scope) |
| US-51 AC1 | AC-BC08-08 |
| US-51 AC2 | AC-BC08-09 (display on listing: BC-12) |
| US-51 AC3 | AC-BC08-10, AC-BC08-11, AC-BC08-13, AC-BC08-17 (lifecycle, re-import, search and matching rules: BC-07 AC-BC07-20/32, BC-12, BC-11; admin override Q-SAGA-06) |
| Saga Catalog §6 (PartnerJobIngest) | AC-BC08-18 |
| Conformance (no US) | AC-BC08-16 |

---

## Appendix C — Revision notes for the orchestrator

| # | Note | Affects |
|---|---|---|
| C-1 | G-XQ-13 says "PARTNER: the role exists, but no Phase 1 endpoint requires it; the registering user holds the PARTNER role". BC-08 reads this as: `POST /partners` requires role `PARTNER`; all other partner endpoints authorise by ownership (`contactUserAccountId`) or ADMIN. Granting `PARTNER` to a user is an ADMIN action in BC-01/BC-14 (`assignRole`). Please confirm BC-01/BC-14 allow ADMIN to assign `PARTNER`; otherwise registration has no possible caller. | BC-01, BC-14 |
| C-2 | Event Map #35 "key payload" still lists `partnerId, externalJobRef, canonicalJob (Schema.org), sourceUrl` without `sourceName`, although G-XQ-08 accepted it as a version 1 field. Orchestrator to update the EM payload column. **Closed (CX-13, G2):** the Vault EM already lists `sourceName` (v1, G-XQ-08). | Event Map |
| C-4 | (G2) `ignoreUnchangedHash` is a BC-08-local option. BC-14 has no route for partner imports (ADMIN calls the BC-08 REST endpoint directly, as before); if BC-14 later wraps imports, it passes the flag through. | FYI BC-14 |
| C-3 | The BC-07 `StandardFieldView.property` names must stay 1:1 with the kernel `CanonicalJobPosting` component names, because the PI adapter maps them to `StandardField` and fails at startup on an unknown name (T-BC08-A14). | BC-07, FND |
