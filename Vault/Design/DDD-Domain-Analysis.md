# DDD Domain Analysis: AI-Driven Job Matching Platform (Palestine)

> **Source:** *Annex A – Detailed Software Requirements Specification (SRS)*, v1.0 Draft, 19 May 2025 (MoL / PEF / Enabel)
> **Purpose:** Break the SRS scope into a Domain-Driven Design (DDD) problem space. The analysis names the subdomains, classifies each one as **Core**, **Supporting** or **Generic**, and explains the reason for each classification using the SRS's own requirements (FR / NFR IDs).

---

## 1. A quick note on terms

In DDD, the whole problem area is **one Domain**. That domain is broken into **Subdomains**, and each subdomain is one of three types:

| Type | What it means | How to tell | Build strategy |
|---|---|---|---|
| **Core Subdomain** | The reason the system exists. It is what makes the platform valuable and different from the alternatives. | Hard to get right, changes often, is the organization's strategic differentiator, and can't be bought off the shelf | **Build in-house** with the strongest team. Invest in the domain model, experiments and quality. |
| **Supporting Subdomain** | Specific to this business and needed for the core to work, but **not a differentiator** on its own | Domain-specific rules, moderate complexity, mostly CRUD and workflow, and no product on the market fits exactly | **Build**, more simply (it can be outsourced or use a simpler architecture) |
| **Generic Subdomain** | A problem that many organizations share and that is already solved | Not specific to job matching, with mature products or open-source tools available | **Buy, adopt OSS, or use SaaS.** Do not reinvent it. |

> Note: "competitive advantage" usually means market competition. **This platform is a government (public-sector) system.** Here the equivalent is the **mission differentiator**: the question is *"Why are MoL/PEF building this themselves instead of relying on the existing job portals (e.g. jobs.ps)?"* Whatever answers that question is the core.

---

## 2. The Domain

**Domain: Public Employment Services / Labor-Market Job Matching**

The SRS (§1.1, §1.4) gives three goals:
1. Improve **labor market efficiency** by integrating real-time data from many job sources
2. **Standardize job postings** (Schema.org JobPosting, FR-56)
3. **Help youth (15–29) find employment**, including vulnerable groups, people with disabilities and young women (§2.3)

Long term, the platform is planned as the **core component of the future Labor Market Information System (LMIS)** (§1.4, §2.1).

So the domain is not just a "job board". It is **matchmaking between labor supply (job seekers) and labor demand (employers)**, plus **labor-market intelligence** for government policy-making.

---

## 3. Subdomain map (summary)

| # | Subdomain | Type | Main SRS references | Phase (SHALL / SHOULD) | Strategy |
|---|---|---|---|---|---|
| 1 | **Matching & Recommendation** | 🟥 **Core** | FR-70–78, FR-85–96, FR-63, FR-151 | Phase 1 (SHALL) | Build in-house |
| 2 | **CV & Job Posting Analysis** (CV/Job parsing, skill normalization, semantic NLP) | 🟥 **Core** | FR-05, FR-73–74, FR-79–84, FR-61 | Phase 1 (SHALL) | Build the domain logic; NLP primitives can be bought |
| 3 | **Employment Statistics & Labor Market Information** | 🟨 Supporting → 🟥 Core (future) | FR-120–127 | Phase 2 (SHOULD) | Build. Becomes strategic once the LMIS exists. |
| 4 | **Job Seeker Profile Management** | 🟨 Supporting | FR-01–12 | Phase 1 | Build |
| 5 | **Employer Management & Verification** | 🟨 Supporting | FR-13–21 | Phase 1 | Build |
| 6 | **Job Posting Management** | 🟨 Supporting | FR-54–58, FR-67–69 | Phase 1 | Build |
| 7 | **Job Discovery (Search & Saved Jobs)** | 🟨 Supporting | FR-59–66, §4.1 Guest | Phase 1 | Build on a search engine (OpenSearch/Elastic) |
| 8 | **External Job Source Integration** (Partner portals) | 🟨 Supporting | FR-22–36, FR-97–103 | Mixed: FR-22, 25, 30 SHALL; most SHOULD | Build an Anti-Corruption Layer |
| 9 | **Skills & Occupation Taxonomy (Reference Data)** | 🟨 Supporting | FR-43–44, FR-56, FR-82 | Phase 1 | Build on standards (ESCO/ISCO/O*NET) |
| 10 | **Government Data Verification** | 🟨 Supporting | FR-15–16, FR-104–109 | Mostly Phase 2 (SHOULD); employer verification is SHALL | Build adapters (ACL) |
| 11 | **User Activity & Behavior Tracking** | 🟨 Supporting | FR-115–118, ERD "Job Seeker Behavior Log" | Phase 1 | Build the event capture. Storage can be generic. |
| 12 | **Platform Administration & Moderation** | 🟨 Supporting | FR-37–46, NFR-147 | Phase 1 | Build |
| 13 | **Identity & Access Management** | 🟩 Generic | FR-49–53, FR-02, FR-14, NFR-22–28 | Phase 1 | Buy/OSS (Keycloak, Auth0, etc.) |
| 14 | **Notifications** (Email / SMS / In-app) | 🟩 Generic | FR-143–160 | Phase 1 | SaaS/OSS (SMTP provider, SMS gateway, Novu, etc.) |
| 15 | **Content Management** (News, FAQ, Help Center) | 🟩 Generic | FR-161–174 | Phase 1 | Headless CMS (Strapi, Directus, etc.) |
| 16 | **Reporting / BI Tooling** (report builder, scheduling, export) | 🟩 Generic | FR-135–142, FR-128–134 | Phase 2 | BI tool (Superset, Metabase, Power BI) |
| 17 | **Document & File Storage** | 🟩 Generic | FR-04, FR-12, FR-19, FR-21 | Phase 1 | Object storage (S3/MinIO) |
| 18 | **Audit, Logging & Observability** | 🟩 Generic | FR-41, FR-53, NFR-43–45, NFR-132–137 | Phase 1 | ELK/Loki, Prometheus/Grafana |
| 19 | **Localization & i18n** (Arabic/English, RTL, Hijri) | 🟩 Generic | NFR-85–91, NFR-157, §6.2 | Phase 1 | i18n frameworks |
| 20 | **API Gateway & Partner Key Management** | 🟩 Generic | FR-23, FR-110–114, NFR-48 | Phase 2 (SHOULD) | API gateway (Kong, APISIX, etc.) |
| 21 | **Machine Translation** | 🟩 Generic | AI Engine diagram (App. A) | Phase 1 | Cloud/OSS MT service |

---

## 4. Core Subdomains (detailed reasoning)

### 4.1 🟥 Matching & Recommendation

**What it covers**
- Match score computation from skill overlap, education, training, location, experience range and salary range (FR-71)
- **Two-way matching**: jobs ranked for each job seeker, and job seekers ranked for each job (FR-77)
- Top-N candidate shortlists, e.g. the top 100 (FR-72)
- An admin-configurable **minimum match threshold**, e.g. 60% (FR-75), and **factor weights** (FR-78)
- Collaborative filtering based on behavior (FR-87), content-based filtering (FR-88), and preference constraints (FR-89)
- Strengths/gaps explanation for each candidate (FR-91), employer qualification thresholds (FR-92), and respect for privacy settings (FR-94)
- Weekly recommendations (FR-151) and AI recommendations on the logged-in search page (FR-63)

**Why it is Core**
1. **It is the platform's identity.** The product is literally called the *"AI-Driven Job Matching Platform"*. Jobs are already listed on portals like jobs.ps. **What only this platform does is aggregate them and then intelligently match them.** That is why MoL is building it.
2. **It has the highest complexity and uncertainty.** Appendix B ("Issues List") says *"AI Algorithm Selection: specific algorithms… training data requirements"* is still **unresolved**. Areas this uncertain need continuous experimentation, which is a classic core trait.
3. **It holds domain policy, not just tech.** The admin-tuned threshold and weights (FR-75, FR-78) mean the business itself decides what counts as a "good match". That rule changes over time and is a policy decision, e.g. giving vulnerable youth more chances.
4. **Its quality determines the mission outcome.** Employment and labor-market efficiency improve only when the matches are good. A weak match engine means the whole platform fails, even if every other part works.
5. **It has strict performance requirements.** NFR-03 requires matching in ≤ 5 s and NFR-04 covers bulk candidate matching. That calls for deliberate design.
6. **There is no off-the-shelf fit.** It needs Arabic + English, the Palestinian context (geographic fragmentation per NFR-162, gender sensitivity per NFR-158), and a youth focus. A generic product won't meet these.

**Main domain concepts (ubiquitous language):** `MatchScore`, `MatchCriteria`, `MatchingWeights`, `MatchThreshold`, `Shortlist`, `Recommendation`, `JobRequirementProfile`, `SeekerMatchingProfile`, `SkillGap`, `FitInsight`

---

### 4.2 🟥 CV & Job Posting Analysis

**What it covers**
- AI CV parsing (PDF/DOCX/TXT) that extracts personal details, education, experience, skills, certifications and achievements (FR-04, FR-05, FR-79, FR-80)
- **Arabic + English** parsing (FR-81)
- **Skill identification and standardization** (FR-82), which maps free-text skills to the taxonomy
- **Confidence scores** with highlighting of low-confidence fields (FR-83), and job seeker review/correction (FR-84)
- Job description parsing with keyword and semantic analysis (FR-74). The AI diagram shows this as the "Job Posting Parser".
- Semantic understanding beyond keyword matching (FR-73) and semantic search intent (FR-61)
- Building the **Job Requirement Profile** and **Seeker Matching Profile** (called "Job Posting / Job Seeker Information Vector" in the AI Engine Component Diagram)

**Why it is Core** (and why it is kept separate from Matching)
1. **Matching quality is capped by the quality of the matching profiles.** If the skill data is wrong, the matching will be wrong too. This is the key input to the core.
2. **Arabic NLP for CVs in the local labor-market context** is not a solved problem. Arabic dialects (§6.2), mixed-language CVs and local degree and institution names all need domain-specific work.
3. **Skill normalization is domain knowledge.** Deciding that "MS Excel", "spreadsheets" and "Excel advanced" are the same skill depends on the taxonomy and labor-market expertise, not just tech.
4. **Its lifecycle differs from Matching.** Parsing models and matching models evolve independently, so a separate bounded context gives cleaner ownership.

**Build vs buy nuance:** Low-level NLP primitives such as OCR, tokenization, embedding models and LLMs can be **bought or used as OSS** (they are generic). The **domain layer must be built in-house**: skill normalization rules, extraction-to-profile mapping, confidence policy and Arabic labor-market vocabulary.

**Main concepts:** `ParsedResume`, `ExtractedField`, `ConfidenceScore`, `NormalizedSkill`, `SkillMention`, `JobRequirementProfile`, `SeekerMatchingProfile` (the embedding/vector inside it is an implementation detail)

---

### 4.3 🟨→🟥 Employment Statistics & Labor Market Information (strategic, future core)

**What it covers:** employment statistics and trends (FR-120, 121), industry analytics (FR-122), **skill demand trends** (FR-123), geographic distribution (FR-124), salary analytics (FR-125), **employment outcome tracking** (FR-126), and periodic government reports (FR-127)

