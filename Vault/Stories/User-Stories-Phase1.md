# User Stories & Acceptance Criteria: Phase 1

> **Source:** *Annex A – Detailed SRS*, v1.0 Draft (19 May 2025), AI-Driven Job Matching Platform (MoL / PEF / Enabel)
> **Scope:** Phase 1 = **SHALL** requirements (§1.2), plus §4.1 User Interfaces. SHOULD (Phase 2) items are listed in §7 and are not turned into stories.
> **Language:** Story terms follow the ubiquitous language in `DDD-Domain-Analysis.md` §14–16. Each story names its **bounded context** (see `Bounded-Contexts-Phase1.csv`).

---

## 1. User Scope Discovery

### 1.1 How the roles were found
User roles were collected from four places in the SRS:
1. **§2.3 User Classes**
2. **§4.1 User Interfaces** (including *Guest User*)
3. **Appendix A use case diagrams** (Employer, Job Seeker, MoL Administration, Job Portals)
4. **The actor named in each FR** (e.g. FR-16 "the Ministry of Labor (MoL) SHALL be able to manually verify")

### 1.2 Roles in scope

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

### 1.3 Persona notes that shape the acceptance criteria
- **Limited connectivity** (§2.3, §2.5): key pages must work on slow mobile connections.
- **Disabilities** (§2.3, NFR-78–84): every story must meet WCAG 2.1 AA.
- **Gender sensitivity** (NFR-158) and **political neutrality** (NFR-159–160): this applies to wording, form fields and moderation.
- **Bilingual** (NFR-85–91): Arabic (RTL) and English, with language switching at any point.

---

## 2. Global Definition of Done (applies to every story)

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

## 3. Epic Overview

| Epic | Name | Main role(s) | Bounded context(s) | Stories |
|---|---|---|---|---|
| E1 | Guest Access & Public Pages | Guest | Job Discovery, Content | US-01 – US-04 |
| E2 | Job Seeker Registration & Onboarding | Job Seeker | Job Seeker Profile, CV & Job Posting Analysis, Identity & Access | US-05 – US-12 |
| E3 | Job Seeker Profile Management | Job Seeker | Job Seeker Profile | US-13 – US-18 |
| E4 | Job Search & Discovery | Job Seeker | Job Discovery | US-19 – US-24 |
| E5 | Job Recommendations | Job Seeker | Matching & Recommendation | US-25 – US-27 |
| E6 | Employer Registration & Verification | Employer, Verification Officer | Employer | US-28 – US-35 |
| E7 | Job Posting Management | Employer | Job Posting, CV & Job Posting Analysis | US-36 – US-42 |
| E8 | Candidate Matching for Employers | Employer | Matching & Recommendation | US-43 – US-48 |
| E9 | Partner Job Site Integration | Partner Job Site, Administrator | Partner Integration | US-49 – US-51 |
| E10 | Administration & Moderation | Administrator | Back-Office & Moderation, Taxonomy | US-52 – US-61 |
| E11 | Authentication & Account Security | All registered users | Identity & Access | US-62 – US-66 |
| E12 | Notifications | All registered users, Administrator | Notification | US-67 – US-71 |
| E13 | Content, News & Help Center | All users, Content Editor | Content | US-72 – US-79 |
| E14 | Activity Tracking & Data Retention | Administrator | Activity Tracking | US-80 – US-81 |
| E15 | Job Applications | Job Seeker, Employer | Application Tracking | US-82 – US-84 |

**Priority key:** **Must** = SHALL (Phase 1). **TBD** = phase unclear in the SRS, so MoL/PEF must confirm it (now only US-61).

---

## 4. User Stories

### E1: Guest Access & Public Pages

#### US-01: Browse jobs as a guest
**As a** Guest User, **I want** to browse available job listings with basic filters **so that** I can see what opportunities exist before I register.
- **Priority:** Must · **Context:** Job Discovery · **SRS:** §4.1 Guest User
- **Acceptance Criteria**
  1. **Given** I am not logged in, **when** I open the job listing page, **then** I see active job postings without being asked to log in.
  2. **Given** I am on the listing page, **when** I filter by **location**, **sector** or **date posted**, **then** only matching active jobs are shown.
  3. **Given** a job is paused, expired, archived or suspended, **then** it never appears to guests.
  4. **Given** I open a job, **then** I can see the job details. For partner jobs, I also see the source and a backlink (FR-30).
  5. Public job pages are SEO-optimized: unique title and description, and Schema.org JobPosting markup (§4.1, FR-56).

#### US-02: Prompt to register when a guest takes action
**As a** Guest User, **I want** to be asked to register or log in when I try to apply, save a job or subscribe to alerts **so that** I understand why an account is needed.
- **Priority:** Must · **Context:** Job Discovery / Identity & Access · **SRS:** §4.1 Guest User
- **Acceptance Criteria**
  1. **Given** I am a guest, **when** I click *Apply*, *Save (heart)* or *Subscribe to notifications*, **then** a register/login prompt appears.
  2. **When** I complete registration or login from that prompt, **then** I return to the same job, and the action I started is completed or offered again.
  3. **When** I close the prompt, **then** I stay on the page and can keep browsing.

#### US-03: Clear privacy policy and cookie consent
**As a** Guest User, **I want** a clear privacy policy and cookie consent banner **so that** I know how my data is collected and used.
- **Priority:** Must · **Context:** Content (front-end) · **SRS:** §4.1 Guest User, NFR-40
- **Acceptance Criteria**
  1. **Given** it is my first visit, **then** a cookie consent banner appears, written in plain Arabic or English.
  2. **When** I decline non-essential cookies, **then** no analytics or tracking cookies are set.
  3. A link to the privacy policy is visible on every page, and the policy states what data is collected, why, and for how long.
  4. My consent choice is remembered and can be changed later.

#### US-04: Dynamic homepage
**As a** Guest User or registered user, **I want** a homepage showing the latest jobs, featured opportunities and sector news or career advice **so that** I can quickly find what's relevant.
- **Priority:** Must · **Context:** Job Discovery, Content · **SRS:** §4.1 (all user interfaces)
- **Acceptance Criteria**
  1. The homepage shows: the latest active job postings, featured opportunities, and the latest news or career advice articles.
  2. Content updates automatically when new jobs or articles are published, without a manual page edit.
  3. The homepage loads in < 3 s (DoD-4) and stays usable on a slow mobile connection.

---

### E2: Job Seeker Registration & Onboarding

#### US-05: Self-register as a job seeker (Level 1)
**As a** Job Seeker, **I want** to register myself with basic details **so that** I can start using the platform.
- **Priority:** Must · **Context:** Job Seeker Profile, Identity & Access · **SRS:** FR-01, FR-03 (Level 1)
- **Acceptance Criteria**
  1. The registration form asks for: **first name, last name, email, mobile number, password, gender**.
  2. **Given** the email or mobile number is already registered, **when** I submit, **then** I see a clear message and a link to log in or recover my account.
  3. The password must meet the configured password policy (see US-63).
  4. **When** I submit valid data, **then** my account is created as *not yet activated* and an activation code is sent to my mobile (US-06).
  5. The gender field uses respectful, culturally appropriate wording (NFR-158).

