# BC-14 Back-Office & Moderation — Handover Package

| Field | Value |
|---|---|
| BC | BC-14 |
| Folder | `back-office` |
| Java package | `org.jobsite.backoffice` |
| DB schema | `back_office` |
| Type | Supporting |
| Wave | 7 |
| Tactical Design § | §13 (plus §2 rule 8, §2.1, §3, §7.2, §8 D6, §17, §19, §20 Q10) |
| Stories | US-31, US-32 (revocation, routed part), US-52, US-53, US-54, US-55, US-57, US-58, US-59; US-61 **deferred** (G-EV-07) |
| Status | **REVISED (G2 errata, 2026-12-03)** |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03) |
| Sources | TD §13, §2 rule 8 · EM (re-synced 2026-11-30) §2 #18, #21a, #21b, #34, #38, #39, #49–#51, §3 "Back-Office & Moderation", §4.4, §4.6, §6 · CSV row "Back-Office & Moderation" · `build/questions.md` §F, §G, §H · `build/reviews/P0b.cross-read.arch.md` · 00-Shared-Foundations (revised) §5.5 K-47, §7.2, §8 · BC-01, BC-02, BC-04, BC-05, BC-07, BC-08, BC-10, BC-11 packages §9.3 |

### Revision log (2026-12-23, Phase 5 erratum P3-PH5-B1)

Status: REVISED (human decision P3-PH5-B, option B1 only). Scope: INV-BC14-12, `AdminActionChain` (section 7), C-3. Employer ban, deactivate and reinstate: the owner step (BC-05) still stops the chain when REJECTED. The per-member IAM steps are now independent: each runs even if an earlier member step was REJECTED or UNAVAILABLE. UNAVAILABLE member steps are audited REJECTED and stored as one `AdminFollowUp` per member (existing unique key `(correlationId, action, target)`, existing retrier, 5 minutes, 24 hours); other rejections are audited and reported without a follow-up (INV-BC14-14 unchanged). The command stays a Success with the per-member outcomes in `CompositeAdminActionResult.steps`. Reinstate uses the same loop. Not covered (documented gap): a failed `memberAccounts` lookup is only logged, a member in PENDING_ACTIVATION is rejected by BC-01 and not retried, a member added after the ban is not covered.

### Revision log (2026-12-03, G2 errata)

- **Follow-up retry (Q-SAGA-03, Saga Catalog §7 step 4, slice SAGA-MA-1):** a failed IAM follow-up (login disable/enable after an accepted deactivate, ban, reinstate or reactivate) is stored as `admin_follow_up` PENDING and retried by `AdminFollowUpRetrier` every 5 min for 24 h; then `GAVE_UP` with an ERROR log and the admin list `GET /api/v1/admin/follow-ups?status=GAVE_UP`. Closes Appendix C-3 (new §5.4 model, INV-BC14-14, §7, §9.1, §10, §11, §12, AC-BC14-30, tests T-BC14-A39…A41, A44, I12).
- **Verification queue age (Q-SAGA-05, Saga Catalog §3 step 11, slice SAGA-EV-5):** `VerificationQueueAgeMonitor` keeps the gauge `backoffice.verification_queue.oldest_age_seconds` and logs one WARN per case older than **5 working days** (Sunday–Thursday). No automatic decision (INV-BC14-15, §7, §9.1, AC-BC14-31, tests T-BC14-A42, A43). BC-05 keeps no timeout.
- **CX-05 (consumer side):** all four paged readers (BC-04, BC-05, BC-07, BC-08) require `page ≥ 0`, `1 ≤ size ≤ 100` and throw `IllegalArgumentException` otherwise; BO validates `size ≤ 100` at its REST boundary (`BACK_OFFICE_INVALID_PAGE`, 400) so the precondition never fails at runtime; BC-05 `EMPLOYER_INVALID_PAGE` no longer exists (§9.2, §10).
- **CX-06 (consumer side):** BC-07 `JobPostingAdminSummary` / `JobPostingView` and BC-08 `PartnerSummaryView` now carry typed IDs; the port adapters map 1:1 (§9.2).
- Q-SAGA-02 (dead-letter replay in all profiles) is kernel/ops scope; BO adds no endpoint for it.

### Revision log (2026-11-30, G0 decisions)

