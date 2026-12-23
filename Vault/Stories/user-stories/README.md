# User Stories: Phase 1

> **Source:** *Annex A – Detailed SRS*, v1.0 Draft (19 May 2025), AI-Driven Job Matching Platform (MoL / PEF / Enabel)
> **Scope:** Phase 1 = SHALL requirements (§1.2), plus §4.1 User Interfaces. Each story is in its own file in this folder.
> **Language:** terms follow the ubiquitous language in `../DDD-Domain-Analysis.md` §14–16. Bounded contexts match `../Bounded-Contexts-Phase1.csv`.

---

## Story Index


### E1: Guest Access & Public Pages

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-01](US-01-browse-jobs-as-a-guest.md) | Browse jobs as a guest | Guest User | Must | Job Discovery |
| [US-02](US-02-prompt-to-register-when-a-guest-takes-action.md) | Prompt to register when a guest takes action | Guest User | Must | Job Discovery / Identity & Access |
| [US-03](US-03-clear-privacy-policy-and-cookie-consent.md) | Clear privacy policy and cookie consent | Guest User | Must | Content (front-end) |
| [US-04](US-04-dynamic-homepage.md) | Dynamic homepage | Guest User or registered user | Must | Job Discovery, Content |

### E2: Job Seeker Registration & Onboarding

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-05](US-05-self-register-as-a-job-seeker-level-1.md) | Self-register as a job seeker (Level 1) | Job Seeker | Must | Job Seeker Profile, Identity & Access |
| [US-06](US-06-activate-my-account-with-a-mobile-code.md) | Activate my account with a mobile code | Job Seeker | Must | Identity & Access |
| [US-07](US-07-complete-my-professional-profile-level-2.md) | Complete my professional profile (Level 2) | Job Seeker | Must | Job Seeker Profile |
| [US-08](US-08-add-optional-social-links-and-bio-level-3.md) | Add optional social links and bio (Level 3) | Job Seeker | Must | Job Seeker Profile |
| [US-09](US-09-upload-my-cv.md) | Upload my CV | Job Seeker | Must | Job Seeker Profile, Document & Language Services |
| [US-10](US-10-ai-fills-in-my-profile-from-my-cv.md) | AI fills in my profile from my CV | Job Seeker | Must | CV & Job Posting Analysis |
| [US-11](US-11-review-and-correct-the-ai-extracted-information.md) | Review and correct the AI-extracted information | Job Seeker | Must | Job Seeker Profile, CV & Job Posting Analysis |
| [US-12](US-12-encouragement-to-complete-my-profile-and-explore-wider-oppor.md) | Encouragement to complete my profile and explore wider opportunities | Job Seeker | Must | Job Seeker Profile, Matching & Recommendation |

### E3: Job Seeker Profile Management

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-13](US-13-edit-my-profile-at-any-time.md) | Edit my profile at any time | Job Seeker | Must | Job Seeker Profile |
| [US-14](US-14-set-my-job-preferences.md) | Set my job preferences | Job Seeker | Must | Job Seeker Profile |
| [US-15](US-15-control-my-profile-visibility.md) | Control my profile visibility | Job Seeker | Must | Job Seeker Profile |
| [US-16](US-16-deactivate-or-delete-my-account.md) | Deactivate or delete my account | Job Seeker | Must | Job Seeker Profile |
| [US-17](US-17-share-my-public-profile-with-a-link-or-qr-code.md) | Share my public profile with a link or QR code | Job Seeker | Must | Job Seeker Profile |
| [US-18](US-18-upload-supplementary-documents.md) | Upload supplementary documents | Job Seeker | Must | Job Seeker Profile, Document & Language Services |

### E4: Job Search & Discovery

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-19](US-19-search-jobs-by-keyword.md) | Search jobs by keyword | Job Seeker | Must | Job Discovery |
| [US-20](US-20-advanced-search-with-filters.md) | Advanced search with filters | Job Seeker | Must | Job Discovery |
| [US-21](US-21-search-understands-what-i-mean.md) | Search understands what I mean | Job Seeker | Must | Job Discovery, CV & Job Posting Analysis |
| [US-22](US-22-ranked-results-with-ai-recommended-jobs.md) | Ranked results with AI-recommended jobs | Job Seeker | Must | Job Discovery, Matching & Recommendation |
| [US-23](US-23-save-jobs-to-my-interested-list.md) | Save jobs to my Interested List | Job Seeker | Must | Job Discovery |
| [US-24](US-24-save-searches-and-get-alerts-for-new-jobs.md) | Save searches and get alerts for new jobs | Job Seeker | Must | Job Discovery, Notification |

