package org.jobsite.content.application.query;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.policy.AudienceMatcher;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.policy.DashboardNewsPolicy;
import org.jobsite.content.domain.policy.DashboardNewsPolicy.DashboardSelection;
import org.jobsite.content.domain.port.ContentReader;

/** Dashboard selection shared by GetDashboardNews and GetAudienceNews (INV-04). */
final class AudienceNews {

  /** Fetched per audience and language and cached. */
  static final int FETCH = 100;

  private AudienceNews() {}

  static Result<DashboardNewsView> select(
      ContentReader reader,
      AudienceRole role,
      String sector,
      String governorate,
      Language lang,
      int limit) {
    Result<DashboardNewsView> invalid = Reads.checkLimit(lang, limit);
    if (invalid != null) {
      return invalid;
    }
    Optional<String> s = blankToEmpty(sector);
    Optional<String> g = blankToEmpty(governorate);
    Audience audience =
        new Audience(Set.of(role), s.map(Set::of).orElse(null), g.map(Set::of).orElse(null));
    return Reads.guarded(() -> {
      List<NewsArticle> visible =
          reader.newsForAudience(audience, lang, FETCH).stream()
              .filter(ContentVisibilityPolicy::isVisible)
              .sorted(ContentViews.NEWEST_FIRST)
              .toList();
      List<NewsArticle> matches =
          visible.stream().filter(a -> AudienceMatcher.targets(a.audience(), role, s, g)).toList();
      DashboardSelection selection =
          DashboardNewsPolicy.select(
              matches,
              () -> visible.stream().filter(a -> AudienceMatcher.isGeneral(a.audience())).toList(),
              limit);
      return Result.success(
          new DashboardNewsView(
              selection.items().stream().map(ContentViews::summary).toList(),
              selection.fallbackUsed()));
    });
  }

  private static Optional<String> blankToEmpty(String value) {
    return value == null || value.isBlank() ? Optional.empty() : Optional.of(value.strip());
  }
}
