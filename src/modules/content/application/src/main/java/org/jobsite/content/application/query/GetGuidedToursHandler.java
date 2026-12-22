package org.jobsite.content.application.query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;

/**
 * GetGuidedTours: tours of the role and of ALL, by tourKey, steps by order (Q-BC06-PL-13); the
 * other language when the requested one has none (INV-02).
 */
public final class GetGuidedToursHandler
    implements NonTransactionalQueryHandler<GetGuidedTours, List<GuidedTourView>> {

  private static final Comparator<GuidedTour> BY_KEY =
      Comparator.comparing(GuidedTour::tourKey, Comparator.nullsLast(Comparator.naturalOrder()));

  private final ContentReader reader;
  private final ContentViews views;

  public GetGuidedToursHandler(ContentReader reader, ContentViews views) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.views = Objects.requireNonNull(views, "views");
  }

  @Override
  public Class<GetGuidedTours> queryType() {
    return GetGuidedTours.class;
  }

  @Override
  public Result<List<GuidedTourView>> handle(GetGuidedTours q) {
    if (q.role() == null || q.lang() == null) {
      return Result.failure(ContentErrors.invalidQuery("role and lang are required"));
    }
    AudienceRole role = ContentViews.domain(q.role());
    return Reads.guarded(() -> {
      for (Language l : LanguageFallbackPolicy.order(q.lang())) {
        List<GuidedTourView> tours =
            reader.guidedTours(role, l).stream()
                .filter(t -> t.language() == l)
                .filter(t -> t.role() == role || t.role() == AudienceRole.ALL)
                .sorted(BY_KEY)
                .map(views::tour)
                .toList();
        if (!tours.isEmpty()) {
          return Result.success(tours);
        }
      }
      return Result.success(List.of());
    });
  }
}
