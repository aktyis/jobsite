package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_DRAFT;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_EN_ONLY;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_PARTNER_GUIDE;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_RETIRED;
import static org.jobsite.content.acceptance.support.ContentFixtures.J1;
import static org.jobsite.content.acceptance.support.ContentFixtures.J2;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_DRAFT;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_ICT_FAIR;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_UNPUBLISHED;
import static org.jobsite.content.acceptance.support.ContentFixtures.T0;
import static org.jobsite.content.acceptance.support.ContentFixtures.job;
import static org.jobsite.content.acceptance.support.ContentFixtures.pick;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — ContentQueries.featuredJobPostingIds (BC-12 homepage, INV-12) and findArticleUrl
 * (BC-08 onboarding guide, INV-13); both never fail: CMS down with a cold cache gives an empty
 * result (package §9.3, plan rule 6).
 */
@Tag("BC-06")
class ServeOtherModulesAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  // ------------------------------------------------------------------ featured jobs (AC-22)

  @Test
  @DisplayName(
      "T-BC06-A19 AC-BC06-22 featuredJobPostingIds over P1–P6 returns [P2.job, P1.job]: published, in window, display order, no duplicates")
  void featuredSelection() {
    assertThat(content.queries.featuredJobPostingIds()).containsExactly(J2, J1);
  }

  @Test
  @DisplayName(
      "AC-BC06-22 INV-12 the window is featuredFrom ≤ now < featuredUntil: a pick starting now is in, a pick ending now is out")
  void windowBoundaries() {
    JobPostingId startsNow = job(10);
    JobPostingId endsNow = job(11);
    content.cms.replacePicks(
        List.of(
            pick("b1", startsNow, 1, T0, null, PublicationStatus.PUBLISHED),
            pick("b2", endsNow, 2, T0.minus(Duration.ofDays(1)), T0, PublicationStatus.PUBLISHED)));

    assertThat(content.queries.featuredJobPostingIds()).containsExactly(startsNow);
  }

  @Test
  @DisplayName(
      "AC-BC06-22 INV-12 equal display order is ordered by featuredFrom; unpublished picks are dropped")
  void tieBreakAndUnpublished() {
    JobPostingId later = job(20);
    JobPostingId earlier = job(21);
    JobPostingId unpublished = job(22);
    content.cms.replacePicks(
        List.of(
            pick("t1", later, 1, T0.minus(Duration.ofDays(1)), null, PublicationStatus.PUBLISHED),
            pick("t2", earlier, 1, T0.minus(Duration.ofDays(5)), null, PublicationStatus.PUBLISHED),
            pick("t3", unpublished, 0, null, null, PublicationStatus.UNPUBLISHED)));

    assertThat(content.queries.featuredJobPostingIds()).containsExactly(earlier, later);
  }

  @Test
  @DisplayName(
      "AC-BC06-22 at most 20 IDs (jobsite.content.featured-jobs.max), the first 20 by order")
  void maxTwenty() {
    List<FeaturedJobPick> picks = new ArrayList<>();
    List<JobPostingId> expected = new ArrayList<>();
    for (int i = 25; i >= 1; i--) {
      picks.add(pick("m" + i, job(100 + i), i, null, null, PublicationStatus.PUBLISHED));
    }
    for (int i = 1; i <= 20; i++) {
      expected.add(job(100 + i));
    }
    content.cms.replacePicks(picks);

    assertThat(content.queries.featuredJobPostingIds()).containsExactlyElementsOf(expected);
  }

  @Test
  @DisplayName(
      "T-BC06-A19 AC-BC06-22 CMS down with a cold cache: featuredJobPostingIds returns an empty list, no exception")
  void featuredCmsDown() {
    content.cms.failing(true);

    assertThat(content.queries.featuredJobPostingIds()).isEmpty();
  }

  // ------------------------------------------------------------------ article URL (AC-23)

  private Optional<URI> url(String slug, Language lang) {
    return content.queries.findArticleUrl(slug, lang);
  }

  @Test
  @DisplayName(
      "T-BC06-A20 AC-BC06-23 findArticleUrl(partner-onboarding-guide, AR) with an AR + EN help article returns /ar/help/<slug>")
  void helpUrl() {
    assertThat(url(H_PARTNER_GUIDE, Language.AR))
        .contains(URI.create("https://jobsite.example/ar/help/partner-onboarding-guide"));
    assertThat(url(H_PARTNER_GUIDE, Language.EN))
        .contains(URI.create("https://jobsite.example/en/help/partner-onboarding-guide"));
  }

  @Test
  @DisplayName(
      "T-BC06-A20 AC-BC06-23 an EN-only help article requested in AR resolves to /en/help/<slug>")
  void helpUrlFallback() {
    assertThat(url(H_EN_ONLY, Language.AR))
        .contains(URI.create("https://jobsite.example/en/help/employer-guide-en-only"));
  }

  @Test
  @DisplayName("T-BC06-A20 AC-BC06-23 a news slug resolves to /ar/news/<slug>")
  void newsUrl() {
    assertThat(url(N_ICT_FAIR, Language.AR))
        .contains(URI.create("https://jobsite.example/ar/news/ict-jobs-fair"));
  }

  @Test
  @DisplayName(
      "T-BC06-A20 AC-BC06-23 draft, unpublished, retired or unknown slugs resolve to empty")
  void invisibleSlugs() {
    assertThat(url(H_DRAFT, Language.EN)).isEmpty();
    assertThat(url(N_DRAFT, Language.EN)).isEmpty();
    assertThat(url(N_UNPUBLISHED, Language.AR)).isEmpty();
    assertThat(url(H_RETIRED, Language.AR)).isEmpty();
    assertThat(url("no-such-slug", Language.AR)).isEmpty();
  }

  @Test
  @DisplayName("T-BC06-A21 INV-13 help and news share slug x: the help URL is returned")
  void helpWinsOverNews() {
    assertThat(url("x", Language.EN)).contains(URI.create("https://jobsite.example/en/help/x"));
  }

  @Test
  @DisplayName("AC-BC06-23 CMS down with a cold cache: findArticleUrl returns empty, no exception")
  void urlCmsDown() {
    content.cms.failing(true);

    assertThat(url(H_PARTNER_GUIDE, Language.AR)).isEmpty();
  }
}