### E5: Job Recommendations (Job Seeker side)

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-25](US-25-personalized-ranked-job-recommendations.md) | Personalized, ranked job recommendations | Job Seeker | Must | Matching & Recommendation |
| [US-26](US-26-weekly-job-recommendations.md) | Weekly job recommendations | Job Seeker | Must | Matching & Recommendation, Notification |
| [US-27](US-27-recommendations-respect-my-privacy-and-status.md) | Recommendations respect my privacy and status | Job Seeker | Must | Matching & Recommendation |

### E6: Employer Registration & Verification

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-28](US-28-register-my-company-step-by-step.md) | Register my company step by step | Employer | Must | Employer |
| [US-29](US-29-activate-my-employer-account-with-a-one-time-password.md) | Activate my employer account with a one-time password | Employer | Must | Employer, Identity & Access |
| [US-30](US-30-automatic-employer-verification.md) | Automatic employer verification | Employer | Must | Employer (through an ACL to the government registry) |
| [US-31](US-31-manual-verification-by-an-mol-officer.md) | Manual verification by an MoL officer | Verification Officer | Must | Employer, Back-Office & Moderation |
| [US-32](US-32-verified-employer-badge.md) | Verified Employer badge | Job Seeker | Must | Employer, Job Discovery |
| [US-33](US-33-company-profile-page.md) | Company profile page | Employer | Must | Employer |
| [US-34](US-34-manage-company-documents.md) | Manage company documents | Employer | Must | Employer, Document & Language Services |
| [US-35](US-35-employer-dashboard.md) | Employer dashboard | Employer | Must | Employer, Job Posting, Matching & Recommendation |

### E7: Job Posting Management

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-36](US-36-create-a-job-posting-with-a-structured-form.md) | Create a job posting with a structured form | Employer | Must | Job Posting |
| [US-37](US-37-standardized-job-data-taxonomy-schema-org.md) | Standardized job data (taxonomy + Schema.org) | Employer | Must | Job Posting, Skills & Occupation Taxonomy |
| [US-38](US-38-ai-extracts-key-requirements-from-my-job-description.md) | AI extracts key requirements from my job description | Employer | Must | CV & Job Posting Analysis |
| [US-39](US-39-edit-a-job-extend-the-deadline-set-visibility.md) | Edit a job, extend the deadline, set visibility | Employer | Must | Job Posting |
| [US-40](US-40-job-expiration-and-renewal.md) | Job expiration and renewal | Employer | Must | Job Posting |
| [US-41](US-41-manage-job-status.md) | Manage job status | Employer | Must | Job Posting |
| [US-42](US-42-job-status-history.md) | Job status history | Employer or Administrator | Must | Job Posting |

### E8: Candidate Matching for Employers

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-43](US-43-ranked-candidate-recommendations-per-job.md) | Ranked candidate recommendations per job | Employer | Must | Matching & Recommendation |
| [US-44](US-44-shortlist-of-top-matching-candidates.md) | Shortlist of top-matching candidates | Employer | Must | Matching & Recommendation |
| [US-45](US-45-see-each-candidate-s-strengths-gaps-and-fit.md) | See each candidate's strengths, gaps and fit | Employer | Must | Matching & Recommendation |
| [US-46](US-46-set-minimum-qualification-thresholds.md) | Set minimum qualification thresholds | Employer | Must | Matching & Recommendation |
| [US-47](US-47-search-the-candidate-database.md) | Search the candidate database | Employer | Must | Matching & Recommendation |
| [US-48](US-48-save-candidates-to-a-talent-pool.md) | Save candidates to a talent pool | Employer | Must | Matching & Recommendation |

