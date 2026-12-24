# Open Questions for the Human

**BLOCKING** = the affected phase or slice cannot start without an answer.
**DEFAULTABLE** = a default is stated; it is used unless the human overrides it at the named gate.
Record each answer as `**Answer (date, who):** …` under the question. Never delete a question.

---

## A. Target stack (Phase 0, gate G0)

| ID | Question | Type | Default / note |
|---|---|---|---|
| Q-STACK-01 | Java version? | BLOCKING | Suggest Java 21 (LTS) |
| Q-STACK-02 | Spring Boot version? | BLOCKING | Suggest 3.x latest |
| Q-STACK-03 | Build tool: Maven or Gradle? | BLOCKING | Suggest Maven multi-module (each layer folder becomes a module) |
| Q-STACK-04 | Database? | BLOCKING | Suggest PostgreSQL, one schema per module (no cross-schema FKs) |
| Q-STACK-05 | Message broker for integration events? | BLOCKING | Suggest an in-process outbox relay for the modular monolith, with Kafka/RabbitMQ as a later option |
| Q-STACK-06 | Architecture test library? | DEFAULTABLE | ArchUnit (alternative: Spring Modulith verification) |
| Q-STACK-07 | Mutation testing tool? | DEFAULTABLE | PIT (pitest) |
| Q-STACK-08 | Coverage tool? | DEFAULTABLE | JaCoCo, ≥ 85% line coverage on domain + application |
| Q-STACK-09 | Integration test database? | DEFAULTABLE | Testcontainers (PostgreSQL) |
| Q-STACK-10 | Search engine for Job Discovery? | DEFAULTABLE | OpenSearch container |
| Q-STACK-11 | Base Java package? | DEFAULTABLE | `org.jobsite` (already used in the folder skeleton) |

## B. Pipeline inputs (Phase 0)

| ID | Question | Type | Default / note |
|---|---|---|---|
| Q-INPUT-01 | `BUILD_ORCHESTRATOR.md` expects 12 handover packages (`Vault/Handover_Packages/00-Shared-Foundations.md`, `BC-01 … BC-12`) with fixed sections (§5–7 domain, §8 events, §9 APIs, §10 commands, §11 persistence, §12 endpoints, §13 test cases, §14.2 ACs). **They do not exist here.** Who writes them? | BLOCKING | Option: an agent derives one package per module from `Vault/Design/Tactical-Design-Phase1.md` + `Vault/Stories/`, and the human approves at G0 |
| Q-INPUT-02 | The module list here (15 modules, from the Tactical Design) differs from the orchestrator's 12 BCs. Confirm the 15-module list and the BC numbers in `build/state.json`. | BLOCKING | 15 modules as in `state.json` |
| Q-INPUT-03 | The orchestrator refers to `Context_Map.md`, `Event_Catalog.md`, `BC_Mapping.md`, `Stories_Index.md`. Here the equivalents are `Bounded-Context-Map-Phase1.drawio`, `Event-Map-Phase1.md`, `Bounded-Contexts-Phase1.csv` and `user-stories/README.md`. Accept these as the inputs? | DEFAULTABLE | Yes, mapping in `Vault/README.md` |
| Q-INPUT-04 | `BUILD_ORCHESTRATOR.md` still points at `D:\Projects\BootCamp\JobSite 1.1 (2)\JobSite_new`. Update `project_root` to `jobsite`? | DEFAULTABLE | **Answer (2026-11-26, user):** a modified copy lives at `jobsite/BUILD_ORCHESTRATOR.md`; the root original is kept unchanged |
| Q-INPUT-05 | The orchestrator's "Known contract defects" (§7) were found in the old 12 packages. Do they still apply? | DEFAULTABLE | No; the architect re-runs the cross-check in Phase 2 against the new packages |

## C. Process (gate G2)

| ID | Question | Type | Default / note |
|---|---|---|---|
| Q-PROC-01 | Event versioning policy: additive-only, or `EventNameV2`? | BLOCKING (before contracts are locked) | Additive-only; a breaking change gets a new event type |
| Q-PROC-02 | Saga catalog: the Tactical Design §16 lists 4 process managers (account deletion, employer onboarding, job publication → matching, profile → matching). Is that the full list? | DEFAULTABLE | Architect writes `build/design/Saga_Catalog.md` from §16 + `Event-Map-Phase1.md` §4 |

## D. Domain questions carried over from the Tactical Design §20

| ID | Question | Type | Default used in the design |
|---|---|---|---|
| Q-SCOPE-01 | Is Application Tracking (BC-13) in Phase 1? | BLOCKING for BC-13 | Designed, build blocked until confirmed |
| Q-DOM-02 | Partner job delivery channel in Phase 1? | DEFAULTABLE | File/CSV import behind `PartnerJobFeed` |
| Q-DOM-03 | Add a `Suspended` job status? | DEFAULTABLE | Yes |
| Q-DOM-04 | Which events notify by SMS vs email vs in-app? | BLOCKING for BC-15 channel slices | – |
| Q-DOM-05 | Must an employer be verified before publishing? | DEFAULTABLE | No |
| Q-DOM-06 | Employer notified per match or only per shortlist? | DEFAULTABLE | Shortlist summaries only |
| Q-DOM-07 | Starting taxonomy source? | DEFAULTABLE | Seed from ESCO / ISCO-08 with Arabic labels |
| Q-DOM-08 | What makes a gender requirement on a job "legally valid"? | DEFAULTABLE | Explicit justification, reviewed by moderation |
| Q-DOM-09 | Behavior-based matching consent: opt-in or opt-out? | DEFAULTABLE | Opt-in |
| Q-DOM-10 | Low-confidence threshold for CV fields? | DEFAULTABLE | 70, as a system setting |

## E. Known gaps in the current inputs (`BUILD_ORCHESTRATOR.md` §7.3)

| ID | Question | Type | Default / note |
|---|---|---|---|
| Q-GAP-01 | How do JSP / EMP learn that IAM verified the OTP? No event exists. | BLOCKING (activation slices BC-01/04/05) | Add an IAM event `UserAccountActivated` |
| Q-GAP-02 | Account deletion acknowledgments (`SeekerDataPurged`) are not in the event map | BLOCKING (AccountDeletion saga) | Add one ack event with a `context` field |
| Q-GAP-03 | Same as Q-DOM-03: confirm the `Suspended` job status | DEFAULTABLE | Yes |
| Q-GAP-04 | `JobPublished` is reused for publish, resume, renew, reinstate and import | DEFAULTABLE | Keep one event; consumers upsert idempotently |
| Q-GAP-05 | Notification needs contact data but events carry IDs only | DEFAULTABLE | Sync lookup from BC-15 to IAM (`ContactLookup` port) |
| Q-GAP-06 | Same as Q-DOM-04: notification channel per event | BLOCKING (BC-15 channel slices) | – |
| Q-GAP-07 | Same as Q-DOM-02: partner delivery channel | DEFAULTABLE | File/CSV import |
| Q-GAP-08 | Behavior consent has no owner field or event | DEFAULTABLE | Consent setting on `JobSeeker` + `BehaviorConsentChanged` event |
| Q-GAP-09 | Which IAM users act for which employer? | BLOCKING (ownership checks in BC-05/07/11) | `EmployerMembership` in BC-05 (userId → employerId, role) |

---

## F. Answers log

**Answer (2026-11-28, user)**, given at the start of Phase 0. Asked by the orchestrator.

| ID | Answer | Recorded in |
|---|---|---|
| Q-STACK-01 | **Java 21 LTS** | `state.json` → `stack` |
| Q-STACK-02 | **Spring Boot 3.x latest** | `state.json` → `stack` |
| Q-STACK-03 | **Gradle (Kotlin DSL)**. *Not* the suggested Maven. Each layer folder becomes a Gradle subproject. | `state.json` → `stack` |
| Q-STACK-04 | **PostgreSQL, one schema per module**, no cross-schema FKs | `state.json` → `stack` |
| Q-STACK-05 | **In-process outbox relay** (transactional outbox + inbox); Kafka/RabbitMQ later behind the same port | `state.json` → `stack` |
| Q-STACK-06…11 | Defaults accepted: ArchUnit, PIT, JaCoCo ≥ 85%, Testcontainers PostgreSQL, OpenSearch, `org.jobsite` | `state.json` → `stack` |
| Q-INPUT-01 | **Agents derive the packages (Phase 0b), the human approves at G0** | `BUILD_ORCHESTRATOR.md` §5 Phase 0b |
| Q-INPUT-02 | **15 modules confirmed**, numbering as in `state.json` | `state.json` → `modules` |
| Q-INPUT-03, 05 | Defaults accepted | `Vault/README.md` |
| Q-SCOPE-01 | **Yes, Application Tracking (BC-13) is in Phase 1** | `state.json` BC-13 → `TODO`; srs-doc Tactical Design §14, Event Map, US-82–84 |
| Q-DOM-02, 03, 05–10 | Defaults accepted (CSV import; `Suspended` status = yes; no verification needed to publish; shortlist summaries only; ESCO/ISCO-08 seed; gender justification reviewed by moderation; consent opt-in; confidence threshold 70) | srs-doc US-41, US-57, US-27, glossary CSV |
| Q-GAP-01 | **IAM publishes `UserAccountActivated`**; JSP and EMP subscribe | srs-doc Event Map #45, Tactical Design §6, §7, §15 |
| Q-GAP-02 | **One `SeekerDataPurged` event with a `context` field** (CVA, MR, JD, ACT, APP, IAM, DLS) | srs-doc Event Map #46, Tactical Design §16.1 |
| Q-GAP-03, 07 | Same as Q-DOM-03 / Q-DOM-02: defaults accepted | — |
| Q-GAP-04 | Default accepted: keep one `JobPublished`, consumers upsert idempotently | — |
| Q-GAP-05 | Default accepted: Notification looks up contact data synchronously from IAM (`ContactLookup` port) | to be added in BC-15 package |
| Q-GAP-08 | Default accepted: consent on `JobSeeker` + **`BehaviorConsentChanged`** event | srs-doc Event Map #47, Tactical Design §6, §12 |
| Q-GAP-09 | **`EmployerMembership` in BC-05** (userAccountId → employerId, role OWNER/RECRUITER), exposed via `EmployerMembershipReader` | srs-doc Tactical Design §7.1 |

### Still open after 2026-11-28

| ID | Type | Needed by |
|---|---|---|
| Q-PROC-01 | BLOCKING | Gate G2, before contracts are locked (event versioning policy) |
| Q-DOM-04 / Q-GAP-06 | BLOCKING | BC-15 channel slices (wave 7): which events notify by SMS vs email vs in-app |
| Q-PROC-02 | DEFAULTABLE | Phase 2b (saga catalog) |

---

## G. Phase 0b cross-read (architect, 2026-11-28)

Source: `build/reviews/P0b.cross-read.arch.md` (findings XR-01…XR-50). This section consolidates all 206 Appendix A question IDs from the 16 drafts (FND + BC-01…BC-15). Every source ID appears once below, in G.1–G.5, or under "already open in §F". Sections A–F are unchanged. Q-PROC-01 (= FND-Q01) and Q-DOM-04 (= FND-Q15 = BC15-Q00) stay open as listed in §F and are not re-asked here.

### G.1 BLOCKING event gaps: proposed resolutions (decide at G0)

Numbering continues the Event Map. All payloads carry IDs plus minimum fields and use kernel typed IDs. `aggregateId()` = the first ID unless stated otherwise.

