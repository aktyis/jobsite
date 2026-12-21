package org.jobsite.content.domain.policy;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.content.domain.model.FeaturedJobPick;

/**
 * INV-12: published picks whose window contains now ({@code from <= now < until}, open ends),
 * ordered by display order then featuredFrom (open start first), without duplicates, at most max.
 */
public final class FeaturedJobsPolicy {

  private static final Comparator<FeaturedJobPick> ORDER =
      Comparator.comparingInt(FeaturedJobPick::displayOrder)
          .thenComparing(
              FeaturedJobPick::featuredFrom, Comparator.nullsFirst(Comparator.naturalOrder()));

  private FeaturedJobsPolicy() {}

  public static List<JobPostingId> select(List<FeaturedJobPick> picks, Instant now, int max) {
    if (max <= 0) {
      return List.of();
    }
    Set<JobPostingId> ids = new LinkedHashSet<>();
    picks.stream()
        .filter(ContentVisibilityPolicy::isVisible)
        .filter(p -> p.jobPostingId() != null)
        .filter(p -> inWindow(p, now))
        .sorted(ORDER)
        .forEach(p -> ids.add(p.jobPostingId()));
    return ids.stream().limit(max).toList();
  }

  static boolean inWindow(FeaturedJobPick pick, Instant now) {
    boolean started = pick.featuredFrom() == null || !now.isBefore(pick.featuredFrom());
    boolean notEnded = pick.featuredUntil() == null || now.isBefore(pick.featuredUntil());
    return started && notEnded;
  }
}
