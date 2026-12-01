# Phase 2 Checklist: Appendix C notes from the revised packages

> Collected by the orchestrator on 2026-11-30 at gate G0 (questions.md §I). The architect works through this list in the Phase 2 contract cross-check. The three items accepted at G0 come first.

## Accepted at G0 (apply when the affected code or contract is written)

- [ ] **Foundations §6.2:** add the multi-aggregate exception for BC-11 weekly recommendation issue (≤ 10) and apply/dismiss on one seeker–job pair (BC-11 C-1).
- [ ] **BC-09:** subscribe to #48 `JobSeekerReactivated` and rebuild the Seeker Matching Profile (BC-09 C-2).
- [ ] **Shared kernel:** request-filter hook for role refresh + idle-session check (BC-01 C-1). Phase 1.3/1.4 kernel work.
- [ ] **BC-15:** mandatory flag `true` for #43, #8, #53, #28, #49, #50 (BC15-Q12).
- [ ] **BC-01 / BC-05:** recruiter self-registration path + OWNER links by email via `grantEmployerRole` (BC-01 C-3).

## Appendix C notes per package (verbatim)

### 00-Shared-Foundations.md

New cross-module consequences of this revision. Foundations does not fix other packages; each item names who must act.

| # | Note | Affects |
|---|---|---|
| C-1 | `Role`, `Actor`, `ActorType`, `CurrentUser` **moved** from `org.jobsite.buildingblocks.application` to `org.jobsite.buildingblocks.sharedkernel` (G-XQ-03; needed so that `contracts.api`, e.g. BC-01 `grantEmployerRole(UserAccountId, Role)`, may use `Role` under R3). Packages that cite the old package name must update imports; `MessageContext` stays in `buildingblocks.application`. | all packages citing `Actor`/`Role`, especially BC-01, BC-05, BC-14; test-designer (Phase 1.3) |
| C-2 | New ArchUnit rule **R25** (no copies of `UserAccountId`, `Role`, `Actor`, `CurrentUser`, `AuthenticatedUser`, `Page`, `CanonicalJobPosting`, `CanonicalLocation` outside the kernel; `SeekerDataPurged`/`PurgeContext` only in BC-04 contracts; no `contracts.schema` / `contracts.event` packages). Any package that still defines one of these fails `gate.sh arch`. | BC-01, 03, 07, 08, 10, 12 revisions; architect Phase 1.2 |
| C-3 | New kernel behaviours K-07 (identity equalities), K-08 (schemaorg records), K-32 (`Page`), K-47 (nested send/ask). K-47 needs the JDBC buses and therefore a Testcontainers kernel integration test. | test-designer Phase 1.3; platform-engineer (TransactionalCommandBus propagation) |
| C-4 | `JobSeekerId.forUserAccount` / `AdminId.forUserAccount` are the only sanctioned conversions (G-XQ-12). Packages that wrote `new JobSeekerId(actor.userAccountId().value())` should use the factory (same result). | BC-04, BC-09, BC-11, BC-12, BC-13, BC-14 (cosmetic) |
| C-5 | Q-DOM-04 makes every email/in-app type opt-out-able (only the SMS essentials are mandatory). That literally includes the deletion confirmations (#8 "request received", #53) and service notices such as #28 / #50. Foundations does not narrow this; if BC-15 wants these to be non-opt-out, it is a new question for the human. #24 stays un-notified (G-XQ-09). BC-15 owns the final mapping. | BC-15, orchestrator |
| C-6 | The headless CMS is not in `docker-compose.yml`; Phase 1 runs on `StubContentReader` fixtures. If BC-06's revision requires a live CMS for its integration tests, a `cms` compose service must be added by platform-engineer. | BC-06, platform-engineer |

### BC-01-identity-access.md

| ID | Note | Owner to act |
|---|---|---|
| C-1 | **Kernel extension point needed.** With roles in the kernel `Actor` built from the JWT, US-60 AC3 ("effective on the next request") and US-64 AC1 (idle timeout on any module's endpoint) need a per-request hook. Proposal: Foundations §8.2 adds an SPI in `building-blocks-infrastructure`, e.g. `interface AuthenticatedRequestRefiner { Result<Actor> refine(Actor fromToken, String sessionId); }` (at most one bean; called after JWT authentication in OIDC mode), which BC-01 implements as `IdentitySessionFilter`. No contracts change. Fallback if rejected: roles refresh at token refresh (access-token TTL ≤ 5 min) and AC-BC01-28 is weakened accordingly. | Architect (Foundations §8.2) |
| C-2 | **Settings seed alignment.** BC-14 currently seeds only `identity-access.session-timeout-minutes` and `identity-access.otp-expiry-minutes` (same names kept here). It must seed the full 17-key list of BC-01 §11, including `identity-access.deletion-contact-grace-minutes` and five BOOLEAN keys; BC-14's `valueType` must support BOOLEAN or the five keys become INTEGER 0/1. | BC-14 reviser |
| C-3 | **Recruiter accounts have no creation path.** G-XQ-13 says the OWNER adds an *existing* IAM user, but every `EMPLOYER` account is created as the OWNER of its own employer, and `SEEKER`/`STAFF` accounts cannot hold employer roles (INV-BC01-12). In Phase 1 `grantEmployerRole(RECRUITER)` therefore only succeeds for an `EMPLOYER` account that holds no employer role (e.g. after `RemoveMember`). A usable path needs either the deferred invitation flow (BC-05 → `createUserAccount(EMPLOYER, EMPLOYER_RECRUITER, …)` + activation by SMS + set-password) or a decision to allow recruiter self-registration. | Human / BC-05 reviser |
| C-4 | IAM now publishes BC-04's `SeekerDataPurged` record from its own outbox with `aggregateType = "JobSeeker"`; BC-04's `@IntegrationEventType` must allow multiple publishing modules (R16 uniqueness is per definition, not per publisher). | Architect (Foundations R16 wording) |
| C-5 | Admin endpoints of BC-01 moved under `/api/v1/admin/…` (Foundations §3.6) so `AdminMfaFilter` applies uniformly; front-end route tables must follow. | FYI |

### BC-02-taxonomy.md

| ID | Note | Owner to act |
|---|---|---|
| C-1 | `ReferenceListKey` is now an enum incl. `LOCALITY`; consumers using string keys (`"industry"`, `"company-size"`) must switch to the enum in their adapters (XR-47). BC-05 is the one named in the revision list. | BC-05 reviser (FYI 04, 07, 11, 12) |
| C-2 | `TaxonomyAdministration.publishRelease` now takes kernel `AdminId` instead of `UUID`; the BC-14 `TaxonomyAdministrationPort` adapter maps. | BC-14 reviser (adapter only) |
| C-3 | Baseline release 1 is created by migration without a #36. Consumers that build state only from #36 (BC-12 filter values, BC-09) must read `currentVersion()` / `referenceList(...)` on start-up or on first use, not wait for an event. | FYI 09, 12 |
| C-4 | Governorate Arabic/English labels in §11 are a build seed; MoL/PEF should confirm the official spellings before go-live (operational change through a normal release). | Human (non-blocking) |

### BC-03-document-language.md

| ID | Note | Owner to act |
|---|---|---|
| C-1 | `maxFilesPerOwner` (10 company images) is published by BC-03 but enforced by BC-05 in its gallery aggregate (BC-03 cannot enforce it because replace = store new + delete old). BC-05's `CompanyUploadPolicy` must read the value from `uploadPolicy(COMPANY_IMAGE)` and keep no own constants. | BC-05 reviser |
| C-2 | Naming differences with Foundations §7.3 (no behaviour difference): Foundations calls the local adapter `LocalFileDocumentStore` and the signed path `/api/v1/documents/{id}/content`; this package uses `FileSystemBlobStorage` + `HmacSignedUrlIssuer` and `/api/v1/document-contents/{token}`. Suggest Foundations adopts the package names (provider is source of truth). | Architect (Foundations §7.3) |
| C-3 | `Translator` no longer fails when MT is unavailable; callers (BC-09 `QueryUnderstanding`, BC-12) should branch on `translated=false` instead of on `DOCUMENT_LANGUAGE_TRANSLATION_UNAVAILABLE` (code retired). | FYI 09, 12 |
| C-4 | DLS publishes BC-04's `SeekerDataPurged` with `aggregateType "JobSeeker"` from its own outbox (same as IAM, CVA, MR, JD, ACT, APP). R16 wording should say "defined once" rather than "published by one module". | Architect (Foundations R16) |

### BC-04-job-seeker-profile.md

1. **Parse decisions are kept for the current resume only** (INV-12, `findParseDecisions` returns empty for any other `resumeId`). BC-09's `OnParsedInformationCorrectedRecordFeedback` must treat an empty result for a #5 of a replaced resume as "stale, skip feedback", not as an error. Please check this when BC-09 is revised. Nothing changes in BC-04.
2. **`ParsedResumeSource` → BC-09 `ParsedResumeReader`** is a wave 2 → wave 4 call (XR-46). The wave-2 build needs a host stub that returns fields for a fixed `parsedResumeId`. Retest in Phase 4. This is a plan note; no wave change.
3. **Publishers of #46 and R10.** The 6 other publishers (and BC-03) must construct `SeekerDataPurged` in `application.subscriber` / `application.process` or `infrastructure`, because R10 does not allow another module's `contracts.events` in `application.command`. Packages that build the event inside a command handler should move that line into the subscriber.
4. **Employer-facing read has no Java consumer.** It is REST-only (`/candidate-profiles/{id}`). If BC-11 or BC-13 later needs it server-side, add a `CandidateProfileReader` to `contracts.api` (additive).
5. **BC-14 admin reactivation** must call IAM `enableUserAccount` when it had disabled the account on ban (G-XQ-11). BC-04 publishes #48 either way.

### BC-05-employer.md

1. **Recruiters lose read access to company documents.** G-XQ-34 limits RECRUITER to reading the company profile, and US-34 AC2 says "owner and admins". The draft allowed every member to read documents. Front-end and BC-14 are not affected; please confirm nothing else assumed recruiter document access.
2. **`revokeVerification` signature.** It takes `UserAccountId actingStaff` (not `AdminId`) because a `VERIFICATION_OFFICER` may also revoke (G-EV-03). BC-14's new `RevokeEmployerVerification` port method must pass the acting staff `UserAccountId` (XR-28). The other `EmployerAdminCommands` methods keep `AdminId`.
3. **`documentUrl` authorization.** BC-05 checks only that the document belongs to the employer; BC-14 checks the officer role before calling. The `officerId` is logged (INFO) for traceability, not authorised again.
4. **`memberUserAccountIds` includes members of BANNED/DEACTIVATED employers** on purpose (BO must disable their logins; NTF must inform them of #21d/#51). Consumers that only want active employers must check `findByUserAccountId(...).employerStatus`.
5. **#49 uses `aggregateType = "VerificationRequest"` with `aggregateId = employerId`** (as #21b). Ordering per employer therefore holds across both aggregates. No change needed elsewhere.

### BC-06-content.md

| ID | Note | Owner to act |
|---|---|---|
| C-1 | `featuredJobPostingIds()` returns kernel `List<JobPostingId>` (Foundations §3.8 typed IDs) rather than the `List<UUID>` written in XR-18. Same wire value; BC-12's `FeaturedJobsPort` adapter unwraps if needed. | BC-12 reviser (adapter only) |
| C-2 | Editor endpoints moved to `/api/v1/admin/help-articles/{ref}/feedback-summary` and `/api/v1/admin/help-feedback-summaries` (Foundations §3.6, `AdminMfaFilter`). | FYI front-end |
| C-3 | The CMS configuration (`infra/cms/`) is a deliverable of this module but not Java; the build plan needs a slice or ops task for it (content types incl. `featured_job_posting`, AR/EN locales, webhook). | Planner / orchestrator |

### BC-07-job-posting.md

| # | Note | Affects |
|---|---|---|
| C-1 | `countPublished` cannot group by **sector** (employer industry), because JP holds only `employerId`. BC-07 supports GOVERNORATE, REGION, OCCUPATION, CONTRACT_TYPE, POSTING_SOURCE. If BC-14 needs "published per sector" (BC14-Q07), BC-14 must compose it from BC-07 lists and BC-05 industry, or the report returns `BACK_OFFICE_REPORT_NOT_AVAILABLE` (G-XQ-10). | BC-14 |
| C-2 | The `CanonicalJobPosting` / `CanonicalLocation` shape in §9.3 must match the Foundations §5.2 `schemaorg` records exactly (Foundations is being revised in parallel). If Foundations differs, Foundations wins and §9.3 here is updated. | FND, BC-08 |
| C-3 | G-XQ-41 needs an inbox row with `status = REJECTED` plus a reason. The Foundations §6 inbox shape has only `event_id, event_type, received_at, processed_at`. BC-07 adds `status`, `reject_code`, `reject_message` locally. Foundations may want to standardise these columns for every module. | FND |
| C-4 | The Event Map #22 row lists ACT as a subscriber, but the cross-read §1.1 matrix shows only 09, 10, 11, 12 consumers. No conflict for BC-07; noted for completeness. | – |

### BC-08-partner-integration.md

| # | Note | Affects |
|---|---|---|
| C-1 | G-XQ-13 says "PARTNER: the role exists, but no Phase 1 endpoint requires it; the registering user holds the PARTNER role". BC-08 reads this as: `POST /partners` requires role `PARTNER`; all other partner endpoints authorise by ownership (`contactUserAccountId`) or ADMIN. Granting `PARTNER` to a user is an ADMIN action in BC-01/BC-14 (`assignRole`). Please confirm BC-01/BC-14 allow ADMIN to assign `PARTNER`; otherwise registration has no possible caller. | BC-01, BC-14 |
| C-2 | Event Map #35 "key payload" still lists `partnerId, externalJobRef, canonicalJob (Schema.org), sourceUrl` without `sourceName`, although G-XQ-08 accepted it as a version 1 field. Orchestrator to update the EM payload column. | Event Map |
| C-3 | The BC-07 `StandardFieldView.property` names must stay 1:1 with the kernel `CanonicalJobPosting` component names, because the PI adapter maps them to `StandardField` and fails at startup on an unknown name (T-BC08-A14). | BC-07, FND |

### BC-09-cv-job-analysis.md

New cross-module points found during this revision. BC-09 does not fix other packages.

| # | Note | Affects |
|---|---|---|
| C-1 | **BC-04 #10 handler** must call `ParsedResumeReader.findExtractedFields(parsedResumeId)` (host stub until wave 4, XR-46) and map `ExtractedFieldView(UUID fieldId, String section, String rawValue, String normalizedValue, int confidence, boolean needsReview)` to its suggestions. `ParseDecisionDto.fieldId` must echo `ExtractedFieldView.fieldId` (UUID). The reader is keyed by `parsedResumeId` only; BC-04 must call it only with the `parsedResumeId` received in #10 for that seeker. BC-09 relies on BC-04 returning an **empty list** (not an error) from `findParseDecisions` for a replaced CV (INV-26). | BC-04 |
| C-2 | **Profile edits while a seeker is DEACTIVATED** are not built (BC-04 reports `eligibleForMatching = false`, INV-23). After `JobSeekerReactivated` (#48) BC-11 recalculates with the last built profile, which may be stale until the seeker's next #4. Options: (a) accept; (b) CVA also subscribes to #48 → `RebuildSeekerProfile(REACTIVATED)` (needs an EM change); (c) BC-04 publishes #4 on reactivation. BC-09 assumes (a) until decided. | orchestrator, BC-04, EM |
| C-3 | **BC-07 `changedFields`**: BC-09 filters on both `location` (XR-43) and `workFormat` (current BC-07 vocabulary, which embeds the location). If BC-07 renames or removes `workFormat`, BC-09's filter list must follow. | BC-07 |
| C-4 | **BC-02 adapter mapping** assumes `findSkillsByTerm` matches label **or** synonym and `referenceList(EDUCATION_LEVEL, …)` items carry the rank in `order`. If BC-02 differs, only the BC-09 adapter changes. | BC-02 (confirm) |
| C-5 | `JobRequirementProfileView` gained `inferredFields` (additive, G-XQ-39) so BC-11 can display "inferred" data if it wants; BC-11 may ignore it. | BC-11 |

### BC-10-activity-tracking.md

1. **`ApplicationRef` is dropped** because BC-13 #41 carries `jobSeekerId`, `jobPostingId` and `employerId` as version 1 fields (G-XQ-08, BC-13 §8.1). If BC-13 ever removes them, the projection must come back. Please keep these fields in the BC-13 revision.
2. **#37 aggregateType** is now `BehaviorSignal` (it was `ActivityRecord`) because `aggregateId` = jobSeekerId (XR-40). BC-11 reads only the payload, so nothing changes there; the rename is noted for the Phase 2 contract lock.
3. **#52 `searchedBy` is not stored** (data minimisation; FR-117 needs employer activity, not the recruiter's identity). If MoL wants per-recruiter audit, add it to `details` (additive, no contract change).
4. **#42 still has no employer ID**, so `CANDIDATE_HIRED` has an unknown employer actor. That is acceptable for Phase 1; BC-13 may add `employerId` to #42 as an additive field later.
5. **Module-local `ActorType`** in `activitytracking.domain.model` has the same simple name as the kernel `org.jobsite.buildingblocks.sharedkernel` `ActorType` (`USER, GUEST, SYSTEM`). Builders must import the module one explicitly. Renaming it to `ActivityActorType` is an option if the kernel name clashes in practice.

### BC-11-matching.md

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

### BC-12-job-discovery.md

| # | Note | Affects |
|---|---|---|
| C-1 | Event Map #33 "key payload" still lists `jobSeekerId, savedSearchId, jobPostingId` without `delivery`, although G-XQ-08 accepted it as a version 1 field. Orchestrator to update the EM payload column. | Event Map |
| C-2 | BC-11 `RankedResultsReader` is a plain synchronous interface (no timeout parameter, no `Result`). JD enforces the 800 ms budget in its adapter with a bounded executor. If BC-11 later adds its own timeout or `Result`, only the JD adapter changes. | BC-11 (info only) |
| C-3 | BC-05 `EmployerPublicProfileReader.findPublicProfile` currently takes `UUID employerId` and returns `UUID logoDocumentId`; JD's adapter converts to `EmployerId` / `DocumentId`. If BC-05 switches to typed IDs in its revision, only the adapter changes. | BC-05 (info only) |
| C-4 | `SeekerAlertState` + `SavedSearch` updates in one transaction on #9/#48 are a named multi-aggregate exception under G-XQ-19 (§5.4). G-XQ-19 lists four exceptions (taxonomy publish, CVA purge, MR chunks, MR purge); Foundations §6.2 should also allow this one (and, by the same rule, the JD purge, which deletes several aggregates of one seeker). | FND |

### BC-13-application-tracking.md

| ID | Note | Owner to act |
|---|---|---|
| C-1 | BC-04 now exposes an employer-facing candidate profile over REST (`/candidate-profiles/{id}`, PUBLIC + ACTIVE, `fieldVisibility` may include `NAME`, `EMAIL`, `MOBILE`). If the front-end joins it into the employer's application view using `jobSeekerId`, employers would see more than G-XQ-33 allows for applications ("confirmed profile + CV link only"). BC-13 does not expose name/contact; the front-end must not combine the two, or MoL/PEF must widen G-XQ-33 for applicants. | Orchestrator / front-end workstream / MoL-PEF (with the G-XQ-33 confirmation) |
| C-2 | Closing a purged application publishes #41 with `jobSeekerId = null` (INV-BC13-15). BC-10 and BC-15 must accept a null `jobSeekerId` on #41 (BC-15: skip the seeker notification; BC-10: no seeker activity). | BC-10, BC-15 (this revision handles BC-15) |

### BC-14-back-office.md

| ID | Note | Owner to act |
|---|---|---|
| C-1 | **Staff account creation is not audited in BO.** G-XQ-13 says ADMIN creates staff accounts; BC-01 implements this as its own endpoint `POST /api/v1/admin/staff-accounts` (and role assign/revoke, incl. granting `PARTNER`, BC-08 C-1), audited only in the BC-01 access log. `IdentityProvider` has no `createStaffAccount`, so BO cannot route it and no #38 / `AdminAuditEntry` is written, although US-54 AC1 asks that admin actions be in the admin audit log. Options: (a) accept the BC-01 access log as the audit for identity administration; (b) BC-01 adds `Result<UserAccountId> createStaffAccount(...)` and admin `assignRole`/`revokeRole` routing via BO, and BO adds the conditional `CreateStaffAccount` (§10) plus `ASSIGN_ROLE`/`REVOKE_ROLE` actions. BC-14 assumes (a) until decided. | Orchestrator / human; BC-01 if (b) |
| C-2 | BC-11 is not yet revised: its `MatchingPolicyAdminApi` still returns `PolicyChangeOutcome`. BC-14's port assumes the XR-02/XR-20 shape `Result<Integer>`; until BC-11 changes, only the BC-14 adapter maps. Weight map keys: BC-14 sends the `MatchingFactor` names (`SKILLS`, …); BC-11 must accept exactly these as criterion names. | BC-11 reviser |
| C-3 | Multi-step admin actions (ban/deactivate/reinstate + per-member IAM calls; remove = suspend + remove) are not atomic across modules (K-47). A follow-up failure leaves e.g. a banned employer whose member can still log in until the admin retries. BO reports the failed step; no automatic retry or saga exists in Phase 1. Consider listing "ModerationAction follow-ups" in `Saga_Catalog.md` (Phase 2b). | Architect (Phase 2b) |
| C-4 | BC-05 `memberUserAccountIds` returns members "whatever the employer status is"; Foundations §8.3 says "active members". BO needs all members (to disable/enable logins); BC-15 is fine with either. Foundations wording should follow the provider. | Architect (Foundations §8.3) |

### BC-15-notification.md

| ID | Note | Owner to act |
|---|---|---|
| C-1 | **New human question BC15-Q12** (mandatory notifications), raised by Foundations C-5. Default applied: only account locked is mandatory. Please add it to `build/questions.md` for the final G0 approval; it is non-blocking. | Orchestrator / human |
| C-2 | `pending_deletion_confirmation.email` is a stored contact value in NTF (required by G-EV-06). Foundations §8.5 and the BC-15 schema scan allow it as the single exception; the R18/NFR-39 reviewer and any "no contact columns outside IAM" check (if the architect adds one) must whitelist it. Retention: erased after the #53 delivery or 30 days (`jobsite.notification.deletion-snapshot-max-days`); if the AccountDeletion process can stay STALLED longer than 30 days, the final confirmation is skipped. | Architect (Foundations §8.5 / ArchUnit), reviewer |
| C-3 | Foundations §7.3 lists deletion confirmations as "email + in-app"; BC-15 uses **email only** for #8 and #53 (and no in-app for account locked), because the account cannot log in at that point and NTF deletes in-app items on #8. This narrows, not widens, Q-DOM-04. Foundations' table may adopt the same wording. | Architect (Foundations §7.3) |
| C-4 | Foundations §7.3 lists `#24` nowhere and `#1`, `#2`, `#19` only implicitly ("everything else"); BC-15 maps #1, #2, #19 to email + in-app (welcome / nudge). No conflict; noted for completeness. | – |

## Added after Phase 1 step 1.5 (2026-12-01)

- **K-47 provider rule (arch review S5):** every module that exposes a `contracts.api` command must route it through `CommandBus.send`, so the K-47 nested semantics apply. This can't be checked by the kernel, so the code-reviewer checks it per slice. See items (a)–(e) in `build/reviews/P1.building-blocks.arch.md` S5.
- **Broker transport (arch N4):** if a broker replaces the in-process transport later, it forwards raw JSON. Not relevant in the monolith.
- **Inbox retention (arch N9):** G1 decided 30 days for PROCESSED rows (questions.md §M). Builder task before wave 1.
- **Step 1.5 re-review NITs (non-blocking, revisit before multi-instance or wave 7):** inbox claim ignores attempts and backoff; the connection budget assumes one level of cross-module nesting; Hikari detection should use unwrap, not instanceof; nested sends on the HTTP side can still run short of connections; the request refiner runs outside the buses; tests must not wrap bus calls in @Transactional.

## Notes from the Phase 2 contracts builders (2026-12-01)

- **BC-10:** the module-local `ActorType` planned in §5.1 / C-5 breaks R25 (the simple name is reserved for the kernel). Rename it (e.g. `ActivityActorType`) before the BC-10 domain slice.
- **BC-08 / Event Map #35:** the payload includes `sourceName` (BC-08 C-2), but the Event Map payload column doesn't list it yet. srs-doc and the Vault Event Map need a sync after G2.
- **BC-09:** the #48 subscription (G0) isn't in the package text; no contract change is needed.
- **BC-14 → BC-11:** weight keys are `MatchingFactor` names mapped onto `Map<String, BigDecimal>` in the BC-14 adapter.