| ID | Gap | Type | Proposed resolution (event, publisher, payload, consumers) | Source IDs merged |
|---|---|---|---|---|
| G-EV-01 | Seeker reactivation has no event | BLOCKING (reactivation slices BC-04/11/12) | **`JobSeekerReactivated` #48**. Publisher BC-04 (`JobSeeker`) on `ReactivateJobSeeker` (self or admin). Payload `JobSeekerId jobSeekerId, boolean byAdmin, Instant reactivatedAt`. Consumers: MR → `active=true` + seeker recalculation; JD → resume saved-search alerts; NTF → `SEEKER_REACTIVATED`; ACT → log. Self-deactivated seekers can still log in (BC01-Q07); admin reactivation re-enables IAM via BO. | BC04-Q03, BC11-Q06 |
| G-EV-02 | Officer rejection has no event (US-31 AC3) | BLOCKING (reject-notification slice) | **`EmployerVerificationRejected` #49**. Publisher BC-05 (`VerificationRequest`, aggregateId = employerId). Payload `EmployerId employerId, String reason, Instant rejectedAt`. Consumer: NTF → `EMPLOYER_VERIFICATION_REJECTED` with the reason. Employer `verificationStatus` returns to `UNVERIFIED`. BO already removes the queue entry on its own accepted command. | BC05-Q02, BC14-Q13 |
| G-EV-03 | Verification revocation has no event (US-32 AC3) | BLOCKING (revoke slice) | **`EmployerVerificationRevoked` #50**. Publisher BC-05 (`Employer`). Payload `EmployerId employerId, String reason, Instant revokedAt`. Consumers: JD → badge off on all listings; NTF → `EMPLOYER_VERIFICATION_REVOKED`. BC-14 adds a `RevokeEmployerVerification` command (VERIFICATION_OFFICER, ADMIN). The alternative of reusing #21c is rejected. | BC05-Q03, BC12-Q03 |
| G-EV-04 | Reinstating an employer has no event | BLOCKING (reinstate slice) | **`EmployerReactivated` #51**. Publisher BC-05 (`Employer`) on `ReinstateEmployer`. Payload `EmployerId employerId, Instant reactivatedAt`. Consumers: MR → `employerActive=true` for the employer's jobs; NTF → `EMPLOYER_REACTIVATED`. JP does not auto-resume postings: they return via #22 when the employer resumes them. BO re-enables member logins synchronously. | BC05-Q04 |
| G-EV-05 | Employer candidate searches are not recorded (US-47 AC4, FR-117) | BLOCKING (AC-BC11-31) | **`CandidateSearchPerformed` #52**. Publisher BC-11 (`CandidateSearch`, aggregateId = employerId). Payload `EmployerId employerId, UserAccountId searchedBy, JobPostingId jobPostingId /*nullable*/, List<String> skillCodes, int resultCount`. Consumer: ACT → `CANDIDATE_SEARCHED` employer activity. No behavior signal and no seeker data, so it is outside the purge scope. Employer profile views (US-80 AC1) are not in Phase 1. | BC11-Q08, BC10-Q03 |
| G-EV-06 | No account-deletion-completed signal; NTF confirmation races IAM's contact purge | BLOCKING (AccountDeletion completion + confirmation) | **`AccountDeletionCompleted` #53**. Publisher BC-04 (`JobSeeker`) when the process manager reaches `COMPLETED`, before `MarkJobSeekerDeleted`. Payload `JobSeekerId jobSeekerId, Instant requestedAt, Instant completedAt`. Consumer: NTF sends the final confirmation to a contact snapshot and then erases the snapshot. Race fix: on #8, NTF looks up the contact via `ContactLookup`, stores it in `pending_deletion_confirmation` and sends "request received" (deduped per `jobSeekerId`, so STALLED re-publishes do not resend). IAM's #8 handler disables login at once but erases contact data and acks #46 only after `identity-access.deletion-contact-grace-minutes` (default 60). NTF purges its own data without an ack (the 7-context list from §F stays). | BC04-Q04, FND-Q09, BC15-Q06 |
| G-EV-07 | FR-119 live login dashboard (US-61) has no login/session events | BLOCKING (US-61 only; nothing planned) | **No new event.** US-61 stays out of Phase 1 until MoL confirms. If confirmed: BC-01 exposes `SessionReader { activeSessions(int limit); recentLogins(Instant since, int limit); }`, read synchronously by BC-14. No ACT involvement. | BC10-Q07, BC14-Q10 |

### G.2 Cross-module questions (consolidated)

All DEFAULTABLE. The default applies unless the human overrides it at the named gate.

