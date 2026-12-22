package org.jobsite.matching.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.domain.Fx.seeker;
import static org.jobsite.matching.domain.Fx.user;

import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.Fx;
import org.jobsite.matching.domain.event.ShortlistRegenerated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ShortlistTest {

  private static final PolicyVersionNumber PV = new PolicyVersionNumber(1);

  private static Shortlist open() {
    return Shortlist.open(Fx.job(1), Fx.employer(1));
  }

  private static List<JobSeekerId> ids(int... n) {
    return java.util.Arrays.stream(n).mapToObj(Fx::seeker).toList();
  }

  @Test
  @DisplayName(
      "T-BC11-U34 manual entries first, then generated ones by rank, skipping removed seekers")
  void regenerateLayout() {
    Shortlist s = open();
    s.addManual(seeker(3), user(1), Fx.T0);
    s.removeManual(seeker(3));
    s.addManual(seeker(3), user(1), Fx.T0);
    s.pullDomainEvents();
    // B (2) is removed by hand
    s.addManual(seeker(2), user(1), Fx.T0);
    s.removeManual(seeker(2));
    ShortlistRefresh r = s.regenerate(ids(1, 2, 3, 4, 5), new ShortlistSize(3), PV, Fx.T0);
    assertThat(s.entries())
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactly(seeker(3), seeker(1), seeker(4), seeker(5));
    assertThat(s.entries())
        .extracting(ShortlistEntry::origin)
        .containsExactly(
            EntryOrigin.MANUAL,
            EntryOrigin.GENERATED,
            EntryOrigin.GENERATED,
            EntryOrigin.GENERATED);
    assertThat(s.entries())
        .extracting(ShortlistEntry::rankAtGeneration)
        .containsExactly(null, 1, 4, 5);
    assertThat(r.generatedCount()).isEqualTo(3);
    assertThat(s.generatedWith().policyVersion()).isEqualTo(PV);
    assertThat(s.activeView()).isTrue();
  }

  @Test
  void sizeBoundary() {
    Shortlist s = open();
    s.regenerate(ids(1, 2, 3, 4), new ShortlistSize(3), PV, Fx.T0);
    assertThat(s.entries()).hasSize(3);
    Shortlist exact = open();
    exact.regenerate(ids(1, 2, 3), new ShortlistSize(3), PV, Fx.T0);
    assertThat(exact.entries()).hasSize(3);
    Shortlist one = open();
    assertThat(one.regenerate(ids(1, 2), new ShortlistSize(1), PV, Fx.T0).generatedCount()).isOne();
    Shortlist dup = open();
    assertThat(
            dup.regenerate(
                    List.of(seeker(1), seeker(1), seeker(2)), new ShortlistSize(5), PV, Fx.T0)
                .generatedCount())
        .isEqualTo(2);
  }

  @Test
  @DisplayName("T-BC11-U35 regenerate replaces the generated entries and reports the new ones")
  void regenerateDiff() {
    Shortlist s = open();
    s.regenerate(ids(1, 2), new ShortlistSize(5), PV, Fx.T0);
    s.addManual(seeker(3), user(1), Fx.T0);
    s.pullDomainEvents();
    ShortlistRefresh r = s.regenerate(ids(4, 1), new ShortlistSize(2), PV, Fx.T0.plusSeconds(1));
    assertThat(s.entries().stream().filter(e -> e.origin() == EntryOrigin.GENERATED))
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactly(seeker(4), seeker(1));
    assertThat(s.contains(seeker(3))).isTrue();
    assertThat(r.newlyAdded()).containsExactly(seeker(4));
    assertThat(s.domainEvents()).singleElement().isInstanceOf(ShortlistRegenerated.class);
  }

  @Test
  @DisplayName("T-BC11-U36 the same ranking again raises nothing; the first generation always does")
  void regenerateTwice() {
    Shortlist s = open();
    s.regenerate(List.of(), new ShortlistSize(5), PV, Fx.T0);
    assertThat(s.domainEvents()).as("first generation, even empty").hasSize(1);
    s.pullDomainEvents();
    s.regenerate(ids(1, 2), new ShortlistSize(5), PV, Fx.T0);
    s.pullDomainEvents();
    s.regenerate(ids(1, 2), new ShortlistSize(5), PV, Fx.T0.plusSeconds(1));
    assertThat(s.domainEvents()).isEmpty();
    s.regenerate(ids(2), new ShortlistSize(5), PV, Fx.T0.plusSeconds(2));
    assertThat(s.domainEvents()).as("a seeker leaving is no news").isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-U37 a generated entry that is added by hand becomes manual and survives regeneration")
  void generatedBecomesManual() {
    Shortlist s = open();
    s.regenerate(ids(1, 2), new ShortlistSize(5), PV, Fx.T0);
    assertThat(s.addManual(seeker(1), user(1), Fx.T0.plusSeconds(9)).isSuccess()).isTrue();
    ShortlistEntry e = s.entries().get(0);
    assertThat(e.jobSeekerId()).isEqualTo(seeker(1));
    assertThat(e.origin()).isEqualTo(EntryOrigin.MANUAL);
    assertThat(e.rankAtGeneration()).isNull();
    assertThat(e.addedAt()).as("keeps its time").isEqualTo(Fx.T0);
    assertThat(e.addedBy()).isEqualTo(user(1));
    s.regenerate(ids(2), new ShortlistSize(5), PV, Fx.T0);
    assertThat(s.contains(seeker(1))).isTrue();
    assertThat(s.entries()).hasSize(2);
  }

  @Test
  @DisplayName("T-BC11-U38 adding a manual entry twice and removing an absent one fail")
  void duplicatesAndAbsent() {
    Shortlist s = open();
    s.addManual(seeker(1), user(1), Fx.T0);
    assertThat(s.addManual(seeker(1), user(1), Fx.T0).error().code())
        .isEqualTo(MatchingErrors.ALREADY_ON_SHORTLIST);
    assertThat(s.removeManual(seeker(9)).error().code()).isEqualTo(MatchingErrors.NOT_ON_SHORTLIST);
    assertThat(s.entries()).hasSize(1);
    assertThat(s.manuallyRemoved()).isEmpty();
  }

  @Test
  void manualEntriesKeepTheirOrder() {
    Shortlist s = open();
    s.regenerate(ids(1), new ShortlistSize(5), PV, Fx.T0);
    s.addManual(seeker(7), user(1), Fx.T0);
    s.addManual(seeker(8), user(1), Fx.T0);
    assertThat(s.entries())
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactly(seeker(7), seeker(8), seeker(1));
  }

  @Test
  @DisplayName("T-BC11-U39 a seeker removed by hand is not generated again")
  void removedStaysOut() {
    Shortlist s = open();
    s.regenerate(ids(1, 2), new ShortlistSize(5), PV, Fx.T0);
    assertThat(s.removeManual(seeker(1)).isSuccess()).isTrue();
    assertThat(s.manuallyRemoved()).containsExactly(seeker(1));
    s.regenerate(ids(1, 2), new ShortlistSize(2), PV, Fx.T0);
    assertThat(s.contains(seeker(1))).isFalse();
    assertThat(s.entries()).extracting(ShortlistEntry::jobSeekerId).containsExactly(seeker(2));
    assertThat(s.addManual(seeker(1), user(1), Fx.T0).isSuccess()).isTrue();
    assertThat(s.manuallyRemoved()).as("adding by hand lifts the mark").isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-U40 forgetting a seeker clears entries and removal marks; dropping keeps the mark")
  void forgetAndDrop() {
    Shortlist s = open();
    s.regenerate(ids(1, 2), new ShortlistSize(5), PV, Fx.T0);
    s.removeManual(seeker(1));
    s.regenerate(ids(1, 2, 3), new ShortlistSize(5), PV, Fx.T0);
    assertThat(s.forgetSeeker(seeker(1))).isTrue();
    assertThat(s.manuallyRemoved()).isEmpty();
    assertThat(s.forgetSeeker(seeker(1))).isFalse();
    assertThat(s.forgetSeeker(seeker(2))).isTrue();
    assertThat(s.contains(seeker(2))).isFalse();
    assertThat(s.dropSeeker(seeker(3))).isTrue();
    assertThat(s.dropSeeker(seeker(3))).isFalse();
    s.removeManual(seeker(5));
    s.addManual(seeker(5), user(1), Fx.T0);
    s.removeManual(seeker(5));
    assertThat(s.dropSeeker(seeker(5))).isFalse();
    assertThat(s.manuallyRemoved()).containsExactly(seeker(5));
    s.setActiveView(false);
    assertThat(s.activeView()).isFalse();
  }

  @Test
  @DisplayName("T-BC11-U41 a talent pool takes a seeker once")
  void talentPool() {
    TalentPool pool = TalentPool.empty(Fx.employer(1));
    assertThat(pool.add(seeker(1), user(1), Fx.T0).isSuccess()).isTrue();
    assertThat(pool.domainEvents()).hasSize(1);
    pool.pullDomainEvents();
    assertThat(pool.add(seeker(1), user(2), Fx.T0).error().code())
        .isEqualTo(MatchingErrors.ALREADY_IN_TALENT_POOL);
    assertThat(pool.domainEvents()).isEmpty();
    assertThat(pool.members()).hasSize(1);
    assertThat(pool.members().get(0).addedBy()).isEqualTo(user(1));
    assertThat(pool.contains(seeker(1))).isTrue();
    assertThat(pool.remove(seeker(9)).error().code()).isEqualTo(MatchingErrors.NOT_IN_TALENT_POOL);
    assertThat(pool.remove(seeker(1)).isSuccess()).isTrue();
    assertThat(pool.contains(seeker(1))).isFalse();
    pool.add(seeker(2), user(1), Fx.T0);
    assertThat(pool.dropSeeker(seeker(2))).isTrue();
    assertThat(pool.dropSeeker(seeker(2))).isFalse();
  }

  private static JobQualificationRequirement requirement(
      EducationLevelHolder edu, Integer years, Set<String> skills) {
    Set<org.jobsite.buildingblocks.sharedkernel.SkillCode> codes = new java.util.HashSet<>();
    skills.forEach(s -> codes.add(new org.jobsite.buildingblocks.sharedkernel.SkillCode(s)));
    return JobQualificationRequirement.restore(
        Fx.job(1), Fx.employer(1), edu.level, years, codes, Fx.T0, user(1), 1);
  }

  private record EducationLevelHolder(
      org.jobsite.buildingblocks.sharedkernel.EducationLevel level) {}

  private static SeekerMatchingProfile profile(
      Integer educationRank, Integer years, Set<String> skills) {
    Set<WeightedSkill> ws = new java.util.HashSet<>();
    skills.forEach(s -> ws.add(Fx.skill(s, SkillImportance.PRIMARY)));
    return new SeekerMatchingProfile(
        ws,
        educationRank == null ? null : Fx.edu(educationRank),
        null,
        years == null ? null : new ExperienceSummary(years, java.util.Map.of()),
        null,
        null,
        null);
  }

  @Test
  @DisplayName(
      "T-BC11-U33 unknown seeker data never satisfies a minimum; an empty requirement is always met")
  void qualificationSpec() {
    JobQualificationRequirement r =
        requirement(new EducationLevelHolder(Fx.edu(3)), 3, Set.of("S1"));
    assertThat(r.isSatisfiedBy(profile(3, 3, Set.of("S1")))).isTrue();
    assertThat(r.isSatisfiedBy(profile(4, 10, Set.of("S1", "S2")))).isTrue();
    assertThat(r.isSatisfiedBy(profile(3, 3, Set.of("S2")))).as("no S1").isFalse();
    assertThat(r.isSatisfiedBy(profile(null, 3, Set.of("S1")))).as("education unknown").isFalse();
    assertThat(r.isSatisfiedBy(profile(2, 3, Set.of("S1")))).as("education lower").isFalse();
    assertThat(r.isSatisfiedBy(profile(3, null, Set.of("S1")))).as("years unknown").isFalse();
    assertThat(r.isSatisfiedBy(profile(3, 2, Set.of("S1")))).as("years short by one").isFalse();
    JobQualificationRequirement empty = JobQualificationRequirement.none(Fx.job(1), Fx.employer(1));
    assertThat(empty.isEmpty()).isTrue();
    assertThat(empty.isSatisfiedBy(Fx.emptySeeker())).isTrue();
    assertThat(r.isEmpty()).isFalse();
    assertThat(requirement(new EducationLevelHolder(null), null, Set.of("S1")).isEmpty()).isFalse();
    assertThat(requirement(new EducationLevelHolder(null), 1, Set.of()).isEmpty()).isFalse();
    assertThat(requirement(new EducationLevelHolder(Fx.edu(1)), null, Set.of()).isEmpty())
        .isFalse();
  }

  @Test
  @DisplayName("T-BC11-U42 the minimums have bounds and the skills must be active taxonomy codes")
  void qualificationReplace() {
    JobQualificationRequirement r = JobQualificationRequirement.none(Fx.job(1), Fx.employer(1));
    var s1 = new org.jobsite.buildingblocks.sharedkernel.SkillCode("S1");
    assertThat(r.replace(null, -1, Set.of(), Set.of(), user(1), Fx.T0).error().code())
        .isEqualTo(MatchingErrors.INVALID_QUALIFICATION);
    assertThat(r.replace(null, 61, Set.of(), Set.of(), user(1), Fx.T0).error().code())
        .isEqualTo(MatchingErrors.INVALID_QUALIFICATION);
    assertThat(r.replace(null, 60, Set.of(), Set.of(), user(1), Fx.T0).isSuccess()).isTrue();
    assertThat(r.replace(null, 0, Set.of(), Set.of(), user(1), Fx.T0).isSuccess()).isTrue();
    assertThat(r.replace(null, 1, Set.of(s1), Set.of(), user(1), Fx.T0).error().code())
        .isEqualTo(MatchingErrors.INACTIVE_SKILL_CODE);
    Set<org.jobsite.buildingblocks.sharedkernel.SkillCode> thirty = new java.util.HashSet<>();
    for (int i = 0; i < 31; i++) {
      thirty.add(new org.jobsite.buildingblocks.sharedkernel.SkillCode("K" + i));
    }
    assertThat(r.replace(null, 1, thirty, thirty, user(1), Fx.T0).error().code())
        .isEqualTo(MatchingErrors.INVALID_QUALIFICATION);
    thirty.remove(new org.jobsite.buildingblocks.sharedkernel.SkillCode("K0"));
    assertThat(r.replace(null, 1, thirty, thirty, user(1), Fx.T0.plusSeconds(3)).isSuccess())
        .isTrue();
    assertThat(r.mandatorySkills()).hasSize(30);
    assertThat(r.updatedAt()).isEqualTo(Fx.T0.plusSeconds(3));
    assertThat(r.updatedBy()).isEqualTo(user(1));
    assertThat(r.minYearsExperience()).isEqualTo(1);
    assertThat(r.domainEvents()).isNotEmpty();
    assertThat(r.minEducationLevel()).isNull();
  }

  @Test
  @DisplayName("T-BC11-U43 recommendation states move forward only; repeating the state is a no-op")
  void recommendationStateMachine() {
    for (RecommendationState from : RecommendationState.values()) {
      for (int action = 0; action < 3; action++) {
        Recommendation r = in(from);
        var result =
            switch (action) {
              case 0 -> r.markViewed(Fx.T0.plusSeconds(1));
              case 1 -> r.markApplied(Fx.T0.plusSeconds(1));
              default -> r.dismiss(Fx.T0.plusSeconds(1));
            };
        RecommendationState target =
            switch (action) {
              case 0 -> RecommendationState.VIEWED;
              case 1 -> RecommendationState.APPLIED;
              default -> RecommendationState.DISMISSED;
            };
        boolean allowed =
            switch (action) {
              case 0 -> from == RecommendationState.ISSUED;
              case 1 -> from == RecommendationState.ISSUED || from == RecommendationState.VIEWED;
              default -> from == RecommendationState.ISSUED || from == RecommendationState.VIEWED;
            };
        String label = from + " -> " + target;
        if (allowed) {
          assertThat(result.value()).as(label).isTrue();
          assertThat(r.state()).as(label).isEqualTo(target);
          assertThat(r.stateChangedAt()).as(label).isEqualTo(Fx.T0.plusSeconds(1));
        } else if (from == target) {
          assertThat(result.value()).as(label).isFalse();
          assertThat(r.state()).isEqualTo(from);
          assertThat(r.stateChangedAt()).as(label).isEqualTo(Fx.T0);
        } else {
          assertThat(result.error().code())
              .as(label)
              .isEqualTo(MatchingErrors.RECOMMENDATION_INVALID_TRANSITION);
          assertThat(r.state()).isEqualTo(from);
        }
      }
    }
  }

  private static Recommendation in(RecommendationState state) {
    return Recommendation.restore(
        new RecommendationId(new java.util.UUID(5, 5)),
        seeker(1),
        Fx.job(1),
        new RecommendationReason(ReasonType.CONTENT_BASED, List.of(MatchingCriterion.SKILLS)),
        RecommendationChannel.IN_APP,
        state,
        80,
        null,
        Fx.T0,
        Fx.T0,
        0);
  }

  @Test
  void recommendationRules() {
    Recommendation issued =
        Recommendation.issue(
            new RecommendationId(new java.util.UUID(5, 6)),
            seeker(1),
            Fx.job(1),
            new RecommendationReason(ReasonType.CONTENT_BASED, List.of()),
            RecommendationChannel.WEEKLY_DIGEST,
            0,
            java.time.LocalDate.of(2026, 12, 21),
            Fx.T0);
    assertThat(issued.isOpen()).isTrue();
    assertThat(issued.matchScoreAtIssue()).isZero();
    assertThat(issued.batchWeek()).isEqualTo(java.time.LocalDate.of(2026, 12, 21));
    issued.dismiss(Fx.T0);
    assertThat(issued.isOpen()).isFalse();
    assertThat(in(RecommendationState.VIEWED).isOpen()).isTrue();
    assertThat(in(RecommendationState.APPLIED).isOpen()).isFalse();
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            Recommendation.issue(
                new RecommendationId(new java.util.UUID(5, 7)),
                seeker(1),
                Fx.job(1),
                new RecommendationReason(ReasonType.CONTENT_BASED, List.of()),
                RecommendationChannel.IN_APP,
                101,
                null,
                Fx.T0))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            Recommendation.issue(
                new RecommendationId(new java.util.UUID(5, 8)),
                seeker(1),
                Fx.job(1),
                new RecommendationReason(ReasonType.CONTENT_BASED, List.of()),
                RecommendationChannel.IN_APP,
                50,
                java.time.LocalDate.now(),
                Fx.T0))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            Recommendation.issue(
                new RecommendationId(new java.util.UUID(5, 9)),
                seeker(1),
                Fx.job(1),
                new RecommendationReason(ReasonType.CONTENT_BASED, List.of()),
                RecommendationChannel.WEEKLY_DIGEST,
                50,
                null,
                Fx.T0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void jobViewLifecycle() {
    JobMatchingView v = JobMatchingView.unpublished(Fx.job(1), Fx.T0);
    assertThat(v.recommendable()).isFalse();
    JobMatchingView published = v.published(Fx.employer(1), Fx.T0);
    assertThat(published.recommendable()).as("no profile yet").isFalse();
    JobMatchingView withProfile = published.withProfile(Fx.emptyJob(), 2, null, Fx.T0);
    assertThat(withProfile.recommendable()).isTrue();
    assertThat(withProfile.employerId())
        .as("a missing employer keeps the old one")
        .isEqualTo(Fx.employer(1));
    assertThat(withProfile.withEmployerActive(false).recommendable()).isFalse();
    assertThat(withProfile.withEmployerActive(true).recommendable()).isTrue();
    JobMatchingView paused = withProfile.notRecommendable(false, Fx.T0);
    assertThat(paused.recommendable()).isFalse();
    assertThat(paused.archived()).isFalse();
    assertThat(paused.notRecommendable(true, Fx.T0).archived()).isTrue();
    assertThat(paused.notRecommendable(true, Fx.T0).notRecommendable(false, Fx.T0).archived())
        .as("archived stays archived")
        .isTrue();
    assertThat(paused.published(null, Fx.T0).employerId()).isEqualTo(Fx.employer(1));
    assertThat(paused.published(Fx.employer(2), Fx.T0).employerId()).isEqualTo(Fx.employer(2));
    assertThat(paused.published(null, Fx.T0).archived()).isFalse();
  }

  @Test
  void recalculationSummaryAdds() {
    RecalculationSummary a = new RecalculationSummary(1, 2, 3, 4);
    assertThat(a.plus(new RecalculationSummary(10, 20, 30, 40)))
        .isEqualTo(new RecalculationSummary(11, 22, 33, 44));
    assertThat(RecalculationSummary.none()).isEqualTo(new RecalculationSummary(0, 0, 0, 0));
  }

  @Test
  void matchIdKey() {
    MatchId id = new MatchId(seeker(1), Fx.job(2));
    assertThat(id.asKey())
        .contains(seeker(1).value().toString())
        .contains(Fx.job(2).value().toString());
  }
}