**Why it is Supporting now and Core in the future**
- **In Phase 1 it is Supporting.** Every requirement is **SHOULD** (Phase 2), and the immediate Phase 1 value comes from matching.
- **It is strategically Core because of the LMIS goal.** §1.4 says the platform is the *core component of the future LMIS* and §2.3 lists "Government Officials: policy makers and labor market analysts" as a user class. When the system grows into an LMIS, **labor-market insight will be the main value delivered to the government.** That will be the reason the system exists beyond basic matching.
- **Design implication:** Even in Phase 1, domain events should be emitted cleanly (JobPosted, MatchGenerated, ApplicationSubmitted, SeekerHired, and so on). Otherwise there will be no historical data to analyze in Phase 2. Do not confuse this with **generic BI tooling** (§6.4). The *metrics and their meaning* (domain) are separate from the *dashboard and report builder* (tool).

---

## 5. Supporting Subdomains (detailed reasoning)

### 5.1 Job Seeker Profile Management
- **Scope:** Self-registration, multi-level onboarding (Level 1/2/3, FR-03), a stepwise profile builder (FR-06), preferences (FR-09), privacy and visibility controls (FR-10), a public profile URL/QR code (FR-11), supplementary documents (FR-12), and profile completion nudges (FR-08)
- **Why Supporting:** The data here is domain-specific: education, experience, skills, salary expectations and preferences. It is the **source of the Seeker Matching Profile** for the core. But the work itself is mostly forms and CRUD with progressive data capture, which is not a differentiator. Every job portal has profile management.
- **Why not Generic:** The profile structure and rules (onboarding levels, youth-specific fields, gender handling per NFR-158, privacy that the matching must respect per FR-94) are specific to this domain, so an off-the-shelf "user profile" product won't fit.

### 5.2 Employer Management & Verification
- **Scope:** Two-level registration (FR-13), OTP activation (FR-14), **automatic verification** against government databases using registration number, VAT and mobile (FR-15), a **manual MoL verification fallback** (FR-16), a **Verified Employer badge** (FR-17), company profile and logo (FR-18, 19), and the employer dashboard (FR-20)
- **Why Supporting:** The verification workflow has domain rules (auto → manual fallback → badge). **Trust** is important because it protects youth from fake jobs. It is still a fairly predictable, rule-based workflow and is not the differentiator.
- **Note:** The verification step uses **Government Data Verification** (§5.8) through an anti-corruption layer.

### 5.3 Job Posting Management
- **Scope:** A structured job form (FR-54, 55), standardized categories and skills with **Schema.org JobPosting compliance** (FR-56), editing, deadline extension and visibility (public/private/targeted, FR-57), expiry and renewal (FR-58), the status lifecycle `draft → active → paused → expired → archived` (FR-68), and status history (FR-69)
- **Why Supporting:** The `JobPosting` aggregate is the **source of the Job Requirement Profile** for the core and has clear lifecycle invariants. But the lifecycle and form are standard for a job board and not a differentiator.
- **DDD hint:** `JobPosting` is a strong **aggregate root** candidate. Status transitions should be enforced inside it and emitted as domain events (`JobPublished`, `JobExpired`, and so on) so that Matching and Analytics can react.

### 5.4 Job Discovery (Search, Filtering & Saved Jobs)
- **Scope:** Basic and advanced search (FR-59, 60), filters (location, salary, type, deadline, skills, sector, FR-62), relevance sorting (FR-63), favorites and the "Interested List" (FR-64, 66), saved searches with alerts (FR-65), and guest browsing (§4.1)
- **Why Supporting:** Search is needed and has domain-specific filters, but the **search technology itself is generic** (Elasticsearch/OpenSearch). The domain value comes from the semantic part (FR-61) and the AI ranking (FR-63), which are delegated to the **core** (Understanding + Matching). The Discovery context mainly handles the UX, filters and saved state.

### 5.5 External Job Source Integration (Partner Job Portals)
- **Scope:** Partner onboarding (FR-22), the push API (FR-24), **data mapping configuration** (FR-25), a sandbox (FR-26), error codes including duplicates (FR-27), submission logs (FR-28), job ID confirmation (FR-29), **source attribution and backlinks** (FR-30, 35), update sync (FR-31), the sync dashboard (FR-32), usage stats (FR-33), pull and push models (FR-100), scheduled and on-demand sync (FR-102), job-level audit (FR-36), and **at least 5 job sites** (§4.3)
- **Why Supporting:**
  - Aggregation is part of the mission ("real-time data integration", §1.1), so it matters a lot. **On its own, though, it is integration plumbing.** The value only appears once the aggregated jobs reach Matching.
  - It is **high in complexity** (different schemas, deduplication, sync conflicts), but that complexity is *technical integration complexity*, not *core domain differentiation*.
- **DDD pattern:** Use a classic **Anti-Corruption Layer (ACL)**. Each partner's model gets translated into our canonical `JobPosting` (the Schema.org-based **Published Language**). This keeps partner quirks out of the core model.

### 5.6 Skills & Occupation Taxonomy (Reference Data)
- **Scope:** Admin management of the skills list, occupations catalog, training programs and reference values (FR-43, 44), standardized categories (FR-56), and skill standardization targets (FR-82). The ERD shows `JobsCatalog` and `SkillSetList`, and the AI diagram shows the "Jobs Catalog" and "Skill List" stores.
- **Why Supporting:**
  - It is the **shared vocabulary** between job seekers, employers and the matching engine. Without it the matching profiles can't be compared, so matching **depends on it heavily**.
  - However, the taxonomy itself can come from **international standards** (ESCO, ISCO-08, O*NET), localized and extended for the Palestinian market. Maintaining it is mostly a curation and admin workflow, so it is not the differentiator.
- **DDD hint:** It is consumed by many contexts, so expose it as a **Shared Kernel** or an **Open Host Service** with versioning.

### 5.7 Government Data Verification
- **Scope:** Integration with government databases (FR-104), MoL/PEF existing systems (FR-105), educational credential verification (FR-106), identity verification (FR-107), audit of data exchanges (FR-108), privacy (FR-109), and automatic employer verification (FR-15)
- **Why Supporting:** The rules here (what counts as verified, what to do when verification fails) are domain-specific. But the main work is **adapters to external systems**, which isn't a differentiator. Most requirements are **SHOULD**.
- **DDD pattern:** **ACL / Conformist** toward the government systems. We can't change their models, so we translate them.

### 5.8 User Activity & Behavior Tracking
- **Scope:** Tracking job seeker activity such as views, searches, applications and interactions (FR-115, 116), employer activity (FR-117), retention policies (FR-118), and the ERD's *Job Seeker Behavior Log* and *Guest User Searches and Behavior Logs*
- **Why Supporting:**
  - **The "Behavior" dimension in the Seeker Matching Profile** (AI diagram) and **collaborative filtering** (FR-87) both depend on this data. It is a **direct input** to the core.
  - Capturing and storing events is technically simple (the storage is generic). The domain part is *which* events count as meaningful signals (`JobViewed`, `JobSaved`, `JobApplied`, `RecommendationDismissed`). That is why it is Supporting rather than Generic.

### 5.9 Platform Administration & Moderation
- **Scope:** User management (approve, ban, deactivate, FR-37–40), pending employer approval (FR-40), admin audit log (FR-41), system settings (FR-42), **job moderation**, i.e. suspending or removing inappropriate posts (FR-45), admin statistics (FR-46), content moderation (NFR-147, NFR-161), and political neutrality (NFR-159–160)
- **Why Supporting:** It is a back-office for MoL staff. The moderation policies are domain-specific (labor law per NFR-118, cultural and political sensitivities per §5.8), but the work is mostly CRUD and workflow. It is not the differentiator.

---

## 6. Generic Subdomains (detailed reasoning)

All of these are generic because **they work the same way in any domain (e-commerce, banking, healthcare)**, and mature solutions already exist. Building them in-house would waste effort and add security risk.

| Subdomain | SRS scope | Why Generic | Suggested solution type |
|---|---|---|---|
| **Identity & Access Management** | Login, email verification, MFA (FR-49), password policy (FR-50, NFR-23), RBAC (FR-51, NFR-24), sessions (FR-52), access logs (FR-53), mobile OTP activation (FR-02, FR-14), account lockout (NFR-26), OAuth2/OIDC (NFR-28) | Every system needs authentication. The standards (OAuth2, OIDC) and products are mature, and building it yourself is a **security risk**. | Keycloak (OSS, on-prem friendly, which suits the open hosting decision), Auth0, Azure AD B2C |
| **Notifications** | Email templates and digests (FR-143–148), the in-app notification center (FR-149–155), SMS opt-in and delivery tracking (FR-156–160), WebSockets (§4.4) | Multi-channel delivery, templating, delivery status and preferences are the same everywhere. | SMTP/SES/SendGrid, a local SMS gateway, Novu (OSS notification infrastructure) |
| **Content Management** | News articles (FR-161–166), FAQ/help center (FR-167–174), guided tours, multimedia | Publishing workflows, rich text, tags and search are a classic CMS problem. | Strapi, Directus or another headless CMS with Arabic/RTL support |
| **Reporting / BI Tooling** | Report templates (FR-136), formats (FR-137), scheduling (FR-138), PDF/Excel export (FR-139), report builder (FR-140), saved reports (FR-141), dashboards (FR-132), perf metrics (FR-128–134) | Report builders, schedulers and export tools are generic. **The domain metrics (Employment Statistics & Labor Market Information, §4.3) are separate. Only the tooling is generic.** | Apache Superset, Metabase, Power BI |
| **Document & File Storage** | CV upload (FR-04), certificates (FR-12), company docs and logos (FR-19, 21) | Blob storage, virus scanning and signed URLs are solved problems. | S3-compatible storage (MinIO for on-prem) |
| **Audit, Logging & Observability** | Admin audit (FR-41), access logs (FR-53), security logging and IDS (NFR-43–45), monitoring, alerts and log aggregation (NFR-132–137), performance alerts (FR-133) | Standard operational concerns. | ELK/OpenSearch, Loki, Prometheus + Grafana, a SIEM |
| **Localization & i18n** | Arabic/English (NFR-85), RTL (NFR-87), date/number formats (NFR-88), the Hijri calendar (NFR-157), future languages (§6.2) | i18n libraries handle this. Only the translation *content* is domain-specific. | i18next / ICU MessageFormat, a CLDR calendar library |
| **API Gateway & Partner Key Management** | API keys, IP whitelisting, usage limits and token expiry (FR-23), OAuth2 (FR-113), versioning (FR-114), rate limiting (NFR-48), Swagger docs (FR-34, 112) | API management is a solved problem. | Kong, Apache APISIX, WSO2 |
| **Machine Translation** | The "Machine Translation" component in the AI Engine diagram, and multilingual job content (NFR-90) | General-purpose MT is available as a commodity. | A cloud MT API or OSS models (e.g. NLLB/MarianMT) |

> **Note on Data Protection / Privacy** (NFR-29–42, GDPR principles): encryption, key management and data deletion tooling are generic (provided by the infrastructure or a KMS). The **privacy policies** themselves (what is visible to whom, e.g. FR-10 and FR-94) live inside the relevant domain contexts and are not a separate generic subdomain.

---

## 7. Proposed Bounded Contexts & Context Map

A subdomain (problem space) does not have to map 1:1 to a bounded context (solution space), but here a close mapping makes sense:

