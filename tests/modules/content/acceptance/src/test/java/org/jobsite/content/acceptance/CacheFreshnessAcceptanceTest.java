package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.content.acceptance.support.ContentFixtures.J1;
import static org.jobsite.content.acceptance.support.ContentFixtures.J2;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_VOCATIONAL;
import static org.jobsite.content.acceptance.support.ContentFixtures.T0;
import static org.jobsite.content.acceptance.support.ContentFixtures.freshNews;
import static org.jobsite.content.acceptance.support.ContentFixtures.job;
import static org.jobsite.content.acceptance.support.ContentFixtures.pick;
import static org.jobsite.content.acceptance.support.ContentHarness.MAX_STALE;
import static org.jobsite.content.acceptance.support.ContentHarness.TTL;
import static org.jobsite.content.acceptance.support.ContentHarness.slugs;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentFixtures;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.application.command.EvictContentCacheCommand;
import org.jobsite.content.application.query.GetGuidedTours;
import org.jobsite.content.application.query.GetHelpArticle;
import org.jobsite.content.application.query.GetLatestNews;
import org.jobsite.content.application.query.GetNewsArticle;
import org.jobsite.content.application.query.GetPolicyPage;
import org.jobsite.content.application.query.SearchNews;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 — freshness and degradation (US-04 AC2, US-77 AC1; INV-10; §7 ContentCache; plan rule 6;
 * Q-BC06-PL-03, PL-08): new content visible after the TTL (60 s) or at once after a CMS webhook
 * eviction; when the CMS is down, cached content is served for up to 24 h, then
 * CONTENT_SOURCE_UNAVAILABLE on the module's own reads and an empty result on ContentQueries.
 */
