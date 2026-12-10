package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.content.acceptance.support.ContentFixtures.GENERAL_EN;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_CONSTRUCTION;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_DRAFT;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_EMPLOYER;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_HEBRON_ICT;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_ICT_FAIR;
import static org.jobsite.content.acceptance.support.ContentFixtures.N_UNPUBLISHED;
import static org.jobsite.content.acceptance.support.ContentFixtures.TARGETED;
import static org.jobsite.content.acceptance.support.ContentHarness.EMPLOYER_OWNER;
import static org.jobsite.content.acceptance.support.ContentHarness.EMPLOYER_RECRUITER;
import static org.jobsite.content.acceptance.support.ContentHarness.JOB_SEEKER;
import static org.jobsite.content.acceptance.support.ContentHarness.slugs;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertSuccess;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.application.ContentDependencies;
import org.jobsite.content.application.query.DashboardNewsView;
import org.jobsite.content.application.query.GetDashboardNews;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — GetDashboardNews and ContentQueries.dashboardNews (US-73; INV-04): role from the
 * kernel Actor (AudienceRoleResolver, AC-24), sector and governorate passed by the client
 * (BC06-Q03), general news (audience ALL) as fallback with {@code fallbackUsed = true}.
 *
 * <p>Reading of INV-04 fixed by AC-04: articles targeted only at ALL are the <i>general</i> news,
 * so they do not count as an audience match; otherwise the fallback could never happen. The fake
 * CMS returns all news of the language for every audience query, so selection is the application's.
 */
@Tag("BC-06")
class DashboardNewsAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  private DashboardNewsView dashboard(Actor actor, String sector, String governorate, int limit) {
    return assertSuccess(
        content.bus.ask(new GetDashboardNews(actor, sector, governorate, Language.EN, limit)));
  }

  @Test
  @DisplayName(
      "T-BC06-A07 AC-BC06-03 seeker, sector ICT, governorate PS-HBN: ICT seeker articles (incl. the Hebron one); other sectors and employer news excluded; fallbackUsed false")
  void seekerSectorAndGovernorate() {
    DashboardNewsView view = dashboard(JOB_SEEKER, "ICT", "PS-HBN", 10);

    assertThat(slugs(view.items()))
        .contains(N_ICT_FAIR, N_HEBRON_ICT)
        .doesNotContain(N_CONSTRUCTION, N_EMPLOYER, N_DRAFT, N_UNPUBLISHED);
    assertThat(view.fallbackUsed()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC06-A07 AC-BC06-03 an article restricted to governorate PS-HBN is not shown to a seeker in PS-GZA")
  void governorateConstraint() {
    DashboardNewsView view = dashboard(JOB_SEEKER, "ICT", "PS-GZA", 10);

    assertThat(slugs(view.items())).contains(N_ICT_FAIR).doesNotContain(N_HEBRON_ICT);
    assertThat(view.fallbackUsed()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC06-A07 AC-BC06-04 seeker in a sector with no targeted news gets general news (audience ALL) and fallbackUsed true")
  void fallbackToGeneral() {
    DashboardNewsView view = dashboard(JOB_SEEKER, "AGRICULTURE", null, 20);

    assertThat(view.fallbackUsed()).isTrue();
    assertThat(view.items()).isNotEmpty();
    assertThat(GENERAL_EN).containsAll(slugs(view.items()));
    assertThat(slugs(view.items())).doesNotContainAnyElementsOf(TARGETED);
    assertThat(slugs(view.items())).doesNotContain(N_DRAFT, N_UNPUBLISHED);
  }

  @Test
  @DisplayName("AC-BC06-04 the fallback respects the limit and stays newest first")
  void fallbackLimit() {
    DashboardNewsView view = dashboard(JOB_SEEKER, "AGRICULTURE", null, 2);

    assertThat(view.fallbackUsed()).isTrue();
    assertThat(slugs(view.items())).containsExactly(GENERAL_EN.get(0), GENERAL_EN.get(1));
  }

  @Test
  @DisplayName(
      "AC-BC06-24 AC-BC06-03 an EMPLOYER_RECRUITER actor is treated as EMPLOYER: employer news, no seeker-targeted news")
  void recruiterIsEmployer() {
    DashboardNewsView view = dashboard(EMPLOYER_RECRUITER, null, null, 10);

    assertThat(slugs(view.items()))
        .contains(N_EMPLOYER)
        .doesNotContain(N_ICT_FAIR, N_CONSTRUCTION, N_HEBRON_ICT);
    assertThat(view.fallbackUsed()).isFalse();
  }

  @Test
  @DisplayName("AC-BC06-24 an EMPLOYER_OWNER actor is treated as EMPLOYER")
  void ownerIsEmployer() {
    DashboardNewsView view = dashboard(EMPLOYER_OWNER, "ICT", null, 10);

    assertThat(slugs(view.items())).contains(N_EMPLOYER).doesNotContain(N_ICT_FAIR);
  }

  @Test
  @DisplayName(
      "AC-BC06-24 a JOB_SEEKER actor never gets employer-targeted news, even when nothing else matches")
  void seekerNeverGetsEmployerNews() {
    assertThat(slugs(dashboard(JOB_SEEKER, "AGRICULTURE", "PS-GZA", 20).items()))
        .doesNotContain(N_EMPLOYER);
  }

  @Test
  @DisplayName(
      "AC-BC06-03 ContentQueries.dashboardNews(JOB_SEEKER, ICT, PS-HBN) returns the matching published items")
  void dashboardThroughContentQueries() {
    List<NewsSummaryView> items =
        content.queries.dashboardNews(
            AudienceRole.JOB_SEEKER, Optional.of("ICT"), Optional.of("PS-HBN"), Language.EN, 10);

    assertThat(slugs(items))
        .contains(N_ICT_FAIR, N_HEBRON_ICT)
        .doesNotContain(N_CONSTRUCTION, N_EMPLOYER, N_DRAFT);
  }

  @Test
  @DisplayName(
      "AC-BC06-04 ContentQueries.dashboardNews(JOB_SEEKER, AGRICULTURE) falls back to the newest general news")
  void contentQueriesFallback() {
    List<NewsSummaryView> items =
        content.queries.dashboardNews(
            AudienceRole.JOB_SEEKER, Optional.of("AGRICULTURE"), Optional.empty(), Language.EN, 3);

    assertThat(slugs(items)).containsExactlyElementsOf(GENERAL_EN.subList(0, 3));
  }

  @Test
  @DisplayName(
      "AC-BC06-24 no BC-01 API is used: the module's dependencies contain no identity-access type")
  void noIdentityAccessDependency() {
    assertThat(Arrays.stream(ContentDependencies.class.getRecordComponents()))
        .extracting(RecordComponent::getType)
        .extracting(Class::getName)
        .noneMatch(n -> n.startsWith("org.jobsite.identityaccess."));
  }
}