```mermaid
flowchart LR
    subgraph CORE["🟥 Core"]
        M["Matching &<br/>Recommendation"]
        U["Talent & Job<br/>Understanding<br/>(Parsing / NLP)"]
    end

    subgraph SUP["🟨 Supporting"]
        JS["Job Seeker<br/>Profile"]
        EM["Employer &<br/>Verification"]
        JP["Job Posting"]
        DS["Job Discovery<br/>(Search)"]
        EXT["External Job<br/>Source Integration"]
        TAX["Skills & Occupation<br/>Taxonomy"]
        GOV["Government Data<br/>Verification"]
        ACT["Activity &<br/>Behavior Tracking"]
        LMI["Labor Market<br/>Intelligence"]
        ADM["Administration &<br/>Moderation"]
    end

    subgraph GEN["🟩 Generic"]
        IAM["Identity & Access"]
        NOT["Notifications"]
        CMS["CMS"]
        BI["BI / Reporting Tool"]
        FS["File Storage"]
    end

    PARTNERS[["External Job Portals<br/>(jobs.ps etc.)"]]
    GOVDB[["Government DBs<br/>MoL / PEF / Education / ID"]]

    PARTNERS -- "ACL" --> EXT
    EXT -- "canonical JobPosting<br/>(Published Language: Schema.org)" --> JP
    GOVDB -- "ACL" --> GOV
    GOV --> EM
    GOV --> JS

    JS -- "CV / profile" --> U
    JP -- "job description" --> U
    TAX -- "Shared Kernel / OHS" --> U
    TAX --> JP
    TAX --> JS

    U -- "Seeker Matching Profile &<br/>Job Requirement Profile" --> M
    ACT -- "behavior signals" --> M
    M -- "ranked results" --> DS
    M -- "MatchGenerated events" --> NOT
    M -- "events" --> LMI
    JP -- "events" --> LMI
    ACT -- "events" --> LMI
    LMI --> BI
    ADM -. "weights / threshold config" .-> M
    ADM -. "moderation" .-> JP
```

### Key integration patterns
| Relationship | Pattern | Why |
|---|---|---|
| External Job Portals → External Integration | **Anti-Corruption Layer** | Every partner has a different schema (FR-25, FR-99), and partner quirks must not leak into the core |
| External Integration → Job Posting | **Published Language** (Schema.org JobPosting, FR-56) | A single canonical job format |
| Government DBs → Gov Verification | **ACL + Conformist** | We cannot change the government models |
| Taxonomy → Understanding / Job Posting / Profile | **Shared Kernel** or **Open Host Service** | Every context needs the same skill and occupation vocabulary |
| Understanding → Matching | **Customer/Supplier** (Matching is the customer) | Matching defines the matching-profile contract it needs |
| Most contexts → LMI / Notifications | **Domain events** (async) | Loose coupling, and a historical event stream for Phase 2 analytics |

### Candidate domain events
`JobSeekerRegistered`, `ProfileCompleted`, `ResumeParsed`, `ParsedFieldCorrected`, `EmployerVerified`, `EmployerVerificationFailed`, `JobPosted`, `JobPublished`, `JobExpired`, `JobImportedFromPartner`, `MatchGenerated`, `ShortlistGenerated`, `RecommendationViewed`, `JobSaved`, `JobApplied`, `CandidateShortlisted`, `MatchingWeightsChanged`

---

## 8. Observations, gaps & open questions in the SRS (relevant to DDD)

1. **"Application / Recruitment Workflow" is ambiguous.** §4.1 mentions a *"Job search and **application** interface"*, a *"Dashboard for **tracking applications**"* and a *"**Recruitment workflow** management interface"*, and NFR-08 requires *"100 job applications per minute"*. Yet **no FR defines an application process.** §3.2.3 "Job Interaction Process" only covers bookmarking (FR-66), and the process flow diagram stops at "notify". 👉 This must be clarified. If it is in scope, add an **Application Tracking** context (Supporting) with its own lifecycle (`Applied → Viewed → Shortlisted → Interviewed → Hired/Rejected`). The `SeekerHired` outcome is also needed for FR-126 (employment outcome tracking) and as feedback for the core matching.
2. **"Behavior" matching** (in the AI diagram and FR-87) uses personal behavior data. It needs privacy-by-design and consent (NFR-39, 40). The Activity Tracking context should keep consent rules on its side.
3. **Fairness / bias:** The target users include vulnerable youth, women and people with disabilities (§2.3), and gender appears as a job field (FR-55). The Matching core needs **fairness rules** (e.g. gender must not hurt the score unless the role legally requires it). This is a core domain policy, and the SRS doesn't state it explicitly.
4. **There is no matching feedback loop.** FR-129 tracks algorithm performance, but there is no explicit "outcome" signal (hired / not hired). The core needs one to improve over time.
5. **Taxonomy source is TBD.** FR-43 and FR-44 say admins manage the taxonomy but don't say where it starts from. Seeding from ESCO/ISCO would make Arabic + English mapping much easier.
6. **Phase alignment:** Most of External Integration and all of Gov Verification and LMI are **SHOULD (Phase 2)**. Still, the **contracts and events** need to be designed in Phase 1 so the Phase 2 additions don't require breaking changes.

---

## 9. Recommendation (where to invest)

| Priority | Investment |
|---|---|
| **1. Core (best team, most effort)** | Matching & Recommendation + CV & Job Posting Analysis: rich domain model, experimentation (A/B tests, offline evaluation), explainability (FR-91), fairness rules, and an Arabic NLP pipeline |
| **2. Supporting (solid, simple builds)** | Job Posting, Profiles, Employer Verification, Partner Integration (ACL), Taxonomy, Activity events. Keep a clean modular architecture (NFR-99) and emit events from day one. |
| **3. Generic (buy or adopt)** | IAM, Notifications, CMS, BI tool, storage, observability, API gateway, i18n, MT. Spend **integration effort only**, not development effort. |

**In short:** The heart of this platform is *"understanding job seekers and jobs semantically and matching them intelligently, in both directions."* That is the **Core**. Everything that feeds data into it or delivers its results is **Supporting**. Everything that works the same way in any system is **Generic**.

---

## 10. Critical Review: Comparing an Alternative Classification

An alternative classification was proposed:

| # | Proposed item | Proposed type |
|---|---|---|
| 1 | User Management | Supporting |
| 2 | Job Poster | Core |
| 3 | Job Seeker | Core |
| 4 | AI Driven Job Matching Management | Core |
| 5 | 3rd Party Integration | Core |
| 6 | Notification System | Generic |
| 7 | Content Management System | Generic |
| 8 | Reporting | Generic |

This section argues critically where that classification is **right**, where it is **wrong**, and why. To be fair, it also covers **where the alternative has a point** and where this analysis could be challenged.

### 10.1 Scorecard

| # | Item | Proposed | This analysis | Verdict |
|---|---|---|---|---|
| 1 | User Management | Supporting | **Split:** IAM = Generic; Profiles and Employer Verification = Supporting | ⚠️ Partially wrong: two different things are mixed together |
| 2 | Job Poster | Core | Employer Mgmt and Job Posting = Supporting | ❌ Wrong: an actor is not a subdomain, and the work isn't differentiating |
| 3 | Job Seeker | Core | Job Seeker Profile = Supporting | ❌ Wrong: same reason |
| 4 | AI Job Matching | Core | Core (split into Matching + Analysis) | ✅ Correct |
| 5 | 3rd Party Integration | Core | Supporting (an ACL) | ❌ Wrong, though this is the most debatable one |
| 6 | Notification | Generic | Generic | ✅ Correct |
| 7 | CMS | Generic | Generic | ✅ Correct |
| 8 | Reporting | Generic | **Split:** BI tooling = Generic; Employment Statistics & Labor Market Information = Supporting → future Core | ⚠️ Partially wrong: misses the most strategic part |
| – | *(missing)* | – | Taxonomy, Gov Verification, Activity Tracking, Admin/Moderation, CV & Job Posting Analysis | ❌ Gaps |

**Agreement: 3 of 8 fully correct, 2 partially correct, 3 wrong, and several subdomains missing.**

---

### 10.2 Problem 1: Terminology confusion ("Core domain", "Sub domain", "Generic domain")

The proposal labels some items "Core domain" and some "Generic domain", and labels Notification separately as "Sub domain". **That mixes up the levels.**

- There is **only one Domain**: *Public Employment Services / Job Matching*.
- **Every** item on the list is a **subdomain**. Core, Supporting and Generic are **types** of subdomain, not separate levels.
- So writing "Notification System - Sub domain" as if the others were not subdomains is inconsistent. **Job Poster, Job Seeker, Matching and Reporting are all subdomains too.**

> Correct phrasing: "Notification is a **Generic subdomain**" and "Matching is the **Core subdomain**".

This is not just pedantry. If the levels are mixed up, it becomes unclear where bounded contexts and team boundaries should be drawn.

---

### 10.3 Problem 2: "Job Poster" and "Job Seeker" are **actors**, not subdomains (❌)

This is the biggest conceptual mistake.

**Argument 1: A subdomain is an area of capability or problem, not a person or role.**
In DDD, a subdomain answers the question *"what problem is being solved?"* "Job Seeker" is a **user class** (SRS §2.3 lists it that way) and an **actor** (it appears in the use case diagrams in Appendix A). A single actor touches many subdomains:

| What a Job Seeker does | Which subdomain it belongs to |
|---|---|
| Logs in, OTP activation | Identity & Access (Generic) |
| Fills in the profile, onboarding levels | Job Seeker Profile (Supporting) |
| Uploads a CV that gets parsed | CV & Job Posting Analysis (Core) |
| Gets recommendations | Matching (Core) |
| Searches and saves jobs | Job Discovery (Supporting) |
| Receives SMS and email | Notification (Generic) |
| Reads the FAQ | CMS (Generic) |

If "Job Seeker" as a whole is called **Core**, then logically **login, the FAQ and SMS also become core**, because the job seeker uses them too. That is plainly absurd. **Splitting by actor gives the wrong boundaries.**

**Argument 2: Even when read as "Job Seeker Profile Management", it is not core.**
Look at the FRs (FR-01 to FR-12): self-registration, a multi-step form, editing the profile, privacy toggles, a QR code, document upload. **Every job portal in the world (LinkedIn, jobs.ps, Bayt) already has this.** It is mostly CRUD plus form workflow.
- Does it set the platform apart? **No.**
- Is it high-uncertainty work that needs experiments? **No.** The requirements are fully specified.
- Could it be outsourced with little risk? **Yes.**
→ By definition it is **Supporting**.

**Argument 3: The same logic applies to "Job Poster" (Employer + Job Posting).**
Employer registration (FR-13), OTP (FR-14), the company profile (FR-18) and the job form (FR-54/55) are all standard. The posting lifecycle (`draft → active → paused → expired → archived`, FR-68) is exactly the same as any job board's.
The **Employer Verification** rules (FR-15 to FR-17) are domain-specific, and that is why they are Supporting rather than Generic. They are still not the differentiator.

**The test question:** *"If MoL used jobs.ps's profile and job posting module exactly as it is, would the platform's mission fail?"* → **No.** The mission fails only if the **matching** is bad. So the core is matching, not profiles or posting.

