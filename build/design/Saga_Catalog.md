# Saga Catalog: Phase 1 (Phase 2b)

> **Status:** DRAFT for human gate G2. Author: architect, 2026-12-03.
> **Sources (read-only):** Tactical Design §2, §7, §10, §13, §16; Event Map §2–§4, §6, §8 (#1–#53); Handover Packages BC-01…BC-15 §5, §8–§10, §14.2, Appendix C; Foundations §3.8–§3.9, §6.2–§6.4, §8.5; `build/questions.md` §F–§M; contracts as built (`src/modules/*/contracts`); kernel messaging as built (`src/building-blocks`: `TransactionalCommandBus`, `InboxProcessor`, `Backoff`, `MessagingProperties`, `InboxEndpoint`); cross-read `build/reviews/P0b.cross-read.arch.md` §5; contracts cross-check `build/reviews/contracts.arch.md` (CX-01…CX-17; referenced, not repeated).
> **Consumers:** planner (adds the `SAGA` slices in §11 to each module's slice plan), test-designer (writes the `T-SAGA-*` tests at levels A and I), integration-engineer (writes the level-S tests in `tests/system/`, Phase 4).

---

## 0. How to read this catalog

| Term | Meaning |
|---|---|
| **Owned** | The step already exists in the named package (class, command, table). The catalog only adds saga tests. |
| **SAGA** | The step, or a change to an owned step, is **not** in any package or does not fit the kernel as built. The planner adds it to that module's slice plan as a slice marked `SAGA` (see §11). |
| **Choreography** | No coordinator. Each module reacts to events. Progress is traced by `correlationId` (K-44, K-66). |
| **Orchestration** | One named class with persisted state (process manager) or one synchronous coordinator decides the next step. |
| Handler name | `IntegrationEventHandler.name()` = `"<module-folder>.<Class>"` (kernel contract). One handler class handles **one** event type. |
| `Actor.system()` | Event handlers and scheduled jobs (Foundations §5.2, §8.2). |
| Test levels | **A** = application-level acceptance test in `tests/modules/<module>/acceptance/` (ports as test doubles, fixed `Clock`). **I** = integration test in `tests/modules/<module>/integration/` (Testcontainers PostgreSQL). **S** = system test in `tests/system/` (real outbox relay and inbox, Phase 4, integration-engineer). Each test method carries the `T-SAGA-<Saga>-##` ID in `@DisplayName` next to its `T-BCNN-*` or `T-SYS-*` ID. |

### 0.1 Kernel facts every saga depends on (as built)

| ID | Fact | Source |
|---|---|---|
| KF-1 | An inbox handler runs in **one** transaction in the subscriber's schema. Its aggregate changes, its outbox rows and the inbox status commit together. | Foundations §6.3 item 3; `InboxProcessor` |
| KF-2 | Handler outcome: `Success` → PROCESSED; `Failure` kind `UNAVAILABLE` or exception → FAILED (retried); **any other `Failure` kind → REJECTED (never retried, no alert)**. | §6.3 item 6 |
| KF-3 | Retry delays 1 s, 5 s, 30 s, 2 min, then 10 min; `max-attempts = 10`. A row becomes **DEAD about 53 min** (3,156 s) after its first attempt. | `Backoff`, `MessagingProperties` |
| KF-4 | A FAILED or DEAD row **blocks later rows with the same `(handler, source module, aggregateType, aggregateId)`** (K-63). A re-published event with a new `eventId` for the same aggregate waits behind a DEAD row. | §6.3 item 5 |
| KF-5 | K-47: a `send` from inside a handler to **another** module runs in a new transaction. A `send` to the handler's **own** module throws `IllegalStateException`. So a handler cannot split its own work into several of its own transactions. | `TransactionalCommandBus` |
| KF-6 | A top-level `send` (scheduler, controller, or a `contracts.api` implementation called from another module's handler) opens its own transaction. Two sequential sends from such a caller are two transactions. | K-41, K-47; Phase2_Checklist "K-47 provider rule" |
| KF-7 | DEAD rows: metric `jobsite.inbox.dead{module,handler}`, `messaging` health detail. List and replay through `/actuator/inbox` are enabled **only in the `local` and `docker` profiles**, ADMIN only. | §6.3 item 8; `InboxEndpoint` |
| KF-8 | The kernel has **no in-module domain-event dispatcher** across transactions and **no generic scheduler**. Modules write their own scheduled trigger in `infrastructure` and call `CommandBus.send` with `Actor.system()`. Multi-instance safety uses `FOR UPDATE SKIP LOCKED`. | building-blocks scan; BC-01 `IdentityPurgeScheduler` pattern |

### 0.2 Rules that apply to every saga (R-SAGA)

| ID | Rule |
|---|---|
| R-SAGA-1 | A step that needs more than one transaction in its own module uses either (a) a self-subscription to its own integration event, or (b) a task row plus a scheduled worker that sends one top-level command per task. It never sends its own module's command from a handler (KF-5). |
| R-SAGA-2 | A **purge or ack handler never returns a non-`UNAVAILABLE` `Failure`.** An unknown seeker or "nothing left to delete" is a successful purge, and the ack is still published (otherwise KF-2 loses the ack silently). |
| R-SAGA-3 | Handlers are idempotent and **state-based** (set, never toggle). A duplicate or re-published event has no extra effect beyond the documented re-ack. |
| R-SAGA-4 | Each saga's monitoring key is the `correlationId` of its trigger. Every scheduled re-publish keeps the original `correlationId` and sets `causationId` to the original event id. |
| R-SAGA-5 | Baseline escalation for any choreographed step is the DEAD-row metric (KF-7). Saga-specific escalation is listed per saga. |
| R-SAGA-6 | Compensation means a **forward correction** (fallback path, reversal event or retry). No saga in Phase 1 rolls back a committed owner decision. |
| R-SAGA-7 | Scheduled workers are `infrastructure` triggers that call `application` commands. A worker processes one aggregate per transaction and claims rows with `FOR UPDATE SKIP LOCKED` (KF-8). |

---

## 1. Summary

| # | Saga | Trigger (#) | Style | Coordinator / owner | Normal duration | End state |
|---|---|---|---|---|---|---|
| 1 | **AccountDeletion** | `AccountDeletionRequested` #8 | **Orchestrated process manager** with completion tracking | BC-04 `AccountDeletionProcessManager` (schema `job_seeker_profile`) | about 61 min (IAM grace 60 min) | process `COMPLETED`, seeker `DELETED`, #53 published once |
| 2 | **EmployerVerification** | `EmployerActivated` #20 (also `RequestReverification`) | Orchestrated inside BC-05 (worker + process); BO human step; choreographed outcome | BC-05 `EmployerVerificationProcess` | auto: ≤ 10 s; manual: human SLA | request `VERIFIED` or `REJECTED`; employer `verificationStatus` aligned; badge correct in JD |
| 3 | **ResumeIntake** | `ResumeUploaded` #3 | Choreography | — (BC-04, BC-09, BC-11, BC-15) | parse: seconds; re-match ≤ 5 s after confirmation (NFR-03) | suggestions reviewed → profile `#12` → matches refreshed; or manual form after #11 |
| 4 | **JobPublicationToMatching** | `JobPublished` #22 | Choreography (parallel branches) | — (BC-09, BC-11, BC-12, BC-10, BC-15) | seconds | listing indexed, job profile built, candidates ranked, shortlist #15, alerts #33 |
| 5 | **PartnerJobIngest** | CSV upload (`ImportPartnerFile`) | Choreography behind an ACL (PI-local worker) | BC-08 `ImportRunWorker` | minutes per file | run `COMPLETED`; each row created / updated / unchanged / rejected |
| 6 | **ModerationAction** | Admin command in BC-14 | **Synchronous orchestration** by BO per command, then choreography | BC-14 `AdminActionExecutor` / `AdminActionChain` | synchronous | owner state changed + audited; downstream hidden/notified/closed |
| 7 | **AccountDeactivationCascade** | `JobSeekerDeactivated` #9, `EmployerDeactivated` #21d; reversal #48, #51 | Choreography (+ BO IAM step) | — (BC-11, BC-12, BC-07, BC-15, BC-10, BC-09; BC-14 for IAM) | seconds | seeker/employer hidden everywhere; logins disabled on admin action; reversed on #48/#51 |

**Additional processes checked** (from the brief and the sources):

| Process | Where it is catalogued |
|---|---|
| #48 `JobSeekerReactivated` | Saga 7, reverse path (7.B) |
| #49 `EmployerVerificationRejected`, #50 `EmployerVerificationRevoked`, re-verification | Saga 2 (steps 6, 8, 9) |
| #51 `EmployerReactivated` | Saga 7, reverse path (7.D) |
| #53 `AccountDeletionCompleted` and the IAM 60-minute contact grace period | Saga 1 (steps 3g, 4–6) |
| BC-14 C-3 "ModerationAction follow-ups" (IAM disable/enable after ban, deactivate, reinstate) | Saga 6 (step 4) and Q-SAGA-03 |
| Registration/activation, membership grant/revoke, taxonomy release, job expiry → application closure, matching policy change, weekly recommendations, activity retention | §10 (owned flows, no `SAGA` slices) |

---

## 2. Saga 1: AccountDeletion (orchestrated, legal)

### 2.1 Header

| Item | Value |
|---|---|
| Trigger | `AccountDeletionRequested` #8 (`RequestAccountDeletion`, `confirmed = true`) |
| Style | **Orchestration.** Process manager `AccountDeletionProcessManager` in **BC-04 job-seeker-profile**, `application.process`. Purging modules react to #8 (choreographed fan-out) and acknowledge with #46. The process manager is the only place that decides completion. |
| Persistence (schema `job_seeker_profile`) | `account_deletion` (PK `job_seeker_id`; `state`, `requested_at`, `deadline_at`, `retry_count`, `last_retry_at`, `completed_at`, `version`; **SAGA: add `escalated_at timestamptz null`**). `account_deletion_ack` (PK `(job_seeker_id, context)`; `purged_at`, `source_event_id`, `recorded_at`; intra-schema FK). Both hold IDs and timestamps only and are kept after `DELETED` as compliance evidence. Plus the module's `outbox`/`inbox`. |
| States | Process: `STARTED → IN_PROGRESS → COMPLETED`; `STARTED/IN_PROGRESS → STALLED → COMPLETED`. Seeker: `DELETION_REQUESTED → DELETED`. IAM account: `PURGE_PENDING → PURGED`. NTF snapshot: captured → erased. |
| Required acks | Exactly the 7 `PurgeContext` values: CVA, MR, JD, ACT, APP, IAM, DLS. NTF purges without an ack (G-EV-06). |
| Idempotency keys | Inbox `(eventId, handler)`; process PK `jobSeekerId` (a re-published #8 never resets it); ack natural key `(jobSeekerId, context)`; #53 emitted only by the transition into `COMPLETED`; NTF dedupe per `(jobSeekerId, type)`; IAM: `PURGE_PENDING` → repeated #8 is a no-op. |
| Timeouts | IAM contact grace `identity-access.deletion-contact-grace-minutes` = 60 (setting, 0–1440). Ack timeout `jobsite.jobseeker.deletion.ack-timeout` = `PT72H`. Re-publish interval `jobsite.jobseeker.deletion.retry-interval` = `PT24H`. Reconciler every 15 min. **SAGA:** escalation `jobsite.jobseeker.deletion.escalate-after` = `P7D` after `requestedAt` (Q-SAGA-01). |
| End state | `account_deletion.state = COMPLETED`, all 7 ack rows, #53 published exactly once, seeker `DELETED` with no personal data (INV-BC04-15), IAM `PURGED`, NTF final confirmation sent and snapshot erased, no seeker-identifying rows in any schema except anonymised business rows (G-XQ-17). |
| Traces | US-16 AC1, AC3, AC4; US-27 AC1. AC-BC04-33, -35, -36, -45, -46, -47; AC-BC01-30, -31, -39; AC-BC03-07; AC-BC09-20; AC-BC10-09; AC-BC11-34, -40; AC-BC12-32; AC-BC13-13, -15; AC-BC15-21, -22. NFR-33, NFR-37, NFR-39. TD §16.1; G-XQ-17, G-XQ-18, G-EV-06. |

### 2.2 Steps

| # | Step | Event / command | Module | Handler / class | Transaction | Status |
|---|---|---|---|---|---|---|
| 1 | Seeker confirms deletion | `RequestAccountDeletion` → `JobSeeker` `DELETION_REQUESTED`, outbox #8 | BC-04 | `application.command.RequestAccountDeletionHandler` | top-level | Owned |
| 2 | Start process | own #8 → `StartAccountDeletion` → `account_deletion` `STARTED`, `deadlineAt = requestedAt + 72h` | BC-04 | **`application.process.AccountDeletionStartHandler`** (name `job-seeker-profile.AccountDeletionStartHandler`) → `AccountDeletionProcessManager` | inbox tx | Owned; **SAGA: split** (one handler class per event type; the package's `#onDeletionRequested` / `#onSeekerDataPurged` methods become two handler beans that delegate to the process manager) |
| 3a | CVA purge + ack | #8 → `PurgeSeekerData`; then `SeekerDataPurged(CVA)` #46 in the same tx | BC-09 | `cv-job-analysis.OnAccountDeletionRequested` | inbox tx (named exception G-XQ-19) | Owned; **SAGA: purge guard** (§2.5) |
| 3b | MR purge + ack | #8 → `PurgeSeekerData` + #46(MR) | BC-11 | `matching.OnAccountDeletionRequested` | inbox tx (named exception) | Owned; **SAGA: purge guard** |
| 3c | JD purge + ack | #8 → `PurgeSeekerData` + #46(JD) | BC-12 | `job-discovery.AccountDeletionRequestedSubscriber` → `PurgeSeekerDataHandler` | inbox tx | Owned; **SAGA: purge guard** |
| 3d | ACT purge + ack | #8 → delete/anonymise + `purged_seeker` tombstone + #46(ACT) | BC-10 | `activity-tracking.AccountDeletionRequestedSubscriber` → `PurgeSeekerActivityHandler` | inbox tx | Owned (tombstone already designed) |
| 3e | APP anonymise + ack | #8 → `PurgeApplicantData` + #46(APP) | BC-13 | `application-tracking.OnAccountDeletionRequested` → `PurgeApplicantDataHandler` | inbox tx | Owned; **SAGA: purge guard** |
| 3f | DLS delete + ack | #8 → `PurgeSeekerDocuments` + #46(DLS) | BC-03 | `document-language.AccountDeletionRequestedSubscriber` → `PurgeSeekerDocumentsHandler` | inbox tx | Owned |
| 3g-i | IAM disable now | #8 → `StartIdentityPurge`: sessions revoked, OTPs invalid, IdP user disabled, `PURGE_PENDING`, `purgeDueAt = now + 60 min` | BC-01 | `identity-access.AccountDeletionRequestedSubscriber` → `StartIdentityPurgeHandler` | inbox tx | Owned |
| 3g-ii | IAM erase + ack after grace | scheduler (60 s) → `CompleteIdentityPurge`: contact erased, IdP user deleted, `PURGED`, #46(IAM) | BC-01 | `infrastructure.scheduling.IdentityPurgeScheduler` → `CompleteIdentityPurgeHandler` | top-level, one account per tx | Owned |
| 3h | NTF snapshot + "request received" + own purge (no ack) | #8 → `CaptureDeletionContact`, dispatch `ACCOUNT_DELETION_CONFIRMATION`, `PurgeRecipientData` | BC-15 | `notification.OnAccountDeletionRequested` | inbox tx | Owned |
| 4 | Record ack, detect completion | #46 → `RecordPurgeAcknowledgment`: insert ack row (duplicate → ignore); `STARTED → IN_PROGRESS`; 7th distinct context → `COMPLETED` + #53 in the **same** tx | BC-04 | **`application.process.AccountDeletionAckHandler`** (name `job-seeker-profile.AccountDeletionAckHandler`) → `AccountDeletionProcessManager` | inbox tx | Owned; **SAGA: split + error kind** (§2.4 F-1) |
| 5 | Mark seeker deleted | own #53 → `MarkJobSeekerDeleted` → `JobSeeker` `DELETED`, personal data cleared, uniqueness released. Already `DELETED` → `Success` no-op. | BC-04 | **`application.process.OnAccountDeletionCompletedMarkDeleted`** (self-subscription) | inbox tx | **SAGA** (replaces "afterwards the application sends `MarkJobSeekerDeleted`", which K-47 forbids from the #46 handler, KF-5) |
| 6 | Final confirmation | #53 → `CompleteDeletionConfirmation` → email to snapshot → `DeliveryWorker`; snapshot erased when the delivery is final (or after 30 days by `DeletionSnapshotSweeper`) | BC-15 | `notification.OnAccountDeletionCompleted` | inbox tx + worker | Owned |
| 7 | Reconcile | every 15 min: overdue → `STALLED` + WARN + metric; `STALLED` and retry due → re-publish #8 (same `jobSeekerId`, same `requestedAt`, new `eventId`, `causationId` = original #8, original `correlationId`); `COMPLETED` but seeker not `DELETED` → `MarkJobSeekerDeleted`. **SAGA additions:** WARN line lists the missing contexts (IDs and enum names only); escalation after 7 days (§2.3). | BC-04 | `application.process.AccountDeletionReconciler` (triggered by an `infrastructure` scheduler) | top-level, one process per tx | Owned; **SAGA: escalation** |
| 8 | Admin visibility | Query `ListAccountDeletions(state, page, size)` → `jobSeekerId`, `state`, `requestedAt`, `deadlineAt`, `acknowledgedContexts`, `missingContexts`, `retryCount`, `lastRetryAt`, `escalatedAt`; REST `GET /api/v1/account-deletions?state=STALLED`, role `ADMIN` (MFA per Foundations §8.4) | BC-04 | `application.query.ListAccountDeletionsHandler` | read-only | **SAGA** |

### 2.3 Failure, compensation, timeout and escalation

Deletion is irreversible and has no cancel command (US-16 offers none). The process moves only forward, so every "compensation" below is a retry or an escalation (R-SAGA-6).

| Failure | What happens | Escalation |
|---|---|---|
| A purger's handler throws or returns `UNAVAILABLE` (e.g. DLS storage down) | Inbox FAILED, retried per KF-3; the ack comes when the dependency recovers. | After about 53 min the row is DEAD → `jobsite.inbox.dead{module,handler}`. |
| A purger returns a business `Failure` (bug against R-SAGA-2) | Row REJECTED, no ack. The 24 h re-publish of #8 creates a **new** row, which the handler processes again. | STALLED at 72 h, then re-publish. |
| A purger's #8 row is DEAD | The re-published #8 has the same ordering key and **waits behind the DEAD row** (KF-4). Re-publishing does not help. | Ops must fix the cause and **replay the DEAD row** (Q-SAGA-02: needs the replay tool in production). The process stays `STALLED` until then. |
| An ack arrives before BC-04 has processed its own #8 | `RecordPurgeAcknowledgment` must return `JOB_SEEKER_PROFILE_DELETION_NOT_FOUND` with **kind `UNAVAILABLE`** so the inbox retries it (1 s, 5 s, …). With any other kind the ack would be REJECTED and lost (KF-2). | None needed in the normal case. If BC-04's own #8 row is DEAD, the acks go DEAD too and the DEAD metric fires. |
| Duplicate ack (re-published #8 → second ack) or ack after `COMPLETED` | Ignored, `Success`. | — |
| IAM ack is delayed on purpose | Earliest at `requestedAt + 60 min` (+ up to 60 s scheduler period). IdP unavailable at `CompleteIdentityPurge` → stays `PURGE_PENDING`, next run retries. | Covered by the 72 h timeout. |
| `MarkJobSeekerDeleted` fails after `COMPLETED` | Step 5's inbox row retries (KF-3); the reconciler re-sends it every 15 min as a backstop. #53 is never repeated. | DEAD metric on `job-seeker-profile.OnAccountDeletionCompletedMarkDeleted`. |
| NTF cannot take the contact snapshot (`ContactLookup` unavailable) | Retried; DEAD after about 53 min, which is before IAM erases contact at 60 min. A replay within the grace period still succeeds. After IAM erases contact, the snapshot is empty and **no confirmation email can be sent** (accepted; logged at INFO with the seeker ID only). | DEAD metric on `notification.OnAccountDeletionRequested`. |

**Timeline for a missing ack** (fixed for the test-designer):

| Time after `requestedAt` | Action | Signal |
|---|---|---|
| 0 – 53 min | kernel retries of the failing handler | — |
| ≈ 53 min | row DEAD | `jobsite.inbox.dead{module,handler}` |
| 72 h | reconciler: `→ STALLED`; WARN `account deletion stalled jobSeekerId=… missing=[APP, IAM]` | gauge `jobseeker.account_deletion.stalled` |
| 72 h, then every 24 h while STALLED | re-publish #8 (recovers REJECTED or lost deliveries, not DEAD rows) | `retry_count`, `last_retry_at` |
| 7 days (**SAGA**, Q-SAGA-01) | `escalated_at` set once; **ERROR** log; process flagged in `ListAccountDeletions` | counter `jobseeker.account_deletion.escalated` |
| legal deadline (Q-SAGA-01, default 30 days) | runbook: ops replay or a manual fix, recorded in the ops ticket | — |

### 2.4 Kernel-fit deltas against the packages (apply in the SAGA slices)

| ID | Package text | Problem | Decision |
|---|---|---|---|
| F-1 | BC-04 §10: `RecordPurgeAcknowledgment` → `_DELETION_NOT_FOUND` "retried by inbox redelivery" | Redelivery happens only for kind `UNAVAILABLE` (KF-2). | Error kind of `_DELETION_NOT_FOUND` = `UNAVAILABLE` (HTTP mapping irrelevant: system-only command). |
| F-2 | BC-04 §5.2: "Afterwards the application sends `MarkJobSeekerDeleted` in a separate transaction" | It would be sent from inside BC-04's own #46 handler, which throws under K-47 (KF-5). | Self-subscription to #53 (step 5). The reconciler stays as the backstop. `MarkJobSeekerDeleted` on `DELETED` = `Success` no-op (so a redelivered #53 is PROCESSED, not REJECTED). |
| F-3 | BC-04 §9.1: one class `AccountDeletionProcessManager` with `#onDeletionRequested` and `#onSeekerDataPurged` | `IntegrationEventHandler<E>` handles one event type per bean. | Two handler classes (step 2, step 4) delegating to the process manager. |
| F-4 | TD §16.1 / BC-04 "re-publish #8 retries" | It does not pass a DEAD row (KF-4). | Escalation and the replay tool (§2.3, Q-SAGA-02). |

### 2.5 Purge guard (SAGA, BC-09, BC-11, BC-12, BC-13)

**Problem.** Inbox ordering is per handler (KF-4), so a seeker-keyed event that was published **before** #8 can still be processed **after** the purge. Examples: CVA `OnResumeUploaded` (#3) FAILED before the purge and succeeds on retry; MR receives CVA's #12 after its own purge (different source module); JD/APP accept a seeker command in the seconds before IAM revokes the session. Each case re-creates seeker data after the ack, so `DELETED` would not mean deleted (NFR-37).

**Decision.** Like BC-10 (INV-BC10-03, BC10-Q08):
1. The purge transaction writes `purged_seeker(job_seeker_id uuid PK, purged_at timestamptz not null)` in the module's schema (`cv_job_analysis`, `matching`, `job_discovery`, `application_tracking`). It holds the ID only.
2. Every seeker-keyed event handler of that module checks the tombstone first. A tombstoned seeker → `Success` no-op (log at DEBUG with IDs).
3. Every seeker-originated command (JD save job/search, APP apply) for a tombstoned seeker → `<MODULE>_NOT_FOUND`.
4. BC-04 read APIs (`SeekerProfileReader.findConfirmedProfile`, `findParseDecisions`, `currentResumeDocumentId`) return empty for `DELETION_REQUESTED` and `DELETED` (check in BC-04 slice; INV-BC04-07 already hides the seeker from others).

BC-03 (JSP rejects uploads in `DELETION_REQUESTED`), BC-01 (state `PURGED`) and BC-15 (snapshot is keyed by seeker and erased) need no guard.

### 2.6 Test scenarios

| ID | Level / module | Given | When | Then |
|---|---|---|---|---|
| T-SAGA-AccountDeletion-01 | A / BC-04 | `ACTIVE` seeker S | `RequestAccountDeletion(S, confirmed=true)`; own #8 consumed by `AccountDeletionStartHandler` | S `DELETION_REQUESTED`; one #8 in the outbox; `account_deletion(S)` `STARTED`, `deadlineAt = requestedAt + 72h`; a second #8 delivery (new `eventId`) does not change `requestedAt` or `deadlineAt` |
| T-SAGA-AccountDeletion-02 | A / BC-04 | process `STARTED` | acks CVA, MR, JD, ACT, APP, DLS | `IN_PROGRESS`; 6 ack rows; no #53; `GetAccountDeletionStatus` lists the 6 contexts |
| T-SAGA-AccountDeletion-03 | I / BC-04 | 6 acks recorded | IAM ack committed; then a forced rollback variant | `COMPLETED`, `completedAt` set, exactly one #53 outbox row with `requestedAt` and `completedAt`; with rollback: neither the state change nor the #53 row exists |
| T-SAGA-AccountDeletion-04 | A / BC-04 | process `COMPLETED`, S `DELETION_REQUESTED` | own #53 → `OnAccountDeletionCompletedMarkDeleted`; then the same #53 again with a new delivery | S `DELETED`, personal data cleared (INV-BC04-15); second delivery → `Success`, no change |
| T-SAGA-AccountDeletion-05 | A / BC-04 | `IN_PROGRESS` with CVA acked | CVA ack again with a different `eventId` | one ack row for CVA; state unchanged; no #53 |
| T-SAGA-AccountDeletion-06 | A / BC-04 | no `account_deletion(S)` row yet | #46(MR) for S | `Failure` kind `UNAVAILABLE` (code `JOB_SEEKER_PROFILE_DELETION_NOT_FOUND`); after the start handler ran, the retried ack is recorded |
| T-SAGA-AccountDeletion-07 | A / BC-04 | `IN_PROGRESS`, 5 acks (APP, IAM missing), `now = deadlineAt + 1 min` | `AccountDeletionReconciler.run()` | `STALLED`; WARN with `missing=[APP, IAM]` and no personal data; stalled gauge 1; new #8 with the original `requestedAt`, a new `eventId`, `causationId` = original #8 id, original `correlationId`; `retryCount = 1`, `lastRetryAt = now` |
| T-SAGA-AccountDeletion-08 | A / BC-04 | `STALLED`, `lastRetryAt = now − 2h`; then `now − 24h` | reconciler run each time | first: no #8; second: one #8, `retryCount + 1` |
| T-SAGA-AccountDeletion-09 | A / BC-04 | `STALLED`, `requestedAt = now − 7d − 1min`, `escalatedAt = null` | reconciler run twice | `escalatedAt` set once; one ERROR log; counter `escalated` +1 only once |
| T-SAGA-AccountDeletion-10 | A / BC-04 | `STALLED` with 6 acks | 7th ack | `COMPLETED`; exactly one #53 |
| T-SAGA-AccountDeletion-11 | A / BC-04 | `COMPLETED`, S still `DELETION_REQUESTED` | reconciler run | `MarkJobSeekerDeleted` sent; S `DELETED`; no second #53 |
| T-SAGA-AccountDeletion-12 | A / BC-04 | 2 `STALLED` processes (one escalated), 1 `IN_PROGRESS` | `ListAccountDeletions(state=STALLED)` as ADMIN; as `JOB_SEEKER` | ADMIN: 2 rows with `missingContexts`, `retryCount`, `escalatedAt`; JOB_SEEKER: 403 `COMMON_FORBIDDEN` |
| T-SAGA-AccountDeletion-13 | A / BC-09 | seeker S already purged (or unknown) | #8 for S with a new `eventId` | `Success`; exactly one #46(CVA); no other change (R-SAGA-2) |
| T-SAGA-AccountDeletion-14 | A / BC-11 | as 13 | as 13 | one #46(MR) |
| T-SAGA-AccountDeletion-15 | A / BC-12 | as 13 | as 13 | one #46(JD) |
| T-SAGA-AccountDeletion-16 | A / BC-10 | as 13 | as 13 | one #46(ACT) |
| T-SAGA-AccountDeletion-17 | A / BC-13 | as 13 | as 13 | one #46(APP) |
| T-SAGA-AccountDeletion-18 | A / BC-03 | as 13; then a variant with document storage unavailable | as 13 | one #46(DLS); storage unavailable → `Failure` kind `UNAVAILABLE`, no ack, never REJECTED |
| T-SAGA-AccountDeletion-19 | A / BC-01 | #8 for S at `t0`; repeated #8 at `t0 + 30 min` | `IdentityPurgeScheduler.run()` at `t0 + 59 min`, then at `t0 + 60 min` | login refused from `t0`; at 59 min still `PURGE_PENDING`, no ack; at 60 min `PURGED`, contact erased, exactly one #46(IAM); the repeated #8 did not restart the grace period |
| T-SAGA-AccountDeletion-20 | A / BC-09 | tombstone for S | late #3 and #4 for S | `Success`, no `ParsedResume` or `SeekerAnalysis` row for S, no #10/#12 |
| T-SAGA-AccountDeletion-21 | A / BC-11 | tombstone for S | late #12, #40, #37 for S | `Success`, no `SeekerMatchingView`, `Match` or task row for S |
| T-SAGA-AccountDeletion-22 | A / BC-12 | tombstone for S | `SaveJob` by S; #22 matching S's former saved search | `JOB_DISCOVERY_NOT_FOUND`; no #33 for S |
| T-SAGA-AccountDeletion-23 | A / BC-13 | tombstone for S | `ApplyToJob` by S | `APPLICATION_TRACKING_NOT_FOUND`; no application row, no #40 |
| T-SAGA-AccountDeletion-24 | S | all modules built; S has CV, matches, shortlist and talent-pool entries, saved search, application, activity, verified email | deletion confirmed; clock advanced by 61 min | 7 acks; `COMPLETED`; one #53; S `DELETED`; NTF sent "request received" and "completed" to the snapshot address and then erased the snapshot; no row with S's ID in any schema except anonymised business rows, tombstones and the deletion evidence tables |
| T-SAGA-AccountDeletion-25 | S | APP's #8 handler forced to return a business `Failure` once (REJECTED) | clock advanced past 72 h; reconciler runs | `STALLED` → #8 re-published → APP acks → `COMPLETED`; NTF sends no second "request received" |
| T-SAGA-AccountDeletion-26 | S | DLS #8 row driven to DEAD (10 failures) | reconciler re-publishes after 72 h; then the DEAD row is replayed | before replay the re-published #8 is not processed by DLS (K-63) and the process stays `STALLED`; after replay DLS acks and the process completes |
| T-SAGA-AccountDeletion-27 | S | snapshot taken at `t0` | IAM erases contact at `t0 + 60 min`; #53 follows | final email goes to the snapshot address without a `ContactLookup` call; snapshot erased after a final delivery status |

---

## 3. Saga 2: EmployerVerification (orchestrated in BC-05, human step in BC-14)

### 3.1 Header

| Item | Value |
|---|---|
| Trigger | `EmployerActivated` #20 (own event of BC-05). Re-entry: `RequestReverification` (OWNER, status `UNVERIFIED`/`REVOKED`, BC05-Q05). |
| Style | **Orchestration inside BC-05**: `EmployerVerificationProcess` (application.process) drives `VerificationRequest` and aligns `Employer.verificationStatus`. The officer decision is a **human step** routed synchronously by BC-14. Outcomes reach JD, NTF and BO by **choreography** (#21a, #21b, #49, #50). |
| Persistence (schema `employer`) | `verification_request` (one open request per employer via partial unique index, INV-BC05-07) and `employer` (owned). No new table. The reconciler compares both tables in the same schema. |
| Idempotency keys | Inbox `(eventId, handler)`; partial unique index (open request); `OpenVerificationRequest` `_VERIFICATION_OPEN_EXISTS` = success for the #20 handler; `RecordAutoCheckResult` only from `AUTO_CHECK_PENDING`; `SyncEmployerVerificationStatus` is state-based (no event when nothing changes). |
| Timeouts | Registry: 3 s per check, timeout → `UNAVAILABLE` (BC-05 §7). Auto-check worker: `fixedDelay` 5 s. Status reconciler: every 5 min. Manual review: **no automatic timeout**; age metric and SLA warning (Q-SAGA-05). |
| End state | Request `VERIFIED` (employer `VERIFIED`, badge on in JD, members notified) **or** `REJECTED` (employer `UNVERIFIED`, #49 with reason, members notified). Later: `REVOKED` via #50, and a new request on re-verification. |
| Traces | US-29 AC3; US-30 AC1–AC3; US-31 AC1–AC4; US-32 AC1, AC3. AC-BC05-07, -09, -10, -13, -14, -15, -16, -17, -26, -27; AC-BC14-01, -03, -27; AC-BC12-30, -31; AC-BC15-23. NFR-22 (MFA for officers), NFR-147 (audit). TD §7.2, §16.2; EM §4.4; G-EV-02, G-EV-03. |

### 3.2 Steps

| # | Step | Event / command | Module | Handler / class | Transaction | Status |
|---|---|---|---|---|---|---|
| 1 | Activation | IAM #45 (`EMPLOYER`) → `ActivateEmployerAccount` → #20 | BC-05 | `employer.UserAccountActivatedHandler` | inbox tx | Owned |
| 2 | Open request | own #20 → `OpenVerificationRequest` → `AUTO_CHECK_PENDING` | BC-05 | **`application.process.OnEmployerActivated`** (name `employer.OnEmployerActivated`) | inbox tx | **SAGA: split** of `EmployerOnboardingProcess#onEmployerActivated`. The package's "tx 1 / registry call / tx 2" cannot run inside one handler (KF-1, KF-5). |
| 3 | Automatic check | worker claims `AUTO_CHECK_PENDING` requests (batch 20, `SKIP LOCKED`); `AutomaticVerificationService.check` **outside** any transaction; then top-level `RecordAutoCheckResult` → `VERIFIED` (all MATCH) or `MANUAL_REVIEW` + #21b | BC-05 | **`application.process.VerificationAutoCheckWorker`** (infrastructure trigger) | 2 top-level txs per request | **SAGA** |
| 4 | Align employer | top-level `SyncEmployerVerificationStatus(employerId)`: reads the latest request (read-only) and writes **only** `Employer`: open request → `PENDING`; `VERIFIED` → `MarkVerified(method)` → #21a; `REJECTED` → `UNVERIFIED`. Sent by the worker after step 3 and by the `contracts.api` implementation after step 6 (KF-6). | BC-05 | **`application.process.EmployerVerificationProcess`** → `application.command.SyncEmployerVerificationStatusHandler` | own tx | **SAGA** (replaces the internal `VerificationRequestApproved/Rejected` events; the kernel has no in-module dispatcher, KF-8) |
| 5 | Queue + notice | #21b → `AddToVerificationQueue`; NTF informs members | BC-14, BC-15 | `back-office.OnEmployerVerificationFailed`; `notification.OnEmployerVerificationFailed` | inbox tx | Owned |
| 6 | Officer decision | BO `ApproveEmployerVerification` / `RejectEmployerVerification` / `MarkEmployerContacted` / `ReturnToManualReview` → BC-05 `VerificationOfficerCommands` → request transition (reject → #49 in the same tx); then the API implementation sends step 4 as a second nested send | BC-14 → BC-05 | BO routed commands (`AdminActionExecutor`); BC-05 `VerificationOfficerCommands` implementation | BO tx + 2 REQUIRES_NEW txs (K-47) | Owned + **SAGA** (second send). **Rule:** `ApproveVerification` reads `Employer` and refuses with `EMPLOYER_NOT_ACTIVE` when the employer is not `ACTIVE` (INV-BC05-03), so the request is never `VERIFIED` for an inactive employer. |
| 7 | Outcome fan-out | #21a → JD badge on, NTF, BO queue removed; #49 → NTF with reason (BO removes the queue entry after its accepted command) | BC-12, BC-15, BC-14 | `job-discovery.EmployerVerifiedSubscriber`; `notification.OnEmployerVerified` / `OnEmployerVerificationRejected`; `back-office.OnEmployerVerified` | inbox tx | Owned |
| 8 | Revocation | BO `RevokeEmployerVerification` → BC-05 `RevokeVerification` → #50 → JD badge off on all listings; NTF | BC-14 → BC-05 → BC-12, BC-15 | BO routed command; `job-discovery.EmployerVerificationRevokedSubscriber`; `notification.OnEmployerVerificationRevoked` | as above | Owned |
| 9 | Re-verification | OWNER `RequestReverification` → new request `AUTO_CHECK_PENDING` → step 3 | BC-05 | `RequestReverificationHandler` | top-level | Owned (the "runs the auto check" part moves to the step 3 worker) |
| 10 | Reconcile | every 5 min: employers whose `verificationStatus` disagrees with their latest request → `SyncEmployerVerificationStatus` | BC-05 | **`application.process.VerificationStatusReconciler`** | top-level, one employer per tx | **SAGA** |
| 11 | Queue age | gauge `backoffice.verification_queue.oldest_age_seconds`; WARN once per case when the age passes the SLA (Q-SAGA-05) | BC-14 | **`application.process.VerificationQueueAgeMonitor`** | read-only | **SAGA** |

### 3.3 Failure, compensation, timeout and escalation

| Failure | Compensation | Escalation |
|---|---|---|
| Registry unavailable, timeout or mismatch | Designed fallback: `MANUAL_REVIEW` + #21b (Phase 1 stub always returns `UNAVAILABLE`). | — |
| Worker crashes between the registry check and `RecordAutoCheckResult` | The request stays `AUTO_CHECK_PENDING`; the next run checks again (the check has no side effect). | — |
| `SyncEmployerVerificationStatus` fails after the request changed | Reconciler (step 10) re-sends it within 5 min. | WARN after 3 failed reconciler attempts for the same employer. |
| Officer approves while the employer is `DEACTIVATED`/`BANNED` | Refused (`EMPLOYER_NOT_ACTIVE`), audited REJECTED by BO; the case stays in the queue until reinstatement (#51). | — |
| Officer rejects | `REJECTED` + #49; employer → `UNVERIFIED`; OWNER may request a new attempt. | — |
| Verification revoked | `REVOKED` + #50; badge off everywhere; OWNER may re-request. An older #21a cannot restore the badge (ordering per employer, AC-BC12-31). | — |
| Case waits too long | No automatic decision. | Q-SAGA-05 (default: WARN when the oldest open case is older than 5 working days). |
| Downstream handler (JD/NTF/BO) DEAD | Baseline R-SAGA-5. | DEAD metric. |

### 3.4 Test scenarios

| ID | Level / module | Given | When | Then |
|---|---|---|---|---|
| T-SAGA-EmployerVerification-01 | A / BC-05 | `ACTIVE` employer E without a request | own #20, then #20 again (new `eventId`) | exactly one request `AUTO_CHECK_PENDING`; second delivery `Success`, no second request |
| T-SAGA-EmployerVerification-02 | A / BC-05 | request `AUTO_CHECK_PENDING`; `StubGovernmentRegistry` | `VerificationAutoCheckWorker.runOnce()` | `MANUAL_REVIEW`; #21b reason `REGISTRY_UNAVAILABLE`; the registry fake asserts that no transaction was active during the call; employer `PENDING` after step 4 |
| T-SAGA-EmployerVerification-03 | A / BC-05 | as 02 with a registry fake returning MATCH ×3 | worker run | request `VERIFIED`; employer `VERIFIED` method `AUTO`; exactly one #21a |
| T-SAGA-EmployerVerification-04 | A / BC-05 | registry fake that sleeps 4 s on VAT | worker run | VAT `UNAVAILABLE`; `MANUAL_REVIEW` |
| T-SAGA-EmployerVerification-05 | A / BC-05 | request `VERIFIED`, employer still `PENDING` (simulated crash) | `VerificationStatusReconciler.run()` twice | employer `VERIFIED`; one #21a in total |
| T-SAGA-EmployerVerification-06 | A / BC-05 | `MANUAL_REVIEW`, employer `ACTIVE`; variant with employer `BANNED` | `VerificationOfficerCommands.approve(E, officer)` | `ACTIVE`: request `VERIFIED`, employer `VERIFIED` `MANUAL`, #21a, decision stored; `BANNED`: `EMPLOYER_NOT_ACTIVE`, request unchanged, no event |
| T-SAGA-EmployerVerification-07 | A / BC-05 | `MANUAL_REVIEW` | `reject(E, officer, "docs invalid")`; `reject` with a blank reason | REJECTED + #49 with the reason in the same tx; employer `UNVERIFIED` after sync; blank → `EMPLOYER_REASON_REQUIRED` |
| T-SAGA-EmployerVerification-08 | A / BC-14 | #21b for E; then an accepted reject; then #21b for E2 and #21a for E2 | queue handlers; `VerificationQueueAgeMonitor` with a fixed clock | E added then removed; E2 added then removed; age gauge equals the oldest open case age; WARN once when the SLA is passed |
| T-SAGA-EmployerVerification-09 | A / BC-12 | listings of E | #21a, then #50, then an older #21a redelivered | badge true → false → stays false |
| T-SAGA-EmployerVerification-10 | S | employer registers and activates; stub registry | officer approves through BO | queue entry appears and disappears; listing shows the badge; every member gets email + in-app; #38 audit ACCEPTED |
| T-SAGA-EmployerVerification-11 | S | verified employer with 2 listings | revoke via BO; OWNER re-requests | badge off on both listings; members notified with the reason; new request → `MANUAL_REVIEW` → queue |

---

## 4. Saga 3: ResumeIntake (choreography)

### 4.1 Header

| Item | Value |
|---|---|
| Trigger | `ResumeUploaded` #3 |
| Style | **Choreography.** The seeker's review is an open-ended human step; no coordinator is needed because each step is idempotent and the fallback (manual form) is always available. |
| Persistence | Owned tables only: `cv_job_analysis.parsed_resume` (unique `resume_id`), `seeker_analysis`; `job_seeker_profile` suggestions/decisions; `matching.recalculation_task` (dedupe per `(type, target)`). |
| Idempotency keys | Inbox; unique `parsed_resume.resume_id` (existing `PARSED`/`FAILED` → no-op); stale check `resumeId == current resume` in BC-04; `profileVersion` (unchanged input → no new version, INV-BC09-13); MR task dedupe. |
| Timeouts | None for the human review. Technical: kernel retries (KF-3). Target: matches refreshed ≤ 5 s after the seeker's confirmation commits (NFR-03; K-55 ≤ 1 s per hop). |
| End state | (a) suggestions reviewed → #4/#5 → #12 (eligible seekers only, G-XQ-27) → matches recalculated → #14 for crossings; or (b) #11 → `parseFailed = true` → manual form; or (c) suggestions pending (seeker has not reviewed; nothing changes, valid resting state). |
| Traces | US-09 AC3–AC4; US-10 AC1–AC5; US-11 AC1–AC4; US-25 AC6. AC-BC04-16, -17, -18, -19, -20; AC-BC09-01, -04, -05, -08, -09, -22, -23; AC-BC11-09. NFR-03, NFR-39. TD §16.4; EM §4.1; G-XQ-05, G-XQ-27. |

### 4.2 Steps

| # | Step | Event / command | Module | Handler / class | Status |
|---|---|---|---|---|---|
| 1 | Upload | `UploadResume` → DLS store (sync) → #3 | BC-04 | `UploadResumeHandler` | Owned |
| 2 | Parse | #3 → `ParseResume` → #10 (IDs + counts) or #11 | BC-09 | `cv-job-analysis.OnResumeUploaded` | Owned (+ purge guard §2.5) |
| 3a | Suggestions | #10 → read `ParsedResumeReader` **before** the write → `ReceiveParseSuggestions` (stale `resumeId` → ignore) | BC-04 | `job-seeker-profile.ResumeParsedHandler` | Owned |
| 3b | Fallback | #11 → `RecordParseFailure` (`parseFailed = true`) | BC-04 | `job-seeker-profile.ResumeParsingFailedHandler` | Owned |
| 3c | Notify | #10 "please review" / #11 "parsing failed" | BC-15 | `notification.OnResumeParsed`, `OnResumeParsingFailed` | Owned |
| 4 | Review | seeker `ApplyParseSuggestions` → #4 (+ #5 if ≥ 1 correction) | BC-04 | `ApplyParseSuggestionsHandler` | Owned |
| 5a | Feedback | #5 → `RecordParseDecisions` (empty decisions = stale → no-op) | BC-09 | `cv-job-analysis.OnParsedInformationCorrectedRecordFeedback` | Owned |
| 5b | Rebuild | #4 / #5 → `RebuildSeekerProfile` → #12 only if eligible and changed | BC-09 | `OnProfileUpdated`, `OnParsedInformationCorrectedRebuild` | Owned |
| 6 | Re-match | #12 → read `MatchingProfileReader` → `SEEKER` task → `RecalculationWorker` → #14 for crossings, `SHORTLIST` tasks → #15 | BC-11 | `matching.OnSeekerMatchingProfileUpdated`, `RecalculationWorker` | Owned |
| 7 | Notify / log | #14 → NTF, ACT | BC-15, BC-10 | owned handlers | Owned |

### 4.3 Failure, compensation, timeout and escalation

| Failure | Compensation | Escalation |
|---|---|---|
| Text not extractable, unsupported language, no fields | #11 → manual form (US-10 AC5). | — |
| Extractor or `ParsedResumeReader` unavailable | Retry (KF-3); the manual form stays usable meanwhile (BC-04 profile editing does not depend on parsing). | DEAD on `cv-job-analysis.OnResumeUploaded` or `job-seeker-profile.ResumeParsedHandler`. |
| CV replaced while parsing | Old #10 ignored by BC-04 (stale); old #5 feedback is a no-op (INV-BC09-26). | — |
| Seeker not eligible (Level 2 not done / not `ACTIVE`) | No #12; first #4 after eligibility builds the profile. | — |
| Account deletion during the flow | Purge guard (§2.5). | — |

### 4.4 Test scenarios

| ID | Level / module | Given | When | Then |
|---|---|---|---|---|
| T-SAGA-ResumeIntake-01 | S | eligible seeker, active jobs with profiles | upload a PDF CV; accept all and correct one suggestion | #3 → #10 → suggestions readable → #4 + #5 → #12 (`profileVersion + 1`) → MR recalculated; first match change visible ≤ 5 s after the #4 commit (NFR-03); all envelopes share one `correlationId` from step 4 on |
| T-SAGA-ResumeIntake-02 | A / BC-09 | CV with no extractable text | #3 | `FAILED`, #11 with a reason; no #10 |
| T-SAGA-ResumeIntake-03 | A / BC-09 | `TextExtractor` double returns `UNAVAILABLE` | #3 | `Failure` kind `UNAVAILABLE`; no `ParsedResume`, no #11 |
| T-SAGA-ResumeIntake-04 | A / BC-04 | current resume R2; #10 for R1 | `ResumeParsedHandler` | `Success`, no suggestions stored, `ParsedResumeReader` not called |
| T-SAGA-ResumeIntake-05 | A / BC-04 | `ParsedResumeReader` double throws | #10 for the current resume | handler fails (retried); no partial suggestions saved |
| T-SAGA-ResumeIntake-06 | A / BC-09 | seeker not eligible; then eligible | #4; then #4 again | first: no `SeekerAnalysis`, no #12; second: profile built, one #12 |
| T-SAGA-ResumeIntake-07 | A / BC-09 | #5 for a replaced resume (BC-04 double returns no decisions) | `OnParsedInformationCorrectedRecordFeedback` | `Success` with 0 recorded; INFO log; not retried |
| T-SAGA-ResumeIntake-08 | S | seeker with #11 (parse failed) | seeker completes Level 2 by hand | #4 → #12 → matches; NTF had sent the "parsing failed" message |

---

## 5. Saga 4: JobPublicationToMatching (choreography, parallel branches)

### 5.1 Header

| Item | Value |
|---|---|
| Trigger | `JobPublished` #22 (publish, resume, renew, reinstate, partner import; Q-GAP-04) |
| Style | **Choreography** (TD §16.3). Three independent branches: analysis → matching; search index + saved-search alerts; activity log. A coordinator would add nothing because each branch upserts by `jobPostingId` and none depends on another's success. |
| Persistence | Owned: `cv_job_analysis.job_analysis`; `matching.job_matching_view`, `recalculation_task`, `shortlist`; JD OpenSearch index + `job_discovery` saved-search match rows; `activity_tracking` records. |
| Idempotency keys | Inbox; upsert by `jobPostingId`; #13 `profileVersion` + source fingerprint; MR task dedupe; JD one #33 per `(savedSearchId, jobPostingId)` (AC-BC12-28). |
| Timeouts | None (no coordinator). Kernel retries per branch. |
| End state | Listing searchable (AC-BC12-09, cache ≤ 60 s); Job Requirement Profile built (#13); candidates ranked, shortlist generated (#15 to the employer, #14 per crossing seeker); #33 for matching saved searches; ACT record. |
| Traces | US-38 AC1–AC3; US-43; US-44 AC1–AC2; US-24 AC3; US-51 AC3. AC-BC07-03, -13; AC-BC09-16; AC-BC11-20, -21, -39, -41; AC-BC12-09, -28, -35; AC-BC10-02. NFR-09 (≥ 500 #22/day). TD §16.3; EM §4.2. |

### 5.2 Steps

| # | Branch / step | Event / command | Module | Handler / class | Status |
|---|---|---|---|---|---|
| 1 | Publish | `PublishJobPosting` (etc.) → #22 | BC-07 | command handlers | Owned |
| 2a | Analyze | #22 → `AnalyzeJobPosting(PUBLISHED)` → #13 | BC-09 | `cv-job-analysis.OnJobPublished` | Owned |
| 2b | Mark recommendable | #22 → `MarkJobRecommendable` + `JOB` task | BC-11 | `matching.OnJobPublished` | Owned |
| 2c | Rank and shortlist | #13 → job view profile upsert + `JOB` task → `RecalculationWorker` → #14 (crossings), `SHORTLIST` → `GenerateShortlist` → #15 | BC-11 | `matching.OnJobRequirementProfileUpdated`, `RecalculationWorker` | Owned |
| 3 | Index + alerts | #22 → `JobListingProjector.upsertFromPosting`, `MatchSavedSearchesHandler` → #33 (not for deactivated seekers, AC-BC12-35) | BC-12 | `job-discovery.JobPublishedSubscriber` | Owned |
| 4 | Log | #22 → employer activity | BC-10 | `activity-tracking.ActivityEventSubscriber` | Owned |
| 5 | Notify | #15 → employer members; #14 → seeker; #33 → alert | BC-15 | owned handlers | Owned |

### 5.3 Failure, compensation, timeout and escalation

| Failure | Compensation | Escalation |
|---|---|---|
| #13 reaches MR before #22 (different source modules) | MR stores the profile; the job is not `recommendable()` until #22 sets the status; #22 then enqueues the `JOB` task. Eventually consistent. | — |
| Job paused/expired/suspended (#25–#28) after #13 | MR withdraws (AC-BC11-41); a late `JOB` task computes nothing for a non-recommendable job. JD hides at once. | — |
| CVA analysis unavailable | Branch 2 retried; branches 3 and 4 unaffected. | DEAD on `cv-job-analysis.OnJobPublished`. |
| Posting not found in CVA (`JOB_POSTING_NOT_FOUND`) | REJECTED by design (BC-09 §9.1). | — |
| Repeated #22 (resume/renew/reinstate) | Upserts; no duplicate #33 for the same pair. | — |

### 5.4 Test scenarios

| ID | Level / module | Given | When | Then |
|---|---|---|---|---|
| T-SAGA-JobPublicationToMatching-01 | S | eligible seekers above threshold; a saved search with alerts on | employer publishes a job | listing searchable; #13; #15 to employer members; #14 to crossing seekers; one #33 per matching saved search; ACT record; all share the publish `correlationId` |
| T-SAGA-JobPublicationToMatching-02 | A / BC-11 | no view for job J | #13 for J, then #22 for J | after #13: no matches, J not recommendable; after #22: one `JOB` task; worker creates matches |
| T-SAGA-JobPublicationToMatching-03 | A / BC-11 | J recommendable with matches | #25 for J, then a late #13 for J | matches withdrawn; no new `MatchGenerated` |
| T-SAGA-JobPublicationToMatching-04 | A / BC-12 | saved search of a deactivated seeker and of an active seeker | #22 matching both | one #33 (active seeker only) |
| T-SAGA-JobPublicationToMatching-05 | A / BC-12 | #33 already sent for (search, J) | #22 for J again (resume) | listing upserted; no second #33 |
| T-SAGA-JobPublicationToMatching-06 | S | CVA analysis forced `UNAVAILABLE` | publish a job | listing searchable and ACT record exist; no #13 yet; after recovery #13 and matches follow |

---

## 6. Saga 5: PartnerJobIngest (choreography behind an ACL)

### 6.1 Header

| Item | Value |
|---|---|
| Trigger | `ImportPartnerFile` (CSV upload, 202) by the partner's user or ADMIN |
| Style | **Choreography.** PI owns a local worker for the file; the cross-module step is #35 → JP. No feedback event (G-XQ-41). |
| Persistence | Owned: `partner_integration.import_run`, `import_row_error`, `external_job_reference` (payload hash); `job_posting.job_posting` (unique `(partner_id, external_job_ref)`). |
| Idempotency keys | PI hash per `externalJobRef` (unchanged → no #35); JP unique `(partnerId, externalJobRef)` + `PartnerReimportPolicy`; inbox. #35 is partitioned by `partnerId`. |
| Timeouts | Worker every 10 s, one run at a time per partner. **SAGA:** a run in `RUNNING` with `started_at` older than `jobsite.partner.import.stuck-after` (default `PT30M`) is reclaimed. |
| End state | Run `COMPLETED` (or `FAILED` for an unreadable file); each row: posting created (`ACTIVE`, #22), updated (#23 or silent), unchanged, PI row error, or JP REJECTED (inbox, metric). |
| Traces | US-49 AC2; US-50 AC3–AC4; US-51 AC1–AC3. AC-BC08-07, -08, -09, -10, -11, -13, -14; AC-BC07-29, -30, -32, -33. TD §10; EM §4.3; G-XQ-40, G-XQ-41. |

### 6.2 Steps

| # | Step | Event / command | Module | Handler / class | Status |
|---|---|---|---|---|---|
| 1 | Queue file | `ImportPartnerFile` → `import_run` `QUEUED` (202) | BC-08 | `ImportPartnerFileService` | Owned |
| 2 | Process rows | worker → per row `ImportPartnerJob` (map, tag source, `JobPostingSchemaCompliance` sync check, hash) → #35 | BC-08 | `ImportRunWorker` → `ImportPartnerJobHandler` | Owned |
| 2r | Reclaim stuck run | runs `RUNNING` past `stuck-after` → back to processing from row 1; rows already published are skipped by the hash | BC-08 | `ImportRunWorker` | **SAGA** |
| 3 | Apply in JP | #35 → `ImportFromPartner` → create (#22) / update (#23 or silent) / renew (#22) / reject ARCHIVED | BC-07 | `job-posting.JobImportedFromPartnerSubscriber` → `ImportFromPartnerHandler` | Owned |
| 4 | Continue | #22 → Saga 4 | — | — | — |

### 6.3 Failure, compensation, timeout and escalation

| Failure | Compensation | Escalation |
|---|---|---|
| PI row error (mapping, backlink, identifier, compliance) | Row reported in the run; no #35. | — |
| Partner suspended during the run | Remaining rows `PARTNER_NOT_APPROVED`; existing postings untouched. | — |
| JP business rejection of #35 | Inbox REJECTED with code; metric `jobposting_partner_import_rejected_total{code}`; no feedback to PI. **Known limit:** PI has stored the hash, so re-uploading the same row is skipped as unchanged (Q-SAGA-06). | ops dashboard |
| JP `UNAVAILABLE` (e.g. taxonomy reader) | FAILED, retried. Because #35 is keyed by `partnerId`, **all later #35 of that partner wait** (KF-4). | DEAD on `job-posting.JobImportedFromPartnerSubscriber` halts that partner's imports until replay (Q-SAGA-02). |
| Worker crash in the middle of a run | Reclaim (step 2r). | WARN when a run is reclaimed. |

### 6.4 Test scenarios

| ID | Level / module | Given | When | Then |
|---|---|---|---|---|
| T-SAGA-PartnerJobIngest-01 | S | APPROVED partner with an ACTIVE mapping | upload a CSV with 3 valid rows | run `COMPLETED` with 3 accepted; 3 `ACTIVE` partner postings with source name and backlink; listed and analyzed (Saga 4) |
| T-SAGA-PartnerJobIngest-02 | A / BC-08 | CSV: 1 valid row, 1 without URL | worker run | 1 #35; row 2 error `BACKLINK_MISSING` with its row number |
| T-SAGA-PartnerJobIngest-03 | A / BC-08 | row already imported with the same payload | worker run | no #35; counted as unchanged |
| T-SAGA-PartnerJobIngest-04 | A / BC-07 | #35 with an inactive taxonomy code, then a valid #35 of the same partner | handlers | first REJECTED with code, metric +1, no posting; second processed (REJECTED does not block) |
| T-SAGA-PartnerJobIngest-05 | A / BC-07 | known refs in ACTIVE, EXPIRED (future `validThrough`), PAUSED, ARCHIVED | #35 for each | update (+#23 if changed); renew (#22); silent update; `JOB_POSTING_PARTNER_POSTING_ARCHIVED` |
| T-SAGA-PartnerJobIngest-06 | A / BC-08 | run `RUNNING` since `now − 31 min`, 2 of 4 rows already published | worker run | run reclaimed, WARN; rows 1–2 skipped by hash; rows 3–4 published; run `COMPLETED` |
| T-SAGA-PartnerJobIngest-07 | A / BC-08 | partner suspended after row 1 | worker continues | rows 2+ `PARTNER_INTEGRATION_PARTNER_NOT_APPROVED`; row 1's posting untouched |

---

## 7. Saga 6: ModerationAction (synchronous orchestration by BO)

### 7.1 Header

| Item | Value |
|---|---|
| Trigger | An admin command in BC-14: `ModerateJobPosting(SUSPEND / REMOVE / REINSTATE)`, `DeactivateJobSeeker` / `ReactivateJobSeeker`, `DeactivateEmployer` / `BanEmployer` / `ReinstateEmployer`, verification and revocation commands (Saga 2). |
| Style | **Synchronous orchestration** per command by `AdminActionExecutor` / `AdminActionChain` (one `correlationId` per action, owner calls nested REQUIRES_NEW, K-47), then **choreography** of the owner's events. |
| Persistence | Owned: `back_office.admin_audit_entry` (immutable), `moderation_case`. **SAGA (conditional on Q-SAGA-03):** `back_office.admin_follow_up` (`id`, `correlation_id`, `action`, `target_user_account_id`, `admin_id`, `status` PENDING/DONE/GAVE_UP, `attempts`, `next_attempt_at`, `last_error`, `created_at`). |
| Idempotency keys | Owner transitions are state-guarded (a repeated suspend → `JOB_POSTING_INVALID_TRANSITION`, audited REJECTED); IAM `disableUserAccount` / `enableUserAccount` are idempotent; `admin_follow_up` unique `(correlation_id, action, target_user_account_id)`. |
| Timeouts | Synchronous; no timeout beyond the request. Follow-up retries (Q-SAGA-03 default): every 5 min for up to 24 h. |
| End state | Owner state changed and audited (#38 per step); downstream: job hidden, matches withdrawn, employer notified with the reason (mandatory), open applications closed (on #28); for account actions see Saga 7. |
| Traces | US-57 AC2–AC4; US-54 AC1–AC2; US-52 AC2, AC4; US-84 (closure). AC-BC07-17, -23, -24; AC-BC14-06, -07, -18, -19; AC-BC12-33; AC-BC11-41; AC-BC13-12; AC-BC15-24. NFR-22, NFR-147. TD §13; EM §4.6; G-XQ-11, G-XQ-20, G-XQ-42; BC-14 C-3. |

### 7.2 Steps (job moderation; account actions continue in Saga 7)

| # | Step | Event / command | Module | Handler / class | Status |
|---|---|---|---|---|---|
| 1 | Check and route | MFA, role, reason → owner call (`JobPostingModerationApi.suspend / remove / reinstate`) | BC-14 → BC-07 | `ModerateJobPostingHandler` → `AdminActionExecutor` | Owned |
| 2 | Audit | `AdminAuditEntry` + #38 after the owner returns (ACCEPTED or REJECTED) | BC-14 | `AdminActionExecutor` | Owned |
| 3 | REMOVE from non-suspended | suspend (#28), then remove (#27) only if the suspend was ACCEPTED; one `ModerationCase`, two audits, one `correlationId` | BC-14 → BC-07 | `AdminActionChain` | Owned |
| 4 | IAM follow-ups (account actions) | after an ACCEPTED owner step: `disableUserAccount` / `enableUserAccount` per account; a failed step is stored as `admin_follow_up` PENDING and retried | BC-14 → BC-01 | `AdminActionChain` + **`application.process.AdminFollowUpRetrier`** | Owned (manual retry); **SAGA conditional on Q-SAGA-03** |
| 5a | #28 fan-out | JD remove; MR `JOB_WITHDRAW`; NTF employer (mandatory, with reason); APP close `SUBMITTED`/`VIEWED` applications | BC-12, BC-11, BC-15, BC-13 | `job-discovery.JobStatusChangedSubscriber`; `matching.OnJobSuspended`; `notification.OnJobSuspended`; `application-tracking.OnJobSuspended` → `ApplicationClosureWorker` | Owned |
| 5b | #27 fan-out | JD remove; MR drop shortlist active view | BC-12, BC-11 | owned handlers | Owned |
| 5c | REINSTATE | JP → #22 → Saga 4 (re-index, re-analyze, recommendable). Applications closed by #28 stay `CLOSED`. | BC-07 → … | — | Owned |

### 7.3 Failure, compensation, timeout and escalation

| Failure | Compensation | Escalation |
|---|---|---|
| Owner rejects the first step | Audited REJECTED; no follow-up; the controller returns the owner's code. | — |
| Suspend ACCEPTED, remove rejected | The posting stays `SUSPENDED` (a safe state); the admin retries remove. | — |
| IAM follow-up fails (e.g. provider unavailable) | Owner change stays (R-SAGA-6). Per-member steps of one employer action are independent (Phase 5, P3-PH5-B1): one failing member does not stop the others and each UNAVAILABLE member gets its own PENDING follow-up. With Q-SAGA-03 default: PENDING follow-up retried every 5 min (idempotent). Without it: the admin retries manually (current BC-14). | After 24 h: `GAVE_UP`, ERROR log, listed in `GET /api/v1/admin/follow-ups?status=GAVE_UP` (SAGA, conditional). |
| Crash after the owner commit and before the audit insert | One audit entry lost (accepted, G-XQ-20); ERROR log with the `correlationId`. | ERROR log |
| Downstream handler DEAD (e.g. JD did not hide) | Baseline R-SAGA-5. | DEAD metric |

### 7.4 Test scenarios

| ID | Level / module | Given | When | Then |
|---|---|---|---|---|
| T-SAGA-ModerationAction-01 | S | `ACTIVE` job with matches, 2 open applications, listed | admin suspends with a reason | `SUSPENDED`; listing hidden; matches withdrawn; employer members get the mandatory email with the reason; both applications `CLOSED`; one #38 ACCEPTED; all share the admin action's `correlationId` |
| T-SAGA-ModerationAction-02 | A / BC-14 | `ACTIVE` job; variant where the suspend is rejected | `ModerateJobPosting(REMOVE)` | suspend then remove, 2 audits, same `correlationId`, one `ModerationCase`; variant: remove never called, 1 audit REJECTED |
| T-SAGA-ModerationAction-03 | A / BC-14 | job already `SUSPENDED` | `ModerateJobPosting(SUSPEND)` | audit REJECTED with `JOB_POSTING_INVALID_TRANSITION`; problem+json with `auditEntryId` |
| T-SAGA-ModerationAction-04 | S | suspended job with closed applications | admin reinstates | `ACTIVE`; #22; listed and recommendable again; applications remain `CLOSED` |
| T-SAGA-ModerationAction-05 | A / BC-14 | employer with members O, R; IAM double fails for R | `BanEmployer` | O disabled; R step audited REJECTED; (Q-SAGA-03 default) one `admin_follow_up` PENDING for R |
| T-SAGA-ModerationAction-06 | A / BC-14 | PENDING follow-up for R; IAM double recovers; variant still failing at `created_at + 24h` | `AdminFollowUpRetrier.run()` | R disabled, follow-up DONE, audit entry ACCEPTED for the retry; variant: `GAVE_UP`, ERROR log, listed by the admin query |
| T-SAGA-ModerationAction-07 | A / BC-14 | owner call succeeds; audit repository throws | any routed command | ERROR log with `correlationId`; owner change kept; response reports the failure |

---

## 8. Saga 7: AccountDeactivationCascade (choreography + BO IAM step)

### 8.1 Header

| Item | Value |
|---|---|
| Triggers | 7.A `JobSeekerDeactivated` #9 (self or admin); 7.B `JobSeekerReactivated` #48; 7.C `EmployerDeactivated` #21d (deactivate or ban, admin only); 7.D `EmployerReactivated` #51. |
| Style | **Choreography.** Login disable/enable is a synchronous BO follow-up (Saga 6 step 4). |
| Persistence | Owned projections (MR `seeker_matching_view.active`, `job_matching_view.employer_active`; JD alert state). **SAGA:** `job_posting.employer_pause_task` (PK `(employer_id, job_posting_id)`, `status`, `attempts`, `created_at`). |
| Idempotency keys | State-based handlers (set, never toggle); inbox; `employer_pause_task` PK; `pauseBySystem` on a non-`ACTIVE` posting is a no-op. |
| Timeouts | None; worker `fixedDelay` 1 s for pause tasks. |
| End state | 7.A: seeker hidden from every employer view, no recommendations or alerts, notified; admin case: login disabled. 7.B: included again, matches recalculated, profile rebuilt, alerts for new jobs, notified, logged; admin case: login enabled. 7.C: every `ACTIVE` posting `PAUSED` (#25 each → hidden, withdrawn), MR stops candidate recommendations, members notified and logins disabled. 7.D: employer flag cleared in MR, notified, logins enabled; **postings stay `PAUSED`** until the employer resumes them (#22). |
| Traces | US-16 AC1–AC2; US-27 AC1; US-52 AC2, AC4. AC-BC04-33, -34, -44; AC-BC11-11, -41, -42, -43; AC-BC12-34, -35; AC-BC07-27; AC-BC05-25, -28; AC-BC14-06, -07; AC-BC10-12; AC-BC15-24. NFR-39. EM #9, #21d, #48, #51; G-EV-01, G-EV-04, G-XQ-11. |

### 8.2 Steps

| # | Step | Event / command | Module | Handler / class | Status |
|---|---|---|---|---|---|
| A1 | Deactivate seeker | `DeactivateJobSeeker` (self, or BO `jobSeekers.deactivate`) → #9 | BC-04 | command handler | Owned |
| A2 | IAM disable (admin only) | BO follow-up `disableUserAccount` | BC-14 → BC-01 | `AdminActionChain` | Owned |
| A3 | MR exclude | #9 → `DeactivateSeeker`: `active = false`, `SEEKER` task (withdraw), `SEEKER_CLEANUP` (shortlists) | BC-11 | `matching.OnJobSeekerDeactivated` | Owned |
| A4 | JD alerts off | #9 → `SuspendAlertsForSeeker` | BC-12 | `job-discovery.JobSeekerDeactivatedSubscriber` | Owned |
| A5 | Notify | #9 | BC-15 | `notification.OnJobSeekerDeactivated` | Owned |
| A6 | Applications | (Q-SAGA-04 default) #9 → hide the seeker's applications from employer lists | BC-13 | **`application-tracking.OnJobSeekerDeactivated`** | **SAGA conditional** |
| B1 | Reactivate | `ReactivateJobSeeker` (self, or BO) → #48; admin case → BO `enableUserAccount` | BC-04, BC-14 | command handler; `AdminActionChain` | Owned |
| B2 | Fan-out | MR `ReactivateSeeker` (+ recalculation); CVA rebuild profile (CX-10 notes the missing BC-09 package row); JD resume alerts; NTF; ACT | BC-11, BC-09, BC-12, BC-15, BC-10 | `matching.OnJobSeekerReactivated`; BC-09 #48 handler (planner names it `cv-job-analysis.OnJobSeekerReactivated`); `job-discovery.JobSeekerReactivatedSubscriber`; `notification.OnJobSeekerReactivated`; `activity-tracking.ActivityEventSubscriber` | Owned |
| B3 | Applications | (Q-SAGA-04 default) #48 → show again | BC-13 | **`application-tracking.OnJobSeekerReactivated`** | **SAGA conditional** |
| C1 | Deactivate/ban employer | BO → `EmployerAdminCommands.deactivate / ban` → #21d; then BO disables every member login | BC-14 → BC-05 → BC-01 | `AdminActionChain` | Owned |
| C2 | Pause postings | #21d → `SchedulePostingPauses(employerId)`: one `employer_pause_task` per `ACTIVE` posting (one tx); worker → `PauseForEmployerDeactivation(jobPostingId)` → `pauseBySystem` → #25, **one posting per tx** | BC-07 | `job-posting.EmployerDeactivatedSubscriber`; **`application.process.EmployerPostingPauseWorker`** | Owned; **SAGA** (the package's "one transaction per posting" inside one handler is impossible, KF-1/KF-5; this also avoids a new multi-aggregate exception) |
| C3 | Hide / withdraw | each #25 → JD hide, MR withdraw (Saga 4 rules) | BC-12, BC-11 | owned handlers | Owned |
| C4 | MR employer flag | #21d → `DeactivateEmployerJobs` (`employerActive = false`, `JOB_WITHDRAW`) | BC-11 | `matching.OnEmployerDeactivated` | Owned |
| C5 | Notify | #21d (with reason) to all members | BC-15 | `notification.OnEmployerDeactivated` | Owned |
| D1 | Reinstate | BO → `reinstate` → #51; BO enables member logins | BC-14 → BC-05 → BC-01 | `AdminActionChain` | Owned |
| D2 | Fan-out | MR `ReactivateEmployerJobs`; NTF. JP resumes nothing (G-EV-04). | BC-11, BC-15 | `matching.OnEmployerReactivated`; `notification.OnEmployerReactivated` | Owned |

### 8.3 Failure, compensation, timeout and escalation

| Failure | Compensation | Escalation |
|---|---|---|
| IAM disable fails after an accepted deactivation/ban | Saga 6 step 4 (follow-up retry or manual). Until then a banned member could still log in and act (e.g. publish → #22 sets MR `employerActive = true` for that job). | Q-SAGA-03 |
| Pause worker crashes mid-employer | Remaining tasks are processed after restart; repeated #21d creates no new tasks (PK). | WARN when a task fails 3 times. |
| Reversal of 7.A / 7.C | #48 / #51 are the reversal events. **Not restored:** shortlist entries removed by `SEEKER_CLEANUP` (regenerated by recalculation, manual additions are lost); postings paused on #21d (employer resumes); alerts for jobs published while deactivated (AC-BC12-34). | — |
| Deactivation while deletion is requested | `JOB_SEEKER_PROFILE_INVALID_TRANSITION`. | — |

### 8.4 Test scenarios

| ID | Level / module | Given | When | Then |
|---|---|---|---|---|
| T-SAGA-AccountDeactivationCascade-01 | S | seeker with matches, shortlist entries, saved search with alerts | seeker deactivates (confirmed) | matches withdrawn, removed from shortlists, no recommendations; no #33 for new jobs; NTF email + in-app; public link 404; the seeker can still log in |
| T-SAGA-AccountDeactivationCascade-02 | S | seeker | admin deactivates via BO | as 01, plus login refused; self-reactivation → `JOB_SEEKER_PROFILE_ADMIN_DEACTIVATED` |
| T-SAGA-AccountDeactivationCascade-03 | S | deactivated seeker (admin case) | admin reactivates | #48; login enabled; profile rebuilt (#12); matches recalculated (#14 for crossings); alerts only for jobs published afterwards; NTF; ACT `SEEKER_REACTIVATED` |
| T-SAGA-AccountDeactivationCascade-04 | S | employer with 3 `ACTIVE`, 1 `DRAFT`, 1 `SUSPENDED` posting and 2 members | admin bans via BO | 3 postings `PAUSED` with 3 #25; listings hidden; MR stops candidate recommendations; both members notified with the reason and unable to log in |
| T-SAGA-AccountDeactivationCascade-05 | A / BC-07 | as 04 | #21d, then the worker; then #21d redelivered | 3 tasks; each worker run pauses exactly one posting per tx (repository spy) with actor `SYSTEM`; redelivery creates no task and no event |
| T-SAGA-AccountDeactivationCascade-06 | A / BC-07 | 3 tasks, worker fails after the first | worker restarted | the remaining 2 postings paused; 3 #25 in total |
| T-SAGA-AccountDeactivationCascade-07 | S | banned employer from 04 | admin reinstates; employer resumes one posting | #51; logins enabled; postings still `PAUSED` until the resume; after the resume #22 → recommendable and listed |
| T-SAGA-AccountDeactivationCascade-08 | A / BC-13 (Q-SAGA-04 default) | seeker with 2 applications | #9, then #48 | employer lists exclude both while deactivated; status changes → `APPLICATION_TRACKING_NOT_FOUND`; after #48 visible again |

---

## 9. Choreography vs orchestration: rationale

| Saga | Choice | Why |
|---|---|---|
| AccountDeletion | Orchestration | Legal completion must be provable (NFR-33/37): one place counts 7 acks, times out, escalates and emits #53 once. |
| EmployerVerification | Orchestration inside BC-05 | Two aggregates of one module plus an external call; the kernel forbids splitting them inside one handler (KF-5), so a worker and a state-based sync command keep each transaction to one aggregate. |
| ModerationAction | Synchronous orchestration | The admin needs an immediate, audited answer per step (FR-41). |
| ResumeIntake, JobPublicationToMatching, PartnerJobIngest, AccountDeactivationCascade | Choreography | Independent, idempotent upserts with a natural fallback; a coordinator would only add a single point of failure. Monitored by `correlationId` and the DEAD metric. |

---

## 10. Other cross-module flows (owned, no `SAGA` slices)

| Flow | Owner and mechanism | Compensation |
|---|---|---|
| Seeker/employer registration → OTP → #45 → activation | BC-04 / BC-05 call IAM `createUserAccount`; IAM #45 → `ActivateJobSeeker` / `ActivateEmployerAccount` | `deleteUnactivatedAccount` when the local save fails (XR-13) |
| Employer membership | BC-05 `AddMember` / `RemoveMember` ↔ IAM `grantEmployerRole` / `revokeEmployerRole` | reverse IAM call on save failure (AC-BC05-31) |
| Taxonomy release | BC-02 #36 → BC-09 `ReNormalizationWorker` → #12/#13 → MR; BC-04/BC-07 flag retired codes; BC-12 cache evict | idempotent per `(target, taxonomyVersion)` |
| Job expiry and renewal | BC-07 `JobExpiryScheduler` → #26 → JD/MR hide, NTF renewal offer, BC-13 `ApplicationClosureWorker` | renewal → #22 |
| Matching policy change | BC-14 → BC-11 → #18 → BO audit, MR `ALL` re-rank | rollback command (new version) |
| Weekly recommendations | BC-11 `WeeklyRecommendationScheduler` → #16 → NTF | resumable via `weekly_batch_run` |
| Activity retention | BC-10 `RetentionPurgeScheduler` | run stored as FAILED, retried next day |

---

## 11. `SAGA` slices for the planner

Test column abbreviations: AD = AccountDeletion, EV = EmployerVerification, RI = ResumeIntake, JP = JobPublicationToMatching, PI = PartnerJobIngest, MA = ModerationAction, DC = AccountDeactivationCascade (e.g. `AD-07` = `T-SAGA-AccountDeletion-07`).

All changes are module-internal. **No locked contract changes** (contracts stay as in the G2 cross-check). Conditional slices depend on the G2 answers in §12.

| Module | Slice | Contents | Tables / config | Tests |
|---|---|---|---|---|
| BC-04 job-seeker-profile | SAGA-AD-1 | Split the process manager into `AccountDeletionStartHandler` (#8) and `AccountDeletionAckHandler` (#46); `_DELETION_NOT_FOUND` kind `UNAVAILABLE` (F-1, F-3) | — | AD-01, -02, -05, -06 |
| BC-04 | SAGA-AD-2 | `OnAccountDeletionCompletedMarkDeleted` (#53 self-subscription); `MarkJobSeekerDeleted` on `DELETED` = success no-op (F-2) | — | AD-04, -11 |
| BC-04 | SAGA-AD-3 | Reconciler: missing contexts in WARN; escalation after `escalate-after` | `account_deletion.escalated_at`; `jobsite.jobseeker.deletion.escalate-after=P7D` | AD-07, -08, -09, -10 |
| BC-04 | SAGA-AD-4 | `ListAccountDeletions` query + `GET /api/v1/account-deletions` (ADMIN); BC-04 readers return empty for `DELETION_REQUESTED`/`DELETED` | — | AD-12 |
| BC-09 cv-job-analysis | SAGA-AD-5 | Purge guard (§2.5) | `purged_seeker` | AD-13, -20 |
| BC-11 matching | SAGA-AD-6 | Purge guard | `purged_seeker` | AD-14, -21 |
| BC-12 job-discovery | SAGA-AD-7 | Purge guard (events and seeker commands) | `purged_seeker` | AD-15, -22 |
| BC-13 application-tracking | SAGA-AD-8 | Purge guard (events and `ApplyToJob`) | `purged_seeker` | AD-17, -23 |
| BC-05 employer | SAGA-EV-1 | `OnEmployerActivated` opens the request only | — | EV-01 |
| BC-05 | SAGA-EV-2 | `VerificationAutoCheckWorker` | `jobsite.employer.verification.auto-check-delay=PT5S` | EV-02, -03, -04 |
| BC-05 | SAGA-EV-3 | `SyncEmployerVerificationStatus` + `EmployerVerificationProcess`; officer API implementation does two sends; approve checks employer `ACTIVE` | — | EV-03, -06, -07 |
| BC-05 | SAGA-EV-4 | `VerificationStatusReconciler` | `jobsite.employer.verification.reconcile-interval=PT5M` | EV-05 |
| BC-14 back-office | SAGA-EV-5 | `VerificationQueueAgeMonitor` | `jobsite.backoffice.verification-sla` (Q-SAGA-05) | EV-08 |
| BC-14 | SAGA-MA-1 (conditional Q-SAGA-03) | `admin_follow_up` + `AdminFollowUpRetrier` + admin list endpoint | `admin_follow_up`; retry `PT5M`, give up `PT24H` | MA-05, -06 |
| BC-07 job-posting | SAGA-DC-1 | `SchedulePostingPauses` + `EmployerPostingPauseWorker` | `employer_pause_task` | DC-05, -06 |
| BC-08 partner-integration | SAGA-PI-1 | Reclaim stuck runs | `jobsite.partner.import.stuck-after=PT30M` | PI-06 |
| BC-13 | SAGA-DC-2 (conditional Q-SAGA-04) | `OnJobSeekerDeactivated` / `OnJobSeekerReactivated` hide/show applications | `application.applicant_hidden boolean` | DC-08 |
| BC-01, BC-03, BC-10, BC-15 | — | No new slices; their existing slices carry the listed `T-SAGA` tests | — | AD-16, -18, -19 |

Level-S scenarios (`AD-24…27`, `EV-10…11`, `RI-01`, `RI-08`, `JP-01`, `JP-06`, `PI-01`, `MA-01`, `MA-04`, `DC-01…04`, `DC-07`) are written by the integration-engineer in Phase 4 once all participants of a saga are built.

---

## 12. Questions for G2

Only items that need a human decision. Everything else in this catalog is an architect default that G2 approves with the catalog.

| ID | Question | Recommended default |
|---|---|---|
| Q-SAGA-01 | What is the **legal maximum time** to complete an account deletion (NFR-33/37), and when must an incomplete one be escalated? | Escalate (ERROR + admin list) **7 days** after the request; legal completion deadline **30 days**. MoL/PEF to confirm. The 72 h timeout and 24 h re-publish (G-XQ-18) stay. |
| Q-SAGA-02 | May the dead-letter tool (`GET /actuator/inbox`, replay) be enabled in **production**? Today it runs only in `local`/`docker`. Without it, a DEAD purge row blocks the deletion forever, because a re-published #8 waits behind it (KF-4). Partner imports and every other saga are affected in the same way. | Yes: enable it in every profile, ADMIN with MFA, on the management port only (not public), and log every replay with the admin ID. |
| Q-SAGA-03 | Should failed **admin follow-up steps** (IAM login disable/enable after ban, deactivate, reinstate) be retried automatically (BC-14 C-3)? Without it, a banned member can still log in until an admin retries by hand. | Yes: BO stores the failed step and retries every 5 min for 24 h, then marks it given up with an ERROR log and an admin list. |
| Q-SAGA-04 | Should a **deactivated seeker's applications** be hidden from employers (US-16 AC2 "hidden from all employer views")? APP does not consume #9/#48 today. | Yes: APP subscribes to #9/#48 (Event Map subscriber change only, no contract change), hides the applications from employer lists and blocks status changes while deactivated, and shows them again on #48. |
| Q-SAGA-05 | What is the **service level for manual employer verification**? The process has no automatic timeout. | No automatic decision; WARN and a metric when the oldest open case is older than **5 working days**. |
| Q-SAGA-06 | After JP rejects a partner row, PI's unchanged-row hash skips the same row on re-upload, so a row that failed only because of a platform-side issue (e.g. an inactive taxonomy code that an admin later fixes) can never be imported unchanged. Accept, or add an override? | ADMIN may start an import run with `ignoreUnchangedHash = true` (BC-08 local command option); partners keep the normal behaviour. |
