# BC-15 Notification — Handover Package

| Field | Value |
|---|---|
| BC | BC-15 |
| Folder | `notification` |
| Java package | `org.jobsite.notification` |
| DB schema | `notification` |
| Type | **Generic** (gateway + policy layer; thin, Template rule 2) |
| Wave | 7 |
| Tactical Design § | §15 (Notifications row and note), plus §2, §2.1, §16.1, §20 Q4, Q6 |
| Stories | US-24 (with BC-12), US-26 (with BC-11), US-67, US-68, US-69, US-70, US-71; delivery parts of US-16 AC3, US-31 AC3, US-32 AC3, US-57 AC3, US-82 AC3, US-83 AC2 |
| Status | **REVISED DRAFT (G0 decisions applied, 2026-11-30)** |
| Date | 2026-11-28 (revised 2026-11-30) |
| Sources | TD §15, §16.1, §20 · EM (re-synced 2026-11-30) §2 (#1, #2, #8, #9, #10, #11, #14, #15, #16, #19, #21a, #21b, #21d, #24, #26, #28, #33, #40, #41, #43, #44, #48–#51, #53), §3 "Notification", §4, §5, §6, §8 item 4 · CSV row "Notification" · `build/questions.md` §F, §G, §H (Q-DOM-04 answered) · `build/reviews/P0b.cross-read.arch.md` · 00-Shared-Foundations (revised) §7.2, §7.3 (channel policy), §8.5, Appendix C-5 · BC-01, BC-04, BC-05, BC-07, BC-12, BC-13 packages |

### Revision log (2026-12-23, BC-15 erratum, orchestrator ruling Q-BC15-P01)
- The mandatory notification set is the human's G0 §I answer BC15-Q12 / FND C-5 (`build/questions.md` §I): account locked (#43), deletion request received + final confirmation (#8, #53), job suspended (#28), verification rejected/revoked (#49, #50). This supersedes the earlier text that listed only `ACCOUNT_LOCKED_ALERT` as mandatory (§5.4 `mandatory` flag, glossary, unit case U17).

### Revision log (2026-11-30, G0 decisions)

- **Channel policy filled** from Q-DOM-04 (§H, FND-Q15, BC15-Q00): SMS only for essentials. IAM sends activation/OTP, password reset and employer registration codes through `IdentityMessageSender` (G-XQ-43); BC-15 sends SMS (+ email) only for account locked (#43). Email + in-app for everything else; weekly digest email + in-app. Channel slices are **no longer blocked**.
- **`mandatory` flag** on every policy row (Foundations C-5): `true` for the six types decided at G0 §I (BC15-Q12 / FND C-5): `ACCOUNT_LOCKED_ALERT` (#43), deletion request received and final confirmation (#8, #53), job suspended (#28), verification rejected and revoked (#49, #50); `false` for all others (2026-12-23 erratum). Whether some of these should be mandatory is a **new open DEFAULTABLE question BC15-Q12**. The former BC15-Q05 essential list is superseded.
- **New events consumed** (G-EV-01…04, G-EV-06): #48 `SEEKER_REACTIVATED`, #49 `EMPLOYER_VERIFICATION_REJECTED` (with reason, US-31 AC3), #50 `EMPLOYER_VERIFICATION_REVOKED` (with reason), #51 `EMPLOYER_REACTIVATED`, #53 `ACCOUNT_DELETION_COMPLETED`.
- **Deletion confirmation race fix** (G-EV-06, XR-11, XR-36, G-XQ-18): on #8 the handler stores a contact snapshot in `pending_deletion_confirmation` and sends "request received"; it dedupes per `(jobSeekerId, ACCOUNT_DELETION_CONFIRMATION)` so STALLED re-publishes of #8 send nothing. On #53 it sends the final confirmation to the snapshot and then erases the snapshot. BC15-Q06 resolved.
- **Recipients** (XR-14, XR-35, G-XQ-09): employers via BC-05 `EmployerMembershipReader.memberUserAccountIds(EmployerId)`; job owner for #26/#28 via BC-07 `JobPostingReader` → `employerId` → members; #24 not notified in Phase 1 (type removed from the catalog; handler acks). Neutral salutations (no personal names).
- **Kernel types** (XR-03, XR-49, G-XQ-44): `ContactLookupPort` uses kernel `UserAccountId`; #43 field is `userAccountId`.
- **Settings** (G-XQ-15): application properties only (`jobsite.notification.*`); BC-15 does not consume #39 in Phase 1.
- **#41 with `jobSeekerId = null`** (purged application closed, BC-13 C-2): the seeker notification is skipped.
- Appendix A: every question has a Resolution line. Appendix B updated. Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Deliver email, SMS and in-app notifications for business events: templates, user preferences (immediate / digest), in-app notification center, delivery log, SMS opt-in. Business modules only publish events; this module decides recipient, channel and template, so no business module depends on a gateway (CSV row; TD §15).

**Thin generic module.** §5–§7 describe the **port contract, adapters and the policy layer**, not a rich domain model. Four use-case groups:

| UC | Use-case group | Status |
|---|---|---|
| UC1 | **Dispatch**: event → recipients → channels → in-app item / delivery / digest item → gateway, with retries | Unblocked: production channel policy per Q-DOM-04 (§5.4) |
| UC2 | **Preferences**: per-type email / in-app on-off, email immediate/digest, SMS opt-in, unsubscribe link | Unblocked; only non-mandatory types can be turned off |
| UC3 | **In-app notification center**: list, unread count, real-time stream, mark read, delete | Unchanged |
| UC4 | **Admin**: email/SMS templates (AR + EN), delivery log search | Unchanged |

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| Subscribers for every event in EM §3 Notification row (#24 acknowledged only) | OTP / activation / password-reset / employer-registration codes and email-verification links: sent by BC-01 through `IdentityMessageSender` (G-XQ-43) |
| `NotificationGateway` port + Phase 1 logging stub (Foundations §7.3) | Real SMTP/SMS/Novu adapters (later, same port) |
| `ContactLookup` via BC-01 at send time (Q-GAP-05) | Storing email addresses or mobile numbers, **except** the deletion-confirmation contact snapshot (G-EV-06, §5.3) |
| Channel policy per Q-DOM-04 (`notification/channel-policy.yml`, §5.4) incl. `mandatory` flag | Non-essential SMS (Q-DOM-04: SMS is never used for non-essential messages) |
| Templates editable by admins in AR + EN with placeholders; neutral salutations | Marketing campaigns (no story); personal names in templates (G-XQ-09) |
| Preferences, digest, unsubscribe token | Per-match employer notifications (decided: shortlist summaries only, Q-DOM-06) |
| In-app center with SSE stream + unread counter | Inbound SMS "STOP" processing (BC15-Q08) |
| Delivery log with masked recipient, retries, final failure, `NotificationDeliveryFailed` #44 | Notifying seekers who saved a job on #24 (G-XQ-09) |
| Deletion confirmations: "request received" (#8) and final (#53) from a contact snapshot (G-EV-06) | Consuming `SystemSettingChanged` #39 (G-XQ-15) |

---

## §2 Ubiquitous language

| Term | Meaning |
|---|---|
| **Notification Type** | A business reason to notify, derived from one event and one audience (e.g. `APPLICATION_CONFIRMATION` from #40 to the seeker). Closed enum, §5.4. |
| **Channel** | `EMAIL`, `SMS`, `IN_APP`. |
| **Channel Policy** | Table: notification type → channels allowed and on by default, default email frequency, `essential`, `mandatory` (§5.4, Q-DOM-04). |
| **Essential notification** | Q-DOM-04 category that may use SMS. In BC-15 only `ACCOUNT_LOCKED_ALERT`; the other essentials (OTP, password reset, employer registration code) are sent by BC-01. |
| **Mandatory notification** | Row flag `mandatory = true`: the user cannot turn the type off (US-68 AC3). Phase 1: the six types of BC15-Q12 (G0 §I): account locked, deletion request received, deletion final confirmation, job suspended, verification rejected, verification revoked (2026-12-23 erratum). |
| **Recipient** | A user account (`UserAccountId`). Seekers: `UserAccountId.value = jobSeekerId.value` (G-XQ-12); employers: every member account from `memberUserAccountIds` (G-XQ-09). |
| **Contact Details** | Email, mobile, verification flags and preferred language, read from BC-01 `ContactLookup` at send time; never logged in clear. |
| **Deletion Contact Snapshot** | Copy of a seeker's verified email and preferred language taken on #8, used only for the two deletion confirmations and erased after #53 (G-EV-06). |
| **Notification Preference** | Per user and type: email on/off, in-app on/off, email frequency `IMMEDIATE` / `DIGEST`. |
| **SMS Opt-in** | User consent for non-essential SMS; valid only with a verified mobile (US-70 AC2). No Phase 1 type uses non-essential SMS, so the flag is stored for later types. |
| **In-app Notification** | Item in the user's notification center: type, category, params, action link, read/deleted flags. |
| **Delivery** | One attempt chain to send one email or SMS to one recipient; also the **delivery log** row (US-71). |
| **Digest** | One email bundling `DIGEST` items for a recipient, sent on a schedule. |
| **Template** | Text for (template key, channel, language) with `{{placeholder}}` params. Neutral salutation (e.g. "Hello,"), no personal name. |
| **Masked address** | e.g. `a***@e***.ps`, `+97059*****23`. |
| **Candidate / Employer** | Role terms (Domain Analysis §16). |

---

## §3 Context relationships

| Other context | Direction | Pattern | What flows |
|---|---|---|---|
| BC-01 Identity & Access | NTF downstream | OHS, sync `ContactLookup` (Q-GAP-05) + event #43 | contact data by kernel `UserAccountId`; `AccountLocked` → security alert. IAM keeps contact data for `identity-access.deletion-contact-grace-minutes` (60) after #8 so the snapshot succeeds (G-EV-06). |
| BC-04 Job Seeker Profile | NTF downstream | Published events | #1, #2, #8, #9, #48, #53 |
| BC-09 CV & Job Analysis | NTF downstream | Published events | #10, #11 |
| BC-11 Matching | NTF downstream | Published events | #14 (seeker only), #15, #16 |
| BC-05 Employer | NTF downstream | Published events + sync `EmployerMembershipReader.memberUserAccountIds` (XR-14) | #19, #21a, #21b, #21d, #49, #50, #51; employer → member accounts |
| BC-07 Job Posting | NTF downstream | Published events + sync `JobPostingReader` | #24 (ack), #26, #28; job → employer, job title for templates |
| BC-12 Job Discovery | NTF downstream | Published events | #33 (with v1 field `delivery` IMMEDIATE/DIGEST) |
| BC-13 Application Tracking | NTF downstream | Published events + sync `ApplicationReader` (fallback) | #40, #41 (v1 ID fields, G-XQ-08) |
| External email / SMS providers | NTF upstream of them | ACL (`NotificationGateway` adapters) | outbound messages, delivery receipts |
| Any subscriber of #44 | NTF upstream | Published event | `NotificationDeliveryFailed` (no subscriber in Phase 1) |

---

## §4 Stories covered

| Story | Summary | NTF part |
|---|---|---|
| US-24 | Saved searches with alerts (immediate/digest) | AC3 delivery of `SavedSearchMatched`, honouring `delivery` (AC2); saving/editing is BC-12 |
| US-26 | Weekly job recommendations | AC2 delivery via email + in-app, AC3 turn off; generation is BC-11 |
| US-67 | Email notifications with templates | all |
| US-68 | Notification preferences | all |
| US-69 | In-app notification center | all |
| US-70 | Essential SMS with opt-in | AC2–AC4 mechanics; AC1 essentials sent by BC-01 (codes) and BC-15 (account locked) |
| US-71 | Delivery logs | all |
| US-16 AC3, US-31 AC3, US-32 AC3, US-57 AC3, US-82 AC3, US-83 AC2 | owner stories | delivery of the confirmation / notice only |

---

## §5 Port contract, adapters and policy layer

### §5.1 Ports (in `domain.port`)

```java
/** TD §15 port. Pure transport: content is already rendered and the address already resolved (BC15-Q01). */
public interface NotificationGateway {
    Result<DeliveryReceipt> send(OutboundMessage message);
}
public record OutboundMessage(DeliveryId deliveryId, UserAccountId recipientId, TemplateKey templateKey,
                              Channel channelHint, String address, Language language,
                              String subject /* EMAIL only, else null */, String body, String senderId /* SMS */) {}
public record DeliveryReceipt(String providerMessageId, ReceiptStatus status /* SENT, DELIVERED */) {}
// failures: Error.unavailable("NOTIFICATION_GATEWAY_UNAVAILABLE", …) → retry; Error.validation("NOTIFICATION_ADDRESS_REJECTED", …) → final FAILED

/** Decision Q-GAP-05: contact data from BC-01 at send time. Kernel UserAccountId (XR-03). */
public interface ContactLookupPort {
    Optional<RecipientContact> find(UserAccountId id);   // empty if unknown or purged
}
public record RecipientContact(UserAccountId id, String email, boolean emailVerified,
                               String mobile, boolean mobileVerified, Language preferredLanguage) {}

/** Employer recipients: all member accounts, OWNER first (XR-14, G-XQ-09). */
public interface EmployerRecipientsPort {
    List<UserAccountId> memberAccounts(EmployerId employerId);
}
public interface JobInfoPort {
    Optional<JobInfo> find(JobPostingId id);                            // BC-07 JobPostingReader
}
public record JobInfo(JobPostingId id, EmployerId employerId /*nullable for partner*/, String title, Language titleLanguage) {}
public interface ApplicationInfoPort {
    Optional<ApplicationInfo> find(UUID applicationId);                 // BC-13 ApplicationReader (fallback)
}
public record ApplicationInfo(UUID applicationId, JobSeekerId jobSeekerId /*null if purged*/, JobPostingId jobPostingId, EmployerId employerId) {}
```

### §5.2 Adapters (in `infrastructure.adapter`)

| Port | Phase 1 adapter | Behaviour | Later |
|---|---|---|---|
| `NotificationGateway` | `LoggingNotificationGateway` (Foundations §7.3) | logs `channel, recipientId, templateKey, deliveryId` at INFO; never logs address or body; returns `DELIVERED` (`jobsite.adapters.notification-gateway=stub`); test switch to force `UNAVAILABLE` | `SmtpEmailGateway`, `SmsGatewayAdapter`, Novu |
| `ContactLookupPort` | `IdentityContactLookupAdapter` → BC-01 `ContactLookup.findContact(UserAccountId)` | maps `ContactDetails` | same |
| `EmployerRecipientsPort` | `EmployerMembersAdapter` → BC-05 `EmployerMembershipReader.memberUserAccountIds(EmployerId)` | empty list → no recipients (logged at INFO) | same |
| `JobInfoPort` | `JobPostingReaderAdapter` → BC-07 `JobPostingReader.findById(JobPostingId)` | maps `employerId` (UUID → `EmployerId`), `title`, `titleLanguage` | |
| `ApplicationInfoPort` | `ApplicationReaderAdapter` → BC-13 `ApplicationReader.findById` | | |
| In-app real-time push | `SseNotificationStream` (api layer, `SseEmitter` per connected user) fed by an after-commit listener on new `InAppNotification` | best effort; history and unread count are the source of truth | WebSocket / Novu |

All port calls are reads; under K-47 they join the inbox transaction read-only. BC-15 makes no nested cross-module `send`.

### §5.3 Thin model (in `domain.model`)

| Type | Kind | Fields (Java types) | Rules |
|---|---|---|---|
| `NotificationTemplate` | Aggregate root, id `TemplateId(UUID)` | `TemplateKey key` (`record TemplateKey(String value)`, `^[a-z][a-z0-9-]*$`), `Channel channel` (EMAIL, SMS, IN_APP), `Language language`, `String subject` (EMAIL only), `String body`, `UserAccountId updatedBy`, `Instant updatedAt` | unique `(key, channel, language)`; body non-blank (≤ 10 000; SMS ≤ 480); EMAIL needs subject; placeholders ⊆ `NotificationCatalog.allowedParams(key)`; a (key, channel) is usable only if both AR and EN exist (DoD-1). Templates are seeded only for channels the policy allows. |
| `NotificationPreferences` | Aggregate root, id `UserAccountId` | `Map<NotificationType, TypePreference> byType`; `TypePreference(boolean emailEnabled, boolean inAppEnabled, EmailFrequency emailFrequency /* IMMEDIATE, DIGEST */)`; `SmsOptIn smsOptIn(boolean optedIn, Instant changedAt)` | mandatory types cannot be disabled; a channel `NOT_ALLOWED` in the policy cannot be enabled; absent entry → defaults from `ChannelPolicy` |
| `InAppNotification` | Aggregate root, id `InAppNotificationId(UUID)` | `UserAccountId recipientId`, `NotificationType type`, `NotificationCategory category`, `Map<String,String> params`, `String actionPath` (nullable, e.g. `/jobs/{id}`), `UUID sourceEventId`, `Instant createdAt`, `Instant readAt`, `Instant deletedAt` | `markRead(now)` idempotent; `delete(now)` soft delete; only the recipient may act |
| `Delivery` | Aggregate root, id `DeliveryId(UUID)` (= `notificationId` in #44) | `UserAccountId recipientId`, `NotificationType type`, `Channel channel` (EMAIL/SMS), `TemplateKey templateKey`, `Map<String,String> params`, `UUID sourceEventId`, `ContactSource contactSource { LOOKUP, DELETION_SNAPSHOT }`, `DeliveryStatus status` (PENDING, SENT, DELIVERED, FAILED, SKIPPED), `int attempts`, `Instant nextAttemptAt`, `String maskedAddress`, `String lastErrorCode`, `Instant createdAt`, `Instant sentAt`, `Instant finalAt` | state machine below; params hold IDs and display values only, never contact data |
| `DigestItem` | Entity (owned by recipient's digest), id `UUID` | `UserAccountId recipientId`, `NotificationType type`, `Map<String,String> params`, `UUID sourceEventId`, `Instant createdAt`, `Instant digestedAt` | collected by `DigestScheduler` |
| `DeletionConfirmation` | Aggregate root, id `JobSeekerId` (G-EV-06) | `String email` (nullable; only if verified at capture), `Language preferredLanguage` (nullable), `Instant requestedAt`, `Instant capturedAt`, `DeliveryId requestDeliveryId` (nullable), `DeliveryId finalDeliveryId` (nullable), `Instant completedAt` (nullable), `Instant erasedAt` (nullable) | created once per seeker on the first #8 (later #8 → no-op, XR-36); `erase(now)` nulls `email` and `preferredLanguage` and sets `erasedAt` (row kept as an opaque tombstone for the dedupe); erased after the #53 delivery reaches a final status or by the safety sweep |

```mermaid
stateDiagram-v2
    [*] --> PENDING: dispatch
    PENDING --> SENT: gateway ok (receipt SENT)
    PENDING --> DELIVERED: gateway ok (receipt DELIVERED)
    SENT --> DELIVERED: provider receipt (later adapters)
    PENDING --> PENDING: UNAVAILABLE, attempts < max (backoff)
    PENDING --> FAILED: attempts = max or address rejected → NotificationDeliveryFailed #44
    PENDING --> SKIPPED: no contact / address not verified / preference changed before send
    DELIVERED --> [*]
    FAILED --> [*]
    SKIPPED --> [*]
```

### §5.4 Policy layer (in `domain.policy`)

**`NotificationCatalog`** (fixed code table, one row per type; source events from EM §3 Notification row). Template params never contain personal names (neutral salutation, G-XQ-09).

| NotificationType | Event (#) | Audience → recipient resolution | Template key | Category | Action path |
|---|---|---|---|---|---|
| `SEEKER_WELCOME` | `JobSeekerRegistered` (1) | seeker: `jobSeekerId` | `seeker-welcome` | ACCOUNT | `/profile` |
| `ONBOARDING_NUDGE` | `OnboardingLevelCompleted` (2) | seeker | `onboarding-next-level` | PROFILE | `/profile` |
| `ACCOUNT_DELETION_CONFIRMATION` | `AccountDeletionRequested` (8) | seeker, address from the deletion snapshot | `account-deletion-requested` | ACCOUNT | — |
| `SEEKER_DEACTIVATED` | `JobSeekerDeactivated` (9) | seeker; `reason` param only if `byAdmin` (BC15-Q09) | `seeker-deactivated` | ACCOUNT | — |
| `SEEKER_REACTIVATED` | `JobSeekerReactivated` (48) | seeker; param `byAdmin` | `seeker-reactivated` | ACCOUNT | `/profile` |
| `CV_REVIEW_REQUESTED` | `ResumeParsed` (10) | seeker | `cv-review-requested` | PROFILE | `/profile/cv-review` |
| `CV_PARSING_FAILED` | `ResumeParsingFailed` (11) | seeker | `cv-parsing-failed` | PROFILE | `/profile` |
| `NEW_MATCH` | `MatchGenerated` (14) | seeker only (Q-DOM-06) | `new-match` | MATCH | `/jobs/{jobPostingId}` |
| `SHORTLIST_READY` | `ShortlistGenerated` (15) | employer members of `employerId` | `shortlist-ready` | MATCH | `/employer/jobs/{jobPostingId}/shortlist` |
| `WEEKLY_RECOMMENDATIONS` | `WeeklyRecommendationsIssued` (16) | seeker | `weekly-recommendations` | MATCH | `/recommendations` |
| `EMPLOYER_WELCOME` | `EmployerRegistered` (19) | employer members | `employer-welcome` | ACCOUNT | `/employer` |
| `EMPLOYER_VERIFIED` | `EmployerVerified` (21a) | employer members | `employer-verified` | VERIFICATION | `/employer` |
| `EMPLOYER_VERIFICATION_PENDING` | `EmployerVerificationFailed` (21b) | employer members | `employer-verification-manual-review` | VERIFICATION | `/employer/verification` |
| `EMPLOYER_VERIFICATION_REJECTED` | `EmployerVerificationRejected` (49) | employer members; `reason` param (US-31 AC3) | `employer-verification-rejected` | VERIFICATION | `/employer/verification` |
| `EMPLOYER_VERIFICATION_REVOKED` | `EmployerVerificationRevoked` (50) | employer members; `reason` param | `employer-verification-revoked` | VERIFICATION | `/employer/verification` |
| `EMPLOYER_DEACTIVATED` | `EmployerDeactivated` (21d) | employer members; `reason` param (BC15-Q09) | `employer-deactivated` | ACCOUNT | — |
| `EMPLOYER_REACTIVATED` | `EmployerReactivated` (51) | employer members | `employer-reactivated` | ACCOUNT | `/employer/jobs` |
| `JOB_EXPIRED_RENEWAL_OFFER` | `JobExpired` (26) | members of the job's employer via `JobInfoPort` → `EmployerRecipientsPort`; partner job → none | `job-expired-renewal` | JOB | `/employer/jobs/{jobPostingId}` |
| `JOB_SUSPENDED` | `JobSuspended` (28) | as #26; `reason` param (US-57 AC3) | `job-suspended` | MODERATION | `/employer/jobs/{jobPostingId}` |
| `SAVED_SEARCH_ALERT` | `SavedSearchMatched` (33) | seeker; email frequency forced by payload `delivery` | `saved-search-alert` | JOB | `/jobs/{jobPostingId}` |
| `APPLICATION_CONFIRMATION` | `JobApplied` (40) | seeker (payload `jobSeekerId`) | `application-confirmation` | APPLICATION | `/applications/{applicationId}` |
| `NEW_APPLICATION` | `JobApplied` (40) | employer members (payload `employerId`) | `new-application` | APPLICATION | `/employer/applications/{applicationId}` |
| `APPLICATION_STATUS_CHANGED` | `ApplicationStatusChanged` (41) | seeker (payload `jobSeekerId`; `ApplicationInfoPort` only if the field is absent on an old envelope; `null` = purged → skip) | `application-status-changed` | APPLICATION | `/applications/{applicationId}` |
| `ACCOUNT_LOCKED_ALERT` | `AccountLocked` (43) | user `userAccountId` | `account-locked` | SECURITY | — |
| `ACCOUNT_DELETION_COMPLETED` | `AccountDeletionCompleted` (53) | seeker, address from the deletion snapshot | `account-deletion-completed` | ACCOUNT | — |

`JobDeadlineExtended` (#24) has no catalog type: not notified in Phase 1 (G-XQ-09).

**`ChannelPolicy`** — production table (Q-DOM-04, decided 2026-11-30; Foundations §7.3), loaded from `notification/channel-policy.yml` (classpath; overridable by config). Startup check: every catalog type has exactly one row, and `sms ≠ NOT_ALLOWED` only where `essential = true`; otherwise the application fails to start (`NOTIFICATION_CHANNEL_POLICY_INVALID`). Values: `ALLOWED_ON` (allowed, on by default), `ALLOWED_OFF` (allowed, off by default), `NOT_ALLOWED`.

| NotificationType | EMAIL | SMS | IN_APP | Default email frequency | essential | mandatory | Basis |
|---|---|---|---|---|---|---|---|
| `SEEKER_WELCOME` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 "everything else"; G-XQ-43 (welcome by NTF, code by IAM) |
| `ONBOARDING_NUDGE` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 |
| `ACCOUNT_DELETION_CONFIRMATION` | ALLOWED_ON | NOT_ALLOWED | NOT_ALLOWED | IMMEDIATE | no | false (BC15-Q12) | Q-DOM-04 deletion confirmation; in-app not used: login is disabled on #8 and NTF deletes in-app items in the same handler |
| `SEEKER_DEACTIVATED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false (BC15-Q12) | Q-DOM-04 |
| `SEEKER_REACTIVATED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04; G-EV-01 |
| `CV_REVIEW_REQUESTED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04; EM §4.1 |
| `CV_PARSING_FAILED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 |
| `NEW_MATCH` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | DIGEST | no | false | Q-DOM-04 matches; EM §5 "rate-limited and digested" |
| `SHORTLIST_READY` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 shortlists |
| `WEEKLY_RECOMMENDATIONS` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE (already a weekly digest) | no | false | Q-DOM-04 weekly digest; US-26 AC2 |
| `EMPLOYER_WELCOME` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04; registration SMS code is sent by IAM |
| `EMPLOYER_VERIFIED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 verification results |
| `EMPLOYER_VERIFICATION_PENDING` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 verification results |
| `EMPLOYER_VERIFICATION_REJECTED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04; US-31 AC3; G-EV-02 |
| `EMPLOYER_VERIFICATION_REVOKED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false (BC15-Q12) | Q-DOM-04; US-32 AC3; G-EV-03 |
| `EMPLOYER_DEACTIVATED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false (BC15-Q12) | Q-DOM-04 employer status |
| `EMPLOYER_REACTIVATED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 employer status; G-EV-04 |
| `JOB_EXPIRED_RENEWAL_OFFER` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 job expiry |
| `JOB_SUSPENDED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false (BC15-Q12) | Q-DOM-04 job suspension; US-57 AC3 |
| `SAVED_SEARCH_ALERT` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | from payload `delivery` | no | false | Q-DOM-04 saved-search alerts; US-24 AC2 |
| `APPLICATION_CONFIRMATION` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04 application status; US-82 AC3 |
| `NEW_APPLICATION` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04; US-82 AC3 |
| `APPLICATION_STATUS_CHANGED` | ALLOWED_ON | NOT_ALLOWED | ALLOWED_ON | IMMEDIATE | no | false | Q-DOM-04; US-83 AC2 |
| `ACCOUNT_LOCKED_ALERT` | ALLOWED_ON | ALLOWED_ON | NOT_ALLOWED | IMMEDIATE | **yes** | **true** | Q-DOM-04 essential "account locked" (SMS + email); US-68 AC3; in-app not used (the user cannot log in while locked) |
| `ACCOUNT_DELETION_COMPLETED` | ALLOWED_ON | NOT_ALLOWED | NOT_ALLOWED | IMMEDIATE | no | false (BC15-Q12) | Q-DOM-04 deletion confirmation; G-EV-06 (account no longer exists, email only) |

Row format (YAML): `NEW_MATCH: { email: ALLOWED_ON, sms: NOT_ALLOWED, inApp: ALLOWED_ON, defaultEmailFrequency: DIGEST, essential: false, mandatory: false }`. Default for `mandatory` when the key is absent: `false`. Changing a `mandatory` value (BC15-Q12 answer) is a configuration change, no migration.

| Policy / specification | Signature | Rule |
|---|---|---|
| `ChannelSelection` | `Set<Channel> select(NotificationType t, ChannelRow row, Optional<TypePreference> pref, SmsOptIn sms)` | start from row channels that are `ALLOWED_*`; user pref overrides `ALLOWED_ON/OFF` defaults for EMAIL/IN_APP; `row.mandatory` → pref ignored (channels never removed); SMS kept only if `row.essential` or `sms.optedIn` (mobile verification checked at send time); `NOT_ALLOWED` is never added |
| `EmailFrequencyRule` | `EmailFrequency frequency(NotificationType t, ChannelRow row, Optional<TypePreference> pref, Optional<String> payloadDelivery)` | `SAVED_SEARCH_ALERT` → payload `delivery`; `row.mandatory`, `ACCOUNT_DELETION_*` → IMMEDIATE; else pref, else row default |
| `RecipientResolution` | `List<UserAccountId> resolve(NotificationType t, EventFacts facts)` | per catalog column; seeker → `UserAccountId(jobSeekerId.value())`; employer → `EmployerRecipientsPort`; job owner → `JobInfoPort.employerId` → `EmployerRecipientsPort` |
| `ContactSourceRule` | `ContactSource source(NotificationType t)` | `ACCOUNT_DELETION_CONFIRMATION`, `ACCOUNT_DELETION_COMPLETED` → `DELETION_SNAPSHOT`; all others → `LOOKUP` |
| `RateLimitRule` | `boolean overDailyLimit(UserAccountId u, long sentToday)` | non-mandatory EMAIL/SMS above `jobsite.notification.max-per-user-per-day` (default 20) → the item goes to the digest instead (BC15-Q10) |
| `AddressMasker` | `String mask(Channel c, String address)` | email: first char + `***@` + first char of domain + `***` + TLD; mobile: country code + 2 digits + `*****` + last 2 |
| `DeliveryRetryPolicy` | `Optional<Instant> nextAttempt(int attempts, Instant now)` | backoff `1m, 5m, 15m, 1h, 6h`; `max-attempts` = `jobsite.notification.retry.max-attempts` (default 5) → empty = final FAILED |
| `SmsComplianceRule` | `String finalize(String body, boolean essential, String senderId)` | non-essential SMS bodies end with the localized opt-out text (`sms.opt-out-suffix` template); sender ID from `jobsite.notification.sms.sender-id` (US-70 AC4) |
| `UnsubscribeLinkRule` | `Map<String,String> addUnsubscribe(Map<String,String> params, UserAccountId u, NotificationType t, EmailFrequency f)` | digest emails (and types flagged "marketing" — none in Phase 1) get `unsubscribeUrl` with a signed token (`UnsubscribeTokenService`, HMAC, infrastructure) (US-67 AC3); never for mandatory types |

**Configuration** (application properties, G-XQ-15; no system settings, no #39): `jobsite.notification.max-per-user-per-day=20`, `jobsite.notification.retry.max-attempts=5`, `jobsite.notification.digest.cron=0 0 5 * * *` (UTC), `jobsite.notification.sms.sender-id`, `jobsite.notification.deletion-snapshot-max-days=30`, `jobsite.notification.channel-policy=classpath:notification/channel-policy.yml`.

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC15-01 | One source event creates at most one in-app item / delivery / digest item per `(sourceEventId, recipient, type, channel)`. Deletion confirmations are additionally deduped per `(jobSeekerId, type)`. | DB unique keys + `DispatchNotificationHandler` + `DeletionConfirmation` PK | EM §7.2; Foundations §6.3; XR-36 |
| INV-BC15-02 | Channels for a type come only from its `ChannelPolicy` row; every catalog type has a row (startup check). | `ChannelSelection`, `ChannelPolicyLoader` | Q-DOM-04; TD §20 Q4 |
| INV-BC15-03 | Mandatory types are always delivered on their policy channels; users cannot disable them (`NOTIFICATION_MANDATORY_NOT_OPTIONAL`). Phase 1: only `ACCOUNT_LOCKED_ALERT`. | `NotificationPreferences`, `ChannelSelection` | US-68 AC3; Foundations C-5 |
| INV-BC15-04 | User preferences (email/in-app on-off, immediate/digest) are applied to every non-mandatory notification. | `ChannelSelection`, `EmailFrequencyRule` | US-68 AC1, AC2; US-26 AC3 |
| INV-BC15-05 | SMS is allowed only for essential types (Q-DOM-04); a non-essential SMS would additionally need opt-in and a verified mobile at send time; opting in requires a verified mobile. | `ChannelPolicyLoader` startup check, `ChannelSelection`, `DeliveryWorker`, `ChangeSmsOptIn` | Q-DOM-04; FR-158; US-70 AC2, AC3 |
| INV-BC15-06 | Email is sent only to a verified email address; no contact / unverified → `SKIPPED` with code. | `DeliveryWorker` | Q-GAP-05 |
| INV-BC15-07 | Contact data is never logged; the delivery log holds only the masked address; event payloads hold IDs only. The only stored clear contact value is `DeletionConfirmation.email`, which is erased after the #53 delivery reaches a final status or after `deletion-snapshot-max-days`. | `AddressMasker`, `Delivery`, `DeletionConfirmation`, `DeletionSnapshotSweeper`, R18 | US-71 AC1; NFR-39; G-EV-06 |
| INV-BC15-08 | Every email and SMS has a delivery log row with type, recipient (masked), times, status SENT/DELIVERED/FAILED (or SKIPPED). | `Delivery` | US-71 AC1 |
| INV-BC15-09 | Failed sends are retried per `DeliveryRetryPolicy`; after the last attempt the status is FAILED and `NotificationDeliveryFailed` (#44) is published in the same transaction. | `Delivery`, `DeliveryWorker` | US-71 AC3; EM #44 |
| INV-BC15-10 | A template (key, channel) is usable only when both AR and EN versions exist; placeholders must be in the key's allowed set; EMAIL templates have a subject; no template uses a personal-name placeholder. | `NotificationTemplate`, `TemplateCatalogSpec` | US-67 AC2; DoD-1, DoD-9; G-XQ-09 |
| INV-BC15-11 | Every digest email carries a working unsubscribe link. | `UnsubscribeLinkRule` | US-67 AC3; FR-148 |
| INV-BC15-12 | Only the recipient can read, mark or delete their in-app notifications. | `InAppNotification` + handlers | US-69 AC4 |
| INV-BC15-13 | Non-essential SMS carry the sender ID and the opt-out text. | `SmsComplianceRule` | US-70 AC4 |
| INV-BC15-14 | On #8, the contact snapshot is taken and "request received" is dispatched at most once per seeker; on #53, the final confirmation is sent to the snapshot address (not to `ContactLookup`), then the snapshot is erased. | `OnAccountDeletionRequested`, `OnAccountDeletionCompleted`, `DeletionConfirmation`, `ContactSourceRule` | G-EV-06; US-16 AC3; XR-36 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `NotificationDispatcher` | Application service (used by all subscribers) | `Result<DispatchSummary> dispatch(NotificationType type, EventFacts facts, UUID sourceEventId)`; `record EventFacts(Map<String,String> params, JobSeekerId seeker, EmployerId employer, JobPostingId job, UUID applicationId, UserAccountId user, String payloadDelivery)` | resolve recipients → for each: load prefs → `ChannelSelection` → IN_APP: create `InAppNotification`; EMAIL IMMEDIATE / SMS: create `Delivery(PENDING, contactSource)`; EMAIL DIGEST: create `DigestItem`. All inserts in the inbox transaction (one module schema). No external call except the read-only resolution ports. |
| `DeliveryWorker` | Application service (scheduled, `fixedDelay` 2 s, batch 50, `FOR UPDATE SKIP LOCKED`) | `void runOnce()` → `SendDelivery(deliveryId)` per due row, one transaction each | contact by `ContactSourceRule` (LOOKUP → `ContactLookupPort`; DELETION_SNAPSHOT → `DeletionConfirmation`) → verification checks → template render → `SmsComplianceRule` → gateway → status update; on final failure publish #44; when an `ACCOUNT_DELETION_COMPLETED` delivery reaches a final status → `DeletionConfirmation.erase` in the same transaction |
| `DigestScheduler` | Application service (scheduled, cron `jobsite.notification.digest.cron`, default daily 05:00 UTC = 07:00 Palestine, BC15-Q07) | `void runOnce()` | per recipient with undigested items: one `Delivery(EMAIL, template "digest")` with item list params + unsubscribe link; mark items digested |
| `DeletionSnapshotSweeper` | Application service (scheduled daily) | `void runOnce()` | erases snapshots not yet erased with `capturedAt` older than `jobsite.notification.deletion-snapshot-max-days` (default 30); logs `seekerId` only |
| `TemplateRenderer` | Domain service | `Result<RenderedMessage> render(NotificationTemplate t, Map<String,String> params)` | replaces `{{name}}`; missing param → `NOTIFICATION_TEMPLATE_PARAM_MISSING` (delivery FAILED, not retried); HTML-escapes email bodies |
| `TemplateCatalogSpec` | Specification | `Set<String> allowedParams(TemplateKey k)` | from `NotificationCatalog` (e.g. `new-match`: `jobTitle`, `jobLink`, `matchScore`; `employer-verification-rejected`: `reason`, `verificationLink`) |
| `ChannelPolicyLoader` | Infrastructure (startup) | `ChannelPolicy load(Resource yml)` | validates completeness and the SMS-only-for-essentials rule; fails startup otherwise |
| `Clock`, `IdGenerator` | injected | | |

---

## §8 Events

Envelope TD §2.1 / Foundations §6.1; `version = 1`; evolution is additive-only (Q-PROC-01). Records in `org.jobsite.notification.contracts.events`.

### §8.1 Published

| Event | # | Trigger | Payload (Java record) | `aggregateType` / partition key |
|---|---|---|---|---|
| `NotificationDeliveryFailed` | 44 | `SendDelivery` reaching final failure | `record NotificationDeliveryFailed(UUID notificationId /* = deliveryId */, String channel, String reason /* error code, no contact data */)` | `Delivery` / `notificationId` |

NTF publishes no `SeekerDataPurged`: it is not one of the 7 purge contexts (§F, G-EV-06).

### §8.2 Consumed

All handlers: inbox dedupe by `eventId` (Foundations §6.3) **and** the unique keys of INV-BC15-01. Handler name `notification.On<EventName>`. Payload IDs are kernel typed IDs (XR-23).

| Event | # | Publisher | Reaction | Notes |
|---|---|---|---|---|
| `JobSeekerRegistered` | 1 | BC-04 | dispatch `SEEKER_WELCOME` | activation code is sent by BC-01 (G-XQ-43) |
| `OnboardingLevelCompleted` | 2 | BC-04 | dispatch `ONBOARDING_NUDGE` (param `level`) | |
| `AccountDeletionRequested` | 8 | BC-04 | if a `DeletionConfirmation` for `jobSeekerId` exists → do nothing more than the purge below (XR-36). Else: `ContactLookupPort.find` → create `DeletionConfirmation` (email only if verified, preferred language; empty contact → snapshot with null email) → dispatch `ACCOUNT_DELETION_CONFIRMATION` (`contactSource = DELETION_SNAPSHOT`). Then `PurgeRecipientData` (prefs, in-app items, digest items of the user) | G-EV-06; IAM keeps contact data for the grace period, so the lookup succeeds; lookup UNAVAILABLE → handler retry |
| `JobSeekerDeactivated` | 9 | BC-04 | dispatch `SEEKER_DEACTIVATED` (param `byAdmin`; `reason` only if `byAdmin`, BC15-Q09) | |
| `JobSeekerReactivated` | 48 | BC-04 | dispatch `SEEKER_REACTIVATED` (param `byAdmin`) | G-EV-01 |
| `ResumeParsed` | 10 | BC-09 | dispatch `CV_REVIEW_REQUESTED` (param `needsReviewCount`) | payload IDs + counts only (G-XQ-05) |
| `ResumeParsingFailed` | 11 | BC-09 | dispatch `CV_PARSING_FAILED` | |
| `MatchGenerated` | 14 | BC-11 | dispatch `NEW_MATCH` to the seeker only (job title via `JobInfoPort`) | Q-DOM-06 |
| `ShortlistGenerated` | 15 | BC-11 | dispatch `SHORTLIST_READY` (params `candidateCount`, job title via `JobInfoPort`) to members of `employerId` | |
| `WeeklyRecommendationsIssued` | 16 | BC-11 | dispatch `WEEKLY_RECOMMENDATIONS` (param `count`) | already a weekly digest |
| `EmployerRegistered` | 19 | BC-05 | dispatch `EMPLOYER_WELCOME` | registration code by BC-01 |
| `EmployerVerified` | 21a | BC-05 | dispatch `EMPLOYER_VERIFIED` | |
| `EmployerVerificationFailed` | 21b | BC-05 | dispatch `EMPLOYER_VERIFICATION_PENDING` | |
| `EmployerVerificationRejected` | 49 | BC-05 | dispatch `EMPLOYER_VERIFICATION_REJECTED` (param `reason`) | US-31 AC3; G-EV-02 |
| `EmployerVerificationRevoked` | 50 | BC-05 | dispatch `EMPLOYER_VERIFICATION_REVOKED` (param `reason`) | US-32 AC3; G-EV-03 |
| `EmployerDeactivated` | 21d | BC-05 | dispatch `EMPLOYER_DEACTIVATED` (param `reason`) | member logins are disabled by BO; email still reaches them |
| `EmployerReactivated` | 51 | BC-05 | dispatch `EMPLOYER_REACTIVATED` | G-EV-04 (template says postings must be resumed by the employer) |
| `JobDeadlineExtended` | 24 | BC-07 | acknowledge only | G-XQ-09 |
| `JobExpired` | 26 | BC-07 | dispatch `JOB_EXPIRED_RENEWAL_OFFER` | employer via `JobInfoPort` → members (G-XQ-09); partner job → no recipient |
| `JobSuspended` | 28 | BC-07 | dispatch `JOB_SUSPENDED` (param `reason`) | as #26 |
| `SavedSearchMatched` | 33 | BC-12 | dispatch `SAVED_SEARCH_ALERT` (payload `delivery`) | |
| `JobApplied` | 40 | BC-13 | dispatch `APPLICATION_CONFIRMATION` (seeker) + `NEW_APPLICATION` (members of payload `employerId`) | v1 fields (G-XQ-08) |
| `ApplicationStatusChanged` | 41 | BC-13 | dispatch `APPLICATION_STATUS_CHANGED` (params `oldStatus`, `newStatus`) to payload `jobSeekerId`; `null` → nothing (purged application, BC-13 C-2) | |
| `AccountLocked` | 43 | BC-01 | dispatch `ACCOUNT_LOCKED_ALERT` to `userAccountId` | field `userAccountId` (XR-49) |
| `AccountDeletionCompleted` | 53 | BC-04 | load `DeletionConfirmation(jobSeekerId)`; already completed → no-op; else dispatch `ACCOUNT_DELETION_COMPLETED` (`contactSource = DELETION_SNAPSHOT`), set `completedAt`; no snapshot → no delivery, log INFO | G-EV-06; US-16 AC3 |

A resolution port returning UNAVAILABLE makes the handler return `Error.unavailable(...)` → inbox retry (Foundations §6.3).

---

## §9 Integration

### §9.1 Events consumed → handler

| Event(s) | Handler class (`org.jobsite.notification.application.subscriber`) | Calls |
|---|---|---|
| #1, #2, #8, #9, #48, #53 | `OnJobSeekerRegistered`, `OnOnboardingLevelCompleted`, `OnAccountDeletionRequested`, `OnJobSeekerDeactivated`, `OnJobSeekerReactivated`, `OnAccountDeletionCompleted` | `DispatchNotificationHandler` (+ `CaptureDeletionContactHandler`, `PurgeRecipientDataHandler` for #8; `CompleteDeletionConfirmationHandler` for #53) |
| #10, #11 | `OnResumeParsed`, `OnResumeParsingFailed` | `DispatchNotificationHandler` |
| #14, #15, #16 | `OnMatchGenerated`, `OnShortlistGenerated`, `OnWeeklyRecommendationsIssued` | same |
| #19, #21a, #21b, #21d, #49, #50, #51 | `OnEmployerRegistered`, `OnEmployerVerified`, `OnEmployerVerificationFailed`, `OnEmployerDeactivated`, `OnEmployerVerificationRejected`, `OnEmployerVerificationRevoked`, `OnEmployerReactivated` | same |
| #24, #26, #28 | `OnJobDeadlineExtended` (ack), `OnJobExpired`, `OnJobSuspended` | same |
| #33 | `OnSavedSearchMatched` | same |
| #40, #41 | `OnJobApplied`, `OnApplicationStatusChanged` | same |
| #43 | `OnAccountLocked` | same |
| (scheduled) | `application.process.DeliveryWorker`, `application.process.DigestScheduler`, `application.process.DeletionSnapshotSweeper` | `SendDeliveryHandler`, `SendDigestHandler`, `EraseDeletionSnapshotHandler` |

### §9.2 APIs called (ports in `domain.port`)

| Port | Provider module / interface | Methods used |
|---|---|---|
| `ContactLookupPort` | BC-01 `org.jobsite.identityaccess.contracts.api.ContactLookup` | `Optional<ContactDetails> findContact(UserAccountId)` (kernel type) |
| `EmployerRecipientsPort` | BC-05 `org.jobsite.employer.contracts.api.EmployerMembershipReader` | `List<UserAccountId> memberUserAccountIds(EmployerId)` (XR-14) |
| `JobInfoPort` | BC-07 `org.jobsite.jobposting.contracts.api.JobPostingReader` | `Optional<JobPostingView> findById(JobPostingId)` |
| `ApplicationInfoPort` | BC-13 `org.jobsite.applicationtracking.contracts.api.ApplicationReader` | `Optional<ApplicationSummaryView> findById(UUID)` |
| `NotificationGateway` | external providers (adapters §5.2) | `send(OutboundMessage)` |

### §9.3 Public API exposed (`org.jobsite.notification.contracts.api`)

None in Phase 1. Business modules talk to Notification only through events (CSV row "this BC decides channel and template, so no business context depends on a gateway").

---

## §10 Commands and queries

`NotificationDependencies` components (order): `NotificationTemplateRepository templates`, `NotificationPreferencesRepository preferences`, `InAppNotificationRepository inApp`, `DeliveryRepository deliveries`, `DigestItemRepository digestItems`, `DeletionConfirmationRepository deletionConfirmations`, `ChannelPolicy channelPolicy`, `ContactLookupPort contacts`, `EmployerRecipientsPort employerRecipients`, `JobInfoPort jobs`, `ApplicationInfoPort applications`, `NotificationGateway gateway`, `UnsubscribeTokens unsubscribeTokens` (port, HMAC in infrastructure), `Clock clock`, `IdGenerator ids`, `EventPublisher events`.

Error prefix `NOTIFICATION_`. `Actor` from kernel `CurrentUser.actor()`.

| UC | Name | Input record | Output | Error codes (HTTP) | Events | Roles |
|---|---|---|---|---|---|---|
| UC1 | `DispatchNotification` | `(NotificationType type, EventFacts facts, UUID sourceEventId)` | `Result<DispatchSummary>` (`inApp`, `deliveries`, `digestItems`, `skippedRecipients`) | `NOTIFICATION_RECIPIENT_LOOKUP_UNAVAILABLE` (retry) | — | system |
| UC1 | `CaptureDeletionContact` | `(JobSeekerId jobSeekerId, Instant requestedAt)` | `Result<Boolean>` (true = newly captured; false = already existed) | `NOTIFICATION_RECIPIENT_LOOKUP_UNAVAILABLE` (retry) | — | system (#8) |
| UC1 | `CompleteDeletionConfirmation` | `(JobSeekerId jobSeekerId, UUID sourceEventId)` | `Result<Optional<DeliveryId>>` | — | — | system (#53) |
| UC1 | `SendDelivery` | `(DeliveryId id)` | `Result<DeliveryStatus>` | — (outcome stored on the row) | #44 on final failure | system |
| UC1 | `SendDigest` | `(UserAccountId recipient)` | `Result<Optional<DeliveryId>>` | — | — | system |
| UC1 | `PurgeRecipientData` | `(UserAccountId user)` | `Result<Void>` | — | — | system (#8) |
| UC1 | `EraseDeletionSnapshot` | `(JobSeekerId jobSeekerId)` | `Result<Void>` (idempotent) | — | — | system (worker, sweeper) |
| UC2 | `UpdateNotificationPreferences` | `(Actor actor, Map<NotificationType, TypePreference> changes)` | `Result<PreferencesView>` | `_MANDATORY_NOT_OPTIONAL` (400), `_UNKNOWN_NOTIFICATION_TYPE` (400), `_CHANNEL_NOT_ALLOWED` (400; channel `NOT_ALLOWED` in policy) | — | any authenticated user |
| UC2 | `ChangeSmsOptIn` | `(Actor actor, boolean optIn)` | `Result<Void>` | `_MOBILE_NOT_CONFIRMED` (409), `_RECIPIENT_LOOKUP_UNAVAILABLE` (503) | — | any authenticated user |
| UC2 | `Unsubscribe` | `(String token)` | `Result<Void>` | `_INVALID_UNSUBSCRIBE_TOKEN` (400) | — | GUEST |
| UC2 | Query `GetNotificationPreferences` | `(Actor actor)` | `Result<PreferencesView>` (every type: effective email/inApp/frequency, `mandatory`, `essential`, allowed channels, `smsOptIn`) | — | — | any authenticated user |
| UC3 | Query `ListMyNotifications` | `(Actor actor, Boolean unreadOnly, int page, int size)` | `Result<Page<InAppNotificationView>>` (kernel `Page`); `InAppNotificationView(UUID id, String type, String category, String title, String body, String actionPath, Instant createdAt, Instant readAt)` (rendered in `Accept-Language`) | — | — | any authenticated user |
| UC3 | Query `CountUnread` | `(Actor actor)` | `Result<Long>` | — | — | any authenticated user |
| UC3 | `MarkNotificationRead` | `(Actor actor, InAppNotificationId id)` | `Result<Void>` | `_NOT_FOUND` (404, also for others' items) | — | any authenticated user |
| UC3 | `MarkAllNotificationsRead` | `(Actor actor)` | `Result<Integer>` | — | — | any authenticated user |
| UC3 | `DeleteNotification` | `(Actor actor, InAppNotificationId id)` | `Result<Void>` | `_NOT_FOUND` (404) | — | any authenticated user |
| UC4 | `UpdateTemplate` | `(Actor actor, TemplateKey key, Channel channel, Language language, String subject, String body)` | `Result<TemplateView>` | `_TEMPLATE_NOT_FOUND` (404), `_TEMPLATE_INVALID_PLACEHOLDER` (400), `_TEMPLATE_BODY_REQUIRED` (400), `_TEMPLATE_SUBJECT_REQUIRED` (400), `_TEMPLATE_TOO_LONG` (400) | — | ADMIN |
| UC4 | Query `ListTemplates` / `GetTemplate` | `(Actor actor)` / `(Actor actor, TemplateKey key)` | `Result<List<TemplateView>>` (incl. `allowedParams`) | `_TEMPLATE_NOT_FOUND` | — | ADMIN |
| UC4 | Query `PreviewTemplate` | `(Actor actor, TemplateKey key, Channel channel, Language language, Map<String,String> sampleParams)` | `Result<RenderedMessage>` | `_TEMPLATE_PARAM_MISSING` (400) | — | ADMIN |
| UC4 | Query `SearchDeliveryLog` | `(Actor actor, DeliveryFilter filter, int page, int size)`; `DeliveryFilter(UserAccountId recipient, NotificationType type, Channel channel, DeliveryStatus status, Instant from, Instant to)` | `Result<Page<DeliveryLogView>>`; `DeliveryLogView(UUID deliveryId, UUID recipientId, String maskedAddress, String type, String channel, String status, int attempts, Instant createdAt, Instant sentAt, Instant finalAt, String lastErrorCode)` | `_INVALID_DATE_RANGE` (400) | — | ADMIN |

Seeded templates (Flyway): one row per (catalog key × each channel its policy row allows × AR/EN) with neutral salutations and no personal names (G-XQ-09), plus `digest` and `sms.opt-out-suffix`; wording reviewed for DoD-9.

---

## §11 Persistence

Schema `notification`. No cross-schema FKs; `recipient_id` / `user_account_id` / `job_seeker_id` are plain IDs. **No email or mobile column exists, except `pending_deletion_confirmation.email`** (G-EV-06; erased after use, INV-BC15-07).

| Table | Columns (SQL type) | PK | Unique / indexes |
|---|---|---|---|
| `notification_template` | `id uuid`, `template_key varchar(64) not null`, `channel varchar(8) not null`, `language varchar(2) not null`, `subject varchar(300) null`, `body text not null`, `updated_by uuid null`, `updated_at timestamptz not null`, `version bigint not null` | `id` | `uq_template (template_key, channel, language)` |
| `notification_preference` | `user_account_id uuid not null`, `notification_type varchar(48) not null`, `email_enabled boolean not null`, `in_app_enabled boolean not null`, `email_frequency varchar(16) not null`, `updated_at timestamptz not null` | `(user_account_id, notification_type)` | — |
| `notification_preferences` (root row) | `user_account_id uuid not null`, `sms_opted_in boolean not null default false`, `sms_changed_at timestamptz null`, `version bigint not null` | `user_account_id` | — |
| `in_app_notification` | `id uuid`, `recipient_id uuid not null`, `notification_type varchar(48) not null`, `category varchar(24) not null`, `params jsonb not null`, `action_path varchar(300) null`, `source_event_id uuid not null`, `created_at timestamptz not null`, `read_at timestamptz null`, `deleted_at timestamptz null`, `version bigint not null` | `id` | `uq_in_app_source (source_event_id, recipient_id, notification_type)`; `ix_in_app_recipient (recipient_id, created_at desc) WHERE deleted_at IS NULL`; `ix_in_app_unread (recipient_id) WHERE read_at IS NULL AND deleted_at IS NULL` |
| `delivery` | `id uuid`, `recipient_id uuid not null`, `notification_type varchar(48) not null`, `channel varchar(8) not null`, `template_key varchar(64) not null`, `params jsonb not null`, `source_event_id uuid null` (null for digests), `contact_source varchar(20) not null default 'LOOKUP'`, `status varchar(16) not null`, `attempts int not null`, `next_attempt_at timestamptz null`, `masked_address varchar(64) null`, `last_error_code varchar(100) null`, `provider_message_id varchar(200) null`, `created_at timestamptz not null`, `sent_at timestamptz null`, `final_at timestamptz null`, `version bigint not null` | `id` | `uq_delivery_source (source_event_id, recipient_id, notification_type, channel) WHERE source_event_id IS NOT NULL`; `ix_delivery_due (status, next_attempt_at) WHERE status = 'PENDING'`; `ix_delivery_search (recipient_id, created_at desc)`; `ix_delivery_type_status (notification_type, status, created_at desc)` |
| `digest_item` | `id uuid`, `recipient_id uuid not null`, `notification_type varchar(48) not null`, `params jsonb not null`, `source_event_id uuid not null`, `created_at timestamptz not null`, `digested_at timestamptz null`, `digest_delivery_id uuid null` (FK → `delivery.id`) | `id` | `uq_digest_source (source_event_id, recipient_id, notification_type)`; `ix_digest_pending (recipient_id) WHERE digested_at IS NULL` |
| `pending_deletion_confirmation` | `job_seeker_id uuid not null`, `email varchar(254) null`, `preferred_language varchar(2) null`, `requested_at timestamptz not null`, `captured_at timestamptz not null`, `request_delivery_id uuid null`, `final_delivery_id uuid null`, `completed_at timestamptz null`, `erased_at timestamptz null`, `version bigint not null` | `job_seeker_id` (dedupe, XR-36) | `ix_pdc_sweep (captured_at) WHERE erased_at IS NULL` |
| `outbox`, `inbox` | kernel | | |

**Flyway**
- `V1__templates.sql`: `notification_template` + seed rows.
- `V2__preferences.sql`: `notification_preferences`, `notification_preference`.
- `V3__in_app.sql`: `in_app_notification`.
- `V4__delivery.sql`: `delivery` (incl. `contact_source`), `digest_item`.
- `V5__pending_deletion_confirmation.sql`: `pending_deletion_confirmation`.
- Channel policy is configuration (`notification/channel-policy.yml`), not a table; a later change (e.g. BC15-Q12) needs no migration.

---

## §12 REST endpoints

Base `/api/v1`. Role "AUTH" = any authenticated role (`isAuthenticated()`).

| Method | Path | Role | Request DTO | Response DTO | Success | Errors |
|---|---|---|---|---|---|---|
| GET | `/notifications?unreadOnly&page&size` | AUTH | — | `Page<InAppNotificationResponse>` | 200 | 401 |
| GET | `/notifications/unread-count` | AUTH | — | `UnreadCountResponse{count}` | 200 | 401 |
| GET | `/notifications/stream` | AUTH | — | `text/event-stream` (`event: notification`, data = `InAppNotificationResponse`; `event: unread-count`) | 200 | 401 |
| POST | `/notifications/{notificationId}/read` | AUTH | — | — | 204 | 404 `NOTIFICATION_NOT_FOUND` |
| POST | `/notifications/read-all` | AUTH | — | `MarkedResponse{count}` | 200 | 401 |
| DELETE | `/notifications/{notificationId}` | AUTH | — | — | 204 | 404 `NOTIFICATION_NOT_FOUND` |
| GET | `/notification-preferences/me` | AUTH | — | `PreferencesResponse{types[{type, mandatory, essential, allowedChannels, emailEnabled, inAppEnabled, emailFrequency}], smsOptIn}` | 200 | 401 |
| PUT | `/notification-preferences/me` | AUTH | `UpdatePreferencesRequest{types[{type, emailEnabled, inAppEnabled, emailFrequency}]}` | `PreferencesResponse` | 200 | 400 `_MANDATORY_NOT_OPTIONAL`, `_UNKNOWN_NOTIFICATION_TYPE`, `_CHANNEL_NOT_ALLOWED` |
| PUT | `/notification-preferences/me/sms-opt-in` | AUTH | `SmsOptInRequest{optIn}` | — | 204 | 409 `_MOBILE_NOT_CONFIRMED`; 503 |
| POST | `/notification-unsubscribes` | GUEST (`@PublicEndpoint`) | `UnsubscribeRequest{token}` | — | 204 | 400 `_INVALID_UNSUBSCRIBE_TOKEN` |
| GET | `/admin/notification-templates` | ADMIN | — | `List<TemplateResponse>` | 200 | 403 (incl. `COMMON_MFA_REQUIRED`) |
| GET | `/admin/notification-templates/{templateKey}` | ADMIN | — | `TemplateDetailResponse` (all channel × language versions, `allowedParams`) | 200 | 404 `_TEMPLATE_NOT_FOUND` |
| PUT | `/admin/notification-templates/{templateKey}/{channel}/{language}` | ADMIN | `UpdateTemplateRequest{subject?, body}` | `TemplateResponse` | 200 | 400 `_TEMPLATE_*`; 404 |
| POST | `/admin/notification-templates/{templateKey}/{channel}/{language}/preview` | ADMIN | `PreviewRequest{params}` | `RenderedMessageResponse{subject, body}` | 200 | 400 `_TEMPLATE_PARAM_MISSING` |
| GET | `/admin/notification-deliveries?recipientId&type&channel&status&from&to&page&size` | ADMIN | — | `Page<DeliveryLogResponse>` | 200 | 400 `_INVALID_DATE_RANGE` |

---

## §13 Test cases

Mechanics tests may inject a **test channel policy**; tests marked (P) use the **production** `channel-policy.yml`.

### §13.1 Unit (domain / policy) — `T-BC15-U##`

| ID | Given | When | Then |
|---|---|---|---|
| T-BC15-U01 | row EMAIL=ALLOWED_ON, IN_APP=ALLOWED_ON, SMS=NOT_ALLOWED; no pref | `ChannelSelection.select` | {EMAIL, IN_APP} |
| T-BC15-U02 | same row; pref email=false | select | {IN_APP} |
| T-BC15-U03 | mandatory row; pref email=false (stale data) | select | EMAIL kept |
| T-BC15-U04 | test row SMS=ALLOWED_ON, essential=false, optedIn=false / true | select | no SMS / SMS |
| T-BC15-U05 | YAML missing a catalog type / non-essential row with `sms: ALLOWED_ON` | `ChannelPolicyLoader.load` | startup failure `NOTIFICATION_CHANNEL_POLICY_INVALID` (both) |
| T-BC15-U06 | `SAVED_SEARCH_ALERT` payload delivery DIGEST, pref IMMEDIATE | `EmailFrequencyRule` | DIGEST |
| T-BC15-U07 | `NotificationPreferences` | disable EMAIL for `ACCOUNT_LOCKED_ALERT` | `_MANDATORY_NOT_OPTIONAL` |
| T-BC15-U08 | `a.b@example.ps`, `+970591234523` | `AddressMasker.mask` | `a***@e***.ps`, `+97059*****23` |
| T-BC15-U09 | attempts 1..5 | `DeliveryRetryPolicy.nextAttempt` | 1m, 5m, 15m, 1h, then empty |
| T-BC15-U10 | `Delivery` PENDING | `markSent` / `markFailedFinal` / `markSkipped` | allowed per §5.3 diagram; terminal → any change throws |
| T-BC15-U11 | template body with `{{unknown}}` | `NotificationTemplate.update` | `_TEMPLATE_INVALID_PLACEHOLDER` |
| T-BC15-U12 | EMAIL template without subject | update | `_TEMPLATE_SUBJECT_REQUIRED` |
| T-BC15-U13 | template `Hello {{jobTitle}}`, params `{jobTitle: "<b>x"}` (EMAIL) | `TemplateRenderer.render` | `Hello &lt;b&gt;x`; missing param → `_TEMPLATE_PARAM_MISSING` |
| T-BC15-U14 | non-essential SMS body | `SmsComplianceRule.finalize` | ends with opt-out suffix, senderId set; essential → unchanged |
| T-BC15-U15 | `InAppNotification` of user A | `markRead` by B | `_NOT_FOUND`; by A twice → idempotent |
| T-BC15-U16 (P) | production `channel-policy.yml` | load | loads; one row per catalog type (25); SMS ≠ NOT_ALLOWED only for `ACCOUNT_LOCKED_ALERT`; `mandatory = true` only for `ACCOUNT_LOCKED_ALERT`; every row equals §5.4 |
| T-BC15-U17 (P) | production policy; `ACCOUNT_DELETION_CONFIRMATION` pref email=false | select | {} (not mandatory, BC15-Q12 default); `ACCOUNT_LOCKED_ALERT` with pref email=false → {EMAIL, SMS} |
| T-BC15-U18 | `DeletionConfirmation` with email | `erase` twice | email and language null, `erasedAt` set; second call no change |
| T-BC15-U19 | `ContactSourceRule` | each type | DELETION_SNAPSHOT for the two deletion types; LOOKUP otherwise |
| T-BC15-U20 | `TemplateCatalogSpec` for every catalog key | allowedParams | no param named `name`, `firstName`, `lastName`, `fullName` (G-XQ-09) |

### §13.2 Application (acceptance) — `T-BC15-A##`

Fakes: `ContactLookupPort`, `EmployerRecipientsPort`, `JobInfoPort`, `ApplicationInfoPort`, recording `NotificationGateway`, in-memory repositories; production policy unless stated.

| ID | Given | When | Then |
|---|---|---|---|
| T-BC15-A01 | seeker S | `OnMatchGenerated` envelope | 1 in-app item for S, 1 EMAIL digest item (NEW_MATCH default DIGEST); employer gets nothing (Q-DOM-06) |
| T-BC15-A02 | A01 envelope delivered again | handler | no new rows |
| T-BC15-A03 | `JobSeekerRegistered(S)` | `OnJobSeekerRegistered` | `SEEKER_WELCOME` in-app item + PENDING EMAIL delivery; no SMS |
| T-BC15-A04 | `JobApplied` with employerId E; `memberAccounts(E)` = [O, R] | `OnJobApplied` | `APPLICATION_CONFIRMATION` for seeker; `NEW_APPLICATION` for O and R (email + in-app each) |
| T-BC15-A05 | `ApplicationStatusChanged` with `jobSeekerId = S` / with `jobSeekerId = null` | handler | `APPLICATION_STATUS_CHANGED` for S / nothing, no `ApplicationInfoPort` call |
| T-BC15-A06 | `JobExpired(J)`; `JobInfoPort` returns employer E with members [O] | handler | `JOB_EXPIRED_RENEWAL_OFFER` for O; partner job (employerId null) → nothing; port UNAVAILABLE → handler failure kind UNAVAILABLE (retry) |
| T-BC15-A07 | `SavedSearchMatched(delivery=IMMEDIATE)` / `(DIGEST)` | handler | EMAIL delivery / digest item |
| T-BC15-A08 | pref `WEEKLY_RECOMMENDATIONS` email=false, inApp=false | `OnWeeklyRecommendationsIssued` | nothing |
| T-BC15-A09 | pending EMAIL delivery; contact verified | `SendDelivery` | gateway called with rendered AR/EN text per `preferredLanguage`; status DELIVERED; log has masked address only |
| T-BC15-A10 | contact empty / email not verified | `SendDelivery` | SKIPPED (`NOTIFICATION_NO_CONTACT` / `NOTIFICATION_EMAIL_NOT_VERIFIED`); gateway not called |
| T-BC15-A11 | gateway UNAVAILABLE ×5 (max 5) | worker runs with clock advanced | attempts 1..5; final FAILED; one `NotificationDeliveryFailed(deliveryId, "EMAIL", "NOTIFICATION_GATEWAY_UNAVAILABLE")` |
| T-BC15-A12 | `AccountLocked(userAccountId U)`; U mobile not verified | dispatch + `SendDelivery` | EMAIL delivery DELIVERED; SMS delivery SKIPPED `NOTIFICATION_MOBILE_NOT_VERIFIED` |
| T-BC15-A13 | `ChangeSmsOptIn(true)` with mobile unverified / verified | command | `_MOBILE_NOT_CONFIRMED` / opted in |
| T-BC15-A14 | 3 digest items for S | `DigestScheduler.runOnce` | 1 EMAIL delivery (template `digest`) with `unsubscribeUrl`; items digested |
| T-BC15-A15 | valid unsubscribe token for (S, SAVED_SEARCH_ALERT) / tampered token | `Unsubscribe` | pref email=false / `_INVALID_UNSUBSCRIBE_TOKEN` |
| T-BC15-A16 | prefs update for 2 types | `UpdateNotificationPreferences` | stored; `GetNotificationPreferences` shows them; `mandatory` flagged; enabling IN_APP for `ACCOUNT_LOCKED_ALERT` → `_CHANNEL_NOT_ALLOWED` |
| T-BC15-A17 | 25 in-app items, 5 read, 2 deleted | `ListMyNotifications(page 0, size 20)`, `CountUnread` | 20 newest non-deleted; unread = 18; type + category present |
| T-BC15-A18 | items of A | `MarkNotificationRead`, `DeleteNotification`, `MarkAllNotificationsRead` | readAt set / hidden / count returned; B acting on A's item → `_NOT_FOUND` |
| T-BC15-A19 | template exists AR+EN | `UpdateTemplate(EN body with {{jobTitle}})` | updated; `PreviewTemplate` renders sample |
| T-BC15-A20 | 6 deliveries (2 users, 2 types, statuses) | `SearchDeliveryLog` by user / type / status / date | exact subsets, newest first |
| T-BC15-A21 | `AccountLocked(userAccountId U)` with pref email=false | handler | mandatory: EMAIL + SMS deliveries created regardless of pref; no in-app item |
| T-BC15-A22 | `AccountDeletionRequested(S)`; contact verified e@x | handler | `pending_deletion_confirmation(S)` with e@x; one `ACCOUNT_DELETION_CONFIRMATION` EMAIL delivery (`contactSource = DELETION_SNAPSHOT`), no in-app item; then S's prefs, in-app items and digest items removed |
| T-BC15-A23 | A22 done; #8 for S re-published with a **new** `eventId` (STALLED, G-XQ-18) | handler | no new delivery, snapshot unchanged (XR-36); purge re-run is a no-op |
| T-BC15-A24 | A22 done; `ContactLookupPort` now returns empty (IAM erased contact) | `SendDelivery` of the #8 delivery, then `AccountDeletionCompleted(S)` + `SendDelivery` | both sent to e@x from the snapshot (no lookup call); after the #53 delivery is DELIVERED the snapshot email is null and `erasedAt` set; a second #53 → nothing |
| T-BC15-A25 | #53 for S with no snapshot | handler | no delivery; INFO log with seeker ID only |
| T-BC15-A26 | #53 delivery reaches FAILED after max attempts | worker | #44 published; snapshot erased in the same transaction |
| T-BC15-A27 | snapshot captured 31 days ago, not erased | `DeletionSnapshotSweeper.runOnce` | erased; 29-day-old snapshot untouched |
| T-BC15-A28 | `EmployerVerificationRejected(E, "documents unreadable")`; members [O] | handler | `EMPLOYER_VERIFICATION_REJECTED` email + in-app for O; rendered body contains the reason |
| T-BC15-A29 | `EmployerVerificationRevoked(E, reason)` / `EmployerReactivated(E)` / `JobSeekerReactivated(S, byAdmin=true)` | handlers | `EMPLOYER_VERIFICATION_REVOKED` (with reason) / `EMPLOYER_REACTIVATED` to E's members; `SEEKER_REACTIVATED` to S; email + in-app each, no SMS |
| T-BC15-A30 | `JobDeadlineExtended(J)` | handler | inbox row processed; no notification rows |
| T-BC15-A31 | `memberAccounts(E)` returns [] | `OnEmployerVerified` | nothing created; handler succeeds |
| T-BC15-A32 | 21 non-mandatory EMAIL dispatches to U on one day (limit 20) | dispatcher | 20 IMMEDIATE deliveries; the 21st becomes a digest item; `ACCOUNT_LOCKED_ALERT` is never diverted |

### §13.3 Integration (Testcontainers PostgreSQL) — `T-BC15-I##`

| ID | Scenario | Expected |
|---|---|---|
| T-BC15-I01 | Flyway from empty | tables, seed templates (every catalog key has AR+EN for each channel its policy row allows), outbox/inbox; schema scan: no column named `email`/`mobile` except `pending_deletion_confirmation.email` |
| T-BC15-I02 | Same `MatchGenerated` envelope twice into inbox | one in-app row, one digest row |
| T-BC15-I03 | `SendDelivery` final failure | delivery FAILED and outbox #44 in the same transaction; forced exception → neither |
| T-BC15-I04 | Two worker instances in parallel on 100 due deliveries | each sent once (`SKIP LOCKED`) |
| T-BC15-I05 | SSE: connect, then dispatch an in-app item | client receives `notification` event within 2 s |
| T-BC15-I06 | REST auth: user endpoints 401 without auth; admin endpoints 403 for JOB_SEEKER and 403 `COMMON_MFA_REQUIRED` for ADMIN without MFA; unsubscribe works as GUEST | as listed |
| T-BC15-I07 | Log output during A09, A22, A24 flows | no email address or mobile number in any log line (regex scan) |
| T-BC15-I08 | Repository round trip of each root (incl. `DeletionConfirmation`) | equal after reload |
| T-BC15-I09 (P) | Application context starts with production `channel-policy.yml`; starts again with a tampered copy giving `NEW_MATCH` SMS | first starts; second fails with `NOTIFICATION_CHANNEL_POLICY_INVALID` |
| T-BC15-I10 | #8 envelopes for S delivered twice with different `eventId`s, concurrently | one `pending_deletion_confirmation` row (PK), one confirmation delivery |

---

## §14 Acceptance

### §14.1 Worked slice — `JobApplied` (#40) → `APPLICATION_CONFIRMATION` email (production policy)

1. **Inbox.** Relay writes the #40 envelope into `notification.inbox` for handler `notification.OnJobApplied` (dedupe `(event_id, handler_name)`).
2. **Subscriber** `OnJobApplied.handle(envelope)` → builds `EventFacts(seeker, employer, job, applicationId)` from the v1 payload → `DispatchNotificationHandler` for `APPLICATION_CONFIRMATION` and `NEW_APPLICATION` (same transaction).
3. **Dispatcher.** `RecipientResolution` → `UserAccountId(S)` (and members of E via `memberUserAccountIds`); `preferences.find(S)`; `ChannelSelection.select(..., channelPolicy.row(APPLICATION_CONFIRMATION), ...)` → {EMAIL, IN_APP}; `EmailFrequencyRule` → IMMEDIATE.
4. **Writes.** `InAppNotification.create(...)` and `Delivery.pending(..., LOOKUP)` saved; unique keys guard redelivery; inbox row → PROCESSED in the same transaction. After commit the SSE listener pushes the in-app item.
5. **Worker.** `DeliveryWorker.runOnce()` → `SendDeliveryHandler`: `contacts.find(S)` → verified email, `preferredLanguage = AR`; `templates.find("application-confirmation", EMAIL, AR)`; `TemplateRenderer.render` (neutral salutation, job title); `gateway.send(OutboundMessage(...))`; `delivery.markDelivered(receipt, maskedAddress, now)`; save. On final failure: `delivery.markFailedFinal(...)` + `events.publish(new NotificationDeliveryFailed(id, "EMAIL", code))` → `notification.outbox`, same transaction.
6. **Observable.** `GET /api/v1/notifications` shows the item; `GET /api/v1/admin/notification-deliveries?recipientId=S` shows DELIVERED with masked address.

### §14.2 Acceptance criteria

| AC | Testable statement | Tests | Trace |
|---|---|---|---|
| AC-BC15-01 | For every event in EM §3 Notification row, the module resolves the recipients of the catalog (employers: all members via `memberUserAccountIds`; job owner via `JobPostingReader`) and creates notifications on the channels selected by the channel policy and the user's preferences; redelivery creates nothing new; #24 creates nothing. | A01, A02, A03, A04, A05, A06, A30, A31, I02 | US-67 AC1; US-82 AC3; US-83 AC2; G-XQ-09 |
| AC-BC15-02 | The production channel policy equals §5.4 (Q-DOM-04): email + in-app for every type except account locked (SMS + email) and the two deletion confirmations (email only); weekly digest email + in-app; an incomplete or SMS-violating policy file stops startup. | U05, U16, I09 | Q-DOM-04; TD §20 Q4 |
| AC-BC15-03 | `SavedSearchMatched` is delivered immediately or added to the digest according to the alert's delivery setting. | A07, U06 | US-24 AC2, AC3 |
| AC-BC15-04 | Weekly recommendations are delivered by email and in-app and not at all when the user turned them off. | A08 | US-26 AC2, AC3 |
| AC-BC15-05 | Admins can edit email (and SMS / in-app) templates per language with validated placeholders and preview them; both AR and EN exist for every key and allowed channel; templates use neutral salutations without personal names. | U11, U12, U20, A19, I01 | US-67 AC2; G-XQ-09 |
| AC-BC15-06 | Every digest email contains an unsubscribe link whose token turns that email type off; tampered tokens are rejected. | A14, A15 | US-67 AC3 |
| AC-BC15-07 | A user can turn email and in-app on or off per notification type (non-mandatory types; channels the policy allows). | U02, A16 | US-68 AC1 |
| AC-BC15-08 | A user can choose immediate or digest email per type; digest items are sent as one email on the digest schedule; above the daily limit non-mandatory emails go to the digest. | U06, A14, A16, A32 | US-68 AC2; BC15-Q10 |
| AC-BC15-09 | Mandatory types (Phase 1: account locked) cannot be turned off and are always delivered on their policy channels; all other types are opt-out per type by default (`mandatory = false`, BC15-Q12). | U03, U07, U17, A21 | US-68 AC3; Foundations C-5 |
| AC-BC15-10 | New in-app notifications are pushed on the SSE stream and the unread counter is available. | A17, I05 | US-69 AC1 |
| AC-BC15-11 | Each in-app notification carries its `type` and `category` for distinct visual indicators. | A17 | US-69 AC2 |
| AC-BC15-12 | Users can page through their notification history. | A17 | US-69 AC3 |
| AC-BC15-13 | Users can mark one or all as read, delete, and follow the action path; nobody can act on another user's items. | U15, A18 | US-69 AC4 |
| AC-BC15-14 | Opting in to SMS requires a verified mobile; any non-essential SMS (none in Phase 1) would require opt-in and a verified mobile at send time. | U04, A13 | US-70 AC2 |
| AC-BC15-15 | BC-15 sends SMS only for account locked (with email); activation/OTP, password reset and employer registration SMS are sent by BC-01; no other type can use SMS. | U16, A12, A21, I09 | US-70 AC1, AC3; Q-DOM-04; FR-158 |
| AC-BC15-16 | Non-essential SMS carry the configured sender ID and the opt-out text. | U14 | US-70 AC4 |
| AC-BC15-17 | Every email and SMS has a log row with masked recipient, type, times and status SENT/DELIVERED/FAILED (or SKIPPED); no clear contact data is logged, and the only stored clear value is the deletion snapshot email until it is erased. | U08, A09, A10, I01, I07 | US-71 AC1; NFR-39 |
| AC-BC15-18 | Admins can search the delivery log by user, type, status and date. | A20 | US-71 AC2 |
| AC-BC15-19 | Failed sends are retried per configuration; the final failure is visible as FAILED and published as `NotificationDeliveryFailed` (#44). | U09, A11, I03 | US-71 AC3 |
| AC-BC15-20 | Contact data comes from BC-01 at send time (except deletion confirmations); missing contact or unverified email/mobile leads to SKIPPED without calling the gateway. | A09, A10, A12 | Q-GAP-05 |
| AC-BC15-21 | On `AccountDeletionRequested`, the seeker's verified email is captured once into a snapshot and a "request received" email is sent from it; later #8 re-publications (new `eventId`) send nothing; the seeker's preferences, in-app and digest items are deleted. | A22, A23, I10 | US-16 AC3; G-EV-06; XR-36; G-XQ-18 |
| AC-BC15-22 | On `AccountDeletionCompleted` (#53), the final confirmation email is sent to the snapshot address even after IAM erased the contact; the snapshot is erased once that delivery is final (or after 30 days); a missing snapshot sends nothing. | A24, A25, A26, A27 | US-16 AC3; NFR-33, NFR-37; G-EV-06 |
| AC-BC15-23 | Verification results reach every employer member by email + in-app: verified (#21a), manual review (#21b), rejected with the officer's reason (#49), revoked with the reason (#50). | A28, A29 | US-31 AC3; US-32 AC3; US-67 AC1; G-EV-02, G-EV-03 |
| AC-BC15-24 | Account status changes are notified by email + in-app: seeker deactivated (#9) / reactivated (#48); employer deactivated (#21d, with reason) / reactivated (#51); job suspended (#28, with reason) and expired (#26) to the job owner's members. | A06, A29 | FR-39; US-57 AC3; G-EV-01, G-EV-04 |
| AC-BC15-25 | #43 is read from the field `userAccountId`; a #41 without a seeker (purged application) notifies nobody. | A05, A12, A21 | XR-49; BC-13 C-2 |

---

## Appendix A — Open questions

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| **BC15-Q00** (= Q-DOM-04 / Q-GAP-06 / FND-Q15) | Which notification type goes to which channel, which are on by default, default email frequency, which are essential? | ~~BLOCKING~~ | — | §5.4 | **Resolution: Q-DOM-04 (§H, 2026-11-30)** — SMS only for essentials (BC-01 codes; BC-15 account locked); email + in-app for everything else; weekly digest email + in-app; per-type opt-out of non-essentials. Applied in §5.4. Closed. |
| BC15-Q01 | Refine the TD §15 gateway signature to pure transport `send(OutboundMessage)`. | DEFAULTABLE (G0) | Accept | §5.1 | **Resolution: §G.4 (accepted default).** Closed. |
| BC15-Q02 | No BC-05 "members of an employer" lookup. | DEFAULTABLE (G2) | BC-05 adds it; notify all members | `EmployerRecipientsPort` | **Resolution: G-XQ-09 / XR-14** — `EmployerMembershipReader.memberUserAccountIds(EmployerId)`; all members notified. Closed. |
| BC15-Q03 | Templates need display values but events carry IDs and `ContactDetails` has no name. | DEFAULTABLE (G2) | Job title + neutral salutations | §5.4 params | **Resolution: G-XQ-09** — job title via `JobPostingReader`, neutral salutations, no personal names (U20). Closed. |
| BC15-Q04 | #24 "optionally tell seekers who saved this job": no source. | DEFAULTABLE | Not sent in Phase 1 | `SAVED_JOB_DEADLINE_EXTENDED` | **Resolution: G-XQ-09** — not notified; type removed from the catalog; handler acks. Closed. |
| BC15-Q05 | Which types are essential (cannot be disabled)? | DEFAULTABLE | (former list: account locked, deletion confirmation, deactivations, job suspended) | §5.4, INV-BC15-03 | **Resolution: Q-DOM-04 + Foundations C-5** — essential (SMS) = account locked only in BC-15; "cannot be disabled" is now the separate `mandatory` flag, `true` only for `ACCOUNT_LOCKED_ALERT`. Former list superseded; the rest moves to **BC15-Q12**. |
| BC15-Q06 | #8 confirmation races IAM's purge; no completion event; NTF purge. | DEFAULTABLE (Phase 2b) | Dispatch first, then purge own data; no ack | #8 handler | **Resolution: G-EV-06 / XR-11 / XR-36** — contact snapshot on #8, "request received" deduped per seeker, final confirmation on #53, snapshot erased; IAM grace period 60 min; NTF purges its own data without a #46 ack. Closed. |
| BC15-Q07 | Digest schedule and time zone. | DEFAULTABLE | Daily 05:00 UTC, configurable | `DigestScheduler` | **Resolution: §G.4 (accepted default).** Closed. |
| BC15-Q08 | Inbound "STOP" replies need a gateway webhook. | DEFAULTABLE | Opt-out text + REST opt-out only | US-70 AC4 | **Resolution: §G.4 (accepted default).** Closed. |
| BC15-Q09 | May deactivation/suspension reasons be shown verbatim? | DEFAULTABLE | Yes for #28 and #21d; #9 only if `byAdmin` | templates | **Resolution: §G.4 (accepted default)**; the same rule is applied to the officer reasons of #49 and #50 (US-31 AC3, US-32 AC3). Closed. |
| BC15-Q10 | Rate limiting and the `notification.max-per-user-per-day` setting: consume #39? | DEFAULTABLE | Application property; #39 later | `RateLimitRule` | **Resolution: G-XQ-15** — application property `jobsite.notification.max-per-user-per-day=20`; no #39; BC-14 does not seed `notification.*`. Closed. |
| BC15-Q11 | US-69 AC1 "real time": SSE in Phase 1? | DEFAULTABLE | SSE + polling fallback | §12 | **Resolution: §G.4 (accepted default).** Closed. |
| **BC15-Q12** (new, from Foundations C-5) | Q-DOM-04 makes every email/in-app type opt-out-able. Should any of these be **mandatory** (cannot be turned off): deletion confirmations (#8 "request received", #53 final), job suspended (#28), verification revoked (#50), employer deactivated (#21d), seeker deactivated (#9)? | **DEFAULTABLE (G0, human / MoL-PEF)** | `mandatory = false` for all of them (only `ACCOUNT_LOCKED_ALERT` is mandatory). Note: #53 is effectively always sent because the seeker's preferences are deleted on #8 and defaults apply. A change is a one-line edit of `channel-policy.yml`. | §5.4, INV-BC15-03, AC-BC15-09 | **Open** (accepted default applies until answered). |

No BLOCKING question remains.

---

## Appendix B — Traceability

| Story AC | Package AC | Notes |
|---|---|---|
| US-24 AC1 | gap: saving a search is BC-12 (traced in BC-12 package) | |
| US-24 AC2 | AC-BC15-03 | toggle/choice stored by BC-12; NTF honours `delivery` |
| US-24 AC3 | AC-BC15-03 | email + in-app (Q-DOM-04) |
| US-24 AC4 | gap: edit/delete saved searches is BC-12 | |
| US-26 AC1 | AC-BC15-04 (delivery part) | weekly generation is BC-11 (#16) |
| US-26 AC2 | AC-BC15-04 | email + in-app (Q-DOM-04) |
| US-26 AC3 | AC-BC15-04 | |
| US-67 AC1 | AC-BC15-01, AC-BC15-02, AC-BC15-23, AC-BC15-24 | channels per Q-DOM-04 |
| US-67 AC2 | AC-BC15-05 | neutral salutations (G-XQ-09) |
| US-67 AC3 | AC-BC15-06 | |
| US-68 AC1 | AC-BC15-07 | |
| US-68 AC2 | AC-BC15-08 | |
| US-68 AC3 | AC-BC15-09 | mandatory list: account locked; others open (BC15-Q12); password-reset message itself is sent by BC-01 |
| US-69 AC1 | AC-BC15-10 | |
| US-69 AC2 | AC-BC15-11 | icons are front-end |
| US-69 AC3 | AC-BC15-12 | |
| US-69 AC4 | AC-BC15-13 | |
| US-70 AC1 | AC-BC15-15 | registration code, employer registration, password reset: BC-01 `IdentityMessageSender` (G-XQ-43); account locked: BC-15 |
| US-70 AC2 | AC-BC15-14 | |
| US-70 AC3 | AC-BC15-15 | Q-DOM-04 |
| US-70 AC4 | AC-BC15-16 | inbound STOP: BC15-Q08 |
| US-71 AC1 | AC-BC15-17 | |
| US-71 AC2 | AC-BC15-18 | |
| US-71 AC3 | AC-BC15-19 | |
| US-16 AC3 (BC-04 story) | AC-BC15-21, AC-BC15-22 | deletion confirmations (G-EV-06) |
| US-31 AC3 (BC-05/14 story) | AC-BC15-23 | rejection notice with reason (#49) |
| US-32 AC3 (BC-05 story) | AC-BC15-23 | revocation notice (#50) |
| US-57 AC3 (BC-14 story) | AC-BC15-24 | suspension notice with reason (#28) |
| US-82 AC3, US-83 AC2 (BC-13 stories) | AC-BC15-01, AC-BC15-25 | |

---

## Appendix C: Revision notes for the orchestrator

| ID | Note | Owner to act |
|---|---|---|
| C-1 | **New human question BC15-Q12** (mandatory notifications), raised by Foundations C-5. Default applied: only account locked is mandatory. Please add it to `build/questions.md` for the final G0 approval; it is non-blocking. | Orchestrator / human |
| C-2 | `pending_deletion_confirmation.email` is a stored contact value in NTF (required by G-EV-06). Foundations §8.5 and the BC-15 schema scan allow it as the single exception; the R18/NFR-39 reviewer and any "no contact columns outside IAM" check (if the architect adds one) must whitelist it. Retention: erased after the #53 delivery or 30 days (`jobsite.notification.deletion-snapshot-max-days`); if the AccountDeletion process can stay STALLED longer than 30 days, the final confirmation is skipped. | Architect (Foundations §8.5 / ArchUnit), reviewer |
| C-3 | Foundations §7.3 lists deletion confirmations as "email + in-app"; BC-15 uses **email only** for #8 and #53 (and no in-app for account locked), because the account cannot log in at that point and NTF deletes in-app items on #8. This narrows, not widens, Q-DOM-04. Foundations' table may adopt the same wording. | Architect (Foundations §7.3) |
| C-4 | Foundations §7.3 lists `#24` nowhere and `#1`, `#2`, `#19` only implicitly ("everything else"); BC-15 maps #1, #2, #19 to email + in-app (welcome / nudge). No conflict; noted for completeness. | – |
