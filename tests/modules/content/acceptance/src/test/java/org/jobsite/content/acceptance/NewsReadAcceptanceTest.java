package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.content.acceptance.support.ContentFixtures.FOREIGN_EMBED;
import static org.jobsite.content.acceptance.support.ContentFixtures.IMAGE_URL;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_AR_ONLY;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_CONSTRUCTION;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_CV_TIPS;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_EMPLOYER;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_EN_ONLY;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_ICT_FAIR;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_INTERVIEW;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_RICH;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_VOCATIONAL;
import static org.jobsite.content.acceptance.support.ContentFixtures.VIDEO_BARE;
import static org.jobsite.content.acceptance.support.ContentFixtures.YOUTUBE_EMBED;
import static org.jobsite.content.acceptance.support.ContentHarness.slugs;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.application.query.GetLatestNews;
import org.jobsite.content.application.query.GetNewsArticle;
import org.jobsite.content.application.query.MediaView;
import org.jobsite.content.application.query.NewsArticleView;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.MediaType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 — GetLatestNews and GetNewsArticle: homepage news (US-04 AC1 news part), AR/EN versions
 * with fallback (INV-02, US-72 AC4), sanitized rich text with images and allow-listed embeds
 * (INV-06, US-72 AC2).
 */
@Tag("BC-06")
class NewsReadAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  @Test
  @DisplayName(
      "T-BC06-A05 AC-BC06-08 GetLatestNews(limit 5) returns the 5 newest published articles, publishedAt desc, NEWS and CAREER_ADVICE")
  void latestFive() {
    List<NewsSummaryView> latest = content.latestEn(5);

    assertThat(slugs(latest))
        .containsExactly(N_VOCATIONAL, N_CV_TIPS, N_ICT_FAIR, N_CONSTRUCTION, N_EMPLOYER);
    assertThat(latest)
        .extracting(NewsSummaryView::publishedAt)
        .isSortedAccordingTo(Comparator.<Instant>reverseOrder());
    assertThat(latest)
        .extracting(NewsSummaryView::kind)
        .contains(ArticleKind.NEWS, ArticleKind.CAREER_ADVICE);
    assertThat(latest).allSatisfy(n -> assertThat(n.language()).isEqualTo(Language.EN));
  }

  @Test
  @DisplayName(
      "T-BC06-A05 AC-BC06-08 GetLatestNews(kind CAREER_ADVICE) returns only published career advice")
  void latestByKind() {
    List<NewsSummaryView> advice =
        assertSuccess(
            content.bus.ask(new GetLatestNews(ArticleKind.CAREER_ADVICE, Language.EN, 10)));

    assertThat(slugs(advice)).containsExactly(N_CV_TIPS, N_INTERVIEW);
  }

  @Test
  @DisplayName(
      "T-BC06-A05 AC-BC06-08 ContentQueries.latestNews (homepage, BC-12) returns the same newest published articles")
  void latestThroughContentQueries() {
    List<NewsSummaryView> latest = content.queries.latestNews(Optional.empty(), Language.EN, 3);

    assertThat(slugs(latest)).containsExactly(N_VOCATIONAL, N_CV_TIPS, N_ICT_FAIR);
    assertThat(latest.get(0).title()).isEqualTo("Vocational training week opens");
    assertThat(latest.get(0).ref()).isEqualTo("n-101");
  }

  @Test
  @DisplayName(
      "T-BC06-A03 AC-BC06-02 GetNewsArticle with AR requested and AR + EN available returns the AR version")
  void arabicVersion() {
    NewsArticleView ar =
        assertSuccess(content.bus.ask(new GetNewsArticle(N_VOCATIONAL, Language.AR)));

    assertThat(ar.language()).isEqualTo(Language.AR);
    assertThat(ar.title()).isEqualTo("أسبوع التدريب المهني ينطلق");
    assertThat(ar.availableLanguages()).containsExactlyInAnyOrder(Language.AR, Language.EN);
    assertThat(ar.slug()).isEqualTo(N_VOCATIONAL);
  }

  @Test
  @DisplayName("T-BC06-A03 AC-BC06-02 GetNewsArticle with EN requested returns the EN version")
  void englishVersion() {
    NewsArticleView en =
        assertSuccess(content.bus.ask(new GetNewsArticle(N_VOCATIONAL, Language.EN)));

    assertThat(en.language()).isEqualTo(Language.EN);
    assertThat(en.title()).isEqualTo("Vocational training week opens");
  }

  @Test
  @DisplayName(
      "AC-BC06-02 INV-02 AR requested for an EN-only article returns the EN version labelled language EN, availableLanguages {EN}")
  void fallbackToEnglish() {
    NewsArticleView view =
        assertSuccess(content.bus.ask(new GetNewsArticle(N_EN_ONLY, Language.AR)));

    assertThat(view.language()).isEqualTo(Language.EN);
    assertThat(view.availableLanguages()).containsExactly(Language.EN);
    assertThat(view.title()).isEqualTo("Platform update (English only)");
  }

  @Test
  @DisplayName(
      "AC-BC06-02 INV-02 EN requested for an AR-only article returns the AR version labelled language AR, availableLanguages {AR}")
  void fallbackToArabic() {
    NewsArticleView view =
        assertSuccess(content.bus.ask(new GetNewsArticle(N_AR_ONLY, Language.EN)));

    assertThat(view.language()).isEqualTo(Language.AR);
    assertThat(view.availableLanguages()).containsExactly(Language.AR);
  }

  @Test
  @DisplayName(
      "AC-BC06-07 INV-06 the article body is sanitized: script and on* handlers removed; <p>, <strong>, <img alt> and the allow-listed YouTube iframe kept; a foreign iframe removed")
  void sanitizedBody() {
    NewsArticleView view = assertSuccess(content.bus.ask(new GetNewsArticle(N_RICH, Language.EN)));
    String body = view.bodyHtml();

    assertThat(body).doesNotContainIgnoringCase("<script").doesNotContain("alert(");
    assertThat(body)
        .doesNotContainIgnoringCase("onclick")
        .doesNotContainIgnoringCase("onmouseover");
    assertThat(body).doesNotContain("steal()");
    assertThat(body).contains("<strong>bold</strong>").contains("<p>").contains("Hover text");
    assertThat(body).contains("<img").contains("alt=\"Chart\"").contains(IMAGE_URL.toString());
    assertThat(body).contains("<iframe").contains(YOUTUBE_EMBED.toString());
    assertThat(body).doesNotContain(FOREIGN_EMBED.getHost());
  }

  @Test
  @DisplayName(
      "AC-BC06-07 INV-05 article media: image and allow-listed embed exposed; foreign embed dropped; uncaptioned video replaced by a PLACEHOLDER without url")
  void articleMedia() {
    NewsArticleView view = assertSuccess(content.bus.ask(new GetNewsArticle(N_RICH, Language.EN)));
    List<MediaView> media = view.media();

    assertThat(media)
        .filteredOn(m -> m.type() == MediaType.IMAGE)
        .singleElement()
        .satisfies(m -> {
          assertThat(m.url()).isEqualTo(IMAGE_URL);
          assertThat(m.altText()).isEqualTo("Chart");
        });
    assertThat(media)
        .filteredOn(m -> m.type() == MediaType.EMBED)
        .extracting(MediaView::url)
        .containsExactly(YOUTUBE_EMBED);
    assertThat(media).extracting(MediaView::url).doesNotContain(FOREIGN_EMBED, VIDEO_BARE);
    assertThat(media)
        .filteredOn(m -> m.type() == MediaType.PLACEHOLDER)
        .singleElement()
        .satisfies(m -> {
          assertThat(m.url()).isNull();
          assertThat(m.altText()).isEqualTo("Uncaptioned video");
        });
    assertThat(media).noneMatch(m -> m.type() == MediaType.VIDEO);
    assertThat(Set.copyOf(media.stream().map(MediaView::type).toList()))
        .containsExactlyInAnyOrder(MediaType.IMAGE, MediaType.EMBED, MediaType.PLACEHOLDER);
  }
}
