package org.jobsite.content.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.TourStep;
import org.jobsite.content.domain.policy.AccessibleMediaPolicy;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review S-2 / S-7: tour bodies go through the sanitizer; a tour without key sorts last. */
@Tag("BC-06")
class TourSanitizingTest {

  @Test
  void stepBodiesAreSanitizedAndNullKeysDoNotBreakSorting() {
    ContentViews views =
        new ContentViews(html -> "[clean]" + html, new AccessibleMediaPolicy(Set.of()));
    List<GuidedTour> tours =
        List.of(
            new GuidedTour(
                null,
                org.jobsite.content.domain.model.AudienceRole.ALL,
                Language.EN,
                List.of(new TourStep(1, "t", "Title", "<script>x</script>"))),
            new GuidedTour(
                "b",
                org.jobsite.content.domain.model.AudienceRole.JOB_SEEKER,
                Language.EN,
                List.of(new TourStep(2, "t2", "T2", "two"), new TourStep(1, "t1", "T1", "one"))));
    GetGuidedToursHandler handler =
        new GetGuidedToursHandler(new FakeReader().on("guidedTours", a -> tours).reader(), views);

    List<GuidedTourView> out =
        handler.handle(new GetGuidedTours(AudienceRole.JOB_SEEKER, Language.EN)).value();

    assertThat(out).extracting(GuidedTourView::tourKey).containsExactly("b", null);
    assertThat(out.get(0).steps())
        .extracting(TourStepView::body)
        .containsExactly("[clean]one", "[clean]two");
    assertThat(out.get(0).steps().get(0).title()).isEqualTo("T1");
    assertThat(out.get(1).steps().get(0).body()).isEqualTo("[clean]<script>x</script>");
  }
}
