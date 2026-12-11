package org.jobsite.content.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.NewsSearchCriteria;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Domain {@code ContentPage} to kernel {@code Page}, criteria mapping and validation. */
@Tag("BC-06")
class SearchNewsPagingTest {

  private final AtomicReference<NewsSearchCriteria> seen = new AtomicReference<>();

  private SearchNewsHandler handler(ContentPage<?> page) {
    return new SearchNewsHandler(
        new FakeReader()
            .on(
                "searchNews",
                a -> {
                  seen.set((NewsSearchCriteria) a[0]);
                  return page;
                })
            .reader());
  }

  private static SearchNews query(String q, int page, int size) {
    return new SearchNews(q, null, null, null, null, null, Language.EN, page, size);
  }

  @Test
  void mapsItemsAndKeepsRequestedPageSizeAndCmsTotal() {
    ContentPage<?> cms =
        new ContentPage<>(
            List.of(
                Samples.news("a", Audience.everyone(), Samples.T0),
                Samples.news("d", Audience.everyone(), null, PublicationStatus.DRAFT),
                Samples.news("b", Audience.everyone(), Samples.T0)),
            7,
            99,
            42);

    Result<Page<NewsSummaryView>> r = handler(cms).handle(query(" jobs ", 2, 3));

    Page<NewsSummaryView> page = r.value();
    assertThat(page.items()).extracting(NewsSummaryView::slug).containsExactly("a", "b");
    assertThat(page.page()).isEqualTo(2);
    assertThat(page.size()).isEqualTo(3);
    assertThat(page.totalItems()).isEqualTo(42);
    assertThat(page.items().get(0).kind()).isEqualTo(ArticleKind.NEWS);
    assertThat(seen.get().q()).isEqualTo("jobs");
    assertThat(seen.get().page()).isEqualTo(2);
    assertThat(seen.get().size()).isEqualTo(3);
    assertThat(seen.get().lang()).isEqualTo(Language.EN);
  }

  @Test
  void negativeCmsTotalBecomesZero() {
    Page<NewsSummaryView> page =
        handler(new ContentPage<>(List.of(), 0, 20, -1)).handle(query(null, 0, 20)).value();
    assertThat(page.totalItems()).isZero();
    assertThat(page.items()).isEmpty();
  }

  @Test
  void kindIsPassedAsDomainKind() {
    handler(new ContentPage<>(List.of(), 0, 1, 0))
        .handle(
            new SearchNews(
                null, "c", "t", null, null, ArticleKind.CAREER_ADVICE, Language.AR, 0, 1));
    assertThat(seen.get().kind())
        .isEqualTo(org.jobsite.content.domain.model.ArticleKind.CAREER_ADVICE);
    assertThat(seen.get().category()).isEqualTo("c");
    assertThat(seen.get().tag()).isEqualTo("t");
  }

  @Test
  void invalidInputNeverReachesTheCms() {
    SearchNewsHandler h = handler(new ContentPage<HelpArticle>(List.of(), 0, 1, 0));
    assertInvalid(h.handle(query("   ", 0, 20)));
    assertInvalid(h.handle(query("x".repeat(101), 0, 20)));
    assertInvalid(h.handle(query(null, -1, 20)));
    assertInvalid(h.handle(query(null, 0, 0)));
    assertInvalid(h.handle(query(null, 0, 101)));
    assertInvalid(h.handle(new SearchNews(null, null, null, null, null, null, null, 0, 20)));
    assertInvalid(
        h.handle(
            new SearchNews(
                null,
                null,
                null,
                LocalDate.of(2026, 12, 6),
                LocalDate.of(2026, 12, 3),
                null,
                Language.EN,
                0,
                20)));
    assertThat(seen.get()).isNull();

    assertThat(h.handle(query("x".repeat(100), 0, 100)).isSuccess()).isTrue();
    assertThat(
            h.handle(
                    new SearchNews(
                        null,
                        null,
                        null,
                        LocalDate.of(2026, 12, 3),
                        LocalDate.of(2026, 12, 3),
                        null,
                        Language.EN,
                        0,
                        1))
                .isSuccess())
        .isTrue();
  }

  @Test
  void cmsDownBecomesSourceUnavailable() {
    SearchNewsHandler h =
        new SearchNewsHandler(
            new FakeReader()
                .on(
                    "searchNews",
                    a -> {
                      throw new ContentSourceUnavailableException(new RuntimeException("down"));
                    })
                .reader());
    assertThat(h.handle(query(null, 0, 20)).error().code())
        .isEqualTo(ContentErrors.SOURCE_UNAVAILABLE);
  }

  private static void assertInvalid(Result<?> r) {
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(ContentErrors.INVALID_QUERY);
  }
}