#### US-06: Activate my account with a mobile code
**As a** Job Seeker, **I want** to activate my account using a code sent to my mobile **so that** the platform knows my number is real.
- **Priority:** Must · **Context:** Identity & Access · **SRS:** FR-02, FR-156
- **Acceptance Criteria**
  1. **When** I register, **then** I receive a welcome SMS with an activation code.
  2. **When** I enter the correct code before it expires, **then** my account is activated and I continue to onboarding.
  3. **When** I enter a wrong or expired code, **then** I see an error and can request a new code. Resends are rate-limited.
  4. Until I activate, I cannot log in to the job seeker dashboard.

#### US-07: Complete my professional profile (Level 2)
**As a** Job Seeker, **I want** to add my education, experience, skills and other details through a step-by-step form **so that** I can be matched to suitable jobs.
- **Priority:** Must · **Context:** Job Seeker Profile · **SRS:** FR-03 (Level 2), FR-06
- **Acceptance Criteria**
  1. The stepwise form has these sections, with popup guidance prompts:
     - **Education:** degree, institution
     - **Experience:** company, role, duration
     - **Skills:** primary or secondary, soft or hard
     - **Training & certificates**
     - **Recent salary** (clearly marked optional)
     - **Current address** and **permanent address/residence**
  2. Skills are chosen from the standardized Skills Taxonomy, with type-ahead suggestions in Arabic and English (FR-56, FR-82).
  3. I can save progress and continue later without losing entered data.
  4. **When** I complete Level 2, **then** my profile becomes eligible for matching. The `OnboardingLevelCompleted` and `ProfileUpdated` events are published.

#### US-08: Add optional social links and bio (Level 3)
**As a** Job Seeker, **I want** to optionally add social media links, a personal statement and a bio **so that** employers can learn more about me.
- **Priority:** Must · **Context:** Job Seeker Profile · **SRS:** FR-03 (Level 3)
- **Acceptance Criteria**
  1. I can add links (e.g. LinkedIn, IEEE, X), a personal statement and a bio.
  2. Every Level 3 field is optional. Skipping Level 3 does not block any feature.
  3. Links are validated as proper URLs.

#### US-09: Upload my CV
**As a** Job Seeker, **I want** to upload my CV **so that** I don't have to type everything manually.
- **Priority:** Must · **Context:** Job Seeker Profile, Document & Language Services · **SRS:** FR-04
- **Acceptance Criteria**
  1. I can upload a CV in **PDF, DOCX or TXT** format.
  2. **Given** I upload an unsupported format or a file over the size limit, **then** I see a clear error explaining the allowed formats and size.
  3. **When** the upload succeeds, **then** the CV is stored securely, linked to my profile, and sent for AI parsing (US-10).
  4. I can replace my CV with a newer version at any time.

#### US-10: AI fills in my profile from my CV
**As a** Job Seeker, **I want** the system to read my CV and fill in my profile automatically **so that** onboarding is faster.
- **Priority:** Must · **Context:** CV & Job Posting Analysis · **SRS:** FR-05, FR-79–82
- **Acceptance Criteria**
  1. **When** my CV is uploaded, **then** the system extracts: personal details, contact information, education history, work experience, skills, certifications and achievements (FR-80).
  2. Parsing works for **Arabic and English** CVs (FR-81).
  3. Extracted skills are mapped to standardized skills in the taxonomy (FR-82).
  4. Extracted data is placed in my profile as **suggestions to confirm**. Existing confirmed data is not overwritten silently.
  5. **Given** parsing fails, **then** I am told so and can continue with the manual form (US-07).

#### US-11: Review and correct the AI-extracted information
**As a** Job Seeker, **I want** to see which extracted fields the AI is unsure about and correct them **so that** my profile is accurate.
- **Priority:** Must · **Context:** Job Seeker Profile, CV & Job Posting Analysis · **SRS:** FR-83, FR-84
- **Acceptance Criteria**
  1. Each extracted field shows a **confidence indicator**. Low-confidence fields are highlighted as "please check".
  2. I can edit, accept or delete any extracted field before it is saved to my profile.
  3. **When** I correct a field, **then** my correction is saved and sent back as parser feedback (`ParsedInformationCorrected`).
  4. My matching profile is rebuilt after I confirm my changes.

#### US-12: Encouragement to complete my profile and explore wider opportunities
**As a** Job Seeker, **I want** suggestions to complete my profile and to explore opportunities beyond my formal education **so that** I get better and wider matches.
- **Priority:** Must · **Context:** Job Seeker Profile, Matching & Recommendation · **SRS:** FR-08
- **Acceptance Criteria**
  1. My dashboard shows a **profile completeness** indicator and the next missing section.
  2. The system suggests opportunities linked to my skills, interests and experience, not only my degree.
  3. Nudges stop when my profile is complete, and I can dismiss them.

---

### E3: Job Seeker Profile Management

#### US-13: Edit my profile at any time
**As a** Job Seeker, **I want** to edit and update my profile at any time **so that** it always reflects my current situation.
- **Priority:** Must · **Context:** Job Seeker Profile · **SRS:** FR-07
- **Acceptance Criteria**
  1. I can edit every section of my profile from my dashboard.
  2. **When** I save changes, **then** they are visible right away and my matches are recalculated (`ProfileUpdated` event).
  3. Validation errors are shown next to the field, in my selected language.

#### US-14: Set my job preferences
**As a** Job Seeker, **I want** to set my preferred job type, industry, location, salary and work arrangement **so that** I get recommendations I actually want.
- **Priority:** Must · **Context:** Job Seeker Profile · **SRS:** FR-06 (Preferences), FR-09, FR-89
- **Acceptance Criteria**
  1. I can set: job type, industry, preferred location(s), desired salary range, and work arrangement (physical, online, hybrid).
  2. **When** I change my preferences, **then** my job recommendations are re-ranked to respect them (FR-89).
  3. Preferences are optional. Leaving them empty does not block recommendations.

#### US-15: Control my profile visibility
**As a** Job Seeker, **I want** to set my profile as public or private **so that** I control who can see my information.
- **Priority:** Must · **Context:** Job Seeker Profile · **SRS:** FR-10, FR-94
- **Acceptance Criteria**
  1. I can switch between **public** and **private** at any time.
  2. **Given** my profile is private, **then** I do not appear in employer candidate searches or candidate recommendations (FR-94), and my public profile link does not work.
  3. **Given** my profile is private, **then** I can still search for jobs and receive job recommendations.

#### US-16: Deactivate or delete my account
**As a** Job Seeker, **I want** to deactivate or request deletion of my account **so that** I control my personal data.
- **Priority:** Must · **Context:** Job Seeker Profile · **SRS:** FR-10, NFR-33, NFR-37
- **Acceptance Criteria**
  1. I can request **deactivation** (reversible) or **deletion** (permanent) from my account settings, after confirming my choice.
  2. **When** I deactivate, **then** I am hidden from all employer views and can reactivate by logging in.
  3. **When** deletion is confirmed, **then** my personal data is removed or anonymized in every context that holds it (profile, parsed CV, matches, shortlists, talent pools, activity logs). I receive a confirmation.
  4. I can export my data before deletion (NFR-37).

