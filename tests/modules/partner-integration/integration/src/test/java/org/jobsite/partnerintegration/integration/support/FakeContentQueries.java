package org.jobsite.partnerintegration.integration.support;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.content.contracts.api.NewsSummaryView;

/**
 * Fake BC-06 {@link ContentQueries}: only {@code findArticleUrl} is used by BC-08 (XR-18). It
 * answers for the slug {@code partner-onboarding-guide} with a per-language URL while visible.
 */
public final class FakeContentQueries implements ContentQueries {

  public static final String SLUG = "partner-onboarding-guide";

  private volatile boolean visible = true;

  public static URI guideUrl(Language language) {
    return URI.create(
        "https://jobsite.test/" + language.name().toLowerCase(Locale.ROOT) + "/help/" + SLUG);
  }

  @Override
  public List<NewsSummaryView> latestNews(
      Optional<ArticleKind> kind, Language language, int limit) {
    return List.of();
  }

  @Override
  public List<NewsSummaryView> dashboardNews(
      AudienceRole role,
      Optional<String> sectorCode,
      Optional<String> governorateCode,
      Language language,
      int limit) {
    return List.of();
  }

  @Override
  public List<JobPostingId> featuredJobPostingIds() {
    return List.of();
  }

  @Override
  public Optional<URI> findArticleUrl(String slug, Language language) {
    return visible && SLUG.equals(slug) ? Optional.of(guideUrl(language)) : Optional.empty();
  }

  public void setVisible(boolean visible) {
    this.visible = visible;
  }
}
