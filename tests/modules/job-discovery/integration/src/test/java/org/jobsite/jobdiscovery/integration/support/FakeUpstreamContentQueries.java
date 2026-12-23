package org.jobsite.jobdiscovery.integration.support;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.content.contracts.api.NewsSummaryView;

/** Fake of the BC-06 {@link ContentQueries}: only the featured job ids are used by BC-12. */
public final class FakeUpstreamContentQueries implements ContentQueries {

  private final List<JobPostingId> featured = new CopyOnWriteArrayList<>();

  public void featured(JobPostingId... ids) {
    featured.clear();
    featured.addAll(List.of(ids));
  }

  public void reset() {
    featured.clear();
  }

  @Override
  public List<JobPostingId> featuredJobPostingIds() {
    return List.copyOf(featured);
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
  public Optional<URI> findArticleUrl(String slug, Language language) {
    return Optional.empty();
  }
}
