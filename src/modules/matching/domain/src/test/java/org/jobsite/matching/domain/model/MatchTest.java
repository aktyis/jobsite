package org.jobsite.matching.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jobsite.matching.domain.Fx;
import org.jobsite.matching.domain.event.MatchCrossedThreshold;
import org.jobsite.matching.domain.service.MatchChunker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MatchTest {

  private static final MatchThreshold T60 = new MatchThreshold(60);
  private static final MatchId ID = new MatchId(Fx.seeker(1), Fx.job(1));
  private static final ComputationStamp A = Fx.stamp(1, 1, 0, 1);
  private static final ComputationStamp B = Fx.stamp(1, 2, 0, 1);

  private static Match compute(int overall) {
    return Match.compute(ID, Fx.employer(1), Fx.result(overall, A), T60, Fx.T0);
  }

  @Test
  @DisplayName("T-BC11-U21 a score of 60 crosses the threshold of 60, 59 does not")
  void computeBoundary() {
    Match above = compute(60);
    assertThat(above.state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(above.domainEvents())
        .singleElement()
        .isEqualTo(new MatchCrossedThreshold(ID, 60, Fx.T0));
    Match below = compute(59);
    assertThat(below.state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(below.domainEvents()).isEmpty();
    assertThat(above.computedAt()).isEqualTo(Fx.T0);
    assertThat(above.computedWith()).isEqualTo(A);
    assertThat(above.employerId()).isEqualTo(Fx.employer(1));
    assertThat(above.score().overall()).isEqualTo(60);
    assertThat(above.fitInsight()).isNotNull();
  }

  @Test
  @DisplayName("T-BC11-U22 an ABOVE match that is recalculated above stays silent")
  void aboveStaysAbove() {
    Match m = compute(80);
    m.pullDomainEvents();
    assertThat(m.recalculate(Fx.result(75, B), T60, Fx.T0.plusSeconds(5))).isTrue();
    assertThat(m.state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(m.score().overall()).isEqualTo(75);
    assertThat(m.computedAt()).isEqualTo(Fx.T0.plusSeconds(5));
    assertThat(m.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC11-U23 crossing up from BELOW or WITHDRAWN raises the event, falling down does not")
  void crossings() {
    Match below = compute(40);
    below.recalculate(Fx.result(61, B), T60, Fx.T0);
    assertThat(below.domainEvents()).hasSize(1);

    Match withdrawn = compute(80);
    withdrawn.pullDomainEvents();
    withdrawn.withdraw();
    assertThat(withdrawn.recalculate(Fx.result(61, A), T60, Fx.T0))
        .as("a withdrawn match is recomputed even with the same stamp")
        .isTrue();
    assertThat(withdrawn.state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(withdrawn.domainEvents()).hasSize(1);

    Match falling = compute(80);
    falling.pullDomainEvents();
    falling.recalculate(Fx.result(40, B), T60, Fx.T0);
    assertThat(falling.state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(falling.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC11-U24 the same stamp changes nothing")
  void sameStamp() {
    Match m = compute(70);
    m.pullDomainEvents();
    assertThat(m.recalculate(Fx.result(10, A), T60, Fx.T0.plusSeconds(9))).isFalse();
    assertThat(m.score().overall()).isEqualTo(70);
    assertThat(m.computedAt()).isEqualTo(Fx.T0);
    assertThat(m.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC11-U25 withdraw keeps the score and raises nothing")
  void withdraw() {
    Match m = compute(80);
    m.pullDomainEvents();
    assertThat(m.withdraw()).isTrue();
    assertThat(m.state()).isEqualTo(MatchState.WITHDRAWN);
    assertThat(m.score().overall()).isEqualTo(80);
    assertThat(m.computedWith()).isEqualTo(A);
    assertThat(m.domainEvents()).isEmpty();
    assertThat(m.withdraw()).isFalse();
  }

  @Test
  @DisplayName("T-BC11-U26 only a move into ABOVE from another state is worth a notification")
  void notificationWorthiness() {
    MatchState[] before = {
      null, MatchState.ABOVE_THRESHOLD, MatchState.BELOW_THRESHOLD, MatchState.WITHDRAWN
    };
    for (MatchState b : before) {
      for (MatchState a : MatchState.values()) {
        boolean expected = a == MatchState.ABOVE_THRESHOLD && b != MatchState.ABOVE_THRESHOLD;
        assertThat(NotificationWorthinessPolicy.shouldPublish(b, a))
            .as("%s -> %s", b, a)
            .isEqualTo(expected);
      }
    }
  }

  @Test
  @DisplayName("T-BC11-U53 a changed preference revision is a different stamp")
  void preferenceRevisionIsPartOfTheStamp() {
    Match m = compute(70);
    ComputationStamp revised = Fx.stamp(1, 1, 1, 1);
    assertThat(m.recalculate(Fx.result(72, revised), T60, Fx.T0)).isTrue();
    assertThat(m.score().overall()).isEqualTo(72);
    assertThat(m.computedWith().preferenceRevision()).isEqualTo(1);
    assertThat(m.recalculate(Fx.result(10, Fx.stamp(2, 1, 1, 1)), T60, Fx.T0))
        .as("policy")
        .isTrue();
    assertThat(m.recalculate(Fx.result(11, Fx.stamp(2, 1, 1, 2)), T60, Fx.T0)).as("job").isTrue();
    assertThat(m.recalculate(Fx.result(12, Fx.stamp(2, 2, 1, 2)), T60, Fx.T0))
        .as("seeker")
        .isTrue();
  }

  @Test
  @DisplayName("T-BC11-U49 a score needs every criterion and 0 to 100")
  void scoreValidation() {
    Map<MatchingCriterion, CriterionResult> m = new EnumMap<>(MatchingCriterion.class);
    for (MatchingCriterion c : MatchingCriterion.values()) {
      m.put(c, CriterionResult.of(c, CriterionStatus.UNKNOWN));
    }
    assertThat(new MatchScore(0, m).overall()).isZero();
    assertThat(new MatchScore(100, m).overall()).isEqualTo(100);
    assertThatThrownBy(() -> new MatchScore(101, m)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new MatchScore(-1, m)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new MatchScore(50, null)).isInstanceOf(IllegalArgumentException.class);
    Map<MatchingCriterion, CriterionResult> missing = new EnumMap<>(m);
    missing.remove(MatchingCriterion.SALARY);
    assertThatThrownBy(() -> new MatchScore(50, missing))
        .isInstanceOf(IllegalArgumentException.class);
    Map<MatchingCriterion, CriterionResult> swapped = new EnumMap<>(m);
    swapped.put(
        MatchingCriterion.SALARY,
        CriterionResult.of(MatchingCriterion.SKILLS, CriterionStatus.UNKNOWN));
    assertThatThrownBy(() -> new MatchScore(50, swapped))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void criterionResultRules() {
    assertThatThrownBy(
            () -> new CriterionResult(MatchingCriterion.SKILLS, CriterionStatus.SCORED, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new CriterionResult(MatchingCriterion.SKILLS, CriterionStatus.UNKNOWN, 5))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CriterionResult.scored(MatchingCriterion.SKILLS, 101))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CriterionResult.scored(MatchingCriterion.SKILLS, -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(CriterionResult.scored(MatchingCriterion.SKILLS, 0).score()).isZero();
    assertThat(CriterionResult.scored(MatchingCriterion.SKILLS, 100).score()).isEqualTo(100);
  }

  @Test
  @DisplayName("T-BC11-U54 450 ids make chunks of 200, 200 and 50; a chunk size of 201 is rejected")
  void chunker() {
    List<Integer> ids = java.util.stream.IntStream.range(0, 450).boxed().toList();
    List<List<Integer>> chunks = new MatchChunker().chunks(ids, 200);
    assertThat(chunks).extracting(List::size).containsExactly(200, 200, 50);
    assertThat(chunks.get(1).get(0)).isEqualTo(200);
    assertThat(new MatchChunker().chunks(ids.subList(0, 200), 200)).hasSize(1);
    assertThat(new MatchChunker().chunks(ids.subList(0, 201), 200)).hasSize(2);
    assertThat(new MatchChunker().chunks(List.<Integer>of(), 200)).isEmpty();
    assertThatThrownBy(() -> new MatchChunker().chunks(ids, 201))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new MatchChunker().chunks(ids, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new MatchChunker().chunks(ids, 1)).hasSize(450);
  }

  @Test
  void overallFitBoundaries() {
    assertThat(OverallFit.of(80, 60)).as("U16").isEqualTo(OverallFit.STRONG);
    assertThat(OverallFit.of(79, 60)).isEqualTo(OverallFit.GOOD);
    assertThat(OverallFit.of(60, 60)).isEqualTo(OverallFit.GOOD);
    assertThat(OverallFit.of(59, 60)).isEqualTo(OverallFit.PARTIAL);
    assertThat(OverallFit.of(85, 85)).isEqualTo(OverallFit.STRONG);
    assertThat(OverallFit.of(84, 85)).isEqualTo(OverallFit.PARTIAL);
    assertThat(OverallFit.of(90, 85)).isEqualTo(OverallFit.STRONG);
  }
}