**The trap of "it's important, so it must be core":** Job seekers and employers are definitely **important**, since without them there's no platform. But **importance ≠ core**. Login is important too, and it is generic. Core means **differentiating plus complex**, not just necessary.

---

### 10.4 Problem 3: "3rd Party Integration" as Core (❌, but debatable)

**First, the alternative's strongest case (steelman):**
- SRS §1.1 says *"real-time data integration"* is a stated goal.
- The plan is to aggregate at least 5 job sites (§4.3), and a central job database is part of what MoL can offer that a single portal can't.
- The integration work is genuinely complex: schema mapping, deduplication, and sync conflicts.

These are fair points. **But it is still not Core, for these reasons:**

1. **The SRS's own phasing contradicts it.** FR-23, 24, 26–29, 31–34 and FR-98–103 are almost all **SHOULD (Phase 2)**. Only FR-22, FR-25 and FR-30 are SHALL. **If something can be deferred to Phase 2 and the platform still launches in Phase 1, it can't be the heart of the platform.** The Phase 1 core is matching, which is all SHALL.
2. **Technical complexity ≠ domain complexity.** Integration is hard because of *other people's schemas, network failures and duplicates*. That is plumbing complexity. Core complexity means *hard business rules or knowledge*, like deciding whether this youth is a good fit for this job. In DDD terms, integration complexity is handled with an **Anti-Corruption Layer**, and an ACL is a **protective pattern for the core**. It is not the core itself.
3. **Aggregated jobs have no value on their own.** If 5 portals' jobs are collected but not matched, the result is just one more job aggregator (Indeed already does this). **The value only appears when the aggregated jobs reach the matching engine.** Integration is a **feeder** to the core. That is the textbook definition of Supporting.
4. **"3rd Party Integration" is also too broad.** It lumps together three very different things:
   - Partner job portal ingestion → **Supporting** (ACL)
   - Government DB verification → **Supporting** (ACL, mostly Phase 2)
   - Email and SMS gateways (§4.3) → **Generic**
   If these were classified together as "Core", the SMS gateway would end up core too, which is wrong.
5. **The build strategy points the same way.** API keys, rate limiting and Swagger (FR-23, FR-34) are handled by an API gateway product (Generic), and the mapping and dedupe logic is moderate custom code. **Nothing here needs the strongest team doing R&D.**

> **Where this analysis could be wrong:** If MoL's strategy changes so that the platform's main value becomes *"the single official national jobs registry"* (aggregation and standardization as the product), then ingestion and standardization could move toward Core. **The SRS as written doesn't say that.** It names AI matching as the main value proposition.

---

### 10.5 Problem 4: "Reporting" as entirely Generic (⚠️ partially wrong)

**The correct part:** Report builders (FR-140), scheduling (FR-138), PDF/Excel export (FR-139) and saved reports (FR-141) are all **generic tooling**. Superset or Metabase can handle them. ✅

**The missed part:** Reporting contains **two completely different things**:

| Part | Example FRs | Type |
|---|---|---|
| **The tool** (how reports are built and shown) | FR-135–142 | Generic |
| **The domain knowledge** (what labor-market insight is needed and how it is calculated) | FR-120–127: skill demand trends, employment outcomes, geographic distribution, salary analytics, labor market reports for the government | **Supporting now, Core in the future** |

Why that matters:
- SRS §1.4 and §2.1: this platform is the *"core component of the future **Labor Market Information System (LMIS)**"*.
- §2.3: *Government Officials, policy makers and labor market analysts* are a separate user class whose main need is *"labor market insights"*.
- An LMIS literally means *labor market **information***. In the long run, **insight** is the main value delivered to the government.
- Answering questions like "which skills are in demand" (FR-123) or "how many people were placed in jobs" (FR-126) needs **domain rules**: what counts as an "employment outcome", how to aggregate skills using the taxonomy, and how to handle regional fragmentation (NFR-162). **A BI tool can't decide that.**

**The risk if it is all labelled "Generic":** The team will think "we'll just plug in Metabase later". **The events and historical data needed for Phase 2 analytics (JobPosted, MatchGenerated, SeekerHired) won't be captured in Phase 1.** By Phase 2 that data is gone, and the LMIS vision ends up blocked.

---

### 10.6 Problem 5: "User Management" as a single Supporting item (⚠️)

"User Management" is a mix of two things with **different types**:

| Part | FRs | Type | Why |
|---|---|---|---|
| Authentication, OTP, MFA, RBAC, sessions, password policy | FR-49–53, FR-02, FR-14, NFR-22–28 | **Generic** | Works the same in every system. Keycloak or Auth0 can do it, and building it in-house is a security risk. |
| Admin user approval, ban/deactivate, employer approval | FR-37–41 | Supporting | Domain-specific back-office |
| Job seeker and employer profiles | FR-01–21 | Supporting | Domain data, but not differentiating |

If it is all called "Supporting", the team might **build login and MFA themselves**. That wastes effort and is risky. **The generic part must be identified separately so the team knows it can be "bought, not built".**

---

### 10.7 Problem 6: Missing subdomains

These areas from the SRS are not in the list at all:

| Missing subdomain | Why it matters |
|---|---|
| **CV & Job Posting Analysis** (CV parsing, Arabic NLP, skill normalization; FR-79–84, FR-73–74) | **This is core.** Arguably it is folded into "AI Matching", but it has a separate lifecycle, separate models and separate experts. Without good vectors, matching fails. |
| **Skills & Occupation Taxonomy** (FR-43–44, FR-56, FR-82) | The shared vocabulary for matching. Without it, a seeker's skills and a job's skills can't be compared. |
| **Government Data Verification** (FR-15–16, FR-104–109) | Employer trust (the Verified badge) and credential verification |
| **Activity & Behavior Tracking** (FR-115–118) | The "Behavior" dimension of the Seeker Matching Profile and collaborative filtering (FR-87) depend on it, so it is a **direct input to the core** |
| **Administration & Moderation** (FR-42–45, NFR-147, NFR-159–161) | Job moderation, political neutrality and cultural sensitivity, which matter in the Palestinian context |
| **Job Discovery / Search** (FR-59–66) | A separate capability area |

---

### 10.8 Where the alternative is right (credit where due)

- ✅ **Recognizing AI Job Matching as Core** is the most important call, and it is right.
- ✅ **Notification and CMS as Generic** are correct, with the right reasoning.
- ✅ The instinct that **User Management isn't core** is right. Only the generic part needed to be split out.
- ✅ Treating 3rd Party Integration as important is valid. It is just a **feeder**, not the core.

---

### 10.9 A one-line test to settle any disagreement

For each subdomain, ask three questions:

1. **"Could we use an existing product or open-source tool as it is?"** → Yes = **Generic**
2. **"Does the mission fail if this part is just average?"** → No = **Supporting**
3. **"Is this what makes us different, and is it something we must keep learning and experimenting on?"** → Yes = **Core**

| Item | Q1 | Q2 | Q3 | Result |
|---|---|---|---|---|
| Job Seeker Profile | No | No (average is fine) | No | **Supporting** |
| Job Posting | No | No | No | **Supporting** |
| 3rd Party Integration | Partly (API gateway) | No (it is Phase 2) | No | **Supporting** |
| AI Matching + Analysis | No | **Yes** | **Yes** | **Core** |
| Reporting tool | **Yes** | – | – | **Generic** |
| Employment Statistics & Labor Market Information | No | Not now (Phase 2) | Future yes (LMIS) | **Supporting → Core** |
| Auth / Notification / CMS | **Yes** | – | – | **Generic** |

**Conclusion:** The main problem with the alternative is that it **made the important actors (Job Seeker, Job Poster) Core** and **made the complex integration Core**. In DDD, the core is defined by **differentiation**, not by *importance* or *technical complexity*. If everything is core, nothing is core, and investment gets spread thin while the real core (matching + understanding) doesn't get the focus it needs.

---

## 11. Second-Pass Critical Analysis & FINAL Domain List

Section 10 critiqued the alternative list. This section applies the **same rigor to this analysis's own first draft** (§3), then gives the final, consolidated list.

### 11.1 Self-critique of the first draft (§3)

| # | Weakness in the first draft | Fix in the final list |
|---|---|---|
| 1 | **Too many "subdomains" (21).** File storage, logging/observability, i18n and the API gateway are **technical capabilities (infrastructure)**, not business subdomains. A subdomain should be a *business problem area* that a domain expert would recognize. MoL staff would never say "our file storage domain". | Moved them out of the subdomain list into a separate **"Technical / Infrastructure concerns"** list |
| 2 | **The Core was split into two subdomains** (Matching + Analysis). In the *problem space*, parsing CVs and job descriptions only exists to serve matching, so they are the same business problem. They differ only in the *solution space* (different models, different lifecycles). | **One Core subdomain, "AI-Driven Matching System", containing two bounded contexts** |
| 3 | **CV parsing was overrated.** Generic CV/document extraction is increasingly commoditized (LLMs, commercial parsers). What stays differentiating is **skill normalization against the local taxonomy, Arabic/English labor-market vocabulary, and confidence/correction policy** (FR-82–84). | The core keeps the *semantic profiling and normalization*. Raw text extraction and OCR are treated as a buyable component. |
| 4 | **Employer Verification and Government Data Verification were separate**, even though the second exists mainly to serve the first (and seeker credential checks). That creates two thin, strongly coupled subdomains. | Merged into **"Trust & Verification"** |
| 5 | **Application Tracking was left out of the list** and only raised as a gap, even though §4.1 and NFR-08 clearly expect applications. | Added as a **conditional Supporting subdomain**, pending clarification with MoL/PEF |
| 6 | **Employment Statistics & Labor Market Information was listed under Core in §4** but marked Supporting in the §3 table, which is inconsistent. | Final: **Supporting (Phase 1), flagged as Strategic → future Core** |

### 11.2 Challenges re-checked from the conversation

- **"Should Job Seeker / Job Poster be Core?"** → Still **No.** They are actors, and the related capabilities (profile, posting) are standard. *The decision stands.*
- **"Should 3rd Party Integration be Core?"** → Still **No**, under the current SRS (mostly SHOULD/Phase 2, ACL plumbing, value only realized through matching). *It stands, with one condition:* if MoL repositions the platform as the *national official jobs registry*, re-evaluate.
- **"Is the whole of Reporting Generic?"** → **No.** The tooling is Generic, but labor-market insight is domain knowledge. *It stands.*
- **"Should Taxonomy be Core, since matching depends on it?"** (a new challenge) → **No.** Dependency ≠ differentiation. It can be seeded from ESCO/ISCO, and maintaining it is curation work. It stays **Supporting**, but it is **high priority**, because bad taxonomy means bad matching.

### 11.3 ✅ FINAL DOMAIN LIST

**Domain:** Public Employment Services: Labor-Market Job Matching (Palestine)

#### 🟥 Core Subdomain (1)

| Subdomain | Bounded contexts inside | SRS refs | Why Core |
|---|---|---|---|
| **AI-Driven Matching System** | **(a) CV & Job Posting Analysis:** skill extraction and normalization, Arabic/English NLP, Seeker Matching Profile and Job Requirement Profile, confidence and correction<br>**(b) Matching & Recommendation:** two-way scoring, ranking, shortlists, thresholds and weights, collaborative and content-based filtering, fit explanations | FR-05, FR-61, FR-63, FR-70–96, FR-151 | It is the platform's reason to exist and its name. It is the only part that sets it apart from existing portals, it has the highest uncertainty (the algorithm is still TBD per Appendix B), it is a policy-driven business rule (admin-tuned weights and threshold), and it directly decides the mission outcome (employment) |