@Tag("BC-06")
class CacheFreshnessAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  @Test
  @DisplayName(
      "T-BC06-A06 AC-BC06-09 an article published in the CMS after warm-up appears in latest news once the TTL has passed, without restart")
  void newArticleAfterTtl() {
    content.latestEn(5);
    content.cms.addNews(freshNews("n-900", "brand-new-article", T0.plusSeconds(5)));

    content.clock.advance(TTL.plusSeconds(1));

    assertThat(slugs(content.latestEn(5))).first().isEqualTo("brand-new-article");
  }

  @Test
  @DisplayName(
      "AC-BC06-09 a changed featured-job selection is visible through ContentQueries once the TTL has passed")
  void featuredChangeAfterTtl() {
    assertThat(content.queries.featuredJobPostingIds()).containsExactly(J2, J1);
    JobPostingId newPick = job(42);
    content.cms.replacePicks(
        List.of(pick("n1", newPick, 1, null, null, PublicationStatus.PUBLISHED)));

    content.clock.advance(TTL.plusSeconds(1));

    assertThat(content.queries.featuredJobPostingIds()).containsExactly(newPick);
  }

  @Test
  @DisplayName(
      "AC-BC06-09 Q-BC06-PL-08 after EvictContentCache (CMS webhook) new content is visible at once, without waiting for the TTL")
  void webhookEviction() {
    content.latestEn(5);
    content.queries.featuredJobPostingIds();
    content.cms.addNews(freshNews("n-901", "evicted-and-fresh", T0.plusSeconds(1)));
    JobPostingId newPick = job(43);
    content.cms.replacePicks(
        List.of(pick("n2", newPick, 1, null, null, PublicationStatus.PUBLISHED)));

    assertSuccess(content.bus.send(new EvictContentCacheCommand("news-article", "n-901")));

    assertThat(slugs(content.latestEn(5))).first().isEqualTo("evicted-and-fresh");
    assertThat(content.queries.featuredJobPostingIds()).containsExactly(newPick);
  }

  @Test
  @DisplayName(
      "T-BC06-A18 AC-BC06-09 CMS down after warm-up: stale content is served after the TTL (within 24 h)")
  void staleServedWhenCmsDown() {
    List<String> warm = slugs(content.latestEn(5));
    assertSuccess(content.bus.ask(new GetNewsArticle(N_VOCATIONAL, Language.EN)));
    assertThat(content.queries.featuredJobPostingIds()).containsExactly(J2, J1);

    content.cms.failing(true);
    content.clock.advance(TTL.plusSeconds(1));
    int callsBefore = content.cms.calls();
    List<String> stale = slugs(content.latestEn(5));
    content.clock.advance(Duration.ofHours(23));

    assertThat(stale).isEqualTo(warm);
    assertThat(content.cms.calls())
        .as("the expired entry was re-tried at the CMS")
        .isGreaterThan(callsBefore);
    assertThat(slugs(content.latestEn(5))).isEqualTo(warm);
    assertThat(assertSuccess(content.bus.ask(new GetNewsArticle(N_VOCATIONAL, Language.EN))).slug())
        .isEqualTo(N_VOCATIONAL);
    assertThat(content.queries.featuredJobPostingIds()).containsExactly(J2, J1);
  }

  @Test
  @DisplayName(
      "T-BC06-A18 AC-BC06-09 CMS down and the cached value older than 24 h: CONTENT_SOURCE_UNAVAILABLE; ContentQueries empty")
  void staleTooOld() {
    content.latestEn(5);
    content.queries.featuredJobPostingIds();
    content.cms.failing(true);

    content.clock.advance(MAX_STALE.plusSeconds(1));

    assertFailure(
        content.bus.ask(new GetLatestNews(null, Language.EN, 5)), "CONTENT_SOURCE_UNAVAILABLE");
    assertThat(content.queries.featuredJobPostingIds()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC06-A18 AC-BC06-09 CMS down with a cold cache: the module's reads fail CONTENT_SOURCE_UNAVAILABLE (Q-BC06-PL-03)")
  void coldCacheUnavailable() {
    content.cms.failing(true);

    assertFailure(
        content.bus.ask(new GetLatestNews(null, Language.EN, 5)), "CONTENT_SOURCE_UNAVAILABLE");
    assertFailure(
        content.bus.ask(new GetNewsArticle(N_VOCATIONAL, Language.EN)),
        "CONTENT_SOURCE_UNAVAILABLE");
    assertFailure(
        content.bus.ask(
            new SearchNews("training", null, null, null, null, null, Language.EN, 0, 20)),
        "CONTENT_SOURCE_UNAVAILABLE");
    assertFailure(
        content.bus.ask(new GetHelpArticle(ContentFixtures.H_OTP, Language.EN)),
        "CONTENT_SOURCE_UNAVAILABLE");
    assertFailure(
        content.bus.ask(new GetPolicyPage(PolicyPageKey.PRIVACY_POLICY, Language.EN)),
        "CONTENT_SOURCE_UNAVAILABLE");
    assertFailure(
        content.bus.ask(new GetGuidedTours(AudienceRole.JOB_SEEKER, Language.EN)),
        "CONTENT_SOURCE_UNAVAILABLE");
    assertFailure(
        content.submit(ContentFixtures.H_OTP_REF, true, null, null), "CONTENT_SOURCE_UNAVAILABLE");
    assertThat(content.feedback.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "plan rule 6 CMS down with a cold cache: ContentQueries.latestNews and dashboardNews return empty lists, no exception")
  void contentQueriesNeverFail() {
    content.cms.failing(true);

    assertThat(content.queries.latestNews(Optional.empty(), Language.EN, 5)).isEmpty();
    assertThat(
            content.queries.dashboardNews(
                AudienceRole.JOB_SEEKER, Optional.of("ICT"), Optional.empty(), Language.EN, 5))
        .isEmpty();
  }

  @Test
  @DisplayName("AC-BC06-09 the CMS recovers: fresh content is served again")
  void recovery() {
    content.cms.failing(true);
    assertFailure(
        content.bus.ask(new GetLatestNews(null, Language.EN, 5)), "CONTENT_SOURCE_UNAVAILABLE");

    content.cms.failing(false);
    content.cms.addNews(freshNews("n-902", "after-recovery", T0.plusSeconds(2)));

    assertThat(slugs(content.latestEn(5))).first().isEqualTo("after-recovery");
  }
}