#### US-17: Share my public profile with a link or QR code
**As a** Job Seeker, **I want** a shareable public profile link and QR code **so that** I can share my profile with employers outside the platform.
- **Priority:** Must · **Context:** Job Seeker Profile · **SRS:** FR-11
- **Acceptance Criteria**
  1. The link and QR code are generated **only if I turn this feature on**.
  2. The public page shows only the fields I have marked as public. It never shows my mobile number or email unless I choose to.
  3. **When** I turn the feature off or make my profile private, **then** the link and QR code stop working.

#### US-18: Upload supplementary documents
**As a** Job Seeker, **I want** to upload certificates and other supporting documents **so that** employers can trust my qualifications.
- **Priority:** Must · **Context:** Job Seeker Profile, Document & Language Services · **SRS:** FR-12
- **Acceptance Criteria**
  1. I can upload, rename and delete supplementary documents (e.g. certificates).
  2. Allowed file types and the size limit are shown before upload.
  3. Documents are visible to employers only when my profile visibility allows it.

---

### E4: Job Search & Discovery

#### US-19: Search jobs by keyword
**As a** Job Seeker, **I want** to search jobs with a single keyword **so that** I can quickly find relevant openings.
- **Priority:** Must · **Context:** Job Discovery · **SRS:** FR-59, FR-60 (basic)
- **Acceptance Criteria**
  1. **When** I enter a keyword, **then** I see matching active jobs within 2 seconds (NFR-02).
  2. Search works with Arabic and English keywords.
  3. **Given** no results, **then** I see suggestions (e.g. similar terms, removing filters).

#### US-20: Advanced search with filters
**As a** Job Seeker, **I want** to filter jobs by several criteria **so that** I only see jobs that fit me.
- **Priority:** Must · **Context:** Job Discovery · **SRS:** FR-60 (advanced), FR-62
- **Acceptance Criteria**
  1. I can filter by: keywords, location, salary range, employment type, date posted, application deadline, job requirements (skills, education, training, years of experience), and company sector/industry.
  2. Filters can be combined, and the active filters are clearly shown and easy to clear.
  3. Filter values for skills and sectors come from the standardized taxonomy.

#### US-21: Search understands what I mean
**As a** Job Seeker, **I want** the search to understand the meaning of my query, not just exact words **so that** I find relevant jobs even with different wording.
- **Priority:** Must · **Context:** Job Discovery, CV & Job Posting Analysis · **SRS:** FR-61, FR-73
- **Acceptance Criteria**
  1. **Given** I search for a synonym or related term (e.g. "bookkeeper"), **then** jobs titled with an equivalent term (e.g. "accountant") are included.
  2. **Given** I search in Arabic, **then** relevant jobs posted in English are also found, and the reverse.
  3. Exact keyword matches still rank above purely semantic matches when relevance is equal.

#### US-22: Ranked results with AI-recommended jobs
**As a** Job Seeker, **I want** search results ranked by relevance and my skills match, with AI-recommended jobs when I'm logged in **so that** the best jobs appear first.
- **Priority:** Must · **Context:** Job Discovery, Matching & Recommendation · **SRS:** FR-63
- **Acceptance Criteria**
  1. Results can be sorted by relevance/match, date posted and deadline.
  2. **Given** I am logged in, **then** results show my **match percentage**, and a "Recommended for you" section shows AI-matched jobs.
  3. **Given** I am a guest, **then** results are ranked by relevance only, with no match percentage.

#### US-23: Save jobs to my Interested List
**As a** Job Seeker, **I want** to save jobs with a heart button **so that** I can come back to them later.
- **Priority:** Must · **Context:** Job Discovery · **SRS:** FR-64, FR-66
- **Acceptance Criteria**
  1. **When** I click the heart on a job, **then** it is added to my **Interested List**. Clicking again removes it.
  2. My Interested List is available from my dashboard, and expired jobs are clearly marked.
  3. Saving a job is recorded as a behavior signal for recommendations (`JobSaved`).

#### US-24: Save searches and get alerts for new jobs
**As a** Job Seeker, **I want** to save my search filters and be notified when new matching jobs appear **so that** I don't miss opportunities.
- **Priority:** Must · **Context:** Job Discovery, Notification · **SRS:** FR-65, FR-66
- **Acceptance Criteria**
  1. I can save the current search (keywords + filters) with a name.
  2. I can turn alerts on or off for each saved search and choose immediate or digest delivery.
  3. **When** a newly published job matches a saved search with alerts on, **then** I receive a notification (`SavedSearchMatched`).
  4. I can edit or delete saved searches.

---

### E5: Job Recommendations (Job Seeker side)

#### US-25: Personalized, ranked job recommendations
**As a** Job Seeker, **I want** to see jobs ranked by how well they match me **so that** I can focus on the most suitable opportunities.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-70–71, FR-73, FR-75–77, FR-85, FR-87–89
- **Acceptance Criteria**
  1. Each recommended job shows a **match percentage** calculated from at least: skill overlap, education match, training match, location match, experience range, and salary expectation range (FR-71).
  2. Jobs are ordered from highest to lowest match (FR-76).
  3. Only jobs at or above the **minimum match threshold** set by the administrator (e.g. 60%) are shown (FR-75).
  4. Recommendations consider my profile, preferences (location, salary, work arrangement) and platform activity (FR-85, FR-89).
  5. Recommendations combine content-based filtering (jobs similar to ones I liked) and collaborative filtering (what similar users engaged with) (FR-87, FR-88).
  6. Matching understands meaning beyond keywords (FR-73), and recommendations refresh within 5 seconds of a profile change (NFR-03).

#### US-26: Weekly job recommendations
**As a** Job Seeker, **I want** to receive weekly job recommendations **so that** I stay updated without searching every day.
- **Priority:** Must · **Context:** Matching & Recommendation, Notification · **SRS:** FR-151
- **Acceptance Criteria**
  1. Once a week, I receive recommendations based on my search history and profile.
  2. They arrive through my preferred channel (in-app and/or email digest) (FR-145–146).
  3. I can turn the weekly digest off in my notification preferences.

#### US-27: Recommendations respect my privacy and status
**As a** Job Seeker, **I want** the matching to use only data I have allowed and to stop when I deactivate **so that** I stay in control.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-10, FR-94, NFR-39
- **Acceptance Criteria**
  1. **Given** I have deactivated or deleted my account, **then** I receive no recommendations and appear in no employer lists.
  2. Optional fields I left empty (e.g. recent salary) are never guessed or inferred.
  3. Gender is not used to lower a match score unless the job posting has a legally valid gender requirement (NFR-158).
  4. My activity (views, saves, applications) is used for behavior-based recommendations **only if I opt in**. The default is off, and I can change it any time in my settings (decision Q-GAP-08, 2026-11-28).

---

### E6: Employer Registration & Verification

#### US-28: Register my company step by step
**As an** Employer, **I want** to register my company in two simple steps **so that** I can start posting jobs.
- **Priority:** Must · **Context:** Employer · **SRS:** FR-13
- **Acceptance Criteria**
  1. **Step 1** asks for: company name, email, mobile number, company ID, and registration number (if registered).
  2. **Step 2** asks for: website, industry, company size, address, company description, and supplementary attachments.
  3. **Given** the company ID or registration number is already registered, **then** I see a message and a contact/recovery option.
  4. I can save Step 1 and complete Step 2 later.

