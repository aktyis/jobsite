# Event Map: Phase 1 Bounded Contexts

> **Platform:** AI-Driven Job Matching Platform (MoL / PEF / Enabel)
> **Scope:** Phase 1 (SHALL requirements) only. The bounded contexts match `Bounded-Contexts-Phase1.csv` and `Bounded-Context-Map-Phase1.drawio`.
> **Language:** All names follow the ubiquitous language in `DDD-Domain-Analysis.md` §14–16. There is no "vector" wording, and Candidate and Employer are used as role terms.

---

## 1. Conventions

| Rule | Meaning |
|---|---|
| **Past-tense names** | An event is a fact that already happened: `JobPublished`, not `PublishJob`. |
| **Publisher owns the event** | Only the context that owns the aggregate publishes its events. Example: only *Job Posting* publishes `JobSuspended`, even when an admin started the change. |
| **Command → Event** | A command (imperative) changes an aggregate, and the aggregate then publishes the event. Commands go to **one** owner; events can have **many** subscribers. |
| **Back-Office sends commands, never events about other aggregates** | Admin actions are commands to the owning context. The owner publishes the resulting event, so its rules (invariants) stay protected. |
| **IDs, not personal data** | Payloads carry IDs and the minimum fields needed. Subscribers fetch details from the owner if they need them (data minimization, NFR-39; privacy, NFR-36–42). |
| **Async by default** | Events go through a message broker. Synchronous calls are listed separately (§6). |
| **Phase 2 readiness** | Every event is stored, so that *Employment Statistics & Labor Market Information* (Phase 2, FR-120–127) has historical data from day one. |

**Abbreviations** used in the tables:
- **JSP** = Job Seeker Profile, **EMP** = Employer, **JP** = Job Posting, **JD** = Job Discovery, **PI** = Partner Integration, **TAX** = Skills & Occupation Taxonomy
- **CVA** = CV & Job Posting Analysis, **MR** = Matching & Recommendation
- **ACT** = Activity Tracking, **BO** = Back-Office & Moderation, **APP** = Application Tracking *(confirmed for Phase 1, Q-SCOPE-01, 2026-11-28)*
- **IAM** = Identity & Access, **NTF** = Notification, **DLS** = Document & Language Services, **CMS** = Content

---

## 2. Master Event Catalog

