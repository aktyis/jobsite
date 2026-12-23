# BC-06 Content — Handover Package

| Field | Value |
|---|---|
| BC | BC-06 |
| Module folder | `content` |
| Java package | `org.jobsite.content.{domain,application,infrastructure,api,contracts}` |
| DB schema | `content` |
| Error code prefix | `CONTENT_` |
| Type | **Generic** (`ContentReader` port + external headless CMS adapter; local help-feedback store) |
| Wave | 2 |
| Tactical Design § | §15 (plus §2, §3 `LocalizedText`, `Language`) |
| Stories | US-72, US-73, US-74, US-75, US-76, US-77, US-78, US-79; partial: US-03 (policy page), US-04 (news part + featured-jobs selection) |
| Status | **REVISED DRAFT (G0 decisions applied, 2026-11-30)** |
| Date | 2026-11-28 (draft), 2026-11-30 (revision) |

**Revision log (2026-11-30)**
- Authoring scope decided: an **external headless CMS** (Strapi/Directus) does all authoring; BC-06 reads only through `ContentReader`; schema `content` holds only help feedback (G-XQ-22, XR-34). Foundations §7.3 is being updated by the architect to match.
- `ContentQueries` gains `featuredJobPostingIds()` (for BC-12 homepage, XR-18) and `findArticleUrl(slug, language)` (for BC-08 onboarding guide, XR-18) (G-XQ-10). New CMS content type `featured_job_posting`; help articles get a `slug`.
- Removed the BC-01 `CurrentUser` row; the caller is the kernel `CurrentUser.actor()`; audience role derived from `Actor.roles()` (XR-03, G-XQ-03).
- Editor-only endpoints require MFA (403 `COMMON_MFA_REQUIRED`, Foundations §8.4; CONTENT_EDITOR is administrative, G-XQ-14).
- New events #48–#53: none; Content still publishes and consumes no events (Event Map §2 note; G-XQ-37 for `ArticlePublished`).
- New ACs AC-BC06-22…24, new tests; Appendix A resolutions; Appendix B updated; Appendix C added.

---

## §1 Purpose and scope

**Purpose.** Serve news, career advice, FAQ / help center (incl. labor laws and contract types), context-sensitive help, guided tours, policy pages and the editors' **featured job selection** to the front-end, dashboards and other modules, and collect "was this helpful?" feedback. Authoring is done in a bought **external headless CMS** (Strapi / Directus, Arabic/RTL) (G-XQ-22). The domain owns only the **`ContentReader` port** (TD §15), the adapter, a small policy layer (visibility, audience, accessibility, sanitizing) and the help-feedback store. Content publishes **no events** in Phase 1 (Event Map §2 note).