#### US-29: Activate my employer account with a one-time password
**As an** Employer, **I want** to activate my account with a one-time password (OTP) sent to my mobile **so that** my account is secured.
- **Priority:** Must · **Context:** Employer, Identity & Access · **SRS:** FR-14, FR-156
- **Acceptance Criteria**
  1. **When** I register, **then** an OTP is sent by SMS to the registered mobile number.
  2. A correct OTP entered before it expires activates the account. A wrong or expired OTP shows an error and lets me resend (rate-limited).
  3. **When** my account is activated, **then** automatic verification starts (US-30).

#### US-30: Automatic employer verification
**As an** Employer, **I want** my company to be verified automatically from official records **so that** I get trusted status quickly.
- **Priority:** Must · **Context:** Employer (through an ACL to the government registry) · **SRS:** FR-15
- **Acceptance Criteria**
  1. The system checks the **registration number, VAT number and registered mobile number** against government records.
  2. **When** all checks pass, **then** my account is marked **Verified** and I am notified.
  3. **When** a check fails or the registry is unavailable, **then** my account goes to manual verification (US-31) and I am told what happens next.
  4. ⚠️ *Dependency:* government database integration (FR-104) is SHOULD (Phase 2). Phase 1 needs a minimal registry lookup, or manual verification becomes the default path.

#### US-31: Manual verification by an MoL officer
**As a** Verification Officer, **I want** to review employers whose automatic verification failed and approve or reject them **so that** genuine companies are not blocked.
- **Priority:** Must · **Context:** Employer, Back-Office & Moderation · **SRS:** FR-16, FR-40
- **Acceptance Criteria**
  1. I see a **queue of pending employer registrations**, with submitted details and documents.
  2. I can approve, reject (with a reason), or mark as "contacted" after direct contact with the company.
  3. **When** I approve, **then** the employer becomes Verified and is notified. **When** I reject, **then** the employer is notified with the reason.
  4. Every decision is recorded in the admin audit log (FR-41).

#### US-32: Verified Employer badge
**As a** Job Seeker, **I want** to see a Verified Employer badge next to verified companies **so that** I can trust the job is real.
- **Priority:** Must · **Context:** Employer, Job Discovery · **SRS:** FR-17
- **Acceptance Criteria**
  1. Verified employers show a **Verified Employer** badge on their company profile and on every job listing.
  2. The badge has a tooltip explaining what "verified" means.
  3. **When** verification is revoked, **then** the badge disappears everywhere.

#### US-33: Company profile page
**As an** Employer, **I want** a company profile page with our information, background, logo, images and open jobs **so that** job seekers learn about us.
- **Priority:** Must · **Context:** Employer · **SRS:** FR-18, FR-19
- **Acceptance Criteria**
  1. The company page shows: name, logo, images, description/background, industry, size, location and current open jobs.
  2. I can upload and replace the logo and images (allowed formats and size are shown).
  3. Changes appear on the page and on my job listings right away.

#### US-34: Manage company documents
**As an** Employer, **I want** to upload and manage supplementary documents such as the company registration certificate **so that** verification and trust are supported.
- **Priority:** Must · **Context:** Employer, Document & Language Services · **SRS:** FR-19, FR-21
- **Acceptance Criteria**
  1. I can upload, view, replace and delete documents.
  2. Documents are visible only to me and to authorized administrators, never to job seekers.
  3. Uploaded documents are available to the Verification Officer during manual verification.

#### US-35: Employer dashboard
**As an** Employer, **I want** a dashboard to manage my job postings, see matched job seekers, create shortlists and track key metrics **so that** I can manage recruitment in one place.
- **Priority:** Must · **Context:** Employer, Job Posting, Matching & Recommendation · **SRS:** FR-20
- **Acceptance Criteria**
  1. The dashboard lists my postings with their status and the number of matched candidates.
  2. From each posting I can open the matched candidates and shortlists.
  3. Key metrics are shown for each posting (e.g. views, matched candidates, shortlisted, saved).

---

### E7: Job Posting Management

#### US-36: Create a job posting with a structured form
**As an** Employer, **I want** to create a job posting with a structured form **so that** my job is clear and can be matched accurately.
- **Priority:** Must · **Context:** Job Posting · **SRS:** FR-54, FR-55
- **Acceptance Criteria**
  1. The form includes: job title, summary, required skills (typed, pasted or from an uploaded file), contract type (full-time, part-time, training, project-based), required education level, application deadline with optional **auto-close**, work format (physical with location, online, hybrid), gender, number of employees, required languages with proficiency, and an optional external job link.
  2. Required fields are validated before saving. I can save as **Draft**.
  3. **When** I publish, **then** the status becomes **Active** and the job appears in search (`JobPublished`).

#### US-37: Standardized job data (taxonomy + Schema.org)
**As an** Employer, **I want** to choose categories, skills and qualifications from standard lists **so that** my job is matched accurately with the right candidates.
- **Priority:** Must · **Context:** Job Posting, Skills & Occupation Taxonomy · **SRS:** FR-56
- **Acceptance Criteria**
  1. Job category, skills and qualifications are selected from the standardized taxonomy, with Arabic and English search.
  2. Every published job conforms to the **Schema.org JobPosting** structure. Non-conforming data blocks publishing and shows a clear message.
  3. Public job pages include Schema.org JobPosting structured data.

#### US-38: AI extracts key requirements from my job description
**As an** Employer, **I want** the system to analyze my job description and identify required skills, experience level and category **so that** matching works even if I describe the job in free text.
- **Priority:** Must · **Context:** CV & Job Posting Analysis · **SRS:** FR-73, FR-74
- **Acceptance Criteria**
  1. **When** I publish or update a job, **then** the description is analyzed for required skills, experience level and job category.
  2. Extracted skills are mapped to the standardized taxonomy and used in matching.
  3. Works for Arabic and English job descriptions.

#### US-39: Edit a job, extend the deadline, set visibility
**As an** Employer, **I want** to edit job details, extend the application deadline and set visibility **so that** I can adjust my posting as needs change.
- **Priority:** Must · **Context:** Job Posting · **SRS:** FR-57
- **Acceptance Criteria**
  1. I can edit job details of my own postings only. Other employers' postings are never editable by me.
  2. I can extend the application deadline, and the new deadline appears on the listing right away.
  3. I can set visibility to **public**, **private** or **targeted**.
  4. **When** I edit a published job, **then** it is re-analyzed and matches are recalculated (`JobUpdated`).

#### US-40: Job expiration and renewal
**As an** Employer, **I want** jobs to expire automatically at the deadline and be easy to renew **so that** listings stay current.
- **Priority:** Must · **Context:** Job Posting · **SRS:** FR-55 (auto-close), FR-58
- **Acceptance Criteria**
  1. **Given** auto-close is on, **when** the deadline passes, **then** the job status becomes **Expired** and it disappears from search and recommendations.
  2. I am notified when a job expires, with a *Renew* option.
  3. **When** I renew, **then** I set a new deadline and the job becomes **Active** again.

