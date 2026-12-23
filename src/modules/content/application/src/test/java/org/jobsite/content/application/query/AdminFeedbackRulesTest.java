package org.jobsite.content.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.model.HelpFeedbackSort;
import org.jobsite.content.domain.model.HelpFeedbackSummary;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Mutation audit T2: bounds of the admin feedback queries (the handler is the only bound). */
@Tag("BC-06")
class AdminFeedbackRulesTest {

  static final Actor EDITOR =
      Actor.user(
          new UserAccountId(UUID.fromString("00000000-0000-4000-a000-00000000ad02")),
          Set.of(Role.CONTENT_EDITOR),
          true);

  private final List<String> calls = new ArrayList<>();
  private final HelpFeedbackRepository repo =
      new HelpFeedbackRepository() {
        @Override
        public void save(HelpFeedback f) {
          throw new UnsupportedOperationException();
        }

        @Override
        public Optional<HelpFeedback> findById(HelpFeedbackId id) {
          return Optional.empty();
        }

        @Override
        public HelpFeedbackSummary summaryFor(ContentRef ref, int recent) {
          calls.add("summaryFor " + ref.value() + " " + recent);
          return new HelpFeedbackSummary(ref, 3, 1, List.of());
        }

        @Override
        public ContentPage<HelpFeedbackSummary> summaries(
            HelpFeedbackSort sort, int page, int size, int recent) {
          calls.add("summaries " + sort + " " + page + " " + size);
          return new ContentPage<>(List.of(), page, size, 0);
        }
      };

  private final ListHelpFeedbackSummariesHandler list = new ListHelpFeedbackSummariesHandler(repo);
  private final GetHelpFeedbackSummaryHandler one = new GetHelpFeedbackSummaryHandler(repo);

  private static void assertInvalid(Result<?> r) {
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(ContentErrors.INVALID_QUERY);
  }

  @Test
  void listAcceptsSizeOneToHundredAndBothSorts() {
    assertThat(list.handle(new ListHelpFeedbackSummaries("total", 0, 1, EDITOR)).isSuccess())
        .isTrue();
    assertThat(
            list.handle(new ListHelpFeedbackSummaries("notHelpfulRatio", 0, 100, EDITOR))
                .isSuccess())
        .isTrue();
    assertThat(calls).containsExactly("summaries TOTAL 0 1", "summaries NOT_HELPFUL_RATIO 0 100");
  }

  @Test
  void listRejectsBadSortPageAndSize() {
    assertInvalid(list.handle(new ListHelpFeedbackSummaries("bogus", 0, 10, EDITOR)));
    assertInvalid(list.handle(new ListHelpFeedbackSummaries(null, 0, 10, EDITOR)));
    assertInvalid(list.handle(new ListHelpFeedbackSummaries("total", -1, 10, EDITOR)));
    assertInvalid(list.handle(new ListHelpFeedbackSummaries("total", 0, 0, EDITOR)));
    assertInvalid(list.handle(new ListHelpFeedbackSummaries("total", 0, 101, EDITOR)));
    assertThat(calls).isEmpty();
  }

  @Test
  void summaryAcceptsZeroToFiftyRecentComments() {
    HelpFeedbackSummaryView v = one.handle(new GetHelpFeedbackSummary("301", 0, EDITOR)).value();
    assertThat(v.ref()).isEqualTo("301");
    assertThat(v.helpfulRatio()).isEqualTo(0.75);
    assertThat(one.handle(new GetHelpFeedbackSummary("x".repeat(128), 50, EDITOR)).isSuccess())
        .isTrue();
    assertThat(calls).containsExactly("summaryFor 301 0", "summaryFor " + "x".repeat(128) + " 50");
  }

  @Test
  void summaryRejectsOutOfRangeCommentsAndBadRefs() {
    assertInvalid(one.handle(new GetHelpFeedbackSummary("301", -1, EDITOR)));
    assertInvalid(one.handle(new GetHelpFeedbackSummary("301", 51, EDITOR)));
    assertInvalid(one.handle(new GetHelpFeedbackSummary(" ", 5, EDITOR)));
    assertInvalid(one.handle(new GetHelpFeedbackSummary(null, 5, EDITOR)));
    assertInvalid(one.handle(new GetHelpFeedbackSummary("x".repeat(129), 5, EDITOR)));
    assertThat(calls).isEmpty();
  }
}
