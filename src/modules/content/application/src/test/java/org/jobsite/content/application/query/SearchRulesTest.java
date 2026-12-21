package org.jobsite.content.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.HelpSearchCriteria;
import org.jobsite.content.domain.model.NewsSearchCriteria;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review B-2 (bounded guest input) and S-3 (role rule re-applied). */
@Tag("BC-06")
class SearchRulesTest {

  private final AtomicReference<NewsSearchCriteria> news = new AtomicReference<>();
  private final AtomicReference<HelpSearchCriteria> help = new AtomicReference<>();

  private final SearchNewsHandler searchNews =
      new SearchNewsHandler(
          new FakeReader()
              .on(
                  "searchNews",
                  a -> {
                    news.set((NewsSearchCriteria) a[0]);
                    return new ContentPage<>(List.of(), 0, 1, 0);
                  })
              .reader());

  private Result<?> news(String category, String tag, LocalDate from, LocalDate to) {
    return searchNews.handle(
        new SearchNews(null, category, tag, from, to, null, Language.EN, 0, 20));
  }

  private static void assertInvalid(Result<?> r) {
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(ContentErrors.INVALID_QUERY);
  }

  @Test
  void categoryAndTagAreBoundedAndNormalized() {
    assertInvalid(news("c".repeat(101), null, null, null));
    assertInvalid(news(null, "t".repeat(101), null, null));
    assertThat(news.get()).isNull();

    assertThat(news(" c ".repeat(1) + "x".repeat(97), "  ", null, null).isSuccess()).isTrue();
    assertThat(news.get().category()).isEqualTo("c " + "x".repeat(97));
    assertThat(news.get().tag()).isNull();

    assertThat(news("c".repeat(100), "t".repeat(100), null, null).isSuccess()).isTrue();
    assertThat(news.get().category()).hasSize(100);
    assertThat(news.get().tag()).hasSize(100);
  }

  @Test
  void datesAreBounded() {
    assertInvalid(news(null, null, LocalDate.of(1999, 12, 31), null));
    assertInvalid(news(null, null, null, LocalDate.of(2101, 1, 1)));
    assertThat(news(null, null, LocalDate.of(2000, 1, 1), LocalDate.of(2100, 12, 31)).isSuccess())
        .isTrue();
  }

  @Test
  void pagingDepthIsBounded() {
    assertInvalid(
        searchNews.handle(
            new SearchNews(null, null, null, null, null, null, Language.EN, 100, 100)));
    assertInvalid(
        searchNews.handle(
            new SearchNews(
                null, null, null, null, null, null, Language.EN, Integer.MAX_VALUE, 100)));
    assertThat(
            searchNews
                .handle(new SearchNews(null, null, null, null, null, null, Language.EN, 99, 100))
                .isSuccess())
        .isTrue();
  }

  private static HelpArticle helpFor(
      String ref, Set<org.jobsite.content.domain.model.AudienceRole> roles) {
    return new HelpArticle(
        new ContentRef(ref),
        "help-" + ref,
        HelpKind.HELP,
        null,
        roles,
        Language.EN,
        null,
        "t",
        null,
        null,
        PublicationStatus.PUBLISHED,
        false,
        Samples.T0);
  }

  @Test
  void helpSearchKeepsTheRoleAllAndRolelessArticlesOnly() {
    SearchHelpHandler handler =
        new SearchHelpHandler(
            new FakeReader()
                .on(
                    "searchHelp",
                    a -> {
                      help.set((HelpSearchCriteria) a[0]);
                      return new ContentPage<>(
                          List.of(
                              helpFor(
                                  "1",
                                  Set.of(org.jobsite.content.domain.model.AudienceRole.EMPLOYER)),
                              helpFor(
                                  "2", Set.of(org.jobsite.content.domain.model.AudienceRole.ALL)),
                              helpFor("3", Set.of()),
                              helpFor(
                                  "4",
                                  Set.of(
                                      org.jobsite.content.domain.model.AudienceRole.JOB_SEEKER))),
                          0,
                          10,
                          4);
                    })
                .reader());

    var page =
        handler
            .handle(new SearchHelp(null, " t ", AudienceRole.EMPLOYER, null, Language.EN, 0, 10))
            .value();
    assertThat(page.items()).extracting(HelpSummaryView::ref).containsExactly("1", "2", "3");
    assertThat(help.get().topic()).isEqualTo("t");
    assertThat(help.get().role()).isEqualTo(org.jobsite.content.domain.model.AudienceRole.EMPLOYER);

    var all = handler.handle(new SearchHelp(null, null, null, null, Language.EN, 0, 10)).value();
    assertThat(all.items()).hasSize(4);

    assertInvalid(
        handler.handle(new SearchHelp(null, "x".repeat(101), null, null, Language.EN, 0, 10)));
  }
}