### E9: Partner Job Site Integration

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-49](US-49-register-a-partner-job-site.md) | Register a partner job site | Partner Job Site | Must | Partner Integration |
| [US-50](US-50-configure-data-mapping-to-the-standard-schema.md) | Configure data mapping to the standard schema | Partner Job Site | Must | Partner Integration |
| [US-51](US-51-partner-source-attribution-on-imported-jobs.md) | Partner source attribution on imported jobs | Job Seeker | Must | Partner Integration, Job Posting |

### E10: Administration & Moderation

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-52](US-52-manage-user-accounts.md) | Manage user accounts | Administrator | Must | Back-Office & Moderation |
| [US-53](US-53-help-users-with-account-recovery-and-technical-issues.md) | Help users with account recovery and technical issues | Administrator | Must | Back-Office & Moderation, Identity & Access |
| [US-54](US-54-admin-audit-log.md) | Admin audit log | Administrator | Must | Back-Office & Moderation |
| [US-55](US-55-manage-system-settings.md) | Manage system settings | Administrator | Must | Back-Office & Moderation |
| [US-56](US-56-manage-taxonomies-and-reference-data.md) | Manage taxonomies and reference data | Administrator | Must | Skills & Occupation Taxonomy |
| [US-57](US-57-moderate-job-postings.md) | Moderate job postings | Administrator | Must | Back-Office & Moderation, Job Posting |
| [US-58](US-58-download-platform-statistics-reports.md) | Download platform statistics reports | Administrator | Must | Back-Office & Moderation |
| [US-59](US-59-configure-the-matching-threshold-and-weights.md) | Configure the matching threshold and weights | Matching Policy Owner | Must | Matching & Recommendation (command from Back-Office) |
| [US-60](US-60-manage-roles-and-permissions.md) | Manage roles and permissions | Administrator | Must | Identity & Access |
| [US-61](US-61-live-login-dashboard.md) | Live login dashboard *(needs confirmation)* | Administrator | Deferred (out of Phase 1) | Back-Office & Moderation, Activity Tracking |

### E11: Authentication & Account Security

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-62](US-62-log-in-securely.md) | Log in securely | registered user | Must | Identity & Access |
| [US-63](US-63-strong-password-policy.md) | Strong password policy | Administrator | Must | Identity & Access |
| [US-64](US-64-session-timeout.md) | Session timeout | registered user | Must | Identity & Access |
| [US-65](US-65-reset-my-password-and-stay-protected-from-lockout-abuse.md) | Reset my password and stay protected from lockout abuse | registered user | Must | Identity & Access |
| [US-66](US-66-access-logs-for-security-monitoring.md) | Access logs for security monitoring | Administrator | Must | Identity & Access |

### E12: Notifications

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-67](US-67-email-notifications-with-templates.md) | Email notifications with templates | registered user | Must | Notification |
| [US-68](US-68-set-my-notification-preferences.md) | Set my notification preferences | registered user | Must | Notification |
| [US-69](US-69-in-app-notification-center.md) | In-app notification center | registered user | Must | Notification |
| [US-70](US-70-essential-sms-notifications-with-opt-in.md) | Essential SMS notifications with opt-in | registered user | Must | Notification |
| [US-71](US-71-notification-delivery-logs.md) | Notification delivery logs | Administrator | Must | Notification |

### E13: Content, News & Help Center

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-72](US-72-publish-news-and-announcements.md) | Publish news and announcements | Content Editor | Must | Content |
| [US-73](US-73-relevant-news-on-my-dashboard.md) | Relevant news on my dashboard | Job Seeker or Employer | Must | Content |
| [US-74](US-74-search-the-news-archive.md) | Search the news archive | user | Must | Content |
| [US-75](US-75-faq-and-help-center-including-labor-laws-and-contract-types.md) | FAQ and help center, including labor laws and contract types | user | Must | Content |
| [US-76](US-76-context-sensitive-help.md) | Context-sensitive help | user | Must | Content |
| [US-77](US-77-update-help-content.md) | Update help content | Content Editor | Must | Content |
| [US-78](US-78-rate-help-content.md) | Rate help content | user | Must | Content |
| [US-79](US-79-guided-tours-and-multimedia-tutorials.md) | Guided tours and multimedia tutorials | new user | Must | Content |

