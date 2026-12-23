package org.jobsite.content.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PublicationStatus;
import org.jobsite.content.domain.port.ContentReader;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * T-BC06-I02 — {@code HeadlessCmsContentReader} against WireMock responses in the Strapi v4 shape
 * (Q-BC06-PL-16): mapping of news, help (incl. {@code slug}, {@code updatedAt} → lastUpdatedAt,
 * {@code retired}) and {@code featured_job_posting} ({@code jobPostingId} → JobPostingId; invalid
 * UUID skipped). Wire conventions: ContentRef = the canonical entry id as text, i.e. the smallest
 * {@code id} among an entry and its {@code localizations} (the first-created entry; S-1), the same
 * for every language; {@code publishedAt = null} = not published; {@code availableLanguages} = own
 * locale + {@code localizations}. Drafts and retired items that the CMS leaks are filtered by the
 * application (AC-01, AC-15).
 */
class HeadlessCmsAdapterIT extends ContentIntegrationTest {

  private static final JobPostingId JA = id("00000000-0000-4000-b000-00000000000a");
  private static final JobPostingId JB = id("00000000-0000-4000-b000-00000000000b");

  @Autowired ContentReader reader;

  private static JobPostingId id(String uuid) {
    return new JobPostingId(UUID.fromString(uuid));
  }

  @Test
  @DisplayName(
      "T-BC06-I02 news mapping: ref = Strapi id, slug, kind, language, availableLanguages, title, summary, categories, tags, audience, media, publishedAt")
  void newsMapping() {
    List<NewsArticle> latest = reader.latestNews(Optional.empty(), Language.EN, 20);

    NewsArticle n =
        latest.stream()
            .filter(a -> a.slug().equals("vocational-training-week"))
            .findFirst()
            .orElseThrow();
    assertThat(n.ref()).isEqualTo(new ContentRef("101"));
    assertThat(n.kind()).isEqualTo(ArticleKind.NEWS);
    assertThat(n.language()).isEqualTo(Language.EN);
    assertThat(n.availableLanguages()).containsExactlyInAnyOrder(Language.AR, Language.EN);
    assertThat(n.title()).isEqualTo("Vocational training week opens");
    assertThat(n.summary()).isEqualTo("Summary: Vocational training week opens");
    assertThat(n.bodyHtml()).contains("Free courses");
    assertThat(n.categories()).containsExactly("training");
    assertThat(n.tags()).containsExactly("vocational");
    assertThat(n.audience().roles()).containsExactly(AudienceRole.ALL);
    assertThat(n.status()).isEqualTo(PublicationStatus.PUBLISHED);
    assertThat(n.publishedAt()).isEqualTo(Instant.parse("2026-12-07T08:00:00Z"));
    assertThat(n.media())
        .singleElement()
        .satisfies(m -> {
          assertThat(m.type()).isEqualTo(MediaType.IMAGE);
          assertThat(m.url()).isEqualTo(URI.create("https://cdn.jobsite.example/media/fair.png"));
          assertThat(m.altText()).isEqualTo("Fair hall");
        });
    assertThat(reader.findNewsBySlug("vocational-training-week", Language.AR))
        .as("S-1 canonical ref across locales")
        .hasValueSatisfying(ar -> {
          assertThat(ar.ref()).isEqualTo(new ContentRef("101"));
          assertThat(ar.language()).isEqualTo(Language.AR);
        });
    NewsArticle ict =
        latest.stream().filter(a -> a.slug().equals("ict-jobs-fair")).findFirst().orElseThrow();
    assertThat(ict.audience().roles()).containsExactly(AudienceRole.JOB_SEEKER);
    assertThat(ict.audience().sectorCodes()).containsExactly("ICT");
    assertThat(latest)
        .filteredOn(a -> a.slug().equals("draft-cms-announcement"))
        .allSatisfy(a -> assertThat(a.status()).isNotEqualTo(PublicationStatus.PUBLISHED));
  }