#### 🟨 Supporting Subdomains (10)

| # | Subdomain | SRS refs | Why Supporting (and not Core or Generic) |
|---|---|---|---|
| 1 | **Job Seeker Profile** | FR-01–12 | Domain-specific data (it feeds the Seeker Matching Profile), but the work is standard forms and CRUD that every portal has |
| 2 | **Employer Profile** | FR-13–14, FR-18–21 | Domain-specific, not differentiating |
| 3 | **Trust & Verification** (employer and credential verification through government DBs) | FR-15–17, FR-104–109 | Domain rules (auto → manual fallback → Verified badge) protect youth from fake jobs, but they are rule-based. Talks to government systems through an ACL. |
| 4 | **Job Posting & Management** | FR-54–58, FR-67–69 | A strong aggregate (status lifecycle, Schema.org) that feeds the Job Requirement Profile, but standard job-board behavior |
| 5 | **Job Discovery** (search, filters, saved jobs and searches) | FR-59–66, §4.1 Guest | Domain filters and UX; the intelligence is delegated to the Core and the engine to Generic search |
| 6 | **External Job Source Ingestion** | FR-22–36, FR-97–103 | A feeder to the Core and an ACL toward partners. Its complexity is technical, not differentiating. Mostly Phase 2. |
| 7 | **Skills & Occupation Taxonomy** | FR-43–44, FR-56, FR-82 | The shared language for matching (Shared Kernel). It can be seeded from ESCO/ISCO, so it is curation, not differentiation. **High priority.** |
| 8 | **Activity & Behavior Tracking** | FR-115–118 | It provides the behavior signals for the Core (FR-87) and has consent and privacy rules. Capturing them is simple. |
| 9 | **Employment Statistics & Labor Market Information** ⭐ *Strategic → future Core* | FR-120–127 | Phase 2 (SHOULD) today, but it becomes the main value once the LMIS vision is realized. **Emit domain events from Phase 1.** |
| 10 | **Administration & Moderation** | FR-37–45, NFR-147, NFR-159–161 | MoL back-office. The moderation policies are local (labor law, political neutrality), but the work is CRUD and workflow. |
| 10b | *(Conditional)* **Application Tracking** | §4.1, NFR-08, FR-116, FR-126 | **Not defined in the FRs; needs clarification.** If it is in scope, it is Supporting, and it also provides the *hired/not-hired* feedback the Core needs. |

#### 🟩 Generic Subdomains (5)

| # | Subdomain | SRS refs | Why Generic → strategy |
|---|---|---|---|
| 1 | **Identity & Access Management** | FR-02, FR-14, FR-49–53, NFR-22–28 | Same in every system, and building it yourself is a security risk → Keycloak / Auth0 |
| 2 | **Notifications** (Email / SMS / In-app) | FR-143–160 | A commodity → SMTP/SMS gateway, Novu |
| 3 | **Content Management** (News, FAQ, Help) | FR-161–174 | A classic CMS problem → headless CMS |
| 4 | **Reporting & BI Tooling** | FR-128–142 | The *tool* only (the domain metrics live in LMI) → Superset / Metabase / Power BI |
| 5 | **Document & Language Services** (text extraction/OCR, machine translation) | FR-04, AI Engine diagram | Commodity AI and document services → cloud or OSS. The *domain interpretation* stays in the Core. |

#### ⚙️ Technical / Infrastructure concerns (not subdomains)

File storage (S3/MinIO), audit logging and observability (NFR-43–45, NFR-132–137), the API gateway and partner key management (FR-23, FR-110–114), localization/i18n with RTL and Hijri (NFR-85–91, NFR-157), backup/DR (NFR-60–65, NFR-138–142), search engine (OpenSearch). **These are all architecture decisions, not domain classifications.**

### 11.4 Final one-paragraph summary

The domain has **one Core**: *AI-Driven Matching System*, which means understanding job seekers and jobs semantically, in Arabic and English, against a local skills taxonomy, and matching them in both directions under policy-tunable rules. **Ten Supporting subdomains** either feed it data (profiles, postings, partner ingestion, taxonomy, behavior, verification) or deliver and govern its results (discovery, admin, applications, and labor-market intelligence, which is the one to watch as the future second core). **Five Generic subdomains** should be bought or adopted, not built. Investment should follow that ratio: **the best people on the Core, solid but simple builds on Supporting, and integration effort only on Generic.**

---

## 12. Core Domain Naming (aligned with SRS terminology)

The core names were changed to match the **SRS's own vocabulary**. That way the ubiquitous language is the same for MoL/PEF, Enabel, the evaluators and the development team. The new names are applied throughout this document.

| Previous name (this analysis) | **SRS-aligned name** | Role | SRS source of the name |
|---|---|---|---|
| Intelligent Job Matching | **AI-Driven Matching System** | 🟥 **Core subdomain** | §3.3 "AI-Driven Matching System", §1.4 "AI-Driven Matching Engine", and the product title "AI-Driven Job Matching Platform" |
| Semantic Profiling / Talent & Job Understanding | **CV & Job Posting Analysis** | Bounded context (a) inside the Core | §2.2(3) "Resume/CV parsing and analysis", FR-74 "semantic analysis on posted job descriptions", and the AI Engine diagram components "CV Parser", "Job Posting Parser", "Profile Builder" and "Job Seeker / Job Posting Information Vector" |
| Matching & Recommendation → (briefly) Vector-Based Matching & Recommendation | **Matching & Recommendation** (the word "Vector" removed from the ubiquitous language, see §15) | Bounded context (b) inside the Core | §3.3.1 "A Vector-Based (Skills-Based and Behavior) Matching Algorithms", §3.3.2 "Job Recommendation Engine", §3.3.3 "Candidate Recommendation for Employers", and the AI Engine diagram components "Matching Algorithm", "Ranking Component", "Jobs to Job Seeker Recommender" and "Job Seeker to Employer Recommender" |
| Labor Market Intelligence | **Employment Statistics & Labor Market Information** | 🟨 Supporting → 🟥 future Core | §3.5.2 "Employment Statistics", and §1.4/§2.1 "Labor Market Information System (LMIS)" |

### Final Core structure (with SRS names)

```
🟥 AI-Driven Matching System                         (Core subdomain — SRS §3.3)
 ├── CV & Job Posting Analysis                       (BC — §2.2, FR-05, FR-73–74, FR-79–84)
 │     CV Parser · Job Posting Parser · Profile Builder · Skill standardization
 │     → produces the Seeker Matching Profile and the Job Requirement Profile (SRS: "Information Vectors")
 │
 └── Matching & Recommendation                       (BC — SRS "Vector-Based…" §3.3.1–3.3.3, FR-70–78, FR-85–96)
       Matching Algorithm · Ranking Component
       Jobs → Job Seeker Recommender (Job Recommendation Engine)
       Job Seeker → Employer Recommender (Candidate Recommendation for Employers)

🟨→🟥 Employment Statistics & Labor Market Information (future Core — §3.5.2, LMIS)
```

---

## 13. Phase 1 Scope Only (SHALL requirements)

Per the SRS conventions (§1.2), **SHALL = Phase 1 (mandatory)**, **SHOULD = Phase 2** and **MAY = Phase 3+**. This section filters the final list (§11.3, using the SRS-aligned names from §12) down to **subdomains that have SHALL requirements**.

### 13.1 Phase-1 filter result per subdomain

| Subdomain | SHALL (Phase 1) | SHOULD (Phase 2) | Phase 1 verdict |
|---|---|---|---|
| AI-Driven Matching System | FR-05, FR-61, FR-63, FR-70–96, FR-151 (all) | – | ✅ **Full** |
| Job Seeker Profile | FR-01–12 | – | ✅ Full |
| Employer Profile | FR-13–14, FR-18–21 | – | ✅ Full |
| Trust & Verification | FR-15–17 (employer auto + manual verification, Verified badge) | FR-104–109 (gov DB, credential and ID verification) | ⚠️ **Reduced:** employer verification only |
| Job Posting & Management | FR-54–58, FR-67–69 | – | ✅ Full |
| Job Discovery | FR-59–66, §4.1 Guest | – | ✅ Full |
| External Job Source Ingestion | FR-22 (partner onboarding), FR-25 (data mapping + standard schema), FR-30 (source tag + backlink), FR-97 (integration with sites MoL/PEF recommend) | FR-23–24, 26–29, 31–36, 98–103 (keys, push API, sync, dashboards, logs) | ⚠️ **Reduced:** onboarding, mapping and attribution only |
| Skills & Occupation Taxonomy | FR-43–44, FR-56, FR-82 | – | ✅ Full |
| Activity & Behavior Tracking | FR-115–118 | – | ✅ Full |
| Administration & Moderation | FR-37–46 (incl. FR-46 admin statistics/downloads) | – | ✅ Full |
| Application Tracking *(conditional)* | NFR-08 ("100 job applications/min"), §4.1 ("attempt to apply") | – | ⚠️ **Implied by SHALLs, but no FR defines it** |
| Employment Statistics & Labor Market Information | – | FR-120–127 (all) | ❌ **Out of Phase 1** |
| Identity & Access Management | FR-02, FR-14, FR-49–53, NFR-22–28 | – | ✅ Full |
| Notifications | FR-143–160 | – | ✅ Full |
| Content Management | FR-161–174 | – | ✅ Full |
| Reporting & BI Tooling | – | FR-128–142 (all) | ❌ **Out of Phase 1.** FR-46 basic admin reports are covered by Administration. |
| Document & Language Services | FR-04, FR-81, NFR-90 (multilingual content and parsing) | – | ✅ Full |
| *(Infra)* API Gateway & Partner Keys | NFR-48 (rate limiting) only | FR-23, FR-110–114 | ❌ Out of Phase 1 as a component. Basic rate limiting stays as infrastructure. |

### 13.2 ✅ FINAL PHASE 1 DOMAIN LIST

**Domain:** Public Employment Services: Labor-Market Job Matching (Palestine), **Phase 1**

#### 🟥 Core (1)
| Subdomain | Bounded contexts | Phase 1 SRS refs |
|---|---|---|
| **AI-Driven Matching System** | (a) **CV & Job Posting Analysis**<br>(b) **Matching & Recommendation** | FR-05, FR-61, FR-63, FR-70–96, FR-151 |

#### 🟨 Supporting (9 + 1 conditional)
| # | Subdomain | Phase 1 SRS refs | Phase 1 note |
|---|---|---|---|
| 1 | **Job Seeker Profile** | FR-01–12 | |
| 2 | **Employer Profile** | FR-13–14, FR-18–21 | |
| 3 | **Employer Verification** *(renamed from "Trust & Verification", reduced)* | FR-15–17 | Gov credential and ID verification move to Phase 2 |
| 4 | **Job Posting & Management** | FR-54–58, FR-67–69 | |
| 5 | **Job Discovery** | FR-59–66, §4.1 | |
| 6 | **External Job Source Onboarding** *(reduced)* | FR-22, FR-25, FR-30, FR-97 | Push API, sync and dashboards move to Phase 2 |
| 7 | **Skills & Occupation Taxonomy** | FR-43–44, FR-56, FR-82 | High priority, because matching depends on it |
| 8 | **Activity & Behavior Tracking** | FR-115–118 | It also serves as the data foundation for the Phase 2 statistics |
| 9 | **Administration & Moderation** | FR-37–46 | Includes FR-46 basic statistics and downloads |
| 9b | *(Conditional)* **Application Tracking** | NFR-08, §4.1 | Needs an FR from MoL/PEF |