### E14: Activity Tracking & Data Retention

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-80](US-80-track-job-seeker-and-employer-activity.md) | Track job seeker and employer activity | Administrator | Must | Activity Tracking |
| [US-81](US-81-apply-data-retention-to-activity-logs.md) | Apply data retention to activity logs | Administrator | Must | Activity Tracking |

### E15: Job Applications

| ID | Story | Role | Priority | Bounded Context |
|---|---|---|---|---|
| [US-82](US-82-apply-to-a-job.md) | Apply to a job | Job Seeker | Must | Application Tracking |
| [US-83](US-83-track-my-applications.md) | Track my applications | Job Seeker | Must | Application Tracking |
| [US-84](US-84-manage-applications-as-an-employer.md) | Manage applications as an employer | Employer | Must | Application Tracking |

---

## User Scope Discovery

### How the roles were found
User roles were collected from four places in the SRS:
1. **§2.3 User Classes**
2. **§4.1 User Interfaces** (including *Guest User*)
3. **Appendix A use case diagrams** (Employer, Job Seeker, MoL Administration, Job Portals)
4. **The actor named in each FR** (e.g. FR-16 "the Ministry of Labor (MoL) SHALL be able to manually verify")

### Roles in scope

| # | Role | Who they are (SRS) | Main goal | Phase 1 stories? | Source |
|---|---|---|---|---|---|
| R1 | **Guest User** | Unregistered visitor | Browse jobs before deciding to register | ✅ Yes | §4.1 |
| R2 | **Job Seeker** | Youth aged 15–29, including vulnerable youth, people with disabilities and young women. Education levels vary, and many have limited connectivity. | Build a profile and find suitable jobs | ✅ Yes (largest group) | §2.3(1), FR-01–12, FR-59–66, FR-85 |
| R3 | **Employer** | Private-sector companies of any size, sector and location, with varying tech skills | Post jobs and find qualified candidates | ✅ Yes | §2.3(2), FR-13–21, FR-54–58, FR-90–96 |
| R4 | **Partner Job Site** | An external job portal (e.g. jobs.ps) with its own data structure | Share its jobs with the platform in a standard format | ✅ Yes (onboarding + mapping only) | §2.3(3), FR-22, FR-25, FR-30, FR-97 |
| R5 | **MoL/PEF Administrator** | MoL and PEF staff who manage the platform. Covers three sub-roles below. | Run the platform: users, content, moderation, settings, reports | ✅ Yes | §2.3(4), FR-37–46, FR-75, FR-78, FR-162 |
| R5a | ↳ *Verification Officer* | MoL officer who verifies employers manually | Make sure only real companies get the Verified badge | ✅ Yes | FR-16, FR-40 |
| R5b | ↳ *Content Editor* | Administrator managing news, FAQ and help | Keep content accurate and useful | ✅ Yes | FR-162, FR-171 |
| R5c | ↳ *Matching Policy Owner* | Administrator who tunes the matching rules | Control what counts as a "good match" | ✅ Yes | FR-75, FR-78 |
| R6 | **Government Official / Policy Maker** | MoL, PEF and other decision-makers, labor-market analysts | Labor-market insight | ⚠️ **Phase 2.** Their needs (FR-120–127) are all SHOULD. In Phase 1 they are served only through admin reports (FR-46). | §2.3(5) |

**Not treated as user roles:** the *AI matching engine*, scheduled jobs and the message broker. These are system parts, not people. Their behavior appears as **acceptance criteria** inside the stories of the person who benefits.

### Persona notes that shape the acceptance criteria
- **Limited connectivity** (§2.3, §2.5): key pages must work on slow mobile connections.
- **Disabilities** (§2.3, NFR-78–84): every story must meet WCAG 2.1 AA.
- **Gender sensitivity** (NFR-158) and **political neutrality** (NFR-159–160): this applies to wording, form fields and moderation.
- **Bilingual** (NFR-85–91): Arabic (RTL) and English, with language switching at any point.

---

---

## Global Definition of Done

*Applies to every story.*

These come from the SHALL NFRs. A story is "done" only when all of them hold.