#### US-41: Manage job status
**As an** Employer, **I want** to change my job's status (draft, active, paused, expired, archived) **so that** I control when it is visible.
- **Priority:** Must · **Context:** Job Posting · **SRS:** FR-67, FR-68
- **Acceptance Criteria**
  1. Supported statuses: **Draft, Active, Paused, Expired, Archived**, plus **Suspended**, which only an administrator can set or lift (decision Q-DOM-03, 2026-11-28).
  2. Only valid transitions are allowed (e.g. Draft → Active, Active ⇄ Paused, Active → Expired, any → Archived). Invalid transitions are blocked with a message.
  3. Paused, expired, archived and suspended jobs are hidden from search and recommendations.
  4. An employer cannot resume or edit a **Suspended** job. Only moderation can reinstate it (US-57).

#### US-42: Job status history
**As an** Employer or Administrator, **I want** to see the history of a job's status changes **so that** changes can be audited and reported.
- **Priority:** Must · **Context:** Job Posting · **SRS:** FR-69
- **Acceptance Criteria**
  1. Each status change records: old status, new status, date/time, and who made it (employer, system or administrator).
  2. The history is read-only and visible on the job's detail page (employer view) and in the admin panel.

---

### E8: Candidate Matching for Employers

#### US-43: Ranked candidate recommendations per job
**As an** Employer, **I want** to see job seekers ranked by how well they match my job **so that** I can find the best candidates quickly.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-70–71, FR-77, FR-86, FR-90–91
- **Acceptance Criteria**
  1. For each of my active jobs, I see a ranked list of **Candidates** with their match percentage (two-way matching, FR-77).
  2. The ranking uses the same criteria as job seeker matching (skills, education, training, location, experience, salary) (FR-71).
  3. Only candidates at or above the platform's minimum match threshold are shown (FR-75).
  4. Candidates with private profiles are never shown (FR-94).

#### US-44: Shortlist of top-matching candidates
**As an** Employer, **I want** an automatic shortlist of the top-matching candidates **so that** I can start with the strongest profiles.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-72, FR-20
- **Acceptance Criteria**
  1. The system generates a shortlist of the top candidates for each job (e.g. **top 100**).
  2. The shortlist refreshes when new candidates match or profiles change.
  3. I can also add or remove candidates manually on my own shortlist (FR-20).

#### US-45: See each candidate's strengths, gaps and fit
**As an** Employer, **I want** to see each candidate's strengths, gaps, availability and salary expectations **so that** I can judge fit without opening every profile.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-91, FR-95
- **Acceptance Criteria**
  1. Each candidate card highlights **strengths** (matched requirements) and **potential gaps** (missing requirements).
  2. Insights include availability, salary expectations (only if the candidate provided them) and an overall fit indicator.
  3. No information hidden by the candidate's privacy settings is shown.

#### US-46: Set minimum qualification thresholds
**As an** Employer, **I want** to set minimum qualifications for a job **so that** candidates below them are filtered out automatically.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-92
- **Acceptance Criteria**
  1. For each job, I can set minimums (e.g. education level, years of experience, required skills).
  2. Candidates who don't meet them are excluded from my recommendations and shortlist.
  3. The threshold applies only to my job and does not change the platform-wide threshold.

#### US-47: Search the candidate database
**As an** Employer, **I want** to search candidates with advanced filters **so that** I can find people beyond the automatic recommendations.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-93, FR-94
- **Acceptance Criteria**
  1. I can filter candidates by skills, education, training, experience, location and availability.
  2. Only candidates with public profiles appear (FR-94).
  3. Contact details are hidden unless the candidate's settings allow showing them.
  4. Candidate searches are recorded as employer activity (FR-117).

#### US-48: Save candidates to a talent pool
**As an** Employer, **I want** to save promising candidates to a talent pool **so that** I can contact them for future openings.
- **Priority:** Must · **Context:** Matching & Recommendation · **SRS:** FR-96
- **Acceptance Criteria**
  1. I can add or remove a candidate to/from my talent pool from any candidate list or profile.
  2. My talent pool is visible only to my company.
  3. **When** a candidate makes their profile private or deletes their account, **then** they are removed from my talent pool automatically.

---

### E9: Partner Job Site Integration

#### US-49: Register a partner job site
**As a** Partner Job Site, **I want** to register and be onboarded on the platform **so that** my jobs can reach more job seekers.
- **Priority:** Must · **Context:** Partner Integration · **SRS:** FR-22, FR-97
- **Acceptance Criteria**
  1. A partner can submit a registration (organization name, website, technical contact).
  2. **Given** the partner is one recommended by MoL/PEF, **when** an administrator approves it, **then** the partner becomes active (FR-97).
  3. The partner receives the standard job schema and onboarding guide.

#### US-50: Configure data mapping to the standard schema
**As a** Partner Job Site, **I want** to map my job fields to the platform's standard schema **so that** my jobs are imported correctly.
- **Priority:** Must · **Context:** Partner Integration · **SRS:** FR-25, FR-56
- **Acceptance Criteria**
  1. I can see the platform's standard job schema (based on Schema.org JobPosting) with field descriptions and validation rules.
  2. I can map each of my fields to a standard field and save the mapping.
  3. Required standard fields that are not mapped are flagged before the mapping can be activated.
  4. ⚠️ *Open question:* the push API (FR-24) and pull model (FR-100) are SHOULD. The Phase 1 delivery channel for partner jobs must be confirmed (e.g. file import).

#### US-51: Partner source attribution on imported jobs
**As a** Job Seeker, **I want** to see which site a job came from, with a link to the original advert **so that** I know the source and can apply there if needed.
- **Priority:** Must · **Context:** Partner Integration, Job Posting · **SRS:** FR-30
- **Acceptance Criteria**
  1. Every imported job is automatically tagged with its source, e.g. "Source: samplejobsite.ps".
  2. The job shows a **backlink** to the original advertisement.
  3. Imported jobs follow the same lifecycle, search and matching rules as directly posted jobs.

---

### E10: Administration & Moderation

#### US-52: Manage user accounts
**As an** Administrator, **I want** to view, approve, ban, deactivate and monitor user accounts **so that** the platform stays safe and well managed.
- **Priority:** Must · **Context:** Back-Office & Moderation · **SRS:** FR-37, FR-38, FR-39
- **Acceptance Criteria**
  1. I can search and view job seekers and employers, with their account status.
  2. I can approve, ban or deactivate an account (with a reason) and reset credentials.
  3. I can add and manage core entities: job seekers, employers and job offerings (FR-38).
  4. **When** I ban or deactivate an account, **then** the user cannot log in, and their profile or jobs are hidden.

#### US-53: Help users with account recovery and technical issues
**As an** Administrator, **I want** tools to help users recover their accounts and solve technical issues **so that** users aren't locked out.
- **Priority:** Must · **Context:** Back-Office & Moderation, Identity & Access · **SRS:** FR-40
- **Acceptance Criteria**
  1. I can trigger a password reset or account unlock for a verified user.
  2. I can view a user's recent login and lockout history to diagnose issues.
  3. Every recovery action is recorded in the audit log.

#### US-54: Admin audit log
**As an** Administrator, **I want** every administrative action to be logged **so that** there is accountability and security.
- **Priority:** Must · **Context:** Back-Office & Moderation · **SRS:** FR-41, FR-53
- **Acceptance Criteria**
  1. Every admin action records: who, what, target, when, and the reason (where given).
  2. Audit entries cannot be edited or deleted, even by administrators.
  3. I can search and filter the audit log by admin, action type, target and date.

