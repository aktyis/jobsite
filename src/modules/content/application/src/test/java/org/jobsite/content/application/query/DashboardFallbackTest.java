package org.jobsite.content.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** AC-BC06-04: ALL-only articles are the general news that replace missing audience matches. */
@Tag("BC-06")
class DashboardFallbackTest {

  private static final Audience ICT_SEEKERS =
      new Audience(
          Set.of(org.jobsite.content.domain.model.AudienceRole.JOB_SEEKER), Set.of("ICT"), null);
  private static final Audience EMPLOYERS =
      new Audience(Set.of(org.jobsite.content.domain.model.AudienceRole.EMPLOYER), null, null);

  private final List<NewsArticle> cms =
      List.of(
          Samples.news("general-old", Audience.everyone(), Samples.T0),
          Samples.news("ict-fair", ICT_SEEKERS, Samples.T0.plusSeconds(10)),
          Samples.news("employer-subsidy", EMPLOYERS, Samples.T0.plusSeconds(20)),
          Samples.news("general-new", Audience.everyone(), Samples.T0.plusSeconds(30)),
          Samples.news(
              "general-draft",
              Audience.everyone(),
              Samples.T0.plusSeconds(40),
              PublicationStatus.DRAFT));

  private final GetAudienceNewsHandler handler =
      new GetAudienceNewsHandler(new FakeReader().on("newsForAudience", a -> cms).reader());

  private DashboardNewsView ask(AudienceRole role, String sector, int limit) {
    Result<DashboardNewsView> r =
        handler.handle(new GetAudienceNews(role, sector, null, Language.EN, limit));
    return r.value();
  }

  private static List<String> slugs(DashboardNewsView v) {
    return v.items().stream().map(NewsSummaryView::slug).toList();
  }

  @Test
  void targetedNewsOnlyNoGeneralMixedIn() {
    DashboardNewsView v = ask(AudienceRole.JOB_SEEKER, "ICT", 10);
    assertThat(v.fallbackUsed()).isFalse();
    assertThat(slugs(v)).containsExactly("ict-fair");
  }

  @Test
  void noTargetedNewsFallsBackToAllOnlyNewsNewestFirstWithoutDrafts() {
    DashboardNewsView v = ask(AudienceRole.JOB_SEEKER, "AGRICULTURE", 10);
    assertThat(v.fallbackUsed()).isTrue();
    assertThat(slugs(v)).containsExactly("general-new", "general-old");
  }

  @Test
  void fallbackRespectsTheLimit() {
    assertThat(slugs(ask(AudienceRole.PARTNER, null, 1))).containsExactly("general-new");
  }

  @Test
  void blankSectorCountsAsNoSector() {
    DashboardNewsView v = ask(AudienceRole.EMPLOYER, "  ", 10);
    assertThat(v.fallbackUsed()).isFalse();
    assertThat(slugs(v)).containsExactly("employer-subsidy");
  }

  @Test
  void missingRoleOrBadLimitIsInvalid() {
    assertThat(handler.handle(new GetAudienceNews(null, null, null, Language.EN, 5)).error().code())
        .isEqualTo(ContentErrors.INVALID_QUERY);
    assertThat(
            handler
                .handle(new GetAudienceNews(AudienceRole.ALL, null, null, Language.EN, 0))
                .error()
                .code())
        .isEqualTo(ContentErrors.INVALID_QUERY);
    assertThat(
            handler
                .handle(new GetAudienceNews(AudienceRole.ALL, null, null, Language.EN, 21))
                .error()
                .code())
        .isEqualTo(ContentErrors.INVALID_QUERY);
    assertThat(
            handler
                .handle(new GetAudienceNews(AudienceRole.ALL, null, null, Language.EN, 20))
                .isSuccess())
        .isTrue();
  }
}
