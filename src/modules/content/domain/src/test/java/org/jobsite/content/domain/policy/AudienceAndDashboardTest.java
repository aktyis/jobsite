package org.jobsite.content.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** AC-BC06-03 / AC-BC06-04 (INV-04): targeting and the general-news fallback. */
@Tag("BC-06")
class AudienceAndDashboardTest {

  private static final Optional<String> NONE = Optional.empty();

  static NewsArticle news(String slug, Audience audience) {
    return new NewsArticle(
        new ContentRef(slug),
        slug,
        ArticleKind.NEWS,
        Language.EN,
        Set.of(Language.EN),
        slug,
        null,
        "<p/>",
        null,
        null,
        audience,
        null,
        PublicationStatus.PUBLISHED,
        Instant.parse("2026-12-01T00:00:00Z"),
        null);
  }

  @Test
  void allOnlyAudienceIsGeneralNews() {
    assertThat(AudienceMatcher.isGeneral(Audience.everyone())).isTrue();
    assertThat(AudienceMatcher.isGeneral(new Audience(Set.of(), Set.of(), Set.of()))).isTrue();
    assertThat(AudienceMatcher.isGeneral(new Audience(null, null, null))).isTrue();
  }

  @Test
  void anyRoleSectorOrGovernorateMakesNewsTargeted() {
    assertThat(AudienceMatcher.isGeneral(new Audience(Set.of(AudienceRole.JOB_SEEKER), null, null)))
        .isFalse();
    assertThat(
            AudienceMatcher.isGeneral(
                new Audience(Set.of(AudienceRole.ALL, AudienceRole.EMPLOYER), null, null)))
        .isFalse();
    assertThat(AudienceMatcher.isGeneral(new Audience(null, Set.of("ICT"), null))).isFalse();
    assertThat(AudienceMatcher.isGeneral(new Audience(null, null, Set.of("AMMAN")))).isFalse();
  }

  @Test
  void generalNewsIsNeverATargetedMatch() {
    assertThat(
            AudienceMatcher.targets(
                Audience.everyone(), AudienceRole.JOB_SEEKER, Optional.of("ICT"), NONE))
        .isFalse();
    assertThat(
            AudienceMatcher.matches(
                Audience.everyone(), AudienceRole.JOB_SEEKER, Optional.of("ICT"), NONE))
        .isTrue();
  }

  @Test
  void roleSectorAndGovernorateMustAllMatch() {
    Audience ictSeekers =
        new Audience(Set.of(AudienceRole.JOB_SEEKER), Set.of("ICT"), Set.of("AMMAN"));
    assertThat(
            AudienceMatcher.targets(
                ictSeekers, AudienceRole.JOB_SEEKER, Optional.of("ICT"), Optional.of("AMMAN")))
        .isTrue();
    assertThat(
            AudienceMatcher.targets(
                ictSeekers, AudienceRole.EMPLOYER, Optional.of("ICT"), Optional.of("AMMAN")))
        .isFalse();
    assertThat(
            AudienceMatcher.targets(
                ictSeekers, AudienceRole.JOB_SEEKER, Optional.of("AGRI"), Optional.of("AMMAN")))
        .isFalse();
    assertThat(
            AudienceMatcher.targets(
                ictSeekers, AudienceRole.JOB_SEEKER, NONE, Optional.of("AMMAN")))
        .isFalse();
    assertThat(
            AudienceMatcher.targets(
                ictSeekers, AudienceRole.JOB_SEEKER, Optional.of("ICT"), Optional.of("IRBID")))
        .isFalse();
    assertThat(
            AudienceMatcher.targets(ictSeekers, AudienceRole.JOB_SEEKER, Optional.of("ICT"), NONE))
        .isFalse();
  }

  @Test
  void allRoleWithSectorTargetsEveryRoleInThatSector() {
    Audience ictAll = new Audience(Set.of(AudienceRole.ALL), Set.of("ICT"), null);
    assertThat(AudienceMatcher.targets(ictAll, AudienceRole.EMPLOYER, Optional.of("ICT"), NONE))
        .isTrue();
    Audience ictAnyRole = new Audience(Set.of(), Set.of("ICT"), null);
    assertThat(AudienceMatcher.targets(ictAnyRole, AudienceRole.PARTNER, Optional.of("ICT"), NONE))
        .isTrue();
  }

  @Test
  void matchesWinWithoutAskingForGeneralNews() {
    AtomicBoolean asked = new AtomicBoolean();
    List<NewsArticle> matches =
        List.of(
            news("a", Audience.everyone()),
            news("b", Audience.everyone()),
            news("c", Audience.everyone()));

    DashboardNewsPolicy.DashboardSelection s =
        DashboardNewsPolicy.select(
            matches,
            () -> {
              asked.set(true);
              return List.of();
            },
            2);

    assertThat(s.fallbackUsed()).isFalse();
    assertThat(s.items()).extracting(NewsArticle::slug).containsExactly("a", "b");
    assertThat(asked).isFalse();
  }

  @Test
  void noMatchesFallsBackToGeneralNewsWithinTheLimit() {
    DashboardNewsPolicy.DashboardSelection s =
        DashboardNewsPolicy.select(
            List.of(),
            () -> List.of(news("g1", Audience.everyone()), news("g2", Audience.everyone())),
            1);

    assertThat(s.fallbackUsed()).isTrue();
    assertThat(s.items()).extracting(NewsArticle::slug).containsExactly("g1");
  }

  @Test
  void noMatchesAndNoGeneralNewsIsAnEmptyFallback() {
    DashboardNewsPolicy.DashboardSelection s = DashboardNewsPolicy.select(List.of(), List::of, 5);
    assertThat(s.fallbackUsed()).isTrue();
    assertThat(s.items()).isEmpty();
  }
}