#### US-55: Manage system settings
**As an** Administrator, **I want** to define and update system settings **so that** the platform can be configured without code changes.
- **Priority:** Must · **Context:** Back-Office & Moderation · **SRS:** FR-42, NFR-103
- **Acceptance Criteria**
  1. I can view and update configurable settings (e.g. session timeout, OTP expiry, notification limits).
  2. Changes take effect without a code deployment.
  3. Every change is audited, showing the old and new values.

#### US-56: Manage taxonomies and reference data
**As an** Administrator, **I want** to manage the skills list, occupations catalog, training programs and other reference values **so that** matching uses accurate, standard terms.
- **Priority:** Must · **Context:** Skills & Occupation Taxonomy · **SRS:** FR-43, FR-44
- **Acceptance Criteria**
  1. I can view, add, edit and retire skills, occupations, training programs and other reference values, with Arabic and English labels.
  2. Retired items are not offered for new selection, but existing profiles and jobs that use them are flagged, not broken.
  3. Every change creates a new taxonomy version and is audited, and matching data is updated (`TaxonomyUpdated`).
  4. I can import or export reference files (e.g. CSV) (FR-43).

#### US-57: Moderate job postings
**As an** Administrator, **I want** to oversee job postings and suspend or remove inappropriate ones **so that** job seekers are protected.
- **Priority:** Must · **Context:** Back-Office & Moderation, Job Posting · **SRS:** FR-45, NFR-147, NFR-161
- **Acceptance Criteria**
  1. I can view active and inactive postings and their change history.
  2. I can **suspend** or **remove** a posting that violates platform policy, with a mandatory reason.
  3. **When** I suspend a job, **then** its status becomes **Suspended**, it disappears from search and recommendations right away, and the employer is notified with the reason. The employer cannot resume it; only moderation can reinstate it.
  4. Every moderation action is audited.

#### US-58: Download platform statistics reports
**As an** Administrator, **I want** to download reports on postings, registrations, searches and interactions **so that** MoL/PEF can monitor the platform.
- **Priority:** Must · **Context:** Back-Office & Moderation · **SRS:** FR-46
- **Acceptance Criteria**
  1. Available reports:
     - job postings by **sector, region and industry**
     - user registrations
     - **top searches** by job seekers and employers
     - user interactions with job offers
     - overall system metrics
  2. Each report can be filtered by date range and downloaded (at least CSV/Excel).
  3. Only authorized admin roles can access reports.
  4. *Note:* the full custom report builder and BI integration (FR-135–142) are Phase 2.

#### US-59: Configure the matching threshold and weights
**As a** Matching Policy Owner, **I want** to set the minimum match threshold and the importance of each matching factor **so that** MoL controls what counts as a good match.
- **Priority:** Must · **Context:** Matching & Recommendation (command from Back-Office) · **SRS:** FR-75, FR-78
- **Acceptance Criteria**
  1. I can set the platform-wide minimum match threshold (e.g. 60%).
  2. I can adjust the weight of each factor: skills, education, training, location, experience and salary.
  3. **When** I save, **then** the new settings apply to new rankings, and existing matches are recalculated in the background.
  4. Every change is versioned and audited, and I can roll back to a previous version.

#### US-60: Manage roles and permissions
**As an** Administrator, **I want** to manage user roles and permissions **so that** each person sees only what they are allowed to.
- **Priority:** Must · **Context:** Identity & Access · **SRS:** FR-51, §4.1 (Administrators: users/roles/permissions management), NFR-24, NFR-144
- **Acceptance Criteria**
  1. I can create and edit roles (e.g. Verification Officer, Content Editor, Matching Policy Owner) and assign permissions.
  2. I can assign roles to admin users.
  3. Permission changes take effect at the user's next request.
  4. Every change is audited.

#### US-61: Live login dashboard *(needs confirmation)*
**As an** Administrator, **I want** a live dashboard showing current logins, the number of current logins and the last sessions, with links to those users' profiles **so that** I can monitor platform use.
- **Priority:** Deferred (out of Phase 1) · **Context:** Back-Office & Moderation, Activity Tracking · **SRS:** FR-119
- **Acceptance Criteria**
  1. The dashboard shows the number of users currently logged in and a list of current sessions.
  2. It shows the last sessions, each with a link to the user's profile.
  3. Data refreshes automatically (near real-time).
- ⚠️ FR-119 uses lowercase "should" and no SHALL/SHOULD keyword, so its phase is unclear. Confirm with MoL.
- **Decision 2026-11-30 (gate G0, G-EV-07):** out of Phase 1 until MoL confirms FR-119. If confirmed, Identity & Access exposes a `SessionReader` read by Back-Office (no new event).

---

### E11: Authentication & Account Security

#### US-62: Log in securely
**As a** registered user, **I want** to log in with my username and password, with email verification and an optional second factor **so that** my account is secure.
- **Priority:** Must · **Context:** Identity & Access · **SRS:** FR-49, NFR-22, NFR-28
- **Acceptance Criteria**
  1. I can log in with my username (email or mobile) and password.
  2. My email address must be verified through a link before email-based features are used.
  3. I can turn on multi-factor authentication (MFA). For **administrators, MFA is mandatory** (NFR-22).
  4. Login supports OAuth 2.0 / OpenID Connect standards (NFR-28).

#### US-63: Strong password policy
**As an** Administrator, **I want** a strong, configurable password policy **so that** accounts are hard to break into.
- **Priority:** Must · **Context:** Identity & Access · **SRS:** FR-50, NFR-23
- **Acceptance Criteria**
  1. Passwords must meet configurable rules (minimum length, character types).
  2. The password field shows the rules and a strength indicator while typing.
  3. Rule changes apply to new passwords and password changes.

#### US-64: Session timeout
**As a** registered user, **I want** my session to end after a period of inactivity **so that** no one else can use my account on a shared device.
- **Priority:** Must · **Context:** Identity & Access · **SRS:** FR-52, NFR-27
- **Acceptance Criteria**
  1. My session expires after the configured inactivity timeout.
  2. I see a warning shortly before the timeout and can extend my session.
  3. Unsaved form data is kept where possible after I log in again.

#### US-65: Reset my password and stay protected from lockout abuse
**As a** registered user, **I want** to reset my password by SMS, and **as the account owner I want** my account locked after repeated failed logins **so that** I can recover access and my account is protected.
- **Priority:** Must · **Context:** Identity & Access · **SRS:** FR-156, NFR-26
- **Acceptance Criteria**
  1. I can request a password reset and receive an SMS code at my registered mobile number.
  2. The code expires after a set time and can be used only once.
  3. After the configured number of failed login attempts, my account is locked temporarily and I am notified.
  4. The response does not reveal whether an account exists for a given email or mobile number.

#### US-66: Access logs for security monitoring
**As an** Administrator, **I want** detailed access logs **so that** suspicious activity can be detected and investigated.
- **Priority:** Must · **Context:** Identity & Access · **SRS:** FR-53, NFR-25, NFR-43
- **Acceptance Criteria**
  1. Every login, logout, failed login, lockout and permission denial is logged with the time, user and source.
  2. Logs are searchable by authorized administrators and cannot be changed.
  3. Passwords and OTP codes never appear in the logs.

---

### E12: Notifications