| # | Event | Publisher | Triggered by (command) | Subscribers → reaction | Key payload | SRS |
|---|---|---|---|---|---|---|
| **Job Seeker Profile** |||||||
| 1 | `JobSeekerRegistered` | JSP | Register Job Seeker | NTF → send activation/welcome · ACT → log registration | jobSeekerId, preferredLanguage, registeredAt | FR-01–03 |
| 2 | `OnboardingLevelCompleted` | JSP | Complete Onboarding Level | ACT → log · NTF → nudge for the next level / profile completion | jobSeekerId, level (1/2/3) | FR-03, FR-08 |
| 3 | `ResumeUploaded` | JSP | Upload Resume | CVA → **Parse Resume** | jobSeekerId, resumeId, documentId, fileType | FR-04–05 |
| 4 | `ProfileUpdated` | JSP | Edit profile sections | CVA → rebuild Seeker Matching Profile | jobSeekerId, changedSections[] | FR-06–07 |
| 5 | `ParsedInformationCorrected` | JSP | Correct Parsed Information | CVA → rebuild profile + store the correction as parser feedback | jobSeekerId, resumeId, correctedFields[] | FR-84 |
| 6 | `JobPreferencesChanged` | JSP | Set Job Preferences | MR → re-rank jobs for this seeker | jobSeekerId, preferences (type, location, salary range, work arrangement) | FR-09, FR-89 |
| 7 | `ProfileVisibilityChanged` | JSP | Change Profile Visibility | MR → include or exclude the seeker as a Candidate · JD → no-op (Job Discovery holds no seeker profile; TD §9) | jobSeekerId, visibility (public/private) | FR-10, FR-94 |
| 8 | `AccountDeletionRequested` | JSP | Request Account Deletion | MR → remove from candidates, shortlists and talent pools · CVA → delete parsed data · ACT → anonymize/purge · NTF → confirm · IAM → disable the account | jobSeekerId, requestedAt | FR-10, NFR-33, NFR-37 |
| 9 | `JobSeekerDeactivated` | JSP | Deactivate (seeker or admin command from BO) | MR → exclude · JD → suspend the seeker's saved-search alerts · NTF → inform the seeker · APP → hide the seeker's applications from employer views (G2 Q-SAGA-04) | jobSeekerId, reason, byAdmin (bool) | FR-39 |
| **CV & Job Posting Analysis** |||||||
| 10 | `ResumeParsed` | CVA | Parse Resume | JSP → pre-fill the profile, flag low-confidence fields for review · NTF → "please review your extracted CV" | jobSeekerId, resumeId, parsedResumeId, extracted-field **counts** only (no CV text; JSP reads values via CVA `ParsedResumeReader`, G-XQ-05) | FR-05, FR-80, FR-83 |
| 11 | `ResumeParsingFailed` | CVA | Parse Resume | JSP → fall back to the manual stepwise form · NTF → inform the seeker | jobSeekerId, resumeId, reason | FR-05–06 |
| 12 | `SeekerMatchingProfileUpdated` | CVA | Build profile (after #3, #4, #5, #36) | MR → **recalculate matches** for this seeker | jobSeekerId, profileVersion | FR-71, FR-73 |
| 13 | `JobRequirementProfileUpdated` | CVA | Analyze Job Posting (after #22, #23) | MR → **recalculate candidates** for this job | jobPostingId, profileVersion | FR-74 |
| **Matching & Recommendation** |||||||
| 14 | `MatchGenerated` | MR | Calculate Match Score (score ≥ Match Threshold) | NTF → notify the job seeker and/or employer · ACT → log | matchId, jobSeekerId, jobPostingId, matchScore | FR-71, FR-75, FR-77; Process Flow (App. A) |
| 15 | `ShortlistGenerated` | MR | Generate Shortlist | NTF → tell the employer a shortlist is ready · ACT → log | shortlistId, jobPostingId, employerId, candidateCount | FR-72, FR-20 |
| 16 | `WeeklyRecommendationsIssued` | MR | Recommend Jobs (weekly batch) | NTF → send the weekly digest (email / in-app) | jobSeekerId, recommendationIds[] | FR-151, FR-85 |
| 17 | `CandidateAddedToTalentPool` | MR | Add Candidate to Talent Pool | ACT → log (strong employer interest signal) | talentPoolId, employerId, jobSeekerId | FR-96 |
| 18 | `MatchingWeightsChanged` | MR | Adjust Matching Weights (command from BO) | BO → record in the admin audit log · MR (internal) → re-rank in the background | weightsVersion, threshold, changedBy, weights, reason, rolledBackFromVersion? *(v1, G-XQ-08)* | FR-75, FR-78, FR-41 |
| **Employer** |||||||
| 19 | `EmployerRegistered` | EMP | Register Employer | NTF → send OTP/activation · ACT → log | employerId, registeredAt | FR-13 |
| 20 | `EmployerActivated` | EMP | Activate Employer Account (OTP) | EMP (internal) → start **Verify Employer Automatically** | employerId | FR-14–15 |
| 21a | `EmployerVerified` | EMP | Verify Employer Automatically / Manually | JD → show the **Verified Employer badge** on listings · NTF → inform the employer · BO → remove from the pending queue | employerId, method (auto/manual), verifiedAt | FR-15–17 |
| 21b | `EmployerVerificationFailed` | EMP | Verify Employer Automatically | BO → add to the **manual verification queue** · NTF → inform the employer | employerId, reason | FR-16, FR-40 |
| 21c | `EmployerProfileUpdated` | EMP | Edit company profile / logo | JD → refresh the company name/logo on listings | employerId, changedFields[] | FR-18–19 |
| 21d | `EmployerDeactivated` | EMP | Ban / Deactivate (command from BO) | JP → pause all of the employer's active postings · MR → stop candidate recommendations · NTF → inform the employer | employerId, reason | FR-39 |
| **Job Posting** |||||||
| 22 | `JobPublished` | JP | Publish Job Posting / Renew Job Posting / partner import | CVA → **Analyze Job Posting** · JD → add to the search index · MR → upsert job matching view · ACT → log | jobPostingId, employerId?, postingSource, publishedAt, deadline | FR-55–58, FR-68 |
| 23 | `JobUpdated` | JP | Edit job details | CVA → re-analyze · JD → re-index | jobPostingId, changedFields[] | FR-57 |
| 24 | `JobDeadlineExtended` | JP | Extend Deadline | JD → update the listing · NTF → optionally tell seekers who saved this job | jobPostingId, newDeadline | FR-57 |
| 25 | `JobPaused` | JP | Pause Job Posting | JD → hide · MR → stop recommending | jobPostingId | FR-67–68 |
| 26 | `JobExpired` | JP | Auto-close at the deadline (system) | JD → remove · MR → stop recommending · NTF → offer the employer a **renewal** | jobPostingId, expiredAt | FR-55, FR-58, FR-68 |
| 27 | `JobArchived` | JP | Archive Job Posting | JD → remove · MR → drop shortlists from the active view | jobPostingId | FR-68 |
| 28 | `JobSuspended` | JP | Suspend / Remove Job Posting (command from BO) | JD → remove immediately · MR → stop recommending · NTF → inform the employer with the reason | jobPostingId, reason, moderatorId | FR-45 |
| **Job Discovery** |||||||
| 29 | `JobSearched` | JD | Search Jobs | ACT → log (top searches FR-46, behavior signal) | searcherId or guestSessionId, criteria, resultCount | FR-59–62, FR-116 |
| 30 | `JobViewed` | JD | Open job detail | ACT → log a behavior signal | viewerId or guestSessionId, jobPostingId | FR-116 |
| 31 | `JobSaved` | JD | Save Job (Interested List) | ACT → log a **strong** behavior signal | jobSeekerId, jobPostingId | FR-64, FR-66 |
| 32 | `SearchSaved` | JD | Save Search | ACT → log | jobSeekerId, savedSearchId | FR-65 |
| 33 | `SavedSearchMatched` | JD | (reaction to #22: a new job fits a saved search) | NTF → send a **new-job alert** | jobSeekerId, savedSearchId, jobPostingId, delivery (immediate/digest) *(v1, G-XQ-08)* | FR-65 |
| **Partner Integration** |||||||
| 34 | `PartnerOnboarded` | PI | Onboard Partner | BO → show in the admin panel · ACT → log | partnerId, organizationName | FR-22, FR-97 |
| 35 | `JobImportedFromPartner` | PI | Import partner job (mapping applied, translated to Schema.org JobPosting) | JP → create and publish a Job Posting with **Posting Source = partner** and a backlink (then #22) | partnerId, externalJobRef, canonicalJob (Schema.org), sourceUrl, sourceName *(v1, G-XQ-08)* | FR-25, FR-30, FR-56 |
| **Skills & Occupation Taxonomy** |||||||
| 36 | `TaxonomyUpdated` | TAX | Manage Taxonomy (add / rename / retire skill, occupation, training) | CVA → re-normalize skills, rebuild affected profiles (→ #12, #13) · JD → refresh filter values · JSP / JP → flag references to retired items | taxonomyVersion, changes[] | FR-43–44, FR-82 |
| **Activity Tracking** |||||||
| 37 | `BehaviorSignalRecorded` | ACT | Track Activity (reaction to #17, #29–31, #40, #41 (SHORTLISTED), #42; #14 is logged only) | MR → update behavior-based recommendations (collaborative filtering) | jobSeekerId, signalType (viewed/saved/applied…), jobPostingId, weight, occurredAt *(v1, G-XQ-08)* | FR-87, FR-115–116 |
| **Back-Office & Moderation** |||||||
| 38 | `ModerationActionRecorded` | BO | Any admin command (approve, ban, suspend, settings) | *(audit only, stored permanently)* | adminId, action, targetType, targetId, reason, at, auditEntryId, outcome *(v1, G-XQ-08)* | FR-41, NFR-147 |
| 39 | `SystemSettingChanged` | BO | Update System Setting | IAM (`identity-access.*` keys) and CVA (`cv-job-analysis.low-confidence-threshold`) → reload configuration | settingKey, newValue, changedBy | FR-42 |
| **Application Tracking** |||||||
| 40 | `JobApplied` | APP | Apply to Job | ACT → strongest behavior signal (→ #37) · NTF → confirm to the seeker, alert the employer · MR → learning feedback | applicationId, jobSeekerId, jobPostingId, employerId *(v1, G-XQ-08)* | §4.1, NFR-08, FR-116 |
| 41 | `ApplicationStatusChanged` | APP | Change status (viewed / shortlisted / rejected) | NTF → inform the seeker · ACT → log | applicationId, oldStatus, newStatus, jobSeekerId, jobPostingId, employerId *(v1, G-XQ-08)* | §4.1 ("tracking applications") |
| 42 | `CandidateHired` | APP | Mark as hired | MR → **outcome feedback** for match quality · ACT → log · *(Phase 2: employment outcomes, FR-126)* | applicationId, jobSeekerId, jobPostingId, hiredAt | FR-126 (Phase 2 use), FR-129 |
| **Generic contexts** |||||||
| 43 | `AccountLocked` | IAM | Lock Account (too many failed logins) | NTF → security alert to the user (SMS + email) · ACT → log | userAccountId, lockedAt | NFR-26 |
| 44 | `NotificationDeliveryFailed` | NTF | Send Notification | *(internal retry; delivery log)* | notificationId, channel, reason | FR-147, FR-159 |
| **Added 2026-11-28 (decisions Q-GAP-01, Q-GAP-02, Q-GAP-08)** |||||||
| 45 | `UserAccountActivated` | IAM | Verify OTP (FR-02 seeker / FR-14 employer) | JSP → `ActivateJobSeeker` · EMP → `ActivateEmployerAccount` (→ #20) · ACT → log | userAccountId, accountType (SEEKER/EMPLOYER), activatedAt | FR-02, FR-14; Q-GAP-01 |
| 46 | `SeekerDataPurged` | CVA, MR, JD, ACT, APP, IAM, DLS (each one) | Reaction to `AccountDeletionRequested` (#8) after the context deleted or anonymized the seeker's data | JSP → `AccountDeletion` process manager records the acknowledgment; when all 7 contexts have acknowledged, the seeker moves to `DELETED` and NTF confirms | jobSeekerId, context (CVA/MR/JD/ACT/APP/IAM/DLS), purgedAt | NFR-33, NFR-37; Q-GAP-02 |
| 47 | `BehaviorConsentChanged` | JSP | Change Behavior Consent (opt-in, default off) | ACT → start/stop producing behavior signals for this seeker · MR → stop using behavior signals when consent is withdrawn | jobSeekerId, consentGiven (bool), changedAt | NFR-39–40; Q-GAP-08 |
| **Added 2026-11-30 (gate G0, G-EV-01…06)** |||||||
| 48 | `JobSeekerReactivated` | JSP | Reactivate Job Seeker (self or admin) | MR → mark active + recalculate · CVA → rebuild Seeker Matching Profile (G0 §I, BC-09 C-2) · JD → resume saved-search alerts · NTF → inform the seeker · ACT → log · APP → show the applications again (G2 Q-SAGA-04) | jobSeekerId, byAdmin (bool), reactivatedAt | FR-39; G-EV-01 |
| 49 | `EmployerVerificationRejected` | EMP | Verify Employer Manually (officer rejects, reason required) | NTF → inform the employer with the reason · *(employer verificationStatus returns to UNVERIFIED)* | employerId, reason, rejectedAt | FR-16, US-31 AC3; G-EV-02 |
| 50 | `EmployerVerificationRevoked` | EMP | Revoke Employer Verification (command from BO) | JD → remove Verified badge from all listings · NTF → inform the employer | employerId, reason, revokedAt | FR-17, US-32 AC3; G-EV-03 |
| 51 | `EmployerReactivated` | EMP | Reinstate Employer (command from BO) | MR → employer active again for its jobs · NTF → inform the employer *(postings return only via #22 when resumed)* | employerId, reactivatedAt | FR-39; G-EV-04 |
| 52 | `CandidateSearchPerformed` | MR | Search candidate database (employer) | ACT → log employer activity `CANDIDATE_SEARCHED` *(no seeker data; outside purge scope)* | employerId, searchedBy (userAccountId), jobPostingId?, skillCodes[], resultCount | FR-117, US-47 AC4; G-EV-05 |
| 53 | `AccountDeletionCompleted` | JSP | AccountDeletion process manager reaches COMPLETED (all 7 #46 acks) | NTF → send final confirmation to its contact snapshot, then erase the snapshot | jobSeekerId, requestedAt, completedAt | NFR-33, NFR-37; G-EV-06 |

> **Deletion confirmation race (G-EV-06):** on #8, NTF stores a contact snapshot and sends "request received" (deduped per seeker). IAM disables login immediately but erases contact data and acks #46 only after `identity-access.deletion-contact-grace-minutes` (default 60).

> **Content** publishes no events in Phase 1 (it is read by the front-end). **Document & Language Services** is called synchronously (upload, OCR, translation); its only event is the deletion acknowledgment `SeekerDataPurged` (#46).

---

## 3. Event Map per Bounded Context

### 🟥 CV & Job Posting Analysis (Core)
| Publishes | Subscribes to |
|---|---|
| `ResumeParsed`, `ResumeParsingFailed`, `SeekerMatchingProfileUpdated`, `JobRequirementProfileUpdated`, `SeekerDataPurged` | `ResumeUploaded`, `ProfileUpdated`, `ParsedInformationCorrected`, `AccountDeletionRequested` (JSP) · `JobPublished`, `JobUpdated` (JP) · `TaxonomyUpdated` (TAX) · `SystemSettingChanged` (BO, threshold) · `JobSeekerReactivated` (JSP, rebuild) |

### 🟥 Matching & Recommendation (Core)
| Publishes | Subscribes to |
|---|---|
| `MatchGenerated`, `ShortlistGenerated`, `WeeklyRecommendationsIssued`, `CandidateAddedToTalentPool`, `MatchingWeightsChanged`, `SeekerDataPurged`, `CandidateSearchPerformed` | `SeekerMatchingProfileUpdated`, `JobRequirementProfileUpdated` (CVA) · `JobPreferencesChanged`, `ProfileVisibilityChanged`, `AccountDeletionRequested`, `JobSeekerDeactivated`, `JobSeekerReactivated` (JSP) · `JobPublished`, `JobPaused`, `JobExpired`, `JobArchived`, `JobSuspended` (JP) · `EmployerDeactivated`, `EmployerReactivated` (EMP) · `BehaviorSignalRecorded` (ACT) · `BehaviorConsentChanged` (JSP) · `JobApplied`, `CandidateHired` (APP) |

### 🟨 Job Seeker Profile
| Publishes | Subscribes to |
|---|---|
| `JobSeekerRegistered`, `OnboardingLevelCompleted`, `ResumeUploaded`, `ProfileUpdated`, `ParsedInformationCorrected`, `JobPreferencesChanged`, `ProfileVisibilityChanged`, `AccountDeletionRequested`, `JobSeekerDeactivated`, `BehaviorConsentChanged`, `JobSeekerReactivated`, `AccountDeletionCompleted` | `ResumeParsed`, `ResumeParsingFailed` (CVA) · `TaxonomyUpdated` (TAX) · `UserAccountActivated` (IAM) · `SeekerDataPurged` (all 7 contexts → AccountDeletion process manager) |

### 🟨 Employer
| Publishes | Subscribes to |
|---|---|
| `EmployerRegistered`, `EmployerActivated`, `EmployerVerified`, `EmployerVerificationFailed`, `EmployerProfileUpdated`, `EmployerDeactivated`, `EmployerVerificationRejected`, `EmployerVerificationRevoked`, `EmployerReactivated` | `UserAccountActivated` (IAM → activation). Otherwise receives commands from BO. |

### 🟨 Job Posting
| Publishes | Subscribes to |
|---|---|
| `JobPublished`, `JobUpdated`, `JobDeadlineExtended`, `JobPaused`, `JobExpired`, `JobArchived`, `JobSuspended` | `JobImportedFromPartner` (PI) · `EmployerDeactivated` (EMP) · `TaxonomyUpdated` (TAX) |

### 🟨 Job Discovery
| Publishes | Subscribes to |
|---|---|
| `JobSearched`, `JobViewed`, `JobSaved`, `SearchSaved`, `SavedSearchMatched`, `SeekerDataPurged` | `JobPublished`, `JobUpdated`, `JobDeadlineExtended`, `JobPaused`, `JobExpired`, `JobArchived`, `JobSuspended` (JP) · `EmployerVerified`, `EmployerVerificationRevoked`, `EmployerProfileUpdated` (EMP) · `ProfileVisibilityChanged`, `JobSeekerDeactivated`, `JobSeekerReactivated`, `AccountDeletionRequested` (JSP) · `TaxonomyUpdated` (TAX) |

### 🟨 Partner Integration
| Publishes | Subscribes to |
|---|---|
| `PartnerOnboarded`, `JobImportedFromPartner` | *(none in Phase 1; partner data arrives through the ACL)* |

### 🟨 Skills & Occupation Taxonomy
| Publishes | Subscribes to |
|---|---|
| `TaxonomyUpdated` | *(none; it is the upstream reference)* |

### 🟨 Activity Tracking
| Publishes | Subscribes to |
|---|---|
| `BehaviorSignalRecorded`, `SeekerDataPurged` | `JobSeekerRegistered`, `OnboardingLevelCompleted` (JSP) · `EmployerRegistered` (EMP) · `JobPublished` (JP) · `JobSearched`, `JobViewed`, `JobSaved`, `SearchSaved` (JD) · `MatchGenerated`, `ShortlistGenerated`, `CandidateAddedToTalentPool` (MR) · `PartnerOnboarded` (PI) · `JobApplied`, `ApplicationStatusChanged`, `CandidateHired` (APP) · `AccountDeletionRequested` (JSP → purge) · `BehaviorConsentChanged` (JSP → consent) · `AccountLocked`, `UserAccountActivated` (IAM) · `JobSeekerReactivated` (JSP) · `CandidateSearchPerformed` (MR) |

### 🟨 Back-Office & Moderation
| Publishes | Subscribes to |
|---|---|
| `ModerationActionRecorded`, `SystemSettingChanged` | `EmployerVerified`, `EmployerVerificationFailed` (EMP → approval queue) · `MatchingWeightsChanged` (MR → audit) · `PartnerOnboarded` (PI) |

### 🟨 Application Tracking
| Publishes | Subscribes to |
|---|---|
| `JobApplied`, `ApplicationStatusChanged`, `CandidateHired`, `SeekerDataPurged` | `JobExpired`, `JobSuspended` (JP → close open applications) · `AccountDeletionRequested` (JSP → purge) · `JobSeekerDeactivated`, `JobSeekerReactivated` (JSP → hide / show applications, G2) |

### 🟩 Notification (Generic)
| Publishes | Subscribes to |
|---|---|
| `NotificationDeliveryFailed` | `JobSeekerRegistered`, `OnboardingLevelCompleted`, `JobSeekerDeactivated`, `AccountDeletionRequested` · `ResumeParsed`, `ResumeParsingFailed` · `MatchGenerated`, `ShortlistGenerated`, `WeeklyRecommendationsIssued` · `EmployerRegistered`, `EmployerVerified`, `EmployerVerificationFailed`, `EmployerDeactivated` · `JobDeadlineExtended`, `JobExpired`, `JobSuspended` · `SavedSearchMatched` · `JobApplied`, `ApplicationStatusChanged` · `AccountLocked` · `JobSeekerReactivated`, `AccountDeletionCompleted` · `EmployerVerificationRejected`, `EmployerVerificationRevoked`, `EmployerReactivated` |

### 🟩 Identity & Access (Generic)
| Publishes | Subscribes to |
|---|---|
| `AccountLocked`, `UserAccountActivated`, `SeekerDataPurged` | `AccountDeletionRequested` (JSP → disable login now, erase contact after grace period) · `SystemSettingChanged` (BO, `identity-access.*`) |

### 🟩 Document & Language Services (Generic)
| Publishes | Subscribes to |
|---|---|
| `SeekerDataPurged` | `AccountDeletionRequested` (JSP → delete the seeker's CV and documents) |

---

## 4. Key End-to-End Event Flows

### 4.1 Job seeker uploads a CV → gets matched → gets notified
```mermaid
sequenceDiagram
    actor Seeker as Job Seeker
    participant JSP as Job Seeker Profile
    participant CVA as CV & Job Posting Analysis
    participant MR as Matching & Recommendation
    participant NTF as Notification
    participant ACT as Activity Tracking

    Seeker->>JSP: Upload Resume (command)
    JSP-->>CVA: ResumeUploaded
    CVA-->>JSP: ResumeParsed (fields + confidence)
    JSP-->>NTF: (via ResumeParsed) "Review your extracted CV"
    Seeker->>JSP: Correct Parsed Information (command)
    JSP-->>CVA: ParsedInformationCorrected
    CVA-->>MR: SeekerMatchingProfileUpdated
    MR->>MR: Calculate Match Score · Rank Jobs (≥ Match Threshold)
    MR-->>NTF: MatchGenerated
    MR-->>ACT: MatchGenerated
    NTF->>Seeker: "New matching jobs for you"
```

### 4.2 Employer publishes a job → analysis → candidates and alerts
```mermaid
sequenceDiagram
    actor Emp as Employer
    participant JP as Job Posting
    participant CVA as CV & Job Posting Analysis
    participant JD as Job Discovery
    participant MR as Matching & Recommendation
    participant NTF as Notification

    Emp->>JP: Publish Job Posting (command)
    JP-->>CVA: JobPublished
    JP-->>JD: JobPublished
    JD->>JD: Add to search index · check saved searches
    JD-->>NTF: SavedSearchMatched
    CVA-->>MR: JobRequirementProfileUpdated
    MR->>MR: Rank Candidates · Generate Shortlist (top 100)
    MR-->>NTF: ShortlistGenerated
    MR-->>NTF: MatchGenerated (per matching seeker)
    NTF->>Emp: "Your shortlist is ready"
```

### 4.3 Partner job import (ACL → Published Language)
```mermaid
sequenceDiagram
    participant Portal as Partner Job Portal (external)
    participant PI as Partner Integration (ACL)
    participant JP as Job Posting
    participant CVA as CV & Job Posting Analysis
    participant JD as Job Discovery

    Portal->>PI: Partner job (partner's own format)
    PI->>PI: Apply Data Mapping → Schema.org JobPosting · Tag Job Source
    PI-->>JP: JobImportedFromPartner
    JP->>JP: Create Job Posting (Posting Source = partner, backlink)
    JP-->>CVA: JobPublished
    JP-->>JD: JobPublished
```

### 4.4 Employer verification (automatic → manual fallback)
```mermaid
sequenceDiagram
    actor Emp as Employer
    participant EMP as Employer context
    participant Gov as Government Registry (external)
    participant BO as Back-Office
    participant JD as Job Discovery
    participant NTF as Notification

    Emp->>EMP: Activate Employer Account (OTP)
    EMP-->>EMP: EmployerActivated
    EMP->>Gov: Verify Employer Automatically (via ACL, sync)
    alt registry confirms
        EMP-->>JD: EmployerVerified (show badge)
        EMP-->>NTF: EmployerVerified
    else no match / registry unavailable
        EMP-->>BO: EmployerVerificationFailed
        BO->>EMP: Verify Employer Manually (MoL officer command)
        EMP-->>JD: EmployerVerified
        EMP-->>NTF: EmployerVerified
    end
```

### 4.5 Behavior feedback loop (how matching learns)
```mermaid
flowchart LR
    JD["Job Discovery"] -- "JobViewed / JobSaved / JobSearched" --> ACT["Activity Tracking"]
    APP["Application Tracking*"] -- "JobApplied / CandidateHired" --> ACT
    MR -- "MatchGenerated / CandidateAddedToTalentPool" --> ACT
    ACT -- "BehaviorSignalRecorded" --> MR["Matching & Recommendation"]
    APP -- "CandidateHired (outcome feedback)" --> MR
    MR -- "better ranking" --> JD
```
*\* Application Tracking: confirmed for Phase 1 on 2026-11-28 (Q-SCOPE-01)*

### 4.6 Moderation: admin suspends a job
```mermaid
sequenceDiagram
    actor Admin as MoL Administrator
    participant BO as Back-Office
    participant JP as Job Posting
    participant JD as Job Discovery
    participant MR as Matching & Recommendation
    participant NTF as Notification

    Admin->>BO: Suspend Job Posting (reason)
    BO-->>BO: ModerationActionRecorded (audit)
    BO->>JP: Suspend Job Posting (command to owner)
    JP-->>JD: JobSuspended (remove from search)
    JP-->>MR: JobSuspended (stop recommending)
    JP-->>NTF: JobSuspended (inform employer)
```

---

## 5. Event Volume & Criticality (Phase 1)

| Event group | Expected volume (from NFRs) | Criticality | Note |
|---|---|---|---|
| `JobSearched`, `JobViewed` | Very high (1,000–5,000 concurrent users, NFR-06–07) | Low (analytics) | Can be batched or sampled; never block the user |
| `JobApplied` | ≥ 100/min at peak (NFR-08) | High | Must not be lost. Use the outbox pattern. |
| `JobPublished` | ≥ 500/day (NFR-09) | **High** | Drives analysis, search and matching |
| `JobSeekerRegistered` | ≥ 1,000/day (NFR-10) | Medium | |
| `SeekerMatchingProfileUpdated` / `JobRequirementProfileUpdated` | Medium | **High** | Trigger match recalculation (≤ 5 s target, NFR-03) |
| `MatchGenerated` | High (fan-out per job × seekers) | Medium | Notifications are rate-limited and digested (FR-146, FR-158) |
| `AccountDeletionRequested` | Low | **High (legal)** | Must reach every subscriber. Track completion (NFR-33, NFR-37). |

---

## 6. Synchronous Calls (not events)

Some interactions need an immediate answer, so they are request/response calls rather than events:

| Caller → Callee | Why synchronous | SRS |
|---|---|---|
| Job Discovery → Matching & Recommendation (ranked results for a logged-in user) | The user is waiting on the search page | FR-63, NFR-02 |
| Employer → Government Registry (via ACL) | The verification result decides the next step | FR-15 |
| JSP / EMP / CVA → Document & Language Services | File upload, OCR and translation return a result | FR-04, FR-05, NFR-90 |
| All contexts → Identity & Access | Authentication and authorization on every request | FR-49–53 |
| Back-Office → owner contexts | Admin commands (approve, ban, suspend, adjust weights) | FR-37–45 |
| Job Posting → Employer (owner check, by ID) | Only the owning employer may change a posting | FR-57, FR-67 |
| **Added 2026-11-30 (gate G0, G-XQ-06):** read-through calls, all outside scoring loops | Events carry IDs only (NFR-39), so consumers read details from the owner | — |
| Job Discovery → Job Posting `JobPostingReader`; → Employer `EmployerPublicProfileReader`; → CVA `QueryUnderstanding` | Listing details, company name/logo/badge, semantic search | FR-61, FR-63 |
| Matching → CVA `MatchingProfileReader` | Load Seeker Matching Profile / Job Requirement Profile contents | FR-71 |
| CVA → JSP `SeekerProfileReader`; CVA → JP `JobPostingReader` | Confirmed profile data and job text for analysis | FR-05, FR-74 |
| JSP → CVA `ParsedResumeReader` | Extracted CV fields for review (no CV text in events, G-XQ-05) | FR-05, FR-83–84 |
| Application Tracking → JSP / JP / EMP / DLS | Profile snapshot, job status/source, membership, CV link | §4.1, NFR-08 |
| Notification → IAM `ContactLookup`; → EMP `EmployerMembershipReader`; → JP; → APP | Recipient contact data and display data | FR-143–160 |
| JP / JSP / EMP / MR / JD → Taxonomy `TaxonomyReader` | Standard codes and labels | FR-43–44, FR-56 |
| Partner Integration → Job Posting `JobPostingSchemaCompliance` | Validate imported jobs against the standard schema | FR-25, FR-56 |

---

## 7. Design Rules for Implementation

1. **Transactional outbox:** save the aggregate change and the event in the same transaction, then publish. Otherwise events can be lost or published for changes that were rolled back.
2. **Idempotent subscribers:** every event has an `eventId`. Subscribers ignore duplicates, because brokers deliver *at least once*.
3. **Ordering per aggregate:** partition by aggregate ID (`jobPostingId`, `jobSeekerId`) so that, for example, `JobPublished` is never processed after `JobExpired`.
4. **Event versioning (decided 2026-11-28 at G0, Q-PROC-01): additive-only.** Include `eventType` + `version`. Fields may only be added; a breaking change gets a new event type (e.g. `JobPublishedV2`).
5. **Standard envelope:** `eventId, eventType, version, occurredAt, aggregateId, correlationId, payload`.
6. **Privacy:** no names, phone numbers, emails or CV text in payloads; IDs only (NFR-39). `AccountDeletionRequested` must be processed by every subscriber that stores seeker data.
7. **Retention:** activity events follow the retention policy (FR-118). Business events (`JobPublished`, `MatchGenerated`, `JobApplied`, `CandidateHired`) are kept for Phase 2 labor-market statistics.

---

## 8. Open Questions (to confirm with MoL / PEF)

1. ~~**Application flow:** are events #40–42 in Phase 1?~~ **Answered 2026-11-28: yes**, Application Tracking is in Phase 1 (Q-SCOPE-01).
2. **Must an employer be verified before `JobPublished`?** The SRS shows a badge (FR-17) but does not block unverified employers from posting. If posting should be blocked, Job Posting must subscribe to `EmployerVerified`.
3. **Partner job delivery channel in Phase 1:** `JobImportedFromPartner` assumes some import path exists. The push API (FR-24) and pull (FR-100) are both SHOULD (Phase 2).
4. ~~**Notification policy**~~ **Answered (G0, Q-DOM-04):** SMS only for essentials (activation/OTP, password reset, employer registration — sent by IAM — and account locked). Email + in-app for verification results, matches/shortlists, saved-search alerts, job expiry/suspension, application status and deletion confirmation. Weekly digest: email + in-app. Users can turn off non-essential email/in-app per type. **Mandatory (G0 §I, 2026-11-30):** #43, #8, #53, #28, #49, #50 cannot be switched off.
5. **Who sees `MatchGenerated`?** The process flow (Appendix A) notifies *both* the job seeker and the employer. Confirm whether employers get a per-match notification or only shortlist summaries.