| # | Criterion | SRS |
|---|---|---|
| DoD-1 | Works fully in **Arabic (RTL)** and **English**, and the user can switch language at any point without losing data | NFR-85–87 |
| DoD-2 | Meets **WCAG 2.1 AA**: screen reader support, keyboard navigation, color contrast, form labels, text alternatives | NFR-78–84, §4.1 |
| DoD-3 | **Responsive** on desktop, tablet and mobile browsers (iOS/Android) | NFR-72, NFR-114 |
| DoD-4 | Page load **< 3 s**, standard search **< 2 s**, AI matching **< 5 s** under normal load | NFR-01–03 |
| DoD-5 | Access is enforced by **role-based access control** | FR-51, NFR-24 |
| DoD-6 | Sensitive data is encrypted in transit (TLS 1.3) and at rest, and personal data is masked where shown to others | NFR-29–31 |
| DoD-7 | Meaningful error messages, no technical details shown to users, and graceful input validation | NFR-66, NFR-68 |
| DoD-8 | Dates support local formats, including the **Hijri** calendar where relevant | NFR-88, NFR-157 |
| DoD-9 | Wording is culturally appropriate, gender-sensitive and politically neutral | NFR-155–160 |
| DoD-10 | Automated tests cover the story (target: 80% coverage overall) | NFR-104 |

---

## Traceability Matrix (Phase 1 SHALL FRs → Stories)