#### US-67: Email notifications with templates
**As a** registered user, **I want** email notifications for important events **so that** I don't miss anything, **and as an** Administrator **I want** to manage the email templates.
- **Priority:** Must · **Context:** Notification · **SRS:** FR-143, FR-144, FR-148
- **Acceptance Criteria**
  1. Emails are sent for important events (e.g. activation, verification result, new matches, shortlist ready, job expiry, saved-search alerts).
  2. Administrators can edit templates with dynamic content (e.g. name, job title, link), in Arabic and English.
  3. Every marketing or digest email has an unsubscribe link (anti-spam compliance, FR-148).

#### US-68: Set my notification preferences
**As a** registered user, **I want** to choose which notifications I receive, by which channel and how often **so that** I'm not overwhelmed.
- **Priority:** Must · **Context:** Notification · **SRS:** FR-145, FR-146, FR-153
- **Acceptance Criteria**
  1. For each notification type, I can turn email and in-app on or off.
  2. For email I can choose **immediate** or **digest**.
  3. Essential security messages (e.g. password reset) cannot be turned off.

#### US-69: In-app notification center
**As a** registered user, **I want** an in-app notification center with real-time alerts and history **so that** I can see and act on updates.
- **Priority:** Must · **Context:** Notification · **SRS:** FR-149, FR-150, FR-152, FR-154, FR-155
- **Acceptance Criteria**
  1. New notifications appear in real time with an unread counter (FR-150).
  2. Different notification types have distinct visual indicators (FR-154).
  3. I can see past notifications (history) (FR-152).
  4. I can mark notifications as read, delete them, or act on them directly (e.g. "View job") (FR-155).

#### US-70: Essential SMS notifications with opt-in
**As a** registered user, **I want** SMS only for essential, time-sensitive messages and only if I opt in **so that** I'm not spammed.
- **Priority:** Must · **Context:** Notification · **SRS:** FR-156, FR-157, FR-158, FR-160
- **Acceptance Criteria**
  1. Essential SMS (registration code, employer registration, password reset) are always sent to verify identity (FR-156).
  2. Other SMS are sent only if I have opted in and confirmed my mobile number (FR-157).
  3. SMS is limited to essential communications (FR-158).
  4. SMS content and sending follow telecom regulations (e.g. sender ID, opt-out) (FR-160).

#### US-71: Notification delivery logs
**As an** Administrator, **I want** all email and SMS notifications logged with their delivery status **so that** I can troubleshoot delivery problems.
- **Priority:** Must · **Context:** Notification · **SRS:** FR-147, FR-159
- **Acceptance Criteria**
  1. Every email and SMS is logged with: recipient (masked), type, time and delivery status (sent, delivered, failed).
  2. I can search the logs by user, type, status and date.
  3. Failed deliveries are retried according to configuration, and the final failure is visible.

---

### E13: Content, News & Help Center

#### US-72: Publish news and announcements
**As a** Content Editor, **I want** to create, edit and publish news articles and announcements with rich content **so that** users stay informed.
- **Priority:** Must · **Context:** Content · **SRS:** FR-161, FR-162, FR-163, FR-164
- **Acceptance Criteria**
  1. I can create, edit, save as draft, publish and unpublish articles.
  2. The editor supports rich text, images and embedded media (FR-163).
  3. I can assign categories and tags (FR-164).
  4. Articles support Arabic and English versions.

#### US-73: Relevant news on my dashboard
**As a** Job Seeker or Employer, **I want** to see news relevant to my profile on my dashboard **so that** I get useful updates without searching.
- **Priority:** Must · **Context:** Content · **SRS:** FR-165
- **Acceptance Criteria**
  1. My dashboard shows recent news filtered by my role and profile (e.g. sector, location).
  2. **Given** there is no relevant news, **then** general platform news is shown instead.

#### US-74: Search the news archive
**As a** user, **I want** to search past news and updates **so that** I can find earlier announcements.
- **Priority:** Must · **Context:** Content · **SRS:** FR-166
- **Acceptance Criteria**
  1. Past articles stay available in an archive.
  2. I can search the archive by keyword, category, tag and date.

#### US-75: FAQ and help center, including labor laws and contract types
**As a** user, **I want** a searchable FAQ and help center, organized by topic and role, that includes labor laws, regulations and contract types **so that** I can find answers myself.
- **Priority:** Must · **Context:** Content · **SRS:** FR-167, FR-168, FR-169
- **Acceptance Criteria**
  1. The help center includes FAQs plus a list of **laws, regulations and contract-type regulations** (FR-167).
  2. Content is organized by topic and by user role (job seeker, employer, partner) (FR-168).
  3. I can search help content by keyword in Arabic and English (FR-169).

#### US-76: Context-sensitive help
**As a** user, **I want** help that relates to the page or field I'm on **so that** I can get unstuck quickly.
- **Priority:** Must · **Context:** Content · **SRS:** FR-170, NFR-77
- **Acceptance Criteria**
  1. Key pages and complex form fields have a help icon or tooltip with relevant guidance.
  2. Help opens without losing what I have entered.

#### US-77: Update help content
**As a** Content Editor, **I want** to update help content as the system changes **so that** help stays accurate.
- **Priority:** Must · **Context:** Content · **SRS:** FR-171
- **Acceptance Criteria**
  1. I can create, edit and retire FAQ and help articles without a code deployment.
  2. Each article shows when it was last updated.

#### US-78: Rate help content
**As a** user, **I want** to say whether a help article was useful **so that** the help center gets better.
- **Priority:** Must · **Context:** Content · **SRS:** FR-172
- **Acceptance Criteria**
  1. Each help article has a "Was this helpful? Yes / No" control with an optional comment.
  2. Content Editors can see feedback results for each article.

#### US-79: Guided tours and multimedia tutorials
**As a** new user, **I want** a guided tour and video tutorials **so that** I learn how to use the platform quickly.
- **Priority:** Must · **Context:** Content · **SRS:** FR-173, FR-174, NFR-94
- **Acceptance Criteria**
  1. New job seekers and employers are offered a guided tour on first login. They can skip it and replay it later.
  2. The help center supports videos and interactive guides (FR-174).
  3. Videos have captions or transcripts (accessibility, NFR-82).

---

### E14: Activity Tracking & Data Retention

#### US-80: Track job seeker and employer activity
**As an** Administrator, **I want** user activities to be recorded **so that** we can analyze platform use and improve recommendations.
- **Priority:** Must · **Context:** Activity Tracking · **SRS:** FR-115, FR-116, FR-117
- **Acceptance Criteria**
  1. Job seeker activities are recorded: profile views, job searches, job views, saved jobs, applications and other interactions (FR-116).
  2. Employer activities are recorded: job postings and candidate searches (FR-117).
  3. Records hold IDs and activity type, not unnecessary personal data (NFR-39).
  4. Relevant activities feed the recommendations as behavior signals (FR-87).

#### US-81: Apply data retention to activity logs
**As an** Administrator, **I want** activity logs kept only as long as regulations allow **so that** the platform complies with data protection law.
- **Priority:** Must · **Context:** Activity Tracking · **SRS:** FR-118, NFR-41
- **Acceptance Criteria**
  1. A configurable retention period is defined for each activity type.
  2. Logs older than their retention period are deleted or anonymized automatically.
  3. Each purge run is recorded (date, number of records) for compliance evidence.

---

### E15: Job Applications

