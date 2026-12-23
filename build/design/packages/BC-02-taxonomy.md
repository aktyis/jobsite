# BC-02 Skills & Occupation Taxonomy — Handover Package

| Field | Value |
|---|---|
| BC | BC-02 |
| Module folder | `taxonomy` |
| Java package | `org.jobsite.taxonomy.{domain,application,infrastructure,api,contracts}` |
| DB schema | `taxonomy` |
| Error code prefix | `TAXONOMY_` |
| Type | **Supporting** (Open Host Service with versioning; Shared Kernel codes) |
| Wave | 1 |
| Tactical Design § | §11 (plus §2, §2.1, §3 shared kernel, §13.1 BO routing `PublishTaxonomyRelease`, §17, §19 D7, §20 Q7) |
| Stories | US-56; partial: US-37 |
| Status | **REVISED (G-W1 errata, 2026-12-08)** |
| Date | 2026-11-28 (draft), 2026-11-30 (revision), 2026-12-03 (G2 errata), 2026-12-08 (G-W1 errata) |

**Revision log (2026-12-08, G-W1 errata)**
- A RETIRED item is final: `ProposeRename`, `ProposeSynonymChange` and `ProposeReferenceItemChange` (reorder or attribute change) of a RETIRED item fail `TAXONOMY_ITEM_ALREADY_RETIRED` (kind `INVALID_STATE`, HTTP 409, Foundations §9.1), the code `ProposeRetire` already returns; a CSV row that would rename or change the synonyms of a RETIRED item is a row error with the same code (G-W1-BC02-RETIRED, resolves P3-BC02-S1). INV-BC02-04, §7, §10, §12 updated; new AC-BC02-20, tests T-BC02-U21, T-BC02-I14.
- Reference items have no replacement link: a `ProposeRetire` of a `REFERENCE_ITEM` with a non-blank `replacedBy` is rejected with the existing `TAXONOMY_REPLACEMENT_INVALID` (HTTP 422, as on the other retire failures), whatever the value, even an ACTIVE item of the same list (G-W1-BC02-REPLACEDBY, replaces P3-BC02-MUT-D2 "accepted and ignored"). INV-BC02-04, §7, §10, §12 updated; new AC-BC02-21, tests T-BC02-U22, T-BC02-I14.
- §10 publish row lists the re-check codes `TAXONOMY_PARENT_NOT_FOUND` and `TAXONOMY_REPLACEMENT_INVALID` (both already in §7) (P3-BC02-MUT-D1).
- No contract change: `contracts.api` / `contracts.events` types are unchanged; `RetireRequest` and the command records keep their fields.

