package org.jobsite.matching.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.matching.domain.Fx.loc;
import static org.jobsite.matching.domain.Fx.salary;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.matching.domain.Fx;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.JobPreference;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.ScoringInput;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PoliciesTest {

  record WithGender(String gender) {}

  record Nested(WithGender inner) {}

  record Other(int age) {}

  record Generic(java.util.List<WithGender> items) {}

  record Mapped(java.util.Map<String, Generic> byKey) {}

  record Self(Self next, int age) {}

  record Sexy(String sex) {}

  record Holder(int[] numbers, String text, Self self) {}

  static final class PlainField {
    @SuppressWarnings("unused")
    private String gender;
  }

  static final class StaticOnly {
    @SuppressWarnings("unused")
    static String gender = "x";

    @SuppressWarnings("unused")
    int age;
  }

  static final class HoldsPlain {
    @SuppressWarnings("unused")
    PlainField inner;
  }

  @Test
  @DisplayName(
      "T-BC11-U19 the scoring input has no protected attribute; a record with gender fails")
  void fairness() {
    FairnessPolicy.assertNoProtectedAttributes(ScoringInput.class);
    FairnessPolicy.assertNoProtectedAttributes(SeekerMatchingProfile.class);
    FairnessPolicy.assertNoProtectedAttributes(Other.class);
    assertThatThrownBy(() -> FairnessPolicy.assertNoProtectedAttributes(WithGender.class))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> FairnessPolicy.assertNoProtectedAttributes(Nested.class))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() ->
            FairnessPolicy.assertNoProtectedAttributes(
                org.jobsite.matching.domain.model.GenderRequirement.class))
        .as("a type named after the attribute")
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void fairnessWalksGenericsFieldsAndCyclesButNotStaticsOrJdkTypes() {
    assertThatThrownBy(() -> FairnessPolicy.assertNoProtectedAttributes(Generic.class))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> FairnessPolicy.assertNoProtectedAttributes(Mapped.class))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> FairnessPolicy.assertNoProtectedAttributes(Sexy.class))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Sexy");
    assertThatThrownBy(() -> FairnessPolicy.assertNoProtectedAttributes(PlainField.class))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("gender");
    assertThatThrownBy(() -> FairnessPolicy.assertNoProtectedAttributes(HoldsPlain.class))
        .isInstanceOf(IllegalStateException.class);
    FairnessPolicy.assertNoProtectedAttributes(StaticOnly.class);
    FairnessPolicy.assertNoProtectedAttributes(Self.class);
    FairnessPolicy.assertNoProtectedAttributes(Holder.class);
    FairnessPolicy.assertNoProtectedAttributes(String.class);
    FairnessPolicy.assertNoProtectedAttributes(int.class);
    FairnessPolicy.assertNoProtectedAttributes(int[].class);
  }

  @Test
  @DisplayName("T-BC11-U27 only an active and visible seeker is a possible candidate")
  void visibility() {
    boolean[] tf = {true, false};
    for (boolean active : tf) {
      for (boolean visible : tf) {
        SeekerMatchingView v =
            Fx.visibleActive(Fx.seeker(1)).withActive(active, Fx.T0).withVisible(visible, Fx.T0);
        assertThat(CandidateVisibilityPolicy.isPossibleCandidate(v))
            .as("active=%s visible=%s", active, visible)
            .isEqualTo(active && visible);
      }
    }
  }

  @Test
  @DisplayName("T-BC11-U28 the four combinations of the no-inference rule")
  void noInference() {
    assertThat(NoInferencePolicy.statusFor(false, false)).isEqualTo(CriterionStatus.NOT_APPLICABLE);
    assertThat(NoInferencePolicy.statusFor(false, true)).isEqualTo(CriterionStatus.NOT_APPLICABLE);
    assertThat(NoInferencePolicy.statusFor(true, false)).isEqualTo(CriterionStatus.UNKNOWN);
    assertThat(NoInferencePolicy.statusFor(true, true)).isEqualTo(CriterionStatus.SCORED);
  }

  @Test
  void behaviorConsent() {
    SeekerMatchingView v = Fx.visibleActive(Fx.seeker(1));
    assertThat(BehaviorConsentPolicy.mayUseBehavior(v)).isFalse();
    assertThat(BehaviorConsentPolicy.mayUseBehavior(v.withBehaviorConsent(true, Fx.T0, Fx.T0)))
        .isTrue();
  }

  private static JobRequirementProfile job(
      org.jobsite.buildingblocks.sharedkernel.Location l,
      WorkArrangement a,
      org.jobsite.buildingblocks.sharedkernel.SalaryRange s) {
    return new JobRequirementProfile(null, null, null, null, null, l, a, s, null);
  }

  private static JobPreference pref(
      Set<org.jobsite.buildingblocks.sharedkernel.Location> l,
      org.jobsite.buildingblocks.sharedkernel.SalaryRange s,
      Set<WorkArrangement> a) {
    return new JobPreference(null, null, l, s, a);
  }

  @Test
  @DisplayName("T-BC11-U29 each satisfied part of the preferences is worth 5 points")
  void preferenceBoost() {
    JobRequirementProfile j =
        job(loc("G1", null), WorkArrangement.PHYSICAL, salary("3000", "4000", "ILS"));
    assertThat(PreferenceConstraintPolicy.preferenceBoost(null, j)).isZero();
    assertThat(PreferenceConstraintPolicy.preferenceBoost(pref(null, null, null), j)).isZero();
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(Set.of(loc("G1", null)), null, null), j))
        .isEqualTo(5);
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(
                    Set.of(loc("G1", null)),
                    salary("3500", "5000", "ILS"),
                    Set.of(WorkArrangement.PHYSICAL)),
                j))
        .isEqualTo(15);
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(Set.of(loc("G1", null)), salary("3500", "5000", "USD"), null), j))
        .as("a different currency earns nothing")
        .isEqualTo(5);
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(Set.of(loc("G2", null)), null, null), j))
        .isZero();
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(null, salary("5000", "6000", "ILS"), null), j))
        .as("the wish starts above the offer")
        .isZero();
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(null, salary("1000", "2000", "ILS"), null), j))
        .as("the wish ends below the offer")
        .isZero();
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(null, salary("4000", "5000", "ILS"), null), j))
        .as("touching ranges overlap")
        .isEqualTo(5);
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(Set.of(loc("G9", null)), null, Set.of(WorkArrangement.ONLINE)),
                job(loc("G1", null), WorkArrangement.ONLINE, null)))
        .as("online job with an online wish counts as location and arrangement")
        .isEqualTo(10);
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(null, null, Set.of(WorkArrangement.HYBRID)), j))
        .isZero();
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(null, salary("1", null, "ILS"), null), job(null, null, null)))
        .isZero();
    assertThat(
            PreferenceConstraintPolicy.preferenceBoost(
                pref(null, salary(null, "9000", "ILS"), null),
                job(null, null, salary("3000", null, "ILS"))))
        .isEqualTo(5);
  }

  @Test
  @DisplayName("T-BC11-U52 the overlay replaces salary and arrangements and adds locations")
  void overlay() {
    SeekerMatchingProfile profile =
        new SeekerMatchingProfile(
            null,
            null,
            null,
            null,
            Set.of(loc("G1", null)),
            salary("3000", "4000", "ILS"),
            Set.of(WorkArrangement.PHYSICAL));
    SeekerMatchingView base = Fx.visibleActive(Fx.seeker(1)).withProfile(profile, 4, Fx.T0);

    ScoringInput none = base.seekerInput();
    assertThat(none.profile()).isEqualTo(profile);
    assertThat(none.preferenceRevision()).isZero();
    assertThat(none.profileVersion()).isEqualTo(4);

    SeekerMatchingView withPref =
        base.withPreference(
            pref(
                Set.of(loc("G2", null)),
                salary("5000", "6000", "ILS"),
                Set.of(WorkArrangement.ONLINE)),
            Fx.T0,
            Fx.T0);
    ScoringInput over = withPref.seekerInput();
    assertThat(over.preferenceRevision()).isEqualTo(1);
    assertThat(over.profile().salaryExpectation()).isEqualTo(salary("5000", "6000", "ILS"));
    assertThat(over.profile().locations())
        .containsExactlyInAnyOrder(loc("G1", null), loc("G2", null));
    assertThat(over.profile().workArrangements()).containsExactly(WorkArrangement.ONLINE);

    SeekerMatchingView nullSalary =
        base.withPreference(pref(Set.of(), null, Set.of()), Fx.T0, Fx.T0);
    assertThat(nullSalary.seekerInput().profile().salaryExpectation()).isNull();

    assertThatThrownBy(() -> Fx.visibleActive(Fx.seeker(2)).seekerInput())
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void viewChangesAreGuardedByTime() {
    SeekerMatchingView v = Fx.visibleActive(Fx.seeker(1));
    Instant t1 = Fx.T0.plusSeconds(10);
    assertThat(v.acceptsPreferenceAt(t1)).isTrue();
    SeekerMatchingView p = v.withPreference(pref(null, null, null), t1, Fx.T0);
    assertThat(p.acceptsPreferenceAt(t1)).as("equal is not newer").isFalse();
    assertThat(p.acceptsPreferenceAt(t1.plusMillis(1))).isTrue();
    assertThat(p.acceptsPreferenceAt(t1.minusMillis(1))).isFalse();
    assertThat(v.acceptsConsentAt(t1)).isTrue();
    SeekerMatchingView c = v.withBehaviorConsent(true, t1, Fx.T0);
    assertThat(c.acceptsConsentAt(t1)).isFalse();
    assertThat(c.acceptsConsentAt(t1.plusMillis(1))).isTrue();
    assertThat(v.isNewerProfile(1)).isTrue();
    SeekerMatchingView withProfile = v.withProfile(Fx.emptySeeker(), 3, Fx.T0);
    assertThat(withProfile.isNewerProfile(3)).isFalse();
    assertThat(withProfile.isNewerProfile(4)).isTrue();
    assertThat(withProfile.isNewerProfile(2)).isFalse();
    assertThat(withProfile.active()).isTrue();
  }
}
