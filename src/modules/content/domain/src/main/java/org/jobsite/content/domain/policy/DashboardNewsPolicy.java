package org.jobsite.content.domain.policy;

import java.util.List;
import java.util.function.Supplier;
import org.jobsite.content.domain.model.NewsArticle;

/** INV-04: audience matches, else general news with {@code fallbackUsed} (Q-BC06-PL-06). */
public final class DashboardNewsPolicy {

  private DashboardNewsPolicy() {}

  /** The selection and whether the general fallback was used. */
  public record DashboardSelection(List<NewsArticle> items, boolean fallbackUsed) {

    /** Copies the items. */
    public DashboardSelection {
      items = List.copyOf(items);
    }
  }

  public static DashboardSelection select(
      List<NewsArticle> audienceMatches, Supplier<List<NewsArticle>> general, int limit) {
    if (!audienceMatches.isEmpty()) {
      return new DashboardSelection(audienceMatches.stream().limit(limit).toList(), false);
    }
    return new DashboardSelection(general.get().stream().limit(limit).toList(), true);
  }
}