> **Scope:** confirmed for Phase 1 on 2026-11-28 (Q-SCOPE-01). The SRS implies applications (§4.1, NFR-08) but has no FR, so these stories define the behavior.

#### US-82: Apply to a job
**As a** Job Seeker, **I want** to apply to a job on the platform **so that** the employer receives my profile.
- **Priority:** Must · **Context:** Application Tracking · **SRS:** §4.1, NFR-08
- **Acceptance Criteria**
  1. **When** I click *Apply* on an active job, **then** my current profile (and CV, if uploaded) is submitted to the employer.
  2. I cannot apply twice to the same job.
  3. I receive a confirmation, and the employer is notified.
  4. **Given** a partner-imported job, **then** I am redirected to the original advert instead (FR-30), unless MoL/PEF decide otherwise.
  5. The system handles at least 100 applications per minute at peak (NFR-08).

#### US-83: Track my applications
**As a** Job Seeker, **I want** a dashboard showing the status of my applications **so that** I know where I stand.
- **Priority:** Must · **Context:** Application Tracking · **SRS:** §4.1 (Job Seeker: "Dashboard for tracking applications")
- **Acceptance Criteria**
  1. I see each application with the job, employer, date and current status.
  2. I am notified when the status changes.

#### US-84: Manage applications as an employer
**As an** Employer, **I want** to review applications and move them through stages **so that** I can manage recruitment.
- **Priority:** Must · **Context:** Application Tracking · **SRS:** §4.1 (Employer: "Recruitment workflow management interface")
- **Acceptance Criteria**
  1. I see all applications for each of my jobs.
  2. I can move an application through stages (e.g. Viewed → Shortlisted → Hired / Rejected).
  3. Marking a candidate as **Hired** records the outcome (needed for matching feedback, and for Phase 2 statistics FR-126).

---

## 5. Traceability Matrix (Phase 1 SHALL FRs → Stories)

| SRS requirement(s) | Story |
|---|---|
| FR-01, FR-03 (L1) | US-05 |
| FR-02 | US-06 |
| FR-03 (L2), FR-06 | US-07 |
| FR-03 (L3) | US-08 |
| FR-04 | US-09 |
| FR-05, FR-79–82 | US-10 |
| FR-83, FR-84 | US-11 |
| FR-07 | US-13 |
| FR-08 | US-12 |
| FR-09 | US-14 |
| FR-10 | US-15, US-16 |
| FR-11 | US-17 |
| FR-12 | US-18 |
| FR-13 | US-28 |
| FR-14 | US-29 |
| FR-15 | US-30 |
| FR-16 | US-31 |
| FR-17 | US-32 |
| FR-18, FR-19 | US-33, US-34 |
| FR-20 | US-35, US-44 |
| FR-21 | US-34 |
| FR-22, FR-97 | US-49 |
| FR-25 | US-50 |
| FR-30 | US-51 |
| FR-37, FR-38, FR-39 | US-52 |
| FR-40 | US-31, US-53 |
| FR-41 | US-54 |
| FR-42 | US-55 |
| FR-43, FR-44 | US-56 |
| FR-45 | US-57 |
| FR-46 | US-58 |
| FR-49 | US-62 |
| FR-50 | US-63 |
| FR-51 | US-60 |
| FR-52 | US-64 |
| FR-53 | US-54, US-66 |
| FR-54, FR-55 | US-36, US-40 |
| FR-56 | US-37 |
| FR-57 | US-39 |
| FR-58 | US-40 |
| FR-59, FR-60 | US-19, US-20 |
| FR-61 | US-21 |
| FR-62 | US-20 |
| FR-63 | US-22 |
| FR-64 | US-23 |
| FR-65 | US-24 |
| FR-66 | US-23, US-24 |
| FR-67, FR-68 | US-41 |
| FR-69 | US-42 |
| FR-70, FR-71, FR-76, FR-77 | US-25, US-43 |
| FR-72 | US-44 |
| FR-73, FR-74 | US-21, US-25, US-38 |
| FR-75 | US-25, US-43, US-59 |
| FR-78 | US-59 |
| FR-85, FR-87, FR-88, FR-89 | US-25 |
| FR-86, FR-90, FR-91 | US-43, US-45 |
| FR-92 | US-46 |
| FR-93 | US-47 |
| FR-94 | US-15, US-27, US-43, US-47 |
| FR-95 | US-45 |
| FR-96 | US-48 |
| FR-115, FR-116, FR-117 | US-80 |
| FR-118 | US-81 |
| FR-119 *(phase unclear)* | US-61 |
| FR-143, FR-144, FR-148 | US-67 |
| FR-145, FR-146, FR-153 | US-68 |
| FR-147, FR-159 | US-71 |
| FR-149, FR-150, FR-152, FR-154, FR-155 | US-69 |
| FR-151 | US-26 |
| FR-156, FR-157, FR-158, FR-160 | US-70 (+ US-06, US-29, US-65) |
| FR-161–164 | US-72 |
| FR-165 | US-73 |
| FR-166 | US-74 |
| FR-167–169 | US-75 |
| FR-170 | US-76 |
| FR-171 | US-77 |
| FR-172 | US-78 |
| FR-173, FR-174 | US-79 |
| §4.1 Guest User | US-01, US-02, US-03 |
| §4.1 All UIs (homepage, SEO) | US-04, US-01 |
| §4.1 Applications / recruitment workflow, NFR-08 | US-82 – US-84 |

**Coverage:** every Phase 1 SHALL FR (FR-01 to FR-174) is covered by at least one story. Note that **FR-47 and FR-48 are missing from the SRS** itself: the numbers are listed with no text.

---

## 6. Story Count by Role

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

## 7. Out of Scope for Phase 1 (SHOULD, no stories)

| Area | SRS | Main role affected |
|---|---|---|
| Partner API keys, push API, sandbox, sync, dashboards, logs | FR-23–24, FR-26–29, FR-31–36, FR-98–103 | Partner Job Site |
| Government database integration (credentials, identity) | FR-104–109 | Administrator, Employer |
| API framework (REST, OAuth for partners, versioning) | FR-110–114 | Partner developers |
| Employment statistics & labor-market analytics | FR-120–127 | **Government Official / Policy Maker** |
| System performance metrics dashboards | FR-128–134 | Administrator |
| Custom report builder / Power BI integration | FR-135–142 | Administrator, Government Official |

---

## 8. Open Questions for MoL / PEF (raised while writing stories)

1. ~~**Applications (US-82–84):** are applications in Phase 1?~~ **Answered 2026-11-28: yes.** A matching set of FRs should still be added to the SRS.
2. **Automatic employer verification (US-30):** FR-15 is SHALL, but government database integration (FR-104) is SHOULD. Which registry is available in Phase 1?
3. **Partner job delivery (US-50):** how do partner jobs reach the platform in Phase 1 if the push and pull APIs are Phase 2?
4. **FR-119 live login dashboard (US-61):** deferred at G0 (2026-11-30) until MoL confirms.
5. **Missing FR-47 and FR-48:** were requirements removed by mistake?
6. **Targeted job visibility (US-39):** FR-57 mentions "targeted" posts. Who can be targeted (region, skill group, PEF programs)?
7. **Gender field on job postings (US-36, US-27):** what are the rules for gender-specific jobs under Palestinian labor law (NFR-118, NFR-158)?