| SRS requirement(s) | Story |
|---|---|
| FR-01, FR-03 (L1) | [US-05](US-05-self-register-as-a-job-seeker-level-1.md) |
| FR-02 | [US-06](US-06-activate-my-account-with-a-mobile-code.md) |
| FR-03 (L2), FR-06 | [US-07](US-07-complete-my-professional-profile-level-2.md) |
| FR-03 (L3) | [US-08](US-08-add-optional-social-links-and-bio-level-3.md) |
| FR-04 | [US-09](US-09-upload-my-cv.md) |
| FR-05, FR-79–82 | [US-10](US-10-ai-fills-in-my-profile-from-my-cv.md) |
| FR-83, FR-84 | [US-11](US-11-review-and-correct-the-ai-extracted-information.md) |
| FR-07 | [US-13](US-13-edit-my-profile-at-any-time.md) |
| FR-08 | [US-12](US-12-encouragement-to-complete-my-profile-and-explore-wider-oppor.md) |
| FR-09 | [US-14](US-14-set-my-job-preferences.md) |
| FR-10 | [US-15](US-15-control-my-profile-visibility.md), [US-16](US-16-deactivate-or-delete-my-account.md) |
| FR-11 | [US-17](US-17-share-my-public-profile-with-a-link-or-qr-code.md) |
| FR-12 | [US-18](US-18-upload-supplementary-documents.md) |
| FR-13 | [US-28](US-28-register-my-company-step-by-step.md) |
| FR-14 | [US-29](US-29-activate-my-employer-account-with-a-one-time-password.md) |
| FR-15 | [US-30](US-30-automatic-employer-verification.md) |
| FR-16 | [US-31](US-31-manual-verification-by-an-mol-officer.md) |
| FR-17 | [US-32](US-32-verified-employer-badge.md) |
| FR-18, FR-19 | [US-33](US-33-company-profile-page.md), [US-34](US-34-manage-company-documents.md) |
| FR-20 | [US-35](US-35-employer-dashboard.md), [US-44](US-44-shortlist-of-top-matching-candidates.md) |
| FR-21 | [US-34](US-34-manage-company-documents.md) |
| FR-22, FR-97 | [US-49](US-49-register-a-partner-job-site.md) |
| FR-25 | [US-50](US-50-configure-data-mapping-to-the-standard-schema.md) |
| FR-30 | [US-51](US-51-partner-source-attribution-on-imported-jobs.md) |
| FR-37, FR-38, FR-39 | [US-52](US-52-manage-user-accounts.md) |
| FR-40 | [US-31](US-31-manual-verification-by-an-mol-officer.md), [US-53](US-53-help-users-with-account-recovery-and-technical-issues.md) |
| FR-41 | [US-54](US-54-admin-audit-log.md) |
| FR-42 | [US-55](US-55-manage-system-settings.md) |
| FR-43, FR-44 | [US-56](US-56-manage-taxonomies-and-reference-data.md) |
| FR-45 | [US-57](US-57-moderate-job-postings.md) |
| FR-46 | [US-58](US-58-download-platform-statistics-reports.md) |
| FR-49 | [US-62](US-62-log-in-securely.md) |
| FR-50 | [US-63](US-63-strong-password-policy.md) |
| FR-51 | [US-60](US-60-manage-roles-and-permissions.md) |
| FR-52 | [US-64](US-64-session-timeout.md) |
| FR-53 | [US-54](US-54-admin-audit-log.md), [US-66](US-66-access-logs-for-security-monitoring.md) |
| FR-54, FR-55 | [US-36](US-36-create-a-job-posting-with-a-structured-form.md), [US-40](US-40-job-expiration-and-renewal.md) |
| FR-56 | [US-37](US-37-standardized-job-data-taxonomy-schema-org.md) |
| FR-57 | [US-39](US-39-edit-a-job-extend-the-deadline-set-visibility.md) |
| FR-58 | [US-40](US-40-job-expiration-and-renewal.md) |
| FR-59, FR-60 | [US-19](US-19-search-jobs-by-keyword.md), [US-20](US-20-advanced-search-with-filters.md) |
| FR-61 | [US-21](US-21-search-understands-what-i-mean.md) |
| FR-62 | [US-20](US-20-advanced-search-with-filters.md) |
| FR-63 | [US-22](US-22-ranked-results-with-ai-recommended-jobs.md) |
| FR-64 | [US-23](US-23-save-jobs-to-my-interested-list.md) |
| FR-65 | [US-24](US-24-save-searches-and-get-alerts-for-new-jobs.md) |
| FR-66 | [US-23](US-23-save-jobs-to-my-interested-list.md), [US-24](US-24-save-searches-and-get-alerts-for-new-jobs.md) |
| FR-67, FR-68 | [US-41](US-41-manage-job-status.md) |
| FR-69 | [US-42](US-42-job-status-history.md) |
| FR-70, FR-71, FR-76, FR-77 | [US-25](US-25-personalized-ranked-job-recommendations.md), [US-43](US-43-ranked-candidate-recommendations-per-job.md) |
| FR-72 | [US-44](US-44-shortlist-of-top-matching-candidates.md) |
| FR-73, FR-74 | [US-21](US-21-search-understands-what-i-mean.md), [US-25](US-25-personalized-ranked-job-recommendations.md), [US-38](US-38-ai-extracts-key-requirements-from-my-job-description.md) |
| FR-75 | [US-25](US-25-personalized-ranked-job-recommendations.md), [US-43](US-43-ranked-candidate-recommendations-per-job.md), [US-59](US-59-configure-the-matching-threshold-and-weights.md) |
| FR-78 | [US-59](US-59-configure-the-matching-threshold-and-weights.md) |
| FR-85, FR-87, FR-88, FR-89 | [US-25](US-25-personalized-ranked-job-recommendations.md) |
| FR-86, FR-90, FR-91 | [US-43](US-43-ranked-candidate-recommendations-per-job.md), [US-45](US-45-see-each-candidate-s-strengths-gaps-and-fit.md) |
| FR-92 | [US-46](US-46-set-minimum-qualification-thresholds.md) |
| FR-93 | [US-47](US-47-search-the-candidate-database.md) |
| FR-94 | [US-15](US-15-control-my-profile-visibility.md), [US-27](US-27-recommendations-respect-my-privacy-and-status.md), [US-43](US-43-ranked-candidate-recommendations-per-job.md), [US-47](US-47-search-the-candidate-database.md) |
| FR-95 | [US-45](US-45-see-each-candidate-s-strengths-gaps-and-fit.md) |
| FR-96 | [US-48](US-48-save-candidates-to-a-talent-pool.md) |
| FR-115, FR-116, FR-117 | [US-80](US-80-track-job-seeker-and-employer-activity.md) |
| FR-118 | [US-81](US-81-apply-data-retention-to-activity-logs.md) |
| FR-119 *(phase unclear)* | [US-61](US-61-live-login-dashboard.md) |
| FR-143, FR-144, FR-148 | [US-67](US-67-email-notifications-with-templates.md) |
| FR-145, FR-146, FR-153 | [US-68](US-68-set-my-notification-preferences.md) |
| FR-147, FR-159 | [US-71](US-71-notification-delivery-logs.md) |
| FR-149, FR-150, FR-152, FR-154, FR-155 | [US-69](US-69-in-app-notification-center.md) |
| FR-151 | [US-26](US-26-weekly-job-recommendations.md) |
| FR-156, FR-157, FR-158, FR-160 | [US-70](US-70-essential-sms-notifications-with-opt-in.md) (+ [US-06](US-06-activate-my-account-with-a-mobile-code.md), [US-29](US-29-activate-my-employer-account-with-a-one-time-password.md), [US-65](US-65-reset-my-password-and-stay-protected-from-lockout-abuse.md)) |
| FR-161–164 | [US-72](US-72-publish-news-and-announcements.md) |
| FR-165 | [US-73](US-73-relevant-news-on-my-dashboard.md) |
| FR-166 | [US-74](US-74-search-the-news-archive.md) |
| FR-167–169 | [US-75](US-75-faq-and-help-center-including-labor-laws-and-contract-types.md) |
| FR-170 | [US-76](US-76-context-sensitive-help.md) |
| FR-171 | [US-77](US-77-update-help-content.md) |
| FR-172 | [US-78](US-78-rate-help-content.md) |
| FR-173, FR-174 | [US-79](US-79-guided-tours-and-multimedia-tutorials.md) |
| §4.1 Guest User | [US-01](US-01-browse-jobs-as-a-guest.md), [US-02](US-02-prompt-to-register-when-a-guest-takes-action.md), [US-03](US-03-clear-privacy-policy-and-cookie-consent.md) |
| §4.1 All UIs (homepage, SEO) | [US-04](US-04-dynamic-homepage.md), [US-01](US-01-browse-jobs-as-a-guest.md) |
| §4.1 Applications / recruitment workflow, NFR-08 | [US-82](US-82-apply-to-a-job.md) – [US-84](US-84-manage-applications-as-an-employer.md) |

