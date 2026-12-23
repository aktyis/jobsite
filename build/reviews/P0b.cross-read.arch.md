# P0b Cross-read of the 16 draft handover packages (architect, 2026-11-28)

| Field | Value |
|---|---|
| Phase | 0b step 3 (before gate G0) |
| Inputs | `build/design/packages/00-Shared-Foundations.md`, `BC-01` … `BC-15` (DRAFT), `_PACKAGE_TEMPLATE.md`; `Vault/Stories/Event-Map-Phase1.md` (#1–#47, §3, §6); `Vault/Design/Tactical-Design-Phase1.md` (§16, §19, §20); `build/questions.md` §A–F; `BUILD_ORCHESTRATOR.md` §5 Phase 0b/2b, §7.3 |
| Rule applied | The publisher's or provider's package is the source of truth for names, payloads and signatures (BUILD_ORCHESTRATOR §7.3). Consumers adapt in their own port adapter. Foundations is the source of truth for layering, naming and kernel types. Decisions in questions.md §F are not re-opened. |
| Result | **50 findings: 14 BLOCKING, 23 SHOULD, 13 NIT.** Every consumed event (98 module→event subscriptions, see §1) and every called API (50 port→provider links, see §2) was checked. |
| Human decisions | Appended to `build/questions.md` §G: 7 BLOCKING event-gap resolutions (G-EV-01…07), 50 DEFAULTABLE consolidated questions (G-XQ-01…44, G-HQ-01…06), 66 module-local defaults to accept en bloc, 6 IDs closed by this cross-read. |

---

## Findings table

Severity: **BLOCKING** = Phase 2 contracts (or the named slice) cannot be written correctly until this is fixed or decided. **SHOULD** = fix in the post-G0 package revision. **NIT** = cosmetic or adapter-only, fix if touched.

| ID | Sev | Modules | Finding | Proposed resolution | Package(s) to change |
|---|---|---|---|---|---|
| XR-01 | BLOCKING | 01, 03, 04, 09, 10, 11, 12, 13 | `SeekerDataPurged` (#46) is defined in 4 places (BC-01, BC-03, BC-10, BC-12 each have their own record), with 3 different shapes (`PurgeContext` vs `String context`, `UUID` vs `JobSeekerId`) and 4 different `aggregateType`s (`UserAccount`, `SeekerDocuments`, `SeekerPurge`, `JobSeeker`). BC-04, the owner chosen in FND-Q04, does **not** define it in §8.1. This breaks R16. | BC-04 §8.1 defines it once in `org.jobsite.jobseekerprofile.contracts.events`: `@IntegrationEventType(name="SeekerDataPurged", aggregateType="JobSeeker") record SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)` plus `enum PurgeContext { CVA, MR, JD, ACT, APP, IAM, DLS }`. `aggregateId()` = jobSeekerId. The 7 purging modules publish this record and define no copy. (G-XQ-01) | 04, 01, 03, 10, 12 (09, 11, 13 already conform) |
| XR-02 | BLOCKING | FND, 01, 02, 03, 04, 05, 07, 08, 09, 11, 14 | R3 allows contracts to use only `buildingblocks.contracts` and `buildingblocks.sharedkernel`, but `Result`/`Error` live in `buildingblocks.domain`. 7 providers return `Result` from `contracts.api` (BC-01 `IdentityProvider`, BC-02 `TaxonomyAdministration`, BC-03 `DocumentStore`, BC-04 `JobSeekerAdminCommands`, BC-05 officer/admin commands, BC-07 `JobPostingModerationApi`, BC-08 `PartnerAdministrationApi`). BC-09 and BC-11 avoid `Result`, and BC-11 invented `PolicyChangeOutcome` (BC11-Q18). BC-14 expects `Result` from all owners. | Amend R3 to also allow `org.jobsite.buildingblocks.domain.{Result, Error, ErrorKind}` (JDK-only, same `building-blocks-kernel` jar). ArchUnit allows those 3 classes and nothing else from `domain`. `contracts.api` commands return `Result<…>`. Reads return `Optional`/DTO, or `Result` when the provider has expected failures. BC-11 replaces `PolicyChangeOutcome` with `Result<Integer>`. (G-XQ-02) | FND (R3, §5.3), 11 |
| XR-03 | BLOCKING | FND, 01, 02, 06, 07, 08, 12 | BC-01 `contracts.api` redefines kernel types: `UserAccountId` (kernel §5.2, FND-Q03), `Role` (kernel §5.5), `CurrentUser`/`AuthenticatedUser` (kernel `CurrentUser.actor()` → `Actor`). BC-02, 06, 07, 08 and 12 list "`CurrentUser` from BC-01 contracts" in §9.2, with 4 different method sets (`require()`, `get()`, `userAccountId()`/`roles()`, `jobSeekerId()`). Controllers in `api` would then depend on another module's `contracts.api`, which R10 forbids. | BC-01 removes `UserAccountId`, `Role`, `CurrentUser`, `AuthenticatedUser` from its contracts and uses the kernel types in `IdentityProvider`/`ContactLookup`. Every module gets the caller from kernel `CurrentUser.actor()` (Foundations §8.2) and removes the BC-01 `CurrentUser` row from §9.2. The seeker id is `new JobSeekerId(actor.userAccountId().value())` (BC01-Q10, G-XQ-12). `IDENTITY_ACCESS_UNAUTHENTICATED` → kernel `COMMON_UNAUTHENTICATED`. (G-XQ-03) | 01, 02, 06, 07, 08, 12 |
| XR-04 | BLOCKING | FND, 07, 08 | The Published Language (`CanonicalJobPosting`, `CanonicalLocation`, `SchemaOrgCompliance`, `StandardJobSchema`) is placed in BC-07 `contracts.schema` (BC07-Q01). BC-08's event #35 payload contains `CanonicalJobPosting`, so BC-08 `contracts` would depend on BC-07 `contracts`. Foundations §2.2 rule 3 forbids contracts→contracts dependencies (Gradle cycle risk). BC-08 also uses these types as a "library" in its domain, which R10 forbids. This contradicts the FND-Q05 default. | Move the pure data records `CanonicalJobPosting` and `CanonicalLocation` to `org.jobsite.buildingblocks.sharedkernel.schemaorg`. They mirror an external, stable standard (Schema.org JobPosting), so they qualify for the shared kernel like ESCO codes. The compliance logic stays in BC-07's domain and is exposed via `org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance { ComplianceResultView check(CanonicalJobPosting job); StandardJobSchemaView standardSchema(); }` (FND-Q05). BC-08 calls it through its own port and adapter. `contracts.schema` is dropped. (G-XQ-04) | FND (§5.2), 07, 08 |
| XR-05 | BLOCKING | 04, 09, FND | `ResumeParsed` (#10) carries `extractedFields[].rawValue` for **all** sections, including `PERSONAL` and `CONTACT` (name, phone, e-mail from the CV). R18 passes only because the field is called `rawValue`. Foundations §6.2.6 keeps PUBLISHED outbox rows permanently, and inbox rows are also kept, so CV text would survive account deletion (NFR-33/37). BC04-Q01 and BC09-Q01 call it a "documented exception". | #10 carries no raw values: `ResumeParsed(JobSeekerId jobSeekerId, UUID resumeId, UUID parsedResumeId, Language detectedLanguage, long taxonomyVersion, int fieldCount, int needsReviewCount)`. BC-09 exposes `ParsedResumeReader.findExtractedFields(UUID parsedResumeId)` → `List<ExtractedFieldView(UUID fieldId, String section, String rawValue, String normalizedValue, int confidence, boolean needsReview)>`. BC-04's #10 handler calls it (host stub until wave 4). #5 stays IDs-only, and BC-09 reads corrected values via the new BC-04 `findParseDecisions` (XR-15). (G-XQ-05) | 09, 04, FND (§6.2 note) |
| XR-06 | BLOCKING | 04, 11, 12, 15, 01 | Seeker reactivation has no event (BC04-Q03, BC11-Q06). MR, JD and NTF cannot re-include a reactivated seeker. | **G-EV-01** `JobSeekerReactivated` (#48). | 04, 11, 12, 15, 10 |
| XR-07 | BLOCKING | 05, 14, 15 | Officer rejection has no event, but US-31 AC3 requires that the employer is notified with the reason (BC05-Q02, BC14-Q13). The Employer status after rejection is undefined. | **G-EV-02** `EmployerVerificationRejected` (#49); the Employer returns to `UNVERIFIED`. | 05, 15 |
| XR-08 | BLOCKING | 05, 12, 14, 15 | Revocation has no event (BC05-Q03), and the packages propose conflicting fixes: BC12-Q03 reuses #21c, BC05-Q03 proposes a new event. BC-14 has **no** `RevokeEmployerVerification` command, although BC-05 expects revocation "from BC-14". | **G-EV-03** `EmployerVerificationRevoked` (#50); BC-14 adds the command (XR-28). | 05, 12, 14, 15 |
| XR-09 | BLOCKING | 05, 07, 11, 14, 15 | Reinstating a deactivated or banned employer has no event (BC05-Q04). | **G-EV-04** `EmployerReactivated` (#51); postings are not resumed automatically. | 05, 11, 15 |
| XR-10 | BLOCKING | 11, 10 | Employer candidate searches must be logged as employer activity (US-47 AC4, FR-117), but no event exists (BC11-Q08, BC10-Q03). | **G-EV-05** `CandidateSearchPerformed` (#52). | 11, 10 |
| XR-11 | BLOCKING | 04, 15, 01 | Nothing signals that deletion is complete (TD §16.1, US-16 AC3; BC04-Q04, FND-Q09, BC15-Q06). In addition, NTF's #8 confirmation races IAM's #8 purge, which erases contact data, so the confirmation can be lost silently. | **G-EV-06** `AccountDeletionCompleted` (#53), plus an NTF contact snapshot taken on #8 and an IAM grace period before contact erasure. | 04, 15, 01, 14 (setting) |
| XR-12 | BLOCKING (US-61 only) | 10, 14, 01 | FR-119 live login dashboard: no login or session events exist (BC10-Q07, BC14-Q10). | **G-EV-07**: add no event. US-61 is deferred until MoL confirms. If confirmed, BC-01 exposes a `SessionReader` API to BC-14. | none now |
| XR-13 | BLOCKING | 01, 04, 05 | IAM provisioning gaps. (a) BC-04 and BC-05 need the compensation `deleteUnactivatedAccount` when their own save fails after IAM created the account; BC-01 does not expose it. (b) BC-05 `AddMember` / `RemoveMember` must grant or revoke `EMPLOYER_RECRUITER`/`EMPLOYER_OWNER`, but BC-01 `assignRole` is admin-only (`actingAdmin` parameter). (c) BC-04/05 port signatures (`createSeekerAccount`, `createEmployerOwnerAccount`) differ from the provider's `createUserAccount(CreateUserAccountRequest)`. | BC-01 adds to `IdentityProvider`: `Result<Void> deleteUnactivatedAccount(UserAccountId id)` (fails `IDENTITY_ACCESS_INVALID_TRANSITION` once activated) and `Result<Void> grantEmployerRole(UserAccountId target, Role role)` / `revokeEmployerRole(...)` (only `EMPLOYER_OWNER`/`EMPLOYER_RECRUITER`, system caller). BC-04/05 adapters map their port methods to `createUserAccount`. | 01, 04, 05 |
| XR-14 | BLOCKING | 05, 14, 15 | Nothing maps an employer to its user accounts, but NTF must reach the employer for #15, #19, #21a, #21b, #21d, #26, #28, #40 and the new #49–#51, and BC-14 must disable or enable member logins on ban or reinstate. Three different fixes were proposed: BC05-Q10 (`ownerUserAccountId` on #19 or `findOwnerUserAccounts`), BC14-Q03 and BC15-Q02 (`EmployerAdminReader.memberUserAccountIds`). | Add one method to the existing `EmployerMembershipReader`: `List<UserAccountId> memberUserAccountIds(EmployerId employerId)`, listing active members (OWNER first). Do **not** add `ownerUserAccountId` to #19. NTF and BO both use this reader. (G-XQ-09) | 05, 14, 15 |
| XR-15 | SHOULD | 04, 09, 13 | Consumers need BC-04 reads that do not exist: `findParseDecisions` (BC09-Q02) and the current CV `DocumentId` for the application snapshot (BC13-Q01). | BC-04 `SeekerProfileReader` adds `List<ParseDecisionDto> findParseDecisions(JobSeekerId, UUID resumeId)` with `ParseDecisionDto(UUID fieldId, String decision, String correctedValue)`, and adds the field `DocumentId currentResumeDocumentId` (nullable) to `ConfirmedSeekerProfile`. | 04 |
| XR-16 | SHOULD | 05, 14 | BC-14 needs BC-05 reads that do not exist: an employer search for admins (BC14-Q03) and a signed URL for verification documents (BC14-Q09). | BC-05 adds `EmployerAdminReader { Page<EmployerAccountSummary> search(String status, int page, int size); }` and `EmployerVerificationReader.documentUrl(EmployerId, DocumentId, UserAccountId officer)` → `Result<URI>`. | 05, 14 |
| XR-17 | SHOULD | 07, 14 | BC-14 needs postings by status, status history and published counts per sector/region (BC14-Q04, BC14-Q07); BC-07 exposes only `findById`. | BC-07 adds `JobPostingAdminReader { Page<JobPostingAdminSummary> list(Set<String> statuses, int page, int size); List<JobPostingStatusChangeView> statusHistory(JobPostingId id); List<GroupCountView> countPublished(String grouping, Instant from, Instant to); }`. | 07, 14 |
| XR-18 | SHOULD | 03, 06, 08, 12 | APIs that consumers call but providers do not expose: BC-12 → BC-03 `publicUrl(DocumentId)` for logos (BC12-Q09); BC-12 → BC-06 `featuredJobPostingIds()` (BC12-Q05); BC-08 → BC-06 `findOnboardingGuide(Language)` (BC08-Q07). BC-06 exposes only `ContentQueries.latestNews/dashboardNews`. | BC-03 `DocumentStore` adds `Result<URI> publicUrl(DocumentId id)`, allowed only for purposes `COMPANY_LOGO` and `COMPANY_IMAGE`. BC-06 `ContentQueries` adds `List<UUID> featuredJobPostingIds()` and `Optional<URI> findArticleUrl(String slug, Language language)`. The consumers' ports map to these. | 03, 06, 08, 12 |
| XR-19 | SHOULD | FND, 05, 07, 11, 13 | `EmployerMembershipReader` signatures differ. BC-05 has `findByUserAccount(UUID)` returning `(UUID employerId, UUID userAccountId, String role, String employerStatus)`. Foundations §8.3, BC-07, BC-11 and BC-13 expect `findByUserAccountId(UserAccountId)` with typed IDs. | BC-05 (provider) adopts the Foundations §8.3 name and typed IDs: `Optional<EmployerMembershipView> findByUserAccountId(UserAccountId)`, `EmployerMembershipView(EmployerId employerId, UserAccountId userAccountId, String role, String employerStatus)`, `boolean isMember(UserAccountId, EmployerId)`, `boolean isOwner(UserAccountId, EmployerId)`, plus XR-14. Consumers keep their own ports and map in adapters. | 05 (07, 11, 13 adapters only) |
| XR-20 | SHOULD | 11, 14 | The BC-14 `MatchingPolicyPort` assumes `MatchingPolicyAdministration.adjust(BigDecimal threshold, Map<MatchingFactor,BigDecimal>, AdminId)` → `Result<Integer>`. Provider BC-11 has `MatchingPolicyAdminApi.adjust(Map<String,BigDecimal> weights, int threshold, String reason, AdminId)` → `PolicyChangeOutcome`, and `rollBack(int, String reason, AdminId)`. Name, threshold type, the `reason` argument and the return type all differ. | Provider wins: BC-14 uses `MatchingPolicyAdminApi` with an `int` threshold and passes the admin `reason`; its `AdjustMatchingPolicy` command gains `String reason`. After XR-02, BC-11 returns `Result<Integer>`. | 14, 11 |
| XR-21 | SHOULD | 11, 12 | BC-12 expects `JobMatchQueryApi` and states that "BC-11 only returns ABOVE_THRESHOLD matches". BC-11 exposes `RankedResultsReader`, and its `matchPercentages` includes below-threshold scores for display (BC11-Q11). | BC-12 targets `RankedResultsReader` and adopts BC-11's semantics. `recommendedJobs` maps from `RecommendedJobView`. (G-XQ-31) | 12 |
| XR-22 | SHOULD | 04, 05, 07, 08, 10, 12 | These packages put events in `contracts.event`. Foundations §3.1 and the other 9 packages use `contracts.events`. | Rename to `org.jobsite.<pkg>.contracts.events` everywhere. | 04, 05, 07, 08, 10, 12 |
| XR-23 | SHOULD | 01, 03, 04, 05, 07, 08, 10, 12, 02 | Event payload IDs are raw `UUID` in 8 publishers, but Foundations §3.8 requires kernel typed IDs (`JobSeekerId`, `EmployerId`, `JobPostingId`, `PartnerId`, `AdminId`, `DocumentId`, `UserAccountId`). BC-09, 11, 13 and 14 conform. BC-02 uses `int taxonomyVersion` instead of the kernel `TaxonomyVersion` (long). | Publishers switch to typed IDs (the wire format is still a UUID string, so no consumer logic changes). Local IDs without a kernel type (`resumeId`, `applicationId`, `savedSearchId`) stay `UUID`. (G-XQ-44) | 01, 03, 04, 05, 07, 08, 10, 12, 02 |
| XR-24 | SHOULD | 02, 09, 04, 07, 12 | `TaxonomyUpdated` (#36): BC-09 assumed `long` and `SYNONYMS_CHANGED`, without `REFERENCE_ITEM`; BC-02 publishes `int`, `SYNONYM_CHANGED`, with `REFERENCE_ITEM`. BC-02 also sets `aggregateId = version` but partition key = constant `"taxonomy"`. Ordering is per `aggregateId` (Foundations §6.3.5), so releases could be processed out of order. | BC-02 (publisher) adopts: `TaxonomyUpdated(TaxonomyVersion taxonomyVersion, List<TaxonomyChange> changes)`, `TaxonomyChange(TaxonomyItemType itemType, String code, ChangeType changeType)` with enums `TaxonomyItemType {SKILL, OCCUPATION, TRAINING_PROGRAM, REFERENCE_ITEM}` and `ChangeType {ADDED, RENAMED, RETIRED, SYNONYM_CHANGED}` in `contracts.events`. `aggregateId()` returns `"taxonomy"`. BC-09 aligns and ignores `REFERENCE_ITEM`. | 02, 09 |
| XR-25 | SHOULD | 08, 14, 10 | `PartnerOnboarded(UUID partnerId, String name)` (#34) violates R18: `name` is on the denylist, so the ArchUnit test will fail. | Rename the field to `organizationName` (an organization, not a person). BC-14 `RecordOnboardedPartner` and BC-10 adapt. | 08, 14, 10 |
| XR-26 | SHOULD | 01, 14 | System-setting keys differ: BC-01 uses `iam.*` (V3 seed, `ApplySecuritySetting`), while BC-14 seeds `identity-access.*` and documents `findByPrefix("identity-access.")`. The Event Map does not list IAM as a #39 subscriber. | Every key starts with the module folder (`identity-access.`, `cv-job-analysis.`, `notification.`). BC-01 renames its keys, and BC-14 seeds every BC-01 key. Add IAM to EM #39 subscribers (XR-31). (G-XQ-15) | 01, 14 |
| XR-27 | SHOULD | 07, 14, 13 | BC-14 `ModerateJobPosting(REMOVE)` calls `remove` directly from any state, but BC-07 allows `Remove` only from `SUSPENDED` (TD state machine, BC07-Q12). Direct removal would also archive (#27) without closing open applications, because BC-13 does not consume #27 (BC13-Q06). | BC-14 REMOVE = `suspend` (if not already suspended) and then `remove`: two owner calls, two audit entries, one `ModerationCase`. #28 closes open applications in BC-13, so BC-13 needs no #27 subscription. (G-XQ-42) | 14 |
| XR-28 | SHOULD | 14, 05 | BC-14 has no `RevokeEmployerVerification` or `ReturnToManualReview` command, but BC-05 exposes `revokeVerification` and `returnToManualReview` "for BC-14" (US-32, BC05-Q06). | BC-14 adds both routed commands (roles: VERIFICATION_OFFICER, ADMIN) and the port methods. | 14 |
| XR-29 | SHOULD (decide before G1) | FND, 14 | BO handlers call owner APIs that run their own `CommandBus.send` while BO's transaction is open (BC14-Q01). Foundations K-41 does not say whether the nested send joins the outer transaction. If it joins, one transaction writes two schemas and an owner failure rolls back BO's audit. Event handlers in 09, 11, 12, 13 and 15 also run cross-module `QueryBus.ask` inside a write transaction. | Foundations adds K-47: a `CommandBus.send` started while another module's transaction is active runs in a **new** transaction (`REQUIRES_NEW`); a nested `QueryBus.ask` joins the outer transaction read-only. This becomes a kernel test in Phase 1.3. (G-XQ-20) | FND |
| XR-30 | SHOULD | FND, 04, 14, 08 | `Page<T>` is used in contracts (`JobSeekerAdminReader.search`, BO ports) but is not defined in the kernel. BC-08 returns `List` for the same use. | Add `record Page<T>(List<T> items, int page, int size, long totalItems)` to `org.jobsite.buildingblocks.contracts` (JDK-only, same shape as Foundations §3.6 REST collections). | FND, 04, 05, 07, 08 |
| XR-31 | SHOULD | EM; 01, 07, 09, 10, 11, 12, 13 | The packages consume and call things that `Event-Map-Phase1.md` does not list: IAM subscribes to #39; MR subscribes to #22 (BC11-Q19); the #37 trigger text says "#38", which should be #40, and #41/#42 are missing (BC10-Q02); the JD reactions to #7/#9 do not match the TD (BC12-Q07); 7 sync calls are missing from §6. | The orchestrator updates the Event Map after G0 (Vault is read-only for agents). See the list under §1.3 and §2.3. (G-XQ-06, G-XQ-07) | Event Map (human/orchestrator) |
| XR-32 | SHOULD | 05, 08, 10, 11, 12, 13, 14 | Publishers added payload fields beyond the EM "key payload" column: #18 (+weights, reason, rolledBackFromVersion), #33 (+delivery), #35 (+sourceName), #37 (+occurredAt), #38 (+auditEntryId, outcome), #40 (+employerId), #41 (+jobSeekerId, jobPostingId, employerId), and #19 (+ownerUserAccountId, now dropped by XR-14). | Accept all except #19's as **version 1** fields. They ship before the contracts are locked, so Q-PROC-01 does not apply. Update the EM payload column. (G-XQ-08) | EM; 05 (drop #19 field) |
| XR-33 | SHOULD | 03, 04, 05 | Upload limits conflict. BC-03: company documents 10 MB, images 5 MB. BC-05: documents 5 MB, images 2 MB, max 10 images. BC-05 also duplicates the rule in `CompanyUploadPolicy`. | BC-03 `uploadPolicy(purpose)` is the single source; BC-04/05 read it. One table (G-XQ-21). | 03, 05, 04 |
| XR-34 | SHOULD | FND, 03, 06, 09 | Phase 1 adapters disagree with Foundations §7.3. BC-03 makes the Translator stub return `DOCUMENT_LANGUAGE_TRANSLATION_UNAVAILABLE`, while Foundations (and BC-09) say "return source text tagged with its language". BC-06 assumes an external headless CMS for authoring (US-72/77), while Foundations says "content stored in schema `content`" (that is, authoring must be built). | The Translator follows Foundations. CMS: decide build vs buy (G-XQ-22, default external CMS behind `ContentReader`, Foundations §7.3 updated). | 03, FND or 06 |
| XR-35 | SHOULD | 07, 15, 13 | Recipient resolution is inconsistent. BC-13 adds IDs to #40/#41 so NTF needs no call, but BC-07 keeps #26/#28 IDs-only so NTF calls `JobPostingReader` and then XR-14. #24 has no recipient source (BC15-Q04). | Keep each publisher's choice (both are valid). NTF resolves the job owner through `JobPostingReader.employerId` → `memberUserAccountIds`. #24 is not notified in Phase 1. (G-XQ-09) | 15 |
| XR-36 | SHOULD | 04, 15 | The STALLED retry re-publishes #8 with a new `eventId` (BC04-Q02). The NTF dedupe key (INV-BC15-01) includes `sourceEventId`, so the seeker gets the deletion confirmation again on every retry. | The NTF #8 handler dedupes on `(jobSeekerId, ACCOUNT_DELETION_CONFIRMATION)` and does nothing when a confirmation for that seeker already exists. (G-XQ-18) | 15 |
| XR-37 | SHOULD | FND, 02, 09, 11 | Three packages write several aggregates in one transaction: taxonomy release publish (BC02-Q01), the CVA seeker purge (BC09-Q11), and MR recalculation chunks / purge (BC11-Q12). This is an exception to TD §2 rule 2 that Foundations does not mention. | Foundations §6.2 states the rule: several aggregates of **one module** in one transaction are allowed only when no invariant spans them **and** the package names the exception (purge, batch recalculation, release publish). (G-XQ-19) | FND |
| XR-38 | NIT | 03, 04, 05 | The BC-04/05 `DocumentStore` ports have no `DocumentPurpose`, but BC-03 `StoreDocumentRequest` requires one (CV vs SUPPLEMENTARY, LOGO vs DOCUMENT). | Add a `purpose` parameter to the consumer ports. | 04, 05 |
| XR-39 | NIT | 14, 01 | Module codes are used where kernel codes exist: `BACK_OFFICE_MFA_REQUIRED` (Foundations §8.4 says `COMMON_MFA_REQUIRED`) and `IDENTITY_ACCESS_UNAUTHENTICATED`. | Use the `COMMON_` codes. | 14, 01 |
| XR-40 | NIT | 10, 11 | #37 `weight` is `double` (publisher BC-10), but BC-11 expects `BigDecimal`. #37 `aggregateId` = activityId, but the partition key is jobSeekerId. | BC-11 adapts to `double`. BC-10 sets `aggregateId()` = jobSeekerId (ordering per seeker). | 11, 10 |
| XR-41 | NIT | 11, 13 | The BC-11 `RecordApplication` needs `appliedAt`, which #40 does not carry. | Use the envelope `occurredAt`. | 11 |
| XR-42 | NIT | 04, 09 | #10 field mapping differs: BC-09 `UUID fieldId` / `normalizedSkillCode` vs BC-04 `String fieldId` / `normalizedValue`. | Moot under XR-05 (`ExtractedFieldView` defines it). Otherwise BC-04 adapts. | 04 |
| XR-43 | NIT | 07, 09, 12 | The BC-07 `changedFields` vocabulary has no `location`, although `JobPostingView` has governorate/locality. The BC-09 re-analysis filter therefore misses location edits. | BC-07 adds `location` to the list. The BC-09 filter includes `location`. | 07, 09 |
| XR-44 | NIT | 12, 10, 14 | Exposed APIs that nobody consumes: BC-12 `JobListingReader` and BC-10 `PurgeRunReader` (US-81 AC3 evidence, but BC-14 does not list it). | Drop `JobListingReader`. BC-14 adds `PurgeRunReader` to `ActivityReportPort` for the compliance view. | 12, 14 |
| XR-45 | NIT | FND | The informative table in Foundations §2.3 is out of date: BC-15→BC-05/07/13 APIs, BC-12→BC-03/05/06/07, BC-08→BC-06, BC-13→BC-03/05 public profile, BC-01→#39, BC-11→#22/BC-02, and the new events #48–#53 are missing. | Refresh it after G0. | FND |
| XR-46 | NIT | 04, 07, 08, 09 | Sync calls that point to the same or a later wave: BC-08→BC-07 compliance (both wave 3), and BC-04 (wave 2)→BC-09 `ParsedResumeReader` (wave 4, XR-05). | Use host stubs (Foundations §2.2 rule 4) and retest in Phase 4. No wave change. | none (plan note) |
| XR-47 | NIT | 02, 04, 05, 07, 09, 11, 12 | Consumers guess `TaxonomyReader` method names (`skillStatus`, `isActive`, `referenceValueExists("industry")`, `rankOf`, `filterValues`). All of them can be derived from BC-02 `findSkill(s)`/`findOccupation`/`referenceList(ReferenceListKey…)`. List keys are enums (`INDUSTRY`, `COMPANY_SIZE`, `EDUCATION_LEVEL`, `GOVERNORATE`), not `"industry"`/`"company-size"`. | The ports stay as they are; adapters map to BC-02. Use the enum keys. | 05 (keys), others adapter-only |
| XR-48 | NIT | 02, 09 | BC-09 wants scored fuzzy candidates (`ScoredCode`); BC-02 search results have no score. | BC-09 computes the similarity locally on the BC-02 candidates (confidence bands BC09-Q05). BC-02 does not change. | 09 |
| XR-49 | NIT | 01, 10, 15 | #43 uses `userId` and #45 uses `userAccountId` for the same identity (BC01-Q12). | The contracts are not locked yet, so use `UserAccountId userAccountId` in both and update the EM text. | 01, 10, 15 |
| XR-50 | NIT | 05, 12, 08, 14 | Adapter-only name differences: BC-12 `EmployerPublicProfilePort.findById` vs provider `findPublicProfile` (fields are a superset); BC-14 expects `Page` from `PartnerDirectoryReader.list`, which returns `List`. | The adapters map. BC-08 returns `Page` after XR-30. | 08 |

---

## §1 Check 1: every consumed event has exactly one publisher, and the payload matches

### §1.1 Matrix (one row per Event Map event; "OK" = the publisher's §8.1 defines it and every consumer's §8.2 reaction is satisfiable from its fields)

| # | Event | Publisher §8.1 | Consumers (§8.2) | Result |
|---|---|---|---|---|
| 1 | JobSeekerRegistered | BC-04 | 10, 15 | OK (UUID → typed, XR-23) |
| 2 | OnboardingLevelCompleted | BC-04 | 10, 15 | OK |
| 3 | ResumeUploaded | BC-04 | 09 | OK |
| 4 | ProfileUpdated | BC-04 | 09 | OK |
| 5 | ParsedInformationCorrected | BC-04 | 09 (×2 handlers) | OK (IDs only; values via XR-15) |
| 6 | JobPreferencesChanged | BC-04 | 11 | OK (`PreferencesPayload` → MR `JobPreference`, adapter) |
| 7 | ProfileVisibilityChanged | BC-04 | 11, 12 (no-op) | OK (`String visibility` → MR boolean) |
| 8 | AccountDeletionRequested | BC-04 | 01, 03, 09, 10, 11, 12, 13, 15, 04 (self) | OK |
| 9 | JobSeekerDeactivated | BC-04 | 11, 12, 15 | OK |
| 10 | ResumeParsed | BC-09 | 04, 15 | **XR-05** (PII), XR-42 |
| 11 | ResumeParsingFailed | BC-09 | 04, 15 | OK |
| 12 | SeekerMatchingProfileUpdated | BC-09 | 11 | OK (`int profileVersion`) |
| 13 | JobRequirementProfileUpdated | BC-09 | 11 | OK |
| 14 | MatchGenerated | BC-11 | 10, 15 | OK |
| 15 | ShortlistGenerated | BC-11 | 10, 15 | OK; employer recipients need XR-14 |
| 16 | WeeklyRecommendationsIssued | BC-11 | 15 | OK |
| 17 | CandidateAddedToTalentPool | BC-11 | 10 | OK |
| 18 | MatchingWeightsChanged | BC-11 | 14, 11 (self) | OK (additive fields XR-32) |
| 19 | EmployerRegistered | BC-05 | 10, 15 | OK; drop proposed `ownerUserAccountId` (XR-14) |
| 20 | EmployerActivated | BC-05 | 05 (self) | OK |
| 21a | EmployerVerified | BC-05 | 12, 14, 15 | OK |
| 21b | EmployerVerificationFailed | BC-05 | 14, 15 | OK |
| 21c | EmployerProfileUpdated | BC-05 | 12 | OK |
| 21d | EmployerDeactivated | BC-05 | 07, 11, 15 | OK |
| 22 | JobPublished | BC-07 | 09, 10, 11, 12 | OK; MR is not in the EM (XR-31) |
| 23 | JobUpdated | BC-07 | 09, 12 | OK (XR-43 `location`) |
| 24 | JobDeadlineExtended | BC-07 | 12, 15 (ack only) | OK |
| 25 | JobPaused | BC-07 | 11, 12 | OK |
| 26 | JobExpired | BC-07 | 11, 12, 13, 15 | OK |
| 27 | JobArchived | BC-07 | 11, 12 | OK (BC-13 not, XR-27) |
| 28 | JobSuspended | BC-07 | 11, 12, 13, 15 | OK |
| 29 | JobSearched | BC-12 | 10 | OK |
| 30 | JobViewed | BC-12 | 10 | OK |
| 31 | JobSaved | BC-12 | 10 | OK |
| 32 | SearchSaved | BC-12 | 10 | OK |
| 33 | SavedSearchMatched | BC-12 | 15 | OK (`delivery` additive) |
| 34 | PartnerOnboarded | BC-08 | 10, 14 | **XR-25** (R18 `name`) |
| 35 | JobImportedFromPartner | BC-08 | 07 | **XR-04** (payload type location); fields match |
| 36 | TaxonomyUpdated | BC-02 | 04, 07, 09, 12 | **XR-24** (type and enum mismatch with BC-09; ordering) |
| 37 | BehaviorSignalRecorded | BC-10 | 11 | XR-40 (`double` vs `BigDecimal`) |
| 38 | ModerationActionRecorded | BC-14 | — (audit) | OK |
| 39 | SystemSettingChanged | BC-14 | 01 (proposed), 09 | OK; key prefix XR-26 |
| 40 | JobApplied | BC-13 | 10, 11, 15 | OK (XR-41) |
| 41 | ApplicationStatusChanged | BC-13 | 10, 15 | OK |
| 42 | CandidateHired | BC-13 | 10, 11 | OK |
| 43 | AccountLocked | BC-01 | 10, 15 | OK (XR-49) |
| 44 | NotificationDeliveryFailed | BC-15 | — | OK |
| 45 | UserAccountActivated | BC-01 | 04, 05, 10 | OK |
| 46 | SeekerDataPurged | **no single definition** | 04 | **XR-01** |
| 47 | BehaviorConsentChanged | BC-04 | 10, 11 | OK |

### §1.2 Summary

- **Missing publishers:** none for #1–#47. #46 has 7 publishers by design but no single record (XR-01).
- **Duplicate definitions:** `SeekerDataPurged` ×4 (XR-01). No other event name is defined twice.
- **Field and type mismatches:** #36 (XR-24), #37 (XR-40), #10 → BC-04 (XR-42), #40 `appliedAt` (XR-41), #34 R18 (XR-25). Typed IDs vs UUID in 8 publishers (XR-23; the wire is identical, so this is conformance only).
- **Event Map subscriptions with no consumer handler:** none. Every EM subscriber row is implemented, except the optional NTF reaction to #24 (deliberate ack, BC15-Q04).
- **Consumers with no EM subscription:** IAM→#39, MR→#22 (XR-31).
- **New events proposed:** #48–#53 (G-EV-01…06).

### §1.3 Event Map edits to apply after G0 (orchestrator)

1. #22 subscribers: add MR (upsert `JobMatchingView`, BC11-Q19).
2. #39 subscribers: IAM (`identity-access.*`) and CVA (`cv-job-analysis.low-confidence-threshold`).
3. #37 "Triggered by": replace "#38" with "#40", add "#41 (SHORTLISTED), #42"; #14 is logged only.
4. #7 / #9 JD reactions: "#7 no-op; #9 suspend saved-search alerts" (TD §9 has no seeker profile in JD).
5. Key payload column: XR-32 fields; #43 `userAccountId`; #10 per XR-05; #34 `organizationName`.
6. New rows #48–#53 (G-EV-01…06) once accepted.

---

## §2 Check 2: every API a package calls is exposed by its provider

### §2.1 Matrix (port → provider; "OK" = exposed and mappable in the consumer's adapter)

| Consumer → Provider | Consumer port | Provider interface (§9.3) | Result |
|---|---|---|---|
| 02, 06, 07, 08, 12 → 01 | `CurrentUser` | (kernel, not BC-01) | **XR-03**: use kernel `CurrentUser.actor()` |
| 04 → 01 | `IdentityProvisioning.createSeekerAccount` | `IdentityProvider.createUserAccount` | adapter maps (XR-13c) |
| 04 → 01 | `deleteUnactivatedAccount` | — | **MISSING** (XR-13a) |
| 04 → 02 | `TaxonomyReader` (skillStatus, occupationExists, trainingProgramExists, referenceValueExists) | `TaxonomyReader.findSkill/findOccupation/findTrainingProgram/referenceList` | OK (adapter, XR-47) |
| 04 → 03 | `DocumentStore` store/signedUrl/delete | `DocumentStore` | OK (adds purpose, XR-38) |
| 05 → 01 | `createEmployerOwnerAccount`, `deleteUnactivatedAccount`, `assignRole` | `createUserAccount`; `assignRole(…, actingAdmin)` | **MISSING / mismatch** (XR-13a, b) |
| 05 → 02 | `referenceValueExists("industry"…)` | `referenceList(ReferenceListKey…)` | OK (enum keys, XR-47) |
| 05 → 03 | `DocumentStore` | `DocumentStore` | OK (XR-38) |
| 05 → ext | `GovernmentRegistry` | external (stub) | OK |
| 07 → 05 | `EmployerMembershipPort.findByUserAccountId` | `EmployerMembershipReader.findByUserAccount` | rename (XR-19) |
| 07 → 05 | `EmployerNamePort` | `EmployerPublicProfileReader.findPublicProfile` | OK |
| 07 → 02 | `TaxonomyCodeChecker` | `TaxonomyReader` | OK (adapter) |
| 08 → 07 | Published Language as a "library" | `contracts.schema` | **XR-04** → `JobPostingSchemaCompliance` API + kernel records |
| 08 → 06 | `OnboardingGuideLink.findOnboardingGuide` | — | **MISSING** (XR-18) |
| 09 → 04 | `SeekerProfileReader.findConfirmedProfile` | `SeekerProfileReader.findConfirmedProfile` | OK |
| 09 → 04 | `findParseDecisions` | — | **MISSING** (XR-15) |
| 09 → 07 | `JobPostingReader.findById` | `JobPostingReader.findById` | OK |
| 09 → 02 | `TaxonomyReader` (10 methods) | `TaxonomyReader` | OK, except scored candidates (XR-48) |
| 09 → 03 | `TextExtractor`, `Translator` | same | OK (stub behaviour XR-34) |
| 11 → 09 | `MatchingProfileSource` | `MatchingProfileReader` | OK |
| 11 → 05 | `EmployerMembershipPort` | `EmployerMembershipReader` | rename (XR-19) |
| 11 → 02 | `TaxonomyCodeChecker` | `TaxonomyReader.findSkills/referenceList` | OK |
| 12 → 11 | `MatchingQueryPort` (`JobMatchQueryApi`) | `RankedResultsReader` | rename + semantics (XR-21) |
| 12 → 09 | `QueryUnderstandingPort` | `QueryUnderstanding.expand` | OK |
| 12 → 07 | `JobPostingReaderPort` | `JobPostingReader` | OK |
| 12 → 05 | `EmployerPublicProfilePort.findById` | `EmployerPublicProfileReader.findPublicProfile` | OK (XR-50) |
| 12 → 02 | `TaxonomyPort` | `TaxonomyReader` | OK (adapter) |
| 12 → 06 | `FeaturedJobsPort.featuredJobPostingIds` | — | **MISSING** (XR-18) |
| 12 → 03 | `LogoUrlPort.publicUrl` | — | **MISSING** (XR-18) |
| 13 → 07 | `JobPostingPort` | `JobPostingReader.findById` | OK |
| 13 → 04 | `SeekerProfileSnapshotPort` | `SeekerProfileReader` | needs `currentResumeDocumentId` (XR-15) |
| 13 → 05 | `EmployerMembershipPort` | `isMember`, `findByUserAccount` | rename (XR-19) |
| 13 → 05 | `EmployerNamePort` | `EmployerPublicProfileReader` | OK |
| 13 → 03 | `ResumeLinkPort` | `DocumentStore.signedUrl` | OK |
| 14 → 04 | `JobSeekerAdminPort` | `JobSeekerAdminCommands`, `JobSeekerAdminReader` | OK (`Page`, XR-30) |
| 14 → 05 | `EmployerAdminPort` deactivate/ban/reinstate | `EmployerAdminCommands` | OK; add `revokeVerification` (XR-28) |
| 14 → 05 | `searchEmployers`, `memberAccounts` | — | **MISSING** (XR-16, XR-14) |
| 14 → 05 | `VerificationOfficerPort` approve/reject/markContacted/findOpenCase | `VerificationOfficerCommands`, `EmployerVerificationReader` | OK; add `returnToManualReview` (XR-28) |
| 14 → 05 | `documentUrl` | — | **MISSING** (XR-16) |
| 14 → 07 | `JobPostingModerationPort` suspend/reinstate/remove/findPosting | `JobPostingModerationApi`, `JobPostingReader` | OK (remove semantics XR-27) |
| 14 → 07 | `listPostings`, `statusHistory`, `JobPostingStatisticsPort` | — | **MISSING** (XR-17) |
| 14 → 11 | `MatchingPolicyPort` | `MatchingPolicyAdminApi` | **mismatch** (XR-20) |
| 14 → 02 | `TaxonomyAdministrationPort` | `TaxonomyAdministration.publishRelease` | OK |
| 14 → 01 | `IdentityAdminPort` | `IdentityProvider` admin methods | OK (`AdminId` → `UserAccountId`, G-XQ-12) |
| 14 → 08 | `PartnerAdministrationPort` | `PartnerAdministrationApi`, `PartnerDirectoryReader` | OK (XR-50) |
| 14 → 10 | `ActivityReportPort` | `ActivityReportReader` | OK (+`PurgeRunReader`, XR-44) |
| 15 → 01 | `ContactLookupPort` | `ContactLookup.findContact` | OK (kernel `UserAccountId`, XR-03) |
| 15 → 05 | `EmployerRecipientsPort` | — | **MISSING** (XR-14) |
| 15 → 07 | `JobInfoPort` | `JobPostingReader.findById` | OK |
| 15 → 13 | `ApplicationInfoPort` | `ApplicationReader.findById` | OK |

### §2.2 New provider APIs required (consolidated; all additive)

| Provider | New method / interface | Needed by | Finding |
|---|---|---|---|
| BC-01 | `IdentityProvider.deleteUnactivatedAccount(UserAccountId)`; `grantEmployerRole` / `revokeEmployerRole(UserAccountId, Role)` | 04, 05 | XR-13 |
| BC-03 | `DocumentStore.publicUrl(DocumentId)` (logo/image only) | 12 | XR-18 |
| BC-04 | `SeekerProfileReader.findParseDecisions(JobSeekerId, UUID resumeId)`; `ConfirmedSeekerProfile.currentResumeDocumentId` | 09, 13 | XR-15 |
| BC-05 | `EmployerMembershipReader.memberUserAccountIds(EmployerId)`; `EmployerAdminReader.search(...)`; `EmployerVerificationReader.documentUrl(...)` | 14, 15 | XR-14, XR-16 |
| BC-06 | `ContentQueries.featuredJobPostingIds()`, `findArticleUrl(slug, language)` | 12, 08 | XR-18 |
| BC-07 | `JobPostingSchemaCompliance` (check, standardSchema); `JobPostingAdminReader` (list, statusHistory, countPublished) | 08, 14 | XR-04, XR-17 |
| BC-09 | `ParsedResumeReader.findExtractedFields(UUID parsedResumeId)` (if G-XQ-05 is accepted) | 04 | XR-05 |
| BC-01 (only if US-61 is confirmed) | `SessionReader` | 14 | XR-12 |

### §2.3 Sync calls to add to Event Map §6

JD → JP `JobPostingReader` (listing details); JD → EMP `EmployerPublicProfileReader`; JD → CVA `QueryUnderstanding`; MR → CVA `MatchingProfileReader`; CVA → JSP `SeekerProfileReader` and CVA → JP `JobPostingReader` (already in the wave plan but not in EM §6); APP → JSP/JP/EMP/DLS; NTF → IAM `ContactLookup`, EMP `EmployerMembershipReader`, JP, APP; JP/JSP/EMP/MR/JD → TAX `TaxonomyReader`; PI → JP `JobPostingSchemaCompliance`; JSP → CVA `ParsedResumeReader` (if XR-05).

---

## §3 Check 3: conformance with Foundations

| Rule / convention | Status | Findings |
|---|---|---|
| R3 contracts are JDK-only (+kernel contracts/sharedkernel) | **Violated by design**: `Result` in 7 contracts; BC-07 → BC-08 contracts dependency | XR-02, XR-04 |
| R10 other modules' `contracts.api` only in `infrastructure` | Violated: BC-01 `CurrentUser` used from controllers in 5 modules; BC-08 domain uses BC-07 types | XR-03, XR-04 |
| R16 unique event names; `SeekerDataPurged` defined once | Violated | XR-01 |
| R18 no personal data component names | Violated by `PartnerOnboarded.name`; NFR-39 (not R18) is broken by #10 `rawValue` | XR-25, XR-05 |
| §3.1 package `contracts.events` | 6 packages use `contracts.event` | XR-22 |
| §3.8 typed IDs in payloads | 9 publishers use raw UUID / int | XR-23 |
| §5.2 `UserAccountId` in the kernel (FND-Q03); §5.5 `Role`, `Actor`, `CurrentUser` | BC-01 duplicates them | XR-03 |
| §5.3 `Error(code, message, kind)` | No package uses a 2-argument `Error`. Packages give code + HTTP status, and builders pick the factory (FND-Q18). Two reserved-code deviations. | XR-39 |
| §3.3 error-code prefix = folder in upper snake case | OK in all 15. (`STORAGE_UNAVAILABLE`/`UNSUPPORTED_FORMAT` in BC-03 test rows and `JOB_NOT_OPEN` in BC-13 Appendix A are shorthand for the full codes in §10; `REGISTRY_UNAVAILABLE` in BC-05 is a reason string, not an error code.) | – |
| §3.5 schema per module, `outbox` + `inbox`, no cross-schema FK | OK in all 15 §11 (BC-06 and BC-08 keep empty tables for uniformity) | – |
| §3.6 REST `/api/v1/…`, admin under `/api/v1/admin/…` | OK | – |
| §3.7 nine roles only | OK. `SYSTEM` / `PARTNER_IMPORT` appear only as actor kinds (kernel `ActorType.SYSTEM`), not as roles. | – |
| §6.3 ordering by `aggregateId` | BC-02 (#36) and BC-10 (#37) set an `aggregateId` that differs from the intended partition key | XR-24, XR-40 |
| §6.2 one aggregate per transaction | Undeclared exceptions in 02, 09, 11 | XR-37 |
| K-41 one transaction per send | Nested cross-module sends are undefined | XR-29 |
| §7.3 Phase 1 adapters | BC-03 Translator stub, BC-06 CMS | XR-34 |
| §8.3 `EmployerMembershipReader` shape | BC-05 deviates | XR-19 |
| §8.4 `COMMON_MFA_REQUIRED` | BC-14 deviates | XR-39 |
| Kernel types missing | `Page<T>`, `schemaorg` records | XR-30, XR-04 |

---

## §4 Check 4: BLOCKING event gaps, one concrete resolution each

Full text is in `build/questions.md` §G.1. Numbering continues the Event Map (#48–#53). All payloads are IDs plus minimum fields (R18) and use kernel typed IDs. `aggregateId()` = the first ID unless stated otherwise.

| Gap | Resolution | Publisher (aggregateType) | Payload | Consumers → reaction |
|---|---|---|---|---|
| Seeker reactivation (BC04-Q03, BC11-Q06) | **G-EV-01 `JobSeekerReactivated` #48** | BC-04 (`JobSeeker`), on `ReactivateJobSeeker` (self or admin) | `JobSeekerId jobSeekerId, boolean byAdmin, Instant reactivatedAt` | MR → `active=true` + SEEKER recalculation · JD → resume saved-search alerts · NTF → `SEEKER_REACTIVATED` · ACT → log |
| Officer rejection (BC05-Q02, BC14-Q13) | **G-EV-02 `EmployerVerificationRejected` #49** | BC-05 (`VerificationRequest`, aggregateId = employerId) | `EmployerId employerId, String reason, Instant rejectedAt` | NTF → `EMPLOYER_VERIFICATION_REJECTED` with the reason (US-31 AC3). Employer `verificationStatus` → `UNVERIFIED`. (BO removes the queue entry on its own accepted command.) |
| Verification revoked (BC05-Q03, BC12-Q03) | **G-EV-03 `EmployerVerificationRevoked` #50** | BC-05 (`Employer`), on `RevokeVerification` routed by the new BO command | `EmployerId employerId, String reason, Instant revokedAt` | JD → badge off on all the employer's listings (US-32 AC3) · NTF → `EMPLOYER_VERIFICATION_REVOKED` |
| Employer reinstated (BC05-Q04) | **G-EV-04 `EmployerReactivated` #51** | BC-05 (`Employer`), on `ReinstateEmployer` | `EmployerId employerId, Instant reactivatedAt` | MR → `employerActive=true` for the employer's jobs · NTF → `EMPLOYER_REACTIVATED`. JP: no auto-resume (postings return via #22 when the employer resumes them). BO re-enables member logins synchronously. |
| Employer candidate search activity (BC11-Q08, BC10-Q03) | **G-EV-05 `CandidateSearchPerformed` #52** | BC-11 (`CandidateSearch`, aggregateId = employerId) | `EmployerId employerId, UserAccountId searchedBy, JobPostingId jobPostingId /*nullable*/, List<String> skillCodes, int resultCount` | ACT → `CANDIDATE_SEARCHED` employer activity (FR-117); no behavior signal; no seeker data, so it is outside the purge scope. Profile views by employers (US-80 AC1): not in Phase 1. |
| Account deletion completed (BC04-Q04, FND-Q09, BC15-Q06) | **G-EV-06 `AccountDeletionCompleted` #53** | BC-04 (`JobSeeker`), when the AccountDeletion process manager reaches `COMPLETED` (before `MarkJobSeekerDeleted`) | `JobSeekerId jobSeekerId, Instant requestedAt, Instant completedAt` | NTF → sends the final confirmation to the contact snapshot it captured on #8, then erases the snapshot. Race fix: on #8, NTF captures the contact via `ContactLookup` into `pending_deletion_confirmation` and sends "request received"; IAM's #8 handler disables login immediately but erases contact data and publishes its #46 ack only after `identity-access.deletion-contact-grace-minutes` (default 60). |
| FR-119 login events (BC10-Q07, BC14-Q10) | **G-EV-07: no event** | — | — | US-61 is out of Phase 1 until MoL confirms. If confirmed: BC-01 `SessionReader { List<ActiveSessionView> activeSessions(int limit); List<AccessLogEntryView> recentLogins(Instant since, int limit); }`, read by BC-14. ACT is not involved. |

---

## §5 Check 5: saga ownership (input for `Saga_Catalog.md`, Phase 2b)

| Saga | Step | Owner (package, class) | Gap |
|---|---|---|---|
| **AccountDeletion** (orchestrated) | Trigger #8 → process STARTED | BC-04 `AccountDeletionProcessManager#onDeletionRequested` | – |
| | Purge + ack #46 ×7 | CVA BC-09 `OnAccountDeletionRequested`; MR BC-11 `OnAccountDeletionRequested`; JD BC-12 `AccountDeletionRequestedSubscriber`; ACT BC-10 `AccountDeletionRequestedSubscriber`; APP BC-13 `OnAccountDeletionRequested`; IAM BC-01 `AccountDeletionRequestedSubscriber`; DLS BC-03 `AccountDeletionRequestedSubscriber` | All 7 own their step. Record shape: XR-01. IAM ack delayed by the grace period (G-EV-06). |
| | Record ack, detect COMPLETED | BC-04 `#onSeekerDataPurged` (natural key `(jobSeekerId, context)`) | – |
| | Timeout / STALLED → alert + re-publish #8 | BC-04 `AccountDeletionReconciler` (72 h, every 15 min, BC04-Q02) | NTF duplicate confirmation (XR-36) |
| | COMPLETED → #53, `MarkJobSeekerDeleted` | BC-04 | **#53 new** (G-EV-06) |
| | Confirmation to the user | BC-15 `OnAccountDeletionRequested` (request received + snapshot); new `OnAccountDeletionCompleted` | NTF purges its own data without an ack (BC15-Q06, G-XQ-17 note) |
| **EmployerVerification** | #20 → open request + auto check | BC-05 `EmployerOnboardingProcess#onEmployerActivated` | – |
| | Fail → manual queue | BC-14 `OnEmployerVerificationFailed` | – |
| | Officer approve / reject / contacted / return | BC-14 routed commands → BC-05 `VerificationOfficerCommands` | `ReturnToManualReview` missing in BO (XR-28) |
| | Outcome events → JD badge, NTF | BC-05 #21a / **#49**; BC-12, BC-15 | Rejection event new (G-EV-02) |
| | Revoke / re-verify | BC-14 (new command) → BC-05 → **#50**; re-request by OWNER (BC05-Q05) | G-EV-03, XR-28 |
| | Timeout | none: the manual queue is the human step; BO shows its age | define the SLA in the saga catalog (no gap) |
| **ResumeIntake** (choreography) | #3 → parse → #10 / #11 | BC-09 `OnResumeUploaded` | XR-05 payload |
| | Suggestions / manual fallback | BC-04 `ResumeParsedHandler`, `ResumeParsingFailedHandler` (+ `ParsedResumeReader` call) | – |
| | Review → #4 / #5 → rebuild → #12 | BC-04 commands; BC-09 `OnProfileUpdated`, `OnParsedInformationCorrected*` | #12 only when eligible (G-XQ-27) |
| | Re-match | BC-11 `OnSeekerMatchingProfileUpdated` → `RecalculationWorker` | – |
| **JobPublicationToMatching** (choreography) | #22 → analyze → #13 | BC-09 `OnJobPublished` | – |
| | Rank, shortlist → #14 / #15 | BC-11 `OnJobRequirementProfileUpdated`, `RecalculationWorker` (+ `OnJobPublished`) | MR → #22 not in EM (XR-31) |
| | Index + saved-search check → #33 | BC-12 `JobPublishedSubscriber` | – |
| | Notify | BC-15 | employer recipients (XR-14) |
| **PartnerJobIngest** (choreography) | File → map → validate → #35 | BC-08 import run (ACL) + BC-07 `JobPostingSchemaCompliance` | XR-04 |
| | Create / update posting → #22 / #23 | BC-07 `JobImportedFromPartnerSubscriber` | – |
| | Failure in JP | BC-07 marks the inbox row REJECTED; no feedback to PI (G-XQ-41) | compensation: none (accepted) |
| **ModerationAction** (orchestrated by BO per command) | Admin command → audit #38 → owner call | BC-14 routed commands (transaction rule XR-29) | – |
| | Owner event → downstream | BC-07 #28/#27, BC-05 #21d/**#50/#51**, BC-04 #9/**#48**; JD/MR/NTF/APP handlers | Remove = suspend + remove (XR-27); revoke/reinstate events new |
| **AccountDeactivationCascade** (choreography) | #9 → MR exclude, JD alerts off, NTF | BC-11, BC-12, BC-15 | reversal needs #48 |
| | #21d → JP pause all (→ #25 → JD/MR), MR, NTF | BC-07 `EmployerDeactivatedSubscriber`, BC-11, BC-15 | reversal needs #51 |
| | Login disable on ban / admin deactivation | BC-14 → BC-01 `disableUserAccount` per member (needs XR-14) | G-XQ-11 |
| **Additional choreographies found** (no new saga needed) | TaxonomyRelease → re-normalize (#36 → BC-09 `ReNormalizationWorker` → #12/#13); application closure on #26/#28 (BC-13 `ApplicationClosureWorker`); weekly recommendations (BC-11 scheduler); activity retention purge (BC-10 scheduler) | owned | – |

Every step has an owning package once G-EV-01…06, XR-14 and XR-28 are applied. AccountDeletion stays an orchestrated process manager in BC-04 with completion tracking (BUILD_ORCHESTRATOR Phase 2b).

---

## §6 Check 6: duplicated and overlapping open questions

The 16 Appendix A sections hold 206 question IDs (FND 20, BC-01 12, BC-02 8, BC-03 6, BC-04 14, BC-05 13, BC-06 7, BC-07 17, BC-08 13, BC-09 15, BC-10 9, BC-11 21, BC-12 16, BC-13 10, BC-14 13, BC-15 12, counting BC15-Q00). After merging:

| Bucket in questions.md §G | Count | Contains |
|---|---|---|
| G.1 BLOCKING event gaps | 7 | 14 source IDs merged (e.g. BC04-Q03 + BC11-Q06; BC05-Q03 + BC12-Q03; BC04-Q04 + FND-Q09 + BC15-Q06) |
| G.2 Cross-module DEFAULTABLE | 44 | 111 source IDs merged (largest merges: notification recipients ×7, new provider APIs ×7, search ranking ×4, settings ×4, CSV-vs-EM ×4) |
| G.3 Module-local, needs domain or legal input | 6 | BC01-Q05, BC04-Q05, BC11-Q02, BC11-Q03, BC11-Q07, BC14-Q05 |
| G.4 Module-local defaults, accept en bloc | 66 | listed by ID per module |
| G.5 Closed by this cross-read (no human decision) | 6 | BC04-Q07, BC09-Q08, BC09-Q09, BC09-Q10, BC12-Q02, BC14-Q11 |
| Already open in §F, not re-opened | 3 | FND-Q01 = Q-PROC-01; FND-Q15 = BC15-Q00 = Q-DOM-04 |

Conflicting defaults that the merge resolved (the human should check these specifically): revocation (BC05-Q03 new event vs BC12-Q03 reuse #21c), employer recipients (3 variants), Published Language location (FND-Q05 vs BC07-Q01), #10 PII (BC04-Q01/BC09-Q01 "keep" vs this review's "reader"), upload limits (BC03-Q01 vs BC05-Q09), taxonomy code regex (FND-Q07 allows `/`, BC02-Q06 does not), CMS (BC06-Q01 vs Foundations §7.3).

---

## Package revision list (apply after G0)

Each item cites the finding or question it implements. "If accepted" refers to the G-EV / G-XQ default.

### 00-Shared-Foundations
1. R3: allow `buildingblocks.domain.{Result, Error, ErrorKind}` in contracts; ArchUnit allow-list (XR-02).
2. §5.2: add `org.jobsite.buildingblocks.sharedkernel.schemaorg.{CanonicalJobPosting, CanonicalLocation}` (XR-04). Update FND-Q05 text to the API + kernel split.
3. §5.4: add `Page<T>` to `buildingblocks.contracts` (XR-30).
4. §5.5 / §6: new K-47 on nested cross-module send (REQUIRES_NEW) and nested ask (join, read-only) (XR-29).
5. §6.2: state the multi-aggregate transaction exception rule (XR-37); add the note "payloads never carry free text extracted from user documents" (XR-05).
6. §7.3: Translator stub stays as is. CMS row per G-XQ-22 (XR-34).
7. §2.3: refresh the table (XR-45); add #48–#53 to §3.8 examples once accepted.
8. FND-Q09: mark as superseded by G-EV-06.

### BC-01 identity-access
1. Remove `UserAccountId`, `Role`, `CurrentUser`, `AuthenticatedUser` from `contracts.api`; use kernel types (XR-03).
2. #43 and #45 use `UserAccountId userAccountId` (XR-23, XR-49). Delete the local `SeekerDataPurged`; publish the BC-04 record with `PurgeContext.IAM` (XR-01).
3. `IdentityProvider` gains `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole` (XR-13).
4. Setting keys `identity-access.*`; consume #39 (XR-26).
5. #8 handler: disable login now; erase contact and ack after `identity-access.deletion-contact-grace-minutes` (G-EV-06).
6. `COMMON_UNAUTHENTICATED` instead of `IDENTITY_ACCESS_UNAUTHENTICATED` (XR-39).
7. If G-EV-07 is confirmed later: `SessionReader`.

### BC-02 taxonomy
1. `TaxonomyUpdated(TaxonomyVersion, List<TaxonomyChange>)` with enums; `aggregateId()` = `"taxonomy"` (XR-24, XR-23).
2. Remove the `CurrentUser` row from §9.2 (XR-03).
3. Code regex: defer to Foundations K-11 (G-XQ-23).
4. Location reference data per G-XQ-24.

### BC-03 document-language
1. Delete the local `SeekerDataPurged`; publish the BC-04 record with `PurgeContext.DLS` (XR-01).
2. `DocumentStore.publicUrl(DocumentId)` for `COMPANY_LOGO` / `COMPANY_IMAGE` (XR-18).
3. Translator stub returns the source text (Foundations §7.3) (XR-34).
4. `uploadPolicy` is the single source; table per G-XQ-21 (XR-33).
5. Typed `JobSeekerId` (XR-23).

### BC-04 job-seeker-profile
1. Define `SeekerDataPurged` + `PurgeContext` in `contracts.events` (XR-01). Rename the package `contracts.event` → `contracts.events` (XR-22). Use typed IDs in all §8.1 records (XR-23).
2. Publish #48 `JobSeekerReactivated` and #53 `AccountDeletionCompleted` (G-EV-01, G-EV-06).
3. `SeekerProfileReader`: add `findParseDecisions`; `ConfirmedSeekerProfile.currentResumeDocumentId` (XR-15).
4. The #10 handler reads fields via BC-09 `ParsedResumeReader`; `ProfileSuggestion` maps from `ExtractedFieldView` (XR-05, XR-42).
5. Port adapters: `IdentityProvisioning` → `createUserAccount` / `deleteUnactivatedAccount` (XR-13); add `purpose` to the `DocumentStore` port (XR-38).
6. `JobSeekerAdminReader` uses the kernel `Page` (XR-30).
7. If G-XQ-33 is accepted: employer-facing candidate/applicant profile read. If G-XQ-30 alternative is chosen: publish #4 on preference change.

### BC-05 employer
1. Package `contracts.events`; typed IDs; drop the proposed `ownerUserAccountId` on #19 (XR-22, XR-23, XR-14).
2. Publish #49, #50, #51 (G-EV-02/03/04); `verificationStatus` after rejection → `UNVERIFIED`.
3. `EmployerMembershipReader`: Foundations §8.3 name and typed IDs, plus `memberUserAccountIds(EmployerId)` (XR-19, XR-14).
4. Add `EmployerAdminReader.search` and `EmployerVerificationReader.documentUrl` (XR-16). Use the kernel `Page`.
5. IAM port adapter maps to `createUserAccount`, `deleteUnactivatedAccount`, `grantEmployerRole`/`revokeEmployerRole` (XR-13).
6. `CompanyUploadPolicy` delegates to BC-03 `uploadPolicy` (XR-33); `DocumentStore` port gets `purpose` (XR-38); taxonomy keys `INDUSTRY`, `COMPANY_SIZE` (XR-47).

### BC-06 content
1. `ContentQueries`: add `featuredJobPostingIds()` and `findArticleUrl(slug, language)` (XR-18).
2. Remove the `CurrentUser` row (XR-03).
3. Adapter and authoring scope per G-XQ-22 (XR-34).

### BC-07 job-posting
1. Package `contracts.events`; typed IDs (XR-22, XR-23).
2. Drop `contracts.schema`. The canonical records come from the kernel. Expose `JobPostingSchemaCompliance` in `contracts.api` (XR-04).
3. Add `JobPostingAdminReader` (list, statusHistory, countPublished) (XR-17).
4. `changedFields` adds `location` (XR-43).
5. Remove the `CurrentUser` row; `EmployerMembershipPort` adapter targets the renamed reader (XR-03, XR-19).

### BC-08 partner-integration
1. Package `contracts.events`; typed IDs; `PartnerOnboarded.organizationName` (XR-22, XR-23, XR-25).
2. #35 payload uses kernel `CanonicalJobPosting`; validation via port + adapter to `JobPostingSchemaCompliance`; no BC-07 types in the domain (XR-04).
3. `OnboardingGuideLink` → BC-06 `findArticleUrl` (XR-18). `PartnerDirectoryReader.list` returns `Page` (XR-30, XR-50).
4. Remove the `CurrentUser` row (XR-03).

### BC-09 cv-job-analysis
1. #10 without raw values; expose `ParsedResumeReader` (XR-05).
2. Consume #36 in the BC-02 shape (XR-24); the #23 filter adds `location` (XR-43).
3. Port `findParseDecisions` → the new BC-04 method (XR-15). Compute fuzzy scores locally (XR-48).
4. After XR-02, `contracts.api` may stay `Optional`-based (no change required).

### BC-10 activity-tracking
1. Package `contracts.events`; typed IDs (XR-22, XR-23). Delete the local `SeekerDataPurged`; publish the BC-04 record with `PurgeContext.ACT` (XR-01).
2. #37 `aggregateId()` = jobSeekerId (XR-40).
3. Consume #52 `CandidateSearchPerformed` (and log #48) (G-EV-05, G-EV-01). Adapt to #34 `organizationName` (XR-25) and #43 `userAccountId` (XR-49).

### BC-11 matching
1. `MatchingPolicyAdminApi` returns `Result<Integer>` / `Result<Void>`; remove `PolicyChangeOutcome` (XR-02, XR-20).
2. Publish #52; consume #48 and #51 (G-EV-05, G-EV-01, G-EV-04).
3. #37 weight `double` (XR-40); #40 `appliedAt` = envelope `occurredAt` (XR-41); membership adapter rename (XR-19).

### BC-12 job-discovery
1. Package `contracts.events`; typed IDs (XR-22, XR-23). Delete the local `SeekerDataPurged`; publish the BC-04 record with `PurgeContext.JD` (XR-01).
2. Port targets `RankedResultsReader`; adopt the below-threshold semantics (XR-21).
3. Consume #50 (badge off) and #48 (resume alerts) (G-EV-03, G-EV-01).
4. `LogoUrlPort` → `DocumentStore.publicUrl`; `FeaturedJobsPort` → `ContentQueries.featuredJobPostingIds` (XR-18). Remove the `CurrentUser` row (XR-03).
5. Drop `JobListingReader` (XR-44).

### BC-13 application-tracking
1. `SeekerProfileSnapshotPort` uses `currentResumeDocumentId` (XR-15); membership adapter rename (XR-19).
2. No #27 subscription (resolved by XR-27).

### BC-14 back-office
1. `MatchingPolicyPort` → `MatchingPolicyAdminApi` (int threshold, `reason`); `AdjustMatchingPolicy` / `RollbackMatchingPolicy` gain `String reason` (XR-20).
2. Add `RevokeEmployerVerification` and `ReturnToManualReview` commands (XR-28).
3. `ModerateJobPosting(REMOVE)` = suspend + remove (XR-27).
4. `memberAccounts` → `EmployerMembershipReader.memberUserAccountIds`; `searchEmployers` → `EmployerAdminReader`; `documentUrl` → BC-05; posting lists and stats → `JobPostingAdminReader` (XR-14, XR-16, XR-17).
5. Settings seed: all `identity-access.*` keys from BC-01, plus `identity-access.deletion-contact-grace-minutes` (XR-26, G-EV-06).
6. `COMMON_MFA_REQUIRED` (XR-39); transaction model per Foundations K-47 (XR-29); #34 `organizationName` (XR-25); add `PurgeRunReader` (XR-44).

### BC-15 notification
1. Consume #48, #49, #50, #51 and #53, with templates `SEEKER_REACTIVATED`, `EMPLOYER_VERIFICATION_REJECTED`, `EMPLOYER_VERIFICATION_REVOKED`, `EMPLOYER_REACTIVATED`, `ACCOUNT_DELETION_COMPLETED`. Channels follow Q-DOM-04.
2. The #8 handler takes the contact snapshot (`pending_deletion_confirmation`) and dedupes on `(jobSeekerId, type)` (G-EV-06, XR-36).
3. `EmployerRecipientsPort` → `EmployerMembershipReader.memberUserAccountIds` (XR-14).
4. `ContactLookupPort` uses kernel `UserAccountId` (XR-03); #43 `userAccountId` (XR-49).

### Event Map (orchestrator, after G0; Vault is read-only for agents)
§1.3 edits 1–6 and the §2.3 sync-call list.
