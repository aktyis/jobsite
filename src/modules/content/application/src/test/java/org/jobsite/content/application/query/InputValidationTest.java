package org.jobsite.content.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.model.PublicationStatus;
import org.jobsite.content.domain.model.TourStep;
import org.jobsite.content.domain.policy.AccessibleMediaPolicy;
import org.jobsite.content.domain.port.ContentReader;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Mutation audit T3, T4, T5, T7: missing input, limits and defensive re-filters. */
@Tag("BC-06")
class InputValidationTest {

  /** A reader that fails the test when called. */
  private final ContentReader untouched = new FakeReader().reader();

  private final ContentViews views =
      new ContentViews(html -> html, new AccessibleMediaPolicy(Set.of()));

  private static void assertCode(Result<?> r, String code) {
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  @Test
  void missingInputIsRejectedBeforeTheReader() {
    String invalid = ContentErrors.INVALID_QUERY;
    String notFound = ContentErrors.NOT_FOUND;
    var ctx = new GetContextHelpHandler(untouched, views);
    assertCode(ctx.handle(new GetContextHelp("p", null, null)), invalid);
    assertCode(ctx.handle(new GetContextHelp(null, null, Language.EN)), invalid);
    assertCode(ctx.handle(new GetContextHelp(" ", null, Language.EN)), invalid);

    var help = new GetHelpArticleHandler(untouched, views);
    assertCode(help.handle(new GetHelpArticle("s", null)), invalid);
    assertCode(help.handle(new GetHelpArticle(" ", Language.EN)), notFound);
    assertCode(help.handle(new GetHelpArticle(null, Language.EN)), notFound);

    var news = new GetNewsArticleHandler(untouched, views);
    assertCode(news.handle(new GetNewsArticle("s", null)), invalid);
    assertCode(news.handle(new GetNewsArticle(" ", Language.EN)), notFound);
    assertCode(news.handle(new GetNewsArticle(null, Language.EN)), notFound);

    var policy = new GetPolicyPageHandler(untouched, views);
    assertCode(policy.handle(new GetPolicyPage(null, Language.EN)), invalid);
    assertCode(policy.handle(new GetPolicyPage(PolicyPageKey.PRIVACY_POLICY, null)), invalid);

    var url = new FindArticleUrlHandler(untouched, URI.create("https://jobsite.example"));
    assertCode(url.handle(new FindArticleUrl("s", null)), invalid);

    var tours = new GetGuidedToursHandler(untouched, views);
    assertCode(tours.handle(new GetGuidedTours(null, Language.EN)), invalid);
    assertCode(tours.handle(new GetGuidedTours(AudienceRole.ALL, null)), invalid);

    var latest = new GetLatestNewsHandler(untouched);
    assertCode(latest.handle(new GetLatestNews(null, null, 5)), invalid);
    assertCode(latest.handle(new GetLatestNews(null, Language.EN, 0)), invalid);
    assertCode(latest.handle(new GetLatestNews(null, Language.EN, 21)), invalid);

    var audience = new GetAudienceNewsHandler(untouched);
    assertCode(
        audience.handle(new GetAudienceNews(AudienceRole.ALL, null, null, null, 5)), invalid);
  }

  @Test
  void dashboardForAnActorWithoutAudienceRoleIsForbidden() {
    Actor admin =
        Actor.user(
            new UserAccountId(UUID.fromString("00000000-0000-4000-a000-00000000ad01")),
            Set.of(Role.ADMIN),
            true);
    assertCode(
        new GetDashboardNewsHandler(untouched)
            .handle(new GetDashboardNews(admin, null, null, Language.EN, 5)),
        ContentErrors.FORBIDDEN);
  }

  private static NewsArticle news(
      String slug, org.jobsite.content.domain.model.ArticleKind kind, Instant at) {
    return new NewsArticle(
        new ContentRef(slug),
        slug,
        kind,
        Language.EN,
        null,
        slug,
        null,
        null,
        null,
        null,
        Audience.everyone(),
        null,
        PublicationStatus.PUBLISHED,
        at,
        null);
  }

  @Test
  void latestNewsReFiltersTheKindAndAcceptsLimitTwenty() {
    List<NewsArticle> mixed =
        List.of(
            news("n1", org.jobsite.content.domain.model.ArticleKind.NEWS, Samples.T0),
            news(
                "c1",
                org.jobsite.content.domain.model.ArticleKind.CAREER_ADVICE,
                Samples.T0.plusSeconds(5)));
    var handler = new GetLatestNewsHandler(new FakeReader().on("latestNews", a -> mixed).reader());

    assertThat(
            handler.handle(new GetLatestNews(ArticleKind.CAREER_ADVICE, Language.EN, 20)).value())
        .extracting(NewsSummaryView::slug)
        .containsExactly("c1");
    assertThat(handler.handle(new GetLatestNews(null, Language.EN, 1)).value())
        .extracting(NewsSummaryView::slug)
        .containsExactly("c1");
  }

  @Test
  void toursInTheWrongLanguageAreNotServedAndNoToursIsAnEmptyList() {
    GuidedTour arOnly =
        new GuidedTour(
            "t",
            org.jobsite.content.domain.model.AudienceRole.ALL,
            Language.AR,
            List.of(new TourStep(1, "x", "ع", "ع")));
    var handler =
        new GetGuidedToursHandler(
            new FakeReader()
                .on("guidedTours", a -> a[1] == Language.EN ? List.of(arOnly) : List.of())
                .reader(),
            views);
    Result<List<GuidedTourView>> r =
        handler.handle(new GetGuidedTours(AudienceRole.ALL, Language.EN));
    assertThat(r.isSuccess()).isTrue();
    assertThat(r.value()).isEmpty();

    var fallback =
        new GetGuidedToursHandler(
            new FakeReader().on("guidedTours", a -> List.of(arOnly)).reader(), views);
    assertThat(fallback.handle(new GetGuidedTours(AudienceRole.ALL, Language.EN)).value())
        .singleElement()
        .satisfies(t -> assertThat(t.language()).isEqualTo(Language.AR));
  }

  @Test
  void featuredPicksWithoutIdAreNotServed() {
    UUID a = UUID.fromString("00000000-0000-4000-b000-00000000000a");
    List<FeaturedJobPick> picks =
        List.of(
            new FeaturedJobPick(
                new ContentRef("1"), null, 0, null, null, PublicationStatus.PUBLISHED),
            new FeaturedJobPick(
                new ContentRef("2"),
                new JobPostingId(a),
                1,
                null,
                null,
                PublicationStatus.PUBLISHED));
    var handler =
        new GetFeaturedJobPostingIdsHandler(
            new FakeReader().on("featuredJobPicks", x -> picks).reader(),
            java.time.Clock.fixed(Samples.T0, java.time.ZoneOffset.UTC),
            20);
    assertThat(handler.handle(new GetFeaturedJobPostingIds()).value())
        .containsExactly(new JobPostingId(a));
  }
}