**Coverage:** every Phase 1 SHALL FR (FR-01 to FR-174) is covered by at least one story. Note that **FR-47 and FR-48 are missing from the SRS** itself: the numbers are listed with no text.

---

## Story Count by Role

| Role | Stories |
|---|---|
| Guest User | 4 |
| Job Seeker | 26 |
| Employer | 20 |
| Partner Job Site | 2 |
| Administrator (incl. Verification Officer, Content Editor, Matching Policy Owner) | 25 |
| All registered users (shared) | 7 |
| **Total** | **84** (83 Must + 1 deferred: US-61) |

*Some stories serve more than one role. Each is counted once, under its primary "As a…" role.*

---

## Out of Scope for Phase 1 (SHOULD, no stories)

| Area | SRS | Main role affected |
|---|---|---|
| Partner API keys, push API, sandbox, sync, dashboards, logs | FR-23–24, FR-26–29, FR-31–36, FR-98–103 | Partner Job Site |
| Government database integration (credentials, identity) | FR-104–109 | Administrator, Employer |
| API framework (REST, OAuth for partners, versioning) | FR-110–114 | Partner developers |
| Employment statistics & labor-market analytics | FR-120–127 | **Government Official / Policy Maker** |
| System performance metrics dashboards | FR-128–134 | Administrator |
| Custom report builder / Power BI integration | FR-135–142 | Administrator, Government Official |

---

## Open Questions for MoL / PEF (raised while writing stories)

1. ~~**Applications (US-82–84):** are applications in Phase 1?~~ **Answered 2026-11-28: yes.** A matching set of FRs should still be added to the SRS.
2. **Automatic employer verification (US-30):** FR-15 is SHALL, but government database integration (FR-104) is SHOULD. Which registry is available in Phase 1?
3. **Partner job delivery (US-50):** how do partner jobs reach the platform in Phase 1 if the push and pull APIs are Phase 2?
4. **FR-119 live login dashboard (US-61):** deferred at G0 (2026-11-30) until MoL confirms.
5. **Missing FR-47 and FR-48:** were requirements removed by mistake?
6. **Targeted job visibility (US-39):** FR-57 mentions "targeted" posts. Who can be targeted (region, skill group, PEF programs)?
7. **Gender field on job postings (US-36, US-27):** what are the rules for gender-specific jobs under Palestinian labor law (NFR-118, NFR-158)?