  @Test
  @DisplayName(
      "T-BC06-I02 help mapping: ref, slug, kind, topic, audienceRoles, lastUpdatedAt = updatedAt, retired, captioned video")
  void helpMapping() {
    HelpArticle h = reader.findHelpBySlug("faq-registration-otp", Language.EN).orElseThrow();

    assertThat(h.ref()).isEqualTo(new ContentRef("301"));
    assertThat(h.slug()).isEqualTo("faq-registration-otp");
    assertThat(h.kind()).isEqualTo(HelpKind.FAQ);
    assertThat(h.topic()).isEqualTo("registration");
    assertThat(h.audienceRoles()).containsExactly(AudienceRole.ALL);
    assertThat(h.language()).isEqualTo(Language.EN);
    assertThat(h.availableLanguages()).containsExactlyInAnyOrder(Language.AR, Language.EN);
    assertThat(h.lastUpdatedAt()).isEqualTo(Instant.parse("2026-11-28T09:00:00Z"));
    assertThat(h.retired()).isFalse();
    assertThat(h.status()).isEqualTo(PublicationStatus.PUBLISHED);
    assertThat(h.media())
        .singleElement()
        .satisfies(m -> {
          assertThat(m.type()).isEqualTo(MediaType.VIDEO);
          assertThat(m.captionsUrl())
              .isEqualTo(URI.create("https://cdn.jobsite.example/media/otp.vtt"));
        });

    assertThat(reader.findHelpBySlug("faq-registration-otp", Language.AR))
        .hasValueSatisfying(ar -> {
          assertThat(ar.title()).isEqualTo("لم يصلني رمز التحقق");
          assertThat(ar.language()).isEqualTo(Language.AR);
          assertThat(ar.ref())
              .as("S-1 canonical ref across locales")
              .isEqualTo(new ContentRef("301"));
        });
    assertThat(reader.findHelp(new ContentRef("301"), Language.AR))
        .as("S-1 the canonical ref resolves the AR localization")
        .hasValueSatisfying(ar -> {
          assertThat(ar.language()).isEqualTo(Language.AR);
          assertThat(ar.title()).isEqualTo("لم يصلني رمز التحقق");
          assertThat(ar.ref()).isEqualTo(new ContentRef("301"));
        });
    assertThat(reader.findHelp(new ContentRef("301"), Language.EN))
        .hasValueSatisfying(x -> assertThat(x.slug()).isEqualTo("faq-registration-otp"));
    assertThat(reader.findHelp(new ContentRef("999"), Language.EN)).isEmpty();
    assertThat(reader.findHelpBySlug("no-such-slug", Language.EN)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC06-I02 (supporting) IF the adapter returns a retired or draft help item, it is flagged retired = true / not PUBLISHED (vacuous when the adapter filters them, PL-11)")
  void ifReturnedRetiredAndDraftAreFlagged() {
    reader
        .findHelp(new ContentRef("302"), Language.EN)
        .ifPresent(h -> assertThat(h.retired()).isTrue());
    reader
        .findHelpBySlug("draft-help-article", Language.EN)
        .ifPresent(h -> assertThat(h.status()).isNotEqualTo(PublicationStatus.PUBLISHED));
  }

  @Test
  @DisplayName(
      "T-BC06-I02 AC-BC06-22 featured picks: jobPostingId → JobPostingId, order and window mapped, draft not PUBLISHED, invalid UUID skipped without error")
  void featuredPickMapping() {
    List<FeaturedJobPick> picks = reader.featuredJobPicks();

    assertThat(picks)
        .filteredOn(p -> p.ref().equals(new ContentRef("502")))
        .singleElement()
        .satisfies(p -> {
          assertThat(p.jobPostingId()).isEqualTo(JB);
          assertThat(p.displayOrder()).isEqualTo(1);
          assertThat(p.featuredFrom()).isNull();
          assertThat(p.status()).isEqualTo(PublicationStatus.PUBLISHED);
        });
    assertThat(picks)
        .filteredOn(p -> p.ref().equals(new ContentRef("505")))
        .singleElement()
        .satisfies(
            p -> assertThat(p.featuredUntil()).isEqualTo(Instant.parse("2020-01-01T00:00:00Z")));
    assertThat(picks)
        .filteredOn(p -> p.ref().equals(new ContentRef("503")))
        .allSatisfy(p -> assertThat(p.status()).isNotEqualTo(PublicationStatus.PUBLISHED));
    assertThat(picks).noneMatch(p -> p.ref().equals(new ContentRef("504")));
  }

  @Test
  @DisplayName(
      "T-BC06-I02 AC-BC06-22 ContentQueries.featuredJobPostingIds over the CMS picks returns [J-B, J-A]")
  void featuredIds() {
    assertThat(contentQueries.featuredJobPostingIds()).containsExactly(JB, JA);
  }

  @Test
  @DisplayName(
      "T-BC06-I02 AC-BC06-01 a draft the CMS leaks is 404 CONTENT_NOT_FOUND on GET /news-articles/{slug} and absent from latest and search")
  void draftNewsFiltered() throws Exception {
    assertProblem(
        mvc.perform(get("/api/v1/news-articles/draft-cms-announcement").param("lang", "en"))
            .andReturn()
            .getResponse(),
        404,
        "CONTENT_NOT_FOUND");

    MockHttpServletResponse latest =
        mvc.perform(get("/api/v1/news-articles/latest").param("lang", "en").param("limit", "20"))
            .andReturn()
            .getResponse();
    assertStatus(latest, 200);
    assertThat(slugs(body(latest)))
        .contains("vocational-training-week")
        .doesNotContain("draft-cms-announcement");

    MockHttpServletResponse search =
        mvc.perform(get("/api/v1/news-articles").param("q", "training").param("lang", "en"))
            .andReturn()
            .getResponse();
    assertStatus(search, 200);
    assertThat(slugs(body(search).path("items"))).doesNotContain("draft-cms-announcement");
    assertThat(CMS.findAll(anyRequestedFor(urlPathMatching("/api/news-articles.*"))))
        .extracting(LoggedRequest::getUrl)
        .anyMatch(u -> u.contains("training"));
  }

  @Test
  @DisplayName(
      "T-BC06-I02 AC-BC06-15 a retired help item is 404 by ref and by slug; a published one is 200 with slug and lastUpdatedAt")
  void retiredHelpFiltered() throws Exception {
    assertProblem(
        mvc.perform(get("/api/v1/help-articles/302").param("lang", "en")).andReturn().getResponse(),
        404,
        "CONTENT_NOT_FOUND");
    assertProblem(
        mvc.perform(get("/api/v1/help-articles/old-cv-upload-guide").param("lang", "en"))
            .andReturn()
            .getResponse(),
        404,
        "CONTENT_NOT_FOUND");
    assertProblem(
        mvc.perform(get("/api/v1/help-articles/draft-help-article").param("lang", "en"))
            .andReturn()
            .getResponse(),
        404,
        "CONTENT_NOT_FOUND");

    MockHttpServletResponse ok =
        mvc.perform(get("/api/v1/help-articles/faq-registration-otp").param("lang", "en"))
            .andReturn()
            .getResponse();
    assertStatus(ok, 200);
    JsonNode json = body(ok);
    assertThat(json.path("slug").asText()).isEqualTo("faq-registration-otp");
    assertThat(Instant.parse(json.path("lastUpdatedAt").asText()))
        .isEqualTo(Instant.parse("2026-11-28T09:00:00Z"));
  }

  @Test
  @DisplayName("T-BC06-I02 every CMS request carries the API token as a Bearer header")
  void bearerToken() throws Exception {
    contentQueries.featuredJobPostingIds();
    mvc.perform(get("/api/v1/news-articles/latest").param("lang", "en")).andReturn();

    List<LoggedRequest> requests = CMS.findAll(anyRequestedFor(urlPathMatching("/api/.*")));
    assertThat(requests)
        .isNotEmpty()
        .allSatisfy(r -> assertThat(r.getHeader("Authorization")).isEqualTo("Bearer " + CMS_TOKEN));
  }
}
