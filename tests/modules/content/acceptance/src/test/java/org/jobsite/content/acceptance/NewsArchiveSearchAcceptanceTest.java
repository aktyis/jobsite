package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_ARCHIVE;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_CONSTRUCTION;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_CV_TIPS;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_DRAFT;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_EMPLOYER;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_ICT_FAIR;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_INTERVIEW;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_UNPUBLISHED;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_VOCATIONAL;
import static org.jobsite.content.acceptance.support.ContentHarness.slugs;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertSuccess;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentFixtures;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.application.query.GetNewsArticle;
import org.jobsite.content.application.query.NewsArticleView;
import org.jobsite.content.application.query.SearchNews;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Slice S2 — SearchNews over the archive (US-74, US-72 AC3), published only (INV-01, US-72 AC1), no
 * age limit (INV-03), CONTENT_INVALID_QUERY (slice plan S2: q blank after trim or longer than 100
 * characters, from after to, page/size outside Foundations §3.6: page ≥ 0, 1 ≤ size ≤ 100).
 *
 * <p>The fake CMS returns drafts and unpublished items in every result, so their absence shows the
 * application's visibility re-check (plan rule 4).
 */
@Tag("BC-06")
class NewsArchiveSearchAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  private Page<NewsSummaryView> search(
      String q, String category, String tag, LocalDate from, LocalDate to, ArticleKind kind) {
    return assertSuccess(
        content.bus.ask(new SearchNews(q, category, tag, from, to, kind, Language.EN, 0, 50)));
  }

  @Test
  @DisplayName(
      "T-BC06-A01 AC-BC06-05 AC-BC06-01 SearchNews(q=\"training\", EN) matches title or body, case-insensitive; drafts and unpublished excluded")
  void keyword() {
    Page<NewsSummaryView> page = search("training", null, null, null, null, null);

    assertThat(slugs(page.items()))
        .containsExactlyInAnyOrder(N_VOCATIONAL, N_INTERVIEW, N_ARCHIVE)
        .doesNotContain(N_DRAFT, N_UNPUBLISHED);
    assertThat(page.page()).isZero();
    assertThat(page.size()).isEqualTo(50);
  }

  @Test
  @DisplayName("T-BC06-A01 AC-BC06-05 the keyword is trimmed and matched case-insensitively")
  void keywordCaseAndTrim() {
    assertThat(slugs(search("  TRAINING ", null, null, null, null, null).items()))
        .containsExactlyInAnyOrder(N_VOCATIONAL, N_INTERVIEW, N_ARCHIVE);
  }

  @Test
  @DisplayName(
      "T-BC06-A02 AC-BC06-05 SearchNews by category returns the published articles of that category, the 3-year-old one included")
  void category() {
    assertThat(slugs(search(null, "training", null, null, null, null).items()))
        .containsExactlyInAnyOrder(N_VOCATIONAL, N_CONSTRUCTION, N_ARCHIVE);
  }

  @Test
  @DisplayName("T-BC06-A02 AC-BC06-05 SearchNews by tag")
  void tag() {
    assertThat(slugs(search(null, null, "safety", null, null, null).items()))
        .containsExactly(N_CONSTRUCTION);
  }

  @Test
  @DisplayName("T-BC06-A02 AC-BC06-05 SearchNews by date range (from, to inclusive)")
  void dateRange() {
    Page<NewsSummaryView> page =
        search(null, null, null, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 6), null);

    assertThat(slugs(page.items()))
        .containsExactlyInAnyOrder(N_CV_TIPS, N_ICT_FAIR, N_CONSTRUCTION, N_EMPLOYER);
  }

  @Test
  @DisplayName("AC-BC06-05 SearchNews by kind CAREER_ADVICE (unpublished career advice excluded)")
  void kind() {
    assertThat(slugs(search(null, null, null, null, null, ArticleKind.CAREER_ADVICE).items()))
        .containsExactlyInAnyOrder(N_CV_TIPS, N_INTERVIEW)
        .doesNotContain(N_UNPUBLISHED);
  }

  @Test
  @DisplayName(
      "T-BC06-A02 AC-BC06-06 INV-03 an article published 3 years ago is still found and readable")
  void archiveHasNoAgeLimit() {
    assertThat(slugs(search("2023", null, null, null, null, null).items())).contains(N_ARCHIVE);

    NewsArticleView old =
        assertSuccess(content.bus.ask(new GetNewsArticle(N_ARCHIVE, Language.EN)));
    assertThat(old.title()).isEqualTo("Training programme launched in 2023");
  }

  @Test
  @DisplayName(
      "AC-BC06-05 SearchNews summaries carry ref, slug, kind, language, title and publishedAt")
  void summaryFields() {
    NewsSummaryView v = search(null, null, "subsidy", null, null, null).items().get(0);

    assertThat(v.ref()).isEqualTo("n-105");
    assertThat(v.slug()).isEqualTo(N_EMPLOYER);
    assertThat(v.kind()).isEqualTo(ArticleKind.NEWS);
    assertThat(v.language()).isEqualTo(Language.EN);
    assertThat(v.title()).isEqualTo("Hiring subsidy for employers");
    assertThat(v.categories()).containsExactly("employers");
    assertThat(v.tags()).containsExactly("subsidy");
    assertThat(v.publishedAt()).isEqualTo(ContentFixtures.days(5));
  }

  @Test
  @DisplayName("T-BC06-A04 AC-BC06-01 GetNewsArticle for a draft slug fails CONTENT_NOT_FOUND")
  void draftNotFound() {
    assertFailure(content.bus.ask(new GetNewsArticle(N_DRAFT, Language.EN)), "CONTENT_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "T-BC06-A04 AC-BC06-01 GetNewsArticle for an unpublished slug fails CONTENT_NOT_FOUND")
  void unpublishedNotFound() {
    assertFailure(
        content.bus.ask(new GetNewsArticle(N_UNPUBLISHED, Language.AR)), "CONTENT_NOT_FOUND");
  }

  @Test
  @DisplayName("AC-BC06-01 GetNewsArticle for an unknown slug fails CONTENT_NOT_FOUND")
  void unknownNotFound() {
    assertFailure(
        content.bus.ask(new GetNewsArticle("no-such-article", Language.EN)), "CONTENT_NOT_FOUND");
  }

  @Test
  @DisplayName("AC-BC06-01 drafts and unpublished articles are absent from latest news")
  void latestExcludesDrafts() {
    assertThat(slugs(content.latestEn(20))).doesNotContain(N_DRAFT, N_UNPUBLISHED);
  }

  @ParameterizedTest(name = "q = \"{0}\"")
  @ValueSource(strings = {"", "   ", "\t "})
  @DisplayName("SearchNews with a keyword that is blank after trim fails CONTENT_INVALID_QUERY")
  void blankKeyword(String q) {
    assertFailure(
        content.bus.ask(new SearchNews(q, null, null, null, null, null, Language.EN, 0, 20)),
        "CONTENT_INVALID_QUERY");
  }

  @Test
  @DisplayName(
      "SearchNews with a keyword longer than 100 characters fails CONTENT_INVALID_QUERY; 100 is accepted")
  void keywordLength() {
    assertFailure(
        content.bus.ask(
            new SearchNews("a".repeat(101), null, null, null, null, null, Language.EN, 0, 20)),
        "CONTENT_INVALID_QUERY");
    assertThat(
            assertSuccess(
                    content.bus.ask(
                        new SearchNews(
                            "a".repeat(100), null, null, null, null, null, Language.EN, 0, 20)))
                .items())
        .isEmpty();
  }

  @Test
  @DisplayName("SearchNews with from after to fails CONTENT_INVALID_QUERY")
  void fromAfterTo() {
    assertFailure(
        content.bus.ask(
            new SearchNews(
                null,
                null,
                null,
                LocalDate.of(2026, 12, 6),
                LocalDate.of(2026, 12, 3),
                null,
                Language.EN,
                0,
                20)),
        "CONTENT_INVALID_QUERY");
  }

  @Test
  @DisplayName("SearchNews with page < 0, size < 1 or size > 100 fails CONTENT_INVALID_QUERY")
  void paging() {
    for (int[] ps : List.of(new int[] {-1, 20}, new int[] {0, 0}, new int[] {0, 101})) {
      assertFailure(
          content.bus.ask(
              new SearchNews("training", null, null, null, null, null, Language.EN, ps[0], ps[1])),
          "CONTENT_INVALID_QUERY");
    }
  }

  @Test
  @DisplayName(
      "AC-BC06-05 SearchNews pages through the matches: page 0 = 2 newest, page 1 = the third, totalItems 3")
  void secondPage() {
    ContentHarness only = new ContentHarness(false);
    for (int i = 1; i <= 3; i++) {
      only.cms.addNews(
          ContentFixtures.news(
              "p-" + i,
              "paged-" + i,
              org.jobsite.content.domain.model.ArticleKind.NEWS,
              Language.EN,
              Set.of(Language.EN),
              ContentFixtures.days(i),
              ContentFixtures.all(),
              "Paged training item " + i,
              "<p>Paged.</p>",
              List.of("training"),
              List.of("paged"),
              List.of(),
              PublicationStatus.PUBLISHED));
    }

    Page<NewsSummaryView> first =
        assertSuccess(
            only.bus.ask(
                new SearchNews(null, "training", null, null, null, null, Language.EN, 0, 2)));
    Page<NewsSummaryView> second =
        assertSuccess(
            only.bus.ask(
                new SearchNews(null, "training", null, null, null, null, Language.EN, 1, 2)));

    assertThat(slugs(first.items())).containsExactly("paged-1", "paged-2");
    assertThat(first.totalItems()).isEqualTo(3);
    assertThat(first.size()).isEqualTo(2);
    assertThat(slugs(second.items())).containsExactly("paged-3");
    assertThat(second.page()).isOne();
    assertThat(second.totalItems()).isEqualTo(3);
  }
}