| ID | Question | Type / gate | Proposed default | Source IDs merged |
|---|---|---|---|---|
| G-XQ-01 | Where and how is `SeekerDataPurged` (#46) defined? Today there are 4 copies in 3 shapes. | DEFAULTABLE (G0) | Defined once in BC-04 `contracts.events`: `SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)`, `enum PurgeContext {CVA, MR, JD, ACT, APP, IAM, DLS}`, aggregateType `JobSeeker`. The 7 publishers keep no copies. (XR-01) | FND-Q04 |
| G-XQ-02 | May `contracts.api` return `Result`/`Error` (in `buildingblocks.domain`, forbidden by R3)? | DEFAULTABLE (G0) | Yes. Amend R3 to allow exactly `buildingblocks.domain.{Result, Error, ErrorKind}` alongside `buildingblocks.contracts` / `sharedkernel`. BC-11 drops `PolicyChangeOutcome`. (XR-02) | FND-Q02, BC11-Q18 |
| G-XQ-03 | `UserAccountId` in the kernel, and BC-01 duplicating kernel `Role`/`CurrentUser`? | DEFAULTABLE (G0) | `UserAccountId` lives in `sharedkernel`. BC-01 removes its own `UserAccountId`, `Role`, `CurrentUser` and `AuthenticatedUser`. All modules use kernel `CurrentUser.actor()`. (XR-03) | FND-Q03, BC04-Q14, BC05-Q13 |
| G-XQ-04 | Where does the Schema.org Published Language live without a contracts→contracts dependency? | DEFAULTABLE (G0) | `CanonicalJobPosting` and `CanonicalLocation` go in `buildingblocks.sharedkernel.schemaorg`. Compliance stays in the BC-07 domain, exposed as `JobPostingSchemaCompliance` in `contracts.api`. BC-08 calls it via port + adapter. BC-07 `contracts.schema` is dropped. (XR-04) | FND-Q05, BC07-Q01 |
| G-XQ-05 | `ResumeParsed` (#10) carries CV text including PERSONAL/CONTACT sections; outbox/inbox rows are kept permanently. | DEFAULTABLE (G0) | #10 carries IDs and counts only. BC-09 exposes `ParsedResumeReader.findExtractedFields(parsedResumeId)`, which BC-04 calls. #5 stays IDs-only, and BC-09 reads corrected values via the new BC-04 `findParseDecisions`. Alternative: keep raw values, exclude PERSONAL/CONTACT, and scrub outbox/inbox payloads on purge. (XR-05) | BC04-Q01, BC09-Q01, BC09-Q02 |
| G-XQ-06 | Events carry IDs only, so consumers read details synchronously. Accept read-through calls and add them to Event Map §6? | DEFAULTABLE (G0) | Yes. JD→JP, JD→EMP, JD→CVA, MR→CVA `MatchingProfileReader`, CVA→JSP/JP, APP→JSP/JP/EMP/DLS, NTF→IAM/EMP/JP/APP, PI→JP, *→TAX. Calls run outside scoring loops. (review §2.3) | BC07-Q02, BC12-Q01, BC09-Q03, BC11-Q01 |
| G-XQ-07 | Event Map subscriber/trigger corrections. | DEFAULTABLE (G0) | MR subscribes to #22. IAM and CVA subscribe to #39. In #37's triggers, "#38" becomes "#40", and #41/#42 are added. JD reaction to #7 = no-op, to #9 = suspend alerts. (review §1.3) | BC10-Q02, BC11-Q19, BC12-Q07 |
| G-XQ-08 | Payload fields beyond the EM "key payload" column. | DEFAULTABLE (G2) | Accept as **version 1** fields (before lock, so Q-PROC-01 does not apply): #18 weights/reason/rolledBackFromVersion, #33 delivery, #35 sourceName, #37 occurredAt, #38 auditEntryId/outcome, #40 employerId, #41 jobSeekerId/jobPostingId/employerId. Drop the #19 `ownerUserAccountId` proposal. (XR-32) | BC08-Q01, BC11-Q17, BC12-Q12, BC14-Q02 |
| G-XQ-09 | How does NTF find recipients and display data? | DEFAULTABLE (G2) | BC-05 `EmployerMembershipReader.memberUserAccountIds(EmployerId)`, used by NTF and BO (all active members get the message). The #26/#28 job owner comes via `JobPostingReader`. #24 is not notified in Phase 1. Templates use the job title and neutral salutations (no personal names until BC-01 adds a display name). (XR-14, XR-35) | BC05-Q10, BC07-Q10, BC13-Q03, BC14-Q03, BC15-Q02, BC15-Q03, BC15-Q04 |
| G-XQ-10 | New additive provider APIs that consumers need. | DEFAULTABLE (G0) | Accept: BC-03 `publicUrl` (logo/image), BC-04 `findParseDecisions` + `currentResumeDocumentId`, BC-05 `EmployerAdminReader.search` + `EmployerVerificationReader.documentUrl`, BC-06 `featuredJobPostingIds` + `findArticleUrl`, BC-07 `JobPostingAdminReader` (list, statusHistory, countPublished). Report types that still lack a source return 503 `BACK_OFFICE_REPORT_NOT_AVAILABLE`. (review §2.2) | BC08-Q07, BC12-Q05, BC12-Q09, BC13-Q01, BC14-Q04, BC14-Q07, BC14-Q09 |
| G-XQ-11 | Who disables IAM login on ban/deactivation? | DEFAULTABLE (G0) | BC-14 calls `IdentityProvider.disableUserAccount` / `enableUserAccount` (per member for employers) after the owner accepts. A seeker's own deactivation does not disable login. Ban = `Deactivate(byAdmin=true)` + IAM disable. | BC01-Q07, BC04-Q13 |
| G-XQ-12 | Identity equalities. | DEFAULTABLE (G0) | IAM generates `UserAccountId`. `JobSeekerId.value` = `UserAccountId.value`. `AdminId.value` = `UserAccountId.value`. `EmployerId` is separate (linked by membership). | BC01-Q10, BC14-Q08 |
| G-XQ-13 | How are STAFF, recruiter and partner accounts created? | DEFAULTABLE (G0) | STAFF are created by ADMIN (`POST /staff-accounts`, MFA at first login, one seeded bootstrap ADMIN). Recruiters: the OWNER adds an existing IAM user, and BC-05 calls the new `grantEmployerRole`; the invitation flow is deferred. PARTNER: the role exists, but no Phase 1 endpoint requires it; the registering user holds the `PARTNER` role, one user per partner. | BC01-Q09, BC05-Q11, BC08-Q02, FND-Q14 |
| G-XQ-14 | MFA method, roles, and the stub in Phase 1. | DEFAULTABLE (G0) | TOTP. Mandatory for ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR and MATCHING_POLICY_OWNER. The stub header `mfa=true` is accepted until Keycloak. Keep the NFR-22 citation. | FND-Q12, FND-Q17, BC01-Q06 |
| G-XQ-15 | System-setting keys and who consumes #39. | DEFAULTABLE (G0) | Keys start with the module folder (`identity-access.*`; BC-01 renames `iam.*`). BC-14 seeds every key. IAM and CVA consume #39. BC-10 and BC-15 use application properties in Phase 1 (#39 later). (XR-26) | BC01-Q03, BC14-Q06, BC10-Q01, BC15-Q10 |
| G-XQ-16 | Retention periods. | DEFAULTABLE (G0) | Keep business events permanently. Activity events and records: 365 days (`jobsite.retention.activity-days`). Store search keywords normalized (≤ 100 chars). IAM access log: keep opaque rows after purge for `identity-access.access-log-retention-days=365`. | FND-Q06, BC10-Q06, BC01-Q08 |
| G-XQ-17 | Seeker purge: delete or anonymise business records? | DEFAULTABLE (G0; legal check advised) | Delete non-business records. Anonymise business records (applications, activity of business type): remove seeker IDs and snapshots, keep type/status/time for Phase 2 statistics. Purged applications are hidden from employers. | BC10-Q09, BC13-Q02 (purge part) |
| G-XQ-18 | AccountDeletion ack timeout and STALLED behaviour. | DEFAULTABLE (Phase 2b) | 72 h timeout; reconciler every 15 min; STALLED → alert + metric + re-publish #8 every 24 h. Subscribers purge and ack idempotently. NTF dedupes the confirmation per seeker (XR-36). | BC04-Q02 |
| G-XQ-19 | Several aggregates of one module in one transaction (exception to TD §2 rule 2)? | DEFAULTABLE (G0) | Allowed only when no invariant spans them and the package names the exception: taxonomy release publish, CVA purge, MR recalculation chunks (≤ 200) and purge. Recorded in Foundations §6.2. | BC02-Q01, BC09-Q11, BC11-Q12 |
| G-XQ-20 | Transaction boundary when BO (or any handler) calls another module's command API. | DEFAULTABLE (G1) | New kernel rule K-47: a nested cross-module `send` runs in a new transaction (REQUIRES_NEW); a nested `ask` joins read-only. BO audits after the owner returns; a crash in between loses one audit entry (logged). | BC14-Q01 |
| G-XQ-21 | Upload limits (BC-03 and BC-05 conflict). | DEFAULTABLE (G0) | Single source BC-03 `uploadPolicy`: CV 5 MB PDF/DOCX/TXT; supplementary 5 MB PDF/JPEG/PNG; company documents 5 MB PDF/JPEG/PNG; logo 2 MB PNG/JPEG; images 2 MB PNG/JPEG, max 10. | BC03-Q01, BC04-Q06, BC05-Q09 |
| G-XQ-22 | Phase 1 generic adapters: translation stub, and CMS build vs buy (Foundations §7.3 says content is stored in the `content` schema). | DEFAULTABLE (G0) | Translator stub returns the source text (Foundations). Content: an external headless CMS (Strapi/Directus) does the authoring, and BC-06 reads only through `ContentReader`. Foundations §7.3 is updated accordingly. | BC03-Q02, BC06-Q01 |
| G-XQ-23 | Taxonomy code format. | DEFAULTABLE (G0) | Foundations K-11: trimmed, ≤ 64 chars, `^[A-Za-z0-9][A-Za-z0-9._:/-]*$` (allows `/` for ESCO). BC-02 may tighten. | FND-Q07, BC02-Q06 |
| G-XQ-24 | `Location` reference data (governorate/locality, West Bank/Gaza split). | DEFAULTABLE (G0) | Phase 1 seeds a `GOVERNORATE` list (with region WEST_BANK/GAZA as an item attribute). Locality is optional, validated against a flat `LOCALITY` list if present, and never defaulted. The parent check is deferred. | BC02-Q07 |
| G-XQ-25 | Palestinian mobile format. | DEFAULTABLE (G0) | E.164 `^\+97[02]5[69]\d{7}$`, validated in BC-01 (owner of contact data). BC-04/05 pass it through. | BC04-Q10 |
| G-XQ-26 | Default profile visibility at registration (MR must know it). | DEFAULTABLE (G0) | `PUBLIC`. MR config `jobsite.matching.default-visibility` has the same value. | BC04-Q12, BC11-Q05 |
| G-XQ-27 | Build a matching profile for seekers not yet eligible (Level 2 + ACTIVE)? | DEFAULTABLE (G0) | Publish #12 only when `eligibleForMatching`. The first #4 after Level 2 triggers the first build. | BC09-Q04 |
| G-XQ-28 | Seeker languages and job training programs have no source. | DEFAULTABLE (G0) | Both stay empty in Phase 1. MR treats TRAINING as not applicable. | BC04-Q08, BC09-Q07 |
| G-XQ-29 | Unknown seeker data (e.g. no experience). | DEFAULTABLE (G0) | Unknown (null), never 0. Neutral for scoring. Does not satisfy a set minimum. | BC09-Q15, BC11-Q15 |
| G-XQ-30 | Preference changes (#6) do not refresh the CVA profile. | DEFAULTABLE (G0) | MR overlays the latest #6 values and recalculates. Alternative: BC-04 also publishes #4 `["PREFERENCES"]`. | BC11-Q20 |
| G-XQ-31 | Search ranking, match % and sync budgets. | DEFAULTABLE (G1) | `matchPercentages` includes below-threshold scores (display only). Logged-in seekers: top 200 hits by relevance, re-ordered by match %. Term weights EXACT 1.0, SYNONYM/TRANSLATION 0.7. Timeouts: BC-11 800 ms, BC-09 500 ms, with graceful degradation. | BC09-Q13, BC11-Q11, BC12-Q06, BC12-Q13 |
| G-XQ-32 | Actor identity in activity events (guest session, searcher type, consent). | DEFAULTABLE (G0) | Add `ActorType.SYSTEM` in ACT. `searcherId`/`viewerId` are treated as SEEKER. The front-end sends `X-Guest-Session-Id` (random UUID). JD always emits; BC-10 applies consent when deriving signals. | BC10-Q04, BC12-Q14, BC12-Q15 |
| G-XQ-33 | What personal data do employers see for candidates and applicants (name, contact, photo)? | DEFAULTABLE (G0; MoL/PEF confirm) | BC-04 adds an employer-facing profile read (PUBLIC + ACTIVE seekers only, `fieldVisibility` applied). Applications: confirmed profile + CV link only. Contact disclosure is decided with MoL/PEF. | BC11-Q09, BC13-Q09 |
| G-XQ-34 | Employer role matrix. | DEFAULTABLE (G0) | OWNER: company profile, media, documents, members. RECRUITER: reads the company profile. Both have full posting rights for their employer. | BC05-Q08, BC07-Q11 |
| G-XQ-35 | Who composes the employer dashboard (US-35) metrics? | DEFAULTABLE (G0) | The front-end composes BC-05 header + BC-07 list + BC-11 matched/shortlisted counts + BC-10 view/save counts (read APIs). | BC05-Q12, BC07-Q15, BC11-Q21 |
| G-XQ-36 | Front-end-only ACs have no module. | DEFAULTABLE (G0) | Backend supplies supporting APIs. UI behaviour is traced as "gap: front-end" until a front-end workstream exists. | BC01-Q11, BC06-Q05 |
| G-XQ-37 | Events listed in the Bounded-Contexts CSV but not in the Event Map (`UserAuthenticated`, `PasswordReset`, `SkillAdded`, `ArticlePublished`, `JobPosted`, `DataMappingConfigured`, …). | DEFAULTABLE (G0) | The Event Map wins; none are implemented. | BC06-Q07, BC07-Q16, BC08-Q09, BC12-Q16 |
| G-XQ-38 | Required Schema.org fields and the `ContractType` → `employmentType` mapping. | DEFAULTABLE (G0) | title, description, datePosted, validThrough, employmentType, jobLocation or `TELECOMMUTE`, hiringOrganization.name (employer: from BC-05 at render time; partner: mapped field, else sourceName). Partners also need URL and IDENTIFIER. Mapping FULL_TIME→FULL_TIME, PART_TIME→PART_TIME, TRAINING→INTERN, PROJECT_BASED→CONTRACTOR. | BC07-Q03, BC08-Q13 |
| G-XQ-39 | Partner postings: optional structured fields; may CVA fill empty fields from the description? | DEFAULTABLE (G0) | Optional for partner source; codes must be active if present. CVA may fill only **empty** fields (occupation, experienceRange) when the text explicitly states the value, and records them in `inferredFields`. | BC07-Q05, BC09-Q06 |
| G-XQ-40 | Partner re-import of a known ref; suspended partner. | DEFAULTABLE (G0) | JP decides new vs update; PI keeps a hash only to skip unchanged rows. EXPIRED + future validThrough → renew (#22). PAUSED/SUSPENDED → update fields, no event. ARCHIVED → reject. A suspended partner's existing postings are untouched; new imports are refused. | BC07-Q09, BC08-Q04, BC08-Q11 |
| G-XQ-41 | Import failures in JP are invisible to the PI import report. | DEFAULTABLE (G0) | PI reports its own row errors (`import_run`, async, 202). JP failures → inbox REJECTED + ops dashboard. No feedback event in Phase 1. | BC07-Q13, BC08-Q05 |
| G-XQ-42 | Admin "remove" posting, and applications of removed jobs. | DEFAULTABLE (G0) | BO sends suspend and then remove (two audited calls). #28 closes open applications, so APP does not subscribe to #27. (XR-27) | BC07-Q12, BC13-Q06 |
| G-XQ-43 | Who sends activation, reset and verification codes? | DEFAULTABLE (G0) | IAM, through its own `IdentityMessageSender` (codes never travel in events). BC-15 may still send a welcome e-mail on #1/#19. | BC01-Q01 |
| G-XQ-44 | Typed IDs and field names in event payloads (`userId` vs `userAccountId`). | DEFAULTABLE (G0) | All publishers use kernel typed IDs (wire unchanged). #43 and #45 both use `userAccountId`, and the EM text is updated. (XR-23, XR-49) | BC01-Q12 |

### G.3 Module-local questions that need domain or legal input

| ID | Question | Type | Proposed default | Source |
|---|---|---|---|---|
| G-HQ-01 | US-60 AC1 asks for custom roles and a permission catalog. | DEFAULTABLE (G0) | Fixed 9 roles in Phase 1; ADMIN assigns/revokes. Custom roles deferred (gap). | BC01-Q05 |
| G-HQ-02 | Data export scope and format (NFR-37). | DEFAULTABLE (G0) | JSP-owned data only, JSON, available until `DELETED`. | BC04-Q05 |
| G-HQ-03 | Phase 1 scoring rules, unknown/N-A handling, `OverallFit` bands. | DEFAULTABLE (G1; MPO may tune) | As in BC-11 §7.1. | BC11-Q02 |
| G-HQ-04 | Seed matching policy v1. | DEFAULTABLE (G0) | SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05; threshold 60; shortlist size 100. | BC11-Q03 |
| G-HQ-05 | A "legally valid" gender requirement cannot filter, because MR has no gender (D4). | DEFAULTABLE (G0; legal reading to confirm) | Carried and displayed, never filters or scores. | BC11-Q07 |
| G-HQ-06 | FR-38 "add and manage core entities" via admin. | DEFAULTABLE (G0) | "Manage" = the routed BO commands; admin create/edit deferred (gap). | BC14-Q05 |

### G.4 Module-local defaults: accept en bloc at G0

The defaults are as written in each package's Appendix A. No cross-module conflict was found.

| Package | IDs |
|---|---|
| 00-Shared-Foundations | FND-Q08, Q10, Q11, Q13, Q16, Q18, Q19, Q20 |
| BC-01 | BC01-Q02, Q04 |
| BC-02 | BC02-Q02, Q03, Q04, Q05, Q08 |
| BC-03 | BC03-Q03, Q04, Q05, Q06 |
| BC-04 | BC04-Q09, Q11 |
| BC-05 | BC05-Q01, Q05, Q06, Q07 |
| BC-06 | BC06-Q02, Q03, Q04, Q06 |
| BC-07 | BC07-Q04, Q06, Q07, Q08, Q14, Q17 |
| BC-08 | BC08-Q03, Q06, Q08, Q10, Q12 |
| BC-09 | BC09-Q05, Q12, Q14 |
| BC-10 | BC10-Q05, Q08 |
| BC-11 | BC11-Q04, Q10, Q13, Q14, Q16 |
| BC-12 | BC12-Q04, Q08, Q10, Q11 |
| BC-13 | BC13-Q04, Q05, Q07, Q08, Q10 (and the CV-link part of Q02) |
| BC-14 | BC14-Q12 |
| BC-15 | BC15-Q01, Q05 (finalised with Q-DOM-04), Q07, Q08, Q09, Q11 |

### G.5 Closed by the cross-read (no human decision needed)

| ID | Closed how |
|---|---|
| BC04-Q07 | BC-01 is the provider; BC-04/05 adapters map to `createUserAccount`, plus the new `deleteUnactivatedAccount` / `grantEmployerRole` (XR-13). |
| BC09-Q08 | BC-02 `TaxonomyReader` names are authoritative; consumers map in adapters (XR-47). |
| BC09-Q09 | BC-02 owns the #36 shape (XR-24). |
| BC09-Q10 | Key `cv-job-analysis.low-confidence-threshold` is already identical in BC-09 and BC-14. |
| BC12-Q02 | BC-05 already exposes `EmployerPublicProfileReader` (superset of the fields). |
| BC14-Q11 | The BC-11 package now exists; the port aligns to `MatchingPolicyAdminApi` (XR-20). |

### G.6 Counts

- Consolidated questions: **7 BLOCKING** (G-EV-01…07) and **50 DEFAULTABLE** (G-XQ-01…44, G-HQ-01…06).
- Plus 66 module-local defaults (G.4) and 6 closed IDs (G.5).
- Q-PROC-01 and Q-DOM-04 remain open per §F.

---

## H. Gate G0 answers (2026-11-30)

**Answer (2026-11-30, user)**, asked by the orchestrator after the Phase 0b cross-read.

| ID | Answer | Recorded in |
|---|---|---|
| G-EV-01…06 | **Accepted all 6 new events**: #48 `JobSeekerReactivated`, #49 `EmployerVerificationRejected`, #50 `EmployerVerificationRevoked`, #51 `EmployerReactivated`, #52 `CandidateSearchPerformed`, #53 `AccountDeletionCompleted` (+ IAM contact grace period, default 60 min) | srs-doc Event Map §2, §3; Vault re-synced |
| G-EV-07 | **US-61 / FR-119 out of Phase 1** until MoL confirms (SessionReader later, no event) | srs-doc US-61 = Deferred |
| G-XQ-01…44, G-HQ-01…06, §G.4 | **All defaults accepted.** Flagged for MoL/PEF confirmation (non-blocking): G-XQ-17 (anonymise vs delete on purge), G-XQ-33 (personal data shown to employers), G-HQ-05 (gender requirement displayed, never filters) | this section |
| Q-PROC-01 (= FND-Q01) | **Additive-only.** Fields may only be added; a breaking change gets a new event type | srs-doc Event Map §7 rule 4 |
| Q-DOM-04 (= FND-Q15, BC15-Q00, Q-GAP-06) | **SMS only for essentials** (activation/OTP, password reset, employer registration — sent by IAM — and account locked). **Email + in-app** for verification results, matches/shortlists, saved-search alerts, job expiry/suspension, application status, deletion confirmation. **Weekly digest:** email + in-app. Users may turn off non-essential email/in-app per type. | srs-doc Event Map §8 item 4 |
| Event Map edits | Cross-read §1.3 items 1–6 and §2.3 sync calls applied by the orchestrator | srs-doc Event Map |

**No BLOCKING questions remain open.** Next: package revision (all 16) per `build/reviews/P0b.cross-read.arch.md` "Package revision list" + §G + §H, then final human approval at G0.

---

## I. Gate G0 final approval (2026-11-30)

**Answer (2026-11-30, user)**, asked by the orchestrator after the batch-4 package revisions.

| ID | Answer |
|---|---|
| BC15-Q12 / FND C-5 | **Mandatory (cannot be switched off):** account locked (#43), deletion "request received" + final confirmation (#8, #53), job suspended (#28), verification rejected/revoked (#49, #50). Every other email/in-app type stays optional. |
| BC-01 C-3 | **Recruiters self-register** a basic IAM account (email + mobile OTP). The employer OWNER then adds them by email; BC-05 calls `grantEmployerRole`. No invitation emails in Phase 1. |
| BC-11 C-1 | **Accepted:** weekly recommendation issue (≤ 10 aggregates) and apply/dismiss on one seeker–job pair become a named Foundations §6.2 multi-aggregate exception. |
| BC-09 C-2 | **Accepted:** CVA subscribes to #48 `JobSeekerReactivated` and rebuilds the Seeker Matching Profile (Event Map updated). |
| BC-01 C-1 | **Accepted:** shared kernel gets a request-filter hook for role refresh and the idle-session check (US-60 AC3, US-64 AC1). |
| Other Appendix C notes (all packages) | **Resolve in Phase 2** contract cross-check. Collected in `build/design/Phase2_Checklist.md`. No extra revision round. |
| **G0** | **Approved.** The 16 revised packages are copied to `Vault/Handover_Packages/` (read-only). **Phase 1 starts.** |

## J. Phase 1 step 1.2 architect questions (2026-11-30)

Source: `build/reviews/P1.arch-rules.md` "Questions for the orchestrator".

| ID | Decision | By |
|---|---|---|
| P1-ARCH-Q1 | Other modules' `contracts.api` only in `infrastructure.adapter` (stricter default) | default |
| P1-ARCH-Q2 | R13: allow the `domain.model` ↔ `domain.event` cycle inside a module; all other sub-package cycles stay banned; no module-level cycle rule | human |
| P1-ARCH-Q3 | Event record name = `@IntegrationEventType.name` | default |
| P1-ARCH-Q4 | Every `@RestController` has a class-level `@RequestMapping` | default |
| P1-ARCH-Q5 | Native SQL strings in Java: review only | default |
| P1-ARCH-Q6 | R24 runtime FK check lives in `tests/kernel` integrationTest, written by test-designer in step 1.3, locked with KERNEL | human |
| P1-ARCH-Q7 | Fixed-class rule (§3.1): not now; revisit in Phase 2 | default |
| P1-ARCH-Q8 | Exempt `org.jobsite.buildingblocks.testing..` from R6 and R11 (test-only classpath, never in production jar); all other packages stay strict | human |
| P1-ARCH-Q9 | Lock `tests/architecture` in `build/locks/tests.lock`; changes need human approval | human |

## K. Phase 1 step 1.3 kernel test review decisions (2026-12-01)

Source: `build/reviews/P1.kernel.tests.md` (test-auditor, CHANGES_REQUIRED).

| ID | Decision | By |
|---|---|---|
| P1-KRN-S7 (A15, A16) | The REST API is stateless: Bearer JWT (Keycloak) or the local header stub, no cookie session. CSRF is disabled in both security modes. The admin replay endpoint allows ADMIN. | human |
| P1-KRN-S8 (A9) | `PostgresTestContainer` (building-blocks-testing) holds a static `@Container @ServiceConnection PostgreSQLContainer<?>` field, so it can be used with `@ImportTestcontainers(PostgresTestContainer.class)`. It is a builder contract. | orchestrator default |
| P1-KRN-A24 | `ResultResponses` is a static helper (`ok(Result, Function)`), message key = error code. It is a builder contract. | orchestrator default |
| Others A1–A27 marked OK by the auditor | Accepted as written in `build/trace/KERNEL.md`. | orchestrator default |
| P1-KRN-C4 | After-commit wake-up only signals the outbox relay; delivery runs on the relay thread, never synchronously in `afterCommit`. | orchestrator default |
| P1-KRN-C6 | `InMemoryBus` discard-on-failure, `EnvelopeFactory` signature, `TestActors.employerOwner(...)` args: no locked kernel test. The builder designs them (following §5.9) and covers them with its own unit tests in building-blocks. | orchestrator default |

## L. Phase 1 step 1.5 review decisions (2026-12-01)

Sources: `build/reviews/P1.building-blocks.code.md`, `build/reviews/P1.building-blocks.arch.md` (both CHANGES_REQUIRED).

| ID | Decision | By |
|---|---|---|
| P1-REV-SEC | The header stub may run only when **every** active profile is in {local, docker, it} and the mode is set explicitly. The default security mode is `oidc` in code and in the base application.yml. Startup fails otherwise. | orchestrator (fix of code B1) |
| P1-REV-POOL | Connection budget: no unit of work may hold a connection while it waits for a second one where avoidable (relay releases its batch connection or delivers outside it). The Hikari pool is sized explicitly from the module count, and poller concurrency is capped. Record the formula in a code comment and in the review reply. | orchestrator (fix of code B2 / arch B1) |
| P1-REV-HOOK | Build the BC-01 C-1 kernel request hook now (accepted at G0): JDK-only SPI `AuthenticatedRequestRefiner` as proposed in arch B2, zero or one bean, runs after authentication and before the admin MFA filter, UNAUTHENTICATED → 401. Covered by builder unit tests. | orchestrator (G0 §I already accepted it) |
| P1-REV-SHOULD | All SHOULD findings of both reviews are fixed in step 1.5 unless the builder shows one conflicts with a locked test. NITs where cheap. | orchestrator default |

## M. Gate G1 (2026-12-01)

| ID | Decision | By |
|---|---|---|
| G1-RET (arch N9) | Inbox retention: PROCESSED rows deleted after 30 days; FAILED/REJECTED rows kept. Value is a system setting (`kernel.inbox-retention-days` = 30). The builder implements it in building-blocks before wave 1. | human |
| G1 | Phase 1 approved. Start Phase 2 (contracts for all 15 modules). Arabic kernel messages need native review and the legal defaults need MoL/PEF confirmation before release. | human |
| G1-RET-impl | Inbox retention is an application property `kernel.inbox-retention-days` (default 30), not a BC-14 system setting: the kernel cannot depend on a module (R12) and BC-14 setting keys are module-prefixed (G-XQ-15). Implemented in de42524. | orchestrator default |

## N. Gate G2 (2026-12-03)

Sources: `build/reviews/contracts.arch.md` (CX-##), `build/design/Saga_Catalog.md` §12 (Q-SAGA-##).

| ID | Decision | By |
|---|---|---|
| CX-04 | BC-02 `ReferenceListKey` gets `LANGUAGE_LEVEL`, ordered `BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE` (order = rank), seeded in BC-02 §11. | human |
| CX-07 | Adding a constant to an enum used in an event payload is **breaking**: it needs a new `<Event>V2`. This clarifies Foundations §6.5 additive-only. | human |
| CX-errata | Mechanical fixes CX-01, 02, 03, 05, 06, 08, 09, 10, 11, 12, 14 approved en bloc. Package texts (BC-01, 04, 05, 07, 08, 09, 10, 12, Foundations §2.3) and the contracts get revised before the contracts freeze. | human |
| Q-SAGA-01 | Account deletion: escalation (ERROR + admin list) 7 days after the request; legal completion deadline 30 days (MoL/PEF to confirm). The 72 h STALLED timeout and 24 h re-publish stay. | human |
| Q-SAGA-02 | The dead-letter tool (inbox list and replay) is enabled in **all** profiles: ADMIN with MFA, management port only (not public), and every replay is logged with the admin ID. | human |
| Q-SAGA-03 | Failed admin follow-up steps (IAM disable/enable after ban, deactivate, reinstate) are retried by BO every 5 min for 24 h, then given up with an ERROR log and an admin list. | human |
| Q-SAGA-04 | APP subscribes to #9/#48. It hides a deactivated seeker's applications from employer views and blocks status changes, and shows them again on #48 (Event Map subscriber change only). | human |
| Q-SAGA-05 | Manual employer verification has no automatic decision. WARN and a metric when the oldest open case is older than 5 working days. | human (default) |
| Q-SAGA-06 | ADMIN may start a partner import with `ignoreUnchangedHash = true` (a BC-08 local command option). | human (default) |
| G2 | Saga Catalog approved (copied to `Vault/Stories/Saga_Catalog.md`). After the errata, contracts are frozen: changes go through questions.md. | human |
| Q-SAGA-02-impl | In production the actuator runs on its own management port (`MANAGEMENT_PORT`, default 8081), and startup fails outside local/docker/it if that port is not separate. Exception: `local` and `docker` serve actuator on the app port, because the locked kernel test and the smoke check use it there. Developer machines only. | orchestrator default |
| G2-errata-docs | Package errata accepted as written, with three deviations from the Saga Catalog: the verification WARN lives in BC-14 `VerificationQueueAgeMonitor`; BC-13 uses one `applicant_visibility` row per seeker; the admin path is `/api/v1/admin/account-deletions`. Packages copied to Vault 2026-12-03. Contracts frozen. | orchestrator default |

## O. Wave 1 planning questions (2026-12-03)

| ID | Decision | By |
|---|---|---|
| Q-BC02-P01…P08 | All DEFAULTABLE; the planner's proposed defaults are accepted as written in `build/plan/BC-02.slices.md` "Questions" (migrations V2–V5; no fixture migration in wave 1; keep package admin paths with MFA by role; label factory maps to `TAXONOMY_LABEL_REQUIRED`; I12/AC-07 asserted via DB columns; concurrent publish → `TAXONOMY_CONCURRENT_PUBLISH`; domain-owned enums mapped in application). | orchestrator default |
| Q-BC03-PL-07 | Foundations §6.2 named exceptions get "BC-03 seeker document purge on #8, bound: all documents of one seeker". | human |
| Q-BC03-PL-03/04 | Follow the package: Tesseract `ara+eng` OCR (`TikaTesseractExtractionEngine`, fallback `tika`) and an S3 adapter (AWS SDK v2, tested on MinIO); the runtime default stays the local file store. Foundations §1.3/§7.3 updated. Platform-engineer adds the deps, the Dockerfile packages and MinIO KMS. | human |
| Q-BC03-PL-01,02,05,06,08 | Planner defaults accepted (see `build/plan/BC-03.slices.md`). | orchestrator default |
| Q-BC01-P01 | Kernel fix: `RequestRefinementFilter` keeps a non-blank module error code of an UNAUTHENTICATED refiner failure (Foundations §9.1 allows a module code for 401); otherwise `COMMON_UNAUTHENTICATED`. | orchestrator default |
| Q-BC01-P02 | Kernel extension: schedulers can run a top-level send under a given `MessageContext` (causationId, correlationId, `Actor.system()`). It serves the BC-01 purge ack and the BC-04 `AccountDeletionReconciler`. IAM adds `purge_correlation_id`. | orchestrator default |
| Q-BC01-P03…P12 | Planner defaults accepted (see `build/plan/BC-01.slices.md`). | orchestrator default |
| P3-HTTP-STATUS | Statuses with no `ErrorKind` (410 `SIGNED_URL_EXPIRED`, 413, 422 in BC-02 §12) are mapped locally in the module's controller/advice for those specific codes, with the problem+json body and `code` kept. No kernel change. | orchestrator default |
| Q-BC02-T01 | The CSV import `rowErrors[]` goes in the import result DTO (a success response with a per-row error list), or in a module-local problem extension for a full reject, not in the kernel `Error`. | orchestrator default |
| Q-BC02-T02 | `TAXONOMY_INVALID_QUERY`: search text blank after trim or longer than 100 chars (Foundations §3.6 limits). Add the test. | orchestrator default |
| P3-ENV-01 | Images and tools: `minio/minio` can't be pulled here, so compose and tests use `cgr.dev/chainguard/minio` (the MinIOContainer is configured with the same image). OCR tests skip by JUnit assumption only when Tesseract ara+eng is missing locally. CI runs them in a container with the packages, so they must not be skipped in CI. | orchestrator default |
| P3-BC03-ENV | Locked `PurgeDeliveryIT` collided on deterministic envelope ids: every `new EnvelopeFactory()` started at the same id. Fixed in the unlocked fixture (the no-arg constructor is randomly seeded per instance), so the test stays locked. | orchestrator default |
| P3-BC02-DEV-1 | `TaxonomyRelease` extends `Entity`, not `AggregateRoot` (seam TS-9 needs `version()` returning `TaxonomyVersion`; the kernel's is final `long`). The architect accepts it: the release is insert-only and raises no events. Kernel and seam are unchanged. | orchestrator (architect review BC-02) |
| P3-BC02-DEV-2 | `ux_ref_item_order` applies to ordered reference lists only (AC-BC02-13 allows equal order in unordered lists). | orchestrator default |
| P3-BC03-S1 | The purge also erases the file names and metadata of the seeker's documents that were soft-deleted earlier. INV-BC03-07 wins over the §14.1 text, as the privacy-safe reading of NFR-33/37. A package erratum is noted for the next Vault sync. | orchestrator default |
| P3-BC03-S4 | Encryption at rest for the filesystem store is an ops/deploy concern (encrypted volume). Phase 5 release checklist. | orchestrator default |
| P3-BC02-B1 | Code review BC-02 B1: keep the DB backstop `ux_ref_item_order`; `JpaReferenceListRepository.save` writes in phases (park changed existing rows on non-colliding orders, flush, write final values, then insert new rows) so a valid release that frees and reuses an order publishes. Integration test required (unlocked, builder-owned). | orchestrator default |
| P3-BC03-B1 | Extraction runs inside the bus transaction (kernel has no out-of-tx command path). Required bound: OCR page cap (property, default 10), explicit Tesseract per-call timeout (30 s), hard wall-clock budget per `extract` (60 s) on a bounded executor; over limit → `EXTRACTION_FAILED`. Moving extraction out of the transaction is a Phase 5 item. | orchestrator default |
| P3-BC03-B2 | Same as P3-BC03-S1 (code review rated it BLOCKING): purge loads all rows of the owner, deletes blobs of undeleted rows, `markPurged` on every row that still has a file name or is undeleted. | orchestrator default |
| P3-BC03-B2-impl | `StoredDocumentRepository.findAllByOwner` is a default method falling back to the undeleted-only query, because the locked in-memory fake cannot change; the JPA adapter overrides it. The locked A12 purge path therefore does not exercise the new branch; builder unit test covers it. Package erratum for the next Vault sync: BC-03 §14.1 step 3 reads "all documents of the owner (blobs of undeleted ones deleted; file names erased on every row)". | orchestrator default |
| P3-BC02-S3 | Invalid `externalRef` (not an absolute http(s) URI or > 512 chars) returns kernel `COMMON_VALIDATION_FAILED`; no new module code. | orchestrator default |
| P3-BC02-S4 | CSV export prefixes cells starting with `= + - @ TAB CR '` with `'`; import strips one leading `'` only when the next character is one of those guarded characters (incl. `'`), so export → re-import round-trips and labels like `'til` stay intact (matches code; clarified after BC-02 mutation tests). | orchestrator default |
| P3-BC02-S1 | DECIDED at G-W1 (human, 2026-12-08): yes, reject. Was: OPEN for the wave-1 gate (human): reject rename / synonym change / reorder of RETIRED items needs a new code `TAXONOMY_ITEM_ALREADY_RETIRED` in package §10/§12 (package change). Not blocking; builder skipped it. | human (pending, wave gate) |
| P3-BC03-MUT-T2 | ExtractText returns `DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE` (kind UNAVAILABLE) when the blob read fails, as Store/Delete/Purge do; package erratum: add it to the §10 ExtractText error list at the next Vault sync. | orchestrator default |
| P3-BC01-LOCK-ARCH | Locked BC-01 tests conflict with arch rules N07, R01, N01. Decision: unlock BC-01 tests for a test-only fix (no behaviour change): `AccessLogFilter` → `identityaccess.domain.model`; the domain `AccessLogRepository.search(filter, page, size)` returns a domain record `identityaccess.domain.model.AccessLogPage(List<AccessLogEntry> items, int page, int size, long totalItems)` (the application maps to the kernel `Page` for the `contracts.api` view); `IdentityPurgeScheduler` → `identityaccess.infrastructure.messaging`. Arch rules unchanged. Then test-auditor re-check, re-lock, builder reverts the `search → Object` stopgap. | human |
| P3-BC02-MUT-D1 | Publish re-check may return `TAXONOMY_PARENT_NOT_FOUND` and `TAXONOMY_REPLACEMENT_INVALID` (both already in package §7); package erratum: add them to the §10 publish row at the next Vault sync. | orchestrator default |
| P3-BC02-MUT-D2 | On a reference-item retire, `replacedBy` is accepted and ignored (reference lists have no replacement link); documented, no new code. Listed for the wave-1 gate in case the human wants it rejected instead. | orchestrator default |
| P3-BC01-LOCK-SQL | Locked `AccessLogIT.seed()` SQL defect (untyped `:end` in `:end - make_interval(..)` resolves as interval − interval). Human approved unlock for a one-line test fix: `CAST(:end AS timestamptz)`; no assertion change; BC-01 re-locked. | human |
| P3-BC01-KC | Coverage gate excludes the opt-in `keycloakTest` suite (Q-BC01-P07). Its 2 failures (TOTP custom attributes vs default Keycloak user profile; token exchange feature not enabled in the test container) are carried to Phase 4 / CI realm setup. Also code review S7(a)/(c) (local-IdP fallback warning, Keycloak profile attributes). | orchestrator default |
| P3-BC01-LOCK-ANALYZE | Locked `AccessLogIT.searchByUserAndRange` asserted an index choice without fresh statistics (planner picked the partition `occurred_at` index). Human approved unlock for one line: `ANALYZE identity_access.access_log_entry` before the EXPLAIN; verified 3/3 in a scratch copy; BC-01 re-locked. | human |
| P3-BC01-B1 | Architect B-1: Foundations §6.2 gets a named multi-aggregate exception "BC-01: one `UserAccount` and its own records (`OtpChallenge`, `UserSession`, `MfaEnrollmentTicket`, `AccessLogEntry`) in one transaction", bound: one user account. No code change; architect writes the erratum, orchestrator copies to Vault. | human |
| P3-BC01-B2 | Architect B-2: builder implements access-log retention per INV-BC01-13 / G-XQ-16: daily scheduled job (infrastructure.messaging) that creates the next partitions ahead and drops monthly partitions wholly older than `identity-access.access-log-retention-days` (default 365, range 30–3650, updatable via #39); DDL failures logged at ERROR, not swallowed; integration test required. | orchestrator default |
| P3-BC01-CR-B1 | OTP attempts: increment and invalidate atomically under concurrency (conditional UPDATE `attempts = attempts + 1 … WHERE consumed_at IS NULL AND NOT invalidated RETURNING`, or row lock); a stale write may never reopen or un-consume a challenge. Concurrency IT required. | orchestrator default |
| P3-BC01-CR-B2 | Login/TOTP failure counting is atomic (no lost increments, no 500 on version clash); concurrency IT: N parallel wrong passwords → lock at threshold. | orchestrator default |
| P3-BC01-CR-B3 | Locked account: `ACCOUNT_LOCKED` whatever the password (password/dummy hash still computed for equal timing). PENDING_ACTIVATION and DISABLED keep password-first (INV-08) but every failure counts toward lockout. | orchestrator default |
| P3-BC01-DEV | Architect S-3, accepted deviations: `OtpPurpose.MFA_LOGIN` (module-local enum value); both BC-01 schedulers (purge, access-log retention) in `infrastructure.messaging` (N01 allowed set); the permission-denial logger and the per-request refiner placed as built; `MfaEnrollmentTicket` is an entity, not an `AggregateRoot` (owned by the account, covered by P3-BC01-B1). Errata for the next Vault sync: Foundations §9.1 and Saga Catalog (AccountDeletion 3g) naming. | orchestrator (architect review BC-01) |
| P3-BC01-CR-R1 | Code re-review R1 (raised to must-fix by orchestrator; security): while `lockedUntil` is in force on a PENDING_ACTIVATION or DISABLED account, answer `INVALID_CREDENTIALS` whatever the password (after the hash), same body as an unknown name (INV-08 holds). | orchestrator default |
| P3-BC01-CR-R2 | Unknown login name writes a LOGIN_FAILED access-log row (user null) in an independent unit, closing the timing residual and INV-15. | orchestrator default |
| P3-BC01-S5 | DECIDED at G-W1 (human): yes; done in the BC-01 follow-up (636f8f6, MfaReEnrollmentIT). Was: OPEN for the wave-1 gate (human): MFA re-enrollment does not require proof with the current TOTP code; adding it changes the API (package §12). | human (G-W1: yes) |
| P3-BC01-S8 | Hikari pool sizing for BC-01's REQUIRES_NEW failure-counting unit (the IT pool of 48 hides it): Phase 4 wave integration, host `application.yml`. | orchestrator default |
| P3-BC01-R5 | Code re-review R5 (Spring persistence exception reaching the caller in a BC-05-facing path) needs a BC-05 contract error code; contracts are frozen. Carried to Phase 4 wave integration (with BC-05 in wave 2). | orchestrator default |
| P3-BC01-MUT-T2b | LogIn and VerifyMfaCode return `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` (kind UNAVAILABLE, HTTP 503) when the IdP is down; an outage never counts toward lockout. Package erratum: add it to the §10 LogIn / VerifyMfaCode error lists at the next Vault sync. | orchestrator default |
| P3-BC01-MUT-READ | Test-designer readings recorded in build/trace/BC-01.md: MFA challenge expiry tested at +1 h (package gives no TTL; the challenge must be expired by then); a valid TOTP after the account locks → `ACCOUNT_LOCKED`. | orchestrator default |
| P4-W1-PORT | Local compose maps PostgreSQL to host port 55432 (`POSTGRES_PORT`) because a native PostgreSQL holds 5432 on this machine; smoke runs as `POSTGRES_PORT=55432 scripts/gate.sh smoke`. App stays on 8080. | orchestrator default |
| P4-W1-DOC-SMOKE | BC-03 has no upload endpoint (package §12: uploads go through the owning module, BC-04). Wave-1 smoke for BC-03 reads the CV upload policy; upload + metadata smoke is added with BC-04 in wave 2. | orchestrator default |

## P. Gate G-W1 (2026-12-08)

| ID | Decision | By |
|---|---|---|
| G-W1 | Wave 1 approved (build/reviews/wave-1.report.md). Wave 2 (BC-04, BC-05, BC-06) starts. | human |
| G-W1-BC02-RETIRED | BC-02: rename / synonym change / reorder of a RETIRED item is rejected with new code `TAXONOMY_ITEM_ALREADY_RETIRED` (package §10/§12 erratum; resolves P3-BC02-S1). | human |
| G-W1-BC02-REPLACEDBY | BC-02: a `replacedBy` on a reference-list item retire is rejected (new error code, package erratum), replacing P3-BC02-MUT-D2's "accepted and ignored". | human |
| G-W1-BC01-REENROLL | BC-01: MFA re-enrollment requires proof with the current TOTP code (admin recovery path unchanged); package §12 erratum (resolves P3-BC01-S5). | human |
| G-W1-BC01-I08-I11 | Unlock locked BC-01 tests I08 (also assert the COMMON_MFA_REQUIRED denial row) and I11 (MFA secret for the Keycloak variant) to strengthen them; test-auditor check, then re-lock. | human |

## Q. Wave 2 planning questions (2026-12-08)

| ID | Decision | By |
|---|---|---|
| Q-BC06-PL-01…18 | All DEFAULTABLE; the planner's proposed defaults in `build/plan/BC-06.slices.md` "Questions" are accepted as written. Notably PL-16: the CMS adapter targets the Strapi v4 REST shape (Foundations §7.3 allows Strapi or Directus; reversible, Phase 1 runs on fixtures); PL-17: OWASP Java HTML Sanitizer, Caffeine, WireMock (test) added to the version catalog. | orchestrator default |
| G-W1-ERRATA | Architect applied G-W1 + queued wave-1 errata to BC-01/02/03 packages (copied to Vault). Accepted extensions: BC-02 retired-item rule also covers attribute changes and the matching CSV row error (`TAXONOMY_ITEM_ALREADY_RETIRED`, 409, INVALID_STATE); replacedBy on reference-item retire → `TAXONOMY_REPLACEMENT_INVALID` (422); BC-01 `EnrollMfaCommand(Actor, currentCode)`, wrong code → 400 MFA_CODE_INVALID and counts toward lockout. No contract change. New package items: BC-02 INV-04, AC-20/21, U21/22, I14; BC-01 INV-22, AC-43/44, A39/A40, I14. Still queued: Foundations §9.1 + Saga Catalog naming (P3-BC01-DEV). | orchestrator (architect) |
| Q-BC04-PL-01…16 | All DEFAULTABLE; the planner's proposed defaults in `build/plan/BC-04.slices.md` "Questions" are accepted as written. Notably PL-03 (#36 flagging via task table + worker, one seeker per transaction), PL-04 (`account_deletion` stores the original #8 eventId and correlationId for re-publish), PL-07 (a replaced CV document is kept: application snapshots reference it; account deletion purges all documents per P3-BC03-B2), PL-15 (until waves 3–5 only IAM and DLS ack, so no deletion completes in the host), PL-16 (reconciler scheduler in `infrastructure.messaging`). | orchestrator default |
| Q-BC05-P01…P21, P10b | All DEFAULTABLE; the planner's proposed defaults in `build/plan/BC-05.slices.md` "Questions" are accepted as written. Notably P02 (RequestReverification split into two sends, one aggregate each), P03 (`claimed_until` lease column for the auto-check worker), P05 (document URL reads are commands because BC-03 `signedUrl` is a command), P06 (resolves P3-BC01-R5: the BC-05 adapter maps BC-01's lost-race exception to the existing `EMPLOYER_IDENTITY_UNAVAILABLE`, no contract change), P08 (a banned-in-between employer is aligned only after reinstatement), P10 (new public `InMemoryBus.insideUnit()` in building-blocks-testing, added by a kernel builder before the BC-05 tests). | orchestrator default |
| P3-BC06-T-PAGE | BC-06 `ContentReader` (domain port) returns a domain `ContentPage`, not the kernel `Page` (arch R01, same pattern as BC-01 `AccessLogPage`); the application maps to the kernel `Page`. Package erratum for the next Vault sync. Test-designer readings accepted: `ContentCache` is a plain store (TTL/stale logic in the application); articles targeted only at ALL count as general news (AC-04 fallback); the Strapi attribute names in the WireMock fixtures define the adapter's wire mapping. | orchestrator default |
| P3-GW1-CR-S1 | G-W1.code.md S1: the Keycloak adapter has no TOTP replay guard, and starting re-enrollment removes the confirmed factor before the new one is confirmed. Folded into P3-BC01-KC (real-Keycloak work, Phase 4/CI): the replay guard is required, and the old factor is kept until the new one is confirmed. | orchestrator default |
| P3-GW1-CR-S2 | G-W1.code.md S2: N concurrent wrong TOTP codes all pass the pre-check before any is counted (~N guesses per lock window). Every failure is still counted and the lock still triggers; the same pattern exists in the login MFA check. Not blocking; carried to Phase 5 hardening together with rate limiting (per-account TOTP attempt serialization). Flag at G-W2. | orchestrator default |
| P3-BC06-T-REF | BC-06 ContentRef identity across locales = the smallest CMS entry id among an entry and its localizations (stable across AR/EN, independent of which locale arrived first). Asserted by the red tests after audit S-1; package erratum at the next Vault sync. | orchestrator default |
| P3-BC05-T-REASON | The BC-05 package and the Saga Catalog disagree on the error code for a blank verification-rejection reason. The package wins (module-owned code): EMPLOYER_VERIFICATION_REASON_REQUIRED. Saga Catalog erratum at the next Vault sync. The REQUIRES_NEW call inside a BC-14 transaction is tested in Phase 4 when BC-14 exists. | orchestrator default |
| P3-BC04-T-ACKRACE | BC-04 audit N-3 (loop 2): the kernel inbox orders messages per source module, not per seeker, so final AccountDeletion acks from different modules can race across app instances. The ack handler must serialize on the `account_deletion` row (version column / optimistic lock with retry, or SELECT … FOR UPDATE) so the DELETED transition and #-completion event happen exactly once. Not testable with a single-instance IT; a code-review check (S7) in the BC-04 builder brief. | orchestrator default |
| P3-BC06-CR-LANG | BC-06 code review ruling (1): CONTENT_FEEDBACK_COMMENT_LANGUAGE_REQUIRED accepted (rule in the accepted plan S0). `comment_language` is null only when there is no comment. Package erratum (error-code table + INV) at the next Vault sync. | code-reviewer ruling, orchestrator accepted |
| P3-BC06-CR-STUB | BC-06 code review ruling (4) + arch S-2: the stub reader is allowed in Phase 1 (Foundations §7.2/§7.3) but must ship seed fixtures (incl. the privacy policy, so it never 404s) and application.yml must set `jobsite.content.*` explicitly (reader mode, public-base-url). `infra/cms/` (CMS setup as code, arch S-3) is carried to Phase 4 for the platform-engineer. | orchestrator default |
| P3-KERNEL-NONTX-QUERY | IMPLEMENTED 514c7f3 (NonTransactionalQueryHandler opt-in); BC-06 adopted (12 CMS query handlers, ContentQueryConnectionTest) - Strapi infra/cms deploy now unblocked for Phase 4/5. DECIDED at G-W2 (human, 2026-12-22): yes, opt-in kernel query path without a transaction, built at wave 3 start; BC-06 stays on the stub reader in shared envs until it lands. Was: OPEN (cross-module, from BC-06 arch review loop 2). The kernel query bus always opens a transaction, so a query handler that makes a remote call (BC-06 `cms` adapter → Strapi) holds a pooled DB connection for the whole HTTP call; guests control cache keys, so cache + timeout don't bound it. Proposed: a kernel query path without a transaction (opt-in per handler). Until decided: the BC-06 `cms` adapter stays out of shared environments (Phase 1 default is the stub reader, no HTTP). Decide before Phase 4 deploys BC-06 with `cms`; raise at G-W2. | orchestrator, pending |
| P3-BC06-CR-N8 | Frontend contract note (BC-06 code review N-8): only article/policy `body` fields are sanitized HTML. All other CMS strings (titles, summaries, tags, tour/context-help labels) and guest feedback comments are plain text and must be rendered as text (escaped), never as HTML. Carry into the frontend notes / API docs. | orchestrator default |
| P3-BC06-CR-R1 | BC-06 code review loop 2 NIT R-1: an `Error` thrown during a cache load can leave concurrent waiters on the same key hanging. Fold into the BC-06 mutation-audit fix loop if there is one, else Phase 5 hardening. | orchestrator default |
| P3-BC04-LOCK-DUP | Human-approved unlock: ProfileContentAcceptanceTest had two members named emptyPreferences() (helper + @Test); the @Test was renamed emptyPreferencesAreAccepted(), nothing else changed; re-locked. Lesson: before locking, compile red tests against a throw-away stub so errors hidden behind missing symbols surface. | human |
| P3-KERNEL-UNROUTED-TICKER | Kernel fix (orchestrator, cross-module): OutboxRelay throttles publishUnrouted with a monotonic ticker (System.nanoTime, injectable) instead of the business Clock; timestamps, leases and backoff keep the Clock. Gates of BC-01/02/03/06 re-run after. BC-05's no-op own subscriber workaround is removed once this lands. | orchestrator |
| P3-BC05-LOCK-NULL | Human-approved unlock: RestEndpointsIT.employerColumn() and VerificationWorkerIT.requestColumn() used `.query().singleValue()`, which throws on SQL NULL, so their isNull() assertions could never pass; helpers changed to `.query().optionalValue().orElse(null)`, no assertion changed; re-locked. | human |
| P3-BC05-CR-DEV | BC-05 code + arch review: deviations accepted: JDBC instead of JPA (as the done modules); generic officer/admin handlers behind one facade bean; schedulers in infrastructure.messaging; package-private logger constructor on VerificationStatusReconciler for tests. Package App. C item 5 (per-employer ordering claim) needs an erratum at the next Vault sync (arch S-6). | reviewers, orchestrator accepted |
| P3-BC05-CR-B1 | BC-05 code review B1 (re-verified employer stuck PENDING) is not covered by the locked tests. Fixed with builder unit tests (no unlock). A locked acceptance case "reverify → approve/reject" is proposed for G-W2 (human decision on adding locked tests). | orchestrator default |
| P3-JDBC | Persistence style (code review BC-04 + BC-05): modules use Spring JdbcClient/plain SQL with Flyway, not JPA. BC-01..06 all follow it; the package texts that say JPA are read as "a relational repository adapter". | orchestrator, recorded |
| P3-OUTBOX-PII | (a) IMPLEMENTED 514c7f3 (MessageRetentionJob, jobsite.messaging.retention.*). DECIDED at G-W2 (human, 2026-12-22): (a)+(c): kernel retention job deletes PUBLISHED outbox rows after 14 days (configurable; legal/privacy to confirm N), and from wave 3 on no free-text PII in event payloads. Was: OPEN (cross-module, from BC-04 code review S3): published outbox rows are kept permanently, so personal values in event payloads (e.g. #9 deletion reason, #6 salary expectation) outlive the INV-15 purge. Options: (a) an outbox retention job deleting PUBLISHED rows after N days (kernel); (b) scrub payloads of a purged subject; (c) keep such fields out of event payloads. Decide at G-W2 (privacy/legal); kernel change if (a). | orchestrator, pending |
| P3-BC05-ARCH-ROLE | REFINED (human, 2026-12-22, option A): handlers stay role-free per package App. C.3 (BC-14 checks roles); instead a kernel @StaffOnly marker on staff contract interfaces + ArchUnit rule that only backoffice (plus owning module and host) may depend on them. DECIDED at G-W2 (human, 2026-12-22): add the ArchUnit rule (architect writes; human approves the lock). The locked reverify acceptance case was NOT approved (stays covered by builder unit tests). Was: OPEN for G-W2 (BC-05 code review): an architecture rule that officer/admin application handlers require the officer/admin permission (today enforced by code and review only). Adding an ArchUnit rule changes the locked architecture suite → human decision. Also at G-W2: the locked end-to-end "reverify → approve/reject" acceptance case (§Q P3-BC05-CR-B1). | orchestrator, pending |
| P3-BC05-LIMITS | BC-05 FieldLimits follow the V1 migration columns where they differ from the package's limits (text columns keep the package limits); address parts are trimmed before checks. Package erratum (field-limit table) at the next Vault sync. | orchestrator default |
| P4-W2-NESTED-QUERY | FIXED 514ec25 (bus-managed JDBC savepoint, PROPAGATION_MANDATORY + flush; NestedQueryTransactionManagersIT). Wave 2 system test T-SYS-33: a nested QueryBus ask (K-47, PROPAGATION_NESTED) fails in the real host with NestedTransactionNotSupportedException, because the host's JpaTransactionManager (JPA in BC-01/03/06) has no savepoints. Kernel tests used a DataSource TX manager. Kernel fix by the orchestrator (branch build/kernel-nested-query), keeping the K-47 semantics; all module gates re-run after. Gap: no gate covers tests/system; add a `system` gate in Phase 4 deploy (platform-engineer). | orchestrator |
| P3-BC04-MUT-LINKS | BC-04 mutation audit loop 2 side note: JSON `"links":[null]` fails in deserialization (`List.copyOf` NPE in SocialAndBio). Check it maps to 400 COMMON validation, not 500. Fold into Phase 5 hardening / API error-mapping sweep. | orchestrator default |
| G-W2 | PASSED (human, 2026-12-22): wave 3 (BC-07, BC-08) approved. P3-GW1-CR-S2 (TOTP race) not selected → stays carried to Phase 5 hardening. P3-BC05-CR-B1 locked reverify case not approved. | human |
| P3-PROC-MUT-TESTS | Process note: §5 Phase 3 step 3.8 says the test-designer (not the builder) writes the tests that kill surviving mutants. In waves 1–2 the builder wrote them as unit tests (audited loop 2 each). From wave 3 on, mutation-gap tests go to the test-designer as the orchestrator doc says. | orchestrator |
| P3-BC08-P02 | DECIDED (human, 2026-12-22): #35 JobImportedFromPartner keeps the partner's free text (title, description, hiring organisation) as public advert content: a named exception to the G-W2 no-free-text-PII rule (P3-OUTBOX-PII), covered by the 14-day outbox retention. | human |
| P3-BC08-DEFAULTS | BC-08 plan DEFAULTABLE P01, P03-P24 accepted with the planner's proposed defaults (build/plan/BC-08.slices.md). P03 (BC-07 jobLocation vs BC-08's two location fields) to be aligned with the BC-07 plan this wave. | orchestrator default |
| P3-BC07-P01 | DECIDED (human, 2026-12-22): #28 JobSuspended carries a closed reason CODE, not the moderator's free text (G-W2 no-free-text-PII rule). The moderator's free note, if any, stays inside BC-07 and never enters a payload. Contract change before BC-07 red tests (architect); BC-14 input and BC-15 templates per code follow from it. Open for G-W3: BC-05 #21d EmployerSuspended has the same free-text reason (built), so align or keep as is. | human |
| P3-BC07-DEFAULTS | BC-07 plan DEFAULTABLE P02-P24 accepted with the planner's proposed defaults (build/plan/BC-07.slices.md). BC-07 keeps standardSchema() property names equal to the CanonicalJobPosting component names (BC-08 Q-BC08-P03 relies on it). | orchestrator default |
| P3-BC07-C28 | #28 changed in place (version 1 kept) with closed enum JobSuspensionReason {INAPPROPRIATE_CONTENT, MISLEADING_OR_FRAUDULENT, DISCRIMINATORY_REQUIREMENT, POLITICALLY_SENSITIVE_CONTENT, LABOR_LAW_VIOLATION, POLICY_VIOLATION (catch-all; unknown → POLICY_VIOLATION)}. This is an exception to Q-PROC-01 (additive-only), justified because no #28 publisher/consumer/outbox row exists yet; it ends at the first publish (build/reviews/BC-07.contract-28.arch.md). Default adopted: status history stores the code name; the moderator note goes to a moderator_note column visible to ADMIN only. Errata for BC-07 §5/§6/§8/§9/§10/§13, BC-14, BC-15, Saga §7 5a, Event Map row 28 → next Vault sync. Flag the versioning exception at G-W3. | orchestrator (from human P01) |
| P3-KERNEL-W3-S3 | Retention scope (KERNEL-W3 review S3): DEAD inbox rows (payload + last_error) and still-PENDING outbox rows are kept forever (needed for replay/delivery). For legal/privacy confirmation together with the 14-day N; raise at G-W3. | orchestrator, pending human |
| P3-KERNEL-W3-S4 | Foundations errata (KERNEL-W3 review S4): §6.2 item 6 / FND-Q06 'PUBLISHED outbox rows kept permanently' → 14-day retention; K-42 'every ask in a read-only transaction' → opt-in NonTransactionalQueryHandler; line 701 SUPPORTS → K-47 savepoint; §7.4 two-pass kernel migration lane. Architect to confirm that no later BC planned to replay from outbox history (BC-10/BC-11 packages). Next Vault sync. | orchestrator |
| P3-KERNEL-W3-S5 | K-42 under a non-transactional query: a write asked at top level now commits; enforced only by Javadoc and review. Added to the code-review checklist for every module that adopts NonTransactionalQueryHandler. An ArchUnit rule (no repository write port from such handlers) would change the locked suite, so it is a human decision at G-W3. | orchestrator, pending human |
| P3-BC08-N2 | BC-08 test audit N-2: the REST display of the P03 location group's `required` flag is not asserted (StandardJobSchemaAcceptanceTest:39-51). Default: show `required` on JOB_LOCATION_GOVERNORATE per the BC-07 view; LOCALITY is never required. Confirm when the BC-07 builder lands standardSchema(). | orchestrator default |
| P3-GATE-REDMAXERRS | Test audits (BC-06, BC-08) N-8: `gate.sh red` caps javac at 100 errors, so the red log cannot show that all missing symbols belong to the module. Add -Xmaxerrs to the red run (platform-engineer, next tooling pass). | orchestrator |
| P3-BC08-LOCK-N07 | Human-approved unlock (2026-12-22): locked BC-08 acceptance support used domain.repository.ExternalJobReferenceStore / ImportRunStore, which violates arch rule N07 (*Repository interfaces). Test-only rename to ExternalJobReferenceRepository / ImportRunRepository in 3 support files + trace; no assertion changed; re-lock after. Lesson: the stub compile before lock must also run the arch naming rules against the seam (added to test-designer and auditor briefs). | human |
| P3-BC07-S1 | BC-07 rule (test audit S-1, orchestrator default 2026-12-22): on create/publish the deadline-in-future check runs before schema compliance; on edit of an ACTIVE posting the deadline-in-future rule does not apply (only schema compliance and DEADLINE_NOT_LATER for renew). Persisted rows are not re-validated on load. | orchestrator default |
| P3-BC08-HOST | BC-08 code review S3 (orchestrator, 2026-12-22): host wiring of BC-08 is open for the integration step: the adapter constructor calls standardSchema() eagerly (host stub/BC-07 must list only names mapping to a StandardField) and ImportRunScheduler starts a worker thread in the host. Owner: integration-engineer after BC-07. | orchestrator |
| P3-BC08-FENCE | BC-08 arch S3 deferred (2026-12-22): fencing of reclaimed import runs needs a claim token, changing ClaimedImportRun and recordRowError/complete/fail signatures pinned by locked fakes. Until a test-lock amendment (human decision, Phase 4/5), a run longer than stuck-after can corrupt counts; publishing stays idempotent. Also deferred: arch N4 (fail run after N consecutive ROW_FAILED), doc errata N1/N2. | needs human at G-W3 |
| P3-BC07-ERRATUM | BC-07 package erratum (2026-12-22, from arch S1 / code B1): employer_pause_task keeps its (employer, posting) key but a DONE task is re-armed to PENDING on the next deactivation (INV-10, AC-27). | orchestrator |
| P3-BC07-DEFER | BC-07 deferred: code S1 countPublished SQL grouping (needs new JobPostingRepository method pinned by locked fakes; test-lock amendment or default method), flag-worker poison tasks (no attempts column), per-call reference-list cache. To Phase 5 hardening unless human decides otherwise. | needs human at G-W3 |
| P3-BC07-S3 | BC-07 code S3: locked test A18 pins stored admin remove reason to free text, contradicting the C28 default; mitigated: employer view shows REMOVED_BY_ADMIN, BC-14 gets the free text. Human to confirm at G-W3 or approve a test-lock amendment. | needs human at G-W3 |
| P3-BC08-HOST | RESOLVED (2026-12-22, wave-3 integration): host boots with BC-07 + BC-08, HostBootSystemTest passes, predicted bean cycle did not occur in the host, no stubs needed. | orchestrator |
| P3-W3-GOV | Wave-3 finding: BC-08 compliance check does not validate governorate codes against BC-02; BC-07 inbox rejects an unknown governorate afterwards, run summary counts the row accepted and the partner never sees the failure. Row errors carry row number + code only, not the external reference. Human to decide at G-W3 whether to add BC-08 governorate validation / surface BC-07 rejection (Phase 5 default). | needs human at G-W3 |
| G-W3 | PASSED (human, 2026-12-22): wave 3 approved with defaults; deferrals P3-BC08-FENCE, P3-BC07-DEFER, P3-BC07-S3, P3-W3-GOV go to Phase 5. | human |
| P3-BC09-DEFAULTS | BC-09 plan (9 slices S0-S8, 28/28 ACs) DEFAULTABLE Q-BC09-P01..P17 accepted with the planner defaults (build/plan/BC-09.slices.md); none BLOCKING. | orchestrator default |
| P3-BC10-DEFAULTS | BC-10 plan (8 slices S0-S7, ACs 16/16) DEFAULTABLE Q-BC10-P01..P15 accepted with the planner defaults (build/plan/BC-10.slices.md); ActivityType has 19 values (plan count corrected from 23, matches package §5.4). Confirm at G-W4: typed handlers per event, Flyway V4 dropped, batched retention purge, per-seeker advisory lock, @StaffOnly on PurgeRunReader only, anonymise-vs-delete (BC10-Q09) awaiting MoL/PEF. | orchestrator default |
| P3-BC10-OUTBOX | BC-10 (arch review, 2026-12-22): module deletes the seeker's queued #37 rows from its own-schema outbox via abstract port QueuedSignalPurger (JDBC adapter, same tx, under seeker advisory lock); accepted, no test unlock. Follow-ups: kernel OutboxStore.deleteQueued(eventType, aggregateId) + ArchUnit rule on outbox/inbox references (kernel); BC-11 must purge its own copy of #37 on #8. | orchestrator (architect ruling) |
| P3-BC10-INTEG | BC-10 integration needs (wave 4 integration step): B1 host @Import of BC-10 module+api configs; B2 tests/system UpstreamStandIns declares ModuleDescriptor activity-tracking (duplicate with real module) and T-SYS-13 injects faults through it: delete the ACT stand-in, move the T-SYS-13 fault to another stand-in (e.g. CVA); locked system files => human approval for unlock needed. | needs human at wave 4 integration |
| P3-BC10-MUT | BC-10 mutation 79% (249/314, gate 70%): pitest runs only locked acceptance tests so builder unit tests cannot kill survivors; survivors go to a mutation audit (test-designer) before G-W4, as for BC-04. Deferred nits N2,N3,N5,N6, arch S2/S3 (kernel). | orchestrator |
| P3-BC09-UNLOCK | Human-approved unlock (2026-12-23) of 3 locked BC-09 acceptance tests the builder found wrong: fuzzyMatchIsCapped (needsReview vs INV-BC09-02), lateEventsAfterPurgeCreateNothing (other seeker task reads BC-04), languageModelUnavailable (first-match-wins fake). Test-designer verifies and fixes minimally; re-lock after. | human |
| P3-BC09-DEFER | BC-09 deferred (2026-12-23): arch S2 (events #4/#5/#48 for a seeker in DELETION_REQUESTED end REJECTED with SEEKER_NOT_FOUND): locked tests A16 (SeekerProfileAcceptanceTest:279) and ReNormalizationAcceptanceTest:188 require Failure SEEKER_NOT_FOUND and BC-09 cannot tell 'being deleted' from 'unknown'; keep as is, Phase 5 / human at G-W4. Also: code nits N1-N4, N7, N8; two-worker IT for task claim (test-designer, Phase 5); lock during OCR (<=60 s) documented as accepted Phase 1 limit. | needs human at G-W4 |
| P3-BC09-INTEG | BC-09 integration needs: host @Import CvJobAnalysisModuleConfiguration (no REST/api config); tests/system UpstreamStandIns still defines the cv-job-analysis stand-in (duplicate ModuleDescriptor fails all system tests): delete CVA bean pair + constant (no test injects CVA faults); re-run all system tests since uploads are now really parsed. Locked => human unlock. | human approval at wave 4 integration |
| P3-W4-UNLOCK | Human-approved unlock (2026-12-23) of tests/system UpstreamStandIns: delete ACT and CVA stand-ins, move T-SYS-13 fault injection to another stand-in, no assertion weakened (P3-BC10-INTEG, P3-BC09-INTEG). | human |
| G-W4 | PASSED (human, 2026-12-23): wave 4 approved with defaults; deferrals P3-BC09-DEFER, P3-BC10-OUTBOX (kernel follow-ups), BC10-Q09 (legal) go to Phase 5. BC-11 plan must include: purge own copy of #37 on #8. | human |
| P3-BC11-DEFAULTS | BC-11 plan (9 slices S0-S8; ACs 47, A 52, I 18, U 55) DEFAULTABLE Q-BC11-P01..P21 accepted with the planner defaults (build/plan/BC-11.slices.md); none BLOCKING. Includes: #6 inbox rows purged with #37 rows on #8 (P07); I08 scoped to business tables + inbox check; gender display only; #48/#51 consumed, #52 published, #49/#50/#53 ignored. P20: tests/system UpstreamStandIns matching descriptor + PublishAsMatching + stand-in migration V1__system_test_bc11_stand_in.sql need a human-approved unlock at wave 5 integration. | orchestrator default |
| P3-BC11-UNLOCK | Human-approved unlock (2026-12-23) of 1 locked BC-11 test: AggregateRoundTripIT.recommendationRoundTrip expected an ISSUED IN_APP Recommendation before any view; package §10.1: MarkRecommendationViewed creates the IN_APP one; WEEKLY_DIGEST from the weekly batch. Test-designer fixes minimally; re-lock. | human |
| P3-BC11-DEFER | BC-11 deferred to Phase 5: candidate-search indexed pre-filter (code S4; needs queries + ITs), scheduler catch-up, shortlist removed_at, behavior-weight bound, kernel inbox retention residual (late event payload after purge stays until 14-day scrub), PostgresTestContainer singleton-holder refactor (arch follow-up). | orchestrator |
| P3-W5-UNLOCK | Human-approved unlock (2026-12-23) of tests/system UpstreamStandIns (matching stand-in descriptor, handlers, PublishAsMatching) + stand-in migration V1__system_test_bc11_stand_in.sql, needed to import the real BC-11 in the host. Assertions stay identical; auditor re-check; re-lock. | human |
| G-W5 | PASSED by human (defaults). Accepted: PublishAsActivityTracking seam (DEF-W5-01), deferrals in wave-5.report.md. | human |
| P3-BC12-DEFAULTS | Accepted by orchestrator: all 20 DEFAULTABLE Q-BC12-P01..P20 per build/plan/BC-12.slices.md (no BLOCKING). For human attention at G-W6: P06 OpenSearch becomes a hard host + tests/system dependency (default: non-fatal index initializer + OpenSearchTestContainer in tests/system); P16 BC-07 JobPostingReader cannot list postings, so no backfill/rebuild tool in Phase 1; P19 joint BC-12/BC-13 unlock of UpstreamStandIns stand-ins (ask human at integration). K-42: query handlers cannot publish #29/#30, API layer sends RecordJobSearched/RecordJobViewed after the response. | orchestrator |
| P3-BC13-DEFAULTS | Accepted by orchestrator: all 16 DEFAULTABLE Q-BC13-P01..P16 per build/plan/BC-13.slices.md (no BLOCKING). Human-gated at integration: P14 (fault decorator around the real #8 handler for T-SYS-12/13) and P15 (DEF-W5-01: T-SYS-83 seeds via the real apply flow, seam kept only for the late-#37-after-purge assertion). Package erratum G2: DocumentStore.signedUrl is a command with no ownership check; plan = ResumeLinkPort called last after the access checks (architect to rule at review). Other: CV-deleted error code is DOCUMENT_LANGUAGE_NOT_FOUND; #9 has no timestamp so envelope occurredAt is used. | orchestrator |
| P3-BC13-AUDIT | Test audit rulings (auditor, accepted by orchestrator): JobPostingPort.findJob returns Result; snapshot insert after the application row (FK); I12 scoped (index definitions, hidden-applicant exclusion, unchanged xmin/version, no EXPLAIN); I05 accepted; INV-16 not asserted on ApplicationReader (default: reader does no hiding, callers filter); 10-minute clock move in SeekerPurgeIT accepted. | orchestrator |
| P3-BC12-AUDIT | Test audit rulings (auditor, accepted by orchestrator): filter semantics pinned by the test-designer because the package is silent (plan S3): salary and experience range overlap; educationRank <= seeker rank; skills any-of; deadlineBefore inclusive. These are product-visible: confirm at G-W6. Sync budgets are adapter properties; no guest header for OtherUserViewer; purged-seeker update/delete code per trace (corrected by auditor); salary/experience/educationRank translation to OpenSearch is covered at acceptance (SpecEvaluator) and builder unit-test level only, not by a real-OpenSearch IT. | orchestrator |
| P3-BC13-UNLOCK | Human-approved unlock (2026-12-23) of 2 locked BC-13 tests: A02 ApplyToJobAcceptanceTest (new seeker without profile: PROFILE_NOT_FOUND is correct, test needs a profile) and A23 ApplicantVisibilityIT (SUBMITTED to SHORTLISTED has no edge in package 5.2: open first). Minimal fix by test-designer in worktree bc13-applications; re-lock. | human |
| P3-BC13-DEFER | BC-13 deferred to Phase 5: closure worker per-item claim (FOR UPDATE SKIP LOCKED needs a per-item transaction and a status column on pending_job_closure, V3 schema change; safe today via idempotent close + version check); NIT: apply racing the closure worker can leave a SUBMITTED application on an expired job (narrow window); no dedicated unit test for the OpenApplication purge-race NOT_FOUND path; extra pooled connection during the nested DocumentStore.signedUrl send (Phase 4 load-test checklist). | orchestrator |
| P3-W6a-UNLOCK | Human-approved unlock (2026-12-23) of tests/system for BC-13 integration: remove BC-13 stand-in (APPLICATION_TRACKING constant, module, handlers, V1__system_test_bc13_stand_in.sql); purgeHandler(APPLICATION_TRACKING) -> application-tracking.OnAccountDeletionRequested; T-SYS-12/13 fault decorator around the real #8 handler (P14); T-SYS-83 real apply flow instead of PublishAsActivityTracking (P15, closes DEF-W5-01). Assertions of T-SYS-11/12/13 stay identical. | human |
| P3-BC12-PII | DECIDED (human, 2026-12-23): #29 JobSearched keeps the seeker's free-text search keywords as a named exception to the G-W2 no-free-text-PII rule (P3-OUTBOX-PII (c)), like P3-BC08-P02; covered by the 14-day outbox retention, pending the legal retention decision. Human also accepted the thin java.net.http + Jackson OpenSearch client (architect: acceptable; Foundations §1.1/§1.3 erratum applied). | human |
| P3-BC12-DEFER | BC-12 deferred (architect/code review): DEF-W6-JD-01 no listing rebuild/backfill (BC-07 JobPostingReader has no enumeration); criteria version in the percolator document (arch S2); alert lock cap/truncation log (arch S4); client auth/TLS settings (OpenSearchHttp); remove unused opensearch-java/httpclient5 entries from gradle/libs.versions.toml (platform-engineer); runbook line: replay DEAD JD rows after a long OpenSearch outage. | orchestrator |
| P3-W6b-UNLOCK | Human-approved unlock (2026-12-23) of tests/system for BC-12 integration: remove BC-12 stand-in (jobDiscoveryStandInModule/Handlers incl. SystemTestOnJobSuspended, V1__system_test_bc12_stand_in.sql); re-point JOB_SUSPENDED_HANDLER (T-SYS-63) to job-discovery.OnJobSuspended; re-check T-SYS-10 and HostBootSystemTest schema/ack counts; delete dead purger()/PurgeAndAck; OpenSearch test container in tests/system (P06); smoke 99-job-discovery.sh; real #31 -> BC-10 -> #37 flow. Assertions of locked system tests identical. | human |
| P3-W6-OPS | Wave 6 integration findings: with OpenSearch down the host starts (non-fatal initializer) but GET /actuator/health is 503 (OpenSearchHealthIndicator in the aggregate, Foundations 7.5); liveness/readiness stay UP. Default kept: indicator stays in the aggregate; compose healthcheck may move to /readiness (Phase 5 ops note). Scope extension ratified by audit (benign): SystemTestConfiguration.java edited for the OpenSearchTestContainer. Auditor SHOULDs for Phase 5: T-SYS-91 negative check has no wait, per-handler inbox PROCESSED checks for 7-of-7, one 2.5 s sleep. | orchestrator |
| G-W6 | PASSED by human (defaults). Filter semantics of P3-BC12-AUDIT confirmed; P3-BC12-PII named exception accepted; deferrals in wave-6.report.md. | human |
| P3-BC15-DEFAULTS | Q-BC15-P01 (BLOCKING in plan) RULED by orchestrator from the human's G0 §I answer BC15-Q12 / FND C-5: six mandatory types (account locked #43, deletion request received + final #8/#53, job suspended #28, verification rejected/revoked #49/#50); package text and U17 follow it (erratum applied to build/design and Vault). Accepted: all DEFAULTABLE Q-BC15-P02..P18 per build/plan/BC-15.slices.md. For human attention at G-W7: P05 officer/admin free-text reasons stored in params (PII exception?), P07 events after #8 hit a tombstone guard and delivery rows are anonymised once the snapshot is erased; P12 four named multi-aggregate exceptions for Foundations 6.2 (erratum at review). | orchestrator |
| P3-BC14-PII | DECIDED (human, 2026-12-23), Q-BC14-P01: #38 reason is free admin text; keep it only in admin_audit_entry and publish #38 with reason = null (no free-text PII in event payloads, no new exception). | human |
| P3-BC14-DEFAULTS | Accepted by orchestrator: all DEFAULTABLE Q-BC14-P02..P2x per build/plan/BC-14.slices.md. Human-visible: P02 BC-07 suspend takes reason code + note, reason required for all three moderation decisions; P03 Foundations 6.2 BC-14 named exception (applied, erratum in Foundations + Vault); P04 seven staff-only contracts lack @StaffOnly (BC-04 JobSeekerAdminCommands/Reader, BC-07 JobPostingModerationApi/AdminReader, BC-08 PartnerAdministrationApi/PartnerDirectoryReader, BC-02 TaxonomyAdministration): architect marks them (annotation only) before wiring; BC-01 IdentityProvider cannot be marked (mixes admin and provisioning): split deferred to Phase 5; P14 BC-02 has a second unaudited taxonomy publish endpoint; P21 BC-14 is not an account-deletion participant but the audit log keeps seeker UUIDs forever (legal check, Phase 5). | orchestrator |
| P3-BC14-A47-FIXTURE | Test-designer fixture assumption (BC-14 step 3.2): the acceptance fake `VerificationOfficerPort.findOpenCase` answers an open case for every employer unless a test calls `noOpenCase(employer)`; the A47 stale-#21b guard tests and every #21b test rely on it. Also pinned (see build/trace/BC-14.md): ports page as `PagedItems` (R01 forbids kernel `Page` in the domain), reports are two-column label/count tables, `BackOfficeDependencies` has 20 components, I08 path `/audit-entries/{id}` is only required to be 4xx (package 13.3 says 405, section 12 maps no method there). | test-designer (for auditor) |
| P3-BC15-DEFER-SEND-TX (code comment calls it P3-BC15-DEFER-P03) | DEFERRED (orchestrator, per architect S1 / code review P03), 2026-12-23: SendDelivery runs inside the bus transaction and holds a DB connection during the gateway call. Accepted for the guarded stub gateway only (PT10S timeout, one worker thread per node, no row lock held). Split into prepare (tx) / gateway call (no tx) / record (tx) must land in Phase 5 before any real SMTP or SMS adapter is wired; locked IT I03 calls SendDelivery as one command, so the split keeps SendDelivery as the one-shot command. | orchestrator |
| P3-BC15-DEFER-RETENTION | DEFERRED, 2026-12-23: retention periods for delivery log, notifications and digest items need a human/legal decision and an owner (architect S6); Phase 5. | orchestrator |
| P3-BC14-UNLOCK | DECIDED (human, 2026-12-23): one-line unlock of locked tests/modules/back-office/integration/.../support/ScriptedOwners.java line 61, List.of(actual) -> Arrays.asList(actual) (NPE on null argument, e.g. EmployerAdminReader.search status = null = all employers per package); designer applies in worktree bc14-back-office, re-lock BC-14, gate locked. | human |
| P3-BC14-DEFER-MEMBERS | DEFERRED (orchestrator, G-W7 attention), 2026-12-23, code review BC-14 S1/S2: (S1) the ban/deactivate member loop stops after the first rejected member and stores nothing for the rest (conforms to plan S4 and INV-BC14-12), so remaining members keep their login after an employer ban and the admin cannot repeat the action because BC-05 rejects a second ban; (S2) a failing `memberAccounts` lookup after an accepted employer change is only logged, the package is silent. Both follow the package as written; whether they need a follow-up item or a BC-05 idempotent re-ban is a human/product decision for G-W7 or Phase 5. | human |
| P3-W7a-UNLOCK | Human-approved unlock (2026-12-23) of tests/system for BC-14 integration: remove BC-14 stand-in (UpstreamStandIns BACK_OFFICE, PARTNER_ONBOARDED_HANDLER, PublishAsBackOffice + its two beans; PublishAsMatching seam stays; delete V1__system_test_bc14_stand_in.sql); T-SYS-20 real settings PUT + outbox lookup event_type SystemSettingChanged; PartnerImportSystemTest uses OnPartnerOnboarded.NAME; HostBootSystemTest unchanged; new BC-14 system tests as new files. | human |
| G-W7 | PASSED by human (defaults, 2026-12-23). Deferrals in wave-7.report.md: P3-BC14-DEFER-MEMBERS (product decision on member loop), P21 audit log legal check, P3-BC15-DEFER-SEND-TX, P3-BC15-DEFER-RETENTION, P3-W6-OPS. | human |
| P3-PH5-B | DECIDED (human, 2026-12-23): employer ban/deactivate member loop = option B1 only (members handled independently; UNAVAILABLE member gets the existing AdminFollowUp row and retrier; other rejections audited and reported without follow-up). B1b (failed member lookup follow-up) is NOT done: a failed lookup stays a logged gap, documented in the runbook. Needs package erratum (§7, AdminActionChain row, C-3, plan S4, Saga Catalog, RUNBOOK), new tests in new files only, BC-14 re-lock. | human |
| P3-PH5-A-UNLOCK | DECIDED + unlock approved (human, 2026-12-23): split BC-01 IdentityProvider into IdentityProvider (4 provisioning methods) and staff-only IdentityAdministration (7 admin methods: triggerPasswordReset, unlockAccount, disableUserAccount, enableUserAccount, assignRole, revokeRole, recentAccessHistory). Unlocked for type/name edits ONLY (no assertion change; auditor verifies): BC-01 tests/modules/identity-access: acceptance support IdentityHarness, AdminRecoveryAcceptanceTest, RolesAcceptanceTest, MfaChallengeTokenMutationTest, NoSecretsAcceptanceTest, TokenAndAccessLogMutationTest, RefineRequestMutationTest; integration support IdentityAccessItSupport, RestEndpointsIT; BC-05 tests/modules/employer integration support FakeIdentityProvider; BC-04 tests/modules/job-seeker-profile integration support StubIdentityProvider; BC-14 tests/modules/back-office/integration support UpstreamFakesConfiguration, AuditRestIT, FollowUpIT. Re-lock BC-01, BC-04, BC-05, BC-14 afterwards. A first (separate branch), then B. | human |
| P3-BC14-DEFER-MEMBERS-RESOLVED | RESOLVED 2026-12-23 by P3-PH5-B (B1): member steps are independent, UNAVAILABLE members get their own follow-up. Remaining known gaps (documented in docs/RUNBOOK.md): failed member lookup only logged; member in PENDING_ACTIVATION not retried; member added after the ban not covered. | orchestrator |
| RC | ACCEPTED by human (2026-12-23): release candidate; no tag, no push. Report build/reviews/release-candidate.report.md. | human |
| P3-PH5-C | DECIDED by human (AskUserQuestion, 2026-12-24, "Fix the backend Keycloak adapter"): after the Phase 5 RC the web UI integration found that the BC-01 Keycloak adapter ignores the BC-01 session id when it requests tokens (token exchange), so the token sid is Keycloak's own and every authenticated call answers 401 IDENTITY_ACCESS_SESSION_EXPIRED (refine step needs a live BC-01 session with that id). Decision: change production code so that, with the Keycloak adapter, the BC-01 session takes the sid of the issued token. Planned shape (orchestrator): IssuedTokens gets an optional session id (compat 3-argument constructor kept); KeycloakExternalIdentityProvider reads sid from the exchanged access token; SessionStarter stores the session under the id the provider returned, else the generated one; LocalExternalIdentityProvider unchanged. Roles stay from the account; MFA for staff in Keycloak mode still needs amr in the token (realm attribute), documented. New tests only (no locked test edited). Local Keycloak files: docker-compose.keycloak.yml, infra/keycloak/. | human |
| P3-PH5-C-UNLOCK | APPROVED by human (AskUserQuestion, 2026-12-24, "Approve unlock"): unlock exactly one locked file, tests/modules/identity-access/integration/src/test/java/org/jobsite/identityaccess/integration/KeycloakSessionIdStubIT.java, because line 120 calls tokenExchangeForm(), a helper that was never written (compile error found by the builder; the audit predates the last designer edit 4fcf7c9). Test code only, no assertion weakened; delta audit by orchestrator diff review, then re-lock BC-01. | human |