| In scope (Phase 1) | Out of scope (Phase 1) |
|---|---|
| `ContentReader` port + `HeadlessCmsContentReader` adapter + `FixtureContentReader` stub | Building an editor UI / workflow; storing content in schema `content` (done in the CMS product, G-XQ-22) |
| Read APIs: news archive search, latest news/career advice, dashboard news by audience, help search, context help, guided tours, policy pages | Rendering featured and latest jobs on the homepage (BC-12; Content only supplies the editors' selection of IDs) |
| `ContentQueries` for other modules: latest/dashboard news, featured job posting IDs (BC-12), article URL by slug (BC-08) | Cookie banner and consent storage (front-end, G-XQ-36) |
| Help feedback (Yes/No + optional comment) and per-article results for Content Editors | `ArticlePublished` event (CSV lists it; Event Map: none in Phase 1, G-XQ-37) |
| Visibility policy: only published, non-retired, in-window content is served | Storing user IDs (BC06-Q04) |
| Accessibility policy for videos (captions or transcript) | Notification of new articles (BC-15 not subscribed) |
| Caching for < 3 s pages and automatic refresh | Validating that featured job IDs are still published (BC-12 filters them) |

**Use cases (thin module):**

| UC | Name | Operations |
|---|---|---|
| UC1 | Read news | `SearchNews`, `GetNewsArticle`, `GetLatestNews`, `GetDashboardNews` |
| UC2 | Read help | `SearchHelp`, `GetHelpArticle`, `GetContextHelp`, `GetGuidedTours`, `GetPolicyPage` |
| UC3 | Help feedback | `SubmitHelpFeedback`, `GetHelpFeedbackSummary`, `ListHelpFeedbackSummaries` |
| UC4 | Serve other modules | `GetFeaturedJobPostingIds`, `FindArticleUrl` |

---

## §2 Ubiquitous language

| Term | Meaning | Source |
|---|---|---|
| **Article (News)** | A news or update item published by content editors; has categories, tags and an archive. Kind `NEWS` or `CAREER_ADVICE`. | DDD §14 "Article (News)", US-04 |
| **Publish Article** | Make an article visible to users (done in the CMS). | DDD "Publish Article" |
| **Help Article / FAQ Entry** | A help item organized by topic and role, addressable by `slug`. Kinds `FAQ`, `HELP`, `LAW_REGULATION`, `CONTRACT_TYPE` (US-75 AC1). | DDD "Help Article / FAQ Entry" |
| **Slug** | URL-safe, language-independent key of a news or help article (e.g. `partner-onboarding-guide`), unique per article type. | this package |
| **Article URL** | Public front-end address of an article: `{jobsite.content.public-base-url}/{lang}/news/{slug}` or `/{lang}/help/{slug}`. | XR-18 |
| **Context Help** | Short guidance attached to a page key and optionally a field key (US-76). | US-76 |
| **Guided Tour** | A step-by-step tutorial for new users, per audience role. | DDD "Guided Tour" |
| **Policy Page** | A static legal page, e.g. privacy policy, cookie policy (US-03 AC3). | US-03 |
| **Featured Job Posting** | An editor's pick of a job posting (by `JobPostingId`) for the homepage, with display order and optional time window. | US-04 AC1, XR-18 |
| **Submit Help Feedback** | The user rates whether help content was useful (Yes/No + optional comment). | DDD "Submit Help Feedback" |
| **Audience** | Roles (`JOB_SEEKER`, `EMPLOYER`, `PARTNER`, `ALL`) plus optional sector (`INDUSTRY` code) and governorate a content item targets. | US-73, US-75 AC2 |
| **Content Editor** | Administrator sub-role managing news, FAQ, help and featured jobs (`CONTENT_EDITOR`); authors in the CMS. | README R5b |
| **ContentRef** | The CMS key of a content item (string), not a platform UUID (BC06-Q02). | this package |

---

## §3 Context relationships

| Other module | Direction | Pattern | What flows |
|---|---|---|---|
| Front-end / dashboards (BC-04, BC-05 dashboards) | CMS upstream | **OHS** (REST read API) | News, help, tours, policy pages |
| BC-12 Job Discovery | CMS upstream | Customer/Supplier (sync `ContentQueries.featuredJobPostingIds`) | Editors' featured job IDs for the homepage; BC-12 loads and filters the postings (XR-18) |
| BC-08 Partner Integration | CMS upstream | Customer/Supplier (sync `ContentQueries.findArticleUrl`) | Onboarding guide link (BC-08 `OnboardingGuideLink` port, XR-18) |
| Headless CMS (external product) | CMS downstream | **ACL** (`HeadlessCmsContentReader`) | Published content in AR/EN, featured job picks |
| Kernel security | – | `CurrentUser.actor()` (Foundations §8.2) | Role for dashboard news and editor-only endpoints (no BC-01 dependency, XR-03) |
| BC-02 Taxonomy | CMS downstream (optional) | Conformist (codes only) | Sector = `INDUSTRY` reference code, governorate = `GOVERNORATE` code used as audience tags; no sync call |

No events in either direction.

---

## §4 Stories covered

| Story | Summary | Part owned here |
|---|---|---|
| US-72 | Publish news and announcements | Serving only published content, bilingual, categories/tags; authoring in CMS |
| US-73 | Relevant news on my dashboard | All ACs |
| US-74 | Search the news archive | All ACs |
| US-75 | FAQ and help center incl. labor laws and contract types | All ACs |
| US-76 | Context-sensitive help | AC1; AC2 is front-end |
| US-77 | Update help content | "last updated" shown; retire hides; authoring in CMS |
| US-78 | Rate help content | All ACs |
| US-79 | Guided tours and multimedia tutorials | Tours per role, video support, captions policy; first-login/skip/replay is front-end |
| US-03 *(partial)* | Privacy policy and cookie consent | AC3 policy page content; banner/consent are front-end |
| US-04 *(partial)* | Dynamic homepage | Latest news/career advice part of AC1, AC2, AC3; featured job **selection** (IDs) for AC1; job rendering is BC-12 |

---

## §5 Aggregates (port contract, adapter, policy layer)

### 5.1 Ports

| Port | Side | Location | Implemented by |
|---|---|---|---|
| `ContentReader` | outbound ACL (owned by the domain, TD §15) | `domain/port` | `HeadlessCmsContentReader` (runtime; REST client to the external CMS), `FixtureContentReader` (dev/test; JSON fixtures in `resources/content-fixtures`) |
| `ContentQueries` | public API (BC-12, BC-08, dashboards) | `contracts/api` | `application/query/ContentQueryService` (cache + policies over `ContentReader`) |

```java
// domain/port
public interface ContentReader {
    Page<NewsArticle> searchNews(NewsSearchCriteria criteria);
    Optional<NewsArticle> findNews(ContentRef ref, Language language);
    Optional<NewsArticle> findNewsBySlug(String slug, Language language);
    List<NewsArticle> latestNews(Optional<ArticleKind> kind, Language language, int limit);
    List<NewsArticle> newsForAudience(Audience audience, Language language, int limit);
    Page<HelpArticle> searchHelp(HelpSearchCriteria criteria);
    Optional<HelpArticle> findHelp(ContentRef ref, Language language);
    Optional<HelpArticle> findHelpBySlug(String slug, Language language);
    Optional<ContextHelp> findContextHelp(String pageKey, Optional<String> fieldKey, Language language);
    List<GuidedTour> guidedTours(AudienceRole role, Language language);
    Optional<PolicyPage> findPolicyPage(PolicyPageKey key, Language language);
    List<FeaturedJobPick> featuredJobPicks();                         // all picks incl. unpublished; policy filters
}
```

Adapter contract: the CMS adapter returns items with their CMS `status`, `retired` flag and (for picks) window; the application re-applies `ContentVisibilityPolicy` so a misconfigured CMS query cannot leak drafts. CMS content types: `news_article`, `help_article`, `context_help`, `guided_tour`, `policy_page`, `featured_job_posting`.

### 5.2 Read models (records, not aggregates)

| Record | Fields (Java types) |
|---|---|
| `NewsArticle` | `ContentRef ref`, `String slug`, `ArticleKind kind {NEWS, CAREER_ADVICE}`, `Language language`, `Set<Language> availableLanguages`, `String title`, `String summary`, `String bodyHtml`, `List<String> categories`, `List<String> tags`, `Audience audience`, `List<MediaItem> media`, `PublicationStatus status`, `Instant publishedAt`, `Instant updatedAt` |
| `HelpArticle` | `ContentRef ref`, `String slug`, `HelpKind kind {FAQ, HELP, LAW_REGULATION, CONTRACT_TYPE}`, `String topic`, `Set<AudienceRole> audienceRoles`, `Language language`, `Set<Language> availableLanguages`, `String title`, `String bodyHtml`, `List<MediaItem> media`, `PublicationStatus status`, `boolean retired`, `Instant lastUpdatedAt` |
| `ContextHelp` | `String pageKey`, `String fieldKey` (nullable), `Language language`, `String title`, `String body`, `ContentRef helpArticleRef` (nullable) |
| `GuidedTour` | `String tourKey`, `AudienceRole role`, `Language language`, `List<TourStep> steps`; `TourStep(int order, String targetKey, String title, String body)` |
| `PolicyPage` | `PolicyPageKey key {PRIVACY_POLICY, COOKIE_POLICY}`, `Language language`, `String title`, `String bodyHtml`, `Instant lastUpdatedAt` |
| `FeaturedJobPick` | `ContentRef ref`, `JobPostingId jobPostingId` (kernel), `int displayOrder`, `Instant featuredFrom` (nullable), `Instant featuredUntil` (nullable), `PublicationStatus status` |
| `MediaItem` | `MediaType type {IMAGE, VIDEO, EMBED}`, `URI url`, `String altText`, `URI captionsUrl` (nullable), `String transcript` (nullable) |
| `Audience` | `Set<AudienceRole> roles {JOB_SEEKER, EMPLOYER, PARTNER, ALL}`, `Set<String> sectorCodes`, `Set<String> governorateCodes` |
| `ContentRef` | `String value` (CMS key, ≤128) |

### 5.3 Local record: `HelpFeedback` (root, table `help_feedback`)

| Field | Java type | Notes |
|---|---|---|
| `id` | `HelpFeedbackId(UUID value)` | |
| `helpArticleRef` | `ContentRef` | must be a published help article at submit time |
| `helpful` | `boolean` | Yes / No |
| `comment` | `String` (nullable, ≤ 500 chars) | free text, stored with `commentLanguage` |
| `commentLanguage` | `Language` (nullable) | TD §2 rule 9 |
| `submittedAt` | `Instant` | |

No user ID is stored (BC06-Q04). No state machine (immutable once written). This is the only persisted data of the module (G-XQ-22).

---

## §6 Invariants

| ID | Invariant | Enforced by | Trace |
|---|---|---|---|
| INV-BC06-01 | Only content with `status = PUBLISHED` (and, for help, `retired = false`) is served; drafts, unpublished and retired items are never returned. | `ContentVisibilityPolicy` (application) over adapter results | US-72 AC1, US-77 AC1 |
| INV-BC06-02 | Content is served in the requested language; if that version is missing, the other language version is returned with `language` and `availableLanguages` set so the client can label it. | `LanguageFallbackPolicy` | US-72 AC4, DoD-1 |
| INV-BC06-03 | Published articles remain available in the archive (no time-based removal by this module). | `SearchNews` has no age filter by default | US-74 AC1 |
| INV-BC06-04 | Dashboard news for a user = published news whose audience matches the user's role and (if given) sector/governorate; if none match, general news (audience `ALL`) is returned instead. | `DashboardNewsPolicy` | US-73 AC1, AC2 |
| INV-BC06-05 | A video in help or news is exposed only if it has `captionsUrl` or `transcript`; otherwise it is replaced by a placeholder and logged as a content warning. | `AccessibleMediaPolicy` | US-79 AC3, NFR-82 |
| INV-BC06-06 | Rich text from the CMS is sanitized to an allow-list of HTML before it is served (no scripts, no inline event handlers; embeds only from allow-listed hosts). | `RichTextSanitizer` | US-72 AC2, DoD-6 |
| INV-BC06-07 | Help feedback is accepted only for an existing published help article; `comment` ≤ 500 chars. | `SubmitHelpFeedbackHandler` | US-78 AC1 |
| INV-BC06-08 | Help feedback results are visible only to `CONTENT_EDITOR` and `ADMIN` with MFA. | API layer (`@PreAuthorize`, kernel `AdminMfaFilter`) + `Actor` check | US-78 AC2, DoD-5, NFR-22 |
| INV-BC06-09 | Every help article response carries `lastUpdatedAt`. | `HelpArticle` record (non-null) | US-77 AC2 |
| INV-BC06-10 | A content change in the CMS is visible through the API within the cache TTL (default 60 s) without a deployment. | `ContentCache` TTL / CMS webhook eviction | US-04 AC2, US-77 AC1 |
| INV-BC06-11 | No user identifier is stored by this module. | schema (no user columns) | BC06-Q04, NFR-39 |
| INV-BC06-12 | `featuredJobPostingIds()` returns only picks with `status = PUBLISHED` whose window contains `now` (`featuredFrom ≤ now < featuredUntil`, open ends allowed), ordered by `displayOrder` then `featuredFrom`, without duplicates, at most `jobsite.content.featured-jobs.max` (default 20). | `FeaturedJobsPolicy` | US-04 AC1, XR-18 |
| INV-BC06-13 | `findArticleUrl(slug, language)` returns a URL only for a visible (INV-01) news or help article with that slug; help is looked up first, then news; the URL language follows `LanguageFallbackPolicy`. | `ArticleUrlResolver` | XR-18 |

---

## §7 Domain services, policies, specifications, factories

| Name | Kind | Signature | Rule |
|---|---|---|---|
| `ContentVisibilityPolicy` | Policy | `boolean isVisible(PublicationStatus s, boolean retired)` | INV-01 |
| `LanguageFallbackPolicy` | Policy | `Language choose(Language requested, Set<Language> available)` | INV-02 |
| `DashboardNewsPolicy` | Policy | `List<NewsArticle> select(List<NewsArticle> audienceMatches, Supplier<List<NewsArticle>> general, int limit)` | INV-04 |
| `AudienceMatcher` | Specification | `boolean matches(Audience a, AudienceRole role, Optional<String> sector, Optional<String> governorate)` | role ∈ roles or `ALL`; sector/governorate constraints apply only when the article sets them |
| `AudienceRoleResolver` | Policy | `Optional<AudienceRole> fromActor(Actor actor)` | `JOB_SEEKER` → `JOB_SEEKER`; `EMPLOYER_OWNER` / `EMPLOYER_RECRUITER` → `EMPLOYER`; `PARTNER` → `PARTNER`; otherwise empty |
| `AccessibleMediaPolicy` | Policy | `List<MediaItem> filter(List<MediaItem> media)` | INV-05 |
| `RichTextSanitizer` | Domain service | `String sanitize(String html)` | INV-06 (OWASP Java HTML Sanitizer policy) |
| `FeaturedJobsPolicy` | Policy | `List<JobPostingId> select(List<FeaturedJobPick> picks, Instant now, int max)` | INV-12 |
| `ArticleUrlResolver` | Domain service | `Optional<URI> resolve(String slug, Language requested, ContentReader reader, URI publicBaseUrl)` | INV-13 |
| `ContentCache` | Infrastructure service | `<T> T get(String key, Duration ttl, Supplier<T> loader)` | serves stale on CMS failure (max stale 24 h), else `CONTENT_SOURCE_UNAVAILABLE` |
| `HelpFeedbackFactory` | Factory | `Result<HelpFeedback> create(ContentRef ref, boolean helpful, String comment, Language lang, Clock clock)` | INV-07 |

---

## §8 Events

### §8.1 Published

None in Phase 1 (Event Map §2 note: "Content publishes no events in Phase 1"). The `content.outbox` table exists by convention (`db/kernel`) but stays empty. `ArticlePublished` is not implemented (G-XQ-37).

### §8.2 Consumed

None. New events #48–#53 do not concern Content.

---

## §9 Integration

### §9.1 Events consumed → handler

None.

### §9.2 APIs called

| Port (in this module) | Provider | Methods |
|---|---|---|
| `ContentReader` → external headless CMS | Strapi / Directus (HTTP) | adapter-internal REST calls; base URL, API token from config (`jobsite.content.cms.base-url`, `jobsite.content.cms.api-token`) |

No module API is called. The caller identity comes from the kernel `CurrentUser.actor()`; the former "`CurrentUser` from BC-01" row is removed (XR-03).

### §9.3 Public API exposed (`org.jobsite.content.contracts.api`)

```java
public interface ContentQueries {
    List<NewsSummaryView> latestNews(Optional<ArticleKind> kind, Language language, int limit);
    List<NewsSummaryView> dashboardNews(AudienceRole role, Optional<String> sectorCode,
                                        Optional<String> governorateCode, Language language, int limit);
    List<JobPostingId> featuredJobPostingIds();                       // BC-12 homepage (XR-18); editor order; may contain no-longer-published IDs
    Optional<URI> findArticleUrl(String slug, Language language);     // BC-08 onboarding guide (XR-18); empty if not visible
}

public record NewsSummaryView(String ref, String slug, ArticleKind kind, Language language, String title,
                              String summary, List<String> categories, List<String> tags, Instant publishedAt) {}
public enum ArticleKind { NEWS, CAREER_ADVICE }
public enum AudienceRole { JOB_SEEKER, EMPLOYER, PARTNER, ALL }
```

`featuredJobPostingIds` uses the kernel `JobPostingId` (Foundations §3.8); BC-12's `FeaturedJobsPort` adapter unwraps it if it wants `UUID` (Appendix C-1). BC-12 must drop IDs that are no longer published (Content does not call BC-07). Both new methods return cached values (INV-10) and degrade to an empty result when the CMS is down with a cold cache, so callers never fail because of Content.

---

## §10 Commands and queries

| Name | Input record | Output | Error codes | Events | Roles |
|---|---|---|---|---|---|
| Query `SearchNews` | `NewsSearchCriteria(String q, String category, String tag, LocalDate from, LocalDate to, ArticleKind kind, Language lang, int page, int size)` | kernel `Page<NewsSummaryView>` | `CONTENT_INVALID_QUERY`, `CONTENT_SOURCE_UNAVAILABLE` | – | any (GUEST) |
| Query `GetNewsArticle` | `(String slug, Language lang)` | `Result<NewsArticleView>` | `CONTENT_NOT_FOUND`, `CONTENT_SOURCE_UNAVAILABLE` | – | any |
| Query `GetLatestNews` | `(ArticleKind kind?, Language lang, int limit ≤ 20)` | `List<NewsSummaryView>` | `CONTENT_SOURCE_UNAVAILABLE` | – | any |
| Query `GetDashboardNews` | `(Actor actor, String sectorCode?, String governorateCode?, Language lang, int limit ≤ 20)`; role via `AudienceRoleResolver` | `List<NewsSummaryView>` | `CONTENT_SOURCE_UNAVAILABLE` | – | JOB_SEEKER, EMPLOYER_OWNER, EMPLOYER_RECRUITER |
| Query `SearchHelp` | `HelpSearchCriteria(String q, String topic, AudienceRole role, HelpKind kind, Language lang, int page, int size)` | kernel `Page<HelpSummaryView>` | `CONTENT_INVALID_QUERY`, `CONTENT_SOURCE_UNAVAILABLE` | – | any |
| Query `GetHelpArticle` | `(String refOrSlug, Language lang)` | `Result<HelpArticleView>` | `CONTENT_NOT_FOUND` | – | any |
| Query `GetContextHelp` | `(String pageKey, String fieldKey?, Language lang)` | `Result<ContextHelpView>` | `CONTENT_NOT_FOUND` | – | any |
| Query `GetGuidedTours` | `(AudienceRole role, Language lang)` | `List<GuidedTourView>` | `CONTENT_SOURCE_UNAVAILABLE` | – | any |
| Query `GetPolicyPage` | `(PolicyPageKey key, Language lang)` | `Result<PolicyPageView>` | `CONTENT_NOT_FOUND` | – | any |
| Query `GetFeaturedJobPostingIds` | – | `List<JobPostingId>` | – (cold cache + CMS down → empty list, logged) | – | internal (BC-12) |
| Query `FindArticleUrl` | `(String slug, Language lang)` | `Optional<URI>` | – (CMS down + cold cache → empty, logged) | – | internal (BC-08) |
| `SubmitHelpFeedback` | `SubmitHelpFeedbackCommand(String helpArticleRef, boolean helpful, String comment, Language commentLanguage)` | `Result<HelpFeedbackId>` | `CONTENT_HELP_ARTICLE_NOT_FOUND`, `CONTENT_FEEDBACK_COMMENT_TOO_LONG` | – | any (GUEST) |
| Query `GetHelpFeedbackSummary` | `(String helpArticleRef, int recentComments ≤ 50)` | `HelpFeedbackSummaryView(String ref, long helpfulCount, long notHelpfulCount, double helpfulRatio, List<FeedbackCommentView> recentComments)` | – | – | CONTENT_EDITOR, ADMIN (MFA) |
| Query `ListHelpFeedbackSummaries` | `(String sort {notHelpfulRatio, total}, int page, int size)` | kernel `Page<HelpFeedbackSummaryView>` | – | – | CONTENT_EDITOR, ADMIN (MFA) |

---

## §11 Persistence

Schema `content` (help feedback only; content itself lives in the external CMS, G-XQ-22).

| Table | Columns (SQL types) | PK | Unique / indexes |
|---|---|---|---|
| `help_feedback` | `feedback_id uuid`, `help_article_ref varchar(128) not null`, `helpful boolean not null`, `comment varchar(500) null`, `comment_language char(2) null`, `submitted_at timestamptz not null` | `feedback_id` | `ix_feedback_article_time (help_article_ref, submitted_at desc)` |
| `outbox`, `inbox` | created by `db/kernel/V0_1__outbox_inbox.sql` (Foundations §7.4; unused in Phase 1) | | |

Cached CMS content is held in memory (Caffeine), not in the database.

**Flyway outline**
- `V1__content_init.sql` — `help_feedback`, index (outbox/inbox from `db/kernel`).

**CMS configuration (delivered as code, `infra/cms/`):** content-type schemas for `news_article`, `help_article` (with `slug`), `context_help`, `guided_tour`, `policy_page`, `featured_job_posting` (`jobPostingId` UUID string, `displayOrder`, `featuredFrom`, `featuredUntil`), draft/publish enabled, AR/EN locales, CONTENT_EDITOR role in the CMS, webhook to `/api/v1/content-cache-evictions`. Reviewed as part of the module's acceptance (BC06-Q01 resolution).

---

## §12 REST endpoints

All under `/api/v1`, query parameter `lang=ar|en` (default from `Accept-Language`). Missing credentials → 401 `COMMON_UNAUTHENTICATED`; wrong role → 403 `COMMON_FORBIDDEN`; editor/admin without MFA → 403 `COMMON_MFA_REQUIRED` (Foundations §8.2, §8.4).

| Method | Path | Role | Request | Response DTO | Success | Errors (status → code) |
|---|---|---|---|---|---|---|
| GET | `/news-articles?q&category&tag&from&to&kind&lang&page&size` | any | – | `Page<NewsSummaryResponse>` | 200 | 400 `CONTENT_INVALID_QUERY`; 503 `CONTENT_SOURCE_UNAVAILABLE` |
| GET | `/news-articles/latest?kind&limit&lang` | any | – | `List<NewsSummaryResponse>` | 200 | 503 |
| GET | `/news-articles/{slug}?lang` | any | – | `NewsArticleResponse(…, bodyHtml, media[], availableLanguages)` | 200 | 404 `CONTENT_NOT_FOUND`; 503 |
| GET | `/dashboard-news?sector&governorate&limit&lang` | JOB_SEEKER, EMPLOYER_OWNER, EMPLOYER_RECRUITER | – | `DashboardNewsResponse(items[], fallbackUsed)` | 200 | 401; 403; 503 |
| GET | `/help-articles?q&topic&role&kind&lang&page&size` | any | – | `Page<HelpSummaryResponse>` | 200 | 400; 503 |
| GET | `/help-articles/{refOrSlug}?lang` | any | – | `HelpArticleResponse(…, slug, lastUpdatedAt, media[])` | 200 | 404 |
| GET | `/context-help?pageKey&fieldKey&lang` | any | – | `ContextHelpResponse` | 200 | 404 `CONTENT_NOT_FOUND` |
| GET | `/guided-tours?role&lang` | any | – | `List<GuidedTourResponse>` | 200 | 503 |
| GET | `/policy-pages/{key}?lang` (`privacy-policy`, `cookie-policy`) | any | – | `PolicyPageResponse(title, bodyHtml, lastUpdatedAt)` | 200 | 404 |
| POST | `/help-articles/{ref}/feedback` | any | `HelpFeedbackRequest(helpful, comment, commentLanguage)` | `{feedbackId}` | 201 | 404 `CONTENT_HELP_ARTICLE_NOT_FOUND`; 422 `CONTENT_FEEDBACK_COMMENT_TOO_LONG` |
| GET | `/admin/help-articles/{ref}/feedback-summary?recentComments` | CONTENT_EDITOR, ADMIN | – | `HelpFeedbackSummaryResponse` | 200 | 403 `COMMON_FORBIDDEN` / `COMMON_MFA_REQUIRED` |
| GET | `/admin/help-feedback-summaries?sort&page&size` | CONTENT_EDITOR, ADMIN | – | `Page<HelpFeedbackSummaryResponse>` | 200 | 403 |
| POST | `/content-cache-evictions` *(CMS webhook, shared secret header; `@PublicEndpoint`)* | system | `CmsWebhookPayload(model, ref)` | – | 202 | 401 `CONTENT_WEBHOOK_UNAUTHORIZED` |

Editor endpoints moved under `/api/v1/admin/…` (Foundations §3.6) so the kernel `AdminMfaFilter` applies. Featured job IDs and article URLs have no REST endpoint (Java API only; BC-12 renders the homepage jobs). Responses set `Cache-Control: public, max-age=60` on public reads (US-04 AC3, slow connections).

---

## §13 Test cases

### §13.1 Unit

| ID | Given | When | Then | Trace |
|---|---|---|---|---|
| T-BC06-U01 | items DRAFT, PUBLISHED, UNPUBLISHED | `ContentVisibilityPolicy` | only PUBLISHED visible | INV-01 |
| T-BC06-U02 | help PUBLISHED but retired | visibility | hidden | INV-01 |
| T-BC06-U03 | requested AR, available {EN} | `LanguageFallbackPolicy` | EN, availableLanguages {EN} | INV-02 |
| T-BC06-U04 | audience {JOB_SEEKER, sector=ICT} | match role JOB_SEEKER, sector ICT / sector CONSTRUCTION / role EMPLOYER | true / false / false | INV-04 |
| T-BC06-U05 | audience {ALL}, no sector | match any role | true | INV-04 |
| T-BC06-U06 | no audience matches | `DashboardNewsPolicy.select` | general news, `fallbackUsed=true` | INV-04 |
| T-BC06-U07 | video without captions/transcript; video with transcript | `AccessibleMediaPolicy` | first replaced by placeholder; second kept | INV-05 |
| T-BC06-U08 | html with `<script>` and `onclick` | sanitize | removed; `<p><strong><img alt>` kept; YouTube embed kept if allow-listed | INV-06 |
| T-BC06-U09 | comment 501 chars | `HelpFeedbackFactory.create` | `CONTENT_FEEDBACK_COMMENT_TOO_LONG` | INV-07 |
| T-BC06-U10 | picks: P1 order 2 published; P2 order 1 published; P3 draft; P4 window ended yesterday; P5 window starts tomorrow; P6 duplicate of P1's job ID | `FeaturedJobsPolicy.select(now, max 20)` | [P2.job, P1.job] | INV-12, AC-22 |
| T-BC06-U11 | 25 valid picks | select with max 20 | first 20 by order | INV-12 |
| T-BC06-U12 | `Actor` roles {EMPLOYER_RECRUITER} / {JOB_SEEKER} / {ADMIN} | `AudienceRoleResolver.fromActor` | EMPLOYER / JOB_SEEKER / empty | AC-03, AC-24 |

### §13.2 Application

Doubles: `FixtureContentReader` (fixtures incl. drafts, retired, AR-only, EN-only, videos, featured picks), in-memory feedback repository, `Actor` fixtures, fixed `Clock`.

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC06-A01 | `SearchNews(q="training", lang=EN)` | matches title/body; drafts excluded | AC-01, AC-05 |
| T-BC06-A02 | `SearchNews(category, tag, from, to)` | filtered correctly; article from 3 years ago still returned | AC-05, AC-06 |
| T-BC06-A03 | `GetNewsArticle` AR requested, AR + EN available | AR version | AC-02 |
| T-BC06-A04 | `GetNewsArticle` for unpublished slug | `CONTENT_NOT_FOUND` | AC-01 |
| T-BC06-A05 | `GetLatestNews(limit 5)` | 5 newest published by `publishedAt` desc; kinds NEWS + CAREER_ADVICE | AC-08 |
| T-BC06-A06 | fixture updated (new article) after cache TTL | appears in latest news without restart | AC-09 |
| T-BC06-A07 | `GetDashboardNews` seeker actor, sector ICT | ICT seeker articles; none → general news with `fallbackUsed` | AC-03, AC-04 |
| T-BC06-A08 | `SearchHelp(kind=LAW_REGULATION)` and `(kind=CONTRACT_TYPE)` | laws / contract-type items | AC-10 |
| T-BC06-A09 | `SearchHelp(topic, role=EMPLOYER)` | only employer or ALL audience | AC-11 |
| T-BC06-A10 | `SearchHelp(q="عقد", lang=AR)` and `(q="contract", EN)` | both find contract-type article | AC-12 |
| T-BC06-A11 | `GetContextHelp("job-posting-form", "salaryRange")` | field-level help; unknown field → page-level help; unknown page → `NOT_FOUND` | AC-13 |
| T-BC06-A12 | `GetHelpArticle` | `lastUpdatedAt` present; retired → `NOT_FOUND` | AC-14, AC-15 |
| T-BC06-A13 | `SubmitHelpFeedback(ref, helpful=false, "unclear")` | stored; unknown ref → `CONTENT_HELP_ARTICLE_NOT_FOUND` | AC-16 |
| T-BC06-A14 | 3 yes, 1 no → `GetHelpFeedbackSummary` | helpful 3, notHelpful 1, ratio 0.75, recent comments | AC-17 |
| T-BC06-A15 | `GetGuidedTours(JOB_SEEKER)` / `(EMPLOYER)` | tours for that role, ordered steps | AC-18 |
| T-BC06-A16 | help article with video + captions | video exposed with `captionsUrl` | AC-19, AC-20 |
| T-BC06-A17 | `GetPolicyPage(PRIVACY_POLICY, AR)` | title, body, lastUpdatedAt | AC-21 |
| T-BC06-A18 | CMS adapter throws after cache warm | stale content served; cold cache → `CONTENT_SOURCE_UNAVAILABLE` | AC-09 |
| T-BC06-A19 | `ContentQueries.featuredJobPostingIds()` over the fixture picks | ordered `List<JobPostingId>` per INV-12; CMS down with cold cache → empty list, no exception | AC-22 |
| T-BC06-A20 | `findArticleUrl("partner-onboarding-guide", AR)` with help article AR+EN | `https://<base>/ar/help/partner-onboarding-guide`; EN-only article requested in AR → `/en/help/…`; news slug → `/ar/news/<slug>`; draft or unknown slug → empty | AC-23 |
| T-BC06-A21 | help and news share slug `x` | help URL returned | INV-13 |

### §13.3 Integration (Testcontainers PostgreSQL; WireMock for CMS)

| ID | Scenario | Expected | Trace |
|---|---|---|---|
| T-BC06-I01 | Flyway V1 (with `db/kernel`) | schema `content` with `help_feedback`, `outbox`, `inbox`; no user-ID column; no content tables; no cross-schema FK | §11, INV-11 |
| T-BC06-I02 | `HeadlessCmsContentReader` against WireMock CMS responses (Strapi shape) incl. draft and retired items and `featured_job_posting` entries | mapping correct (incl. `slug`, `jobPostingId` → `JobPostingId`); drafts/retired filtered | AC-01, AC-15, AC-22 |
| T-BC06-I03 | MockMvc `POST /help-articles/{ref}/feedback` as guest | 201; row persisted | AC-16 |
| T-BC06-I04 | MockMvc `GET /admin/help-feedback-summaries` as JOB_SEEKER / CONTENT_EDITOR `mfa=false` / CONTENT_EDITOR `mfa=true` | 403 `COMMON_FORBIDDEN` / 403 `COMMON_MFA_REQUIRED` / 200 | AC-17 |
| T-BC06-I05 | MockMvc `GET /news-articles/latest` with warm cache, CMS latency 2 s | response < 300 ms from cache | AC-08 (US-04 AC3) |
| T-BC06-I06 | Webhook `POST /content-cache-evictions` with valid secret then read (incl. a changed featured pick) | fresh content; invalid secret → 401 | AC-09, AC-22 |
| T-BC06-I07 | MockMvc `GET /dashboard-news` with stub header `roles=EMPLOYER_OWNER` | employer-audience news (role derived from kernel `Actor`) | AC-03, AC-24 |

---

## §14 Acceptance

### §14.1 Worked slice — `SubmitHelpFeedback`

Content publishes no events, so the slice ends at the repository (outbox not used).

1. **Endpoint.** `POST /api/v1/help-articles/faq-registration-otp/feedback` `{ "helpful": false, "comment": "الرمز لم يصل", "commentLanguage": "ar" }` → `HelpFeedbackController.submit(ref, HelpFeedbackRequest)` → `SubmitHelpFeedbackCommand`.
2. **Handler.** `SubmitHelpFeedbackHandler.handle(cmd)` (one transaction, K-41):
   - `contentQueryService.findHelp(ContentRef.of(ref), any language)` (cached `ContentReader`); absent or not visible → `CONTENT_HELP_ARTICLE_NOT_FOUND` (404).
   - `HelpFeedbackFactory.create(ref, false, comment, AR, clock)` → `CONTENT_FEEDBACK_COMMENT_TOO_LONG` (422) if > 500 chars.
3. **Record.** `HelpFeedback(id=UUID, helpArticleRef, helpful=false, comment, AR, submittedAt=now)`.
4. **Repository.** `helpFeedbackRepository.save(feedback)` → `content.help_feedback`.
5. **Outbox.** none (no Content events in Phase 1).
6. **Response.** 201 `{ "feedbackId": "…" }`. Editors see the result through `GET /api/v1/admin/help-articles/{ref}/feedback-summary`.
Tests: T-BC06-U09, A13, A14, I03, I04.

### §14.2 Acceptance criteria

| ID | Testable statement | Trace |
|---|---|---|
| AC-BC06-01 | Only published articles are returned by every news endpoint; draft and unpublished articles return 404 / are absent from lists. | US-72 AC1 |
| AC-BC06-02 | News articles are served in Arabic or English as requested; when one version is missing the other is returned with `language` and `availableLanguages`. | US-72 AC4 |
| AC-BC06-03 | Dashboard news for a seeker or employer contains published news matching their role and, when given, sector and governorate. | US-73 AC1 |
| AC-BC06-04 | When no news matches the user's audience, general platform news is returned and `fallbackUsed=true`. | US-73 AC2 |
| AC-BC06-05 | The news archive can be searched by keyword, category, tag and date range (and kind). | US-74 AC2, US-72 AC3 |
| AC-BC06-06 | Past published articles remain retrievable from the archive regardless of age. | US-74 AC1 |
| AC-BC06-07 | Article bodies are served as sanitized rich text with images and allow-listed embedded media. | US-72 AC2 |
| AC-BC06-08 | `GET /news-articles/latest` returns the newest published news and career-advice articles for the homepage, served from cache in < 300 ms when warm. | US-04 AC1 (news part), AC3 |
| AC-BC06-09 | A newly published or changed article becomes visible through the API within the cache TTL (or immediately after a CMS webhook) without a deployment; if the CMS is down, cached content is served. | US-04 AC2, US-77 AC1 |
| AC-BC06-10 | The help center returns FAQs and separate lists of laws/regulations and contract-type regulations (`kind` filter). | US-75 AC1 |
| AC-BC06-11 | Help content can be filtered by topic and by audience role (job seeker, employer, partner). | US-75 AC2 |
| AC-BC06-12 | Help content can be searched by keyword in Arabic and in English. | US-75 AC3 |
| AC-BC06-13 | Context help is returned for a page key and optional field key, falling back to page-level help when no field help exists. | US-76 AC1 |
| AC-BC06-14 | Every help article response includes `lastUpdatedAt`. | US-77 AC2 |
| AC-BC06-15 | A help article retired in the CMS is no longer returned by search or by reference. | US-77 AC1 |
| AC-BC06-16 | Any user (incl. guest) can submit Yes/No feedback with an optional comment (≤ 500 chars) for a published help article. | US-78 AC1 |
| AC-BC06-17 | CONTENT_EDITOR and ADMIN (with MFA) can see per-article feedback counts, ratio and recent comments; other roles get 403. | US-78 AC2 |
| AC-BC06-18 | Guided tours are available per audience role (job seeker, employer) with ordered steps. | US-79 AC1 (content part) |
| AC-BC06-19 | Help content can include videos and interactive guides (media items of type VIDEO / EMBED). | US-79 AC2 |
| AC-BC06-20 | A video is exposed only if it has captions or a transcript. | US-79 AC3 |
| AC-BC06-21 | The privacy policy (and cookie policy) page is available in Arabic and English with `lastUpdatedAt`. | US-03 AC3 (content part) |
| AC-BC06-22 | `ContentQueries.featuredJobPostingIds()` returns the editors' currently active, published featured-job picks as `JobPostingId`s in display order (max 20, no duplicates), and an empty list instead of an error when the CMS is unavailable with a cold cache. | US-04 AC1 (featured part), XR-18, G-XQ-10 |
| AC-BC06-23 | `ContentQueries.findArticleUrl(slug, language)` returns the public front-end URL of a visible help or news article with that slug (language fallback applied), and empty for unknown, draft or retired slugs. | XR-18, G-XQ-10 (BC-08 onboarding guide) |
| AC-BC06-24 | Dashboard audience role is derived from the kernel `Actor` (`EMPLOYER_OWNER`/`EMPLOYER_RECRUITER` → EMPLOYER, `JOB_SEEKER` → JOB_SEEKER); no BC-01 API is called. | XR-03, G-XQ-03 |

---

## Appendix A — Open questions

| ID | Question | Type | Proposed default | Affects | Resolution |
|---|---|---|---|---|---|
| BC06-Q01 | Is authoring (create, draft, publish, unpublish, rich text, categories/tags, retire — US-72 AC1–3, US-77 AC1) done in an external headless CMS product, or must the module build it? | DEFAULTABLE | External headless CMS (Strapi or Directus, Arabic/RTL) configured with content types `news_article`, `help_article`, `context_help`, `guided_tour`, `policy_page`; CONTENT_EDITOR accounts in the CMS. The module reads only. Authoring ACs are verified by CMS configuration review + adapter contract tests (T-BC06-I02). | US-72, US-77, G0 | **Resolution: G-XQ-22** — external headless CMS does the authoring; BC-06 reads through `ContentReader` only; Foundations §7.3 updated; content type `featured_job_posting` added. Closed. |
| BC06-Q02 | CMS keys are strings, not UUIDs (convention: typed IDs wrap `UUID`). | DEFAULTABLE | `ContentRef(String value)` for CMS items; `HelpFeedbackId(UUID)` for our own record. | conventions | **Resolution: G.4 (accepted en bloc)**. Closed. |
| BC06-Q03 | US-73: where do the user's sector and location come from? Content has no sync link to BC-04 / BC-05. | DEFAULTABLE | Role from `CurrentUser`; sector (`INDUSTRY` code) and governorate passed by the client (which already loaded the profile). Articles carry audience tags in the CMS. No sync call to BC-04/BC-05. | US-73; BC-04, BC-05 | **Resolution: G.4 (accepted en bloc)** — role now from kernel `CurrentUser.actor()` (G-XQ-03). Closed. |
| BC06-Q04 | Should Content store user IDs (feedback author, guided-tour progress)? Content is not in the 7-context account-deletion list (TD §16.1). | DEFAULTABLE | No user IDs: feedback is anonymous; "first login" and "replay later" tour state are kept client-side. Keeps Content out of the deletion saga. | US-78, US-79, TD §16.1 | **Resolution: G.4 (accepted en bloc)**. Closed. |
| BC06-Q05 | Front-end-only ACs (US-03 AC1, AC2, AC4 cookie banner/consent; US-76 AC2 help without losing input; US-79 AC1 first-login offer, skip, replay) have no module in the build plan. | DEFAULTABLE | Traced as "gap: front-end" (same issue as BC01-Q11); backend supplies policy page, context help and tour content. | traceability, G0 | **Resolution: G-XQ-36** — "gap: front-end". Closed. |
| BC06-Q06 | Freshness vs. performance (US-04 AC2 vs AC3). | DEFAULTABLE | In-memory cache TTL 60 s; optional CMS webhook evicts immediately; stale content served up to 24 h if the CMS is down. | US-04, US-77 | **Resolution: G.4 (accepted en bloc)**. Closed. |
| BC06-Q07 | The CSV lists `ArticlePublished` as a Content event; the Event Map says Content publishes none in Phase 1. | DEFAULTABLE | No events in Phase 1 (Event Map wins). | BC-15 | **Resolution: G-XQ-37** — Event Map wins. Closed. |

No question remains open for BC-06.

---

## Appendix B — Traceability

| Story AC | Covered by | Note |
|---|---|---|
| US-03 AC1 | gap: front-end | cookie banner (G-XQ-36) |
| US-03 AC2 | gap: front-end | no analytics cookies when declined |
| US-03 AC3 | AC-BC06-21 | "link visible on every page" is front-end layout |
| US-03 AC4 | gap: front-end | consent remembered in a first-party cookie |
| US-04 AC1 | AC-BC06-08 (news / career advice), AC-BC06-22 (featured job selection) | rendering latest and featured jobs: BC-12 (uses `featuredJobPostingIds`) |
| US-04 AC2 | AC-BC06-09 | job part: BC-12 index on `JobPublished` |
| US-04 AC3 | AC-BC06-08 | page-level < 3 s also depends on BC-12 and front-end |
| US-72 AC1 | AC-BC06-01 | create/edit/draft/publish/unpublish in the external CMS (G-XQ-22) |
| US-72 AC2 | AC-BC06-07 | editor features in CMS |
| US-72 AC3 | AC-BC06-05 | assigning categories/tags in CMS |
| US-72 AC4 | AC-BC06-02 | |
| US-73 AC1 | AC-BC06-03, AC-BC06-24 | |
| US-73 AC2 | AC-BC06-04 | |
| US-74 AC1 | AC-BC06-06 | |
| US-74 AC2 | AC-BC06-05 | |
| US-75 AC1 | AC-BC06-10 | |
| US-75 AC2 | AC-BC06-11 | |
| US-75 AC3 | AC-BC06-12 | |
| US-76 AC1 | AC-BC06-13 | icon/tooltip rendering is front-end |
| US-76 AC2 | gap: front-end | help opens without losing input (G-XQ-36) |
| US-77 AC1 | AC-BC06-09, AC-BC06-15 | create/edit in CMS without deployment (G-XQ-22) |
| US-77 AC2 | AC-BC06-14 | |
| US-78 AC1 | AC-BC06-16 | control rendering is front-end |
| US-78 AC2 | AC-BC06-17 | |
| US-79 AC1 | AC-BC06-18 (tour content) | offer on first login, skip, replay: gap: front-end (BC06-Q04, G-XQ-36) |
| US-79 AC2 | AC-BC06-19 | |
| US-79 AC3 | AC-BC06-20 | |

Additional (design) ACs: AC-BC06-23 (XR-18, for BC-08 onboarding guide), AC-BC06-24 (XR-03).

---

## Appendix C — Revision notes for the orchestrator

| ID | Note | Owner to act |
|---|---|---|
| C-1 | `featuredJobPostingIds()` returns kernel `List<JobPostingId>` (Foundations §3.8 typed IDs) rather than the `List<UUID>` written in XR-18. Same wire value; BC-12's `FeaturedJobsPort` adapter unwraps if needed. | BC-12 reviser (adapter only) |
| C-2 | Editor endpoints moved to `/api/v1/admin/help-articles/{ref}/feedback-summary` and `/api/v1/admin/help-feedback-summaries` (Foundations §3.6, `AdminMfaFilter`). | FYI front-end |
| C-3 | The CMS configuration (`infra/cms/`) is a deliverable of this module but not Java; the build plan needs a slice or ops task for it (content types incl. `featured_job_posting`, AR/EN locales, webhook). | Planner / orchestrator |
