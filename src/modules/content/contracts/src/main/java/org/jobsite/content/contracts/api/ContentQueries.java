package org.jobsite.content.contracts.api;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Read API over published CMS content (package §9.3). Values are cached (INV-10) and degrade to an
 * empty result when the CMS is down with a cold cache, so callers never fail because of Content.
 */
public interface ContentQueries {

  /** Latest published articles, optionally of one kind, newest first. */
  List<NewsSummaryView> latestNews(Optional<ArticleKind> kind, Language language, int limit);

  /** Articles targeted at the dashboard of the given audience, sector and governorate. */
  List<NewsSummaryView> dashboardNews(
      AudienceRole role,
      Optional<String> sectorCode,
      Optional<String> governorateCode,
      Language language,
      int limit);

  /**
   * Featured postings for the BC-12 homepage, in editor order (XR-18). May contain postings that
   * are no longer published; BC-12 drops them.
   */
  List<JobPostingId> featuredJobPostingIds();

  /** URL of a visible article (BC-08 onboarding guide, XR-18); empty if not visible. */
  Optional<URI> findArticleUrl(String slug, Language language);
}