#### 🟩 Generic (4)
| # | Subdomain | Phase 1 SRS refs |
|---|---|---|
| 1 | **Identity & Access Management** | FR-02, FR-14, FR-49–53, NFR-22–28 |
| 2 | **Notifications** (Email / SMS / In-app) | FR-143–160 |
| 3 | **Content Management** (News, FAQ, Help) | FR-161–174 |
| 4 | **Document & Language Services** (text extraction, OCR, machine translation) | FR-04, FR-81, NFR-90 |

#### ⏭️ Deferred to Phase 2 (not in the Phase 1 list)
- **Employment Statistics & Labor Market Information** (FR-120–127). It remains the *future second core*.
- **Reporting & BI Tooling** (FR-128–142)
- **Government Data Integration** (FR-104–109)
- **Partner API & Synchronization** features (FR-23–24, 26–29, 31–36, 98–103) and the **API Gateway** (FR-110–114)

### 13.3 Phase 1 inconsistencies in the SRS (to raise with MoL/PEF)

1. **FR-15 (SHALL) conflicts with FR-104 (SHOULD).** Automatic employer verification "as recorded in government databases" is mandatory in Phase 1, but government database integration itself is Phase 2. 👉 Phase 1 needs either a minimal gov registry lookup or the **manual MoL fallback (FR-16) as the default** path.
2. **External job sites are onboarded in Phase 1 (FR-22, 25, 97) but have no SHALL delivery channel.** The push API (FR-24) and the pull model (FR-100) are both SHOULD. 👉 Clarify how partner jobs actually enter the system in Phase 1 (e.g. manual import or CSV per §4.4, or making one of FR-24/FR-100 a SHALL). Note that §4.3 also says "API integration with at least five (5) external job sites".
3. **Applications are a SHALL by implication (NFR-08, §4.1) but have no FR.** 👉 Define the application flow, or remove the "apply" wording from Phase 1.
4. **FR-46 vs FR-135–142.** Admins must download reports in Phase 1 (FR-46), but the reporting framework is Phase 2. 👉 Treat FR-46 as fixed, built-in admin reports with simple export, and keep the BI tool for Phase 2.
5. **Even though LMI is Phase 2, events must be captured in Phase 1.** FR-115–118 (SHALL) activity tracking plus domain events (`JobPosted`, `MatchGenerated`, `JobApplied`) should be recorded from day one. Otherwise there will be no historical data for Phase 2 employment statistics (FR-121, FR-126).

---

## 14. Ubiquitous Language Glossary (Phase 1): Nouns & Verbs per Domain

### 14.1 How NOUN vs VERB was decided

In DDD, every important word in the domain becomes part of the **ubiquitous language**. Its grammatical type tells us **what it becomes in the model**:

| Type | Rule used | Becomes in the model | Example |
|---|---|---|---|
| **NOUN** | A *thing* the business talks about. It either **has an identity and a lifecycle** (it can be found again later and changes over time) or it **describes a value** (it has no identity and is defined only by its attributes). | **Aggregate / Entity** (with identity) or **Value Object** (no identity), also roles and policies | Job Posting, Match Score |
| **VERB** | An *action* or a *thing that happened*. Something a user or the system **does** to change state, or a **fact that occurred**. | **Command** (imperative: "Publish Job Posting"), **Domain Service** operation (logic that doesn't belong to one noun: "Calculate Match Score"), or **Domain Event** (past tense: "JobPublished") | Publish Job Posting, ResumeParsed |

**Why this matters:** nouns become classes, tables and API *resources*. Verbs become methods, commands, events and API *operations*. If a verb is modeled as a noun (e.g. a `MatchingManager` class), or a noun is modeled as a verb, the behavior ends up in the wrong place, which leads to an anemic or confused model.

**Words left out on purpose:** UI words (*Dashboard, Page, Popup, Button*) and technology words (*Vector DB, Swagger, WebSocket*). They are not domain language, and domain experts at MoL/PEF don't use them to describe the business.

### 14.2 Glossary

| Domain | Name | What it means | VERB or NOUN | Justification |
|---|---|---|---|---|
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Resume (CV) | The CV document a job seeker uploads (PDF/DOCX/TXT) | NOUN | **Entity.** It has an identity (it belongs to one seeker, can be re-parsed and replaced) and a lifecycle. FR-04 |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Parse Resume | Extract structured data (education, experience, skills…) from a CV with AI | VERB | **Domain Service / Command.** An action that transforms one thing into another. It doesn't belong to the Resume itself because it needs the taxonomy and NLP models. FR-05, FR-79–80 |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Parsed Field | One extracted value (e.g. "Degree: BSc Accounting") with its confidence | NOUN | **Value Object.** It is defined only by its value and confidence and has no independent identity. FR-80, FR-83 |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Confidence Score | How sure the AI is about an extracted field (0–100%) | NOUN | **Value Object.** A measured quantity, compared by value. It drives the "needs manual verification" highlight. FR-83 |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Correct Parsed Information | The job seeker reviews the AI output and fixes mistakes | VERB | **Command.** A user intention that changes state, and the corrections can feed back to improve parsing. FR-84 |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Normalize Skill | Map a free-text skill ("MS Excel", "spreadsheets") to one standard taxonomy skill | VERB | **Domain Service.** Core logic that spans the Resume and the Taxonomy, so it belongs to neither alone. FR-82 |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Analyze Job Posting | Semantic and keyword analysis of a job description to find required skills, experience and category | VERB | **Domain Service.** The mirror image of Parse Resume on the demand side. FR-74 |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Seeker Matching Profile | The matching-ready summary of a seeker: normalized skills, education/training, behavior, experience, location (SRS alias: "Job Seeker Information Vector") | NOUN | **Value Object.** Fully replaced when the profile changes, compared by value, no identity of its own. *How* it is stored (embedding vector) is an implementation detail, not ubiquitous language. AI Engine diagram |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | Job Requirement Profile | The matching-ready summary of a job: title, required skills, education, experience, location (SRS alias: "Job Posting Information Vector") | NOUN | **Value Object.** Same reasoning as the Seeker Matching Profile. The vector is an implementation detail. AI Engine diagram |
| 🟥 AI-Driven Matching System › CV & Job Posting Analysis | ResumeParsed | Event: a CV was parsed successfully | VERB | **Domain Event** (past tense). A fact that already happened, which triggers re-matching. Derived from FR-05 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Candidate | A job seeker **considered for a specific job posting** (the same person is a "Job Seeker" in the Job Seeker Profile context) | NOUN | **Role (contextual Entity reference).** A Candidate only exists *relative to a job*: it is identified by Job Seeker ID + Job Posting ID and carries the Match Score and Fit Insight. Matching does not own the person; it holds a reference or projection of the Job Seeker. Different name in a different bounded context is intended DDD behavior. FR-72, FR-86, FR-90–96 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Job Seeker | The person who *receives* ranked job recommendations (the seeker side of two-way matching) | NOUN | **Referenced Aggregate (by ID).** The Job Seeker aggregate is owned by the Job Seeker Profile context. Matching only reads its Seeker Matching Profile and preferences. FR-76–77, FR-85 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Employer | The company that *receives* candidate recommendations and owns shortlists and talent pools | NOUN | **Referenced Aggregate (by ID).** Owned by the Employer Profile context. In Matching it is the recipient of Recommend Candidates and the owner of Shortlist and Talent Pool, and it sets qualification thresholds (FR-92). FR-86, FR-90–96 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Match Score | The percentage fit between one seeker and one job | NOUN | **Value Object.** A computed result defined by its number and breakdown. FR-71, FR-76 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Matching Criteria | The factors scored: skill overlap, education, training, location, experience range, salary range | NOUN | **Value Object.** A fixed set of named dimensions, part of the score's definition. FR-71 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Matching Weights | How important each criterion is relative to the others | NOUN | **Value Object (policy configuration).** The business tunes it, and versions are compared by value. FR-78 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Match Threshold | The minimum score (e.g. 60%) for a match to be shown | NOUN | **Value Object / Policy.** A business rule expressed as a value. FR-75 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Calculate Match Score | Compute the score between a Seeker Matching Profile and a Job Requirement Profile | VERB | **Domain Service.** The central core behavior. It works across two aggregates (Seeker, Job), so it can't live inside either one. FR-71 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Rank Jobs | Order the jobs for one seeker by match percentage | VERB | **Domain Service operation.** An action that produces an ordered result. FR-76 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Rank Candidates | Order the seekers for one job by match quality | VERB | **Domain Service operation.** The reverse direction of two-way matching. FR-77, FR-91 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Shortlist | The top-N matching candidates for a job (e.g. top 100) | NOUN | **Aggregate / Entity.** It has an identity (per job), the employer keeps it and acts on it, and it changes over time. FR-72, FR-20 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Generate Shortlist | Produce the top-N candidate list for a job | VERB | **Command.** It creates or refreshes a Shortlist. FR-72 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Recommendation | A suggested job for a seeker (or a candidate for an employer), with its reason | NOUN | **Entity.** It can be tracked (viewed, dismissed, applied) and is needed for weekly digests and performance measurement. FR-85, FR-151 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Recommend Jobs | Suggest personalized jobs using profile, preferences, activity, and collaborative and content-based filtering | VERB | **Domain Service.** Behavior that combines several signals. FR-85, FR-87–89 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Recommend Candidates | Suggest suitable seekers to an employer for a job, respecting privacy settings | VERB | **Domain Service.** It must enforce the privacy rule, so it is behavior, not data. FR-86, FR-90, FR-94 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Fit Insight (Strengths & Gaps) | An explanation of why a candidate fits and what they are missing | NOUN | **Value Object.** It describes a match and has no identity of its own. FR-91, FR-95 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Talent Pool | An employer's saved group of promising candidates for future openings | NOUN | **Entity.** Owned by an employer, persists, and members are added and removed. FR-96 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Add Candidate to Talent Pool | The employer saves a candidate for later | VERB | **Command** on the Talent Pool. FR-96 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | Adjust Matching Weights | An admin changes the factor weights or the threshold | VERB | **Command.** A policy change that must be audited (FR-41) and triggers re-ranking. FR-75, FR-78 |
| 🟥 AI-Driven Matching System › Matching & Recommendation | MatchGenerated | Event: a new match above the threshold was found | VERB | **Domain Event.** It triggers notifications (process flow, Appendix A) and feeds future statistics |
| 🟨 Job Seeker Profile | Job Seeker | A youth (15–29) registered to find jobs | NOUN | **Aggregate Root.** It has a unique identity and owns education, experience, skills and preferences. FR-01, §2.3 |
| 🟨 Job Seeker Profile | Register Job Seeker | Self-registration with Level 1 data | VERB | **Command.** It creates the aggregate. FR-01, FR-03 |
| 🟨 Job Seeker Profile | Onboarding Level | Profile completion stage: Level 1 (basic), Level 2 (education, skills…), Level 3 (optional social/bio) | NOUN | **Value Object.** One of an enumerated set of states with no identity. FR-03 |
| 🟨 Job Seeker Profile | Complete Onboarding Level | The seeker submits the data for the next level | VERB | **Command.** It moves the profile forward and may trigger CV parsing or matching. FR-03, FR-06 |
| 🟨 Job Seeker Profile | Education / Work Experience / Skill entry | Individual items in a seeker's profile (degree + institution, company + role + duration, primary/secondary skill) | NOUN | **Entity inside the aggregate.** Each one can be edited or removed individually, so it needs a local identity. FR-06 |
| 🟨 Job Seeker Profile | Job Preference | Desired job type, industry, location, salary and work arrangement | NOUN | **Value Object.** Replaced as a whole and compared by value. A matching input (FR-89). FR-09 |
| 🟨 Job Seeker Profile | Set Job Preferences | The seeker defines or updates preferences | VERB | **Command.** FR-09 |
| 🟨 Job Seeker Profile | Profile Visibility | Public or private | NOUN | **Value Object.** A two-state setting that Matching must respect (FR-94). FR-10 |
| 🟨 Job Seeker Profile | Change Profile Visibility | Switch between public and private | VERB | **Command.** A privacy-relevant state change. FR-10 |
| 🟨 Job Seeker Profile | Profile Completeness | How complete the profile is, which drives the nudges | NOUN | **Value Object.** Derived from the profile, not stored independently. FR-08 |
| 🟨 Job Seeker Profile | Public Profile Link (URL / QR) | A shareable link or QR code to the seeker's public profile | NOUN | **Value Object.** Generated from identity plus visibility and only exists when activated. FR-11 |
| 🟨 Job Seeker Profile | Request Account Deletion | The seeker asks for deactivation or deletion | VERB | **Command.** A privacy right with legal implications (NFR-33, NFR-37). FR-10 |
| 🟨 Employer Profile | Employer | A company registered to post jobs and find candidates | NOUN | **Aggregate Root.** It has an identity (company ID / registration number) and owns its profile and postings. FR-13 |
| 🟨 Employer Profile | Register Employer | Stepwise company registration (Level 1 + Level 2) | VERB | **Command.** It creates the aggregate. FR-13 |
| 🟨 Employer Profile | Activate Employer Account | Activate the account through mobile OTP | VERB | **Command.** The domain step. The OTP mechanics themselves belong to IAM (Generic). FR-14 |
| 🟨 Employer Profile | Company Profile | The public page with company info, background and openings | NOUN | **Entity** (part of the Employer aggregate). It is edited over time. FR-18 |
| 🟨 Employer Profile | Company Size / Industry | Classification attributes of the company | NOUN | **Value Object.** Descriptive values from reference lists. FR-13 |
| 🟨 Employer Verification | Verification Request | A record of an employer's verification attempt | NOUN | **Entity.** It has a lifecycle (pending → verified / failed → manual review) and must be traceable. FR-15–16 |
| 🟨 Employer Verification | Registration Number / VAT Number | Official identifiers used to verify a company | NOUN | **Value Object.** Identifying values with format rules and no lifecycle of their own. FR-15 |
| 🟨 Employer Verification | Verify Employer Automatically | Check the registration number, VAT and mobile against official records | VERB | **Command / Domain Service.** It calls an external source through an ACL. FR-15 |
| 🟨 Employer Verification | Verify Employer Manually | An MoL officer verifies when the automatic check fails | VERB | **Command.** A human decision in the workflow. FR-16 |
| 🟨 Employer Verification | Verification Status | Pending, Verified, Failed or Under Manual Review | NOUN | **Value Object.** An enumerated state. FR-15–17 |
| 🟨 Employer Verification | Verified Employer Badge | A trust mark shown next to verified companies | NOUN | **Value Object.** Derived from Verification Status, not managed separately. FR-17 |
| 🟨 Employer Verification | EmployerVerified | Event: an employer passed verification | VERB | **Domain Event.** It triggers the badge display and the ability to publish. FR-17 |
| 🟨 Job Posting & Management | Employer | The company that creates and manages its own job postings (the posting owner) | NOUN | **Referenced Aggregate (by ID).** Owned by the Employer Profile context. In Job Posting it matters as the **owner**: only the owning employer may edit, extend, or change status (invariant enforced by the Job Posting aggregate). FR-54, FR-57, FR-67 |
| 🟨 Job Posting & Management | Posting Source | Where a posting came from: created directly by an Employer, or imported from a Partner Job Site | NOUN | **Value Object.** Not every posting has a platform Employer as author (partner imports, FR-30, FR-36), so the posting records its source explicitly. It drives attribution, backlinks, and audit. FR-30, FR-35–36 |
| 🟨 Job Posting & Management | Job Posting | A job opportunity published by an employer or imported from a partner | NOUN | **Aggregate Root.** It has an identity, a lifecycle and invariants (status transitions). FR-54–55, FR-68 |
| 🟨 Job Posting & Management | Create Job Posting | Fill in the structured form (title, skills, contract type, education, deadline, work format…) | VERB | **Command.** It creates the aggregate in Draft. FR-54–55 |
| 🟨 Job Posting & Management | Publish Job Posting | Move the posting from Draft to Active | VERB | **Command.** A state transition with rules (e.g. required fields, Schema.org compliance per FR-56). FR-68 |
| 🟨 Job Posting & Management | Pause / Expire / Archive Job Posting | The other lifecycle transitions | VERB | **Commands.** Each one is a guarded state transition and is recorded in history. FR-67–69 |
| 🟨 Job Posting & Management | Job Posting Status | Draft, Active, Paused, Expired or Archived | NOUN | **Value Object.** An enumerated state. FR-68 |
| 🟨 Job Posting & Management | Contract Type / Work Format | Full-time, part-time, training, project-based / Physical, Online, Hybrid | NOUN | **Value Object.** Values from a fixed list. FR-55 |
| 🟨 Job Posting & Management | Application Deadline | The last date to apply, with optional auto-close | NOUN | **Value Object.** A date with a rule (auto-close). FR-55 |
| 🟨 Job Posting & Management | Extend Deadline | Push the application deadline later | VERB | **Command.** It changes state and may re-activate visibility. FR-57 |
| 🟨 Job Posting & Management | Renew Job Posting | Re-open an expired posting | VERB | **Command.** FR-58 |
| 🟨 Job Posting & Management | Posting Visibility | Public, private or targeted | NOUN | **Value Object.** FR-57 |
| 🟨 Job Posting & Management | Status History | The audit trail of status changes | NOUN | **Entity** (a collection of entries). Each change has a time and an actor and must be kept for audit. FR-69 |
| 🟨 Job Posting & Management | JobPublished | Event: a posting became Active | VERB | **Domain Event.** It triggers analysis and matching (Core) and saved-search alerts (FR-65) |
| 🟨 Job Discovery | Search Jobs | Find jobs by keyword (basic) or by attributes (advanced), with semantic intent | VERB | **Query operation.** It reads and doesn't change state. FR-59–61 |
| 🟨 Job Discovery | Search Criteria (Filter) | Keyword, location, salary range, employment type, dates, requirements, sector | NOUN | **Value Object.** A bundle of values that defines a search. FR-62 |
| 🟨 Job Discovery | Saved Search | A stored set of criteria with a notification option | NOUN | **Entity.** Owned by a seeker and persists, and triggers alerts for new matching jobs. FR-65, FR-66 |
| 🟨 Job Discovery | Save Search | Store the current criteria for reuse or alerts | VERB | **Command.** FR-65 |
| 🟨 Job Discovery | Interested List (Favorites) | The seeker's bookmarked jobs | NOUN | **Entity.** Owned by a seeker, and items are added and removed. It also serves as a behavior signal (the "Job Seeker Favorites" store in the AI diagram). FR-64, FR-66 |
| 🟨 Job Discovery | Save Job | Add a job to the Interested List (heart button) | VERB | **Command.** It also emits a behavior signal for recommendations. FR-64, FR-66 |
| 🟨 Job Discovery | Guest User | An unregistered visitor browsing jobs | NOUN | **Role.** A kind of actor with limited rights. §4.1 |
| 🟨 Job Discovery | Browse Jobs | View listings with basic filters without logging in | VERB | **Query operation.** §4.1 |
| 🟨 External Job Source Onboarding | Partner Job Site | An external job portal (e.g. jobs.ps) that supplies jobs | NOUN | **Aggregate Root.** It has an identity, onboarding state and mapping configuration. FR-22, FR-97 |
| 🟨 External Job Source Onboarding | Onboard Partner | Register and set up a partner job site | VERB | **Command.** It creates the partner aggregate. FR-22 |
| 🟨 External Job Source Onboarding | Data Mapping | Field-by-field correspondence between the partner's format and our standard schema | NOUN | **Value Object.** A configuration defined by its content, replaced as a whole. FR-25 |
| 🟨 External Job Source Onboarding | Configure Data Mapping | The partner or an admin defines the field mapping | VERB | **Command.** FR-25 |
| 🟨 External Job Source Onboarding | Standard Job Schema | The canonical job format (Schema.org JobPosting) | NOUN | **Published Language.** The shared contract between contexts and partners. FR-25, FR-56 |
| 🟨 External Job Source Onboarding | Source Attribution | "Source: site.ps" label plus a backlink to the original advert | NOUN | **Value Object.** Attached to each imported posting. FR-30 |
| 🟨 External Job Source Onboarding | Tag Job Source | Automatically label an imported job with its source and backlink | VERB | **Domain behavior** run during import. FR-30 |
| 🟨 Skills & Occupation Taxonomy | Skill | A standardized skill in the reference list (hard/soft) | NOUN | **Entity.** It has an identity (code), it is versioned, and many profiles and jobs refer to it. FR-44, FR-82 |
| 🟨 Skills & Occupation Taxonomy | Occupation | A standardized job type in the occupations catalog | NOUN | **Entity.** It has a code and identity and is referenced by postings. FR-44 |
| 🟨 Skills & Occupation Taxonomy | Training Program | A standardized training or certification entry | NOUN | **Entity.** Used in the "Training match" criterion. FR-44, FR-71 |
| 🟨 Skills & Occupation Taxonomy | Skill Type | Hard/soft and primary/secondary classification | NOUN | **Value Object.** An enumerated classification. FR-06 |
| 🟨 Skills & Occupation Taxonomy | Manage Taxonomy | An admin adds, updates or retires skills, occupations and trainings | VERB | **Command(s).** Changes affect matching, so they must be versioned and audited. FR-43–44 |
| 🟨 Activity & Behavior Tracking | User Activity | A recorded action by a seeker or employer (view, search, apply, post…) | NOUN | **Entity / log record.** It has a timestamp and an actor and is kept under a retention policy. FR-115–117 |
| 🟨 Activity & Behavior Tracking | Behavior Signal | An activity that is meaningful for matching (viewed, saved, applied, dismissed) | NOUN | **Value Object.** The "Behavior" dimension of the Seeker Matching Profile. AI diagram, FR-87 |
| 🟨 Activity & Behavior Tracking | Track Activity | Record a user action | VERB | **Command** (system-initiated). FR-115 |
| 🟨 Activity & Behavior Tracking | JobViewed / JobSearched | Events: a seeker viewed a job or ran a search | VERB | **Domain Events.** Facts that are input to collaborative filtering and future statistics. FR-116 |
| 🟨 Activity & Behavior Tracking | Retention Policy | How long activity logs are kept | NOUN | **Policy (Value Object).** A business and legal rule. FR-118 |
| 🟨 Activity & Behavior Tracking | Purge Expired Activity | Delete logs past their retention period | VERB | **Command** (scheduled). It enforces the policy. FR-118 |
| 🟨 Administration & Moderation | Administrator | An MoL/PEF staff member who manages the platform | NOUN | **Role.** An actor with elevated permissions. FR-37, §2.3 |
| 🟨 Administration & Moderation | Approve Account | An admin approves a pending registration (especially employers) | VERB | **Command.** FR-39–40 |
| 🟨 Administration & Moderation | Ban / Deactivate Account | An admin blocks or disables a user | VERB | **Command.** A state change that must be audited. FR-39 |
| 🟨 Administration & Moderation | Suspend / Remove Job Posting | Take down a posting that violates policy | VERB | **Command** (moderation). It overrides the employer's control. FR-45 |
| 🟨 Administration & Moderation | Moderation Action (Admin Audit Entry) | A record of what an admin did, when and why | NOUN | **Entity.** It must be stored permanently for accountability. FR-41 |
| 🟨 Administration & Moderation | System Setting | A configurable platform parameter | NOUN | **Entity / configuration item.** It has a key and is changed over time. FR-42 |
| 🟨 Administration & Moderation | Download Admin Report | Export fixed statistics (postings by sector/region, registrations, top searches) | VERB | **Query operation.** It reads and exports and doesn't change state. FR-46 |
| 🟨 Application Tracking *(conditional)* | Application | A seeker's submission for a job | NOUN | **Aggregate Root** (if confirmed). It would have an identity and a status lifecycle. NFR-08, §4.1 |
| 🟨 Application Tracking *(conditional)* | Apply to Job | A seeker submits an application | VERB | **Command.** §4.1 ("attempt to apply"), NFR-08 |
| 🟨 Application Tracking *(conditional)* | Application Status | Applied, Viewed, Shortlisted, Hired or Rejected (to be confirmed) | NOUN | **Value Object.** An enumerated state, not yet defined in the SRS |
| 🟨 Application Tracking *(conditional)* | JobApplied | Event: an application was submitted | VERB | **Domain Event.** A strong behavior signal and the basis for employment outcome data (FR-116, FR-126) |
| 🟩 Identity & Access Management | User Account | Login credentials and identity for any user | NOUN | **Entity.** It has an identity and a lifecycle (active, locked). Generic: owned by the IAM product. FR-49 |
| 🟩 Identity & Access Management | Role / Permission | Access rights assigned by role (seeker, employer, partner, admin) | NOUN | **Entity / Value Object.** The building blocks of RBAC. FR-51, NFR-24 |
| 🟩 Identity & Access Management | Authenticate (Log In) | Prove identity with a password, email verification or MFA | VERB | **Command.** FR-49 |
| 🟩 Identity & Access Management | Verify OTP | Confirm a one-time password sent by SMS | VERB | **Command.** FR-02, FR-14 |
| 🟩 Identity & Access Management | Session | An authenticated period with a timeout | NOUN | **Entity.** It has an identity and an expiry. FR-52 |
| 🟩 Identity & Access Management | Lock Account | Block login after too many failed attempts | VERB | **Command** (system-initiated). NFR-26 |
| 🟩 Identity & Access Management | Reset Password | Recover or reset credentials | VERB | **Command.** FR-39 |
| 🟩 Notifications | Notification | A message to a user about an event (email, SMS, in-app) | NOUN | **Entity.** It has an identity, a read/unread state and a history. FR-149, FR-152 |
| 🟩 Notifications | Notification Template | A reusable message layout with dynamic fields | NOUN | **Entity.** Managed and versioned. FR-144 |
| 🟩 Notifications | Notification Preference | The user's channel and frequency choices (immediate or digest) | NOUN | **Value Object.** Replaced as a whole. FR-145–146, FR-153 |
| 🟩 Notifications | Send Notification | Deliver a message through a channel | VERB | **Command.** FR-143, FR-150 |
| 🟩 Notifications | Opt In to SMS | The user agrees to receive SMS | VERB | **Command.** A consent action. FR-157 |
| 🟩 Notifications | Delivery Status | Sent, delivered or failed | NOUN | **Value Object.** FR-159 |
| 🟩 Notifications | Mark as Read | The user marks a notification as read | VERB | **Command.** FR-155 |
| 🟩 Content Management | Article (News) | A news or update item published by admins | NOUN | **Entity.** It has an identity, categories, tags and an archive. FR-161–166 |
| 🟩 Content Management | Publish Article | Make an article visible to users | VERB | **Command.** FR-162 |
| 🟩 Content Management | Help Article / FAQ Entry | A help content item organized by topic and role | NOUN | **Entity.** FR-167–168 |
| 🟩 Content Management | Guided Tour | A step-by-step tutorial for new users | NOUN | **Entity.** FR-173 |
| 🟩 Content Management | Submit Help Feedback | The user rates whether help content was useful | VERB | **Command.** FR-172 |
| 🟩 Document & Language Services | Document (File) | An uploaded file (CV, certificate, company registration, logo) | NOUN | **Entity.** It has an identity and a storage location. FR-04, FR-12, FR-19, FR-21 |
| 🟩 Document & Language Services | Upload Document | Store a user's file | VERB | **Command.** FR-04, FR-12 |
| 🟩 Document & Language Services | Extract Text | Get raw text from PDF/DOCX/scanned images (OCR) | VERB | **Generic service operation.** Only the *interpretation* of the text is Core (Parse Resume). FR-05 |
| 🟩 Document & Language Services | Translate Text | Machine-translate between Arabic and English | VERB | **Generic service operation.** AI Engine diagram, NFR-90 |
| 🟩 Document & Language Services | Language | Arabic or English (with RTL for Arabic) | NOUN | **Value Object.** An enumerated value. NFR-85, NFR-87 |

### 14.3 Patterns visible in the glossary

1. **Core domain verbs are mostly Domain Services** (Calculate Match Score, Normalize Skill, Recommend Jobs), because the core logic **spans two aggregates** (Job Seeker × Job Posting). That is a typical sign of a core domain.
2. **Supporting domain verbs are mostly Commands that move state** (Publish, Pause, Approve, Verify), which reflects their CRUD and workflow nature.
3. **Generic domain nouns and verbs are the same in any system** (User Account, Authenticate, Send Notification). That confirms they are generic: none of the words are specific to job matching.
4. **Past-tense verbs (Domain Events)** such as `ResumeParsed`, `JobPublished`, `EmployerVerified`, `MatchGenerated` and `JobApplied` are the **integration glue** between contexts. They are also the Phase 1 data foundation for the Phase 2 Employment Statistics.

---

## 15. Ubiquitous Language Revision: Removing Technical Terms ("Vector")

### 15.1 Decision
The SRS uses **"Vector-Based"** (§3.3.1) and **"Job Seeker / Job Posting Information Vector"** (AI Engine Component Diagram). This analysis originally carried those words into the ubiquitous language. They have now been **removed from the ubiquitous language** and replaced with business terms.

### 15.2 Why
1. **The domain expert test:** an MoL/PEF officer, employer or job seeker would never say "the seeker's vector". They would say "the seeker's profile" or "how well this person fits the job". The ubiquitous language must be spoken by **both** domain experts and developers.
2. **"Vector" describes *how*, not *what*.** It names one implementation technique (embeddings plus similarity). If the technique changes (LLM-based scoring, hybrid rules), the business language should not have to change.
3. **The algorithm is still TBD** (SRS Appendix B, "AI Algorithm Selection"), so it is premature to bake a technique name into the domain language.
4. **Being in the SRS does not make a word domain language.** The SRS was written partly by technical consultants and also contains "Swagger", "OAuth 2.0" and "WebSocket", which nobody treats as domain language.

> **Counter-argument considered:** "The SRS uses the word, so it is the client's language." This is rejected for the reasons above. To keep traceability, the SRS terms are kept as **aliases**, not as model names.

### 15.3 Rename map (with SRS aliases for traceability)

| Old term (removed) | **Ubiquitous language term** | SRS alias (traceability) | Where "vector" still lives |
|---|---|---|---|
| Vector-Based Matching & Recommendation (BC name) | **Matching & Recommendation** | §3.3.1 "A Vector-Based (Skills-Based and Behavior) Matching Algorithms" | Inside the BC's implementation (similarity search) |
| Job Seeker Information Vector | **Seeker Matching Profile** | AI Engine diagram: "Job Seeker Information Vector" | As an embedding field inside `SeekerMatchingProfile` in code |
| Job Posting Information Vector | **Job Requirement Profile** | AI Engine diagram: "Job Posting Information Vector" | As an embedding field inside `JobRequirementProfile` in code |
| Job Posting & Lifecycle (subdomain name) | **Job Posting & Management** | §3.2 "Job Posting and Management" | – (renamed to align with the SRS heading) |

**Kept as implementation detail only (never in the ubiquitous language):** vector, embedding, cosine similarity, kNN, vector database, embedding model.

**Rule of thumb:** *what the business wants* belongs in the ubiquitous language. *How engineering does it* belongs in the implementation.

---

## 16. Ubiquitous Language Fix: "Candidate" & "Employer" as Role Terms

### 16.1 The gap
The glossary used **"Candidate"** inside other terms (Rank Candidates, Recommend Candidates, Add Candidate to Talent Pool) but **never defined it**. **"Employer"** was defined only in the Employer Profile context, not in the contexts where it plays a role (Matching, Job Posting). Both are core words of the business. The SRS uses "candidate" throughout §3.3.3 and "employer" everywhere, so they **must** be part of the ubiquitous language.

### 16.2 Key DDD insight: same person, different name per bounded context

| Real-world thing | Job Seeker Profile context | Matching & Recommendation context | Job Posting & Management context |
|---|---|---|---|
| A youth looking for work | **Job Seeker** (owns the profile) | **Job Seeker** when receiving jobs; **Candidate** when considered *for a job* | – |
| A company | – | **Employer** (receives candidates, owns shortlists and talent pools) | **Employer** = posting owner |
| Where a job came from | – | – | **Posting Source** (Employer or Partner Job Site) |

- **Candidate ≠ Job Seeker.** A Job Seeker exists on their own. A Candidate exists **only relative to a specific job** (Job Seeker × Job Posting) and carries a Match Score and Fit Insight. The same person can be a Candidate for 50 jobs at once, each with a different score.
- **This is intended, not a contradiction.** DDD expects one real-world thing to have different names and models in different bounded contexts. Forcing one giant "User" or "Person" model everywhere would mix concerns.
- **Ownership stays clear.** The Job Seeker and Employer **aggregates** are owned by their profile contexts. Matching and Job Posting only **reference them by ID**.
- **Posting Source** was added because a posting's author is not always a platform Employer (partner imports, FR-30). Without it, "Employer" would be wrongly assumed on every posting.

### 16.3 Rows added
- **Matching & Recommendation:** Candidate, Job Seeker, Employer
- **Job Posting & Management:** Employer, Posting Source