**Revision log (2026-12-03, G2 errata)**
- New reference list `LANGUAGE_LEVEL` (ordered, `order` = rank): `BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE`. Added to `ReferenceListKey`, §5.4, `V3`, and seeded in **all environments** in baseline release 1 (`V4`, §11 table). It is the provider for BC-07 `TaxonomyCodeChecker` (language requirement `levelCode`) and BC-09 `LanguageProficiencyView.levelCode` (CX-04, G2 §N). New AC-BC02-19, tests T-BC02-U20, T-BC02-I12; T-BC02-I01/I09 updated.
- `TaxonomyVersion` serialises as a JSON **number** on the wire (#36 `taxonomyVersion`, `SkillView.lastChangedInVersion`, `TaxonomyReleaseView.version`) once the kernel `KernelJacksonModule` writes single-`long` value-object records as numbers (CX-02). New test T-BC02-I13. BC-09 aligns its `long` fields to `TaxonomyVersion` (CX-03).
- Payload enums `TaxonomyItemType` and `ChangeType` are closed sets: adding a constant is breaking and needs `TaxonomyUpdatedV2` (CX-07, Foundations §6.5 item 7). Adding a `ReferenceListKey` constant (api enum, not in an event payload) stays an additive API change.

**Revision log (2026-11-30)**
- #36 `TaxonomyUpdated` is now `TaxonomyUpdated(TaxonomyVersion taxonomyVersion, List<TaxonomyChange> changes)` with enums `TaxonomyItemType` and `ChangeType` in `contracts.events`; `aggregateId()` = `"taxonomy"` so releases are delivered in version order (XR-24, XR-23). BC-02 owns this shape (BC09-Q09 closed, G.5).
- `TaxonomyVersion` is the kernel `long` type everywhere (records, DTOs, columns `bigint`) (XR-23).
- Removed the BC-01 `CurrentUser` row; the caller is the kernel `CurrentUser.actor()`; `proposedBy`/`publishedBy` are kernel `UserAccountId`; `TaxonomyAdministration.publishRelease` takes kernel `AdminId` (XR-03, G-XQ-03, G-XQ-12). `Result` in `contracts.api` allowed (XR-02, G-XQ-02).
- `TaxonomyReader` method names are authoritative; consumers map in their adapters (XR-47, BC09-Q08 closed). `ReferenceListKey` becomes an enum (`EDUCATION_LEVEL, INDUSTRY, COMPANY_SIZE, GOVERNORATE, LOCALITY`) (XR-47). No scored search (XR-48: CVA scores locally).
- Code format defers to Foundations K-11 (`^[A-Za-z0-9][A-Za-z0-9._:/-]*$`, ≤ 64); BC-02 does not tighten (G-XQ-23).
- Location reference data: `GOVERNORATE` list seeded with the 16 governorates and attribute `region` (`WEST_BANK`/`GAZA`); flat `LOCALITY` list (loaded by CSV); parent check deferred (G-XQ-24). Reference items gain `attributes`.
- The release publish is a **named multi-aggregate transaction exception** (G-XQ-19, Foundations §6.2).
- New events #48–#53: none published or consumed by BC-02. Versioning additive-only (Q-PROC-01).
- New ACs AC-BC02-15…18, new tests; Appendix A resolutions; Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Own the shared, bilingual, versioned vocabulary — skills, occupations, training programs and reference lists — so that seekers, jobs, analysis and search speak the same language. Consumers read through `TaxonomyReader`; they never write (TD §11). Changes are curated by administrators as a draft change set and published as **releases** (`TaxonomyUpdated`, #36), so consumers re-normalize in batches against a known version (D7).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `Skill`, `Occupation`, `TrainingProgram`, `ReferenceList`, `TaxonomyRelease` aggregates | Skill normalization of free text and fuzzy scoring (CVA `SkillNormalizer`, BC-09; XR-48) |
| Bilingual labels (AR + EN required) and synonyms | Flagging retired references in profiles/jobs (BC-04, BC-07 react to #36) |
| Add / rename / change synonyms / retire, collected in a draft change set | Schema.org JobPosting compliance (BC-07 `JobPostingSchemaCompliance`, kernel `schemaorg` records) |
| Publish a release → `TaxonomyUpdated` (#36) with `taxonomyVersion` and `changes[]` | Search filters UI (BC-12) |
| CSV import (into the draft change set) and CSV export (FR-43) | Automatic sync with ESCO updates |
| `TaxonomyReader` OHS (lookup, AR/EN search, reference lists, release log) | Reading taxonomy as of a past version (current published state only) |
| Seed from ESCO / ISCO-08 with Arabic labels (Q-DOM-07 accepted) | Locality → governorate parent check (G-XQ-24, deferred) |
| Location reference data: `GOVERNORATE` (with region) and `LOCALITY` lists (G-XQ-24) | |

---

## §2 Ubiquitous language

| Term | Meaning | Source |
|---|---|---|
| **Skill** | A standardized skill in the reference list (hard/soft), identified by `SkillCode`. | DDD §14 "Skill" |
| **Skill Type** | `HARD` / `SOFT` classification of a skill. (Primary/secondary importance belongs to a seeker's `SkillEntry`, BC-04.) | DDD "Skill Type", TD §6.1 |
| **Occupation** | A standardized job type in the occupations catalog (ISCO-08 hierarchy), identified by `OccupationCode`. | DDD "Occupation" |
| **Training Program** | A standardized training or certification entry, identified by `TrainingProgramCode`. | DDD "Training Program" |
| **Reference List** | A named list of reference values (`EDUCATION_LEVEL`, `INDUSTRY`, `COMPANY_SIZE`, `GOVERNORATE`, `LOCALITY`, `LANGUAGE_LEVEL`) with codes, labels, order and optional attributes. | TD §11.1, G-XQ-24 |
| **Governorate** | Item of the `GOVERNORATE` list (ISO 3166-2:PS code) with attribute `region` = `WEST_BANK` or `GAZA` (NFR-162). | G-XQ-24 |
| **Locality** | Item of the flat `LOCALITY` list; optional in a kernel `Location`, never defaulted. | G-XQ-24, Foundations K-15 |
| **Synonym** | An alternative term (in AR or EN) that means a skill; used by CVA to normalize mentions. | TD §11.1 |
| **Retire** | Withdraw an item from new selection without deleting it; existing references stay valid and get flagged. | US-56 AC2 |
| **Taxonomy Version** | Monotonic number identifying a published release (kernel `TaxonomyVersion(long)`, K-12). | TD §3 |
| **Taxonomy Release** | An immutable, published set of changes with a new version. | TD §11.1, D7 |
| **Change Set (draft)** | The admin's collected, not-yet-published proposed changes. | TD §11.1 "draft change set" |
| **Manage Taxonomy** | Admin command family: add, update, retire skills, occupations, trainings. | DDD "Manage Taxonomy" |
| **LocalizedText** | `{ ar, en }`, both required for reference data. | TD §3, §2 rule 9 |

No "vector" wording. *Candidate* / *Employer* are not used in this module.

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| BC-04 Job Seeker Profile | TAX upstream | **OHS / Shared Kernel** (`TaxonomyReader`, codes) + #36 | Skill/occupation/training lookups and search; governorate/locality validation; retired-item flagging on #36 |
| BC-05 Employer | TAX upstream | OHS (`TaxonomyReader.referenceList(INDUSTRY / COMPANY_SIZE / GOVERNORATE …)`) | Reference values for company profile (XR-47) |
| BC-07 Job Posting | TAX upstream | OHS / Shared Kernel + #36 | Category, skills, qualifications, location from standard lists (US-37 AC1) |
| BC-09 CV & Job Posting Analysis | TAX upstream | OHS (`TaxonomyReader`: labels + synonyms) + #36 | Normalization; re-normalize on new release; ignores `REFERENCE_ITEM` changes |
| BC-11 Matching | TAX upstream | Shared Kernel (`TaxonomyVersion`, codes) + OHS | Version-tagged profiles; reference lists (education order, governorate region) |
| BC-12 Job Discovery | TAX upstream | OHS + #36 | Filter values; refresh on new release |
| BC-14 Back-Office | TAX upstream | Customer/Supplier (sync `TaxonomyAdministration`) | `PublishTaxonomyRelease` routing + BO audit entry (TD §13.1, BC02-Q02) |
| Kernel security | – | `CurrentUser.actor()` (Foundations §8.2) | Actor ID and ADMIN role for admin commands (no BC-01 dependency, XR-03) |
| ESCO / ISCO-08 (external data) | TAX downstream | Seed via CSV import (no runtime link) | Initial content (BC02-Q05) |

Sync calls *→ TAX `TaxonomyReader` are listed in Event Map §6 (re-synced 2026-11-30).

---

## §4 Stories covered

| Story | Summary | Part owned here |
|---|---|---|
| US-56 | Manage taxonomies and reference data | All ACs (flagging part of AC2 is consumers') |
| US-37 *(partial)* | Standardized job data (taxonomy + Schema.org) | AC1 (standard lists with AR/EN search). AC2, AC3 are BC-07 |

---

## §5 Aggregates

### 5.1 `Skill` (root)

| Field | Java type | Notes |
|---|---|---|
| `code` | `SkillCode(String value)` (kernel, K-11) | unique, immutable |
| `label` | `LocalizedText(String ar, String en)` (kernel) | both required |
| `synonyms` | `Set<LocalizedTerm>` | `record LocalizedTerm(Language language, String term)` + derived `normalizedTerm` |
| `skillType` | `SkillType` enum `HARD, SOFT` | |
| `status` | `TaxonomyItemStatus` enum `ACTIVE, RETIRED` | |
| `replacedBy` | `SkillCode` (nullable) | only when RETIRED |
| `externalRef` | `URI` (nullable) | ESCO URI |
| `introducedInVersion`, `lastChangedInVersion` | kernel `TaxonomyVersion` | `retiredInVersion` nullable |
| `version` | `long` | optimistic lock |

### 5.2 `Occupation` (root)

`code: OccupationCode`, `label: LocalizedText`, `parent: OccupationCode?` (ISCO hierarchy), `status`, `replacedBy: OccupationCode?`, `externalRef: URI?`, version fields.

### 5.3 `TrainingProgram` (root)

`code: TrainingProgramCode`, `label: LocalizedText`, `provider: String?` (≤200), `status`, `replacedBy: TrainingProgramCode?`, version fields.

### 5.4 `ReferenceList` (root)

| Field | Java type | Notes |
|---|---|---|
| `key` | `ReferenceListKey` enum `EDUCATION_LEVEL, INDUSTRY, COMPANY_SIZE, GOVERNORATE, LOCALITY, LANGUAGE_LEVEL` | enum per XR-47; a new list is a code change (`LANGUAGE_LEVEL` added by CX-04) |
| `ordered` | `boolean` | `true` for `EDUCATION_LEVEL`, `COMPANY_SIZE`, `LANGUAGE_LEVEL` (`order` = rank, CX-04) |
| `allowedAttributes` | `Map<String, Set<String>>` | `GOVERNORATE`: `region ∈ {WEST_BANK, GAZA}` (required); others: none |
| `items` | `List<ReferenceItem>` | entity `ReferenceItem(ReferenceCode code, LocalizedText label, int order, Map<String,String> attributes, TaxonomyItemStatus status)` |

`ReferenceCode(String value)` follows the K-11 format (same pattern as the kernel codes).

### 5.5 `TaxonomyRelease` (root, immutable)

| Field | Java type |
|---|---|
| `version` | kernel `TaxonomyVersion(long value)` |
| `changes` | `List<ReleaseChange>`; `record ReleaseChange(TaxonomyItemType itemType, String code, ChangeType changeType)` |
| `publishedBy` | kernel `UserAccountId` (`ActorType.SYSTEM` → the reserved nil UUID for the baseline release) |
| `publishedAt` | `Instant` |
| `changeSetId` | `ChangeSetId(UUID value)` (nullable for the baseline release) |

Domain enums: `TaxonomyItemType { SKILL, OCCUPATION, TRAINING_PROGRAM, REFERENCE_ITEM }` (for `REFERENCE_ITEM` the code is `"<listKey>:<code>"`, e.g. `GOVERNORATE:PS-NBS`), `ChangeType { ADDED, RENAMED, RETIRED, SYNONYM_CHANGED }` (TD §11.1). The contract enums of the same names and values in `contracts.events` (§8.1) are mapped 1:1 by the application layer. A change to a reference item's `attributes` or `order` is reported as `RENAMED`.

### 5.6 `TaxonomyChangeSet` (root, draft) — see BC02-Q01

| Field | Java type | Notes |
|---|---|---|
| `id` | `ChangeSetId(UUID)` | |
| `status` | `ChangeSetStatus` enum `OPEN, PUBLISHED` | one `OPEN` at a time |
| `proposals` | `List<ProposedChange>` | entity `ProposedChange(ProposedChangeId id, TaxonomyItemType itemType, String code, ChangeType changeType, ProposalData data, UserAccountId proposedBy, Instant proposedAt)` |
| `openedAt`, `publishedAt` | `Instant` | |
| `publishedVersion` | `TaxonomyVersion` (nullable) | |

`ProposalData` is a sealed interface: `AddSkill(LocalizedText label, SkillType type, Set<LocalizedTerm> synonyms, URI externalRef)`, `RenameItem(LocalizedText label)`, `ChangeSynonyms(Set<LocalizedTerm> synonyms)`, `RetireItem(String replacedBy)`, `AddOccupation(LocalizedText label, OccupationCode parent, URI externalRef)`, `AddTrainingProgram(LocalizedText label, String provider)`, `AddReferenceItem(LocalizedText label, int order, Map<String,String> attributes)`, `ChangeReferenceItem(Integer order, Map<String,String> attributes)` (maps to `RENAMED` — BC02-Q01).

### 5.7 State machines

```mermaid
stateDiagram-v2
    direction LR
    state "Taxonomy item (Skill / Occupation / TrainingProgram / ReferenceItem)" as item {
        [*] --> ACTIVE: release applies ADDED
        ACTIVE --> ACTIVE: release applies RENAMED / SYNONYM_CHANGED
        ACTIVE --> RETIRED: release applies RETIRED
        RETIRED --> [*]
    }
```

```mermaid
stateDiagram-v2
    [*] --> OPEN: first proposal (or ImportTaxonomyCsv)
    OPEN --> OPEN: ProposeChange / WithdrawProposal
    OPEN --> PUBLISHED: PublishTaxonomyRelease / TaxonomyUpdated #36
    PUBLISHED --> [*]
```

There is no "delete" transition anywhere (retire, never delete). A release is immutable once created.

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC02-01 | Item codes follow Foundations K-11 (trimmed, ≤ 64 chars, `^[A-Za-z0-9][A-Za-z0-9._:/-]*$`), are unique per item type (per list for reference items) and immutable. | kernel `SkillCode.of` / `OccupationCode.of` / `TrainingProgramCode.of`, `ReferenceCode.of` (same pattern) + PK; `TaxonomyChangeSet.propose` checks published items and other proposals | US-56 AC1; TD §11.1; G-XQ-23 |
| INV-BC02-02 | Both labels (`ar`, `en`) are required and non-blank for every item. | `LocalizedText` (kernel) + `ProposalData` constructors | US-56 AC1; US-37 AC1; TD §2 rule 9 |
| INV-BC02-03 | A synonym (language + normalized term) belongs to at most one ACTIVE skill. | `SynonymUniquenessChecker` (at propose and at publish) + partial unique index | TD §11.1 (FR-82) |
| INV-BC02-04 | Items are retired, never deleted; a retired item keeps its code and labels. RETIRED is final: a RETIRED item accepts no further change (rename, synonym change, reorder or attribute change, retire) → `TAXONOMY_ITEM_ALREADY_RETIRED` (G-W1-BC02-RETIRED). `replacedBy`, if given, must be an ACTIVE item of the same type (after the release) and not the item itself; for a `REFERENCE_ITEM` `replacedBy` must be absent (reference items have no replacement link) → `TAXONOMY_REPLACEMENT_INVALID` (G-W1-BC02-REPLACEDBY). | aggregates (`retire`, `rename`, `changeSynonyms`, `changeItem`), `ReplacementSpecification`, `TaxonomyChangeSet.propose` | US-56 AC2; TD §11.1; G-W1 |
| INV-BC02-05 | Search and list operations of `TaxonomyReader` exclude RETIRED items by default; lookup by code returns RETIRED items with `status` and `replacedBy`, so consumers can flag, not break. | `TaxonomyReader` implementation | US-56 AC2 |
| INV-BC02-06 | An occupation's parent must exist (published or added in the same change set) and must not create a cycle. | `OccupationHierarchySpecification` | TD §11.1 |
| INV-BC02-07 | Reference item codes are unique within a list; in an ordered list `order` values are distinct among ACTIVE items (total order for "at least" comparisons). | `ReferenceList` | TD §11.1, §3 `EducationLevel` |
| INV-BC02-08 | Release versions are strictly increasing by 1 starting at 1; a release is immutable once published (no update path; DB trigger). | `TaxonomyRelease`, `ReleaseVersionPolicy`, trigger | US-56 AC3; TD §11.1 |
| INV-BC02-09 | Publishing a non-empty change set creates exactly one `TaxonomyRelease` and exactly one `TaxonomyUpdated` (#36) whose `changes[]` equals the release changes. An empty change set cannot be published. Sole exception: the migration-created **baseline release 1** (governorates) emits no #36; consumers read `currentVersion()` at start. | `PublishTaxonomyReleaseHandler`; `V4` migration | US-56 AC3; TD §11.1; G-XQ-24 |
| INV-BC02-10 | At most one OPEN change set exists; it holds at most one proposal per (item type, code). | `TaxonomyChangeSet`, partial unique index | BC02-Q01 |
| INV-BC02-11 | Proposals are not visible through `TaxonomyReader` until published; readers always see one complete published version. | reader reads only item tables; publish is one transaction (named exception G-XQ-19) | D7 |
| INV-BC02-12 | CSV import goes through the change-set path and is all-or-nothing: if any row is invalid nothing is proposed and every row error is reported. | `ImportTaxonomyCsvHandler` | US-56 AC4; TD §11.1 |
| INV-BC02-13 | Every proposal records `proposedBy` and `proposedAt`; every release records `publishedBy` and `publishedAt` (audit). | `ProposedChange`, `TaxonomyRelease` | US-56 AC3 |
| INV-BC02-14 | Only ADMIN may propose, withdraw, import, export or publish. | API `@PreAuthorize` (403 `COMMON_FORBIDDEN`, `COMMON_MFA_REQUIRED` without MFA) + application check on `Actor` (`TAXONOMY_FORBIDDEN` for in-process calls) | US-56 (role Administrator), DoD-5 |
| INV-BC02-15 | Every ACTIVE `GOVERNORATE` item has attribute `region ∈ {WEST_BANK, GAZA}`; attributes not declared for a list are rejected. `LOCALITY` items have no parent link in Phase 1. | `ReferenceList.allowedAttributes` | G-XQ-24, NFR-162 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `TermNormalizer` | Domain service (pure) | `String normalize(String term, Language lang)` | Trim, collapse spaces, lower-case (EN); AR: strip diacritics (tashkeel) and tatweel, unify alef forms (أ إ آ → ا), ى → ي, ة → ه. Used for synonym uniqueness and search. |
| `SynonymUniquenessChecker` | Domain service | `Result<Void> check(SkillCode owner, Set<LocalizedTerm> synonyms, SynonymIndex activeIndex, TaxonomyChangeSet draft)` | INV-BC02-03 → `TAXONOMY_SYNONYM_CONFLICT` |
| `OccupationHierarchySpecification` | Specification | `Result<Void> isSatisfiedBy(OccupationCode code, OccupationCode parent, OccupationGraph graph)` | INV-BC02-06 → `TAXONOMY_PARENT_NOT_FOUND`, `TAXONOMY_HIERARCHY_CYCLE` |
| `ReplacementSpecification` | Specification | `Result<Void> isSatisfiedBy(TaxonomyItemType type, String code, String replacedBy, ItemLookup lookup)` | INV-BC02-04 → `TAXONOMY_REPLACEMENT_INVALID`; for `type = REFERENCE_ITEM` any non-blank `replacedBy` fails (G-W1-BC02-REPLACEDBY) |
| Retired-item guard | Aggregate rule (`Skill`, `Occupation`, `TrainingProgram`, `ReferenceList.changeItem`) + `TaxonomyChangeSet.propose` | `rename` / `changeSynonyms` / `changeItem` / `retire` on a RETIRED item | INV-BC02-04 → `TAXONOMY_ITEM_ALREADY_RETIRED` (kind `INVALID_STATE`, 409; G-W1-BC02-RETIRED). Checked at propose time against the published state; `ReleaseApplier` repeats it at publish. |
| `ReferenceAttributeSpecification` | Specification | `Result<Void> isSatisfiedBy(ReferenceListKey key, Map<String,String> attributes)` | INV-BC02-15 → `TAXONOMY_ATTRIBUTE_INVALID` |
| `ReleaseVersionPolicy` | Policy | `TaxonomyVersion next(Optional<TaxonomyVersion> current)` | `current.next()`, or `new TaxonomyVersion(1)` if none |
| `ReleaseApplier` | Domain service | `List<ReleaseChange> apply(TaxonomyChangeSet draft, TaxonomyVersion version, ItemRepositories repos)` | Applies proposals to item aggregates in proposal order; re-checks all invariants against the post-release state; maps each proposal to one `ReleaseChange` |
| `TaxonomyCsvParser` | Domain service | `Result<List<ProposalData>> parse(TaxonomyItemType type, ReferenceListKey key, Reader csv)` | Format in BC02-Q04 (+ `region` column for `GOVERNORATE`); collects all row errors → `TAXONOMY_CSV_INVALID` with `rowErrors[]` |
| `TaxonomyCsvWriter` | Domain service | `void write(TaxonomyItemType type, Stream<?> items, Writer out)` | Same columns as import |
| `TaxonomyReleaseFactory` | Factory | `TaxonomyRelease create(TaxonomyVersion v, List<ReleaseChange> changes, UserAccountId publishedBy, ChangeSetId cs, Clock clock)` | Rejects empty `changes` |

**Named multi-aggregate transaction (G-XQ-19, Foundations §6.2):** `PublishTaxonomyRelease` writes the change set, the release and every affected item aggregate in one module-local transaction. Justification: no invariant spans them, but D7 forbids readers seeing a partial release (INV-BC02-11).

---

## §8 Events

Envelope: TD §2.1. Versioning: **additive-only** (Q-PROC-01).

### §8.1 Published

| Event | # | Trigger command | Payload (Java record) | aggregateType / aggregateId (partition) |
|---|---|---|---|---|
| `TaxonomyUpdated` | 36 | `PublishTaxonomyRelease` | `record TaxonomyUpdated(TaxonomyVersion taxonomyVersion, List<TaxonomyChange> changes)`; `record TaxonomyChange(TaxonomyItemType itemType, String code, ChangeType changeType)`; `enum TaxonomyItemType { SKILL, OCCUPATION, TRAINING_PROGRAM, REFERENCE_ITEM }`; `enum ChangeType { ADDED, RENAMED, RETIRED, SYNONYM_CHANGED }` | `TaxonomyRelease` / constant `"taxonomy"` (`aggregateId()` returns `"taxonomy"`; one ordering key → releases are processed in version order, Foundations §6.3.5) |

All four types live in `org.jobsite.taxonomy.contracts.events`. `taxonomyVersion` serializes as a JSON number (kernel `TaxonomyVersion(long)`; the kernel `KernelJacksonModule` writes a single-`long` value-object record as a number and reads it through the canonical constructor, so K-12 validation runs, CX-02). `TaxonomyItemType` and `ChangeType` are closed sets: a new constant is a breaking change and needs `TaxonomyUpdatedV2` (CX-07, Foundations §6.5 item 7). BC-02 is the source of truth for this shape (XR-24); consumers that do not care about `REFERENCE_ITEM` (BC-09) ignore those entries.
Not published (CSV lists them, Event Map does not; G-XQ-37): `SkillAdded`, `SkillRetired`.
Subscribers (Event Map #36): CVA re-normalize; JD refresh filters; JSP / JP flag references to retired items.

### §8.2 Consumed

None (TAX is the upstream reference; Event Map §3). New events #48–#53 do not concern TAX.

---

## §9 Integration

### §9.1 Events consumed → handler

None.

### §9.2 APIs called

None. The caller identity comes from the kernel `CurrentUser.actor()` (Foundations §8.2); the controller puts `Actor actor` into the command. The former "`CurrentUser` from BC-01" row is removed (XR-03).

### §9.3 Public API exposed (`org.jobsite.taxonomy.contracts.api`)

Method names below are **authoritative** (XR-47, BC09-Q08). Consumers keep their own port names (`skillStatus`, `isActive`, `rankOf`, `filterValues`, …) and map in their adapters to `findSkill(s)` / `findOccupation` / `findTrainingProgram` / `referenceList(ReferenceListKey, …)`. Search results carry no similarity score (XR-48).

```java
public interface TaxonomyReader {
    TaxonomyVersion currentVersion();

    Optional<SkillView> findSkill(SkillCode code);                       // returns RETIRED too
    List<SkillView> findSkills(Collection<SkillCode> codes);
    List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options); // ACTIVE only by default
    List<SkillView> findSkillsByTerm(String term, Language language);   // exact normalized label/synonym match, ACTIVE only (CVA)

    Optional<OccupationView> findOccupation(OccupationCode code);
    List<OccupationView> searchOccupations(String query, Language language, int limit);
    List<OccupationView> childrenOf(OccupationCode parent);              // null parent → roots

    Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code);
    List<TrainingProgramView> searchTrainingPrograms(String query, Language language, int limit);

    Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired);

    Optional<TaxonomyReleaseView> release(TaxonomyVersion version);
    List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive);  // consumers catching up
}

public interface TaxonomyAdministration {                                // called by BC-14 (TD §13.1)
    Result<TaxonomyVersion> publishRelease(AdminId actingAdmin);         // AdminId.value = UserAccountId.value (G-XQ-12)
    Result<ChangeSetView> currentChangeSet();
}

// DTO records and enums
public enum ReferenceListKey { EDUCATION_LEVEL, INDUSTRY, COMPANY_SIZE, GOVERNORATE, LOCALITY, LANGUAGE_LEVEL }  // LANGUAGE_LEVEL: CX-04
public enum SkillType { HARD, SOFT }
public enum TaxonomyItemStatus { ACTIVE, RETIRED }
public record SkillView(SkillCode code, String labelAr, String labelEn, SkillType skillType,
                        TaxonomyItemStatus status, SkillCode replacedBy, List<TermView> synonyms,
                        TaxonomyVersion lastChangedInVersion) {}
public record TermView(Language language, String term) {}
public record SkillSearchOptions(int limit, boolean includeRetired, SkillType skillType) {}
public record OccupationView(OccupationCode code, String labelAr, String labelEn, OccupationCode parent,
                             TaxonomyItemStatus status, OccupationCode replacedBy) {}
public record TrainingProgramView(TrainingProgramCode code, String labelAr, String labelEn, String provider,
                                  TaxonomyItemStatus status, TrainingProgramCode replacedBy) {}
public record ReferenceListView(ReferenceListKey key, boolean ordered, List<ReferenceItemView> items) {}
public record ReferenceItemView(String code, String labelAr, String labelEn, int order,
                                Map<String, String> attributes /* GOVERNORATE: region */, TaxonomyItemStatus status) {}
public record TaxonomyReleaseView(TaxonomyVersion version, Instant publishedAt,
                                  List<TaxonomyChange> changes /* contracts.events type */) {}
public record ChangeSetView(UUID changeSetId, List<ProposedChangeView> proposals) {}
public record ProposedChangeView(UUID proposalId, TaxonomyItemType itemType, String code, ChangeType changeType,
                                 UserAccountId proposedBy, Instant proposedAt) {}
```

Location validation for consumers (G-XQ-24): a kernel `Location(governorateCode, localityCode)` is valid when `governorateCode` is an ACTIVE item of `referenceList(GOVERNORATE)` and, if `localityCode` is present, it is an ACTIVE item of `referenceList(LOCALITY)`. No parent check in Phase 1. The owning module performs the check (Foundations K-15).

Consumers may cache reader results keyed by `currentVersion()` and invalidate on #36.

---

## §10 Commands and queries

All admin commands carry `Actor actor` (Foundations §8.2). Code-format failures return `TAXONOMY_INVALID_CODE` (the K-11 rule; the kernel `COMMON_INVALID_TAXONOMY_CODE` is mapped to it so the module API is uniform).

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| `ProposeAddSkill` | `ProposeAddSkillCommand(String code, String labelAr, String labelEn, SkillType type, List<TermView> synonyms, URI externalRef, Actor actor)` | `Result<ProposedChangeId>` | `TAXONOMY_INVALID_CODE`, `TAXONOMY_CODE_ALREADY_EXISTS`, `TAXONOMY_LABEL_REQUIRED`, `TAXONOMY_SYNONYM_CONFLICT`, `TAXONOMY_CHANGE_CONFLICT` | – | ADMIN |
| `ProposeAddOccupation` | `(String code, String labelAr, String labelEn, String parentCode, URI externalRef, Actor actor)` | `Result<ProposedChangeId>` | + `TAXONOMY_PARENT_NOT_FOUND`, `TAXONOMY_HIERARCHY_CYCLE` | – | ADMIN |
| `ProposeAddTrainingProgram` | `(String code, String labelAr, String labelEn, String provider, Actor actor)` | `Result<ProposedChangeId>` | as add skill (no synonyms) | – | ADMIN |
| `ProposeAddReferenceItem` | `(ReferenceListKey key, String code, String labelAr, String labelEn, int order, Map<String,String> attributes, Actor actor)` | `Result<ProposedChangeId>` | `TAXONOMY_INVALID_CODE`, `TAXONOMY_CODE_ALREADY_EXISTS`, `TAXONOMY_ORDER_INVALID`, `TAXONOMY_ATTRIBUTE_INVALID` | – | ADMIN |
| `ProposeRename` | `ProposeRenameCommand(TaxonomyItemType type, String code, String labelAr, String labelEn, Actor actor)` | `Result<ProposedChangeId>` | `TAXONOMY_ITEM_NOT_FOUND`, `TAXONOMY_ITEM_ALREADY_RETIRED` (item is RETIRED, G-W1), `TAXONOMY_LABEL_REQUIRED`, `TAXONOMY_CHANGE_CONFLICT` | – | ADMIN |
| `ProposeSynonymChange` | `(SkillCode code, List<TermView> synonyms, Actor actor)` | `Result<ProposedChangeId>` | `TAXONOMY_ITEM_NOT_FOUND`, `TAXONOMY_ITEM_ALREADY_RETIRED` (skill is RETIRED, G-W1), `TAXONOMY_SYNONYM_CONFLICT` | – | ADMIN |
| `ProposeRetire` | `ProposeRetireCommand(TaxonomyItemType type, String code, String replacedBy, Actor actor)` | `Result<ProposedChangeId>` | `TAXONOMY_ITEM_NOT_FOUND`, `TAXONOMY_ITEM_ALREADY_RETIRED`, `TAXONOMY_REPLACEMENT_INVALID` (incl. any non-blank `replacedBy` when `type = REFERENCE_ITEM`, G-W1) | – | ADMIN |
| `ProposeReferenceItemChange` | `(ReferenceListKey key, String code, Integer order, Map<String,String> attributes, Actor actor)` | `Result<ProposedChangeId>` | `TAXONOMY_ITEM_NOT_FOUND`, `TAXONOMY_ITEM_ALREADY_RETIRED` (item is RETIRED: no reorder, no attribute change, G-W1), `TAXONOMY_ORDER_INVALID`, `TAXONOMY_ATTRIBUTE_INVALID` | – | ADMIN |
| `WithdrawProposal` | `(ProposedChangeId id, Actor actor)` | `Result<Void>` | `TAXONOMY_PROPOSAL_NOT_FOUND` | – | ADMIN |
| `ImportTaxonomyCsv` | `ImportTaxonomyCsvCommand(TaxonomyItemType type, ReferenceListKey key /* for REFERENCE_ITEM */, InputStream csv, Actor actor)` | `Result<ImportReport(int proposed)>` | `TAXONOMY_CSV_INVALID` (with `rowErrors[]{row, code, errorCode}`; a row that would rename / change synonyms of a RETIRED item has `errorCode = TAXONOMY_ITEM_ALREADY_RETIRED`, G-W1), `TAXONOMY_CSV_TOO_LARGE` | – | ADMIN |
| `PublishTaxonomyRelease` | `PublishTaxonomyReleaseCommand(Actor actor)` | `Result<TaxonomyVersion>` | `TAXONOMY_CHANGE_SET_EMPTY`, `TAXONOMY_SYNONYM_CONFLICT` / `TAXONOMY_HIERARCHY_CYCLE` / `TAXONOMY_PARENT_NOT_FOUND` / `TAXONOMY_REPLACEMENT_INVALID` / `TAXONOMY_ATTRIBUTE_INVALID` (re-check; parent / replacement added P3-BC02-MUT-D1), `TAXONOMY_CONCURRENT_PUBLISH`, `TAXONOMY_FORBIDDEN` | `TaxonomyUpdated` #36 | ADMIN (also via BC-14 `publishRelease(AdminId)`) |
| Query `ExportTaxonomyCsv` | `(TaxonomyItemType type, ReferenceListKey key, boolean includeRetired)` | CSV stream (current published state) | – | – | ADMIN |
| Query `SearchSkills` / `SearchOccupations` / `SearchTrainingPrograms` | `(String q, Language lang, int limit, boolean includeRetired)` | `List<…View>` | `TAXONOMY_INVALID_QUERY` | – | any (incl. GUEST) |
| Query `GetItem` | `(TaxonomyItemType, String code)` | `Result<…View>` | `TAXONOMY_ITEM_NOT_FOUND` | – | any |
| Query `GetReferenceList` | `(ReferenceListKey, boolean includeRetired)` | `Result<ReferenceListView>` | `TAXONOMY_REFERENCE_LIST_NOT_FOUND` (unknown key string at the API) | – | any |
| Query `GetRelease` / `ListReleases` | `TaxonomyVersion` / `(int page, int size)` | `Result<TaxonomyReleaseView>` / kernel `Page<…>` | `TAXONOMY_RELEASE_NOT_FOUND` | – | any |
| Query `GetCurrentChangeSet` | – | `ChangeSetView` | – | – | ADMIN |

---

## §11 Persistence

Schema `taxonomy`. Foreign keys only inside the schema. All version columns are `bigint` (kernel `TaxonomyVersion(long)`).

| Table | Columns (SQL types) | PK | Unique / indexes |
|---|---|---|---|
| `skill` | `skill_code varchar(64)`, `label_ar varchar(200) not null`, `label_en varchar(200) not null`, `label_ar_norm varchar(200) not null`, `label_en_norm varchar(200) not null`, `skill_type varchar(8) not null`, `status varchar(8) not null`, `replaced_by varchar(64) null`, `external_ref varchar(512) null`, `introduced_in_version bigint not null`, `last_changed_in_version bigint not null`, `retired_in_version bigint null`, `version bigint not null` | `skill_code` | GIN trigram on `label_ar_norm`, `label_en_norm` (`pg_trgm`); `ix_skill_status` |
| `skill_synonym` | `skill_code varchar(64) not null references skill`, `language char(2) not null`, `term varchar(200) not null`, `normalized_term varchar(200) not null`, `active boolean not null` | (`skill_code`, `language`, `normalized_term`) | `ux_synonym_active (language, normalized_term) where active`; GIN trigram on `normalized_term` |
| `occupation` | `occupation_code varchar(64)`, `label_ar`, `label_en`, `label_ar_norm`, `label_en_norm` (varchar(200)), `parent_code varchar(64) null references occupation`, `status varchar(8)`, `replaced_by varchar(64) null`, `external_ref varchar(512) null`, version columns as `skill` | `occupation_code` | trigram on labels; `ix_occupation_parent` |
| `training_program` | `code varchar(64)`, labels + norms, `provider varchar(200) null`, `status`, `replaced_by`, version columns | `code` | trigram on labels |
| `reference_list` | `list_key varchar(48)`, `ordered boolean not null`, `version bigint not null` | `list_key` | – |
| `reference_list_item` | `list_key varchar(48) references reference_list`, `code varchar(64)`, `label_ar varchar(200) not null`, `label_en varchar(200) not null`, `sort_order int not null`, `attributes jsonb not null default '{}'`, `status varchar(8) not null`, `introduced_in_version bigint not null`, `retired_in_version bigint null` | (`list_key`, `code`) | `ux_ref_item_order (list_key, sort_order) where status = 'ACTIVE'`; `ix_ref_item_region ((attributes->>'region')) where list_key = 'GOVERNORATE'` |
| `taxonomy_change_set` | `change_set_id uuid`, `status varchar(12) not null`, `opened_at timestamptz not null`, `published_at timestamptz null`, `published_version bigint null`, `version bigint not null` | `change_set_id` | `ux_change_set_open ((true)) where status = 'OPEN'` |
| `proposed_change` | `proposal_id uuid`, `change_set_id uuid not null references taxonomy_change_set`, `item_type varchar(20) not null`, `item_code varchar(120) not null`, `change_type varchar(20) not null`, `data jsonb not null`, `proposed_by uuid not null`, `proposed_at timestamptz not null`, `seq int not null` | `proposal_id` | `ux_proposal_item (change_set_id, item_type, item_code)` |
| `taxonomy_release` | `version bigint`, `change_set_id uuid null`, `published_by uuid not null`, `published_at timestamptz not null` | `version` | – |
| `taxonomy_release_change` | `version bigint references taxonomy_release`, `seq int`, `item_type varchar(20)`, `item_code varchar(120)`, `change_type varchar(20)` | (`version`, `seq`) | `ix_release_change_item (item_type, item_code)` |
| `outbox`, `inbox` | created by `db/kernel/V0_1__outbox_inbox.sql` (Foundations §7.4) | | |

**Flyway outline**
- `V1__taxonomy_init.sql` — `create extension if not exists pg_trgm`; tables, indexes.
- `V2__taxonomy_release_immutable.sql` — trigger rejecting `UPDATE`/`DELETE` on `taxonomy_release` and `taxonomy_release_change`.
- `V3__seed_reference_lists.sql` — lists `EDUCATION_LEVEL (ordered)`, `INDUSTRY`, `COMPANY_SIZE (ordered)`, `GOVERNORATE`, `LOCALITY`, `LANGUAGE_LEVEL (ordered)` (items of the first three and `LOCALITY` are loaded by CSV, BC02-Q05).
- `V4__seed_baseline_governorates.sql` — **all environments**: baseline release 1 (`published_by` = nil UUID, no change set, no outbox row, INV-BC02-09 exception) adding the 16 `GOVERNORATE` items and the 5 `LANGUAGE_LEVEL` items below (CX-04). The contracts are not locked yet and no environment has run V4, so the language levels go into the same baseline release (no V5).
- `R__seed_fixture_release.sql` *(dev/test profile only)* — small fixture published as release 2 (BC02-Q05), incl. a few `LOCALITY` items.

Baseline `GOVERNORATE` items (codes ISO 3166-2:PS; `order` = table order):

| Code | label_en | label_ar | region |
|---|---|---|---|
| `PS-JEN` | Jenin | جنين | WEST_BANK |
| `PS-TBS` | Tubas | طوباس | WEST_BANK |
| `PS-TKM` | Tulkarm | طولكرم | WEST_BANK |
| `PS-NBS` | Nablus | نابلس | WEST_BANK |
| `PS-QQA` | Qalqilya | قلقيلية | WEST_BANK |
| `PS-SLT` | Salfit | سلفيت | WEST_BANK |
| `PS-RBH` | Ramallah and Al-Bireh | رام الله والبيرة | WEST_BANK |
| `PS-JRH` | Jericho and Al-Aghwar | أريحا والأغوار | WEST_BANK |
| `PS-JEM` | Jerusalem | القدس | WEST_BANK |
| `PS-BTH` | Bethlehem | بيت لحم | WEST_BANK |
| `PS-HBN` | Hebron | الخليل | WEST_BANK |
| `PS-NGZ` | North Gaza | شمال غزة | GAZA |
| `PS-GZA` | Gaza | غزة | GAZA |
| `PS-DEB` | Deir al-Balah | دير البلح | GAZA |
| `PS-KYS` | Khan Yunis | خان يونس | GAZA |
| `PS-RFH` | Rafah | رفح | GAZA |

Labels to be confirmed by MoL/PEF before go-live (operational, through a normal release if changed).

Baseline `LANGUAGE_LEVEL` items (CX-04, G2 §N; ordered list, `order` = rank, lowest first; no attributes):

| Order | Code | label_en | label_ar |
|---|---|---|---|
| 1 | `BASIC` | Basic | أساسي |
| 2 | `INTERMEDIATE` | Intermediate | متوسط |
| 3 | `ADVANCED` | Advanced | متقدم |
| 4 | `FLUENT` | Fluent | طليق |
| 5 | `NATIVE` | Native | لغة أم |

Codes and order are fixed by G2. The Arabic labels need native review (same rule as the kernel messages, G1); a label change is a normal release. Consumers compare levels by `order` (`referenceList(LANGUAGE_LEVEL).items[].order`), never by code text.

---

## §12 REST endpoints

All under `/api/v1`. Read endpoints are public (GUEST and all roles); admin endpoints require ADMIN with MFA (403 `COMMON_FORBIDDEN` / `COMMON_MFA_REQUIRED`, Foundations §8.2, §8.4).

| Method | Path | Role | Request DTO | Response DTO | Success | Errors (status → code) |
|---|---|---|---|---|---|---|
| GET | `/skills?q&lang&type&includeRetired&limit` | any | – | `List<SkillResponse>` | 200 | 400 `TAXONOMY_INVALID_QUERY` |
| GET | `/skills/{code}` | any | – | `SkillResponse` | 200 | 404 `TAXONOMY_ITEM_NOT_FOUND` |
| GET | `/occupations?q&lang&parent&limit` | any | – | `List<OccupationResponse>` | 200 | 400 |
| GET | `/occupations/{code}` | any | – | `OccupationResponse` | 200 | 404 |
| GET | `/training-programs?q&lang&limit` | any | – | `List<TrainingProgramResponse>` | 200 | 400 |
| GET | `/training-programs/{code}` | any | – | `TrainingProgramResponse` | 200 | 404 |
| GET | `/reference-lists/{listKey}?includeRetired` | any | – | `ReferenceListResponse(key, ordered, items[{code, labelAr, labelEn, order, attributes, status}])` | 200 | 404 `TAXONOMY_REFERENCE_LIST_NOT_FOUND` |
| GET | `/taxonomy-releases?page&size` | any | – | `Page<TaxonomyReleaseResponse>` | 200 | – |
| GET | `/taxonomy-releases/current` | any | – | `TaxonomyReleaseResponse` | 200 | 404 `TAXONOMY_RELEASE_NOT_FOUND` (none yet) |
| GET | `/taxonomy-releases/{version}` | any | – | `TaxonomyReleaseResponse` | 200 | 404 |
| GET | `/taxonomy-change-sets/current` | ADMIN | – | `ChangeSetResponse` | 200 | 403 |
| POST | `/taxonomy-change-sets/current/skills` | ADMIN | `AddSkillRequest(code, labelAr, labelEn, skillType, synonyms[], externalRef)` | `ProposalResponse(proposalId)` | 201 | 400 `TAXONOMY_INVALID_CODE` / `TAXONOMY_LABEL_REQUIRED`; 409 `TAXONOMY_CODE_ALREADY_EXISTS` / `TAXONOMY_SYNONYM_CONFLICT` / `TAXONOMY_CHANGE_CONFLICT` |
| POST | `/taxonomy-change-sets/current/occupations` | ADMIN | `AddOccupationRequest(code, labelAr, labelEn, parentCode, externalRef)` | `ProposalResponse` | 201 | + 422 `TAXONOMY_PARENT_NOT_FOUND` / `TAXONOMY_HIERARCHY_CYCLE` |
| POST | `/taxonomy-change-sets/current/training-programs` | ADMIN | `AddTrainingProgramRequest(code, labelAr, labelEn, provider)` | `ProposalResponse` | 201 | 400; 409 |
| POST | `/taxonomy-change-sets/current/reference-lists/{listKey}/items` | ADMIN | `AddReferenceItemRequest(code, labelAr, labelEn, order, attributes)` | `ProposalResponse` | 201 | 404; 409; 422 `TAXONOMY_ORDER_INVALID` / `TAXONOMY_ATTRIBUTE_INVALID` |
| POST | `/taxonomy-change-sets/current/renames` | ADMIN | `RenameRequest(itemType, code, labelAr, labelEn)` | `ProposalResponse` | 201 | 404; 400; 409 `TAXONOMY_ITEM_ALREADY_RETIRED` (G-W1) / `TAXONOMY_CHANGE_CONFLICT` |
| POST | `/taxonomy-change-sets/current/synonym-changes` | ADMIN | `SynonymChangeRequest(skillCode, synonyms[])` | `ProposalResponse` | 201 | 404; 409 `TAXONOMY_ITEM_ALREADY_RETIRED` (G-W1) / `TAXONOMY_SYNONYM_CONFLICT` |
| POST | `/taxonomy-change-sets/current/retirements` | ADMIN | `RetireRequest(itemType, code, replacedBy)` | `ProposalResponse` | 201 | 404; 409 `TAXONOMY_ITEM_ALREADY_RETIRED`; 422 `TAXONOMY_REPLACEMENT_INVALID` (also: `itemType = REFERENCE_ITEM` with a non-blank `replacedBy`, G-W1) |
| POST | `/taxonomy-change-sets/current/reference-item-changes` | ADMIN | `ReferenceItemChangeRequest(listKey, code, order, attributes)` | `ProposalResponse` | 201 | 404; 409 `TAXONOMY_ITEM_ALREADY_RETIRED` (G-W1); 422 `TAXONOMY_ORDER_INVALID` / `TAXONOMY_ATTRIBUTE_INVALID` |
| DELETE | `/taxonomy-change-sets/current/proposals/{proposalId}` | ADMIN | – | – | 204 | 404 `TAXONOMY_PROPOSAL_NOT_FOUND` |
| POST | `/taxonomy-imports?itemType&listKey` (multipart `file`) | ADMIN | CSV | `ImportReportResponse(proposed)` | 201 | 400 `TAXONOMY_CSV_INVALID` (body has `rowErrors[]`); 413 `TAXONOMY_CSV_TOO_LARGE` |
| GET | `/taxonomy-exports?itemType&listKey&includeRetired` | ADMIN | – | `text/csv` | 200 | 400 |
| POST | `/taxonomy-releases` | ADMIN | – | `TaxonomyReleaseResponse` | 201 | 409 `TAXONOMY_CHANGE_SET_EMPTY` / `TAXONOMY_CONCURRENT_PUBLISH`; 422 re-check errors |

---

## §13 Test cases

### §13.1 Unit (domain)

| ID | Given | When | Then | Trace |
|---|---|---|---|---|
| T-BC02-U01 | `LocalizedText(ar="", en="Welding")` | construct | `TAXONOMY_LABEL_REQUIRED` | INV-02 |
| T-BC02-U02 | codes `"bad code!"`, `"-x"`, 65 chars / `"esco/S1.2.3"`, `"isco:7212"`, `"A-1_b"` | propose add skill | `TAXONOMY_INVALID_CODE` ×3 / ok ×3 (K-11, `/` allowed) | INV-01, G-XQ-23 |
| T-BC02-U03 | `TermNormalizer` | normalize `"إدارة  المشاريع"` and `"اداره المشاريع"` | equal | INV-03 |
| T-BC02-U04 | active skill A has synonym (EN,"excel") | propose skill B with synonym (EN,"Excel ") | `TAXONOMY_SYNONYM_CONFLICT` | INV-03 |
| T-BC02-U05 | retired skill A had synonym "excel" | propose B with "excel" | ok | INV-03 |
| T-BC02-U06 | ACTIVE skill | retire with replacedBy = itself | `TAXONOMY_REPLACEMENT_INVALID` | INV-04 |
| T-BC02-U07 | ACTIVE skill | retire with replacedBy = RETIRED skill | `TAXONOMY_REPLACEMENT_INVALID` | INV-04 |
| T-BC02-U08 | RETIRED skill | retire again | `TAXONOMY_ITEM_ALREADY_RETIRED` | INV-04 |
| T-BC02-U09 | occupations A→B (B parent A) | propose A with parent B | `TAXONOMY_HIERARCHY_CYCLE` | INV-06 |
| T-BC02-U10 | parent code unknown and not in draft | propose occupation | `TAXONOMY_PARENT_NOT_FOUND`; parent added in same draft → ok | INV-06 |
| T-BC02-U11 | ordered list with active orders {1,2,3} | add item with order 2 | `TAXONOMY_ORDER_INVALID` | INV-07 |
| T-BC02-U12 | unordered list | add duplicate code | `TAXONOMY_CODE_ALREADY_EXISTS` | INV-07 |
| T-BC02-U13 | no release | `ReleaseVersionPolicy.next(empty)` | `TaxonomyVersion(1)`; next(5) → 6 | INV-08 |
| T-BC02-U14 | OPEN change set with proposal for SKILL:S1 | propose rename SKILL:S1 | `TAXONOMY_CHANGE_CONFLICT` | INV-10 |
| T-BC02-U15 | `TaxonomyReleaseFactory` | create with empty changes | rejected | INV-09 |
| T-BC02-U16 | draft {add S1, rename S2, retire S3, synonyms S4} | `ReleaseApplier.apply(v=7)` | changes = [S1 ADDED, S2 RENAMED, S3 RETIRED, S4 SYNONYM_CHANGED]; items carry `lastChangedInVersion=7` | INV-09 |
| T-BC02-U17 | CSV with 3 rows, row 2 missing `label_ar` | parse | `TAXONOMY_CSV_INVALID`, rowErrors = [{row 2, LABEL_REQUIRED}], nothing returned | INV-12 |
| T-BC02-U18 | `GOVERNORATE` list | add item without `region`; with `region=SINAI`; with `region=GAZA`; `INDUSTRY` item with `region=GAZA` | `ATTRIBUTE_INVALID`; `ATTRIBUTE_INVALID`; ok; `ATTRIBUTE_INVALID` | INV-15, AC-16 |
| T-BC02-U20 | `ReferenceList(LANGUAGE_LEVEL, ordered=true)` with the 5 baseline items | add item `C2` with order 3; add `FLUENT` again; add item with `region=GAZA` | `ORDER_INVALID`; `CODE_ALREADY_EXISTS`; `ATTRIBUTE_INVALID` | INV-07, INV-15, AC-19 |
| T-BC02-U19 | contract mapping | map domain `ReleaseChange(REFERENCE_ITEM, "GOVERNORATE:PS-NBS", RENAMED)` to `TaxonomyChange` | same enum names and code; `TaxonomyUpdated.aggregateId()` = `"taxonomy"` | AC-15 |
| T-BC02-U21 | published RETIRED skill S9, RETIRED occupation O9, RETIRED `EDUCATION_LEVEL` item `DIPLOMA` (G-W1) | propose rename S9; rename O9; synonym change S9; `ProposeReferenceItemChange(EDUCATION_LEVEL, DIPLOMA, order 9, null)`; same with only attributes; CSV import row renaming S9 | `TAXONOMY_ITEM_ALREADY_RETIRED` ×5 and nothing proposed; import → `TAXONOMY_CSV_INVALID` with rowError `{row, S9, TAXONOMY_ITEM_ALREADY_RETIRED}`; change set unchanged | INV-04, AC-20 |
| T-BC02-U22 | published ACTIVE `EDUCATION_LEVEL` items `DIPLOMA`, `BACHELOR` (G-W1) | `ProposeRetire(REFERENCE_ITEM, "EDUCATION_LEVEL:DIPLOMA", "BACHELOR")`; with `"UNKNOWN"`; with `replacedBy` null / blank | `TAXONOMY_REPLACEMENT_INVALID` ×2, nothing proposed; null / blank → ok (proposal created) | INV-04, AC-21 |

### §13.2 Application

Doubles: in-memory repositories, `RecordingOutbox`, fixed `Clock`, `Actor` fixtures (`ADMIN` user, `JOB_SEEKER` user, `Actor.guest()`).

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC02-A01 | `ProposeAddSkill` valid | OPEN change set created, proposal with `proposedBy = actor.userAccountId()`, `proposedAt`; reader does not return the skill | AC-01, AC-07 |
| T-BC02-A02 | `PublishTaxonomyRelease` with 2 proposals, current version 3 | release 4; items applied; outbox one `TaxonomyUpdated(TaxonomyVersion(4), [2 TaxonomyChange])` with `aggregateId = "taxonomy"`; change set PUBLISHED | AC-05, AC-06, AC-15 |
| T-BC02-A03 | `PublishTaxonomyRelease` with empty draft | `TAXONOMY_CHANGE_SET_EMPTY`; no outbox row | AC-06 |
| T-BC02-A04 | `ProposeRetire` + publish | `findSkill` returns RETIRED + replacedBy; `searchSkills` excludes it; `includeRetired=true` includes it | AC-03, AC-04 |
| T-BC02-A05 | `searchSkills("لحام", AR)` and `("weld", EN)` | both return skill "Welding / لحام" (label or synonym, trigram/prefix) | AC-02 |
| T-BC02-A06 | `ImportTaxonomyCsv` valid 100 rows | 100 proposals | AC-08 |
| T-BC02-A07 | `ImportTaxonomyCsv` with 1 invalid row | `TAXONOMY_CSV_INVALID` with row errors; 0 proposals | AC-08 |
| T-BC02-A08 | `ExportTaxonomyCsv(SKILL)` then re-import into a fresh module | identical published state after publish | AC-09 |
| T-BC02-A09 | `ProposeAddSkill` with a `JOB_SEEKER` actor (in-process) | `TAXONOMY_FORBIDDEN` | AC-10 |
| T-BC02-A10 | `TaxonomyAdministration.publishRelease(AdminId(a))` from BC-14 | same as A02, `publishedBy = UserAccountId(a)` | AC-05 |
| T-BC02-A11 | `releasesSince(TaxonomyVersion(2))` after releases 3, 4 | [3, 4] in order | AC-06, AC-14 |
| T-BC02-A12 | `ImportTaxonomyCsv(REFERENCE_ITEM, LOCALITY)` 3 rows + publish; `referenceList(LOCALITY)` | 3 ACTIVE localities, no `attributes`; #36 lists 3 `REFERENCE_ITEM ADDED` entries with codes `LOCALITY:<code>` | AC-17 |
| T-BC02-A13 | `ProposeReferenceItemChange(GOVERNORATE, PS-GZA, null, {region: GAZA})` (no-op attribute) and `(…, order 20)` + publish | change reported `RENAMED`; order updated | AC-16 |

### §13.3 Integration (Testcontainers PostgreSQL + Flyway)

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC02-I01 | Flyway V1–V4 (with `db/kernel`) | schema `taxonomy` incl. `outbox`, `inbox`; `pg_trgm` present; no cross-schema FK; 6 reference lists | §11 |
| T-BC02-I02 | Publish release | item updates, `taxonomy_release`, `taxonomy_release_change`, change set status and outbox row committed in one transaction; injected failure rolls all back | AC-05, AC-07 |
| T-BC02-I03 | Two concurrent `PublishTaxonomyRelease` | one succeeds, other `TAXONOMY_CONCURRENT_PUBLISH` (PK on version / optimistic lock); versions contiguous | AC-06 |
| T-BC02-I04 | `UPDATE taxonomy_release` | trigger exception | AC-06 |
| T-BC02-I05 | Insert two active synonyms with same (language, normalized_term) | `ux_synonym_active` violation | AC-11 |
| T-BC02-I06 | Second OPEN change set | `ux_change_set_open` violation | INV-10 |
| T-BC02-I07 | Search 10,000 seeded skills by 3-letter AR prefix | < 200 ms, uses trigram index | AC-02, DoD-4 |
| T-BC02-I08 | MockMvc `POST /taxonomy-imports` with CSV (UTF-8 BOM, Arabic labels) | 201, proposals stored with correct Arabic text | AC-08 |
| T-BC02-I09 | After V4 on an empty DB: `currentVersion()`, `referenceList(GOVERNORATE)`, `referenceList(LANGUAGE_LEVEL)`, outbox | version 1; 16 ACTIVE governorates, 11 `WEST_BANK` + 5 `GAZA`, both labels non-blank; 5 ACTIVE language levels; outbox empty | AC-16, AC-18, AC-19 |
| T-BC02-I12 | After V4: `referenceList(LANGUAGE_LEVEL, false)` | `ordered = true`; codes in order `BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE` with `order` 1…5; `introducedInVersion = 1`; `FLUENT` present and ACTIVE, `C1` absent | AC-19, CX-04 |
| T-BC02-I13 | Relay serialises a #36 with `TaxonomyVersion(5)`; MockMvc `GET` of a skill and of release 5 | outbox payload `"taxonomyVersion":5` (JSON number, not an object); REST `lastChangedInVersion` and `version` are numbers; deserialising `{"taxonomyVersion":0}` fails K-12 validation | AC-15, CX-02 |
| T-BC02-I10 | Relay delivers releases 5 and 6 published back-to-back | both envelopes have `aggregateId = "taxonomy"`; consumer test double receives 5 before 6 | AC-15 |
| T-BC02-I11 | MockMvc admin endpoint with stub header `roles=ADMIN;mfa=false` / `roles=JOB_SEEKER` | 403 `COMMON_MFA_REQUIRED` / 403 `COMMON_FORBIDDEN` | AC-10 |
| T-BC02-I14 | MockMvc (ADMIN, MFA) after a release retiring skill S9 and `EDUCATION_LEVEL:DIPLOMA` (G-W1): `POST …/renames` (S9), `POST …/synonym-changes` (S9), `POST …/reference-item-changes` (DIPLOMA, new order); `POST …/retirements {itemType: REFERENCE_ITEM, code: "EDUCATION_LEVEL:BACHELOR", replacedBy: "MASTER"}` | 409 `TAXONOMY_ITEM_ALREADY_RETIRED` ×3; 422 `TAXONOMY_REPLACEMENT_INVALID`; problem+json with `code` and `correlationId`; no proposal stored | AC-20, AC-21 |

---

## §14 Acceptance

### §14.1 Worked slice — `PublishTaxonomyRelease` → `TaxonomyUpdated` (#36)

1. **Endpoint.** `POST /api/v1/taxonomy-releases` (ADMIN with MFA) → `TaxonomyReleaseController.publish()` → `PublishTaxonomyReleaseCommand(currentUser.actor())`.
2. **Handler.** `PublishTaxonomyReleaseHandler.handle(cmd)` (one transaction per `CommandBus.send`, K-41; `select … for update` on the open change set):
   - `actor.hasRole(ADMIN)` else `TAXONOMY_FORBIDDEN`.
   - `changeSetRepository.findOpenForUpdate()`; absent or no proposals → `TAXONOMY_CHANGE_SET_EMPTY`.
   - `version = releaseVersionPolicy.next(releaseRepository.latestVersion())`.
3. **Aggregates.** `ReleaseApplier.apply(changeSet, version, repos)` loads each affected `Skill` / `Occupation` / `TrainingProgram` / `ReferenceList`, calls `add…` / `rename` / `changeSynonyms` / `retire` / `changeItem`, re-checks INV-01…07 and INV-15 on the post-release state; returns `List<ReleaseChange>`. `TaxonomyReleaseFactory.create(version, changes, actor.userAccountId(), changeSet.id(), clock)`; `changeSet.markPublished(version, clock)`. (Named multi-aggregate exception, G-XQ-19.)
4. **Repositories.** Save items, `releaseRepository.save(release)` (PK on `version` guards concurrency), `changeSetRepository.save(changeSet)`.
5. **Outbox.** `EventPublisher.publish(new TaxonomyUpdated(version, mapToContract(changes)))` → envelope `eventType "TaxonomyUpdated"`, `version 1`, `aggregateType "TaxonomyRelease"`, `aggregateId "taxonomy"` — same transaction.
6. **Response.** 201 `TaxonomyReleaseResponse(version, publishedAt, changes)`. Relay delivers to CVA, JD, JSP, JP in version order.
Tests: T-BC02-U13, U16, U19, A02, A03, I02, I03, I10.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC02-01 | ADMIN can propose adding skills, occupations, training programs and reference items; each requires a valid unique code and both AR and EN labels. | US-56 AC1 |
| AC-BC02-02 | Skills, occupations and training programs can be searched by label or synonym in Arabic and English (Arabic spelling variants normalized); results contain both labels. | US-37 AC1, US-56 AC1 |
| AC-BC02-03 | ADMIN can propose renaming, changing synonyms and retiring items; there is no delete operation. | US-56 AC1, AC2 |
| AC-BC02-04 | After a release retires an item, search and list endpoints no longer offer it, while lookup by code still returns it with `status=RETIRED` and `replacedBy`. | US-56 AC2 |
| AC-BC02-05 | Publishing a non-empty change set creates release `current+1`, applies all proposals, and writes one `TaxonomyUpdated` (#36) with `taxonomyVersion` and `changes[]` to the outbox in the same transaction. | US-56 AC3 |
| AC-BC02-06 | Release versions are contiguous and strictly increasing; releases cannot be modified; an empty change set cannot be published. | US-56 AC3 |
| AC-BC02-07 | Every proposal records who proposed it and when; every release records who published it and when; proposals are invisible to readers until published. | US-56 AC3, D7 |
| AC-BC02-08 | ADMIN can import a CSV of items into the draft change set; an invalid file proposes nothing and returns every row error. | US-56 AC4 |
| AC-BC02-09 | ADMIN can export the current published items of a type as CSV in the same format accepted by import. | US-56 AC4 |
| AC-BC02-10 | Only ADMIN (with MFA) can propose, withdraw, import, export or publish; reads are open to every role including GUEST. | US-56, DoD-5, NFR-22 |
| AC-BC02-11 | A synonym can never be attached to two active skills at once (rejected at propose and at publish). | TD §11.1, FR-82 |
| AC-BC02-12 | An occupation cannot reference a missing parent or form a cycle. | TD §11.1 |
| AC-BC02-13 | Ordered reference lists (e.g. `EDUCATION_LEVEL`) keep distinct order values for active items, exposed through `ReferenceListView.items[].order`. | TD §11.1, §3 |
| AC-BC02-14 | `TaxonomyReader.releasesSince(v)` returns all later releases in version order so a consumer can catch up. | D7 |
| AC-BC02-15 | Every #36 carries `taxonomyVersion` as a kernel `TaxonomyVersion` and typed `changes[]` (`itemType`, `code`, `changeType` enums), and all #36 envelopes share `aggregateId = "taxonomy"`, so consumers receive releases in version order. | XR-24, Foundations §6.3.5 |
| AC-BC02-16 | `referenceList(GOVERNORATE)` returns the governorates, each with attribute `region` = `WEST_BANK` or `GAZA`; a governorate without a valid region cannot be added or published. | G-XQ-24, NFR-162 |
| AC-BC02-17 | `referenceList(LOCALITY)` is a flat list (no parent) loadable through CSV import and published like any other reference item. | G-XQ-24 |
| AC-BC02-18 | A fresh installation already contains baseline release 1 with the 16 governorates (no #36 emitted for it). | G-XQ-24 |
| AC-BC02-19 | `referenceList(LANGUAGE_LEVEL)` returns the ordered list `BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE` (order = rank 1…5) in every environment from baseline release 1; it is the only source of valid language-level codes for BC-07 and BC-09. | CX-04, G2 §N |
| AC-BC02-20 | A RETIRED item cannot be renamed, have its synonyms changed, be reordered or have its attributes changed (directly or by CSV import); each attempt fails `TAXONOMY_ITEM_ALREADY_RETIRED` (409) and proposes nothing. | G-W1-BC02-RETIRED, US-56 AC2 |
| AC-BC02-21 | Retiring a reference-list item with a `replacedBy` value fails `TAXONOMY_REPLACEMENT_INVALID` (422) and proposes nothing; retiring it without `replacedBy` succeeds. | G-W1-BC02-REPLACEDBY |

---

## Appendix A — Open questions

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC02-Q01 | TD §11.1 mentions a "draft change set" but does not model it; publishing changes many item aggregates in one transaction, an exception to TD §2 rule 2. | DEFAULTABLE | `TaxonomyChangeSet` root with one OPEN draft and at most one proposal per item; `PublishTaxonomyRelease` applies all proposals in one module-local transaction (justified by D7: no partial states). Reordering a reference item is reported as `RENAMED` (no separate change type in the design). | §5.6, §14.1 | **Resolution: G-XQ-19** — named multi-aggregate exception (Foundations §6.2); attribute/order changes reported as `RENAMED`. Closed. |
| BC02-Q02 | Admin entry point: TD §13.1 routes `PublishTaxonomyRelease` through BC-14 (with `AdminAuditEntry`), but BC-14 is wave 7. | DEFAULTABLE | TAX hosts the admin REST endpoints (ADMIN) and records actor/time on proposals and releases (local audit). BC-14 may call `TaxonomyAdministration.publishRelease` and add its own `AdminAuditEntry`. TAX does not emit `ModerationActionRecorded`. | US-56 AC3; BC-14 | **Resolution: G.4 (accepted en bloc)** — as proposed; `publishRelease(AdminId)`. Closed. |
| BC02-Q03 | US-37 AC1: what are "job category" and "qualifications" in taxonomy terms? | DEFAULTABLE | Job category = `Occupation` (ISCO-08); qualifications = `EDUCATION_LEVEL` reference list + `TrainingProgram`; skills = `Skill`. | BC-07, BC-12 | **Resolution: G.4 (accepted en bloc)**. Closed. |
| BC02-Q04 | CSV format and import limits (FR-43 gives none). | DEFAULTABLE | UTF-8 (BOM allowed), comma separator, header row. Skill: `code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref` (synonyms `|`-separated). Occupation: `code,label_ar,label_en,parent_code,external_ref`. Training: `code,label_ar,label_en,provider`. Reference item: `code,label_ar,label_en,order`. Import = ADD for new codes, RENAME/SYNONYM_CHANGED for existing codes with different values; all-or-nothing; max 10,000 rows / 5 MB. Export adds `status,replaced_by`. | US-56 AC4 | **Resolution: G.4 (accepted en bloc)** — plus column `region` for `GOVERNORATE` (G-XQ-24). Closed. |
| BC02-Q05 | Seed data: the ESCO / ISCO-08 seed is accepted (Q-DOM-07), but who supplies curated Arabic labels and when is it loaded? | DEFAULTABLE | Build ships a small fixture (≈50 skills, 20 occupations, 10 trainings, reference lists) as release 1 for dev/test. The full ESCO/ISCO-08 set with Arabic labels is loaded operationally through CSV import by MoL/PEF before go-live. | CVA quality, BC-09, G0 | **Resolution: G.4 (accepted en bloc)** — fixture is now release 2 (baseline governorates = release 1). Closed. |
| BC02-Q06 | Format of `SkillCode` / `OccupationCode` / `TrainingProgramCode` ("format-validated", TD §3). | DEFAULTABLE | `^[A-Za-z0-9][A-Za-z0-9._:-]{0,63}$`; final regex owned by 00-Shared-Foundations (kernel). | kernel, all consumers | **Resolution: G-XQ-23** — Foundations K-11 `^[A-Za-z0-9][A-Za-z0-9._:/-]*$`, ≤ 64 (allows `/`); BC-02 does not tighten. Closed. |
| BC02-Q07 | Initial reference list keys; `Location` needs governorate + optional locality (TD §3) and a West Bank / Gaza split (NFR-162), but `ReferenceItem` has no parent. | DEFAULTABLE | Seed keys `EDUCATION_LEVEL` (ordered), `INDUSTRY`, `COMPANY_SIZE` (ordered), `GOVERNORATE`. Locality and region modeling deferred to the kernel `Location` decision (00-Shared-Foundations). | BC-04, BC-07, BC-12 | **Resolution: G-XQ-24** — `GOVERNORATE` seeded with `region` attribute; flat `LOCALITY` list; parent check deferred. Closed. |
| BC02-Q08 | US-56 AC3 says "every change creates a new taxonomy version", D7 says releases batch changes. | DEFAULTABLE | One version per published release; a single change may be published alone, so the AC holds per publish. | US-56 AC3 | **Resolution: G.4 (accepted en bloc)**. Closed. |

No question remains open for BC-02.

---

## Appendix B — Traceability

| Story AC | Covered by | Note |
|---|---|---|
| US-37 AC1 | AC-BC02-02, AC-BC02-13, AC-BC02-16 | Selection UI in BC-07; category/qualification mapping BC02-Q03; location lists G-XQ-24 |
| US-37 AC2 | gap: BC-07 | Schema.org JobPosting conformance blocks publishing (JP, `JobPostingSchemaCompliance`) |
| US-37 AC3 | gap: BC-07 / BC-12 | structured data on public job pages |
| US-56 AC1 | AC-BC02-01, AC-BC02-02, AC-BC02-03, AC-BC02-16, AC-BC02-17 | |
| US-56 AC2 | AC-BC02-03, AC-BC02-04 | "existing profiles and jobs flagged" is done by BC-04 / BC-07 on #36 |
| US-56 AC3 | AC-BC02-05, AC-BC02-06, AC-BC02-07, AC-BC02-15 | "matching data updated" = CVA reacts to #36 (BC-09); BO audit BC02-Q02 |
| US-56 AC4 | AC-BC02-08, AC-BC02-09 | |

Additional (design) ACs: AC-BC02-10 (DoD-5), AC-BC02-11, AC-BC02-12, AC-BC02-13 (TD §11.1), AC-BC02-14 (D7), AC-BC02-15 (XR-24, CX-02 wire format), AC-BC02-18 (G-XQ-24), AC-BC02-19 (CX-04; serves US-37 AC1 language requirements via BC-07), AC-BC02-20 and AC-BC02-21 (G-W1; AC-20 also serves US-56 AC2).

---

## Appendix C — Revision notes for the orchestrator

| ID | Note | Owner to act |
|---|---|---|
| C-1 | `ReferenceListKey` is now an enum incl. `LOCALITY`; consumers using string keys (`"industry"`, `"company-size"`) must switch to the enum in their adapters (XR-47). BC-05 is the one named in the revision list. | BC-05 reviser (FYI 04, 07, 11, 12) |
| C-2 | `TaxonomyAdministration.publishRelease` now takes kernel `AdminId` instead of `UUID`; the BC-14 `TaxonomyAdministrationPort` adapter maps. | BC-14 reviser (adapter only) |
| C-3 | Baseline release 1 is created by migration without a #36. Consumers that build state only from #36 (BC-12 filter values, BC-09) must read `currentVersion()` / `referenceList(...)` on start-up or on first use, not wait for an event. | FYI 09, 12 |
| C-4 | Governorate Arabic/English labels in §11 are a build seed; MoL/PEF should confirm the official spellings before go-live (operational change through a normal release). | Human (non-blocking) |
| C-5 | (G2) `ReferenceListKey.LANGUAGE_LEVEL` exists from baseline release 1 (CX-04). BC-07 `TaxonomyCodeChecker` and BC-09 language profiles call `referenceList(LANGUAGE_LEVEL, …)`; the `LANGUAGE_LEVEL` Arabic labels need native review before release. | FYI 07, 09; Human (labels, non-blocking) |