- **Matching policy port** (XR-20, BC14-Q11): targets BC-11 `MatchingPolicyAdminApi` (`adjust(weights, int threshold, String reason, AdminId)`, `rollBack(int, String reason, AdminId)`, `activePolicy()`, `history()`), returning `Result<Integer>` after XR-02. `AdjustMatchingPolicy` / `RollbackMatchingPolicy` gain a mandatory `String reason`; the threshold is an `int` (0–100).
- **New routed commands** (XR-28, G-EV-03): `RevokeEmployerVerification` (VERIFICATION_OFFICER, ADMIN; passes the acting staff member's `UserAccountId` to BC-05 `revokeVerification`, which publishes #50) and `ReturnToManualReview` (CONTACTED → MANUAL_REVIEW).
- **Officer reject** maps to BC-05 `reject`, which publishes #49 `EmployerVerificationRejected` (G-EV-02); BO still removes the queue entry on its own ACCEPTED command (no #49 subscription, EM §3).
- **ReinstateEmployer** routes to BC-05 `reinstate` (→ #51, G-EV-04), then re-enables every member login; ban/deactivate disable every member login, both through `EmployerMembershipReader.memberUserAccountIds` (XR-14, G-XQ-09, G-XQ-11). Seeker admin deactivation/reactivation disables/enables IAM login after the owner accepts (G-XQ-11).
- **`ModerateJobPosting(REMOVE)` = suspend (if not already SUSPENDED) then remove**: two owner calls, two audit entries, one `ModerationCase` (XR-27, G-XQ-42).
- **New readers** (XR-16, XR-17, XR-44, G-XQ-10): BC-05 `EmployerAdminReader.search`, `EmployerVerificationReader.documentUrl`; BC-07 `JobPostingAdminReader` (list, statusHistory, countPublished); BC-10 `PurgeRunReader` (compliance view). Report types without a source (SECTOR, INDUSTRY, SYSTEM_METRICS) return 503 `BACK_OFFICE_REPORT_NOT_AVAILABLE` (G-XQ-10, BC-07 C-1).
- **Transactions** (XR-29, G-XQ-20, K-47): every owner call is a nested cross-module `send` in its own transaction (REQUIRES_NEW); BO writes the audit entry after the owner returns; a crash in between loses one audit entry (logged at ERROR). Multi-step actions audit each step.
- **System settings** (XR-26, G-XQ-15): the seed now holds all 17 `identity-access.*` keys of BC-01 §11 (5 BOOLEAN, incl. `identity-access.deletion-contact-grace-minutes = 60`, G-EV-06) plus `cv-job-analysis.low-confidence-threshold`. `notification.max-per-user-per-day` is dropped (BC-15 uses application properties in Phase 1). Keys must start with a module folder.
- **Kernel/naming**: `COMMON_MFA_REQUIRED` replaces `BACK_OFFICE_MFA_REQUIRED` (XR-39); `Actor`/`Role` from `buildingblocks.sharedkernel` (Foundations C-1); `AdminId.forUserAccount` (G-XQ-12, C-4); kernel `Page` (XR-30); #34 field `organizationName` (XR-25).
- **Scope decisions**: "manage core entities" = the routed commands (G-HQ-06); US-61 deferred (G-EV-07); staff account creation stays a BC-01 admin endpoint (G-XQ-13), see Appendix C-1.
- Appendix A: every question has a Resolution line. Appendix B updated. Appendix C added.

---

## §1 Purpose and scope

**Purpose.** The MoL/PEF back-office: account administration, the manual employer verification queue, job moderation, system settings, the admin audit log and fixed admin reports. **Back-Office owns only the audit log, settings, moderation cases and its queues/read models. Every action on another module's data is a synchronous command to the owner's `contracts.api`** (TD §13, §2 rule 8, EM §1, §6).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `AdminAuditEntry` for every routed admin command step, incl. owner rejections (US-54) | Changing another module's data directly (forbidden, TD §2 rule 8) |
| `SystemSetting` with constraints and history; `SystemSettingChanged` #39 (US-55); seed of every system-setting key (G-XQ-15) | Custom report builder / BI (FR-135–142, Phase 2; US-58 AC4) |
| `VerificationQueue` read model from #21b/#21a; officer approve / reject / contacted / return-to-review routed to BC-05 (US-31) | Matching re-ranking, threshold logic (BC-11 owns, US-59 AC3) |
| Verification revocation routed to BC-05 (US-32 AC3, G-EV-03) | Job status rules, search removal, employer notification (BC-07, BC-12, BC-15) |
| `ModerationCase` for suspend / remove (= suspend + remove) / reinstate routed to BC-07 (US-57, G-XQ-42) | Live login dashboard (US-61, **deferred**, G-EV-07) |
| Account admin routed to BC-04 / BC-05 / BC-01 (deactivate, ban, reinstate, reset password, unlock, access history, IAM login disable/enable) (US-52, US-53, G-XQ-11) | Admin creation/editing of seekers, employers, jobs (US-52 AC3; G-HQ-06) |
| Matching policy adjust / rollback routed to BC-11 (US-59 AC1, AC2, AC4) | Staff account creation and role assignment (BC-01 admin endpoints `/api/v1/admin/staff-accounts`, roles; G-XQ-13, US-60) — see Appendix C-1 |
| Taxonomy release publication routed to BC-02 (TD §13.1) | Notification template editing (BC-15, US-67 AC2) |
| Partner approve / recommend / suspend / reinstate routed to BC-08; `PartnerOnboarded` panel (EM #34) | |
| Fixed reports with date filter, CSV download (US-58, FR-46); purge-run compliance view (BC-10, XR-44) | |
| `ModerationActionRecorded` #38 for every audit entry | |

---

## §2 Ubiquitous language

| Term | Meaning |
|---|---|
| **Administrator** | MoL/PEF staff with an administrative role (`ADMIN`, `VERIFICATION_OFFICER`, `CONTENT_EDITOR`, `MATCHING_POLICY_OWNER`). TOTP MFA required (NFR-22, G-XQ-14, Foundations §8.4). |
| **Verification Officer** | Administrator deciding manual employer verification (US-31) and revocation (US-32). |
| **Matching Policy Owner** | Administrator setting threshold and weights (US-59). |
| **Admin Action** | One command an administrator issues; routed to the owning module. May have follow-up steps (e.g. IAM login disable). |
| **Action Step** | One owner call inside an admin action; each step gets its own audit entry. |
| **Owner (module)** | The module that owns the target aggregate and enforces its invariants (JSP, EMP, JP, MR, TAX, IAM, PI). |
| **Admin Audit Entry** | Immutable record: who, what, target, when, reason, before/after, outcome (US-54). |
| **Action Outcome** | `ACCEPTED` (owner applied the command) or `REJECTED` (owner returned a failure; code stored). |
| **System Setting** | A configurable value with a type and constraints, changeable without deployment (US-55). Key = `<module-folder>.<key>` (G-XQ-15). |
| **Verification Queue** | Read model of employers waiting for manual verification (from #21b, removed on #21a or an accepted reject). |
| **Moderation Case** | One moderation decision (`SUSPEND`, `REMOVE`, `REINSTATE`) on a job posting with a mandatory reason. |
| **Suspended** | Job status only moderation can enter and leave (TD D6, Q-DOM-03). Removal requires it (G-XQ-42). |
| **Admin Report** | Fixed FR-46 report computed from other modules' read APIs; no aggregate. |
| **Candidate / Employer** | Role terms (Domain Analysis §16). |

---

## §3 Context relationships

| Other context | Direction | Pattern | What flows |
|---|---|---|---|
| BC-04 Job Seeker Profile | BO downstream (calls owner) | Customer/Supplier (sync `JobSeekerAdminCommands`, `JobSeekerAdminReader`) | deactivate (→ #9) / reactivate (→ #48); account search |
| BC-05 Employer | BO downstream | Customer/Supplier (sync `VerificationOfficerCommands`, `EmployerVerificationReader`, `EmployerAdminCommands`, `EmployerAdminReader`, `EmployerMembershipReader`) + events #21a, #21b in | queue, officer decisions (→ #21a, #49), revocation (→ #50), deactivate/ban (→ #21d), reinstate (→ #51), employer search, member accounts, document URLs |
| BC-07 Job Posting | BO downstream | Customer/Supplier (sync `JobPostingModerationApi`, `JobPostingReader`, `JobPostingAdminReader`) | suspend / reinstate / remove (EM §4.6); posting lists, status history, published counts |
| BC-11 Matching | BO downstream | Customer/Supplier (sync `MatchingPolicyAdminApi`) + event #18 in | adjust / roll back policy; audit of `MatchingWeightsChanged` |
| BC-02 Taxonomy | BO downstream | Customer/Supplier (sync `TaxonomyAdministration`) | publish release |
| BC-01 Identity & Access | BO downstream | Customer/Supplier (sync `IdentityAdministration` admin operations) + Conformist (roles, MFA) + #39 consumer | password reset, unlock, disable/enable account, access history; IAM reloads `identity-access.*` settings on #39 |
| BC-08 Partner Integration | BO downstream | Customer/Supplier (sync `PartnerAdministrationApi`, `PartnerDirectoryReader`) + event #34 in | approve, recommend, suspend, reinstate; panel |
| BC-10 Activity Tracking | BO downstream | Customer/Supplier (sync `ActivityReportReader`, `PurgeRunReader`) | registrations, top searches, interactions for FR-46; purge runs (US-81 AC3 evidence) |
| BC-09 CV & Job Analysis, BC-01 | BO upstream | Published event #39 (OHS) + `SystemSettingReader` (§9.3) | setting changes take effect without deployment (IAM and CVA are the Phase 1 #39 consumers, G-XQ-15) |
| BC-15 Notification | none direct | — | employer/seeker notifications come from the owners' events (#21a, #49, #50, #51, #9, #48, #28 …), not from BO |

---

## §4 Stories covered

| Story | Summary | Ownership note |
|---|---|---|
| US-31 | Manual verification queue: approve / reject (reason) / contacted / return to review, audited. | Shared with BC-05 (state machine owner); rejection notice via #49 → BC-15. |
| US-32 | Verification badge; AC3 revocation by staff. | BO routes the revocation; BC-05 owns state and #50; BC-12 removes the badge. |
| US-52 | Search/view accounts, approve/ban/deactivate (reason), reset credentials, manage core entities. | Owners BC-04, BC-05, BC-01; "manage" = routed commands (G-HQ-06). |
| US-53 | Password reset / unlock, login + lockout history, audited. | Owner BC-01. |
| US-54 | Immutable, searchable admin audit log. | BO owns. |
| US-55 | View/update system settings, effective without deployment, audited old/new. | BO owns. |
| US-57 | View postings + history, suspend/remove with mandatory reason, audited. | Owner BC-07. |
| US-58 | Fixed reports, date filter, CSV download, admin-only. | BO owns (queries). |
| US-59 | Threshold + factor weights, versioned, audited, rollback. | Owner BC-11; BO routes and audits. |
| US-61 | Live login dashboard. | **Deferred** (G-EV-07) until MoL confirms; then BC-01 `SessionReader`. |

---

## §5 Aggregates

### §5.1 `AdminAuditEntry` (immutable aggregate) — `domain.model.AdminAuditEntry extends AggregateRoot<AdminAuditEntryId>`

| Field | Java type | Notes |
|---|---|---|
| `id` | `AdminAuditEntryId(UUID value)` | |
| `adminId` | `AdminId` (kernel) | `AdminId.forUserAccount(actor.userAccountId())` (G-XQ-12) |
| `action` | `AdminAction` (enum, below) | |
| `targetType` | `AuditTargetType { JOB_SEEKER, EMPLOYER, USER_ACCOUNT, JOB_POSTING, SYSTEM_SETTING, MATCHING_POLICY, TAXONOMY, PARTNER, REPORT }` | |
| `targetId` | `String` | UUID string or setting key / version |
| `reason` | `String` (nullable, ≤ 1000) | |
| `before` | `String` JSON (nullable) | e.g. old setting value |
| `after` | `String` JSON (nullable) | e.g. new setting value |
| `outcome` | `ActionOutcome { ACCEPTED, REJECTED }` | BC14-Q02 |
| `ownerErrorCode` | `String` (nullable; set iff REJECTED) | |
| `source` | `AuditSource { ADMIN_COMMAND, OWNER_EVENT }` | `OWNER_EVENT` for #18 |
| `correlationId` | `UUID` | groups the steps of one admin action (e.g. suspend + remove) |
| `at` | `Instant` | |

`static AdminAuditEntry record(AdminAuditEntryId id, AdminId admin, AdminAction action, AuditTargetType type, String targetId, String reason, String before, String after, ActionOutcome outcome, String ownerErrorCode, AuditSource source, UUID correlationId, Instant at)`: the only factory; raises `AdminActionAudited`. **No mutator methods exist.**

`AdminAction` enum: `APPROVE_EMPLOYER_VERIFICATION, REJECT_EMPLOYER_VERIFICATION, MARK_EMPLOYER_CONTACTED, RETURN_EMPLOYER_TO_MANUAL_REVIEW, REVOKE_EMPLOYER_VERIFICATION, DEACTIVATE_JOB_SEEKER, REACTIVATE_JOB_SEEKER, DEACTIVATE_EMPLOYER, BAN_EMPLOYER, REINSTATE_EMPLOYER, DISABLE_USER_ACCOUNT, ENABLE_USER_ACCOUNT, TRIGGER_PASSWORD_RESET, UNLOCK_ACCOUNT, UPDATE_SYSTEM_SETTING, SUSPEND_JOB_POSTING, REMOVE_JOB_POSTING, REINSTATE_JOB_POSTING, ADJUST_MATCHING_POLICY, ROLLBACK_MATCHING_POLICY, MATCHING_WEIGHTS_CHANGED, PUBLISH_TAXONOMY_RELEASE, APPROVE_PARTNER, SET_PARTNER_RECOMMENDED, SUSPEND_PARTNER, REINSTATE_PARTNER, DOWNLOAD_REPORT`.

### §5.2 `SystemSetting` (root) — identity `SettingKey`

| Field | Java type | Notes |
|---|---|---|
| `key` | `SettingKey(String value) implements Identifier` | `^[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)+$`, ≤ 100; the first segment must be a module folder of Foundations §2.1 (`ModuleFolders.contains`), else `BACK_OFFICE_SETTING_KEY_INVALID` (G-XQ-15) |
| `valueType` | `SettingValueType { INTEGER, DECIMAL, BOOLEAN, STRING, DURATION }` | BOOLEAN canonical form `true`/`false` |
| `value` | `String` (canonical form) | |
| `constraints` | `SettingConstraints(BigDecimal min, BigDecimal max, Set<String> allowedValues)` | all nullable |
| `description` | `LocalizedText` (kernel) | both languages required |
| `history` | `List<SettingChange>` | `SettingChange(String oldValue, String newValue, AdminId changedBy, String reason, Instant at)`; append-only |

`Result<Void> change(String newValue, AdminId by, String reason, Instant now)`: parse per `valueType` (fail `BACK_OFFICE_SETTING_VALUE_INVALID`), check constraints (fail `BACK_OFFICE_SETTING_CONSTRAINT_VIOLATION`); same value → success, no change; else append history and raise `SystemSettingChangedDomain(key, old, new, by)`.

**Seed** (Flyway V2; BC-14 seeds **every** system-setting key, Foundations §7.2, G-XQ-15). The `identity-access.*` rows are exactly BC-01 §11 (17 keys, same names, types, ranges and defaults); descriptions AR/EN are written in the migration.

| Key | Type | Constraints | Default | Consumer / source |
|---|---|---|---|---|
| `identity-access.password-min-length` | INTEGER | 8–64 | 8 | BC-01 `PasswordPolicy` |
| `identity-access.password-require-upper` | BOOLEAN | – | true | BC-01 `PasswordPolicy` |
| `identity-access.password-require-lower` | BOOLEAN | – | true | BC-01 `PasswordPolicy` |
| `identity-access.password-require-digit` | BOOLEAN | – | true | BC-01 `PasswordPolicy` |
| `identity-access.password-require-symbol` | BOOLEAN | – | false | BC-01 `PasswordPolicy` |
| `identity-access.lockout-max-failed-attempts` | INTEGER | 3–20 | 5 | BC-01 `LockoutPolicy` |
| `identity-access.lockout-duration-minutes` | INTEGER | 1–1440 | 15 | BC-01 `LockoutPolicy` |
| `identity-access.otp-expiry-minutes` | INTEGER | 1–30 | 5 | BC-01 `OtpPolicy` (US-55 AC1 example) |
| `identity-access.otp-max-attempts` | INTEGER | 1–10 | 5 | BC-01 `OtpPolicy` |
| `identity-access.otp-resend-min-interval-seconds` | INTEGER | 30–600 | 60 | BC-01 `OtpResendPolicy` |
| `identity-access.otp-max-resends-per-hour` | INTEGER | 1–20 | 5 | BC-01 `OtpResendPolicy` |
| `identity-access.reset-code-expiry-minutes` | INTEGER | 5–60 | 10 | BC-01 `OtpPolicy` |
| `identity-access.email-link-expiry-hours` | INTEGER | 1–168 | 24 | BC-01 `OtpPolicy` |
| `identity-access.session-timeout-minutes` | INTEGER | 5–240 | 30 | BC-01 `SessionPolicy` (US-55 AC1 example) |
| `identity-access.session-warning-seconds` | INTEGER | 30–600 | 120 | BC-01 `SessionPolicy` |
| `identity-access.deletion-contact-grace-minutes` | INTEGER | 0–1440 | 60 | BC-01 `PurgePolicy` (G-EV-06) |
| `identity-access.access-log-retention-days` | INTEGER | 30–3650 | 365 | BC-01 retention job (G-XQ-16) |
| `cv-job-analysis.low-confidence-threshold` | INTEGER | 0–100 | 70 | BC-09 (Q-DOM-10) |

Not seeded: `notification.*` (BC-15 uses application properties such as `jobsite.notification.max-per-user-per-day` in Phase 1 and does not consume #39, G-XQ-15). A key added later by an owner package is added here by a new migration.

### §5.3 `ModerationCase` (root) — TD §13.1 "optional, recommended"

| Field | Java type |
|---|---|
| `id` | `ModerationCaseId(UUID value)` |
| `jobPostingId` | `JobPostingId` |
| `decision` | `ModerationDecision { SUSPEND, REMOVE, REINSTATE }` |
| `reason` | `String` (required, 1–1000) |
| `moderatorId` | `AdminId` |
| `decidedAt` | `Instant` |
| `outcome` | `ActionOutcome` (outcome of the last step executed) |
| `ownerErrorCode` | `String` (nullable) |
| `auditEntryId` | `AdminAuditEntryId` (last step) |
| `suspendAuditEntryId` | `AdminAuditEntryId` (nullable; only for REMOVE when a suspend step was executed, G-XQ-42) |

`static Result<ModerationCase> decide(ModerationCaseId id, JobPostingId job, ModerationDecision d, String reason, AdminId by, Instant now)` (validates reason), `void recordSuspendStep(AdminAuditEntryId audit)` (REMOVE only, once) and `void recordOutcome(ActionOutcome o, String ownerErrorCode, AdminAuditEntryId audit)` (once only).

### §5.4 Read models (not aggregates)

| Model | Fields | Built from |
|---|---|---|
| `VerificationQueueEntry` | `EmployerId employerId`, `String reason`, `QueueState state { PENDING, CONTACTED }`, `Instant enqueuedAt`, `AdminId lastOfficerId`, `Instant lastActionAt` | add on #21b; remove on #21a; remove after an ACCEPTED reject via BO (BC-05 publishes #49); `CONTACTED` after an ACCEPTED mark-contacted; back to `PENDING` after an ACCEPTED return-to-review |
| `OnboardedPartnerEntry` | `PartnerId partnerId`, `String organizationName`, `Instant onboardedAt` | #34 (XR-25) |
| `AdminReport` | `ReportTable(List<String> columns, List<List<String>> rows)` | query only (§7) |
| `AdminFollowUp` (Q-SAGA-03; a BO-owned work item, not a domain aggregate) | `UUID id`, `UUID correlationId`, `AdminAction action { DISABLE_USER_ACCOUNT, ENABLE_USER_ACCOUNT }`, `UserAccountId targetUserAccountId`, `String reasonCode` (disable only), `AdminId adminId` (original admin), `FollowUpStatus status { PENDING, DONE, GAVE_UP }`, `int attempts`, `Instant nextAttemptAt`, `String lastError` (error code only), `Instant createdAt` | written by `AdminActionChain` when an IAM follow-up step is REJECTED with kind `UNAVAILABLE` or fails with an exception; updated by `AdminFollowUpRetrier` |

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC14-01 | Every routed admin command step that reaches the owner produces exactly one `AdminAuditEntry` with admin, action, target, time, reason (if given) and correlation ID, whether the owner accepted or rejected it. | `AdminActionExecutor` | US-54 AC1; US-31 AC4; US-53 AC3; US-57 AC4; TD §13.1 |
| INV-BC14-02 | An `AdminAuditEntry` can never be edited or deleted (no mutator, no API, DB trigger rejects UPDATE/DELETE). | `AdminAuditEntry` + DB trigger | US-54 AC2 |
| INV-BC14-03 | Every audit entry publishes `ModerationActionRecorded` (#38) in the same transaction as the entry. | `AdminActionExecutor`, `RecordOwnerEventAuditHandler` | EM #38; FR-41 |
| INV-BC14-04 | BO never writes another module's data; each step is one call to the owner's `contracts.api`, which runs in the owner's own transaction (K-47 REQUIRES_NEW); BO writes its audit entry only after the owner returned. | design + ArchUnit R9/R10 + kernel K-47 | TD §2 rule 8; G-XQ-20 |
| INV-BC14-05 | A system setting value always satisfies its type and constraints; a key always starts with a module folder. | `SystemSetting.change`, `SettingKey.of` | US-55 AC1; TD §13.1; G-XQ-15 |
| INV-BC14-06 | Every setting change keeps old and new value, admin and time in history and in the audit entry (`before`/`after`), and publishes `SystemSettingChanged` (#39). | `SystemSetting`, `UpdateSystemSettingHandler` | US-55 AC2, AC3 |
| INV-BC14-07 | Suspend, remove, reject-verification, revoke-verification, deactivate, ban, matching-policy adjust and rollback require a non-blank reason (≤ 1000 chars). | `ModerationCase.decide`, `ReasonPolicy` | US-57 AC2; US-31 AC2; US-32 AC3; US-52 AC2; BC-11 `MATCHING_REASON_REQUIRED` |
| INV-BC14-08 | Every handler of an administrative command or query requires an actor with an allowed administrative role **and** `mfaVerified = true`, else 403 `COMMON_MFA_REQUIRED` / `COMMON_FORBIDDEN`. | handlers (re-check) + `AdminMfaFilter` | NFR-22; Foundations §8.4; US-58 AC3; XR-39 |
| INV-BC14-09 | The verification queue contains an employer iff its latest relevant event is #21b and no ACCEPTED approve/reject has been routed since. | `VerificationQueueProjector` | US-31 AC1; TD §13.1 |
| INV-BC14-10 | A `ModerationCase` records exactly one outcome. | `ModerationCase.recordOutcome` | US-57 AC4 |
| INV-BC14-11 | An owner event already audited (e.g. #18 for a policy version BO changed) is not audited twice. | unique key `uq_audit_owner_event` + insert-if-absent | EM #18; US-59 AC4 |
| INV-BC14-12 | A follow-up step runs only if the preceding OWNER step was ACCEPTED: IAM disable/enable after an accepted deactivate/ban/reinstate/reactivate (one step per member for employers); BC-07 `remove` after an accepted (or unnecessary) `suspend`. The per-member IAM steps of one employer action are independent of each other (P3-PH5-B1): a rejected or unavailable member step does not stop the remaining members. | `AdminActionExecutor.chain`, handlers | G-XQ-11, G-XQ-42 |
| INV-BC14-13 | `ModerateJobPosting(REMOVE)` never calls BC-07 `remove` on a posting that is not `SUSPENDED`: it suspends first (if needed) with the same reason. | `ModerateJobPostingHandler` | G-XQ-42; BC-07 state machine |
| INV-BC14-14 | **Follow-up retry (Q-SAGA-03).** An IAM follow-up step (disable/enable after an ACCEPTED deactivate/ban/reinstate/reactivate) that fails is stored once as `AdminFollowUp` PENDING (unique `(correlationId, action, targetUserAccountId)`) and retried every 5 min for at most 24 h; each retry is audited with the original admin and `correlationId`. Success → DONE; still failing at `createdAt + 24h` → GAVE_UP with one ERROR log. The owner change is never rolled back. | `AdminActionChain`, `AdminFollowUpRetrier` | G-XQ-11, Q-SAGA-03, Saga §7 |
| INV-BC14-15 | **Verification queue age (Q-SAGA-05).** No case is decided automatically. When the oldest open queue entry is older than the SLA (5 working days, Sunday–Thursday, `jobsite.backoffice.verification-sla-working-days = 5`), one WARN is logged per entry (`employerId`, `enqueuedAt`), and the gauge `backoffice.verification_queue.oldest_age_seconds` always shows the oldest age. | `VerificationQueueAgeMonitor` | US-31, Q-SAGA-05, Saga §3 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `AdminActionExecutor` | Application service | `<T> Result<AdminActionResult<T>> execute(AdminActionSpec spec, Supplier<Result<T>> ownerCall)`; `record AdminActionSpec(Actor actor, AdminAction action, AuditTargetType targetType, String targetId, String reason, String before, String after, UUID correlationId)`; `record AdminActionResult<T>(AdminAuditEntryId auditEntryId, ActionOutcome outcome, String ownerErrorCode, ErrorKind ownerErrorKind, T value /*null if REJECTED*/)` | 1) `AdminAccessPolicy.check(actor, action)`; 2) `ReasonPolicy` if required; 3) call owner (nested `send`, owner's own transaction, K-47); 4) `AdminAuditEntry.record(... outcome ...)`; 5) save + publish #38 in BO's transaction; 6) return **success** with the outcome (an owner rejection must not roll back the audit entry, K-41). `UNAVAILABLE` from the owner is audited as REJECTED with the owner code. A crash between step 3 and the BO commit loses the audit entry; the executor logs `AUDIT_PENDING action=… target=… correlationId=…` at INFO before step 3 and an ERROR on BO rollback (accepted risk, G-XQ-20). |
| `AdminActionChain` | Application service (helper) | `CompositeAdminActionResult run(List<StepSpec> steps)`; `record CompositeAdminActionResult(UUID correlationId, List<AdminActionResult<?>> steps)` | Runs steps in order through `AdminActionExecutor` with one shared `correlationId`; stops after a REJECTED OWNER step (INV-BC14-12); the per-member steps of an employer action are independent and each is audited and, if UNAVAILABLE, stored for retry (P3-PH5-B1). Idempotent follow-ups (IAM disable/enable are idempotent in BC-01) make a retry safe. **A REJECTED IAM follow-up step with kind `UNAVAILABLE` (or an exception) is stored as `AdminFollowUp` PENDING** (insert-if-absent on `(correlationId, action, target)`) for automatic retry (Q-SAGA-03); a business rejection (e.g. `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`) is not retried and stays audited REJECTED. |
| `AdminAccessPolicy` | Policy | `Result<Void> check(Actor actor, AdminAction action)` | action → allowed roles (table §10); `!actor.mfaVerified()` → `COMMON_MFA_REQUIRED` (403) |
| `ReasonPolicy` | Specification | `Result<String> requireReason(String reason)` | trimmed, 1–1000 chars; else `BACK_OFFICE_REASON_REQUIRED` / `BACK_OFFICE_REASON_TOO_LONG` |
| `SettingValueParser` | Domain service | `Result<String> canonicalize(SettingValueType t, String raw)` | INTEGER/DECIMAL/BOOLEAN (`true`/`false`, case-insensitive)/DURATION (ISO-8601)/STRING |
| `VerificationQueueProjector` | Application service | `void onFailed(EmployerId, String reason, Instant at)`, `void onVerified(EmployerId)`, `void onRejected(EmployerId)`, `void onContacted(EmployerId, AdminId, Instant)`, `void onReturnedToReview(EmployerId, AdminId, Instant)` | upserts / deletes, idempotent |
| `AdminReportService` | Application service (query) | `Result<ReportTable> generate(AdminReportType type, DateRange range)`; `AdminReportType { POSTINGS_BY_GOVERNORATE, POSTINGS_BY_REGION, POSTINGS_BY_OCCUPATION, POSTINGS_BY_CONTRACT_TYPE, POSTINGS_BY_SOURCE, POSTINGS_BY_SECTOR, POSTINGS_BY_INDUSTRY, REGISTRATIONS, TOP_SEARCHES, JOB_INTERACTIONS, SYSTEM_METRICS }`; `record DateRange(Instant from, Instant to)` | `POSTINGS_BY_*` with a BC-07 grouping (`GOVERNORATE`, `REGION`, `OCCUPATION`, `CONTRACT_TYPE`, `POSTING_SOURCE`) → `JobPostingStatisticsPort.countPublished`; `POSTINGS_BY_SECTOR`, `POSTINGS_BY_INDUSTRY`, `SYSTEM_METRICS` → `BACK_OFFICE_REPORT_NOT_AVAILABLE` (503; no source, G-XQ-10, BC-07 C-1); REGISTRATIONS: `ActivityReportPort.countByType` for seeker and employer registration types; TOP_SEARCHES: `topSearches(from, to, 50)`; JOB_INTERACTIONS: counts of view / save / apply types. `from >= to` → `BACK_OFFICE_INVALID_DATE_RANGE`. |
| `CsvReportRenderer` | api-layer helper | `byte[] render(ReportTable t)` | RFC 4180, UTF-8 with BOM (Arabic in Excel) |
| `AdminFollowUpRetrier` (Q-SAGA-03) | Application process (`application.process`, triggered by `infrastructure.scheduling.AdminFollowUpScheduler`, `fixedDelay` = `jobsite.backoffice.follow-up.retry-interval` = `PT5M`) | `void run()` | Claims due PENDING rows (`next_attempt_at ≤ now`, `FOR UPDATE SKIP LOCKED`); per row one top-level step through `AdminActionExecutor` with `Actor.system()` on behalf of the stored `adminId` and the stored `correlationId` (the role/MFA check of `AdminAccessPolicy` is skipped for this system path only; the original command passed it); success → DONE; failure → `attempts + 1`, `nextAttemptAt = now + 5 min`; `now ≥ createdAt + jobsite.backoffice.follow-up.give-up-after (PT24H)` → GAVE_UP + ERROR log (`correlationId`, action, target ID). IAM disable/enable are idempotent, so a retry after an unseen success is harmless. |
| `VerificationQueueAgeMonitor` (Q-SAGA-05) | Application process (read-only, scheduled every 15 min) | `void run()` | Reads the oldest `verification_queue_entry`; sets the gauge `backoffice.verification_queue.oldest_age_seconds`; for each entry whose working-day age ≥ `jobsite.backoffice.verification-sla-working-days` (5; working days Sunday–Thursday, `WorkingDayCalendar`) and not yet warned, logs one WARN and sets `sla_warned_at`. Never changes the case. |
| `Clock`, `IdGenerator` | injected | | |

---

## §8 Events

Envelope TD §2.1 / Foundations §6.1; `version = 1`; evolution is additive-only (Q-PROC-01). Records in `org.jobsite.backoffice.contracts.events`, kernel typed IDs.

### §8.1 Published

| Event | # | Trigger | Payload (Java record) | `aggregateType` / partition key |
|---|---|---|---|---|
| `ModerationActionRecorded` | 38 | every `AdminAuditEntry` (all routed command steps, `UpdateSystemSetting`, `RecordOwnerEventAudit`, report download) | `record ModerationActionRecorded(UUID auditEntryId /* v1, G-XQ-08 */, AdminId adminId, String action, String targetType, String targetId, String reason /*nullable*/, String outcome /* v1, G-XQ-08 */, Instant at)` | `AdminAuditEntry` / `auditEntryId` |
| `SystemSettingChanged` | 39 | `UpdateSystemSetting` (value actually changed) | `record SystemSettingChanged(String settingKey, String newValue, AdminId changedBy)` | `SystemSetting` / `settingKey` |

Phase 1 #39 consumers: BC-01 (`identity-access.*`), BC-09 (`cv-job-analysis.*`) (EM #39, G-XQ-15). No personal data (R18): reasons are admin free text about the action; BO MUST NOT put contact data in them (review item).

### §8.2 Consumed

| Event | # | Publisher | Reaction / command | Idempotency key |
|---|---|---|---|---|
| `EmployerVerificationFailed` | 21b | BC-05 | `AddToVerificationQueue(employerId, reason, occurredAt)` | `eventId` (inbox, `back-office.OnEmployerVerificationFailed`) + PK `employer_id` (upsert) |
| `EmployerVerified` | 21a | BC-05 | `RemoveFromVerificationQueue(employerId)` | `eventId` (`back-office.OnEmployerVerified`); delete is idempotent |
| `MatchingWeightsChanged` | 18 | BC-11 | `RecordOwnerEventAudit(MATCHING_WEIGHTS_CHANGED, MATCHING_POLICY, weightsVersion, changedBy, reason)` | `eventId` (`back-office.OnMatchingWeightsChanged`) + `uq_audit_owner_event` |
| `PartnerOnboarded` | 34 | BC-08 | `RecordOnboardedPartner(partnerId, organizationName, occurredAt)` | `eventId` (`back-office.OnPartnerOnboarded`) + PK `partner_id` |

Not consumed (EM §3): #49, #50, #51. BO already knows the outcome of its own command; BC-15 and BC-12 react to those events.

---

## §9 Integration

### §9.1 Events consumed → handler

| Event | Handler (`org.jobsite.backoffice.application.subscriber`) | Command handler |
|---|---|---|
| #21b | `OnEmployerVerificationFailed` | `AddToVerificationQueueHandler` |
| #21a | `OnEmployerVerified` | `RemoveFromVerificationQueueHandler` |
| (scheduled, every 5 min) | `infrastructure.scheduling.AdminFollowUpScheduler` → `application.process.AdminFollowUpRetrier` (Q-SAGA-03) | `AdminActionExecutor` per due follow-up |
| (scheduled, every 15 min) | `infrastructure.scheduling.VerificationQueueAgeScheduler` → `application.process.VerificationQueueAgeMonitor` (Q-SAGA-05) | — (read-only + metric) |
| #18 | `OnMatchingWeightsChanged` | `RecordOwnerEventAuditHandler` |
| #34 | `OnPartnerOnboarded` | `RecordOnboardedPartnerHandler` |

### §9.2 APIs called (ports in `domain.port`; adapters in `infrastructure.adapter`)

All owner command methods return `Result<…>` (R3 amended, G-XQ-02); adapters pass the owner's `Error` (code + kind) through unchanged so it can be audited and returned. Admin identity mapping: `AdminId` ↔ `UserAccountId` with the same UUID (G-XQ-12); adapters convert where the provider takes a `UserAccountId`. Command calls are nested `send`s (own transaction, K-47); reads are nested `ask`s (read-only join).

| Port (this module) | Provider module / interface | Port methods (signatures) → provider |
|---|---|---|
| `JobSeekerAdminPort` | BC-04 `JobSeekerAdminCommands`, `JobSeekerAdminReader` | `Result<Void> deactivate(JobSeekerId id, String reason, AdminId admin)` → `deactivate` (#9 byAdmin); `Result<Void> reactivate(JobSeekerId id, AdminId admin)` → `reactivate` (#48 byAdmin); `Optional<AccountSummary> findJobSeeker(JobSeekerId id)` → `findAccount`; `Page<AccountSummary> searchJobSeekers(String accountStatus, int page, int size)` → `search` |
| `EmployerAdminPort` | BC-05 `EmployerAdminCommands`, `EmployerAdminReader`, `EmployerMembershipReader` | `Result<Void> deactivate(EmployerId id, AdminId admin, String reason)`; `Result<Void> ban(EmployerId id, AdminId admin, String reason)`; `Result<Void> reinstate(EmployerId id, AdminId admin)` (→ #51); `Result<Void> revokeVerification(EmployerId id, UserAccountId actingStaff, String reason)` → `revokeVerification` (→ #50; G-EV-03); `Page<AccountSummary> searchEmployers(String status, int page, int size)` → `EmployerAdminReader.search` (XR-16); `List<UserAccountId> memberAccounts(EmployerId id)` → `EmployerMembershipReader.memberUserAccountIds` (XR-14) |
| `VerificationOfficerPort` | BC-05 `VerificationOfficerCommands`, `EmployerVerificationReader` | `Result<Void> approve(EmployerId id, UserAccountId officer)`; `Result<Void> reject(EmployerId id, UserAccountId officer, String reason)` (→ #49); `Result<Void> markContacted(EmployerId id, UserAccountId officer, String note)`; `Result<Void> returnToManualReview(EmployerId id, UserAccountId officer)` (XR-28); `Optional<VerificationCase> findOpenCase(EmployerId id)` (maps `VerificationCaseView` incl. documents); `Result<URI> documentUrl(EmployerId id, DocumentId doc, UserAccountId officer)` (XR-16; `EMPLOYER_DOCUMENT_NOT_FOUND`, `EMPLOYER_DOCUMENT_STORE_UNAVAILABLE`) |
| `JobPostingModerationPort` | BC-07 `JobPostingModerationApi`, `JobPostingReader`, `JobPostingAdminReader` | `Result<Void> suspend(JobPostingId id, AdminId admin, String reason)`; `Result<Void> reinstate(JobPostingId id, AdminId admin)`; `Result<Void> remove(JobPostingId id, AdminId admin, String reason)` (SUSPENDED only); `Optional<PostingSummary> findPosting(JobPostingId id)` → `JobPostingReader.findById` (status, title, employer); `Page<PostingSummary> listPostings(Set<String> statuses, int page, int size)` → `JobPostingAdminReader.list` (`page ≥ 0`, size 1–100, CX-05; typed IDs in `JobPostingAdminSummary`, CX-06); `List<PostingStatusChange> statusHistory(JobPostingId id)` → `statusHistory` (XR-17) |
| `JobPostingStatisticsPort` | BC-07 `JobPostingAdminReader` | `Result<List<GroupCount>> countPublished(PostingGrouping by, Instant from, Instant to)`; `enum PostingGrouping { GOVERNORATE, REGION, OCCUPATION, CONTRACT_TYPE, POSTING_SOURCE }` → `countPublished(by.name(), from, to)`; `record GroupCount(String code, long count)` (XR-17) |
| `MatchingPolicyPort` | BC-11 `org.jobsite.matching.contracts.api.MatchingPolicyAdminApi` | `Result<Integer> adjust(Map<MatchingFactor, BigDecimal> weights, int threshold, String reason, AdminId admin)` (returns the new version; adapter maps factor enum names to BC-11 criterion-name keys); `Result<Integer> rollBack(int toVersion, String reason, AdminId admin)`; `MatchingPolicySummary activePolicy()`; `List<MatchingPolicySummary> history()` (newest first); `MatchingFactor { SKILLS, EDUCATION, TRAINING, LOCATION, EXPERIENCE, SALARY }` (US-59 AC2) (XR-20). Until BC-11's revision removes `PolicyChangeOutcome`, the adapter maps it (`newVersion` / `errorCode`) to `Result` (Appendix C-2). |
| `TaxonomyAdministrationPort` | BC-02 `TaxonomyAdministration` | `Result<TaxonomyVersion> publishRelease(AdminId admin)` → `publishRelease(AdminId)` (BC-02 C-2) |
| `IdentityAdminPort` | BC-01 `IdentityAdministration` | `Result<Void> triggerPasswordReset(UserAccountId target, AdminId admin)`; `Result<Void> unlockAccount(UserAccountId target, AdminId admin)`; `Result<Void> disableUserAccount(UserAccountId target, AdminId admin, String reasonCode /* DEACTIVATED_BY_ADMIN, BANNED */)`; `Result<Void> enableUserAccount(UserAccountId target, AdminId admin)`; `List<AccessHistoryItem> recentAccessHistory(UserAccountId target, int limit)` → `AccessLogEntryView` (adapter maps `AdminId` → `actingAdmin` UserAccountId). Disable/enable are idempotent in BC-01. |
| `PartnerAdministrationPort` | BC-08 `PartnerAdministrationApi`, `PartnerDirectoryReader` | `Result<Void> approve(PartnerId id, AdminId admin)`; `Result<Void> setMoLRecommended(PartnerId id, AdminId admin, boolean recommended)`; `Result<Void> suspend(PartnerId id, AdminId admin, String reason)`; `Result<Void> reinstate(PartnerId id, AdminId admin)`; `Page<PartnerSummary> list(Set<String> statuses, int page, int size)` (XR-30, XR-50) |
| `ActivityReportPort` | BC-10 `ActivityReportReader`, `PurgeRunReader` | `long countByType(String activityType, Instant from, Instant to)`; `List<TopSearchRow> topSearches(Instant from, Instant to, int limit)` (← `TopSearch(normalizedQuery, count)`); `List<PurgeRunRow> recentPurgeRuns(int limit)` (← `PurgeRunReader.recentRuns`, XR-44) |

Port-local records (`AccountSummary`, `VerificationCase`, `PostingSummary`, `PostingStatusChange`, `GroupCount`, `MatchingPolicySummary`, `AccessHistoryItem`, `PartnerSummary`, `TopSearchRow`, `PurgeRunRow`) live in `domain.port` and are mapped by the adapters; the domain never sees other modules' types (Foundations §2.2).

### §9.3 Public API exposed (`org.jobsite.backoffice.contracts.api`)

```java
/** Any module may read a setting at startup / on demand; changes arrive as SystemSettingChanged (#39). */
public interface SystemSettingReader {
    Optional<SystemSettingView> find(String settingKey);
    List<SystemSettingView> findByPrefix(String keyPrefix);   // e.g. "identity-access."
}
public record SystemSettingView(String settingKey, String valueType, String value, Instant updatedAt) {}
```

---

## §10 Commands and queries

`BackOfficeDependencies` components (order): `AdminAuditEntryRepository auditEntries`, `SystemSettingRepository settings`, `ModerationCaseRepository moderationCases`, `VerificationQueueRepository verificationQueue`, `OnboardedPartnerRepository partners`, `JobSeekerAdminPort jobSeekers`, `EmployerAdminPort employers`, `VerificationOfficerPort verification`, `JobPostingModerationPort jobPostings`, `JobPostingStatisticsPort postingStatistics`, `MatchingPolicyPort matchingPolicy`, `TaxonomyAdministrationPort taxonomy`, `IdentityAdminPort identity`, `PartnerAdministrationPort partnersAdmin`, `ActivityReportPort activityReports`, `Clock clock`, `IdGenerator ids`, `EventPublisher events`.

Every routed command: input carries `Actor actor` (kernel); output `Result<AdminActionResult<…>>` or, for multi-step actions, `Result<CompositeAdminActionResult>`. BO-local errors: 403 `COMMON_MFA_REQUIRED`, 403 `COMMON_FORBIDDEN` (role), 400 `BACK_OFFICE_REASON_REQUIRED` / `_REASON_TOO_LONG`. Owner rejections are **successful results with `outcome = REJECTED`** (audited) and are rendered by the controller as problem+json using the owner's code and the HTTP status of its `ErrorKind` (Foundations §9.1), with extensions `auditEntryId` and `steps`. BO-local validation failures are not audited (no command reached the owner). Transactions: each owner call runs in its own transaction (K-47); BO's audit entries and #38 rows commit in BO's transaction after the last step.

| Command | Input record | Owner call(s), in order | Audit action(s) | Events | Roles |
|---|---|---|---|---|---|
| `ApproveEmployerVerification` | `(EmployerId employerId, Actor actor)` | `verification.approve` (→ #21a by BC-05) | `APPROVE_EMPLOYER_VERIFICATION` | #38 | VERIFICATION_OFFICER, ADMIN |
| `RejectEmployerVerification` | `(EmployerId employerId, String reason, Actor actor)` | `verification.reject` (→ #49 by BC-05, G-EV-02); ACCEPTED → queue entry removed | `REJECT_EMPLOYER_VERIFICATION` | #38 | VERIFICATION_OFFICER, ADMIN |
| `MarkEmployerContacted` | `(EmployerId employerId, String note, Actor actor)` | `verification.markContacted`; ACCEPTED → queue `CONTACTED` | `MARK_EMPLOYER_CONTACTED` | #38 | VERIFICATION_OFFICER, ADMIN |
| `ReturnToManualReview` | `(EmployerId employerId, Actor actor)` | `verification.returnToManualReview`; ACCEPTED → queue `PENDING` (XR-28) | `RETURN_EMPLOYER_TO_MANUAL_REVIEW` | #38 | VERIFICATION_OFFICER, ADMIN |
| `RevokeEmployerVerification` | `(EmployerId employerId, String reason, Actor actor)` | `employers.revokeVerification(employerId, actor.userAccountId(), reason)` (→ #50 by BC-05, G-EV-03) | `REVOKE_EMPLOYER_VERIFICATION` | #38 | VERIFICATION_OFFICER, ADMIN |
| `DeactivateJobSeeker` | `(JobSeekerId jobSeekerId, String reason, Actor actor)` | 1) `jobSeekers.deactivate` (→ #9 byAdmin); 2) if ACCEPTED: `identity.disableUserAccount(UserAccountId(jobSeekerId.value()), admin, "DEACTIVATED_BY_ADMIN")` (G-XQ-11) | `DEACTIVATE_JOB_SEEKER`, `DISABLE_USER_ACCOUNT` | #38 ×2 | ADMIN |
| `ReactivateJobSeeker` | `(JobSeekerId jobSeekerId, Actor actor)` | 1) `jobSeekers.reactivate` (→ #48 byAdmin); 2) if ACCEPTED: `identity.enableUserAccount` | `REACTIVATE_JOB_SEEKER`, `ENABLE_USER_ACCOUNT` | #38 ×2 | ADMIN |
| `DeactivateEmployer` / `BanEmployer` | `(EmployerId employerId, String reason, Actor actor)` | 1) `employers.deactivate` / `ban` (→ #21d); 2) if ACCEPTED: `identity.disableUserAccount(member, admin, "DEACTIVATED_BY_ADMIN" / "BANNED")` for each of `employers.memberAccounts(employerId)` | `DEACTIVATE_EMPLOYER` / `BAN_EMPLOYER`, `DISABLE_USER_ACCOUNT` per member | #38 × (1 + members) | ADMIN |
| `ReinstateEmployer` | `(EmployerId employerId, Actor actor)` | 1) `employers.reinstate` (→ #51, G-EV-04; postings are not resumed); 2) if ACCEPTED: `identity.enableUserAccount` per member | `REINSTATE_EMPLOYER`, `ENABLE_USER_ACCOUNT` per member | #38 × (1 + members) | ADMIN |
| `TriggerPasswordReset` | `(UserAccountId target, Actor actor)` | `identity.triggerPasswordReset` | `TRIGGER_PASSWORD_RESET` | #38 | ADMIN |
| `UnlockAccount` | `(UserAccountId target, Actor actor)` | `identity.unlockAccount` | `UNLOCK_ACCOUNT` | #38 | ADMIN |
| `ModerateJobPosting` | `(JobPostingId jobPostingId, ModerationDecision decision, String reason, Actor actor)` | SUSPEND → `jobPostings.suspend`; REINSTATE → `jobPostings.reinstate`; **REMOVE** → `findPosting`: status ≠ `SUSPENDED` → 1) `suspend(reason)`, 2) if ACCEPTED `remove(reason)`; status = `SUSPENDED` → `remove` only (G-XQ-42). Creates one `ModerationCase` | `SUSPEND_JOB_POSTING` / `REINSTATE_JOB_POSTING`; REMOVE: `SUSPEND_JOB_POSTING` + `REMOVE_JOB_POSTING` (same correlation ID) | #38 (×2 for REMOVE with suspend) | ADMIN |
| `AdjustMatchingPolicy` | `(int threshold, Map<MatchingFactor, BigDecimal> weights, String reason, Actor actor)` | `matchingPolicy.adjust(weights, threshold, reason, admin)`; `before`/`after` = summaries | `ADJUST_MATCHING_POLICY` (targetId = new version) | #38 | MATCHING_POLICY_OWNER, ADMIN |
| `RollbackMatchingPolicy` | `(int toVersion, String reason, Actor actor)` | `matchingPolicy.rollBack(toVersion, reason, admin)` | `ROLLBACK_MATCHING_POLICY` (targetId = new version) | #38 | MATCHING_POLICY_OWNER, ADMIN |
| `PublishTaxonomyRelease` | `(Actor actor)` | `taxonomy.publishRelease` | `PUBLISH_TAXONOMY_RELEASE` (targetId = version) | #38 | ADMIN |
| `ApprovePartner` / `SetPartnerRecommended` / `SuspendPartner` / `ReinstatePartner` | `(PartnerId id, Actor actor)` (+ `boolean recommended` / `String reason`) | BC-08 `PartnerAdministrationApi` | `APPROVE_PARTNER` / … | #38 | ADMIN |

| Local command / query | Input record | Output | Error codes (HTTP) | Events | Roles |
|---|---|---|---|---|---|
| `UpdateSystemSetting` | `(SettingKey key, String newValue, String reason, Actor actor)` | `Result<AdminActionResult<Void>>` | `BACK_OFFICE_SETTING_NOT_FOUND` (404), `_SETTING_VALUE_INVALID` (400), `_SETTING_CONSTRAINT_VIOLATION` (400), `_SETTING_KEY_INVALID` (400) | #39 + #38 (one transaction) | ADMIN |
| `AddToVerificationQueue` | `(EmployerId employerId, String reason, Instant at)` | `Result<Void>` | — | — | system (#21b) |
| `RemoveFromVerificationQueue` | `(EmployerId employerId)` | `Result<Void>` | — | — | system (#21a) |
| `RecordOwnerEventAudit` | `(AdminAction action, AuditTargetType type, String targetId, AdminId changedBy, String reason, Instant at)` | `Result<Void>` | — (insert-if-absent) | #38 (only if inserted) | system (#18) |
| `RecordOnboardedPartner` | `(PartnerId id, String organizationName, Instant at)` | `Result<Void>` | — | — | system (#34) |
| Query `SearchJobSeekers` | `(String accountStatus, int page, int size, Actor actor)` | `Result<Page<AccountSummary>>` | `BACK_OFFICE_UPSTREAM_UNAVAILABLE` (503) | — | ADMIN |
| Query `SearchEmployers` | `(String status, int page, int size, Actor actor)` | `Result<Page<AccountSummary>>` (company name, status, verification status, member count) | `_UPSTREAM_UNAVAILABLE` (503), `BACK_OFFICE_INVALID_PAGE` (400; BO checks `page ≥ 0`, `1 ≤ size ≤ 100` before calling the reader, CX-05) | — | ADMIN |
| Query `ListAdminFollowUps` | `(FollowUpStatus status /*nullable*/, int page, int size, Actor actor)` | `Result<Page<AdminFollowUpView>>`; `AdminFollowUpView(UUID id, UUID correlationId, String action, UUID targetUserAccountId, UUID adminId, String status, int attempts, Instant nextAttemptAt, String lastErrorCode, Instant createdAt)` | `BACK_OFFICE_INVALID_PAGE` (400) | — | ADMIN (Q-SAGA-03) |
| Query `GetAccessHistory` | `(UserAccountId target, int limit, Actor actor)` | `Result<List<AccessHistoryItem>>` | `_UPSTREAM_UNAVAILABLE` | — | ADMIN |
| Query `ListVerificationQueue` | `(QueueState state /*nullable*/, int page, int size, Actor actor)` | `Result<Page<VerificationQueueItem>>` (oldest first) | — | — | VERIFICATION_OFFICER, ADMIN |
| Query `GetVerificationCase` | `(EmployerId employerId, Actor actor)` | `Result<VerificationCase>` (details + document list) | `BACK_OFFICE_NOT_IN_QUEUE` (404), `_UPSTREAM_UNAVAILABLE` | — | VERIFICATION_OFFICER, ADMIN |
| Query `GetVerificationDocumentUrl` | `(EmployerId employerId, DocumentId documentId, Actor actor)` | `Result<URI>` (BC-05 signed URL, 5 min) | `BACK_OFFICE_NOT_IN_QUEUE` (404), owner `EMPLOYER_DOCUMENT_NOT_FOUND` (404), `_UPSTREAM_UNAVAILABLE` (503) | — | VERIFICATION_OFFICER, ADMIN |
| Query `SearchAuditEntries` | `(AuditFilter filter, int page, int size, Actor actor)`; `AuditFilter(AdminId adminId, AdminAction action, AuditTargetType targetType, String targetId, Instant from, Instant to)` (all nullable) | `Result<Page<AuditEntryView>>` (newest first) | `BACK_OFFICE_INVALID_DATE_RANGE` (400) | — | ADMIN |
| Query `ListSystemSettings` / `GetSystemSetting` | `(Actor actor)` / `(SettingKey key, Actor actor)` | `Result<List<SettingView>>` / `Result<SettingDetailView>` (incl. history) | `_SETTING_NOT_FOUND` (404) | — | ADMIN |
| Query `ListPostingsForModeration` | `(Set<String> statuses, int page, int size, Actor actor)` | `Result<Page<PostingSummary>>` | `_UPSTREAM_UNAVAILABLE` | — | ADMIN |
| Query `GetPostingModerationHistory` | `(JobPostingId id, Actor actor)` | `Result<PostingModerationView>` (BC-07 status history + `ModerationCase`s) | `BACK_OFFICE_POSTING_NOT_FOUND` (404) | — | ADMIN |
| Query `GetMatchingPolicy` | `(Actor actor)` | `Result<MatchingPolicyView>` (active + history) | `_UPSTREAM_UNAVAILABLE` | — | MATCHING_POLICY_OWNER, ADMIN |
| Query `ListOnboardedPartners` | `(int page, int size, Actor actor)` | `Result<Page<OnboardedPartnerEntry>>` | — | — | ADMIN |
| Query `ListPurgeRuns` | `(int limit, Actor actor)` | `Result<List<PurgeRunRow>>` (BC-10 activity retention runs) | `_UPSTREAM_UNAVAILABLE` | — | ADMIN |
| `GenerateAdminReport` (command, because it audits) | `(AdminReportType type, Instant from, Instant to, Actor actor)` | `Result<ReportTable>` | `_INVALID_DATE_RANGE` (400), `BACK_OFFICE_REPORT_NOT_AVAILABLE` (503: SECTOR, INDUSTRY, SYSTEM_METRICS), `_UPSTREAM_UNAVAILABLE` (503) | #38 (`DOWNLOAD_REPORT`) | ADMIN (BC14-Q12) |

**Conditional (only if Appendix C-1 is accepted by BC-01):** `CreateStaffAccount(String email, String mobile, Set<Role> roles, Language preferredLanguage, Actor actor)` → `identity.createStaffAccount(...)`, audit `CREATE_STAFF_ACCOUNT`, role ADMIN. Not built in Phase 1 until BC-01 exposes the method.

---

## §11 Persistence

Schema `back_office`. No cross-schema FKs (all target IDs are plain columns).

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `admin_audit_entry` | `id uuid not null`, `admin_id uuid not null`, `action varchar(48) not null`, `target_type varchar(32) not null`, `target_id varchar(200) not null`, `reason varchar(1000) null`, `before_value jsonb null`, `after_value jsonb null`, `outcome varchar(16) not null`, `owner_error_code varchar(100) null`, `source varchar(16) not null`, `correlation_id uuid not null`, `at timestamptz not null`, `version bigint not null default 0` | `id` | `ix_audit_admin_at (admin_id, at desc)`; `ix_audit_action_at (action, at desc)`; `ix_audit_target (target_type, target_id, at desc)`; `ix_audit_at (at desc)`; `ix_audit_correlation (correlation_id)`; `uq_audit_owner_event (action, target_type, target_id) WHERE source = 'OWNER_EVENT'` |
| `system_setting` | `setting_key varchar(100) not null`, `value_type varchar(16) not null`, `value text not null`, `min_value numeric null`, `max_value numeric null`, `allowed_values text[] null`, `description_ar text not null`, `description_en text not null`, `updated_at timestamptz not null`, `updated_by uuid null`, `version bigint not null` | `setting_key` | — |
| `system_setting_change` | `id uuid not null`, `setting_key varchar(100) not null` (FK → `system_setting`), `old_value text not null`, `new_value text not null`, `changed_by uuid not null`, `reason varchar(1000) null`, `at timestamptz not null` | `id` | `ix_setting_change_key_at (setting_key, at desc)` |
| `moderation_case` | `id uuid not null`, `job_posting_id uuid not null`, `decision varchar(16) not null`, `reason varchar(1000) not null`, `moderator_id uuid not null`, `decided_at timestamptz not null`, `outcome varchar(16) not null`, `owner_error_code varchar(100) null`, `audit_entry_id uuid not null`, `suspend_audit_entry_id uuid null`, `version bigint not null` | `id` | `ix_moderation_case_job (job_posting_id, decided_at desc)` |
| `verification_queue_entry` | `employer_id uuid not null`, `reason varchar(500) null`, `state varchar(16) not null`, `enqueued_at timestamptz not null`, `last_officer_id uuid null`, `last_action_at timestamptz null` | `employer_id` | `ix_vq_state_enqueued (state, enqueued_at)` |
| `onboarded_partner` | `partner_id uuid not null`, `organization_name varchar(200) not null`, `onboarded_at timestamptz not null` | `partner_id` | — |
| `admin_follow_up` (Q-SAGA-03) | `id uuid not null`, `correlation_id uuid not null`, `action varchar(48) not null`, `target_user_account_id uuid not null`, `reason_code varchar(32) null`, `admin_id uuid not null`, `status varchar(8) not null` (`PENDING`, `DONE`, `GAVE_UP`), `attempts int not null default 0`, `next_attempt_at timestamptz not null`, `last_error varchar(100) null` (error code only), `created_at timestamptz not null`, `updated_at timestamptz not null` | `id` | `uq_follow_up (correlation_id, action, target_user_account_id)`; `ix_follow_up_due (next_attempt_at) WHERE status = 'PENDING'`; `ix_follow_up_status (status, created_at)` |
| `outbox`, `inbox` | kernel (Foundations §6.2, §6.3) | | |

**Flyway**
- `V1__admin_audit_entry.sql`: table, indexes, and trigger `trg_admin_audit_entry_immutable BEFORE UPDATE OR DELETE ON admin_audit_entry FOR EACH ROW EXECUTE FUNCTION reject_audit_mutation()` (function raises `audit entries are immutable`), all in schema `back_office` (R23).
- `V2__system_setting.sql`: `system_setting`, `system_setting_change`, the 18 seed rows of §5.2 with AR/EN descriptions.
- `V3__moderation_case.sql`.
- `V4__read_models.sql`: `verification_queue_entry`, `onboarded_partner`.
- `V5__admin_follow_up.sql` (Q-SAGA-03): `admin_follow_up`; `ALTER TABLE verification_queue_entry ADD COLUMN sla_warned_at timestamptz null` (Q-SAGA-05).

Application properties: `jobsite.backoffice.follow-up.retry-interval=PT5M`, `jobsite.backoffice.follow-up.give-up-after=PT24H`, `jobsite.backoffice.verification-sla-working-days=5`, `jobsite.backoffice.verification-age-check-interval=PT15M`.

---

## §12 REST endpoints

Base `/api/v1/admin` (Foundations §3.6). `AdminMfaFilter` returns 403 `COMMON_MFA_REQUIRED` for any administrative actor without MFA. Routed commands: **200** `AdminActionResponse{auditEntryId, outcome: "ACCEPTED", steps[{action, targetId, auditEntryId, outcome, ownerErrorCode?}]}`; first-step owner rejection → problem+json with the owner's `code`, the status of its kind (400/404/409/503), `auditEntryId` and `steps`; follow-up step rejection → 200 with that step `REJECTED` in `steps` (the owner change already happened).

| Method | Path | Role | Request DTO | Response DTO | Success | Errors |
|---|---|---|---|---|---|---|
| GET | `/admin/verification-queue?state&page&size` | VERIFICATION_OFFICER, ADMIN | — | `Page<VerificationQueueItemResponse>` | 200 | 403 |
| GET | `/admin/verification-queue/{employerId}` | VERIFICATION_OFFICER, ADMIN | — | `VerificationCaseResponse` (details, documents) | 200 | 404 `BACK_OFFICE_NOT_IN_QUEUE`; 503 |
| GET | `/admin/verification-queue/{employerId}/documents/{documentId}/url` | VERIFICATION_OFFICER, ADMIN | — | `DocumentUrlResponse{url}` | 200 | 404 `BACK_OFFICE_NOT_IN_QUEUE`, `EMPLOYER_DOCUMENT_NOT_FOUND`; 503 |
| POST | `/admin/verification-queue/{employerId}/approval` | VERIFICATION_OFFICER, ADMIN | — | `AdminActionResponse` | 200 | owner codes (e.g. 409 `EMPLOYER_VERIFICATION_INVALID_TRANSITION`) |
| POST | `/admin/verification-queue/{employerId}/rejection` | VERIFICATION_OFFICER, ADMIN | `ReasonRequest{reason}` | `AdminActionResponse` | 200 | 400 `BACK_OFFICE_REASON_REQUIRED`; owner codes |
| POST | `/admin/verification-queue/{employerId}/contact` | VERIFICATION_OFFICER, ADMIN | `NoteRequest{note}` | `AdminActionResponse` | 200 | owner codes |
| POST | `/admin/verification-queue/{employerId}/return-to-review` | VERIFICATION_OFFICER, ADMIN | — | `AdminActionResponse` | 200 | owner codes (409 `EMPLOYER_VERIFICATION_INVALID_TRANSITION`) |
| POST | `/admin/employers/{employerId}/verification-revocation` | VERIFICATION_OFFICER, ADMIN | `ReasonRequest{reason}` | `AdminActionResponse` | 200 | 400 `BACK_OFFICE_REASON_REQUIRED`; owner codes (409 when not VERIFIED) |
| GET | `/admin/job-seekers?status&page&size` | ADMIN | — | `Page<AccountSummaryResponse>` | 200 | 503 |
| POST | `/admin/job-seekers/{jobSeekerId}/deactivation` | ADMIN | `ReasonRequest` | `AdminActionResponse` (2 steps) | 200 | 400; owner codes |
| POST | `/admin/job-seekers/{jobSeekerId}/reactivation` | ADMIN | — | `AdminActionResponse` (2 steps) | 200 | owner codes |
| GET | `/admin/employers?status&page&size` | ADMIN | — | `Page<EmployerAccountSummaryResponse>` | 200 | 400 `BACK_OFFICE_INVALID_PAGE`; 503 |
| POST | `/admin/employers/{employerId}/deactivation` \| `/ban` \| `/reinstatement` | ADMIN | `ReasonRequest` (not for reinstatement) | `AdminActionResponse` (1 + members steps) | 200 | 400; owner codes |
| POST | `/admin/user-accounts/{userAccountId}/password-reset` | ADMIN | — | `AdminActionResponse` | 200 | owner codes (404 `IDENTITY_ACCESS_ACCOUNT_NOT_FOUND`) |
| POST | `/admin/user-accounts/{userAccountId}/unlock` | ADMIN | — | `AdminActionResponse` | 200 | owner codes |
| GET | `/admin/user-accounts/{userAccountId}/access-history?limit` | ADMIN | — | `List<AccessHistoryItemResponse>` | 200 | 503 |
| GET | `/admin/audit-entries?adminId&action&targetType&targetId&from&to&page&size` | ADMIN | — | `Page<AuditEntryResponse>` | 200 | 400 `BACK_OFFICE_INVALID_DATE_RANGE` |
| (none) | no PUT/PATCH/DELETE on `/admin/audit-entries/**` | — | — | — | — | 405 `COMMON_METHOD_NOT_ALLOWED` |
| GET | `/admin/system-settings` | ADMIN | — | `List<SettingResponse>` | 200 | — |
| GET | `/admin/system-settings/{settingKey}` | ADMIN | — | `SettingDetailResponse` (with history) | 200 | 404 `BACK_OFFICE_SETTING_NOT_FOUND` |
| PUT | `/admin/system-settings/{settingKey}` | ADMIN | `UpdateSettingRequest{value, reason?}` | `AdminActionResponse` | 200 | 400 `_SETTING_VALUE_INVALID`, `_SETTING_CONSTRAINT_VIOLATION`, `_SETTING_KEY_INVALID`; 404 |
| GET | `/admin/job-postings?status&page&size` | ADMIN | — | `Page<PostingSummaryResponse>` | 200 | 503 |
| GET | `/admin/job-postings/{jobPostingId}/moderation-history` | ADMIN | — | `PostingModerationResponse` | 200 | 404 `BACK_OFFICE_POSTING_NOT_FOUND` |
| POST | `/admin/moderation-cases` | ADMIN | `ModerationRequest{jobPostingId, decision, reason}` | `ModerationCaseResponse{moderationCaseId, auditEntryId, outcome, steps}` | 201 + `Location` | 400 `_REASON_REQUIRED`, `_REASON_TOO_LONG`; owner codes (409 `JOB_POSTING_INVALID_TRANSITION`, 404) |
| GET | `/admin/matching-policy` | MATCHING_POLICY_OWNER, ADMIN | — | `MatchingPolicyResponse` | 200 | 503 |
| PUT | `/admin/matching-policy` | MATCHING_POLICY_OWNER, ADMIN | `AdjustMatchingPolicyRequest{threshold (int 0–100), weights{SKILLS,…}, reason}` | `AdminActionResponse` (+ `version`) | 200 | 400 `_REASON_REQUIRED`; owner codes |
| POST | `/admin/matching-policy/rollback` | MATCHING_POLICY_OWNER, ADMIN | `RollbackRequest{toVersion, reason}` | `AdminActionResponse` (+ `version`) | 200 | 400 `_REASON_REQUIRED`; owner codes (404 `MATCHING_POLICY_VERSION_NOT_FOUND`, 409 `MATCHING_ROLLBACK_TARGET_ACTIVE`) |
| POST | `/admin/taxonomy-releases` | ADMIN | — | `AdminActionResponse` (+ `taxonomyVersion`) | 200 | owner codes (409 `TAXONOMY_CHANGE_SET_EMPTY`) |
| GET | `/admin/partners?status&page&size` | ADMIN | — | `Page<PartnerSummaryResponse>` | 200 | 503 |
| POST | `/admin/partners/{partnerId}/approval` \| `/recommendation` \| `/suspension` \| `/reinstatement` | ADMIN | `{recommended}` / `ReasonRequest` as needed | `AdminActionResponse` | 200 | owner codes |
| GET | `/admin/compliance/purge-runs?limit` | ADMIN | — | `List<PurgeRunResponse>` | 200 | 503 |
| GET | `/admin/follow-ups?status&page&size` | ADMIN | — | `Page<AdminFollowUpResponse>` | 200 | 400 `BACK_OFFICE_INVALID_PAGE`; 403 (Q-SAGA-03) |
| GET | `/admin/reports/{reportType}?from&to` | ADMIN | `Accept: text/csv` or `application/json` | CSV file (`Content-Disposition: attachment`) or `ReportTableResponse` | 200 | 400 `_INVALID_DATE_RANGE`; 406; 503 `BACK_OFFICE_REPORT_NOT_AVAILABLE` |

---

## §13 Test cases

### §13.1 Unit (domain) — `T-BC14-U##`

| ID | Given | When | Then |
|---|---|---|---|
| T-BC14-U01 | valid fields | `AdminAuditEntry.record` | all fields set incl. `correlationId`; `AdminActionAudited` raised; class exposes no mutator (reflection check) |
| T-BC14-U02 | outcome REJECTED without owner code / ACCEPTED with code | `record` | `IllegalArgumentException` (bug guard) |
| T-BC14-U03 | INTEGER setting 0–100 = 70 | `change("85")` | value 85; history +1 (old 70, new 85); event raised |
| T-BC14-U04 | same | `change("101")` / `change("abc")` | `_SETTING_CONSTRAINT_VIOLATION` / `_SETTING_VALUE_INVALID`; no history |
| T-BC14-U05 | same value | `change("70")` | success, no history, no event |
| T-BC14-U06 | BOOLEAN (`identity-access.password-require-symbol` = false) / DURATION / allowed-values STRING settings | `change("TRUE")`, `change("yes")`, … | BOOLEAN canonical `true`; `"yes"` → `_SETTING_VALUE_INVALID`; others as specified |
| T-BC14-U07 | reason blank / 1001 chars / "ok" | `ReasonPolicy.requireReason` | `_REASON_REQUIRED` / `_REASON_TOO_LONG` / success trimmed |
| T-BC14-U08 | `ModerationCase.decide(SUSPEND, "")` | decide | `_REASON_REQUIRED` |
| T-BC14-U09 | case with outcome recorded | `recordOutcome` again | `IllegalStateException` |
| T-BC14-U10 | actor ADMIN mfa=false / VERIFICATION_OFFICER for `SUSPEND_JOB_POSTING` / VERIFICATION_OFFICER for `REVOKE_EMPLOYER_VERIFICATION` mfa=true / MATCHING_POLICY_OWNER for `ADJUST_MATCHING_POLICY` mfa=true | `AdminAccessPolicy.check` | `COMMON_MFA_REQUIRED` / forbidden / success / success |
| T-BC14-U11 | `SettingKey.of("Bad Key")` / `SettingKey.of("unknown-module.x")` / `SettingKey.of("identity-access.x")` | of | `BACK_OFFICE_SETTING_KEY_INVALID` ×2 / success |
| T-BC14-U12 | REMOVE case | `recordSuspendStep` twice | second call `IllegalStateException` |

### §13.2 Application (acceptance) — `T-BC14-A##`

Fakes for every port in §9.2 (configurable to return success or a given owner `Error`), recording call order.

| ID | Given | When | Then |
|---|---|---|---|
| T-BC14-A01 | fake EMP approve → success | `ApproveEmployerVerification` | result ACCEPTED; 1 audit entry (officer, action, employerId, at); #38 recorded; port received `UserAccountId` = officer |
| T-BC14-A02 | fake EMP approve → `Error.invalidState("EMPLOYER_VERIFICATION_INVALID_TRANSITION")` | same | result REJECTED with that code; audit entry stored with outcome REJECTED; #38 recorded; **not rolled back** |
| T-BC14-A03 | blank reason | `RejectEmployerVerification` | `BACK_OFFICE_REASON_REQUIRED`; owner not called; no audit |
| T-BC14-A04 | #21b for E | subscriber | queue has E PENDING with reason; same envelope again → still one entry |
| T-BC14-A05 | E in queue | #21a for E | queue empty |
| T-BC14-A06 | E in queue; reject ACCEPTED / markContacted ACCEPTED | commands | E removed (BC-05 publishes #49, not BO) / E state CONTACTED |
| T-BC14-A07 | fakes JSP deactivate + IAM disable succeed | `DeactivateJobSeeker(S, "spam")` | JSP called with reason; then IAM `disableUserAccount(UserAccountId(S), admin, "DEACTIVATED_BY_ADMIN")`; 2 audit entries with one correlation ID; 2× #38 |
| T-BC14-A08 | fake EMP ban success; `memberAccounts(E)` = [O, R] | `BanEmployer` | EMP ban called; IAM disable for O then R with `"BANNED"`; 3 audit entries; 3× #38 |
| T-BC14-A09 | `TriggerPasswordReset` / `UnlockAccount` success | commands | IAM called with admin ID; audited |
| T-BC14-A10 | `GetAccessHistory` | query | IAM list passed through |
| T-BC14-A11 | setting `identity-access.session-timeout-minutes` = 30 | `UpdateSystemSetting("45", reason)` | stored 45; history old 30/new 45; audit `before="30"`, `after="45"`; outbox order: #39 `SystemSettingChanged(key, "45", adminId)` then #38 |
| T-BC14-A12 | invalid value | `UpdateSystemSetting("1000")` | `_SETTING_CONSTRAINT_VIOLATION`; no audit, no events |
| T-BC14-A13 | `SystemSettingReader.find(key)` after A11 | query | value "45" |
| T-BC14-A14 | fake JP suspend success | `ModerateJobPosting(J, SUSPEND, "fraud")` | JP `suspend(J, admin, "fraud")`; `ModerationCase` ACCEPTED; audit `SUSPEND_JOB_POSTING`; #38 |
| T-BC14-A15 | reason missing | `ModerateJobPosting(REMOVE, " ")` | `_REASON_REQUIRED`; JP not called |
| T-BC14-A16 | fake JP reinstate → `JOB_POSTING_INVALID_TRANSITION` | `ModerateJobPosting(REINSTATE)` | case + audit REJECTED with code |
| T-BC14-A17 | 5 audit entries (2 admins, 3 actions, dates) | `SearchAuditEntries` by admin / action / target / date range | exact subsets, newest first; `from > to` → `_INVALID_DATE_RANGE` |
| T-BC14-A18 | fake MR adjust → `Result.success(7)` | `AdjustMatchingPolicy(60, weights, "season")` | port called with `int` 60 and reason "season"; audit targetId "7", before/after summaries; then #18 (version 7, changedBy admin) delivered → no second audit entry |
| T-BC14-A19 | #18 for version 8 not caused by BO | subscriber | one `OWNER_EVENT` audit entry; redelivery → none |
| T-BC14-A20 | fake MR rollBack → `Result.success(9)` | `RollbackMatchingPolicy(5, "revert")` | MR `rollBack(5, "revert", admin)`; audited targetId "9"; blank reason → `_REASON_REQUIRED`, MR not called |
| T-BC14-A21 | fake TAX publish → version 4 | `PublishTaxonomyRelease` | audited with targetId "4" |
| T-BC14-A22 | fake ACT counts; fake JP `countPublished(REGION)` = [WEST_BANK 10, GAZA 4] | `GenerateAdminReport(REGISTRATIONS / TOP_SEARCHES / POSTINGS_BY_REGION / POSTINGS_BY_SECTOR / SYSTEM_METRICS)` | rows from ACT / topSearches / 2 region rows; SECTOR and SYSTEM_METRICS → 503 `BACK_OFFICE_REPORT_NOT_AVAILABLE`; audit `DOWNLOAD_REPORT` only for generated reports |
| T-BC14-A23 | actor without MFA | any routed command / query | `COMMON_MFA_REQUIRED`; no owner call |
| T-BC14-A24 | #34 `PartnerOnboarded(P, organizationName "Org")` | subscriber | onboarded partner listed with organizationName; redelivery idempotent |
| T-BC14-A25 | fake BC-08 approve success | `ApprovePartner` | audited |
| T-BC14-A26 | fake JSP reader with 3 seekers (2 ACTIVE); fake EMP admin reader with 2 employers | `SearchJobSeekers(status=ACTIVE)`, `SearchEmployers(null)` | 2 seekers with account status; 2 employers with status, verification status, member count; reader UNAVAILABLE → `BACK_OFFICE_UPSTREAM_UNAVAILABLE` |
| T-BC14-A27 | fake JP admin reader: postings in ACTIVE/PAUSED/SUSPENDED, status history for J; one `ModerationCase` for J | `ListPostingsForModeration({ACTIVE, SUSPENDED})`, `GetPostingModerationHistory(J)` | filtered list; history = JP status changes + the moderation case |
| T-BC14-A28 | VERIFIED employer E; fake EMP revoke success | `RevokeEmployerVerification(E, "registry mismatch")` by VERIFICATION_OFFICER V | `revokeVerification(E, UserAccountId(V), "registry mismatch")`; audit `REVOKE_EMPLOYER_VERIFICATION`; #38. Blank reason → `_REASON_REQUIRED`, EMP not called. Owner `EMPLOYER_INVALID_TRANSITION` → REJECTED audited |
| T-BC14-A29 | E in queue CONTACTED; fake `returnToManualReview` success / `EMPLOYER_VERIFICATION_INVALID_TRANSITION` | `ReturnToManualReview(E)` | queue PENDING, audit `RETURN_EMPLOYER_TO_MANUAL_REVIEW` / queue unchanged, audit REJECTED |
| T-BC14-A30 | BANNED employer E with members [O, R]; fake reinstate success | `ReinstateEmployer(E)` | EMP `reinstate` then IAM `enableUserAccount` for O and R; 3 audit entries, one correlation ID; no posting call (postings not resumed, G-EV-04) |
| T-BC14-A31 | fake EMP ban → `EMPLOYER_INVALID_TRANSITION` | `BanEmployer` | 1 REJECTED audit entry; IAM not called; `memberAccounts` not called |
| T-BC14-A32 | ban accepted; IAM disable for R → `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE` | `BanEmployer` | O disabled; R step audited REJECTED; result 200 with `steps` showing R REJECTED; retry → O disable idempotent success, R disabled |
| T-BC14-A33 | posting J ACTIVE; fake suspend success, remove success | `ModerateJobPosting(J, REMOVE, "illegal")` | call order `suspend(J, admin, "illegal")` → `remove(J, admin, "illegal")`; one `ModerationCase` (REMOVE, ACCEPTED, `suspendAuditEntryId` set); 2 audit entries (`SUSPEND_JOB_POSTING`, `REMOVE_JOB_POSTING`, same correlation ID); 2× #38 |
| T-BC14-A34 | posting J already SUSPENDED | `ModerateJobPosting(J, REMOVE, "illegal")` | only `remove` called; 1 audit entry; `suspendAuditEntryId` null |
| T-BC14-A35 | posting J ACTIVE; fake suspend → `JOB_POSTING_INVALID_TRANSITION` | `ModerateJobPosting(J, REMOVE, …)` | `remove` not called; case REJECTED with code; 1 audit entry |
| T-BC14-A36 | fake EMP `documentUrl(E, D, V)` → URI; E in queue | `GetVerificationDocumentUrl(E, D)` | URI returned; officer passed as `UserAccountId`; E not in queue → `BACK_OFFICE_NOT_IN_QUEUE` |
| T-BC14-A37 | fake BC-10 `recentRuns(10)` → 2 runs | `ListPurgeRuns(10)` | 2 rows with status and counts |
| T-BC14-A38 | seeker S; fake JSP reactivate success | `ReactivateJobSeeker(S)` | JSP `reactivate` (→ #48 by BC-04) then IAM `enableUserAccount(UserAccountId(S))`; 2 audit entries |
| T-BC14-A39 | employer E with members [O, R]; IAM double fails for R (`IDENTITY_ACCESS_PROVIDER_UNAVAILABLE`) | `BanEmployer(E)` | O disabled; R step audited REJECTED; exactly one `admin_follow_up` PENDING for (correlationId, DISABLE_USER_ACCOUNT, R) with `nextAttemptAt = now + 5 min`; a second failure of the same step does not add a row (T-SAGA-ModerationAction-05) |
| T-BC14-A40 | PENDING follow-up for R; IAM double recovers; variant: still failing at `createdAt + 24h` (fixed `Clock`) | `AdminFollowUpRetrier.run()` | R disabled; follow-up DONE; one audit entry ACCEPTED (`DISABLE_USER_ACCOUNT`, original admin, original `correlationId`) and one #38; variant: `GAVE_UP`, one ERROR log, listed by `ListAdminFollowUps(GAVE_UP)` (T-SAGA-ModerationAction-06) |
| T-BC14-A41 | PENDING follow-up with `nextAttemptAt` in the future; one DONE | retrier run | no IAM call for either; `attempts` unchanged |
| T-BC14-A42 | #21b for E at `t0`, #21b for E2 at `t0 + 1d`; fixed clock at `t0 + 5 working days − 1 min`, then `+ 2 min`, then later again; then an accepted reject for E | `VerificationQueueAgeMonitor.run()` each time | gauge = age of E's entry; no WARN before the SLA; exactly one WARN for E after it (none repeated on later runs); after E leaves the queue the gauge = age of E2 (Q-SAGA-05; T-SAGA-EmployerVerification-08) |
| T-BC14-A43 | entry enqueued Thursday 16:00 | monitor at the next Wednesday 15:59 / Thursday 16:01 (Friday and Saturday are not working days) | no WARN / one WARN (5 working days, Sunday–Thursday) |
| T-BC14-A44 | `ListAdminFollowUps(GAVE_UP)` as ADMIN; as VERIFICATION_OFFICER | query | ADMIN: the given-up rows (IDs, action, attempts, `lastError` code only); officer: `COMMON_FORBIDDEN` |

### §13.3 Integration (Testcontainers PostgreSQL) — `T-BC14-I##`

| ID | Scenario | Expected |
|---|---|---|
| T-BC14-I01 | Flyway from empty | tables, trigger, outbox/inbox; exactly 18 seed settings: the 17 `identity-access.*` keys of BC-01 §11 with the same types/ranges/defaults (5 BOOLEAN; `identity-access.deletion-contact-grace-minutes` = 60) + `cv-job-analysis.low-confidence-threshold` = 70; no `notification.*` key; every key has AR + EN description; R24 passes |
| T-BC14-I02 | `UPDATE` / `DELETE` on `admin_audit_entry` via JDBC | both fail with the trigger exception; row unchanged |
| T-BC14-I03 | Routed command with stub owner rejecting | audit row + outbox #38 committed; HTTP response = owner code + status + `auditEntryId` |
| T-BC14-I04 | `UpdateSystemSetting` success | `system_setting`, `system_setting_change`, `admin_audit_entry`, 2 outbox rows in one transaction; forced failure → none |
| T-BC14-I05 | Inbox dedupe: #21b twice | one queue row |
| T-BC14-I06 | REST: every `/admin/**` endpoint: no auth 401, wrong role 403, admin without MFA 403 `COMMON_MFA_REQUIRED`, success 200 | as listed |
| T-BC14-I07 | `GET /admin/reports/REGISTRATIONS` with `Accept: text/csv` | `text/csv`, attachment header, header row + data rows, UTF-8 BOM |
| T-BC14-I08 | `PUT`/`DELETE` on `/admin/audit-entries/{id}` | 405 |
| T-BC14-I09 | Audit search on 10 000 rows by admin + date | uses `ix_audit_admin_at` (EXPLAIN), < 500 ms |
| T-BC14-I10 | K-47 with real `TransactionalCommandBus` and a test owner module whose handler commits a row in its own schema and then returns `Failure`, and a second variant where BO's transaction is forced to roll back after the owner call | variant 1: owner row absent (owner rolled back), BO audit row REJECTED present; variant 2: owner row present (own committed transaction), BO audit absent and an ERROR log line with the correlation ID (accepted risk, G-XQ-20) |
| T-BC14-I11 | `GET /admin/reports/POSTINGS_BY_SECTOR` | 503 problem+json `BACK_OFFICE_REPORT_NOT_AVAILABLE`; no audit row |
| T-BC14-I12 | two retrier instances concurrently over 3 due follow-ups | each follow-up attempted once per run (`FOR UPDATE SKIP LOCKED`); unique key `uq_follow_up` rejects a duplicate PENDING row |

---

## §14 Acceptance

### §14.1 Worked slice — `ModerateJobPosting(REMOVE)` end to end (EM §4.6, G-XQ-42)

1. **Endpoint.** `POST /api/v1/admin/moderation-cases` `{jobPostingId, decision: "REMOVE", reason}` → `ModerationController.create` (`@PreAuthorize("hasRole('ADMIN')")`, MFA filter passed) → `commandBus.send(new ModerateJobPosting(JobPostingId.of(...), REMOVE, reason, currentUser.actor()))`.
2. **Handler** `ModerateJobPostingHandler.handle(cmd)` (BO transaction, top-level `send`):
   1. `AdminAccessPolicy.check(actor, REMOVE_JOB_POSTING)` → MFA + ADMIN.
   2. `ModerationCase.decide(ModerationCaseId.newId(ids), job, REMOVE, reason, AdminId.forUserAccount(actor.userAccountId()), now)` → fails on blank reason.
   3. `jobPostings.findPosting(job)` (nested `ask`, read-only) → not found → `BACK_OFFICE_POSTING_NOT_FOUND`; status ≠ `SUSPENDED` → suspend step needed.
   4. `AdminActionChain.run([suspend step, remove step])` with one `correlationId`.
3. **Owner calls.** Step 1: `JobPostingModerationAdapter.suspend` → BC-07 `JobPostingModerationApi.suspend(...)`; BC-07 runs `SuspendJobPosting` in **its own** transaction (K-47 REQUIRES_NEW), commits `SUSPENDED` and `JobSuspended` (#28) into `job_posting.outbox`. BO records audit entry `SUSPEND_JOB_POSTING` ACCEPTED and `case.recordSuspendStep(auditId1)`. Step 2: `remove(...)` → BC-07 commits `REMOVED`/archived in its own transaction (BC-07 emits its own events). BO records `REMOVE_JOB_POSTING` ACCEPTED.
4. **Aggregates.** `case.recordOutcome(ACCEPTED, null, auditId2)`.
5. **Repository + outbox.** `auditEntries.save(e1, e2)`; `moderationCases.save(case)`; two `ModerationActionRecorded` rows → `back_office.outbox`, same BO transaction.
6. **Response.** `201 Created`, `Location: /api/v1/admin/moderation-cases/{id}`, body `{moderationCaseId, auditEntryId: auditId2, outcome: "ACCEPTED", steps: [suspend, remove]}`. JD/MR/NTF/APP react to #28 (BC-13 closes open applications).

### §14.2 Acceptance criteria

| AC | Testable statement | Tests | Trace |
|---|---|---|---|
| AC-BC14-01 | A verification officer sees the queue of employers waiting for manual verification (added on #21b, removed on #21a / accepted reject), oldest first, and can open one case with its submitted details and documents (signed URL per document). | A04, A05, A06, A36, I05 | US-31 AC1 |
| AC-BC14-02 | The officer can approve, reject with a mandatory reason, mark as contacted, or return a contacted case to manual review; each is sent to BC-05 and the outcome returned. | A01, A02, A03, A06, A29 | US-31 AC2 |
| AC-BC14-03 | An accepted approval/rejection is applied by BC-05, which publishes #21a / #49 (BC-15 notifies the employer, with the reason for #49); BO only routes and reports the owner's outcome. | A01, A06 | US-31 AC3 (notification BC-05/BC-15, G-EV-02) |
| AC-BC14-04 | Every officer decision, accepted or rejected by the owner, produces one audit entry and one #38. | A01, A02, A28, A29, I03 | US-31 AC4 |
| AC-BC14-05 | An admin can list/search job seekers and employers with account status. | A26 | US-52 AC1 |
| AC-BC14-06 | An admin can deactivate/reactivate a seeker and deactivate/ban/reinstate an employer with a reason (where required), and trigger a password reset; each step is routed and audited. | A07, A08, A09, A30, A38 | US-52 AC2 |
| AC-BC14-07 | After the owner accepts, deactivating/banning disables the affected IAM accounts (the seeker, or every employer member) and reactivating/reinstating re-enables them; an owner rejection triggers no IAM call; a failed IAM step is audited and reported and can be retried. | A07, A08, A30, A31, A32, A38 | US-52 AC4; G-XQ-11 |
| AC-BC14-08 | An admin can trigger a password reset or unlock an account through BC-01. | A09 | US-53 AC1 |
| AC-BC14-09 | An admin can view a user's recent login and lockout history. | A10 | US-53 AC2 |
| AC-BC14-10 | Every recovery action is audited (#38). | A09 | US-53 AC3 |
| AC-BC14-11 | Each audit entry records admin, action, target type/id, time, reason (if given), outcome and correlation ID. | U01, A01 | US-54 AC1 |
| AC-BC14-12 | Audit entries cannot be changed or deleted: no API exists (405) and the database rejects UPDATE/DELETE. | U01, I02, I08 | US-54 AC2 |
| AC-BC14-13 | The audit log can be filtered by admin, action type, target and date range. | A17, I09 | US-54 AC3 |
| AC-BC14-14 | An admin can list and update settings; invalid values (incl. BOOLEAN) are rejected by type and constraints; every Phase 1 system-setting key (17 `identity-access.*`, 1 `cv-job-analysis.*`) is seeded with its default. | U03, U04, U06, U11, A11, A12, I01 | US-55 AC1; G-XQ-15 |
| AC-BC14-15 | A setting change is published as `SystemSettingChanged` (#39) and readable at once through `SystemSettingReader`, with no deployment. | A11, A13, I04 | US-55 AC2 |
| AC-BC14-16 | Every setting change is audited with old and new values. | A11 | US-55 AC3 |
| AC-BC14-17 | An admin can list active and inactive postings and see a posting's status history and moderation cases. | A27 | US-57 AC1 |
| AC-BC14-18 | Suspend and remove require a reason; a moderation case is created; remove suspends first when the posting is not yet suspended (two audited owner calls, one case) and never calls remove after a rejected suspend. | A14, A15, A33, A34, A35, U08 | US-57 AC2; G-XQ-42 |
| AC-BC14-19 | A suspension is applied by BC-07 (`Suspended`, #28); only BO can send reinstate. | A14, A16 | US-57 AC3 (effects owned by BC-07/12/11/15/13) |
| AC-BC14-20 | Every moderation action step is audited, including owner rejections. | A14, A16, A33, A35 | US-57 AC4 |
| AC-BC14-21 | Fixed reports exist for registrations, top searches, job interactions and published postings by governorate, region, occupation, contract type and source; postings by sector/industry and system metrics return 503 `BACK_OFFICE_REPORT_NOT_AVAILABLE`. | A22, I11 | US-58 AC1; G-XQ-10 |
| AC-BC14-22 | Each report accepts a date range and downloads as CSV. | A22, I07 | US-58 AC2 |
| AC-BC14-23 | Only ADMIN with MFA can generate reports (401/403 otherwise). | A23, I06 | US-58 AC3 |
| AC-BC14-24 | A matching policy owner can set the threshold (integer) and the six factor weights with a reason through BC-11 `MatchingPolicyAdminApi`. | A18 | US-59 AC1, AC2; XR-20 |
| AC-BC14-25 | Every matching policy change and rollback is audited once (command or #18), and rollback to a previous version with a reason is routed to BC-11. | A18, A19, A20 | US-59 AC4 |
| AC-BC14-26 | Every administrative endpoint requires MFA (403 `COMMON_MFA_REQUIRED`) and an allowed role. | U10, A23, I06 | NFR-22; XR-39 |
| AC-BC14-27 | A verification officer or admin can revoke an employer's verification with a mandatory reason; the command passes the acting staff `UserAccountId` to BC-05, which publishes #50 (badge removal BC-12, notice BC-15); the action is audited. | A28, U10 | US-32 AC3; G-EV-03 |
| AC-BC14-28 | Each owner call of an admin action runs in the owner's own transaction (K-47): an owner failure never rolls back BO's audit entry, and a BO failure after the owner committed loses only the audit entry (logged at ERROR). | I10, A02 | G-XQ-20 |
| AC-BC14-29 | An admin can view recent activity-retention purge runs (compliance evidence). | A37 | US-81 AC3 (BC-10 owns the purge); XR-44 |
| AC-BC14-30 | A failed IAM follow-up after an accepted deactivate/ban/reinstate/reactivate is retried automatically every 5 minutes for 24 hours and audited on success; after 24 hours it is marked given up, logged at ERROR and listed at `GET /api/v1/admin/follow-ups?status=GAVE_UP`. | A39, A40, A41, A44, I12 | US-52 AC2, AC4; G-XQ-11; Q-SAGA-03 |
| AC-BC14-31 | The verification queue exposes the age of its oldest open case as a metric and logs one WARN per case that waits longer than 5 working days; no case is decided automatically. | A42, A43 | US-31; Q-SAGA-05 |

---

## Appendix A — Open questions

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC14-Q01 | Transaction boundary for synchronous admin commands (nested owner send inside BO's transaction). | DEFAULTABLE (G1, architect) | Nested sends `REQUIRES_NEW`; BO audits after the owner returns; accepted crash risk | Foundations K-41, all routed commands | **Resolution: G-XQ-20 / XR-29** — Foundations K-47 (nested send REQUIRES_NEW, nested ask read-only join); §7, AC-BC14-28, T-BC14-I10. Closed. |
| BC14-Q02 | Audit `outcome`; #38 lacks `auditEntryId`/`outcome`. | DEFAULTABLE (G2) | Add them | §5.1, §8.1 | **Resolution: G-XQ-08** — `auditEntryId`, `outcome` are #38 version 1 fields. Closed. |
| BC14-Q03 | No BC-05 admin search reader and no member-account lookup; no IAM disable on deactivate/ban. | DEFAULTABLE (G2) | BC-05 reader + member IDs; BO disables/enables IAM after the owner accepts | `EmployerAdminPort`, `IdentityAdminPort` | **Resolution: XR-14, XR-16, G-XQ-09, G-XQ-11** — `EmployerAdminReader.search`, `EmployerMembershipReader.memberUserAccountIds`; BO disables/enables per member / per seeker. Closed. |
| BC14-Q04 | No source for "postings by sector, region, industry"; "system metrics" undefined. | DEFAULTABLE (G2) | BC-07 counts; 503 for types without a source | `AdminReportService` | **Resolution: G-XQ-10 / XR-17** — BC-07 `countPublished` (GOVERNORATE, REGION, OCCUPATION, CONTRACT_TYPE, POSTING_SOURCE); SECTOR, INDUSTRY, SYSTEM_METRICS → 503 `BACK_OFFICE_REPORT_NOT_AVAILABLE` (BC-07 C-1). Top searches unsplit. Closed. |
| BC14-Q05 | US-52 AC3 / FR-38 "add and manage core entities". | DEFAULTABLE (G0) | "Manage" = routed commands; admin create/edit deferred | US-52 AC3 | **Resolution: G-HQ-06** — accepted; admin create/edit stays a gap. Closed. |
| BC14-Q06 | Which system settings exist, with which constraints and defaults? | DEFAULTABLE (G0) | Seed of §5.2 | §5.2 | **Resolution: G-XQ-15 / XR-26** — 17 `identity-access.*` keys (BC-01 §11) + `cv-job-analysis.low-confidence-threshold`; module-folder prefix enforced; `notification.*` not seeded (BC-15 uses application properties). Closed. |
| BC14-Q07 | BC-07 has no posting list by status or status history. | DEFAULTABLE (G2) | BC-07 `JobPostingAdminReader` | `JobPostingModerationPort` | **Resolution: G-XQ-10 / XR-17** — BC-07 `JobPostingAdminReader.list`, `statusHistory`. Closed. |
| BC14-Q08 | Is `AdminId.value` the admin's `userAccountId`? | DEFAULTABLE (G0) | Yes | all BO commands | **Resolution: G-XQ-12** — yes; `AdminId.forUserAccount`. Closed. |
| BC14-Q09 | No BC-05 signed URL for verification documents. | DEFAULTABLE (G2) | `EmployerVerificationReader.documentUrl` | `VerificationOfficerPort` | **Resolution: G-XQ-10 / XR-16** — adopted; query `GetVerificationDocumentUrl`. Closed. |
| BC14-Q10 | US-61 live login dashboard. | DEFAULTABLE (G0) | Out of Phase 1 until MoL confirms | US-61 | **Resolution: G-EV-07** — US-61 deferred; if confirmed, BC-01 `SessionReader` + a BO read-only query. Closed for Phase 1. |
| BC14-Q11 | BC-11 policy API name; TD `ApproveAccount` mapping. | DEFAULTABLE (G2) | Port of §9.2; "approve account" = employer verification approval | `MatchingPolicyPort` | **Resolution: §G.5 / XR-20** — port aligned to `MatchingPolicyAdminApi`; approve account = US-31 approval. Closed. |
| BC14-Q12 | US-58 AC3: which roles besides ADMIN may generate reports? | DEFAULTABLE | ADMIN only | reports | **Resolution: §G.4 (accepted default).** Closed. |
| BC14-Q13 | US-31 AC3: rejection notice has no event. | DEFAULTABLE (G2) | Resolve in BC-05 | US-31 AC3 | **Resolution: G-EV-02** — BC-05 publishes #49 on reject; BC-15 notifies with the reason; BO unchanged. Closed. |

No BLOCKING question remains.

---

## Appendix B — Traceability

| Story AC | Package AC | Notes |
|---|---|---|
| US-31 AC1 | AC-BC14-01, AC-BC14-31 | document URLs via BC-05 `documentUrl` (XR-16); queue age warning (Q-SAGA-05) |
| US-31 AC2 | AC-BC14-02 | incl. return to manual review (XR-28) |
| US-31 AC3 | AC-BC14-03 | state change BC-05; rejection notice via #49 → BC-15 (G-EV-02) |
| US-31 AC4 | AC-BC14-04 | |
| US-32 AC3 | AC-BC14-27 | revocation routed by BO; #50 by BC-05; badge BC-12; notice BC-15 (G-EV-03) |
| US-52 AC1 | AC-BC14-05 | |
| US-52 AC2 | AC-BC14-06 | "approve" = US-31 approval (BC14-Q11) |
| US-52 AC3 | gap: admin create/edit of core entities deferred (G-HQ-06) | "manage" = routed commands |
| US-52 AC4 | AC-BC14-07, AC-BC14-30 | G-XQ-11; automatic follow-up retry (Q-SAGA-03) |
| US-53 AC1 | AC-BC14-08 | |
| US-53 AC2 | AC-BC14-09 | |
| US-53 AC3 | AC-BC14-10 | |
| US-54 AC1 | AC-BC14-11 | |
| US-54 AC2 | AC-BC14-12 | |
| US-54 AC3 | AC-BC14-13 | |
| US-55 AC1 | AC-BC14-14 | seed per G-XQ-15 |
| US-55 AC2 | AC-BC14-15 | consumers' reload is in BC-01, BC-09 |
| US-55 AC3 | AC-BC14-16 | |
| US-57 AC1 | AC-BC14-17 | |
| US-57 AC2 | AC-BC14-18 | remove = suspend + remove (G-XQ-42) |
| US-57 AC3 | AC-BC14-19 | `Suspended` rules: BC-07; search/recommendation removal: BC-12/BC-11; employer notice: BC-15; application closure: BC-13 |
| US-57 AC4 | AC-BC14-20 | |
| US-58 AC1 | AC-BC14-21 | sector/industry/system metrics unavailable (G-XQ-10) |
| US-58 AC2 | AC-BC14-22 | Excel: CSV opens in Excel (UTF-8 BOM) |
| US-58 AC3 | AC-BC14-23 | |
| US-58 AC4 | — (note only: custom builder/BI is Phase 2; nothing to build) | |
| US-59 AC1 | AC-BC14-24 | owner BC-11 |
| US-59 AC2 | AC-BC14-24 | owner BC-11 |
| US-59 AC3 | gap for BC-14: re-ranking and background recalculation are BC-11 behaviour | traced in BC-11 package |
| US-59 AC4 | AC-BC14-25 | versioning owned by BC-11 |
| US-61 AC1 | **deferred (G-EV-07)** | |
| US-61 AC2 | **deferred (G-EV-07)** | |
| US-61 AC3 | **deferred (G-EV-07)** | |
| US-81 AC3 (BC-10 story) | AC-BC14-29 | compliance view of purge runs (XR-44) |
| NFR-22 | AC-BC14-26 | |

---

## Appendix C: Revision notes for the orchestrator

| ID | Note | Owner to act |
|---|---|---|
| C-1 | **Staff account creation is not audited in BO.** G-XQ-13 says ADMIN creates staff accounts; BC-01 implements this as its own endpoint `POST /api/v1/admin/staff-accounts` (and role assign/revoke, incl. granting `PARTNER`, BC-08 C-1), audited only in the BC-01 access log. `IdentityProvider` has no `createStaffAccount`, so BO cannot route it and no #38 / `AdminAuditEntry` is written, although US-54 AC1 asks that admin actions be in the admin audit log. Options: (a) accept the BC-01 access log as the audit for identity administration; (b) BC-01 adds `Result<UserAccountId> createStaffAccount(...)` and admin `assignRole`/`revokeRole` routing via BO, and BO adds the conditional `CreateStaffAccount` (§10) plus `ASSIGN_ROLE`/`REVOKE_ROLE` actions. BC-14 assumes (a) until decided. | Orchestrator / human; BC-01 if (b) |
| C-2 | BC-11 is not yet revised: its `MatchingPolicyAdminApi` still returns `PolicyChangeOutcome`. BC-14's port assumes the XR-02/XR-20 shape `Result<Integer>`; until BC-11 changes, only the BC-14 adapter maps. Weight map keys: BC-14 sends the `MatchingFactor` names (`SKILLS`, …); BC-11 must accept exactly these as criterion names. | BC-11 reviser |
| C-3 | Multi-step admin actions (ban/deactivate/reinstate + per-member IAM calls; remove = suspend + remove) are not atomic across modules (K-47). A follow-up failure leaves e.g. a banned employer whose member can still log in until the retry succeeds. Since Phase 5 (P3-PH5-B1) one failing member never blocks the other members, and every UNAVAILABLE member step is stored as its own `AdminFollowUp` for automatic retry. A failed member LOOKUP (`memberAccounts`) is still only logged: there is no row to retry (known gap, RUNBOOK). BO reports the failed step; no automatic retry or saga exists in Phase 1. Consider listing "ModerationAction follow-ups" in `Saga_Catalog.md` (Phase 2b). **Closed (G2, Q-SAGA-03):** Saga Catalog §7 step 4; automatic retry every 5 min for 24 h (`AdminFollowUpRetrier`, INV-BC14-14). | Architect (Phase 2b) |
| C-4 | BC-05 `memberUserAccountIds` returns members "whatever the employer status is"; Foundations §8.3 says "active members". BO needs all members (to disable/enable logins); BC-15 is fine with either. Foundations wording should follow the provider. | Architect (Foundations §8.3) |
